package com.sigmamath.solver.lens

import com.sigmamath.solver.data.engine.SymbolicMathHelper
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class Graph2DMode {
    EXPLICIT_Y_FX,
    IMPLICIT_FXY_ZERO,
    POLAR_R_THETA,
    INVALID
}

data class Compiled2DGraph(
    val mode: Graph2DMode,
    val expr: SymbolicMathHelper.Expr?,
    val displayFormula: String,
    val polarMaxTheta: Double = 2.0 * PI,
    val errorHint: String? = null
)

data class ImplicitLineSegment(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float
)

data class Compiled3DSurface(
    val expr: SymbolicMathHelper.Expr?,
    val rawFormula: String,
    val isValid: Boolean,
    val isSingleVarX: Boolean = false,
    val isSincFormula: Boolean = false,
    val hasVisualParaboloidScale: Boolean = false
)

/**
 * Unified Pure-Kotlin 2D/3D Graph Compiler & Numerical Geometry Engine.
 *
 * Capabilities:
 * - 2D Explicit Cartesian curves: `y = f(x)` or `f(x)`
 * - 2D Implicit Equations: `F(x, y) = 0` (e.g. `x^2 + y^2 = 25`, `x^2/9 + y^2/4 = 1`, `x^2 - y^2 = 4`) via Marching Squares
 * - 2D Polar Curves: `r = f(theta)` / `r = f(θ)` (e.g. `r = 2 + 2*cos(theta)`, `r = 3*sin(3*theta)`)
 * - 3D Arbitrary 2-Variable Surfaces: `z = f(x, y)` using genuine recursive-descent AST evaluation (supporting x, y, r, theta)
 */
object MathGraphEngineCore {

    fun compile2DGraph(rawInput: String): Compiled2DGraph {
        val normalized = SymbolicMathHelper.normalizeInput(rawInput).trim()
        if (normalized.isBlank()) {
            return Compiled2DGraph(Graph2DMode.INVALID, null, "", errorHint = "Empty expression")
        }

        // 1. Check Polar form: `r = f(theta)` or expression containing `theta` without `x`/`y`
        val polarPrefixRegex = Regex("""^(?i)r(?:\((?:theta|t)\))?\s*=\s*(.+)$""")
        val polarMatch = polarPrefixRegex.matchEntire(normalized)
        if (polarMatch != null) {
            val rhs = polarMatch.groupValues[1].trim()
            val expr = SymbolicMathHelper.parseExpr(rhs)
            if (expr != null) {
                return Compiled2DGraph(
                    mode = Graph2DMode.POLAR_R_THETA,
                    expr = expr,
                    displayFormula = "r = $rhs",
                    polarMaxTheta = inferPolarDomain(rhs)
                )
            }
            return Compiled2DGraph(Graph2DMode.INVALID, null, normalized, errorHint = "Invalid polar equation")
        }

        val lower = normalized.lowercase()
        val containsTheta = Regex("""\btheta\b""").containsMatchIn(lower)
        if (containsTheta && !normalized.contains("=")) {
            val expr = SymbolicMathHelper.parseExpr(normalized)
            if (expr != null) {
                return Compiled2DGraph(
                    mode = Graph2DMode.POLAR_R_THETA,
                    expr = expr,
                    displayFormula = "r = $normalized",
                    polarMaxTheta = inferPolarDomain(normalized)
                )
            }
        }

        // 2. Check equations with `=`
        if (normalized.contains("=")) {
            val parts = normalized.split("=")
            if (parts.size != 2) {
                return Compiled2DGraph(Graph2DMode.INVALID, null, normalized, errorHint = "Too many '=' signs")
            }
            val lhsRaw = parts[0].trim()
            val rhsRaw = parts[1].trim()
            if (lhsRaw.isBlank() || rhsRaw.isBlank()) {
                return Compiled2DGraph(Graph2DMode.INVALID, null, normalized, errorHint = "Incomplete equation")
            }

            // Explicit `y = f(x)` or `f(x) = ...` (only if RHS does NOT contain y)
            val isExplicitLeft = lhsRaw.equals("y", ignoreCase = true) ||
                Regex("""(?i)^f\(\s*x\s*\)$""").matches(lhsRaw)
            val rhsExpr = SymbolicMathHelper.parseExpr(rhsRaw)
            if (isExplicitLeft && rhsExpr != null && !SymbolicMathHelper.containsVar(rhsExpr, "y")) {
                return Compiled2DGraph(
                    mode = Graph2DMode.EXPLICIT_Y_FX,
                    expr = rhsExpr,
                    displayFormula = "y = $rhsRaw"
                )
            }

            // Explicit `f(x) = y`
            val isExplicitRight = rhsRaw.equals("y", ignoreCase = true)
            val lhsExpr = SymbolicMathHelper.parseExpr(lhsRaw)
            if (isExplicitRight && lhsExpr != null && !SymbolicMathHelper.containsVar(lhsExpr, "y")) {
                return Compiled2DGraph(
                    mode = Graph2DMode.EXPLICIT_Y_FX,
                    expr = lhsExpr,
                    displayFormula = "y = $lhsRaw"
                )
            }

            // Implicit `F(x, y) = LHS - RHS = 0`
            if (lhsExpr != null && rhsExpr != null) {
                val diffExpr = SymbolicMathHelper.Expr.Sub(lhsExpr, rhsExpr)
                val hasY = SymbolicMathHelper.containsVar(diffExpr, "y")
                val hasX = SymbolicMathHelper.containsVar(diffExpr, "x")
                val hasR = SymbolicMathHelper.containsVar(diffExpr, "r")
                return if (hasY || (hasX && hasR)) {
                    Compiled2DGraph(
                        mode = Graph2DMode.IMPLICIT_FXY_ZERO,
                        expr = diffExpr,
                        displayFormula = "$lhsRaw = $rhsRaw"
                    )
                } else {
                    // Single-variable equation like `x^2 - 4 = 0` -> plot `y = x^2 - 4` so roots show at y=0
                    Compiled2DGraph(
                        mode = Graph2DMode.EXPLICIT_Y_FX,
                        expr = diffExpr,
                        displayFormula = "y = $lhsRaw - ($rhsRaw)"
                    )
                }
            }
            return Compiled2DGraph(Graph2DMode.INVALID, null, normalized, errorHint = "Syntax error in equation")
        }

        // 3. Expression without `=`: check if it references both x and y -> implicit F(x, y) = 0; otherwise explicit y = f(x)
        val parsed = SymbolicMathHelper.parseExpr(normalized)
            ?: return Compiled2DGraph(Graph2DMode.INVALID, null, normalized, errorHint = "Unable to parse expression")

        return if (SymbolicMathHelper.containsVar(parsed, "y")) {
            Compiled2DGraph(
                mode = Graph2DMode.IMPLICIT_FXY_ZERO,
                expr = parsed,
                displayFormula = "$normalized = 0"
            )
        } else {
            Compiled2DGraph(
                mode = Graph2DMode.EXPLICIT_Y_FX,
                expr = parsed,
                displayFormula = "y = $normalized"
            )
        }
    }

    private fun inferPolarDomain(rhs: String): Double {
        val compact = rhs.replace(" ", "").lowercase()
        val fracMatch = Regex("""(?:theta|t)/(\d+)""").find(compact)
        val denom = fracMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 6) ?: 1
        return 2.0 * PI * denom
    }

    fun evaluateExplicit(compiled: Compiled2DGraph, x: Double): Double {
        val expr = compiled.expr ?: return Double.NaN
        return SymbolicMathHelper.evalExpr(expr, mapOf("x" to x), trigInDegrees = false)
    }

    fun evaluateImplicit(compiled: Compiled2DGraph, x: Double, y: Double): Double {
        val expr = compiled.expr ?: return Double.NaN
        return SymbolicMathHelper.evaluateFunction2D(expr, x, y)
    }

    fun evaluatePolarRadius(compiled: Compiled2DGraph, theta: Double): Double {
        val expr = compiled.expr ?: return Double.NaN
        return SymbolicMathHelper.evalExpr(
            expr,
            mapOf("theta" to theta, "t" to theta, "x" to theta),
            trigInDegrees = false
        )
    }

    /**
     * Samples Cartesian (x, y) points for a polar curve `r = f(theta)`.
     */
    fun samplePolarPoints(
        compiled: Compiled2DGraph,
        steps: Int = 480
    ): List<Pair<Double, Double>?> {
        if (compiled.mode != Graph2DMode.POLAR_R_THETA || compiled.expr == null) return emptyList()
        val maxT = compiled.polarMaxTheta
        val result = ArrayList<Pair<Double, Double>?>(steps + 1)
        for (i in 0..steps) {
            val theta = (maxT * i) / steps.toDouble()
            val r = evaluatePolarRadius(compiled, theta)
            if (r.isNaN() || r.isInfinite() || abs(r) > 1e4) {
                result.add(null)
            } else {
                result.add((r * cos(theta)) to (r * sin(theta)))
            }
        }
        return result
    }

    /**
     * Marching Squares zero-contour extractor for implicit 2D curves `F(x, y) = 0`.
     * Returns math-space line segments [(x1, y1) -> (x2, y2)] inside `[minX..maxX] x [minY..maxY]`.
     */
    fun extractImplicitSegments(
        compiled: Compiled2DGraph,
        minX: Double,
        maxX: Double,
        minY: Double,
        maxY: Double,
        gridCols: Int = 64,
        gridRows: Int = 64
    ): List<ImplicitLineSegment> {
        val expr = compiled.expr ?: return emptyList()
        if (maxX <= minX || maxY <= minY || gridCols < 4 || gridRows < 4) return emptyList()

        val cols = gridCols + 1
        val rows = gridRows + 1
        val dx = (maxX - minX) / gridCols
        val dy = (maxY - minY) / gridRows

        // Sample F(x, y) on grid vertices once
        val grid = DoubleArray(cols * rows)
        for (row in 0 until rows) {
            val y = minY + row * dy
            val rowOffset = row * cols
            for (col in 0 until cols) {
                val x = minX + col * dx
                grid[rowOffset + col] = SymbolicMathHelper.evaluateFunction2D(expr, x, y)
            }
        }

        val segments = ArrayList<ImplicitLineSegment>(gridCols * 4)

        fun interp(p1: Double, p2: Double, v1: Double, v2: Double): Float {
            val denom = v2 - v1
            val t = if (abs(denom) < 1e-12) 0.5 else (-v1 / denom).coerceIn(0.0, 1.0)
            return (p1 + t * (p2 - p1)).toFloat()
        }

        // Guard against asymptotes (huge opposite-sign jump across a cell)
        val asymptoteJumpLimit = 1e4

        for (row in 0 until gridRows) {
            val y0 = minY + row * dy
            val y1 = y0 + dy
            val r0 = row * cols
            val r1 = (row + 1) * cols

            for (col in 0 until gridCols) {
                // Corners: BL(v0), BR(v1), TR(v2), TL(v3)
                val v0 = grid[r0 + col]
                val v1 = grid[r0 + col + 1]
                val v2 = grid[r1 + col + 1]
                val v3 = grid[r1 + col]

                if (v0.isNaN() || v1.isNaN() || v2.isNaN() || v3.isNaN() ||
                    v0.isInfinite() || v1.isInfinite() || v2.isInfinite() || v3.isInfinite()
                ) continue

                if (abs(v0 - v1) > asymptoteJumpLimit || abs(v1 - v2) > asymptoteJumpLimit ||
                    abs(v2 - v3) > asymptoteJumpLimit || abs(v3 - v0) > asymptoteJumpLimit
                ) continue

                var mask = 0
                if (v0 > 0.0) mask = mask or 1
                if (v1 > 0.0) mask = mask or 2
                if (v2 > 0.0) mask = mask or 4
                if (v3 > 0.0) mask = mask or 8
                if (mask == 0 || mask == 15) continue

                val x0 = minX + col * dx
                val x1 = x0 + dx

                // Edge crossing coordinates:
                // 0 = bottom (v0-v1), 1 = right (v1-v2), 2 = top (v3-v2), 3 = left (v0-v3)
                val bx = interp(x0, x1, v0, v1)
                val by = y0.toFloat()
                val rx = x1.toFloat()
                val ry = interp(y0, y1, v1, v2)
                val tx = interp(x0, x1, v3, v2)
                val ty = y1.toFloat()
                val lx = x0.toFloat()
                val ly = interp(y0, y1, v0, v3)

                fun addSeg(eA: Int, eB: Int) {
                    val ax = when (eA) { 0 -> bx; 1 -> rx; 2 -> tx; else -> lx }
                    val ay = when (eA) { 0 -> by; 1 -> ry; 2 -> ty; else -> ly }
                    val ex = when (eB) { 0 -> bx; 1 -> rx; 2 -> tx; else -> lx }
                    val ey = when (eB) { 0 -> by; 1 -> ry; 2 -> ty; else -> ly }
                    segments.add(ImplicitLineSegment(ax, ay, ex, ey))
                }

                when (mask) {
                    1, 14 -> addSeg(3, 0)
                    2, 13 -> addSeg(0, 1)
                    3, 12 -> addSeg(3, 1)
                    4, 11 -> addSeg(1, 2)
                    5 -> {
                        val center = (v0 + v1 + v2 + v3) * 0.25
                        if (center > 0.0) {
                            addSeg(3, 2); addSeg(0, 1)
                        } else {
                            addSeg(3, 0); addSeg(1, 2)
                        }
                    }
                    6, 9 -> addSeg(0, 2)
                    7, 8 -> addSeg(3, 2)
                    10 -> {
                        val center = (v0 + v1 + v2 + v3) * 0.25
                        if (center > 0.0) {
                            addSeg(3, 0); addSeg(1, 2)
                        } else {
                            addSeg(3, 2); addSeg(0, 1)
                        }
                    }
                }
            }
        }
        return segments
    }

    /**
     * Compiles ANY 3D surface expression `z = f(x, y)` using the genuine recursive-descent AST parser.
     * Supports arbitrary combinations of `x`, `y`, `r = sqrt(x^2+y^2)`, `theta = atan2(y, x)`,
     * trigonometric, logarithmic, exponential, and polynomial functions.
     */
    fun compile3DSurface(rawFormula: String): Compiled3DSurface {
        val cleaned = SymbolicMathHelper.normalizeInput(rawFormula)
            .replace(Regex("""(?i)^z\s*="""), "")
            .replace(Regex("""(?i)^f\(\s*x\s*,\s*y\s*\)\s*="""), "")
            .replace(Regex("""(?i)^y\s*="""), "")
            .trim()
        if (cleaned.isBlank()) {
            return Compiled3DSurface(null, rawFormula, isValid = false)
        }

        val compact = cleaned.replace(" ", "").lowercase()
        val isSinc = compact == "sin(r)/r" || compact == "sinc(r)" || compact == "sinc"
        val normalizedForAst = if (compact == "sinc" || compact == "sinc(r)") "sin(r)/r" else cleaned
        val parsed = SymbolicMathHelper.parseExpr(normalizedForAst)
            ?: return Compiled3DSurface(null, rawFormula, isValid = false)

        val hasX = SymbolicMathHelper.containsVar(parsed, "x")
        val hasY = SymbolicMathHelper.containsVar(parsed, "y")
        val hasR = SymbolicMathHelper.containsVar(parsed, "r")
        val hasTheta = SymbolicMathHelper.containsVar(parsed, "theta")
        val isSingleVarX = hasX && !hasY && !hasR && !hasTheta

        // Preserve gentle paraboloid visual scale (0.15) ONLY for bare `x^2+y^2` / `x^2-y^2` in default display mode
        val isBareQuadSurface = compact == "x^2+y^2" || compact == "x*x+y*y" ||
            compact == "x^2-y^2" || compact == "x*x-y*y"

        return Compiled3DSurface(
            expr = parsed,
            rawFormula = cleaned,
            isValid = true,
            isSingleVarX = isSingleVarX,
            isSincFormula = isSinc,
            hasVisualParaboloidScale = isBareQuadSurface
        )
    }

    /**
     * Evaluates a compiled 3D surface at `(x, y)`.
     * - When `exact = true`, returns the raw mathematical value `f(x, y)` with zero visual damping.
     * - When `exact = false`, preserves smooth visual scaling for bare quadratic paraboloids and 1D extrusions,
     *   while evaluating all arbitrary 2-variable expressions (`x*y`, `sin(x)+cos(y)`, `x^2+2*y`, etc.) through the true AST!
     */
    fun evaluate3DCompiled(
        compiled: Compiled3DSurface,
        x: Double,
        y: Double,
        exact: Boolean = false
    ): Double {
        val expr = compiled.expr ?: return Double.NaN
        val r = sqrt(x * x + y * y)
        if (compiled.isSincFormula && r < 1e-4) {
            return 1.0
        }

        val rawVal = SymbolicMathHelper.evaluateFunction2D(expr, x, y)
        if (rawVal.isNaN() || rawVal.isInfinite()) {
            return if (compiled.isSincFormula && r < 1e-4) 1.0 else Double.NaN
        }

        if (exact) return rawVal

        return when {
            compiled.hasVisualParaboloidScale -> rawVal * 0.15
            compiled.isSingleVarX -> {
                val scaledBase = (rawVal * 0.25).coerceIn(-3.5, 3.5)
                (scaledBase + 0.08 * y * y * if (scaledBase >= 0) 1.0 else -1.0).coerceIn(-4.5, 4.5)
            }
            else -> rawVal
        }
    }
}
