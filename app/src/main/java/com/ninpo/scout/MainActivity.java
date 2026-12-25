package com.ninpo.scout;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.BackEventCompat;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.Lifecycle;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.search.SearchBar;
import com.google.android.material.search.SearchView;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The home screen: a search bar to check something right away, how to use the
 * app from other apps, and rows that open pages of detail. Theme and About are in
 * the top app bar's menu.
 *
 * <p>Everything opens from what was tapped: the search bar expands into the
 * search view, and a row grows into its page (Morph).
 */
public class MainActivity extends AppCompatActivity implements CheckFlow.Host {

    /**
     * ClipDescription.EXTRA_IS_SENSITIVE, written out because the constant is API 33+
     * while apps were asked to set the same key on older versions too.
     */
    private static final String EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE";

    private static final int[][] STEPS = {
            {R.string.step_1_title, R.string.step_1_body},
            {R.string.step_2_title, R.string.step_2_body},
            {R.string.step_3_title, R.string.step_3_body},
    };

    private static final int[][] TYPES = {
            {R.string.types_links, R.string.types_links_meta},
            {R.string.types_domains, R.string.types_domains_meta},
            {R.string.types_ips, R.string.types_ips_meta},
            {R.string.types_hashes, R.string.types_hashes_meta},
            {R.string.types_defanged, R.string.types_defanged_meta},
            {R.string.types_files, R.string.types_files_meta},
            {R.string.types_qr, R.string.types_qr_meta},
            {R.string.flags_title, R.string.types_flags_meta},
    };

    /** What the line over the results is saying; a change of meaning animates it. */
    private static final int STATUS_HELP = 0;
    private static final int STATUS_FOUND = 1;
    private static final int STATUS_NONE = 2;
    private static final int STATUS_ERROR = 3;

    /** Which row's page is open. */
    private static final int PAGE_NONE = 0;
    private static final int PAGE_FORMATS = 1;
    private static final int PAGE_PRIVACY = 2;
    private static final String STATE_PAGE = "page";

    /** Sent by the "Check copied text" launcher shortcut (res/xml/shortcuts.xml). */
    static final String ACTION_CHECK_CLIPBOARD = "com.ninpo.scout.action.CHECK_CLIPBOARD";
    static final String ACTION_SCAN_QR = "com.ninpo.scout.action.SCAN_QR";
    static final String ACTION_CHECK_FILE = "com.ninpo.scout.action.CHECK_FILE";

    private final CheckFlow.Session session = new CheckFlow.Session();
    /** "Check a file": the system file picker, which needs no storage permission. */
    private final ActivityResultLauncher<String[]> pickFile = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null) return;
                FileHash.read(this, uri, hash -> {
                    if (hash == null) {
                        message(R.string.nothing_title, getString(R.string.file_unreadable));
                    } else {
                        start(findViewById(R.id.row_file), Collections.singletonList(hash));
                    }
                });
            });
    private final ActivityResultLauncher<Intent> report = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> { });

    private SearchBar searchBar;
    private SearchView searchView;
    private EditText input;
    private TextView status;
    private LinearLayout results;
    private List<String> shownResults = Collections.emptyList();
    private int statusKind = STATUS_HELP;
    private boolean hasItem;
    private boolean checkClipboardOnFocus;

    private Morph morph;
    private int openPage = PAGE_NONE;
    private final OnBackPressedCallback pageBack = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackProgressed(@NonNull BackEventCompat backEvent) {
            morph.backProgress(backEvent.getProgress());
        }

        @Override
        public void handleOnBackPressed() {
            closePage();
        }

        @Override
        public void handleOnBackCancelled() {
            morph.backCancelled();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // After super.onCreate: AppCompat applies a chosen theme there, and enabling
        // edge-to-edge first builds the window early, leaving a light page under a dark screen.
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        searchBar = findViewById(R.id.search_bar);
        searchView = findViewById(R.id.search_view);
        input = searchView.getEditText();
        status = findViewById(R.id.status);
        results = findViewById(R.id.results);

        applyInsets();
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.menu_theme) {
                showThemeDialog();
            } else if (item.getItemId() == R.id.menu_history) {
                toggleHistory(item);
            } else if (item.getItemId() == R.id.menu_about) {
                AboutSheet.show(getSupportFragmentManager());
            }
            return true;
        });
        toolbar.getMenu().findItem(R.id.menu_history).setChecked(History.isEnabled(this));

        setUpSearch();

        Rows.addSteps(findViewById(R.id.steps), STEPS);
        View formats = Rows.set(findViewById(R.id.row_formats), R.drawable.ic_formats,
                R.string.types_title, R.string.types_summary, R.drawable.ic_chevron);
        View privacy = Rows.set(findViewById(R.id.row_privacy), R.drawable.ic_privacy,
                R.string.privacy_title, R.string.privacy_summary, R.drawable.ic_chevron);
        Rows.onClick(formats, v -> showPage(PAGE_FORMATS, true));
        Rows.onClick(privacy, v -> showPage(PAGE_PRIVACY, true));
        Rows.group(findViewById(R.id.details));
        View file = Rows.set(findViewById(R.id.row_file), R.drawable.ic_file,
                R.string.file_title, R.string.file_meta, R.drawable.ic_chevron);
        View qr = Rows.set(findViewById(R.id.row_qr), R.drawable.ic_qr,
                R.string.qr_title, R.string.qr_meta, R.drawable.ic_chevron);
        Rows.onClick(file, v -> pickFile.launch(new String[] {"*/*"}));
        Rows.onClick(qr, this::scanQr);
        Rows.group(findViewById(R.id.ways));
        setUpPage();

        ThemeFade.play(findViewById(android.R.id.content));

        if (savedInstanceState != null) {
            int page = savedInstanceState.getInt(STATE_PAGE, PAGE_NONE);
            if (page != PAGE_NONE) showPage(page, false);
        }
        checkClipboardOnFocus = savedInstanceState == null
                && ACTION_CHECK_CLIPBOARD.equals(getIntent().getAction());
        if (savedInstanceState == null) openShortcut(getIntent());
    }

    private void setUpSearch() {
        searchView.setupWithSearchBar(searchBar);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_GO);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                updateResults();
            }
        });
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO) {
                check(v);
                return true;
            }
            return false;
        });
        searchView.inflateMenu(R.menu.search);
        searchView.setOnMenuItemClickListener(item ->
                item.getItemId() == R.id.menu_paste ? paste() : confirmClearHistory());
        searchBar.setOnMenuItemClickListener(item -> paste());
        // The bar only offers Paste; Clear history belongs to the open search.
        searchBar.getMenu().findItem(R.id.menu_clear_history).setVisible(false);
        // The bar keeps showing what was typed, so it is there when the search reopens.
        searchView.addTransitionListener((view, previous, state) -> {
            if (state == SearchView.TransitionState.HIDDEN) searchBar.setText(searchView.getText());
            // A check made from another app may have added to the history since.
            if (state == SearchView.TransitionState.SHOWING) updateResults();
        });
        updateResults();
    }

    private void setUpPage() {
        morph = new Morph(findViewById(R.id.page), findViewById(R.id.page_body),
                findViewById(R.id.page_origin), this::pageClosed);
        getOnBackPressedDispatcher().addCallback(this, pageBack);
        MaterialToolbar pageToolbar = findViewById(R.id.page_toolbar);
        pageToolbar.setNavigationOnClickListener(v -> closePage());
        Rows.addRows(findViewById(R.id.types), TYPES);
        View link = Rows.set(findViewById(R.id.privacy_link), 0, R.string.privacy_link, 0,
                R.drawable.ic_open_external);
        link.setContentDescription(getString(R.string.opens_in_browser, getString(R.string.privacy_link)));
        Rows.onClick(link, v -> CheckFlow.open(this, VirusTotal.PRIVACY_NOTICE));
        Rows.group(findViewById(R.id.privacy_rows));
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        openShortcut(intent);
        if (ACTION_CHECK_CLIPBOARD.equals(intent.getAction())) {
            checkClipboardOnFocus = true;
            if (hasWindowFocus()) onWindowFocusChanged(true);
        }
    }

    /**
     * Android 10 and later only let the app in focus read the clipboard, so the
     * shortcut's check waits until the window has focus.
     */
    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus || !checkClipboardOnFocus) return;
        checkClipboardOnFocus = false;
        if (paste()) check(input);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_PAGE, openPage);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (hasItem) session.warmUp(this);
    }

    @Override
    protected void onStop() {
        // Don't hold the browser awake while the app is in the background.
        session.coolDown();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        session.end();
        super.onDestroy();
    }

    /** The keyboard's Go key: checks what was found, or says why it can't. */
    private void check(View from) {
        CharSequence text = input.getText();
        if (text == null || TextUtils.getTrimmedLength(text) == 0) {
            reject(R.string.check_empty_error);
            return;
        }
        List<Indicator> found = IndicatorParser.parse(text);
        if (found.isEmpty()) {
            reject(R.string.check_none_error);
            return;
        }
        start(from, found);
    }

    private void start(View from, List<Indicator> found) {
        from.performHapticFeedback(Build.VERSION.SDK_INT >= 30
                ? HapticFeedbackConstants.CONFIRM
                : HapticFeedbackConstants.VIRTUAL_KEY);
        searchView.clearFocusAndHideKeyboard();
        CheckFlow.start(this, found, session, this);
    }

    /** Opens a row's page, growing it out of the row. */
    private void showPage(int page, boolean animate) {
        if (morph.isOpen()) return;
        openPage = page;
        findViewById(R.id.types).setVisibility(page == PAGE_FORMATS ? View.VISIBLE : View.GONE);
        findViewById(R.id.privacy_section).setVisibility(page == PAGE_PRIVACY ? View.VISIBLE : View.GONE);
        MaterialToolbar pageToolbar = findViewById(R.id.page_toolbar);
        pageToolbar.setTitle(page == PAGE_FORMATS ? R.string.types_title : R.string.privacy_title);
        findViewById(R.id.page_scroll).scrollTo(0, 0);
        int row = page == PAGE_FORMATS ? R.id.row_formats : R.id.row_privacy;
        morph.open(findViewById(row).findViewById(R.id.row_card), animate);
        pageBack.setEnabled(true);
        // The screen underneath is covered: TalkBack announces the page and stays on
        // it, and keyboard focus moves to its Back button.
        ViewCompat.setAccessibilityPaneTitle(findViewById(R.id.page), pageToolbar.getTitle());
        setHomeHidden(true);
        for (int i = 0; i < pageToolbar.getChildCount(); i++) {
            if (pageToolbar.getChildAt(i) instanceof ImageButton) pageToolbar.getChildAt(i).requestFocus();
        }
    }

    private void closePage() {
        morph.close();
    }

    private void pageClosed() {
        int row = openPage == PAGE_FORMATS ? R.id.row_formats : R.id.row_privacy;
        openPage = PAGE_NONE;
        pageBack.setEnabled(false);
        setHomeHidden(false);
        findViewById(row).findViewById(R.id.row_card).requestFocus();
    }

    private void setHomeHidden(boolean hidden) {
        int mode = hidden ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO;
        findViewById(R.id.app_bar).setImportantForAccessibility(mode);
        findViewById(R.id.scroll).setImportantForAccessibility(mode);
    }

    @VisibleForTesting
    Morph morph() {
        return morph;
    }

    /** The app icon's "Scan QR" and "Check file" shortcuts. */
    private void openShortcut(Intent intent) {
        if (ACTION_SCAN_QR.equals(intent.getAction())) {
            scanQr(findViewById(R.id.row_qr));
        } else if (ACTION_CHECK_FILE.equals(intent.getAction())) {
            pickFile.launch(new String[] {"*/*"});
        }
    }

    /** "System default", "Light" or "Dark": radio buttons in a dialog, the Android pattern. */
    private void showThemeDialog() {
        CharSequence[] labels = new CharSequence[Appearance.MODES.length];
        int checked = 0;
        int saved = Appearance.saved(this);
        for (int i = 0; i < labels.length; i++) {
            labels[i] = getString(Appearance.label(Appearance.MODES[i]));
            if (Appearance.MODES[i] == saved) checked = i;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.theme)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    chooseAppearance(Appearance.MODES[which]);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @VisibleForTesting
    void chooseAppearance(int mode) {
        if (mode == Appearance.saved(this)) return;
        boolean darkNow = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        // The screen is rebuilt in the new colours; fade from a picture of the old one.
        if (Appearance.isDark(mode) != darkNow) ThemeFade.capture(findViewById(android.R.id.content));
        Appearance.choose(this, mode);
    }

    @Override
    public void openReport(@NonNull String url) {
        session.coolDown();
        try {
            report.launch(CheckFlow.reportIntent(this, url));
        } catch (ActivityNotFoundException e) {
            CheckFlow.noBrowser(this);
        }
    }

    @Override
    public void cancelled() {
        // Nothing to undo: the text stays in the search.
    }

    /**
     * Lists what will be checked while people type, cleaned up, so they can see a
     * defanged or messy selection was understood, and tap the one to check. The
     * line above changes on every keystroke, so TalkBack only announces errors.
     */
    private void updateResults() {
        CharSequence text = input.getText();
        List<Indicator> found = IndicatorParser.parse(text);
        hasItem = !found.isEmpty();
        // Something checkable is in the field, so a tap on it is likely: start the
        // browser now. Nothing is sent to VirusTotal until the user taps.
        if (hasItem && getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)) {
            session.warmUp(this);
        }
        boolean empty = text == null || TextUtils.getTrimmedLength(text) == 0;
        searchView.getToolbar().getMenu().findItem(R.id.menu_paste).setVisible(text == null || text.length() == 0);
        status.setTextColor(ContextCompat.getColor(this, R.color.text_2));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_NONE);
        if (empty) {
            setStatus(STATUS_HELP, getString(R.string.check_helper));
        } else if (found.isEmpty()) {
            setStatus(STATUS_NONE, getString(R.string.check_found_none));
        } else {
            setStatus(STATUS_FOUND, getResources().getQuantityString(R.plurals.check_found_many, found.size(), found.size()));
        }
        // With nothing typed, the list shows recent checks instead.
        List<Indicator> recent = empty ? History.list(this) : Collections.emptyList();
        boolean showingRecent = !recent.isEmpty();
        findViewById(R.id.recent_title).setVisibility(showingRecent ? View.VISIBLE : View.GONE);
        searchView.getToolbar().getMenu().findItem(R.id.menu_clear_history).setVisible(showingRecent);
        showResults(showingRecent ? recent : found, showingRecent);
    }

    /** One row per item; rows that are new since the last keystroke rise in. */
    private void showResults(List<Indicator> found, boolean recent) {
        List<String> values = new ArrayList<>();
        for (Indicator item : found) values.add((recent ? "recent " : "found ") + item.value);
        if (values.equals(shownResults)) return;
        results.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        for (Indicator item : found) {
            View row = inflater.inflate(R.layout.item_row, results, false);
            String label = getString(item.label());
            List<String> flags = LinkFlags.of(this, item);
            String meta = flags.isEmpty() ? label
                    : label + " · " + getResources().getQuantityString(R.plurals.flags_count, flags.size(), flags.size());
            View card = Rows.set(row, recent ? R.drawable.ic_history : 0, item.value, meta,
                    R.drawable.ic_open_external);
            if (!flags.isEmpty()) {
                ((TextView) row.findViewById(R.id.row_meta)).setTextColor(ContextCompat.getColor(this, R.color.error));
            }
            TextView title = row.findViewById(R.id.row_title);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            title.setTextDirection(View.TEXT_DIRECTION_LTR);
            card.setContentDescription(getString(R.string.opens_in_browser, meta + " " + item.value));
            Rows.onClick(card, v -> start(v, Collections.singletonList(item)));
            if (recent) {
                card.setOnLongClickListener(v -> {
                    confirmRemove(item);
                    return true;
                });
                ViewCompat.addAccessibilityAction(card, getString(R.string.history_remove), (v, args) -> {
                    confirmRemove(item);
                    return true;
                });
            }
            results.addView(row);
            if (!shownResults.contains(values.get(results.getChildCount() - 1))) Springs.rise(row);
        }
        Rows.group(results);
        shownResults = values;
    }

    private void confirmRemove(Indicator item) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.history_remove)
                .setMessage(item.value)
                .setPositiveButton(R.string.history_remove_confirm, (d, w) -> {
                    History.remove(this, item);
                    updateResults();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private boolean confirmClearHistory() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.history_clear)
                .setMessage(R.string.history_clear_body)
                .setPositiveButton(R.string.history_clear_confirm, (d, w) -> {
                    History.clear(this);
                    updateResults();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
        return true;
    }

    /** "Keep history" in the menu. Turning it off forgets what was kept, so it asks first. */
    private void toggleHistory(android.view.MenuItem item) {
        if (!History.isEnabled(this)) {
            History.setEnabled(this, true);
            item.setChecked(true);
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.history_off_title)
                .setMessage(R.string.history_off_body)
                .setPositiveButton(R.string.history_off_confirm, (d, w) -> {
                    History.setEnabled(this, false);
                    item.setChecked(false);
                    updateResults();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /**
     * Scans with Google Play services' own scanner screen, so the app needs no
     * camera permission and never sees the camera.
     */
    private void scanQr(View from) {
        GmsBarcodeScannerOptions options = new GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .enableAutoZoom()
                .build();
        GmsBarcodeScanning.getClient(this, options).startScan()
                .addOnSuccessListener(code -> scanned(from, code.getRawValue()))
                .addOnFailureListener(e -> message(0, getString(R.string.qr_unavailable)));
    }

    @VisibleForTesting
    void scanned(View from, String raw) {
        List<Indicator> found = IndicatorParser.parse(raw == null ? "" : raw);
        if (found.isEmpty()) {
            String shown = raw == null ? "" : raw.length() > 300 ? raw.substring(0, 300) + "…" : raw;
            message(R.string.qr_nothing_title, getString(R.string.qr_nothing_body, shown));
        } else {
            start(from, found);
        }
    }

    private void message(@StringRes int title, CharSequence body) {
        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(this)
                .setMessage(body)
                .setPositiveButton(R.string.ok, null);
        if (title != 0) dialog.setTitle(title);
        dialog.show();
    }

    /** Says why nothing happened: red text, a shake and, on Android 11+, a "rejected" buzz. */
    private void reject(@StringRes int message) {
        status.setTextColor(ContextCompat.getColor(this, R.color.error));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        statusKind = -1; // Every error animates, even the same one twice.
        setStatus(STATUS_ERROR, getString(message));
        Springs.shake(input);
        if (Build.VERSION.SDK_INT >= 30) input.performHapticFeedback(HapticFeedbackConstants.REJECT);
    }

    private void setStatus(int kind, CharSequence text) {
        status.setText(text);
        if (kind != statusKind) Springs.rise(status);
        statusKind = kind;
    }

    /**
     * Opens the search with the clipboard text in it. Returns false, with a message,
     * if it couldn't.
     */
    private boolean paste() {
        if (!searchView.isShowing()) searchView.show();
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            reject(R.string.clipboard_empty);
            return false;
        }
        // Password managers and keyboards flag copied secrets. Never paste those:
        // whatever is checked gets scanned and shared by VirusTotal.
        ClipDescription description = clip.getDescription();
        if (description != null && description.getExtras() != null
                && description.getExtras().getBoolean(EXTRA_IS_SENSITIVE)) {
            reject(R.string.clipboard_sensitive);
            return false;
        }
        CharSequence text = clip.getItemAt(0).coerceToText(this);
        if (TextUtils.getTrimmedLength(text) == 0) {
            reject(R.string.clipboard_empty);
            return false;
        }
        searchView.setText(text);
        input.setSelection(input.length());
        return true;
    }

    /**
     * The top app bars handle the status bar themselves. This keeps content clear
     * of side cutouts and the navigation bar.
     */
    private void applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, 0, bars.right, 0);
            return insets;
        });
        for (int id : new int[] {R.id.scroll, R.id.page_scroll, R.id.results_scroll}) {
            ViewCompat.setOnApplyWindowInsetsListener(findViewById(id), (v, insets) -> {
                Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(0, 0, 0, bars.bottom);
                return insets;
            });
        }
    }
}
