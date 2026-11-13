package com.example.data

import com.example.data.entity.FormulaEntity

object FormulaSeedData {
    fun getInitialFormulas(): List<FormulaEntity> {
        val list = mutableListOf<FormulaEntity>()

        // 1. Algebra
        list.add(FormulaEntity(
            titleEn = "Quadratic Formula",
            titleHi = "द्विघात समीकरण सूत्र",
            category = "Algebra",
            formula = "x = (-b ± √(b² - 4ac)) / (2a)",
            descriptionEn = "Solves any quadratic equation ax² + bx + c = 0",
            descriptionHi = "किसी भी द्विघात समीकरण ax² + bx + c = 0 का हल",
            example = "x² - 5x + 6 = 0 => x = 2, 3"
        ))
        list.add(FormulaEntity(
            titleEn = "Difference of Squares",
            titleHi = "वर्गों का अंतर",
            category = "Algebra",
            formula = "a² - b² = (a + b)(a - b)",
            descriptionEn = "Factorization of the difference between two squares",
            descriptionHi = "दो वर्गों के अंतर का गुणनखंड",
            example = "x² - 16 = (x + 4)(x - 4)"
        ))
        list.add(FormulaEntity(
            titleEn = "Square of a Binomial (Sum)",
            titleHi = "द्विपद का वर्ग (योग)",
            category = "Algebra",
            formula = "(a + b)² = a² + 2ab + b²",
            descriptionEn = "Expansion of the square of a sum",
            descriptionHi = "योग के वर्ग का विस्तार",
            example = "(x + 3)² = x² + 6x + 9"
        ))
        list.add(FormulaEntity(
            titleEn = "Square of a Binomial (Difference)",
            titleHi = "द्विपद का वर्ग (अंतर)",
            category = "Algebra",
            formula = "(a - b)² = a² - 2ab + b²",
            descriptionEn = "Expansion of the square of a difference",
            descriptionHi = "अंतर के वर्ग का विस्तार",
            example = "(x - 5)² = x² - 10x + 25"
        ))
        list.add(FormulaEntity(
            titleEn = "Cube of a Sum",
            titleHi = "योग का घन",
            category = "Algebra",
            formula = "(a + b)³ = a³ + 3a²b + 3ab² + b³",
            descriptionEn = "Expansion of the cube of a binomial sum",
            descriptionHi = "द्विपद योग के घन का विस्तार",
            example = "(x + 2)³ = x³ + 6x² + 12x + 8"
        ))
        list.add(FormulaEntity(
            titleEn = "Sum of Cubes",
            titleHi = "घनों का योग",
            category = "Algebra",
            formula = "a³ + b³ = (a + b)(a² - ab + b²)",
            descriptionEn = "Factorization identity for sum of two cubes",
            descriptionHi = "दो घनों के योग का गुणनखंड",
            example = "x³ + 8 = (x + 2)(x² - 2x + 4)"
        ))
        list.add(FormulaEntity(
            titleEn = "Difference of Cubes",
            titleHi = "घनों का अंतर",
            category = "Algebra",
            formula = "a³ - b³ = (a - b)(a² + ab + b²)",
            descriptionEn = "Factorization identity for difference of two cubes",
            descriptionHi = "दो घनों के अंतर का गुणनखंड",
            example = "x³ - 27 = (x - 3)(x² + 3x + 9)"
        ))
        list.add(FormulaEntity(
            titleEn = "Arithmetic Progression (nth term)",
            titleHi = "समांतर श्रेणी (nवाँ पद)",
            category = "Algebra",
            formula = "aₙ = a + (n - 1)d",
            descriptionEn = "nth term of an arithmetic progression",
            descriptionHi = "समांतर श्रेणी का nवाँ पद",
            example = "a=2, d=3, n=5 => a₅ = 2 + 12 = 14"
        ))
        list.add(FormulaEntity(
            titleEn = "Sum of Arithmetic Series",
            titleHi = "समांतर श्रेणी का योग",
            category = "Algebra",
            formula = "Sₙ = (n/2)[2a + (n - 1)d]",
            descriptionEn = "Sum of the first n terms of an arithmetic progression",
            descriptionHi = "समांतर श्रेणी के प्रथम n पदों का योग",
            example = "n=10, a=1, d=1 => S₁₀ = 5(2 + 9) = 55"
        ))
        list.add(FormulaEntity(
            titleEn = "Geometric Progression (nth term)",
            titleHi = "गुणोत्तर श्रेणी (nवाँ पद)",
            category = "Algebra",
            formula = "aₙ = a · rⁿ⁻¹",
            descriptionEn = "nth term of a geometric sequence with common ratio r",
            descriptionHi = "सार्व अनुपात r वाली गुणोत्तर श्रेणी का nवाँ पद",
            example = "a=3, r=2, n=4 => a₄ = 3 · 8 = 24"
        ))

        // 2. Trigonometry
        list.add(FormulaEntity(
            titleEn = "Pythagorean Identity",
            titleHi = "पाइथागोरस त्रिकोणमितीय सर्वसमिका",
            category = "Trigonometry",
            formula = "sin²θ + cos²θ = 1",
            descriptionEn = "Fundamental relationship between sine and cosine",
            descriptionHi = "साइन और कोसाइन का मूलभूत संबंध",
            example = "sin²(30°) + cos²(30°) = 0.25 + 0.75 = 1"
        ))
        list.add(FormulaEntity(
            titleEn = "Secant-Tangent Identity",
            titleHi = "सीकेंट-टैंजेंट सर्वसमिका",
            category = "Trigonometry",
            formula = "1 + tan²θ = sec²θ",
            descriptionEn = "Relationship between tangent and secant",
            descriptionHi = "टैन और सेक का त्रिकोणमितीय संबंध",
            example = "1 + tan²(45°) = 1 + 1 = 2 = sec²(45°)"
        ))
        list.add(FormulaEntity(
            titleEn = "Cosecant-Cotangent Identity",
            titleHi = "कोसीकेंट-कोटैंजेंट सर्वसमिका",
            category = "Trigonometry",
            formula = "1 + cot²θ = csc²θ",
            descriptionEn = "Relationship between cotangent and cosecant",
            descriptionHi = "कोट और कोसेक का संबंध",
            example = "1 + cot²(45°) = 2 = csc²(45°)"
        ))
        list.add(FormulaEntity(
            titleEn = "Sine Double Angle",
            titleHi = "साइन का दोहरा कोण सूत्र",
            category = "Trigonometry",
            formula = "sin(2θ) = 2 sinθ cosθ",
            descriptionEn = "Double angle expansion for sine",
            descriptionHi = "साइन का दोगुना कोण सूत्र",
            example = "sin(60°) = 2 sin(30°) cos(30°) = √3/2"
        ))
        list.add(FormulaEntity(
            titleEn = "Cosine Double Angle",
            titleHi = "कोसाइन का दोहरा कोण सूत्र",
            category = "Trigonometry",
            formula = "cos(2θ) = cos²θ - sin²θ = 2cos²θ - 1",
            descriptionEn = "Double angle expansion for cosine",
            descriptionHi = "कोसाइन का दोगुना कोण सूत्र",
            example = "cos(60°) = 2cos²(30°) - 1 = 2(3/4) - 1 = 0.5"
        ))
        list.add(FormulaEntity(
            titleEn = "Tangent Double Angle",
            titleHi = "टैंजेंट का दोहरा कोण सूत्र",
            category = "Trigonometry",
            formula = "tan(2θ) = (2 tanθ) / (1 - tan²θ)",
            descriptionEn = "Double angle formula for tangent",
            descriptionHi = "टैंजेंट का दोहरा कोण सूत्र",
            example = "tan(60°) = (2·(1/√3))/(1 - 1/3) = √3"
        ))

        // 3. Calculus
        list.add(FormulaEntity(
            titleEn = "Derivative Power Rule",
            titleHi = "अवकलन घात नियम",
            category = "Calculus",
            formula = "d/dx (xⁿ) = n · xⁿ⁻¹",
            descriptionEn = "Differentiation of a variable raised to a constant power",
            descriptionHi = "अचर घात वाले चर का अवकलन",
            example = "d/dx (x⁴) = 4x³"
        ))
        list.add(FormulaEntity(
            titleEn = "Product Rule",
            titleHi = "गुणनफल अवकलन नियम",
            category = "Calculus",
            formula = "d/dx (u · v) = u'v + uv'",
            descriptionEn = "Differentiation of the product of two functions",
            descriptionHi = "दो फलनों के गुणनफल का अवकलन",
            example = "d/dx (x · sin(x)) = sin(x) + x·cos(x)"
        ))
        list.add(FormulaEntity(
            titleEn = "Quotient Rule",
            titleHi = "भागफल अवकलन नियम",
            category = "Calculus",
            formula = "d/dx (u / v) = (u'v - uv') / v²",
            descriptionEn = "Differentiation of the ratio of two functions",
            descriptionHi = "दो फलनों के अनुपात का अवकलन",
            example = "d/dx (sin(x)/x) = (x cos(x) - sin(x)) / x²"
        ))
        list.add(FormulaEntity(
            titleEn = "Chain Rule",
            titleHi = "श्रृंखला नियम",
            category = "Calculus",
            formula = "d/dx [f(g(x))] = f'(g(x)) · g'(x)",
            descriptionEn = "Differentiation of composite functions",
            descriptionHi = "संयुक्त फलनों का अवकलन",
            example = "d/dx (sin(x²)) = cos(x²) · 2x"
        ))
        list.add(FormulaEntity(
            titleEn = "Integral Power Rule",
            titleHi = "समाकलन घात नियम",
            category = "Calculus",
            formula = "∫ xⁿ dx = (xⁿ⁺¹) / (n + 1) + C, (n ≠ -1)",
            descriptionEn = "Integration of powers of x",
            descriptionHi = "x की घातों का समाकलन",
            example = "∫ x³ dx = x⁴/4 + C"
        ))
        list.add(FormulaEntity(
            titleEn = "Integral of 1/x",
            titleHi = "1/x का समाकलन",
            category = "Calculus",
            formula = "∫ (1/x) dx = ln|x| + C",
            descriptionEn = "Indefinite integral of the reciprocal function",
            descriptionHi = "व्युत्क्रम फलन का अनिश्चित समाकलन",
            example = "∫ (1/x) dx = ln|x| + C"
        ))
        list.add(FormulaEntity(
            titleEn = "Integration by Parts",
            titleHi = "खंडशः समाकलन",
            category = "Calculus",
            formula = "∫ u dv = u·v - ∫ v du",
            descriptionEn = "Method to integrate products of functions",
            descriptionHi = "फलनों के गुणनफल के समाकलन की विधि",
            example = "∫ x eˣ dx = x eˣ - eˣ + C"
        ))

        // 4. Matrices & Determinants
        list.add(FormulaEntity(
            titleEn = "2x2 Determinant",
            titleHi = "2x2 सारणिक मान",
            category = "Matrices",
            formula = "|A| = |[a b; c d]| = ad - bc",
            descriptionEn = "Determinant formula for a 2x2 square matrix",
            descriptionHi = "2x2 वर्ग आव्यूह का सारणिक",
            example = "|[2 3; 1 4]| = 2(4) - 3(1) = 5"
        ))
        list.add(FormulaEntity(
            titleEn = "2x2 Matrix Inverse",
            titleHi = "2x2 आव्यूह का व्युत्क्रम",
            category = "Matrices",
            formula = "A⁻¹ = (1/|A|) · [d -b; -c a]",
            descriptionEn = "Inverse of an invertible 2x2 matrix",
            descriptionHi = "व्युत्क्रमणीय 2x2 आव्यूह का प्रतिलोम",
            example = "A = [2 1; 3 4] => A⁻¹ = 1/5 [4 -1; -3 2]"
        ))
        list.add(FormulaEntity(
            titleEn = "Cramer's Rule for 2x2 System",
            titleHi = "क्रेमर का नियम (2 समीकरण)",
            category = "Matrices",
            formula = "x = Dx / D,  y = Dy / D",
            descriptionEn = "Determinant-based solution for simultaneous linear equations",
            descriptionHi = "सारणिक आधारित रैखिक समीकरणों का हल",
            example = "a₁x+b₁y=c₁, a₂x+b₂y=c₂"
        ))

        // 5. Statistics & Combinatorics
        list.add(FormulaEntity(
            titleEn = "Arithmetic Mean",
            titleHi = "समांतर माध्य (औसत)",
            category = "Statistics",
            formula = "x̄ = (∑ xᵢ) / n",
            descriptionEn = "Sum of all observations divided by total count",
            descriptionHi = "सभी प्रेक्षणों का योग बटे कुल संख्या",
            example = "Mean of 2, 4, 6, 8 = 20 / 4 = 5"
        ))
        list.add(FormulaEntity(
            titleEn = "Variance & Standard Deviation",
            titleHi = "प्रसरण और मानक विचलन",
            category = "Statistics",
            formula = "σ² = ∑(x - x̄)² / n,  σ = √(σ²)",
            descriptionEn = "Measure of data dispersion from the mean",
            descriptionHi = "माध्य से आंकड़ों के फैलाव का माप",
            example = "Data: 2, 4, 4, 4, 5, 5, 7, 9 => σ ≈ 2.0"
        ))
        list.add(FormulaEntity(
            titleEn = "Permutations (nPr)",
            titleHi = "क्रमचय (nPr)",
            category = "Statistics",
            formula = "nPr = n! / (n - r)!",
            descriptionEn = "Number of ordered arrangements of r items from n",
            descriptionHi = "n वस्तुओं में से r वस्तुओं का क्रमित विन्यास",
            example = "5P2 = 5! / 3! = 20"
        ))
        list.add(FormulaEntity(
            titleEn = "Combinations (nCr)",
            titleHi = "संचय (nCr)",
            category = "Statistics",
            formula = "nCr = n! / [r! · (n - r)!]",
            descriptionEn = "Number of unordered selections of r items from n",
            descriptionHi = "n वस्तुओं में से r वस्तुओं का चयन",
            example = "5C2 = 5! / (2! · 3!) = 10"
        ))

        // 6. Geometry & Mensuration
        list.add(FormulaEntity(
            titleEn = "Circle Area & Perimeter",
            titleHi = "वृत्त का क्षेत्रफल और परिधि",
            category = "Geometry",
            formula = "Area = π·r²,  Perimeter = 2π·r",
            descriptionEn = "Area and circumference of a circle with radius r",
            descriptionHi = "त्रिज्या r वाले वृत्त का क्षेत्रफल और परिधि",
            example = "r = 7 => Area ≈ 154, Perimeter ≈ 44"
        ))
        list.add(FormulaEntity(
            titleEn = "Sphere Volume & Surface Area",
            titleHi = "गोले का आयतन और पृष्ठीय क्षेत्रफल",
            category = "Geometry",
            formula = "V = (4/3)π·r³,  A = 4π·r²",
            descriptionEn = "Volume and surface area of a 3D sphere",
            descriptionHi = "3D गोले का आयतन और सतह का क्षेत्रफल",
            example = "r = 3 => V = 36π ≈ 113.1, A = 36π"
        ))
        list.add(FormulaEntity(
            titleEn = "Cylinder Volume & Curved Area",
            titleHi = "बेलन का आयतन और वक्र पृष्ठीय क्षेत्रफल",
            category = "Geometry",
            formula = "V = π·r²·h,  CSA = 2π·r·h",
            descriptionEn = "Volume and curved surface area of cylinder",
            descriptionHi = "बेलन का आयतन और वक्र पृष्ठीय क्षेत्रफल",
            example = "r = 3, h = 5 => V = 45π ≈ 141.37"
        ))
        list.add(FormulaEntity(
            titleEn = "Pythagorean Theorem",
            titleHi = "पाइथागोरस प्रमेय",
            category = "Geometry",
            formula = "a² + b² = c²",
            descriptionEn = "Hypotenuse relation in a right-angled triangle",
            descriptionHi = "समकोण त्रिभुज में कर्ण और भुजाओं का संबंध",
            example = "3² + 4² = 9 + 16 = 25 = 5²"
        ))

        // 7. Logarithms & Exponents
        list.add(FormulaEntity(
            titleEn = "Product Law of Logarithms",
            titleHi = "लघुगणक गुणन नियम",
            category = "Logarithms",
            formula = "log(a · b) = log(a) + log(b)",
            descriptionEn = "Logarithm of a product is sum of logarithms",
            descriptionHi = "गुणनफल का लघुगणक उनके योग के बराबर होता है",
            example = "log(1000) = log(10 · 100) = 1 + 2 = 3"
        ))
        list.add(FormulaEntity(
            titleEn = "Quotient Law of Logarithms",
            titleHi = "लघुगणक भाग नियम",
            category = "Logarithms",
            formula = "log(a / b) = log(a) - log(b)",
            descriptionEn = "Logarithm of a quotient is difference of logarithms",
            descriptionHi = "भागफल का लघुगणक उनके अंतर के बराबर होता है",
            example = "log(100 / 10) = 2 - 1 = 1"
        ))
        list.add(FormulaEntity(
            titleEn = "Power Law of Logarithms",
            titleHi = "लघुगणक घात नियम",
            category = "Logarithms",
            formula = "log(aᵇ) = b · log(a)",
            descriptionEn = "Exponent can be brought in front as a multiplier",
            descriptionHi = "घात को आगे गुणनफल के रूप में लाया जा सकता है",
            example = "log(10³) = 3 · log(10) = 3"
        ))
        list.add(FormulaEntity(
            titleEn = "Change of Base Formula",
            titleHi = "आधार परिवर्तन सूत्र",
            category = "Logarithms",
            formula = "logₐ(b) = ln(b) / ln(a) = log(b) / log(a)",
            descriptionEn = "Converts logarithm to another convenient base",
            descriptionHi = "लघुगणक को अन्य आधार में परिवर्तित करने का सूत्र",
            example = "log₂(8) = ln(8)/ln(2) = 3"
        ))
        list.add(FormulaEntity(
            titleEn = "Laws of Exponents (Product & Power)",
            titleHi = "घातांक नियम (गुणन व घात)",
            category = "Logarithms",
            formula = "aᵐ · aⁿ = aᵐ⁺ⁿ,  (aᵐ)ⁿ = aᵐⁿ",
            descriptionEn = "Multiplying same bases adds exponents; power of power multiplies",
            descriptionHi = "समान आधार पर घातें जुड़ती हैं और घात की घात गुणा होती है",
            example = "2³ · 2² = 2⁵ = 32"
        ))

        // 8. Additional Algebra, Series & Progressions
        list.add(FormulaEntity(
            titleEn = "Discriminant & Nature of Roots",
            titleHi = "विविक्तकर और मूलों की प्रकृति",
            category = "Algebra",
            formula = "Δ = b² - 4ac",
            descriptionEn = "Δ > 0: 2 real roots; Δ = 0: equal roots; Δ < 0: complex roots",
            descriptionHi = "Δ > 0: दो वास्तविक मूल; Δ = 0: समान मूल; Δ < 0: सम्मिश्र मूल",
            example = "2x² + 5x - 12 = 0 => Δ = 121"
        ))
        list.add(FormulaEntity(
            titleEn = "Sum & Product of Quadratic Roots",
            titleHi = "द्विघात मूलों का योग व गुणनफल",
            category = "Algebra",
            formula = "α + β = -b/a,  α·β = c/a",
            descriptionEn = "Vieta's relations between coefficients and roots of ax² + bx + c = 0",
            descriptionHi = "समीकरण ax² + bx + c = 0 के मूलों व गुणांकों का संबंध",
            example = "x² - 5x + 6 = 0 => α+β = 5, αβ = 6"
        ))
        list.add(FormulaEntity(
            titleEn = "Sum of First n Natural Numbers",
            titleHi = "प्रथम n प्राकृत संख्याओं का योग",
            category = "Algebra",
            formula = "∑k = n(n + 1) / 2",
            descriptionEn = "Closed-form sum 1 + 2 + ... + n",
            descriptionHi = "1 से n तक की सभी प्राकृत संख्याओं का योग",
            example = "n = 10 => (10 · 11) / 2 = 55"
        ))
        list.add(FormulaEntity(
            titleEn = "Sum of Geometric Series",
            titleHi = "गुणोत्तर श्रेणी का योग",
            category = "Algebra",
            formula = "Sₙ = a(rⁿ - 1) / (r - 1),  r ≠ 1",
            descriptionEn = "Sum of first n terms of a geometric progression",
            descriptionHi = "गुणोत्तर श्रेणी के प्रथम n पदों का योगफल",
            example = "a=2, r=2, n=4 => 2(16-1)/(2-1) = 30"
        ))
        list.add(FormulaEntity(
            titleEn = "Binomial Expansion Coefficient",
            titleHi = "द्विपद प्रमेय सामान्य पद",
            category = "Algebra",
            formula = "Tᵣ₊₁ = nCr · aⁿ⁻ʳ · bʳ",
            descriptionEn = "General (r+1)th term in the expansion of (a + b)ⁿ",
            descriptionHi = "(a + b)ⁿ के विस्तार में (r+1)वाँ पद",
            example = "5C2 · 2² = 10 · 4 = 40"
        ))

        // 9. Additional Trigonometry
        list.add(FormulaEntity(
            titleEn = "Sine Addition Formula",
            titleHi = "साइन योग सूत्र",
            category = "Trigonometry",
            formula = "sin(A ± B) = sinA cosB ± cosA sinB",
            descriptionEn = "Sine of sum or difference of two angles",
            descriptionHi = "दो कोणों के योग या अंतर का साइन",
            example = "sin(75°) = sin(45°+30°) ≈ 0.9659"
        ))
        list.add(FormulaEntity(
            titleEn = "Cosine Addition Formula",
            titleHi = "कोसाइन योग सूत्र",
            category = "Trigonometry",
            formula = "cos(A ± B) = cosA cosB ∓ sinA sinB",
            descriptionEn = "Cosine of sum or difference of two angles",
            descriptionHi = "दो कोणों के योग या अंतर का कोसाइन",
            example = "cos(75°) = cos(45°+30°) ≈ 0.2588"
        ))
        list.add(FormulaEntity(
            titleEn = "Degrees to Radians Conversion",
            titleHi = "डिग्री से रेडियन रूपांतरण",
            category = "Trigonometry",
            formula = "Radians = Degrees × (π / 180)",
            descriptionEn = "Converts an angle from degrees to radians",
            descriptionHi = "कोण को डिग्री से रेडियन में बदलने का सूत्र",
            example = "90 deg to rad => π/2 ≈ 1.5708 rad"
        ))
        list.add(FormulaEntity(
            titleEn = "Law of Sines",
            titleHi = "साइन नियम (त्रिभुज)",
            category = "Trigonometry",
            formula = "a / sinA = b / sinB = c / sinC = 2R",
            descriptionEn = "Relates triangle side lengths to sines of opposite angles",
            descriptionHi = "त्रिभुज की भुजाओं और सम्मुख कोणों के साइन का अनुपात",
            example = "sin(30°) = 0.5"
        ))

        // 10. Additional Calculus (Derivatives, Integrals & Limits)
        list.add(FormulaEntity(
            titleEn = "Derivative of Exponential & Log",
            titleHi = "चरघातांकी और लघुगणक अवकलज",
            category = "Calculus",
            formula = "d/dx(eˣ) = eˣ,  d/dx(ln x) = 1/x",
            descriptionEn = "Standard derivatives of natural exponential and logarithm",
            descriptionHi = "eˣ और ln(x) के मानक अवकलज",
            example = "d/dx(e^x) = e^x"
        ))
        list.add(FormulaEntity(
            titleEn = "Standard Trig Derivatives",
            titleHi = "मानक त्रिकोणमितीय अवकलज",
            category = "Calculus",
            formula = "d/dx(sin x) = cos x,  d/dx(cos x) = -sin x,  d/dx(tan x) = sec²x",
            descriptionEn = "Fundamental first derivatives of trigonometric functions",
            descriptionHi = "त्रिकोणमितीय फलनों के प्रथम अवकलज",
            example = "d/dx(sin(x)) = cos(x)"
        ))
        list.add(FormulaEntity(
            titleEn = "Sinc Limit & L'Hôpital Rule",
            titleHi = "मानक सीमा व ल'हॉस्पिटल नियम",
            category = "Calculus",
            formula = "lim(x→0) sin(x)/x = 1",
            descriptionEn = "Resolves 0/0 indeterminate limits via differentiating numerator & denominator",
            descriptionHi = "0/0 अनिर्धार्य रूप को अंश व हर के अवकलन से हल करना",
            example = "lim x->0 sin(x)/x = 1"
        ))
        list.add(FormulaEntity(
            titleEn = "Integral of Exponential & Trig",
            titleHi = "चरघातांकी व त्रिकोणमितीय समाकलन",
            category = "Calculus",
            formula = "∫ eˣ dx = eˣ + C,  ∫ cos(x) dx = sin(x) + C",
            descriptionEn = "Standard antiderivatives for eˣ, sin(x), and cos(x)",
            descriptionHi = "eˣ, sin(x) और cos(x) के मानक प्रतिअवकलज",
            example = "∫ cos(x) dx = sin(x) + C"
        ))

        // 11. Additional Matrices & Linear Algebra
        list.add(FormulaEntity(
            titleEn = "3x3 Determinant Expansion",
            titleHi = "3x3 सारणिक विस्तार",
            category = "Matrices",
            formula = "|A| = a(ei-fh) - b(di-fg) + c(dh-eg)",
            descriptionEn = "Cofactor expansion along the first row of a 3x3 matrix",
            descriptionHi = "3x3 आव्यूह का प्रथम पंक्ति के सापेक्ष सहखंड विस्तार",
            example = "det([1 2 3; 0 1 4; 5 6 0]) = 1"
        ))
        list.add(FormulaEntity(
            titleEn = "Matrix Multiplication (2x2)",
            titleHi = "आव्यूह गुणन (2x2)",
            category = "Matrices",
            formula = "(AB)ᵢⱼ = ∑ Aᵢₖ · Bₖⱼ",
            descriptionEn = "Row-by-column dot product of compatible matrices",
            descriptionHi = "पंक्ति और स्तंभ के गुणनफलों का योग",
            example = "[1 2; 3 4] * [2 0; 1 2]"
        ))
        list.add(FormulaEntity(
            titleEn = "Matrix Transpose",
            titleHi = "परिवर्त आव्यूह (Transpose)",
            category = "Matrices",
            formula = "(Aᵀ)ᵢⱼ = Aⱼᵢ",
            descriptionEn = "Interchanges rows and columns of a matrix",
            descriptionHi = "आव्यूह की पंक्तियों और स्तंभों को आपस में बदलना",
            example = "transpose([1 2; 3 4]) = [1 3; 2 4]"
        ))

        // 12. Additional Geometry & Coordinate Geometry
        list.add(FormulaEntity(
            titleEn = "Distance Between Two Points",
            titleHi = "दो बिंदुओं के बीच की दूरी",
            category = "Coordinate",
            formula = "d = √[(x₂ - x₁)² + (y₂ - y₁)²]",
            descriptionEn = "Euclidean distance between (x₁, y₁) and (x₂, y₂)",
            descriptionHi = "निर्देशांक तल में दो बिंदुओं के बीच की दूरी",
            example = "(0,0) to (3,4) => √(3² + 4²) = 5"
        ))
        list.add(FormulaEntity(
            titleEn = "Midpoint & Section Formula",
            titleHi = "मध्य-बिंदु और विभाजन सूत्र",
            category = "Coordinate",
            formula = "M = ((x₁+x₂)/2, (y₁+y₂)/2)",
            descriptionEn = "Coordinates of the midpoint joining two points",
            descriptionHi = "दो बिंदुओं को मिलाने वाले रेखाखंड का मध्य बिंदु",
            example = "Mid(2, 6) = (2 + 6) / 2 = 4"
        ))
        list.add(FormulaEntity(
            titleEn = "Slope of a Straight Line",
            titleHi = "सरल रेखा की प्रवणता (Slope)",
            category = "Coordinate",
            formula = "m = (y₂ - y₁) / (x₂ - x₁),  y = mx + c",
            descriptionEn = "Rate of vertical rise per unit horizontal run",
            descriptionHi = "रेखा की ढाल और अंतःखंड रूप",
            example = "2x - y + 4 = 0 => m = 2"
        ))
        list.add(FormulaEntity(
            titleEn = "Cone Volume & Slant Height",
            titleHi = "शंकु का आयतन और तिर्यक ऊँचाई",
            category = "Geometry",
            formula = "V = (1/3)π·r²·h,  l = √(r² + h²)",
            descriptionEn = "Volume and slant height of a right circular cone",
            descriptionHi = "लंब वृत्तीय शंकु का आयतन और तिर्यक ऊँचाई",
            example = "r=3, h=4 => l = √(3²+4²) = 5"
        ))
        list.add(FormulaEntity(
            titleEn = "Heron's Triangle Area",
            titleHi = "हीरोन त्रिभुज क्षेत्रफल सूत्र",
            category = "Geometry",
            formula = "Area = √[s(s-a)(s-b)(s-c)],  s = (a+b+c)/2",
            descriptionEn = "Triangle area from three side lengths a, b, c",
            descriptionHi = "तीन भुजाओं से त्रिभुज का क्षेत्रफल",
            example = "3,4,5 => √(6·3·2·1) = 6"
        ))

        // 13. Additional Statistics & Probability
        list.add(FormulaEntity(
            titleEn = "Factorial Definition (n!)",
            titleHi = "क्रमगुणित (Factorial)",
            category = "Statistics",
            formula = "n! = n · (n - 1) · ... · 2 · 1,  0! = 1",
            descriptionEn = "Product of all positive integers up to n",
            descriptionHi = "1 से n तक की सभी धनात्मक पूर्णांक संख्याओं का गुणनफल",
            example = "6! = 720"
        ))
        list.add(FormulaEntity(
            titleEn = "Median & Mode Summary",
            titleHi = "माध्यिका और बहुलक",
            category = "Statistics",
            formula = "Median = Middle value, Mode = Most frequent value",
            descriptionEn = "Measures of central tendency resistant to outliers",
            descriptionHi = "केंद्रीय प्रवृत्ति के माप (माध्यिका व बहुलक)",
            example = "stats(10, 20, 20, 30, 40)"
        ))

        return list
    }
}
