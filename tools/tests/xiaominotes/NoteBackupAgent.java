package com.miui.notes.backup;

import android.content.ContextWrapper;
import android.database.sqlite.SQLiteDatabase;
import android.os.ParcelFileDescriptor;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import miui.app.backup.BackupMeta;

/** Stands for Notes' restore code: adds a synthetic note for each "NOTE" in the record that is not there yet. */
public class NoteBackupAgent extends ContextWrapper {
    /** Notes logs an error in the record and still answers 0. */
    public static boolean broken;
    public static int attachmentAnswer;
    public static int attachments;

    public NoteBackupAgent() {
        super(null);
    }

    public int onDataRestore(BackupMeta meta, ParcelFileDescriptor data) throws Exception {
        String record;
        try (FileInputStream in = new FileInputStream(data.getFileDescriptor())) {
            record = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
        if (broken) return 0;
        try (SQLiteDatabase db = openOrCreateDatabase("ai_agentic_db", 0, null)) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("NOTE\\d").matcher(record);
            while (m.find()) db.execSQL("INSERT INTO documents (uuid) SELECT ? WHERE NOT EXISTS (SELECT 1 FROM documents WHERE uuid = ?)",
                new Object[] {m.group(), m.group()});
        }
        return 0;
    }

    public int onAttachRestore(BackupMeta meta, ParcelFileDescriptor data, String name) {
        attachments++;
        return attachmentAnswer;
    }

    public void onRestoreEnd(BackupMeta meta) {
    }
}
