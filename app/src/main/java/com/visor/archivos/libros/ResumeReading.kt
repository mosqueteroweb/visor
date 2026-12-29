package com.visor.archivos.libros

import android.app.Activity
import android.app.ActivityOptions
import android.app.Application
import android.content.Context
import android.os.Bundle

/**
 * Al abrir Visor desde su icono, va directo al libro que se está leyendo. Apunta cómo se dejó la app
 * (leyendo o no, y cuándo) para distinguir volver a ella de abrirla de nuevo.
 */
object ResumeReading : Application.ActivityLifecycleCallbacks {
    private const val LEFT_READING = "salidaLeyendo"
    private const val LEFT_AT = "salida"
    private const val OPENING = "abriendo"

    private var visible = 0

    private fun prefs(context: Context) = context.getSharedPreferences("inicio", Context.MODE_PRIVATE)

    /**
     * Hay que llamarlo antes de `super.onStart()`, que da por terminada la ausencia.
     * [cold]: la pantalla de inicio se acaba de crear, no estaba esperando en segundo plano.
     */
    fun bookToOpen(context: Context, cold: Boolean): Book? {
        val prefs = prefs(context)
        // Con otra pantalla de Visor a la vista no se está abriendo la app, sino volviendo de ella
        if (visible > 0) return null
        val leftReading = prefs.getBoolean(LEFT_READING, false)
        val away = System.currentTimeMillis() - prefs.getLong(LEFT_AT, Long.MAX_VALUE)
        if (!ShelfRules.opensBook(leftReading, booksTab = prefs.getInt("pestaña", 0) == 1, cold = cold, away = away)) return null
        val books = Library.books.value
        val book = (if (leftReading) books.filter { it.openedAt > 0 }.maxByOrNull { it.openedAt } else ShelfRules.reading(books)) ?: return null
        // Si la última vez no llegó a verse (archivo perdido, libro que cierra la app), no se insiste
        return book.takeIf { prefs.getString(OPENING, null) != it.id }
    }

    fun open(activity: Activity, book: Book) {
        prefs(activity).edit().putString(OPENING, book.id).commit()
        // Sin animación, para que no parezca que se abre primero la estantería
        activity.startActivity(ReaderActivity.intent(activity, book.id), ActivityOptions.makeCustomAnimation(activity, 0, 0).toBundle())
    }

    /** El libro ya se ve. */
    fun shown(context: Context) {
        val prefs = prefs(context)
        if (prefs.contains(OPENING)) prefs.edit().remove(OPENING).apply()
    }

    override fun onActivityStarted(activity: Activity) {
        if (visible++ == 0) prefs(activity).edit().remove(LEFT_READING).remove(LEFT_AT).apply()
    }

    override fun onActivityStopped(activity: Activity) {
        if (--visible > 0) return
        prefs(activity).edit()
            .putBoolean(LEFT_READING, activity is ReaderActivity && !activity.isFinishing)
            .putLong(LEFT_AT, System.currentTimeMillis())
            .apply()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
