package com.sigmamath.solver.lens

import com.sigmamath.solver.data.engine.SymbolicMathHelper
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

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

/**
 * Unified Pure-Kotlin 2D Graph Compiler & Numerical Geometry Engine.
 *
 * Capabilities:
 * - 2D Explicit Cartesian curves: `y = f(x)` or `f(x)`
 * - 2D Implicit Equations: `F(x, y) = 0` (e.g. `x^2 + y^2 = 25`, `x^2/9 + y^2/4 = 1`, `x^2 - y^2 = 4`) via Marching Squares
 * - 2D Polar Curves: `r = f(theta)` / `r = f(θ)` (e.g. `r = 2 + 2*cos(theta)`, `r = 3*sin(3*theta)`)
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
     * Finds intersection points `(x, y)` of two explicit 2D curves `y = f(x)` and `y = g(x)`
     * over `[minX, maxX]` via uniform sampling + bisection root refinement on `h(x) = f(x) - g(x)`.
     */
    fun findIntersections(
        f: Compiled2DGraph,
        g: Compiled2DGraph,
        minX: Double,
        maxX: Double,
        steps: Int = 400
    ): List<Pair<Double, Double>> {
        if (f.mode != Graph2DMode.EXPLICIT_Y_FX || g.mode != Graph2DMode.EXPLICIT_Y_FX) return emptyList()
        if (maxX <= minX || steps < 10) return emptyList()

        val dx = (maxX - minX) / steps
        val intersections = mutableListOf<Pair<Double, Double>>()

        fun diff(x: Double): Double {
            val y1 = evaluateExplicit(f, x)
            val y2 = evaluateExplicit(g, x)
            if (y1.isNaN() || y1.isInfinite() || y2.isNaN() || y2.isInfinite()) return Double.NaN
            return y1 - y2
        }

        fun addUnique(x: Double) {
            val y = evaluateExplicit(f, x)
            if (y.isNaN() || y.isInfinite() || abs(y) > 1e5) return
            val already = intersections.any { abs(it.first - x) < dx * 1.2 && abs(it.second - y) < 0.15 }
            if (!already) intersections.add(x to y)
        }

        var prevX = minX
        var prevD = diff(prevX)
        for (i in 1..steps) {
            val curX = minX + i * dx
            val curD = diff(curX)
            if (!curD.isNaN() && abs(curD) < 1e-6) {
                addUnique(curX)
            } else if (!prevD.isNaN() && !curD.isNaN() && prevD * curD < 0.0 && abs(prevD - curD) < 500.0) {
                // Bisection refinement for high accuracy
                var lo = prevX
                var hi = curX
                var dLo = prevD
                repeat(24) {
                    val mid = (lo + hi) * 0.5
                    val dMid = diff(mid)
                    if (dMid.isNaN()) return@repeat
                    if (dLo * dMid <= 0.0) {
                        hi = mid
                    } else {
                        lo = mid
                        dLo = dMid
                    }
                }
                addUnique((lo + hi) * 0.5)
            }
            prevX = curX
            prevD = curD
            if (intersections.size >= 12) break
        }
        return intersections
    }

    /**
     * Computes definite integral `∫_a^b f(x) dx` using composite Simpson's rule for explicit 2D curves.
     * Returns `Double.NaN` if the curve is undefined or hits a strong singularity on `[a, b]`.
     */
    fun computeDefiniteIntegral(
        f: Compiled2DGraph,
        a: Double,
        b: Double,
        n: Int = 200
    ): Double {
        if (f.mode != Graph2DMode.EXPLICIT_Y_FX) return Double.NaN
        if (a == b) return 0.0
        val intervals = if (n % 2 == 0) n.coerceAtLeast(20) else (n + 1).coerceAtLeast(20)
        val h = (b - a) / intervals
        var sum = 0.0
        for (i in 0..intervals) {
            val x = a + i * h
            val y = evaluateExplicit(f, x)
            if (y.isNaN() || y.isInfinite() || abs(y) > 1e5) return Double.NaN
            val weight = when {
                i == 0 || i == intervals -> 1.0
                i % 2 == 1 -> 4.0
                else -> 2.0
            }
            sum += weight * y
        }
        return sum * (h / 3.0)
    }
}


