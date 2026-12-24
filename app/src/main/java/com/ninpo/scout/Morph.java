package com.ninpo.scout;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.core.content.ContextCompat;
import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;

/**
 * A container transform on a spring: a page grows out of the row that opened it
 * and shrinks back into that row when it closes.
 *
 * <p>The container's bounds, corners and colour move from the row's to the full
 * screen's while the row's content fades out and the page's fades in (Material's
 * "fade through"). A single spring drives it all, so it can be turned around at
 * any moment: Back while it is still opening reverses it from where it is and
 * how fast it is moving, as iOS's interruptible springs do. A predictive back
 * swipe pulls the page part of the way back toward its row before letting go.
 */
final class Morph {

    /** Whole-screen motion has no bounce (Apple: .smooth). */
    private static final float[] OPEN = Springs.SMOOTH;
    private static final float[] CLOSE = {0.4f, 0f};
    /** How far a back swipe pulls the page toward its row, as a share of the way. */
    private static final float BACK_PULL = 0.2f;

    private final View page;
    private final View body;
    private final ImageView originShot;
    private final Runnable onClosed;
    private final FloatValueHolder progress = new FloatValueHolder(0f);
    private final SpringAnimation spring = new SpringAnimation(progress);
    private final ArgbEvaluator argb = new ArgbEvaluator();
    private final RectF from = new RectF();
    private final RectF bounds = new RectF();
    private final int[] originAt = new int[2];
    private final int[] parentAt = new int[2];
    private final float rowRadius;
    private final int rowColor;
    private final int pageColor;
    private float radius;
    private float target;
    @Nullable private View origin;

    Morph(@NonNull View page, @NonNull View body, @NonNull ImageView originShot, @NonNull Runnable onClosed) {
        this.page = page;
        this.body = body;
        this.originShot = originShot;
        this.onClosed = onClosed;
        rowRadius = 16f * page.getResources().getDisplayMetrics().density;
        rowColor = ContextCompat.getColor(page.getContext(), R.color.panel_bg);
        pageColor = ContextCompat.getColor(page.getContext(), R.color.bg);
        // Progress runs 0 to 1, so "close enough" must be finer than the pixel default.
        spring.setMinimumVisibleChange(0.001f);
        spring.addUpdateListener((animation, value, velocity) -> apply(value));
        spring.addEndListener((animation, canceled, value, velocity) -> {
            if (!canceled) settled();
        });
        page.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(Math.round(bounds.left), Math.round(bounds.top),
                        Math.round(bounds.right), Math.round(bounds.bottom), radius);
            }
        });
        page.setClipToOutline(true);
    }

    /** Whether the page is open or opening. */
    boolean isOpen() {
        return target == 1f;
    }

    /** Grows the page out of {@code origin}. Without animation, it is simply there. */
    void open(@NonNull View origin, boolean animate) {
        target = 1f;
        this.origin = origin;
        if (page.getVisibility() != View.VISIBLE) {
            originShot.setImageBitmap(picture(origin));
            originShot.setVisibility(View.VISIBLE);
            setProgress(0f);
            page.setVisibility(View.VISIBLE);
        }
        origin.setVisibility(View.INVISIBLE);
        springTo(1f, OPEN, animate);
    }

    /** Shrinks the page back into its row, from wherever it is now. */
    void close() {
        target = 0f;
        // A fresh picture: the one taken on the tap shows the row pressed.
        if (origin != null && origin.isAttachedToWindow()) {
            Bitmap now = picture(origin);
            if (now != null) originShot.setImageBitmap(now);
            originShot.setVisibility(View.VISIBLE);
        }
        springTo(0f, CLOSE, true);
    }

    /** A predictive back swipe in progress: 0 when it starts, 1 at the edge. */
    void backProgress(float swipe) {
        if (target == 0f) return; // Already on its way back.
        spring.cancel();
        setProgress(1f - BACK_PULL * swipe);
    }

    /** The swipe was let go without going back: the page springs open again. */
    void backCancelled() {
        if (target == 0f) return;
        springTo(1f, OPEN, true);
    }

    @VisibleForTesting
    void setProgress(float value) {
        progress.setValue(value);
        apply(value);
    }

    private void springTo(float to, float[] force, boolean animate) {
        View parent = (View) page.getParent();
        if (!animate || !ValueAnimator.areAnimatorsEnabled() || parent.getWidth() == 0) {
            spring.cancel();
            setProgress(to);
            settled();
            return;
        }
        // Swapping the force keeps the current velocity, so a reversal carries on smoothly.
        spring.setSpring(Springs.force(force[0], force[1]).setFinalPosition(to));
        spring.start();
    }

    private void apply(float p) {
        View parent = (View) page.getParent();
        float width = parent.getWidth();
        float height = parent.getHeight();
        if (origin != null && origin.isAttachedToWindow()) {
            origin.getLocationInWindow(originAt);
            parent.getLocationInWindow(parentAt);
            float left = originAt[0] - parentAt[0];
            float top = originAt[1] - parentAt[1];
            from.set(left, top, left + origin.getWidth(), top + origin.getHeight());
        } else {
            from.set(width / 2f, height / 2f, width / 2f, height / 2f);
        }
        bounds.set(lerp(from.left, 0f, p), lerp(from.top, 0f, p),
                lerp(from.right, width, p), lerp(from.bottom, height, p));
        radius = rowRadius * (1f - clamp(p));
        page.invalidateOutline();
        page.setBackgroundColor((int) argb.evaluate(clamp(p * 2f), rowColor, pageColor));

        // The page's content rides in the container's corner and fades in once
        // the row's content has faded out.
        body.setTranslationX(bounds.left);
        body.setTranslationY(bounds.top);
        body.setAlpha(clamp((p - 0.3f) / 0.5f));
        originShot.setTranslationX(bounds.left);
        originShot.setTranslationY(bounds.top);
        originShot.setAlpha(1f - clamp(p / 0.3f));
    }

    /** Called when the spring comes to rest (or a change skipped it). */
    private void settled() {
        // While open the row's picture stays (at no opacity) for the way back.
        if (target != 0f) return;
        originShot.setVisibility(View.GONE);
        originShot.setImageDrawable(null);
        page.setVisibility(View.GONE);
        if (origin != null) origin.setVisibility(View.VISIBLE);
        origin = null;
        onClosed.run();
    }

    @Nullable
    private static Bitmap picture(View view) {
        if (view.getWidth() == 0 || view.getHeight() == 0) return null;
        try {
            Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
            view.draw(new Canvas(bitmap));
            return bitmap;
        } catch (OutOfMemoryError e) {
            return null; // The page still grows from the row; only the row's picture is missing.
        }
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
