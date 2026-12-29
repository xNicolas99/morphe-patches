package org.ungoogled.samsungkeyboard;

import android.text.InputType;
import android.view.inputmethod.EditorInfo;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Immutable after construction. All indexes are built on the IME's worker thread. */
final class CompletionWords {
    static final int LIMIT = 30;
    private static final String LETTERS = "abcdefghijklmnopqrstuvwxyzäöüß";
    private final Lexicon german, english;
    private final Map<String, String[]> contexts = new HashMap<>();

    CompletionWords(InputStream de, InputStream en) throws IOException {
        this(de, en, null);
    }

    CompletionWords(InputStream de, InputStream en, InputStream model) throws IOException {
        german = new Lexicon(de, 6479);
        english = new Lexicon(en, 8526);
        if (model == null) return;
        BufferedReader reader = reader(model);
        String line;
        while ((line = reader.readLine()) != null) {
            int boundary = line.indexOf('\t', 3);
            if (boundary < 4) throw new IOException("Malformed context list");
            contexts.put(line.substring(0, boundary), line.substring(boundary + 1).split("\t"));
        }
    }

    private static BufferedReader reader(InputStream stream) {
        return new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
    }

    // One copy of each spelling, two primitive indexes. Keep original frequency order inside a bucket.
    private static final class Lexicon {
        final String[] words;
        final int[] heads = new int[LETTERS.length() * LETTERS.length()], next, table;
        final int common;

        Lexicon(InputStream input, int frequent) throws IOException {
            BufferedReader reader = reader(input);
            ArrayList<String> entries = new ArrayList<>();
            String word;
            while ((word = reader.readLine()) != null) {
                if (word.length() >= 2 && word.length() <= LIMIT && bucket(word) >= 0) entries.add(word);
            }
            if (entries.isEmpty()) throw new IOException("Empty completion dictionary");
            words = entries.toArray(new String[0]);
            common = Math.min(frequent, words.length);
            next = new int[words.length];
            table = new int[Integer.highestOneBit(words.length * 2) << 1];
            for (int i = words.length - 1; i >= 0; i--) {
                int b = bucket(words[i]);
                next[i] = heads[b];
                heads[b] = i + 1;
                table[slot(words[i])] = i + 1;
            }
        }

        static int bucket(String text) {
            int a = LETTERS.indexOf(Character.toLowerCase(text.charAt(0)));
            int b = LETTERS.indexOf(Character.toLowerCase(text.charAt(1)));
            return (a < 0 || b < 0) ? -1 : a * LETTERS.length() + b;
        }

        private int slot(String value) {
            int hash = 0;
            for (int i = 0; i < value.length(); i++) hash = 31 * hash + Character.toLowerCase(value.charAt(i));
            int index = (hash ^ (hash >>> 16)) & (table.length - 1);
            while (table[index] != 0 && !words[table[index] - 1].equalsIgnoreCase(value))
                index = (index + 1) & (table.length - 1);
            return index;
        }

        int rank(String value) {
            return table[slot(value)] - 1;
        }

        int evidence(String value) {
            int r = rank(value);
            return r < 0 ? 0 : r < 500 ? 4 : r < common ? 2 : 1;
        }

        void complete(String prefix, List<String> results, boolean frequent) {
            if (prefix.length() == 1) {
                // Use the short frequency list only. The main index needs two letters.
                if (frequent && LETTERS.indexOf(Character.toLowerCase(prefix.charAt(0))) >= 0) {
                    for (int i = 0; i < common && results.size() < 3; i++) addMatch(words[i], prefix, results);
                }
                return;
            }
            int bucket = bucket(prefix);
            if (bucket < 0) return;
            for (int i = heads[bucket] - 1; i >= 0 && results.size() < 3; i = next[i] - 1) {
                if ((i < common) != frequent) {
                    if (frequent) break;
                    continue;
                }
                addMatch(words[i], prefix, results);
            }
        }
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
        if (text == null || start != end || start < 1 || start > text.length()) return "";
        if (start < text.length() && !Character.isWhitespace(text.charAt(start))) return "";
        int at = start;
        while (at > 0 && Character.isLetter(text.charAt(at - 1))) at--;
        if (start == at || start - at > LIMIT || (at > 0 && !Character.isWhitespace(text.charAt(at - 1)))) return "";
        return text.subSequence(at, start).toString();
    }

    static boolean learnable(String value) {
        if (value.length() < 3 || value.length() > 24) return false;
        for (int i = 0; i < value.length(); i++)
            if (LETTERS.indexOf(Character.toLowerCase(value.charAt(i))) < 0) return false;
        return true;
    }

    // Keep at most the two last words of one clause. Stop at punctuation, identifiers or line breaks.
    static String context(String before) {
        String result = "";
        int at = before.length();
        for (int i = 0; i < 2; i++) {
            while (at > 0 && before.charAt(at - 1) == ' ') at--;
            int end = at;
            while (at > 0 && Character.isLetter(before.charAt(at - 1))) at--;
            if (at == end || end - at > LIMIT || (at > 0 && before.charAt(at - 1) != ' ')) break;
            result = before.substring(at, end).toLowerCase(Locale.ROOT) + (result.isEmpty() ? "" : " " + result);
        }
        return result;
    }

    boolean german(String context, String input, boolean hint) {
        int score = 0;
        for (String token : context.split(" ")) {
            int weight = "i".equals(token) || "a".equals(token) ? -4 : german.evidence(token) - english.evidence(token);
            score += weight;
        }
        if (contexts.containsKey("de\t" + context)) score += 3;
        if (contexts.containsKey("en\t" + context)) score -= 3;
        String lower = input.toLowerCase(Locale.ROOT);
        if (lower.indexOf('ä') >= 0 || lower.indexOf('ö') >= 0 || lower.indexOf('ü') >= 0 || lower.indexOf('ß') >= 0)
            return true;
        if (input.length() >= 4) score += german.evidence(input) - english.evidence(input);
        return score == 0 ? hint : score > 0;
    }

    private static void addMatch(String word, String prefix, List<String> results) {
        if (results.size() >= 3 || word.length() <= prefix.length() ||
                !word.regionMatches(true, 0, prefix, 0, prefix.length())) return;
        String completion = word;
        if (!prefix.isEmpty()) {
            String suffix = word.substring(prefix.length());
            boolean caps = prefix.length() > 1 && prefix.equals(prefix.toUpperCase(Locale.ROOT));
            completion = prefix + (caps ? suffix.toUpperCase(Locale.ROOT) : suffix);
        }
        for (String previous : results) if (previous.equalsIgnoreCase(completion)) return;
        results.add(completion);
    }

    List<String> suggest(String prefix, boolean preferGerman) {
        return suggest(prefix, "", preferGerman, List.of());
    }

    List<String> suggest(String prefix, String context, boolean hint, List<String> personal) {
        ArrayList<String> results = new ArrayList<>(3);
        if (prefix.isEmpty() && context.isEmpty()) return results;
        boolean de = german(context, prefix, hint);
        String lang = de ? "de\t" : "en\t";
        if (prefix.length() >= 2) {
            for (String word : personal) addMatch(word, prefix, results);
            String fix = correction(prefix, de, false);
            if (fix != null && !contains(personal, prefix) && results.size() < 3) results.add(0, fix);
        }
        if (!context.isEmpty()) {
            String key = context;
            while (true) {
                String[] words = contexts.get(lang + key);
                if (words != null) for (String word : words) addMatch(word, prefix, results);
                int space = key.indexOf(' ');
                if (space < 0 || results.size() == 3) break;
                key = key.substring(space + 1);
            }
        }
        if (prefix.isEmpty()) return results;
        Lexicon first = de ? german : english, second = de ? english : german;
        first.complete(prefix, results, true);
        second.complete(prefix, results, true);
        first.complete(prefix, results, false);
        second.complete(prefix, results, false);
        return results;
    }

    static boolean contains(List<String> list, String word) {
        for (String entry : list) if (entry.equalsIgnoreCase(word)) return true;
        return false;
    }

    boolean known(String input) {
        return german.rank(input) >= 0 || english.rank(input) >= 0;
    }

    // One insertion, deletion, substitution or adjacent transposition. Auto-replace is deliberately stricter.
    String correction(String input, boolean de, boolean auto) {
        if (!learnable(input) || input.length() > 20 || input.equals(input.toUpperCase(Locale.ROOT))) return null;
        String word = input.toLowerCase(Locale.ROOT);
        boolean startsUpper = Character.isUpperCase(input.charAt(0));
        String title = Character.toUpperCase(word.charAt(0)) + word.substring(1);
        if (known(word)) {
            if (startsUpper && Character.isUpperCase(input.charAt(1)) && input.substring(2).equals(word.substring(2))
                    && !title.equals(input) && (german.evidence(word) >= 2 || english.evidence(word) >= 2)) return title;
            return null;
        }
        if (input.length() < (auto ? 5 : 4) || (!input.equals(word) && !input.equals(title))) return null;
        Match best = new Match(de ? german : english, de ? english : german);
        for (int i = 0; i <= word.length(); i++) {
            String left = word.substring(0, i), right = word.substring(i);
            if (i < word.length()) {
                best.consider(left + right.substring(1));
                if (right.length() >= 2) best.consider(left + right.charAt(1) + right.charAt(0) + right.substring(2));
            }
            for (int k = 0; k < LETTERS.length(); k++) {
                char c = LETTERS.charAt(k);
                best.consider(left + c + right);
                if (!right.isEmpty()) best.consider(left + c + right.substring(1));
            }
        }
        if (best.word == null || (auto && best.ambiguous)) return null;
        String fix = best.word;
        if (auto) {
            // Both languages can veto an ambiguous correction. Only a frequent spelling in
            // the active language may replace the user's text without a tap.
            int rank = best.first.rank(fix);
            if (rank < 0 || rank >= 3000) return null;
            fix = best.first.words[rank];
            // The dictionaries omit names and regular German verb forms.
            if (startsUpper && Character.isLowerCase(fix.charAt(0))) return null;
            if (de && word.endsWith("st") && fix.equalsIgnoreCase(word.substring(0, word.length() - 2) + "t"))
                return null;
        }
        return startsUpper ? Character.toUpperCase(fix.charAt(0)) + fix.substring(1) : fix;
    }

    private static final class Match {
        final Lexicon first, second;
        String word;
        int score = Integer.MAX_VALUE;
        boolean ambiguous;

        Match(Lexicon first, Lexicon second) {
            this.first = first;
            this.second = second;
        }

        void consider(String candidate) {
            offer(first, candidate, 0);
            offer(second, candidate, 1000);
        }

        private void offer(Lexicon lexicon, String candidate, int penalty) {
            int rank = lexicon.rank(candidate);
            if (rank < 0) return;
            if (rank < lexicon.common && score < 10000 && !candidate.equalsIgnoreCase(word)) ambiguous = true;
            int value = rank + penalty + (rank < lexicon.common ? 0 : 10000);
            if (value < score) {
                score = value;
                word = lexicon.words[rank];
            }
        }
    }
}
