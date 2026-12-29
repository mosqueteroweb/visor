package com.visor.archivos

import android.app.Application
import com.visor.archivos.libros.ResumeReading

class VisorApp : Application() {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(ResumeReading)
    }
}
