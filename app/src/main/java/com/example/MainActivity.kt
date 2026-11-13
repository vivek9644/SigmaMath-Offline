package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.formulas.FormulasScreen
import com.example.ui.screens.history.HistoryScreen
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.solver.SolverScreen
import com.example.ui.screens.solver.SolverViewModel
import com.example.ui.theme.*

sealed class Screen(val route: String, val titleEn: String, val titleHi: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    object Solver : Screen("solver", "Solver", "हलकर्ता", Icons.Default.Calculate)
    object Formulas : Screen("formulas", "Formulas", "सूत्र", Icons.AutoMirrored.Filled.MenuBook)
    object History : Screen("history", "History", "इतिहास", Icons.Default.History)
    object Settings : Screen("settings", "Settings", "सेटिंग्स", Icons.Default.Settings)
}

class MainActivity : ComponentActivity() {
    private val solverViewModel: SolverViewModel by viewModels()

    companion object {
        const val EXTRA_EQUATION = "extra_equation"
        const val EXTRA_OPEN_CAMERA_OCR = "extra_open_camera_ocr"
        const val EXTRA_OPEN_SCRATCHPAD = "extra_open_scratchpad"
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: android.content.Intent?) {
        if (intent == null) return
        val eq = intent.getStringExtra(EXTRA_EQUATION)?.trim()
        if (!eq.isNullOrEmpty()) {
            solverViewModel.onInputChanged(eq)
            solverViewModel.solveEquation(eq)
            intent.removeExtra(EXTRA_EQUATION)
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_CAMERA_OCR, false)) {
            solverViewModel.setShowCameraOcr(true)
            intent.removeExtra(EXTRA_OPEN_CAMERA_OCR)
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_SCRATCHPAD, false)) {
            solverViewModel.setShowScratchpad(true)
            intent.removeExtra(EXTRA_OPEN_SCRATCHPAD)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleLaunchIntent(intent)

        val app = application as SigmaMathApp
        val repository = app.repository

        setContent {
            SigmaMathTheme {
                val navController = rememberNavController()
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = navBackStackEntry?.destination?.route

                val items = listOf(
                    Screen.Solver,
                    Screen.Formulas,
                    Screen.History,
                    Screen.Settings
                )

                val solverUiState by solverViewModel.uiState.collectAsState()
                val isHindi = solverUiState.isHindi

                Scaffold(
                    bottomBar = {
                        NavigationBar(
                            containerColor = DarkSurface,
                            contentColor = NeonCyan,
                            modifier = Modifier.testTag("main_bottom_nav_bar")
                        ) {
                            items.forEach { screen ->
                                val selected = currentRoute == screen.route
                                NavigationBarItem(
                                    icon = {
                                        Icon(
                                            imageVector = screen.icon,
                                            contentDescription = screen.titleEn,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = if (isHindi) screen.titleHi else screen.titleEn,
                                            fontSize = 11.sp
                                        )
                                    },
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(screen.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = DarkBackground,
                                        selectedTextColor = NeonCyan,
                                        indicatorColor = NeonCyan,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    ),
                                    modifier = Modifier.testTag("nav_item_${screen.route}")
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .background(DarkBackground)
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = Screen.Solver.route,
                        modifier = Modifier.padding(innerPadding)
                    ) {
                        composable(Screen.Solver.route) {
                            SolverScreen(
                                viewModel = solverViewModel,
                                onNavigateToFloating = {
                                    navController.navigate(Screen.Settings.route)
                                }
                            )
                        }

                        composable(Screen.Formulas.route) {
                            FormulasScreen(
                                repository = repository,
                                onSolveExample = { example ->
                                    solverViewModel.onInputChanged(example)
                                    solverViewModel.solveEquation(example)
                                    navController.navigate(Screen.Solver.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(Screen.History.route) {
                            HistoryScreen(
                                repository = repository,
                                onSelectProblem = { eq ->
                                    solverViewModel.onInputChanged(eq)
                                    solverViewModel.solveEquation(eq)
                                    navController.navigate(Screen.Solver.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(Screen.Settings.route) {
                            SettingsScreen()
                        }
                    }
                }
            }
        }
    }
}
