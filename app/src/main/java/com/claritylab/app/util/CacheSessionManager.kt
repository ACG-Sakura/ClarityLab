package com.claritylab.app.util

import android.content.Context
import java.io.File

/** Temporary working area only. Model files live in filesDir/models and are never cleared here. */
class CacheSessionManager(context: Context) {
    private val sessionDirectory: File = File(context.cacheDir, "claritylab-session")

    /** Start a clean process session and fail rather than silently reusing undeleted stale files. */
    fun prepareFreshSession(): File {
        if (sessionDirectory.exists() && !sessionDirectory.deleteRecursively()) {
            val leftovers = sessionDirectory.listFiles()?.filter { it.exists() }.orEmpty()
            if (leftovers.isNotEmpty()) {
                throw IllegalStateException("无法清理上一次处理遗留的临时文件。")
            }
        }
        if (!sessionDirectory.mkdirs() && !sessionDirectory.isDirectory) {
            throw IllegalStateException("无法创建图片处理临时目录。")
        }
        return sessionDirectory
    }

    fun sessionDirectory(): File = sessionDirectory

    fun clearSession() {
        if (sessionDirectory.exists() && !sessionDirectory.deleteRecursively()) {
            throw IllegalStateException("无法清理本次处理的临时文件。")
        }
    }
}
