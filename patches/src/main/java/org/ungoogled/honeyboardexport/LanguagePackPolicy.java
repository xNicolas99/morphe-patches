package org.ungoogled.honeyboardexport;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared by the Galaxy exporter and the Morphe importer. No Android or JSON runtime dependency. */
public final class LanguagePackPolicy {
    public static final int MAX_PACKS = 16;
    public static final long MAX_BYTES = 128L * 1024 * 1024;
    public static final long MAX_MODEL = 96L * 1024 * 1024;
    private static final Pattern CODE = Pattern.compile("[a-z]{2,5}(?:_[a-z]{2})?");
    // Only read adjacent language/country pairs from Honeyboard's bundled raw/language resource.
    // An export never gets to supply the list of directories to scan.
    private static final Pattern PAIR = Pattern.compile(
            "\"languageCode\"\\s*:\\s*\"([a-z]{2,5})\"\\s*,\\s*\"countryCode\"\\s*:\\s*\"([A-Za-z]{2}|)\"");
    private static final Pattern BASIC = Pattern.compile(
            "config\\.xml|\\.config|[A-Za-z0-9._-]{1,100}\\.(lm|config|bin|dat|model)");
    private static final Pattern EXTRA = Pattern.compile(
            "(?:emoji_search/)?(?:\\.config|[A-Za-z0-9._+-]{1,100}\\.(lm[123]?|config|bin|dat|model|json|zlib))");
    private static final Pattern VF = Pattern.compile("[A-Za-z0-9._+-]{0,100}\\.vf");
    private static final Pattern PLAIN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_+-]{0,99}");
    // The Galaxy inventory groups both long extensions and compound suffixes
    // under "Sonstige". Such a name must be an explicit file reference.
    private static final Pattern LEAF = Pattern.compile("[\\p{L}\\p{M}\\p{Nd}._+():@=, -]{1,160}");
    private static final Pattern SIMPLE_SUFFIX = Pattern.compile("[A-Za-z0-9]{1,10}");
    private static final Pattern FILE_REFERENCE = Pattern.compile(
            "\"(?:path|vocab-filter|bloom-filter|modelFilename|filename|file)\"\\s*:\\s*\"([^\"\\r\\n]{1,960})\"");
    private static final Pattern ESCAPE = Pattern.compile("\\\\u([0-9a-fA-F]{4})");
    private static final Pattern NUMBERED = Pattern.compile("[A-Za-z0-9._+-]{1,100}\\.lm[123]");
    private static final String[] PRIVATE = {"dynamic", "learned", "personal", "original.lm", "user",
            "history", "backup", "account", "private"};

    private LanguagePackPolicy() {}

    public static Set<String> catalog(InputStream source) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n; (n = source.read(buffer)) != -1;) {
            if (bytes.size() + n > 2 * 1024 * 1024) throw new IOException("Language catalog too large");
            bytes.write(buffer, 0, n);
        }
        String text = new String(bytes.toByteArray(), StandardCharsets.UTF_8).trim();
        if (!text.startsWith("{") || !text.endsWith("}") || !text.contains("\"language\""))
            throw new IOException("Invalid language catalog");
        Set<String> ids = new LinkedHashSet<>();
        Matcher m = PAIR.matcher(text);
        while (m.find()) {
            String region = m.group(2).toLowerCase(Locale.ROOT);
            String id = m.group(1) + (region.isEmpty() ? "" : "_" + region);
            if (!id.endsWith("_tf") && !id.endsWith("_pp") && !personal(id)) ids.add(id);
        }
        if (ids.isEmpty() || ids.size() > 4096) throw new IOException("Missing language catalog");
        return Collections.unmodifiableSet(ids);
    }

    public static String base(String folder) {
        return folder.endsWith("_tf") ? folder.substring(0, folder.length() - 3) : folder;
    }

    public static boolean supported(String folder, Set<String> catalog) {
        String id = base(folder);
        return CODE.matcher(id).matches() && !id.endsWith("_tf") && !id.endsWith("_pp") && catalog.contains(id);
    }

    public static boolean personal(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        for (String term : PRIVATE) if (lower.contains(term)) return true;
        return false;
    }

    public static boolean allowed(String path, boolean rich) {
        if (personal(path) || path.contains("..")) return false;
        return BASIC.matcher(path).matches() || rich &&
                (EXTRA.matcher(path).matches() || VF.matcher(path).matches() || companion(path));
    }

    // This only classifies an entry already present in the model directory. Never
    // construct filesystem paths from a value supplied by the configuration.
    public static boolean companion(String path) {
        if (personal(path) || path.contains("..") || !LEAF.matcher(path).matches()
                || path.startsWith(" ") || path.endsWith(" ") || path.endsWith(".")
                || path.getBytes(StandardCharsets.UTF_8).length > 240) return false;
        int dot = path.lastIndexOf('.');
        // A short extension belongs to a known type or remains unsupported. A
        // config reference must never turn .so, .apk, .db, etc. into model files.
        return dot < 0 || !SIMPLE_SUFFIX.matcher(path.substring(dot + 1)).matches();
    }

    public static boolean declared(String path, InputStream config) throws IOException {
        if (!companion(path)) return false;
        byte[] bytes = new byte[65537];
        int size = fill(config, bytes);
        if (size > 65536) return false;
        String text = new String(bytes, 0, size, StandardCharsets.UTF_8);
        Matcher references = FILE_REFERENCE.matcher(text);
        while (references.find()) {
            String value = references.group(1);
            if (value.indexOf('\\') >= 0) {
                Matcher escapes = ESCAPE.matcher(value);
                StringBuffer decoded = new StringBuffer();
                while (escapes.find()) {
                    char c = (char) Integer.parseInt(escapes.group(1), 16);
                    escapes.appendReplacement(decoded, Matcher.quoteReplacement(String.valueOf(c)));
                }
                value = escapes.appendTail(decoded).toString();
            }
            if (path.equals(value)) return true;
        }
        // Retain the legacy bare-token format for simple extensionless names only.
        return PLAIN.matcher(path).matches() && Pattern.compile(
                "(?:^|[\\s\"'=,:\\[])" + Pattern.quote(path) + "(?=$|[\\s\"',;\\]}])").matcher(text).find();
    }

    /** InputStream.readNBytes, which Android has only from 13 on. The Galaxy exporter runs from 8. */
    public static int fill(InputStream input, byte[] buffer) throws IOException {
        int count = 0;
        for (int n; count < buffer.length && (n = input.read(buffer, count, buffer.length - count)) != -1;) count += n;
        return count;
    }

    public static boolean blockedHeader(byte[] bytes, int length) {
        if (length < 4) return false;
        int header = (bytes[0] & 255) << 24 | (bytes[1] & 255) << 16 | (bytes[2] & 255) << 8 | (bytes[3] & 255);
        return header == 0x7f454c46 || header == 0x6465780a || header == 0x504b0304 || header == 0xcafebabe;
    }

    public static boolean needsMainModel(String folder, Collection<String> paths) {
        if (folder.endsWith("_tf")) return true;
        for (String path : paths) if (!BASIC.matcher(path).matches()) return true;
        return false;
    }

    /** A large emoji dictionary or a sidecar cannot stand in for the main language model. */
    public static final class BinaryCheck {
        private final boolean rich, numbered;
        private boolean found, badCompanion;
        private long largest;

        public BinaryCheck(String folder, Collection<String> paths) {
            rich = needsMainModel(folder, paths);
            boolean main = false, parts = false;
            for (String path : paths) {
                if (path.indexOf('/') >= 0) continue;
                main |= path.endsWith(".lm");
                parts |= NUMBERED.matcher(path).matches();
            }
            numbered = !folder.endsWith("_tf") && !main && parts;
        }

        public void observe(String path, long size, boolean zero) {
            if (path.indexOf('/') >= 0 || path.equals("config.xml")) return;
            boolean binary = size >= 4096 && zero;
            if (companion(path)) {
                badCompanion |= !binary;
                return;
            }
            if (rich && !(numbered ? NUMBERED.matcher(path).matches() : path.endsWith(".lm"))) return;
            largest = Math.max(largest, size);
            found |= binary;
        }

        public String problem() {
            if (badCompanion) return "Bestätigte Zusatzdatei besteht die Binärprüfung nicht.";
            if (found) return null;
            if (largest == 0) return "Keine .lm-Datei im Hauptordner.";
            if (largest < 4096) return "Größte passende Datei zu klein (" + largest + " B, mindestens 4096 B).";
            if (numbered) return "Kein nummerierter Modellteil ab 4096 B enthält ein Nullbyte.";
            return rich ? "Keine .lm-Datei ab 4096 B im Hauptordner enthält ein Nullbyte."
                    : "Keine Binärdatei ab 4096 B enthält ein Nullbyte.";
        }
    }

    /** A null result means the file set matches a known layout. Check contents and sizes separately. */
    public static String problem(String folder, Collection<String> paths) {
        int lm = 0, vf = 0, plain = 0, thirds = 0;
        boolean config = false, dot = false, metadata = false, one = false, two = false;
        boolean search = false, searchConfig = false, searchModel = false;
        for (String path : paths) {
            if (!allowed(path, true)) return "Unbekannter Dateityp oder unzulässiger Name.";
            if (path.startsWith("emoji_search/")) {
                search = true;
                searchConfig |= path.equals("emoji_search/.config");
                searchModel |= path.endsWith(".lm");
                continue;
            }
            config |= path.equals("config.xml");
            dot |= path.equals(".config");
            metadata |= path.endsWith(".json");
            if (path.endsWith(".lm")) lm++;
            if (path.endsWith(".vf")) vf++;
            if (companion(path)) plain++;
            if (path.endsWith(".lm3")) thirds++;
            one |= path.endsWith(".lm1");
            two |= path.endsWith(".lm2");
        }
        boolean three = thirds > 0;
        if (!config) return "config.xml fehlt.";
        if (search && !(searchConfig && searchModel)) return "Emoji-Suchmodell unvollständig.";
        if (plain > 0) {
            if (folder.endsWith("_tf") || plain != 1 || !dot || !metadata || lm == 0 || !two || !three || vf > 1)
                return "Paketaufbau passt nicht zur Zusatzdatei.";
        } else if (vf > 0) {
            if (folder.endsWith("_tf") || vf != 1 || !dot || lm < 2 || !two || !three || !metadata)
                return "Modellteil fehlt oder unerwartete .vf-Datei.";
        } else if (!folder.endsWith("_tf") && lm == 0 && (one || two || three)) {
            // The observed layout without .lm2 has three .lm3 files. Accepting
            // two would also admit the standard layout after a lost .lm2 file.
            if (!dot || !metadata || !one || !three || (!two && thirds < 3))
                return "Nummerierte Modellteile unvollständig.";
        } else if (folder.endsWith("_tf") || one || two || three) {
            if (!dot || lm < 1 || !one || !two || !three || !metadata) return "Modellteil fehlt.";
        } else if (needsMainModel(folder, paths) && (!dot || lm < 1)) {
            return "Modellteil fehlt. .config und .lm erforderlich.";
        }
        return null;
    }
}
