package com.onebitmonochrome.blacksbbox.util

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

/**
 * Material 3 Expressive physics-based spring motion helpers.
 * Uses AndroidX DynamicAnimation for natural overshoot, bouncy taps, and tactile reveals.
 */
object ExpressiveMotion {

    fun springPop(
        view: View,
        downScale: Float = 0.90f,
        haptic: Boolean = true,
        onComplete: (() -> Unit)? = null
    ) {
        if (haptic) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        view.animate().cancel()
        view.animate()
            .scaleX(downScale)
            .scaleY(downScale)
            .setDuration(75L)
            .withEndAction {
                springScaleTo(
                    view = view,
                    target = 1f,
                    damping = SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY,
                    stiffness = SpringForce.STIFFNESS_MEDIUM
                )
                onComplete?.invoke()
            }
            .start()
    }

    fun springScaleTo(
        view: View,
        target: Float,
        damping: Float = SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY,
        stiffness: Float = SpringForce.STIFFNESS_MEDIUM,
        startVelocity: Float = 0f
    ) {
        SpringAnimation(view, DynamicAnimation.SCALE_X, target).apply {
            spring.dampingRatio = damping
            spring.stiffness = stiffness
            if (startVelocity != 0f) setStartVelocity(startVelocity)
            start()
        }
        SpringAnimation(view, DynamicAnimation.SCALE_Y, target).apply {
            spring.dampingRatio = damping
            spring.stiffness = stiffness
            if (startVelocity != 0f) setStartVelocity(startVelocity)
            start()
        }
    }

    fun springOpenFolder(panel: View, scrim: View) {
        panel.scaleX = 0.65f
        panel.scaleY = 0.65f
        panel.alpha = 0f
        panel.animate().alpha(1f).setDuration(180L).start()
        scrim.animate().alpha(1f).setDuration(200L).start()
        springScaleTo(
            view = panel,
            target = 1f,
            damping = 0.62f,
            stiffness = 380f
        )
    }

    fun springSlideY(
        view: View,
        targetY: Float,
        targetAlpha: Float
    ) {
        view.animate().alpha(targetAlpha).setDuration(180L).start()
        SpringAnimation(view, DynamicAnimation.TRANSLATION_Y, targetY).apply {
            spring.dampingRatio = SpringForce.DAMPING_RATIO_LOW_BOUNCY
            spring.stiffness = SpringForce.STIFFNESS_MEDIUM
            start()
        }
    }
}
