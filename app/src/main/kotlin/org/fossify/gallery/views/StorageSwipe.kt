package org.fossify.gallery.views

import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.beVisible
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.gallery.databinding.ViewStorageSwipeHintBinding
import org.fossify.gallery.extensions.storageIconRes
import org.fossify.gallery.extensions.storageLabel
import org.fossify.gallery.helpers.storageSwipeTarget
import kotlin.math.abs

// Turns a folder list like a page, from one storage to the next. Dragged sideways the [page]
// follows the finger and uncovers the [hint] strip laid behind it, naming the storage it is
// heading for: the next one to the left, the one before to the right, in the order of
// [storages] (see storageSwipeTarget). Let go past a fifth of the width, or with a fling that
// way, it goes there and [onSwitch] is told; short of that it slides back. Every other touch
// stays with the list: this takes over only once a drag is clearly sideways, the list is not
// scrolling, and [canSwipe] says so -- it is handed whether the last switch is still sliding,
// and is where each screen says when it does not want the gesture (canSwipeStorage).
//
// The folder list (MainActivity) and the destination picker (PickDirectoryDialog) both turn
// with it, so that the two read as the same list and behave the same
class StorageSwipe(
    private val context: Context,
    private val page: View,
    private val hint: ViewStorageSwipeHintBinding,
    private val storages: () -> List<Int>,
    private val current: () -> Int,
    private val canSwipe: (isAnimating: Boolean) -> Boolean,
    private val onSwitch: (storage: Int) -> Unit
) : RecyclerView.OnItemTouchListener {
    companion object {
        private const val COMMIT_FRACTION = 5f
        private const val OUT_MILLIS = 150L
        private const val IN_MILLIS = 220L
    }

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFlingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity * 4
    private var startX = 0f
    private var startY = 0f
    private var dragging = false
    private var animating = false
    private var target = 0

    // which way the drag that picked the target went: -1 to the left, 1 to the right. With
    // more than two storages the direction no longer follows from which one was picked
    private var direction = 0
    private var velocityTracker: VelocityTracker? = null

    override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = e.x
                startY = e.y
                dragging = false
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(e) }
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(e)
                if (dragging || rv.scrollState != RecyclerView.SCROLL_STATE_IDLE || !canSwipe(animating)) {
                    return false
                }

                val dx = e.x - startX
                val dy = e.y - startY
                if (abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.5f) {
                    val way = if (dx < 0) -1 else 1
                    val storage = storageSwipeTarget(storages(), current(), way)
                    if (storage != null) {
                        target = storage
                        direction = way
                        dragging = true
                        // the list starts moving from here, not a slop behind the finger
                        startX = e.x
                        rv.parent.requestDisallowInterceptTouchEvent(true)
                        showHint(target, uncoveredOnTheRight = direction < 0)
                        return true
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> recycleTracker()
        }

        return false
    }

    override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {
        velocityTracker?.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> follow(e.x - startX)

            MotionEvent.ACTION_UP -> {
                val dx = e.x - startX
                velocityTracker?.computeCurrentVelocity(1000)
                val velocityX = velocityTracker?.xVelocity ?: 0f
                recycleTracker()
                dragging = false

                val towardsTarget = if (direction < 0) dx < 0 else dx > 0
                val farEnough = abs(dx) >= rv.width / COMMIT_FRACTION
                val flungThatWay = abs(velocityX) >= minFlingVelocity && (if (direction < 0) velocityX < 0 else velocityX > 0)
                if (towardsTarget && (farEnough || flungThatWay)) {
                    commit(target)
                } else {
                    springBack()
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                recycleTracker()
                dragging = false
                springBack()
            }
        }
    }

    override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {}

    private fun recycleTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }

    private fun showHint(storage: Int, uncoveredOnTheRight: Boolean) {
        val textColor = context.getProperTextColor()
        hint.storageHintIcon.setImageResource(storageIconRes(storage))
        hint.storageHintIcon.applyColorFilter(textColor)
        hint.storageHintLabel.text = context.storageLabel(storage)
        hint.storageHintLabel.setTextColor(textColor)
        (hint.storageHintContent.layoutParams as FrameLayout.LayoutParams).gravity =
            (if (uncoveredOnTheRight) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
        hint.storageHintContent.requestLayout()
        hint.root.alpha = 0f
        hint.root.beVisible()
    }

    // the list follows the finger towards the target only; the hint fades in with the distance
    private fun follow(dx: Float) {
        val clamped = if (direction < 0) minOf(dx, 0f) else maxOf(dx, 0f)
        page.translationX = clamped
        val commitDistance = page.width / COMMIT_FRACTION
        hint.root.alpha = minOf(1f, abs(clamped) / commitDistance)
    }

    // the list leaves on the side it was dragged to, the other storage's list comes in from the opposite one
    private fun commit(storage: Int) {
        val width = page.width.toFloat()
        val outX = if (direction < 0) -width else width
        animating = true
        page.animate()
            .translationX(outX)
            .setDuration(OUT_MILLIS)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                hint.root.beGone()
                onSwitch(storage)
                page.translationX = -outX
                page.animate()
                    .translationX(0f)
                    .setDuration(IN_MILLIS)
                    .setInterpolator(DecelerateInterpolator())
                    .withEndAction { animating = false }
                    .start()
            }
            .start()
    }

    private fun springBack() {
        animating = true
        hint.root.animate().alpha(0f).setDuration(OUT_MILLIS).withEndAction { hint.root.beGone() }.start()
        page.animate()
            .translationX(0f)
            .setDuration(OUT_MILLIS)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction { animating = false }
            .start()
    }
}
