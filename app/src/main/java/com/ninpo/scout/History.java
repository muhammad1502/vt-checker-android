package com.ninpo.scout;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Recent checks, newest first, kept on the phone only: the file is left out of
 * backups (res/xml/backup_rules.xml, data_extraction_rules.xml). Only the cleaned-up
 * item is stored, never the text it was found in.
 */
final class History {

    /** SharedPreferences file name; the backup rules exclude it by this name. */
    static final String FILE = "history";
    static final int MAX = 20;
    private static final String KEY_ITEMS = "items";
    private static final String KEY_ENABLED = "enabled";

    private History() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static boolean isEnabled(@NonNull Context context) {
        return prefs(context).getBoolean(KEY_ENABLED, true);
    }

    /** Turning history off also forgets what was kept. */
    static void setEnabled(@NonNull Context context, boolean enabled) {
        SharedPreferences.Editor edit = prefs(context).edit().putBoolean(KEY_ENABLED, enabled);
        if (!enabled) edit.remove(KEY_ITEMS);
        edit.apply();
    }

    @NonNull
    static List<Indicator> list(@NonNull Context context) {
        List<Indicator> items = new ArrayList<>();
        String stored = prefs(context).getString(KEY_ITEMS, "");
        for (String line : stored.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            try {
                items.add(new Indicator(Indicator.Type.valueOf(line.substring(0, tab)), line.substring(tab + 1)));
            } catch (IllegalArgumentException e) {
                // An entry from a version with other types: skip it.
            }
        }
        return items;
    }

    /** Puts the item first, once, and keeps the newest MAX. Does nothing while history is off. */
    static void add(@NonNull Context context, @NonNull Indicator item) {
        if (!isEnabled(context)) return;
        List<Indicator> items = list(context);
        items.remove(item);
        items.add(0, item);
        save(context, items.subList(0, Math.min(MAX, items.size())));
    }

    static void remove(@NonNull Context context, @NonNull Indicator item) {
        List<Indicator> items = list(context);
        if (items.remove(item)) save(context, items);
    }

    static void clear(@NonNull Context context) {
        prefs(context).edit().remove(KEY_ITEMS).apply();
    }

    private static void save(Context context, List<Indicator> items) {
        StringBuilder out = new StringBuilder();
        for (Indicator item : items) {
            // Values never hold tabs or newlines: the parser splits on whitespace.
            out.append(item.type.name()).append('\t').append(item.value).append('\n');
        }
        prefs(context).edit().putString(KEY_ITEMS, out.toString()).apply();
    }
}
