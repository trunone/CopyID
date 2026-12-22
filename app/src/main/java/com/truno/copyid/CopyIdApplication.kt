package com.truno.copyid

import android.app.Application
import com.truno.copyid.data.ImageUtils

class CopyIdApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Remove temporary camera and share files left over from a previous session.
        Thread { ImageUtils.cleanupCache(this) }.start()
    }
}
