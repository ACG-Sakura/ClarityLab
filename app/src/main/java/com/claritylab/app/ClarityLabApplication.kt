package com.claritylab.app

import android.app.Application
import android.util.Log
import com.claritylab.app.util.CacheSessionManager

/** Runs once per app process, rather than once per Activity recreation. */
class ClarityLabApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching {
            // Removes orphaned PNG/RGBA intermediates left by a process kill or crash.
            // Model weights are stored under filesDir/models and are never touched.
            CacheSessionManager(applicationContext).prepareFreshSession()
        }.onFailure { error ->
            Log.e("ClarityLab", "Unable to clear stale processing cache at startup", error)
        }
    }
}
