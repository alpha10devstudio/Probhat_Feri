package com.alpha10.probhatferi.ui

import android.content.Context
import android.content.DialogInterface
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.alpha10.probhatferi.R
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.typing.PersonalizedMemoryStore
import com.alpha10.probhatferi.typing.PersonalizedSuggestionRepository
import com.alpha10.probhatferi.typing.PersonalizedWordEntry
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Dialog allowing users to browse, search, edit, delete individual learned words / next-word
 * predictions, or perform a 1-click reset of personalized history.
 */
object PersonalizedWordsDialog {

    private enum class LangFilter(val label: String) {
        ALL("সব"),
        BENGALI("বাংলা"),
        ENGLISH("English")
    }

    fun show(
        context: Context,
        scope: CoroutineScope,
        repository: PersonalizedSuggestionRepository,
        onDataChanged: () -> Unit
    ) {
        var currentFilter = LangFilter.ALL
        var searchQuery = ""

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F4F7FB"))
            setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 8))
        }

        val searchInput = EditText(context).apply {
            hint = context.getString(R.string.personalized_search_hint)
            setSingleLine(true)
            setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.app_text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(context, 10).toFloat()
                setStroke(dp(context, 1), ContextCompat.getColor(context, R.color.app_card_stroke))
            }
        }
        root.addView(
            searchInput,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 10) }
        )

        val filterRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val filterChips = HashMap<LangFilter, TextView>()
        val countView = TextView(context).apply {
            setTextColor(ContextCompat.getColor(context, R.color.app_text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }

        val listScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
        }
        val listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(context, 4), 0, dp(context, 4))
        }
        listScroll.addView(listContainer)

        val emptyView = TextView(context).apply {
            text = context.getString(R.string.personalized_empty)
            setTextColor(ContextCompat.getColor(context, R.color.app_text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            setPadding(dp(context, 14), dp(context, 28), dp(context, 14), dp(context, 28))
            visibility = View.GONE
        }

        fun updateFilterChipStyles() {
            val textPrimary = ContextCompat.getColor(context, R.color.app_text_primary)
            filterChips.forEach { (filter, chip) ->
                val selected = filter == currentFilter
                chip.setBackgroundResource(if (selected) R.drawable.bg_pill_blue else R.drawable.bg_pill_neutral)
                chip.backgroundTintList = if (selected) ContextCompat.getColorStateList(context, R.color.accent_blue) else null
                chip.setTextColor(if (selected) Color.WHITE else textPrimary)
                chip.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
                chip.setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6))
            }
        }

        lateinit var renderList: () -> Unit

        LangFilter.entries.forEach { filter ->
            val chip = TextView(context).apply {
                text = filter.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener {
                    currentFilter = filter
                    updateFilterChipStyles()
                    renderList()
                }
            }
            filterChips[filter] = chip
            filterRow.addView(
                chip,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(context, 6) }
            )
        }
        filterRow.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        filterRow.addView(countView)
        root.addView(
            filterRow,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 8) }
        )

        root.addView(emptyView)
        val maxListHeightPx = (context.resources.displayMetrics.heightPixels * 0.45f).toInt()
            .coerceAtLeast(dp(context, 240))
        root.addView(
            listScroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxListHeightPx)
        )

        renderList = {
            listContainer.removeAllViews()
            val langFilter = when (currentFilter) {
                LangFilter.ALL -> null
                LangFilter.BENGALI -> KeyboardLanguage.BENGALI
                LangFilter.ENGLISH -> KeyboardLanguage.ENGLISH
            }
            val q = searchQuery.trim().lowercase(Locale.getDefault())
            val entries = repository.store.getEntriesSnapshot(langFilter).filter { entry ->
                q.isEmpty() ||
                    entry.word.lowercase(Locale.getDefault()).contains(q) ||
                    entry.nextWords.any { it.word.lowercase(Locale.getDefault()).contains(q) }
            }
            countView.text = "${entries.size}টি"

            if (entries.isEmpty()) {
                emptyView.visibility = View.VISIBLE
                listScroll.visibility = View.GONE
            } else {
                emptyView.visibility = View.GONE
                listScroll.visibility = View.VISIBLE

                val strokeColor = ContextCompat.getColor(context, R.color.app_card_stroke)
                val primaryText = ContextCompat.getColor(context, R.color.app_text_primary)
                val secondaryText = ContextCompat.getColor(context, R.color.app_text_secondary)
                val accentBlue = ContextCompat.getColor(context, R.color.accent_blue)
                val dangerRed = ContextCompat.getColor(context, R.color.danger_text)

                entries.forEach { entry ->
                    val card = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
                        background = GradientDrawable().apply {
                            setColor(Color.WHITE)
                            cornerRadius = dp(context, 12).toFloat()
                            setStroke(dp(context, 1), strokeColor)
                        }
                    }

                    val topRow = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }

                    val titleCol = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                    }
                    titleCol.addView(TextView(context).apply {
                        text = entry.word
                        setTextColor(primaryText)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        setTypeface(null, Typeface.BOLD)
                    })
                    titleCol.addView(TextView(context).apply {
                        val langName = if (entry.language == KeyboardLanguage.BENGALI) "বাংলা" else "EN"
                        text = "$langName · ব্যবহৃত: ${entry.frequency} বার"
                        setTextColor(secondaryText)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    })
                    topRow.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

                    fun actionBtn(label: String, tint: Int, onClick: () -> Unit): TextView {
                        return TextView(context).apply {
                            text = label
                            setTextColor(tint)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                            setTypeface(null, Typeface.BOLD)
                            setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
                            background = GradientDrawable().apply {
                                setColor(Color.parseColor("#F8FAFC"))
                                cornerRadius = dp(context, 8).toFloat()
                                setStroke(dp(context, 1), strokeColor)
                            }
                            setOnClickListener { onClick() }
                        }
                    }

                    val editBtn = actionBtn("Edit", accentBlue) {
                        showEditWordDialog(context, scope, repository, entry) {
                            renderList()
                            onDataChanged()
                        }
                    }
                    val deleteBtn = actionBtn("Delete", dangerRed) {
                        ThemeDialogs.showConfirmation(
                            context = context,
                            title = "শব্দ মুছুন?",
                            message = "\"${entry.word}\" পার্সোনালাইজড তালিকা থেকে মুছে ফেলা হবে?",
                            positiveText = context.getString(R.string.action_delete),
                            isDestructive = true
                        ) {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    repository.deleteWord(entry.language, entry.word)
                                }
                                Toast.makeText(
                                    context,
                                    R.string.msg_personalized_word_deleted,
                                    Toast.LENGTH_SHORT
                                ).show()
                                renderList()
                                onDataChanged()
                            }
                        }
                    }

                    topRow.addView(
                        editBtn,
                        LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = dp(context, 6) }
                    )
                    topRow.addView(deleteBtn)
                    card.addView(topRow)

                    if (entry.nextWords.isNotEmpty()) {
                        val nextScroll = HorizontalScrollView(context).apply {
                            isHorizontalScrollBarEnabled = false
                        }
                        val nextRow = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(0, dp(context, 8), 0, 0)
                        }
                        nextRow.addView(TextView(context).apply {
                            text = "পরের শব্দ: "
                            setTextColor(secondaryText)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                        })
                        entry.nextWords.forEach { nw ->
                            val chip = TextView(context).apply {
                                text = "${nw.word} ✕"
                                setTextColor(accentBlue)
                                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                                setPadding(dp(context, 8), dp(context, 3), dp(context, 8), dp(context, 3))
                                setBackgroundResource(R.drawable.bg_pill_blue)
                                setOnClickListener {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            repository.deleteNextWordLink(
                                                entry.language,
                                                entry.word,
                                                nw.word
                                            )
                                        }
                                        renderList()
                                        onDataChanged()
                                    }
                                }
                            }
                            nextRow.addView(
                                chip,
                                LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT
                                ).apply { marginEnd = dp(context, 5) }
                            )
                        }
                        nextScroll.addView(nextRow)
                        card.addView(nextScroll)
                    }

                    listContainer.addView(
                        card,
                        LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(context, 8) }
                    )
                }
            }
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString().orEmpty()
                renderList()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        updateFilterChipStyles()
        renderList()

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.personalized_dialog_title)
            .setView(root)
            .setNeutralButton(R.string.btn_reset_personalized_words, null)
            .setPositiveButton("Close", null)
            .create()

        dialog.setOnShowListener {
            val resetBtn = dialog.getButton(DialogInterface.BUTTON_NEUTRAL)
            resetBtn?.setTextColor(Color.parseColor("#B91C1C"))
            resetBtn?.setOnClickListener {
                ThemeDialogs.showConfirmation(
                    context = context,
                    title = "১-ক্লিক রিসেট",
                    message = "সব সংরক্ষিত পার্সোনালাইজড শব্দ ও নেক্সট ওয়ার্ড ইতিহাস মুছে ডিফল্ট অবস্থায় ফিরিয়ে নেওয়া হবে?",
                    positiveText = "Reset All",
                    isDestructive = true
                ) {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            repository.resetAll()
                        }
                        Toast.makeText(
                            context,
                            R.string.msg_personalized_reset_done,
                            Toast.LENGTH_SHORT
                        ).show()
                        renderList()
                        onDataChanged()
                    }
                }
            }
        }
        dialog.show()

        scope.launch {
            withContext(Dispatchers.IO) {
                repository.ensureLoaded()
            }
            if (dialog.isShowing) {
                renderList()
            }
        }
    }

    private fun showEditWordDialog(
        context: Context,
        scope: CoroutineScope,
        repository: PersonalizedSuggestionRepository,
        entry: PersonalizedWordEntry,
        onSaved: () -> Unit
    ) {
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 20), dp(context, 12), dp(context, 20), dp(context, 4))
        }

        wrapper.addView(TextView(context).apply {
            text = "মূল শব্দ"
            setTextColor(ContextCompat.getColor(context, R.color.app_text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        })
        val wordInput = EditText(context).apply {
            setText(entry.word)
            setSelection(entry.word.length)
            setSingleLine(true)
        }
        wrapper.addView(
            wordInput,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 12) }
        )

        wrapper.addView(TextView(context).apply {
            text = "নেক্সট ওয়ার্ড সাজেশন (কমা দিয়ে আলাদা করুন)"
            setTextColor(ContextCompat.getColor(context, R.color.app_text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        })
        val nextWordsInput = EditText(context).apply {
            setText(entry.nextWords.joinToString(", ") { it.word })
            hint = "যেমন: আছে, করি"
            setSingleLine(true)
        }
        wrapper.addView(nextWordsInput)

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle("শব্দ সম্পাদনা")
            .setView(wrapper)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton("Save", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE)?.setOnClickListener {
                val nextWord = wordInput.text?.toString()?.trim().orEmpty()
                if (!PersonalizedMemoryStore.isSafeLearnableWord(nextWord, entry.language)) {
                    wordInput.error = if (entry.language == KeyboardLanguage.BENGALI) {
                        "সঠিক বাংলা শব্দ লিখুন (সংখ্যা বা চিহ্ন ছাড়া)"
                    } else {
                        "Valid English word লিখুন (digits বা চিহ্ন ছাড়া)"
                    }
                    return@setOnClickListener
                }

                val parsedNext = nextWordsInput.text?.toString().orEmpty()
                    .split(',', '،')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }

                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        repository.editWord(
                            language = entry.language,
                            oldWord = entry.word,
                            newWord = nextWord,
                            nextWords = parsedNext
                        )
                    }
                    if (ok) {
                        dialog.dismiss()
                        Toast.makeText(
                            context,
                            R.string.msg_personalized_word_updated,
                            Toast.LENGTH_SHORT
                        ).show()
                        onSaved()
                    } else {
                        wordInput.error = "আপডেট করা যায়নি"
                    }
                }
            }
        }
        dialog.show()
    }

    private fun dp(context: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
