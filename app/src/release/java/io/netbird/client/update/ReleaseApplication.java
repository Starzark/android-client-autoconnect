package io.netbird.client.update;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;

import io.netbird.client.MyApplication;

/**
 * The application class of release builds. It does what {@link MyApplication} does, schedules the
 * daily update check, and adds the "Check for updates" row to Settings. The release manifest swaps
 * it in, so no upstream file has to change.
 */
public class ReleaseApplication extends MyApplication {

    @Override
    public void onCreate() {
        super.onCreate();
        UpdateScheduler.apply(this);
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                if (activity instanceof FragmentActivity) {
                    FragmentManager fm = ((FragmentActivity) activity).getSupportFragmentManager();
                    fm.registerFragmentLifecycleCallbacks(new SettingsRow(), true);
                    fm.registerFragmentLifecycleCallbacks(new AboutLinks(), true);
                }
            }

            @Override public void onActivityStarted(Activity activity) { }
            @Override public void onActivityResumed(Activity activity) { }
            @Override public void onActivityPaused(Activity activity) { }
            @Override public void onActivityStopped(Activity activity) { }
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle outState) { }
            @Override public void onActivityDestroyed(Activity activity) { }
        });
    }
}
