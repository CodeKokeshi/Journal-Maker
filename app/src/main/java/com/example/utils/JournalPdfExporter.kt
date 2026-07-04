package com.example.utils

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.data.JournalEntry
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

object JournalPdfExporter {

    fun exportToPdf(context: Context, entries: List<JournalEntry>): File? {
        if (entries.isEmpty()) return null

        val pdfDocument = PdfDocument()
        
        // Letter size dimensions in PostScript points: 8.5" x 11" @ 72 dpi = 612 x 792
        val pageWidth = 612
        val pageHeight = 792
        val marginLeft = 54f
        val marginRight = 54f
        val marginTop = 54f
        val marginBottom = 54f
        val contentWidth = (pageWidth - marginLeft - marginRight).toInt()

        // Configure TextPaints with clean typography
        val monthPaint = TextPaint().apply {
            color = android.graphics.Color.BLACK
            textSize = 16f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }

        val dayHeaderPaint = TextPaint().apply {
            color = android.graphics.Color.BLACK
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val bodyPaint = TextPaint().apply {
            color = android.graphics.Color.rgb(40, 40, 40) // Off-black for better readability
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val pageNumberPaint = TextPaint().apply {
            color = android.graphics.Color.GRAY
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }

        // Group the already sorted-ascending chronological entries by Month Year
        val groupedEntries = entries.groupBy { it.getFormattedMonthYear() }

        var currentPageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create()
        var currentPage = pdfDocument.startPage(pageInfo)
        var canvas = currentPage.canvas
        var currentY = marginTop

        fun finishCurrentPage() {
            // Draw clean, unobtrusive page numbers centered at the footer
            val pageNumStr = "—  Page $currentPageNumber  —"
            canvas.drawText(pageNumStr, pageWidth / 2f, pageHeight - 36f, pageNumberPaint)
            pdfDocument.finishPage(currentPage)
        }

        fun startNewPage() {
            finishCurrentPage()
            currentPageNumber++
            pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create()
            currentPage = pdfDocument.startPage(pageInfo)
            canvas = currentPage.canvas
            currentY = marginTop
        }

        for ((monthYear, monthEntries) in groupedEntries) {
            // Measure Month Header (Centered and bolded)
            val monthLayout = StaticLayout.Builder.obtain(monthYear, 0, monthYear.length, monthPaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1.1f)
                .setIncludePad(true)
                .build()

            val monthHeight = monthLayout.height.toFloat()

            // If we are not at the top of a fresh page and the Month Header + spacing exceeds current room, start fresh
            if (currentY > marginTop && currentY + monthHeight + 30f > pageHeight - marginBottom) {
                startNewPage()
            }

            // Draw Month Header
            canvas.save()
            canvas.translate(marginLeft, currentY)
            monthLayout.draw(canvas)
            canvas.restore()
            
            currentY += monthHeight + 20f

            // Draw each entry within this month
            for (index in monthEntries.indices) {
                val entry = monthEntries[index]
                val dayIndex = index + 1
                val headerText = entry.getFormattedHeader(dayIndex)

                // Day Header Layout (Left-aligned, bolded)
                val dayHeaderLayout = StaticLayout.Builder.obtain(headerText, 0, headerText.length, dayHeaderPaint, contentWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, 1.1f)
                    .setIncludePad(true)
                    .build()

                val dayHeaderHeight = dayHeaderLayout.height.toFloat()

                // Entry content Body Layout (Left-aligned, regular)
                val bodyText = entry.content
                val bodyLayout = StaticLayout.Builder.obtain(bodyText, 0, bodyText.length, bodyPaint, contentWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, 1.2f)
                    .setIncludePad(true)
                    .build()

                // Ensure Day Header fits. If not, start new page
                if (currentY + dayHeaderHeight + 12f > pageHeight - marginBottom) {
                    startNewPage()
                }

                // Draw Day Header
                canvas.save()
                canvas.translate(marginLeft, currentY)
                dayHeaderLayout.draw(canvas)
                canvas.restore()
                
                currentY += dayHeaderHeight + 6f

                // Draw Body lines chronologically, wrapping across pages dynamically
                val lineCount = bodyLayout.lineCount
                for (i in 0 until lineCount) {
                    val lineStart = bodyLayout.getLineStart(i)
                    val lineEnd = bodyLayout.getLineEnd(i)
                    val lineText = bodyText.substring(lineStart, lineEnd)

                    val lineTop = bodyLayout.getLineTop(i)
                    val lineBottom = bodyLayout.getLineBottom(i)
                    val lineHeight = (lineBottom - lineTop).toFloat()

                    // If drawing the current line violates the bottom margin, wrap page
                    if (currentY + lineHeight > pageHeight - marginBottom) {
                        startNewPage()
                    }

                    val lineBaseline = bodyLayout.getLineBaseline(i)
                    val baselineOffset = (lineBaseline - lineTop).toFloat()
                    canvas.drawText(lineText, marginLeft, currentY + baselineOffset, bodyPaint)

                    currentY += lineHeight
                }

                currentY += 20f // Spacing between consecutive entries
            }
            
            currentY += 16f // Extra padding after completing a month section
        }

        // Close the final page
        finishCurrentPage()

        return try {
            val cacheFile = File(context.cacheDir, "Structured_Journal_Export.pdf")
            if (cacheFile.exists()) {
                cacheFile.delete()
            }
            val fos = FileOutputStream(cacheFile)
            pdfDocument.writeTo(fos)
            pdfDocument.close()
            fos.close()
            cacheFile
        } catch (e: Exception) {
            e.printStackTrace()
            pdfDocument.close()
            null
        }
    }
}
