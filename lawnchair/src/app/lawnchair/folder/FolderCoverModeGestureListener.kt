package app.lawnchair.folder

import android.annotation.SuppressLint
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringForce
import app.lawnchair.animation.PhysicsAnimator
import com.android.launcher3.folder.FolderIcon
import kotlin.math.abs

/** Taps launch the cover app. Only an upward fling opens the folder itself. */
internal class FolderCoverModeGestureListener(
    private val folderIcon: FolderIcon,
) : GestureDetector.SimpleOnGestureListener(), View.OnTouchListener {
    private val detector = GestureDetector(folderIcon.context, this).apply {
        setOnDoubleTapListener(null)
    }
    private var opened = false
    private var translating = false

    override fun onDown(e: MotionEvent) = true

    override fun onScroll(
        e1: MotionEvent?,
        e2: MotionEvent,
        distanceX: Float,
        distanceY: Float,
    ): Boolean {
        if (e1 == null) return false
        val rise = e1.y - e2.y
        if (!translating) {
            if (rise <= abs(e1.x - e2.x)) return false
            PhysicsAnimator.getInstance(folderIcon).cancel()
            translating = true
        }
        folderIcon.translationY = -rise.coerceAtLeast(0f) * 0.05f
        return false
    }

    override fun onFling(
        e1: MotionEvent?,
        e2: MotionEvent,
        velocityX: Float,
        velocityY: Float,
    ): Boolean {
        if (e1 == null || velocityY >= -100f) return false
        val rise = e1.y - e2.y
        if (rise <= 100f || rise <= abs(e1.x - e2.x)) return false
        val folder = folderIcon.folder ?: return false
        if (folder.isOpen || folder.isDestroyed) return false
        folderIcon.cancelLongPress()
        springBack(velocityY * 0.5f)
        folder.animateOpen()
        opened = true
        return true
    }

    private fun springBack(velocity: Float) {
        translating = false
        PhysicsAnimator.getInstance(folderIcon)
            .spring(
                DynamicAnimation.TRANSLATION_Y,
                0f,
                velocity,
                SpringForce.STIFFNESS_MEDIUM,
                SpringForce.DAMPING_RATIO_NO_BOUNCY,
            )
            .start()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(v: View, event: MotionEvent): Boolean {
        opened = false
        detector.onTouchEvent(event)
        if (translating && (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL)) {
            springBack(0f)
        }
        return opened
    }
}
