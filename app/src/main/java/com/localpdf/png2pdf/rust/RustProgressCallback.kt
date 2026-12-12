package com.localpdf.png2pdf.rust

interface RustProgressCallback {
    fun onProgress(current: Int, total: Int, fileName: String)
    fun onLog(level: String, message: String)
    fun isCancelled(): Boolean
}
