package com.example.scraper

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.animation.DecelerateInterpolator

class PinchZoomHandler(
    private val hostView: View,
    private val targets: List<View>,
    private val minScale: Float = 1f,
    private val maxScale: Float = 4f,
    private val doubleTapScale: Float = 2.5f,
    private val onSingleTap: ((MotionEvent) -> Unit)? = null,
    private val onZoomStateChanged: ((Boolean) -> Unit)? = null
) {

    var currentScale: Float = minScale
        private set

    val isZoomed: Boolean
        get() = currentScale > minScale + 0.02f

    private var translationX: Float = 0f
    private var translationY: Float = 0f
    private var wasZoomed: Boolean = false
    private var resetAnimator: ValueAnimator? = null

    private val scaleDetector = ScaleGestureDetector(
        hostView.context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                cancelResetAnimation()
                hostView.parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val previousScale = currentScale
                val nextScale = (previousScale * detector.scaleFactor).coerceIn(minScale, maxScale)
                val factor = if (previousScale > 0f) nextScale / previousScale else 1f

                val centerX = hostView.width / 2f
                val centerY = hostView.height / 2f
                val dx = detector.focusX - centerX
                val dy = detector.focusY - centerY

                translationX = dx - (dx - translationX) * factor
                translationY = dy - (dy - translationY) * factor
                currentScale = nextScale

                clampTranslation()
                applyTransforms()
                notifyZoomStateIfChanged()
                return true
            }
        }
    )

    private val gestureDetector = GestureDetector(
        hostView.context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                onSingleTap?.invoke(e)
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                cancelResetAnimation()
                if (isZoomed) {
                    resetZoom(animate = true)
                } else {
                    animateToZoom(
                        targetScale = doubleTapScale.coerceIn(minScale, maxScale),
                        focusX = e.x,
                        focusY = e.y
                    )
                }
                return true
            }

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float
            ): Boolean {
                if (scaleDetector.isInProgress || !isZoomed) return false
                translationX -= distanceX
                translationY -= distanceY
                clampTranslation()
                applyTransforms()
                return true
            }
        }
    )

    @SuppressLint("ClickableViewAccessibility")
    fun attach() {
        hostView.setOnTouchListener { _, event ->
            if (event.pointerCount > 1 || isZoomed || scaleDetector.isInProgress) {
                hostView.parent?.requestDisallowInterceptTouchEvent(true)
            }

            val scaleHandled = scaleDetector.onTouchEvent(event)
            val gestureHandled = gestureDetector.onTouchEvent(event)

            when (event.actionMasked) {
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!isZoomed && currentScale != minScale) {
                        resetZoom(animate = true)
                    }
                    hostView.parent?.requestDisallowInterceptTouchEvent(false)
                }
            }

            scaleHandled || gestureHandled || isZoomed
        }
    }

    fun resetZoom(animate: Boolean = false) {
        cancelResetAnimation()
        if (!animate) {
            currentScale = minScale
            translationX = 0f
            translationY = 0f
            applyTransforms()
            notifyZoomStateIfChanged()
            return
        }

        val startScale = currentScale
        val startTx = translationX
        val startTy = translationY
        if (startScale == minScale && startTx == 0f && startTy == 0f) {
            notifyZoomStateIfChanged()
            return
        }

        resetAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                currentScale = startScale + (minScale - startScale) * f
                translationX = startTx * (1f - f)
                translationY = startTy * (1f - f)
                applyTransforms()
                if (f >= 1f) {
                    notifyZoomStateIfChanged()
                }
            }
            start()
        }
    }

    private fun animateToZoom(targetScale: Float, focusX: Float, focusY: Float) {
        cancelResetAnimation()
        val startScale = currentScale
        val startTx = translationX
        val startTy = translationY

        val centerX = hostView.width / 2f
        val centerY = hostView.height / 2f
        val factor = if (startScale > 0f) targetScale / startScale else 1f
        val dx = focusX - centerX
        val dy = focusY - centerY

        val maxTx = (hostView.width * (targetScale - 1f)) / 2f
        val maxTy = (hostView.height * (targetScale - 1f)) / 2f
        val endTx = (dx - (dx - startTx) * factor).coerceIn(-maxTx, maxTx)
        val endTy = (dy - (dy - startTy) * factor).coerceIn(-maxTy, maxTy)

        resetAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                currentScale = startScale + (targetScale - startScale) * f
                translationX = startTx + (endTx - startTx) * f
                translationY = startTy + (endTy - startTy) * f
                applyTransforms()
                if (f >= 1f) {
                    notifyZoomStateIfChanged()
                }
            }
            start()
        }
    }

    private fun cancelResetAnimation() {
        resetAnimator?.cancel()
        resetAnimator = null
    }

    private fun clampTranslation() {
        val maxTx = (hostView.width * (currentScale - 1f)) / 2f
        val maxTy = (hostView.height * (currentScale - 1f)) / 2f
        translationX = translationX.coerceIn(-maxTx, maxTx)
        translationY = translationY.coerceIn(-maxTy, maxTy)
    }

    private fun applyTransforms() {
        targets.forEach { target ->
            if (target.width > 0 && target.height > 0) {
                target.pivotX = target.width / 2f
                target.pivotY = target.height / 2f
            }
            target.scaleX = currentScale
            target.scaleY = currentScale
            target.translationX = translationX
            target.translationY = translationY
        }
    }

    private fun notifyZoomStateIfChanged() {
        val zoomedNow = isZoomed
        if (zoomedNow != wasZoomed) {
            wasZoomed = zoomedNow
            onZoomStateChanged?.invoke(zoomedNow)
        }
    }
}
