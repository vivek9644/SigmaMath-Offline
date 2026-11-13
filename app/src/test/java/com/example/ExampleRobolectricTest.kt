package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.overlay.FloatingBubbleOrb
import com.example.overlay.FloatingCrosshairLens
import com.example.overlay.FloatingOverlayContent
import com.example.overlay.FloatingQuickMenu
import com.example.ui.components.GraphCanvas
import com.example.ui.components.HandwritingCanvas
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.solver.SolverScreen
import com.example.ui.screens.solver.SolverViewModel
import com.example.ui.theme.SigmaMathTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("SigmaMath", appName)
  }

  @Test
  fun `solver starts clean without pre-solved default equation`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val viewModel = SolverViewModel(app)
    assertEquals("", viewModel.uiState.value.equationInput)
    assertNull(viewModel.uiState.value.solution)

    composeTestRule.setContent {
      SigmaMathTheme {
        SolverScreen(
          viewModel = viewModel,
          onNavigateToFloating = {}
        )
      }
    }
    composeTestRule.onNodeWithTag("solver_empty_state_card")
      .performScrollTo()
      .assertIsDisplayed()
  }

  @Test
  fun `graph canvas renders without negative constraint crash`() {
    composeTestRule.setContent {
      SigmaMathTheme {
        GraphCanvas(
          expression = "2.0*x^2 + 5.0*x + -12.0",
          roots = listOf(1.5, -4.0)
        )
      }
    }
    composeTestRule.onNodeWithTag("interactive_graph_canvas").assertIsDisplayed()
  }

  @Test
  fun `handwriting canvas renders controls properly`() {
    composeTestRule.setContent {
      SigmaMathTheme {
        HandwritingCanvas(
          onRecognizeText = {},
          onDismiss = {}
        )
      }
    }
    composeTestRule.onNodeWithTag("handwriting_scratchpad_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("scratchpad_preview_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("scratchpad_recognize_button").assertIsDisplayed()
  }

  @Test
  fun `settings screen renders preferences controls properly`() {
    composeTestRule.setContent {
      SigmaMathTheme {
        SettingsScreen()
      }
    }
    composeTestRule.onNodeWithTag("settings_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_switch_hindi").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_switch_autocollapse").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_slider_tts_rate").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `floating bubble orb and quick menu render properly`() {
    composeTestRule.setContent {
      SigmaMathTheme {
        FloatingBubbleOrb(
          isDockedRight = true,
          isDragging = false,
          onTap = {},
          onDragStart = {},
          onDrag = { _, _ -> },
          onDragEnd = {}
        )
      }
    }
    composeTestRule.onNodeWithTag("floating_bubble_orb").assertIsDisplayed()
  }

  @Test
  fun `floating quick menu and crosshair lens render properly`() {
    composeTestRule.setContent {
      SigmaMathTheme {
        FloatingQuickMenu(
          isDockedRight = true,
          isHindi = false,
          clipboardMathPreview = "3x + 5 = 20",
          onCollapse = {},
          onPasteAndSolve = {},
          onOpenCrosshair = {},
          onOpenSolver = {},
          onOpenCameraOcr = {},
          onCloseService = {},
          onDrag = { _, _ -> }
        )
      }
    }
    composeTestRule.onNodeWithTag("floating_quick_menu").assertIsDisplayed()
    composeTestRule.onNodeWithTag("quick_menu_lens").assertIsDisplayed()
  }

  @Test
  fun `floating crosshair lens renders properly`() {
    composeTestRule.setContent {
      SigmaMathTheme {
        FloatingCrosshairLens(
          isHindi = false,
          onDrag = { _, _ -> },
          onSolveClipboard = {},
          onOpenCameraOcr = {},
          onOpenSolver = {},
          onBackToBubble = {}
        )
      }
    }
    composeTestRule.onNodeWithTag("floating_crosshair_lens").assertIsDisplayed()
  }

  @Test
  fun `floating lens overlay content renders properly`() {
    composeTestRule.setContent {
      SigmaMathTheme {
        FloatingOverlayContent(
          onClose = {},
          onDrag = { _, _ -> },
          onResize = { _, _ -> },
          onPinchScale = {},
          onOpenMainApp = { _ -> }
        )
      }
    }
    composeTestRule.onNodeWithTag("floating_lens_overlay").assertIsDisplayed()
    composeTestRule.onNodeWithTag("floating_autofill_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("floating_resize_grip").assertIsDisplayed()
  }
}
