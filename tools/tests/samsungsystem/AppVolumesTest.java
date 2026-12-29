package org.ungoogled.samsungsoundassistant;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowPackageManager;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class AppVolumesTest {
    private static final int UID = 10123, OTHER = 10124;
    private final Application app = RuntimeEnvironment.getApplication();
    private final ShadowPackageManager packages = Shadows.shadowOf(app.getPackageManager());

    @Test public void volumeOfAnUninstalledAppNeedsNoService() {
        packages.setPackagesForUid(UID, "org.example.player");
        AppVolumes.set(app, UID, 40);
        assertTrue(AppVolumes.anyDown(app));
        packages.setPackagesForUid(UID);
        assertFalse(AppVolumes.anyDown(app));
        // Only not counted: an app that is back keeps its volume.
        packages.setPackagesForUid(UID, "org.example.player");
        assertTrue(AppVolumes.anyDown(app));
        AppVolumes.set(app, UID, 100);
        assertFalse(AppVolumes.anyDown(app));
    }

    private void removed(int uid, boolean replacing) {
        app.sendBroadcast(new Intent(Intent.ACTION_PACKAGE_REMOVED, Uri.parse("package:org.example.player"))
                .putExtra(Intent.EXTRA_UID, uid).putExtra(Intent.EXTRA_REPLACING, replacing));
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    @Test public void uninstallingForgetsTheVolumeAndEndsTheService() {
        packages.setPackagesForUid(UID, "org.example.player");
        packages.setPackagesForUid(OTHER, "org.example.radio");
        AppVolumes.set(app, UID, 40);
        AppVolumes.set(app, OTHER, 60);
        AppVolumeService service = Robolectric.buildService(AppVolumeService.class).create().startCommand(0, 1).get();

        packages.setPackagesForUid(UID);
        removed(UID, true);
        assertEquals("an update keeps it", 40, AppVolumes.get(app, UID));
        removed(UID, false);
        assertEquals(100, AppVolumes.get(app, UID));
        assertEquals(60, AppVolumes.get(app, OTHER));
        assertFalse(Shadows.shadowOf(service).isStoppedBySelf());

        packages.setPackagesForUid(OTHER);
        removed(OTHER, false);
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf());
    }

    @Test public void sharedUidKeepsItsVolumeWhileAnAppUsesIt() {
        packages.setPackagesForUid(UID, "org.example.player", "org.example.plugin");
        AppVolumes.set(app, UID, 40);
        Robolectric.buildService(AppVolumeService.class).create().startCommand(0, 1).get();
        packages.setPackagesForUid(UID, "org.example.plugin");
        removed(UID, false);
        assertEquals(40, AppVolumes.get(app, UID));
    }
}
