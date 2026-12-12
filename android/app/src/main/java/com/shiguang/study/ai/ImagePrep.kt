package com.shiguang.study.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.provider.OpenableColumns
import com.shiguang.study.util.ImageUtil
import com.shiguang.study.util.PdfUtil
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Turns local photos and PDF pages into the data URLs the vision model receives. */
object ImagePrep {

    const val MAX_EDGE = 2100
    const val MAX_DATA_URL_LENGTH = 2_100_000
    const val MAX_PHOTO_BYTES = 12L * 1024 * 1024
    const val MAX_PDF_BYTES = 30L * 1024 * 1024
    const val MAX_PDF_PAGES = 200
    const val MAX_PAGES_PER_RUN = 8
    const val MAX_BATCH = 12

    /** PDF.js caps the viewport at 2.2x; 1600 px covers an A4 page at that scale and prepare() still caps at 2100. */
    const val PDF_RENDER_WIDTH = 1600

    private const val QUALITY_HIGH = 85
    private const val QUALITY_LOW = 60
    private const val PDF_MAGIC = "%PDF-"
    private const val UNKNOWN_SIZE = -1L

    private val PHOTO_TYPES = setOf("image/jpeg", "image/png", "image/webp")
    private val PAGE_REGEX = Regex("""^(\d+)(?:\s*-\s*(\d+))?$""")

    /** Scales down, never up, paints on white and compresses to JPEG like `aiCanvasImage`. */
    fun prepare(source: Bitmap): String {
        if (source.width <= 0 || source.height <= 0) throw AiException("图片尺寸无效。")
        val scale = min(1f, min(MAX_EDGE.toFloat() / source.width, MAX_EDGE.toFloat() / source.height))
        val width = max(1, (source.width * scale).roundToInt())
        val height = max(1, (source.height * scale).roundToInt())
        val canvas = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(canvas).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, null, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        var data = ImageUtil.toDataUrl(ImageUtil.toJpeg(canvas, QUALITY_HIGH))
        if (data.length > MAX_DATA_URL_LENGTH) {
            data = ImageUtil.toDataUrl(ImageUtil.toJpeg(canvas, QUALITY_LOW))
        }
        canvas.recycle()
        if (data.length > MAX_DATA_URL_LENGTH) throw AiException("图片压缩后仍过大，请裁剪再上传。")
        return data
    }

    fun photoDataUrl(context: Context, uri: Uri): String {
        if (sizeOf(context, uri) > MAX_PHOTO_BYTES) throw AiException("照片超过 12 MB，请压缩后重试。")
        val type = context.contentResolver.getType(uri)
        if (type == null || type !in PHOTO_TYPES) {
            throw AiException("照片暂时支持 JPG、PNG、WebP；HEIC 请先转为 JPG。")
        }
        val bitmap = ImageUtil.decode(context, uri, MAX_EDGE) ?: throw AiException("图片损坏或无法读取。")
        return prepare(bitmap).also { bitmap.recycle() }
    }

    /** Copies the picked PDF into the cache after checking size, magic bytes, encryption and length. */
    fun pdfFile(context: Context, uri: Uri): File {
        if (sizeOf(context, uri) > MAX_PDF_BYTES) throw AiException("PDF 超过 30 MB，请拆分后上传。")
        if (!hasPdfMagic(context, uri)) throw AiException("文件不是有效的 PDF。")
        val file = PdfUtil.copyToCache(context, uri)
        val pages = try {
            PdfUtil.pageCount(file)
        } catch (encrypted: SecurityException) {
            file.delete()
            throw AiException("此 PDF 已加密，请先解密后上传。")
        } catch (unreadable: Exception) {
            file.delete()
            throw AiException("无法读取 PDF，文件可能损坏。")
        }
        if (pages > MAX_PDF_PAGES) {
            file.delete()
            throw AiException("PDF 超过 200 页，请先拆分。")
        }
        return file
    }

    /** [page] is 1-based, matching the page range the user types. */
    fun pageDataUrl(file: File, page: Int): String {
        val bitmap = PdfUtil.renderPage(file, page - 1, PDF_RENDER_WIDTH)
            ?: throw AiException("无法读取 PDF，文件可能损坏。")
        return prepare(bitmap).also { bitmap.recycle() }
    }

    fun parsePages(raw: String, max: Int): List<Int> {
        val pages = sortedSetOf<Int>()
        for (part in raw.replace('，', ',').split(',')) {
            val match = PAGE_REGEX.matchEntire(part.trim())
                ?: throw AiException("页码请写成 1-3,5 这样的格式。")
            val first = match.groupValues[1].toLongOrNull()
            val last = match.groupValues[2].ifEmpty { match.groupValues[1] }.toLongOrNull()
            if (first == null || last == null || first < 1 || last < first || last > max) {
                throw AiException("所选页码超出 PDF 范围。")
            }
            if (last - first > MAX_PAGES_PER_RUN - 1) throw AiException("一次最多选择 8 页。")
            for (page in first..last) pages.add(page.toInt())
        }
        if (pages.size > MAX_PAGES_PER_RUN) throw AiException("一次最多选择 8 页。")
        return pages.toList()
    }

    fun assertRoomForPages(current: Int, adding: Int) {
        if (current + adding > MAX_BATCH) throw AiException("本批最多 12 张 / 页，请减少所选页码。")
    }

    fun assertRoomForPhoto(current: Int) {
        if (current >= MAX_BATCH) throw AiException("本批最多 12 张 / 页，请先完成当前批次。")
    }

    private fun sizeOf(context: Context, uri: Uri): Long {
        val fromCursor = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
            }
        }.getOrNull()
        if (fromCursor != null) return fromCursor
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull() ?: UNKNOWN_SIZE
    }

    private fun hasPdfMagic(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val head = ByteArray(PDF_MAGIC.length)
            var read = 0
            while (read < head.size) {
                val count = input.read(head, read, head.size - read)
                if (count <= 0) break
                read += count
            }
            read == head.size && String(head, Charsets.US_ASCII) == PDF_MAGIC
        } ?: false
    }.getOrDefault(false)
}
