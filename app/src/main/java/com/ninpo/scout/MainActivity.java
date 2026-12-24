package com.ninpo.scout;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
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
import androidx.core.widget.NestedScrollView;
import androidx.lifecycle.Lifecycle;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;

/**
 * The home screen: a field to check something right away, how to use the app
 * from other apps, and rows that open the details. Theme and About are in the
 * top app bar's menu.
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

    /** What the line under the field is saying; a change of meaning animates it. */
    private static final int STATUS_HELP = 0;
    private static final int STATUS_FOUND = 1;
    private static final int STATUS_NONE = 2;
    private static final int STATUS_ERROR = 3;

    /** Sent by the "Check copied text" launcher shortcut (res/xml/shortcuts.xml). */
    static final String ACTION_CHECK_CLIPBOARD = "com.ninpo.scout.action.CHECK_CLIPBOARD";

    private final CheckFlow.Session session = new CheckFlow.Session();
    private final ActivityResultLauncher<Intent> report = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> { });

    private NestedScrollView scroll;
    private TextInputLayout inputLayout;
    private TextInputEditText input;
    private TextView status;
    private int statusKind = STATUS_HELP;
    private boolean hasItem;
    private boolean checkClipboardOnFocus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // After super.onCreate: AppCompat applies a chosen theme there, and enabling
        // edge-to-edge first builds the window early, leaving a light page under a dark screen.
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        scroll = findViewById(R.id.scroll);
        inputLayout = findViewById(R.id.input_layout);
        input = findViewById(R.id.input);
        status = findViewById(R.id.status);

        applyInsets();
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.menu_theme) {
                showThemeDialog();
            } else if (item.getItemId() == R.id.menu_about) {
                DetailsSheet.show(getSupportFragmentManager(), DetailsSheet.ABOUT);
            }
            return true;
        });

        // Wraps long links over up to four lines while keeping the keyboard's Go key.
        input.setHorizontallyScrolling(false);
        input.setMaxLines(4);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                updateStatus();
                updateEndIcon();
            }
        });
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO) {
                check(v);
                return true;
            }
            return false;
        });
        updateEndIcon();

        View checkButton = findViewById(R.id.check_button);
        Springs.sinkOnPress(checkButton, 0.96f);
        checkButton.setOnClickListener(this::check);

        Rows.addSteps(findViewById(R.id.steps), STEPS);
        Rows.onClick(Rows.set(findViewById(R.id.row_formats), R.drawable.ic_formats,
                        R.string.types_title, R.string.types_summary, R.drawable.ic_chevron),
                v -> DetailsSheet.show(getSupportFragmentManager(), DetailsSheet.FORMATS));
        Rows.onClick(Rows.set(findViewById(R.id.row_privacy), R.drawable.ic_privacy,
                        R.string.privacy_title, R.string.privacy_summary, R.drawable.ic_chevron),
                v -> DetailsSheet.show(getSupportFragmentManager(), DetailsSheet.PRIVACY));
        Rows.group(findViewById(R.id.details));

        ThemeFade.play(findViewById(android.R.id.content));

        checkClipboardOnFocus = savedInstanceState == null
                && ACTION_CHECK_CLIPBOARD.equals(getIntent().getAction());
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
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
    protected void onRestoreInstanceState(@NonNull Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        updateStatus();
        updateEndIcon();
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

    private void check(View from) {
        CharSequence text = input.getText();
        if (text == null || TextUtils.getTrimmedLength(text) == 0) {
            reject(R.string.check_empty_error);
            input.requestFocus();
            return;
        }
        List<Indicator> found = IndicatorParser.parse(text);
        if (found.isEmpty()) {
            reject(R.string.check_none_error);
            return;
        }
        from.performHapticFeedback(Build.VERSION.SDK_INT >= 30
                ? HapticFeedbackConstants.CONFIRM
                : HapticFeedbackConstants.VIRTUAL_KEY);
        hideKeyboard();
        CheckFlow.start(this, found, session, this);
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
        // Nothing to undo: the text stays in the field.
    }

    /**
     * Shows what will be checked while people type, cleaned up ("Link: https://..."),
     * so they can see a defanged or messy selection was understood. It changes on
     * every keystroke, so TalkBack only announces errors, not these updates.
     */
    private void updateStatus() {
        CharSequence text = input.getText();
        List<Indicator> found = IndicatorParser.parse(text);
        hasItem = !found.isEmpty();
        // Something checkable is in the field, so a tap on Check is likely: start the
        // browser now. Nothing is sent to VirusTotal until the user taps.
        if (hasItem && getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)) {
            session.warmUp(this);
        }
        status.setTextColor(ContextCompat.getColor(this, R.color.text_2));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_NONE);
        status.setMaxLines(Integer.MAX_VALUE);
        if (text == null || TextUtils.getTrimmedLength(text) == 0) {
            setStatus(STATUS_HELP, getString(R.string.check_helper));
        } else if (found.isEmpty()) {
            setStatus(STATUS_NONE, getString(R.string.check_found_none));
        } else if (found.size() == 1) {
            Indicator only = found.get(0);
            status.setMaxLines(3);
            setStatus(STATUS_FOUND, getString(R.string.check_found_one, getString(only.label()), only.value));
        } else {
            setStatus(STATUS_FOUND, getResources().getQuantityString(R.plurals.check_found_many, found.size(), found.size()));
        }
    }

    /** Says why nothing happened: red text, a shake and, on Android 11+, a "rejected" buzz. */
    private void reject(@StringRes int message) {
        status.setMaxLines(Integer.MAX_VALUE);
        status.setTextColor(ContextCompat.getColor(this, R.color.error));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        statusKind = -1; // Every error animates, even the same one twice.
        setStatus(STATUS_ERROR, getString(message));
        Springs.shake(inputLayout);
        if (Build.VERSION.SDK_INT >= 30) inputLayout.performHapticFeedback(HapticFeedbackConstants.REJECT);
    }

    private void setStatus(int kind, CharSequence text) {
        status.setText(text);
        if (kind != statusKind) Springs.rise(status);
        statusKind = kind;
    }

    /** Paste when the field is empty, clear once it has text. */
    private void updateEndIcon() {
        boolean empty = input.getText() == null || input.getText().length() == 0;
        inputLayout.setEndIconDrawable(empty ? R.drawable.ic_paste : R.drawable.ic_clear);
        inputLayout.setEndIconContentDescription(empty ? R.string.paste : R.string.clear_text);
        inputLayout.setEndIconOnClickListener(v -> {
            if (empty) {
                paste();
            } else {
                input.setText(null);
                input.requestFocus();
            }
        });
    }

    /** Puts the clipboard text in the field. Returns false, with a message, if it couldn't. */
    private boolean paste() {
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
        input.setText(text);
        input.setSelection(input.length());
        return true;
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        input.clearFocus();
    }

    /**
     * The top app bar handles the status bar itself. This keeps content clear of
     * side cutouts and the navigation bar, and lets the field scroll above the keyboard.
     */
    private void applyInsets() {
        View root = findViewById(R.id.root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, 0, bars.right, 0);
            return insets;
        });
        ViewCompat.setOnApplyWindowInsetsListener(scroll, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            v.setPadding(0, 0, 0, Math.max(bars.bottom, ime.bottom));
            if (ime.bottom > 0 && input.hasFocus()) {
                v.post(() -> inputLayout.requestRectangleOnScreen(
                        new Rect(0, 0, inputLayout.getWidth(), inputLayout.getHeight() + status.getHeight())));
            }
            return insets;
        });
    }
}
