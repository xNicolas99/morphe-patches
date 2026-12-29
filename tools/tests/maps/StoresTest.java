package org.ungoogled.ui;

import static org.junit.Assert.*;

import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Saved and recent places: import, damaged files and storage that fails. Synthetic places only. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class StoresTest {
    private static final String A = "0x1:0x2", B = "0x3:0x4";
    private Context c;
    private int next;

    @Before public void fresh() throws Exception {
        c = RuntimeEnvironment.getApplication();
        reload();
    }

    /** As in a new process: what is on the phone is read again. */
    private void reload() throws Exception {
        for (Class<?> store : new Class<?>[]{SavedStore.class, HistoryStore.class}) {
            Field loaded = store.getDeclaredField("loaded");
            loaded.setAccessible(true);
            loaded.setBoolean(null, false);
        }
        SavedStore.load(c);
        HistoryStore.load(c);
    }

    private File file(String name) { return new File(c.getFilesDir(), name); }

    private Uri document(byte[] data) {
        Uri uri = Uri.parse("content://test/" + next++);
        Shadows.shadowOf(c.getContentResolver()).registerInputStreamSupplier(uri, () -> new ByteArrayInputStream(data));
        return uri;
    }

    private SavedStore.Imported load(String... texts) throws Exception {
        List<Uri> from = new ArrayList<>();
        for (String t : texts) from.add(document(t.getBytes(StandardCharsets.UTF_8)));
        return SavedStore.importFiles(c, from);
    }

    private static JSONObject place(String ftid, String name) throws Exception {
        return new JSONObject().put("ftid", ftid).put("name", name).put("lists", new JSONArray());
    }

    private static String backup(JSONObject... places) throws Exception {
        return new JSONObject().put("places", new JSONArray(Arrays.asList(places))).toString();
    }

    private static byte[] zip(String... pathsAndTexts) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            for (int i = 0; i < pathsAndTexts.length; i += 2) {
                z.putNextEntry(new ZipEntry(pathsAndTexts[i]));
                z.write(pathsAndTexts[i + 1].getBytes(StandardCharsets.UTF_8));
            }
        }
        return out.toByteArray();
    }

    private static SavedStore.Place spot(String ftid, String name, double lat, double lng) {
        SavedStore.Place p = new SavedStore.Place();
        p.ftid = ftid; p.name = name; p.lat = lat; p.lng = lng;
        return p;
    }

    // ---- positions -----------------------------------------------------------------------

    @Test public void placeWithoutPositionDoesNotStopSaving() throws Exception {
        load(backup(place(A, "No position"), place(B, "Not a number").put("lat", "NaN").put("lng", "NaN")));
        SavedStore.keep(c, spot("0x5:0x6", "Later", 1, 2));
        reload();
        assertNotNull(SavedStore.find("0x5:0x6"));
        assertFalse(SavedStore.find(A).located());
        assertFalse(SavedStore.find(B).located());
    }

    @Test public void halfAPositionIsNone() throws Exception {
        load(backup(place(A, "Only a longitude").put("lng", 13.4)));
        assertFalse(SavedStore.find(A).located());
    }

    @Test public void recentPlaceWithoutPositionDoesNotStopSaving() throws Exception {
        load(new JSONObject().put("places", new JSONArray()).put("history",
                new JSONArray().put(new JSONObject().put("ftid", A).put("name", "Recent").put("viewed", 5L))).toString());
        HistoryStore.record(c, spot(B, "Later", 1, 2), HistoryStore.VIEWED);
        reload();
        assertNotNull(HistoryStore.find(A));
        assertNotNull(HistoryStore.find(B));
    }

    // ---- merging a backup ------------------------------------------------------------------

    @Test public void importFillsWhatIsMissing() throws Exception {
        SavedStore.keep(c, spot(A, "Mine", 0, 0));
        load(backup(place(A, "Theirs").put("note", "from the backup").put("category", "Cafe")
                .put("photos", new JSONArray().put("https://example.invalid/p")).put("rating", 4.5).put("reviews", 7)
                .put("lat", 1.5).put("lng", 2.5)));
        reload();
        SavedStore.Place p = SavedStore.find(A);
        assertEquals("Mine", p.name);
        assertEquals("from the backup", p.note);
        assertEquals("Cafe", p.category);
        assertEquals(1, p.photos.size());
        assertEquals(4.5f, p.rating, 0);
        assertEquals(7, p.reviews);
        assertEquals(1.5, p.lat, 0);
        assertEquals(2.5, p.lng, 0);
    }

    @Test public void importReplacesNothing() throws Exception {
        SavedStore.Place mine = SavedStore.keep(c, spot(A, "Mine", 10, 20));
        mine.category = "Bakery";
        SavedStore.setNote(c, mine, "my note");
        SavedStore.editList(c, SavedStore.TRAVEL, "My trips", null);
        load(new JSONObject(backup(place(A, "Theirs").put("note", "other").put("category", "Cafe").put("lat", 1).put("lng", 2)))
                .put("lists", new JSONArray().put(new JSONObject().put("id", SavedStore.TRAVEL).put("name", "Their trips"))).toString());
        reload();
        SavedStore.Place p = SavedStore.find(A);
        assertEquals("Mine", p.name);
        assertEquals("my note", p.note);
        assertEquals("Bakery", p.category);
        assertEquals(10, p.lat, 0);
        assertEquals("My trips", SavedStore.lists.get(SavedStore.TRAVEL));
    }

    @Test public void renamedDefaultListComesBack() throws Exception {
        load(new JSONObject(backup()).put("lists",
                new JSONArray().put(new JSONObject().put("id", SavedStore.TRAVEL).put("name", "Their trips"))).toString());
        assertEquals("Their trips", SavedStore.lists.get(SavedStore.TRAVEL));
    }

    // ---- files that hold nothing, or only part ------------------------------------------------

    @Test public void takeoutListsInAnotherLanguageAreRead() throws Exception {
        String csv = "Titel,Notiz,URL,Tags,Kommentar\n,,,,\nTestort,Hallo,https://www.google.com/maps/place/Testort/data=!4m2!3m1!1s0x1:0x2,,\n";
        SavedStore.Imported r = SavedStore.importFiles(c, Arrays.asList(document(zip(
                "Takeout/Gespeichert/Ausflug.csv", csv,
                "Takeout/Andere/Einkauf.csv", "Titel,Notiz,URL,Tags,Kommentar\nX,,https://example.invalid/,,\n"))));
        assertEquals(1, r.files);
        assertEquals("Hallo", SavedStore.find(A).note);
        assertTrue(SavedStore.lists.containsValue("Ausflug"));
        assertFalse(SavedStore.lists.containsValue("Einkauf"));
    }

    @Test public void anImportSaysWhatItFound() throws Exception {
        SavedStore.Imported nothing = SavedStore.importFiles(c, Arrays.asList(document(zip("Takeout/readme.html", "<html/>"))));
        assertEquals("Nothing found", YouActivity.importTitle(nothing));
        assertTrue(YouActivity.importMessage(nothing).startsWith("No saved places in "));
        SavedStore.Imported other = load("just some text\nof no kind");
        assertEquals("Nothing found", YouActivity.importTitle(other));
        assertEquals("no list named after a file that is none", 0, other.lists);
        assertEquals("Added 1 place.", YouActivity.importMessage(load(backup(place(A, "One")))));
        assertEquals("Nothing new", YouActivity.importTitle(load(backup(place(A, "One")))));
        assertEquals("1 place already here got missing details.",
                YouActivity.importMessage(load(backup(place(A, "One").put("note", "n")))));
    }

    @Test public void failedImportLeavesThePlacesAsTheyWere() throws Exception {
        SavedStore.keep(c, spot(A, "Mine", 1, 2));
        try {
            load(backup(place(B, "Half")), "{ not json");
            fail("a file that cannot be read must be reported");
        } catch (org.json.JSONException expected) {}
        assertNull(SavedStore.find(B));
        SavedStore.keep(c, spot("0x5:0x6", "Later", 1, 2));
        reload();
        assertNull(SavedStore.find(B));
        assertNotNull(SavedStore.find(A));
    }

    // ---- storage ---------------------------------------------------------------------------

    @Test public void importThatCannotBeStoredIsReported() throws Exception {
        SavedStore.keep(c, spot(A, "Mine", 1, 2));
        File inTheWay = file(SavedStore.FILE + ".tmp");
        assertTrue(inTheWay.mkdir());
        try {
            load(backup(place(B, "New")));
            fail("not stored, so not imported");
        } catch (java.io.IOException expected) {
        } finally {
            assertTrue(inTheWay.delete());
        }
        assertNull(SavedStore.find(B));
        reload();
        assertNotNull(SavedStore.find(A));
    }

    @Test public void damagedFilesAreKept() throws Exception {
        for (String name : new String[]{SavedStore.FILE, HistoryStore.FILE}) {
            Files.write(file(name).toPath(), ("{\"places\": [{\"name\": \"cut of" + name).getBytes(StandardCharsets.UTF_8));
        }
        reload();
        reload();          // a second start makes no second copy
        SavedStore.keep(c, spot(A, "New", 1, 2));
        HistoryStore.record(c, spot(A, "New", 1, 2), HistoryStore.VIEWED);
        for (String name : new String[]{SavedStore.FILE, HistoryStore.FILE}) {
            int copies = 0;
            for (File f : c.getFilesDir().listFiles()) {
                if (f.getName().startsWith(name + ".damaged")) {
                    copies++;
                    assertTrue(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).endsWith("cut of" + name));
                }
            }
            assertEquals(name, 1, copies);
        }
        reload();
        assertNotNull(SavedStore.find(A));
        HistoryStore.clear(c);
        for (File f : c.getFilesDir().listFiles()) assertFalse(f.getName(), f.getName().startsWith(HistoryStore.FILE + ".damaged"));
    }
}
