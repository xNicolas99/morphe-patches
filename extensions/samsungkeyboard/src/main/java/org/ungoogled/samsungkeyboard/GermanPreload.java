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
    private static final long LIMIT = 384L * 1024 * 1024;
    private static volatile String suppliedRoot;

    private GermanPreload() {}

    static PackStore.Snapshot managed(Context context) throws IOException {
        // Old import-only installations have no marker. Keep their APK fallback.
        try (InputStream ignored = context.getAssets().open(PackStore.CATALOG)) {
            if (ignored.read() == -1) return null;
        } catch (IOException absent) {
            return null;
        }
        return new PackStore(context.getNoBackupFilesDir(), java.util.Collections.emptySet()).current();
    }

    public static String root(Context context, String original) {
        try {
            if (original != null && !original.isEmpty() && occupied(new File(original))) {
                Log.i(TAG, "Existing system preload directory retained.");
                return original;
            }
            File downloaded = context.getApplicationContext().getDir("SwiftKey", Context.MODE_PRIVATE);
            PackStore.Snapshot current = managed(context);
            if (current != null && current.sizes().size() == (current.hasFont() ? 1 : 0)) return original;
            Assets source = current == null ? name -> context.getAssets().open(PREFIX + name) : current::openModel;
            File root = stage(context.getNoBackupFilesDir(), source, downloaded);
            if (root == null) {
                Log.i(TAG, "All selected languages already have download directories.");
                return original;
            }
            Log.i(TAG, "Private language directory supplied to preload scan.");
            return supply(root);
        } catch (IOException | RuntimeException | NoSuchAlgorithmException e) {
            Log.w(TAG, "Private model unavailable. Keeping original preload path.");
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
        suppliedRoot = path;
        return path;
    }

    public static void registration(String root, boolean registered) {
        if (root == null || !root.equals(suppliedRoot)) return;
        Log.i(TAG, registered ? "Samsung accepted language pack registration. Prediction unverified." :
                "Samsung did not register the language pack.");
    }

    // Only fix the language lookup for our own staged Transformer directory. The OEM
    // scanner still registers the full, unmodified path, reads config.xml and loads the model.
    public static String locale(String root, String folder, String parsed) {
        if (root != null && root.equals(suppliedRoot) && folder != null && folder.equals(parsed)
                && folder.matches("[a-z]{2,5}(_[a-z]{2})?_tf") && new File(root, folder).isDirectory()) {
            return folder.substring(0, folder.length() - 3);
        }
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

    private static boolean intact(File root, ArrayList<String> index)
            throws IOException, NoSuchAlgorithmException {
        if (!root.isDirectory() || !root.getCanonicalFile().equals(root)) return false;
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        long remaining = LIMIT;
        byte[] buffer = new byte[32768];
        for (String line : index) {
            File file = new File(root, line.substring(65));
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
    static File stage(File parent, Assets assets) throws IOException, NoSuchAlgorithmException {
        return stage(parent, assets, null);
    }

    static synchronized File stage(File parent, Assets assets, File downloaded) throws IOException, NoSuchAlgorithmException {
        parent = parent.getCanonicalFile();
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        ArrayList<String> index = new ArrayList<>();
        ArrayList<Integer> numbers = new ArrayList<>();
        HashSet<String> names = new HashSet<>();
        HashSet<String> folders = new HashSet<>(), locales = new HashSet<>(), skip = new HashSet<>();
        try (BufferedReader input = new BufferedReader(new InputStreamReader(assets.open("index"), StandardCharsets.UTF_8))) {
            if (!"#packs-v1".equals(input.readLine())) throw new IOException();
            int number = 0;
            for (String line; (line = input.readLine()) != null; number++) {
                if (number >= 2048 || !line.matches("[0-9a-f]{64} [a-z]{2,5}(_[a-z]{2})?(_tf)?/"
                        + "(?:emoji_search/[A-Za-z0-9._+-]{1,108}|[\\p{L}\\p{M}\\p{Nd}._+():@=, -]{1,160})")
                        || line.contains("..") || line.contains("/ ") || line.endsWith(" ") || line.endsWith(".")
                        || line.substring(line.lastIndexOf('/') + 1).getBytes(StandardCharsets.UTF_8).length > 240
                        || !names.add(line.substring(65).toLowerCase(Locale.ROOT))) {
                    throw new IOException();
                }
                String folder = line.substring(65, line.indexOf('/', 65));
                if (folders.add(folder)) {
                    String locale = folder.endsWith("_tf") ? folder.substring(0, folder.length() - 3) : folder;
                    if (folders.size() > 32 || !locales.add(locale)) throw new IOException();
                    if (downloaded != null && (occupied(new File(downloaded, locale))
                            || occupied(new File(downloaded, locale + "_tf")))) skip.add(folder);
                }
                if (skip.contains(folder)) continue;
                numbers.add(number);
                index.add(line);
                sha.update((line + "\n").getBytes(StandardCharsets.UTF_8));
            }
        }
        if (folders.isEmpty()) throw new IOException();
        for (String folder : folders) if (!names.contains(folder + "/config.xml")) throw new IOException();
        if (index.isEmpty() && folders.equals(skip)) return null;
        if (index.size() < 2) throw new IOException();
        File root = new File(parent, "hb-preload-" + hex(sha.digest()));
        if (root.exists()) {
            if (intact(root, index)) return root;
            // Never mutate possibly mapped files. Allow one independent recovery copy.
            root = new File(parent, root.getName() + "-recovered");
            if (root.exists()) {
                if (intact(root, index)) return root;
                throw new IOException();
            }
        }
        File temp = Files.createTempDirectory(parent.toPath(), "hb-staging-").toFile();
        ArrayList<File> created = new ArrayList<>();
        try {
            long remaining = LIMIT;
            byte[] buffer = new byte[32768];
            for (int i = 0; i < index.size(); i++) {
                String line = index.get(i);
                File child = new File(temp, line.substring(65));
                File de = new File(temp, line.substring(65, line.indexOf('/', 65)));
                if (!de.isDirectory()) {
                    if (!de.mkdir()) throw new IOException();
                    created.add(de);
                }
                File dir = child.getParentFile();
                if (!dir.equals(de) && !dir.isDirectory()) {
                    if (!dir.mkdir()) throw new IOException();
                    created.add(dir);
                }
                if (!child.createNewFile()) throw new IOException();
                created.add(child);
                try (InputStream input = assets.open(numbers.get(i) + ".bin");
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
            if (!temp.renameTo(root) && !intact(root, index)) throw new IOException();
            return root;
        } finally {
            for (int i = created.size() - 1; i >= 0; i--) created.get(i).delete();
            temp.delete();
        }
    }
}
