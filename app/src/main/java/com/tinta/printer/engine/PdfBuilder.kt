package com.tinta.printer.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import java.io.ByteArrayOutputStream

/** Builds simple PDFs that the printer accepts over IPP or port 9100. */
object PdfBuilder {

    enum class PageSize(val wPt: Int, val hPt: Int) {
        A4(595, 842),
        LETTER(612, 792),
        A5(420, 595),
    }

    /**
     * One image per page, centered, aspect-fit, white background.
     * Images are downsampled to at most 2200 px so memory stays low.
     * Returns an empty array when no image could be read.
     */
    fun imagesToPdf(
        context: Context,
        uris: List<Uri>,
        page: PageSize = PageSize.A4,
        marginMm: Float = 10f,
        title: String? = null,
    ): ByteArray {
        if (uris.isEmpty()) return ByteArray(0)
        val document = PdfDocument()
        val margin = marginMm * 72f / 25.4f
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        try {
            var pageNumber = 0
            for (uri in uris) {
                val bitmap = decode(context, uri) ?: continue
                pageNumber++
                val info = PdfDocument.PageInfo.Builder(page.wPt, page.hPt, pageNumber).create()
                val pdfPage = document.startPage(info)
                val canvas = pdfPage.canvas
                canvas.drawColor(Color.WHITE)
                drawFitted(canvas, bitmap, page, margin, paint)
                document.finishPage(pdfPage)
                bitmap.recycle()
            }
            if (pageNumber == 0) return ByteArray(0)
            val out = ByteArrayOutputStream()
            document.writeTo(out)
            return out.toByteArray()
        } catch (_: Throwable) {
            return ByteArray(0)
        } finally {
            try {
                document.close()
            } catch (_: Throwable) {
                // ignore
            }
        }
    }

    /** Plain text on A4-ish pages, word wrapped, with page numbers. */
    fun textToPdf(
        text: String,
        page: PageSize = PageSize.A4,
        title: String? = null,
    ): ByteArray {
        if (text.isBlank()) return ByteArray(0)
        val document = PdfDocument()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 11f
            color = Color.BLACK
            typeface = Typeface.SERIF
        }
        val margin = 14f * 72f / 25.4f
        val lineHeight = 15.5f
        val lines = wrap(text, paint, page.wPt - 2 * margin)
        val linesPerPage = ((page.hPt - 2 * margin - 18f) / lineHeight).toInt().coerceAtLeast(1)
        val pageCount = (lines.size + linesPerPage - 1) / linesPerPage
        try {
            var start = 0
            var number = 1
            while (start < lines.size) {
                val info = PdfDocument.PageInfo.Builder(page.wPt, page.hPt, number).create()
                val pdfPage = document.startPage(info)
                val canvas = pdfPage.canvas
                canvas.drawColor(Color.WHITE)
                var y = margin + 10f
                val end = minOf(lines.size, start + linesPerPage)
                for (index in start until end) {
                    canvas.drawText(lines[index], margin, y, paint)
                    y += lineHeight
                }
                val footer = "$number / ${pageCount.coerceAtLeast(1)}"
                canvas.drawText(
                    footer,
                    page.wPt / 2f - paint.measureText(footer) / 2f,
                    page.hPt - margin / 2f,
                    paint,
                )
                document.finishPage(pdfPage)
                start = end
                number++
            }
            val out = ByteArrayOutputStream()
            document.writeTo(out)
            return out.toByteArray()
        } catch (_: Throwable) {
            return ByteArray(0)
        } finally {
            try {
                document.close()
            } catch (_: Throwable) {
                // ignore
            }
        }
    }

    private fun drawFitted(canvas: Canvas, bitmap: Bitmap, page: PageSize, margin: Float, paint: Paint) {
        val availableWidth = page.wPt - 2 * margin
        val availableHeight = page.hPt - 2 * margin
        val scale = minOf(
            availableWidth / bitmap.width.toFloat(),
            availableHeight / bitmap.height.toFloat(),
        )
        val width = bitmap.width * scale
        val height = bitmap.height * scale
        val left = (page.wPt - width) / 2f
        val top = (page.hPt - height) / 2f
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + width, top + height), paint)
    }

    private fun decode(context: Context, uri: Uri): Bitmap? {
        return try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2200) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        } catch (_: Throwable) {
            null
        }
    }

    private fun wrap(text: String, paint: Paint, maxWidth: Float): List<String> {
        val result = ArrayList<String>()
        for (paragraph in text.split('\n')) {
            if (paragraph.isBlank()) {
                result.add("")
                continue
            }
            var line = StringBuilder()
            for (word in paragraph.split(' ')) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    line = StringBuilder(candidate)
                    continue
                }
                if (line.isNotEmpty()) result.add(line.toString())
                if (paint.measureText(word) <= maxWidth) {
                    line = StringBuilder(word)
                    continue
                }
                var rest = word
                while (rest.isNotEmpty() && paint.measureText(rest) > maxWidth) {
                    var cut = rest.length
                    while (cut > 1 && paint.measureText(rest.substring(0, cut)) > maxWidth) cut--
                    result.add(rest.substring(0, cut))
                    rest = rest.substring(cut)
                }
                line = StringBuilder(rest)
            }
            if (line.isNotEmpty()) result.add(line.toString())
        }
        return result
    }
}
