package com.monarchfocus.app.core.theme

import kotlinx.serialization.Serializable

/**
 * Serializable theme definition for Monarch Focus.
 *
 * Colors are stored as validated `#RRGGBB` hex strings so the core layer
 * remains free of Android graphics dependencies and directly testable on the JVM.
 */
@Serializable
data class ThemeSpec(
    val id: String,
    val name: String,
    val subtitle: String,
    val vibeTag: String,
    val bgHex: String,
    val surfaceHex: String,
    val surfaceElevatedHex: String,
    val primaryHex: String,
    val secondaryHex: String,
    val accentHex: String,
    val textPrimaryHex: String,
    val textMutedHex: String,
    val rankTitles: List<String>,
    val quotes: List<String>,
    val isRemote: Boolean = false
)
