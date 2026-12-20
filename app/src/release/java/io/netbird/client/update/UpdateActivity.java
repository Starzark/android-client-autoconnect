package io.netbird.client.update;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.IntentCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;

import io.netbird.client.R;

/**
 * The update screen: shows the installed version, checks for a newer release, downloads and
 * verifies it, and starts the system installer. It also holds the "check automatically" switch.
 */
public class UpdateActivity extends AppCompatActivity implements UpdateController.Listener {

    private static final String EXTRA_AUTO_START = "auto_start";

    private final UpdateController controller = UpdateController.get();

    private TextView status;
    private TextView detail;
    private ProgressBar bar;
    private Button primary;
    private Button check;
    private boolean awaitingPermission;

    /**
     * Builds the intent that opens this screen.
     *
     * @param context any context
     * @param autoStart true to start downloading at once if an update is on offer
     * @return the intent
     */
    static Intent intent(Context context, boolean autoStart) {
        return new Intent(context, UpdateActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_AUTO_START, autoStart);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_update);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        status = findViewById(R.id.update_status);
        detail = findViewById(R.id.update_detail);
        bar = findViewById(R.id.update_progress);
        primary = findViewById(R.id.update_primary);
        check = findViewById(R.id.update_check);

        SwitchMaterial auto = findViewById(R.id.update_auto);
        auto.setChecked(new UpdatePrefs(this).isAutoCheck());
        auto.setOnCheckedChangeListener((v, on) -> {
            new UpdatePrefs(this).setAutoCheck(on);
            UpdateScheduler.apply(this);
        });

        check.setOnClickListener(v -> controller.checkNow(this));
        primary.setOnClickListener(v -> onPrimary());

        controller.restore(this);
        if (savedInstanceState == null) handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onStart() {
        super.onStart();
        controller.addListener(this);
        controller.refresh(this);
        render();
    }

    @Override
    protected void onStop() {
        controller.removeListener(this);
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (awaitingPermission && getPackageManager().canRequestPackageInstalls()) {
            awaitingPermission = false;
            controller.install(this);
        }
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void onUpdateStateChanged() {
        render();
    }

    /**
     * Acts on what opened the screen: an installer result, or the notification's Update action.
     */
    private void handleIntent(Intent intent) {
        if (UpdateInstaller.ACTION_INSTALL_STATUS.equals(intent.getAction())) {
            int code = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (code == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent.class);
                if (confirm != null) startActivity(confirm);
            } else {
                controller.onInstallResult(code, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
                        code == PackageInstaller.STATUS_FAILURE_ABORTED);
            }
        } else if (intent.getBooleanExtra(EXTRA_AUTO_START, false)
                && controller.state() == UpdateController.State.AVAILABLE) {
            intent.removeExtra(EXTRA_AUTO_START);
            controller.download(this);
        }
    }

    private void onPrimary() {
        switch (controller.state()) {
            case AVAILABLE:
            case ERROR:
                controller.download(this);
                break;
            case READY:
                installWithPermission();
                break;
            default:
                break;
        }
    }

    /**
     * Installs the verified file, first asking the user to allow this app to install apps if Android has not been told so.
     */
    private void installWithPermission() {
        if (getPackageManager().canRequestPackageInstalls()) {
            controller.install(this);
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.update_permission_title)
                .setMessage(R.string.update_permission_message)
                .setNegativeButton(R.string.update_cancel, null)
                .setPositiveButton(R.string.update_permission_continue, (d, w) -> {
                    awaitingPermission = true;
                    startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName())));
                })
                .show();
    }

    private void render() {
        UpdateController.State s = controller.state();
        String tag = controller.tag();
        boolean busy = s == UpdateController.State.CHECKING || s == UpdateController.State.DOWNLOADING
                || s == UpdateController.State.VERIFYING || s == UpdateController.State.INSTALLING;
        detail.setText(getString(R.string.update_current_version, ApkVerifier.installedVersionName(this)));
        primary.setVisibility(View.GONE);
        bar.setVisibility(busy ? View.VISIBLE : View.GONE);
        bar.setIndeterminate(true);
        check.setEnabled(!busy);

        switch (s) {
            case CHECKING:
                status.setText(R.string.update_checking);
                break;
            case UP_TO_DATE:
                status.setText(R.string.update_up_to_date);
                break;
            case AVAILABLE:
                status.setText(getString(R.string.update_available, tag));
                detail.append("\n" + getString(R.string.update_download_size, megabytes(controller.sizeBytes())));
                showPrimary(R.string.update_action_update);
                break;
            case DOWNLOADING:
                int p = controller.progress();
                status.setText(getString(R.string.update_downloading, tag, Math.max(p, 0)));
                if (p >= 0) {
                    bar.setIndeterminate(false);
                    bar.setProgress(p);
                }
                break;
            case VERIFYING:
                status.setText(R.string.update_verifying);
                break;
            case READY:
                status.setText(getString(R.string.update_ready, tag));
                showPrimary(R.string.update_action_install);
                break;
            case INSTALLING:
                status.setText(R.string.update_installing);
                break;
            case ERROR:
                String why = controller.errorDetail();
                status.setText(getString(controller.errorRes(), why == null ? "" : why));
                if (controller.tag() != null && new UpdatePrefs(this).offerTag() != null) {
                    showPrimary(R.string.update_action_retry);
                }
                break;
            default:
                status.setText(R.string.update_title);
                break;
        }
    }

    private void showPrimary(int label) {
        primary.setText(label);
        primary.setVisibility(View.VISIBLE);
    }

    private static long megabytes(long bytes) {
        return (bytes + (1 << 20) - 1) >> 20;
    }
}
