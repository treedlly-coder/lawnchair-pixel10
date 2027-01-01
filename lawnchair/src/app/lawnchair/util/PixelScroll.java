package app.lawnchair.util;

import android.os.Build;
import android.os.PowerManager;
import android.view.Display;
import android.view.View;

/** UI-thread-only frame rate vote for one view. Android chooses the actual refresh rate. */
public final class PixelScroll {
    private static final boolean SUPPORTED =
            Build.VERSION.SDK_INT == 37 && "frankel".equals(Build.DEVICE);

    private final View mView;
    private boolean mActive;
    private boolean mOwnsVote;

    public PixelScroll(View view) {
        mView = view;
    }

    public void setDrawerProgress(float progress) {
        setActive(progress > 0f && progress < 1f);
    }

    public void setActive(boolean active) {
        if (!SUPPORTED || active == mActive) return;
        if (!active) {
            mActive = false;
            if (mOwnsVote && mView.getRequestedFrameRate() == View.REQUESTED_FRAME_RATE_CATEGORY_HIGH) {
                mView.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT);
            }
            mOwnsVote = false;
            return;
        }

        // The first animation update can precede the fade-in. Retry when visible.
        if (!mView.isAttachedToWindow() || mView.getWindowVisibility() != View.VISIBLE
                || !mView.isShown()) return;
        Display display = mView.getDisplay();
        if (display == null || display.getDisplayId() != Display.DEFAULT_DISPLAY) return;

        // Only sample power saver once per interaction, never on each animation frame.
        mActive = true;
        PowerManager power = mView.getContext().getSystemService(PowerManager.class);
        if (power != null && power.isPowerSaveMode()) return;
        // DEFAULT is NaN. Do not replace a request already made by another owner.
        if (Float.compare(mView.getRequestedFrameRate(),
                View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT) != 0) return;
        mView.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH);
        mOwnsVote = true;
    }
}
