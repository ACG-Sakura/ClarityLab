package com.claritylab.app.util

import android.content.Context
import java.io.File

/** Temporary working area only. Model files live in filesDir/models and are never cleared here. */
class CacheSessionManager(context: Context) {
    private val sessionDirectory: File = File(context.cacheDir, "claritylab-session")

    fun prepareFreshSession(): File {
        clearSession()
        sessionDirectory.mkdirs()
        return sessionDirectory
    }

    fun sessionDirectory(): File = sessionDirectory

    fun clearSession() {
        sessionDirectory.deleteRecursively()
    }
}
