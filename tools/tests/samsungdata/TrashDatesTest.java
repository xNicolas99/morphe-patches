package org.ungoogled.samsungmyfiles;

import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.nio.file.Files;

import static org.junit.Assert.*;

/** My Files' trash empties what is older than 30 days, and only what surely is. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class TrashDatesTest {
    private static File trashed(String time) throws Exception {
        File folder = new File(Environment.getExternalStorageDirectory(), "Android/.Trash/app/id" + time.length() + "/" + time);
        assertTrue(folder.mkdirs());
        File file = new File(folder, "photo.png");
        Files.write(file.toPath(), new byte[]{1});
        return file;
    }

    @Test
    public void onlyRealDatesExpire() throws Exception {
        long day = 24L * 60 * 60 * 1000;
        long now = System.currentTimeMillis();
        File old = trashed(String.valueOf(now - 31 * day));
        File recent = trashed("0" + (now - 5 * day));
        File seconds = trashed(String.valueOf(now / 1000));
        File small = trashed("7");
        File negative = trashed("-12345");
        File huge = trashed(String.valueOf(Long.MAX_VALUE));
        TrashProvider provider = Robolectric.setupContentProvider(TrashProvider.class);
        try (Cursor c = provider.query(Uri.parse("content://trash/files"), new String[]{"_id"}, null, null, null)) {
            assertNotNull(c);
        }
        assertFalse(old.exists());
        for (File kept : new File[]{recent, seconds, small, negative, huge}) assertTrue(kept.getPath(), kept.exists());
    }
}
