package com.sigmamath.solver.core.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.model.MathGraphData
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.ui.components.formatMathForPlainText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object SolutionPdfExporter {

    /**
     * Suspends and generates the solution PDF on [Dispatchers.IO], then opens the Android Share Sheet on [Dispatchers.Main].
     */
    suspend fun exportAndSharePdfAsync(context: Context, solution: MathSolution, isHindi: Boolean) {
        val pdfFile = withContext(Dispatchers.IO) {
            try {
                generatePdfFile(context, solution, isHindi)
            } catch (e: Exception) {
                Logger.e("Failed to generate solution PDF", e, "SolutionPdfExporter")
                null
            }
        }
        withContext(Dispatchers.Main) {
            shareGeneratedPdfFile(context, pdfFile, solution, isHindi)
        }
    }

    private fun shareGeneratedPdfFile(
        context: Context,
        pdfFile: File?,
        solution: MathSolution,
        isHindi: Boolean
    ) {
        try {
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
                        if (isHindi) "यहाँ SigmaMath द्वारा हल किया गया गणितीय समाधान PDF प्रारूप में संलग्न है।"
                        else "Here is the step-by-step math solution exported from SigmaMath."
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
            Logger.e("Failed to share solution PDF", e, "SolutionPdfExporter")
            Toast.makeText(
                context,
                if (isHindi) "PDF एक्सपोर्ट करने में समस्या आई। कृपया पुनः प्रयास करें।"
                else "Unable to export PDF right now. Please try again.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    /**
     * Permanently deletes all cached exported PDF files from app private cache (`cacheDir/solutions`).
     */
    fun clearCachedPdfs(context: Context) {
        try {
            val outDir = File(context.cacheDir, "solutions")
            if (outDir.exists() && outDir.isDirectory) {
                outDir.listFiles()?.forEach { file ->
                    if (file.isFile) {
                        runCatching { file.delete() }
                    }
                }
            }
        } catch (e: Exception) {
            Logger.e("Failed to clear cached solution PDFs", e, "SolutionPdfExporter")
        }
    }

    /**
     * Formats and shares the solution as a clean WhatsApp/Messaging text card.
     */
    fun shareAsTextCard(context: Context, solution: MathSolution, isHindi: Boolean) {
        val sb = StringBuilder()
        sb.append("📐 *SigmaMath - ${if (isHindi) "गणित समाधान" else "Math Solution"}*\n")
        sb.append("━━━━━━━━━━━━━━━━━━━━━\n")
        sb.append("❓ *${if (isHindi) "प्रश्न" else "Problem"}:* `${formatMathForPlainText(solution.problem)}`\n")
        sb.append("💡 *${if (isHindi) "विधि" else "Method"}:* ${formatMathForPlainText(solution.approach)}\n")
        if (!solution.coreConcept.isNullOrBlank()) {
            sb.append("🧠 *${if (isHindi) "मुख्य अवधारणा" else "Core Concept"}:* ${formatMathForPlainText(solution.coreConcept)}\n")
        }
        if (!solution.formulaUsed.isNullOrBlank()) {
            sb.append("🔬 *${if (isHindi) "सूत्र" else "Formula"}:* `${formatMathForPlainText(solution.formulaUsed)}`\n")
        }
        sb.append("━━━━━━━━━━━━━━━━━━━━━\n")
        sb.append("📋 *${if (isHindi) "चरण-दर-चरण समाधान" else "Step-by-Step Solution"}:*\n\n")

        solution.steps.forEachIndexed { index, step ->
            sb.append("*${index + 1}. ${formatMathForPlainText(step.title)}*\n")
            val cleanExp = formatMathForPlainText(step.explanation)
            if (cleanExp.isNotBlank()) {
                sb.append("$cleanExp\n")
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
        if (!solution.proTip.isNullOrBlank()) {
            sb.append("⚡ *${if (isHindi) "प्रो-टिप" else "Pro-Tip"}:* ${formatMathForPlainText(solution.proTip)}\n")
        }
        if (!solution.commonMistakes.isNullOrBlank()) {
            sb.append("⚠️ *${if (isHindi) "सामान्य गलतियाँ" else "Common Traps"}:* ${formatMathForPlainText(solution.commonMistakes)}\n")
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

    /**
     * Wraps arbitrary prose AND long spaceless math strings cleanly into lines fitting `maxWidth`.
     */
    private fun wrapTextLines(text: String, maxWidth: Float, paint: Paint): List<String> {
        if (text.isBlank()) return emptyList()
        val lines = mutableListOf<String>()
        val paragraphs = text.split("\n")
        for (para in paragraphs) {
            if (para.isBlank()) {
                lines.add("")
                continue
            }
            val words = para.split(Regex("""\s+"""))
            var current = StringBuilder()
            for (w in words) {
                val candidate = if (current.isEmpty()) w else "${current} $w"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = StringBuilder(candidate)
                } else {
                    if (current.isNotEmpty()) {
                        lines.add(current.toString())
                        current = StringBuilder()
                    }
                    // If single token exceeds maxWidth (e.g. long spaceless polynomial), wrap by character
                    if (paint.measureText(w) > maxWidth) {
                        var start = 0
                        while (start < w.length) {
                            val count = paint.breakText(w, start, w.length, true, maxWidth, null).coerceAtLeast(1)
                            lines.add(w.substring(start, start + count))
                            start += count
                        }
                    } else {
                        current = StringBuilder(w)
                    }
                }
            }
            if (current.isNotEmpty()) {
                lines.add(current.toString())
            }
        }
        return lines
    }

    private fun drawLines(
        canvas: Canvas,
        lines: List<String>,
        x: Float,
        startY: Float,
        paint: Paint,
        lineSpacing: Float
    ): Float {
        var y = startY
        for (line in lines) {
            if (line.isNotEmpty()) {
                canvas.drawText(line, x, y, paint)
            }
            y += lineSpacing
        }
        return y
    }

    private fun generatePdfFile(context: Context, solution: MathSolution, isHindi: Boolean): File? {
        val pdfDoc = PdfDocument()
        try {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val contentWidth = pageWidth - (2 * margin)
        val bottomLimit = pageHeight - 58f

        var currentPageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create()
        var page = pdfDoc.startPage(pageInfo)
        var canvas = page.canvas

        val cleanProblem = formatMathForPlainText(solution.problem)
        val cleanAnswer = formatMathForPlainText(solution.finalAnswer)
        val cleanApproach = formatMathForPlainText(solution.approach)
        val cleanFormula = formatMathForPlainText(solution.formulaUsed)
        val cleanCoreConcept = formatMathForPlainText(solution.coreConcept)
        val cleanVerification = formatMathForPlainText(solution.verification)
        val cleanMistakes = formatMathForPlainText(solution.commonMistakes)
        val cleanProTip = formatMathForPlainText(solution.proTip)

        // Paints
        val paintTitle = Paint().apply {
            color = Color.rgb(30, 41, 59)
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val paintSubtitle = Paint().apply {
            color = Color.rgb(100, 116, 139)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            isAntiAlias = true
        }
        val paintHeaderBg = Paint().apply {
            color = Color.rgb(79, 70, 229)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val paintBoxBg = Paint().apply {
            color = Color.rgb(241, 245, 249)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val paintAnswerBg = Paint().apply {
            color = Color.rgb(224, 231, 255)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val paintVerifiedBg = Paint().apply {
            color = Color.rgb(236, 253, 245)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val paintTipBg = Paint().apply {
            color = Color.rgb(255, 251, 235)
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
            textSize = 10.5f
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
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val paintAnsText = Paint().apply {
            color = Color.rgb(67, 56, 202)
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val paintWhite = Paint().apply {
            color = Color.WHITE
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        fun drawFooter() {
            val fy = pageHeight - 28f
            canvas.drawLine(margin, fy - 12f, margin + contentWidth, fy - 12f, paintBorder)
            canvas.drawText(
                if (isHindi) "SigmaMath द्वारा तैयार • ऑफ़लाइन-फर्स्ट गणित सहायक"
                else "Generated by SigmaMath • Offline-First Math Assistant",
                margin,
                fy,
                paintSubtitle
            )
            canvas.drawText(
                "${if (isHindi) "पृष्ठ" else "Page"} $currentPageNumber",
                pageWidth - margin - 45f,
                fy,
                paintSubtitle
            )
        }

        var y = 30f
        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > bottomLimit) {
                drawFooter()
                pdfDoc.finishPage(page)
                currentPageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create()
                page = pdfDoc.startPage(pageInfo)
                canvas = page.canvas
                y = 36f
            }
        }

        fun drawTitledBox(
            label: String,
            bodyLines: List<String>,
            bgPaint: Paint,
            borderPaint: Paint,
            bodyPaint: Paint,
            lineSpacing: Float
        ) {
            val innerWidth = contentWidth - 24f
            val effectiveLines = if (bodyLines.isEmpty()) listOf("") else bodyLines
            val boxHeight = 26f + (effectiveLines.size * lineSpacing) + 8f
            ensureSpace(boxHeight + 8f)
            val rect = RectF(margin, y, margin + contentWidth, y + boxHeight)
            canvas.drawRoundRect(rect, 6f, 6f, bgPaint)
            canvas.drawRoundRect(rect, 6f, 6f, borderPaint)
            canvas.drawText(label, margin + 12f, y + 17f, paintSubtitle)
            drawLines(canvas, effectiveLines, margin + 12f, y + 34f, bodyPaint, lineSpacing)
            y += boxHeight + 10f
        }

        fun drawMathOrWrappedBox(
            label: String,
            rawExpression: String,
            plainFallback: String,
            bgPaint: Paint,
            borderPaint: Paint,
            bodyPaint: Paint,
            lineSpacing: Float
        ) {
            val innerWidth = contentWidth - 24f
            if (PdfMathRenderer.shouldRenderAs2DMath(rawExpression)) {
                val mathH = PdfMathRenderer.measureExpressionHeight(rawExpression, innerWidth, bodyPaint)
                val boxHeight = 24f + mathH + 14f
                ensureSpace(boxHeight + 8f)
                val rect = RectF(margin, y, margin + contentWidth, y + boxHeight)
                canvas.drawRoundRect(rect, 6f, 6f, bgPaint)
                canvas.drawRoundRect(rect, 6f, 6f, borderPaint)
                canvas.drawText(label, margin + 12f, y + 17f, paintSubtitle)
                PdfMathRenderer.drawExpressionInBox(canvas, rawExpression, margin + 12f, y + 25f, innerWidth, bodyPaint)
                y += boxHeight + 10f
            } else {
                val lines = wrapTextLines(plainFallback, innerWidth, bodyPaint)
                drawTitledBox(label, lines, bgPaint, borderPaint, bodyPaint, lineSpacing)
            }
        }

        // 1. Top Banner
        val headerRect = RectF(margin, y, margin + contentWidth, y + 52f)
        canvas.drawRoundRect(headerRect, 8f, 8f, paintHeaderBg)
        canvas.drawText("SigmaMath", margin + 16f, y + 25f, paintWhite)
        val paintSubWhite = Paint().apply {
            color = Color.rgb(224, 231, 255)
            textSize = 9f
            isAntiAlias = true
        }
        val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
        canvas.drawText(
            if (isHindi) "स्मार्ट गणित समाधान • $dateStr" else "Smart Math Solution • $dateStr",
            margin + 16f,
            y + 41f,
            paintSubWhite
        )
        y += 66f

        // 2. Dynamic Problem Statement Box (2D Vector Typeset when algebraic/calculus, wrapped for prose)
        drawMathOrWrappedBox(
            label = if (isHindi) "गणितीय प्रश्न (Problem Statement):" else "Problem Statement:",
            rawExpression = solution.problem,
            plainFallback = cleanProblem,
            bgPaint = paintBoxBg,
            borderPaint = paintBorder,
            bodyPaint = paintMath,
            lineSpacing = 15f
        )

        // 3. Dynamic Final Answer Banner (2D Vector Typeset)
        val ansBorder = Paint(paintBorder).apply {
            color = Color.rgb(99, 102, 241)
            strokeWidth = 1.5f
        }
        drawMathOrWrappedBox(
            label = if (isHindi) "अंतिम उत्तर (Final Answer):" else "Final Answer:",
            rawExpression = solution.finalAnswer,
            plainFallback = cleanAnswer,
            bgPaint = paintAnswerBg,
            borderPaint = ansBorder,
            bodyPaint = paintAnsText,
            lineSpacing = 17f
        )

        // 4. Core Concept Box (if available)
        if (cleanCoreConcept.isNotBlank()) {
            val conceptLines = wrapTextLines(cleanCoreConcept, contentWidth - 24f, paintText)
            drawTitledBox(
                label = if (isHindi) "मुख्य अवधारणा (Core Concept):" else "Core Concept:",
                bodyLines = conceptLines,
                bgPaint = paintTipBg,
                borderPaint = paintBorder,
                bodyPaint = paintText,
                lineSpacing = 14f
            )
        }

        // 5. Method & Formula
        val methodLines = wrapTextLines("${if (isHindi) "विधि (Method)" else "Method"}: $cleanApproach", contentWidth, paintBold)
        ensureSpace(methodLines.size * 15f + 10f)
        y = drawLines(canvas, methodLines, margin, y, paintBold, 15f) + 2f

        if (!solution.formulaUsed.isNullOrBlank()) {
            val rawFormula = solution.formulaUsed
            if (PdfMathRenderer.shouldRenderAs2DMath(rawFormula)) {
                val formulaH = PdfMathRenderer.measureExpressionHeight(rawFormula, contentWidth - 24f, paintMath)
                ensureSpace(formulaH + 28f)
                canvas.drawText(if (isHindi) "प्रयुक्त सूत्र (Formula):" else "Formula Used:", margin, y, paintSubtitle)
                y += 6f
                PdfMathRenderer.drawExpressionInBox(canvas, rawFormula, margin + 8f, y, contentWidth - 16f, paintMath)
                y += formulaH + 10f
            } else {
                val formulaLines = wrapTextLines("${if (isHindi) "सूत्र (Formula)" else "Formula"}: $cleanFormula", contentWidth, paintText)
                ensureSpace(formulaLines.size * 14f + 10f)
                y = drawLines(canvas, formulaLines, margin, y, paintText, 14f) + 4f
            }
        }

        canvas.drawLine(margin, y, margin + contentWidth, y, paintBorder)
        y += 16f

        // 6. Steps Section
        ensureSpace(36f)
        canvas.drawText(
            if (isHindi) "चरण-दर-चरण व्याख्या (Step-by-Step Explanation):" else "Step-by-Step Explanation:",
            margin,
            y,
            paintTitle
        )
        y += 18f

        for ((index, step) in solution.steps.withIndex()) {
            val stepTitleClean = formatMathForPlainText(step.title)
            val stepExpClean = formatMathForPlainText(step.explanation)
            val stepExprRaw = step.expression.trim()
            val stepExprClean = formatMathForPlainText(stepExprRaw)

            val titleLines = wrapTextLines("${index + 1}. $stepTitleClean", contentWidth - 8f, paintBold)
            val expLines = if (stepExpClean.isNotBlank()) wrapTextLines(stepExpClean, contentWidth - 18f, paintText) else emptyList()
            val hasStepExpr = stepExprClean.isNotBlank() && stepExprClean != cleanProblem
            val use2DMathExpr = hasStepExpr && PdfMathRenderer.shouldRenderAs2DMath(stepExprRaw)
            val exprLines = if (hasStepExpr && !use2DMathExpr) {
                wrapTextLines(stepExprClean, contentWidth - 36f, paintMath)
            } else emptyList()
            val mathExprH = if (use2DMathExpr) {
                PdfMathRenderer.measureExpressionHeight(stepExprRaw, contentWidth - 40f, paintMath)
            } else 0f

            val exprBlockH = when {
                use2DMathExpr -> mathExprH + 16f
                exprLines.isNotEmpty() -> exprLines.size * 15f + 10f
                else -> 0f
            }
            val neededH = titleLines.size * 15f + expLines.size * 14f +
                    (if (exprBlockH > 0f) exprBlockH + 8f else 6f) + 8f
            ensureSpace(neededH.coerceAtMost(bottomLimit - 60f))

            y = drawLines(canvas, titleLines, margin + 4f, y, paintBold, 15f)
            if (expLines.isNotEmpty()) {
                y = drawLines(canvas, expLines, margin + 12f, y, paintText, 14f) + 2f
            }
            if (use2DMathExpr) {
                val exprRect = RectF(margin + 12f, y, margin + contentWidth - 12f, y + exprBlockH)
                canvas.drawRoundRect(exprRect, 4f, 4f, paintBoxBg)
                canvas.drawRoundRect(exprRect, 4f, 4f, paintBorder)
                PdfMathRenderer.drawExpressionInBox(canvas, stepExprRaw, margin + 20f, y + 8f, contentWidth - 40f, paintMath)
                y += exprBlockH + 8f
            } else if (exprLines.isNotEmpty()) {
                val exprRect = RectF(margin + 12f, y, margin + contentWidth - 12f, y + exprBlockH)
                canvas.drawRoundRect(exprRect, 4f, 4f, paintBoxBg)
                canvas.drawRoundRect(exprRect, 4f, 4f, paintBorder)
                drawLines(canvas, exprLines, margin + 20f, y + 15f, paintMath, 15f)
                y += exprBlockH + 8f
            } else {
                y += 6f
            }
        }

        // 7. 2D Function Vector Graph (if available)
        solution.graphData?.let { gd ->
            val graphBlockHeight = 190f
            ensureSpace(graphBlockHeight + 16f)
            drawPdfFunctionGraph(canvas, gd, margin, y, contentWidth, 165f, isHindi, paintTitle, paintSubtitle, paintBorder)
            y += 180f
        }

        // 8. Verification Box
        if (cleanVerification.isNotBlank()) {
            val verLines = wrapTextLines(cleanVerification, contentWidth - 24f, paintText)
            val verBorder = Paint(paintBorder).apply { color = Color.rgb(16, 185, 129) }
            drawTitledBox(
                label = if (isHindi) "सत्यापन (Verification):" else "Verification:",
                bodyLines = verLines,
                bgPaint = paintVerifiedBg,
                borderPaint = verBorder,
                bodyPaint = paintText,
                lineSpacing = 14f
            )
        }

        // 9. Pro-Tip & Common Mistakes
        if (cleanProTip.isNotBlank()) {
            val tipLines = wrapTextLines(cleanProTip, contentWidth - 24f, paintText)
            drawTitledBox(
                label = if (isHindi) "परीक्षा प्रो-टिप (Pro-Tip):" else "Exam Pro-Tip:",
                bodyLines = tipLines,
                bgPaint = paintTipBg,
                borderPaint = paintBorder,
                bodyPaint = paintText,
                lineSpacing = 14f
            )
        }

        if (cleanMistakes.isNotBlank()) {
            val errLines = wrapTextLines(cleanMistakes, contentWidth - 24f, paintText)
            drawTitledBox(
                label = if (isHindi) "सामान्य गलतियाँ (Common Mistakes):" else "Common Traps to Avoid:",
                bodyLines = errLines,
                bgPaint = paintBoxBg,
                borderPaint = paintBorder,
                bodyPaint = paintText,
                lineSpacing = 14f
            )
        }

        drawFooter()
        pdfDoc.finishPage(page)

        val outDir = File(context.cacheDir, "solutions")
        if (!outDir.exists()) outDir.mkdirs()
        // Auto-prune older cached solution PDFs so exported files never accumulate indefinitely
        outDir.listFiles()?.forEach { oldFile ->
            if (oldFile.isFile && oldFile.name.endsWith(".pdf")) {
                runCatching { oldFile.delete() }
            }
        }
        val file = File(outDir, "sigmamath_solution_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { outStream ->
            pdfDoc.writeTo(outStream)
        }
        return file
        } finally {
            runCatching { pdfDoc.close() }
        }
    }

    private fun drawPdfFunctionGraph(
        canvas: Canvas,
        gd: MathGraphData,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        isHindi: Boolean,
        paintTitle: Paint,
        paintSubtitle: Paint,
        paintBorder: Paint
    ) {
        canvas.drawText(
            if (isHindi) "2D फलन ग्राफ़: ${gd.functionExpression}" else "2D Function Graph: ${gd.functionExpression}",
            left,
            top + 12f,
            paintTitle
        )
        val plotTop = top + 20f
        val plotHeight = height - 24f
        val plotRect = RectF(left, plotTop, left + width, plotTop + plotHeight)

        val bg = Paint().apply {
            color = Color.rgb(248, 250, 252)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(plotRect, 6f, 6f, bg)
        canvas.drawRoundRect(plotRect, 6f, 6f, paintBorder)

        val xMin = min(-4.0, gd.domainMin)
        val xMax = max(4.0, gd.domainMax)
        val spanX = max(4.0, xMax - xMin)

        // Auto Y scale
        val ySamples = mutableListOf<Double>()
        for (i in 0..80) {
            val x = xMin + (spanX * i) / 80.0
            val yVal = SmartMathEngine.evaluateFunctionAt(gd.functionExpression, x)
            if (!yVal.isNaN() && !yVal.isInfinite() && abs(yVal) < 1e3) {
                ySamples.add(abs(yVal))
            }
        }
        val sorted = ySamples.sorted()
        val p85 = if (sorted.isNotEmpty()) sorted[(sorted.size * 0.85).toInt().coerceAtMost(sorted.lastIndex)] else 6.0
        val yHalf = max(2.0, min(50.0, p85 * 1.35))

        val centerX = left + width / 2f
        val centerY = plotTop + plotHeight / 2f
        val xMid = (xMin + xMax) / 2.0
        val scaleX = width / spanX.toFloat()
        val scaleY = (plotHeight / 2f) / yHalf.toFloat()

        // Axes
        val axisPaint = Paint().apply {
            color = Color.rgb(148, 163, 184)
            strokeWidth = 1.2f
        }
        val originPx = left + ((0.0 - xMin) * scaleX).toFloat()
        if (originPx in left..(left + width)) {
            canvas.drawLine(originPx, plotTop, originPx, plotTop + plotHeight, axisPaint)
        }
        canvas.drawLine(left, centerY, left + width, centerY, axisPaint)

        // Curve with asymptote breaks
        val curvePaint = Paint().apply {
            color = Color.rgb(79, 70, 229)
            style = Paint.Style.STROKE
            strokeWidth = 2f
            isAntiAlias = true
        }
        val path = Path()
        var first = true
        var prevPy = Float.NaN
        val steps = 160
        for (i in 0..steps) {
            val ratio = i.toDouble() / steps
            val mx = xMin + ratio * spanX
            val my = SmartMathEngine.evaluateFunctionAt(gd.functionExpression, mx)
            val px = left + (ratio * width).toFloat()
            if (!my.isNaN() && !my.isInfinite()) {
                val py = centerY - (my.toFloat() * scaleY)
                val jump = !prevPy.isNaN() && abs(py - prevPy) > plotHeight * 0.75f
                if (py in (plotTop - 10f)..(plotTop + plotHeight + 10f) && !jump) {
                    if (first) {
                        path.moveTo(px, py)
                        first = false
                    } else {
                        path.lineTo(px, py)
                    }
                    prevPy = py
                } else {
                    first = true
                    prevPy = Float.NaN
                }
            } else {
                first = true
                prevPy = Float.NaN
            }
        }
        canvas.save()
        canvas.clipRect(plotRect)
        canvas.drawPath(path, curvePaint)

        // Plot roots & vertex markers
        val dotPaint = Paint().apply {
            color = Color.rgb(16, 185, 129)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        gd.roots.forEach { r ->
            val rx = left + ((r - xMin) * scaleX).toFloat()
            if (rx in left..(left + width)) {
                canvas.drawCircle(rx, centerY, 3.5f, dotPaint)
            }
        }
        gd.vertex?.let { (vx, vy) ->
            val rx = left + ((vx - xMin) * scaleX).toFloat()
            val ry = centerY - vy.toFloat() * scaleY
            val vertexPaint = Paint().apply {
                color = Color.rgb(245, 158, 11)
                style = Paint.Style.FILL
                isAntiAlias = true
            }
            if (rx in left..(left + width) && ry in plotTop..(plotTop + plotHeight)) {
                canvas.drawCircle(rx, ry, 3.5f, vertexPaint)
            }
        }
        canvas.restore()

        val boundsText = String.format(
            Locale.US,
            "x ∈ [%.1f, %.1f], y ∈ [%.1f, %.1f]  |  xMid=%.1f",
            xMin, xMax, -yHalf, yHalf, xMid
        )
        canvas.drawText(boundsText, left + 6f, plotTop + plotHeight - 4f, paintSubtitle)
    }
}
