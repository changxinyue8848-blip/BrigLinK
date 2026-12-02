package com.bubblelens.app.floating

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.ImageView
import androidx.core.content.ContextCompat
import com.bubblelens.app.R
import com.bubblelens.app.icon.IconManager
import com.bubblelens.app.model.TranslatedBubble
import com.bubblelens.app.theme.ThemeManager
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@SuppressLint("ClickableViewAccessibility", "InflateParams")
class FloatingUi(
    private val context: Context,
    private val onCapture: () -> Unit,
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val inflater = LayoutInflater.from(context)

    /** 悬浮球尺寸取自当前主题，装主题扩展后立即生效。 */
    private val bubbleSize = dp(ThemeManager.tokens.bubbleSizeDp)

    private val bubbleView: View = inflater.inflate(R.layout.overlay_bubble, null)
    private val bubbleIcon: ImageView = bubbleView.findViewById(R.id.bubbleIcon)
    private val bubbleParams = overlayParams(
        width = bubbleSize,
        height = bubbleSize,
        gravity = Gravity.TOP or Gravity.START,
    ).apply {
        x = screenWidth() - bubbleSize - dp(16)
        y = (screenHeight() * 0.34f).roundToInt()
    }

    private var cardView: View? = null
    private var cardParams: WindowManager.LayoutParams? = null
    private var collapsed = false
    private var disposed = false

    fun showBubble() {
        if (disposed || bubbleView.parent != null) return
        bindBubbleIcon(pressed = false)
        windowManager.addView(bubbleView, bubbleParams)
        bubbleView.setOnTouchListener(BubbleTouchListener())
    }

    fun showLoading() {
        val card = ensureCard() ?: return
        collapsed = false
        bindCollapseState()
        card.findViewById<ProgressBar>(R.id.cardProgress)?.visibility = View.VISIBLE
        card.findViewById<TextView>(R.id.cardStatus)?.apply {
            text = context.getString(R.string.overlay_capturing)
            visibility = View.VISIBLE
        }
        card.findViewById<LinearLayout>(R.id.segmentContainer)?.removeAllViews()
    }

    fun showError(message: String) {
        val card = ensureCard() ?: return
        card.findViewById<ProgressBar>(R.id.cardProgress)?.visibility = View.GONE
        card.findViewById<TextView>(R.id.cardStatus)?.apply {
            text = message
            visibility = View.VISIBLE
        }
        card.findViewById<LinearLayout>(R.id.segmentContainer)?.removeAllViews()
    }

    fun updateStatus(message: String) {
        val card = ensureCard() ?: return
        card.findViewById<ProgressBar>(R.id.cardProgress)?.visibility = View.VISIBLE
        card.findViewById<TextView>(R.id.cardStatus)?.apply {
            text = message
            visibility = View.VISIBLE
        }
    }

    fun showResult(
        bubbles: List<TranslatedBubble>,
        recognizerName: String,
        sourceLabel: String,
        targetLabel: String,
        engineLabel: String,
    ) {
        val card = ensureCard() ?: return
        card.findViewById<ProgressBar>(R.id.cardProgress)?.visibility = View.GONE
        card.findViewById<TextView>(R.id.cardEngine)?.text = engineLabel
        val status = card.findViewById<TextView>(R.id.cardStatus)
        status.text = context.getString(
            R.string.result_meta,
            sourceLabel,
            targetLabel,
            recognizerName,
        )
        status.visibility = View.VISIBLE

        val container = card.findViewById<LinearLayout>(R.id.segmentContainer)
        container.removeAllViews()
        if (bubbles.isEmpty()) {
            status.text = context.getString(R.string.overlay_empty)
            return
        }

        bubbles.forEach { bubble ->
            val item = inflater.inflate(R.layout.item_translation_bubble, container, false)
            item.findViewById<TextView>(R.id.bubbleLabel).text =
                context.getString(R.string.bubble_label, bubble.index)
            item.findViewById<TextView>(R.id.sourceText).text = bubble.sourceText
            val lines = item.findViewById<LinearLayout>(R.id.translatedLines)
            lines.removeAllViews()
            val flattened = bubble.paragraphs.flatten()
            flattened.forEachIndexed { index, sentence ->
                lines.addView(
                    TextView(context).apply {
                        text = sentence.translation
                        setTextColor(ThemeManager.tokens.overlayInk)
                        textSize = 16f
                        setLineSpacing(dp(4).toFloat(), 1f)
                        setTextIsSelectable(true)
                        if (index > 0) {
                            setPadding(0, dp(if (sentence.startsParagraph) 14 else 8), 0, 0)
                        }
                    },
                )
            }
            container.addView(item)
        }
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        dismissCard()
        runCatching { windowManager.removeView(bubbleView) }
    }

    private fun ensureCard(): View? {
        if (disposed) return null
        cardView?.let { existing ->
            if (existing.isAttachedToWindow) return existing
            runCatching { windowManager.removeView(existing) }
            cardView = null
            cardParams = null
        }
        val view = inflater.inflate(R.layout.overlay_result_card, null)
        val width = min(screenWidth() - dp(24), dp(560))
        val params = overlayParams(
            width = width,
            height = WindowManager.LayoutParams.WRAP_CONTENT,
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL,
        ).apply {
            y = dp(42)
        }
        windowManager.addView(view, params)
        cardView = view
        cardParams = params

        val scroll = view.findViewById<ScrollView>(R.id.cardScroll)
        scroll.layoutParams = (scroll.layoutParams as ViewGroup.MarginLayoutParams).apply {
            height = max(dp(180), (screenHeight() * 0.42f).roundToInt())
        }
        view.findViewById<View>(R.id.cardClose).setOnClickListener {
            dismissCard()
        }
        view.findViewById<View>(R.id.cardCollapse).setOnClickListener {
            collapsed = !collapsed
            bindCollapseState()
        }
        view.findViewById<View>(R.id.cardDragHandle).setOnTouchListener(CardDragListener())
        return view
    }

    private fun dismissCard() {
        val view = cardView ?: return
        cardView = null
        cardParams = null
        runCatching { windowManager.removeView(view) }
    }

    private fun bindCollapseState() {
        val card = cardView ?: return
        card.findViewById<View>(R.id.cardBody)?.visibility = if (collapsed) View.GONE else View.VISIBLE
        card.findViewById<TextView>(R.id.cardCollapse)?.text = context.getString(
            if (collapsed) R.string.overlay_expand else R.string.overlay_collapse,
        )
    }

    private fun bindBubbleIcon(pressed: Boolean) {
        bubbleIcon.setImageDrawable(IconManager.bubble(context, pressed)?.mutate())
    }

    private fun overlayParams(width: Int, height: Int, gravity: Int) =
        WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            this.gravity = gravity
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

    private inner class BubbleTouchListener : View.OnTouchListener {
        private var initialX = 0
        private var initialY = 0
        private var touchX = 0f
        private var touchY = 0f
        private var moved = false
        private val slop = ViewConfiguration.get(context).scaledTouchSlop

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = bubbleParams.x
                    initialY = bubbleParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    view.isPressed = true
                    bindBubbleIcon(pressed = true)
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchX
                    val dy = event.rawY - touchY
                    if (abs(dx) > slop || abs(dy) > slop) moved = true
                    bubbleParams.x = (initialX + dx).roundToInt()
                        .coerceIn(0, max(0, screenWidth() - bubbleSize))
                    bubbleParams.y = (initialY + dy).roundToInt()
                        .coerceIn(0, max(0, screenHeight() - bubbleSize))
                    runCatching { windowManager.updateViewLayout(bubbleView, bubbleParams) }
                    return true
                }

                MotionEvent.ACTION_UP -> {
                    view.isPressed = false
                    bindBubbleIcon(pressed = false)
                    if (!moved) onCapture()
                    // Keep the bubble fully on screen after a drag.
                    bubbleParams.x = bubbleParams.x.coerceIn(0, max(0, screenWidth() - bubbleSize))
                    bubbleParams.y = bubbleParams.y.coerceIn(0, max(0, screenHeight() - bubbleSize))
                    runCatching { windowManager.updateViewLayout(bubbleView, bubbleParams) }
                    return true
                }

                MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false
                    bindBubbleIcon(pressed = false)
                    return true
                }
            }
            return false
        }
    }

    private inner class CardDragListener : View.OnTouchListener {
        private var initialX = 0
        private var initialY = 0
        private var touchX = 0f
        private var touchY = 0f

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            val params = cardParams ?: return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    params.x = (initialX + event.rawX - touchX).roundToInt()
                        .coerceIn(-screenWidth() / 3, screenWidth() / 3)
                    params.y = (initialY + event.rawY - touchY).roundToInt()
                        .coerceIn(0, screenHeight() / 2)
                    cardView?.let { runCatching { windowManager.updateViewLayout(it, params) } }
                    return true
                }
            }
            return true
        }
    }

    private fun screenWidth(): Int = context.resources.displayMetrics.widthPixels
    private fun screenHeight(): Int = context.resources.displayMetrics.heightPixels
    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).roundToInt()
}
