package org.ungoogled.honeyboardsave;

import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import org.ungoogled.honeyboardexport.LanguagePackPolicy;
import org.ungoogled.samsungkeyboard.HoneyboardManager;
import org.ungoogled.samsungkeyboard.PackStore;

import java.io.*;
import java.util.*;
import java.util.zip.*;

public final class BackupActivity extends HoneyboardManager {
    @Override protected boolean backupOnly() { return true; }

    @Override protected File findKeyboard() throws IOException {
        Set<File> choices = new HashSet<>();
        for (InputMethodInfo ime : getSystemService(InputMethodManager.class).getInputMethodList()) {
            if (!"com.samsung.android.honeyboard.service.HoneyBoardService".equals(ime.getServiceName())) continue;
            File apk = new File(ime.getServiceInfo().applicationInfo.sourceDir);
            try (ZipFile zip = new ZipFile(apk)) {
                if (PackStore.embedded(zip)) choices.add(apk);
            } catch (IOException ignored) { /* allow manual selection */ }
        }
        if (choices.size() != 1) throw new IOException();
        return choices.iterator().next();
    }

    @Override protected PackStore openStore(File apk) throws IOException {
        if (apk.length() > PackStore.MAX_INPUT) throw new IOException();
        try (ZipFile zip = new ZipFile(apk)) {
            ZipEntry entry = zip.getEntry("res/cL3.json"); // 594075400 raw/language
            if (entry == null || !PackStore.embedded(zip)) throw new IOException();
            try (InputStream input = zip.getInputStream(entry)) {
                return new PackStore(getCacheDir(), LanguagePackPolicy.catalog(input));
            }
        }
    }
}
