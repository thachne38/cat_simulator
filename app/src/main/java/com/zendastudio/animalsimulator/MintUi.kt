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
import android.text.TextUtils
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

    fun popupDrawable(context: Context, radiusDp: Float = 22f): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xFFF7FEFC.toInt(), 0xFFE6F7F2.toInt())
        ).apply {
            cornerRadius = dp(context, radiusDp).toFloat()
            setStroke(dp(context, 2f), Color.WHITE)
        }

    fun cardDrawable(
        context: Context,
        fillColor: Int = CARD_WHITE,
        strokeColor: Int = 0xFFD2ECE5.toInt(),
        radiusDp: Float = 14f,
        strokeDp: Float = 1.2f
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
        radiusDp: Float = 14f,
        textSizeSp: Float = 13f,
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
                cardDrawable(context, 0xFFD9EAE5.toInt(), 0xFFC5DDD6.toInt(), radiusDp, 1f)
            )
            addState(
                intArrayOf(),
                cardDrawable(context, fillColor, Color.WHITE, radiusDp, 1.3f)
            )
        }
        background = RippleDrawable(ColorStateList.valueOf(0x2814423A), bgStates, null)
        minWidth = 0
        minimumWidth = 0
        minHeight = dp(context, 38f)
        minimumHeight = dp(context, 38f)
        setPadding(dp(context, 13f), dp(context, 7f), dp(context, 13f), dp(context, 8f))
        setOnClickListener { onClick() }
    }

    fun badgeView(
        context: Context,
        textValue: String,
        fillColor: Int = HONEY_BG,
        textColor: Int = TEXT_GOLD,
        textSizeSp: Float = 11.8f
    ): TextView = TextView(context).apply {
        text = textValue
        textSize = textSizeSp
        setTypeface(null, Typeface.BOLD)
        setTextColor(textColor)
        gravity = Gravity.CENTER
        background = cardDrawable(context, fillColor, Color.WHITE, 12f, 1.2f)
        setPadding(dp(context, 9f), dp(context, 4f), dp(context, 9f), dp(context, 4f))
    }

    fun infoBox(context: Context, content: String, textSizeSp: Float = 12.5f): TextView =
        TextView(context).apply {
            text = content
            textSize = textSizeSp
            setTextColor(TEXT_SECONDARY)
            setLineSpacing(0f, 1.24f)
            background = cardDrawable(context, 0xFFF2FBF8.toInt(), 0xFFD3ECE5.toInt(), 13f, 1f)
            setPadding(dp(context, 12f), dp(context, 9f), dp(context, 12f), dp(context, 9f))
        }

    fun sectionLabel(context: Context, title: String): TextView =
        TextView(context).apply {
            text = title
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(TEXT_PRIMARY)
            setPadding(dp(context, 2f), dp(context, 10f), dp(context, 2f), dp(context, 4f))
        }

    fun addScrollableBody(card: LinearLayout, body: LinearLayout): ScrollView {
        val scroll = ScrollView(card.context).apply {
            clipChildren = true
            clipToPadding = true
            isVerticalScrollBarEnabled = false
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(context, 18f))
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(body, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        card.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return scroll
    }

    class MintDialogHandle(
        val dialog: Dialog,
        val body: LinearLayout,
        val footer: LinearLayout,
        val titleView: TextView,
        val badgeView: TextView,
        val scrollView: ScrollView
    ) {
        private val dismissListeners = mutableListOf<() -> Unit>()

        init {
            dialog.setOnDismissListener {
                val snapshot = dismissListeners.toList()
                dismissListeners.clear()
                snapshot.forEach { it() }
            }
        }

        fun setTitle(title: String) {
            titleView.text = title
        }

        fun setBadge(badge: String?) {
            if (badge.isNullOrBlank()) {
                badgeView.visibility = View.GONE
            } else {
                badgeView.text = badge
                badgeView.visibility = View.VISIBLE
            }
        }

        fun renderInPlace(
            preserveScroll: Boolean = true,
            render: (body: LinearLayout, footer: LinearLayout) -> Unit
        ) {
            val savedY = if (preserveScroll) scrollView.scrollY else 0
            body.removeAllViews()
            footer.removeAllViews()
            footer.visibility = View.GONE
            render(body, footer)
            scrollView.post {
                scrollView.scrollTo(0, if (preserveScroll) savedY else 0)
            }
        }

        fun addOnDismissListener(listener: () -> Unit) {
            dismissListeners.add(listener)
        }

        fun show() {
            if (!dialog.isShowing) {
                dialog.show()
            }
        }

        fun dismiss() {
            if (dialog.isShowing) dialog.dismiss()
        }
    }

    /**
     * Persistent in-place Mint overlay sheet host for full-screen Canvas scenes (FarmScreen, ParkScreen).
     * Mounts the dimmed backdrop & rounded Mint card ONCE and updates title, badge, navigation button,
     * and scrollable body IN-PLACE without closing/reopening or flickering.
     */
    class MintOverlaySheetHost(
        private val hostContainer: FrameLayout
    ) {
        private var shade: FrameLayout? = null
        private var card: MaxWidthCardLayout? = null
        private var titleView: TextView? = null
        private var badgeView: TextView? = null
        private var headerBtn: Button? = null
        private var scrollView: ScrollView? = null
        private var bodyContainer: LinearLayout? = null

        private var onHeaderClickAction: () -> Unit = {}
        private var onBackdropClickAction: () -> Unit = {}

        val isShowing: Boolean
            get() = shade != null

        private class MaxWidthCardLayout(
            context: Context,
            var maxWidthPx: Int
        ) : LinearLayout(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val width = min(MeasureSpec.getSize(widthMeasureSpec), maxWidthPx)
                super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightMeasureSpec)
            }
        }

        fun showOrUpdate(
            title: String,
            badge: String? = null,
            maxWidthDp: Float = 460f,
            showBack: Boolean = false,
            preserveScroll: Boolean = true,
            onHeaderAction: () -> Unit,
            onBackdropClick: () -> Unit,
            renderBody: (LinearLayout) -> Unit
        ) {
            val context = hostContainer.context
            onHeaderClickAction = onHeaderAction
            onBackdropClickAction = onBackdropClick

            val wasShowing = isShowing
            val targetMaxW = dp(context, maxWidthDp)

            if (!wasShowing) {
                val newShade = FrameLayout(context).apply {
                    setBackgroundColor(0x740F2C27)
                    setPadding(dp(context, 12f), dp(context, 12f), dp(context, 12f), dp(context, 12f))
                    setOnClickListener { onBackdropClickAction() }
                }
                val newCard = MaxWidthCardLayout(context, targetMaxW).apply {
                    orientation = LinearLayout.VERTICAL
                    isClickable = true
                    elevation = dp(context, 12f).toFloat()
                    setPadding(dp(context, 16f), dp(context, 12f), dp(context, 16f), dp(context, 14f))
                    background = popupDrawable(context, 24f)
                    clipToOutline = true
                }

                val heading = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
                val tvTitle = TextView(context).apply {
                    textSize = 17f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(TEXT_PRIMARY)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
                heading.addView(tvTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

                val tvBadge = badgeView(context, "").apply {
                    visibility = View.GONE
                }
                heading.addView(tvBadge, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(context, 8f) })

                val btnAction = pillButton(context, "✕", MINT_SECONDARY, TEXT_PRIMARY, radiusDp = 13f, textSizeSp = 13f) {
                    onHeaderClickAction()
                }.apply {
                    setPadding(0, 0, 0, 0)
                    minHeight = dp(context, 34f)
                    minimumHeight = dp(context, 34f)
                }
                heading.addView(btnAction, LinearLayout.LayoutParams(dp(context, 36f), dp(context, 36f)))
                newCard.addView(heading)

                newCard.addView(
                    View(context).apply { setBackgroundColor(0x88CBE8DF.toInt()) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 1.5f)).apply {
                        topMargin = dp(context, 8f)
                        bottomMargin = dp(context, 8f)
                    }
                )

                val rows = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(context, 1f), dp(context, 2f), dp(context, 1f), dp(context, 8f))
                }
                val sv = addScrollableBody(newCard, rows)
                newShade.addView(
                    newCard,
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
                )
                hostContainer.addView(
                    newShade,
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                )

                shade = newShade
                card = newCard
                titleView = tvTitle
                badgeView = tvBadge
                headerBtn = btnAction
                scrollView = sv
                bodyContainer = rows

                newCard.alpha = 0f
                newCard.scaleX = 0.92f
                newCard.scaleY = 0.92f
                newCard.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(155L).start()
            } else {
                card?.let { existingCard ->
                    if (existingCard.maxWidthPx != targetMaxW) {
                        existingCard.maxWidthPx = targetMaxW
                        existingCard.requestLayout()
                    }
                }
            }

            titleView?.text = title
            badgeView?.let { bv ->
                if (badge.isNullOrBlank()) {
                    bv.visibility = View.GONE
                } else {
                    bv.text = badge
                    bv.visibility = View.VISIBLE
                }
            }
            headerBtn?.apply {
                text = if (showBack) "❮" else "✕"
                contentDescription = if (showBack) "Quay lại" else "Đóng"
            }

            val sv = scrollView ?: return
            val rows = bodyContainer ?: return
            val savedY = if (wasShowing && preserveScroll) sv.scrollY else 0
            rows.removeAllViews()
            renderBody(rows)
            sv.post {
                sv.scrollTo(0, savedY)
            }
        }

        fun dismiss() {
            shade?.let { hostContainer.removeView(it) }
            shade = null
            card = null
            titleView = null
            badgeView = null
            headerBtn = null
            scrollView = null
            bodyContainer = null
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

        val root = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
            setPadding(dp(context, 10f), dp(context, 12f), dp(context, 10f), dp(context, 12f))
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = popupDrawable(context, 22f)
            clipToOutline = true
            elevation = dp(context, 10f).toFloat()
            setPadding(dp(context, 16f), dp(context, 12f), dp(context, 16f), dp(context, 14f))
        }

        // Header Row
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvTitle = TextView(context).apply {
            text = title
            textSize = 16.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        header.addView(tvTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val tvBadge = badgeView(context, subtitleBadge.orEmpty()).apply {
            visibility = if (subtitleBadge.isNullOrBlank()) View.GONE else View.VISIBLE
        }
        header.addView(
            tvBadge,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = if (cancelable) dp(context, 6f) else 0 }
        )

        if (cancelable) {
            val closeBtn = TextView(context).apply {
                text = "✕"
                contentDescription = "Đóng"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(TEXT_PRIMARY)
                gravity = Gravity.CENTER
                background = cardDrawable(context, MINT_SECONDARY, Color.WHITE, 16f, 1.2f)
                setOnClickListener {
                    onClose?.invoke()
                    dialog.dismiss()
                }
            }
            header.addView(closeBtn, LinearLayout.LayoutParams(dp(context, 32f), dp(context, 32f)))
        }
        card.addView(header)

        // Subtle divider line
        val divider = View(context).apply {
            setBackgroundColor(0x88CBE8DF.toInt())
        }
        card.addView(divider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 1f)).apply {
            topMargin = dp(context, 8f)
            bottomMargin = dp(context, 8f)
        })

        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 2f), dp(context, 2f), dp(context, 2f), dp(context, 8f))
        }
        val scrollView = addScrollableBody(card, body)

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

        return MintDialogHandle(dialog, body, footer, tvTitle, tvBadge, scrollView)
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
            val fill = if (highlighted) CARD_READY else Color.WHITE
            val stroke = if (highlighted) MINT_PRIMARY else 0xFFD5ECE6.toInt()
            background = cardDrawable(context, fill, stroke, 14f, if (highlighted) 1.6f else 1f)
            setPadding(dp(context, 10f), dp(context, 9f), dp(context, 10f), dp(context, 9f))
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }
        }

        val iconBadge = TextView(context).apply {
            text = iconText
            textSize = 18f
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = cardDrawable(context, 0xFFEBF9F5.toInt(), 0xFFD5ECE6.toInt(), 11f, 1f)
        }
        row.addView(iconBadge, LinearLayout.LayoutParams(dp(context, 38f), dp(context, 38f)).apply {
            marginEnd = dp(context, 10f)
        })

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        textCol.addView(TextView(context).apply {
            text = titleText
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(TEXT_PRIMARY)
        })
        if (!subtitleText.isNullOrBlank()) {
            textCol.addView(TextView(context).apply {
                text = subtitleText
                textSize = 11.8f
                setTextColor(TEXT_SECONDARY)
                setLineSpacing(0f, 1.16f)
            }.apply {
                setPadding(0, dp(context, 2f), 0, 0)
            })
        }
        row.addView(textCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (trailingBadge != null) {
            val badgeFill = if (highlighted) MINT_PRIMARY else HONEY_BG
            val badgeText = if (highlighted) Color.WHITE else TEXT_GOLD
            row.addView(
                badgeView(context, trailingBadge, badgeFill, badgeText, 11.5f),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = dp(context, 8f)
                }
            )
        }

        parent.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(context, 6f)
        })
        return row
    }
}
