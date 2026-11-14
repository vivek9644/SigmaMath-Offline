package com.sigmamath.solver.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Centralized Design System dimensions and spacing constants.
 * Eliminates magic numbers across screens and ensures visual design consistency.
 */
object DimensConstants {
    // Bubble Central Power Orb Dimensions
    val BUBBLE_OUTER_SIZE: Dp = 150.dp
    val BUBBLE_MIDDLE_SIZE: Dp = 120.dp
    val BUBBLE_INNER_SIZE: Dp = 92.dp
    val BUBBLE_BORDER_OUTER: Dp = 1.5.dp
    val BUBBLE_BORDER_MIDDLE: Dp = 2.dp
    val BUBBLE_SHADOW_ACTIVE: Dp = 20.dp
    val BUBBLE_SHADOW_INACTIVE: Dp = 6.dp

    // Icon and Badge Sizes
    val ICON_SIZE_SMALL: Dp = 18.dp
    val ICON_SIZE_MEDIUM: Dp = 24.dp
    val ICON_SIZE_LARGE: Dp = 34.dp
    val HEADER_SIGMA_SIZE: Dp = 36.dp

    // Layout Padding & Margins
    val SCREEN_PADDING_HORIZONTAL: Dp = 20.dp
    val CARD_PADDING_STANDARD: Dp = 16.dp
    val CARD_PADDING_COMPACT: Dp = 12.dp
    val CARD_PADDING_WARNING: Dp = 14.dp
    val TILE_GRID_SPACING: Dp = 10.dp

    // Spacers
    val SPACER_TINY: Dp = 1.dp
    val SPACER_XSMALL: Dp = 4.dp
    val SPACER_SMALL: Dp = 8.dp
    val SPACER_MEDIUM: Dp = 10.dp
    val SPACER_LARGE: Dp = 12.dp
    val SPACER_XLARGE: Dp = 14.dp
    val SPACER_XXLARGE: Dp = 16.dp
    val SPACER_HERO: Dp = 24.dp
    val SPACER_SECTION: Dp = 28.dp

    // Shape Radii
    val CORNER_RADIUS_TILE: Dp = 8.dp
    val CORNER_RADIUS_PILL: Dp = 12.dp
    val CORNER_RADIUS_CARD: Dp = 16.dp
    val CORNER_RADIUS_HERO: Dp = 24.dp

    // Typography
    val FONT_ORB_SIGMA: TextUnit = 36.sp
    val FONT_HEADER_SIGMA: TextUnit = 20.sp
    val FONT_HEADER_TITLE: TextUnit = 18.sp
    val FONT_SECTION_TITLE: TextUnit = 15.sp
    val FONT_CARD_TITLE: TextUnit = 14.sp
    val FONT_TILE_TITLE: TextUnit = 13.sp
    val FONT_SUBTITLE: TextUnit = 12.sp
    val FONT_CAPTION: TextUnit = 11.sp
    val FONT_BADGE: TextUnit = 10.sp
    val FONT_BUTTON_LABEL_EN: TextUnit = 9.sp
    val FONT_BUTTON_LABEL_HI: TextUnit = 8.sp
}
