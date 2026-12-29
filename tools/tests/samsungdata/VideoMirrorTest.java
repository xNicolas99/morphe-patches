package org.ungoogled.samsungvideolibrary;

import android.app.Application;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.provider.MediaStore;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowEnvironment;
import org.ungoogled.samsunggallery.GalleryMirrorTest;

import static org.junit.Assert.*;

/** Video Library's copy of MediaStore when what the app may see changes without a change in MediaStore. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class VideoMirrorTest {
    private static int listed(Application app) {
        try (Cursor c = MediaMirror.query(app, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, new String[]{"_id"}, null, null, null,
                null, null, new IllegalArgumentException("synthetic"))) {
            assertNotNull(c);
            return c.getCount();
        }
    }

    @Test
    public void videosAppearWhenTheAccessIsWidened() {
        Application app = RuntimeEnvironment.getApplication();
        ShadowEnvironment.addExternalDir("synthetic");
        ProviderInfo info = new ProviderInfo();
        info.authority = "media";
        GalleryMirrorTest.Media media = Robolectric.buildContentProvider(GalleryMirrorTest.Media.class).create(info).get();
        for (int id = 1; id <= 5; id++) media.add(id);
        media.visible = "_id=2";
        assertEquals(1, listed(app));
        media.visible = "1";
        assertEquals(5, listed(app));
        media.db.close();
    }
}
