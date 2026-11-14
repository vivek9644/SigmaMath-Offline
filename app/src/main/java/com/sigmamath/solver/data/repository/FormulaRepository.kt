package com.sigmamath.solver.data.repository

import com.sigmamath.solver.data.model.MathFormula

object FormulaRepository {
    val formulas = listOf(
        // Algebra
        MathFormula(
            id = "alg_1",
            title = "Quadratic Formula",
            titleHi = "द्विघात सूत्र",
            category = "Algebra",
            formula = "x = (-b ± √(b² - 4ac)) / (2a)",
            description = "Gives the roots of any quadratic equation ax² + bx + c = 0.",
            descriptionHi = "समीकरण ax² + bx + c = 0 के मूल ज्ञात करने का सूत्र।",
            example = "x^2 - 5x + 6 = 0"
        ),
        MathFormula(
            id = "alg_2",
            title = "Difference of Squares",
            titleHi = "वर्गों का अंतर",
            category = "Algebra",
            formula = "a² - b² = (a - b)(a + b)",
            description = "Algebraic identity for factoring quadratic differences.",
            descriptionHi = "वर्गों के अंतर का गुणनखंडन करने हेतु बीजगणितीय सर्वसमिका।",
            example = "x^2 - 16 = 0"
        ),
        MathFormula(
            id = "alg_3",
            title = "Cube of a Binomial",
            titleHi = "द्विपद का घन",
            category = "Algebra",
            formula = "(a + b)³ = a³ + 3a²b + 3ab² + b³",
            description = "Expands a cubed binomial algebraic expression.",
            descriptionHi = "द्विपद घन के विस्तार का सूत्र।",
            example = "(x + 2)^3"
        ),
        MathFormula(
            id = "alg_4",
            title = "Logarithm Product Rule",
            titleHi = "लघुगणक गुणन नियम",
            category = "Algebra",
            formula = "log_b(xy) = log_b(x) + log_b(y)",
            description = "Converts multiplication inside a logarithm into a sum.",
            descriptionHi = "लघुगणक के भीतर गुणन को योग में बदलता है।",
            example = "log(10 * 100)"
        ),
        // Calculus
        MathFormula(
            id = "calc_1",
            title = "Power Rule of Differentiation",
            titleHi = "अवकलन घात नियम",
            category = "Calculus",
            formula = "d/dx(xⁿ) = n·xⁿ⁻¹",
            description = "Computes the derivative of any monomial variable with an exponent.",
            descriptionHi = "किसी भी चर पद का अवकलन करने का मानक घात नियम।",
            example = "d/dx(x^3 + 4x - 7)"
        ),
        MathFormula(
            id = "calc_2",
            title = "Product Rule of Derivatives",
            titleHi = "अवकलन गुणन नियम",
            category = "Calculus",
            formula = "d/dx[u·v] = u·(dv/dx) + v·(du/dx)",
            description = "Differentiates the product of two functions.",
            descriptionHi = "दो फलनों के गुणनफल का अवकलन निकालने का सूत्र।",
            example = "d/dx(x * sin(x))"
        ),
        MathFormula(
            id = "calc_3",
            title = "Power Rule of Integration",
            titleHi = "समाकलन घात नियम",
            category = "Calculus",
            formula = "∫ xⁿ dx = (xⁿ⁺¹) / (n + 1) + C  (n ≠ -1)",
            description = "Finds the antiderivative of polynomial expressions.",
            descriptionHi = "बहुपद व्यंजकों का समाकलन निकालने का सूत्र।",
            example = "int(3x^2 + 2x)dx"
        ),
        MathFormula(
            id = "calc_4",
            title = "Chain Rule of Differentiation",
            titleHi = "श्रृंखला नियम (Chain Rule)",
            category = "Calculus",
            formula = "d/dx[f(g(x))] = f'(g(x)) · g'(x)",
            description = "Used to differentiate composite functions.",
            descriptionHi = "संयुक्त फलनों (Composite functions) के अवकलन का नियम।",
            example = "d/dx((2x + 1)^4)"
        ),
        // Trigonometry
        MathFormula(
            id = "trig_1",
            title = "Fundamental Pythagorean Identity",
            titleHi = "पाइथागोरस त्रिकोणमितीय सर्वसमिका",
            category = "Trigonometry",
            formula = "sin²(θ) + cos²(θ) = 1",
            description = "Relates sine and cosine for any real angle θ.",
            descriptionHi = "किसी भी वास्तविक कोण के लिए साइन और कोसाइन का मूलभूत संबंध।",
            example = "sin(45)^2 + cos(45)^2"
        ),
        MathFormula(
            id = "trig_2",
            title = "Double Angle Sine Formula",
            titleHi = "द्वि-कोण साइन सूत्र",
            category = "Trigonometry",
            formula = "sin(2θ) = 2·sin(θ)·cos(θ)",
            description = "Expresses sine of double angle in single angle sine and cosine.",
            descriptionHi = "साइन के दोगुने कोण का विस्तार।",
            example = "2 * sin(30) * cos(30)"
        ),
        MathFormula(
            id = "trig_3",
            title = "Tangent in Terms of Sine & Cosine",
            titleHi = "टैंजेंट की परिभाषा",
            category = "Trigonometry",
            formula = "tan(θ) = sin(θ) / cos(θ)",
            description = "Definition of tangent function.",
            descriptionHi = "टैन (Tangent) का साइन और कोसाइन में अनुपात।",
            example = "tan(45)"
        ),
        // Geometry
        MathFormula(
            id = "geom_1",
            title = "Area of a Circle",
            titleHi = "वृत्त का क्षेत्रफल",
            category = "Geometry",
            formula = "A = π·r²",
            description = "Calculates surface area of a 2D circle with radius r.",
            descriptionHi = "त्रिज्या r वाले वृत्त का क्षेत्रफल निकालने का सूत्र।",
            example = "3.1416 * 7^2"
        ),
        MathFormula(
            id = "geom_2",
            title = "Pythagorean Theorem",
            titleHi = "पाइथागोरस प्रमेय",
            category = "Geometry",
            formula = "a² + b² = c²  (c = √(a² + b²))",
            description = "Relates sides of a right triangle where c is the hypotenuse.",
            descriptionHi = "समकोण त्रिभुज के कर्ण (c) और भुजाओं का संबंध।",
            example = "sqrt(3^2 + 4^2)"
        ),
        // Matrices
        MathFormula(
            id = "mat_1",
            title = "2x2 Matrix Determinant",
            titleHi = "2x2 आव्यूह का सारणिक",
            category = "Matrices",
            formula = "det |a b; c d| = a·d - b·c",
            description = "Calculates determinant scalar value of a 2x2 square matrix.",
            descriptionHi = "2x2 वर्ग आव्यूह का सारणिक मान निकालने का सूत्र।",
            example = "det([4, 2; 1, 3])"
        )
    )
}
