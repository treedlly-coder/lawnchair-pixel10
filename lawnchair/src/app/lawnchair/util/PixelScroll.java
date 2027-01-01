package app.lawnchair.util;

import android.os.Build;
import android.view.Display;
import android.view.View;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import app.lawnchair.blur.GlassPowerSave;

/** UI-thread-only frame rate vote for one view. Android chooses the actual refresh rate. */
public final class PixelScroll {
    private static final boolean SUPPORTED =
            Build.VERSION.SDK_INT == 37 && "frankel".equals(Build.DEVICE);
    // Weak keys let an activity go away even if a transition was interrupted by destruction.
    private static final Set<PixelScroll> sVoters =
            Collections.newSetFromMap(new WeakHashMap<>());

    private final View mView;
    private boolean mTracked;
    private boolean mActive;
    private boolean mOwnsVote;

    public PixelScroll(View view) {
        mView = view;
    }

    /** Called on the main thread by the same power observer that pauses backdrop capture. */
    public static void onPowerSaveChanged(boolean saving) {
        for (PixelScroll voter : sVoters) {
            if (!voter.mActive) continue;
            if (saving) {
                voter.clearVote();
            } else if (voter.isEligible()) {
                voter.vote();
            }
        }
    }

    public void setDrawerProgress(float progress) {
        setActive(progress > 0f && progress < 1f);
    }

    public void setActive(boolean active) {
        if (!SUPPORTED || active == mActive) return;
        if (!active) {
            mActive = false;
            clearVote();
            return;
        }

        // The first animation update can precede the fade-in. Retry when visible.
        if (!isEligible()) return;
        if (!mTracked) {
            // Views may be preinflated in the background. Register only on first UI motion.
            sVoters.add(this);
            mTracked = true;
        }
        mActive = true;
        if (!GlassPowerSave.isOn(mView.getContext())) vote();
    }

    private boolean isEligible() {
        if (!mView.isAttachedToWindow() || mView.getWindowVisibility() != View.VISIBLE
                || !mView.isShown()) return false;
        Display display = mView.getDisplay();
        return display != null && display.getDisplayId() == Display.DEFAULT_DISPLAY;
    }

    private void vote() {
        // DEFAULT is NaN. Do not replace a request already made by another owner.
        if (Float.compare(mView.getRequestedFrameRate(),
                View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT) != 0) return;
        mView.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH);
        mOwnsVote = true;
    }

    private void clearVote() {
        if (mOwnsVote && mView.getRequestedFrameRate() == View.REQUESTED_FRAME_RATE_CATEGORY_HIGH) {
            mView.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT);
        }
        mOwnsVote = false;
    }
}
