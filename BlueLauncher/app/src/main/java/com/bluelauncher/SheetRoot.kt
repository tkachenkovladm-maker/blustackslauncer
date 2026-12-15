package com.bluelauncher

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

/**
 * Корневой контейнер: главный экран + «шторка» с приложениями.
 * Шторка следует за пальцем, а отпускание/закрытие — на пружине.
 */
class SheetRoot @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private lateinit var home: View
    private lateinit var drawer: View
    private lateinit var list: RecyclerView

    /** 0 = закрыта, 1 = открыта */
    var progress = 0f
        private set

    var onReveal: (() -> Unit)? = null
    var onClosed: (() -> Unit)? = null

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downY = 0f
    private var base = 0f
    private var dragging = false
    private var tracker: VelocityTracker? = null
    private var spring: SpringAnimation? = null

    private val prop = object : FloatPropertyCompat<SheetRoot>("sheet") {
        override fun getValue(o: SheetRoot): Float = o.progress
        override fun setValue(o: SheetRoot, v: Float) = o.setSheet(v)
    }

    fun setup(home: View, drawer: View, list: RecyclerView) {
        this.home = home
        this.drawer = drawer
        this.list = list
        drawer.visibility = GONE
    }

    private fun setSheet(v: Float) {
        val p = v.coerceIn(0f, 1f)
        val wasClosed = progress <= 0f
        progress = p
        if (p > 0f && drawer.visibility != VISIBLE) {
            drawer.visibility = VISIBLE
            onReveal?.invoke()
        }
        drawer.translationY = (1f - p) * height
        drawer.alpha = (p * 2f).coerceAtMost(1f)
        home.alpha = 1f - (p / 0.6f).coerceAtMost(1f)
        val s = 1f - 0.08f * p
        home.scaleX = s
        home.scaleY = s
        if (p <= 0f) {
            drawer.visibility = GONE
            if (!wasClosed) onClosed?.invoke()
        }
    }

    fun settle(open: Boolean, velocity: Float = 0f) {
        spring?.cancel()
        if (!open && progress <= 0f) return
        val s = SpringAnimation(this, prop)
        s.setSpring(
            SpringForce(if (open) 1f else 0f)
                .setStiffness(380f)
                .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY)
        )
        s.setStartVelocity(velocity)
        s.setMinimumVisibleChange(1f / 500f)
        s.start()
        spring = s
    }

    private fun startTrack(e: MotionEvent) {
        downY = e.y
        base = progress
        dragging = false
        tracker?.recycle()
        tracker = VelocityTracker.obtain().also { it.addMovement(e) }
    }

    private fun canStartDrag(dy: Float): Boolean {
        if (abs(dy) < slop) return false
        return if (progress < 0.5f) dy < 0 else dy > 0 && !list.canScrollVertically(-1)
    }

    private fun beginDrag(e: MotionEvent) {
        dragging = true
        spring?.cancel()
        base = progress
        downY = e.y
    }

    private fun endDrag(e: MotionEvent) {
        val t = tracker ?: return
        t.addMovement(e)
        t.computeCurrentVelocity(1000)
        val vy = t.yVelocity
        t.recycle()
        tracker = null
        if (dragging) {
            dragging = false
            val open = if (abs(vy) > 700f) vy < 0 else progress > 0.5f
            settle(open, -vy / height)
        }
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> startTrack(e)
            MotionEvent.ACTION_MOVE -> {
                tracker?.addMovement(e)
                if (!dragging && canStartDrag(e.y - downY)) beginDrag(e)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                tracker?.recycle()
                tracker = null
            }
        }
        return dragging
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> startTrack(e)
            MotionEvent.ACTION_MOVE -> {
                tracker?.addMovement(e)
                if (!dragging && canStartDrag(e.y - downY)) beginDrag(e)
                if (dragging) setSheet(base - (e.y - downY) / height)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> endDrag(e)
        }
        return true
    }
}
