package com.example.ui.screens.formulas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.FormulaEntity
import com.example.data.repository.MathRepository
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormulasScreen(
    repository: MathRepository,
    onSolveExample: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    val categories = listOf("All", "Algebra", "Trigonometry", "Calculus", "Matrices", "Statistics", "Geometry", "Coordinate", "Logarithms")

    val formulasFlow = remember(searchQuery, selectedCategory) {
        when {
            searchQuery.isNotBlank() -> repository.searchFormulas(searchQuery)
            selectedCategory != "All" -> repository.getFormulasByCategory(selectedCategory)
            else -> repository.allFormulas
        }
    }
    val formulaList by formulasFlow.collectAsState(initial = emptyList())

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Offline Formulas Sheet",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = "${formulaList.size} गणितीय सूत्र संदर्भ (100% Offline Directory)",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBackground)
            )
        },
        containerColor = DarkBackground,
        modifier = modifier.testTag("formulas_screen")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search formulas (सूत्र खोजें)...", color = TextMuted, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = NeonCyan) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = TextSecondary)
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonCyan,
                    unfocusedBorderColor = DarkSurfaceVariant,
                    focusedContainerColor = DarkSurface,
                    unfocusedContainerColor = DarkSurface
                ),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .testTag("formula_search_input")
            )

            // Category Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                categories.forEach { cat ->
                    val isSelected = selectedCategory == cat
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = KeypadSpecialBg,
                            selectedLabelColor = NeonCyan,
                            containerColor = DarkSurface,
                            labelColor = TextSecondary
                        ),
                        modifier = Modifier.testTag("formula_chip_$cat")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Formula List
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
            ) {
                items(formulaList, key = { it.id }) { item ->
                    FormulaCard(
                        item = item,
                        onSolveExample = {
                            val sample = extractSolveSample(item)
                            onSolveExample(sample)
                        }
                    )
                }
                item {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun FormulaCard(
    item: FormulaEntity,
    onSolveExample: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, DarkSurfaceVariant, RoundedCornerShape(16.dp))
            .testTag("formula_card_${item.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header: English & Hindi titles + Category
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.titleEn,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = item.titleHi,
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }

                Surface(
                    color = KeypadSpecialBg,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = item.category,
                        color = ElectricIndigo,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Mathematical Formula Highlighted Box
            Surface(
                color = DarkBackground,
                shape = RoundedCornerShape(10.dp),
                border = CardDefaults.outlinedCardBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = item.formula,
                    color = NeonCyan,
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(12.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Descriptions
            Text(
                text = item.descriptionEn,
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
            Text(
                text = item.descriptionHi,
                color = TextMuted,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Example Row & 1-Tap Solve Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Example:",
                        color = TextMuted,
                        fontSize = 10.sp
                    )
                    Text(
                        text = item.example,
                        color = NeonEmerald,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = onSolveExample,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KeypadOpBg,
                        contentColor = NeonCyan
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("formula_solve_btn_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Calculate,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Solve (हल करें)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun extractSolveSample(item: FormulaEntity): String {
    val title = item.titleEn
    return when {
        title.contains("Quadratic Formula") -> "x^2 - 5x + 6 = 0"
        title.contains("Difference of Squares") -> "x^2 - 16"
        title.contains("Square of a Binomial (Sum)") -> "(x + 3)^2"
        title.contains("Square of a Binomial (Difference)") -> "(x - 5)^2"
        title.contains("Cube of a Sum") -> "(3 + 2)^3"
        title.contains("Sum of Cubes") -> "2^3 + 3^3"
        title.contains("Difference of Cubes") -> "5^3 - 3^3"
        title.contains("Arithmetic Progression") -> "2 + (5 - 1) * 3"
        title.contains("Sum of Arithmetic Series") -> "(10 / 2) * (2 * 1 + (10 - 1) * 1)"
        title.contains("Geometric Progression") -> "3 * 2^(4 - 1)"
        title.contains("Pythagorean Identity") -> "sin^2(x) + cos^2(x)"
        title.contains("Secant-Tangent Identity") -> "1 + tan^2(x)"
        title.contains("Cosecant-Cotangent") -> "cot(45 deg)"
        title.contains("Sine Double Angle") -> "sin(60 deg)"
        title.contains("Cosine Double Angle") -> "cos(60 deg)"
        title.contains("Tangent Double Angle") -> "tan(60 deg)"
        title.contains("Derivative Power Rule") -> "d/dx(x^4)"
        title.contains("Product Rule") -> "d/dx(x * sin(x))"
        title.contains("Quotient Rule") -> "d/dx(sin(x)/x)"
        title.contains("Chain Rule") -> "d/dx(sin(x^2))"
        title.contains("Integral Power Rule") -> "∫ x^3 dx"
        title.contains("Integral of 1/x") -> "∫ (1/x) dx"
        title.contains("Integration by Parts") -> "∫ x*e^x dx"
        title.contains("2x2 Determinant") -> "det([2 3; 1 4])"
        title.contains("2x2 Matrix Inverse") -> "inv([2 1; 3 4])"
        title.contains("Cramer's Rule") -> "2x + 3y = 13, x - y = -1"
        title.contains("Arithmetic Mean") -> "mean(2, 4, 6, 8)"
        title.contains("Variance") -> "stats(2, 4, 4, 4, 5, 5, 7, 9)"
        title.contains("Permutations") -> "5P2"
        title.contains("Combinations") -> "5C2"
        title.contains("Circle Area") -> "pi * 7^2"
        title.contains("Sphere Volume") -> "(4/3) * pi * 3^3"
        title.contains("Cylinder Volume") -> "pi * 3^2 * 5"
        title.contains("Pythagorean Theorem") -> "sqrt(3^2 + 4^2)"
        title.contains("Product Law of Logarithms") -> "log(1000)"
        title.contains("Quotient Law of Logarithms") -> "log(10)"
        title.contains("Power Law of Logarithms") -> "log(10^3)"
        title.contains("Change of Base Formula") -> "log2(8)"
        title.contains("Laws of Exponents") -> "2^3 * 2^2"
        title.contains("Discriminant") -> "2x^2 + 5x - 12 = 0"
        title.contains("Sum & Product of Quadratic Roots") -> "x^2 - 5x + 6 = 0"
        title.contains("First n Natural Numbers") -> "10 * (10 + 1) / 2"
        title.contains("Sum of Geometric Series") -> "2 * (2^4 - 1) / (2 - 1)"
        title.contains("Binomial Expansion Coefficient") -> "5C2"
        title.contains("Sine Addition Formula") -> "sin(75 deg)"
        title.contains("Cosine Addition Formula") -> "cos(75 deg)"
        title.contains("Degrees to Radians") -> "90 deg to rad"
        title.contains("Law of Sines") -> "sin(30 deg)"
        title.contains("Exponential & Log") -> "d/dx(e^x)"
        title.contains("Standard Trig Derivatives") -> "d/dx(sin(x))"
        title.contains("Sinc Limit") -> "lim x->0 sin(x)/x"
        title.contains("Integral of Exponential & Trig") -> "∫ cos(x) dx"
        title.contains("3x3 Determinant") -> "det([1 2 3; 0 1 4; 5 6 0])"
        title.contains("Matrix Multiplication") -> "[1 2; 3 4] * [2 0; 1 2]"
        title.contains("Matrix Transpose") -> "transpose([1 2; 3 4])"
        title.contains("Distance Between Two Points") -> "sqrt(3^2 + 4^2)"
        title.contains("Midpoint") -> "(2 + 6) / 2"
        title.contains("Slope of a Straight Line") -> "2x + 4 = 0"
        title.contains("Cone Volume") -> "sqrt(3^2 + 4^2)"
        title.contains("Heron's Triangle Area") -> "sqrt(6 * 3 * 2 * 1)"
        title.contains("Factorial Definition") -> "6!"
        title.contains("Median & Mode") -> "stats(10, 20, 20, 30, 40)"
        else -> item.example.split("=>")[0].trim().replace("²", "^2").replace("³", "^3")
    }
}
