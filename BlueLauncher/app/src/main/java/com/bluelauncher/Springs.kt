package com.bluelauncher

import android.view.MotionEvent
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

/** Пружинная реакция на нажатие: иконка «вжимается» и мягко возвращается. */
object Springs {
    fun attachPress(v: View) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> scaleTo(view, 0.86f)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> scaleTo(view, 1f)
            }
            false
        }
    }

    private fun scaleTo(v: View, target: Float) {
        for (prop in arrayOf(DynamicAnimation.SCALE_X, DynamicAnimation.SCALE_Y)) {
            SpringAnimation(v, prop, target).apply {
                spring.setStiffness(SpringForce.STIFFNESS_MEDIUM)
                spring.setDampingRatio(SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY)
                start()
            }
        }
    }
}
