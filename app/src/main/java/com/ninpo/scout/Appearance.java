package com.ninpo.scout;

import android.app.UiModeManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.browser.customtabs.CustomTabsIntent;

/**
 * The Theme setting: System default (the default), Light or Dark. AppCompat
 * applies the mode but forgets it when the app closes, so the choice is saved
 * here and re-applied by {@link ScoutApp} on every launch.
 */
final class Appearance {

    private static final String PREFS = "scout";
    private static final String KEY = "appearance";

    static final int AUTO = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    static final int LIGHT = AppCompatDelegate.MODE_NIGHT_NO;
    static final int DARK = AppCompatDelegate.MODE_NIGHT_YES;

    private Appearance() {}

    static int saved(@NonNull Context context) {
        int mode = prefs(context).getInt(KEY, AUTO);
        return mode == LIGHT || mode == DARK ? mode : AUTO;
    }

    static void apply(@NonNull Context context) {
        AppCompatDelegate.setDefaultNightMode(saved(context));
    }

    /** Saves and applies a choice. Open screens are recreated if the colours change. */
    static void choose(@NonNull Context context, int mode) {
        prefs(context).edit().putInt(KEY, mode).apply();
        tellSystem(context, mode);
        AppCompatDelegate.setDefaultNightMode(mode);
    }

    /**
     * Android 12 and later draw the launch splash screen before the app runs, so
     * they are told the choice too, or a Dark choice would open on a light splash.
     */
    private static void tellSystem(Context context, int mode) {
        if (Build.VERSION.SDK_INT < 31) return;
        UiModeManager uiMode = context.getSystemService(UiModeManager.class);
        if (uiMode == null) return;
        uiMode.setApplicationNightMode(mode == DARK ? UiModeManager.MODE_NIGHT_YES
                : mode == LIGHT ? UiModeManager.MODE_NIGHT_NO
                : UiModeManager.MODE_NIGHT_AUTO);
    }

    /** Whether a mode would show dark colours on this device right now. */
    static boolean isDark(int mode) {
        if (mode == DARK) return true;
        if (mode == LIGHT) return false;
        int system = Resources.getSystem().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return system == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Keeps the report sheet's browser toolbar in step with the app. */
    static int customTabsColorScheme(@NonNull Context context) {
        switch (saved(context)) {
            case LIGHT:
                return CustomTabsIntent.COLOR_SCHEME_LIGHT;
            case DARK:
                return CustomTabsIntent.COLOR_SCHEME_DARK;
            default:
                return CustomTabsIntent.COLOR_SCHEME_SYSTEM;
        }
    }

    /** The choices in the Theme dialog, in order. */
    static final int[] MODES = {AUTO, LIGHT, DARK};

    @StringRes
    static int label(int mode) {
        if (mode == LIGHT) return R.string.theme_light;
        if (mode == DARK) return R.string.theme_dark;
        return R.string.theme_system;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
