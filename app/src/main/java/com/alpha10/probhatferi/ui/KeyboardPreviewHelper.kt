package com.alpha10.probhatferi.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.alpha10.probhatferi.R
import com.alpha10.probhatferi.data.CenterCropImageDrawable
import com.alpha10.probhatferi.data.CustomThemeConfig
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.data.KeyboardSettings
import com.alpha10.probhatferi.data.ResolvedThemePalette
import com.alpha10.probhatferi.data.ThemeImageStorage
import com.alpha10.probhatferi.data.ThemePaletteResolver
import com.alpha10.probhatferi.keyboard.FontManager
import com.alpha10.probhatferi.keyboard.KeyFontRole
import com.alpha10.probhatferi.layout.beta.BanglaLayoutId
import com.alpha10.probhatferi.layout.beta.BetaLayoutAdapter
import com.alpha10.probhatferi.layout.beta.LayoutManager

object KeyboardPreviewHelper {

    fun resolvePreviewPalette(
        settings: KeyboardSettings,
        systemDark: Boolean,
        overrideTheme: CustomThemeConfig? = null
    ): ResolvedThemePalette {
        return ThemePaletteResolver.resolve(settings, systemDark, overrideTheme)
    }

    fun renderFullMiniKeyboard(
        context: Context,
        container: FrameLayout,
        settings: KeyboardSettings,
        fontManager: FontManager,
        systemDark: Boolean,
        overrideTheme: CustomThemeConfig? = null,
        showSampleBar: Boolean = false
    ) {
        container.removeAllViews()
        val palette = resolvePreviewPalette(settings, systemDark, overrideTheme)
        val custom = palette.customTheme
        val radiusPx = dp(context, settings.cornerRadiusDp)
        val spacingPx = dp(context, settings.keySpacingDp).coerceAtLeast(dp(context, 2))
        val bnSp = settings.bengaliFontSizeSp.toFloat().coerceIn(12f, 20f)
        val enSp = settings.englishFontSizeSp.toFloat().coerceIn(11f, 16f)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8))
        }

        val bgHolder = FrameLayout(context)
        val previewCornerPx = dp(context, 12).toFloat()
        val clipDrawable = GradientDrawable().apply {
            setColor(palette.kbBg)
            cornerRadius = previewCornerPx
        }
        bgHolder.background = clipDrawable
        bgHolder.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, previewCornerPx)
            }
        }
        bgHolder.clipToOutline = true

        if (custom != null && !custom.imagePath.isNullOrBlank()) {
            val bmp = ThemeImageStorage.renderStyledBitmap(
                imagePath = custom.imagePath,
                brightnessPercent = custom.imageBrightness,
                blurPercent = custom.bgBlur,
                overlayPercent = custom.bgOverlay
            )
            if (bmp != null) {
                bgHolder.background = CenterCropImageDrawable(bmp, previewCornerPx)
            }
        }

        if (showSampleBar) {
            val sampleBar = TextView(context).apply {
                text = if (settings.defaultLanguage == KeyboardLanguage.BENGALI) {
                    when (settings.banglaLayoutId) {
                        BanglaLayoutId.BETA_DRAFT_6 -> "বাংলা কিবোর্ড Preview (নবপল্লব)"
                        BanglaLayoutId.CUSTOM -> {
                            val customLayout = LayoutManager.getLayout(
                                settings.banglaLayoutId,
                                context,
                                settings.activeCustomLayoutId
                            )
                            "বাংলা কিবোর্ড Preview (${customLayout.displayName})"
                        }
                        BanglaLayoutId.ORIGINAL -> "বাংলা কিবোর্ড Preview"
                    }
                } else {
                    "English Keyboard Preview"
                }
                setTextColor(Color.parseColor("#0F172A"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = fontManager.resolveTypeface(
                    text.toString(),
                    KeyFontRole.BENGALI,
                    settings.bengaliFontWeight.weight
                )
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(context, 10), dp(context, 7), dp(context, 10), dp(context, 7))
                background = GradientDrawable().apply {
                    setColor(Color.WHITE)
                    cornerRadius = dp(context, 8).toFloat()
                }
            }
            root.addView(sampleBar, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = spacingPx + dp(context, 2) })
        }

        // Context / Suggestion preview strip
        val contextPreviewRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val sampleWords = listOf("বাংলা", "প্রভাত", "কবিতা")
        sampleWords.forEachIndexed { idx, word ->
            val chip = TextView(context).apply {
                text = word
                setTextColor(palette.contextText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = fontManager.resolveTypeface(word, KeyFontRole.BENGALI, settings.keyFontWeight.weight)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(context, 6), dp(context, 3), dp(context, 6), dp(context, 3))
                background = GradientDrawable().apply {
                    setColor(palette.contextBg)
                    cornerRadius = dp(context, 6).toFloat()
                }
            }
            contextPreviewRow.addView(chip, LinearLayout.LayoutParams(0, dp(context, 24), 1f).apply {
                if (idx < sampleWords.lastIndex) marginEnd = dp(context, 4)
            })
        }
        val contextEditChip = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(palette.contextBg)
                cornerRadius = dp(context, 6).toFloat()
            }
        }
        contextEditChip.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_edit)
            setColorFilter(palette.contextText)
        }, FrameLayout.LayoutParams(dp(context, 12), dp(context, 12), Gravity.CENTER))
        contextPreviewRow.addView(contextEditChip, LinearLayout.LayoutParams(dp(context, 26), dp(context, 24)).apply {
            marginStart = dp(context, 4)
        })
        root.addView(contextPreviewRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(context, 4) })

        // Unified Toolbar preview bar
        val toolbarBorder = Color.argb(
            64,
            Color.red(palette.borderColor),
            Color.green(palette.borderColor),
            Color.blue(palette.borderColor)
        )
        val toolbarPreview = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 4), dp(context, 3), dp(context, 4), dp(context, 3))
            background = GradientDrawable().apply {
                setColor(palette.toolbarBg)
                cornerRadius = dp(context, 8).toFloat()
                setStroke(dp(context, 1), toolbarBorder)
            }
        }
        val toolbarIcons = listOf(
            R.drawable.ic_settings to false,
            (if (palette.isDark) R.drawable.ic_sun else R.drawable.ic_moon) to false,
            R.drawable.ic_emoji to false,
            R.drawable.ic_mic to false,
            R.drawable.ic_clipboard to false,
            R.drawable.ic_keyboard_return to true
        )
        toolbarIcons.forEachIndexed { idx, (iconRes, active) ->
            val btn = FrameLayout(context).apply {
                if (active) {
                    background = GradientDrawable().apply {
                        setColor(palette.toolbarActiveBg)
                        cornerRadius = dp(context, 6).toFloat()
                    }
                }
            }
            btn.addView(ImageView(context).apply {
                setImageResource(iconRes)
                setColorFilter(if (active) palette.toolbarActiveIcon else palette.toolbarIcon)
            }, FrameLayout.LayoutParams(dp(context, 15), dp(context, 15), Gravity.CENTER))
            toolbarPreview.addView(btn, LinearLayout.LayoutParams(0, dp(context, 24), 1f).apply {
                if (idx < toolbarIcons.lastIndex) marginEnd = dp(context, 2)
            })
        }
        root.addView(toolbarPreview, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = spacingPx + dp(context, 2) })

        val previewRows = if (
            settings.banglaLayoutId == BanglaLayoutId.BETA_DRAFT_6 ||
            settings.banglaLayoutId == BanglaLayoutId.CUSTOM
        ) {
            BetaLayoutAdapter.buildPreviewRows(
                LayoutManager.getLayout(
                    settings.banglaLayoutId,
                    context,
                    settings.activeCustomLayoutId
                )
            )
        } else {
            emptyList()
        }
        val row1 = previewRows.getOrNull(0)
            ?: listOf("ক" to "খ", "খ" to "ঘ", "গ" to "ঙ", "ঘ" to "ঞ", "ঙ" to "ং", "চ" to "ছ", "ছ" to "জ", "জ" to "ঝ")
        val row2 = previewRows.getOrNull(1)
            ?: listOf("ট" to "ঠ", "ঠ" to "ঢ", "ড" to "ঢ", "ত" to "থ", "থ" to "দ", "দ" to "ধ", "ধ" to "ন", "ন" to "ণ")
        val isBetaPreview = previewRows.size >= 2

        fun buildRow(items: List<Pair<String, String>>): LinearLayout {
            return LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                items.forEachIndexed { idx, (label, hint) ->
                    val cell = FrameLayout(context).apply {
                        background = buildPreviewKeyDrawable(
                            context = context,
                            baseColor = palette.keyBg,
                            borderColor = palette.borderColor,
                            cornerRadiusPx = radiusPx.toFloat(),
                            showBorder = settings.showKeyBorder,
                            is3dKeys = palette.is3dKeys
                        )
                        elevation = if (settings.showKeyShadow || palette.is3dKeys) dp(context, 2).toFloat() else 0f
                        setPadding(dp(context, settings.keyPaddingDp), dp(context, 2), dp(context, settings.keyPaddingDp), dp(context, 2))
                    }
                    val mainTv = TextView(context).apply {
                        text = label
                        setTextColor(palette.text)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isBetaPreview) bnSp.coerceAtMost(14f) else bnSp)
                        typeface = fontManager.resolveTypeface(
                            label,
                            KeyFontRole.BENGALI,
                            settings.bengaliFontWeight.weight
                        )
                        gravity = Gravity.CENTER
                        includeFontPadding = true
                    }
                    cell.addView(mainTv, FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    ))
                    if (settings.showSecondaryLabels) {
                        val hintTv = TextView(context).apply {
                            text = hint
                            setTextColor(palette.muted)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isBetaPreview) 7.5f else 8f)
                            if (isBetaPreview) {
                                typeface = fontManager.resolveTypeface(
                                    hint,
                                    KeyFontRole.BENGALI,
                                    settings.bengaliFontWeight.weight
                                )
                            }
                            includeFontPadding = false
                        }
                        cell.addView(hintTv, FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.TOP or Gravity.END
                        ).apply {
                            topMargin = dp(context, 1)
                            marginEnd = dp(context, 2)
                        })
                    }
                    addView(cell, LinearLayout.LayoutParams(0, dp(context, 34), 1f).apply {
                        if (idx < items.lastIndex) marginEnd = spacingPx
                    })
                }
            }
        }

        root.addView(buildRow(row1), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = spacingPx })

        root.addView(buildRow(row2), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = spacingPx })

        // Bottom utility strip preview
        val bottomRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val bottomItems = listOf(
            Triple("?১২৩", 1.2f, palette.specialBg to palette.specialKeyText),
            Triple("EN", 1.0f, palette.specialBg to palette.specialKeyText),
            Triple("বাংলা", 1.1f, palette.specialBg to palette.specialKeyText),
            Triple("প্রভাতফেরী", 2.8f, palette.keyBg to palette.muted),
            Triple("↵", 1.2f, palette.enterBg to palette.enterIcon)
        )
        bottomItems.forEachIndexed { idx, (label, weight, bgAndInk) ->
            val (bg, ink) = bgAndInk
            val isEnter = idx == bottomItems.lastIndex
            val tv = TextView(context).apply {
                text = label
                setTextColor(ink)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, enSp.coerceAtMost(12f))
                val role = if (label.any { it in '\u0980'..'\u09FF' }) KeyFontRole.BENGALI else KeyFontRole.ENGLISH
                val w = if (role == KeyFontRole.BENGALI) settings.bengaliFontWeight.weight else settings.englishFontWeight.weight
                typeface = fontManager.resolveTypeface(label, role, w)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                background = buildPreviewKeyDrawable(
                    context = context,
                    baseColor = bg,
                    borderColor = palette.borderColor,
                    cornerRadiusPx = radiusPx.toFloat(),
                    showBorder = settings.showKeyBorder && !isEnter,
                    is3dKeys = palette.is3dKeys
                )
                elevation = if (settings.showKeyShadow || palette.is3dKeys) dp(context, 2).toFloat() else 0f
            }
            bottomRow.addView(tv, LinearLayout.LayoutParams(0, dp(context, 32), weight).apply {
                if (idx < bottomItems.lastIndex) marginEnd = spacingPx
            })
        }
        root.addView(bottomRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        bgHolder.addView(root, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        container.addView(bgHolder, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
    }

    fun buildThemeCardThumbnail(
        context: Context,
        theme: CustomThemeConfig,
        fontManager: FontManager
    ): View {
        val kbBg = parseHex(theme.kbBgHex, Color.parseColor("#1E293B"))
        val keyBg = parseHex(theme.keyBgHex, Color.parseColor("#334155"))
        val textCol = parseHex(theme.keyTextHex, Color.WHITE)
        val borderCol = parseHex(theme.borderHex, Color.parseColor("#475569"))
        val toolbarBg = parseHex(theme.resolvedToolbarBgHex(), Color.parseColor("#253247"))
        val toolbarActiveBg = parseHex(theme.resolvedToolbarActiveBgHex(), Color.parseColor("#1A73E8"))

        val frame = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(kbBg)
                cornerRadius = dp(context, 10).toFloat()
            }
            setPadding(dp(context, 6), dp(context, 6), dp(context, 6), dp(context, 6))
        }
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        // Mini unified toolbar indicator at top of card thumbnail
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 3), dp(context, 2), dp(context, 3), dp(context, 2))
            background = GradientDrawable().apply {
                setColor(toolbarBg)
                cornerRadius = dp(context, 4).toFloat()
            }
        }
        for (i in 0 until 4) {
            val dot = View(context).apply {
                background = GradientDrawable().apply {
                    setColor(if (i == 3) toolbarActiveBg else parseHex(theme.resolvedToolbarIconHex(), Color.LTGRAY))
                    cornerRadius = dp(context, 2).toFloat()
                }
            }
            bar.addView(dot, LinearLayout.LayoutParams(0, dp(context, 4), 1f).apply {
                if (i < 3) marginEnd = dp(context, 3)
            })
        }
        col.addView(bar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(context, 4) })

        val r1 = listOf("ক", "খ", "গ", "ঘ")
        val r2 = listOf("চ", "ছ", "জ", "ঝ")

        listOf(r1, r2).forEachIndexed { rIdx, chars ->
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            chars.forEachIndexed { cIdx, ch ->
                val key = TextView(context).apply {
                    text = ch
                    setTextColor(textCol)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = fontManager.resolveTypeface(ch, KeyFontRole.BENGALI, 500)
                    gravity = Gravity.CENTER
                    background = buildPreviewKeyDrawable(
                        context = context,
                        baseColor = keyBg,
                        borderColor = borderCol,
                        cornerRadiusPx = dp(context, 6).toFloat(),
                        showBorder = true,
                        is3dKeys = theme.is3dKeys
                    )
                }
                row.addView(key, LinearLayout.LayoutParams(0, dp(context, 22), 1f).apply {
                    if (cIdx < chars.lastIndex) marginEnd = dp(context, 4)
                })
            }
            col.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                if (rIdx == 0) bottomMargin = dp(context, 4)
            })
        }
        frame.addView(col)
        return frame
    }

    private fun buildPreviewKeyDrawable(
        context: Context,
        baseColor: Int,
        borderColor: Int,
        cornerRadiusPx: Float,
        showBorder: Boolean,
        is3dKeys: Boolean
    ): Drawable {
        if (!is3dKeys) {
            return GradientDrawable().apply {
                setColor(baseColor)
                cornerRadius = cornerRadiusPx
                if (showBorder) {
                    setStroke(dp(context, 1), borderColor)
                }
            }
        }
        val baseLayer = GradientDrawable().apply {
            setColor(shadeColor(baseColor, 0.56f))
            cornerRadius = cornerRadiusPx
            setStroke(dp(context, 1), borderColor)
        }
        val topLayer = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                tintColor(baseColor, 0.14f),
                baseColor,
                shadeColor(baseColor, 0.90f)
            )
        ).apply {
            cornerRadius = cornerRadiusPx
            setStroke(dp(context, 1), tintColor(baseColor, 0.22f))
        }
        return LayerDrawable(arrayOf(baseLayer, topLayer)).apply {
            setLayerInset(1, 0, 0, 0, dp(context, 2))
        }
    }

    private fun tintColor(color: Int, factor: Float): Int {
        val a = Color.alpha(color)
        val r = (Color.red(color) + (255 - Color.red(color)) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * factor).toInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    private fun shadeColor(color: Int, factor: Float): Int {
        val a = Color.alpha(color)
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    private fun parseHex(hex: String, fallback: Int): Int {
        return runCatching { Color.parseColor(hex) }.getOrDefault(fallback)
    }

    private fun dp(context: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
