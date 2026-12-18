package com.alpha10.probhatferi.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.alpha10.probhatferi.R
import com.alpha10.probhatferi.layout.ProbhatBanglaLayout
import java.util.Locale

/**
 * Full-screen interactive Bengali User Guide & Learning Center for PROBHAT FERI Keyboard.
 * Strictly reflects source-verified behavior and clearly marks unverified/inactive items.
 */
object LearningCenterDialog {

    private enum class GuideCategory(val label: String) {
        ALL("সব দেখুন"),
        BASICS("শুরু ও ভাষা"),
        BANGLA("বাংলা টাইপিং"),
        SMART("ইংরেজি ও স্মার্ট"),
        PANELS("টুলস ও প্যানেল"),
        PHYSICAL("ফিজিক্যাল কিবোর্ড"),
        SETTINGS("থিম ও সেটিংস"),
        UNVERIFIED("UNVERIFIED ও সীমা")
    }

    private enum class GuideStatus(
        val badgeText: String,
        val bgColorHex: String,
        val textColorHex: String
    ) {
        VERIFIED("যাচাইকৃত", "#DCFCE7", "#15803D"),
        DEFAULT_ON("ডিফল্ট: চালু", "#EAF2FE", "#1A73E8"),
        CUSTOMIZABLE("কাস্টমাইজেবল", "#F1F5F9", "#475569"),
        UNVERIFIED("UNVERIFIED / সতর্কতা", "#FEF3C7", "#B45309")
    }

    private data class GuideTopic(
        val id: String,
        val category: GuideCategory,
        val status: GuideStatus,
        val title: String,
        val summary: String,
        val keywords: String,
        val settingPath: String? = null,
        val defaultExpanded: Boolean = false,
        val renderBody: (Context, LinearLayout) -> Unit
    )

    private data class KeyTipMeta(
        val ruleTip: String,
        val unverifiedNote: String? = null
    )

    fun show(context: Context) {
        val dialog = Dialog(context, R.style.Theme_ProbhatFeri)
        dialog.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowCompat.setDecorFitsSystemWindows(this, false)
            } else {
                @Suppress("DEPRECATION")
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            }
        }

        val appBg = ContextCompat.getColor(context, R.color.app_bg)
        val surface = ContextCompat.getColor(context, R.color.app_surface)
        val stroke = ContextCompat.getColor(context, R.color.app_card_stroke)
        val textPrimary = ContextCompat.getColor(context, R.color.app_text_primary)
        val textSecondary = ContextCompat.getColor(context, R.color.app_text_secondary)
        val accentBlue = ContextCompat.getColor(context, R.color.accent_blue)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(appBg)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ViewCompat.setOnApplyWindowInsetsListener(root) { view, windowInsets ->
                val insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
                )
                view.setPadding(insets.left, insets.top, insets.right, insets.bottom)
                WindowInsetsCompat.CONSUMED
            }
        }

        // Top Sticky App Bar
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(surface)
            setPadding(dp(context, 8), dp(context, 10), dp(context, 14), dp(context, 10))
        }

        val btnBack = ImageButton(context).apply {
            setImageResource(R.drawable.ic_back)
            setColorFilter(textPrimary)
            contentDescription = "ফিরে যান"
            val outVal = TypedValue()
            context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outVal, true)
            setBackgroundResource(outVal.resourceId)
            setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8))
            setOnClickListener { dialog.dismiss() }
        }
        topBar.addView(btnBack, LinearLayout.LayoutParams(dp(context, 40), dp(context, 40)))

        val schoolIconWrap = FrameLayout(context).apply {
            setBackgroundResource(R.drawable.bg_tile_soft_blue)
        }
        schoolIconWrap.addView(
            ImageView(context).apply {
                setImageResource(R.drawable.ic_school)
                setColorFilter(accentBlue)
            },
            FrameLayout.LayoutParams(dp(context, 19), dp(context, 19), Gravity.CENTER)
        )
        topBar.addView(
            schoolIconWrap,
            LinearLayout.LayoutParams(dp(context, 36), dp(context, 36)).apply {
                marginStart = dp(context, 4)
                marginEnd = dp(context, 10)
            }
        )

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        titleCol.addView(TextView(context).apply {
            text = "PROBHAT FERI · ব্যবহার নির্দেশিকা"
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            setTypeface(null, Typeface.BOLD)
        })
        titleCol.addView(TextView(context).apply {
            text = "কিবোর্ডের সব নিয়ম, যুক্তাক্ষর, শর্টকাট ও টুলস"
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        })
        topBar.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val topicCountBadge = TextView(context).apply {
            setBackgroundResource(R.drawable.bg_pill_blue)
            setTextColor(accentBlue)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(context, 10), dp(context, 4), dp(context, 10), dp(context, 4))
        }
        topBar.addView(topicCountBadge)
        root.addView(topBar)

        // Header Divider
        root.addView(View(context).apply {
            setBackgroundColor(stroke)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 1)))

        // Search & Filter Controls Container
        val controlsBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(surface)
            setPadding(dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 10))
        }

        val searchRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 10), dp(context, 2), dp(context, 8), dp(context, 2))
            background = GradientDrawable().apply {
                setColor(appBg)
                cornerRadius = dp(context, 12).toFloat()
                setStroke(dp(context, 1), stroke)
            }
        }
        searchRow.addView(
            ImageView(context).apply {
                setImageResource(R.drawable.ic_search)
                setColorFilter(textSecondary)
            },
            LinearLayout.LayoutParams(dp(context, 18), dp(context, 18)).apply {
                marginEnd = dp(context, 8)
            }
        )

        val searchInput = EditText(context).apply {
            hint = "খুঁজুন (যেমন: র‍্য, স্বরবর্ণ, Alt+P, ক্যালকুলেটর, ভয়েস)…"
            background = null
            setSingleLine(true)
            setTextColor(textPrimary)
            setHintTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setPadding(0, dp(context, 8), dp(context, 4), dp(context, 8))
        }
        searchRow.addView(searchInput, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val btnClearSearch = TextView(context).apply {
            text = "✕"
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(context, 8), dp(context, 4), dp(context, 6), dp(context, 4))
            visibility = View.GONE
        }
        searchRow.addView(btnClearSearch)
        controlsBox.addView(searchRow)

        val chipScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val chipRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        chipScroll.addView(chipRow)
        controlsBox.addView(
            chipScroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(context, 10) }
        )

        root.addView(controlsBox)
        root.addView(View(context).apply {
            setBackgroundColor(stroke)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 1)))

        // Main Scrollable Guide Content
        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
        }
        val contentCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 22))
        }
        scroll.addView(contentCol)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val topics = buildGuideTopics()
        var activeCategory = GuideCategory.ALL
        var searchQuery = ""
        val expandedState = HashMap<String, Boolean>().apply {
            topics.forEach { put(it.id, it.defaultExpanded) }
        }

        val categoryViews = HashMap<GuideCategory, TextView>()

        fun updateCategoryChipStyles() {
            categoryViews.forEach { (cat, tv) ->
                val selected = cat == activeCategory
                tv.setBackgroundResource(if (selected) R.drawable.bg_pill_blue else R.drawable.bg_pill_neutral)
                tv.backgroundTintList = if (selected) ContextCompat.getColorStateList(context, R.color.accent_blue) else null
                tv.setTextColor(if (selected) Color.WHITE else textPrimary)
                tv.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
                tv.setPadding(dp(context, 13), dp(context, 7), dp(context, 13), dp(context, 7))
            }
        }

        lateinit var renderContent: () -> Unit

        GuideCategory.entries.forEach { category ->
            val chip = TextView(context).apply {
                text = category.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener {
                    activeCategory = category
                    updateCategoryChipStyles()
                    scroll.scrollTo(0, 0)
                    renderContent()
                }
            }
            categoryViews[category] = chip
            chipRow.addView(
                chip,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(context, 7) }
            )
        }
        updateCategoryChipStyles()

        var lastFilterSignature = ""

        renderContent = {
            contentCol.removeAllViews()
            val q = searchQuery.trim().lowercase(Locale.ROOT)
            val filterSignature = "${activeCategory.name}::$q"
            val filterChanged = filterSignature != lastFilterSignature
            lastFilterSignature = filterSignature

            val filtered = topics.filter { topic ->
                val catOk = activeCategory == GuideCategory.ALL || topic.category == activeCategory
                val searchOk = q.isEmpty() ||
                    topic.title.lowercase(Locale.ROOT).contains(q) ||
                    topic.summary.lowercase(Locale.ROOT).contains(q) ||
                    topic.keywords.lowercase(Locale.ROOT).contains(q) ||
                    (topic.settingPath?.lowercase(Locale.ROOT)?.contains(q) == true)
                catOk && searchOk
            }

            if (filterChanged && (q.isNotEmpty() || activeCategory != GuideCategory.ALL)) {
                filtered.forEach { expandedState[it.id] = true }
            }

            topicCountBadge.text = "${toBanglaDigits(filtered.size)}টি বিষয়"

            // Action & Quick Summary row
            val actionBar = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val filterHintTv = TextView(context).apply {
                text = if (q.isNotEmpty()) {
                    "“$searchQuery” এর জন্য ${toBanglaDigits(filtered.size)}টি ফলাফল"
                } else {
                    "কার্ডে ট্যাপ করে বিস্তারিত খুলুন বা বন্ধ করুন"
                }
                setTextColor(textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            }
            actionBar.addView(filterHintTv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            if (filtered.isNotEmpty()) {
                val allExpanded = filtered.all { expandedState[it.id] == true }
                val toggleAllTv = TextView(context).apply {
                    text = if (allExpanded) "সব গুটিয়ে রাখুন" else "সব একসাথে খুলুন"
                    setTextColor(accentBlue)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    setTypeface(null, Typeface.BOLD)
                    setPadding(dp(context, 8), dp(context, 4), dp(context, 4), dp(context, 4))
                    setOnClickListener {
                        val target = !allExpanded
                        filtered.forEach { expandedState[it.id] = target }
                        renderContent()
                    }
                }
                actionBar.addView(toggleAllTv)
            }
            contentCol.addView(
                actionBar,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(context, 10) }
            )

            // Featured Quick Cheat Sheet at top of ALL view when not searching
            if (activeCategory == GuideCategory.ALL && q.isEmpty()) {
                contentCol.addView(buildQuickCheatSheetCard(context))
            }

            if (filtered.isEmpty()) {
                contentCol.addView(buildEmptySearchCard(context) {
                    searchInput.setText("")
                    activeCategory = GuideCategory.ALL
                    updateCategoryChipStyles()
                    renderContent()
                })
            } else {
                filtered.forEach { topic ->
                    val isExpanded = expandedState[topic.id] == true
                    contentCol.addView(
                        buildTopicCard(
                            context = context,
                            topic = topic,
                            isExpanded = isExpanded,
                            onToggle = {
                                expandedState[topic.id] = !(expandedState[topic.id] == true)
                            }
                        )
                    )
                }
            }

            // Footer Back Button
            val btnDone = TextView(context).apply {
                text = "বুঝেছি — হোমে ফিরে যান"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12))
                background = GradientDrawable().apply {
                    setColor(accentBlue)
                    cornerRadius = dp(context, 12).toFloat()
                }
                setOnClickListener { dialog.dismiss() }
            }
            contentCol.addView(
                btnDone,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(context, 8) }
            )
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                searchQuery = s?.toString().orEmpty()
                btnClearSearch.visibility = if (searchQuery.isEmpty()) View.GONE else View.VISIBLE
                renderContent()
            }
        })
        btnClearSearch.setOnClickListener {
            searchInput.setText("")
        }

        renderContent()
        dialog.setContentView(root)
        dialog.show()
    }

    // ==================== TOPIC DEFINITIONS ====================

    private fun buildGuideTopics(): List<GuideTopic> = listOf(
        GuideTopic(
            id = "setup",
            category = GuideCategory.BASICS,
            status = GuideStatus.VERIFIED,
            title = "১. দ্রুত শুরু ও সেটআপ (Getting Started)",
            summary = "Android-এ PROBHAT FERI সক্রিয় করা, ডিফল্ট কিবোর্ড নির্বাচন এবং লাইভ টেস্ট বক্স।",
            keywords = "setup enable default keyboard settings test home সক্রিয় চালু সেটআপ পরীক্ষা",
            settingPath = "Home → Keyboard Settings / Select Keyboard",
            defaultExpanded = true
        ) { ctx, box ->
            addParagraph(ctx, box, "PROBHAT FERI ব্যবহার করতে নিচের ৩টি সহজ ধাপ অনুসরণ করুন:")
            addStepList(
                ctx,
                box,
                listOf(
                    "Home পেজের 'Keyboard Settings' বাটনে ট্যাপ করুন এবং Android-এর On-Screen Keyboard তালিকা থেকে PROBHAT FERI চালু (Enable) করুন।",
                    "অ্যাপে ফিরে এসে 'Select Keyboard' বাটনে ট্যাপ করে বর্তমান ডিফল্ট কিবোর্ড হিসেবে PROBHAT FERI বেছে নিন।",
                    "Home পেজের 'বাংলা লিখে পরীক্ষা করুন…' বক্স অথবা Quick Actions → Test Keyboard চাপুন এবং টাইপ করে যাচাই করুন।"
                )
            )
            addInfoCallout(
                ctx,
                box,
                "Password, Email এবং Web URL (লিঙ্ক) লেখার ঘরে নিরাপত্তা ও সুবিধার জন্য কিবোর্ড স্বয়ংক্রিয়ভাবে English লেআউটে চলে যায়।"
            )
        },

        GuideTopic(
            id = "anatomy_lang",
            category = GuideCategory.BASICS,
            status = GuideStatus.DEFAULT_ON,
            title = "২. কিবোর্ডের অংশ, টুলবার ও ভাষা পরিবর্তন",
            summary = "Context Row, ৭টি টুলবার আইকন, বটম রো এবং বাংলা ↔ English দ্রুত পরিবর্তনের উপায়।",
            keywords = "toolbar context row globe language switch space swipe 🌐 ✎ বাংলা ইংরেজি পরিবর্তন ভাষা",
            settingPath = "Typing → Language & Layout / Space Swipe Language Switch",
            defaultExpanded = false
        ) { ctx, box ->
            addParagraph(ctx, box, "কিবোর্ডের ওপর থেকে নিচ পর্যন্ত ৩টি প্রধান অংশ রয়েছে:")
            addAnatomyDiagram(ctx, box)
            addBulletList(
                ctx,
                box,
                listOf(
                    "সাজেশন ও কনটেক্সট সারি (Context Row): টাইপ করার সময় ৩টি শব্দ সাজেশন দেখায়; ক্যালকুলেটর বা ভয়েস চালু থাকলে এখানে উত্তর/ওয়েভফর্ম দেখা যায়। ডান প্রান্তের পেন্সিল (✎) আইকন থেকে Editing Tools খোলে।",
                    "টুলবার (৭টি বাটন): Settings (⚙), Theme দিন/রাত টগল (☀/🌙), Emoji (☺), Voice (🎤), Number ও Calculator (১২৩/123), Clipboard (📋), এবং মূল কিবোর্ডে ফেরা (⌨)।",
                    "ভাষা পরিবর্তনের ২ উপায়: স্পেসবারে বামে/ডানে সোয়াইপ করুন অথবা বটম রো-এর গ্লোব (🌐) কী ট্যাপ করুন।",
                    "ভাষা ক্রম ও ডিফল্ট: Typing → Language & Layout থেকে Default Language (বাংলা/English), Available Language Order (বাংলা → English বা বিপরীত) এবং Show Language Key নিয়ন্ত্রণ করা যায়।"
                )
            )
        },

        GuideTopic(
            id = "bangla_keymap",
            category = GuideCategory.BANGLA,
            status = GuideStatus.VERIFIED,
            title = "৩. বাংলা কী-ম্যাপ, Shift ও Direct Long Press",
            summary = "প্রতিটি অক্ষরের অবস্থান, নাম্বার রো-তে বাংলা↔ইংরেজি সংখ্যা এবং Key ID সহায়তা।",
            keywords = "keymap layout bangla qwerty long press shift number row ১ ২ ৩ q w e a s d f g কী ম্যাপ অক্ষর সংখ্যা",
            settingPath = "Typing → Direct Shift Long Press / Show Key IDs / Show Number Row",
            defaultExpanded = true
        ) { ctx, box ->
            addParagraph(
                ctx,
                box,
                "যেকোনো কী ট্যাপ করলে মূল অক্ষর (বড় লেখা) বসে। Shift চাপলে অথবা কী দীর্ঘক্ষণ চেপে রাখলে (Direct Shift Long Press চালু থাকলে, ডিফল্ট ০.৩৮ সেকেন্ড) ওপরের ছোট Shift অক্ষরটি সরাসরি বসে।"
            )
            addInteractiveBanglaKeyGrid(ctx, box)
            addSpacer(ctx, box, 8)
            addBulletList(
                ctx,
                box,
                listOf(
                    "সংখ্যার Hold-to-Switch: নাম্বার রো-তে বাংলা মোডে ১–০ দীর্ঘক্ষণ ধরে রাখলে 1–0 এবং ইংরেজি মোডে (Shift ছাড়া) 1–0 ধরে রাখলে ১–০ সরাসরি বসে।",
                    "ইংরেজি Shift + সংখ্যা: ইংরেজি মোডে Shift চাপলে নাম্বার রো-তে ! @ # $ % ^ & * ( ) পাওয়া যায়।",
                    "নতুনদের টিপস (Key ID): Typing → Show Key IDs চালু করলে প্রতিটি বাংলা কী-এর নিচে ইংরেজি অক্ষর (q, w, e…) লেখা থাকবে।"
                )
            )
        },

        GuideTopic(
            id = "bangla_vowels",
            category = GuideCategory.BANGLA,
            status = GuideStatus.VERIFIED,
            title = "৪. বাংলা স্বরবর্ণ (অ–ঔ) ও প্রি-কার লেখার নিয়ম",
            summary = "হসন্ত/লিংক কী (্) দিয়ে আ–ঔ তৈরি এবং ি, ে, ৈ আগে লিখলে স্বয়ংক্রিয়ভাবে সামনে বসার নিয়ম।",
            keywords = "vowel swaraborno অ আ ই ঈ উ ঊ ঋ এ ঐ ও ঔ কার প্রি-কার pre-kar ্ ি ে ৈ কি ক্ষি কিও স্বরবর্ণ",
            defaultExpanded = true
        ) { ctx, box ->
            addParagraph(
                ctx,
                box,
                "প্রভাতফেরী কিবোর্ডে '্' (G কী) হলো লিংক কী (Link Key)। '্' চেপে তারপর যেকোনো কার (া, ি, ী...) চাপলে সেটি পূর্ণ স্বরবর্ণ হয়ে যায়:"
            )
            addBanglaVowelTable(ctx, box)
            addSpacer(ctx, box, 8)
            addSubTitle(ctx, box, "যৌগিক কার ও শব্দের মাঝে স্বরবর্ণ:")
            addKeycapFormulaRow(ctx, box, listOf("ে", "া"), "ো", "এ-কার + আ-কার = ও-কার")
            addKeycapFormulaRow(ctx, box, listOf("ে", "ৗ"), "ৌ", "এ-কার + ঔ-কার চিহ্ন = ঔ-কার")
            addKeycapFormulaRow(ctx, box, listOf("ক", "ি", "্", "ো"), "কিও", "কার-যুক্ত বর্ণের পর '্ + কার' দিয়ে স্বরবর্ণ")
            addSpacer(ctx, box, 6)
            addSubTitle(ctx, box, "প্রি-কার (ি, ে, ৈ) আগে লেখার স্মার্ট নিয়ম:")
            addParagraph(
                ctx,
                box,
                "বাংলায় আপনি ি, ে অথবা ৈ আগে টাইপ করে তারপর ব্যঞ্জন বা পুরো যুক্তাক্ষর লিখলে কারটি স্বয়ংক্রিয়ভাবে সামনে চলে আসে:"
            )
            addKeycapFormulaRow(ctx, box, listOf("ি", "ক"), "কি", "আগে ি (D), পরে ক (J)")
            addKeycapFormulaRow(ctx, box, listOf("ি", "ক", "্", "ষ"), "ক্ষি", "পুরো যুক্তাক্ষরের সামনে স্বয়ংক্রিয় পুনর্বিন্যাস")
        },

        GuideTopic(
            id = "bangla_conjuncts",
            category = GuideCategory.BANGLA,
            status = GuideStatus.VERIFIED,
            title = "৫. যুক্তবর্ণ, র‍্য বনাম র্য এবং স্মার্ট ব্যাকস্পেস",
            summary = "কীভাবে র‍্যাব/র‍্যাম (র‍্য), সূর্য/মর্যাদা (র্য), ক্ষ/জ্ঞ লিখবেন এবং এক চাপে যুক্তাক্ষর মুছবেন।",
            keywords = "conjunct juktoborno র‍্য র্য রেফ রযফলা যফলা ক্ষ জ্ঞ র ্ backspace ব্যাকস্পেস যুক্তবর্ণ",
            defaultExpanded = true
        ) { ctx, box ->
            addSubTitle(ctx, box, "১) সাধারণ যুক্তাক্ষর ও য-ফলা:")
            addKeycapFormulaRow(ctx, box, listOf("ক", "্", "ষ"), "ক্ষ", "ক (J) + ্ (G) + ষ (Shift+N)")
            addKeycapFormulaRow(ctx, box, listOf("জ", "্", "ঞ"), "জ্ঞ", "জ (U) + ্ (G) + ঞ (Shift+I)")
            addKeycapFormulaRow(ctx, box, listOf("ক", "্", "য"), "ক্য", "যেকোনো ব্যঞ্জন + ্ (G) + য (W)")

            addSpacer(ctx, box, 6)
            addSubTitle(ctx, box, "২) সবচেয়ে গুরুত্বপূর্ণ: র‍্য (র-য ফলা) বনাম র্য (রেফ):")
            addRuleComparisonGrid(
                ctx,
                box,
                leftTitle = "র‍্য (র-য ফলা) — র‍্যাব, র‍্যাংক",
                leftRule = "র (V) + ্ (G) + ্ (G)",
                leftDesc = "'র'-এর পর পরপর দুবার হসন্ত (্) চাপলে সাথে সাথে র‍্য (র + ZWJ + ্ + য) তৈরি হয়।",
                rightTitle = "র্য (রেফ) — সূর্য, মর্যাদা",
                rightRule = "র (V) + ্ (G) + য (W)",
                rightDesc = "'র'-এর পর একবার হসন্ত (্) এবং তারপর 'য' চাপলে রেফ-যুক্ত বর্ণ তৈরি হয়।"
            )
            addSpacer(ctx, box, 4)
            addKeycapFormulaRow(ctx, box, listOf("ি", "র", "্", "্"), "র‍্যি", "প্রি-কার দিয়ে র‍্য লেখার নিয়ম")

            addSpacer(ctx, box, 6)
            addSubTitle(ctx, box, "৩) বাংলা স্মার্ট ব্যাকস্পেস (Smart Backspace):")
            addBulletList(
                ctx,
                box,
                listOf(
                    "যুক্তবর্ণ মোছা: 'ক্র' থাকলে একবার Backspace চাপলে পুরো '্ + র' একসাথে মুছে শুধু 'ক' থাকে।",
                    "'র‍্য' মোছা: 'র‍্য' থাকলে একবার Backspace চাপলে ZWJ + ্ + য একসাথে মুছে শুধু 'র' থাকে—কোনো অদৃশ্য ফাঁকা চিহ্ন (ZWJ) থেকে যায় না।"
                )
            )
        },

        GuideTopic(
            id = "english_tools",
            category = GuideCategory.SMART,
            status = GuideStatus.DEFAULT_ON,
            title = "৬. ইংরেজি টাইপিং, Caps Lock ও সিলেকশন কেস পরিবর্তন",
            summary = "Auto Shift Reset, Shift হোল্ডে Caps Lock এবং সিলেক্ট করা শব্দের UPPER/lower/Title কেস।",
            keywords = "english shift caps lock auto reset selection case uppercase lowercase title ইংলিশ কেস সিলেকশন",
            settingPath = "Typing → Auto Shift Reset / Caps Lock / English Selection Case Conversion"
        ) { ctx, box ->
            addBulletList(
                ctx,
                box,
                listOf(
                    "Auto Shift Reset (ডিফল্ট চালু): বড় হাতের একটি অক্ষর লিখলেই Shift স্বয়ংক্রিয়ভাবে ছোট হাতের মোডে ফিরে আসে।",
                    "Caps Lock Support (ডিফল্ট চালু): Shift কী ধরে রাখলে অথবা Shift চালু অবস্থায় পুনরায় ট্যাপ করলে Caps Lock (সব বড় হাতের) সক্রিয় হয়। আরেকবার Shift ট্যাপ করলে বন্ধ হয়।",
                    "Selection Case Conversion (ডিফল্ট চালু): যেকোনো ইংরেজি শব্দ বা বাক্য সিলেক্ট করে কিবোর্ডের Shift কী ট্যাপ করলে সেটি পর্যায়ক্রমে UPPERCASE → lowercase → Title Case-এ রূপান্তরিত হয়।"
                )
            )
        },

        GuideTopic(
            id = "smart_typing",
            category = GuideCategory.SMART,
            status = GuideStatus.DEFAULT_ON,
            title = "৭. স্মার্ট স্পেস, বিরামচিহ্ন, কোড-মোড ও স্মার্ট এন্টার",
            summary = "বিরামচিহ্নে অটো-স্পেস ও কখন স্পেস আটকায়, কোড এডিটর সাপোর্ট ও কনটেক্সট-ভিত্তিক এন্টার কী।",
            keywords = "smart space punctuation clear enter search send go done next code comment domain url অটো স্পেস বিরামচিহ্ন কোড এন্টার",
            settingPath = "Typing → Smart Punctuation / Smart Space / Smart Space Clear / Smart Enter Behavior",
            defaultExpanded = false
        ) { ctx, box ->
            addBulletList(
                ctx,
                box,
                listOf(
                    "Smart Punctuation (ডিফল্ট চালু): । ॥ . , ? ! ; : … চাপলে একই লাইনের আগের বাড়তি স্পেস সরিয়ে চিহ্নটি শব্দের ঠিক গায়ে বসে (নতুন লাইনের শুরুতে নয়)।",
                    "Smart Space (ডিফল্ট চালু): বিরামচিহ্নের পর পরবর্তী শব্দের প্রথম অক্ষর টাইপ করার সাথে সাথেই মাঝে স্বয়ংক্রিয়ভাবে একটি স্পেস যুক্ত হয়।",
                    "Smart Space Clear (ডিফল্ট চালু): একই লাইনে শব্দের মাঝে ভুল করে একাধিক স্পেস চাপলে কেবল একটি স্পেস রেখে বাকিগুলো সরায়—তবে লাইনের শুরুর ইন্ডেন্টেশন ও Tab অক্ষত রাখে।"
                )
            )
            addSpacer(ctx, box, 6)
            addRuleComparisonGrid(
                ctx,
                box,
                leftTitle = "যেখানে Smart Space স্বয়ংক্রিয় স্পেস দেয়",
                leftRule = "বাক্য ও বাংলা টাইটেল",
                leftDesc = "• সাধারণ বাক্য (হলো। পরের বাক্য)\n• বাংলা পদবি/উপাধি: ড., ডা., মো., প্রফ., মি., মিসেস., বি.এ. ইত্যাদি।",
                rightTitle = "যেখানে স্বয়ংক্রিয় স্পেস বন্ধ থাকে",
                rightRule = "টেকনিক্যাল, নম্বর ও সংক্ষিপ্ত রূপ",
                rightDesc = "• ওয়েব/ফাইল: google.com, app.apk\n• সংখ্যা/সময়: 3.14, v1.2, 10:30, 1,000\n• URL/পাথ: https://, C:\\\n• বাংলা আদ্যক্ষর: এ.বি.সি.\n• কোড এডিটর: Acode, Termux, QuickEdit, Spck, Squircle CE (তবে // বা # কমেন্টে চালু থাকে!)"
            )
            addSpacer(ctx, box, 6)
            addInfoCallout(
                ctx,
                box,
                "স্মার্ট শেখা ও সংশোধন: অটো-ইনসার্ট হওয়া কোনো স্পেস আপনি এক সেশনে পরপর ২ বার Backspace দিয়ে মুছে দিলে কিবোর্ড সে প্যাটার্নটি মনে রেখে আর অটো-স্পেস দেবে না।"
            )
            addSpacer(ctx, box, 8)
            addSubTitle(ctx, box, "Smart Enter Behavior (ডিফল্ট চালু):")
            addParagraph(
                ctx,
                box,
                "অ্যাপের ইনপুট ফিল্ড বুঝে এন্টার বাটনের আইকন ও কাজ স্বয়ংক্রিয়ভাবে বদলে যায়: Search (খোঁজা), Go (যাওয়া), Send (পাঠানো), Done (সম্পন্ন), Next/Previous (পরের/আগের ঘর), Custom Complete অথবা সাধারণ New Line। পাসওয়ার্ড বা মাল্টিলাইন টেক্সটে কখনোই অনুমান করে সাবমিট করে না।"
            )
            addSmartEnterBadgeRow(ctx, box)
        },

        GuideTopic(
            id = "suggestions_autocorrect",
            category = GuideCategory.SMART,
            status = GuideStatus.DEFAULT_ON,
            title = "৮. ওয়ার্ড সাজেশন, অটো-কারেক্ট ও পার্সোনালাইজড শব্দ",
            summary = "অফলাইন ডিকশনারি, নেক্সট ওয়ার্ড অনুমান, Backspace দিয়ে অটো-কারেক্ট Undo এবং প্রাইভেসি সুরক্ষা।",
            keywords = "suggestion autocorrect personalized next word undo backspace dictionary অটো কারেক্ট সাজেশন বানান শব্দ",
            settingPath = "Typing → ওয়ার্ড সাজেশন ও অটো-কারেক্ট → সংরক্ষিত শব্দ দেখুন ও সম্পাদনা করুন"
        ) { ctx, box ->
            addBulletList(
                ctx,
                box,
                listOf(
                    "অফলাইন Sharded ডিকশনারি: বাংলা ও ইংরেজি দুটো ভাষাতেই দ্রুত সাজেশন ও পরের শব্দের (Next Word) পূর্বাভাস দেখায়।",
                    "অটো-কারেক্ট ও সহজ Undo (ডিফল্ট চালু): ভুল বানান লিখে স্পেস বা বিরামচিহ্ন দিলে সঠিক শব্দে বদলে যায় (শর্ট ALL-CAPS যেমন API, HTML বা ইমেইল/URL বদলায় না)। ভুলক্রমে বদলে গেলে সাথে সাথেই Backspace চাপলে আপনার আসল লেখা ফিরে আসে!",
                    "পার্সোনালাইজড সাজেশন (ডিফল্ট চালু): আপনার বেশি ব্যবহৃত শব্দ ও শব্দের ধারা অফলাইনে ডিভাইসেই মনে রাখে।",
                    "শব্দ সম্পাদনা ও রিসেট: Typing → সংরক্ষিত শব্দ দেখুন ও সম্পাদনা করুন থেকে সংরক্ষিত শব্দ খোঁজা, এডিট, মুছে ফেলা বা ১-ক্লিক রিসেট করা যায়।"
                )
            )
            addInfoCallout(
                ctx,
                box,
                "প্রাইভেসি সুরক্ষা: পাসওয়ার্ড, PIN, OTP, কার্ড নম্বর, ইমেইল/URL অথবা প্রাইভেট ফিল্ডের কোনো শব্দ কখনোই পার্সোনালাইজড ইতিহাসে সংরক্ষিত হয় না।"
            )
        },

        GuideTopic(
            id = "editing_tools",
            category = GuideCategory.PANELS,
            status = GuideStatus.VERIFIED,
            title = "৯. এডিটিং প্যানেল (Editing Tools · ✎)",
            summary = "কার্সর ডানে-বামে-উপরে-নিচে নেওয়া, টেক্সট সিলেক্ট, Cut/Copy/Paste ও Undo/Redo।",
            keywords = "edit editing cursor select all cut copy paste undo redo home end arrow কার্সর সিলেক্ট এডিট",
            settingPath = "Context Row-এর ডান প্রান্তের পেন্সিল (✎) আইকন"
        ) { ctx, box ->
            addParagraph(
                ctx,
                box,
                "মূল টুলবারে নয়—কিবোর্ডের একদম ওপরের সাজেশন সারির ডান কোণে থাকা ✎ (Edit) আইকনে ট্যাপ করলে এডিটিং প্যানেল খুলে যায়।"
            )
            addBulletList(
                ctx,
                box,
                listOf(
                    "Select (সিলেক্ট টগল): একবার চাপলে সিলেকশন মোড চালু হয়; এরপর তীর (← ↑ ↓ →) কী চাপলে অক্ষর/লাইন হাইলাইট হতে থাকে।",
                    "Select All / Cut / Copy / Paste: সব লেখা এক ক্লিকে সিলেক্ট, কাট, কপি এবং পেস্ট (ক্লিপবোর্ড হিস্ট্রি ফলব্যাকসহ)।",
                    "Undo / Redo ও Line Start / End: লেখা ভুল হলে Undo/Redo এবং লাইনের শুরু বা শেষে ঝটপট যাওয়া।",
                    "গ্রাফিম-নিরাপদ Arrow কী: তীর কী দীর্ঘক্ষণ ধরে রাখলে কার্সর ক্রমাগত চলতে থাকে এবং বাংলা যুক্তবর্ণ ভেঙে যায় না।"
                )
            )
        },

        GuideTopic(
            id = "number_calculator",
            category = GuideCategory.PANELS,
            status = GuideStatus.VERIFIED,
            title = "১০. নাম্বার প্যাড ও স্মার্ট ক্যালকুলেটর (১২৩ / 123)",
            summary = "বাংলা ও ইংরেজি সংখ্যা প্যাড, লাইভ হিসাব সমাধান, % নিয়ম এবং সরাসরি উত্তর বসানো।",
            keywords = "number pad smart calculator math percent bangla digit ০ ১ ২ + - × ÷ = ✓ ক্যালকুলেটর অঙ্ক হিসাব",
            settingPath = "টুলবার → ১২৩ / 123 আইকন"
        ) { ctx, box ->
            addBulletList(
                ctx,
                box,
                listOf(
                    "৫-সারির কীপ্যাড: ওপরের সারিতে { } [ ] ( ) এবং নিচে সংখ্যা (০–৯ / 0–9), +, −, ×, ÷, %, =, ., ⌫, ↵ রয়েছে।",
                    "স্বতন্ত্র ভাষা বাটন (🌐): ক্যালকুলেটর প্যানেলের 🌐 কী শুধু নাম্বার প্যাডের অঙ্কগুলো (০–৯ ↔ 0–9) ও ফলাফলের ভাষা বদলায়—মূল কিবোর্ডের ভাষা অপরিবর্তিত থাকে।",
                    "রিয়েল-টাইম হিসাব: কার্সরের আগে কোনো গাণিতিক রাশি লিখলেই (যেমন ২০০×১০%+৫০ বা 2(3+4)) Context Row-তে সাথে সাথে উত্তর দেখা যায়। সাধারণ ফোন নম্বর বা OTP-তে এটি দেখাবে না।",
                    "শতাংশ (%) নিয়ম ও উত্তর বসানো: এখানে x% মানে x ÷ ১০০ (যেমন ৫০% = ০.৫, ২০০ × ১০% = ২০)। উত্তর সরাসরি বসাতে Context Row-তে '=' হাইলাইটের পাশে ✓ (Insert) চাপুন—পুরো হিসাবটির বদলে সরাসরি ফলাফল বসে যাবে!"
                )
            )
            addKeycapFormulaRow(ctx, box, listOf("২", "০", "০", "×", "১", "০", "%"), "= ২০", "বাংলা বা ইংরেজি দুই অঙ্কেই হিসাব হয়")
        },

        GuideTopic(
            id = "symbols_emoji",
            category = GuideCategory.PANELS,
            status = GuideStatus.VERIFIED,
            title = "১১. সিম্বল, ডেভেলপার কম্বো, ব্র্যাকেট পেয়ারিং ও ইমোজি",
            summary = "১১টি সিম্বল ক্যাটাগরি, সোয়াইপ নেভিগেশন, প্রোগ্রামিং কম্বো, অটো-ব্র্যাকেট ও ইমোজি স্কিন-টোন।",
            keywords = "symbol emoji pairing bracket developer combo == => // {} [] () skin tone সিম্বল ইমোজি ব্র্যাকেট",
            settingPath = "More → Symbols, Emoji & Pairing / Typing → Developer Combo Popups"
        ) { ctx, box ->
            addSubTitle(ctx, box, "সিম্বল প্যানেল (?১২৩):")
            addBulletList(
                ctx,
                box,
                listOf(
                    "১১টি ক্যাটাগরি: Recent, General (ডান প্রান্তের বাটনে Keypad/All বদলানো যায়), Bangla (। ॥ ঽ ৺…), Writing, Math, Greek, Arrows, Currency, Superscript & Subscript, Shapes এবং Technical।",
                    "সোয়াইপ করে পরিবর্তন: প্যানেলের যেকোনো জায়গায় বামে/ডানে সোয়াইপ করেই এক ক্যাটাগরি থেকে অন্যটিতে যাওয়া যায়।",
                    "Developer Combo Popups (ডিফল্ট চালু): General Keypad-এ কী দীর্ঘক্ষণ ধরলে প্রোগ্রামিং কম্বো (যেমন ==, ===, =>, !=, //, /*, ->, ||, \${}) পাওয়া যায়।",
                    "Bracket Pairing (ডিফল্ট: Long Press Only): (), [], {}, \"\", '', `` জোড়া আকারে বসে ও কার্সর মাঝখানে থাকে। More → Symbols-এ Off, Long Press Only বা Auto Pair বেছে নিতে পারেন, সাথে আছে Type-over ও Backspace Empty Pair Delete।"
                )
            )
            addSpacer(ctx, box, 6)
            addSubTitle(ctx, box, "ইমোজি প্যানেল (☺):")
            addBulletList(
                ctx,
                box,
                listOf(
                    "১০টি ক্যাটাগরি (Recent, Smileys, People, Animals, Food, Travel, Activities, Objects, Symbols, Flags) এবং বাম/ডানে সোয়াইপে ক্যাটাগরি পরিবর্তন।",
                    "স্কিন-টোন ও ভ্যারিয়েন্ট: যে ইমোজির নিচে ডান কোণে ছোট বিন্দু (dot) আছে, সেটি দীর্ঘক্ষণ ধরে রাখলে ভ্যারিয়েন্ট পপআপ খোলে এবং আপনার পছন্দের স্কিন-টোন মনে রাখে।"
                )
            )
        },

        GuideTopic(
            id = "clipboard_voice_vol",
            category = GuideCategory.PANELS,
            status = GuideStatus.DEFAULT_ON,
            title = "১২. ক্লিপবোর্ড, ভয়েস টাইপিং ও ভলিউম কার্সর",
            summary = "ক্লিপবোর্ড Pin ও Auto Clear, একটানা ভয়েস টাইপিং এবং ফোনের ভলিউম বাটনে কার্সর নিয়ন্ত্রণ।",
            keywords = "clipboard pin recent auto clear password sensitive voice mic continuous retry waveform volume cursor ক্লিপবোর্ড ভয়েস ভলিউম",
            settingPath = "More → Clipboard / Typing → Voice Typing / Volume Button Cursor Control"
        ) { ctx, box ->
            addSubTitle(ctx, box, "ক্লিপবোর্ড (📋):")
            addBulletList(
                ctx,
                box,
                listOf(
                    "Recent ও Pinned ট্যাব: যেকোনো কার্ডে ট্যাপ করলে সরাসরি পেস্ট হয়। দরকারি লেখা 📌 (Pin) করে রাখলে সেটি Auto Clear বা Clear Recent-এও মুছে না।",
                    "নিরাপত্তা ও সময়সীমা: সিস্টেমের Sensitive/পাসওয়ার্ড কপি স্বয়ংক্রিয়ভাবে সংরক্ষণ হয় না এবং পাসওয়ার্ড ঘরে ক্লিপবোর্ড লুকানো থাকে (চাইলে More → পাসওয়ার্ড ঘরে ক্লিপবোর্ড থেকে চালু করা যায়)। History Limit (৫–৫০) ও Auto Clear (Never, 1h [ডিফল্ট], 3h, 12h, 24h, 7d) সেট করা যায়।"
                )
            )
            addSpacer(ctx, box, 6)
            addSubTitle(ctx, box, "ভয়েস টাইপিং (🎤) ও ভলিউম কার্সর:")
            addBulletList(
                ctx,
                box,
                listOf(
                    "Continuous Listening: Mic চাপলে লাইভ ওয়েভফর্মসহ কথা শোনা শুরু হয় এবং আপনি থামানো বা অন্য কী/টুল না চাপা পর্যন্ত চলতে থাকে। বিরতি বা নীরবতায় Auto-Retry (ডিফল্ট ১.০ সেকেন্ড) করে।",
                    "ভাষা ও লোকাল: Typing → Voice Typing থেকে Follow Keyboard / বাংলা (bn-BD, bn-IN) / English (en-US, en-GB, en-IN) ও Partial Results নিয়ন্ত্রণ করা যায়।",
                    "ভলিউম বাটন কার্সর (ডিফল্ট চালু): কিবোর্ড চালু থাকা অবস্থায় ফোনের Volume Up চাপলে কার্সর ১ অক্ষর ডানে এবং Volume Down চাপলে ১ অক্ষর বামে সরে যায়।"
                )
            )
        },

        GuideTopic(
            id = "physical_kb",
            category = GuideCategory.PHYSICAL,
            status = GuideStatus.CUSTOMIZABLE,
            title = "১৩. ফিজিক্যাল / এক্সটার্নাল কিবোর্ড (USB OTG ও Bluetooth)",
            summary = "Alt + P দিয়ে বাংলা↔English বদল, কাস্টম শর্টকাট রেকর্ড এবং হার্ডওয়্যার কী ম্যাপিং।",
            keywords = "physical external hardware bluetooth usb otg alt+p ctrl+alt+p custom shortcut হার্ডওয়্যার ফিজিক্যাল ব্লুটুথ শর্টকাট",
            settingPath = "Typing → Physical Keyboard Shortcut"
        ) { ctx, box ->
            addBulletList(
                ctx,
                box,
                listOf(
                    "ভাষা পরিবর্তনের শর্টকাট: ডিফল্ট Alt + P, অথবা Settings থেকে Ctrl + Alt + P বা আপনার নিজের Custom Shortcut সেট করতে পারেন।",
                    "Custom Shortcut রেকর্ড: শুধু বাস্তব Bluetooth/USB কিবোর্ড থেকেই Modifier (Ctrl/Alt/Shift) + কী রেকর্ড করা যায়। Ctrl+C বা Ctrl+V-এর মতো শর্টকাটের সাথে কনফ্লিক্ট হলে সতর্কবার্তা দেখাবে।",
                    "বাংলা টাইপিং: বাংলা মোডে হার্ডওয়্যারের A–Z কীগুলো প্রভাতফেরী বাংলা লেআউট ও 0–9 কীগুলো ০–৯ অঙ্কে কাজ করে; Del/Backspace বাংলা যুক্তবর্ণ-সচেতনভাবে অক্ষর মোছে।",
                    "নোট: ফিজিক্যাল কিবোর্ডে বাংলা মোডের কিছু বিরামচিহ্ন কী আনম্যাপড রয়েছে (নিচের UNVERIFIED/সীমাবদ্ধতা অধ্যায় দেখুন)।"
                )
            )
        },

        GuideTopic(
            id = "themes_appearance",
            category = GuideCategory.SETTINGS,
            status = GuideStatus.CUSTOMIZABLE,
            title = "১৪. থিম স্টুডিও, ল্যান্ডস্কেপ উচ্চতা ও রিসেট অপশন",
            summary = "৯টি বিল্ট-ইন থিম, গ্যালারির ছবি দিয়ে কাস্টম থিম, ফন্ট ওয়েট, ল্যান্ডস্কেপ সাইজ এবং সেটিংস রিসেট।",
            keywords = "theme 3d keys appearance dark light system landscape height font weight custom image blur brightness reset diagnostics থিম ল্যান্ডস্কেপ ফন্ট রিসেট",
            settingPath = "Appearance ও Themes ট্যাব / More → Advanced Settings"
        ) { ctx, box ->
            addBulletList(
                ctx,
                box,
                listOf(
                    "Display Mode ও Preview: Appearance ট্যাবে লাইভ মিনি-কিবোর্ড দেখে Dark, Light বা System মোড, উচ্চতা (dp), কী স্পেসিং/প্যাডিং/রেডিয়াস, বাংলা/ইংরেজি/সিম্বল ফন্ট সাইজ ও ৪টি ফন্ট ওয়েট (Regular, Medium, SemiBold, Bold) ঠিক করা যায়।",
                    "Landscape Keyboard Height: ফোন ঘোরানো অবস্থায় স্ক্রিনের ৩৫% থেকে ৭৫% পর্যন্ত উচ্চতা নির্ধারণ করা যায় (ডিফল্ট ৫০%)।",
                    "Themes ও 3D Keys: PROBHAT Default, Dark Blue, Clean Light, 3D Keys, Forest, Lavender, Midnight AMOLED, Sunset Amber, Ocean Slate — এই ৯টি রেডি থিম রয়েছে।",
                    "Custom Theme Builder: গ্যালারির ছবি আপলোড করে Brightness, Blur, Overlay, Transparency এবং কিবোর্ডের ১৬টি আলাদা অংশের রঙ কাস্টমাইজ, Edit, Rename, Duplicate বা Multi-Delete করা যায়।",
                    "নিরাপদ রিসেট ও ডায়াগনস্টিক: More → Reset Options থেকে 'Reset Feature Settings' বা 'Reset Everything' করা যায় (আপনার তৈরি Custom Theme অক্ষত থাকে)। Home → System Diagnostics বা More → Developer / Diagnostic Mode থেকে ভয়েস ও ফন্টের অবস্থা দেখা যায়।"
                )
            )
        },

        GuideTopic(
            id = "unverified_limits",
            category = GuideCategory.UNVERIFIED,
            status = GuideStatus.UNVERIFIED,
            title = "১৫. UNVERIFIED অংশ ও বর্তমান সীমাবদ্ধতা (স্বচ্ছ নোট)",
            summary = "যেসব অংশ এখনও যাচাইবিহীন (UNVERIFIED) বা কোডে সীমাবদ্ধ/নিষ্ক্রিয় অবস্থায় রয়েছে।",
            keywords = "unverified hold to send long press enter limit limitation ং য় ড় ঢ় অ popup যাচাইবিহীন সীমাবদ্ধতা সতর্কতা",
            defaultExpanded = true
        ) { ctx, box ->
            addUnverifiedBox(
                ctx,
                box,
                title = "Hold-to-Send (Long Press Enter to Send) — UNVERIFIED",
                body = "Typing সেটিংসে 'Long Press Enter to Send' এবং সময়সীমা (300–1500 ms) অপশন থাকলেও মেসেজিং ফিল্ডে Enter চেপে ধরে মেসেজ পাঠানোর এই আচরণটি এখনও UNVERIFIED (যাচাইবিহীন) অবস্থায় রয়েছে। তাই এটিকে নিশ্চিত কার্যকর ফিচার হিসেবে নির্দেশনা দেওয়া হয়নি।"
            )
            addSpacer(ctx, box, 8)
            addSubTitle(ctx, box, "কোডে চিহ্নিত পর্যালোচনাধীন ও সীমাবদ্ধ অংশ:")
            addBulletList(
                ctx,
                box,
                listOf(
                    "বাংলা কী-ম্যাপ পর্যালোচনাধীন কী (Unverified Keys): Q+Shift (ং), W+Shift (য়), P / P+Shift (ড় / ঢ়) এবং F+Shift (অ) কোডের ভেতর পর্যালোচনাধীন হিসেবে চিহ্নিত আছে।",
                    "বাংলা নাম্বার রো-এর Shift লেয়ার: বাংলা মোডে সংখ্যার সারিতে Shift চাপলে কোনো আলাদা চিহ্ন ম্যাপ করা নেই (সর্বদা ১–০ দেখায় ও হোল্ডে 1–0 বসে)।",
                    "ফিজিক্যাল কিবোর্ডে বাংলা বিরামচিহ্ন: হার্ডওয়্যার (USB/Bluetooth) কিবোর্ডে বাংলা মোডে [ ] \\ ' ; , . / কীগুলো বাংলা অক্ষরে ম্যাপ করা নেই।",
                    "একাধিক অক্ষরের Long-Press পপআপ (নিষ্ক্রিয়): অন-স্ক্রিন কিবোর্ডে 'া' ধরে রেখে আ–ঔ তালিকা বা 'ক/জ' ধরে রেখে ক্ষ/জ্ঞ বা ইংরেজি a, e, i, o, u, c, n ধরে অ্যাকসেন্ট পপআপ বর্তমানে নিষ্ক্রিয় আছে। হোল্ড করলে কেবল সংশ্লিষ্ট কী-এর Shift অক্ষর (অথবা সংখ্যা কী-তে ১↔1) সরাসরি বসে।"
                )
            )
        }
    )

    // ==================== VISUAL COMPONENTS ====================

    private fun buildQuickCheatSheetCard(context: Context): View {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 14), dp(context, 13), dp(context, 14), dp(context, 13))
            background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, R.color.card_learning_bg))
                cornerRadius = dp(context, 16).toFloat()
                setStroke(dp(context, 1), ContextCompat.getColor(context, R.color.card_learning_stroke))
            }
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(context).apply {
            text = "চটজলদি জরুরি সূত্র (Quick Cheat Sheet)"
            setTextColor(ContextCompat.getColor(context, R.color.accent_blue))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            setTypeface(null, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(context).apply {
            text = "সবচেয়ে বেশি প্রয়োজন"
            setBackgroundResource(R.drawable.bg_pill_blue)
            setTextColor(ContextCompat.getColor(context, R.color.accent_blue))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(context, 8), dp(context, 3), dp(context, 8), dp(context, 3))
        })
        card.addView(header)
        addSpacer(context, card, 8)

        addKeycapFormulaRow(context, card, listOf("্", "া / ি / ে"), "আ / ই / এ", "লিংক কী (G) + কার = স্বরবর্ণ")
        addKeycapFormulaRow(context, card, listOf("র", "্", "্"), "র‍্য", "র-য ফলা (যেমন: র‍্যাব)")
        addKeycapFormulaRow(context, card, listOf("র", "্", "য"), "র্য", "রেফ (যেমন: সূর্য)")
        addKeycapFormulaRow(context, card, listOf("ি", "ক"), "কি", "প্রি-কার আগে লিখলেও সামনে বসে")
        addKeycapFormulaRow(context, card, listOf("Alt", "P"), "বাং ↔ EN", "ফিজিক্যাল কিবোর্ডে ভাষা পরিবর্তন")

        return card.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 12) }
        }
    }

    private fun buildTopicCard(
        context: Context,
        topic: GuideTopic,
        isExpanded: Boolean,
        onToggle: () -> Unit
    ): View {
        val isUnverifiedCard = topic.category == GuideCategory.UNVERIFIED
        val bgColor = if (isUnverifiedCard) {
            Color.parseColor("#FFFBEB")
        } else {
            ContextCompat.getColor(context, R.color.app_surface)
        }
        val strokeColor = if (isUnverifiedCard) {
            Color.parseColor("#FCD34D")
        } else {
            ContextCompat.getColor(context, R.color.app_card_stroke)
        }
        val textPrimary = ContextCompat.getColor(context, R.color.app_text_primary)
        val textSecondary = ContextCompat.getColor(context, R.color.app_text_secondary)

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = dp(context, 16).toFloat()
                setStroke(dp(context, 1), strokeColor)
            }
            setPadding(dp(context, 14), dp(context, 13), dp(context, 14), dp(context, 13))
        }

        // Top badge row
        val metaRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val catPill = TextView(context).apply {
            text = topic.category.label
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(context, 8), dp(context, 2), dp(context, 8), dp(context, 2))
            background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, R.color.pill_neutral_bg))
                cornerRadius = dp(context, 20).toFloat()
            }
        }
        metaRow.addView(catPill)

        val statusPill = TextView(context).apply {
            text = topic.status.badgeText
            setTextColor(Color.parseColor(topic.status.textColorHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(context, 8), dp(context, 2), dp(context, 8), dp(context, 2))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(topic.status.bgColorHex))
                cornerRadius = dp(context, 20).toFloat()
            }
        }
        metaRow.addView(
            statusPill,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(context, 6) }
        )

        metaRow.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))

        val chevronTv = TextView(context).apply {
            text = if (isExpanded) "▲" else "▼"
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(context, 6), 0, dp(context, 2), 0)
        }
        metaRow.addView(chevronTv)

        val headerClickArea = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        headerClickArea.addView(metaRow)
        headerClickArea.addView(TextView(context).apply {
            text = topic.title
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(context, 7), 0, 0)
        })
        headerClickArea.addView(TextView(context).apply {
            text = topic.summary
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setLineSpacing(dp(context, 2).toFloat(), 1.1f)
            setPadding(0, dp(context, 3), 0, 0)
        })
        card.addView(headerClickArea)

        val bodyWrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (isExpanded) View.VISIBLE else View.GONE
        }
        var bodyRendered = false
        fun ensureBodyRendered() {
            if (!bodyRendered) {
                bodyRendered = true
                bodyWrapper.addView(
                    View(context).apply { setBackgroundColor(strokeColor) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 1)).apply {
                        topMargin = dp(context, 10)
                        bottomMargin = dp(context, 10)
                    }
                )
                topic.renderBody(context, bodyWrapper)
                topic.settingPath?.let { path ->
                    addSpacer(context, bodyWrapper, 6)
                    addSettingRefBadge(context, bodyWrapper, path)
                }
            }
        }

        if (isExpanded) {
            ensureBodyRendered()
        }
        card.addView(bodyWrapper)

        headerClickArea.setOnClickListener {
            onToggle()
            val nowOpen = bodyWrapper.visibility != View.VISIBLE
            if (nowOpen) {
                ensureBodyRendered()
                bodyWrapper.visibility = View.VISIBLE
                chevronTv.text = "▲"
            } else {
                bodyWrapper.visibility = View.GONE
                chevronTv.text = "▼"
            }
        }

        return card.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 11) }
        }
    }

    private fun buildEmptySearchCard(context: Context, onReset: () -> Unit): View {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(context, 20), dp(context, 26), dp(context, 20), dp(context, 26))
            background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, R.color.app_surface))
                cornerRadius = dp(context, 16).toFloat()
                setStroke(dp(context, 1), ContextCompat.getColor(context, R.color.app_card_stroke))
            }
        }
        card.addView(TextView(context).apply {
            text = "কোনো মিল খুঁজে পাওয়া যায়নি"
            setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(null, Typeface.BOLD)
        })
        card.addView(TextView(context).apply {
            text = "অন্য কীওয়ার্ড লিখুন (যেমন: র‍্য, স্বরবর্ণ, ক্যালকুলেটর, Alt+P) অথবা ফিল্টার পরিষ্কার করুন।"
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(context, R.color.app_text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, dp(context, 6), 0, dp(context, 12))
        })
        card.addView(TextView(context).apply {
            text = "সব বিষয় দেখুন"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(context, 16), dp(context, 8), dp(context, 16), dp(context, 8))
            background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, R.color.accent_blue))
                cornerRadius = dp(context, 10).toFloat()
            }
            setOnClickListener { onReset() }
        })
        return card
    }

    private fun addAnatomyDiagram(context: Context, parent: LinearLayout) {
        val frame = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 10), dp(context, 10), dp(context, 10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E2125"))
                cornerRadius = dp(context, 12).toFloat()
            }
        }

        // Row 1: Context Row
        val contextStrip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        listOf("সাজেশন ১", "প্রভাত", "বাংলা").forEachIndexed { idx, w ->
            contextStrip.addView(
                TextView(context).apply {
                    text = w
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#F1F5F9"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                    setPadding(dp(context, 4), dp(context, 5), dp(context, 4), dp(context, 5))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#2B313A"))
                        cornerRadius = dp(context, 6).toFloat()
                    }
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 2) marginEnd = dp(context, 4)
                }
            )
        }
        val editBtn = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(context, 6), dp(context, 5), dp(context, 6), dp(context, 5))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1A73E8"))
                cornerRadius = dp(context, 6).toFloat()
            }
        }
        editBtn.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_edit)
            setColorFilter(Color.WHITE)
        }, LinearLayout.LayoutParams(dp(context, 12), dp(context, 12)))
        editBtn.addView(TextView(context).apply {
            text = " Edit"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setTypeface(null, Typeface.BOLD)
        })
        contextStrip.addView(
            editBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(context, 4)
            }
        )
        frame.addView(contextStrip)

        // Row 2: Unified Toolbar (7 tools)
        val toolbarStrip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 4), dp(context, 5), dp(context, 4), dp(context, 5))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2A2F38"))
                cornerRadius = dp(context, 8).toFloat()
            }
        }
        val tools = listOf(
            R.drawable.ic_settings to "সেটিংস",
            R.drawable.ic_sun to "থিম",
            R.drawable.ic_emoji to "ইমোজি",
            R.drawable.ic_mic to "ভয়েস",
            R.drawable.ic_number_pad to "১২৩",
            R.drawable.ic_clipboard to "ক্লিপ",
            R.drawable.ic_keyboard_return to "ফেরা"
        )
        tools.forEach { (iconRes, shortLabel) ->
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }
            cell.addView(ImageView(context).apply {
                setImageResource(iconRes)
                setColorFilter(Color.parseColor("#CBD5E1"))
            }, LinearLayout.LayoutParams(dp(context, 15), dp(context, 15)))
            cell.addView(TextView(context).apply {
                text = shortLabel
                setTextColor(Color.parseColor("#9AA3AD"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
                setPadding(0, dp(context, 2), 0, 0)
            })
            toolbarStrip.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        frame.addView(
            toolbarStrip,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 6)
            }
        )

        // Row 3: Bottom Bar Preview
        val bottomStrip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val bottomKeys = listOf(
            Triple("?১২৩", 1.1f, "#262B33"),
            Triple("🌐", 0.9f, "#262B33"),
            Triple(",", 0.7f, "#3E434B"),
            Triple("← স্পেস সোয়াইপ →", 2.7f, "#3E434B"),
            Triple("।", 0.8f, "#3E434B"),
            Triple("↵", 1.1f, "#1A73E8")
        )
        bottomKeys.forEachIndexed { idx, (label, weight, colorHex) ->
            bottomStrip.addView(
                TextView(context).apply {
                    text = label
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                    setPadding(dp(context, 2), dp(context, 6), dp(context, 2), dp(context, 6))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor(colorHex))
                        cornerRadius = dp(context, 6).toFloat()
                    }
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight).apply {
                    if (idx < bottomKeys.lastIndex) marginEnd = dp(context, 3)
                }
            )
        }
        frame.addView(
            bottomStrip,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 6)
            }
        )

        parent.addView(
            frame,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 6)
                bottomMargin = dp(context, 8)
            }
        )
    }

    private fun addInteractiveBanglaKeyGrid(context: Context, parent: LinearLayout) {
        val textPrimary = ContextCompat.getColor(context, R.color.app_text_primary)
        val textSecondary = ContextCompat.getColor(context, R.color.app_text_secondary)
        val accentBlue = ContextCompat.getColor(context, R.color.accent_blue)
        val warnAmber = ContextCompat.getColor(context, R.color.status_warn)

        val keyTips = mapOf(
            "KeyQ" to KeyTipMeta("ট্যাপ: ঙ · Shift/হোল্ড: ং", "Shift (ং) কোডে পর্যালোচনাধীন তালিকাভুক্ত।"),
            "KeyW" to KeyTipMeta("ট্যাপ: য · Shift/হোল্ড: য় · রেফ বানাতে: র + ্ + য = র্য", "Shift (য়) কোডে পর্যালোচনাধীন তালিকাভুক্ত।"),
            "KeyE" to KeyTipMeta("ট্যাপ: ড · Shift/হোল্ড: ঢ"),
            "KeyR" to KeyTipMeta("ট্যাপ: প · Shift/হোল্ড: ফ"),
            "KeyT" to KeyTipMeta("ট্যাপ: ট · Shift/হোল্ড: ঠ"),
            "KeyY" to KeyTipMeta("ট্যাপ: চ · Shift/হোল্ড: ছ"),
            "KeyU" to KeyTipMeta("ট্যাপ: জ · Shift/হোল্ড: ঝ · (জ্ঞ = জ + ্ + ঞ)"),
            "KeyI" to KeyTipMeta("ট্যাপ: হ · Shift/হোল্ড: ঞ"),
            "KeyO" to KeyTipMeta("ট্যাপ: গ · Shift/হোল্ড: ঘ"),
            "KeyP" to KeyTipMeta("ট্যাপ: ড় · Shift/হোল্ড: ঢ়", "P-এর ড়/ঢ় কোডে পর্যালোচনাধীন তালিকাভুক্ত।"),
            "KeyA" to KeyTipMeta("ট্যাপ: ৃ · Shift/হোল্ড: ৎ · ঋ = ্ + ৃ"),
            "KeyS" to KeyTipMeta("ট্যাপ: ু · Shift/হোল্ড: ূ · উ = ্ + ু, ঊ = ্ + ূ"),
            "KeyD" to KeyTipMeta("ট্যাপ: ি · Shift/হোল্ড: ী · ই = ্ + ি, ঈ = ্ + ী"),
            "KeyF" to KeyTipMeta("ট্যাপ: া · Shift/হোল্ড: অ · আ = অ+া বা ্+া", "Shift (অ) কোডে পর্যালোচনাধীন তালিকাভুক্ত।"),
            "KeyG" to KeyTipMeta("লিংক কী: ্ (হসন্ত) · Shift/হোল্ড: । · দুবার চাপলে র+্+্ = র‍্য!"),
            "KeyH" to KeyTipMeta("ট্যাপ: ব · Shift/হোল্ড: ভ"),
            "KeyJ" to KeyTipMeta("ট্যাপ: ক · Shift/হোল্ড: খ · (ক্ষ = ক + ্ + ষ)"),
            "KeyK" to KeyTipMeta("ট্যাপ: ত · Shift/হোল্ড: থ"),
            "KeyL" to KeyTipMeta("ট্যাপ: দ · Shift/হোল্ড: ধ"),
            "KeyZ" to KeyTipMeta("ট্যাপ: ঁ (চন্দ্রবিন্দু) · Shift/হোল্ড: ঃ (বিসর্গ)"),
            "KeyX" to KeyTipMeta("ট্যাপ: ো · Shift/হোল্ড: ৌ · ও = ্ + ো, ঔ = ্ + ৌ"),
            "KeyC" to KeyTipMeta("ট্যাপ: ে · Shift/হোল্ড: ৈ · এ = ্ + ে, ঐ = ্ + ৈ"),
            "KeyV" to KeyTipMeta("ট্যাপ: র · Shift/হোল্ড: ল · র‍্য = র + ্ + ্"),
            "KeyB" to KeyTipMeta("ট্যাপ: ন · Shift/হোল্ড: ণ"),
            "KeyN" to KeyTipMeta("ট্যাপ: স · Shift/হোল্ড: ষ"),
            "KeyM" to KeyTipMeta("ট্যাপ: ম · Shift/হোল্ড: শ")
        )

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 8), dp(context, 10), dp(context, 8), dp(context, 10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F8FAFC"))
                cornerRadius = dp(context, 12).toFloat()
                setStroke(dp(context, 1), ContextCompat.getColor(context, R.color.app_card_stroke))
            }
        }

        container.addView(TextView(context).apply {
            text = "যেকোনো কী-তে ট্যাপ করে বিস্তারিত দেখুন (উপরে ডানে = Shift, নিচে = কী ID):"
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(context, 2), 0, dp(context, 2), dp(context, 8))
        })

        val inspectorBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(context, 10).toFloat()
                setStroke(dp(context, 1), ContextCompat.getColor(context, R.color.card_learning_stroke))
            }
        }
        val inspectorTitle = TextView(context).apply {
            setTextColor(accentBlue)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
        }
        val inspectorBody = TextView(context).apply {
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(context, 2), 0, 0)
        }
        val inspectorWarn = TextView(context).apply {
            setTextColor(warnAmber)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(context, 3), 0, 0)
            visibility = View.GONE
        }
        inspectorBox.addView(inspectorTitle)
        inspectorBox.addView(inspectorBody)
        inspectorBox.addView(inspectorWarn)

        val keyTileViews = HashMap<String, FrameLayout>()
        var selectedCode = "KeyG"

        fun selectKey(code: String) {
            selectedCode = code
            val mapping = ProbhatBanglaLayout.KEYS[code] ?: return
            keyTileViews.forEach { (k, frame) ->
                val isSel = k == selectedCode
                val hasWarn = ProbhatBanglaLayout.KEYS[k]?.verified == false
                frame.background = GradientDrawable().apply {
                    setColor(if (isSel) Color.parseColor("#EFF6FF") else Color.WHITE)
                    cornerRadius = dp(context, 6).toFloat()
                    setStroke(
                        dp(context, if (isSel) 2 else 1),
                        when {
                            isSel -> accentBlue
                            hasWarn -> Color.parseColor("#FCD34D")
                            else -> Color.parseColor("#CBD5E1")
                        }
                    )
                }
            }
            val meta = keyTips[code]
            inspectorTitle.text = "${mapping.id.uppercase(Locale.US)} কী → ট্যাপ: ${ProbhatBanglaLayout.displayLabel(mapping.base)}   |   Shift/হোল্ড: ${ProbhatBanglaLayout.displayLabel(mapping.shift)}"
            inspectorBody.text = meta?.ruleTip ?: ""
            if (meta?.unverifiedNote != null) {
                inspectorWarn.text = "নোট: ${meta.unverifiedNote}"
                inspectorWarn.visibility = View.VISIBLE
            } else {
                inspectorWarn.visibility = View.GONE
            }
        }

        ProbhatBanglaLayout.ALL_ROWS.forEachIndexed { rIdx, rowCodes ->
            val rowLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            if (rIdx == 1) {
                rowLayout.addView(View(context), LinearLayout.LayoutParams(0, 1, 0.45f))
            } else if (rIdx == 2) {
                rowLayout.addView(View(context), LinearLayout.LayoutParams(0, 1, 1.35f))
            }

            rowCodes.forEach { code ->
                val mapping = ProbhatBanglaLayout.KEYS[code] ?: return@forEach
                val cell = FrameLayout(context).apply {
                    setPadding(dp(context, 2), dp(context, 2), dp(context, 2), dp(context, 2))
                    setOnClickListener { selectKey(code) }
                }
                // Shift hint top-right
                cell.addView(
                    TextView(context).apply {
                        text = ProbhatBanglaLayout.displayLabel(mapping.shift)
                        setTextColor(textSecondary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
                        includeFontPadding = false
                    },
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP or Gravity.END
                    ).apply {
                        topMargin = dp(context, 1)
                        marginEnd = dp(context, 2)
                    }
                )
                // Base glyph center
                cell.addView(
                    TextView(context).apply {
                        text = ProbhatBanglaLayout.displayLabel(mapping.base)
                        setTextColor(textPrimary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        setTypeface(null, Typeface.BOLD)
                        gravity = Gravity.CENTER
                    },
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Gravity.CENTER
                    )
                )
                // Key ID bottom-left
                cell.addView(
                    TextView(context).apply {
                        text = mapping.id
                        setTextColor(Color.parseColor("#94A3B8"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 7.5f)
                        includeFontPadding = false
                    },
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM or Gravity.START
                    ).apply {
                        bottomMargin = dp(context, 1)
                        marginStart = dp(context, 2)
                    }
                )

                keyTileViews[code] = cell
                rowLayout.addView(
                    cell,
                    LinearLayout.LayoutParams(0, dp(context, 46), 1f).apply {
                        marginStart = dp(context, 1)
                        marginEnd = dp(context, 1)
                    }
                )
            }

            if (rIdx == 1) {
                rowLayout.addView(View(context), LinearLayout.LayoutParams(0, 1, 0.45f))
            } else if (rIdx == 2) {
                rowLayout.addView(View(context), LinearLayout.LayoutParams(0, 1, 1.35f))
            }

            container.addView(
                rowLayout,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(context, 4)
                }
            )
        }

        container.addView(
            inspectorBox,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 4)
            }
        )
        selectKey(selectedCode)

        parent.addView(
            container,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 6)
            }
        )
    }

    private fun addBanglaVowelTable(context: Context, parent: LinearLayout) {
        val vowels = listOf(
            "অ" to "Shift + া (F)*",
            "আ" to "অ + া  বা  ্ + া",
            "ই" to "্ (G) + ি (D)",
            "ঈ" to "্ (G) + ী (Shift+D)",
            "উ" to "্ (G) + ু (S)",
            "ঊ" to "্ (G) + ূ (Shift+S)",
            "ঋ" to "্ (G) + ৃ (A)",
            "এ" to "্ (G) + ে (C)",
            "ঐ" to "্ (G) + ৈ (Shift+C)",
            "ও" to "্ (G) + ো (X)",
            "ঔ" to "্ (G) + ৌ (Shift+X)"
        )

        val textPrimary = ContextCompat.getColor(context, R.color.app_text_primary)
        val textSecondary = ContextCompat.getColor(context, R.color.app_text_secondary)
        val accentBlue = ContextCompat.getColor(context, R.color.accent_blue)

        var idx = 0
        while (idx < vowels.size) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            for (col in 0..1) {
                val item = vowels.getOrNull(idx + col)
                if (item == null) {
                    row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
                } else {
                    val cell = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
                        background = GradientDrawable().apply {
                            setColor(Color.parseColor("#F8FAFC"))
                            cornerRadius = dp(context, 8).toFloat()
                            setStroke(dp(context, 1), ContextCompat.getColor(context, R.color.app_card_stroke))
                        }
                    }
                    cell.addView(TextView(context).apply {
                        text = item.first
                        setTextColor(accentBlue)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                        setTypeface(null, Typeface.BOLD)
                        setPadding(0, 0, dp(context, 8), 0)
                    })
                    cell.addView(TextView(context).apply {
                        text = item.second
                        setTextColor(textPrimary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    row.addView(
                        cell,
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (col == 0) marginEnd = dp(context, 6)
                        }
                    )
                }
            }
            parent.addView(
                row,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(context, 5)
                }
            )
            idx += 2
        }

        parent.addView(TextView(context).apply {
            text = "* 'অ' সরাসরি হোল্ড (Direct Shift Long Press) করেও পাওয়া যায়; তবে F+Shift (অ) কোডে পর্যালোচনাধীন তালিকাভুক্ত।"
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, dp(context, 2), 0, 0)
        })
    }

    private fun addKeycapFormulaRow(
        context: Context,
        parent: LinearLayout,
        steps: List<String>,
        result: String,
        note: String? = null
    ) {
        val textPrimary = ContextCompat.getColor(context, R.color.app_text_primary)
        val textSecondary = ContextCompat.getColor(context, R.color.app_text_secondary)
        val accentBlue = ContextCompat.getColor(context, R.color.accent_blue)

        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(context, 9).toFloat()
                setStroke(dp(context, 1), Color.parseColor("#E2E8F0"))
            }
        }

        val formulaScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val formula = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        steps.forEachIndexed { idx, keyLabel ->
            formula.addView(TextView(context).apply {
                text = keyLabel
                setTextColor(textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(context, 8), dp(context, 3), dp(context, 8), dp(context, 3))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#F1F5F9"))
                    cornerRadius = dp(context, 6).toFloat()
                    setStroke(dp(context, 1), Color.parseColor("#CBD5E1"))
                }
            })
            if (idx < steps.lastIndex) {
                formula.addView(TextView(context).apply {
                    text = " + "
                    setTextColor(textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                })
            }
        }

        formula.addView(TextView(context).apply {
            text = "  =  "
            setTextColor(accentBlue)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
        })

        formula.addView(TextView(context).apply {
            text = result
            setTextColor(accentBlue)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(context, 10), dp(context, 3), dp(context, 10), dp(context, 3))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EAF2FE"))
                cornerRadius = dp(context, 6).toFloat()
                setStroke(dp(context, 1), Color.parseColor("#BFDBFE"))
            }
        })

        formulaScroll.addView(formula)
        outer.addView(formulaScroll)
        if (!note.isNullOrBlank()) {
            outer.addView(TextView(context).apply {
                text = note
                setTextColor(textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(0, dp(context, 4), 0, 0)
            })
        }

        parent.addView(
            outer,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(context, 5)
            }
        )
    }

    private fun addRuleComparisonGrid(
        context: Context,
        parent: LinearLayout,
        leftTitle: String,
        leftRule: String,
        leftDesc: String,
        rightTitle: String,
        rightRule: String,
        rightDesc: String
    ) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        fun buildCol(title: String, highlight: String, desc: String, tintHex: String, borderHex: String): LinearLayout {
            return LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(context, 9), dp(context, 8), dp(context, 9), dp(context, 8))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(tintHex))
                    cornerRadius = dp(context, 10).toFloat()
                    setStroke(dp(context, 1), Color.parseColor(borderHex))
                }
                addView(TextView(context).apply {
                    text = title
                    setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTypeface(null, Typeface.BOLD)
                })
                addView(TextView(context).apply {
                    text = highlight
                    setTextColor(ContextCompat.getColor(context, R.color.accent_blue))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTypeface(null, Typeface.BOLD)
                    setPadding(0, dp(context, 3), 0, dp(context, 3))
                })
                addView(TextView(context).apply {
                    text = desc
                    setTextColor(ContextCompat.getColor(context, R.color.app_text_secondary))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f)
                    setLineSpacing(dp(context, 1).toFloat(), 1.12f)
                })
            }
        }

        row.addView(
            buildCol(leftTitle, leftRule, leftDesc, "#EFF6FF", "#BFDBFE"),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(context, 6)
            }
        )
        row.addView(
            buildCol(rightTitle, rightRule, rightDesc, "#F8FAFC", "#E2E8F0"),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )

        parent.addView(
            row,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(context, 6)
            }
        )
    }

    private fun addSmartEnterBadgeRow(context: Context, parent: LinearLayout) {
        val actions = listOf(
            R.drawable.ic_enter to "New Line",
            R.drawable.ic_smart_enter_search to "Search",
            R.drawable.ic_smart_enter_go to "Go",
            R.drawable.ic_smart_enter_send to "Send",
            R.drawable.ic_smart_enter_done to "Done",
            R.drawable.ic_smart_enter_next to "Next",
            R.drawable.ic_smart_enter_previous to "Prev",
            R.drawable.ic_smart_enter_custom_complete to "Complete"
        )
        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        actions.forEach { (iconRes, label) ->
            val pill = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(context, 8), dp(context, 5), dp(context, 9), dp(context, 5))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#EAF2FE"))
                    cornerRadius = dp(context, 8).toFloat()
                    setStroke(dp(context, 1), Color.parseColor("#BFDBFE"))
                }
            }
            pill.addView(ImageView(context).apply {
                setImageResource(iconRes)
                setColorFilter(ContextCompat.getColor(context, R.color.accent_blue))
            }, LinearLayout.LayoutParams(dp(context, 13), dp(context, 13)).apply {
                marginEnd = dp(context, 4)
            })
            pill.addView(TextView(context).apply {
                text = label
                setTextColor(ContextCompat.getColor(context, R.color.accent_blue))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTypeface(null, Typeface.BOLD)
            })
            row.addView(
                pill,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(context, 6)
                }
            )
        }
        scroll.addView(row)
        parent.addView(
            scroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 6)
                bottomMargin = dp(context, 4)
            }
        )
    }

    private fun addUnverifiedBox(
        context: Context,
        parent: LinearLayout,
        title: String,
        body: String
    ) {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 11), dp(context, 10), dp(context, 11), dp(context, 10))
            background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, R.color.card_danger_bg))
                cornerRadius = dp(context, 10).toFloat()
                setStroke(dp(context, 1), ContextCompat.getColor(context, R.color.card_danger_stroke))
            }
        }
        box.addView(TextView(context).apply {
            text = title
            setTextColor(ContextCompat.getColor(context, R.color.danger_text))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
        })
        box.addView(TextView(context).apply {
            text = body
            setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setLineSpacing(dp(context, 2).toFloat(), 1.15f)
            setPadding(0, dp(context, 4), 0, 0)
        })
        parent.addView(box)
    }

    private fun addInfoCallout(context: Context, parent: LinearLayout, textValue: String) {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
            background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, R.color.card_learning_bg))
                cornerRadius = dp(context, 10).toFloat()
                setStroke(dp(context, 1), ContextCompat.getColor(context, R.color.card_learning_stroke))
            }
        }
        box.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_info)
            setColorFilter(ContextCompat.getColor(context, R.color.accent_blue))
        }, LinearLayout.LayoutParams(dp(context, 16), dp(context, 16)).apply {
            topMargin = dp(context, 2)
            marginEnd = dp(context, 8)
        })
        box.addView(TextView(context).apply {
            text = textValue
            setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setLineSpacing(dp(context, 1).toFloat(), 1.15f)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        parent.addView(
            box,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 6)
            }
        )
    }

    private fun addSettingRefBadge(context: Context, parent: LinearLayout, path: String) {
        val badge = TextView(context).apply {
            text = "সেটিংস পাথ: $path"
            setTextColor(ContextCompat.getColor(context, R.color.accent_blue))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
            background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, R.color.accent_blue_soft))
                cornerRadius = dp(context, 8).toFloat()
            }
        }
        parent.addView(badge, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun addStepList(context: Context, parent: LinearLayout, steps: List<String>) {
        steps.forEachIndexed { idx, stepText ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.TOP
            }
            val numCircle = TextView(context).apply {
                text = toBanglaDigits(idx + 1)
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTypeface(null, Typeface.BOLD)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ContextCompat.getColor(context, R.color.accent_blue))
                }
            }
            row.addView(
                numCircle,
                LinearLayout.LayoutParams(dp(context, 20), dp(context, 20)).apply {
                    topMargin = dp(context, 2)
                    marginEnd = dp(context, 9)
                }
            )
            row.addView(TextView(context).apply {
                text = stepText
                setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.8f)
                setLineSpacing(dp(context, 2).toFloat(), 1.15f)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            parent.addView(
                row,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(context, 7)
                }
            )
        }
    }

    private fun addBulletList(context: Context, parent: LinearLayout, items: List<String>) {
        items.forEach { item ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.TOP
            }
            row.addView(TextView(context).apply {
                text = "•"
                setTextColor(ContextCompat.getColor(context, R.color.accent_blue))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(context, 2), 0, dp(context, 7), 0)
            })
            row.addView(TextView(context).apply {
                text = item
                setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.8f)
                setLineSpacing(dp(context, 2).toFloat(), 1.15f)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            parent.addView(
                row,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(context, 6)
                }
            )
        }
    }

    private fun addSubTitle(context: Context, parent: LinearLayout, title: String) {
        parent.addView(TextView(context).apply {
            text = title
            setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.2f)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(context, 2), 0, dp(context, 5))
        })
    }

    private fun addParagraph(context: Context, parent: LinearLayout, textValue: String) {
        parent.addView(TextView(context).apply {
            text = textValue
            setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.8f)
            setLineSpacing(dp(context, 2).toFloat(), 1.15f)
            setPadding(0, 0, 0, dp(context, 6))
        })
    }

    private fun addSpacer(context: Context, parent: LinearLayout, heightDp: Int) {
        parent.addView(View(context), LinearLayout.LayoutParams(1, dp(context, heightDp)))
    }

    private fun toBanglaDigits(number: Int): String {
        val bn = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
        return number.toString().map { ch ->
            if (ch in '0'..'9') bn[ch - '0'] else ch
        }.joinToString("")
    }

    private fun dp(context: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
