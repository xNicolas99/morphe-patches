package com.hihonor.android.os.storage;

/** Generated stand-in (.github/scripts/honor-standins): names and signatures Honor Recorder uses, answering "absent" off MagicOS (no Honor code). */
public class StorageVolumeEx {
    public static java.lang.String getPath(android.os.storage.StorageVolume p0) {
        // Before Android 11 only the primary volume's path is known without hidden calls.
        java.io.File dir = android.os.Build.VERSION.SDK_INT >= 30 ? p0.getDirectory()
                : p0.isPrimary() ? android.os.Environment.getExternalStorageDirectory() : null;
        return dir == null ? "" : dir.getPath();
    }
}
