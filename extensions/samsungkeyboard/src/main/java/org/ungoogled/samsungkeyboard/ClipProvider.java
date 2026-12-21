package org.ungoogled.samsungkeyboard;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/** Non-exported. Android grants the receiving editor read access to a single committed URI. */
public final class ClipProvider extends ContentProvider {
    @Override public boolean onCreate() {
        // Samsung settings can run before the first IME session. Observe only the switch here.
        try {
            android.os.UserManager users = getContext().getSystemService(android.os.UserManager.class);
            if (users != null && users.isUserUnlocked()) new ClipStore(getContext()).observeSamsungSwitch();
        } catch (RuntimeException unavailable) {
            // Credential storage may not be ready. The first active shelf retries registration.
        }
        return true;
    }

    private File find(Uri uri) {
        try {
            return new ClipStore(getContext()).find(uri);
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    @Override public String getType(Uri uri) {
        File file = find(uri);
        return file == null ? null : ClipStore.mime(file);
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File file = find(uri);
        if (file == null || !"r".equals(mode)) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        if (projection == null) projection = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(projection);
        File file = find(uri);
        if (file != null) {
            MatrixCursor.RowBuilder row = cursor.newRow();
            for (String column : projection) {
                if (OpenableColumns.DISPLAY_NAME.equals(column)) row.add("Image." + ClipStore.mime(file).substring(6));
                else if (OpenableColumns.SIZE.equals(column)) row.add(file.length());
                else row.add(null);
            }
        }
        return cursor;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
