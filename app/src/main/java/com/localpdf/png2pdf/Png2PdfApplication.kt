package com.localpdf.png2pdf

import android.app.Application
import com.localpdf.png2pdf.logging.AppLogger
import com.localpdf.png2pdf.logging.CrashHandler
import com.localpdf.png2pdf.logging.LogTag
import com.localpdf.png2pdf.rust.RustPdfBridge

class Png2PdfApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashHandler.install(this)
        AppLogger.init(this)
        AppLogger.info(LogTag.RUST_PDF, "Native engine status: ${RustPdfBridge.engineVersion()}")
    }
}
