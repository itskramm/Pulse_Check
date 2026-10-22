package com.example.pulsecheck

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator

/**
 * Central animation helper for all PulseCheck screens.
 *
 * Usage:
 *   AnimationHelper.enterScreen(rootView)          — staggered children slide up on screen enter
 *   AnimationHelper.animateButton(btn)             — press + release scale on any clickable
 *   AnimationHelper.fadeIn(view) / fadeOut(view)   — simple alpha transitions
 *   AnimationHelper.scaleIn(view)                  — card/modal pop-in
 *   AnimationHelper.slideUpFadeIn(view, delay)     — single view slide up with delay
 *   AnimationHelper.pulse(view)                    — attention-grabbing infinite pulse
 *   AnimationHelper.shake(view)                    — error shake
 */
object AnimationHelper {

    // ── Entry: stagger all direct children of a ViewGroup ─────────────────
    fun enterScreen(root: ViewGroup, baseDelayMs: Long = 60L) {
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i)
            if (child.visibility == View.GONE) continue
            child.alpha = 0f
            child.translationY = 48f
            child.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(baseDelayMs * i)
                .setDuration(350)
                .setInterpolator(DecelerateInterpolator(1.4f))
                .start()
        }
    }

    // ── Slide up + fade in a single view ──────────────────────────────────
    fun slideUpFadeIn(view: View, delayMs: Long = 0L, duration: Long = 350L) {
        view.alpha = 0f
        view.translationY = 40f
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(delayMs)
            .setDuration(duration)
            .setInterpolator(DecelerateInterpolator(1.4f))
            .start()
    }

    // ── Slide down + fade in (for top elements like headers) ──────────────
    fun slideDownFadeIn(view: View, delayMs: Long = 0L, duration: Long = 350L) {
        view.alpha = 0f
        view.translationY = -40f
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(delayMs)
            .setDuration(duration)
            .setInterpolator(DecelerateInterpolator(1.4f))
            .start()
    }

    // ── Scale pop in (cards, modals, buttons) ─────────────────────────────
    fun scaleIn(view: View, delayMs: Long = 0L) {
        view.alpha = 0f
        view.scaleX = 0.85f
        view.scaleY = 0.85f
        view.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setStartDelay(delayMs)
            .setDuration(400)
            .setInterpolator(OvershootInterpolator(1.2f))
            .start()
    }

    // ── Simple fade in ────────────────────────────────────────────────────
    fun fadeIn(view: View, delayMs: Long = 0L, duration: Long = 300L) {
        view.alpha = 0f
        view.visibility = View.VISIBLE
        view.animate()
            .alpha(1f)
            .setStartDelay(delayMs)
            .setDuration(duration)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    // ── Simple fade out ───────────────────────────────────────────────────
    fun fadeOut(view: View, duration: Long = 250L, onEnd: (() -> Unit)? = null) {
        view.animate()
            .alpha(0f)
            .setDuration(duration)
            .setInterpolator(DecelerateInterpolator())
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    view.visibility = View.GONE
                    onEnd?.invoke()
                }
            })
            .start()
    }

    // ── Button touch: press + release scale ───────────────────────────────
    fun animateButton(view: View, onClickAction: (() -> Unit)? = null) {
        view.setOnTouchListener { v, event ->
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    v.animate().scaleX(0.94f).scaleY(0.94f)
                        .setDuration(100).setInterpolator(DecelerateInterpolator()).start()
                }
                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f)
                        .setDuration(180).setInterpolator(OvershootInterpolator(2f)).start()
                    if (event.action == android.view.MotionEvent.ACTION_UP) {
                        onClickAction?.invoke()
                    }
                }
            }
            false
        }
    }

    // ── Attach press-scale to every clickable descendant in a ViewGroup ───
    fun attachButtonAnimations(root: ViewGroup) {
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i)
            if (child.isClickable) animateButton(child)
            if (child is ViewGroup) attachButtonAnimations(child)
        }
    }

    // ── Attention pulse (infinite, for SOS button idle state) ────────────
    fun pulse(view: View) {
        view.animate().cancel()
        val anim = ObjectAnimator.ofFloat(view, "scaleX", 1f, 1.06f, 1f).apply {
            duration = 900
            repeatCount = ValueAnimator.INFINITE
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
        }
        val animY = ObjectAnimator.ofFloat(view, "scaleY", 1f, 1.06f, 1f).apply {
            duration = 900
            repeatCount = ValueAnimator.INFINITE
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
        }
        anim.start(); animY.start()
    }

    fun stopPulse(view: View) {
        view.animate().cancel()
        view.scaleX = 1f
        view.scaleY = 1f
    }

    // ── Error shake (invalid inputs) ──────────────────────────────────────
    fun shake(view: View) {
        val anim = ObjectAnimator.ofFloat(view, "translationX",
            0f, -16f, 16f, -12f, 12f, -8f, 8f, -4f, 4f, 0f)
        anim.duration = 500
        anim.start()
    }

    // ── Card appear (dropdown menus, dialogs) ─────────────────────────────
    fun showCard(view: View) {
        view.visibility = View.VISIBLE
        view.alpha = 0f
        view.scaleX = 0.92f
        view.scaleY = 0.92f
        view.animate()
            .alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(250)
            .setInterpolator(OvershootInterpolator(1.5f))
            .start()
    }

    fun hideCard(view: View) {
        view.animate()
            .alpha(0f).scaleX(0.92f).scaleY(0.92f)
            .setDuration(180)
            .setInterpolator(DecelerateInterpolator())
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    view.visibility = View.GONE
                    view.scaleX = 1f
                    view.scaleY = 1f
                }
            }).start()
    }

    // ── Stagger a RecyclerView item (call from adapter onBindViewHolder) ──
    fun staggerItem(view: View, position: Int) {
        view.alpha = 0f
        view.translationY = 30f
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay((position * 50L).coerceAtMost(300L))
            .setDuration(280)
            .setInterpolator(DecelerateInterpolator(1.2f))
            .start()
    }

    // ── Nav tab switch animation ───────────────────────────────────────────
    fun selectNavTab(active: View, others: List<View>) {
        active.animate().scaleX(1.12f).scaleY(1.12f).setDuration(150)
            .setInterpolator(OvershootInterpolator(2f)).start()
        others.forEach { v ->
            v.animate().scaleX(1f).scaleY(1f).setDuration(150).start()
        }
    }
}
