package com.roboexpo.navigator.ui.theme

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.roboexpo.navigator.R

/**
 * Central brand configuration for DishaSetu.
 *
 * Update the launch emblem text, colors, timing, or campus background drawable here
 * when final brand assets are supplied.
 */
object DishaSetuBrand {
    @StringRes
    val appNameRes: Int = R.string.app_name

    @StringRes
    val taglineRes: Int = R.string.brand_tagline

    @StringRes
    val venueTitleRes: Int = R.string.home_title

    /** Temporary launch emblem text; confirm or update spelling here and in strings.xml. */
    @StringRes
    val launchEmblemTextRes: Int = R.string.launch_emblem_text

    @StringRes
    val launchEmblemSubtitleRes: Int = R.string.launch_emblem_subtitle

    /** Total hold time for the brief branded opening screen before fading into Home. */
    const val LAUNCH_HOLD_DURATION_MS = 1_150L
    const val LAUNCH_FADE_DURATION_MS = 320

    /** Launch screen solid blue backdrop and emblem accents. */
    val LaunchBackgroundBlue = Color(0xFF124E96)
    val LaunchBackgroundDeepBlue = Color(0xFF0C366B)
    val LaunchEmblemForeground = Color.White
    val LaunchGoldAccent = Color(0xFFF7B733)

    /**
     * Optional subtle campus photo used behind non-map surfaces.
     * Set [ENABLE_CAMPUS_BACKGROUND] to false or replace [campusBackgroundDrawableRes] to update.
     */
    const val ENABLE_CAMPUS_BACKGROUND = true

    @DrawableRes
    val campusBackgroundDrawableRes: Int? = R.drawable.campus_background

    const val CAMPUS_BACKGROUND_ALPHA = 0.13f
}
