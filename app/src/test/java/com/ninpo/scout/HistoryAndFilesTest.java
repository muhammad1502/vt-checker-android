package com.ninpo.scout;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.search.SearchView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowLooper;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

@RunWith(RobolectricTestRunner.class)
public class HistoryAndFilesTest {

    private final Context app = ApplicationProvider.getApplicationContext();

    @Before
    public void noticeSeen() {
        app.getSharedPreferences("scout", Context.MODE_PRIVATE).edit().putBoolean("privacy_notice_seen", true).commit();
    }

    private static Indicator domain(String value) {
        return new Indicator(Indicator.Type.DOMAIN, value);
    }

    @Test
    public void historyKeepsNewestFirstOnceAndCapsAtTwenty() {
        for (int i = 0; i < 25; i++) History.add(app, domain("site" + i + ".com"));
        History.add(app, domain("site20.com"));
        assertEquals(History.MAX, History.list(app).size());
        assertEquals("site20.com", History.list(app).get(0).value);
        assertEquals(1, History.list(app).stream().filter(x -> x.value.equals("site20.com")).count());
        History.remove(app, domain("site20.com"));
        assertEquals("site24.com", History.list(app).get(0).value);
    }

    @Test
    public void turningHistoryOffForgetsAndStopsKeeping() {
        History.add(app, domain("a.com"));
        History.setEnabled(app, false);
        assertTrue(History.list(app).isEmpty());
        History.add(app, domain("b.com"));
        assertTrue(History.list(app).isEmpty());
    }

    @Test
    public void historyIsLeftOutOfBackups() throws Exception {
        String rules = new String(java.nio.file.Files.readAllBytes(
                new File("src/main/res/xml/data_extraction_rules.xml").toPath()), StandardCharsets.UTF_8);
        assertTrue(rules.contains("path=\"" + History.FILE + ".xml\""));
    }

    @Test
    public void checksAreRememberedAndShownWhenTheSearchOpensEmpty() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        SearchView search = activity.findViewById(R.id.search_view);
        search.getEditText().setText("8.8.8.8");
        LinearLayout results = activity.findViewById(R.id.results);
        results.getChildAt(0).findViewById(R.id.row_card).performClick();
        assertEquals("8.8.8.8", History.list(app).get(0).value);

        search.getEditText().setText("");
        assertEquals(View.VISIBLE, activity.findViewById(R.id.recent_title).getVisibility());
        assertEquals("8.8.8.8", ((TextView) results.getChildAt(0).findViewById(R.id.row_title)).getText().toString());
    }

    @Test
    public void sha256MatchesTheStandardTestVector() throws Exception {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                FileHash.sha256(new ByteArrayInputStream("abc".getBytes(StandardCharsets.US_ASCII))));
    }

    @Test
    public void sharedFileIsCheckedByItsFingerprintOnly() throws Exception {
        File file = new File(app.getCacheDir(), "invoice.pdf");
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write("abc".getBytes(StandardCharsets.US_ASCII));
        }
        Intent share = new Intent(Intent.ACTION_SEND).setClass(app, CheckActivity.class)
                .setType("application/pdf").putExtra(Intent.EXTRA_STREAM, Uri.fromFile(file));
        CheckActivity activity = Robolectric.buildActivity(CheckActivity.class, share).setup().get();
        // The fingerprint is worked out on a background thread.
        for (int i = 0; i < 50 && shadowOf(activity).peekNextStartedActivityForResult() == null; i++) {
            Thread.sleep(20);
            ShadowLooper.idleMainLooper();
        }
        Intent next = shadowOf(activity).getNextStartedActivityForResult().intent;
        assertEquals("https://www.virustotal.com/gui/search?query="
                + "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", next.getDataString());
    }

    @Test
    public void sharedTextStillWinsOverAnAttachedFile() {
        Intent share = new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, "evil.net");
        assertNull(CheckActivity.sharedFile(new Intent(Intent.ACTION_VIEW)));
        assertEquals("evil.net", CheckActivity.selectedText(share).toString());
    }

    @Test
    public void qrCodeWithALinkChecksItAndPlainTextExplains() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        activity.scanned(activity.findViewById(R.id.row_qr), "HELLO WORLD");
        ShadowLooper.idleMainLooper();
        assertNull(shadowOf(activity).getNextStartedActivityForResult());
        activity.scanned(activity.findViewById(R.id.row_qr), "https://pay-toll.example.top/x");
        // The .top ending is a warning sign, so the warning comes first.
        androidx.appcompat.app.AlertDialog warning =
                (androidx.appcompat.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        warning.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        Intent next = shadowOf(activity).getNextStartedActivityForResult().intent;
        assertTrue(next.getDataString().startsWith("https://www.virustotal.com/gui/search?query=https"));
        assertEquals(Collections.singletonList("https://pay-toll.example.top/x"),
                History.list(app).stream().map(x -> x.value).collect(java.util.stream.Collectors.toList()));
    }
}
