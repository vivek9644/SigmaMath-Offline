package com.sigmamath.solver.core.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.content.FileProvider
import com.sigmamath.solver.data.model.MathSolution
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import com.sigmamath.solver.ui.components.formatMathForPlainText

object SolutionPdfExporter {

    /**
     * Generates a PDF of the solution and launches the Android Share Sheet.
     */
    fun exportAndSharePdf(context: Context, solution: MathSolution, isHindi: Boolean) {
        try {
            val pdfFile = generatePdfFile(context, solution, isHindi)
            if (pdfFile != null && pdfFile.exists()) {
                val uri: Uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    pdfFile
                )

                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "SigmaMath Solution: ${formatMathForPlainText(solution.problem)}")
                    putExtra(
                        Intent.EXTRA_TEXT,
                        if (isHindi) "यहाँ SigmaMath Offline द्वारा हल किया गया गणितीय समाधान PDF प्रारूप में संलग्न है।"
                        else "Here is the step-by-step math solution exported from SigmaMath Offline."
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                val chooser = Intent.createChooser(
                    shareIntent,
                    if (isHindi) "समाधान PDF शेयर करें" else "Share Solution PDF"
                )
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(chooser)
            } else {
                Toast.makeText(
                    context,
                    if (isHindi) "PDF जनरेट करने में असमर्थ" else "Failed to generate PDF",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Formats and shares the solution as a clean WhatsApp/Messaging text card.
     */
    fun shareAsTextCard(context: Context, solution: MathSolution, isHindi: Boolean) {
        val sb = StringBuilder()
        sb.append("📐 *SigmaMath Offline - ${if (isHindi) "गणित समाधान" else "Math Solution"}*\n")
        sb.append("━━━━━━━━━━━━━━━━━━━━━\n")
        sb.append("❓ *${if (isHindi) "प्रश्न" else "Problem"}:* `${formatMathForPlainText(solution.problem)}`\n")
        sb.append("💡 *${if (isHindi) "विधि" else "Method"}:* ${formatMathForPlainText(solution.approach)}\n")
        if (!solution.formulaUsed.isNullOrBlank()) {
            sb.append("🔬 *${if (isHindi) "सूत्र" else "Formula"}:* `${formatMathForPlainText(solution.formulaUsed)}`\n")
        }
        sb.append("━━━━━━━━━━━━━━━━━━━━━\n")
        sb.append("📋 *${if (isHindi) "चरण-दर-चरण समाधान" else "Step-by-Step Solution"}:*\n\n")

        solution.steps.forEachIndexed { index, step ->
            sb.append("*${index + 1}. ${formatMathForPlainText(step.title)}*\n")
            val cleanExp = formatMathForPlainText(step.explanation)
            if (cleanExp.isNotBlank()) {
                sb.append("${cleanExp}\n")
            }
            if (step.expression.isNotBlank() && step.expression != solution.problem) {
                sb.append("👉 `${formatMathForPlainText(step.expression)}`\n")
            }
            sb.append("\n")
        }

        sb.append("━━━━━━━━━━━━━━━━━━━━━\n")
        sb.append("✅ *${if (isHindi) "अंतिम उत्तर" else "Final Answer"}:* *${formatMathForPlainText(solution.finalAnswer)}*\n")
        if (!solution.verification.isNullOrBlank()) {
            sb.append("🎯 *${if (isHindi) "सत्यापन" else "Verification"}:* ${formatMathForPlainText(solution.verification)}\n")
        }
        sb.append("━━━━━━━━━━━━━━━━━━━━━\n")
        sb.append("📱 _SigmaMath Android App_")

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_TEXT, sb.toString())
            type = "text/plain"
        }
        val chooser = Intent.createChooser(
            sendIntent,
            if (isHindi) "समाधान कार्ड शेयर करें" else "Share Solution Card"
        )
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        paint: Paint,
        lineSpacing: Float = 14f
    ): Float {
        var y = startY
        val words = text.split(" ")
        var line = ""
        for (w in words) {
            val testLine = if (line.isEmpty()) w else "$line $w"
            if (paint.measureText(testLine) > maxWidth) {
                canvas.drawText(line, x, y, paint)
                y += lineSpacing
                line = w
            } else {
                line = testLine
            }
        }
        if (line.isNotEmpty()) {
            canvas.drawText(line, x, y, paint)
            y += lineSpacing
        }
        return y
    }

    private fun generatePdfFile(context: Context, solution: MathSolution, isHindi: Boolean): File? {
        val pdfDoc = PdfDocument()
        val pageWidth = 595 // Standard A4 width in points (72 dpi)
        val pageHeight = 842 // Standard A4 height in points

        var currentPageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create()
        var page = pdfDoc.startPage(pageInfo)
        var canvas = page.canvas

        // Clean math text variables
        val cleanProblem = formatMathForPlainText(solution.problem)
        val cleanAnswer = formatMathForPlainText(solution.finalAnswer)
        val cleanApproach = formatMathForPlainText(solution.approach)
        val cleanFormula = formatMathForPlainText(solution.formulaUsed)

        // Paints
        val paintTitle = Paint().apply {
            color = Color.rgb(30, 41, 59)
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        val paintSubtitle = Paint().apply {
            color = Color.rgb(100, 116, 139)
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            isAntiAlias = true
        }

        val paintHeaderBg = Paint().apply {
            color = Color.rgb(79, 70, 229) // Indigo primary
            style = Paint.Style.FILL
            isAntiAlias = true
        }

        val paintBoxBg = Paint().apply {
            color = Color.rgb(241, 245, 249) // Light slate
            style = Paint.Style.FILL
            isAntiAlias = true
        }

        val paintAnswerBg = Paint().apply {
            color = Color.rgb(224, 231, 255) // Light indigo
            style = Paint.Style.FILL
            isAntiAlias = true
        }

        val paintBorder = Paint().apply {
            color = Color.rgb(203, 213, 225)
            style = Paint.Style.STROKE
            strokeWidth = 1f
            isAntiAlias = true
        }

        val paintText = Paint().apply {
            color = Color.rgb(15, 23, 42)
            textSize = 11f
            typeface = Typeface.DEFAULT
            isAntiAlias = true
        }

        val paintBold = Paint().apply {
            color = Color.rgb(15, 23, 42)
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        val paintMath = Paint().apply {
            color = Color.rgb(67, 56, 202)
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        val paintWhite = Paint().apply {
            color = Color.WHITE
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        var y = 30f
        val margin = 36f
        val contentWidth = pageWidth - (2 * margin)

        // 1. Top Banner
        val headerRect = RectF(margin, y, margin + contentWidth, y + 54f)
        canvas.drawRoundRect(headerRect, 8f, 8f, paintHeaderBg)

        canvas.drawText("SigmaMath Offline", margin + 16f, y + 26f, paintWhite)
        val paintSubWhite = Paint().apply {
            color = Color.rgb(224, 231, 255)
            textSize = 9f
            isAntiAlias = true
        }
        val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
        canvas.drawText(
            if (isHindi) "स्मार्ट गणित समाधान • $dateStr" else "Smart Math Solution • $dateStr",
            margin + 16f,
            y + 42f,
            paintSubWhite
        )

        y += 70f

        // 2. Problem Statement Box
        val probRect = RectF(margin, y, margin + contentWidth, y + 50f)
        canvas.drawRoundRect(probRect, 6f, 6f, paintBoxBg)
        canvas.drawRoundRect(probRect, 6f, 6f, paintBorder)

        canvas.drawText(if (isHindi) "गणितीय प्रश्न (Problem Statement):" else "Problem Statement:", margin + 12f, y + 18f, paintSubtitle)
        canvas.drawText(cleanProblem, margin + 12f, y + 38f, paintMath)

        y += 62f

        // 3. Final Answer Banner
        val ansRect = RectF(margin, y, margin + contentWidth, y + 46f)
        canvas.drawRoundRect(ansRect, 6f, 6f, paintAnswerBg)
        val paintAnsBorder = Paint().apply {
            color = Color.rgb(99, 102, 241)
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            isAntiAlias = true
        }
        canvas.drawRoundRect(ansRect, 6f, 6f, paintAnsBorder)

        canvas.drawText(if (isHindi) "अंतिम उत्तर (Final Answer):" else "Final Answer:", margin + 12f, y + 16f, paintSubtitle)
        val paintAnsText = Paint().apply {
            color = Color.rgb(67, 56, 202)
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        canvas.drawText(cleanAnswer, margin + 12f, y + 36f, paintAnsText)

        y += 58f

        // 4. Method & Formula Info with word wrapping
        y = drawWrappedText(
            canvas,
            "${if (isHindi) "विधि (Method)" else "Method"}: $cleanApproach",
            margin,
            y,
            contentWidth,
            paintBold,
            16f
        )
        y += 4f
        if (cleanFormula.isNotBlank()) {
            y = drawWrappedText(
                canvas,
                "${if (isHindi) "सूत्र (Formula)" else "Formula"}: $cleanFormula",
                margin,
                y,
                contentWidth,
                paintText,
                16f
            )
            y += 4f
        }

        y += 6f
        canvas.drawLine(margin, y, margin + contentWidth, y, paintBorder)
        y += 18f

        // 5. Steps Section
        canvas.drawText(if (isHindi) "चरण-दर-चरण व्याख्या (Step-by-Step Explanation):" else "Step-by-Step Explanation:", margin, y, paintTitle)
        y += 20f

        for ((index, step) in solution.steps.withIndex()) {
            val stepTitleClean = formatMathForPlainText(step.title)
            val stepExpClean = formatMathForPlainText(step.explanation)
            val stepExprClean = formatMathForPlainText(step.expression)

            // Check page overflow
            if (y > pageHeight - 100f) {
                pdfDoc.finishPage(page)
                currentPageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create()
                page = pdfDoc.startPage(pageInfo)
                canvas = page.canvas
                y = 40f
            }

            // Step Header
            y = drawWrappedText(
                canvas,
                "${index + 1}. $stepTitleClean",
                margin + 4f,
                y,
                contentWidth - 8f,
                paintBold,
                16f
            )

            // Explanation wrapping
            if (stepExpClean.isNotBlank()) {
                y = drawWrappedText(
                    canvas,
                    stepExpClean,
                    margin + 12f,
                    y,
                    contentWidth - 16f,
                    paintText,
                    14f
                )
                y += 4f
            }

            // Expression
            if (stepExprClean.isNotBlank() && stepExprClean != cleanProblem) {
                val exprRect = RectF(margin + 12f, y - 2f, margin + contentWidth - 12f, y + 20f)
                canvas.drawRoundRect(exprRect, 4f, 4f, paintBoxBg)
                canvas.drawText(stepExprClean, margin + 20f, y + 14f, paintMath)
                y += 28f
            } else {
                y += 8f
            }
        }

        // Footer
        if (y < pageHeight - 50f) {
            y = pageHeight - 40f
            canvas.drawLine(margin, y - 10f, margin + contentWidth, y - 10f, paintBorder)
            canvas.drawText(
                if (isHindi) "SigmaMath Offline द्वारा तैयार • 100% ऑफ़लाइन गणित सहायक"
                else "Generated by SigmaMath Offline • 100% Offline Math Assistant",
                margin,
                y,
                paintSubtitle
            )
        }

        pdfDoc.finishPage(page)

        // Save file to cache
        val outDir = File(context.cacheDir, "solutions")
        if (!outDir.exists()) outDir.mkdirs()
        val file = File(outDir, "sigmamath_solution_${System.currentTimeMillis()}.pdf")
        val outStream = FileOutputStream(file)
        pdfDoc.writeTo(outStream)
        outStream.close()
        pdfDoc.close()

        return file
    }
}
