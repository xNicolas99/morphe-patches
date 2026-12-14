package org.ungoogled.samsungkeyboard;

import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import java.io.*;
import java.nio.file.*;

public final class CompletionChecks {
    public static void main(String[] args) throws Exception {
        Path dir = Path.of(args[0]);
        try (InputStream de = Files.newInputStream(dir.resolve("de.txt"));
             InputStream en = Files.newInputStream(dir.resolve("en.txt"))) {
            CompletionWords words = new CompletionWords(de, en);
            assert words.suggest("Tasta", true).contains("Tastatur");
            assert words.suggest("schö", true).contains("schön");
            assert words.suggest("hel", false).contains("hello");
            assert words.suggest("KEYB", false).contains("KEYBOARD");
            assert words.suggest("keybo", true).contains("keyboard");
            assert words.suggest("schö", false).contains("schön");
            assert words.suggest("w", false).isEmpty();
            assert words.suggest("xxxxxxxx", true).isEmpty();
            assert words.suggest("ha", true).size() == 3;
        }
        try {
            new CompletionWords(InputStream.nullInputStream(), InputStream.nullInputStream());
            throw new AssertionError("accepted missing dictionaries");
        } catch (IOException expected) {}
        assert CompletionWords.prefix("eine Tas", 8, 8).equals("Tas");
        assert CompletionWords.prefix("text", 2, 2).isEmpty();
        assert CompletionWords.prefix("text", 0, 4).isEmpty();
        assert CompletionWords.prefix("me@here", 7, 7).isEmpty();
        assert CompletionWords.prefix(null, -1, -1).isEmpty();
        assert CompletionWords.prefix("a".repeat(31), 31, 31).isEmpty();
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
