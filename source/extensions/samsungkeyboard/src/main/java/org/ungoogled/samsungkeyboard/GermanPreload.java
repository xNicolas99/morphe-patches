package org.ungoogled.samsungkeyboard;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;

/** Supplies a private preload root only to a stock scan with no existing preload tree. */
public final class GermanPreload {
    private static final String TAG = "HoneyboardModel";
    private static final String PREFIX = "honeyboard_de/";
    private static final long LIMIT = 96L * 1024 * 1024;
    private static volatile String suppliedTransformerRoot;
    private static volatile String suppliedRoot;

    private GermanPreload() {}

    public static String root(Context context, String original) {
        try {
            if (original != null && !original.isEmpty() && occupied(new File(original))) {
                Log.i(TAG, "Existing system preload directory retained.");
                return original;
            }
            File downloaded = context.getApplicationContext().getDir("SwiftKey", Context.MODE_PRIVATE);
            for (String name : new String[]{"de", "de_tf", "de_pp"}) {
                if (occupied(new File(downloaded, name))) {
                    Log.i(TAG, "Existing German download directory retained.");
                    return original;
                }
            }
            File root = stage(context.getNoBackupFilesDir(), name -> context.getAssets().open(PREFIX + name));
            String path = supply(root);
            Log.i(TAG, path.equals(suppliedTransformerRoot) ? "Transformer directory supplied to preload scan." :
                    "German base directory supplied to preload scan.");
            return path;
        } catch (IOException | RuntimeException | NoSuchAlgorithmException e) {
            Log.w(TAG, "Private German model unavailable. Keeping original preload path.");
            return original;
        }
    }

    // A failed download may leave an empty directory. Never replace or write into it.
    static boolean occupied(File file) {
        if (Files.isSymbolicLink(file.toPath())) return true;
        if (!file.exists()) return false;
        String[] entries = file.list();
        return entries == null || entries.length != 0;
    }

    static String supply(File root) {
        String path = root.getAbsolutePath() + File.separator;
        suppliedTransformerRoot = new File(root, "de_tf").isDirectory() ? path : null;
        suppliedRoot = path;
        return path;
    }

    public static void registration(String root, boolean registered) {
        if (root == null || !root.equals(suppliedRoot)) return;
        Log.i(TAG, registered ? "Samsung accepted German preload registration. Prediction unverified." :
                "Samsung did not register the German preload.");
    }

    // Only fix the language lookup for our own staged Transformer directory. The OEM
    // scanner still registers the full, unmodified path, reads config.xml and loads the model.
    public static String locale(String root, String folder, String parsed) {
        if ("de_tf".equals(parsed) && "de_tf".equals(folder) && root != null &&
                root.equals(suppliedTransformerRoot)) return "de";
        return parsed;
    }

    interface Assets {
        InputStream open(String name) throws IOException;
    }

    private static String hex(byte[] hash) {
        StringBuilder text = new StringBuilder();
        for (byte b : hash) {
            text.append(Character.forDigit((b & 255) >>> 4, 16)).append(Character.forDigit(b & 15, 16));
        }
        return text.toString();
    }

    private static boolean intact(File root, String folder, ArrayList<String> index)
            throws IOException, NoSuchAlgorithmException {
        if (!root.isDirectory() || !root.getCanonicalFile().equals(root)) return false;
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        long remaining = LIMIT;
        byte[] buffer = new byte[32768];
        for (String line : index) {
            File file = new File(root, folder + "/" + line.substring(65));
            if (!file.isFile() || !file.getCanonicalFile().equals(file) || file.length() == 0) return false;
            try (InputStream input = Files.newInputStream(file.toPath())) {
                for (int n; (n = input.read(buffer)) != -1;) {
                    if ((remaining -= n) < 0) return false;
                    sha.update(buffer, 0, n);
                }
            }
            if (!hex(sha.digest()).equals(line.substring(0, 64))) return false;
        }
        return true;
    }

    // Only the completed, content-addressed directory is ever visible to Honeyboard. Never write
    // inside the system or downloaded language trees. Preserve models in use by another process.
    static synchronized File stage(File parent, Assets assets) throws IOException, NoSuchAlgorithmException {
        parent = parent.getCanonicalFile();
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        ArrayList<String> index = new ArrayList<>();
        boolean config = false, tf = false;
        HashSet<String> names = new HashSet<>();
        try (BufferedReader input = new BufferedReader(new InputStreamReader(assets.open("index"), StandardCharsets.US_ASCII))) {
            for (String line; (line = input.readLine()) != null;) {
                if (index.isEmpty() && !tf && line.equals("#de_tf")) {
                    tf = true;
                    sha.update((line + "\n").getBytes(StandardCharsets.US_ASCII));
                    continue;
                }
                String pattern = tf ? "[0-9a-f]{64} (emoji_search/)?[A-Za-z0-9._+-]{1,108}"
                        : "[0-9a-f]{64} [A-Za-z0-9._-]{1,108}";
                if (index.size() >= 64 || !line.matches(pattern) || line.contains("..") ||
                        line.endsWith("/.") || line.endsWith(" .") || !names.add(line.substring(65).toLowerCase(Locale.ROOT))) {
                    throw new IOException();
                }
                config |= line.substring(65).equals("config.xml");
                index.add(line);
                sha.update((line + "\n").getBytes(StandardCharsets.US_ASCII));
            }
        }
        if (!config || index.size() < 2) throw new IOException();
        String folder = tf ? "de_tf" : "de";
        File root = new File(parent, "hb-preload-" + hex(sha.digest()));
        if (root.exists()) {
            if (intact(root, folder, index)) return root;
            // Never mutate possibly mapped files. Allow one independent recovery copy.
            root = new File(parent, root.getName() + "-recovered");
            if (root.exists()) {
                if (intact(root, folder, index)) return root;
                throw new IOException();
            }
        }
        File temp = Files.createTempDirectory(parent.toPath(), "hb-staging-").toFile();
        File de = new File(temp, folder);
        ArrayList<File> created = new ArrayList<>();
        try {
            if (!de.mkdir()) throw new IOException();
            long remaining = LIMIT;
            byte[] buffer = new byte[32768];
            for (int i = 0; i < index.size(); i++) {
                String line = index.get(i);
                File child = new File(de, line.substring(65));
                File dir = child.getParentFile();
                if (!dir.equals(de) && !dir.isDirectory()) {
                    if (!dir.mkdir()) throw new IOException();
                    created.add(dir);
                }
                if (!child.createNewFile()) throw new IOException();
                created.add(child);
                try (InputStream input = assets.open(i + ".bin");
                     OutputStream output = Files.newOutputStream(child.toPath())) {
                    for (int n; (n = input.read(buffer)) != -1;) {
                        remaining -= n;
                        if (remaining < 0) throw new IOException();
                        output.write(buffer, 0, n);
                        sha.update(buffer, 0, n);
                    }
                }
                if (child.length() == 0 || !hex(sha.digest()).equals(line.substring(0, 64))) throw new IOException();
            }
            if (!temp.renameTo(root) && !intact(root, folder, index)) throw new IOException();
            return root;
        } finally {
            for (int i = created.size() - 1; i >= 0; i--) created.get(i).delete();
            de.delete();
            temp.delete();
        }
    }
}
