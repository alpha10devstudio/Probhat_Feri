package com.alpha10.probhatferi.keyboard

import com.alpha10.probhatferi.data.KeyboardSettings
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure-Kotlin responsive keyboard dimension calculator.
 *
 * Portrait mode preserves every configured DP/SP value unchanged so Portrait
 * layout and visual appearance remain identical. Landscape mode computes the
 * target keyboard height as [KeyboardSettings.landscapeHeightPercent]% of the
 * available screen height (default 50%) and proportionally scales sections,
 * key rows, paddings, spacings, utility panel cells/bars, and text sizes so
 * no key or control ever clips.
 */
object KeyboardDimensionCalculator {

    data class ResolvedDimensions(
        val isLandscape: Boolean,
        val targetTotalHeightPx: Int,
        val totalHeightPx: Int,
        val outerPadTopPx: Int,
        val outerPadBottomPx: Int,
        val outerPadHorizontalPx: Int,
        val contextRowHeightPx: Int,
        val contextRowVerticalPadPx: Int,
        val contextChipVerticalPadPx: Int,
        val contextPlaceholderTextSizeSp: Float,
        val contextChipTextSizeSp: Float,
        val contextSecondaryTextSizeSp: Float,
        val contextActionWidthPx: Int,
        val contextActionIconPx: Int,
        val toolbarTopMarginPx: Int,
        val toolbarBottomMarginPx: Int,
        val toolbarHeightPx: Int,
        val toolbarVerticalPadPx: Int,
        val toolbarIconSizePx: Int,
        val toolbarTextSizeSp: Float,
        val displayAreaHeightPx: Int,
        val keySpacingPx: Int,
        val keyPaddingPx: Int,
        val cornerRadiusDp: Int,
        val keyShadowElevationPx: Float,
        val key3dPressShiftPx: Int,
        val key3dNormalInsetPx: Int,
        val effectiveRowHeightPx: Int,
        val keyIconSizePx: Int,
        val keyFontScale: Float,
        val uiFontScale: Float,
        val maxSafeGlyphSp: Float,
        val hintTextSizeSp: Float,
        val hintTopMarginPx: Int,
        val keyIdTextSizeSp: Float,
        val spaceTextSizeSp: Float,
        val toggleKeyTextSizeSp: Float,
        val editingKeyTextSizeSp: Float,
        val editingRow1TextSizeSp: Float,
        val bracketKeyTextSizeSp: Float,
        val calcOpTextSizeSp: Float,
        val calcDotTextSizeSp: Float,
        val panelPadSmallPx: Int,
        val panelPadMediumPx: Int,
        val categorySymbolCellHeightPx: Int,
        val categorySymbolBottomKeyHeightPx: Int,
        val clipboardHeaderBtnHeightPx: Int,
        val clipboardItemTextSizeSp: Float,
        val clipboardItemPadVerticalPx: Int,
        val clipboardPinBtnSizePx: Int,
        val emojiTabHeightPx: Int,
        val emojiTabTextSizeSp: Float,
        val emojiCellHeightPx: Int,
        val emojiCellTextSizeSp: Float,
        val bottomUtilityBarHeightPx: Int
    ) {
        fun scaleKeyFont(baseSp: Float): Float {
            if (!isLandscape) return baseSp
            val upper = minOf(baseSp * 1.15f, maxSafeGlyphSp).coerceAtLeast(8.5f)
            return (baseSp * keyFontScale).coerceIn(8.5f, upper)
        }

        fun scaleUiFont(baseSp: Float, minSp: Float = 8.5f): Float {
            if (!isLandscape) return baseSp
            val upper = (baseSp * 1.15f).coerceAtLeast(minSp)
            return (baseSp * uiFontScale).coerceIn(minSp, upper)
        }
    }

    fun resolve(
        isLandscape: Boolean,
        availableScreenHeightPx: Int,
        settings: KeyboardSettings,
        density: Float,
        dpToPx: (Int) -> Int = { value -> (value * density).toInt() }
    ): ResolvedDimensions {
        val safeDensity = density.coerceAtLeast(0.75f)
        val rowCount = if (settings.numberRowEnabled) 5 else 4

        val baseOuterPadTopPx = dpToPx(4)
        val baseOuterPadBottomPx = dpToPx(6)
        val baseOuterPadHorizontalPx = dpToPx(4)
        val baseContextRowHeightPx = dpToPx(settings.contextRowHeightDp)
        val baseToolbarTopMarginPx = dpToPx(2)
        val baseToolbarHeightPx = dpToPx(settings.toolbarHeightDp)
        val baseToolbarBottomMarginPx = dpToPx(4)
        val baseKeySpacingPx = dpToPx(settings.keySpacingDp)
        val baseRowsHeightPx = (rowCount * dpToPx(settings.keyHeightDp)) + ((rowCount - 1) * baseKeySpacingPx)
        val baseDisplayAreaHeightPx = maxOf(dpToPx(settings.keyboardHeightDp), baseRowsHeightPx)

        val portraitTotalHeightPx = baseOuterPadTopPx +
            baseOuterPadBottomPx +
            baseContextRowHeightPx +
            baseToolbarTopMarginPx +
            baseToolbarHeightPx +
            baseToolbarBottomMarginPx +
            baseDisplayAreaHeightPx

        if (!isLandscape || availableScreenHeightPx <= 0) {
            val effectiveRowH = ((baseDisplayAreaHeightPx - (rowCount - 1) * baseKeySpacingPx)
                .coerceAtLeast(rowCount)) / rowCount
            return ResolvedDimensions(
                isLandscape = false,
                targetTotalHeightPx = portraitTotalHeightPx,
                totalHeightPx = portraitTotalHeightPx,
                outerPadTopPx = baseOuterPadTopPx,
                outerPadBottomPx = baseOuterPadBottomPx,
                outerPadHorizontalPx = baseOuterPadHorizontalPx,
                contextRowHeightPx = baseContextRowHeightPx,
                contextRowVerticalPadPx = dpToPx(2),
                contextChipVerticalPadPx = dpToPx(2),
                contextPlaceholderTextSizeSp = 12f,
                contextChipTextSizeSp = 13f,
                contextSecondaryTextSizeSp = 11.5f,
                contextActionWidthPx = dpToPx(34),
                contextActionIconPx = dpToPx(16),
                toolbarTopMarginPx = baseToolbarTopMarginPx,
                toolbarBottomMarginPx = baseToolbarBottomMarginPx,
                toolbarHeightPx = baseToolbarHeightPx,
                toolbarVerticalPadPx = dpToPx(3),
                toolbarIconSizePx = dpToPx(20),
                toolbarTextSizeSp = 12.5f,
                displayAreaHeightPx = baseDisplayAreaHeightPx,
                keySpacingPx = baseKeySpacingPx,
                keyPaddingPx = dpToPx(settings.keyPaddingDp),
                cornerRadiusDp = settings.cornerRadiusDp,
                keyShadowElevationPx = dpToPx(2).toFloat(),
                key3dPressShiftPx = dpToPx(1),
                key3dNormalInsetPx = dpToPx(3),
                effectiveRowHeightPx = effectiveRowH,
                keyIconSizePx = dpToPx(20),
                keyFontScale = 1f,
                uiFontScale = 1f,
                maxSafeGlyphSp = 40f,
                hintTextSizeSp = 10f,
                hintTopMarginPx = dpToPx(1),
                keyIdTextSizeSp = 8f,
                spaceTextSizeSp = 13f,
                toggleKeyTextSizeSp = 14f,
                editingKeyTextSizeSp = 13f,
                editingRow1TextSizeSp = 12.5f,
                bracketKeyTextSizeSp = 15.5f,
                calcOpTextSizeSp = 18f,
                calcDotTextSizeSp = 20f,
                panelPadSmallPx = dpToPx(4),
                panelPadMediumPx = dpToPx(6),
                categorySymbolCellHeightPx = dpToPx(settings.keyHeightDp.coerceIn(36, 46)),
                categorySymbolBottomKeyHeightPx = dpToPx(settings.keyHeightDp),
                clipboardHeaderBtnHeightPx = dpToPx(32),
                clipboardItemTextSizeSp = 14f,
                clipboardItemPadVerticalPx = dpToPx(8),
                clipboardPinBtnSizePx = dpToPx(34),
                emojiTabHeightPx = dpToPx(30),
                emojiTabTextSizeSp = 11.5f,
                emojiCellHeightPx = dpToPx(40),
                emojiCellTextSizeSp = 22f,
                bottomUtilityBarHeightPx = dpToPx(38)
            )
        }

        val clampedPercent = settings.landscapeHeightPercent.coerceIn(
            KeyboardSettings.MIN_LANDSCAPE_HEIGHT_PERCENT,
            KeyboardSettings.MAX_LANDSCAPE_HEIGHT_PERCENT
        )
        val minUsableHeightPx = dpToPx(112).coerceAtMost(availableScreenHeightPx)
        val maxUsableHeightPx = (availableScreenHeightPx * 0.80f).roundToInt().coerceAtLeast(minUsableHeightPx)
        val targetTotalHeightPx = ((availableScreenHeightPx * clampedPercent) / 100f)
            .roundToInt()
            .coerceIn(minUsableHeightPx, maxUsableHeightPx)

        val scale = (targetTotalHeightPx.toFloat() / portraitTotalHeightPx.coerceAtLeast(1).toFloat())
            .coerceIn(0.30f, 1.35f)

        val outerPadTopPx = (baseOuterPadTopPx * scale).roundToInt()
            .coerceIn(dpToPx(1), baseOuterPadTopPx.coerceAtLeast(dpToPx(1)))
        val outerPadBottomPx = (baseOuterPadBottomPx * scale).roundToInt()
            .coerceIn(dpToPx(1), baseOuterPadBottomPx.coerceAtLeast(dpToPx(1)))
        val toolbarTopMarginPx = (baseToolbarTopMarginPx * scale).roundToInt()
            .coerceIn(1, baseToolbarTopMarginPx.coerceAtLeast(1))
        val toolbarBottomMarginPx = (baseToolbarBottomMarginPx * scale).roundToInt()
            .coerceIn(1, baseToolbarBottomMarginPx.coerceAtLeast(1))

        val contextRowHeightPx = (baseContextRowHeightPx * scale).roundToInt()
            .coerceIn(dpToPx(18), (baseContextRowHeightPx * 1.15f).roundToInt().coerceAtLeast(dpToPx(18)))
        val toolbarHeightPx = (baseToolbarHeightPx * scale).roundToInt()
            .coerceIn(dpToPx(20), (baseToolbarHeightPx * 1.15f).roundToInt().coerceAtLeast(dpToPx(20)))

        val fixedChromePx = outerPadTopPx +
            outerPadBottomPx +
            contextRowHeightPx +
            toolbarTopMarginPx +
            toolbarHeightPx +
            toolbarBottomMarginPx
        val displayAreaHeightPx = (targetTotalHeightPx - fixedChromePx)
            .coerceAtLeast(dpToPx(56))
        val totalHeightPx = fixedChromePx + displayAreaHeightPx

        val keySpacingPx = (baseKeySpacingPx * scale).roundToInt()
            .coerceIn(dpToPx(2).coerceAtLeast(1), baseKeySpacingPx.coerceAtLeast(dpToPx(2)))
        val usableRowsPx = (displayAreaHeightPx - (rowCount - 1) * keySpacingPx).coerceAtLeast(rowCount)
        val effectiveRowHeightPx = usableRowsPx / rowCount
        val effectiveRowHeightDp = effectiveRowHeightPx.toFloat() / safeDensity

        val displayScale = (displayAreaHeightPx.toFloat() / baseDisplayAreaHeightPx.coerceAtLeast(1).toFloat())
            .coerceIn(0.30f, 1.35f)
        val keyFontScale = displayScale.pow(0.68f).coerceIn(0.55f, 1.15f)
        val uiFontScale = scale.pow(0.62f).coerceIn(0.68f, 1.10f)
        val maxSafeGlyphSp = (effectiveRowHeightDp * 0.64f).coerceIn(8.5f, 30f)

        val keyPaddingPx = (dpToPx(settings.keyPaddingDp) * displayScale).roundToInt()
            .coerceIn(0, dpToPx(settings.keyPaddingDp))
        val cornerRadiusDp = (settings.cornerRadiusDp * displayScale.coerceAtLeast(0.65f)).roundToInt()
            .coerceIn(3, settings.cornerRadiusDp.coerceAtLeast(3))
        val keyIconSizePx = (effectiveRowHeightPx * 0.56f).roundToInt()
            .coerceIn(dpToPx(11), dpToPx(20))

        val contextVerticalPadPx = if (contextRowHeightPx <= dpToPx(24)) 1 else dpToPx(2)
        val contextChipVerticalPadPx = if (contextRowHeightPx <= dpToPx(24)) 0 else dpToPx(1)
        val contextActionWidthPx = (dpToPx(34) * uiFontScale).roundToInt()
            .coerceIn(dpToPx(22), dpToPx(36))
        val contextActionIconPx = (contextRowHeightPx * 0.52f).roundToInt()
            .coerceIn(dpToPx(11), dpToPx(16))

        val toolbarVerticalPadPx = if (toolbarHeightPx <= dpToPx(26)) 1 else dpToPx(2)
        val toolbarIconSizePx = (toolbarHeightPx * 0.56f).roundToInt()
            .coerceIn(dpToPx(11), dpToPx(20))

        val panelPadSmallPx = (dpToPx(4) * displayScale).roundToInt().coerceIn(dpToPx(1), dpToPx(4))
        val panelPadMediumPx = (dpToPx(6) * displayScale).roundToInt().coerceIn(dpToPx(2), dpToPx(6))

        val bottomUtilityBarHeightPx = effectiveRowHeightPx.coerceIn(dpToPx(20), dpToPx(38))
        val categorySymbolBottomKeyHeightPx = effectiveRowHeightPx.coerceIn(dpToPx(20), dpToPx(settings.keyHeightDp))
        val clipboardHeaderBtnHeightPx = (dpToPx(32) * scale).roundToInt().coerceIn(dpToPx(20), dpToPx(32))
        val emojiTabHeightPx = (dpToPx(30) * scale).roundToInt().coerceIn(dpToPx(18), dpToPx(30))

        val emojiAvailableGridPx = (displayAreaHeightPx - emojiTabHeightPx - bottomUtilityBarHeightPx - panelPadSmallPx * 4)
            .coerceAtLeast(dpToPx(32))
        val emojiCellHeightPx = minOf(
            (dpToPx(40) * displayScale).roundToInt().coerceIn(dpToPx(22), dpToPx(40)),
            (emojiAvailableGridPx / 2).coerceAtLeast(dpToPx(18))
        )

        val categoryAvailableGridPx = (displayAreaHeightPx - categorySymbolBottomKeyHeightPx - keySpacingPx)
            .coerceAtLeast(dpToPx(32))
        val categorySymbolCellHeightPx = minOf(
            (dpToPx(settings.keyHeightDp.coerceIn(36, 46)) * displayScale).roundToInt()
                .coerceIn(dpToPx(22), dpToPx(46)),
            (categoryAvailableGridPx / 2).coerceAtLeast(dpToPx(18))
        )

        fun clampSp(baseSp: Float, minPreferredSp: Float, safeCapSp: Float): Float {
            val upper = minOf(baseSp, safeCapSp).coerceAtLeast(7.5f)
            val lower = minOf(minPreferredSp, upper)
            return (baseSp * keyFontScale).coerceIn(lower, upper)
        }

        return ResolvedDimensions(
            isLandscape = true,
            targetTotalHeightPx = targetTotalHeightPx,
            totalHeightPx = totalHeightPx,
            outerPadTopPx = outerPadTopPx,
            outerPadBottomPx = outerPadBottomPx,
            outerPadHorizontalPx = baseOuterPadHorizontalPx,
            contextRowHeightPx = contextRowHeightPx,
            contextRowVerticalPadPx = contextVerticalPadPx,
            contextChipVerticalPadPx = contextChipVerticalPadPx,
            contextPlaceholderTextSizeSp = (12f * uiFontScale).coerceIn(8.5f, 12.5f),
            contextChipTextSizeSp = (13f * uiFontScale).coerceIn(9f, 13.5f),
            contextSecondaryTextSizeSp = (11.5f * uiFontScale).coerceIn(8f, 12f),
            contextActionWidthPx = contextActionWidthPx,
            contextActionIconPx = contextActionIconPx,
            toolbarTopMarginPx = toolbarTopMarginPx,
            toolbarBottomMarginPx = toolbarBottomMarginPx,
            toolbarHeightPx = toolbarHeightPx,
            toolbarVerticalPadPx = toolbarVerticalPadPx,
            toolbarIconSizePx = toolbarIconSizePx,
            toolbarTextSizeSp = (12.5f * uiFontScale).coerceIn(9f, 13f),
            displayAreaHeightPx = displayAreaHeightPx,
            keySpacingPx = keySpacingPx,
            keyPaddingPx = keyPaddingPx,
            cornerRadiusDp = cornerRadiusDp,
            keyShadowElevationPx = (dpToPx(2) * displayScale).coerceIn(0f, dpToPx(2).toFloat()),
            key3dPressShiftPx = dpToPx(1),
            key3dNormalInsetPx = if (effectiveRowHeightPx < dpToPx(26)) dpToPx(1) else dpToPx(2),
            effectiveRowHeightPx = effectiveRowHeightPx,
            keyIconSizePx = keyIconSizePx,
            keyFontScale = keyFontScale,
            uiFontScale = uiFontScale,
            maxSafeGlyphSp = maxSafeGlyphSp,
            hintTextSizeSp = (10f * keyFontScale).coerceIn(6.5f, 10f),
            hintTopMarginPx = if (effectiveRowHeightPx < dpToPx(22)) 0 else dpToPx(1),
            keyIdTextSizeSp = (8f * keyFontScale).coerceIn(5.5f, 8f),
            spaceTextSizeSp = clampSp(13f, 9f, maxSafeGlyphSp),
            toggleKeyTextSizeSp = clampSp(14f, 9.5f, maxSafeGlyphSp),
            editingKeyTextSizeSp = clampSp(13f, 9f, maxSafeGlyphSp),
            editingRow1TextSizeSp = clampSp(12.5f, 8.5f, maxSafeGlyphSp),
            bracketKeyTextSizeSp = clampSp(15.5f, 9.5f, maxSafeGlyphSp * 0.9f),
            calcOpTextSizeSp = clampSp(18f, 10f, maxSafeGlyphSp),
            calcDotTextSizeSp = clampSp(20f, 11f, maxSafeGlyphSp),
            panelPadSmallPx = panelPadSmallPx,
            panelPadMediumPx = panelPadMediumPx,
            categorySymbolCellHeightPx = categorySymbolCellHeightPx,
            categorySymbolBottomKeyHeightPx = categorySymbolBottomKeyHeightPx,
            clipboardHeaderBtnHeightPx = clipboardHeaderBtnHeightPx,
            clipboardItemTextSizeSp = (14f * uiFontScale).coerceIn(10f, 14.5f),
            clipboardItemPadVerticalPx = (dpToPx(8) * displayScale).roundToInt().coerceIn(dpToPx(3), dpToPx(8)),
            clipboardPinBtnSizePx = (dpToPx(34) * scale).roundToInt().coerceIn(dpToPx(22), dpToPx(34)),
            emojiTabHeightPx = emojiTabHeightPx,
            emojiTabTextSizeSp = (11.5f * uiFontScale).coerceIn(8.5f, 12f),
            emojiCellHeightPx = emojiCellHeightPx,
            emojiCellTextSizeSp = ((emojiCellHeightPx.toFloat() / safeDensity) * 0.56f).coerceIn(12f, 22f),
            bottomUtilityBarHeightPx = bottomUtilityBarHeightPx
        )
    }
}
