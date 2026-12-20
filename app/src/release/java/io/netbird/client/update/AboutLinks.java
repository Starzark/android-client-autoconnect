package io.netbird.client.update;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import io.netbird.client.R;
import io.netbird.client.ui.about.AboutFragment;

/**
 * Points the About screen's license link at this build's GPLv3 license and wires the source-code link,
 * without editing the fragment: the listeners are set right after the fragment builds its view and
 * replace the ones it set. The privacy link keeps NetBird's page.
 */
final class AboutLinks extends FragmentManager.FragmentLifecycleCallbacks {

    static final String LICENSE_URL = "https://github.com/Starzark/android-client-autoconnect/blob/main/LICENSE";
    static final String SOURCE_URL = "https://github.com/Starzark/android-client-autoconnect";

    @Override
    public void onFragmentViewCreated(@NonNull FragmentManager fm, @NonNull Fragment f,
                                      @NonNull View v, Bundle savedInstanceState) {
        if (!(f instanceof AboutFragment)) return;
        link(v, R.id.txt_license, LICENSE_URL);
        link(v, R.id.txt_source, SOURCE_URL);
    }

    private static void link(View root, int id, String url) {
        View target = root.findViewById(id);
        if (target == null) return;
        target.setOnClickListener(x -> {
            try {
                x.getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (ActivityNotFoundException e) {
                Toast.makeText(x.getContext(), x.getContext().getString(R.string.settings_no_browser, url),
                        Toast.LENGTH_LONG).show();
            }
        });
    }
}
