package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

enum class KeypadTab {
    BASIC,
    ALGEBRA,
    CALCULUS_TRIG,
    ADVANCED
}

@Composable
fun MathKeypad(
    onKeyPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSolve: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableStateOf(KeypadTab.BASIC) }

    Surface(
        color = DarkSurface,
        modifier = modifier
            .fillMaxWidth()
            .testTag("math_keypad_surface")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            // Keypad Category Tabs
            TabRow(
                selectedTabIndex = selectedTab.ordinal,
                containerColor = Color.Transparent,
                contentColor = NeonCyan,
                divider = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                Tab(
                    selected = selectedTab == KeypadTab.BASIC,
                    onClick = { selectedTab = KeypadTab.BASIC },
                    text = { Text("123", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("keypad_tab_basic")
                )
                Tab(
                    selected = selectedTab == KeypadTab.ALGEBRA,
                    onClick = { selectedTab = KeypadTab.ALGEBRA },
                    text = { Text("Algebra", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("keypad_tab_algebra")
                )
                Tab(
                    selected = selectedTab == KeypadTab.CALCULUS_TRIG,
                    onClick = { selectedTab = KeypadTab.CALCULUS_TRIG },
                    text = { Text("d/dx & Trig", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("keypad_tab_calculus")
                )
                Tab(
                    selected = selectedTab == KeypadTab.ADVANCED,
                    onClick = { selectedTab = KeypadTab.ADVANCED },
                    text = { Text("Matrix & Stats", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("keypad_tab_advanced")
                )
            }

            // Keyboard Grids depending on Tab
            when (selectedTab) {
                KeypadTab.BASIC -> {
                    KeypadGrid(
                        rows = listOf(
                            listOf("7", "8", "9", "/", "("),
                            listOf("4", "5", "6", "*", ")"),
                            listOf("1", "2", "3", "-", "^"),
                            listOf("0", ".", "=", "+", "%")
                        ),
                        onKeyPress = onKeyPress,
                        onBackspace = onBackspace,
                        onClear = onClear,
                        onSolve = onSolve
                    )
                }
                KeypadTab.ALGEBRA -> {
                    KeypadGrid(
                        rows = listOf(
                            listOf("x", "y", "z", "x²", "x³"),
                            listOf("√", "²", "^", "(", ")"),
                            listOf("+", "-", "*", "/", "="),
                            listOf("7", "8", "9", "π", "e")
                        ),
                        onKeyPress = onKeyPress,
                        onBackspace = onBackspace,
                        onClear = onClear,
                        onSolve = onSolve
                    )
                }
                KeypadTab.CALCULUS_TRIG -> {
                    KeypadGrid(
                        rows = listOf(
                            listOf("d/dx", "∫", "lim", "sin", "cos"),
                            listOf("tan", "cot", "sec", "csc", "dx"),
                            listOf("ln", "log", "e^x", "1/x", "^"),
                            listOf("x", "(", ")", "+", "-")
                        ),
                        onKeyPress = onKeyPress,
                        onBackspace = onBackspace,
                        onClear = onClear,
                        onSolve = onSolve
                    )
                }
                KeypadTab.ADVANCED -> {
                    KeypadGrid(
                        rows = listOf(
                            listOf("det(", "inv(", "transpose(", "[", "]"),
                            listOf("nPr", "nCr", "!", ";", ","),
                            listOf("mean(", "median(", "mode(", "stats(", ")"),
                            listOf("log2(", "x", "y", "=", "+")
                        ),
                        onKeyPress = onKeyPress,
                        onBackspace = onBackspace,
                        onClear = onClear,
                        onSolve = onSolve
                    )
                }
            }

            // Bottom control row: Clear, Backspace, and Solve
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Clear button
                KeyButton(
                    label = "AC",
                    backgroundColor = KeypadSpecialBg,
                    textColor = NeonRose,
                    modifier = Modifier.weight(1f),
                    onClick = onClear,
                    testTag = "keypad_btn_clear"
                )

                // Backspace button
                Box(
                    modifier = Modifier
                        .weight(1.2f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(KeypadOpBg)
                        .clickable { onBackspace() }
                        .testTag("keypad_btn_backspace"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "Backspace",
                        tint = NeonAmber,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Solve Action Button
                Box(
                    modifier = Modifier
                        .weight(2f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(NeonCyan)
                        .clickable { onSolve() }
                        .testTag("keypad_btn_solve"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = DarkBackground,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "SOLVE (हल करें)",
                            color = DarkBackground,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KeypadGrid(
    rows: List<List<String>>,
    onKeyPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSolve: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        rows.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                row.forEach { key ->
                    val isNumber = key.all { it.isDigit() } || key == "."
                    val isOp = key in listOf("+", "-", "*", "/", "=", "^", "%")
                    val isSpecial = !isNumber && !isOp

                    val bg = when {
                        isNumber -> KeypadNumBg
                        isOp -> KeypadOpBg
                        else -> KeypadSpecialBg
                    }

                    val textCol = when {
                        isNumber -> TextPrimary
                        isOp -> NeonCyan
                        else -> ElectricIndigo
                    }

                    KeyButton(
                        label = key,
                        backgroundColor = bg,
                        textColor = textCol,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val insertion = when (key) {
                                "x²" -> "x^2"
                                "x³" -> "x^3"
                                "√" -> "sqrt("
                                "d/dx" -> "d/dx("
                                "∫" -> "int("
                                "lim" -> "lim x->0 "
                                "sin" -> "sin("
                                "cos" -> "cos("
                                "tan" -> "tan("
                                "cot" -> "cot("
                                "sec" -> "sec("
                                "csc" -> "csc("
                                "ln" -> "ln("
                                "log" -> "log("
                                "nPr" -> "nPr("
                                "nCr" -> "nCr("
                                else -> key
                            }
                            onKeyPress(insertion)
                        },
                        testTag = "keypad_btn_$key"
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyButton(
    label: String,
    backgroundColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor)
            .clickable { onClick() }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
