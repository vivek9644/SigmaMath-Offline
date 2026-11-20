package com.sigmamath.solver.data.repository

import com.sigmamath.solver.data.model.MathFormula

object FormulaRepository {

    val categories: List<String> = listOf(
        "All",
        "Bookmarked",
        "Custom",
        "Algebra",
        "Calculus",
        "Trigonometry",
        "Geometry",
        "Mensuration",
        "Coordinate",
        "Sequences",
        "Probability",
        "Matrices",
        "Logarithms"
    )

    val editableCategories: List<String> = listOf(
        "Algebra",
        "Calculus",
        "Trigonometry",
        "Geometry",
        "Mensuration",
        "Coordinate",
        "Sequences",
        "Probability",
        "Matrices",
        "Logarithms",
        "Custom"
    )

    fun localizedCategory(category: String, isHindi: Boolean): String {
        if (!isHindi) {
            return when (category) {
                "Bookmarked" -> "★ Saved"
                "Coordinate" -> "Coordinate Geo"
                "Sequences" -> "AP / GP Series"
                "Probability" -> "Prob & Stats"
                else -> category
            }
        }
        return when (category) {
            "All" -> "सभी"
            "Bookmarked" -> "★ बुकमार्क"
            "Custom" -> "मेरे सूत्र"
            "Algebra" -> "बीजगणित"
            "Calculus" -> "कलन"
            "Trigonometry" -> "त्रिकोणमिति"
            "Geometry" -> "ज्यामिति"
            "Mensuration" -> "क्षेत्रमिति (3D)"
            "Coordinate" -> "निर्देशांक ज्यामिति"
            "Sequences" -> "श्रेढ़ी (AP/GP)"
            "Probability" -> "प्रायिकता व सांख्यिकी"
            "Matrices" -> "आव्यूह"
            "Logarithms" -> "लघुगणक"
            else -> category
        }
    }

    val formulas = listOf(
        // ==================== ALGEBRA (10) ====================
        MathFormula(
            id = "alg_1",
            title = "Quadratic Formula (Sridharacharya)",
            titleHi = "द्विघात सूत्र (श्रीधराचार्य सूत्र)",
            category = "Algebra",
            formula = "x = (-b ± √(b² - 4ac)) / (2a)",
            description = "Finds exact real or complex roots of any quadratic equation ax² + bx + c = 0.",
            descriptionHi = "किसी भी द्विघात समीकरण ax² + bx + c = 0 के वास्तविक या सम्मिश्र मूल ज्ञात करने का सार्वत्रिक सूत्र।",
            example = "x^2 - 5x + 6 = 0"
        ),
        MathFormula(
            id = "alg_2",
            title = "Sum & Product of Roots",
            titleHi = "मूलों का योग एवं गुणनफल",
            category = "Algebra",
            formula = "α + β = -b/a,   α·β = c/a",
            description = "Vieta's relations connecting roots α, β directly to coefficients of ax² + bx + c = 0.",
            descriptionHi = "द्विघात समीकरण के मूलों α, β का योगफल (-b/a) और गुणनफल (c/a) निकालने के लिए।",
            example = "2x^2 - 7x + 3 = 0"
        ),
        MathFormula(
            id = "alg_3",
            title = "Square of a Sum",
            titleHi = "योग का वर्ग सर्वसमिका",
            category = "Algebra",
            formula = "(a + b)² = a² + 2ab + b²",
            description = "Expands the square of a binomial sum.",
            descriptionHi = "दो पदों के योग का पूर्ण वर्ग विस्तार करने के लिए।",
            example = "(x + 4)^2"
        ),
        MathFormula(
            id = "alg_4",
            title = "Square of a Difference",
            titleHi = "अंतर का वर्ग सर्वसमिका",
            category = "Algebra",
            formula = "(a - b)² = a² - 2ab + b²",
            description = "Expands the square of a binomial difference.",
            descriptionHi = "दो पदों के अंतर का पूर्ण वर्ग विस्तार करने के लिए।",
            example = "(2x - 3)^2"
        ),
        MathFormula(
            id = "alg_5",
            title = "Difference of Squares",
            titleHi = "वर्गों का अंतर",
            category = "Algebra",
            formula = "a² - b² = (a - b)(a + b)",
            description = "Factors the difference between two perfect squares instantaneously.",
            descriptionHi = "दो वर्गों के अंतर के तुरंत गुणनखंड करने का सूत्र।",
            example = "(x - 5)(x + 5)"
        ),
        MathFormula(
            id = "alg_6",
            title = "Cube of a Sum",
            titleHi = "योग का घन सर्वसमिका",
            category = "Algebra",
            formula = "(a + b)³ = a³ + 3a²b + 3ab² + b³",
            description = "Expands the cube of a sum of two terms.",
            descriptionHi = "दो पदों के योग का घन विस्तार करने का सूत्र।",
            example = "(x + 2)^3"
        ),
        MathFormula(
            id = "alg_7",
            title = "Cube of a Difference",
            titleHi = "अंतर का घन सर्वसमिका",
            category = "Algebra",
            formula = "(a - b)³ = a³ - 3a²b + 3ab² - b³",
            description = "Expands the cube of a difference of two terms.",
            descriptionHi = "दो पदों के अंतर का घन विस्तार करने का सूत्र।",
            example = "(x - 3)^3"
        ),
        MathFormula(
            id = "alg_8",
            title = "Sum & Difference of Cubes",
            titleHi = "घनों का योग व अंतर",
            category = "Algebra",
            formula = "a³ ± b³ = (a ± b)(a² ∓ ab + b²)",
            description = "Factorization identity for sum or difference of two cubes.",
            descriptionHi = "दो घनों के योग या अंतर का गुणनखंड करने हेतु महत्वपूर्ण सूत्र।",
            example = "x^3 - 8"
        ),
        MathFormula(
            id = "alg_9",
            title = "Laws of Exponents",
            titleHi = "घातांक के नियम",
            category = "Algebra",
            formula = "a^m · a^n = a^(m+n),  (a^m)^n = a^(mn),  a^(-n) = 1/a^n",
            description = "Core exponent rules for simplifying powers and scientific notation.",
            descriptionHi = "समान आधार वाली घातों के गुणा, भाग व ऋणात्मक घात को सरल करने के नियम।",
            example = "2^5 * 2^3"
        ),
        MathFormula(
            id = "alg_10",
            title = "Binomial Theorem",
            titleHi = "द्विपद प्रमेय (Binomial Theorem)",
            category = "Algebra",
            formula = "(a + b)^n = Σ nCr · a^(n-r) · b^r",
            description = "General expansion for any positive integer power of a binomial.",
            descriptionHi = "किसी भी धन पूर्णांक घात n के लिए द्विपद व्यंजक का विस्तार सूत्र।",
            example = "(x + 1)^4"
        ),

        // ==================== CALCULUS (10) ====================
        MathFormula(
            id = "calc_1",
            title = "Power Rule (Derivative)",
            titleHi = "अवकलन का घात नियम",
            category = "Calculus",
            formula = "d/dx (x^n) = n · x^(n-1)",
            description = "Differentiates any power function of x.",
            descriptionHi = "x की किसी भी घात का अवकलज (Derivative) निकालने का मूल नियम।",
            example = "d/dx(3x^4 - 5x^2 + 7x)"
        ),
        MathFormula(
            id = "calc_2",
            title = "Product Rule",
            titleHi = "अवकलन का गुणनफल नियम",
            category = "Calculus",
            formula = "d/dx (u · v) = u'·v + u·v'",
            description = "Differentiates the product of two functions u(x) and v(x).",
            descriptionHi = "दो फलनों के गुणनफल का अवकलन निकालने का नियम।",
            example = "d/dx(x * sin(x))"
        ),
        MathFormula(
            id = "calc_3",
            title = "Quotient Rule",
            titleHi = "अवकलन का भागफल नियम",
            category = "Calculus",
            formula = "d/dx (u / v) = (u'·v - u·v') / v²",
            description = "Differentiates a ratio of two differentiable functions.",
            descriptionHi = "अंश व हर के रूप में लिखे फलनों का अवकलन निकालने के लिए।",
            example = "d/dx(sin(x) / x)"
        ),
        MathFormula(
            id = "calc_4",
            title = "Chain Rule",
            titleHi = "श्रृंखला नियम (Chain Rule)",
            category = "Calculus",
            formula = "d/dx [f(g(x))] = f'(g(x)) · g'(x)",
            description = "Differentiates composite functions layer by layer.",
            descriptionHi = "संयुक्त फलनों (Composite Functions) का अवकलन निकालने की विधि।",
            example = "d/dx(sin(2x))"
        ),
        MathFormula(
            id = "calc_5",
            title = "Derivatives of Trig & Exp",
            titleHi = "त्रिकोणमितीय व चरघातांकी अवकलज",
            category = "Calculus",
            formula = "d/dx(sin x)=cos x,  d/dx(cos x)=-sin x,  d/dx(e^x)=e^x,  d/dx(ln x)=1/x",
            description = "Essential standard derivatives for JEE & board calculus.",
            descriptionHi = "साइन, कॉस, e^x और ln(x) के मानक अवकलन सूत्र।",
            example = "d/dx(sin(x) + e^x)"
        ),
        MathFormula(
            id = "calc_6",
            title = "Power Rule (Integration)",
            titleHi = "समाकलन का घात नियम",
            category = "Calculus",
            formula = "∫ x^n dx = (x^(n+1)) / (n + 1) + C   (n ≠ -1)",
            description = "Computes the indefinite antiderivative of x^n.",
            descriptionHi = "x की घात n (जहाँ n ≠ -1) का अनिश्चित समाकलन।",
            example = "∫(4x^3 + 2x)dx"
        ),
        MathFormula(
            id = "calc_7",
            title = "Integration by Parts (ILATE)",
            titleHi = "खंडशः समाकलन (Integration by Parts)",
            category = "Calculus",
            formula = "∫ u dv = u·v - ∫ v du",
            description = "Integrates products of functions prioritizing u by ILATE.",
            descriptionHi = "दो फलनों के गुणनफल का समाकलन करने हेतु खंडशः सूत्र (ILATE क्रम)।",
            example = "∫(x * e^x)dx"
        ),
        MathFormula(
            id = "calc_8",
            title = "Fundamental Theorem of Calculus",
            titleHi = "कलन की मूलभूत प्रमेय (निश्चित समाकलन)",
            category = "Calculus",
            formula = "∫_a^b f(x) dx = F(b) - F(a)",
            description = "Evaluates definite integrals and signed area under a curve from a to b.",
            descriptionHi = "सीमा a से b के बीच वक्र के नीचे का क्षेत्रफल व निश्चित समाकलन।",
            example = "∫_0^2 (x^2) dx"
        ),
        MathFormula(
            id = "calc_9",
            title = "Standard Trigonometric Limit",
            titleHi = "मानक त्रिकोणमितीय सीमा",
            category = "Calculus",
            formula = "lim (x→0) [ sin(x) / x ] = 1",
            description = "Fundamental small-angle limit in radians (x → 0).",
            descriptionHi = "जब x शून्य की ओर अग्रसर हो, sin(x)/x की सीमा सदैव 1 होती है।",
            example = "lim x->0 (sin(x)/x)"
        ),
        MathFormula(
            id = "calc_10",
            title = "L'Hôpital's Rule",
            titleHi = "एल-हॉस्पिटल नियम (L'Hôpital Rule)",
            category = "Calculus",
            formula = "lim f(x)/g(x) = lim f'(x)/g'(x)   [0/0 or ∞/∞]",
            description = "Resolves indeterminate 0/0 or ∞/∞ limits by differentiating numerator & denominator.",
            descriptionHi = "0/0 या ∞/∞ अनिर्धार्य रूपों में अंश व हर का पृथक अवकलन कर सीमा निकालें।",
            example = "lim x->0 ((e^x - 1)/x)"
        ),

        // ==================== TRIGONOMETRY (10) ====================
        MathFormula(
            id = "trig_1",
            title = "Pythagorean Identity (sin & cos)",
            titleHi = "पाइथागोरस सर्वसमिका (sin व cos)",
            category = "Trigonometry",
            formula = "sin²(θ) + cos²(θ) = 1",
            description = "Fundamental identity from the unit circle valid for every real angle θ.",
            descriptionHi = "इकाई वृत्त पर आधारित त्रिकोणमिति की सबसे प्रमुख सर्वसमिका।",
            example = "sin(45)^2 + cos(45)^2"
        ),
        MathFormula(
            id = "trig_2",
            title = "Secant & Cosecant Identities",
            titleHi = "सेकैंट व कोसेकैंट सर्वसमिकाएँ",
            category = "Trigonometry",
            formula = "1 + tan²(θ) = sec²(θ),   1 + cot²(θ) = csc²(θ)",
            description = "Reciprocal Pythagorean identities used heavily in simplification & integration.",
            descriptionHi = "tan/sec तथा cot/csc से जुड़ी मानक त्रिकोणमितीय सर्वसमिकाएँ।",
            example = "1 + tan(45)^2"
        ),
        MathFormula(
            id = "trig_3",
            title = "Angle Addition (Sine)",
            titleHi = "कोण योग सूत्र (Sine)",
            category = "Trigonometry",
            formula = "sin(A ± B) = sin(A)cos(B) ± cos(A)sin(B)",
            description = "Computes sine of sum or difference of two angles.",
            descriptionHi = "दो कोणों के योग या अंतर का साइन (sin) ज्ञात करने का सूत्र।",
            example = "sin(30) * cos(60) + cos(30) * sin(60)"
        ),
        MathFormula(
            id = "trig_4",
            title = "Angle Addition (Cosine)",
            titleHi = "कोण योग सूत्र (Cosine)",
            category = "Trigonometry",
            formula = "cos(A ± B) = cos(A)cos(B) ∓ sin(A)sin(B)",
            description = "Computes cosine of sum or difference of two angles.",
            descriptionHi = "दो कोणों के योग या अंतर का कॉस (cos) ज्ञात करने का सूत्र।",
            example = "cos(60) * cos(30) - sin(60) * sin(30)"
        ),
        MathFormula(
            id = "trig_5",
            title = "Angle Addition (Tangent)",
            titleHi = "कोण योग सूत्र (Tangent)",
            category = "Trigonometry",
            formula = "tan(A ± B) = (tan A ± tan B) / (1 ∓ tan A · tan B)",
            description = "Tangent of compound angle A + B or A - B.",
            descriptionHi = "दो कोणों के योग या अंतर का tan निकालने का सूत्र।",
            example = "tan(45)"
        ),
        MathFormula(
            id = "trig_6",
            title = "Double Angle (Sine)",
            titleHi = "द्विगुण कोण सूत्र (sin 2θ)",
            category = "Trigonometry",
            formula = "sin(2θ) = 2 · sin(θ) · cos(θ) = (2 tan θ) / (1 + tan²θ)",
            description = "Relates sin(2θ) to single-angle trigonometric ratios.",
            descriptionHi = "sin(2θ) को sin θ, cos θ या tan θ के रूप में व्यक्त करने का सूत्र।",
            example = "2 * sin(30) * cos(30)"
        ),
        MathFormula(
            id = "trig_7",
            title = "Double Angle (Cosine)",
            titleHi = "द्विगुण कोण सूत्र (cos 2θ)",
            category = "Trigonometry",
            formula = "cos(2θ) = cos²θ - sin²θ = 2cos²θ - 1 = 1 - 2sin²θ",
            description = "Three equivalent forms of cos(2θ) useful in calculus power reduction.",
            descriptionHi = "cos(2θ) के तीन प्रमुख रूप जो समाकलन व समीकरण हल में उपयोगी हैं।",
            example = "cos(30)^2 - sin(30)^2"
        ),
        MathFormula(
            id = "trig_8",
            title = "Triple Angle Identities",
            titleHi = "त्रिगुण कोण सूत्र (3θ)",
            category = "Trigonometry",
            formula = "sin(3θ) = 3sinθ - 4sin³θ,   cos(3θ) = 4cos³θ - 3cosθ",
            description = "Expresses sin(3θ) and cos(3θ) in terms of θ.",
            descriptionHi = "sin(3θ) और cos(3θ) को सरल त्रिकोणमितीय घातों में बदलने हेतु।",
            example = "3 * sin(30) - 4 * sin(30)^3"
        ),
        MathFormula(
            id = "trig_9",
            title = "Law of Sines",
            titleHi = "ज्या नियम (Law of Sines)",
            category = "Trigonometry",
            formula = "a / sin(A) = b / sin(B) = c / sin(C) = 2R",
            description = "Relates triangle side lengths to sines of opposite angles and circumradius R.",
            descriptionHi = "त्रिभुज की भुजाओं और सम्मुख कोणों के ज्या (sin) के अनुपात का नियम।",
            example = "10 / sin(30)"
        ),
        MathFormula(
            id = "trig_10",
            title = "Law of Cosines",
            titleHi = "कोज्या नियम (Law of Cosines)",
            category = "Trigonometry",
            formula = "c² = a² + b² - 2ab · cos(C)",
            description = "Generalizes the Pythagorean theorem to any oblique triangle.",
            descriptionHi = "किसी भी त्रिभुज में दो भुजाएँ व बीच का कोण ज्ञात होने पर तीसरी भुजा निकालें।",
            example = "sqrt(5^2 + 7^2 - 2 * 5 * 7 * cos(60))"
        ),

        // ==================== GEOMETRY (6) ====================
        MathFormula(
            id = "geo_1",
            title = "Pythagorean Theorem",
            titleHi = "पाइथागोरस प्रमेय",
            category = "Geometry",
            formula = "a² + b² = c²",
            description = "In a right triangle, hypotenuse squared equals sum of squares of perpendicular sides.",
            descriptionHi = "समकोण त्रिभुज में कर्ण का वर्ग अन्य दो भुजाओं के वर्गों के योग के बराबर होता है।",
            example = "sqrt(3^2 + 4^2)"
        ),
        MathFormula(
            id = "geo_2",
            title = "Circle Area & Circumference",
            titleHi = "वृत्त का क्षेत्रफल व परिधि",
            category = "Geometry",
            formula = "A = π · r²,   C = 2 · π · r",
            description = "Area and perimeter of a circle of radius r.",
            descriptionHi = "त्रिज्या r वाले वृत्त का क्षेत्रफल एवं परिधि का सूत्र।",
            example = "pi * 7^2"
        ),
        MathFormula(
            id = "geo_3",
            title = "Heron's Formula (Triangle Area)",
            titleHi = "हीरोन का सूत्र (त्रिभुज क्षेत्रफल)",
            category = "Geometry",
            formula = "A = √(s(s - a)(s - b)(s - c)),   s = (a + b + c)/2",
            description = "Computes area of any triangle when all three side lengths a, b, c are known.",
            descriptionHi = "तीनों भुजाएँ a, b, c ज्ञात होने पर त्रिभुज का क्षेत्रफल निकालने का सूत्र।",
            example = "sqrt(6 * (6 - 3) * (6 - 4) * (6 - 5))"
        ),
        MathFormula(
            id = "geo_4",
            title = "Sector Area & Arc Length",
            titleHi = "त्रिज्यखंड का क्षेत्रफल व चाप की लंबाई",
            category = "Geometry",
            formula = "Area = (θ/360°) · πr²,   Arc = (θ/360°) · 2πr",
            description = "Area and arc length subtended by central angle θ (in degrees).",
            descriptionHi = "केंद्र पर θ° कोण बनाने वाले त्रिज्यखंड का क्षेत्रफल व चाप लंबाई।",
            example = "(60 / 360) * pi * 6^2"
        ),
        MathFormula(
            id = "geo_5",
            title = "Area of Trapezium & Rhombus",
            titleHi = "समलंब व समचतुर्भुज का क्षेत्रफल",
            category = "Geometry",
            formula = "Trapezium = ½(a + b)h,   Rhombus = ½(d₁ · d₂)",
            description = "Area formulas for trapezium (parallel sides a, b) and rhombus (diagonals d₁, d₂).",
            descriptionHi = "समलंब चतुर्भुज (समानांतर भुजाएँ a, b) व समचतुर्भुज (विकर्ण d₁, d₂) का क्षेत्रफल।",
            example = "0.5 * (10 + 14) * 6"
        ),
        MathFormula(
            id = "geo_6",
            title = "Sum of Interior Angles of Polygon",
            titleHi = "बहुभुज के अंतःकोणों का योग",
            category = "Geometry",
            formula = "Sum = (n - 2) × 180°,   Diagonals = n(n - 3)/2",
            description = "Interior angle sum and number of diagonals for an n-sided convex polygon.",
            descriptionHi = "n भुजाओं वाले बहुभुज के सभी अंतःकोणों का योग व विकर्णों की संख्या।",
            example = "(6 - 2) * 180"
        ),

        // ==================== MENSURATION 3D (6) ====================
        MathFormula(
            id = "mens_1",
            title = "Sphere Volume & Surface Area",
            titleHi = "गोले का आयतन व पृष्ठीय क्षेत्रफल",
            category = "Mensuration",
            formula = "V = (4/3)πr³,   SA = 4πr²",
            description = "Total volume and curved surface area of a solid sphere of radius r.",
            descriptionHi = "त्रिज्या r वाले गोले का आयतन एवं संपूर्ण पृष्ठीय क्षेत्रफल।",
            example = "(4/3) * pi * 3^3"
        ),
        MathFormula(
            id = "mens_2",
            title = "Hemisphere Volume & TSA",
            titleHi = "अर्धगोले का आयतन व संपूर्ण पृष्ठ",
            category = "Mensuration",
            formula = "V = (2/3)πr³,   CSA = 2πr²,   TSA = 3πr²",
            description = "Volume, curved surface area, and total surface area of a solid hemisphere.",
            descriptionHi = "अर्धगोले का आयतन, वक्र पृष्ठ (2πr²) तथा संपूर्ण पृष्ठ (3πr²)।",
            example = "3 * pi * 7^2"
        ),
        MathFormula(
            id = "mens_3",
            title = "Right Circular Cylinder",
            titleHi = "लंब वृत्तीय बेलन (Cylinder)",
            category = "Mensuration",
            formula = "V = πr²h,   CSA = 2πrh,   TSA = 2πr(r + h)",
            description = "Volume, lateral surface area, and total surface area of a cylinder.",
            descriptionHi = "त्रिज्या r और ऊँचाई h वाले बेलन का आयतन व पृष्ठीय क्षेत्रफल।",
            example = "pi * 5^2 * 10"
        ),
        MathFormula(
            id = "mens_4",
            title = "Right Circular Cone",
            titleHi = "लंब वृत्तीय शंकु (Cone)",
            category = "Mensuration",
            formula = "V = (1/3)πr²h,   l = √(r² + h²),   CSA = πrl",
            description = "Volume, slant height l, and curved surface area of a cone.",
            descriptionHi = "शंकु का आयतन, तिर्यक ऊँचाई l तथा वक्र पृष्ठीय क्षेत्रफल।",
            example = "(1/3) * pi * 3^2 * 4"
        ),
        MathFormula(
            id = "mens_5",
            title = "Cube Volume, Surface & Diagonal",
            titleHi = "घन का आयतन, पृष्ठ व विकर्ण",
            category = "Mensuration",
            formula = "V = a³,   TSA = 6a²,   Diagonal = a√3",
            description = "Key formulas for a cube with edge length a.",
            descriptionHi = "भुजा a वाले घन का आयतन, संपूर्ण पृष्ठ और मुख्य विकर्ण।",
            example = "6 * 5^2"
        ),
        MathFormula(
            id = "mens_6",
            title = "Cuboid Volume, Surface & Diagonal",
            titleHi = "घनाभ का आयतन, पृष्ठ व विकर्ण",
            category = "Mensuration",
            formula = "V = lbh,   TSA = 2(lb + bh + hl),   d = √(l² + b² + h²)",
            description = "Dimensions for a rectangular box of length l, breadth b, height h.",
            descriptionHi = "लंबाई l, चौड़ाई b तथा ऊँचाई h वाले घनाभ का आयतन व विकर्ण।",
            example = "2 * (4*3 + 3*2 + 2*4)"
        ),

        // ==================== COORDINATE GEOMETRY (5) ====================
        MathFormula(
            id = "coord_1",
            title = "Distance Formula",
            titleHi = "दूरी सूत्र (Distance Formula)",
            category = "Coordinate",
            formula = "d = √((x₂ - x₁)² + (y₂ - y₁)²)",
            description = "Euclidean distance between two points (x₁, y₁) and (x₂, y₂).",
            descriptionHi = "दो बिंदुओं (x₁, y₁) और (x₂, y₂) के बीच की सीधी दूरी निकालने के लिए।",
            example = "sqrt((6 - 2)^2 + (5 - 2)^2)"
        ),
        MathFormula(
            id = "coord_2",
            title = "Section & Midpoint Formula",
            titleHi = "विभाजन एवं मध्यबिंदु सूत्र",
            category = "Coordinate",
            formula = "P = ((m·x₂ + n·x₁)/(m + n), (m·y₂ + n·y₁)/(m + n))",
            description = "Point dividing line segment internally in ratio m:n (midpoint when m = n = 1).",
            descriptionHi = "रेखाखंड को m:n अनुपात में विभाजित करने वाले बिंदु के निर्देशांक।",
            example = "(2 * 8 + 1 * 2) / (2 + 1)"
        ),
        MathFormula(
            id = "coord_3",
            title = "Slope & Equation of Straight Line",
            titleHi = "सरल रेखा की ढाल व समीकरण",
            category = "Coordinate",
            formula = "m = (y₂ - y₁)/(x₂ - x₁),   y = mx + c",
            description = "Slope-intercept form of a line; perpendicular lines satisfy m₁·m₂ = -1.",
            descriptionHi = "रेखा की ढाल (Slope m) और ढाल-अंतःखंड रूप समीकरण।",
            example = "2x + 3 = 11"
        ),
        MathFormula(
            id = "coord_4",
            title = "Distance from Point to Line",
            titleHi = "बिंदु से रेखा की लंबवत दूरी",
            category = "Coordinate",
            formula = "d = |Ax₁ + By₁ + C| / √(A² + B²)",
            description = "Shortest perpendicular distance from point (x₁, y₁) to line Ax + By + C = 0.",
            descriptionHi = "बिंदु (x₁, y₁) से रेखा Ax + By + C = 0 पर डाले गए लंब की लंबाई।",
            example = "abs(3*2 + 4*1 - 5) / sqrt(3^2 + 4^2)"
        ),
        MathFormula(
            id = "coord_5",
            title = "Standard Equation of a Circle",
            titleHi = "वृत्त का मानक समीकरण",
            category = "Coordinate",
            formula = "(x - h)² + (y - k)² = r²",
            description = "Circle with center (h, k) and radius r.",
            descriptionHi = "केंद्र (h, k) और त्रिज्या r वाले वृत्त का निर्देशांक समीकरण।",
            example = "x^2 + y^2 = 25"
        ),

        // ==================== SEQUENCES & SERIES (4) ====================
        MathFormula(
            id = "seq_1",
            title = "Arithmetic Progression (nth Term)",
            titleHi = "समांतर श्रेढ़ी (AP) का n-वाँ पद",
            category = "Sequences",
            formula = "a_n = a + (n - 1)d",
            description = "Finds the nth term of an AP with first term a and common difference d.",
            descriptionHi = "प्रथम पद a और सार्वअंतर d वाली समांतर श्रेढ़ी का n-वाँ पद।",
            example = "5 + (10 - 1) * 3"
        ),
        MathFormula(
            id = "seq_2",
            title = "Sum of n Terms of an AP",
            titleHi = "समांतर श्रेढ़ी (AP) के n पदों का योग",
            category = "Sequences",
            formula = "S_n = (n/2) · [2a + (n - 1)d] = (n/2)(a + l)",
            description = "Sum of first n terms of an Arithmetic Progression.",
            descriptionHi = "समांतर श्रेढ़ी के प्रथम n पदों का कुल योगफल।",
            example = "(10/2) * (2*3 + (10 - 1)*4)"
        ),
        MathFormula(
            id = "seq_3",
            title = "Geometric Progression (nth Term & Sum)",
            titleHi = "गुणोत्तर श्रेढ़ी (GP) पद व योग",
            category = "Sequences",
            formula = "a_n = a · r^(n-1),   S_n = a(r^n - 1)/(r - 1),   S_∞ = a/(1 - r)",
            description = "GP nth term, finite sum (r ≠ 1), and infinite convergent sum (|r| < 1).",
            descriptionHi = "गुणोत्तर श्रेढ़ी का n-वाँ पद, n पदों का योग तथा अनंत GP का योग (|r|<1)।",
            example = "2 * (3^5 - 1) / (3 - 1)"
        ),
        MathFormula(
            id = "seq_4",
            title = "Sum of Natural Numbers & Squares",
            titleHi = "प्राकृत संख्याओं व वर्गों का योग",
            category = "Sequences",
            formula = "Σk = n(n+1)/2,   Σk² = n(n+1)(2n+1)/6,   Σk³ = [n(n+1)/2]²",
            description = "Closed-form sums of first n integers, squares, and cubes.",
            descriptionHi = "प्रथम n प्राकृत संख्याओं, उनके वर्गों व घनों का योग सूत्र।",
            example = "sum(k^2, k=1..10)"
        ),

        // ==================== PROBABILITY & STATS (4) ====================
        MathFormula(
            id = "prob_1",
            title = "Classical Probability & Complement",
            titleHi = "प्रायिकता एवं पूरक घटना",
            category = "Probability",
            formula = "P(E) = n(E) / n(S),   P(E') = 1 - P(E)",
            description = "Probability of event E equals favorable outcomes divided by total sample space.",
            descriptionHi = "अनुकूल परिणामों और कुल संभावित परिणामों का अनुपात; P(E) + P(E') = 1।",
            example = "1 - 3/8"
        ),
        MathFormula(
            id = "prob_2",
            title = "Permutations (nPr)",
            titleHi = "क्रमचय सूत्र (Permutation nPr)",
            category = "Probability",
            formula = "nPr = n! / (n - r)!",
            description = "Number of ordered arrangements of r items selected from n distinct items.",
            descriptionHi = "n वस्तुओं में से r वस्तुओं को क्रमबद्ध व्यवस्थित करने के कुल तरीके।",
            example = "nPr(6, 3)"
        ),
        MathFormula(
            id = "prob_3",
            title = "Combinations (nCr)",
            titleHi = "संचय सूत्र (Combination nCr)",
            category = "Probability",
            formula = "nCr = n! / (r! · (n - r)!)",
            description = "Number of unordered ways to choose r items from n distinct items.",
            descriptionHi = "n वस्तुओं में से r वस्तुओं का चयन (बिना क्रम के) करने के कुल तरीके।",
            example = "nCr(10, 3)"
        ),
        MathFormula(
            id = "prob_4",
            title = "Bayes' Theorem & Conditional Prob.",
            titleHi = "बेज़ प्रमेय व सप्रतिबंध प्रायिकता",
            category = "Probability",
            formula = "P(A|B) = P(A ∩ B) / P(B) = [P(B|A) · P(A)] / P(B)",
            description = "Updates probability of event A given that event B has occurred.",
            descriptionHi = "घटना B के घटित हो जाने पर घटना A की सप्रतिबंध प्रायिकता ज्ञात करने का सूत्र।",
            example = "5!"
        ),

        // ==================== MATRICES (3) ====================
        MathFormula(
            id = "mat_1",
            title = "2×2 Matrix Determinant",
            titleHi = "2×2 आव्यूह का सारणिक (Determinant)",
            category = "Matrices",
            formula = "det([a, b; c, d]) = a·d - b·c",
            description = "Computes the scalar determinant of a 2×2 square matrix.",
            descriptionHi = "2×2 वर्ग आव्यूह का सारणिक (Determinant) ज्ञात करने का सूत्र।",
            example = "det([4, 2; 1, 3])"
        ),
        MathFormula(
            id = "mat_2",
            title = "2×2 Matrix Inverse",
            titleHi = "2×2 आव्यूह का व्युत्क्रम (Inverse)",
            category = "Matrices",
            formula = "A⁻¹ = (1 / (ad - bc)) · [d, -b; -c, a]",
            description = "Inverse of a non-singular 2×2 matrix (valid when ad - bc ≠ 0).",
            descriptionHi = "व्युत्क्रमणीय 2×2 आव्यूह (det ≠ 0) का प्रतिलोम आव्यूह ज्ञात करने के लिए।",
            example = "inv([4, 2; 1, 3])"
        ),
        MathFormula(
            id = "mat_3",
            title = "3×3 Matrix Determinant",
            titleHi = "3×3 आव्यूह का सारणिक",
            category = "Matrices",
            formula = "det(A) = a(ei - fh) - b(di - fg) + c(dh - eg)",
            description = "Cofactor expansion along the first row of a 3×3 matrix.",
            descriptionHi = "पहली पंक्ति के सापेक्ष विस्तार द्वारा 3×3 आव्यूह का सारणिक।",
            example = "det([1, 2, 3; 0, 1, 4; 5, 6, 0])"
        ),

        // ==================== LOGARITHMS (2) ====================
        MathFormula(
            id = "log_1",
            title = "Product, Quotient & Power Log Laws",
            titleHi = "लघुगणक के गुणनफल, भाग व घात नियम",
            category = "Logarithms",
            formula = "log(xy) = log x + log y,   log(x/y) = log x - log y,   log(x^k) = k·log x",
            description = "Core algebraic properties of logarithms for any valid base b > 0, b ≠ 1.",
            descriptionHi = "लघुगणक के तीन प्रमुख नियम जो बड़े गुणन व घातों को सरल बनाते हैं।",
            example = "log(10) + log(100)"
        ),
        MathFormula(
            id = "log_2",
            title = "Change of Base Formula",
            titleHi = "लघुगणक आधार परिवर्तन सूत्र",
            category = "Logarithms",
            formula = "log_b(x) = ln(x) / ln(b) = log₁₀(x) / log₁₀(b)",
            description = "Converts a logarithm of any base b into natural or common logarithms.",
            descriptionHi = "किसी भी आधार b के लघुगणक को प्राकृतिक (ln) या सामान्य (log₁₀) आधार में बदलें।",
            example = "log2(64)"
        )
    )
}
