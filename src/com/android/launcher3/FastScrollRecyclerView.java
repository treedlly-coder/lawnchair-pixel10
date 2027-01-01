/*
 * Copyright (C) 2015 The Android Open Source Project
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

package com.android.launcher3;

import static com.android.launcher3.testing.shared.TestProtocol.SCROLL_FINISHED_MESSAGE;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.annotation.Nullable;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.android.launcher3.compat.AccessibilityManagerCompat;
import com.android.launcher3.views.RecyclerViewFastScroller;

/**
 * A base {@link RecyclerView}, which does the following:
 * <ul>
 *   <li> NOT intercept a touch unless the scrolling velocity is below a predefined threshold.
 *   <li> Enable fast scroller.
 * </ul>
 */
public abstract class FastScrollRecyclerView extends RecyclerView  {

    protected RecyclerViewFastScroller mScrollbar;

    private final float[] mTouchPoint = new float[2];
    private int mAnchorPosition = NO_POSITION;
    private int mAnchorOffset;

    public FastScrollRecyclerView(Context context) {
        this(context, null);
    }

    public FastScrollRecyclerView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public FastScrollRecyclerView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void bindFastScrollbar(RecyclerViewFastScroller scrollbar,
            RecyclerViewFastScroller.FastScrollerLocation location) {
        mScrollbar = scrollbar;
        mScrollbar.setRecyclerView(this);
        mScrollbar.setFastScrollerLocation(location);
        scrollToTop();
        onUpdateScrollbar(0);
    }

    @Nullable
    public RecyclerViewFastScroller getScrollbar() {
        return mScrollbar;
    }

    public int getScrollBarTop() {
        return getPaddingTop();
    }

    public int getScrollBarMarginBottom() {
        return getPaddingBottom();
    }

    /**
     * Returns the height of the fast scroll bar
     */
    public int getScrollbarTrackHeight() {
        return mScrollbar.getHeight() - getScrollBarTop() - getScrollBarMarginBottom();
    }

    protected boolean rememberPosition() {
        return false;
    }

    private int offsetOf(LinearLayoutManager layout, View child) {
        LayoutParams lp = (LayoutParams) child.getLayoutParams();
        return layout.getDecoratedTop(child) - lp.topMargin - getPaddingTop();
    }

    // A scroll distance in pixels is not a valid adapter position, especially for mixed rows.
    private void saveScrollPosition() {
        if (!rememberPosition()) {
            mAnchorPosition = NO_POSITION;
            return;
        }
        if (!(getLayoutManager() instanceof LinearLayoutManager layout)) return;
        int position = layout.findFirstVisibleItemPosition();
        if (position == NO_POSITION) return;
        View child = layout.findViewByPosition(position);
        if (child == null) return;
        mAnchorPosition = position;
        mAnchorOffset = offsetOf(layout, child);
    }

    /**
     * Restore the scroll position to the previously saved position.
     */
    public void restoreScrollPosition() {
        if (mAnchorPosition == NO_POSITION || !rememberPosition()
                || !(getLayoutManager() instanceof LinearLayoutManager layout)) return;
        int size = layout.getItemCount();
        if (size == 0) return;
        int position = Math.min(mAnchorPosition, size - 1);
        int offset = position == mAnchorPosition ? mAnchorOffset : 0;
        View child = layout.findViewByPosition(position);
        // Reopening a still-laid-out drawer should not request another layout.
        if (child != null && offsetOf(layout, child) == offset) return;
        layout.scrollToPositionWithOffset(position, offset);
    }

    /**
     * Returns the available scroll height:
     *   AvailableScrollHeight = Total height of the all items - last page height
     */
    protected int getAvailableScrollHeight() {
        // AvailableScrollHeight = Total height of the all items - first page height
        int firstPageHeight = getMeasuredHeight() - getPaddingTop() - getPaddingBottom();
        int availableScrollHeight = computeVerticalScrollRange() - firstPageHeight;
        return Math.max(0, availableScrollHeight);
    }

    /**
     * Returns the available scroll bar height:
     *   AvailableScrollBarHeight = Total height of the visible view - thumb height
     */
    protected int getAvailableScrollBarHeight() {
        return getScrollbarTrackHeight() - mScrollbar.getThumbHeight();
    }

    /**
     * Updates the scrollbar thumb offset to match the visible scroll of the recycler view.  It does
     * this by mapping the available scroll area of the recycler view to the available space for the
     * scroll bar.
     *
     * @param scrollY the current scroll y
     */
    protected void synchronizeScrollBarThumbOffsetToViewScroll(int scrollY,
            int availableScrollHeight) {
        // Only show the scrollbar if there is height to be scrolled
        if (availableScrollHeight <= 0) {
            mScrollbar.setThumbOffsetY(-1);
            return;
        }

        // Calculate the current scroll position, the scrollY of the recycler view accounts for the
        // view padding, while the scrollBarY is drawn right up to the background padding (ignoring
        // padding)
        int scrollBarY =
                (int) (((float) scrollY / availableScrollHeight) * getAvailableScrollBarHeight());

        // Calculate the position and size of the scroll bar
        mScrollbar.setThumbOffsetY(scrollBarY);
    }

    /**
     * Returns whether the view itself will handle the touch event or not.
     * @param ev MotionEvent in {@param eventSource}
     */
    public boolean shouldContainerScroll(MotionEvent ev, View eventSource) {
        if (mScrollbar != null) {
            mTouchPoint[0] = ev.getX();
            mTouchPoint[1] = ev.getY();
            Utilities.mapCoordInSelfToDescendant(mScrollbar, eventSource, mTouchPoint);
            // Let the thumb keep ownership of its drag.
            if (mScrollbar.shouldBlockIntercept((int) mTouchPoint[0], (int) mTouchPoint[1])) {
                return false;
            }
        }

        // IF scroller is at the very top OR there is no scroll bar because there is probably not
        // enough items to scroll, THEN it's okay for the container to be pulled down.
        return computeVerticalScrollOffset() == 0;
    }

    /**
     * @return whether fast scrolling is supported in the current state.
     */
    public boolean supportsFastScrolling() {
        return true;
    }

    /**
     * Maps the touch (from 0..1) to the adapter position that should be visible.
     * <p>Override in each subclass of this base class.
     */
    public abstract CharSequence scrollToPositionAtProgress(float touchFraction);

    /**
     * Updates the bounds for the scrollbar.
     * <p>Override in each subclass of this base class.
     */
    public abstract void onUpdateScrollbar(int dy);

    /**
     * Return the fast scroll letter list view in the A-Z list.
     */
    public ConstraintLayout getLetterList() {
        return null;
    }

    /**
     * <p>Override in each subclass of this base class.
     */
    public void onFastScrollCompleted() {}

    @Override
    public void onScrollStateChanged(int state) {
        super.onScrollStateChanged(state);

        if (state == SCROLL_STATE_IDLE) {
            AccessibilityManagerCompat.sendTestProtocolEventToTest(getContext(),
                    SCROLL_FINISHED_MESSAGE);
            saveScrollPosition();
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (isLayoutSuppressed()) info.setScrollable(false);
    }

    /**
     * Scrolls this recycler view to the top.
     */
    public void scrollToTop() {
        if (mScrollbar != null) {
            mScrollbar.reattachThumbToScroll();
        }
        if (rememberPosition()) {
            saveScrollPosition();
            restoreScrollPosition();
        } else {
            mAnchorPosition = NO_POSITION;
            scrollToPosition(0);
        }
    }
}
