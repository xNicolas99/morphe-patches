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
                if (status == 0) {
                    exchange.close();
                    return;
                }
            } else if (path.endsWith("/retry")) {
                if (++readAttempts == 1) status = 503;
            } else if (path.endsWith("/hasData")) {
                response = formatResponse;
            } else if (path.endsWith("/sync/full/")) {
                response = "{\"note_view\":{\"data\":{\"syncTag\":\"next\",\"entries\":" + entries + "}}}";
            } else if (path.endsWith("/note/cloud1/")) {
                response = "{\"entry\":{\"id\":\"cloud1\",\"tag\":\"3\",\"content\":\"remote\"}}";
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
            db.execSQL("CREATE TABLE documents (id INTEGER PRIMARY KEY, title TEXT, content TEXT, updatedAt INTEGER, "
                + "deletedAt INTEGER, parentId INTEGER, isPrivate INTEGER DEFAULT 0, noteType TEXT DEFAULT 'main', audioPath TEXT)");
            if (text != null) db.execSQL("INSERT INTO documents (id,title,content,deletedAt) VALUES (1,'title',?,?)",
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
}
