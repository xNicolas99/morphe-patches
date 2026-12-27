package org.ungoogled.xiaominotes.micloud;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import com.sun.net.httpserver.HttpServer;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class SyncTest {
    private Context context;
    private State state;
    private HttpServer server;
    private static final String PICTURE = "memo\n![pic](https://com.miui.notes/image/local.jpg)";
    private static final String RECORDING = "memo\n[recording](https://com.miui.notes/audio/local.m4a)";
    private volatile String entries = "[]";
    private MiCloudApi api;
    private volatile int postStatus = 200;
    private volatile String formatResponse = "{\"hasData\":true}";
    private volatile int readAttempts;
    // What the server stored for a new note, even if its answer never reached the phone.
    private volatile org.json.JSONObject stored, updated;
    private volatile String postResponse = "{}";
    private final List<String> writes = new CopyOnWriteArrayList<>();

    @Before public void init() throws Exception {
        context = RuntimeEnvironment.getApplication();
        state = State.get(context);
        state.set("syncTag", "start");
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String response = "{}";
            int status = 200;
            if ("POST".equals(exchange.getRequestMethod())) {
                String form = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                writes.add(path + "?" + URLDecoder.decode(form, StandardCharsets.UTF_8));
                status = postStatus;
                response = postResponse;
                boolean conflict = postResponse.contains("conflict");
                if (path.equals("/note/v2/note")) {
                    stored = made(form, "made1", "1");
                    if (conflict) response = "{\"entry\":{\"id\":\"made1\",\"tag\":\"1\"}}";
                }
                if (path.equals("/note/v2/note/cloud1") && !conflict) updated = made(form, "cloud1", "3");
                if (status == 0) {
                    exchange.close();
                    return;
                }
            } else if (path.endsWith("/retry")) {
                if (++readAttempts == 1) status = 503;
            } else if (path.endsWith("/hasData")) {
                response = formatResponse;
            } else if (path.endsWith("/sync/full/")) {
                response = "{\"note_view\":{\"data\":{\"syncTag\":\"next\",\"haveExtra\":" + haveExtra + ",\"entries\":" + entries + "}}}";
            } else if (path.endsWith("/full/page")) {
                response = "{\"lastPage\":" + lastPage + ",\"syncTag\":\"listed\",\"entries\":" + entries + "}";
            } else if (path.endsWith("/note/made1/")) {
                response = "{\"entry\":" + stored + "}";
            } else if (path.endsWith("/note/cloud2/")) {
                response = "{\"entry\":{\"id\":\"cloud2\",\"tag\":\"3\",\"content\":\"edited\",\"extraInfo\":{\"title\":\"title\"}}}";
            } else if (path.endsWith("/note/cloud1/")) {
                response = updated != null ? "{\"entry\":" + updated + "}"
                    : "{\"entry\":{\"id\":\"cloud1\",\"tag\":\"3\",\"content\":\"remote\"}}";
            }
            byte[] body = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Retry-After", "0");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        api = new MiCloudApi("http://127.0.0.1:" + server.getAddress().getPort(),
            "serviceToken=fixture", null, true, false);
    }

    private volatile boolean lastPage = true, haveExtra;

    private static org.json.JSONObject made(String form, String id, String tag) {
        try {
            String entry = null;
            for (String part : form.split("&"))
                if (part.startsWith("entry=")) entry = URLDecoder.decode(part.substring(6), StandardCharsets.UTF_8);
            return new org.json.JSONObject(entry).put("id", id).put("tag", tag).put("status", "normal");
        } catch (org.json.JSONException e) {
            throw new AssertionError(e);
        }
    }

    @After public void close() throws Exception {
        server.stop(0);
        state.close();
        // Each Robolectric method gets a new app directory but shares the sandbox's static fields.
        java.lang.reflect.Field instance = State.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, null);
    }

    private void track(int id, String body) {
        State.Note note = new State.Note();
        note.cloudId = "cloud" + id;
        note.localId = id;
        note.tag = "1";
        note.hash = State.hash("title", body);
        note.entry = "{}";
        state.put(note);
    }

    private void database(String text, Long deleted) {
        try (SQLiteDatabase db = context.openOrCreateDatabase(NotesStore.DB_NAME, 0, null)) {
            db.execSQL("CREATE TABLE documents (id INTEGER PRIMARY KEY, title TEXT, content TEXT, createdAt INTEGER, uuid TEXT, updatedAt INTEGER, "
                + "deletedAt INTEGER, parentId INTEGER, isPrivate INTEGER DEFAULT 0, noteType TEXT DEFAULT 'main', audioPath TEXT)");
            if (text != null) db.execSQL("INSERT INTO documents (id,title,content,createdAt,uuid,deletedAt) VALUES (1,'title',?,5,'first',?)",
                new Object[] {text, deleted});
        }
    }

    private CloudSync sync() throws Exception {
        try (NotesStore store = new NotesStore(context)) {
            CloudSync job = new CloudSync(context, api, state, store, null);
            job.sync();
            return job;
        }
    }

    private void missingRows(int count) {
        assertThrows(IOException.class, this::sync);
        assertTrue(writes.isEmpty());
        assertEquals(count, state.noteCount());
        assertNull(state.get("lastSync"));
    }

    @Test public void missingFile() {
        track(1, "old");
        track(2, "old");
        assertFalse(context.getDatabasePath(NotesStore.DB_NAME).exists());
        missingRows(2);
        assertEquals("start", state.get("syncTag"));
    }

    @Test public void emptyDatabase() {
        track(1, "old");
        database(null, null);
        missingRows(1);
    }

    @Test public void missingOneRow() {
        track(1, "old");
        track(2, "old");
        database("old", null);
        missingRows(2);
    }

    @Test public void explicitDeletion() throws Exception {
        track(1, "old");
        database("old", 123L);
        sync();
        assertEquals(1, writes.size());
        assertTrue(writes.get(0).startsWith("/note/v2/full/cloud1/delete?"));
        assertTrue(writes.get(0).contains("purge=false"));
        assertEquals(0, state.noteCount());
    }

    @Test public void encryptedAccountNeverUploads() throws Exception {
        track(1, "old");
        database("old", 123L);
        state.flag("e2ee", true);
        sync();
        assertTrue(writes.isEmpty());
        assertEquals(1, state.noteCount());
    }

    @Test public void newLocalImageIsNotUploadedAsAnEmptyNote() throws Exception {
        database(PICTURE, null);
        assertTrue(sync().syncSummary().contains("Sync incomplete"));
        assertTrue(writes.isEmpty());
        assertEquals(0, state.noteCount());
        assertNull(state.get("lastSync"));
    }

    @Test public void newRecordingDoesNotReplaceRemoteContentOrMarkAsSynced() throws Exception {
        track(1, "old");
        database(RECORDING, null);
        sync();
        assertTrue(writes.isEmpty());
        assertEquals(State.hash("title", "old"), state.note("cloud1").hash);
        assertNull(state.get("lastSync"));
    }

    @Test public void remoteEditPreservesPhotoDespiteLegacyFullHash() throws Exception {
        track(1, PICTURE);
        database(PICTURE, null);
        entries = "[{\"id\":\"cloud1\",\"tag\":\"3\"}]";
        sync();
        assertTrue(writes.isEmpty());
        try (NotesStore store = new NotesStore(context)) {
            assertEquals(PICTURE, store.note(1)[NotesStore.CONTENT]);
            assertEquals("remote", store.note(state.note("cloud1").localId)[NotesStore.CONTENT]);
        }
    }

    @Test public void remoteDeletionPreservesLocalRecording() throws Exception {
        track(1, RECORDING);
        database(RECORDING, null);
        entries = "[{\"id\":\"cloud1\",\"status\":\"deleted\"}]";
        sync();
        assertTrue(writes.isEmpty());
        try (NotesStore store = new NotesStore(context)) {
            assertNull(store.note(1)[NotesStore.DELETED]);
            assertEquals(RECORDING, store.note(1)[NotesStore.CONTENT]);
        }
        assertNull(state.note("cloud1"));
    }

    @Test public void knownCloudFileStillSyncs() throws Exception {
        track(1, "old");
        State.Note note = state.note("cloud1");
        note.entry = "{\"setting\":{\"data\":[{\"fileId\":\"local\"}]}}";
        state.put(note);
        database(PICTURE, null);
        sync();
        assertEquals(1, writes.size());
        String entry = writes.get(0).split("entry=", 2)[1].split("&", 2)[0];
        assertEquals(PICTURE.replace(".jpg", ""), new org.json.JSONObject(entry).getString("content"));
        assertNotNull(state.get("lastSync"));
    }

    @Test public void noReplayOfAmbiguousWrites() {
        for (int status : new int[] {429, 503, 0}) {
            writes.clear();
            postStatus = status;
            assertThrows(IOException.class, () -> api.post("/note", MiCloudApi.map("entry", "{}")));
            assertEquals("status " + status, 1, writes.size());
        }
    }

    @Test public void transientReadFailureStillRetries() throws Exception {
        api.get("/retry", null);
        assertEquals(2, readAttempts);
    }

    @Test public void inconclusiveFormatNeverResetsCursorOrUsesLegacyWrites() {
        track(1, "old");
        database("old", 123L);
        state.set("format", "/v2");
        for (String invalid : new String[] {"{}", "{\"hasData\":null}", "{\"hasData\":\"unknown\"}", "{\"code\":9}"}) {
            formatResponse = invalid;
            assertThrows(IOException.class, this::sync);
            assertTrue(writes.isEmpty());
            assertEquals("start", state.get("syncTag"));
            assertEquals("/v2", state.get("format"));
            assertEquals(1, state.noteCount());
            assertNull(state.get("lastSync"));
        }
    }

    @Test public void explicitLegacyFormatIsAccepted() throws Exception {
        track(1, "old");
        database("old", 123L);
        formatResponse = "{\"hasData\":false}";
        sync();
        assertEquals(1, writes.size());
        assertTrue(writes.get(0).startsWith("/note/full/cloud1/delete?"));
        assertEquals("", state.get("format"));
    }

    // ---- a new note whose upload was not confirmed

    /** The cloud keeps the note, the phone never gets the answer. The next pull then lists it. */
    private void loseCreateAnswer(int status) throws Exception {
        database("old", null);
        postStatus = status;
        assertThrows(IOException.class, this::sync);
        assertEquals(1, writes.size());
        assertEquals(0, state.noteCount());
        assertNull(state.get("lastSync"));
        entries = "[{\"id\":\"made1\",\"tag\":\"1\"}]";
        postStatus = 200;
        writes.clear();
    }

    private void sql(String statement) {
        try (SQLiteDatabase db = context.openOrCreateDatabase(NotesStore.DB_NAME, 0, null)) {
            db.execSQL(statement);
        }
    }

    private long rows() {
        try (SQLiteDatabase db = context.openOrCreateDatabase(NotesStore.DB_NAME, 0, null)) {
            return android.database.DatabaseUtils.queryNumEntries(db, "documents");
        }
    }

    private CloudImporter importNotes() throws Exception {
        try (NotesStore store = new NotesStore(context)) {
            CloudImporter job = new CloudImporter(context, api, state, store, null);
            job.run();
            return job;
        }
    }

    @Test public void lostCreateAnswerIsMatchedInsteadOfRepeated() throws Exception {
        loseCreateAnswer(0);
        sync();
        assertTrue(writes.isEmpty());
        assertEquals(1, rows());
        assertEquals(1, state.note("made1").localId);
        assertNotNull(state.get("lastSync"));
        entries = "[]";
        sync();
        assertTrue(writes.isEmpty());
        assertEquals(1, rows());
    }

    @Test public void serverErrorAfterCreateIsMatchedByManualImport() throws Exception {
        loseCreateAnswer(503);
        importNotes();
        assertEquals(1, rows());
        assertEquals(1, state.note("made1").localId);
        entries = "[]";
        sync();
        assertTrue(writes.isEmpty());
    }

    @Test public void editAfterLostCreateUpdatesTheSameCloudNote() throws Exception {
        loseCreateAnswer(0);
        sql("UPDATE documents SET content='edited'");
        sync();
        assertEquals(1, writes.size());
        assertTrue(writes.get(0), writes.get(0).startsWith("/note/v2/note/made1?"));
        assertTrue(writes.get(0).contains("edited"));
        assertEquals(1, rows());
        assertEquals(State.hash("title", "edited"), state.note("made1").hash);
    }

    @Test public void deletionAfterLostCreateGoesToTheCloudTrash() throws Exception {
        loseCreateAnswer(0);
        sql("UPDATE documents SET deletedAt=7");
        sync();
        assertEquals(1, writes.size());
        assertTrue(writes.get(0).startsWith("/note/v2/full/made1/delete?"));
        assertTrue(writes.get(0).contains("purge=false"));
        assertEquals(1, rows());
    }

    @Test public void createThatNeverArrivedIsSentOnceMore() throws Exception {
        loseCreateAnswer(503);
        entries = "[]";
        postResponse = "{\"entry\":{\"id\":\"made1\",\"tag\":\"1\"}}";
        sync();
        assertEquals(1, writes.size());
        assertTrue(writes.get(0).startsWith("/note/v2/note?"));
        assertEquals(1, state.note("made1").localId);
        sync();
        assertEquals(1, writes.size());
        assertEquals(1, rows());
    }

    @Test public void unreadCloudChangesHoldBackAnUnconfirmedCreate() throws Exception {
        loseCreateAnswer(0);
        String listed = entries;
        entries = "[]";
        haveExtra = true;
        assertThrows(IOException.class, this::sync);
        assertTrue(writes.isEmpty());
        assertEquals("next", state.get("syncTag"));
        entries = listed;
        haveExtra = false;
        sync();
        assertTrue(writes.isEmpty());
        assertEquals(1, state.note("made1").localId);
        assertEquals(1, rows());
    }

    @Test public void otherCloudNoteIsNeverMistakenForALostCreate() throws Exception {
        loseCreateAnswer(0);
        stored.put("content", "someone else's text");
        postResponse = "{\"entry\":{\"id\":\"made2\",\"tag\":\"1\"}}";
        sync();
        assertEquals(2, rows());
        assertEquals(1, state.note("made2").localId);
        try (NotesStore store = new NotesStore(context)) {
            assertEquals("old", store.note(1)[NotesStore.CONTENT]);
            assertEquals("someone else's text", store.note(state.note("made1").localId)[NotesStore.CONTENT]);
        }
    }

    @Test public void reusedLocalIdDoesNotOverwriteTheCloudNote() throws Exception {
        loseCreateAnswer(0);
        sql("UPDATE documents SET content='unrelated', uuid='second'");
        postResponse = "{\"entry\":{\"id\":\"made2\",\"tag\":\"1\"}}";
        sync();
        assertEquals(2, rows());
        assertNotEquals(1, state.note("made1").localId);
        assertEquals(1, state.note("made2").localId);
        for (String write : writes) assertFalse(write, write.contains("/made1"));
    }

    @Test public void refusedCreateAndAccountChangeLeaveNoMarker() throws Exception {
        database("old", null);
        postResponse = "{\"code\":10017}";
        assertTrue(sync().syncSummary().contains("refused"));
        assertTrue(state.unconfirmed().isEmpty());
        postStatus = 0;
        assertThrows(IOException.class, this::sync);
        assertEquals(1, state.unconfirmed().size());
        state.clearRecords();
        assertTrue(state.unconfirmed().isEmpty());
    }

    // ---- a change whose upload was not confirmed

    private void loseUpdateAnswer(int status, String body) throws Exception {
        if (state.note("cloud1") == null) track(1, "old");
        database(body, null);
        postStatus = status;
        assertThrows(IOException.class, this::sync);
        assertEquals(1, writes.size());
        assertTrue(writes.get(0).startsWith("/note/v2/note/cloud1?"));
        entries = "[{\"id\":\"cloud1\",\"tag\":\"3\"}]";
        postStatus = 200;
        writes.clear();
    }

    private void assertOneMappedNote(String hashedBody) {
        assertEquals(1, rows());
        assertEquals(1, state.noteCount());
        assertEquals(1, state.note("cloud1").localId);
        assertEquals("3", state.note("cloud1").tag);
        assertEquals(State.hash("title", hashedBody), state.note("cloud1").hash);
        assertTrue(state.unconfirmed().isEmpty());
    }

    @Test public void lostUpdateAnswerMakesNoConflictCopy() throws Exception {
        loseUpdateAnswer(0, "edited");
        assertEquals(0, sync().result.conflicts);
        assertTrue(writes.isEmpty());
        assertOneMappedNote("edited");
        assertNotNull(state.get("lastSync"));
    }

    @Test public void serverErrorAfterUpdateIsMatchedByManualImport() throws Exception {
        loseUpdateAnswer(503, "edited");
        importNotes();
        assertOneMappedNote("edited");
        entries = "[]";
        sync();
        assertTrue(writes.isEmpty());
    }

    @Test public void editAfterLostUpdateReplacesTheSameCloudNote() throws Exception {
        loseUpdateAnswer(0, "edited");
        sql("UPDATE documents SET content='edited again'");
        assertEquals(0, sync().result.conflicts);
        assertEquals(1, writes.size());
        assertTrue(writes.get(0).startsWith("/note/v2/note/cloud1?"));
        assertTrue(writes.get(0).contains("edited again"));
        assertTrue(writes.get(0).contains("\"tag\":\"3\""));
        assertOneMappedNote("edited again");
    }

    @Test public void undoAfterLostUpdateIsNotOverwritten() throws Exception {
        loseUpdateAnswer(0, "edited");
        sql("UPDATE documents SET content='old'");
        sync();
        assertEquals(1, writes.size());
        assertOneMappedNote("old");
        try (NotesStore store = new NotesStore(context)) {
            assertEquals("old", store.note(1)[NotesStore.CONTENT]);
        }
    }

    @Test public void deletionAfterLostUpdateStaysDeleted() throws Exception {
        loseUpdateAnswer(0, "edited");
        sql("UPDATE documents SET deletedAt=7");
        sync();
        assertEquals(1, writes.size());
        assertTrue(writes.get(0).startsWith("/note/v2/full/cloud1/delete?"));
        assertEquals(1, rows());
    }

    @Test public void pictureNoteSurvivesALostUpdateAnswer() throws Exception {
        track(1, "old");
        State.Note note = state.note("cloud1");
        note.entry = "{\"setting\":{\"data\":[{\"fileId\":\"local\"}]}}";
        state.put(note);
        java.io.File image = new java.io.File(context.getFilesDir(), "images/local.jpg");
        assertTrue(image.getParentFile().isDirectory() || image.getParentFile().mkdirs());
        java.nio.file.Files.write(image.toPath(), new byte[] {1});
        loseUpdateAnswer(0, PICTURE);
        assertEquals(0, sync().result.conflicts);
        assertTrue(writes.isEmpty());
        assertOneMappedNote(PICTURE);
    }

    @Test public void updateThatNeverArrivedIsSentAgain() throws Exception {
        loseUpdateAnswer(503, "edited");
        updated = null;
        entries = "[]";
        postResponse = "{\"tag\":\"3\"}";
        sync();
        assertEquals(1, writes.size());
        assertTrue(writes.get(0).contains("\"tag\":\"1\""));
        assertOneMappedNote("edited");
    }

    @Test public void realCloudEditAfterLostUpdateStillKeepsBoth() throws Exception {
        loseUpdateAnswer(0, "edited");
        updated.put("content", "edited elsewhere");
        postResponse = "{\"entry\":{\"id\":\"made1\",\"tag\":\"1\"}}";
        assertEquals(1, sync().result.conflicts);
        assertEquals(2, rows());
        assertEquals(1, state.note("made1").localId);
        try (NotesStore store = new NotesStore(context)) {
            assertEquals("edited", store.note(1)[NotesStore.CONTENT]);
            assertEquals("edited elsewhere", store.note(state.note("cloud1").localId)[NotesStore.CONTENT]);
        }
    }

    @Test public void sameTextInAnotherMappedNoteIsNotTheLostUpdate() throws Exception {
        track(1, "old");
        track(2, "old");
        database("edited", null);
        sql("INSERT INTO documents (id,title,content) VALUES (2,'title','old')");
        postStatus = 0;
        assertThrows(IOException.class, this::sync);
        postStatus = 200;
        writes.clear();
        entries = "[{\"id\":\"cloud2\",\"tag\":\"3\"},{\"id\":\"cloud1\",\"tag\":\"3\"}]";
        assertEquals(0, sync().result.conflicts);
        assertTrue(writes.isEmpty());
        assertEquals(2, rows());
        assertEquals(1, state.note("cloud1").localId);
        assertEquals(2, state.note("cloud2").localId);
    }

    @Test public void conflictAnswerComparesTheCloudText() throws Exception {
        track(1, "old");
        database("edited", null);
        postResponse = "{\"conflict\":true}";
        updated = new org.json.JSONObject("{\"id\":\"cloud1\",\"tag\":\"3\",\"content\":\"edited\","
            + "\"extraInfo\":{\"title\":\"title\"}}");
        assertEquals(0, sync().result.conflicts);
        assertEquals(1, writes.size());
        assertOneMappedNote("edited");
        // Different text is a conflict: both stay.
        sql("UPDATE documents SET content='mine'");
        assertEquals(1, sync().result.conflicts);
        assertEquals(2, rows());
        assertEquals(1, state.note("made1").localId);
        assertNotEquals(1, state.note("cloud1").localId);
    }

    // ---- mapped notes that are missing on the phone

    @Test public void importReleasesNotesGoneFromPhoneAndCloud() throws Exception {
        for (String gone : new String[] {"[]", "[{\"id\":\"cloud1\",\"tag\":\"2\",\"status\":\"deleted\"}]",
                "[{\"id\":\"cloud1\",\"tag\":\"2\",\"encryptInfo\":\"x\"}]"}) {
            context.deleteDatabase(NotesStore.DB_NAME);
            state.clearRecords();
            track(1, "old");
            track(2, "old");
            database(null, null);
            sql("INSERT INTO documents (id,title,content) VALUES (2,'title','old')");
            assertThrows(IOException.class, this::sync);
            entries = gone;
            assertTrue(gone, importNotes().result.summary().contains("removed from the sync list"));
            assertNull(gone, state.note("cloud1"));
            assertNotNull(gone, state.note("cloud2"));
            assertEquals(1, rows());
            entries = "[]";
            sync();
            assertTrue(gone, writes.isEmpty());
        }
    }

    @Test public void importStillRestoresNotesTheCloudHas() throws Exception {
        track(1, "old");
        database(null, null);
        entries = "[{\"id\":\"cloud1\",\"tag\":\"1\"}]";
        assertFalse(importNotes().result.summary().contains("sync list"));
        assertEquals(1, rows());
        assertNotNull(state.note("cloud1"));
        entries = "[]";
        sync();
        assertTrue(writes.isEmpty());
    }

    @Test public void mappingsSurviveWithoutADatabaseOrACompleteList() throws Exception {
        track(1, "old");
        importNotes();
        assertEquals(1, state.noteCount());
        database(null, null);
        lastPage = false;
        assertThrows(IOException.class, this::importNotes);
        assertEquals(1, state.noteCount());
        assertTrue(writes.isEmpty());
    }
}
