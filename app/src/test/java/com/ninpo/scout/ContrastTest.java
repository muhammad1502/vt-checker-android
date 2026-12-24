package com.ninpo.scout;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Color;

import androidx.annotation.ColorRes;
import androidx.core.content.ContextCompat;
import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * Every text and control colour against every surface it is drawn on, in light
 * and dark: 4.5:1 for text and 3:1 for control edges (WCAG 2.2 AA).
 */
@RunWith(RobolectricTestRunner.class)
public class ContrastTest {

    private static final int[] SURFACES = {
            R.color.bg, R.color.panel_bg, R.color.sheet_bg, R.color.sheet_row, R.color.dialog_bg,
    };

    @Test
    public void lightColoursPass() {
        check();
    }

    @Test
    @Config(qualifiers = "night")
    public void darkColoursPass() {
        check();
    }

    private static void check() {
        Context context = ApplicationProvider.getApplicationContext();
        for (int surface : SURFACES) {
            for (int text : new int[] {R.color.text, R.color.text_2, R.color.link, R.color.focus, R.color.error}) {
                assertRatio(context, text, surface, 4.5);
            }
            assertRatio(context, R.color.field_stroke, surface, 3.0);
        }
        // The filled button is only on the home page.
        assertRatio(context, R.color.btn_bg, R.color.bg, 3.0);
        assertRatio(context, R.color.btn_text, R.color.btn_bg, 4.5);
        assertRatio(context, R.color.on_focus, R.color.focus, 4.5);
    }

    private static void assertRatio(Context context, @ColorRes int fg, @ColorRes int bg, double min) {
        double a = luminance(ContextCompat.getColor(context, fg));
        double b = luminance(ContextCompat.getColor(context, bg));
        double ratio = (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
        String names = context.getResources().getResourceEntryName(fg) + " on "
                + context.getResources().getResourceEntryName(bg);
        assertTrue(names + " is " + String.format("%.2f", ratio) + ":1", ratio >= min);
    }

    /** WCAG relative luminance. */
    private static double luminance(int color) {
        return 0.2126 * channel(Color.red(color)) + 0.7152 * channel(Color.green(color))
                + 0.0722 * channel(Color.blue(color));
    }

    private static double channel(int value) {
        double c = value / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
