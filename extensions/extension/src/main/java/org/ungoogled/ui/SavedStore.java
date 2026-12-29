package org.ungoogled.ui;

import android.content.Context;
import android.net.Uri;
import android.util.Xml;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Places saved without a Google account, modelled on Maps' own: a place is
 * saved (Save), may sit in any of the lists -- Want to go, Travel plans, Starred
 * places, Favorites and the user's own -- and may carry a note; Home, Work and
 * the user's own labels ("Labeled") sit alongside. One JSON file in the app's
 * private storage; nothing leaves the phone unless the user exports it.
 */
final class SavedStore {
    static final String FILE = "ungoogled_saved.json";
    static final String WANT_TO_GO = "want_to_go", TRAVEL = "travel_plans", STARRED = "starred", FAVOURITES = "favourites";
    /** The first version's catch-all list; its places are simply saved now. */
    private static final String OLD_SAVED = "saved";

    static final class Place {
        String ftid;            // Maps' feature id, "0x..:0x..", or null for a bare spot
        String name;
        String note = "";
        /** What Maps showed of the place, when known: its category line ("Real estate agency"), photo URLs, rating and review count. */
        String category = "";
        final List<String> photos = new ArrayList<>();
        float rating = Float.NaN;
        int reviews;

        String photo() { return photos.isEmpty() ? "" : photos.get(0); }

        /** Takes what [o] knows of the place and this does not. */
        void fillFrom(Place o) {
            if (o == null) return;
            if (category.isEmpty() && o.category != null) category = o.category;
            if (photos.isEmpty()) photos.addAll(o.photos);
            if (Float.isNaN(rating)) rating = o.rating;
            if (reviews == 0) reviews = o.reviews;
        }
        double lat, lng;
        long added;
        final Set<String> lists = new LinkedHashSet<>();

        /** Has a position: a place from a Google Takeout list has none until Maps shows it. */
        boolean located() {
            return lat != 0 || lng != 0;
        }

        /** The feature id when there is one, else the spot itself. */
        String key() {
            return ftid != null ? ftid : String.format(Locale.US, "%.6f,%.6f", lat, lng);
        }

        JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            if (ftid != null) o.put("ftid", ftid);
            o.put("name", name);
            if (!note.isEmpty()) o.put("note", note);
            if (!category.isEmpty()) o.put("category", category);
            if (!photos.isEmpty()) o.put("photos", new JSONArray(photos));
            if (!Float.isNaN(rating)) o.put("rating", (double) rating);
            if (reviews > 0) o.put("reviews", reviews);
            putPosition(o, lat, lng);
            o.put("added", added);
            o.put("lists", new JSONArray(lists));
            return o;
        }

        static Place fromJson(JSONObject o) {
            Place p = new Place();
            p.ftid = o.has("ftid") ? o.optString("ftid", null) : null;
            p.name = o.optString("name", "");
            p.note = o.optString("note", "");
            p.category = o.optString("category", "");
            readPhotos(o, p.photos);
            p.rating = readRating(o);
            p.reviews = o.optInt("reviews", 0);
            double[] at = readPosition(o);
            p.lat = at[0];
            p.lng = at[1];
            p.added = o.optLong("added", System.currentTimeMillis());
            JSONArray l = o.optJSONArray("lists");
            if (l != null) for (int i = 0; i < l.length(); i++) p.lists.add(l.optString(i));
            p.lists.remove(OLD_SAVED);
            return p;
        }
    }

    /** "photos": [...], or a first version's single "photo". */
    static void readPhotos(JSONObject o, List<String> into) {
        JSONArray a = o.optJSONArray("photos");
        if (a != null) for (int i = 0; i < a.length(); i++) { String u = a.optString(i, ""); if (!u.isEmpty()) into.add(u); }
        else if (!o.optString("photo", "").isEmpty()) into.add(o.optString("photo"));
    }

    /** "lat" and "lng", or 0, 0 -- no position yet -- when either is missing or not a number (JSON cannot hold NaN again). */
    static double[] readPosition(JSONObject o) {
        double lat = o.optDouble("lat"), lng = o.optDouble("lng");
        return finite(lat, lng) ? new double[]{lat, lng} : new double[]{0, 0};
    }

    static void putPosition(JSONObject o, double lat, double lng) throws Exception {
        boolean ok = finite(lat, lng);      // one bad place must not keep all the others from being stored
        o.put("lat", ok ? lat : 0);
        o.put("lng", ok ? lng : 0);
    }

    private static boolean finite(double lat, double lng) {
        return !Double.isNaN(lat) && !Double.isInfinite(lat) && !Double.isNaN(lng) && !Double.isInfinite(lng);
    }

    /** "rating", or NaN: none known. */
    static float readRating(JSONObject o) {
        float rating = (float) o.optDouble("rating", Double.NaN);
        return Float.isInfinite(rating) ? Float.NaN : rating;
    }

    private static boolean loaded;
    /** The file is there but could not be read (not: read and found damaged): it must not be overwritten. */
    private static boolean unread;
    /** List id -> name, in display order. */
    static final Map<String, String> lists = new LinkedHashMap<>();
    /** Key -> place, newest last. */
    static final Map<String, Place> places = new LinkedHashMap<>();
    static Place home, work;
    /** The user's own labels ("Gym", "Mum's"), label -> place: Maps' "Labeled" beside Home and Work. */
    static final Map<String, Place> labels = new LinkedHashMap<>();
    /** Lists whose places are not drawn on the map ("Hide on map"); every other list is. */
    static final Set<String> hiddenOnMap = new LinkedHashSet<>();
    /** List id -> the emoji its places are drawn with on the map (issue #128); lists of the user's own only. */
    static final Map<String, String> emojis = new java.util.HashMap<>();

    private SavedStore() {}

    static synchronized void load(Context c) {
        if (loaded) return;
        loaded = true;
        unread = false;
        clear();
        try {
            byte[] data = readFile(c, FILE);
            if (data != null) {
                try {
                    read(new JSONObject(new String(data, StandardCharsets.UTF_8)), null);
                } catch (org.json.JSONException e) {
                    keepDamaged(c, FILE, data);
                }
            }
        } catch (Throwable t) {
            // Not damaged, only out of reach just now: the next load tries again, and nothing is stored over it.
            android.util.Log.w("UA", FILE + ": not read, " + t.getClass().getSimpleName());
            unread = true;
            loaded = false;
        }
        ensureDefaultLists();
    }

    private static void clear() {
        lists.clear();
        places.clear();
        labels.clear();
        hiddenOnMap.clear();
        emojis.clear();
        home = work = null;
    }

    // ---- the files, HistoryStore's too ----------------------------------------------------------

    private static final String DAMAGED = ".damaged-";

    /** The private file [name], or null when there is none or it is empty. */
    static byte[] readFile(Context c, String name) throws Exception {
        File f = new File(c.getFilesDir(), name);
        if (!f.exists()) return null;
        try (InputStream in = new java.io.FileInputStream(f)) {
            byte[] data = readBytes(in);
            return data.length == 0 ? null : data;
        }
    }

    /**
     * The file [name] cannot be understood: its content [data] is put aside before anything is stored over it,
     * once however often it is read, and the user is told. Throws when that fails.
     */
    static void keepDamaged(Context c, String name, byte[] data) throws Exception {
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(data);
        String copy = name + DAMAGED + Long.toHexString(crc.getValue());
        if (new File(c.getFilesDir(), copy).exists()) return;
        writeFile(c, copy, data);
        android.util.Log.w("UA", name + ": damaged, a copy is kept as " + copy);
        tell(c, "Your places file is damaged and could not be read in full. A copy of it is kept.");
    }

    /** Forgets the copies keepDamaged made of [name]. */
    static void dropDamaged(Context c, String name) {
        File[] files = c.getFilesDir().listFiles();
        if (files != null) for (File f : files) if (f.getName().startsWith(name + DAMAGED)) f.delete();
    }

    /** Replaces the private file [name] in one step, once the new content is really on the storage. */
    static void writeFile(Context c, String name, byte[] data) throws Exception {
        File tmp = new File(c.getFilesDir(), name + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
            out.getFD().sync();
        }
        if (!tmp.renameTo(new File(c.getFilesDir(), name))) {
            tmp.delete();
            throw new java.io.IOException("cannot replace " + name);
        }
    }

    private static final Set<String> TOLD = java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    /** A long Toast, once per message per process. */
    static void tell(Context c, String message) {
        if (!TOLD.add(message)) return;
        Context app = c.getApplicationContext() != null ? c.getApplicationContext() : c;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            try {
                android.widget.Toast.makeText(app, message, android.widget.Toast.LENGTH_LONG).show();
            } catch (Throwable ignored) {}
        });
    }

    static final String NOT_STORED = "Your places could not be stored on this phone. The last change is lost when Maps closes.";

    static boolean isDefault(String id) {
        return WANT_TO_GO.equals(id) || TRAVEL.equals(id) || STARRED.equals(id) || FAVOURITES.equals(id);
    }

    private static Map<String, String> defaultNames() {
        Map<String, String> defaults = new LinkedHashMap<>();
        defaults.put(WANT_TO_GO, "Want to go");
        defaults.put(TRAVEL, "Travel plans");
        defaults.put(STARRED, "Starred places");
        defaults.put(FAVOURITES, "Favorites");
        return defaults;
    }

    /** Maps' four lists first, in Maps' order, then the user's own. */
    private static void ensureDefaultLists() {
        lists.remove(OLD_SAVED);
        Map<String, String> defaults = defaultNames();
        for (Map.Entry<String, String> e : lists.entrySet()) if (!defaults.containsKey(e.getKey())) defaults.put(e.getKey(), e.getValue());
        // A default list keeps a name the user gave it; the first version's "Favourites" is not one.
        for (Map.Entry<String, String> e : lists.entrySet()) {
            if (defaults.containsKey(e.getKey()) && !"Favourites".equals(e.getValue())) defaults.put(e.getKey(), e.getValue());
        }
        lists.clear();
        lists.putAll(defaults);
    }

    /** Reads our own format; as an import into what is already there with [r], from our own file with null. */
    private static void read(JSONObject root, Imported r) throws Exception {
        boolean replace = r == null;
        JSONArray l = root.optJSONArray("lists");
        if (l != null) for (int i = 0; i < l.length(); i++) {
            JSONObject o = l.getJSONObject(i);
            String id = o.getString("id");
            // One of Maps' own lists is always here: it takes the backup's name while it still has Maps'.
            boolean unnamed = isDefault(id) && defaultNames().get(id).equals(lists.get(id));
            if (replace || !lists.containsKey(id) || unnamed) lists.put(id, o.getString("name"));
            String emoji = o.optString("emoji", "");
            if (!emoji.isEmpty() && (replace || !emojis.containsKey(id))) emojis.put(id, emoji);
        }
        JSONArray ps = root.optJSONArray("places");
        if (ps != null) for (int i = 0; i < ps.length(); i++) merge(Place.fromJson(ps.getJSONObject(i)), r);
        if (root.has("home") && (replace || home == null)) home = Place.fromJson(root.getJSONObject("home"));
        if (root.has("work") && (replace || work == null)) work = Place.fromJson(root.getJSONObject("work"));
        JSONArray lb = root.optJSONArray("labels");
        if (lb != null) for (int i = 0; i < lb.length(); i++) {
            JSONObject o = lb.getJSONObject(i);
            String label = o.optString("label", "");
            JSONObject at = o.optJSONObject("place");
            if (!label.isEmpty() && at != null && (replace || !labels.containsKey(label))) labels.put(label, Place.fromJson(at));
        }
        JSONArray hidden = root.optJSONArray("hiddenOnMap");
        if (hidden != null) for (int i = 0; i < hidden.length(); i++) hiddenOnMap.add(hidden.optString(i));
        if (r != null) r.found += (home != null && root.has("home") ? 1 : 0) + (work != null && root.has("work") ? 1 : 0) + (lb == null ? 0 : lb.length());
    }

    /** Puts [p] in, or, where it is here already, gives that what it lacks; [r] counts it for an import. */
    private static void merge(Place p, Imported r) {
        if (!finite(p.lat, p.lng)) p.lat = p.lng = 0;
        if (r == null) {
            Place old = places.get(p.key());
            if (old == null) places.put(p.key(), p);
            else enrich(old, p);
            return;
        }
        if (p.ftid == null && !p.located()) return;     // neither a place of Maps' nor a spot
        r.found++;
        Place old = stored(p);
        if (old == null) {
            places.put(p.key(), p);
            r.added.add(p);
        } else if (enrich(old, p) && !r.added.contains(old)) {
            r.enriched.add(old);
        }
    }

    /** The place here that is [p]: its key's, or, known only by its customer id, the one saved under its full feature id. */
    private static Place stored(Place p) {
        Place old = places.get(p.key());
        if (old == null && p.ftid != null && p.ftid.startsWith("0x0:")) {
            String cid = p.ftid.substring(3);
            for (Place q : places.values()) if (q.ftid != null && q.ftid.endsWith(cid)) return q;
        }
        return old;
    }

    /** [old] joins [p]'s lists and takes what [p] knows and it does not; nothing it has is replaced. True if it changed. */
    private static boolean enrich(Place old, Place p) {
        boolean changed = old.lists.addAll(p.lists);
        if ((old.name == null || old.name.isEmpty()) && p.name != null && !p.name.isEmpty()) { old.name = p.name; changed = true; }
        if (old.note.isEmpty() && !p.note.isEmpty()) { old.note = p.note; changed = true; }
        return fill(old, p) | changed;
    }

    /** What Maps shows of a place, and its position, where [old] has none. True if any of it was taken. */
    private static boolean fill(Place old, Place p) {
        boolean changed = old.category.isEmpty() && p.category != null && !p.category.isEmpty()
                || old.photos.isEmpty() && !p.photos.isEmpty()
                || Float.isNaN(old.rating) && !Float.isNaN(p.rating)
                || old.reviews == 0 && p.reviews > 0;
        old.fillFrom(p);
        if (!old.located() && p.located()) {
            old.lat = p.lat;
            old.lng = p.lng;
            changed = true;
        }
        return changed;
    }

    /** Stores everything; false, and the user told, when that failed and the change is only in memory. */
    static synchronized boolean save(Context c) {
        boolean stored = false;
        try {
            store(c);
            stored = true;
        } catch (Throwable t) {
            android.util.Log.w("UA", FILE + ": not stored, " + t.getClass().getSimpleName());
            tell(c, NOT_STORED);
        }
        SavedOnMap.refresh();
        return stored;
    }

    private static void store(Context c) throws Exception {
        if (unread) throw new java.io.IOException(FILE + " could not be read, so it is not replaced");
        writeFile(c, FILE, toJson().toString(1).getBytes(StandardCharsets.UTF_8));
    }

    static synchronized JSONObject toJson() throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "Ungoogled Maps");
        root.put("version", 2);
        JSONArray l = new JSONArray();
        for (Map.Entry<String, String> e : lists.entrySet()) {
            JSONObject o = new JSONObject().put("id", e.getKey()).put("name", e.getValue());
            if (emojis.containsKey(e.getKey())) o.put("emoji", emojis.get(e.getKey()));
            l.put(o);
        }
        root.put("lists", l);
        JSONArray ps = new JSONArray();
        for (Place p : places.values()) ps.put(p.toJson());
        root.put("places", ps);
        if (home != null) root.put("home", home.toJson());
        if (work != null) root.put("work", work.toJson());
        if (!labels.isEmpty()) {
            JSONArray lb = new JSONArray();
            for (Map.Entry<String, Place> e : labels.entrySet()) lb.put(new JSONObject().put("label", e.getKey()).put("place", e.getValue().toJson()));
            root.put("labels", lb);
        }
        if (!hiddenOnMap.isEmpty()) root.put("hiddenOnMap", new JSONArray(hiddenOnMap));
        return root;
    }

    /** Draws [listId]'s places on the map, or not ("Hide on map"). */
    static synchronized void setOnMap(Context c, String listId, boolean shown) {
        if (shown ? hiddenOnMap.remove(listId) : hiddenOnMap.add(listId)) save(c);
    }

    // ---- queries and edits ------------------------------------------------------

    /** The lists as they are now, id -> name in display order: safe to go through while an import adds some. */
    static synchronized Map<String, String> listsNow() {
        return new LinkedHashMap<>(lists);
    }

    static synchronized Place find(String key) {
        return key == null ? null : places.get(key);
    }

    static synchronized List<Place> inList(String listId) {
        List<Place> out = new ArrayList<>();
        for (Place p : places.values()) if (p.lists.contains(listId)) out.add(p);
        java.util.Collections.reverse(out);   // newest first
        return out;
    }

    /** Save: keeps [p] (in no list yet) unless it is already kept. Returns the stored place. */
    static synchronized Place keep(Context c, Place p) {
        Place stored = places.get(p.key());
        if (stored != null) return stored;
        p.added = System.currentTimeMillis();
        places.put(p.key(), p);
        save(c);
        return p;
    }

    /** Unsave: forgets [p] and its lists and note. */
    static synchronized void unsave(Context c, Place p) {
        places.remove(p.key());
        save(c);
    }

    /** Puts a saved place in exactly [listIds] (none is fine: it stays saved). */
    static synchronized void setLists(Context c, Place p, Set<String> listIds) {
        Place stored = keep(c, p);
        stored.lists.clear();
        stored.lists.addAll(listIds);
        save(c);
    }

    static synchronized void setNote(Context c, Place p, String note) {
        Place stored = places.get(p.key());
        if (stored == null) return;
        stored.note = note == null ? "" : note.trim();
        save(c);
    }

    static synchronized int countIn(String listId) {
        int n = 0;
        for (Place p : places.values()) if (p.lists.contains(listId)) n++;
        return n;
    }

    /** Every saved place, newest first. */
    static synchronized List<Place> allSaved() {
        List<Place> out = new ArrayList<>(places.values());
        java.util.Collections.reverse(out);
        return out;
    }

    /** Saved places that are in no list, newest first. */
    static synchronized List<Place> unlisted() {
        List<Place> out = new ArrayList<>();
        for (Place p : places.values()) if (p.lists.isEmpty()) out.add(p);
        java.util.Collections.reverse(out);
        return out;
    }

    static synchronized String addList(Context c, String name, String emoji) {
        String id = "l" + System.currentTimeMillis();
        lists.put(id, name);
        if (emoji != null && !emoji.isEmpty()) emojis.put(id, emoji);
        save(c);
        return id;
    }

    /** A new name and, for a list of the user's own, emoji (null or "" for the list icon). */
    static synchronized void editList(Context c, String id, String name, String emoji) {
        if (!lists.containsKey(id)) return;
        lists.put(id, name);
        if (emoji == null || emoji.isEmpty() || isDefault(id)) emojis.remove(id);
        else emojis.put(id, emoji);
        save(c);
    }

    /** Deletes a list of the user's own; its places stay saved. */
    static synchronized void deleteList(Context c, String id) {
        if (isDefault(id)) return;
        lists.remove(id);
        emojis.remove(id);
        for (Place p : places.values()) p.lists.remove(id);
        save(c);
    }

    /**
     * microG Maps' Pull from Google account: [names] are the account's own lists (id here -> name),
     * added or renamed; [found] its saved places, each in the lists it is in. A place already here
     * joins those lists and keeps its own note unless it has none; nothing here is removed.
     * Returns how many places are new.
     */
    static synchronized int mergePulled(Context c, Map<String, String> names, List<Place> found) {
        load(c);
        lists.putAll(names);
        int added = 0;
        for (Place p : found) {
            Place old = stored(p);
            if (old == null) {
                places.put(p.key(), p);
                added++;
                continue;
            }
            enrich(old, p);
        }
        ensureDefaultLists();
        save(c);
        return added;
    }

    static synchronized void setHome(Context c, Place p) { home = p; save(c); }
    static synchronized void setWork(Context c, Place p) { work = p; save(c); }

    /** Gives [p] the label [label] (a label names one place; giving it again moves it). */
    static synchronized void setLabel(Context c, String label, Place p) {
        labels.put(label, aliasOf(p));
        save(c);
    }

    static synchronized void removeLabel(Context c, String label) {
        if (labels.remove(label) != null) save(c);
    }

    /** The place labelled [label] -- Home, Work or one of the user's own -- ignoring case; null if none. */
    static synchronized Place labelled(String label) {
        if (label.equalsIgnoreCase("home")) return home;
        if (label.equalsIgnoreCase("work")) return work;
        for (Map.Entry<String, Place> e : labels.entrySet()) if (e.getKey().equalsIgnoreCase(label)) return e.getValue();
        return null;
    }

    /** The user's own labels on [p]. */
    static synchronized List<String> labelsFor(Place p) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Place> e : labels.entrySet()) if (same(e.getValue(), p)) out.add(e.getKey());
        return out;
    }

    /** A copy of [p] to keep as Home or Work: the spot and its name, none of its lists or note. */
    static Place aliasOf(Place p) {
        Place c = new Place();
        c.ftid = p.ftid; c.name = p.name; c.lat = p.lat; c.lng = p.lng; c.added = System.currentTimeMillis();
        c.fillFrom(p);
        return c;
    }

    static boolean same(Place a, Place b) {
        return a != null && b != null && a.key().equals(b.key());
    }

    // ---- export / import ------------------------------------------------------------

    /** Everything, recent places included: the file Import takes back. */
    static void exportJson(Context c, Uri to) throws Exception {
        JSONObject root = toJson();
        HistoryStore.load(c);
        root.put("history", HistoryStore.toJson());
        write(c, to, root.toString(1));
    }

    /** The recent places as KML, newest first. */
    static void exportRecentKml(Context c, Uri to) throws Exception {
        HistoryStore.load(c);
        StringBuilder k = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document><name>Ungoogled Maps recent places</name>\n"
                + "<Folder><name>Recent places</name>\n");
        for (HistoryStore.Entry e : HistoryStore.newestFirst()) kmlPlace(k, e.asPlace(), e.name);
        k.append("</Folder></Document></kml>\n");
        write(c, to, k.toString());
    }

    /** KML with one folder per list, Home and Work: what OsmAnd, Organic Maps and Google Earth open. */
    static void exportKml(Context c, Uri to) throws Exception {
        StringBuilder k = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document><name>Ungoogled Maps saved places</name>\n");
        synchronized (SavedStore.class) {
            if (home != null || work != null) {
                k.append("<Folder><name>Home and Work</name>\n");
                if (home != null) kmlPlace(k, home, "Home: " + home.name);
                if (work != null) kmlPlace(k, work, "Work: " + work.name);
                k.append("</Folder>\n");
            }
            if (!labels.isEmpty()) {
                k.append("<Folder><name>Labeled</name>\n");
                for (Map.Entry<String, Place> e : labels.entrySet()) kmlPlace(k, e.getValue(), e.getKey() + ": " + e.getValue().name);
                k.append("</Folder>\n");
            }
            List<Place> loose = unlisted();
            if (!loose.isEmpty()) {
                k.append("<Folder><name>Saved places</name>\n");
                for (Place p : loose) kmlPlace(k, p, p.name);
                k.append("</Folder>\n");
            }
            for (Map.Entry<String, String> e : lists.entrySet()) {
                List<Place> in = inList(e.getKey());
                if (in.isEmpty()) continue;
                k.append("<Folder><name>").append(xml(e.getValue())).append("</name>\n");
                for (Place p : in) kmlPlace(k, p, p.name);
                k.append("</Folder>\n");
            }
        }
        k.append("</Document></kml>\n");
        write(c, to, k.toString());
    }

    private static void kmlPlace(StringBuilder k, Place p, String name) {
        if (!p.located()) return;   // a Takeout list's place Maps has not shown yet
        k.append("<Placemark><name>").append(xml(name)).append("</name><Point><coordinates>")
                .append(String.format(Locale.US, "%.7f,%.7f", p.lng, p.lat)).append("</coordinates></Point></Placemark>\n");
    }

    private static String xml(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static void write(Context c, Uri to, String text) throws Exception {
        try (OutputStream out = c.getContentResolver().openOutputStream(to, "wt")) {
            if (out == null) throw new java.io.IOException("cannot write " + to);
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    /** What an import did. */
    static final class Imported {
        /** New places, places here that learned something, new lists, new recent places. */
        int places, updated, lists, recent;
        /** Places still without a position; files read; and places those files held, new or not. */
        int unlocated, files, found;
        private final Set<Place> added = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        private final Set<Place> enriched = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    }

    /**
     * Merges files into the store: our own export, GeoJSON (Google Takeout's "Saved
     * Places.json" is one), KML (folders become lists), Google Takeout's saved lists (one
     * CSV per list, named after the list) or a whole Takeout .zip, whose Saved lists and
     * Saved Places.json are all taken.
     */
    static Imported importFiles(Context c, List<Uri> from) throws Exception {
        load(c);
        HistoryStore.load(c);
        Imported r = new Imported();
        // Read first, so a file that cannot be opened changes nothing.
        List<String[]> texts = new ArrayList<>();      // {text, file name}
        for (Uri uri : from) {
            try (InputStream raw = c.getContentResolver().openInputStream(uri)) {
                if (raw == null) throw new java.io.IOException("cannot read " + uri);
                java.io.BufferedInputStream in = new java.io.BufferedInputStream(raw);
                in.mark(4);
                byte[] head = new byte[4];
                int n = in.read(head);
                in.reset();
                if (n == 4 && head[0] == 'P' && head[1] == 'K' && head[2] == 3 && head[3] == 4) readZip(in, texts);
                else texts.add(new String[]{readAll(in), displayName(c, uri)});
            }
        }
        r.files = texts.size();
        synchronized (SavedStore.class) {
            JSONObject before = toJson();
            JSONArray recentBefore = HistoryStore.toJson();
            Set<String> listsBefore = new LinkedHashSet<>(lists.keySet());
            boolean stored = false;
            try {
                for (String[] t : texts) importText(t[0], t[1], r);
                for (Place p : places.values()) {
                    if (p.located()) continue;
                    // A place looked at in Maps recently has its position (and photos) in the recent places already.
                    HistoryStore.Entry seen = HistoryStore.find(p.key());
                    if (seen != null && fill(p, seen.asPlace()) && !r.added.contains(p)) r.enriched.add(p);
                }
                ensureDefaultLists();
                r.places = r.added.size();
                r.updated = r.enriched.size();
                r.recent = Math.max(0, HistoryStore.size() - recentBefore.length());
                for (String id : lists.keySet()) if (!listsBefore.contains(id)) r.lists++;
                for (Place p : places.values()) if (!p.located()) r.unlocated++;
                store(c);
                stored = true;
                HistoryStore.store(c);
            } catch (Throwable t) {
                // All of it or nothing: back to what was here.
                clear();
                read(before, null);
                ensureDefaultLists();
                HistoryStore.restore(recentBefore);
                if (stored) save(c);
                throw t;
            }
        }
        SavedOnMap.refresh();
        return r;
    }

    /** One file's text, by what it holds; [name] is its file name, which names a Takeout list. */
    private static void importText(String text, String name, Imported r) throws Exception {
        String t = text.startsWith("\uFEFF") ? text.substring(1) : text;
        t = t.trim();
        if (t.startsWith("{")) {
            JSONObject root = new JSONObject(t);
            if (root.has("places") || root.has("lists")) read(root, r);
            else importGeoJson(root, r);
            JSONArray history = root.optJSONArray("history");
            if (history != null) {
                HistoryStore.add(history);
                r.found += history.length();
            }
        } else if (t.startsWith("<")) {
            importKml(t, r);
        } else {
            importCsv(t, name, r);
        }
    }

    /** A list is a few kilobytes; a Takeout .zip can hold other products' tables of any size. */
    private static final int LIST_MAX = 2 << 20;

    /**
     * A Takeout .zip: every saved list (Takeout/Saved/<list>.csv) and the starred places (Saved Places.json).
     * The folder is named in the account's language, so a CSV elsewhere counts too when it is such a list.
     */
    private static void readZip(InputStream in, List<String[]> texts) throws Exception {
        java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(in);
        for (java.util.zip.ZipEntry e; (e = zip.getNextEntry()) != null; ) {
            if (e.isDirectory()) continue;
            String path = e.getName().replace('\\', '/');
            String file = path.substring(path.lastIndexOf('/') + 1);
            String lower = ("/" + path).toLowerCase(Locale.ROOT);
            boolean csv = lower.endsWith(".csv"), known = csv && lower.contains("/saved/") || file.equalsIgnoreCase("Saved Places.json");
            if (!csv && !known) continue;
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (known || b.size() <= LIST_MAX) && (n = zip.read(buf)) > 0; ) b.write(buf, 0, n);
            if (!known && b.size() > LIST_MAX) continue;
            String text = b.toString("UTF-8");
            if (known || isSavedList(text)) texts.add(new String[]{text, file});
        }
    }

    /** Laid out as Takeout's saved lists are, whatever the language of its headings: the third column holds Maps links. */
    private static boolean isSavedList(String text) {
        List<List<String>> rows = csv(text.startsWith("\uFEFF") ? text.substring(1) : text);
        if (rows.size() < 2 || rows.get(0).size() < 4 || rows.get(0).size() > 6 || !cell(rows.get(0), 2).equalsIgnoreCase("url")) return false;
        for (int i = 1; i < rows.size(); i++) {
            String link = cell(rows.get(i), 2);
            if (link.startsWith("http") && link.contains("google.") && link.contains("maps")) return true;
        }
        return false;
    }

    private static String displayName(Context c, Uri uri) {
        try (android.database.Cursor q = c.getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (q != null && q.moveToFirst()) return q.getString(0);
        } catch (Throwable ignored) {}
        String last = uri.getLastPathSegment();
        return last != null ? last : "";
    }

    // ---- Google Takeout's saved lists ------------------------------------------------------

    private static final java.util.regex.Pattern FEATURE_ID = java.util.regex.Pattern.compile("!1s(0x[0-9a-fA-F]+):(0x[0-9a-fA-F]+)");
    private static final java.util.regex.Pattern CID = java.util.regex.Pattern.compile("[?&]cid=(\\d+)");
    private static final java.util.regex.Pattern PIN = java.util.regex.Pattern.compile("!3d(-?\\d+(?:\\.\\d+)?)!4d(-?\\d+(?:\\.\\d+)?)");
    private static final java.util.regex.Pattern SPOT = java.util.regex.Pattern.compile(
            "(?:/search/|/place/|[?&](?:q|query|ll|destination)=|@)\\s*(-?\\d{1,2}(?:\\.\\d+)?)\\s*,\\s*\\+?(-?\\d{1,3}(?:\\.\\d+)?)");

    /**
     * One saved list from Google Takeout: a CSV (Title, Note, URL, Tags, Comment) whose links
     * name each place by Maps' feature id -- no position, which the place takes from Maps the
     * first time Maps shows it -- or, for a dropped pin, by its coordinates.
     */
    private static void importCsv(String text, String fileName, Imported r) {
        List<List<String>> rows = csv(text);
        if (rows.isEmpty()) return;
        List<String> header = rows.get(0);
        int title = column(header, 0, "title"), note = column(header, 1, "note"), url = column(header, 2, "url"),
                comment = column(header, 4, "comment");
        // An empty list is still a list; any other text is not one.
        String list = column(header, -1, "url") >= 0 ? listForCsv(fileName) : null;
        long now = System.currentTimeMillis();
        // The list's first row on top here too: the store keeps its newest last.
        for (int i = rows.size() - 1; i >= 1; i--) {
            List<String> row = rows.get(i);
            String link = cell(row, url);
            // A link written without quotes splits at its commas (a dropped pin's "lat,lng", a
            // viewport's "@lat,lng,zoom"): the extra cells are its pieces.
            int extra = row.size() - header.size();
            if (extra > 0 && link.startsWith("http")) {
                StringBuilder joined = new StringBuilder(link);
                for (int k = 1; k <= extra; k++) joined.append(',').append(cell(row, url + k));
                link = joined.toString();
            }
            Place p = fromMapsLink(link, cell(row, title));
            if (p == null) continue;
            String n = cell(row, note), m = cell(row, comment);
            p.note = n.isEmpty() ? m : m.isEmpty() || m.equals(n) ? n : n + "\n" + m;
            if (list == null) list = listForCsv(fileName);
            if (list != null) p.lists.add(list);
            p.added = now - i;
            merge(p, r);
        }
    }

    private static int column(List<String> header, int fallback, String name) {
        for (int i = 0; i < header.size(); i++) if (header.get(i).trim().equalsIgnoreCase(name)) return i;
        return fallback;
    }

    private static String cell(List<String> row, int i) {
        return i >= 0 && i < row.size() ? row.get(i).trim() : "";
    }

    /** A place from a Maps link: its feature id (or customer id), else the spot a dropped pin's link names. */
    static Place fromMapsLink(String url, String title) {
        Place p = new Place();
        String link = Uri.decode(url == null ? "" : url);
        java.util.regex.Matcher m = FEATURE_ID.matcher(link);
        if (m.find()) {
            try {
                p.ftid = "0x" + Long.toHexString(Long.parseUnsignedLong(m.group(1).substring(2), 16))
                        + ":0x" + Long.toHexString(Long.parseUnsignedLong(m.group(2).substring(2), 16));
            } catch (Throwable ignored) {}
        }
        if (p.ftid == null && (m = CID.matcher(link)).find()) {
            try {
                p.ftid = "0x0:0x" + Long.toHexString(Long.parseUnsignedLong(m.group(1)));
            } catch (Throwable ignored) {}
        }
        // A position only where the link really names the spot: a place's own (!3d!4d), or a dropped pin's.
        m = PIN.matcher(link);
        boolean spot = m.find();
        if (!spot && p.ftid == null) {
            m = SPOT.matcher(link);
            spot = m.find();
        }
        if (spot) {
            try {
                double lat = Double.parseDouble(m.group(1)), lng = Double.parseDouble(m.group(2));
                if (Math.abs(lat) <= 90 && Math.abs(lng) <= 180) { p.lat = lat; p.lng = lng; }
            } catch (Throwable ignored) {}
        }
        if (p.ftid == null && !p.located()) return null;
        String name = title == null ? "" : title.trim();
        if (name.isEmpty()) {
            int at = link.indexOf("/place/");
            if (at >= 0) {
                String rest = link.substring(at + 7);
                int end = rest.indexOf('/');
                name = (end >= 0 ? rest.substring(0, end) : rest).replace('+', ' ').trim();
            }
        }
        p.name = name.isEmpty() ? String.format(Locale.US, "%.5f, %.5f", p.lat, p.lng) : name;
        return p;
    }

    /** The list a Takeout CSV goes into: Maps' own four by their Takeout names, any other by its name. */
    private static String listForCsv(String fileName) {
        String name = fileName == null ? "" : fileName.replaceAll("(?i)\\.csv$", "").trim();
        switch (name.toLowerCase(Locale.ROOT)) {
            case "favorite places": case "favourite places": case "favorites": case "favourites": return FAVOURITES;
            case "want to go": return WANT_TO_GO;
            case "travel plans": return TRAVEL;
            case "starred places": return STARRED;
            case "": return null;
        }
        for (Map.Entry<String, String> e : lists.entrySet()) if (e.getValue().equalsIgnoreCase(name)) return e.getKey();
        String id = "l" + System.nanoTime();
        lists.put(id, name);
        return id;
    }

    /** RFC 4180: quoted fields may hold commas, line breaks and doubled quotes. */
    static List<List<String>> csv(String s) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder f = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (quoted) {
                if (ch != '"') f.append(ch);
                else if (i + 1 < s.length() && s.charAt(i + 1) == '"') { f.append('"'); i++; }
                else quoted = false;
            } else if (ch == '"') {
                quoted = true;
            } else if (ch == ',') {
                row.add(f.toString());
                f.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < s.length() && s.charAt(i + 1) == '\n') i++;
                row.add(f.toString());
                f.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else {
                f.append(ch);
            }
        }
        if (f.length() > 0 || !row.isEmpty()) {
            row.add(f.toString());
            rows.add(row);
        }
        return rows;
    }

    /** Maps showed [p] in detail: the saved place of the same key takes what it lacks, its position too. */
    static synchronized void refresh(Context c, Place p) {
        Place stored = places.get(p.key());
        if (stored == null) return;
        if (fill(stored, p)) save(c);
    }

    /**
     * Maps showed a place (any place sheet): a saved place without a position -- from a
     * Takeout list -- takes Maps' own, and one known only by its customer id takes its
     * full feature id.
     */
    static synchronized void locate(Context c, String ftid, double lat, double lng) {
        if (ftid == null || (lat == 0 && lng == 0)) return;
        Place p = places.get(ftid);
        if (p == null) {
            int colon = ftid.indexOf(':');
            if (colon < 0) return;
            String byCid = "0x0" + ftid.substring(colon);
            p = places.get(byCid);
            if (p == null) return;
            // Re-keyed under its full feature id, in place.
            Map<String, Place> copy = new LinkedHashMap<>(places);
            places.clear();
            for (Map.Entry<String, Place> e : copy.entrySet()) places.put(e.getKey().equals(byCid) ? ftid : e.getKey(), e.getValue());
            p.ftid = ftid;
        } else if (p.located()) {
            return;
        }
        p.lat = lat;
        p.lng = lng;
        save(c);
    }

    private static void importGeoJson(JSONObject root, Imported r) throws Exception {
        JSONArray features = root.optJSONArray("features");
        if (features == null) return;
        for (int i = 0; i < features.length(); i++) {
            JSONObject f = features.getJSONObject(i);
            JSONObject g = f.optJSONObject("geometry");
            JSONArray xy = g == null ? null : g.optJSONArray("coordinates");
            if (xy == null || xy.length() < 2) continue;
            Place p = new Place();
            p.lng = xy.getDouble(0);
            p.lat = xy.getDouble(1);
            if (p.lat == 0 && p.lng == 0) continue;
            JSONObject props = f.optJSONObject("properties");
            String name = null;
            if (props != null) {
                JSONObject loc = props.optJSONObject("location");
                if (loc == null) loc = props.optJSONObject("Location");
                if (loc != null) name = firstOf(loc, "name", "Business Name", "address", "Address");
                if (name == null) name = firstOf(props, "name", "Title", "title");
            }
            p.name = name != null ? name : String.format(Locale.US, "%.5f, %.5f", p.lat, p.lng);
            p.added = System.currentTimeMillis();
            merge(p, r);
        }
    }

    private static String firstOf(JSONObject o, String... keys) {
        for (String k : keys) {
            String v = o.optString(k, "");
            if (!v.isEmpty()) return v;
        }
        return null;
    }

    private static void importKml(String text, Imported r) throws Exception {
        XmlPullParser x = Xml.newPullParser();
        x.setInput(new java.io.StringReader(text));
        String folder = null, name = null, coords = null, tag = null;
        boolean inPlacemark = false;
        for (int ev = x.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = x.next()) {
            if (ev == XmlPullParser.START_TAG) {
                tag = x.getName();
                if ("Placemark".equals(tag)) { inPlacemark = true; name = coords = null; }
            } else if (ev == XmlPullParser.TEXT && tag != null) {
                String v = x.getText().trim();
                if (v.isEmpty()) continue;
                if ("name".equals(tag)) { if (inPlacemark) name = v; else folder = v; }
                else if ("coordinates".equals(tag) && inPlacemark) coords = v;
            } else if (ev == XmlPullParser.END_TAG) {
                if ("Placemark".equals(x.getName())) {
                    inPlacemark = false;
                    if (coords != null) {
                        String[] xy = coords.split("\\s+")[0].split(",");
                        Place p = new Place();
                        try {
                            p.lng = Double.parseDouble(xy[0]);
                            p.lat = Double.parseDouble(xy[1]);
                        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
                            tag = null;
                            continue;       // no spot: the other placemarks still count
                        }
                        p.name = name != null ? name : String.format(Locale.US, "%.5f, %.5f", p.lat, p.lng);
                        p.added = System.currentTimeMillis();
                        String list = listForFolder(folder);
                        if (list != null) p.lists.add(list);
                        merge(p, r);
                    }
                }
                tag = null;
            }
        }
    }

    /** A KML folder becomes the list of the same name, created if needed; no folder, no list. */
    private static String listForFolder(String folder) {
        if (folder == null || folder.isEmpty() || "Ungoogled Maps saved places".equals(folder)
                || "Saved places".equals(folder) || "Home and Work".equals(folder) || "Labeled".equals(folder)
                || "Recent places".equals(folder)) return null;
        for (Map.Entry<String, String> e : lists.entrySet()) if (e.getValue().equalsIgnoreCase(folder)) return e.getKey();
        String id = "l" + System.nanoTime();
        lists.put(id, folder);
        return id;
    }

    static String readAll(InputStream in) throws Exception {
        try (InputStream s = in) {
            return new String(readBytes(s), StandardCharsets.UTF_8);
        }
    }

    private static byte[] readBytes(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
        return b.toByteArray();
    }
}
