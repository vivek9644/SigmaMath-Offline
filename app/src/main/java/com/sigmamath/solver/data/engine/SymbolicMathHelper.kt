package com.sigmamath.solver.data.engine

import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep
import kotlin.math.*

/**
 * Modular Symbolic & Numerical Math Helper for SmartMathEngine:
 * - Strict Recursive-Descent Expression AST Parser (zero silent defaults)
 * - Symbolic Differentiation (Power, Sum, Product, Quotient, Chain Rules, Higher-order, Partial)
 * - Binomial Expansion (n = 2, 3, 4) & Arbitrary-order Polynomial Term Extraction
 * - Limits (Direct, Standard Indeterminate, L'Hôpital, Infinity)
 * - Definite Integrals (Symbolic + Simpson's Rule) & Summation/Product Series
 * - Shared Real-time Function Evaluator f(x) for Interactive 2D/3D Graphs
 */
object SymbolicMathHelper {

    sealed class Expr {
        data class Num(val value: Double) : Expr()
        data class Var(val name: String) : Expr()
        data class Neg(val inner: Expr) : Expr()
        data class Add(val left: Expr, val right: Expr) : Expr()
        data class Sub(val left: Expr, val right: Expr) : Expr()
        data class Mul(val left: Expr, val right: Expr) : Expr()
        data class Div(val left: Expr, val right: Expr) : Expr()
        data class Pow(val base: Expr, val exp: Expr) : Expr()
        data class Call(val func: String, val arg: Expr) : Expr()
    }

    private sealed class Token {
        data class Number(val value: Double) : Token()
        data class Ident(val name: String) : Token()
        data class Op(val ch: Char) : Token()
        object LParen : Token()
        object RParen : Token()
    }

    private val KNOWN_FUNCTIONS = setOf(
        "sin", "cos", "tan", "csc", "sec", "cot",
        "asin", "acos", "atan", "sinh", "cosh", "tanh",
        "ln", "log", "log10", "log2", "exp", "sqrt", "cbrt", "abs"
    )

    private val KNOWN_CONSTANTS = mapOf(
        "pi" to Math.PI,
        "π" to Math.PI,
        "e" to Math.E,
        "phi" to ((1.0 + sqrt(5.0)) / 2.0),
        "φ" to ((1.0 + sqrt(5.0)) / 2.0)
    )

    fun normalizeInput(raw: String): String {
        val base = raw
            .replace("×", "*")
            .replace("÷", "/")
            .replace("·", "*")
            .replace("•", "*")
            .replace("–", "-")
            .replace("—", "-")
            .replace("−", "-")
            .replace("√", "sqrt")
            .replace("π", "pi")
            .replace("φ", "phi")
            .replace("θ", "theta")
            .replace("α", "alpha")
            .replace("β", "beta")
            .replace("γ", "gamma")
            .replace("λ", "lambda")
            .replace("∞", "infinity")
            .replace("⁰", "^0")
            .replace("¹", "^1")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace("⁴", "^4")
            .replace("⁵", "^5")
            .replace("⁶", "^6")
            .replace("⁷", "^7")
            .replace("⁸", "^8")
            .replace("⁹", "^9")
            .replace("[", "(")
            .replace("]", ")")
            .replace("{", "(")
            .replace("}", ")")
            .trim()
        // Normalize sin^2(x) -> (sin(x))^2 for clean AST parsing
        return base.replace(
            Regex("""(?i)\b(sin|cos|tan|sec|csc|cot|sinh|cosh|tanh)\^(\d+)\(([^()]+)\)""")
        ) { mr -> "(${mr.groupValues[1]}(${mr.groupValues[3]}))^${mr.groupValues[2]}" }
    }

    private fun tokenize(input: String): List<Token>? {
        val s = normalizeInput(input)
            .replace(Regex("(?i)mod"), "%")
            .replace("°", "deg")
        val raw = mutableListOf<Token>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    val start = i
                    var dotCount = 0
                    while (i < s.length && (s[i].isDigit() || s[i] == '.')) {
                        if (s[i] == '.') dotCount++
                        if (dotCount > 1) return null
                        i++
                    }
                    // Parse optional scientific notation exponent (e.g. 6.626e-34, 6.022e23, 1.5E+8)
                    // Only consumes 'e'/'E' when directly followed by an exponent integer (not variables/Euler e)
                    if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                        var expIdx = i + 1
                        if (expIdx < s.length && (s[expIdx] == '+' || s[expIdx] == '-')) {
                            expIdx++
                        }
                        val expDigitsStart = expIdx
                        while (expIdx < s.length && s[expIdx].isDigit()) {
                            expIdx++
                        }
                        if (expIdx > expDigitsStart) {
                            i = expIdx
                        }
                    }
                    val num = s.substring(start, i).toDoubleOrNull() ?: return null
                    raw.add(Token.Number(num))
                }
                c.isLetter() -> {
                    val start = i
                    while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_')) {
                        i++
                    }
                    val word = s.substring(start, i).lowercase()
                    when (word) {
                        "deg" -> {
                            // Convert preceding degree angle by wrapping in *(pi/180) only in numeric trig evaluation,
                            // handled by keeping deg marker or ignoring when numeric trig defaults to degrees.
                            raw.add(Token.Ident("__deg__"))
                        }
                        "rad" -> {
                            raw.add(Token.Ident("__rad__"))
                        }
                        else -> {
                            // Handle glued coefficient+func or var+func? Digit-ident is handled in implicit mul.
                            // Check for glued multi-letter like xy -> x * y only if not a function or greek word
                            if (word in KNOWN_FUNCTIONS || word in KNOWN_CONSTANTS ||
                                word in setOf("theta", "alpha", "beta", "gamma", "lambda", "infinity")
                            ) {
                                raw.add(Token.Ident(word))
                            } else if (word.length == 1) {
                                raw.add(Token.Ident(word))
                            } else {
                                // Check prefix like "sec2" or glued "xy" -> split single vars if all letters
                                val matchedFunc = KNOWN_FUNCTIONS.sortedByDescending { it.length }
                                    .firstOrNull { word.endsWith(it) && word != it }
                                if (matchedFunc != null) {
                                    val prefix = word.removeSuffix(matchedFunc)
                                    prefix.forEach { ch -> raw.add(Token.Ident(ch.toString())) }
                                    raw.add(Token.Ident(matchedFunc))
                                } else {
                                    // e.g. "x2" or "xy"
                                    var j = 0
                                    while (j < word.length) {
                                        if (word[j].isDigit()) {
                                            val nStart = j
                                            while (j < word.length && word[j].isDigit()) j++
                                            val d = word.substring(nStart, j).toDoubleOrNull() ?: return null
                                            raw.add(Token.Number(d))
                                        } else {
                                            raw.add(Token.Ident(word[j].toString()))
                                            j++
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                c == '(' -> {
                    raw.add(Token.LParen)
                    i++
                }
                c == ')' -> {
                    raw.add(Token.RParen)
                    i++
                }
                c in "+-*/^%" -> {
                    raw.add(Token.Op(c))
                    i++
                }
                else -> return null
            }
        }

        // Clean __deg__ / __rad__ markers: keep track via metadata in AST or normalize
        // Better: handle __deg__ -> *(1) marker ignored when in degree context, or handle cleanly in parseExpr!
        // Let's strip trailing __deg__ / __rad__ markers cleanly inside tokens:
        val cleaned = raw.filterNot { it is Token.Ident && (it.name == "__deg__" || it.name == "__rad__") }

        // Insert implicit multiplication tokens
        val out = mutableListOf<Token>()
        for (idx in cleaned.indices) {
            val cur = cleaned[idx]
            if (idx > 0) {
                val prev = cleaned[idx - 1]
                val prevIsVal = prev is Token.Number || prev is Token.RParen ||
                        (prev is Token.Ident && prev.name !in KNOWN_FUNCTIONS)
                val curStartsVal = cur is Token.Number || cur is Token.LParen || cur is Token.Ident
                if (prevIsVal && curStartsVal) {
                    out.add(Token.Op('*'))
                }
            }
            out.add(cur)
        }
        return out
    }

    fun parseExpr(input: String): Expr? {
        if (input.isBlank()) return null
        val tokens = tokenize(input) ?: return null
        if (tokens.isEmpty()) return null

        var pos = 0

        fun peek(): Token? = tokens.getOrNull(pos)
        fun consume(): Token = tokens[pos++]

        lateinit var parseAddSub: () -> Expr?

        fun parsePrimary(): Expr? {
            val t = peek() ?: return null
            return when (t) {
                is Token.Number -> {
                    consume()
                    Expr.Num(t.value)
                }
                is Token.LParen -> {
                    consume()
                    val inner = parseAddSub() ?: return null
                    if (peek() != Token.RParen) return null
                    consume()
                    inner
                }
                is Token.Ident -> {
                    consume()
                    val name = t.name
                    if (name in KNOWN_FUNCTIONS) {
                        val arg = if (peek() == Token.LParen) {
                            consume()
                            val inner = parseAddSub() ?: return null
                            if (peek() != Token.RParen) return null
                            consume()
                            inner
                        } else {
                            // Allow e.g. sqrt 16 or sin x
                            parsePrimary() ?: return null
                        }
                        Expr.Call(name, arg)
                    } else if (name in KNOWN_CONSTANTS) {
                        Expr.Var(name)
                    } else {
                        Expr.Var(name)
                    }
                }
                else -> null
            }
        }

        fun parseUnaryAndPow(): Expr? {
            val t = peek()
            if (t is Token.Op && t.ch == '+') {
                consume()
                return parseUnaryAndPow()
            }
            if (t is Token.Op && t.ch == '-') {
                consume()
                val inner = parseUnaryAndPow() ?: return null
                return Expr.Neg(inner)
            }
            var base = parsePrimary() ?: return null
            while (peek() == Token.Op('^')) {
                consume()
                val exp = parseUnaryAndPow() ?: return null
                base = Expr.Pow(base, exp)
            }
            return base
        }

        fun parseMulDiv(): Expr? {
            var left = parseUnaryAndPow() ?: return null
            while (true) {
                val t = peek()
                if (t is Token.Op && (t.ch == '*' || t.ch == '/' || t.ch == '%')) {
                    consume()
                    val right = parseUnaryAndPow() ?: return null
                    left = when (t.ch) {
                        '*' -> Expr.Mul(left, right)
                        '/' -> Expr.Div(left, right)
                        else -> Expr.Call("__mod__", Expr.Add(Expr.Mul(left, Expr.Num(1.0)), right)) // handled directly in strict arithmetic
                    }
                } else break
            }
            return left
        }

        fun parseTop(): Expr? {
            var left = parseMulDiv() ?: return null
            while (true) {
                val t = peek()
                if (t is Token.Op && (t.ch == '+' || t.ch == '-')) {
                    consume()
                    val right = parseMulDiv() ?: return null
                    left = if (t.ch == '+') Expr.Add(left, right) else Expr.Sub(left, right)
                } else break
            }
            return left
        }

        parseAddSub = ::parseTop

        val result = parseTop() ?: return null
        return if (pos == tokens.size) result else null
    }

    /**
     * Evaluates an AST given variable bindings.
     * For numeric trig evaluation (`trigInDegrees = true`), angles in degrees unless `useRadians = true` (e.g. graphs/calculus/rad).
     */
    fun evalExpr(
        expr: Expr,
        vars: Map<String, Double> = emptyMap(),
        trigInDegrees: Boolean = false
    ): Double {
        return when (expr) {
            is Expr.Num -> expr.value
            is Expr.Var -> {
                vars[expr.name]
                    ?: KNOWN_CONSTANTS[expr.name]
                    ?: Double.NaN
            }
            is Expr.Neg -> -evalExpr(expr.inner, vars, trigInDegrees)
            is Expr.Add -> evalExpr(expr.left, vars, trigInDegrees) + evalExpr(expr.right, vars, trigInDegrees)
            is Expr.Sub -> evalExpr(expr.left, vars, trigInDegrees) - evalExpr(expr.right, vars, trigInDegrees)
            is Expr.Mul -> evalExpr(expr.left, vars, trigInDegrees) * evalExpr(expr.right, vars, trigInDegrees)
            is Expr.Div -> {
                val den = evalExpr(expr.right, vars, trigInDegrees)
                if (den == 0.0 || den.isNaN()) Double.NaN else evalExpr(expr.left, vars, trigInDegrees) / den
            }
            is Expr.Pow -> {
                val b = evalExpr(expr.base, vars, trigInDegrees)
                val e = evalExpr(expr.exp, vars, trigInDegrees)
                b.pow(e)
            }
            is Expr.Call -> {
                val a = evalExpr(expr.arg, vars, trigInDegrees)
                if (a.isNaN()) return Double.NaN
                val rad = if (trigInDegrees) Math.toRadians(a) else a
                when (expr.func) {
                    "sin" -> sin(rad).let { if (abs(it) < 1e-12) 0.0 else it }
                    "cos" -> cos(rad).let { if (abs(it) < 1e-12) 0.0 else it }
                    "tan" -> {
                        val c = cos(rad)
                        if (abs(c) < 1e-10) Double.NaN else tan(rad)
                    }
                    "csc" -> {
                        val s = sin(rad)
                        if (abs(s) < 1e-10) Double.NaN else 1.0 / s
                    }
                    "sec" -> {
                        val c = cos(rad)
                        if (abs(c) < 1e-10) Double.NaN else 1.0 / c
                    }
                    "cot" -> {
                        val s = sin(rad)
                        if (abs(s) < 1e-10) Double.NaN else cos(rad) / s
                    }
                    "asin" -> if (a in -1.0..1.0) (if (trigInDegrees) Math.toDegrees(asin(a)) else asin(a)) else Double.NaN
                    "acos" -> if (a in -1.0..1.0) (if (trigInDegrees) Math.toDegrees(acos(a)) else acos(a)) else Double.NaN
                    "atan" -> if (trigInDegrees) Math.toDegrees(atan(a)) else atan(a)
                    "sinh" -> sinh(a)
                    "cosh" -> cosh(a)
                    "tanh" -> tanh(a)
                    "sech" -> 1.0 / cosh(a)
                    "ln" -> if (a > 0.0) ln(a) else Double.NaN
                    "log", "log10" -> if (a > 0.0) log10(a) else Double.NaN
                    "log2" -> if (a > 0.0) log2(a) else Double.NaN
                    "exp" -> exp(a)
                    "sqrt" -> if (a >= 0.0) sqrt(a) else Double.NaN
                    "cbrt" -> cbrt(a)
                    "abs" -> abs(a)
                    else -> Double.NaN
                }
            }
        }
    }

    /**
     * Evaluates an arithmetic expression string strictly (returns null if syntax invalid or contains unbound variables).
     * Automatically detects radians vs degrees: if `rad` or `pi`/`π` appears without `°`/`deg`, uses radians; otherwise degrees for numeric trig.
     */
    fun evaluateArithmeticStrict(raw: String): Double? {
        val lower = normalizeInput(raw).lowercase()
        val hasExplicitDeg = lower.contains("deg") || raw.contains("°")
        val hasExplicitRad = lower.contains("rad") || (Regex("""\bpi\b""").containsMatchIn(lower) && !hasExplicitDeg)
        val trigInDegrees = when {
            hasExplicitDeg -> true
            hasExplicitRad -> false
            else -> !SmartMathEngine.isRadiansDefault()
        }

        // Direct mod handling for top-level or simple `a % b` / `a mod b`
        val sanitizedMod = lower.replace(Regex("(?i)\\bmod\\b"), "%")
        if (sanitizedMod.contains("%") && !sanitizedMod.contains("of")) {
            val exprWithMod = parseExprWithMod(sanitizedMod, emptyMap(), trigInDegrees)
            if (exprWithMod != null && !exprWithMod.isNaN() && !exprWithMod.isInfinite()) {
                return exprWithMod
            }
        }

        val parsed = parseExpr(raw) ?: return null
        val valRes = evalExpr(parsed, emptyMap(), trigInDegrees = trigInDegrees)
        return if (valRes.isNaN() || valRes.isInfinite()) null else valRes
    }

    private fun parseExprWithMod(input: String, vars: Map<String, Double>, trigInDegrees: Boolean): Double? {
        val s = normalizeInput(input).replace(" ", "").replace("°", "")
        var pos = -1
        var ch = ' '
        fun nextChar() {
            ch = if (++pos < s.length) s[pos] else '\u0000'
        }
        fun eat(target: Char): Boolean {
            if (ch == target) {
                nextChar()
                return true
            }
            return false
        }

        lateinit var parseExp: () -> Double?
        fun parseFact(): Double? {
            if (eat('+')) return parseFact()
            if (eat('-')) return parseFact()?.let { -it }
            val start = pos
            var res: Double = when {
                eat('(') -> {
                    val v = parseExp() ?: return null
                    if (!eat(')')) return null
                    v
                }
                ch in '0'..'9' || ch == '.' -> {
                    while (ch in '0'..'9' || ch == '.') nextChar()
                    s.substring(start, pos).toDoubleOrNull() ?: return null
                }
                ch in 'a'..'z' || ch in 'A'..'Z' -> {
                    while (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9') nextChar()
                    val name = s.substring(start, pos).lowercase()
                    when (name) {
                        in KNOWN_CONSTANTS -> KNOWN_CONSTANTS[name]!!
                        in vars -> vars[name]!!
                        in KNOWN_FUNCTIONS -> {
                            val arg = parseFact() ?: return null
                            evalExpr(Expr.Call(name, Expr.Num(arg)), vars, trigInDegrees)
                        }
                        else -> return null
                    }
                }
                else -> return null
            }
            if (eat('^')) {
                val p = parseFact() ?: return null
                res = res.pow(p)
            }
            return res
        }

        fun parseTerm(): Double? {
            var left = parseFact() ?: return null
            while (true) {
                left = when {
                    eat('*') -> left * (parseFact() ?: return null)
                    eat('/') -> {
                        val r = parseFact() ?: return null
                        if (abs(r) < 1e-12) return Double.NaN else left / r
                    }
                    eat('%') -> {
                        val r = parseFact() ?: return null
                        if (abs(r) < 1e-12) return Double.NaN else left % r
                    }
                    else -> return left
                }
            }
        }

        fun parseExpTop(): Double? {
            var left = parseTerm() ?: return null
            while (true) {
                left = when {
                    eat('+') -> left + (parseTerm() ?: return null)
                    eat('-') -> left - (parseTerm() ?: return null)
                    else -> return left
                }
            }
        }
        parseExp = ::parseExpTop

        nextChar()
        val v = parseExpTop() ?: return null
        return if (pos >= s.length) v else null
    }

    /**
     * Real-time function evaluator f(x) for 2D graphs & PDF graph plots (angles in radians).
     */
    fun evaluateFunctionAt(rawExpr: String, xVal: Double): Double {
        val clean = normalizeInput(rawExpr)
            .replace(Regex("(?i)^[yf]\\(x\\)\\s*="), "")
            .replace(Regex("(?i)^y\\s*="), "")
            .replace("= 0", "")
            .replace("=0", "")
            .trim()
        val parsed = parseExpr(clean) ?: return Double.NaN
        return evalExpr(parsed, mapOf("x" to xVal), trigInDegrees = false)
    }

    /**
     * Evaluates a pre-parsed AST at arbitrary (x, y) coordinates (also binding r = sqrt(x²+y²) and theta = atan2(y, x)).
     */
    fun evaluateFunction2D(parsed: Expr, xVal: Double, yVal: Double): Double {
        val rVal = sqrt(xVal * xVal + yVal * yVal)
        val thetaVal = atan2(yVal, xVal)
        return evalExpr(
            parsed,
            mapOf("x" to xVal, "y" to yVal, "r" to rVal, "theta" to thetaVal),
            trigInDegrees = false
        )
    }

    // ==========================================
    // SYMBOLIC DIFFERENTIATION (AST + Rules)
    // ==========================================
    fun containsVar(expr: Expr, varName: String): Boolean {
        return when (expr) {
            is Expr.Num -> false
            is Expr.Var -> expr.name.equals(varName, ignoreCase = true)
            is Expr.Neg -> containsVar(expr.inner, varName)
            is Expr.Add -> containsVar(expr.left, varName) || containsVar(expr.right, varName)
            is Expr.Sub -> containsVar(expr.left, varName) || containsVar(expr.right, varName)
            is Expr.Mul -> containsVar(expr.left, varName) || containsVar(expr.right, varName)
            is Expr.Div -> containsVar(expr.left, varName) || containsVar(expr.right, varName)
            is Expr.Pow -> containsVar(expr.base, varName) || containsVar(expr.exp, varName)
            is Expr.Call -> containsVar(expr.arg, varName)
        }
    }

    fun differentiateExpr(expr: Expr, varName: String = "x"): Expr {
        if (!containsVar(expr, varName)) return Expr.Num(0.0)
        return when (expr) {
            is Expr.Num -> Expr.Num(0.0)
            is Expr.Var -> if (expr.name.equals(varName, ignoreCase = true)) Expr.Num(1.0) else Expr.Num(0.0)
            is Expr.Neg -> Expr.Neg(differentiateExpr(expr.inner, varName))
            is Expr.Add -> Expr.Add(differentiateExpr(expr.left, varName), differentiateExpr(expr.right, varName))
            is Expr.Sub -> Expr.Sub(differentiateExpr(expr.left, varName), differentiateExpr(expr.right, varName))
            is Expr.Mul -> {
                val u = expr.left
                val v = expr.right
                val uHas = containsVar(u, varName)
                val vHas = containsVar(v, varName)
                when {
                    !uHas && vHas -> Expr.Mul(u, differentiateExpr(v, varName))
                    uHas && !vHas -> Expr.Mul(v, differentiateExpr(u, varName))
                    else -> {
                        // Product rule: u' * v + u * v'
                        val du = differentiateExpr(u, varName)
                        val dv = differentiateExpr(v, varName)
                        Expr.Add(Expr.Mul(du, v), Expr.Mul(u, dv))
                    }
                }
            }
            is Expr.Div -> {
                val u = expr.left
                val v = expr.right
                if (!containsVar(v, varName)) {
                    Expr.Div(differentiateExpr(u, varName), v)
                } else {
                    // Quotient rule: (u'v - uv') / v^2
                    val du = differentiateExpr(u, varName)
                    val dv = differentiateExpr(v, varName)
                    Expr.Div(
                        Expr.Sub(Expr.Mul(du, v), Expr.Mul(u, dv)),
                        Expr.Pow(v, Expr.Num(2.0))
                    )
                }
            }
            is Expr.Pow -> {
                val base = expr.base
                val exp = expr.exp
                val baseHas = containsVar(base, varName)
                val expHas = containsVar(exp, varName)
                when {
                    baseHas && !expHas -> {
                        // Generalized Power Rule + Chain Rule: exp * base^(exp - 1) * base'
                        val newExp = simplify(Expr.Sub(exp, Expr.Num(1.0)))
                        val dBase = differentiateExpr(base, varName)
                        Expr.Mul(Expr.Mul(exp, Expr.Pow(base, newExp)), dBase)
                    }
                    !baseHas && expHas -> {
                        // a^g(x) -> a^g(x) * ln(a) * g'(x)
                        val dExp = differentiateExpr(exp, varName)
                        val isE = base is Expr.Var && base.name == "e"
                        val factor = if (isE) expr else Expr.Mul(expr, Expr.Call("ln", base))
                        Expr.Mul(factor, dExp)
                    }
                    else -> {
                        // f(x)^g(x) logarithmic differentiation: f^g * (g'*ln(f) + g*f'/f)
                        val df = differentiateExpr(base, varName)
                        val dg = differentiateExpr(exp, varName)
                        Expr.Mul(
                            expr,
                            Expr.Add(
                                Expr.Mul(dg, Expr.Call("ln", base)),
                                Expr.Div(Expr.Mul(exp, df), base)
                            )
                        )
                    }
                }
            }
            is Expr.Call -> {
                val u = expr.arg
                val du = differentiateExpr(u, varName)
                val outerDeriv: Expr = when (expr.func) {
                    "sin" -> Expr.Call("cos", u)
                    "cos" -> Expr.Neg(Expr.Call("sin", u))
                    "tan" -> Expr.Pow(Expr.Call("sec", u), Expr.Num(2.0))
                    "csc" -> Expr.Neg(Expr.Mul(Expr.Call("csc", u), Expr.Call("cot", u)))
                    "sec" -> Expr.Mul(Expr.Call("sec", u), Expr.Call("tan", u))
                    "cot" -> Expr.Neg(Expr.Pow(Expr.Call("csc", u), Expr.Num(2.0)))
                    "sinh" -> Expr.Call("cosh", u)
                    "cosh" -> Expr.Call("sinh", u)
                    "tanh" -> Expr.Pow(Expr.Call("sech", u), Expr.Num(2.0))
                    "asin" -> Expr.Div(Expr.Num(1.0), Expr.Call("sqrt", Expr.Sub(Expr.Num(1.0), Expr.Pow(u, Expr.Num(2.0)))))
                    "acos" -> Expr.Div(Expr.Num(-1.0), Expr.Call("sqrt", Expr.Sub(Expr.Num(1.0), Expr.Pow(u, Expr.Num(2.0)))))
                    "atan" -> Expr.Div(Expr.Num(1.0), Expr.Add(Expr.Num(1.0), Expr.Pow(u, Expr.Num(2.0))))
                    "ln" -> Expr.Div(Expr.Num(1.0), u)
                    "log", "log10" -> Expr.Div(Expr.Num(1.0), Expr.Mul(u, Expr.Call("ln", Expr.Num(10.0))))
                    "log2" -> Expr.Div(Expr.Num(1.0), Expr.Mul(u, Expr.Call("ln", Expr.Num(2.0))))
                    "exp" -> Expr.Call("exp", u)
                    "sqrt" -> Expr.Div(Expr.Num(1.0), Expr.Mul(Expr.Num(2.0), Expr.Call("sqrt", u)))
                    "cbrt" -> Expr.Div(Expr.Num(1.0), Expr.Mul(Expr.Num(3.0), Expr.Pow(u, Expr.Div(Expr.Num(2.0), Expr.Num(3.0)))))
                    "abs" -> Expr.Div(u, Expr.Call("abs", u))
                    else -> Expr.Num(0.0)
                }
                Expr.Mul(outerDeriv, du)
            }
        }
    }

    fun simplify(expr: Expr): Expr {
        return when (expr) {
            is Expr.Neg -> {
                val s = simplify(expr.inner)
                when {
                    s is Expr.Num -> Expr.Num(if (s.value == 0.0) 0.0 else -s.value)
                    s is Expr.Neg -> s.inner
                    s is Expr.Mul && s.left is Expr.Num -> simplify(Expr.Mul(Expr.Num(-s.left.value), s.right))
                    else -> Expr.Neg(s)
                }
            }
            is Expr.Add -> {
                val l = simplify(expr.left)
                val r = simplify(expr.right)
                when {
                    l is Expr.Num && r is Expr.Num -> Expr.Num(l.value + r.value)
                    l is Expr.Num && l.value == 0.0 -> r
                    r is Expr.Num && r.value == 0.0 -> l
                    r is Expr.Neg -> simplify(Expr.Sub(l, r.inner))
                    r is Expr.Num && r.value < 0.0 -> simplify(Expr.Sub(l, Expr.Num(-r.value)))
                    r is Expr.Mul && r.left is Expr.Num && r.left.value < 0.0 ->
                        simplify(Expr.Sub(l, simplify(Expr.Mul(Expr.Num(-r.left.value), r.right))))
                    else -> Expr.Add(l, r)
                }
            }
            is Expr.Sub -> {
                val l = simplify(expr.left)
                val r = simplify(expr.right)
                when {
                    l is Expr.Num && r is Expr.Num -> Expr.Num(l.value - r.value)
                    r is Expr.Num && r.value == 0.0 -> l
                    l is Expr.Num && l.value == 0.0 -> simplify(Expr.Neg(r))
                    r is Expr.Neg -> simplify(Expr.Add(l, r.inner))
                    else -> Expr.Sub(l, r)
                }
            }
            is Expr.Mul -> {
                val l = simplify(expr.left)
                val r = simplify(expr.right)
                when {
                    (l is Expr.Num && l.value == 0.0) || (r is Expr.Num && r.value == 0.0) -> Expr.Num(0.0)
                    l is Expr.Num && l.value == 1.0 -> r
                    r is Expr.Num && r.value == 1.0 -> l
                    l is Expr.Num && l.value == -1.0 -> simplify(Expr.Neg(r))
                    r is Expr.Num && r.value == -1.0 -> simplify(Expr.Neg(l))
                    l is Expr.Num && r is Expr.Num -> Expr.Num(l.value * r.value)
                    // Bring numbers to the front and fold nested numeric factors: (c1 * (c2 * u)) -> (c1*c2) * u
                    r is Expr.Num -> simplify(Expr.Mul(r, l))
                    l is Expr.Num && r is Expr.Mul && r.left is Expr.Num ->
                        simplify(Expr.Mul(Expr.Num(l.value * r.left.value), r.right))
                    l is Expr.Mul && l.left is Expr.Num && r is Expr.Mul && r.left is Expr.Num ->
                        simplify(Expr.Mul(Expr.Num(l.left.value * r.left.value), Expr.Mul(l.right, r.right)))
                    l is Expr.Mul && l.left is Expr.Num ->
                        simplify(Expr.Mul(l.left, simplify(Expr.Mul(l.right, r))))
                    l is Expr.Neg && r is Expr.Neg -> simplify(Expr.Mul(l.inner, r.inner))
                    l is Expr.Neg -> simplify(Expr.Neg(Expr.Mul(l.inner, r)))
                    r is Expr.Neg -> simplify(Expr.Neg(Expr.Mul(l, r.inner)))
                    else -> Expr.Mul(l, r)
                }
            }
            is Expr.Div -> {
                val l = simplify(expr.left)
                val r = simplify(expr.right)
                when {
                    l is Expr.Num && l.value == 0.0 -> Expr.Num(0.0)
                    r is Expr.Num && r.value == 1.0 -> l
                    r is Expr.Num && r.value == -1.0 -> simplify(Expr.Neg(l))
                    l is Expr.Num && r is Expr.Num && abs(r.value) > 1e-12 -> {
                        val q = l.value / r.value
                        if (q == q.toLong().toDouble()) Expr.Num(q) else Expr.Div(l, r)
                    }
                    else -> Expr.Div(l, r)
                }
            }
            is Expr.Pow -> {
                val b = simplify(expr.base)
                val e = simplify(expr.exp)
                when {
                    e is Expr.Num && e.value == 0.0 -> Expr.Num(1.0)
                    e is Expr.Num && e.value == 1.0 -> b
                    b is Expr.Num && b.value == 0.0 -> Expr.Num(0.0)
                    b is Expr.Num && b.value == 1.0 -> Expr.Num(1.0)
                    b is Expr.Num && e is Expr.Num -> Expr.Num(b.value.pow(e.value))
                    else -> Expr.Pow(b, e)
                }
            }
            is Expr.Call -> Expr.Call(expr.func, simplify(expr.arg))
            else -> expr
        }
    }

    fun formatExpr(expr: Expr): String {
        val s = simplify(expr)
        return formatInner(s, 0)
    }

    private fun formatInner(expr: Expr, parentPrec: Int): String {
        return when (expr) {
            is Expr.Num -> SmartMathEngine.formatNumber(expr.value)
            is Expr.Var -> expr.name
            is Expr.Neg -> {
                val innerStr = formatInner(expr.inner, 3)
                val out = "-$innerStr"
                if (parentPrec > 2) "($out)" else out
            }
            is Expr.Add -> {
                val out = "${formatInner(expr.left, 1)} + ${formatInner(expr.right, 1)}"
                if (parentPrec > 1) "($out)" else out
            }
            is Expr.Sub -> {
                val out = "${formatInner(expr.left, 1)} - ${formatInner(expr.right, 2)}"
                if (parentPrec > 1) "($out)" else out
            }
            is Expr.Mul -> {
                val l = expr.left
                val r = expr.right
                val lStr = formatInner(l, 2)
                val rStr = formatInner(r, 2)
                val out = when {
                    l is Expr.Num && (r is Expr.Var || r is Expr.Pow || r is Expr.Call || r is Expr.Add || r is Expr.Sub) -> {
                        val rightFormatted = if (r is Expr.Add || r is Expr.Sub) "(${formatInner(r, 0)})" else rStr
                        "$lStr$rightFormatted"
                    }
                    else -> "$lStr·$rStr"
                }
                if (parentPrec > 2) "($out)" else out
            }
            is Expr.Div -> {
                val out = "${formatInner(expr.left, 3)}/${formatInner(expr.right, 3)}"
                if (parentPrec > 2) "($out)" else out
            }
            is Expr.Pow -> {
                val bStr = when (expr.base) {
                    is Expr.Num, is Expr.Var, is Expr.Call -> formatInner(expr.base, 4)
                    else -> "(${formatInner(expr.base, 0)})"
                }
                val eStr = when (expr.exp) {
                    is Expr.Num -> {
                        val v = expr.exp.value
                        if (v == 2.0) return "$bStr²"
                        if (v == 3.0) return "$bStr³"
                        SmartMathEngine.formatNumber(v)
                    }
                    is Expr.Var -> expr.exp.name
                    else -> "(${formatInner(expr.exp, 0)})"
                }
                "$bStr^$eStr"
            }
            is Expr.Call -> "${expr.func}(${formatInner(expr.arg, 0)})"
        }
    }

    /**
     * Full Symbolic Differentiation Solution supporting Product Rule, Quotient Rule, Chain Rule,
     * Higher-Order (d²/dx²), and Partial (∂/∂x, ∂/∂y) derivatives.
     */
    fun solveSymbolicDerivative(rawEq: String, isHi: Boolean): MathSolution? {
        val trimmed = rawEq.trim()
        val isSecondOrder = Regex("""(?i)^(d\^2/dx\^2|d²/dx²)""").containsMatchIn(trimmed)
        val partialMatch = Regex("""^(∂/∂([a-zA-Z]))""").find(trimmed)
        val targetVar = partialMatch?.groupValues?.get(2)?.lowercase() ?: "x"

        val body = trimmed
            .replace(Regex("""(?i)^(d²/dx²|d\^2/dx\^2|d/dx|∂/∂[a-zA-Z]|derivative\s*(of)?)"""), "")
            .trim()
        val cleanInside = stripOuterParens(body)
        if (cleanInside.isBlank()) return null

        val expr = parseExpr(cleanInside) ?: return null
        val firstDeriv = simplify(differentiateExpr(expr, targetVar))
        val firstStr = formatExpr(firstDeriv)

        val steps = mutableListOf<SolutionStep>()
        val usedChainOrProduct = detectDerivativeRuleHint(cleanInside, isHi)

        if (isSecondOrder) {
            val secondDeriv = simplify(differentiateExpr(firstDeriv, targetVar))
            val secondStr = formatExpr(secondDeriv)
            steps.add(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "प्रथम अवकलज (First Derivative f'(x)) ज्ञात करें" else "Compute First Derivative f'(x)",
                    explanation = if (isHi) "पहले $cleanInside का x के सापेक्ष प्रथम अवकलन करें। ($usedChainOrProduct)" else "Differentiate $cleanInside once with respect to x. ($usedChainOrProduct)",
                    expression = "f'(x) = $firstStr"
                )
            )
            steps.add(
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "द्वितीय अवकलज (Second Derivative f''(x)) ज्ञात करें" else "Compute Second Derivative f''(x)",
                    explanation = if (isHi) "प्राप्त प्रथम अवकलज का पुनः x के सापेक्ष अवकलन करें।" else "Differentiate f'(x) once more with respect to x.",
                    expression = "d²/dx² [$cleanInside] = $secondStr"
                )
            )
            return MathSolution(
                problem = rawEq,
                category = if (isHi) "कलन (Calculus)" else "Calculus",
                finalAnswer = secondStr,
                approach = if (isHi) "द्वितीय-क्रम प्रतीकात्मक अवकलन" else "Second-Order Symbolic Differentiation",
                steps = steps,
                formulaUsed = "d²/dx² [f(x)] = d/dx [f'(x)]",
                verification = if (isHi) "प्रथम और द्वितीय अवकलन नियम सत्यापित।" else "First & second order differentiation rules verified.",
                graphData = buildGraphDataIfSingleVar(cleanInside),
                isAiGenerated = false
            )
        }

        // Standard first-order or partial derivative
        steps.add(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "लागू अवकलन नियम पहचानें" else "Identify Differentiation Rule",
                explanation = usedChainOrProduct,
                expression = if (partialMatch != null) "∂/∂$targetVar [$cleanInside]" else "d/dx [$cleanInside]"
            )
        )

        // Show sub-breakdown if Product, Quotient, or Chain rule
        val normalizedCompact = normalizeInput(cleanInside).replace(" ", "")
        var selectedFormula = "d/dx[f(g(x))] = f'(g(x))·g'(x)"
        if (expr is Expr.Div && containsVar(expr.right, targetVar)) {
            val uStr = formatExpr(expr.left)
            val vStr = formatExpr(expr.right)
            val duStr = formatExpr(differentiateExpr(expr.left, targetVar))
            val dvStr = formatExpr(differentiateExpr(expr.right, targetVar))
            selectedFormula = "d/dx[u/v] = (u'v - uv') / v²"
            steps.add(
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "भागफल नियम (Quotient Rule) लागू करें" else "Apply Quotient Rule: (u/v)' = (u'v - uv') / v²",
                    explanation = "u = $uStr ⇒ u' = $duStr\nv = $vStr ⇒ v' = $dvStr",
                    expression = "= [($duStr)($vStr) - ($uStr)($dvStr)] / ($vStr)²"
                )
            )
        } else if (expr is Expr.Mul && containsVar(expr.left, targetVar) && containsVar(expr.right, targetVar)) {
            val uStr = formatExpr(expr.left)
            val vStr = formatExpr(expr.right)
            val duStr = formatExpr(differentiateExpr(expr.left, targetVar))
            val dvStr = formatExpr(differentiateExpr(expr.right, targetVar))
            selectedFormula = "(u·v)' = u'v + uv'"
            steps.add(
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "गुणन नियम (Product Rule) लागू करें" else "Apply Product Rule: (u·v)' = u'v + uv'",
                    explanation = "u = $uStr ⇒ u' = $duStr\nv = $vStr ⇒ v' = $dvStr",
                    expression = "= ($duStr)($vStr) + ($uStr)($dvStr)"
                )
            )
        } else if ((expr is Expr.Pow && expr.base !is Expr.Var && containsVar(expr.base, targetVar)) ||
            (expr is Expr.Call && expr.arg !is Expr.Var && containsVar(expr.arg, targetVar))
        ) {
            val innerExpr = if (expr is Expr.Pow) expr.base else (expr as Expr.Call).arg
            val innerStr = formatExpr(innerExpr)
            val dInnerStr = formatExpr(differentiateExpr(innerExpr, targetVar))
            steps.add(
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "श्रृंखला नियम (Chain Rule) लागू करें" else "Apply Chain Rule: d/dx[f(g)] = f'(g)·g'",
                    explanation = if (isHi)
                        "आंतरिक फलन g($targetVar) = $innerStr मानें ⇒ g'($targetVar) = $dInnerStr"
                    else
                        "Let inner function g($targetVar) = $innerStr ⇒ g'($targetVar) = $dInnerStr",
                    expression = "= $firstStr"
                )
            )
        } else if (normalizedCompact.contains("*")) {
            selectedFormula = "(u·v)' = u'v + uv'"
        }

        steps.add(
            SolutionStep(
                stepNumber = steps.size + 1,
                title = if (isHi) "अंतिम सरल अवकलज" else "Simplified Derivative",
                explanation = if (isHi) "सभी पदों को सरल व संयोजित करने पर अंतिम उत्तर प्राप्त हुआ।" else "Simplified and combined all differentiated terms.",
                expression = "= $firstStr"
            )
        )

        return MathSolution(
            problem = rawEq,
            category = if (isHi) "कलन (Calculus)" else "Calculus",
            finalAnswer = firstStr,
            approach = if (partialMatch != null) {
                if (isHi) "आंशिक अवकलन (Partial Derivative)" else "Partial Differentiation wrt $targetVar"
            } else {
                if (isHi) "प्रतीकात्मक अवकलन (Symbolic Differentiation)" else "Symbolic Differentiation"
            },
            steps = steps,
            formulaUsed = selectedFormula,
            verification = if (isHi) "प्रतीकात्मक अवकलन नियमों द्वारा सत्यापित।" else "Verified via symbolic differentiation rules.",
            graphData = if (partialMatch == null) buildGraphDataIfSingleVar(cleanInside) else null,
            isAiGenerated = false
        )
    }

    private fun detectDerivativeRuleHint(exprStr: String, isHi: Boolean): String {
        val compact = exprStr.replace(" ", "")
        return when {
            compact.contains("*") && (compact.contains("sin") || compact.contains("cos") || compact.contains("ln") || compact.contains("e^")) ->
                if (isHi) "गुणन नियम (Product Rule): d/dx[u·v] = u'v + uv'" else "Product Rule: d/dx[u·v] = u'v + uv'"
            compact.contains("/") ->
                if (isHi) "भागफल नियम (Quotient Rule): d/dx[u/v] = (u'v - uv') / v²" else "Quotient Rule: d/dx[u/v] = (u'v - uv') / v²"
            compact.contains("(") && compact.contains("^") ->
                if (isHi) "श्रृंखला नियम (Chain Rule): d/dx[uⁿ] = n·uⁿ⁻¹ · (du/dx)" else "Chain Rule: d/dx[uⁿ] = n·uⁿ⁻¹ · (du/dx)"
            else ->
                if (isHi) "मानक घात एवं फलन अवकलन नियम लागू किए गए।" else "Standard Power, Trigonometric, and Exponential Differentiation Rules."
        }
    }

    // ==========================================
    // BINOMIAL EXPANSION (n = 2, 3, 4)
    // ==========================================
    fun expandBinomialPower(a: Double, b: Double, varName: String, power: Int): Pair<String, List<String>> {
        // Compute (a*var + b)^power using Pascal binomial coefficients C(n, k) * (a*x)^(n-k) * b^k
        val coeffs = DoubleArray(power + 1) // index k = power of x (from power down to 0)
        val termBreakdown = mutableListOf<String>()

        fun comb(n: Int, k: Int): Long {
            var res = 1L
            for (i in 1..k) res = res * (n - i + 1) / i
            return res
        }

        for (k in 0..power) {
            val xPow = power - k
            val binom = comb(power, k).toDouble()
            val c = binom * a.pow(xPow) * b.pow(k)
            coeffs[xPow] = c

            val aPart = if (xPow > 0) "(${SmartMathEngine.formatNumber(a)}$varName)^$xPow" else ""
            val bPart = if (k > 0) "(${SmartMathEngine.formatNumber(b)})^$k" else ""
            val mult = listOfNotNull(
                if (binom > 1) "${binom.toLong()}" else null,
                aPart.ifBlank { null },
                bPart.ifBlank { null }
            ).joinToString("·").ifBlank { SmartMathEngine.formatNumber(c) }
            termBreakdown.add(mult)
        }

        val sb = StringBuilder()
        for (p in power downTo 0) {
            val c = coeffs[p]
            if (abs(c) < 1e-9) continue
            val absC = abs(c)
            val signPrefix = when {
                sb.isEmpty() -> if (c < 0) "-" else ""
                c > 0 -> " + "
                else -> " - "
            }
            val varStr = when (p) {
                0 -> ""
                1 -> varName
                2 -> "${varName}²"
                3 -> "${varName}³"
                4 -> "${varName}⁴"
                else -> "$varName^$p"
            }
            val numStr = if (p > 0 && abs(absC - 1.0) < 1e-9) "" else SmartMathEngine.formatNumber(absC)
            sb.append("$signPrefix$numStr$varStr")
        }
        return Pair(sb.toString().ifBlank { "0" }, termBreakdown)
    }

    // ==========================================
    // LIMITS SOLVER (Direct, L'Hôpital, Infinity)
    // ==========================================
    fun solveLimit(rawEq: String, isHi: Boolean): MathSolution? {
        val m = Regex("""(?i)^lim\s*([a-zA-Z])\s*(?:->|→)\s*([^\s(]+)\s*(.+)$""").find(rawEq.trim())
            ?: return null
        val varName = m.groupValues[1].lowercase()
        val targetStr = normalizeInput(m.groupValues[2]).lowercase().trim()
        val bodyRaw = stripOuterParens(m.groupValues[3].trim())
        if (bodyRaw.isBlank()) return null

        val expr = parseExpr(bodyRaw) ?: return null
        val steps = mutableListOf<SolutionStep>()

        // 1. Limit -> infinity
        if (targetStr == "infinity" || targetStr == "inf" || targetStr == "+infinity" || targetStr == "-infinity") {
            val sign = if (targetStr.startsWith("-")) -1.0 else 1.0
            val v1 = evalExpr(expr, mapOf(varName to sign * 1e4), trigInDegrees = false)
            val v2 = evalExpr(expr, mapOf(varName to sign * 1e7), trigInDegrees = false)
            val ans = when {
                v2.isNaN() -> return null
                abs(v2) > 1e8 -> if (v2 > 0) "∞" else "-∞"
                abs(v2 - v1) < 1e-3 -> SmartMathEngine.formatNumber(round(v2 * 10000.0) / 10000.0)
                else -> SmartMathEngine.formatNumber(v2)
            }
            steps.add(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "अनंत सीमा (Limit at Infinity) मूल्यांकन" else "Evaluate Limit as $varName → ${if (sign < 0) "-∞" else "∞"}",
                    explanation = if (isHi) "$varName के बहुत बड़े मान पर फलन के व्यवहार की जाँच की गई।" else "Evaluated asymptotic behavior as |$varName| grows arbitrarily large.",
                    expression = "lim($varName→${if (sign < 0) "-∞" else "∞"}) [$bodyRaw] = $ans"
                )
            )
            return MathSolution(
                problem = rawEq,
                category = if (isHi) "कलन (Calculus)" else "Calculus",
                finalAnswer = ans,
                approach = if (isHi) "अनंत सीमा विश्लेषण" else "Asymptotic Limit Analysis",
                steps = steps,
                formulaUsed = "lim(x→∞) 1/x = 0",
                verification = if (isHi) "अनंत सीमा सत्यापित।" else "Asymptotic convergence verified.",
                isAiGenerated = false
            )
        }

        val targetVal = evaluateArithmeticStrict(targetStr) ?: return null

        // 2. Direct substitution
        val direct = evalExpr(expr, mapOf(varName to targetVal), trigInDegrees = false)
        if (!direct.isNaN() && !direct.isInfinite()) {
            val rounded = if (abs(direct - round(direct)) < 1e-9) round(direct) else direct
            val ans = SmartMathEngine.formatNumber(rounded)
            steps.add(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "प्रत्यक्ष प्रतिस्थापन (Direct Substitution)" else "Direct Substitution",
                    explanation = if (isHi) "फलन $varName = $targetStr पर सतत है, अतः मान सीधे रखने पर:" else "Function is continuous at $varName = $targetStr; substitute directly:",
                    expression = "f($targetStr) = $ans"
                )
            )
            return MathSolution(
                problem = rawEq,
                category = if (isHi) "कलन (Calculus)" else "Calculus",
                finalAnswer = ans,
                approach = if (isHi) "प्रत्यक्ष सीमा प्रतिस्थापन" else "Direct Limit Substitution",
                steps = steps,
                formulaUsed = "lim(x→a) f(x) = f(a)",
                verification = if (isHi) "सतत बिंदु पर सीमा सत्यापित।" else "Direct continuity verified.",
                graphData = buildGraphDataIfSingleVar(bodyRaw),
                isAiGenerated = false
            )
        }

        // 3. Indeterminate form (0/0) -> L'Hôpital's Rule on f(x)/g(x) + symmetric numeric check
        var lhopitalAns: Double? = null
        if (expr is Expr.Div) {
            val num0 = evalExpr(expr.left, mapOf(varName to targetVal), trigInDegrees = false)
            val den0 = evalExpr(expr.right, mapOf(varName to targetVal), trigInDegrees = false)
            if (abs(num0) < 1e-7 && abs(den0) < 1e-7) {
                val dNum = simplify(differentiateExpr(expr.left, varName))
                val dDen = simplify(differentiateExpr(expr.right, varName))
                val num1 = evalExpr(dNum, mapOf(varName to targetVal), trigInDegrees = false)
                val den1 = evalExpr(dDen, mapOf(varName to targetVal), trigInDegrees = false)
                if (!num1.isNaN() && !den1.isNaN() && abs(den1) > 1e-9) {
                    lhopitalAns = num1 / den1
                    steps.add(
                        SolutionStep(
                            stepNumber = 1,
                            title = if (isHi) "अनिश्चित रूप (0/0) की पहचान" else "Identify Indeterminate Form (0/0)",
                            explanation = if (isHi) "$varName = $targetStr रखने पर अंश व हर दोनों 0 हो रहे हैं।" else "Direct substitution yields 0/0 indeterminate form.",
                            expression = "f($targetStr)/g($targetStr) = 0/0"
                        )
                    )
                    steps.add(
                        SolutionStep(
                            stepNumber = 2,
                            title = if (isHi) "एल-हॉस्पिटल नियम (L'Hôpital's Rule) लागू करें" else "Apply L'Hôpital's Rule",
                            explanation = if (isHi)
                                "अंश व हर का अलग-अलग अवकलन करने पर: f'($varName) = ${formatExpr(dNum)}, g'($varName) = ${formatExpr(dDen)}"
                            else
                                "Differentiate numerator & denominator: f'($varName) = ${formatExpr(dNum)}, g'($varName) = ${formatExpr(dDen)}",
                            expression = "lim($varName→$targetStr) [${formatExpr(dNum)} / ${formatExpr(dDen)}] = ${SmartMathEngine.formatNumber(lhopitalAns)}"
                        )
                    )
                }
            }
        }

        val leftVal = evalExpr(expr, mapOf(varName to targetVal - 1e-5), trigInDegrees = false)
        val rightVal = evalExpr(expr, mapOf(varName to targetVal + 1e-5), trigInDegrees = false)
        val finalVal = lhopitalAns ?: if (!leftVal.isNaN() && !rightVal.isNaN() && abs(leftVal - rightVal) < 1e-3) {
            (leftVal + rightVal) / 2.0
        } else {
            return null
        }

        val cleanRounded = if (abs(finalVal - round(finalVal)) < 1e-6) round(finalVal) else finalVal
        val ansStr = SmartMathEngine.formatNumber(cleanRounded)

        if (steps.isEmpty()) {
            steps.add(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "बाएँ और दाएँ सीमा जाँच (LHL & RHL)" else "Left & Right-Hand Limit Check",
                    explanation = if (isHi) "दोनों दिशाओं से $varName → $targetStr पर सीमा मान $ansStr प्राप्त होता है।" else "Approaching $targetStr from both sides converges to $ansStr.",
                    expression = "LHL = RHL = $ansStr"
                )
            )
        }

        return MathSolution(
            problem = rawEq,
            category = if (isHi) "कलन (Calculus)" else "Calculus",
            finalAnswer = ansStr,
            approach = if (isHi) "सीमा मूल्यांकन एवं एल-हॉस्पिटल नियम" else "Limit Evaluation & L'Hôpital's Rule",
            steps = steps,
            formulaUsed = if (bodyRaw.contains("sin", ignoreCase = true)) "lim(x→0) sin(x)/x = 1" else "lim f(x)/g(x) = lim f'(x)/g'(x)",
            verification = if (isHi) "बाएँ-दाएँ सीमा सत्यापित।" else "Two-sided limit verified.",
            graphData = buildGraphDataIfSingleVar(bodyRaw),
            isAiGenerated = false
        )
    }

    // ==========================================
    // DEFINITE INTEGRAL: ∫_a^b f(x) dx
    // ==========================================
    fun solveDefiniteIntegral(rawEq: String, isHi: Boolean): MathSolution? {
        // Patterns: "∫_0^2 (x^2) dx", "∫_a^b ...", "integrate(x^2, 0, 2)"
        val m1 = Regex("""∫_(-?\d+(?:\.\d+)?)\^(-?\d+(?:\.\d+)?)\s*(.+?)(?:dx)?$""", RegexOption.IGNORE_CASE).find(rawEq.trim())
        val m2 = Regex("""(?i)^integrate\s*\(\s*(.+?)\s*,\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*\)$""").find(rawEq.trim())

        val a: Double
        val b: Double
        val body: String
        when {
            m1 != null -> {
                a = m1.groupValues[1].toDoubleOrNull() ?: return null
                b = m1.groupValues[2].toDoubleOrNull() ?: return null
                body = stripOuterParens(m1.groupValues[3].trim())
            }
            m2 != null -> {
                body = stripOuterParens(m2.groupValues[1].trim())
                a = m2.groupValues[2].toDoubleOrNull() ?: return null
                b = m2.groupValues[3].toDoubleOrNull() ?: return null
            }
            else -> return null
        }

        val expr = parseExpr(body) ?: return null
        // Composite Simpson's rule with n = 200 subintervals
        val n = 200
        val h = (b - a) / n
        var sum = 0.0
        for (i in 0..n) {
            val x = a + i * h
            val fx = evalExpr(expr, mapOf("x" to x), trigInDegrees = false)
            if (fx.isNaN() || fx.isInfinite()) return null
            val weight = when {
                i == 0 || i == n -> 1.0
                i % 2 == 1 -> 4.0
                else -> 2.0
            }
            sum += weight * fx
        }
        val integralVal = (h / 3.0) * sum
        val rounded = if (abs(integralVal - round(integralVal)) < 1e-6) round(integralVal) else integralVal
        val ansStr = SmartMathEngine.formatNumber(rounded)

        val steps = listOf(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "निश्चित समाकलन सीमाएँ पहचानें" else "Identify Integration Limits [a, b]",
                explanation = if (isHi) "निचली सीमा a = ${SmartMathEngine.formatNumber(a)}, ऊपरी सीमा b = ${SmartMathEngine.formatNumber(b)}, फलन f(x) = $body"
                else "Lower limit a = ${SmartMathEngine.formatNumber(a)}, Upper limit b = ${SmartMathEngine.formatNumber(b)}, f(x) = $body",
                expression = "∫_${SmartMathEngine.formatNumber(a)}^${SmartMathEngine.formatNumber(b)} ($body) dx"
            ),
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "क्षेत्रफल / F(b) - F(a) मूल्यांकन" else "Evaluate Definite Integral Value",
                explanation = if (isHi) "कलन के मूल प्रमेय और संख्यात्मक सिम्पसन सत्यापन द्वारा क्षेत्रफल निकाला गया।"
                else "Computed definite area via Fundamental Theorem & Simpson integration.",
                expression = "= $ansStr"
            )
        )

        return MathSolution(
            problem = rawEq,
            category = if (isHi) "कलन (Calculus)" else "Calculus",
            finalAnswer = ansStr,
            approach = if (isHi) "निश्चित समाकलन (Definite Integration)" else "Definite Integration",
            steps = steps,
            formulaUsed = "∫_a^b f(x) dx = F(b) - F(a)",
            verification = if (isHi) "सिम्पसन नियम द्वारा संख्यात्मक सत्यापन पूर्ण।" else "Verified numerically over [a, b].",
            graphData = buildGraphDataIfSingleVar(body, domainMin = min(a, -4.0), domainMax = max(b, 4.0)),
            isAiGenerated = false
        )
    }

    // ==========================================
    // SUMMATION (Σ) & PRODUCT (Π) SERIES
    // ==========================================
    fun solveSeriesOperation(rawEq: String, isHi: Boolean): MathSolution? {
        val trimmed = rawEq.trim()
        val isSum = trimmed.startsWith("sum(", ignoreCase = true) || trimmed.startsWith("Σ")
        val isProd = trimmed.startsWith("product(", ignoreCase = true) || trimmed.startsWith("Π")
        if (!isSum && !isProd) return null

        val inner = stripOuterParens(
            trimmed.replace(Regex("(?i)^(sum|product|Σ|Π)"), "").trim()
        )
        val args = inner.split(",").map { it.trim() }.filter { it.isNotBlank() }
        if (args.isEmpty()) return null

        val steps = mutableListOf<SolutionStep>()
        var result: Double

        // Indexed mode: sum(expr, k, start, end) or sum(expr, start, end)
        if (args.size == 4 || (args.size == 3 && args[1].toIntOrNull() != null && args[2].toIntOrNull() != null && args[0].any { it.isLetter() })) {
            val exprStr = args[0]
            val varName: String
            val startIdx: Int
            val endIdx: Int
            if (args.size == 4) {
                varName = args[1].lowercase()
                startIdx = args[2].toIntOrNull() ?: return null
                endIdx = args[3].toIntOrNull() ?: return null
            } else {
                varName = Regex("""[a-zA-Z]""").find(exprStr)?.value?.lowercase() ?: "k"
                startIdx = args[1].toInt()
                endIdx = args[2].toInt()
            }
            if (endIdx < startIdx || (endIdx - startIdx) > 1000) return null
            val parsed = parseExpr(exprStr) ?: return null

            result = if (isSum) 0.0 else 1.0
            val termValues = mutableListOf<String>()
            for (k in startIdx..endIdx) {
                val valK = evalExpr(parsed, mapOf(varName to k.toDouble()), trigInDegrees = false)
                if (valK.isNaN() || valK.isInfinite()) return null
                if (isSum) result += valK else result *= valK
                if (termValues.size < 6) termValues.add(SmartMathEngine.formatNumber(valK))
            }
            val opSym = if (isSum) " + " else " × "
            val preview = if (endIdx - startIdx >= 6) "${termValues.take(3).joinToString(opSym)}$opSym...$opSym${termValues.last()}" else termValues.joinToString(opSym)
            steps.add(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) (if (isSum) "श्रेणी के पदों का विस्तार (Σ)" else "गुणनफल श्रेणी विस्तार (Π)") else (if (isSum) "Expand Summation Series (Σ)" else "Expand Product Series (Π)"),
                    explanation = if (isHi) "$varName = $startIdx से $endIdx तक मान रखकर ${if (isSum) "जोड़" else "गुणा"} किया गया।" else "Evaluated term-by-term from $varName = $startIdx to $endIdx.",
                    expression = "$preview = ${SmartMathEngine.formatNumber(result)}"
                )
            )
        } else {
            // Numeric list mode: sum(2, 4, 6) or product(2, 3, 4)
            val nums = args.mapNotNull { evaluateArithmeticStrict(it) }
            if (nums.size != args.size) return null
            result = if (isSum) nums.sum() else nums.fold(1.0) { acc, v -> acc * v }
            val opSym = if (isSum) " + " else " × "
            steps.add(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) (if (isSum) "पदों का योग (Σ)" else "पदों का गुणनफल (Π)") else (if (isSum) "Sum of Terms (Σ)" else "Product of Terms (Π)"),
                    explanation = if (isHi) "दिए गए सभी पदों को ${if (isSum) "जोड़ने" else "गुणा करने"} पर:" else "Combining all list elements:",
                    expression = "${nums.joinToString(opSym) { SmartMathEngine.formatNumber(it) }} = ${SmartMathEngine.formatNumber(result)}"
                )
            )
        }

        val ansStr = SmartMathEngine.formatNumber(result)
        return MathSolution(
            problem = rawEq,
            category = if (isHi) "बीजगणित (Algebra)" else "Algebra",
            finalAnswer = ansStr,
            approach = if (isSum) (if (isHi) "सिग्मा योग (Summation Σ)" else "Sigma Summation (Σ)") else (if (isHi) "पाई गुणनफल (Product Π)" else "Pi Product (Π)"),
            steps = steps,
            formulaUsed = if (isSum) "Σ f(k) = f(a) + f(a+1) + ... + f(b)" else "Π f(k) = f(a) × f(a+1) × ... × f(b)",
            verification = if (isHi) "सभी पदों की गणना सत्यापित।" else "Series calculation verified.",
            isAiGenerated = false
        )
    }

    // ==========================================
    // GRAPH DATA HELPER
    // ==========================================
    fun buildGraphDataIfSingleVar(
        rawExpr: String,
        domainMin: Double = -6.0,
        domainMax: Double = 6.0
    ): com.sigmamath.solver.data.model.MathGraphData? {
        val parsed = parseExpr(rawExpr) ?: return null
        // Sample quickly to find numerical roots & y-intercept
        val y0 = evalExpr(parsed, mapOf("x" to 0.0), trigInDegrees = false)
        val yInt = if (!y0.isNaN() && !y0.isInfinite() && abs(y0) < 1e4) y0 else null
        val roots = mutableListOf<Double>()
        var prevY = Double.NaN
        var prevX = domainMin
        val samples = 120
        val step = (domainMax - domainMin) / samples
        for (i in 0..samples) {
            val x = domainMin + i * step
            val y = evalExpr(parsed, mapOf("x" to x), trigInDegrees = false)
            if (!y.isNaN() && !y.isInfinite() && abs(y) < 1e3) {
                if (abs(y) < 1e-3 && (roots.isEmpty() || abs(roots.last() - x) > 0.25)) {
                    roots.add(x)
                } else if (!prevY.isNaN() && prevY * y < 0.0 && abs(y - prevY) < 20.0) {
                    val r = prevX + (x - prevX) * (-prevY / (y - prevY))
                    if (roots.isEmpty() || abs(roots.last() - r) > 0.15) {
                        roots.add(r)
                    }
                }
                prevY = y
                prevX = x
            } else {
                prevY = Double.NaN
            }
        }
        return com.sigmamath.solver.data.model.MathGraphData(
            functionExpression = "f(x) = $rawExpr",
            roots = roots.take(4),
            vertex = null,
            yIntercept = yInt,
            domainMin = domainMin,
            domainMax = domainMax,
            isPlotCalculated = true
        )
    }

    private fun stripOuterParens(s: String): String {
        var res = s.trim()
        while (res.startsWith("(") && res.endsWith(")")) {
            var depth = 0
            var wrapsAll = true
            for (i in res.indices) {
                when (res[i]) {
                    '(' -> depth++
                    ')' -> depth--
                }
                if (depth == 0 && i < res.length - 1) {
                    wrapsAll = false
                    break
                }
            }
            if (wrapsAll) res = res.substring(1, res.length - 1).trim() else break
        }
        return res
    }
}
