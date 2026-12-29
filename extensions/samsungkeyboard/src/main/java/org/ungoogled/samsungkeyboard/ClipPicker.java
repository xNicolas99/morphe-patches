package org.ungoogled.samsungkeyboard;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.widget.Toast;

import java.util.Locale;

/** One explicit, read-only tree grant. Never ask for media library or all-files access. */
public final class ClipPicker extends Activity {
    private static final int READ = Intent.FLAG_GRANT_READ_URI_PERMISSION;

    static boolean allowed(Uri uri) {
        if (uri == null || !"content".equals(uri.getScheme())
                || !"com.android.externalstorage.documents".equals(uri.getAuthority())
                || !DocumentsContract.isTreeUri(uri)) return false;
        String id = DocumentsContract.getTreeDocumentId(uri);
        if (!uri.equals(DocumentsContract.buildTreeDocumentUri(uri.getAuthority(), id))) return false;
        String name = id.substring(Math.max(id.lastIndexOf('/'), id.lastIndexOf(':')) + 1).toLowerCase(Locale.ROOT);
        return name.equals("screenshots") || name.equals("screenshot") || name.equals("bildschirmfotos");
    }

    static void disable(ClipStore store) {
        String previous = store.prefs.getString("tree", null);
        store.disableScreenshots();
        ClipStore.run(store::list);
        if (previous != null) release(store, Uri.parse(previous));
    }

    // Only for the folder kept in "tree". Other grants of the keyboard are not ours to return.
    private static void release(ClipStore store, Uri folder) {
        try {
            store.app.getContentResolver().releasePersistableUriPermission(folder, READ);
        } catch (RuntimeException ignored) {}
    }

    static Intent folderIntent(String brand, String manufacturer) {
        String device = (brand + " " + manufacturer).toLowerCase(Locale.ROOT);
        String directory = device.contains("xiaomi") || device.contains("redmi") || device.contains("poco")
                || device.contains("samsung") ? "DCIM" : "Pictures";
        Uri initial = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents",
                "primary:" + directory + "/Screenshots");
        return new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                .putExtra(DocumentsContract.EXTRA_INITIAL_URI, initial)
                .addFlags(READ | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) return;
        try {
            startActivityForResult(folderIntent(android.os.Build.BRAND, android.os.Build.MANUFACTURER), 1);
        } catch (RuntimeException unavailable) {
            error();
            finish();
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        try {
            if (request != 1 || result != RESULT_OK || data == null) return;
            Uri uri = data.getData();
            if ((data.getFlags() & READ) == 0 || !allowed(uri)) {
                error();
                return;
            }
            ClipStore store = new ClipStore(this);
            if (store.screenshotSettingLocked()) {
                Toast.makeText(this, ClipStatus.LOCKED.toString(), Toast.LENGTH_LONG).show();
                return;
            }
            String tree = store.prefs.getString("tree", null);
            Uri previous = tree == null ? null : Uri.parse(tree);
            boolean held = store.hasFolderGrant(uri), enabled = false;
            getContentResolver().takePersistableUriPermission(uri, READ);
            try {
                enabled = store.enableScreenshots(uri);
            } finally {
                if (!enabled && !held) release(store, uri);
            }
            if (!enabled) {
                error();
                return;
            }
            if (previous != null && !previous.equals(uri)) release(store, previous);
            Toast.makeText(this, ClipShelf.text("Neue Screenshots werden erkannt.", "New screenshots enabled."),
                    Toast.LENGTH_SHORT).show();
        } catch (RuntimeException unavailable) {
            error();
        } finally {
            finish();
        }
    }

    private void error() {
        Toast.makeText(this, ClipStatus.FOLDER.toString(), Toast.LENGTH_LONG).show();
    }
}
