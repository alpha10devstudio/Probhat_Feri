package com.alpha10.probhatferi.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder

object LearningCenterDialog {

    fun show(context: Context) {
        val root = ScrollView(context).apply {
            setBackgroundColor(Color.parseColor("#F4F7FB"))
        }
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 18), dp(context, 14), dp(context, 18), dp(context, 18))
        }

        val sections = listOf(
            "১. দ্রুত শুরু (Getting Started)" to
                "• Home পেজ থেকে Keyboard Settings চাপুন এবং PROBHAT FERI সক্রিয় করুন।\n" +
                "• Select Keyboard চাপুন ও ডিফল্ট কিবোর্ড হিসেবে PROBHAT FERI নির্বাচন করুন।\n" +
                "• স্পেস বার বাম/ডানে সোয়াইপ করে বাংলা ও English তাৎক্ষণিক পরিবর্তন করা যায়।",
            "২. সরাসরি ও যুক্তবর্ণ বাংলা টাইপিং (Key Guide)" to
                "• যেকোনো কী ট্যাপ করলে প্রাথমিক অক্ষর ও হোল্ড (Long Press) করলে সরাসরি Shift অক্ষর বসে।\n" +
                "• সংখ্যার Hold-to-Switch: বাংলা সংখ্যা (১–০) ধরে রাখলে 1–0 এবং ইংরেজি সংখ্যা (1–0) ধরে রাখলে ১–০ ইনপুট হয়।\n" +
                "• প্রি-কার নিয়ম: ই-কার (ি) আগে লিখে ব্যঞ্জন লিখলে স্বয়ংক্রিয়ভাবে সামনে সরে বসে (ি + ক = কি)।\n" +
                "• যুক্তাক্ষর: ব্যঞ্জন + ্ + ব্যঞ্জন (ক + ি + ্ + ষ = ক্ষি)।\n" +
                "• লিংক কী দিয়ে স্বরবর্ণ: ্ + কার = স্বরবর্ণ (ক + ি + ্ + ো = কিও, ্ + া = আ)।",
            "৩. স্মার্ট বিরামচিহ্ন (Smart Punctuation)" to
                "• Typing পেজ থেকে Smart Punctuation চালু থাকলে শব্দের পর স্পেস থাকলেও । , . ? ! ; : সরাসরি শেষ শব্দের গায়ে ঘেষে বসবে।",
            "৪. ভয়েস টাইপিং ও টুলবার (Voice & Toolbar)" to
                "• মাইক্রোফোন (Mic) চাপলে Continuous Listening শুরু হয় এবং ভয়েস ওয়েভফর্ম নড়ে।\n" +
                "• যেকোনো অন্য টুল (Emoji, Clipboard, ?১২৩, Settings) খুললে ভয়েস সেশন নিরাপদে বন্ধ হয়ে যায়।\n" +
                "• ভলিউম Up/Down বাটন দিয়ে টেক্সটে কার্সর সামনে-পেছনে সরানো যায়।"
        )

        sections.forEach { (title, body) ->
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12))
                background = GradientDrawable().apply {
                    setColor(Color.WHITE)
                    cornerRadius = dp(context, 14).toFloat()
                    setStroke(dp(context, 1), Color.parseColor("#E3E9F2"))
                }
            }
            card.addView(TextView(context).apply {
                text = title
                setTextColor(Color.parseColor("#1A73E8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            card.addView(TextView(context).apply {
                text = body
                setTextColor(Color.parseColor("#0F172A"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setLineSpacing(dp(context, 2).toFloat(), 1.1f)
                setPadding(0, dp(context, 6), 0, 0)
            })
            list.addView(card, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 10) })
        }

        root.addView(list)

        MaterialAlertDialogBuilder(context)
            .setTitle("PROBHAT FERI · Learning Center")
            .setView(root)
            .setPositiveButton("বুঝেছি", null)
            .show()
    }

    private fun dp(context: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
