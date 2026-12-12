package com.localpdf.png2pdf.logging

import android.content.Context

class CrashHandler(
    private val appContext: Context,
    private val previousHandler: Thread.UncaughtExceptionHandler?,
) : Thread.UncaughtExceptionHandler {

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        runCatching {
            AppLogger.writeCrashSync(appContext, thread.name, throwable)
        }
        previousHandler?.uncaughtException(thread, throwable)
    }

    companion object {
        fun install(context: Context) {
            val appCtx = context.applicationContext
            val current = Thread.getDefaultUncaughtExceptionHandler()
            if (current !is CrashHandler) {
                Thread.setDefaultUncaughtExceptionHandler(CrashHandler(appCtx, current))
            }
        }
    }
}
