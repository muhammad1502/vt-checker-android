package com.ninpo.scout;

import static org.junit.Assume.assumeTrue;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import androidx.core.content.ContextCompat;
import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * Renders the screens to PNG files for design review, in light and dark, at large
 * text and at narrow and tablet widths. Skipped unless asked for:
 * <pre>./gradlew testDebugUnitTest -Pscreenshots --tests '*ScreenshotTest'</pre>
 * Output goes to app/build/screenshots/.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h914dp-xxhdpi")
public class ScreenshotTest {

    private static final java.util.List<ActivityController<?>> OPEN = new java.util.ArrayList<>();

    @Before
    public void onlyWhenAsked() {
        assumeTrue(Boolean.getBoolean("scout.screenshots"));
    }

    /** Closes every screen a test opened, so a later theme change can't reach it. */
    @org.junit.After
    public void closeEverything() {
        for (ActivityController<?> controller : OPEN) {
            controller.pause().stop().destroy();
        }
        OPEN.clear();
        ShadowLooper.idleMainLooper();
    }

    private static <T extends android.app.Activity> T open(ActivityController<T> controller) {
        OPEN.add(controller);
        return controller.setup().get();
    }

    @Test
    public void homeLight() throws IOException {
        captureHome("home-light", null);
    }

    @Test
    @Config(qualifiers = "+night")
    public void homeDark() throws IOException {
        captureHome("home-dark", null);
    }

    @Test
    public void homeWithLink() throws IOException {
        captureHome("home-typed-link", "Visit hxxps://evil[.]example[.]com/login now");
    }

    @Test
    @Config(qualifiers = "+night")
    public void homeWithSeveralItemsDark() throws IOException {
        captureHome("home-typed-several-dark", "203.0.113.9 and evil.net");
    }

    // Inter is subset to Latin; other scripts should fall back to system fonts.
    @Test
    public void homeNonLatinText() throws IOException {
        captureHome("home-non-latin", "пример.рф ελληνικά 例え.jp");
    }

    @Test
    public void homeLargeText() throws IOException {
        RuntimeEnvironment.setFontScale(2f);
        captureHome("home-font-200", null);
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    public void homeNarrow() throws IOException {
        captureHome("home-320dp", null);
    }

    @Test
    @Config(qualifiers = "w840dp-h1200dp-xhdpi")
    public void homeTablet() throws IOException {
        captureHome("home-tablet", null);
    }

    // Light device, Theme set to Dark: the app must render dark anyway.
    @Test
    public void homeChosenDarkOnALightDevice() throws IOException {
        Appearance.choose(ApplicationProvider.getApplicationContext(), Appearance.DARK);
        try {
            captureHome("home-chosen-dark", null);
        } finally {
            Appearance.choose(ApplicationProvider.getApplicationContext(), Appearance.AUTO);
        }
    }

    @Test
    public void themeDialog() throws IOException {
        MainActivity activity = open(Robolectric.buildActivity(MainActivity.class));
        ((androidx.appcompat.widget.Toolbar) activity.findViewById(R.id.toolbar))
                .getMenu().performIdentifierAction(R.id.menu_theme, 0);
        ShadowLooper.idleMainLooper();
        save(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "dialog-theme-light", 0xFF8E8E93);
    }

    /** Scrolled down: the large title has shrunk into the top app bar, which has lifted. */
    @Test
    public void homeScrolled() throws IOException {
        MainActivity activity = open(Robolectric.buildActivity(MainActivity.class));
        ((com.google.android.material.appbar.AppBarLayout) activity.findViewById(R.id.app_bar)).setExpanded(false, false);
        activity.findViewById(R.id.scroll).scrollTo(0, 10_000);
        ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
        save(activity.getWindow().getDecorView(), "home-scrolled-screen", ContextCompat.getColor(activity, R.color.bg));
    }

    @Test
    public void formatsPageLight() throws IOException {
        capturePage("page-formats-light", R.id.row_formats, 1f);
    }

    @Test
    @Config(qualifiers = "+night")
    public void privacyPageDark() throws IOException {
        capturePage("page-privacy-dark", R.id.row_privacy, 1f);
    }

    /** Frames of the row growing into its page, to check the container transform. */
    @Test
    public void pageGrowingFromItsRow() throws IOException {
        for (float p : new float[] {0.15f, 0.4f, 0.7f}) {
            capturePage("page-morph-" + Math.round(p * 100), R.id.row_formats, p);
        }
    }

    @Test
    public void aboutSheetLight() throws IOException {
        MainActivity activity = open(Robolectric.buildActivity(MainActivity.class));
        AboutSheet.show(activity.getSupportFragmentManager());
        // Let the fragment attach and the sheet finish sliding up.
        ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS);
        Dialog dialog = ShadowDialog.getLatestDialog();
        save(dialog.getWindow().getDecorView(), "sheet-about-light", 0xFF8E8E93);
    }

    @Test
    public void privacyNotice() throws IOException {
        captureCheck("dialog-notice-light", "8.8.8.8", false);
    }

    @Test
    @Config(qualifiers = "+night")
    public void pickerDark() throws IOException {
        captureCheck("dialog-picker-dark", "Blocked hxxp://bad[.]example.com/x from 203.0.113.9, payload "
                + "44d88612fea8a8f36de82e1278abb02f", true);
    }

    @Test
    public void pickerLight() throws IOException {
        captureCheck("dialog-picker-light", "203.0.113.9 and evil.net", true);
    }

    @Test
    public void warningSigns() throws IOException {
        captureCheck("dialog-warning-light", "Your parcel is held: https://usps.com-redelivery.top/track", true);
    }

    @Test
    @Config(qualifiers = "+night")
    public void warningSignsDark() throws IOException {
        captureCheck("dialog-warning-dark", "https://www.bank.com@xn--pypal-4ve.com/login", true);
    }

    @Test
    public void nothingFound() throws IOException {
        captureCheck("dialog-nothing-light", "see you at lunch", true);
    }

    private static void captureHome(String name, String typed) throws IOException {
        MainActivity activity = open(Robolectric.buildActivity(MainActivity.class));
        int bg = ContextCompat.getColor(activity, R.color.bg);
        View root = activity.getWindow().getDecorView();
        if (typed != null) {
            // Typing happens in the open search view.
            com.google.android.material.search.SearchView search = activity.findViewById(R.id.search_view);
            search.show();
            search.setText(typed);
            MainActivityTest.settle();
            save(root, name + "-screen", bg);
            return;
        }
        ShadowLooper.idleMainLooper();
        save(root, name + "-screen", bg);
        // The whole scrolling page.
        save(activity.findViewById(R.id.content), name + "-page", bg);
    }

    private static void capturePage(String name, int row, float progress) throws IOException {
        MainActivity activity = open(Robolectric.buildActivity(MainActivity.class));
        activity.findViewById(row).findViewById(R.id.row_card).performClick();
        MainActivityTest.settle();
        if (progress < 1f) activity.morph().setProgress(progress);
        saveWindow(activity, name);
    }

    /**
     * Renders the window the way a device does, in hardware. The page's rounded
     * clip during the morph is a RenderNode outline, which a software View.draw ignores.
     */
    private static void saveWindow(android.app.Activity activity, String name) throws IOException {
        System.setProperty("robolectric.pixelCopyRenderMode", "hardware");
        try {
            View decor = activity.getWindow().getDecorView();
            Bitmap bitmap = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
            int[] result = {-1};
            android.view.PixelCopy.request(activity.getWindow(), bitmap, r -> result[0] = r,
                    new android.os.Handler(android.os.Looper.getMainLooper()));
            ShadowLooper.idleMainLooper();
            if (result[0] != android.view.PixelCopy.SUCCESS) throw new IOException("PixelCopy failed: " + result[0]);
            write(bitmap, name);
        } finally {
            System.clearProperty("robolectric.pixelCopyRenderMode");
        }
    }

    private static void captureCheck(String name, String text, boolean noticeSeen) throws IOException {
        Context app = ApplicationProvider.getApplicationContext();
        app.getSharedPreferences("scout", Context.MODE_PRIVATE)
                .edit().putBoolean("privacy_notice_seen", noticeSeen).commit();
        android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_PROCESS_TEXT)
                .setClass(app, CheckActivity.class)
                .setType("text/plain")
                .putExtra(android.content.Intent.EXTRA_PROCESS_TEXT, text);
        CheckActivity activity = open(Robolectric.buildActivity(CheckActivity.class, intent));
        ShadowLooper.idleMainLooper();
        Dialog dialog = ShadowDialog.getLatestDialog();
        View decor = dialog.getWindow().getDecorView();
        // Show the dialog over a mid-grey "app" so its edges are visible.
        save(decor, name, 0xFF8E8E93);
    }

    private static void save(View view, String name, int background) throws IOException {
        if (view.getWidth() == 0 || view.getHeight() == 0) {
            view.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST));
            view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
        }
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(background);
        view.draw(canvas);
        write(bitmap, name);
    }

    private static void write(Bitmap bitmap, String name) throws IOException {
        File dir = new File(System.getProperty("scout.screenshotDir", "build/screenshots"));
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("can't create " + dir);
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
