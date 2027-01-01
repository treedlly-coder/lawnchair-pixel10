/*
 * Copyright (C) 2018 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.launcher3.graphics

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.animation.ValueAnimator.AnimatorUpdateListener
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.util.FloatProperty
import android.view.View
import android.view.ViewOutlineProvider
import androidx.dynamicanimation.animation.DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE
import com.android.launcher3.Flags
import com.android.launcher3.anim.SpringAnimationBuilder
import com.android.launcher3.icons.OneUiMask
import com.android.launcher3.views.ClipPathView

/** Fixed One UI icon contour, shared with the bitmap factory. */
object ShapeDelegate {
    const val DEFAULT_PATH_SIZE = 100f
    private const val SPRING_STIFFNESS_SHAPE_POSITION = 380f
    private const val SPRING_DAMPING_SHAPE_POSITION = 0.8f

    fun getPath(pathSize: Float = DEFAULT_PATH_SIZE) =
        Path().apply { OneUiMask.add(this, 0f, 0f, pathSize, pathSize) }

    fun getPath(bounds: Rect): Path = OneUiMask.path(bounds)

    // Drawing may also happen on a background preview thread.
    private val scratch = ThreadLocal.withInitial { Path() }

    fun drawShape(canvas: Canvas, offsetX: Float, offsetY: Float, radius: Float, paint: Paint) {
        val path = checkNotNull(scratch.get())
        path.rewind()
        addToPath(path, offsetX, offsetY, radius)
        canvas.drawPath(path, paint)
    }

    fun addToPath(path: Path, offsetX: Float, offsetY: Float, radius: Float) {
        OneUiMask.add(path, offsetX, offsetY, offsetX + radius * 2, offsetY + radius * 2)
    }

    fun addToPath(path: PathWrapper, offsetX: Float, offsetY: Float, radius: Float) {
        addToPath(path.path, offsetX, offsetY, radius)
        path.setBounds(offsetX, offsetY, offsetX + radius * 2, offsetY + radius * 2)
        path.setCornerRadius(radius)
    }

    fun <T> createRevealAnimator(
        target: T,
        startRect: Rect,
        endRect: Rect,
        endRadius: Float,
        isReversed: Boolean,
    ): ValueAnimator where T : View, T : ClipPathView {
        val pathProvider = { p: Float, wrapper: PathWrapper ->
            val left = (1 - p) * startRect.left + p * endRect.left
            val top = (1 - p) * startRect.top + p * endRect.top
            val right = (1 - p) * startRect.right + p * endRect.right
            val bottom = (1 - p) * startRect.bottom + p * endRect.bottom
            OneUiMask.addReveal(wrapper.path, left, top, right, bottom, endRadius, p)
            wrapper.setBounds(left, top, right, bottom)
            wrapper.setCornerRadius((1 - p) * startRect.width() * .5f + p * endRadius)
        }
        return if (Flags.enableExpressiveFolderExpansion()) {
            ClipSpringAnimBuilder(target, pathProvider).toAnim(isReversed)
        } else {
            ClipAnimBuilder(target, pathProvider).toAnim(isReversed)
        }
    }

    private class ClipAnimBuilder<T>(
        val target: T,
        val pathProvider: (Float, PathWrapper) -> Unit
    ) :
        AnimatorListenerAdapter(), AnimatorUpdateListener where T : View, T : ClipPathView {

        private var oldOutlineProvider: ViewOutlineProvider? = null
        val path = PathWrapper()

        override fun onAnimationStart(animation: Animator) {
            target.apply {
                oldOutlineProvider = outlineProvider
                outlineProvider = null
                translationZ = -target.elevation
            }
        }

        override fun onAnimationEnd(animation: Animator) {
            target.apply {
                translationZ = 0f
                setClipPath(null)
                outlineProvider = oldOutlineProvider
            }
        }

        override fun onAnimationUpdate(anim: ValueAnimator) {
            path.reset()
            pathProvider.invoke(anim.animatedValue as Float, path)
            target.setClipPath(path)
        }

        fun toAnim(isReversed: Boolean) =
            (if (isReversed) ValueAnimator.ofFloat(1f, 0f) else ValueAnimator.ofFloat(0f, 1f))
                .also {
                    it.addListener(this)
                    it.addUpdateListener(this)
                }
    }

    private class ClipSpringAnimBuilder<T>(
        val target: T,
        val pathProvider: (Float, PathWrapper) -> Unit
    ) :
        AnimatorListenerAdapter() where T : View, T : ClipPathView {

        private var oldOutlineProvider: ViewOutlineProvider? = null
        val path = PathWrapper()
        private val animatorBuilder = SpringAnimationBuilder(target.context)
        private val progressProperty =
            object : FloatProperty<ClipSpringAnimBuilder<T>>("progress") {
                override fun setValue(obj: ClipSpringAnimBuilder<T>, value: Float) {
                    // Don't want to go below 0 or above 1 for progress.
                    val clampedValue = minOf(maxOf(value, 0f), 1f)
                    path.reset()
                    pathProvider.invoke(clampedValue, path)
                    target.setClipPath(path)
                }

                override fun get(obj: ClipSpringAnimBuilder<T>): Float {
                    return 0f
                }
            }

        override fun onAnimationStart(animation: Animator) {
            target.apply {
                oldOutlineProvider = outlineProvider
                outlineProvider = null
                translationZ = -target.elevation
            }
        }

        override fun onAnimationEnd(animation: Animator) {
            target.apply {
                translationZ = 0f
                outlineProvider = oldOutlineProvider
            }
        }

        fun toAnim(isReversed: Boolean): ValueAnimator {
            val mStartValue = if (isReversed) 1f else 0f
            val mEndValue = if (isReversed) 0f else 1f
            pathProvider.invoke(mStartValue, path)
            target.setClipPath(path)
            val animator =
                animatorBuilder
                    .setStiffness(SPRING_STIFFNESS_SHAPE_POSITION)
                    .setDampingRatio(SPRING_DAMPING_SHAPE_POSITION)
                    .setStartValue(mStartValue)
                    .setEndValue(mEndValue)
                    .setMinimumVisibleChange(MIN_VISIBLE_CHANGE_SCALE)
                    .build(this, progressProperty)
            animator.addListener(this)
            return animator
        }
    }
}
