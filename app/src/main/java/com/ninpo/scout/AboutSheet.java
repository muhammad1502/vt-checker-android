package com.ninpo.scout;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * About, from the top app bar's menu: version, the VirusTotal disclaimer and the
 * open-source licenses. A fragment, so it survives rotation.
 */
public class AboutSheet extends BottomSheetDialogFragment {

    static final String TAG = "about";

    /**
     * Opens the sheet, unless it is already open. Added at once (showNow), so a
     * second tap in the same frame finds it and a double tap opens one sheet.
     */
    static void show(@NonNull FragmentManager fragments) {
        if (fragments.findFragmentByTag(TAG) == null) new AboutSheet().showNow(fragments, TAG);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        // Open fully: it is shorter than the screen, and a half-open state would cut it off.
        BottomSheetBehavior<?> behavior = dialog.getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.sheet_about, container, false);
        ((TextView) view.findViewById(R.id.about_version))
                .setText(getString(R.string.about_version, BuildConfig.VERSION_NAME));
        View licenses = Rows.set(view.findViewById(R.id.licenses_link), R.drawable.ic_licenses,
                R.string.licenses, 0, R.drawable.ic_chevron);
        Rows.group(view.findViewById(R.id.about_rows));
        Rows.onClick(licenses, v -> showLicenses());
        return view;
    }

    private void showLicenses() {
        String text;
        try (InputStream in = getResources().openRawResource(R.raw.licenses)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            text = new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.licenses)
                .setMessage(text)
                .setPositiveButton(R.string.close, null)
                .show();
    }
}
