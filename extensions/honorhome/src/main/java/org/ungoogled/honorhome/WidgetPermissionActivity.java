package org.ungoogled.honorhome;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.os.UserHandle;
import android.widget.Toast;

/**
 * Asks for Android's widget permission with Android's own dialog ("Allow HONOR Home to create widgets and access
 * their data?"), on a throwaway widget id of its own host. With "Always allow" ticked, every later bind succeeds.
 * Copied from One UI Home's (extensions/samsunglauncher).
 */
public class WidgetPermissionActivity extends Activity {
    private static final int HOST_ID = 0x7a51;
    private AppWidgetHost host;
    private int id;

    @SuppressWarnings("deprecation") // the typed getParcelableExtra came with Android 13
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ComponentName provider = getIntent().getParcelableExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER);
        UserHandle user = getIntent().getParcelableExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE);
        if (provider == null) {
            finish();
            return;
        }
        host = new AppWidgetHost(this, HOST_ID);
        if (state != null) {
            // Recreated under the open dialog (rotated, say): its answer still comes here.
            id = state.getInt("id");
            return;
        }
        id = host.allocateAppWidgetId();
        Intent bind = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider);
        if (user != null) bind.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, user);
        try {
            startActivityForResult(bind, 1);
            Toast.makeText(this, "Tick \"Always allow\", then add the widget again", Toast.LENGTH_LONG).show();
        } catch (RuntimeException e) {
            done();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("id", id);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        done();
    }

    private void done() {
        if (host != null) host.deleteAppWidgetId(id);
        finish();
    }
}
