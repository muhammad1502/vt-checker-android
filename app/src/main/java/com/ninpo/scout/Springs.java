package com.ninpo.scout;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/**
 * Motion made of springs, as on iOS. A spring starts from where a view is and how
 * fast it is moving, so a press can be let go halfway and nothing jumps.
 *
 * <p>Apple describes a spring by a duration and a bounce (WWDC23 "Animate with
 * springs"); Android's SpringForce takes a stiffness and a damping ratio. With a
 * mass of 1: stiffness = (2π / duration)², damping ratio = 1 − bounce.
 *
 * <p>With "Remove animations" on, views go straight to where they end up.
 */
final class Springs {

    /** SwiftUI's Animation.interactiveSpring: response 0.15, damping fraction 0.86. */
    static final float[] INTERACTIVE = {0.15f, 0.14f};
    /** SwiftUI's .smooth: no bounce. */
    static final float[] SMOOTH = {0.5f, 0f};
    /** SwiftUI's .snappy: a small bounce. */
    static final float[] SNAPPY = {0.5f, 0.15f};
    /** SwiftUI's .bouncy: a larger bounce. */
    static final float[] BOUNCY = {0.5f, 0.3f};
    /** A quick, very bouncy spring for the "that didn't work" shake. */
    static final float[] SHAKE = {0.4f, 0.7f};

    private Springs() {}

    /** Springs a view's scale (both axes) to {@code to}. */
    static void scale(@NonNull View view, float to, @NonNull float[] spring) {
        animate(view, DynamicAnimation.SCALE_X, R.id.spring_scale_x, to, spring, 0f);
        animate(view, DynamicAnimation.SCALE_Y, R.id.spring_scale_y, to, spring, 0f);
    }

    static void translationY(@NonNull View view, float to, @NonNull float[] spring) {
        animate(view, DynamicAnimation.TRANSLATION_Y, R.id.spring_translation_y, to, spring, 0f);
    }

    static void alpha(@NonNull View view, float to, @NonNull float[] spring) {
        animate(view, DynamicAnimation.ALPHA, R.id.spring_alpha, to, spring, 0f);
    }

    /**
     * A sideways shake that settles back in place, like a wrong passcode on iOS.
     * The view is flicked left and the spring brings it back.
     */
    static void shake(@NonNull View view) {
        float velocity = -360f * view.getResources().getDisplayMetrics().density;
        animate(view, DynamicAnimation.TRANSLATION_X, R.id.spring_translation_x, 0f, SHAKE, velocity);
    }

    /** Grows into place from a little smaller, for an icon that has just changed. */
    static void pop(@NonNull View view) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        view.setScaleX(0.6f);
        view.setScaleY(0.6f);
        scale(view, 1f, BOUNCY);
    }

    /**
     * Rises a few dp into place while fading in, for text that has just changed
     * meaning (a hint becoming an error).
     */
    static void rise(@NonNull View view) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        view.setTranslationY(6f * view.getResources().getDisplayMetrics().density);
        view.setAlpha(0f);
        translationY(view, 0f, SMOOTH);
        alpha(view, 1f, SMOOTH);
    }

    /**
     * Gives way under the finger and springs back when let go, the way iOS
     * controls respond. Only the look changes: clicks, ripples and
     * accessibility actions work as before.
     */
    @SuppressLint("ClickableViewAccessibility") // Returns false, so the view still clicks.
    static void sinkOnPress(@NonNull View view, float scale) {
        Rect bounds = new Rect();
        view.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    scale(v, scale, INTERACTIVE);
                    break;
                case MotionEvent.ACTION_MOVE:
                    // Sliding off the view cancels the press, so it springs back.
                    bounds.set(0, 0, v.getWidth(), v.getHeight());
                    if (!bounds.contains((int) event.getX(), (int) event.getY())) scale(v, 1f, BOUNCY);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    scale(v, 1f, BOUNCY);
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    /** Stiffness and damping ratio for Apple's duration and bounce. */
    static SpringForce force(float duration, float bounce) {
        double angular = 2 * Math.PI / duration;
        return new SpringForce()
                .setStiffness((float) (angular * angular))
                .setDampingRatio(1f - bounce);
    }

    /** One spring per view and property, kept in a tag, so a new target carries on its motion. */
    private static void animate(View view, DynamicAnimation.ViewProperty property, @IdRes int tag,
                                float to, float[] spring, float velocity) {
        SpringAnimation animation = (SpringAnimation) view.getTag(tag);
        if (!ValueAnimator.areAnimatorsEnabled()) {
            if (animation != null) animation.cancel();
            property.setValue(view, to);
            return;
        }
        if (animation == null) {
            animation = new SpringAnimation(view, property);
            view.setTag(tag, animation);
        }
        SpringForce force = force(spring[0], spring[1]);
        animation.setSpring(force.setFinalPosition(to));
        if (velocity != 0f) animation.setStartVelocity(velocity);
        animation.start();
    }
}
