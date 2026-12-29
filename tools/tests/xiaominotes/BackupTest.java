package org.ungoogled.xiaominotes.backup;

import android.content.Context;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import com.miui.notes.backup.NoteBackupAgent;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

/** Importing a synthetic MIUI backup more than once. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class BackupTest {
    private static final Uri FILE = Uri.parse("content://test/backup");
    private Context context;

    @Before public void init() throws Exception {
        context = RuntimeEnvironment.getApplication();
        sql("CREATE TABLE documents (id INTEGER PRIMARY KEY, uuid TEXT, deletedAt INTEGER, isPrivate INTEGER DEFAULT 0)");
        sql("CREATE TABLE folders (id INTEGER PRIMARY KEY, deletedAt INTEGER)");
        // The old notes database is Notes' own provider.
        Shadows.shadowOf(context.getContentResolver()).setCursor(Uri.parse("content://notes/note"),
            new org.robolectric.fakes.RoboCursor());
        NoteBackupAgent.broken = false;
        NoteBackupAgent.attachmentAnswer = NoteBackupAgent.attachments = 0;
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        file.write("MIUI BACKUP\n2\ncom.miui.notes Notes\n-1\n0\nANDROID BACKUP\n5\n0\nnone\n".getBytes(StandardCharsets.UTF_8));
        tar(file, "apps/com.miui.notes/miui_bak/_tmp_bak", field(10, both(note("NOTE1"), note("NOTE2"))));
        tar(file, "apps/com.miui.notes/miui_att/picture", new byte[] {1});
        file.write(new byte[1024]);
        byte[] bytes = file.toByteArray();
        Shadows.shadowOf(context.getContentResolver()).registerInputStreamSupplier(FILE, () -> new ByteArrayInputStream(bytes));
    }

    private static byte[] note(String uuid) {
        return field(2, field(106, uuid.getBytes(StandardCharsets.UTF_8)));
    }

    private static byte[] field(int number, byte[] value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int tag = number << 3 | 2;
        if (tag > 127) out.write(tag & 127 | 128);
        out.write(tag > 127 ? tag >> 7 : tag);
        out.write(value.length);
        out.write(value, 0, value.length);
        return out.toByteArray();
    }

    private static byte[] both(byte[] a, byte[] b) {
        byte[] out = java.util.Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private static void tar(ByteArrayOutputStream out, String name, byte[] data) {
        byte[] h = new byte[512];
        put(h, 0, name);
        put(h, 100, "0000600");
        put(h, 124, String.format("%011o", data.length));
        put(h, 148, "        ");
        h[156] = '0';
        put(h, 257, "ustar\00000");
        int sum = 0;
        for (byte b : h) sum += b & 0xff;
        put(h, 148, String.format("%06o\0 ", sum));
        out.write(h, 0, 512);
        out.write(data, 0, data.length);
        out.write(new byte[(512 - data.length % 512) % 512], 0, (512 - data.length % 512) % 512);
    }

    private static void put(byte[] to, int at, String s) {
        byte[] b = s.getBytes(StandardCharsets.ISO_8859_1);
        System.arraycopy(b, 0, to, at, b.length);
    }

    private void sql(String statement) {
        try (SQLiteDatabase db = context.openOrCreateDatabase("ai_agentic_db", 0, null)) {
            db.execSQL(statement);
        }
    }

    private long rows() {
        try (SQLiteDatabase db = context.openOrCreateDatabase("ai_agentic_db", 0, null)) {
            return DatabaseUtils.queryNumEntries(db, "documents");
        }
    }

    @Test public void deletedNotesComeBackOnlyWhenAskedFor() {
        BackupImport.Result first = BackupImport.run(context, FILE);
        assertEquals(first.toString(), 0, first.problem);
        assertEquals(2, rows());
        sql("DELETE FROM documents WHERE uuid='NOTE1'");
        BackupImport.Result second = BackupImport.run(context, FILE);
        assertEquals(second.toString(), 2, second.alreadyImported);
        assertEquals(1, rows());
        BackupImport.Result all = BackupImport.run(context, FILE, true);
        assertEquals(all.toString(), 0, all.problem);
        assertEquals(2, rows());
        assertEquals(2, NoteBackupAgent.attachments);
    }

    @Test public void importThatBroughtNothingIsNotRemembered() {
        NoteBackupAgent.broken = true;
        assertEquals(0, BackupImport.run(context, FILE).problem);
        assertEquals(0, rows());
        NoteBackupAgent.broken = false;
        assertEquals(0, BackupImport.run(context, FILE).alreadyImported);
        assertEquals(2, rows());
    }
}
