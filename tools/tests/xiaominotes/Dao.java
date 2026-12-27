package org.ungoogled.xiaominotes.micloud;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import com.miui.notes.storage.entity.NoteEntity;

/** Test substitute for the three Morphe-injected methods. */
final class Dao {
    static long putNote(Object db, Object entity) {
        NoteEntity note = (NoteEntity) entity;
        ContentValues values = new ContentValues();
        if (note.id != 0) values.put("id", note.id);
        values.put("title", note.title);
        values.put("content", note.body);
        values.put("deletedAt", note.deleted);
        try (SQLiteDatabase notes = ((Context) db).openOrCreateDatabase(NotesStore.DB_NAME, 0, null)) {
            return notes.insertWithOnConflict("documents", null, values, SQLiteDatabase.CONFLICT_REPLACE);
        }
    }

    static long addFolder(Object db, Object folder) {
        throw new AssertionError("Unexpected folder");
    }

    static String toMarkdown(String content) {
        return content;
    }
}
