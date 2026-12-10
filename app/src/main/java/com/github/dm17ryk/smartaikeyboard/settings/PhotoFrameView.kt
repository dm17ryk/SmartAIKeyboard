package com.github.dm17ryk.smartaikeyboard.settings

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle
import com.github.dm17ryk.smartaikeyboard.ui.theme.PhotoEffects
import kotlin.math.roundToInt

/**
 * The user's whole photo with the part behind the keyboard framed (#163): drag the frame to move it,
 * pinch to zoom. [onChange] gets the new zoom and centre (in percent) when the fingers lift, so the
 * keyboard is redrawn once per gesture, not on every move.
 */
@SuppressLint("ViewConstructor")
internal class PhotoFrameView(
    context: Context,
    private val photo: Bitmap,
    /** Width over height of the keyboard the frame stands for. */
    private val aspect: Float,
    private var zoomPct: Int,
    private var xPct: Int,
    private var yPct: Int,
    private val onChange: (zoomPct: Int, xPct: Int, yPct: Int) -> Unit,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val image = RectF()
    private val frame = RectF()
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val shade = Paint().apply { color = 0x99000000.toInt() }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = 0xFFFFFFFF.toInt()
    }
    private val outside = Path()
    private var lastX = 0f
    private var lastY = 0f

    private val pinch = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        private var zoom = 100f

        override fun onScaleBegin(d: ScaleGestureDetector): Boolean {
            zoom = zoomPct.toFloat()
            return true
        }

        override fun onScale(d: ScaleGestureDetector): Boolean {
            // Fingers apart show less of the photo, bigger; kept in a float so slow pinches add up.
            val range = KeyboardStyle.PHOTO_ZOOM_RANGE
            zoom = (zoom * d.scaleFactor).coerceIn(range.first.toFloat(), range.last.toFloat())
            zoomPct = zoom.roundToInt()
            invalidate()
            return true
        }
    })

    init {
        contentDescription = "Drag to move the photo behind the keys, pinch to zoom"
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (w * photo.height / photo.width.toFloat()).toInt().coerceAtMost((MAX_HEIGHT_DP * density).toInt())
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        // The whole photo, fitted and centred.
        val scale = minOf(width / photo.width.toFloat(), height / photo.height.toFloat())
        val iw = photo.width * scale
        val ih = photo.height * scale
        image.set((width - iw) / 2, (height - ih) / 2, (width + iw) / 2, (height + ih) / 2)
        canvas.drawBitmap(photo, null, image, bitmapPaint)
        // The part behind the keyboard, as the keyboard draws it.
        val c = PhotoEffects.crop(photo.width, photo.height, (aspect * 1000).toInt(), 1000, zoomPct, xPct, yPct)
        frame.set(image.left + c[0] * scale, image.top + c[1] * scale,
            image.left + (c[0] + c[2]) * scale, image.top + (c[1] + c[3]) * scale)
        outside.reset()
        outside.fillType = Path.FillType.EVEN_ODD
        outside.addRect(image, Path.Direction.CW)
        outside.addRect(frame, Path.Direction.CW)
        canvas.drawPath(outside, shade)
        canvas.drawRect(frame, edge)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        pinch.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true) // the page must not scroll while the frame moves
                lastX = e.x; lastY = e.y
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                lastX = e.x; lastY = e.y
            }
            MotionEvent.ACTION_POINTER_UP -> {
                // The drag goes on from a finger that stays down, not from the one being lifted.
                val keep = FrameGesture.keptPointer(e.actionIndex)
                lastX = e.getX(keep); lastY = e.getY(keep)
            }
            MotionEvent.ACTION_MOVE -> if (!pinch.isInProgress && e.pointerCount == 1 && image.width() > 0) {
                // Moves only as far as the photo reaches, so dragging back responds at once.
                val c = PhotoEffects.crop(photo.width, photo.height, (aspect * 1000).toInt(), 1000, zoomPct, xPct, yPct)
                val nx = step(xPct, (e.x - lastX) / image.width() * 100, c[2] * 50f / photo.width)
                val ny = step(yPct, (e.y - lastY) / image.height() * 100, c[3] * 50f / photo.height)
                // Whole percents: the finger's travel adds up until it makes a full step.
                if (nx != xPct) { xPct = nx; lastX = e.x }
                if (ny != yPct) { yPct = ny; lastY = e.y }
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                onChange(zoomPct, xPct, yPct)
            }
        }
        return true
    }

    /**
     * The centre [pct] moved by [delta] percent, kept where the frame still fits in the photo
     * ([half] is half the frame, in percent of the photo).
     */
    private fun step(pct: Int, delta: Float, half: Float): Int {
        val lo = half.coerceAtMost(50f)
        return (pct.toFloat().coerceIn(lo, 100 - lo) + delta).coerceIn(lo, 100 - lo).roundToInt()
    }

    /** Follows the style when it changes elsewhere (a new photo is framed whole again). */
    fun show(zoom: Int, x: Int, y: Int) {
        if (zoom == zoomPct && x == xPct && y == yPct) return
        zoomPct = zoom; xPct = x; yPct = y
        invalidate()
    }

    private companion object {
        const val MAX_HEIGHT_DP = 260
    }
}

/** The touch rules of [PhotoFrameView] that need no Android view, so they can be tested on the JVM. */
internal object FrameGesture {
    /**
     * The pointer index the drag goes on from when the pointer at [liftedIndex] goes up: the first
     * other finger. Taking index 0 when that finger is the one lifting would make the next one-finger
     * move jump by the distance between the two fingers.
     */
    fun keptPointer(liftedIndex: Int): Int = if (liftedIndex == 0) 1 else 0
}
