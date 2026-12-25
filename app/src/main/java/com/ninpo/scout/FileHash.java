package com.ninpo.scout;

import android.content.ContentResolver;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * A file's SHA-256 fingerprint, worked out on the phone. VirusTotal is then asked
 * about the fingerprint only; the file itself never leaves the phone.
 */
final class FileHash {

    private FileHash() {}

    interface Result {
        /** The file's fingerprint, or null if it couldn't be read. */
        void done(@Nullable Indicator hash);
    }

    /**
     * Fingerprints the file off the main thread. A "Reading the file…" dialog
     * appears only if it takes long enough to notice.
     */
    static void read(@NonNull AppCompatActivity activity, @NonNull Uri uri, @NonNull Result result) {
        Handler main = new Handler(Looper.getMainLooper());
        AlertDialog[] wait = {null};
        Runnable showWait = () -> wait[0] = new MaterialAlertDialogBuilder(activity)
                .setMessage(R.string.file_reading)
                .setCancelable(false)
                .show();
        main.postDelayed(showWait, 300);
        ContentResolver resolver = activity.getContentResolver();
        new Thread(() -> {
            Indicator hash = of(resolver, uri);
            main.post(() -> {
                main.removeCallbacks(showWait);
                if (wait[0] != null) wait[0].dismiss();
                if (!activity.isDestroyed()) result.done(hash);
            });
        }, "file-hash").start();
    }

    /** Reads the whole file. Slow for big files: call it off the main thread. */
    @Nullable
    static Indicator of(@NonNull ContentResolver resolver, @NonNull Uri uri) {
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) return null;
            return new Indicator(Indicator.Type.FILE_HASH, sha256(in));
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            // Unreadable, revoked or malformed: the sender controls the Uri.
            return null;
        }
    }

    @NonNull
    static String sha256(@NonNull InputStream in) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // Every Android version has SHA-256.
        }
        byte[] buffer = new byte[64 * 1024];
        for (int n; (n = in.read(buffer)) > 0; ) digest.update(buffer, 0, n);
        StringBuilder hex = new StringBuilder(64);
        for (byte b : digest.digest()) hex.append(String.format("%02x", b));
        return hex.toString();
    }
}
