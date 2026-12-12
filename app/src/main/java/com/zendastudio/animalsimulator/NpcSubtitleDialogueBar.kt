package com.zendastudio.animalsimulator

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Sleek bottom RPG-style Subtitle Dialogue Bar for talking to NPCs without any giant blocking popup!
 * Displays the speaker pill, subtitle speech line, and 1-of-2 branching choices that lead the story
 * down distinct cozy branches with sound cues and gameplay rewards.
 */
data class SubtitleChoice(
    val label: String,
    val highlighted: Boolean = false,
    val onSelect: () -> SubtitleDialogueNode? // returns next branching node, or null to end conversation
)

data class SubtitleDialogueNode(
    val speaker: String,
    val subtitle: String,
    val choices: List<SubtitleChoice>
)

class NpcSubtitleDialogueBar(
    context: Context,
    private val onDismissed: () -> Unit
) : FrameLayout(context) {

    private val card: LinearLayout
    private val speakerTv: TextView
    private val subtitleTv: TextView
    private val choicesRow: LinearLayout

    init {
        isClickable = false
        isFocusable = false

        val maxW = dp(560)
        card = object : LinearLayout(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val w = minOf(MeasureSpec.getSize(widthMeasureSpec), maxW)
                super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), heightMeasureSpec)
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            elevation = dp(8).toFloat()
            setPadding(dp(14), dp(10), dp(14), dp(11))
            background = GradientDrawable().apply {
                setColor(0xE611332D.toInt())
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1.5f), 0xCCB9F2E4.toInt())
            }
        }

        // Top compact row: Speaker Name Badge + Small Close Chip
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        speakerTv = TextView(context).apply {
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF14423A.toInt())
            background = GradientDrawable().apply {
                setColor(0xFFF6FFF9.toInt())
                cornerRadius = dp(11).toFloat()
            }
            setPadding(dp(10), dp(3), dp(10), dp(3))
        }
        header.addView(speakerTv, LinearLayout.LayoutParams(-2, -2))
        header.addView(Space(context), LinearLayout.LayoutParams(0, 1, 1f))

        val closeBtn = TextView(context).apply {
            text = "✕"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFFD9F7EE.toInt())
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(0x44FFFFFF)
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener { dismiss() }
        }
        header.addView(closeBtn, LinearLayout.LayoutParams(dp(24), dp(24)))
        card.addView(header)

        // Subtitle speech line (crisp white subtitle text over translucent cozy emerald glass)
        subtitleTv = TextView(context).apply {
            textSize = 13.4f
            setTextColor(Color.WHITE)
            setLineSpacing(0f, 1.22f)
            setPadding(dp(2), dp(6), dp(2), dp(8))
        }
        card.addView(subtitleTv)

        // 2-option branching choice row
        choicesRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        card.addView(choicesRow)

        addView(card, LayoutParams(-1, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            marginStart = dp(12)
            marginEnd = dp(12)
            bottomMargin = dp(12)
        })
    }

    fun showNode(node: SubtitleDialogueNode) {
        speakerTv.text = node.speaker
        subtitleTv.text = node.subtitle
        choicesRow.removeAllViews()

        node.choices.take(2).forEachIndexed { idx, choice ->
            if (idx > 0) {
                choicesRow.addView(Space(context), LinearLayout.LayoutParams(dp(8), 1))
            }
            val fillColor = if (choice.highlighted) MintUi.MINT_PRIMARY else 0xEEECFCF8.toInt()
            val textColor = if (choice.highlighted) Color.WHITE else MintUi.TEXT_PRIMARY
            val btn = TextView(context).apply {
                text = choice.label
                textSize = 12.2f
                setTypeface(null, Typeface.BOLD)
                setTextColor(textColor)
                gravity = Gravity.CENTER
                maxLines = 2
                setPadding(dp(10), dp(8), dp(10), dp(8))
                val bg = GradientDrawable().apply {
                    setColor(fillColor)
                    cornerRadius = dp(12).toFloat()
                    setStroke(dp(1.2f), if (choice.highlighted) 0xCCFFFFFF.toInt() else 0xFF9EDBCC.toInt())
                }
                background = RippleDrawable(ColorStateList.valueOf(0x3014423A), bg, null)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    val next = choice.onSelect()
                    if (next == null) {
                        dismiss()
                    } else {
                        showNode(next)
                    }
                }
            }
            choicesRow.addView(btn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }

        // Subtle fresh pop-in on every branch transition
        subtitleTv.alpha = 0.25f
        subtitleTv.animate().alpha(1f).setDuration(150L).start()
    }

    fun dismiss() {
        (parent as? ViewGroup)?.removeView(this)
        onDismissed()
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).roundToInt()
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()
}
