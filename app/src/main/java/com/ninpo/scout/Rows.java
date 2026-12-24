package com.ninpo.scout;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.view.ViewCompat;

import com.google.android.material.listitem.ListItemLayout;

/**
 * Grouped lists: rows 2dp apart, with large corners only at the top and bottom
 * of each group (Material 3's segmented list, like iOS's inset grouped lists).
 */
final class Rows {

    private Rows() {}

    /** Numbered steps (item_step): each row is {title, body}. */
    static void addSteps(@NonNull LinearLayout parent, @NonNull int[][] rows) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        for (int i = 0; i < rows.length; i++) {
            View row = inflater.inflate(R.layout.item_step, parent, false);
            ((TextView) row.findViewById(R.id.step_number)).setText(String.valueOf(i + 1));
            ((TextView) row.findViewById(R.id.step_title)).setText(rows[i][0]);
            ((TextView) row.findViewById(R.id.step_body)).setText(rows[i][1]);
            parent.addView(row);
        }
        group(parent);
    }

    /** Name and meta rows (item_row): each row is {name, meta}. */
    static void addRows(@NonNull LinearLayout parent, @NonNull int[][] rows) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        for (int[] r : rows) {
            View row = inflater.inflate(R.layout.item_row, parent, false);
            set(row, 0, r[0], r[1], 0);
            parent.addView(row);
        }
        group(parent);
    }

    /**
     * Fills in an item_row and returns the part that takes clicks. Pass 0 to leave
     * out the icon, the second line or the end icon.
     */
    static View set(@NonNull View row, @DrawableRes int icon, @StringRes int title,
                    @StringRes int meta, @DrawableRes int end) {
        return set(row, icon, row.getContext().getText(title),
                meta == 0 ? null : row.getContext().getText(meta), end);
    }

    static View set(@NonNull View row, @DrawableRes int icon, @NonNull CharSequence title,
                    @Nullable CharSequence meta, @DrawableRes int end) {
        show(row.findViewById(R.id.row_icon), icon);
        show(row.findViewById(R.id.row_end), end);
        ((TextView) row.findViewById(R.id.row_title)).setText(title);
        TextView metaView = row.findViewById(R.id.row_meta);
        metaView.setVisibility(meta == null ? View.GONE : View.VISIBLE);
        metaView.setText(meta);
        return row.findViewById(R.id.row_card);
    }

    /**
     * Makes a row open something. The whole row becomes one TalkBack item that
     * says it can be tapped.
     */
    static void onClick(@NonNull View card, @NonNull View.OnClickListener listener) {
        card.setOnClickListener(listener);
        ViewCompat.setScreenReaderFocusable(((ViewGroup) card).getChildAt(0), false);
    }

    /** Gives each row in a group its corners and the gap above it. */
    static void group(@NonNull ViewGroup parent) {
        int count = parent.getChildCount();
        int gap = parent.getResources().getDimensionPixelSize(R.dimen.row_gap);
        for (int i = 0; i < count; i++) {
            View row = parent.getChildAt(i);
            ((ListItemLayout) row).updateAppearance(i, count);
            ((ViewGroup.MarginLayoutParams) row.getLayoutParams()).topMargin = i == 0 ? 0 : gap;
        }
    }

    private static void show(ImageView view, @DrawableRes int drawable) {
        view.setVisibility(drawable == 0 ? View.GONE : View.VISIBLE);
        if (drawable != 0) view.setImageResource(drawable);
    }
}
