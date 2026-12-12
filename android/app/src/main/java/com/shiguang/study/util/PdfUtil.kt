package com.shiguang.study.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File

/**
 * Renders PDF pages locally with the framework [PdfRenderer]; nothing is uploaded
 * except the pages the user explicitly selects.
 */
object PdfUtil {

    private const val CACHE_DIR = "pdf"

    /** Copies a picked PDF into the cache because PdfRenderer needs a seekable file. */
    fun copyToCache(context: Context, uri: Uri): File {
        val dir = File(context.cacheDir, CACHE_DIR).apply { mkdirs() }
        val target = File.createTempFile("doc-", ".pdf", dir)
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalArgumentException("无法读取 PDF 文件")
        return target
    }

    fun pageCount(file: File): Int = open(file) { it.pageCount }

    /** Renders one page so that its width is about [widthPx] pixels. */
    fun renderPage(file: File, index: Int, widthPx: Int): Bitmap? = open(file) { renderer ->
        if (index !in 0 until renderer.pageCount) return@open null
        renderer.openPage(index).use { page ->
            val height = (widthPx.toLong() * page.height / page.width.coerceAtLeast(1))
                .toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(widthPx, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }
    }

    private fun <T> open(file: File, block: (PdfRenderer) -> T): T {
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return descriptor.use { PdfRenderer(it).use(block) }
    }
}
