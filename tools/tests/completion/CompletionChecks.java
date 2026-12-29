package org.ungoogled.samsungkeyboard;

import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import java.io.*;
import java.nio.file.*;

public final class CompletionChecks {
    private static CompletionWords words(String[] args) throws IOException {
        Path dir = Path.of(args[0]);
        try (InputStream de = Files.newInputStream(dir.resolve("de.txt"));
             InputStream en = Files.newInputStream(dir.resolve("en.txt"));
             InputStream model = Files.newInputStream(dir.resolve("context.txt"))) {
            return new CompletionWords(de, en, model);
        }
    }

    public static void main(String[] args) throws Exception {
        Path dir = Path.of(args[0]);
        try (InputStream de = Files.newInputStream(dir.resolve("de.txt"));
             InputStream en = Files.newInputStream(dir.resolve("en.txt"));
             InputStream model = Files.newInputStream(dir.resolve("context.txt"))) {
            CompletionWords words = new CompletionWords(de, en, model);
            assert words.suggest("Tasta", true).contains("Tastatur");
            assert words.suggest("schö", true).contains("schön");
            assert words.suggest("hel", false).contains("hello");
            assert words.suggest("KEYB", false).contains("KEYBOARD");
            assert words.suggest("keybo", true).contains("keyboard");
            assert words.suggest("schö", false).contains("schön");
            assert words.suggest("w", false).size() == 3;
            assert words.suggest("T", true).stream().anyMatch(w ->
                    w.startsWith("T") && !w.equals(w.toUpperCase(java.util.Locale.ROOT)));
            assert words.suggest("", true).isEmpty();
            assert words.suggest("Ж", true).isEmpty();
            assert words.correction("T", true, true) == null;
            assert words.suggest("xxxxxxxx", true).isEmpty();
            assert words.suggest("ha", true).size() == 3;
            assert words.german("gehe heute", "", false);
            assert !words.german("thank you", "", true);
            assert words.german("", "schö", false);
            assert words.suggest("", "gehe heute", false, java.util.List.of()).contains("Abend");
            assert words.suggest("", "thank you", true, java.util.List.of()).contains("very");
            assert words.suggest("Ab", "gehe heute", false, java.util.List.of()).contains("Abend");
            assert words.suggest("Tastaur", true).contains("Tastatur");
            assert "Hallo".equals(words.correction("HAllo", true, true));
            assert "Tastatur".equals(words.correction("Tastaur", true, true));
            for (boolean german : new boolean[]{true, false}) {
                for (String word : new String[]{"Kevin", "Micha", "waser", "shnell", "einal", "versuchst"})
                    assert words.correction(word, german, true) == null : word;
            }
            assert "Kein".equals(words.correction("Kevin", true, false));
            assert "versucht".equals(words.correction("versuchst", true, false));
            assert words.correction("kevin", false, true) == null;
            assert words.correction("Tastaur", false, true) == null;
            assert "Tastatur".equals(words.correction("Tastaur", false, false));
            assert "keyboard".equals(words.correction("keybaord", false, false));
            assert "Tastatur".equals(words.correction("Tastattur", true, false));
            assert "Tastatur".equals(words.correction("Tastxtur", true, false));
            for (String safe : new String[]{"hallo", "hello", "HELLO", "TASTAUR", "123", "ATX-123", "hel", "KeyBoard"})
                assert words.correction(safe, false, true) == null : safe;
            assert words.suggest("Mein", "", true, java.util.List.of("MeinTestwort")).get(0).equals("MeinTestwort");
            assert !words.suggest("Tastaur", "", true, java.util.List.of("Tastaur")).contains("Tastatur");
            assert CompletionWords.context("Ich gehe heute ").equals("gehe heute");
            assert CompletionWords.context("a@test.com ").isEmpty();
            assert CompletionWords.context("yesterday. Today ").equals("today");
            assert !CompletionWords.learnable("abc123");
            assert !CompletionWords.learnable("foo@bar");
            assert CompletionWords.learnable("Spaßwort");
        }
        try {
            new CompletionWords(InputStream.nullInputStream(), InputStream.nullInputStream());
            throw new AssertionError("accepted missing dictionaries");
        } catch (IOException expected) {}
        assert CompletionWords.prefix("eine Tas", 8, 8).equals("Tas");
        assert CompletionWords.prefix("eine T", 6, 6).equals("T");
        assert CompletionWords.prefix("@T", 2, 2).isEmpty();
        assert CompletionWords.prefix("text", 2, 2).isEmpty();
        assert CompletionWords.prefix("text", 0, 4).isEmpty();
        assert CompletionWords.prefix("me@here", 7, 7).isEmpty();
        assert CompletionWords.prefix(null, -1, -1).isEmpty();
        assert CompletionWords.prefix("a".repeat(31), 31, 31).isEmpty();
        WordWindow initial = WordWindow.read("Tastaur", 7, 7, 0);
        WordWindow spaced = WordWindow.read("Tastaur ", 8, 8, 0);
        assert spaced.canCorrect(initial, 7, 7, 8);
        assert !spaced.canCorrect(initial, 6, 6, 8);
        assert !spaced.canCorrect(initial, 7, 6, 8);
        assert !spaced.canCorrect(null, 7, 7, 8);
        assert !spaced.canCorrect(WordWindow.read("Tastaur ", 7, 7, 0), 7, 7, 8);
        assert !spaced.canCorrect(WordWindow.read("Tastaur", 7, 7, -1), 7, 7, 8);
        assert !spaced.matches(WordWindow.read("Tastaur ", 8, 8, 9));
        assert !spaced.matches(WordWindow.read("Tasttur ", 8, 8, 0));
        assert WordWindow.read("Tastatur", 3, 5, 0) == null;
        assert WordWindow.read("Tastatur", 3, 3, 0) == null;
        assert WordWindow.read("Ich gehe heute ", 15, 15, 0).context.equals("gehe heute");
        Path privateDir = Files.createTempDirectory("personal-dictionary");
        try {
            PersonalWords personal = new PersonalWords(privateDir.toFile());
            personal.update("Testname", true);
            personal.update("testname", true);
            assert personal.entries().size() == 1;
            assert new PersonalWords(privateDir.toFile()).entries().contains("testname");
            try {
                personal.update("abc123", true);
                throw new AssertionError("saved a number");
            } catch (IllegalArgumentException expected) {}
            personal.update("Testname", false);
            assert new PersonalWords(privateDir.toFile()).entries().isEmpty();
            // Accepting a suggestion follows the typed case. The saved spelling must survive it.
            personal.update("Kowalski", true);
            personal.update("Musterwort", true);
            for (String typed : new String[]{"kowalski", "KOWALSKI", "Kowalski"}) {
                personal.used(typed);
                assert personal.entries().equals(java.util.List.of("Kowalski", "Musterwort")) : personal.entries();
            }
            assert new PersonalWords(privateDir.toFile()).entries().equals(java.util.List.of("Kowalski", "Musterwort"));
            assert words(args).suggest("kow", "", true, personal.entries()).get(0).equals("kowalski");
            personal.update("Musterwort", false);
            personal.used("musterwort"); // Removed meanwhile. Using an old suggestion must not bring it back.
            assert personal.entries().equals(java.util.List.of("Kowalski"));
            personal.update("KOWALSKI", true); // An explicit entry still sets the spelling.
            assert personal.entries().equals(java.util.List.of("KOWALSKI"));
            personal.clear();
        } finally {
            Files.deleteIfExists(privateDir);
        }
        int text = InputType.TYPE_CLASS_TEXT;
        assert CompletionWords.allowed(text, 0);
        assert CompletionWords.allowed(text | InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE, 0);
        assert !CompletionWords.allowed(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        for (int type : new int[]{InputType.TYPE_NULL, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_NUMBER,
                text | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, text | InputType.TYPE_TEXT_VARIATION_URI,
                text | InputType.TYPE_TEXT_VARIATION_PASSWORD, text | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                text | InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, text | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
                text | InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE}) assert !CompletionWords.allowed(type, 0);
        System.out.println("DE/EN word completion and editor exclusions passed");
    }
}
