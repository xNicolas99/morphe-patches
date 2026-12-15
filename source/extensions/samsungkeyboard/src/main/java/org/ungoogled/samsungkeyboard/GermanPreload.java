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

/** Supplies a private preload root only to a stock scan with no existing preload tree. */
public final class GermanPreload {
    private static final String TAG = "HoneyboardModel";
    private static final String PREFIX = "honeyboard_de/";
    private static final long LIMIT = 96L * 1024 * 1024;

    private GermanPreload() {}

    public static String root(Context context, String original) {
        try {
            if (original != null && !original.isEmpty() && new File(original).exists()) return original;
            File downloaded = context.getApplicationContext().getDir("SwiftKey", Context.MODE_PRIVATE);
            for (String name : new String[]{"de", "de_tf", "de_pp"}) {
                if (new File(downloaded, name).exists()) return original;
            }
            File root = stage(context.getNoBackupFilesDir(), name -> context.getAssets().open(PREFIX + name));
            Log.i(TAG, "German directory supplied to preload scan. Engine status unknown.");
            return root.getAbsolutePath() + File.separator;
        } catch (IOException | RuntimeException | NoSuchAlgorithmException e) {
            Log.w(TAG, "Private German model unavailable. Keeping original preload path.");
            return original;
        }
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

    // Only the completed, content-addressed directory is ever visible to Honeyboard. Never write
    // inside the system or downloaded language trees. Preserve models in use by another process.
    static synchronized File stage(File parent, Assets assets) throws IOException, NoSuchAlgorithmException {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        ArrayList<String> index = new ArrayList<>();
        boolean config = false;
        try (BufferedReader input = new BufferedReader(new InputStreamReader(assets.open("index"), StandardCharsets.US_ASCII))) {
            for (String line; (line = input.readLine()) != null;) {
                if (index.size() >= 64 || !line.matches("[0-9a-f]{64} [A-Za-z0-9._-]{1,108}") || line.contains("..")) {
                    throw new IOException();
                }
                config |= line.substring(65).equals("config.xml");
                index.add(line);
                sha.update((line + "\n").getBytes(StandardCharsets.US_ASCII));
            }
        }
        if (!config || index.size() < 2) throw new IOException();
        File root = new File(parent, "hb-preload-" + hex(sha.digest()));
        if (root.isDirectory()) {
            for (String line : index) {
                if (!new File(root, "de/" + line.substring(65)).isFile()) throw new IOException();
            }
            return root;
        }
        File temp = Files.createTempDirectory(parent.toPath(), "hb-staging-").toFile();
        File de = new File(temp, "de");
        try {
            if (!de.mkdir()) throw new IOException();
            long remaining = LIMIT;
            byte[] buffer = new byte[32768];
            for (int i = 0; i < index.size(); i++) {
                String line = index.get(i);
                File child = new File(de, line.substring(65));
                if (!child.createNewFile()) throw new IOException();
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
            if (!temp.renameTo(root) && !root.isDirectory()) throw new IOException();
            return root;
        } finally {
            File[] files = de.listFiles();
            if (files != null) for (File file : files) file.delete();
            de.delete();
            temp.delete();
        }
    }
}
