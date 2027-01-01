package com.alpha10.probhatferi.layout.beta

/**
 * Identifiers for selectable Bengali keyboard layouts.
 * [ORIGINAL] remains the default production layout.
 */
enum class BanglaLayoutId {
    ORIGINAL,
    BETA_DRAFT_6,
    CUSTOM
}

/**
 * Unified, read-only mapping representation shared across Original and Beta layouts.
 */
data class LayoutMapping(
    val code: String,
    val id: String,
    val base: String,
    val shift: String,
    val longPress: List<String> = emptyList(),
    val note: String? = null
)

/**
 * Fully resolved layout definition consumed by the on-screen keyboard,
 * physical keyboard mapper, and home screen preview renderer.
 */
data class LayoutDefinition(
    val id: BanglaLayoutId,
    val displayName: String,
    val rows: List<List<String>>,
    val keys: Map<String, LayoutMapping>,
    val bengaliDigits: List<String>,
    val isFallback: Boolean = false
)
