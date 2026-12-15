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
        return BASIC.matcher(path).matches() || rich && (EXTRA.matcher(path).matches() || VF.matcher(path).matches());
    }

    public static boolean needsMainModel(String folder, Collection<String> paths) {
        if (folder.endsWith("_tf")) return true;
        for (String path : paths) if (!BASIC.matcher(path).matches()) return true;
        return false;
    }

    /** A null result means the file set matches a known layout. Check contents and sizes separately. */
    public static String problem(String folder, Collection<String> paths) {
        int lm = 0, vf = 0;
        boolean config = false, dot = false, metadata = false, one = false, two = false, three = false;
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
            one |= path.endsWith(".lm1");
            two |= path.endsWith(".lm2");
            three |= path.endsWith(".lm3");
        }
        if (!config) return "config.xml fehlt.";
        if (search && !(searchConfig && searchModel)) return "Emoji-Suchmodell unvollständig.";
        if (vf > 0) {
            if (folder.endsWith("_tf") || vf != 1 || !dot || lm < 2 || !two || !three || !metadata)
                return "Modellteil fehlt oder unerwartete .vf-Datei.";
        } else if (folder.endsWith("_tf") || one || two || three) {
            if (!dot || lm < 1 || !one || !two || !three || !metadata) return "Modellteil fehlt.";
        } else if (needsMainModel(folder, paths) && (!dot || lm < 1)) {
            return "Modellteil fehlt. .config und .lm erforderlich.";
        }
        return null;
    }
}
