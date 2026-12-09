package com.visor.archivos.libros

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.visor.archivos.R

/**
 * Mantiene viva la lectura en voz alta con la pantalla apagada o la app en segundo plano:
 * servicio en primer plano de tipo reproducción, notificación con controles y sesión multimedia
 * (pantalla de bloqueo, auriculares y relojes). La lectura en sí sigue en [ReadAloud], dentro del lector.
 */
class ReadingService : Service() {
    private var session: MediaSession? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var foreground = false
    private var wasPlaying = false
    private var awakeSince = 0L
    private var coverPath: String? = null
    private var coverBitmap: Bitmap? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(com.visor.archivos.ui.Lang.wrap(base))

    override fun onCreate() {
        super.onCreate()
        instance = this
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_reading), NotificationManager.IMPORTANCE_LOW).apply {
                description = getString(R.string.channel_reading_desc)
                setShowBadge(false)
            },
        )
        session = MediaSession(this, "visor-lectura").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { player?.play() }
                override fun onPause() { player?.pause() }
                override fun onStop() { player?.stop() }
                override fun onCustomAction(action: String, extras: android.os.Bundle?) {
                    if (action == ACTION_STOP) player?.stop()
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> player?.toggle()
            ACTION_STOP -> {
                // Parar ya cierra el servicio (release): no hay que volver a primer plano
                player?.stop()
                stopNow()
                return START_NOT_STICKY
            }
        }
        // Sin lector detrás (cerrado o caído) no hay nada que controlar. Aun así hay que pasar un
        // momento a primer plano si se arrancó para ello: Android cierra la app si no lo hace
        if (player == null) {
            if (!foreground && intent?.action == null) goForeground(build(state))
            stopNow()
            return START_NOT_STICKY
        }
        refresh()
        return START_NOT_STICKY
    }

    /** Pone al día la notificación, la sesión y el bloqueo de suspensión según el estado actual. */
    fun refresh() {
        val p = player ?: return stopNow()
        val now = state
        session?.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP)
                // En Android 13 y posteriores la tarjeta multimedia solo enseña acciones de la sesión
                .addCustomAction(PlaybackState.CustomAction.Builder(ACTION_STOP, getString(R.string.stop_reading), R.drawable.ic_voz_cerrar).build())
                .setState(if (now.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, p.rate)
                .build(),
        )
        session?.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, now.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, now.subtitle)
                .apply { cover(now.cover)?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) } }
                .build(),
        )
        val notification = build(now)
        if (!foreground) {
            goForeground(notification)
        } else {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
        }
        holdAwake(now.playing)
        if (now.playing && !wasPlaying) claimMediaButtons()
        wasPlaying = now.playing
    }

    private fun goForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        foreground = true
    }

    /** Portada reducida para la tarjeta multimedia; se lee una vez por libro. */
    private fun cover(path: String?): Bitmap? {
        if (path == coverPath) return coverBitmap
        coverPath = path
        coverBitmap = path?.let { file ->
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= COVER_PX) sample *= 2
                BitmapFactory.decodeFile(file, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
        return coverBitmap
    }

    /**
     * Los botones de auriculares, reloj o pantalla de bloqueo van a la app que ha sonado por última
     * vez. La voz la reproduce el motor del sistema, no Visor, así que Visor suena un instante en
     * silencio al empezar a leer para que esos botones le lleguen a su sesión.
     */
    private fun claimMediaButtons() {
        runCatching {
            val rate = 8000
            val frames = rate / 5
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(frames * 2)
                .build()
            track.write(ShortArray(frames), 0, frames)
            track.play()
            Handler(Looper.getMainLooper()).postDelayed({ runCatching { track.release() } }, 600)
        }
    }

    private fun build(now: State): Notification {
        fun action(icon: Int, title: String, what: String, request: Int) = Notification.Action.Builder(
            Icon.createWithResource(this, icon),
            title,
            PendingIntent.getService(this, request, Intent(this, ReadingService::class.java).setAction(what), PendingIntent.FLAG_IMMUTABLE),
        ).build()

        val open = now.bookId?.let { id ->
            PendingIntent.getActivity(
                this,
                0,
                ReaderActivity.intent(this, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_voz_auriculares)
            .setContentTitle(now.title)
            .setContentText(now.subtitle)
            .setLargeIcon(cover(now.cover))
            .setContentIntent(open)
            .setOngoing(now.playing)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(
                if (now.playing) action(R.drawable.ic_voz_pausa, getString(R.string.pause), ACTION_TOGGLE, 1)
                else action(R.drawable.ic_voz_play, getString(R.string.resume_reading), ACTION_TOGGLE, 1),
            )
            .addAction(action(R.drawable.ic_voz_cerrar, getString(R.string.stop_reading), ACTION_STOP, 2))
            .setStyle(Notification.MediaStyle().setMediaSession(session?.sessionToken).setShowActionsInCompactView(0, 1))
            .build()
    }

    /**
     * Entre frase y frase, y al cambiar de capítulo, la app tiene que hacer su parte aunque la
     * pantalla esté apagada: sin esto el teléfono podría dormirse justo entre dos capítulos.
     */
    private fun holdAwake(on: Boolean) {
        if (on) {
            val lock = wakeLock ?: getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "visor:lectura")
                .apply { setReferenceCounted(false) }
                .also { wakeLock = it }
            // Con tope, por si algo falla: cada capítulo nuevo y cada vez que se sigue leyendo lo renuevan
            lock.acquire(MAX_AWAKE_MS)
            awakeSince = System.currentTimeMillis()
        } else {
            wakeLock?.takeIf { it.isHeld }?.release()
        }
    }

    /** Sigue sonando: en un capítulo muy largo se renueva el tope antes de que caduque. */
    fun renewAwake() {
        if (state.playing && System.currentTimeMillis() - awakeSince > MAX_AWAKE_MS / 3) holdAwake(true)
    }

    private fun stopNow() {
        holdAwake(false)
        if (foreground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foreground = false
        }
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Al quitar el libro de recientes se deja de leer, como al cerrarlo
        player?.stop()
        stopNow()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        holdAwake(false)
        session?.release()
        session = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** Lo que muestra la notificación. */
    data class State(val bookId: String?, val title: String, val subtitle: String, val playing: Boolean, val cover: String? = null)

    companion object {
        private const val CHANNEL = "lectura"
        private const val NOTIFICATION_ID = 7
        private const val ACTION_TOGGLE = "com.visor.archivos.lectura.ALTERNAR"
        private const val ACTION_STOP = "com.visor.archivos.lectura.PARAR"
        private const val MAX_AWAKE_MS = 30 * 60 * 1000L
        private const val COVER_PX = 512

        private var instance: ReadingService? = null

        /** Lectura que controlan la notificación y la sesión; solo puede sonar un libro a la vez. */
        var player: ReadAloud? = null
            private set
        private var state = State(null, "", "", false)

        /** Un lector empieza a leer: si otro estaba leyendo, se calla. */
        fun claim(reader: ReadAloud) {
            val previous = player
            player = reader
            if (previous != null && previous !== reader) previous.stop()
        }

        fun update(context: Context, reader: ReadAloud, now: State) {
            if (player !== reader) return
            state = now
            val running = instance
            if (running != null) {
                running.refresh()
            } else {
                ContextCompat.startForegroundService(context, Intent(context, ReadingService::class.java))
            }
        }

        /** Empieza una frase: prueba de que se sigue leyendo. */
        fun stillReading(reader: ReadAloud) {
            if (player === reader) instance?.renewAwake()
        }

        fun release(reader: ReadAloud) {
            if (player !== reader) return
            player = null
            instance?.stopNow()
        }
    }
}
