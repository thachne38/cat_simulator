package com.zendastudio.animalsimulator

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Unified Soft-Mint + Crisp White Border Popup & Dialog UI system across the entire game.
 */
object MintUi {
    const val TEXT_PRIMARY = 0xFF14423A.toInt()
    const val TEXT_SECONDARY = 0xFF45736A.toInt()
    const val TEXT_GOLD = 0xFF8A520F.toInt()
    const val MINT_PRIMARY = 0xFF26A69A.toInt()
    const val MINT_SECONDARY = 0xFFC7ECE3.toInt()
    const val CARD_WHITE = 0xFFF7FFFC.toInt()
    const val CARD_READY = 0xFFD9F6EC.toInt()
    const val CARD_MUTED = 0xFFE6F2EE.toInt()
    const val HONEY_BG = 0xFFFFF4D4.toInt()
    const val ACCENT_CORAL = 0xFFEF6C57.toInt()

    fun dp(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density).roundToInt()

    fun popupDrawable(context: Context, radiusDp: Float = 26f): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xFFEDFCF8.toInt(), 0xFFD4F2EA.toInt())
        ).apply {
            cornerRadius = dp(context, radiusDp).toFloat()
            setStroke(dp(context, 3f), Color.WHITE)
        }

    fun cardDrawable(
        context: Context,
        fillColor: Int = CARD_WHITE,
        strokeColor: Int = Color.WHITE,
        radiusDp: Float = 18f,
        strokeDp: Float = 2f
    ): GradientDrawable = GradientDrawable().apply {
        setColor(fillColor)
        cornerRadius = dp(context, radiusDp).toFloat()
        setStroke(dp(context, strokeDp), strokeColor)
    }

    fun pillButton(
        context: Context,
        label: String,
        fillColor: Int = MINT_PRIMARY,
        textColor: Int = Color.WHITE,
        radiusDp: Float = 18f,
        textSizeSp: Float = 14f,
        onClick: () -> Unit
    ): Button = Button(context).apply {
        text = label
        isAllCaps = false
        textSize = textSizeSp
        setTypeface(null, Typeface.BOLD)
        val states = arrayOf(
            intArrayOf(-android.R.attr.state_enabled),
            intArrayOf()
        )
        setTextColor(ColorStateList(states, intArrayOf(0xFF7D9E97.toInt(), textColor)))
        backgroundTintList = null
        val bgStates = StateListDrawable().apply {
            addState(
                intArrayOf(-android.R.attr.state_enabled),
                cardDrawable(context, 0xFFD9EAE5.toInt(), Color.WHITE, radiusDp, 1.5f)
            )
            addState(
                intArrayOf(),
                cardDrawable(context, fillColor, Color.WHITE, radiusDp, 2f)
            )
        }
        background = RippleDrawable(ColorStateList.valueOf(0x3314423A), bgStates, null)
        minWidth = 0
        minimumWidth = 0
        minHeight = dp(context, 42f)
        minimumHeight = dp(context, 42f)
        setPadding(dp(context, 14f), dp(context, 9f), dp(context, 14f), dp(context, 10f))
        setOnClickListener { onClick() }
    }

    fun badgeView(
        context: Context,
        textValue: String,
        fillColor: Int = HONEY_BG,
        textColor: Int = TEXT_GOLD,
        textSizeSp: Float = 13f
    ): TextView = TextView(context).apply {
        text = textValue
        textSize = textSizeSp
        setTypeface(null, Typeface.BOLD)
        setTextColor(textColor)
        gravity = Gravity.CENTER
        background = cardDrawable(context, fillColor, Color.WHITE, 16f, 1.8f)
        setPadding(dp(context, 11f), dp(context, 5f), dp(context, 11f), dp(context, 5f))
    }

    fun infoBox(context: Context, content: String, textSizeSp: Float = 13.5f): TextView =
        TextView(context).apply {
            text = content
            textSize = textSizeSp
            setTextColor(TEXT_SECONDARY)
            setLineSpacing(0f, 1.22f)
            background = cardDrawable(context, 0xFFF2FBF8.toInt(), Color.WHITE, 16f, 1.5f)
            setPadding(dp(context, 13f), dp(context, 10f), dp(context, 13f), dp(context, 10f))
        }

    fun sectionLabel(context: Context, title: String): TextView =
        TextView(context).apply {
            text = title
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(TEXT_PRIMARY)
            setPadding(dp(context, 4f), dp(context, 8f), dp(context, 4f), dp(context, 4f))
        }

    class MintDialogHandle(
        val dialog: Dialog,
        val body: LinearLayout,
        val footer: LinearLayout
    ) {
        fun show() {
            dialog.show()
        }

        fun dismiss() {
            if (dialog.isShowing) dialog.dismiss()
        }
    }

    fun createDialog(
        context: Context,
        title: String,
        subtitleBadge: String? = null,
        maxWidthDp: Float = 470f,
        cancelable: Boolean = true,
        onClose: (() -> Unit)? = null
    ): MintDialogHandle {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCancelable(cancelable)
        dialog.setCanceledOnTouchOutside(cancelable)

        val dm = context.resources.displayMetrics
        val maxCardWidth = min(dm.widthPixels - dp(context, 28f), dp(context, maxWidthDp))
        val usableScreenH = (dm.heightPixels * 0.85f).roundToInt()
        val maxScrollHeight = (usableScreenH - dp(context, 168f)).coerceAtLeast(dp(context, 96f))

        val root = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
            setPadding(dp(context, 10f), dp(context, 8f), dp(context, 10f), dp(context, 8f))
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            background = popupDrawable(context, 26f)
            elevation = dp(context, 10f).toFloat()
            setPadding(dp(context, 18f), dp(context, 13f), dp(context, 18f), dp(context, 15f))
        }

        // Header Row
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvTitle = TextView(context).apply {
            text = title
            textSize = 18.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(TEXT_PRIMARY)
        }
        header.addView(tvTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (subtitleBadge != null) {
            header.addView(
                badgeView(context, subtitleBadge),
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = if (cancelable) dp(context, 8f) else 0 }
            )
        }

        if (cancelable) {
            val closeBtn = TextView(context).apply {
                text = "✕"
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(TEXT_PRIMARY)
                gravity = Gravity.CENTER
                background = cardDrawable(context, MINT_SECONDARY, Color.WHITE, 18f, 2f)
                setOnClickListener {
                    onClose?.invoke()
                    dialog.dismiss()
                }
            }
            header.addView(closeBtn, LinearLayout.LayoutParams(dp(context, 36f), dp(context, 36f)))
        }
        card.addView(header)

        // Subtle white divider line
        val divider = View(context).apply {
            setBackgroundColor(0x99FFFFFF.toInt())
        }
        card.addView(divider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 1.5f)).apply {
            topMargin = dp(context, 10f)
            bottomMargin = dp(context, 10f)
        })

        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipToPadding = false
            setPadding(dp(context, 2f), dp(context, 2f), dp(context, 2f), dp(context, 8f))
        }

        val scroll = object : ScrollView(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val cappedHeightSpec = MeasureSpec.makeMeasureSpec(maxScrollHeight, MeasureSpec.AT_MOST)
                super.onMeasure(widthMeasureSpec, cappedHeightSpec)
            }
        }.apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            addView(body, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        card.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(0, dp(context, 2f), 0, dp(context, 2f))
            visibility = View.GONE
        }
        card.addView(footer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(context, 10f)
        })

        root.addView(card, FrameLayout.LayoutParams(maxCardWidth, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.50f)
        }

        card.alpha = 0f
        card.scaleX = 0.90f
        card.scaleY = 0.90f
        card.post {
            card.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(175L)
                .start()
        }

        return MintDialogHandle(dialog, body, footer)
    }

    fun addActionRowCard(
        context: Context,
        parent: LinearLayout,
        iconText: String,
        titleText: String,
        subtitleText: String? = null,
        trailingBadge: String? = null,
        highlighted: Boolean = false,
        onClick: (() -> Unit)? = null
    ): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val fill = if (highlighted) CARD_READY else CARD_WHITE
            val stroke = if (highlighted) MINT_PRIMARY else Color.WHITE
            background = cardDrawable(context, fill, stroke, 18f, if (highlighted) 2.2f else 2f)
            setPadding(dp(context, 12f), dp(context, 10f), dp(context, 12f), dp(context, 10f))
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }
        }

        val iconBadge = TextView(context).apply {
            text = iconText
            textSize = 22f
            gravity = Gravity.CENTER
            background = cardDrawable(context, 0xFFE3F7F1.toInt(), Color.WHITE, 14f, 1.5f)
        }
        row.addView(iconBadge, LinearLayout.LayoutParams(dp(context, 44f), dp(context, 44f)).apply {
            marginEnd = dp(context, 12f)
        })

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        textCol.addView(TextView(context).apply {
            text = titleText
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(TEXT_PRIMARY)
        })
        if (!subtitleText.isNullOrBlank()) {
            textCol.addView(TextView(context).apply {
                text = subtitleText
                textSize = 12.5f
                setTextColor(TEXT_SECONDARY)
                setLineSpacing(0f, 1.15f)
            }.apply {
                setPadding(0, dp(context, 2f), 0, 0)
            })
        }
        row.addView(textCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (trailingBadge != null) {
            val badgeFill = if (highlighted) MINT_PRIMARY else HONEY_BG
            val badgeText = if (highlighted) Color.WHITE else TEXT_GOLD
            row.addView(
                badgeView(context, trailingBadge, badgeFill, badgeText, 12.5f),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = dp(context, 8f)
                }
            )
        }

        parent.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(context, 7f)
        })
        return row
    }
}
