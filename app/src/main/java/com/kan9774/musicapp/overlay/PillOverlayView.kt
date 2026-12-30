package com.kan9774.musicapp.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.LinearInterpolator
import androidx.core.content.res.ResourcesCompat
import com.kan9774.musicapp.R
import kotlin.math.min
import kotlin.math.sin

/**
 * Dibujo y gestos de la píldora. No conoce el reproductor: avisa acciones y el
 * servicio decide qué hacer con el mismo ExoPlayer de siempre.
 */
class PillOverlayView(context: Context) : View(context) {
    interface Listener {
        fun onPillGesture(action: PillAction)
        fun onPillInteraction()
    }

    var listener: Listener? = null

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1B1716")
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#26FFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF5522")
        style = Paint.Style.FILL
    }
    private val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2B2422")
        style = Paint.Style.FILL
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0E0D0D")
        style = Paint.Style.FILL
    }
    private val coverPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F6F1EF")
        textSize = sp(15f)
        typeface = font(R.font.inter_semibold, Typeface.create("sans-serif-medium", Typeface.BOLD))
    }
    private val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#A9A09D")
        textSize = sp(12.5f)
        typeface = font(R.font.inter_regular, Typeface.create("sans-serif", Typeface.NORMAL))
    }

    private var expanded = false
    private var playing = false
    private var title = ""
    private var artist = ""
    private var cover: Bitmap? = null
    private var wavePhase = 0f
    private var waveAnimator: ValueAnimator? = null

    private var downX = 0f
    private var downY = 0f
    private var pressed = false

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val swipeThreshold = dp(24f)

    private fun dp(value: Float): Float = value * density
    private fun sp(value: Float): Float = value * scaledDensity

    private fun font(resId: Int, fallback: Typeface): Typeface =
        runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: fallback

    fun setExpanded(value: Boolean) {
        if (expanded == value) return
        expanded = value
        invalidate()
    }

    fun setPlaying(value: Boolean) {
        if (playing == value) return
        playing = value
        if (value) startWave() else stopWave()
        invalidate()
    }

    fun setTrack(newTitle: String, newArtist: String) {
        if (title == newTitle && artist == newArtist) return
        title = newTitle
        artist = newArtist
        invalidate()
    }

    fun setCover(bitmap: Bitmap?) {
        cover = bitmap
        invalidate()
    }

    private fun startWave() {
        if (waveAnimator != null) return
        waveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 900L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                wavePhase = it.animatedValue as Float
                if (expanded.not() && isAttachedToWindow) invalidate()
            }
            start()
        }
    }

    private fun stopWave() {
        waveAnimator?.cancel()
        waveAnimator = null
        wavePhase = 0f
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (playing) startWave()
    }

    override fun onDetachedFromWindow() {
        stopWave()
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                pressed = true
                invalidate()
                listener?.onPillInteraction()
                return true
            }
            MotionEvent.ACTION_UP -> {
                pressed = false
                invalidate()
                val dx = event.x - downX
                val dy = event.y - downY
                val inButton = expanded && PillLogic.isInPlayButton(
                    x = event.x,
                    y = event.y,
                    viewWidth = width,
                    viewHeight = height,
                    radiusPx = playRadiusPx(),
                    marginPx = playMarginPx()
                )
                val action = PillLogic.classifyGesture(
                    dx = dx,
                    dy = dy,
                    slopPx = touchSlop,
                    swipePx = swipeThreshold,
                    expanded = expanded,
                    tapInPlayButton = inButton
                )
                if (action != PillAction.NONE) {
                    performClick()
                    listener?.onPillGesture(action)
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pressed = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun playRadiusPx(): Float = dp(21f)
    private fun playMarginPx(): Float = dp(14f)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        if (expanded) drawLarge(canvas) else drawSmall(canvas)
    }

    private fun drawSmall(canvas: Canvas) {
        val radius = height / 2f
        val alpha = if (pressed) 220 else 255
        backgroundPaint.alpha = alpha
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, backgroundPaint)
        canvas.drawRoundRect(
            borderPaint.strokeWidth / 2f,
            borderPaint.strokeWidth / 2f,
            width - borderPaint.strokeWidth / 2f,
            height - borderPaint.strokeWidth / 2f,
            radius,
            radius,
            borderPaint
        )

        val barCount = 5
        val spacing = dp(7.5f)
        val barWidth = dp(3.2f)
        val maxHeight = min(height * 0.52f, dp(20f))
        val centerX = width / 2f
        val centerY = height / 2f
        val pausedFractions = floatArrayOf(0.35f, 0.62f, 0.9f, 0.62f, 0.35f)
        accentPaint.alpha = alpha
        for (i in 0 until barCount) {
            val fraction = if (playing) {
                val wave = (sin((wavePhase * Math.PI * 2.0) + i * 0.95) + 1.0) / 2.0
                0.3f + 0.7f * wave.toFloat()
            } else {
                pausedFractions[i]
            }
            val barHeight = maxHeight * fraction
            val cx = centerX + (i - (barCount - 1) / 2f) * spacing
            val left = cx - barWidth / 2f
            val top = centerY - barHeight / 2f
            val right = cx + barWidth / 2f
            val bottom = centerY + barHeight / 2f
            canvas.drawRoundRect(left, top, right, bottom, barWidth / 2f, barWidth / 2f, accentPaint)
        }
        accentPaint.alpha = 255
        backgroundPaint.alpha = 255
    }

    private fun drawLarge(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cardRadius = dp(28f)
        val alpha = if (pressed) 230 else 255
        backgroundPaint.alpha = alpha
        canvas.drawRoundRect(0f, 0f, w, h, cardRadius, cardRadius, backgroundPaint)
        canvas.drawRoundRect(
            borderPaint.strokeWidth / 2f,
            borderPaint.strokeWidth / 2f,
            w - borderPaint.strokeWidth / 2f,
            h - borderPaint.strokeWidth / 2f,
            cardRadius,
            cardRadius,
            borderPaint
        )

        val coverMargin = dp(14f)
        val coverSize = h - dp(28f)
        val coverLeft = coverMargin
        val coverTop = dp(14f)
        val coverRect = RectF(coverLeft, coverTop, coverLeft + coverSize, coverTop + coverSize)
        val coverRadius = dp(17f)
        val clipPath = Path().apply {
            addRoundRect(coverRect, coverRadius, coverRadius, Path.Direction.CW)
        }
        val bmp = cover
        if (bmp != null) {
            canvas.save()
            canvas.clipPath(clipPath)
            val scale = maxOf(coverRect.width() / bmp.width, coverRect.height() / bmp.height)
            val srcW = (coverRect.width() / scale).toInt().coerceIn(1, bmp.width)
            val srcH = (coverRect.height() / scale).toInt().coerceIn(1, bmp.height)
            val srcLeft = ((bmp.width - srcW) / 2).coerceAtLeast(0)
            val srcTop = ((bmp.height - srcH) / 2).coerceAtLeast(0)
            canvas.drawBitmap(
                bmp,
                Rect(srcLeft, srcTop, srcLeft + srcW, srcTop + srcH),
                coverRect,
                coverPaint
            )
            canvas.restore()
        } else {
            canvas.drawRoundRect(coverRect, coverRadius, coverRadius, placeholderPaint)
            drawPlaceholderNote(canvas, coverRect)
        }

        val radius = playRadiusPx()
        val margin = playMarginPx()
        val playCx = w - margin - radius
        val playCy = h / 2f

        val textLeft = coverRect.right + dp(12f)
        val textRight = playCx - radius - dp(10f)
        val maxTextWidth = (textRight - textLeft).coerceAtLeast(dp(20f))
        val titleText = TextUtils.ellipsize(title, titlePaint, maxTextWidth, TextUtils.TruncateAt.END).toString()
        val artistText = TextUtils.ellipsize(artist, artistPaint, maxTextWidth, TextUtils.TruncateAt.END).toString()
        canvas.drawText(titleText, textLeft, h * 0.43f, titlePaint)
        canvas.drawText(artistText, textLeft, h * 0.63f, artistPaint)

        accentPaint.alpha = alpha
        canvas.drawCircle(playCx, playCy, radius, accentPaint)
        accentPaint.alpha = 255
        if (playing) {
            val barW = dp(4.5f)
            val barH = dp(16f)
            val gap = dp(5f)
            val leftBar = playCx - gap / 2f - barW
            val top = playCy - barH / 2f
            val r = dp(1.8f)
            canvas.drawRoundRect(leftBar, top, leftBar + barW, top + barH, r, r, iconPaint)
            canvas.drawRoundRect(leftBar + barW + gap, top, leftBar + barW * 2 + gap, top + barH, r, r, iconPaint)
        } else {
            val path = Path().apply {
                val half = dp(7.5f)
                moveTo(playCx - half * 0.72f, playCy - half)
                lineTo(playCx + half * 0.95f, playCy)
                lineTo(playCx - half * 0.72f, playCy + half)
                close()
            }
            canvas.drawPath(path, iconPaint)
        }
        backgroundPaint.alpha = 255
    }

    private fun drawPlaceholderNote(canvas: Canvas, rect: RectF) {
        val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A9A09D")
            style = Paint.Style.FILL
            alpha = 170
        }
        val cx = rect.centerX()
        val cy = rect.centerY()
        val headR = rect.width() * 0.09f
        val stemW = rect.width() * 0.055f
        canvas.drawCircle(cx - rect.width() * 0.1f, cy + rect.height() * 0.15f, headR, notePaint)
        canvas.drawRoundRect(
            cx - rect.width() * 0.1f + headR * 0.45f,
            cy - rect.height() * 0.22f,
            cx - rect.width() * 0.1f + headR * 0.45f + stemW,
            cy + rect.height() * 0.15f,
            stemW / 2f,
            stemW / 2f,
            notePaint
        )
        val flag = Path().apply {
            moveTo(cx - rect.width() * 0.1f + headR * 0.45f + stemW, cy - rect.height() * 0.22f)
            quadTo(
                cx + rect.width() * 0.22f,
                cy - rect.height() * 0.12f,
                cx + rect.width() * 0.12f,
                cy + rect.height() * 0.04f
            )
            lineTo(cx - rect.width() * 0.1f + headR * 0.45f + stemW, cy - rect.height() * 0.04f)
            close()
        }
        canvas.drawPath(flag, notePaint)
    }
}
