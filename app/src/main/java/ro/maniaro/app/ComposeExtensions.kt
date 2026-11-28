package ro.maniaro.app

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll as foundationVerticalScroll
import androidx.compose.ui.Modifier

/**
 * Compatibility extension for the existing Compose screen.
 * MainActivity uses verticalScroll without importing the foundation extension.
 */
fun Modifier.verticalScroll(state: ScrollState): Modifier =
    foundationVerticalScroll(state)
