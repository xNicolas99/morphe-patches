package org.ungoogled.samsungnotes.transfer;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Method;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

/** Names of exported notes: a zip refuses a name with half an emoji, which ended the whole export. */
public class ExportNamesTest {
    private static String safe(String s, int max) throws Exception {
        Method m = NotesExport.class.getDeclaredMethod("safe", String.class, int.class);
        m.setAccessible(true);
        return (String) m.invoke(null, s, max);
    }

    @Test
    public void namesNeverEndInHalfAnEmoji() throws Exception {
        String emoji = "\uD83D\uDE00";
        for (int length = 74; length < 84; length++) {
            String name = safe("a".repeat(length) + emoji + emoji + "end", 80);
            assertTrue(name.length() <= 80);
            try (ZipOutputStream zip = new ZipOutputStream(new ByteArrayOutputStream())) {
                zip.putNextEntry(new ZipEntry(name));
            }
        }
        assertEquals("a" + emoji, safe("a" + emoji, 80));
        assertEquals("a_b", safe("a\uD83Db", 80));
    }
}
