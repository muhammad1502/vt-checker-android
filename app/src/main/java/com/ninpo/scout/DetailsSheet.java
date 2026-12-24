package com.ninpo.scout;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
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
 * A sheet with one topic the home screen leaves out: what can be checked, the
 * full privacy notes, or About (version and open-source licenses). A fragment,
 * so it survives rotation.
 */
public class DetailsSheet extends BottomSheetDialogFragment {

    static final String TAG = "details";
    static final int FORMATS = 0;
    static final int PRIVACY = 1;
    static final int ABOUT = 2;

    private static final String ARG_TOPIC = "topic";

    private static final int[][] TYPES = {
            {R.string.types_links, R.string.types_links_meta},
            {R.string.types_domains, R.string.types_domains_meta},
            {R.string.types_ips, R.string.types_ips_meta},
            {R.string.types_hashes, R.string.types_hashes_meta},
            {R.string.types_defanged, R.string.types_defanged_meta},
    };

    /** Opens a topic, unless a sheet is already open (a double tap opens one). */
    static void show(@NonNull FragmentManager fragments, int topic) {
        if (fragments.findFragmentByTag(TAG) != null) return;
        DetailsSheet sheet = new DetailsSheet();
        Bundle args = new Bundle();
        args.putInt(ARG_TOPIC, topic);
        sheet.setArguments(args);
        sheet.show(fragments, TAG);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        // Open fully: each topic is shorter than the screen, and a half-open first
        // state would hide part of it.
        BottomSheetBehavior<?> behavior = dialog.getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.sheet_details, container, false);
        int topic = requireArguments().getInt(ARG_TOPIC);
        TextView title = view.findViewById(R.id.sheet_title);
        View types = view.findViewById(R.id.types);
        View privacy = view.findViewById(R.id.privacy_section);
        View about = view.findViewById(R.id.about_section);
        types.setVisibility(topic == FORMATS ? View.VISIBLE : View.GONE);
        privacy.setVisibility(topic == PRIVACY ? View.VISIBLE : View.GONE);
        about.setVisibility(topic == ABOUT ? View.VISIBLE : View.GONE);
        // About leads with the app's name and icon, so it needs no title of its own.
        title.setVisibility(topic == ABOUT ? View.GONE : View.VISIBLE);

        if (topic == FORMATS) {
            title.setText(R.string.types_title);
            Rows.addRows((LinearLayout) types, TYPES);
        } else if (topic == PRIVACY) {
            title.setText(R.string.privacy_title);
            View link = Rows.set(view.findViewById(R.id.privacy_link), 0, R.string.privacy_link, 0,
                    R.drawable.ic_open_external);
            Rows.group((ViewGroup) view.findViewById(R.id.privacy_link).getParent());
            link.setContentDescription(getString(R.string.opens_in_browser, getString(R.string.privacy_link)));
            Rows.onClick(link, v -> CheckFlow.open(requireContext(), VirusTotal.PRIVACY_NOTICE));
        } else {
            ((TextView) view.findViewById(R.id.about_version))
                    .setText(getString(R.string.about_version, BuildConfig.VERSION_NAME));
            View licenses = Rows.set(view.findViewById(R.id.licenses_link), R.drawable.ic_licenses,
                    R.string.licenses, 0, R.drawable.ic_chevron);
            Rows.group((ViewGroup) view.findViewById(R.id.licenses_link).getParent());
            Rows.onClick(licenses, v -> showLicenses());
        }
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
