package com.ninpo.scout;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.PersistableBundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.BackEventCompat;
import androidx.activity.OnBackPressedDispatcher;
import androidx.appcompat.widget.Toolbar;
import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.search.SearchView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
public class MainActivityTest {

    private static MainActivity launch() {
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    private static EditText input(MainActivity activity) {
        return ((SearchView) activity.findViewById(R.id.search_view)).getEditText();
    }

    private static void noticeSeen() {
        ApplicationProvider.getApplicationContext().getSharedPreferences("scout", Context.MODE_PRIVATE)
                .edit().putBoolean("privacy_notice_seen", true).commit();
    }

    @Test
    public void resultsListTheCleanedUpItem() {
        MainActivity activity = launch();
        input(activity).setText("Visit hxxps://evil[.]example[.]com/login now");
        LinearLayout results = activity.findViewById(R.id.results);
        assertEquals(1, results.getChildCount());
        View row = results.getChildAt(0);
        assertEquals("https://evil.example.com/login", ((TextView) row.findViewById(R.id.row_title)).getText().toString());
        assertEquals(activity.getString(R.string.type_url), ((TextView) row.findViewById(R.id.row_meta)).getText().toString());
        TextView status = activity.findViewById(R.id.status);
        assertTrue(status.getText().toString().startsWith("Found 1 item."));
    }

    @Test
    public void goKeyOpensTheReport() {
        noticeSeen();
        MainActivity activity = launch();
        input(activity).setText("8.8.8.8");
        input(activity).onEditorAction(EditorInfo.IME_ACTION_GO);
        Intent next = shadowOf(activity).getNextStartedActivityForResult().intent;
        assertEquals("https://www.virustotal.com/gui/search?query=8.8.8.8", next.getDataString());
    }

    @Test
    public void tappingAResultOpensJustThatOne() {
        noticeSeen();
        MainActivity activity = launch();
        input(activity).setText("203.0.113.9 and evil.net");
        LinearLayout results = activity.findViewById(R.id.results);
        assertEquals(2, results.getChildCount());
        results.getChildAt(1).findViewById(R.id.row_card).performClick();
        Intent next = shadowOf(activity).getNextStartedActivityForResult().intent;
        assertEquals("https://www.virustotal.com/gui/search?query=evil.net", next.getDataString());
    }

    private static ActivityController<MainActivity> launchFromShortcut() {
        Intent shortcut = new Intent(MainActivity.ACTION_CHECK_CLIPBOARD)
                .setClass(ApplicationProvider.getApplicationContext(), MainActivity.class);
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class, shortcut).setup();
        // The clipboard can only be read once the window has focus.
        controller.windowFocusChanged(true);
        ShadowLooper.idleMainLooper();
        return controller;
    }

    private static void copy(ClipData clip) {
        ClipboardManager clipboard = (ClipboardManager) ApplicationProvider.getApplicationContext()
                .getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(clip);
    }

    @Test
    public void checkFileShortcutOpensTheSystemFilePicker() {
        Intent shortcut = new Intent(MainActivity.ACTION_CHECK_FILE)
                .setClass(ApplicationProvider.getApplicationContext(), MainActivity.class);
        MainActivity activity = Robolectric.buildActivity(MainActivity.class, shortcut).setup().get();
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, shadowOf(activity).getNextStartedActivityForResult().intent.getAction());
    }

    @Test
    public void shortcutChecksCopiedText() {
        noticeSeen();
        copy(ClipData.newPlainText("copied", "Suspicious sender: billing@paypa1-support.com"));
        MainActivity activity = launchFromShortcut().get();
        assertEquals("Suspicious sender: billing@paypa1-support.com", input(activity).getText().toString());
        Intent next = shadowOf(activity).getNextStartedActivityForResult().intent;
        assertEquals("https://www.virustotal.com/gui/search?query=paypa1-support.com", next.getDataString());
    }

    @Test
    public void shortcutWithNothingCopiedExplains() {
        MainActivity activity = launchFromShortcut().get();
        TextView status = activity.findViewById(R.id.status);
        assertEquals(activity.getString(R.string.clipboard_empty), status.getText().toString());
        assertNull(shadowOf(activity).getNextStartedActivityForResult());
    }

    // Password managers mark copied secrets; those must never reach VirusTotal.
    @Test
    public void textMarkedSensitiveIsNeverPasted() {
        ClipData clip = ClipData.newPlainText("secret", "hunter2.example.com");
        PersistableBundle extras = new PersistableBundle();
        extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
        clip.getDescription().setExtras(extras);
        copy(clip);
        MainActivity activity = launchFromShortcut().get();
        assertEquals("", input(activity).getText().toString());
        TextView status = activity.findViewById(R.id.status);
        assertEquals(activity.getString(R.string.clipboard_sensitive), status.getText().toString());
        assertNull(shadowOf(activity).getNextStartedActivityForResult());
    }

    @Test
    public void shortcutIconAndLabelsLoad() {
        Context context = ApplicationProvider.getApplicationContext();
        assertNotNull(androidx.core.content.ContextCompat.getDrawable(context, R.drawable.ic_shortcut_clipboard));
        assertTrue(context.getString(R.string.shortcut_clipboard_short).length() <= 10);
        assertTrue(context.getString(R.string.shortcut_clipboard_long).length() <= 25);
    }

    @Test
    public void normalLaunchDoesNotTouchTheClipboard() {
        copy(ClipData.newPlainText("copied", "8.8.8.8"));
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        controller.windowFocusChanged(true);
        assertEquals("", input(controller.get()).getText().toString());
    }

    @Test
    public void emptyFieldExplainsInsteadOfOpening() {
        MainActivity activity = launch();
        input(activity).onEditorAction(EditorInfo.IME_ACTION_GO);
        TextView status = activity.findViewById(R.id.status);
        assertEquals(activity.getString(R.string.check_empty_error), status.getText().toString());
        assertEquals(null, shadowOf(activity).getNextStartedActivity());
    }

    /**
     * Runs frames until springs have settled. One long idle would run a single
     * frame, and a spring needs a run of them.
     */
    static void settle() {
        for (int i = 0; i < 150; i++) ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS);
    }

    /**
     * Springs run on a per-thread frame clock that outlives each test's
     * Choreographer, so after an earlier test they may never tick here. Tests
     * that need a page fully open or closed turn animations off, as the
     * system's "Remove animations" setting does; Morph then jumps to the end.
     */
    @Before
    public void animationsOff() throws ReflectiveOperationException {
        setAnimatorScale(0f);
    }

    @After
    public void animationsOn() throws ReflectiveOperationException {
        setAnimatorScale(1f);
    }

    /** ValueAnimator.setDurationScale is hidden from the SDK stubs, so it is called by name. */
    private static void setAnimatorScale(float scale) throws ReflectiveOperationException {
        android.animation.ValueAnimator.class.getMethod("setDurationScale", float.class).invoke(null, scale);
    }

    private static View openRow(MainActivity activity, int row) {
        activity.findViewById(row).findViewById(R.id.row_card).performClick();
        settle();
        View page = activity.findViewById(R.id.page);
        assertEquals(View.VISIBLE, page.getVisibility());
        assertTrue(activity.morph().isOpen());
        return page;
    }

    @Test
    public void formatsRowGrowsIntoTheListOfFormatsAndBackShrinksIt() {
        MainActivity activity = launch();
        View card = activity.findViewById(R.id.row_formats).findViewById(R.id.row_card);
        View page = openRow(activity, R.id.row_formats);
        LinearLayout types = page.findViewById(R.id.types);
        assertEquals(8, types.getChildCount());
        assertEquals(View.GONE, page.findViewById(R.id.privacy_section).getVisibility());
        assertEquals("the row is inside the page while it is open", View.INVISIBLE, card.getVisibility());

        activity.getOnBackPressedDispatcher().onBackPressed();
        settle();
        assertEquals(View.GONE, page.getVisibility());
        assertEquals(View.VISIBLE, card.getVisibility());
        assertTrue(!activity.morph().isOpen());
    }

    @Test
    public void privacyRowOpensThePrivacyNotesAndVirusTotalsNotice() {
        MainActivity activity = launch();
        View page = openRow(activity, R.id.row_privacy);
        assertEquals(View.VISIBLE, page.findViewById(R.id.privacy_section).getVisibility());
        assertEquals(View.GONE, page.findViewById(R.id.types).getVisibility());
        page.findViewById(R.id.privacy_link).findViewById(R.id.row_card).performClick();
        Intent next = shadowOf(activity).getNextStartedActivity();
        assertEquals(VirusTotal.PRIVACY_NOTICE, next.getDataString());
    }

    // A back swipe pulls the page toward its row; letting go springs it open again.
    @Test
    public void predictiveBackSwipeCanBeCancelled() {
        MainActivity activity = launch();
        View page = openRow(activity, R.id.row_formats);
        View body = page.findViewById(R.id.page_body);
        OnBackPressedDispatcher back = activity.getOnBackPressedDispatcher();
        back.dispatchOnBackStarted(new BackEventCompat(0f, 500f, 0f, BackEventCompat.EDGE_LEFT));
        back.dispatchOnBackProgressed(new BackEventCompat(100f, 500f, 0.5f, BackEventCompat.EDGE_LEFT));
        assertTrue("pulled toward the row", body.getTranslationY() > 0f);
        back.dispatchOnBackCancelled();
        settle();
        assertEquals(0f, body.getTranslationY(), 0.5f);
        assertEquals(View.VISIBLE, page.getVisibility());
    }

    @Test
    public void openPageSurvivesRotation() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        openRow(controller.get(), R.id.row_privacy);
        controller.recreate();
        ShadowLooper.idleMainLooper();
        View page = controller.get().findViewById(R.id.page);
        assertEquals(View.VISIBLE, page.getVisibility());
        assertEquals(View.VISIBLE, page.findViewById(R.id.privacy_section).getVisibility());
    }

    @Test
    public void pageOpensOnlyOnceOnDoubleTap() {
        MainActivity activity = launch();
        View row = activity.findViewById(R.id.row_privacy).findViewById(R.id.row_card);
        row.performClick();
        row.performClick();
        settle();
        activity.getOnBackPressedDispatcher().onBackPressed();
        settle();
        assertEquals(View.GONE, activity.findViewById(R.id.page).getVisibility());
    }

    @Test
    public void aboutShowsTheVersionAndLicensesOnce() {
        MainActivity activity = launch();
        Toolbar toolbar = activity.findViewById(R.id.toolbar);
        assertTrue(toolbar.getMenu().performIdentifierAction(R.id.menu_about, 0));
        assertTrue(toolbar.getMenu().performIdentifierAction(R.id.menu_about, 0));
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        assertEquals(1, activity.getSupportFragmentManager().getFragments().stream()
                .filter(f -> f instanceof AboutSheet).count());
        Dialog sheet = ShadowDialog.getLatestDialog();
        TextView version = sheet.findViewById(R.id.about_version);
        assertTrue(version.getText().toString().contains(BuildConfig.VERSION_NAME));
        sheet.findViewById(R.id.licenses_link).findViewById(R.id.row_card).performClick();
        ShadowLooper.idleMainLooper();
        assertTrue(ShadowDialog.getLatestDialog().isShowing());
        assertTrue(ShadowDialog.getLatestDialog() != sheet);
    }
}
