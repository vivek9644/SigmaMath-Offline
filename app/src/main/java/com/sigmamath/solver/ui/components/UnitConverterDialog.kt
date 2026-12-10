package com.sigmamath.solver.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Locale
import kotlin.math.abs

enum class UnitCategory(val labelEn: String, val labelHi: String) {
    ANGLE("Angle", "कोण"),
    LENGTH("Length", "लंबाई"),
    AREA("Area", "क्षेत्रफल"),
    MASS("Mass", "द्रव्यमान"),
    TEMPERATURE("Temp", "तापमान"),
    SPEED("Speed", "गति")
}

data class ConversionUnit(
    val id: String,
    val symbol: String,
    val nameEn: String,
    val nameHi: String,
    val factorToBase: Double
)

data class ExamConstant(
    val symbol: String,
    val nameEn: String,
    val nameHi: String,
    val displayValue: String,
    val insertValue: String,
    val unit: String
)

/**
 * Pure offline conversion engine & Board/SSC/JEE/NEET constants catalog.
 */
object UnitConversionEngine {

    fun unitsFor(category: UnitCategory): List<ConversionUnit> = when (category) {
        UnitCategory.ANGLE -> listOf(
            ConversionUnit("deg", "°", "Degree", "डिग्री", 1.0),
            ConversionUnit("rad", "rad", "Radian", "रेडियन", 180.0 / Math.PI),
            ConversionUnit("grad", "gon", "Gradian", "ग्रेडियन", 0.9)
        )
        UnitCategory.LENGTH -> listOf(
            ConversionUnit("mm", "mm", "Millimeter", "मिलीमीटर", 0.001),
            ConversionUnit("cm", "cm", "Centimeter", "सेंटीमीटर", 0.01),
            ConversionUnit("m", "m", "Meter", "मीटर", 1.0),
            ConversionUnit("km", "km", "Kilometer", "किलोमीटर", 1000.0),
            ConversionUnit("in", "in", "Inch", "इंच", 0.0254),
            ConversionUnit("ft", "ft", "Foot", "फुट", 0.3048),
            ConversionUnit("mi", "mi", "Mile", "मील", 1609.344)
        )
        UnitCategory.AREA -> listOf(
            ConversionUnit("cm2", "cm²", "Sq. Centimeter", "वर्ग सेमी", 0.0001),
            ConversionUnit("m2", "m²", "Sq. Meter", "वर्ग मीटर", 1.0),
            ConversionUnit("km2", "km²", "Sq. Kilometer", "वर्ग किमी", 1_000_000.0),
            ConversionUnit("ha", "ha", "Hectare", "हेक्टेयर", 10_000.0),
            ConversionUnit("ac", "acre", "Acre", "एकड़", 4046.8564224)
        )
        UnitCategory.MASS -> listOf(
            ConversionUnit("mg", "mg", "Milligram", "मिलीग्राम", 0.000001),
            ConversionUnit("g", "g", "Gram", "ग्राम", 0.001),
            ConversionUnit("kg", "kg", "Kilogram", "किलोग्राम", 1.0),
            ConversionUnit("lb", "lb", "Pound", "पाउंड", 0.45359237)
        )
        UnitCategory.TEMPERATURE -> listOf(
            ConversionUnit("c", "°C", "Celsius", "सेल्सियस", 1.0),
            ConversionUnit("f", "°F", "Fahrenheit", "फ़ारेनहाइट", 1.0),
            ConversionUnit("k", "K", "Kelvin", "केल्विन", 1.0)
        )
        UnitCategory.SPEED -> listOf(
            ConversionUnit("mps", "m/s", "Meter/sec", "मीटर/सेकंड", 1.0),
            ConversionUnit("kmh", "km/h", "Km/hour", "किमी/घंटा", 1.0 / 3.6),
            ConversionUnit("mph", "mph", "Miles/hour", "मील/घंटा", 0.44704)
        )
    }

    fun convert(category: UnitCategory, value: Double, from: ConversionUnit, to: ConversionUnit): Double {
        if (from.id == to.id) return value
        if (category == UnitCategory.TEMPERATURE) {
            val celsius = when (from.id) {
                "f" -> (value - 32.0) * 5.0 / 9.0
                "k" -> value - 273.15
                else -> value
            }
            return when (to.id) {
                "f" -> (celsius * 9.0 / 5.0) + 32.0
                "k" -> celsius + 273.15
                else -> celsius
            }
        }
        val baseValue = value * from.factorToBase
        return baseValue / to.factorToBase
    }

    fun formatConverted(value: Double): String {
        if (!value.isFinite()) return "—"
        if (abs(value) >= 1e9 || (value != 0.0 && abs(value) < 1e-5)) {
            return String.format(Locale.US, "%.6e", value)
        }
        val formatted = String.format(Locale.US, "%.6f", value)
            .trimEnd('0')
            .trimEnd('.')
        return if (formatted == "-0") "0" else formatted
    }

    val examConstants: List<ExamConstant> = listOf(
        ExamConstant("g", "Standard Gravity", "गुरुत्वीय त्वरण", "9.80665", "9.80665", "m/s²"),
        ExamConstant("π", "Pi (Archimedes' Constant)", "पाई (π)", "3.14159265", "pi", ""),
        ExamConstant("e", "Euler's Number", "ऑयलर संख्या (e)", "2.71828183", "e", ""),
        ExamConstant("φ", "Golden Ratio", "स्वर्णिम अनुपात (φ)", "1.61803399", "phi", ""),
        ExamConstant("c", "Speed of Light", "प्रकाश की चाल", "2.99792 × 10⁸", "299792458", "m/s"),
        ExamConstant("h", "Planck's Constant", "प्लांक स्थिरांक", "6.626 × 10⁻³⁴", "6.626e-34", "J·s"),
        ExamConstant("Nₐ", "Avogadro's Number", "आवोगाद्रो संख्या", "6.022 × 10²³", "6.022e23", "mol⁻¹"),
        ExamConstant("R", "Universal Gas Constant", "सार्वत्रिक गैस स्थिरांक", "8.3145", "8.3145", "J/(mol·K)"),
        ExamConstant("G", "Gravitational Constant", "गुरुत्वाकर्षण स्थिरांक", "6.674 × 10⁻¹¹", "6.674e-11", "N·m²/kg²"),
        ExamConstant("e⁻", "Elementary Charge", "इलेक्ट्रॉन आवेश", "1.602 × 10⁻¹⁹", "1.602e-19", "C"),
        ExamConstant("k_B", "Boltzmann Constant", "बोल्ट्ज़मान स्थिरांक", "1.381 × 10⁻²³", "1.381e-23", "J/K")
    )
}

@Composable
fun UnitConverterAndConstantsDialog(
    isHindi: Boolean,
    onInsertIntoSolver: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Unit Converter, 1 = Exam Constants
    var selectedCategory by remember { mutableStateOf(UnitCategory.ANGLE) }
    val units = remember(selectedCategory) { UnitConversionEngine.unitsFor(selectedCategory) }
    var fromIndex by remember(selectedCategory) { mutableIntStateOf(0) }
    var toIndex by remember(selectedCategory) { mutableIntStateOf(if (units.size > 1) 1 else 0) }
    var inputText by remember(selectedCategory) { mutableStateOf(if (selectedCategory == UnitCategory.ANGLE) "180" else "1") }

    val fromUnit = units.getOrElse(fromIndex) { units.first() }
    val toUnit = units.getOrElse(toIndex) { units.last() }
    val parsedInput = inputText.trim().toDoubleOrNull()
    val convertedResult = remember(selectedCategory, parsedInput, fromUnit, toUnit) {
        parsedInput?.let { UnitConversionEngine.formatConverted(UnitConversionEngine.convert(selectedCategory, it, fromUnit, toUnit)) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.84f)
                .widthIn(max = 500.dp)
                .testTag("unit_converter_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Icon(
                                imageVector = Icons.Default.Straighten,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (isHindi) "इकाई व परीक्षा स्थिरांक" else "Units & Exam Constants",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = if (isHindi) "बोर्ड, SSC व JEE/NEET के लिए 100% ऑफ़लाइन" else "100% offline converter & physics/math constants",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("unit_converter_close_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = if (isHindi) "बंद करें" else "Close")
                    }
                }

                // 2-Mode Switcher
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        modifier = Modifier.testTag("unit_tab_converter")
                    ) {
                        Text(if (isHindi) "इकाई रूपांतरण" else "Unit Converter", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    SegmentedButton(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        modifier = Modifier.testTag("unit_tab_constants")
                    ) {
                        Text(if (isHindi) "स्थिरांक (g, c, h, R)" else "Constants (g, c, h, R)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                if (activeTab == 0) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Category Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            UnitCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(if (isHindi) cat.labelHi else cat.labelEn, fontSize = 12.sp) },
                                    modifier = Modifier.testTag("unit_cat_${cat.name.lowercase()}")
                                )
                            }
                        }

                        // Input Value
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { raw ->
                                inputText = raw.filter { it.isDigit() || it == '.' || it == '-' }.take(14)
                            },
                            label = {
                                Text(if (isHindi) "मान दर्ज करें (${fromUnit.nameHi})" else "Enter Value (${fromUnit.nameEn})")
                            },
                            suffix = { Text(fromUnit.symbol, fontWeight = FontWeight.Bold) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("unit_input_field")
                        )

                        // From Unit Row
                        Text(
                            text = if (isHindi) "इस इकाई से:" else "From Unit:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            units.forEachIndexed { idx, unit ->
                                FilterChip(
                                    selected = fromIndex == idx,
                                    onClick = { fromIndex = idx },
                                    label = { Text("${if (isHindi) unit.nameHi else unit.nameEn} (${unit.symbol})", fontSize = 11.sp) },
                                    modifier = Modifier.testTag("unit_from_$idx")
                                )
                            }
                        }

                        // Swap Button Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "इस इकाई में:" else "To Unit:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(
                                onClick = {
                                    val tmp = fromIndex
                                    fromIndex = toIndex
                                    toIndex = tmp
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("unit_swap_btn")
                            ) {
                                Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isHindi) "बदलें" else "Swap", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            units.forEachIndexed { idx, unit ->
                                FilterChip(
                                    selected = toIndex == idx,
                                    onClick = { toIndex = idx },
                                    label = { Text("${if (isHindi) unit.nameHi else unit.nameEn} (${unit.symbol})", fontSize = 11.sp) },
                                    modifier = Modifier.testTag("unit_to_$idx")
                                )
                            }
                        }

                        // Converted Result Card
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = if (isHindi) "रूपांतरित मान" else "Converted Result",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (convertedResult != null) "$convertedResult ${toUnit.symbol}"
                                    else if (isHindi) "कृपया मान्य संख्या दर्ज करें" else "Enter a valid number",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.testTag("unit_converted_result")
                                )
                                if (convertedResult != null) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                clipboard?.setPrimaryClip(ClipData.newPlainText("Converted", "$convertedResult ${toUnit.symbol}"))
                                                Toast.makeText(
                                                    context,
                                                    if (isHindi) "मान कॉपी किया गया!" else "Value copied!",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("unit_copy_result_btn")
                                        ) {
                                            Icon(Icons.Default.ContentCopy, null, Modifier.size(15.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text(if (isHindi) "कॉपी" else "Copy", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = { onInsertIntoSolver(convertedResult) },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1.3f)
                                                .heightIn(min = 48.dp)
                                                .testTag("unit_insert_solver_btn")
                                        ) {
                                            Icon(Icons.Default.Calculate, null, Modifier.size(15.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text(if (isHindi) "सॉल्वर में जोड़ें" else "Use in Solver", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Exam Constants Tab
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UnitConversionEngine.examConstants.forEachIndexed { idx, constant ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                        modifier = Modifier.size(42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = constant.symbol,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 15.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isHindi) constant.nameHi else constant.nameEn,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${constant.displayValue} ${constant.unit}".trim(),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = { onInsertIntoSolver(constant.insertValue) },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("unit_constant_use_$idx")
                                    ) {
                                        Text(if (isHindi) "जोड़ें" else "Use", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
