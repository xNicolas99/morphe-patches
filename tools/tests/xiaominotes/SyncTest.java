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
            } else if (path.endsWith("/file/full")) {
                downloads++;
                status = fileStatus;
            } else if (answers.containsKey(path)) {
                Object answer = answers.get(path);
                if (answer instanceof Integer) status = (Integer) answer;
                else response = (String) answer;
                Runnable during = whileReading;
                if (during != null) during.run();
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
    /** Answers for single notes: a JSON text, or an HTTP status. */
    private final java.util.Map<String, Object> answers = new java.util.concurrent.ConcurrentHashMap<>();
    /** What happens on the phone while such an answer is on its way. */
    private volatile Runnable whileReading;
    private volatile int fileStatus = 200, downloads;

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
        Dao.beforeUpdate = null;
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

    // ---- a note written on the phone while the cloud's version of it is on its way

    private void cloudNote(String id, String fields) {
        answers.put("/note/v2/note/" + id + "/", "{\"entry\":{\"id\":\"" + id + "\"," + fields + "}}");
    }

    private void cloudEdit() {
        track(1, "old");
        database("old", null);
        cloudNote("cloud1", "\"tag\":\"3\",\"content\":\"remote\",\"extraInfo\":{\"title\":\"title\"}");
        entries = "[{\"id\":\"cloud1\",\"tag\":\"3\"}]";
        postResponse = "{\"entry\":{\"id\":\"made1\",\"tag\":\"1\"}}";
    }

    private String text(long id) throws Exception {
        try (NotesStore store = new NotesStore(context)) {
            Object[] note = store.note(id);
            return note == null ? null : note[NotesStore.TITLE] + "|" + note[NotesStore.CONTENT]
                + (note[NotesStore.DELETED] == null ? "" : "|deleted");
        }
    }

    @Test public void unchangedNoteTakesTheCloudVersion() throws Exception {
        cloudEdit();
        assertEquals(1, sync().result.updated);
        assertEquals("title|remote", text(1));
        assertEquals(1, rows());
        assertTrue(writes.isEmpty());
    }

    private void assertBothKept(String mine) throws Exception {
        assertEquals(2, rows());
        assertEquals("title|" + mine, text(1));
        assertEquals("title (conflict)|remote", text(state.note("cloud1").localId));
        assertEquals(1, state.note("made1").localId);
        assertEquals(1, writes.size());
        assertTrue(writes.get(0).contains(mine));
    }

    @Test public void editDuringTheDownloadIsNeverOverwritten() throws Exception {
        cloudEdit();
        whileReading = () -> sql("UPDATE documents SET content='edited meanwhile' WHERE id=1");
        assertEquals(1, sync().result.conflicts);
        assertBothKept("edited meanwhile");
    }

    @Test public void editJustBeforeTheWriteIsNeverOverwritten() throws Exception {
        cloudEdit();
        Dao.beforeUpdate = () -> sql("UPDATE documents SET content='edited last' WHERE id=1");
        assertEquals(1, sync().result.conflicts);
        assertBothKept("edited last");
    }

    @Test public void otherChangeDuringTheDownloadDoesNotStopTheUpdate() throws Exception {
        cloudEdit();
        Dao.beforeUpdate = () -> sql("UPDATE documents SET audioPath='x' WHERE id=1");
        assertEquals(1, sync().result.updated);
        assertEquals("title|remote", text(1));
        assertEquals(1, rows());
    }

    @Test public void deletionDuringAnImportStaysDeleted() throws Exception {
        cloudEdit();
        whileReading = () -> sql("UPDATE documents SET deletedAt=9 WHERE id=1");
        assertEquals(1, importNotes().result.deletedHere);
        assertEquals("title|old|deleted", text(1));
        assertEquals(1, rows());
    }

    @Test public void editDuringACloudDeletionIsKept() throws Exception {
        track(1, "old");
        database("old", null);
        entries = "[{\"id\":\"cloud1\",\"status\":\"deleted\"}]";
        postResponse = "{\"entry\":{\"id\":\"made1\",\"tag\":\"1\"}}";
        Dao.beforeUpdate = () -> sql("UPDATE documents SET content='edited last' WHERE id=1");
        assertEquals(1, sync().result.conflicts);
        assertEquals("title|edited last", text(1));
        assertEquals(1, state.note("made1").localId);
    }

    @Test public void oldTextSavedAgainByAnOpenEditorKeepsBoth() throws Exception {
        cloudEdit();
        sync();
        sql("UPDATE documents SET content='old' WHERE id=1");
        entries = "[]";
        assertEquals(1, sync().result.conflicts);
        assertBothKept("old");
        sync();
        assertEquals(1, writes.size());
    }

    @Test public void noteIsLeftAloneWhileAnotherScreenOfNotesIsOpen() throws Exception {
        java.lang.reflect.Field list = OpenNotes.class.getDeclaredField("list");
        list.setAccessible(true);
        list.set(null, null);
        cloudEdit();
        CloudSync.onAppOpen(org.robolectric.Robolectric.buildActivity(ListScreen.class).setup().get());
        assertFalse(OpenNotes.any());
        org.robolectric.android.controller.ActivityController<android.app.Activity> editor =
            org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup();
        assertTrue(OpenNotes.any());
        CloudSync job = sync();
        assertEquals(1, job.result.deferred);
        assertTrue(job.syncSummary(), job.syncSummary().startsWith("Sync incomplete."));
        assertEquals("title|old", text(1));
        assertTrue(writes.isEmpty());
        assertNull(state.get("lastSync"));
        editor.pause().stop();
        assertFalse(OpenNotes.any());
        // The cloud does not list it a second time.
        entries = "[]";
        assertEquals(1, sync().result.updated);
        assertEquals("title|remote", text(1));
        assertNotNull(state.get("lastSync"));
    }

    public static final class ListScreen extends android.app.Activity {
    }

    // ---- attachments

    @Test public void failedAttachmentsAreFetchedLater() throws Exception {
        database(null, null);
        cloudNote("cloud5", "\"tag\":\"1\",\"content\":\"a ![p](https://com.miui.notes/image/pic5) [s](https://com.miui.notes/audio/snd5)\","
            + "\"setting\":{\"data\":[{\"fileId\":\"pic5\",\"mimeType\":\"image/png\"},{\"fileId\":\"snd5\"}]},\"extraInfo\":{\"title\":\"title\"}");
        entries = "[{\"id\":\"cloud5\",\"tag\":\"1\"}]";
        fileStatus = 500;
        assertEquals(2, sync().result.failedFiles);
        assertEquals(2, downloads);
        long id = state.note("cloud5").localId;
        entries = "[]";
        // In the background at most once a day, when asked for at once.
        try (NotesStore store = new NotesStore(context)) {
            CloudSync job = new CloudSync(context, api, state, store, null);
            job.retryFiles = false;
            job.sync();
        }
        assertEquals(2, downloads);
        fileStatus = 200;
        assertEquals(0, sync().result.failedFiles);
        assertEquals("title|a ![p](https://com.miui.notes/image/pic5.png) [s](https://com.miui.notes/audio/snd5)", text(id));
        assertTrue(new java.io.File(context.getFilesDir(), "images/pic5.png").length() > 0);
        assertTrue(new java.io.File(context.getFilesDir(), "audio/snd5").length() > 0);
        assertTrue(writes.isEmpty());
        sync();
        assertEquals(4, downloads);
        assertTrue(writes.isEmpty());
    }

    @Test public void importRepairsAttachmentsAnOlderVersionGaveUpOn() throws Exception {
        String body = "![p](https://com.miui.notes/image/pic5)";
        track(1, body);
        state.change("cloud1", "entry", "{\"setting\":{\"data\":[{\"fileId\":\"pic5\",\"mimeType\":\"image/png\"}]}}");
        database(body, null);
        entries = "[{\"id\":\"cloud1\",\"tag\":\"1\"}]";
        importNotes();
        assertEquals("title|![p](https://com.miui.notes/image/pic5.png)", text(1));
        entries = "[]";
        sync();
        assertTrue(writes.isEmpty());
    }

    // ---- cards Notes cannot show

    private static final String CARD = "before\\n[c](https://com.miui.notes/external/voice/c1)\\nafter";

    private void assertOriginalUntouched() throws Exception {
        sync();
        assertEquals(1, writes.size());
        assertTrue(writes.get(0), writes.get(0).startsWith("/note/v2/note?"));
        assertNull(state.note("cloud7"));
        assertEquals(1, rows());
        writes.clear();
        sync();
        assertTrue(writes.isEmpty());
    }

    @Test public void unknownCardIsShownAsMissingAndNeverWrittenBack() throws Exception {
        database(null, null);
        cloudNote("cloud7", "\"tag\":\"1\",\"content\":\"" + CARD + "\",\"extraInfo\":{\"title\":\"title\"},"
            + "\"subNotes\":[{\"cardId\":\"c1\",\"type\":\"voice\",\"content\":\"x\"}]");
        entries = "[{\"id\":\"cloud7\",\"tag\":\"1\"}]";
        sync();
        assertEquals("title|before\n(Card only in Xiaomi Cloud: voice)\nafter", text(state.note("cloud7").localId));
        entries = "[]";
        sql("UPDATE documents SET content=content||' more'");
        postResponse = "{\"entry\":{\"id\":\"made1\",\"tag\":\"1\"}}";
        assertOriginalUntouched();
    }

    @Test public void cardLostByAnOlderVersionIsNoticedBeforeWriting() throws Exception {
        track(7, "before\n\nafter");
        database(null, null);
        sql("INSERT INTO documents (id,title,content) VALUES (7,'title','edited')");
        cloudNote("cloud7", "\"tag\":\"1\",\"content\":\"" + CARD + "\"");
        postResponse = "{\"entry\":{\"id\":\"made1\",\"tag\":\"1\"}}";
        assertOriginalUntouched();
    }

    @Test public void checklistCardStaysPartOfTheNote() {
        String card = "[c](https://com.miui.notes/external/checklist/c1)";
        String known = "[{\"cardId\":\"c1\",\"type\":\"checklist\",\"content\":\"- [ ] milk\"}]";
        assertEquals("- [ ] milk", CloudImporter.expandCards(card, known));
        assertFalse(CloudImporter.losesCards(card, known));
        assertTrue(CloudImporter.losesCards(card, "[]"));
        assertFalse(CloudImporter.losesCards("plain", null));
    }

    // ---- notes that cannot be read

    @Test public void oneUnreadableNoteDoesNotHoldUpTheOthers() throws Exception {
        database("mine", null);
        for (Object broken : new Object[] {500, 404, "{\"code\":10017}", "{}"}) {
            answers.put("/note/v2/note/bad/", broken);
            cloudNote("cloud8", "\"tag\":\"1\",\"content\":\"readable\"");
            entries = "[{\"id\":\"bad\",\"tag\":\"4\"},{\"id\":\"cloud8\",\"tag\":\"1\"}]";
            postResponse = "{\"entry\":{\"id\":\"made1\",\"tag\":\"1\"}}";
            CloudSync job = sync();
            assertEquals(1, job.result.unreadable);
            assertTrue(job.syncSummary().startsWith("Sync incomplete."));
            assertNotNull(state.note("cloud8"));
            assertNotNull(state.note("made1"));
            assertEquals("next", state.get("syncTag"));
            assertNull(state.get("lastSync"));
        }
        // Asked for again although the cloud lists nothing new.
        entries = "[]";
        cloudNote("bad", "\"tag\":\"4\",\"content\":\"now readable\"");
        assertEquals(1, sync().result.imported);
        assertEquals("|now readable", text(state.note("bad").localId));
        assertTrue(state.unread().isEmpty());
        assertNotNull(state.get("lastSync"));
    }

    @Test public void importGoesOnPastAnUnreadableNoteAndKeepsItsRecord() throws Exception {
        track(1, "old");
        database(null, null);
        answers.put("/note/v2/note/cloud1/", 500);
        cloudNote("cloud8", "\"tag\":\"1\",\"content\":\"readable\"");
        entries = "[{\"id\":\"cloud1\",\"tag\":\"2\"},{\"id\":\"cloud8\",\"tag\":\"1\"}]";
        CloudImporter.Result result = importNotes().result;
        assertEquals(1, result.imported);
        assertEquals(1, result.unreadable);
        assertEquals(0, result.released);
        assertNotNull(state.note("cloud1"));
    }

    @Test public void failingSiteStillStopsTheRun() {
        database("mine", null);
        StringBuilder list = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            answers.put("/note/v2/note/bad" + i + "/", 503);
            list.append(i == 0 ? "[" : ",").append("{\"id\":\"bad").append(i).append("\",\"tag\":\"4\"}");
        }
        entries = list + "]";
        assertThrows(IOException.class, this::sync);
        assertEquals("start", state.get("syncTag"));
        assertTrue(writes.isEmpty());
    }

    @Test public void unreadableNoteHoldsBackAnUnconfirmedCreate() throws Exception {
        loseCreateAnswer(0);
        answers.put("/note/v2/note/made1/", 500);
        assertEquals(1, sync().result.unreadable);
        assertTrue(writes.isEmpty());
        answers.clear();
        entries = "[]";
        sync();
        assertTrue(writes.isEmpty());
        assertEquals(1, state.note("made1").localId);
        assertEquals(1, rows());
    }

    @Test public void refusedUploadDoesNotStopTheOthers() throws Exception {
        database("mine", null);
        postStatus = 413;
        CloudSync job = sync();
        assertTrue(job.syncSummary(), job.syncSummary().contains("refused"));
        assertTrue(state.unconfirmed().isEmpty());
        assertEquals(0, state.noteCount());
    }

    // ---- deletions and conflicts

    @Test public void importDoesNotHideACloudEditFromALaterDeletion() throws Exception {
        track(1, "old");
        database("old", 123L);
        entries = "[{\"id\":\"cloud1\",\"tag\":\"3\"}]";
        assertEquals(1, importNotes().result.deletedHere);
        entries = "[]";
        postResponse = "{\"conflict\":true}";
        sync();
        assertEquals(1, writes.size());
        assertTrue(writes.get(0), writes.get(0).contains("tag=1"));
        assertEquals("|remote", text(state.note("cloud1").localId));
        assertEquals("title|old|deleted", text(1));
    }

    @Test public void conflictStaysMarkedUntilTheCloudTextWasRead() throws Exception {
        track(1, "old");
        database("edited", null);
        cloudNote("cloud1", "\"tag\":\"1\",\"content\":\"x\"");
        state.change("cloud1", "entry", "{\"" + CloudImporter.CARDS + "\":\"kept\"}");
        answers.put("/note/v2/note/cloud1/", 500);
        postResponse = "{\"conflict\":true}";
        assertTrue(sync().syncSummary().contains("refused"));
        assertEquals(1, state.unconfirmed().size());
        assertEquals(1, state.note("cloud1").localId);
        // The earlier upload had arrived after all.
        cloudNote("cloud1", "\"tag\":\"3\",\"content\":\"edited\",\"extraInfo\":{\"title\":\"title\"}");
        entries = "[{\"id\":\"cloud1\",\"tag\":\"3\"}]";
        assertEquals(0, sync().result.conflicts);
        assertOneMappedNote("edited");
        assertEquals(1, writes.size());
    }

    @Test public void deletionConflictKeepsTheRecordUntilTheEditIsBack() throws Exception {
        track(1, "old");
        database("old", 123L);
        postResponse = "{\"conflict\":true}";
        answers.put("/note/v2/note/cloud1/", 500);
        sync();
        assertNotNull(state.note("cloud1"));
        answers.clear();
        sync();
        assertEquals("|remote", text(state.note("cloud1").localId));
    }

    @Test public void noteHiddenOrEncryptedInTheCloudMeanwhileStaysThere() throws Exception {
        for (String fields : new String[] {"\"folderId\":\"2\"", "\"encryptInfo\":\"x\""}) {
            context.deleteDatabase(NotesStore.DB_NAME);
            state.clearRecords();
            state.set("syncTag", "start");
            state.flag("e2ee", false);
            writes.clear();
            track(1, "old");
            database("edited", null);
            cloudNote("cloud1", "\"tag\":\"3\",\"content\":\"secret\"," + fields);
            postResponse = "{\"conflict\":true}";
            sync();
            sync();
            assertEquals(fields, 1, writes.size());
            assertEquals(1, rows());
            assertEquals("title|edited", text(1));
        }
    }

    // ---- the account's note format changed

    private void formatChanged(String body, long created) {
        track(1, body);
        State.Note note = state.note("cloud1");
        note.entry = "{\"createDate\":" + created + "}";
        state.put(note);
        state.set("format", "");
        cloudNote("new1", "\"tag\":\"9\",\"createDate\":5,\"content\":\"old\",\"extraInfo\":{\"title\":\"title\"}");
        entries = "[{\"id\":\"new1\",\"tag\":\"9\"}]";
        postResponse = "{\"entry\":{\"id\":\"made1\",\"tag\":\"1\"}}";
    }

    @Test public void formatChangeFindsTheSameNotesAgain() throws Exception {
        formatChanged("old", 5);
        database("old", null);
        sync();
        assertEquals(1, rows());
        assertNull(state.note("cloud1"));
        assertEquals(1, state.note("new1").localId);
        assertTrue(writes.isEmpty());
        assertEquals("/v2", state.get("format"));
        entries = "[]";
        sql("UPDATE documents SET content='edited'");
        postResponse = "{\"tag\":\"10\"}";
        sync();
        assertEquals(1, writes.size());
        assertTrue(writes.get(0).startsWith("/note/v2/note/new1?"));
    }

    @Test public void formatChangeKeepsAnEditMadeHere() throws Exception {
        formatChanged("synced", 5);
        database("edited", null);
        sync();
        assertEquals(2, rows());
        assertEquals("title|edited", text(1));
        assertEquals("title (conflict)|old", text(state.note("new1").localId));
        assertEquals(1, state.note("made1").localId);
    }

    @Test public void formatChangeSendsNothingForNotesItCannotFind() throws Exception {
        formatChanged("other", 77);
        database("other", 123L);
        CloudSync job = sync();
        assertTrue(job.syncSummary(), job.syncSummary().contains("note format"));
        assertTrue(writes.isEmpty());
        assertEquals("title|other|deleted", text(1));
        assertEquals(2, rows());
        assertNotNull(state.note("cloud1"));
    }

    @Test public void formatChangeWithTheSameIdsGoesOn() throws Exception {
        track(1, "old");
        state.set("format", "");
        database("edited", null);
        entries = "[{\"id\":\"cloud1\",\"tag\":\"1\"}]";
        postResponse = "{\"tag\":\"2\"}";
        sync();
        assertEquals(1, writes.size());
        assertTrue(writes.get(0).startsWith("/note/v2/note/cloud1?"));
        assertEquals(1, rows());
    }

    // ---- a local id that now belongs to another note

    @Test public void unrelatedNoteUnderAMappedIdStopsTheSync() throws Exception {
        cloudEdit();
        sync();
        sql("UPDATE documents SET uuid='second', createdAt=6, content='unrelated'");
        entries = "[]";
        assertThrows(IOException.class, this::sync);
        assertTrue(writes.isEmpty());
        entries = "[{\"id\":\"cloud1\",\"tag\":\"3\"}]";
        importNotes();
        assertEquals("title|unrelated", text(1));
        assertEquals("title|remote", text(state.note("cloud1").localId));
        assertEquals(2, rows());
    }

    @Test public void inlineMarkupKeepsEscapedCharacters() {
        assertEquals("a &lt; b *c*", CloudFormat.inline("a \\< b \\*c\\*"));
        assertEquals("<u>x</u> &lt;u&gt;y&lt;/u&gt;", CloudFormat.inline("<u>x</u> \\<u>y\\</u>"));
    }
}
