package io.netbird.client.update;

import android.content.Intent;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import io.netbird.client.R;
import io.netbird.client.ui.settings.SettingsFragment;

/**
 * Adds a "Check for updates" row to the Settings screen without editing it: when the Settings view
 * is built, a row is inserted after the Documentation row. If upstream changes that layout and the
 * anchor is gone, the row is skipped with a log line and the updater is still reachable from the
 * notification.
 */
final class SettingsRow extends FragmentManager.FragmentLifecycleCallbacks {

    private static final String TAG = "NBUpdater";

    @Override
    public void onFragmentViewCreated(@NonNull FragmentManager fm, @NonNull Fragment f,
                                      @NonNull View v, android.os.Bundle savedInstanceState) {
        if (!(f instanceof SettingsFragment)) return;
        View anchor = v.findViewById(R.id.row_documentation);
        if (v.findViewById(R.id.update_row) != null) return;
        if (anchor == null || !(anchor.getParent() instanceof ViewGroup)) {
            Log.w(TAG, "Settings layout has no Documentation row; not adding the update row");
            return;
        }
        ViewGroup parent = (ViewGroup) anchor.getParent();
        LayoutInflater inflater = LayoutInflater.from(v.getContext());
        int at = parent.indexOfChild(anchor) + 1;
        parent.addView(inflater.inflate(R.layout.list_item_setting_divider, parent, false), at);

        View row = inflater.inflate(R.layout.list_item_setting, parent, false);
        row.setId(R.id.update_row);
        ((ImageView) row.findViewById(R.id.setting_icon)).setImageResource(R.drawable.ic_update);
        ((TextView) row.findViewById(R.id.setting_title)).setText(R.string.update_title);
        row.findViewById(R.id.setting_value).setVisibility(View.GONE);
        row.setOnClickListener(x ->
                x.getContext().startActivity(new Intent(x.getContext(), UpdateActivity.class)));
        parent.addView(row, at + 1);
    }
}
