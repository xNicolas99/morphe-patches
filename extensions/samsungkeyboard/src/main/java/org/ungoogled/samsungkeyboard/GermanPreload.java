package org.ungoogled.samsungkeyboard;

import android.content.Context;
import android.os.UserManager;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/** Supplies a private preload root only to a stock scan with no existing preload tree. */
public final class GermanPreload {
    private static final String TAG = "HoneyboardModel";
    private static final String PREFIX = "honeyboard_de/";
    private static final long LIMIT = 384L * 1024 * 1024;
    private static final String RECOVERED = "-recovered";
    private static final String FOLDER = "[a-z]{2,5}(_[a-z]{2})?(_tf)?";
    private static final String LEAF = "(?:emoji_search/[A-Za-z0-9._+-]{1,108}|[\\p{L}\\p{M}\\p{Nd}._+():@=, -]{1,160})";
    private static final String HEADER = "#hb-preload-v1\n";
    private static volatile String suppliedRoot;
    private static File verified;
    private static String stamp;
    private static FileChannel lease;
    /** The folder Samsung is registering on this thread. The result is reported without its name. */
    private static final ThreadLocal<String> OFFERED = new ThreadLocal<>();
    private static FileLock shared;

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

    /** Imported packs and fonts are in storage Android opens only with the first unlock after a restart. */
    static boolean unlocked(Context context) {
        UserManager users = context.getSystemService(UserManager.class);
        return users == null || users.isUserUnlocked();
    }

    public static synchronized String root(Context context, String original) {
        try {
            if (original != null && !original.isEmpty() && occupied(new File(original))) {
                Log.i(TAG, "Existing system preload directory retained.");
                return original;
            }
            if (!unlocked(context)) {
                Log.w(TAG, "Scan before the first unlock. Private packs are not readable yet.");
                return original;
            }
            File downloaded = context.getApplicationContext().getDir("SwiftKey", Context.MODE_PRIVATE);
            PackStore.Snapshot current = managed(context);
            File parent = context.getNoBackupFilesDir().getCanonicalFile();
            if (current != null && current.sizes().size() == (current.hasFont() ? 1 : 0)) {
                claim(parent, null);
                return original;
            }
            Assets source = current == null ? name -> context.getAssets().open(PREFIX + name) : current::openModel;
            Plan plan = plan(source, downloaded);
            claim(parent, plan.name);
            if (plan.skipped > 0) Log.i(TAG, plan.skipped + " selected languages already have download directories.");
            if (plan.name == null) return original;
            // Every hash is checked once per process. Later scans only compare sizes and times.
            if (verified == null || !named(verified).equals(plan.name) || !stamp.equals(stamp(verified, plan.index))) {
                verified = null;
                File root = prepare(parent, source, plan);
                stamp = stamp(root, plan.index);
                verified = root;
            }
            Log.i(TAG, "Private language directory supplied to preload scan.");
            return supply(verified);
        } catch (IOException | RuntimeException | NoSuchAlgorithmException e) {
            Log.w(TAG, "Private model unavailable. Keeping original preload path.");
            return original;
        }
    }

    static boolean occupied(File file) {
        return PackStore.occupied(file);
    }

    private static String stamp(File root, ArrayList<String> index) {
        StringBuilder text = new StringBuilder();
        for (String line : index) {
            File file = new File(root, line.substring(65));
            text.append(file.length()).append(' ').append(file.lastModified()).append('\n');
        }
        return text.toString();
    }

    private static String named(File tree) {
        String name = tree.getName();
        return name.endsWith(RECOVERED) ? name.substring(0, name.length() - RECOVERED.length()) : name;
    }

    /**
     * Deletes trees of earlier selections. Samsung keeps full paths and opens the files later, so a tree only goes
     * while no process of the app holds the lease, not if the last run was given it, and only once Samsung accepted
     * each of its languages from a later tree. The lease file names both. A language taken out of the selection has no
     * later tree, so its model stays. Without a readable list nothing is deleted. The lease stays open until the process ends: closing it, or any
     * second channel to it, would release the lock.
     */
    static synchronized void claim(File parent, String wanted) {
        try {
            if (lease == null) {
                if (wanted == null && trees(parent).length == 0) return;
                lease = FileChannel.open(new File(parent, "hb-preload.lock").toPath(), StandardOpenOption.CREATE,
                        StandardOpenOption.READ, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
                try (FileLock alone = lease.tryLock()) {
                    if (alone != null) {
                        List<String> last = noted();
                        Map<String, String> accepted = accepted(last);
                        if (last != null) for (File tree : trees(parent)) {
                            String name = named(tree);
                            if (!last.contains(name) && !name.equals(wanted) && replaced(tree, accepted)) discard(tree);
                        }
                        // The next run may delete the last one's trees unless they are named again here.
                        StringBuilder text = new StringBuilder(HEADER);
                        for (Map.Entry<String, String> e : accepted.entrySet())
                            text.append(e.getValue()).append('/').append(e.getKey()).append('\n');
                        write(0, text + (wanted == null ? "" : wanted + "\n"));
                    }
                }
            }
            if (wanted == null) return;
            // Another process may be deleting. That takes moments, and it keeps what the list names.
            for (int i = 0; shared == null && i < 20; i++) {
                shared = lease.tryLock(0, Long.MAX_VALUE, true);
                if (shared == null) Thread.sleep(25);
            }
            List<String> last = noted();
            if (last == null) write(0, HEADER + wanted + "\n");
            else if (!last.contains(wanted)) write(lease.size(), wanted + "\n");
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "Earlier language directories kept.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static File[] trees(File parent) {
        File[] found = parent.listFiles(f -> f.getName().matches("hb-(preload|retired)-[0-9a-f]{64}(-recovered)?"));
        return found == null ? new File[0] : found;
    }

    /** The lines of the lease file: trees handed out, and tree/language where Samsung accepted that language. */
    private static List<String> noted() throws IOException {
        long size = lease.size();
        if (size < HEADER.length() || size > 65536) return null;
        ByteBuffer bytes = ByteBuffer.allocate((int) size);
        while (bytes.hasRemaining()) if (lease.read(bytes, bytes.position()) < 0) return null;
        String text = new String(bytes.array(), StandardCharsets.US_ASCII);
        if (!text.startsWith(HEADER) || !text.endsWith("\n")) return null;
        List<String> lines = new ArrayList<>();
        for (String line : text.substring(HEADER.length()).split("\n")) {
            if (line.isEmpty()) continue;
            if (!line.matches("hb-preload-[0-9a-f]{64}(/[a-z]{2,5}(_[a-z]{2})?)?")) return null;
            lines.add(line);
        }
        return lines;
    }

    /** Language -> the tree Samsung last accepted it from. */
    private static Map<String, String> accepted(List<String> lines) {
        Map<String, String> found = new TreeMap<>();
        if (lines != null) for (String line : lines) {
            int slash = line.indexOf('/');
            if (slash > 0) found.put(line.substring(slash + 1), line.substring(0, slash));
        }
        return found;
    }

    private static String language(String folder) {
        return folder.endsWith("_tf") ? folder.substring(0, folder.length() - 3) : folder;
    }

    /** Whether Samsung took every language of [tree] from another tree that is still there. */
    private static boolean replaced(File tree, Map<String, String> accepted) {
        // Decided in an earlier run, which did not get to the end.
        if (tree.getName().startsWith("hb-retired-")) return true;
        String[] folders = tree.list();
        if (folders == null) return false;
        for (String folder : folders) {
            String other = accepted.get(language(folder));
            if (other == null || other.equals(named(tree))) return false;
            File parent = tree.getParentFile();
            if (!new File(parent, other).isDirectory() && !new File(parent, other + RECOVERED).isDirectory()) return false;
        }
        return true;
    }

    static synchronized void accept(String root, String folder) {
        if (lease == null || shared == null || !folder.matches(FOLDER)) return;
        try {
            List<String> lines = noted();
            String language = language(folder), tree = named(new File(root));
            if (lines != null && !tree.equals(accepted(lines).get(language))) write(lease.size(), tree + "/" + language + "\n");
        } catch (IOException | RuntimeException e) {
            // Without the note the earlier directory stays.
        }
    }

    private static void write(long at, String text) throws IOException {
        if (at == 0) lease.truncate(0);
        ByteBuffer bytes = ByteBuffer.wrap(text.getBytes(StandardCharsets.US_ASCII));
        while (bytes.hasRemaining()) at += lease.write(bytes, at);
        lease.force(false);
    }

    private static void discard(File tree) {
        try (Stream<Path> walk = Files.walk(tree.toPath(), 4)) {
            ArrayList<Path> found = new ArrayList<>();
            for (Iterator<Path> it = walk.iterator(); it.hasNext();) {
                Path path = it.next();
                String name = tree.toPath().relativize(path).toString();
                boolean folder = Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS);
                // Anything we would not have put there: leave the whole tree.
                if (!(folder ? name.matches("|" + FOLDER + "(/emoji_search)?") :
                        Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && name.matches(FOLDER + "/" + LEAF))) return;
                found.add(tree.toPath().relativize(path));
            }
            // Renamed first, so that a scan never finds half a tree under a valid name.
            Path retired = new File(tree.getParentFile(), tree.getName().replace("preload", "retired")).toPath();
            if (!retired.equals(tree.toPath())) Files.move(tree.toPath(), retired, StandardCopyOption.ATOMIC_MOVE);
            for (int i = found.size() - 1; i >= 0; i--) Files.delete(retired.resolve(found.get(i)));
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "An earlier language directory was not deleted.");
        }
    }

    static String supply(File root) {
        String path = root.getAbsolutePath() + File.separator;
        suppliedRoot = path;
        return path;
    }

    public static void registration(String root, boolean registered) {
        String folder = OFFERED.get();
        OFFERED.remove();
        if (root == null || !root.equals(suppliedRoot)) return;
        if (registered && folder != null) accept(root, folder);
        Log.i(TAG, registered ? "Samsung accepted language pack registration. Prediction unverified." :
                "Samsung did not register the language pack.");
    }

    // Only fix the language lookup for our own staged Transformer directory. The OEM
    // scanner still registers the full, unmodified path, reads config.xml and loads the model.
    public static String locale(String root, String folder, String parsed) {
        if (root != null && root.equals(suppliedRoot)) OFFERED.set(folder);
        else OFFERED.remove();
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
        return prepare(parent, assets, plan(assets, downloaded));
    }

    /** The files to supply. No name when every selected language has a download. */
    private static final class Plan {
        final ArrayList<String> index = new ArrayList<>();
        final ArrayList<Integer> numbers = new ArrayList<>();
        int skipped;
        String name;
    }

    private static Plan plan(Assets assets, File downloaded) throws IOException, NoSuchAlgorithmException {
        Plan plan = new Plan();
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        HashSet<String> names = new HashSet<>();
        HashSet<String> folders = new HashSet<>(), locales = new HashSet<>(), skip = new HashSet<>();
        try (BufferedReader input = new BufferedReader(new InputStreamReader(assets.open("index"), StandardCharsets.UTF_8))) {
            if (!"#packs-v1".equals(input.readLine())) throw new IOException();
            int number = 0;
            for (String line; (line = input.readLine()) != null; number++) {
                if (number >= 2048 || !line.matches("[0-9a-f]{64} " + FOLDER + "/" + LEAF)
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
                plan.numbers.add(number);
                plan.index.add(line);
                sha.update((line + "\n").getBytes(StandardCharsets.UTF_8));
            }
        }
        if (folders.isEmpty()) throw new IOException();
        for (String folder : folders) if (!names.contains(folder + "/config.xml")) throw new IOException();
        plan.skipped = skip.size();
        if (plan.index.isEmpty() && folders.equals(skip)) return plan;
        if (plan.index.size() < 2) throw new IOException();
        plan.name = "hb-preload-" + hex(sha.digest());
        return plan;
    }

    private static File prepare(File parent, Assets assets, Plan plan) throws IOException, NoSuchAlgorithmException {
        PackStore.Scratch.clean(parent);
        if (plan.name == null) return null;
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        ArrayList<String> index = plan.index;
        File root = new File(parent, plan.name);
        if (root.exists()) {
            if (intact(root, index)) return root;
            // Never mutate possibly mapped files. Allow one independent recovery copy.
            root = new File(parent, root.getName() + RECOVERED);
            if (root.exists()) {
                if (intact(root, index)) return root;
                throw new IOException();
            }
        }
        try (PackStore.Scratch work = new PackStore.Scratch(parent, index)) {
            File temp = work.data;
            long remaining = LIMIT;
            byte[] buffer = new byte[32768];
            for (int i = 0; i < index.size(); i++) {
                String line = index.get(i);
                File child = new File(temp, line.substring(65));
                File de = new File(temp, line.substring(65, line.indexOf('/', 65)));
                if (!de.isDirectory()) {
                    if (!de.mkdir()) throw new IOException();
                }
                File dir = child.getParentFile();
                if (!dir.equals(de) && !dir.isDirectory()) {
                    if (!dir.mkdir()) throw new IOException();
                }
                if (!child.createNewFile()) throw new IOException();
                try (InputStream input = assets.open(plan.numbers.get(i) + ".bin");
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
        }
    }
}
