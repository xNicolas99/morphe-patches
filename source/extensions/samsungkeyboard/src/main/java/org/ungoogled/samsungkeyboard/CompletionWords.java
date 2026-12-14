package org.ungoogled.samsungkeyboard;

import android.text.InputType;
import android.view.inputmethod.EditorInfo;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Frequency-ordered public word lists. No editor data is added to the dictionary. */
final class CompletionWords {
    static final int LIMIT = 30;
    private final List<String> german;
    private final List<String> english;

    CompletionWords(InputStream de, InputStream en) throws IOException {
        german = read(de);
        english = read(en);
    }

    private static List<String> read(InputStream stream) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        List<String> words = new ArrayList<>();
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.length() >= 2 && line.length() <= LIMIT) words.add(line);
        }
        if (words.isEmpty()) throw new IOException("Empty completion dictionary");
        return words;
    }

    static boolean allowed(int type, int options) {
        int kind = type & (InputType.TYPE_MASK_CLASS | InputType.TYPE_MASK_VARIATION);
        return (kind == InputType.TYPE_CLASS_TEXT ||
                kind == (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE) ||
                kind == (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE))
                && (type & (InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE)) == 0
                && (options & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) == 0;
    }

    static String prefix(CharSequence text, int start, int end) {
        if (text == null || start != end || start < 2 || start > text.length()) return "";
        if (start < text.length() && !Character.isWhitespace(text.charAt(start))) return "";
        int at = start;
        while (at > 0 && Character.isLetter(text.charAt(at - 1))) at--;
        if (start - at < 2 || start - at > LIMIT || (at > 0 && !Character.isWhitespace(text.charAt(at - 1)))) return "";
        return text.subSequence(at, start).toString();
    }

    List<String> suggest(String prefix, boolean preferGerman) {
        List<String> results = new ArrayList<>(3);
        if (prefix.length() < 2) return results;
        List<String> first = preferGerman ? german : english;
        List<String> second = preferGerman ? english : german;
        add(first, prefix, results, 3);
        if (results.size() < 3) add(second, prefix, results, 3);
        return results;
    }

    private static void add(List<String> list, String prefix, List<String> results, int max) {
        boolean caps = prefix.equals(prefix.toUpperCase(Locale.ROOT));
        for (String word : list) {
            if (word.length() <= prefix.length() || !word.regionMatches(true, 0, prefix, 0, prefix.length())) continue;
            String suffix = word.substring(prefix.length());
            // Never change what the user has typed, including case.
            String completion = prefix + (caps ? suffix.toUpperCase(Locale.ROOT) : suffix);
            if (!results.contains(completion)) results.add(completion);
            if (results.size() == max) break;
        }
    }
}
