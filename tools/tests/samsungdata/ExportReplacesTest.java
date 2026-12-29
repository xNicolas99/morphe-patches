package org.ungoogled.samsungnotes.transfer;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileNotFoundException;
import java.nio.file.Files;

import static org.junit.Assert.*;

/** An export over a longer file leaves nothing of it: a zip is read from its end. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class ExportReplacesTest {
    @Test
    public void nothingOfTheOldFileStays() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        ProviderInfo info = new ProviderInfo();
        info.authority = "storage";
        Storage storage = Robolectric.buildContentProvider(Storage.class).create(info).get();
        storage.file = new File(context.getCacheDir(), "export.zip");
        for (boolean plain : new boolean[]{false, true}) {
            storage.onlyPlain = plain;
            Files.write(storage.file.toPath(), new byte[1000]);
            NotesExport.run(context, Uri.parse("content://storage/export.zip"), false, false, null);
            assertEquals(plain ? "w" : "wt", storage.mode);
        }
        assertTrue(storage.truncated);
    }

    public static class Storage extends ContentProvider {
        File file;
        String mode;
        boolean onlyPlain;
        boolean truncated;

        @Override
        public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            if (onlyPlain && !"w".equals(mode)) throw new IllegalArgumentException("mode");
            this.mode = mode;
            ParcelFileDescriptor out = ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode));
            truncated |= file.length() == 0;
            return out;
        }

        @Override
        public boolean onCreate() {
            return true;
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
            return null;
        }

        @Override
        public String getType(Uri uri) {
            return null;
        }

        @Override
        public Uri insert(Uri uri, ContentValues values) {
            return null;
        }

        @Override
        public int delete(Uri uri, String selection, String[] args) {
            return 0;
        }

        @Override
        public int update(Uri uri, ContentValues values, String selection, String[] args) {
            return 0;
        }
    }
}
