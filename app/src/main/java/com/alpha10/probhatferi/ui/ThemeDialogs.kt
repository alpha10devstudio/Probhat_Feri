package com.alpha10.probhatferi.ui

import android.content.Context
import android.content.DialogInterface
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.alpha10.probhatferi.data.KeyFontWeightOption
import com.google.android.material.dialog.MaterialAlertDialogBuilder

object ThemeDialogs {

    private val PRESET_SWATCHES = listOf(
        "#0F172A", "#1E293B", "#1E2125", "#334155", "#3E434B", "#475569",
        "#FFFFFF", "#E2E8F0", "#CBD5E1", "#94A3B8", "#1A73E8", "#0284C7",
        "#0A8AA8", "#132E23", "#1F4938", "#10B981", "#7E22CE", "#F3E8FF",
        "#2A1815", "#EA580C", "#DC2626", "#F59E0B", "#111827", "#3B0764"
    )

    fun showConfirmation(
        context: Context,
        title: String,
        message: String,
        positiveText: String,
        isDestructive: Boolean = false,
        onConfirm: () -> Unit
    ) {
        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton("Cancel", null)
            .setPositiveButton(positiveText) { _, _ -> onConfirm() }
            .show()
        if (isDestructive) {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                ?.setTextColor(Color.parseColor("#B91C1C"))
        }
    }

    fun showColorPicker(
        context: Context,
        title: String,
        currentHex: String,
        onColorPicked: (String) -> Unit
    ) {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 18), dp(context, 12), dp(context, 18), dp(context, 8))
        }

        val hexInput = EditText(context).apply {
            setText(currentHex.uppercase())
            hint = "#RRGGBB"
            inputType = InputType.TYPE_CLASS_TEXT
            setTextColor(Color.parseColor("#0F172A"))
        }

        val previewDot = View(context).apply {
            background = swatchDrawable(parseHexSafe(currentHex))
        }

        val previewRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(previewDot, LinearLayout.LayoutParams(dp(context, 36), dp(context, 36)).apply {
                marginEnd = dp(context, 12)
            })
            addView(hexInput, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        container.addView(previewRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(context, 14) })

        PRESET_SWATCHES.chunked(6).forEach { rowColors ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            rowColors.forEach { hex ->
                val swatch = View(context).apply {
                    background = swatchDrawable(parseHexSafe(hex))
                    setOnClickListener {
                        hexInput.setText(hex)
                        previewDot.background = swatchDrawable(parseHexSafe(hex))
                    }
                }
                row.addView(swatch, LinearLayout.LayoutParams(0, dp(context, 34), 1f).apply {
                    setMargins(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 4))
                })
            }
            container.addView(row)
        }

        MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setView(container)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Apply") { _, _ ->
                val raw = hexInput.text?.toString()?.trim().orEmpty()
                val normalized = if (raw.startsWith("#")) raw else "#$raw"
                val valid = runCatching { Color.parseColor(normalized) }.isSuccess
                if (valid) {
                    onColorPicked(normalized.uppercase())
                }
            }
            .show()
    }

    fun showRenameDialog(
        context: Context,
        currentName: String,
        isDuplicate: (String) -> Boolean = { false },
        onRenamed: (String) -> Unit
    ) {
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 20), dp(context, 12), dp(context, 20), dp(context, 4))
        }
        val input = EditText(context).apply {
            setText(currentName)
            setSelection(currentName.length)
            hint = "Theme Name"
            setSingleLine(true)
        }
        wrapper.addView(input)

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle("Rename Custom Theme")
            .setView(wrapper)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE)?.setOnClickListener {
                val next = input.text?.toString()?.trim().orEmpty()
                when {
                    next.isEmpty() -> {
                        input.error = "Theme-এর একটি নাম লিখুন"
                    }
                    isDuplicate(next) -> {
                        input.error = "এই নামে একটি Custom Theme আগে থেকেই আছে"
                    }
                    else -> {
                        dialog.dismiss()
                        onRenamed(next)
                    }
                }
            }
        }
        dialog.show()
    }

    fun showFontWeightPicker(
        context: Context,
        title: String,
        current: KeyFontWeightOption,
        onSelected: (KeyFontWeightOption) -> Unit
    ) {
        val options = KeyFontWeightOption.entries.toTypedArray()
        val labels = options.map { it.label }.toTypedArray()
        val checkedIdx = options.indexOf(current).coerceAtLeast(0)
        MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setSingleChoiceItems(labels, checkedIdx) { dialog, which ->
                onSelected(options[which])
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    fun showInfoDialog(context: Context, title: String, body: String) {
        val tv = TextView(context).apply {
            text = body
            setTextColor(Color.parseColor("#0F172A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setLineSpacing(dp(context, 3).toFloat(), 1.1f)
            setPadding(dp(context, 22), dp(context, 12), dp(context, 22), dp(context, 8))
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setView(tv)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun parseHexSafe(hex: String): Int {
        return runCatching { Color.parseColor(hex) }.getOrDefault(Color.DKGRAY)
    }

    private fun swatchDrawable(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = 18f
            setStroke(2, Color.parseColor("#CBD5E1"))
        }
    }

    private fun dp(context: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
