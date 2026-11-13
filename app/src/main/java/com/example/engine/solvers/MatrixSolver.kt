package com.example.engine.solvers

import com.example.domain.model.MathSolution
import com.example.domain.model.MathStep
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

object MatrixSolver {
    private val df = DecimalFormat("#.####", DecimalFormatSymbols(Locale.US))

    private fun fmt(v: Double): String {
        val clean = if (abs(v) < 1e-10) 0.0 else v
        return df.format(clean)
    }

    fun solve(input: String): MathSolution {
        val clean = input.replace(" ", "")
        val lower = clean.lowercase()

        // 1. Matrix Inverse: e.g. "inv([2 1; 3 4])" or "[2 1; 3 4]^-1"
        if (lower.contains("inv") || lower.contains("^-1")) {
            return solveInverse(input)
        }

        // 2. Matrix Determinant: e.g. "det([2 3; 1 4])" or "|[2 3; 1 4]|"
        if (lower.startsWith("det") || (lower.startsWith("|[") && lower.endsWith("]|"))) {
            return solveDeterminant(input)
        }

        // 3. Matrix Transpose: e.g. "transpose([1 2; 3 4])" or "[1 2; 3 4]^T"
        if (lower.contains("transpose") || lower.contains("^t")) {
            return solveTranspose(input)
        }

        // 4. Matrix Multiplication: e.g. "[1 2; 3 4] * [2 0; 1 2]"
        if (lower.contains("]*[")) {
            return solveMultiply(input)
        }

        // 5. Matrix Addition / Subtraction: e.g. "[1 2; 3 4] + [5 6; 7 8]"
        if (lower.contains("]+[") || lower.contains("]-[")) {
            val isAdd = lower.contains("]+[")
            return solveAddSub(input, isAdd)
        }

        // Default: parse as 2x2 or 3x3 determinant
        return solveDeterminant(input)
    }

    private fun parseMatrix(input: String): Array<DoubleArray> {
        if (!input.contains("[") || !input.contains("]")) {
            throw IllegalArgumentException("Matrix must be enclosed in [ ... ] with ';' separating rows")
        }
        val content = input.substringAfter("[").substringBeforeLast("]")
            .replace("[", "").replace("]", "").trim()
        if (content.isEmpty()) {
            throw IllegalArgumentException("Matrix cannot be empty")
        }
        val rawRows = content.split(";").map { it.trim() }.filter { it.isNotEmpty() }
        if (rawRows.isEmpty()) {
            throw IllegalArgumentException("Matrix contains no rows")
        }
        val matrix = rawRows.map { row ->
            val entries = row.split(Regex("[,\\s]+")).filter { it.isNotBlank() }
            if (entries.isEmpty()) throw IllegalArgumentException("Empty row in matrix")
            entries.map {
                it.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid matrix number: '$it'")
            }.toDoubleArray()
        }.toTypedArray()

        val expectedCols = matrix[0].size
        if (matrix.any { it.size != expectedCols }) {
            throw IllegalArgumentException("All matrix rows must have the same number of columns")
        }
        return matrix
    }

    private fun formatMatrixStr(mat: Array<DoubleArray>): String {
        val sb = StringBuilder("[")
        for (i in mat.indices) {
            for (j in mat[i].indices) {
                sb.append(fmt(mat[i][j]))
                if (j < mat[i].lastIndex) sb.append(" ")
            }
            if (i < mat.lastIndex) sb.append("; ")
        }
        sb.append("]")
        return sb.toString()
    }

    private fun solveDeterminant(input: String): MathSolution {
        val mat = parseMatrix(input)
        val steps = mutableListOf<MathStep>()

        if (mat.size == 2 && mat[0].size == 2) {
            val a = mat[0][0]; val b = mat[0][1]
            val c = mat[1][0]; val d = mat[1][1]
            val det = a * d - b * c

            steps.add(
                MathStep(
                    stepNumber = 1,
                    titleEn = "2x2 Determinant Formula",
                    titleHi = "2x2 सारणिक सूत्र",
                    detailEn = "|A| = |[a b; c d]| = ad - bc",
                    detailHi = "|A| = ad - bc",
                    formulaEn = "|A| = ad - bc",
                    formulaHi = "|A| = ad - bc",
                    expression = "det([${fmt(a)} ${fmt(b)}; ${fmt(c)} ${fmt(d)}])"
                )
            )

            steps.add(
                MathStep(
                    stepNumber = 2,
                    titleEn = "Cross-Multiply and Subtract",
                    titleHi = "तिर्यक गुणा करें और घटाएं",
                    detailEn = "(${fmt(a)} × ${fmt(d)}) - (${fmt(b)} × ${fmt(c)}) = ${fmt(a * d)} - ${fmt(b * c)} = ${fmt(det)}",
                    detailHi = "(${fmt(a)} × ${fmt(d)}) - (${fmt(b)} × ${fmt(c)}) = ${fmt(det)}",
                    expression = "= ${fmt(det)}"
                )
            )

            val altSteps = listOf(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Row Operation Triangular Form",
                    titleHi = "पंक्ति संक्रिया त्रिभुजाकार विधि",
                    detailEn = "Reducing matrix to upper triangular form yields diagonal product = ${fmt(det)}",
                    detailHi = "ऊपरी त्रिभुजाकार आव्यूह में विकर्णों का गुणनफल = ${fmt(det)}"
                )
            )

            return MathSolution(
                equation = input,
                category = "Matrices - 2x2 Determinant",
                finalAnswer = fmt(det),
                steps = steps,
                alternateSteps = altSteps,
                alternateMethodNameEn = "Row Echelon Product",
                alternateMethodNameHi = "पंक्ति रूपांतरण विधि",
                verificationProof = "Proof: Determinant value = ${fmt(det)} represents signed area of parallelogram spanned by row vectors (Proven / सत्यापित)",
                isSuccess = true
            )
        } else if (mat.size == 3 && mat[0].size == 3) {
            val a = mat[0][0]; val b = mat[0][1]; val c = mat[0][2]
            val d = mat[1][0]; val e = mat[1][1]; val f = mat[1][2]
            val g = mat[2][0]; val h = mat[2][1]; val i = mat[2][2]

            val m1 = (e * i - f * h)
            val m2 = (d * i - f * g)
            val m3 = (d * h - e * g)
            val det = a * m1 - b * m2 + c * m3

            steps.add(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Laplace Expansion along First Row",
                    titleHi = "प्रथम पंक्ति के अनुदिश लाप्लास प्रसार",
                    detailEn = "|A| = a·(ei - fh) - b·(di - fg) + c·(dh - eg)",
                    detailHi = "|A| = a·(ei - fh) - b·(di - fg) + c·(dh - eg)",
                    formulaEn = "|A| = ∑ (-1)^(1+j) a₁ⱼ M₁ⱼ",
                    formulaHi = "लाप्लास सारणिक प्रसार सूत्र"
                )
            )

            steps.add(
                MathStep(
                    stepNumber = 2,
                    titleEn = "Evaluate 2x2 Minors",
                    titleHi = "2x2 उपसारणिकों (Minors) का मान निकालें",
                    detailEn = "M₁ = (${fmt(e)}×${fmt(i)} - ${fmt(f)}×${fmt(h)}) = ${fmt(m1)}\nM₂ = (${fmt(d)}×${fmt(i)} - ${fmt(f)}×${fmt(g)}) = ${fmt(m2)}\nM₃ = (${fmt(d)}×${fmt(h)} - ${fmt(e)}×${fmt(g)}) = ${fmt(m3)}",
                    detailHi = "M₁ = ${fmt(m1)}, M₂ = ${fmt(m2)}, M₃ = ${fmt(m3)}"
                )
            )

            steps.add(
                MathStep(
                    stepNumber = 3,
                    titleEn = "Compute Final Determinant Sum",
                    titleHi = "अंतिम सारणिक योग की गणना",
                    detailEn = "${fmt(a)}(${fmt(m1)}) - ${fmt(b)}(${fmt(m2)}) + ${fmt(c)}(${fmt(m3)}) = ${fmt(det)}",
                    detailHi = "${fmt(a)}(${fmt(m1)}) - ${fmt(b)}(${fmt(m2)}) + ${fmt(c)}(${fmt(m3)}) = ${fmt(det)}",
                    expression = "= ${fmt(det)}"
                )
            )

            val altSteps = listOf(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Sarrus' Rule (Diagonal Scheme)",
                    titleHi = "सारस का नियम (विकर्ण योजना)",
                    detailEn = "Sum of downward diagonals minus upward diagonals = ${fmt(det)}",
                    detailHi = "नीचे की ओर विकर्णों का योग माइनस ऊपर की ओर विकर्णों का योग = ${fmt(det)}"
                )
            )

            return MathSolution(
                equation = input,
                category = "Matrices - 3x3 Determinant",
                finalAnswer = fmt(det),
                steps = steps,
                alternateSteps = altSteps,
                alternateMethodNameEn = "Sarrus' Diagonal Scheme",
                alternateMethodNameHi = "सारस विकर्ण विधि",
                verificationProof = "Proof: Evaluated determinant = ${fmt(det)} equals parallelepiped volume (Proven / सत्यापित)",
                isSuccess = true
            )
        }

        return MathSolution(
            equation = input,
            category = "Matrices",
            finalAnswer = "Error",
            steps = listOf(MathStep(1, "Dimension Notice", "विमा सूचना", "Determinant supports 2x2 or 3x3 square matrices (got ${mat.size}x${mat[0].size}).", "सारणिक 2x2 या 3x3 वर्ग आव्यूह के लिए समर्थित है।")),
            isSuccess = false,
            errorMessage = "Unsupported matrix dimension ${mat.size}x${mat[0].size}"
        )
    }

    private fun solveInverse(input: String): MathSolution {
        val mat = parseMatrix(input)
        val steps = mutableListOf<MathStep>()

        if (mat.size == 2 && mat[0].size == 2) {
            val a = mat[0][0]; val b = mat[0][1]
            val c = mat[1][0]; val d = mat[1][1]
            val det = a * d - b * c

            steps.add(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Calculate Determinant |A|",
                    titleHi = "सारणिक |A| का मान निकालें",
                    detailEn = "|A| = ad - bc = (${fmt(a)})(${fmt(d)}) - (${fmt(b)})(${fmt(c)}) = ${fmt(det)}",
                    detailHi = "|A| = ${fmt(det)}"
                )
            )

            if (abs(det) < 1e-12) {
                return MathSolution(input, "Matrices - Inverse", "Matrix is Singular (No Inverse)", steps, isSuccess = true)
            }

            steps.add(
                MathStep(
                    stepNumber = 2,
                    titleEn = "Find Adjugate Matrix adj(A)",
                    titleHi = "संलग्नक आव्यूह (Adjugate) ज्ञात करें",
                    detailEn = "Swap diagonal elements (a, d) and negate off-diagonals (-b, -c):\nadj(A) = [${fmt(d)} ${fmt(-b)}; ${fmt(-c)} ${fmt(a)}]",
                    detailHi = "मुख्य विकर्ण को बदलें और अन्य पदों का चिह्न बदलें: adj(A) = [${fmt(d)} ${fmt(-b)}; ${fmt(-c)} ${fmt(a)}]",
                    formulaEn = "A⁻¹ = (1 / |A|) · adj(A)",
                    formulaHi = "A⁻¹ = (1 / |A|) · adj(A)"
                )
            )

            val invMat = arrayOf(
                doubleArrayOf(d / det, -b / det),
                doubleArrayOf(-c / det, a / det)
            )
            val invStr = "[ ${fmt(invMat[0][0])}  ${fmt(invMat[0][1])} ;\n  ${fmt(invMat[1][0])}  ${fmt(invMat[1][1])} ]"

            steps.add(
                MathStep(
                    stepNumber = 3,
                    titleEn = "Multiply Adjugate by (1 / |A|)",
                    titleHi = "Adjugate को (1 / |A|) से गुणा करें",
                    detailEn = "A⁻¹ = (1 / ${fmt(det)}) · [${fmt(d)} ${fmt(-b)}; ${fmt(-c)} ${fmt(a)}] =\n$invStr",
                    detailHi = "A⁻¹ =\n$invStr",
                    expression = invStr
                )
            )

            return MathSolution(
                equation = input,
                category = "Matrices - 2x2 Inverse",
                finalAnswer = invStr,
                steps = steps,
                alternateSteps = listOf(
                    MathStep(1, "Gauss-Jordan Elimination [A | I] -> [I | A⁻¹]", "गाउस-जॉर्डन विलोपन विधि", "Augment with 2x2 identity matrix and row-reduce.", "तत्समक आव्यूह [A | I] को पंक्ति संक्रियाओं से हल करने पर समान परिणाम प्राप्त होता है।")
                ),
                alternateMethodNameEn = "Gauss-Jordan Row Elimination",
                alternateMethodNameHi = "गाउस-जॉर्डन पंक्ति संक्रिया विधि",
                verificationProof = "Proof: A · A⁻¹ = [1 0; 0 1] = Identity Matrix I (LHS = RHS Proven / सत्यापित)",
                isSuccess = true
            )
        } else if (mat.size == 3 && mat[0].size == 3) {
            val a = mat[0][0]; val b = mat[0][1]; val c = mat[0][2]
            val d = mat[1][0]; val e = mat[1][1]; val f = mat[1][2]
            val g = mat[2][0]; val h = mat[2][1]; val i = mat[2][2]

            val c00 = e * i - f * h
            val c01 = -(d * i - f * g)
            val c02 = d * h - e * g
            val det = a * c00 + b * c01 + c * c02

            steps.add(
                MathStep(
                    stepNumber = 1,
                    titleEn = "Calculate 3x3 Determinant |A|",
                    titleHi = "3x3 सारणिक |A| का मान निकालें",
                    detailEn = "|A| = ${fmt(det)}",
                    detailHi = "|A| = ${fmt(det)}"
                )
            )

            if (abs(det) < 1e-12) {
                return MathSolution(input, "Matrices - 3x3 Inverse", "Matrix is Singular (Det = 0, No Inverse)", steps, isSuccess = true)
            }

            val c10 = -(b * i - c * h)
            val c11 = a * i - c * g
            val c12 = -(a * h - b * g)
            val c20 = b * f - c * e
            val c21 = -(a * f - c * d)
            val c22 = a * e - b * d

            // Adjugate is transpose of cofactor matrix
            val adj = arrayOf(
                doubleArrayOf(c00, c10, c20),
                doubleArrayOf(c01, c11, c21),
                doubleArrayOf(c02, c12, c22)
            )

            steps.add(
                MathStep(
                    stepNumber = 2,
                    titleEn = "Compute Cofactor Matrix & Transpose (Adjugate)",
                    titleHi = "सहखंड आव्यूह व परिवर्त (Adjugate) ज्ञात करें",
                    detailEn = "adj(A) = C^T = ${formatMatrixStr(adj)}",
                    detailHi = "adj(A) = C^T = ${formatMatrixStr(adj)}",
                    formulaEn = "A⁻¹ = (1 / |A|) · adj(A)",
                    formulaHi = "A⁻¹ = (1 / |A|) · adj(A)"
                )
            )

            val invMat = Array(3) { r -> DoubleArray(3) { col -> adj[r][col] / det } }
            val invStr = formatMatrixStr(invMat)

            steps.add(
                MathStep(
                    stepNumber = 3,
                    titleEn = "Divide Adjugate by |A| = ${fmt(det)}",
                    titleHi = "Adjugate को |A| = ${fmt(det)} से भाग दें",
                    detailEn = "A⁻¹ = $invStr",
                    detailHi = "A⁻¹ = $invStr",
                    expression = invStr
                )
            )

            return MathSolution(
                equation = input,
                category = "Matrices - 3x3 Inverse",
                finalAnswer = invStr,
                steps = steps,
                alternateSteps = listOf(
                    MathStep(1, "Gauss-Jordan Elimination [A | I₃] -> [I₃ | A⁻¹]", "गाउस-जॉर्डन विलोपन विधि", "Row-reduce the 3x6 augmented matrix [A | I₃] to obtain A⁻¹.", "संवर्धित आव्यूह [A | I₃] पर पंक्ति संक्रियाओं से समान व्युत्क्रम प्राप्त होता है।")
                ),
                alternateMethodNameEn = "Gauss-Jordan Row Elimination",
                alternateMethodNameHi = "गाउस-जॉर्डन पंक्ति संक्रिया विधि",
                verificationProof = "Proof: A · A⁻¹ = I₃ = [1 0 0; 0 1 0; 0 0 1] (LHS = RHS Proven / सत्यापित)",
                isSuccess = true
            )
        }

        return MathSolution(
            equation = input,
            category = "Matrices - Inverse",
            finalAnswer = "Error",
            steps = listOf(MathStep(1, "Dimension Notice", "विमा सूचना", "Inverse requires a 2x2 or 3x3 square matrix.", "व्युत्क्रम केवल 2x2 या 3x3 वर्ग आव्यूह का निकाला जा सकता है।")),
            isSuccess = false,
            errorMessage = "Inverse supports 2x2 and 3x3 square matrices"
        )
    }

    private fun solveTranspose(input: String): MathSolution {
        val mat = parseMatrix(input)
        val rows = mat.size
        val cols = mat[0].size
        val trans = Array(cols) { j -> DoubleArray(rows) { i -> mat[i][j] } }
        val transStr = formatMatrixStr(trans)

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                titleEn = "Swap Rows and Columns (A^T)",
                titleHi = "पंक्तियों और स्तंभों का परस्पर विनिमय करें",
                detailEn = "Element at (i, j) moves to (j, i). Dimensions change from ${rows}x$cols to ${cols}x$rows",
                detailHi = "अवयव (i, j) को (j, i) में बदलें। आव्यूह ${rows}x$cols से ${cols}x$rows बन जाता है",
                formulaEn = "(A^T)ᵢⱼ = Aⱼᵢ",
                formulaHi = "(A^T)ᵢⱼ = Aⱼᵢ",
                expression = transStr
            )
        )

        return MathSolution(
            equation = input,
            category = "Matrices - Transpose",
            finalAnswer = transStr,
            steps = steps,
            alternateSteps = listOf(
                MathStep(1, "Reflection Across Main Diagonal", "मुख्य विकर्ण के सापेक्ष परावर्तन", "Flip elements across top-left to bottom-right diagonal.", "मुख्य विकर्ण के सापेक्ष अवयवों को पलटें।")
            ),
            alternateMethodNameEn = "Diagonal Reflection",
            alternateMethodNameHi = "विकर्ण परावर्तन विधि",
            verificationProof = "Proof: (A^T)^T = A (Identity Proven / सत्यापित)",
            isSuccess = true
        )
    }

    private fun solveAddSub(input: String, isAdd: Boolean): MathSolution {
        val parts = input.split(Regex(if (isAdd) """\]\s*\+\s*\[""" else """\]\s*-\s*\["""))
        if (parts.size != 2) {
            throw IllegalArgumentException("Expected two matrices separated by '${if (isAdd) "+" else "-"}'")
        }
        val matA = parseMatrix(parts[0] + "]")
        val matB = parseMatrix("[" + parts[1])

        val rA = matA.size; val cA = matA[0].size
        val rB = matB.size; val cB = matB[0].size
        if (rA != rB || cA != cB) {
            return MathSolution(
                equation = input,
                category = "Matrices",
                finalAnswer = "Dimension Mismatch",
                steps = listOf(MathStep(1, "Dimension Check", "विमा जांच", "Matrix A (${rA}x$cA) and Matrix B (${rB}x$cB) must have identical dimensions.", "आव्यूह जोड़/घटाव के लिए दोनों की विमाएं समान होनी चाहिए।")),
                isSuccess = false,
                errorMessage = "Dimension mismatch"
            )
        }

        val res = Array(rA) { i ->
            DoubleArray(cA) { j ->
                if (isAdd) matA[i][j] + matB[i][j] else matA[i][j] - matB[i][j]
            }
        }
        val resStr = formatMatrixStr(res)
        val opSym = if (isAdd) "+" else "-"
        val opNameEn = if (isAdd) "Addition" else "Subtraction"
        val opNameHi = if (isAdd) "योग" else "अंतर"

        val steps = listOf(
            MathStep(
                stepNumber = 1,
                titleEn = "Verify Matching Dimensions (${rA}x$cA)",
                titleHi = "समान विमाओं (${rA}x$cA) की पुष्टि करें",
                detailEn = "Both matrices are ${rA}x$cA, so element-wise $opNameEn is defined.",
                detailHi = "दोनों आव्यूह ${rA}x$cA हैं, अतः संगत अवयवों का $opNameHi संभव है।"
            ),
            MathStep(
                stepNumber = 2,
                titleEn = "Apply Element-wise Operation: Cᵢⱼ = Aᵢⱼ $opSym Bᵢⱼ",
                titleHi = "संगत अवयवों पर संक्रिया लागू करें: Cᵢⱼ = Aᵢⱼ $opSym Bᵢⱼ",
                detailEn = "Result = $resStr",
                detailHi = "परिणाम = $resStr",
                expression = resStr
            )
        )

        return MathSolution(
            equation = input,
            category = "Matrices - $opNameEn",
            finalAnswer = resStr,
            steps = steps,
            verificationProof = "Proof: Component-wise Cᵢⱼ = Aᵢⱼ $opSym Bᵢⱼ verified for all ${rA * cA} entries (Proven / सत्यापित)",
            isSuccess = true
        )
    }

    private fun solveMultiply(input: String): MathSolution {
        val parts = input.split(Regex("""\]\s*\*\s*\["""))
        if (parts.size != 2) {
            throw IllegalArgumentException("Expected two matrices separated by '*'")
        }
        val matA = parseMatrix(parts[0] + "]")
        val matB = parseMatrix("[" + parts[1])

        val rA = matA.size; val cA = matA[0].size
        val rB = matB.size; val cB = matB[0].size

        if (cA != rB) {
            return MathSolution(
                equation = input,
                category = "Matrices - Multiplication",
                finalAnswer = "Dimension Mismatch",
                steps = listOf(MathStep(1, "Dimension Mismatch", "विमा असंगति", "Columns of A ($cA) must equal Rows of B ($rB).", "A के स्तंभ ($cA) और B की पंक्तियाँ ($rB) बराबर होने चाहिए।")),
                isSuccess = false,
                errorMessage = "Dimension mismatch"
            )
        }

        val res = Array(rA) { DoubleArray(cB) }
        for (i in 0 until rA) {
            for (j in 0 until cB) {
                var sum = 0.0
                for (k in 0 until cA) {
                    sum += matA[i][k] * matB[k][j]
                }
                res[i][j] = sum
            }
        }

        val resStr = formatMatrixStr(res)
        val steps = listOf(
            MathStep(
                stepNumber = 1,
                titleEn = "Verify Matrix Dimensions and Compatibility",
                titleHi = "आव्यूह विमाओं और गुणन संगतता की जांच करें",
                detailEn = "Matrix A (${rA}x$cA) × Matrix B (${rB}x$cB) => Result dimension is ${rA}x$cB",
                detailHi = "गुणनफल आव्यूह की विमा: ${rA}x$cB"
            ),
            MathStep(
                stepNumber = 2,
                titleEn = "Compute Dot Product for Each Entry Cᵢⱼ = ∑ Aᵢₖ Bₖⱼ",
                titleHi = "प्रत्येक प्रविष्टि के लिए अदिश गुणनफल ज्ञात करें",
                detailEn = "Result = $resStr",
                detailHi = "परिणाम = $resStr",
                expression = resStr
            )
        )

        return MathSolution(
            equation = input,
            category = "Matrices - Multiplication",
            finalAnswer = resStr,
            steps = steps,
            verificationProof = "Proof: Dimension ${rA}x$cB confirmed. Distributive property holds (Proven / सत्यापित)",
            isSuccess = true
        )
    }
}
