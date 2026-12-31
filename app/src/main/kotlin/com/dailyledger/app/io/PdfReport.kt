package com.dailyledger.app.io

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream

/** A4 pages of label and value lines. The system fonts shape Bangla text correctly. */
object PdfReport {
    fun write(out: OutputStream, title: String, subtitle: String, rows: List<Pair<String, String>>) {
        val pdf = PdfDocument()
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f }
        val heading = Paint(text).apply { textSize = 18f; typeface = Typeface.DEFAULT_BOLD }
        val pages = rows.chunked(40).ifEmpty { listOf(emptyList()) }
        pages.forEachIndexed { index, chunk ->
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
            val canvas = page.canvas
            canvas.drawText(title, 40f, 50f, heading)
            canvas.drawText(subtitle, 40f, 70f, text)
            var y = 100f
            chunk.forEach { (label, value) ->
                val valueWidth = text.measureText(value)
                val room = 505f - valueWidth
                val shown = label.take(text.breakText(label, true, room, null))
                canvas.drawText(shown, 40f, y, text)
                canvas.drawText(value, 555f - valueWidth, y, text)
                y += 18f
            }
            canvas.drawText("${index + 1} / ${pages.size}", 280f, 820f, text)
            pdf.finishPage(page)
        }
        pdf.writeTo(out)
        pdf.close()
    }
}
