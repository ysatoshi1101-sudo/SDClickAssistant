package com.example.sdclickassistant.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 実行中に表示する、小さなフローティングパネル。
 *
 * 赤い■(停止)、灰色の❚❚(一時停止。一時停止中は緑の▶で、再開)、
 * 現在の周とステップの文字、を並べる。
 * 押し間違いで実行が止まらないよう、タップが効くのはボタンだけ(文字の部分は何も起きない)。
 */
class ExecutionPanelController(context: Context) {

    private val appContext = context.applicationContext
    private val windowManager: WindowManager =
        appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var panelView: View? = null
    private var pauseButtonView: View? = null
    private var loopTextView: TextView? = null
    private var stepTextView: TextView? = null

    // 直近の「周」の表示。一時停止中は「一時停止中」に差し替え、再開したら戻す。
    private var lastLoopText = ""
    private var paused = false

    // ボタン(正方形)の一辺と、ボタンの間隔
    private val buttonSizePx = 48
    private val buttonGapPx = 12

    fun isShowing(): Boolean = panelView != null

    fun show(
        x: Int,
        y: Int,
        onStop: () -> Unit,
        onTogglePause: () -> Unit
    ) {
        if (panelView != null) return

        paused = false
        lastLoopText = ""

        val stopButton = createButton("#F44336", "停止", onStop).apply {
            foreground = PanelIconDrawable(PanelIconDrawable.Kind.STOP)
        }

        val pauseButton = createButton("#757575", "一時停止", onTogglePause).apply {
            foreground = PanelIconDrawable(PanelIconDrawable.Kind.PAUSE)
        }

        val infoColumn = LinearLayout(appContext).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 0, 0, 0)
        }

        val loopView = TextView(appContext).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        }

        val stepView = TextView(appContext).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        }

        infoColumn.addView(loopView)
        infoColumn.addView(stepView)

        // パネル全体にはタップの処理を付けない(押し間違いで停止しないため)。
        val container = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(10, 8, 10, 8)
            setBackgroundColor(Color.parseColor("#CC000000"))
        }
        container.addView(stopButton)
        container.addView(pauseButton)
        container.addView(infoColumn)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }

        windowManager.addView(container, params)
        panelView = container
        pauseButtonView = pauseButton
        loopTextView = loopView
        stepTextView = stepView
    }

    fun updateStatus(loopText: String, stepText: String) {
        lastLoopText = loopText
        refreshLoopText()
        stepTextView?.text = stepText
    }

    /**
     * 一時停止中かどうかを、パネルの見た目に反映する。
     * 一時停止中は、緑の▶(再開)と「一時停止中」の文字にする。
     */
    fun setPaused(value: Boolean) {
        paused = value

        pauseButtonView?.let { button ->
            button.foreground = PanelIconDrawable(
                if (value) PanelIconDrawable.Kind.PLAY else PanelIconDrawable.Kind.PAUSE
            )
            (button.background as? GradientDrawable)?.setColor(
                Color.parseColor(if (value) "#4CAF50" else "#757575")
            )
            button.contentDescription = if (value) "再開" else "一時停止"
        }

        refreshLoopText()
    }

    private fun refreshLoopText() {
        loopTextView?.text = if (paused) "一時停止中" else lastLoopText
    }

    fun hide() {
        panelView?.let {
            windowManager.removeView(it)
            panelView = null
            pauseButtonView = null
            loopTextView = null
            stepTextView = null
        }
    }

    /** 色つきの四角いボタンを作る。タップが効くのは、このボタンだけ。 */
    private fun createButton(
        colorHex: String,
        description: String,
        onClick: () -> Unit
    ): View {
        return View(appContext).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 10f
                setColor(Color.parseColor(colorHex))
            }
            contentDescription = description
            layoutParams = LinearLayout.LayoutParams(
                buttonSizePx,
                buttonSizePx
            ).apply {
                marginEnd = buttonGapPx
            }
            setOnClickListener { onClick() }
        }
    }
}

/**
 * パネルのボタンに表示する、白い図形(■ ❚❚ ▶)。
 * 文字記号は端末のフォントで見た目が変わるため、コードで描画する。
 */
private class PanelIconDrawable(private val kind: Kind) : Drawable() {

    enum class Kind { STOP, PAUSE, PLAY }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val path = Path()

    override fun draw(canvas: Canvas) {
        val left = bounds.left.toFloat()
        val top = bounds.top.toFloat()
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()

        when (kind) {
            Kind.STOP -> {
                canvas.drawRect(
                    left + w * 0.3f, top + h * 0.3f,
                    left + w * 0.7f, top + h * 0.7f,
                    paint
                )
            }

            Kind.PAUSE -> {
                canvas.drawRect(
                    left + w * 0.3f, top + h * 0.25f,
                    left + w * 0.45f, top + h * 0.75f,
                    paint
                )
                canvas.drawRect(
                    left + w * 0.55f, top + h * 0.25f,
                    left + w * 0.7f, top + h * 0.75f,
                    paint
                )
            }

            Kind.PLAY -> {
                path.reset()
                path.moveTo(left + w * 0.35f, top + h * 0.25f)
                path.lineTo(left + w * 0.35f, top + h * 0.75f)
                path.lineTo(left + w * 0.75f, top + h * 0.5f)
                path.close()
                canvas.drawPath(path, paint)
            }
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}