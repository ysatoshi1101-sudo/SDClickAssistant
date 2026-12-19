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
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 実行中に表示する、小さなフローティングパネル。
 *
 * 左半分が「停止」、右半分が「一時停止(一時停止中は再開)」のタッチ領域。
 * 真ん中に、現在の周とステップの文字を置く(文字の上のタップも、左右の領域に届く)。
 * 左右の見分けがつくよう、領域ごとに色を変え、中央に区切り線を引く。
 */
class ExecutionPanelController(context: Context) {

    private val appContext = context.applicationContext
    private val windowManager: WindowManager =
        appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var panelView: View? = null
    private var pauseZoneView: View? = null
    private var pauseIconView: View? = null
    private var loopTextView: TextView? = null
    private var stepTextView: TextView? = null

    // 直近の「周」の表示。一時停止中は「一時停止中」に差し替え、再開したら戻す。
    private var lastLoopText = ""
    private var paused = false

    companion object {
        // パネルの大きさと、アイコンボタンの大きさ(px)
        private const val PANEL_WIDTH_PX = 440
        private const val PANEL_HEIGHT_PX = 112
        private const val ICON_SIZE_PX = 88
        private const val ICON_MARGIN_PX = 12

        // 左右のタッチ領域の背景色
        private const val STOP_ZONE_COLOR = "#44F44336"
        private const val PAUSE_ZONE_COLOR = "#33FFFFFF"
        private const val PAUSE_ZONE_ACTIVE_COLOR = "#554CAF50"

        // アイコンボタンの色
        private const val STOP_ICON_COLOR = "#F44336"
        private const val PAUSE_ICON_COLOR = "#757575"
        private const val RESUME_ICON_COLOR = "#4CAF50"
    }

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

        val stopIcon = createIcon(STOP_ICON_COLOR, PanelIconDrawable.Kind.STOP)
        val pauseIcon = createIcon(PAUSE_ICON_COLOR, PanelIconDrawable.Kind.PAUSE)

        // 左半分：停止
        val stopZone = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor(STOP_ZONE_COLOR))
            contentDescription = "停止"
            isClickable = true
            setOnClickListener { onStop() }
            addView(
                stopIcon,
                LinearLayout.LayoutParams(ICON_SIZE_PX, ICON_SIZE_PX).apply {
                    marginStart = ICON_MARGIN_PX
                }
            )
        }

        // 右半分：一時停止／再開
        val pauseZone = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor(PAUSE_ZONE_COLOR))
            contentDescription = "一時停止"
            isClickable = true
            setOnClickListener { onTogglePause() }
            addView(
                pauseIcon,
                LinearLayout.LayoutParams(ICON_SIZE_PX, ICON_SIZE_PX).apply {
                    marginEnd = ICON_MARGIN_PX
                }
            )
        }

        // 左右の領域を、同じ幅で並べる
        val zones = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(
                stopZone,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            )
            addView(
                pauseZone,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            )
        }

        // 中央の区切り線(タップは受けない)
        val divider = View(appContext).apply {
            setBackgroundColor(Color.parseColor("#66FFFFFF"))
        }

        // 中央の文字。タップは受けない(押された位置の、左右の領域へ届く)
        val loopView = TextView(appContext).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            gravity = Gravity.CENTER
        }

        val stepView = TextView(appContext).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            gravity = Gravity.CENTER
        }

        val infoColumn = LinearLayout(appContext).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(loopView)
            addView(stepView)
        }

        val root = FrameLayout(appContext).apply {
            setBackgroundColor(Color.parseColor("#CC000000"))
            addView(
                zones,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            addView(
                divider,
                FrameLayout.LayoutParams(2, FrameLayout.LayoutParams.MATCH_PARENT)
                    .apply { gravity = Gravity.CENTER_HORIZONTAL }
            )
            addView(
                infoColumn,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply { gravity = Gravity.CENTER }
            )
        }

        val params = WindowManager.LayoutParams(
            PANEL_WIDTH_PX,
            PANEL_HEIGHT_PX,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }

        windowManager.addView(root, params)
        panelView = root
        pauseZoneView = pauseZone
        pauseIconView = pauseIcon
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

        pauseIconView?.let { icon ->
            icon.foreground = PanelIconDrawable(
                if (value) PanelIconDrawable.Kind.PLAY else PanelIconDrawable.Kind.PAUSE
            )
            (icon.background as? GradientDrawable)?.setColor(
                Color.parseColor(if (value) RESUME_ICON_COLOR else PAUSE_ICON_COLOR)
            )
        }

        pauseZoneView?.let { zone ->
            zone.setBackgroundColor(
                Color.parseColor(if (value) PAUSE_ZONE_ACTIVE_COLOR else PAUSE_ZONE_COLOR)
            )
            zone.contentDescription = if (value) "再開" else "一時停止"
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
            pauseZoneView = null
            pauseIconView = null
            loopTextView = null
            stepTextView = null
        }
    }

    /** 色つきの四角いアイコン(タップは受けない。押された位置の領域へ届く)。 */
    private fun createIcon(colorHex: String, kind: PanelIconDrawable.Kind): View {
        return View(appContext).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 14f
                setColor(Color.parseColor(colorHex))
            }
            foreground = PanelIconDrawable(kind)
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
                    left + w * 0.28f, top + h * 0.28f,
                    left + w * 0.72f, top + h * 0.72f,
                    paint
                )
            }

            Kind.PAUSE -> {
                canvas.drawRect(
                    left + w * 0.28f, top + h * 0.22f,
                    left + w * 0.44f, top + h * 0.78f,
                    paint
                )
                canvas.drawRect(
                    left + w * 0.56f, top + h * 0.22f,
                    left + w * 0.72f, top + h * 0.78f,
                    paint
                )
            }

            Kind.PLAY -> {
                path.reset()
                path.moveTo(left + w * 0.34f, top + h * 0.22f)
                path.lineTo(left + w * 0.34f, top + h * 0.78f)
                path.lineTo(left + w * 0.78f, top + h * 0.5f)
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