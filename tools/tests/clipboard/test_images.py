"""Run the clipboard image action against a simulated Android IME, clipboard and content resolver."""

import os
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import unittest

HERE = Path(__file__).resolve().parent
JAVA = HERE.parents[2] / "extensions/samsungkeyboard/src/main/java"
SDK = Path(os.getenv("ANDROID_JAR", os.getenv("ANDROID_HOME", "") + "/platforms/android-36/android.jar"))

STUBS = {
    "org.ungoogled.samsungkeyboard.ResumeChecks": """
        public static void main(String[] args) throws Exception {
            var ime = new android.inputmethodservice.InputMethodService();
            var connection = ime.connection;
            ime.connection = null;
            ime.clipboard.set(new android.content.ClipData("text/plain", null));
            ClipboardImages.watch(ime, ClipboardImages::update);
            ClipboardImages.update(ime);
            var handler = android.os.Handler.main;
            for (int i = 0; handler.timeout != null; i++) {
                assert i < 5;
                Runnable retry = handler.timeout;
                handler.timeout = null;
                retry.run();
            }
            assert ime.clipboard.descriptions == 0;
            ime.connection = connection;
            for (int i = 0; i < 20; i++) ClipboardImages.resumeIfNeeded(ime);
            assert handler.tasks.size() == 1;
            assert ime.clipboard.descriptions == 0;
            handler.complete();
            for (int i = 0; i < 100; i++) ClipboardImages.resumeIfNeeded(ime);
            assert handler.tasks.isEmpty();
            assert ime.clipboard.descriptions == 1;
            ClipboardImages.stop(ime);
            assert ime.clipboard.listener == null;

            // Password editors may have to wait for metadata, but never start an image session.
            ime.editor.inputType = 0x81;
            ClipShelf.instance = null;
            ime.clipboard.clip = null;
            ime.clipboard.denied = true;
            ClipboardImages.watch(ime, ClipboardImages::update);
            ClipboardImages.update(ime);
            handler = android.os.Handler.main;
            assert handler.timeout != null;
            ime.clipboard.denied = false;
            handler.timeout.run(); // Null metadata, still no change callback.
            ime.clipboard.clip = new android.content.ClipData("text/plain", null);
            ime.clipboard.clip.description.sensitive = true;
            Runnable last = handler.timeout;
            handler.timeout = null;
            last.run();
            assert handler.timeout == null && ClipPrivatePaste.sensitiveOffers == 1;
            assert ime.clipboard.reads == 0 && ClipShelf.instance == null;
            ime.clipboard.set(null);
            assert handler.timeout != null;
            ime.connection = new android.view.inputmethod.InputConnection();
            int checks = ime.clipboard.descriptions;
            handler.timeout.run();
            assert ime.clipboard.descriptions == checks : "stale retry after a field change";
            ClipboardImages.stop(ime);
        }
    """,
    "org.ungoogled.samsungkeyboard.ClipPrivatePaste": """
        static int sensitiveOffers;
        static boolean supports(android.view.inputmethod.EditorInfo editor) { return true; }
        static ClipPrivatePaste offer(android.inputmethodservice.InputMethodService service,
                android.content.ClipboardManager clipboard, android.content.ClipDescription description,
                android.os.Handler main) {
            if (description != null && description.sensitive) sensitiveOffers++;
            return null;
        }
        void close() {}
    """,
    "org.ungoogled.samsungkeyboard.ClipShelf": """
        static ClipShelf instance;
        ClipShelf(android.inputmethodservice.InputMethodService service, Runnable refresh) { instance = this; }
        android.view.View quick() { return null; }
        android.net.Uri preview;
        void discardCopy() { preview = null; }
        void present(android.net.Uri image, long time) { preview=image; }
        ClipStatus status;
        boolean history() { return false; }
        boolean canRestart(android.view.inputmethod.EditorInfo next) { return false; }
        ClipShelf restart(android.view.inputmethod.EditorInfo next) { throw new AssertionError(); }
        void resumeScreens() {}
        boolean sameField() { return true; }
        boolean valid() { return true; }
        void close() {}
        void capture(android.net.Uri source, String type, long time, java.util.function.BooleanSupplier valid) {}
    """,
    "android.inputmethodservice.InputMethodService": """
        public final android.content.ContentResolver resolver = new android.content.ContentResolver();
        public final android.content.ClipboardManager clipboard = new android.content.ClipboardManager();
        public android.view.inputmethod.EditorInfo editor = new android.view.inputmethod.EditorInfo();
        public android.view.inputmethod.InputConnection connection = new android.view.inputmethod.InputConnection();
        public boolean granted = true, shown = true;
        public float density = 1;
        public InputMethodService getApplicationContext() { return this; }
        public InputMethodService getResources() { return this; }
        public InputMethodService getDisplayMetrics() { return this; }
        public <T> T getSystemService(Class<T> type) { return type.cast(clipboard); }
        public android.content.ContentResolver getContentResolver() { return resolver; }
        public android.view.inputmethod.EditorInfo getCurrentInputEditorInfo() { return editor; }
        public android.view.inputmethod.InputConnection getCurrentInputConnection() { return connection; }
        public boolean isInputViewShown() { return shown; }
        public int checkUriPermission(android.net.Uri uri, int pid, int uid, int flags) {
            assert flags == 1 && pid == 71 && uid == 82;
            return granted ? 0 : -1;
        }
    """,
    "android.os.Process": "public static int myPid() { return 71; } public static int myUid() { return 82; }",
    "android.os.Looper": "public static Looper getMainLooper() { return null; }",
    "android.os.Handler": """
        public static Handler main;
        public Handler() {}
        public Handler(Looper looper) { main = this; }
        public final java.util.concurrent.LinkedBlockingQueue<Runnable> tasks =
                new java.util.concurrent.LinkedBlockingQueue<>();
        public Runnable timeout;
        public void post(Runnable action) { tasks.add(action); }
        public void postDelayed(Runnable action, long delay) { assert delay <= 3000; timeout = action; }
        public void complete() throws Exception {
            Runnable reply = tasks.poll(3, java.util.concurrent.TimeUnit.SECONDS);
            assert reply != null;
            reply.run();
        }
    """,
    "android.view.View": """
        public interface OnClickListener { void onClick(View view); }
        public OnClickListener click;
        public boolean enabled = true, shown = true;
        public final android.os.Handler handler = new android.os.Handler();
        public android.os.Handler getHandler() { return handler; }
        public void setOnClickListener(OnClickListener listener) { click = listener; }
        public void performClick() { if (enabled) click.onClick(this); }
        public boolean isShown() { return shown; }
        public void setEnabled(boolean value) { enabled = value; }
    """,
    "android.widget.ImageButton": """
        public ImageButton(android.inputmethodservice.InputMethodService service) {}
        public void setImageResource(int id) {}
        public void setMinimumHeight(int height) {}
        public void setMinimumWidth(int width) {}
        public void setFilterTouchesWhenObscured(boolean filter) { assert filter; }
        public void setContentDescription(CharSequence description) {}
    """,
    "android.widget.Toast": """
        public static final int LENGTH_SHORT = 0;
        public static int errors;
        public static Toast makeText(Object context, String message, int length) { return new Toast(); }
        public void show() { errors++; }
    """,
    "android.view.inputmethod.EditorInfo": """
        public static final int IME_FLAG_NO_PERSONALIZED_LEARNING = 0x1000000;
        public int inputType = 1, imeOptions;
        public String[] contentMimeTypes = {"image/*"};
    """,
    "android.view.inputmethod.InputContentInfo": """
        public final android.net.Uri uri;
        public final android.content.ClipDescription description;
        public InputContentInfo(android.net.Uri uri, android.content.ClipDescription description) {
            this.uri = uri; this.description = description;
        }
    """,
    "android.view.inputmethod.InputConnection": """
        public static final int INPUT_CONTENT_GRANT_READ_URI_PERMISSION = 1;
        public int writes;
        public boolean accept = true;
        public InputContentInfo received;
        public boolean commitContent(InputContentInfo content, int flags, Object extras) {
            assert flags == 1 && extras == null;
            received = content;
            writes++;
            return accept;
        }
    """,
    "android.net.Uri": """
        public final java.net.URI value;
        public Uri(String value) { this.value = java.net.URI.create(value); }
        public String getScheme() { return value.getScheme(); }
        public String getAuthority() { return value.getAuthority(); }
        public String getUserInfo() { return value.getUserInfo(); }
    """,
    "android.content.ClipboardManager": """
        public interface OnPrimaryClipChangedListener { void onPrimaryClipChanged(); }
        public OnPrimaryClipChangedListener listener;
        public ClipData clip;
        public int reads, descriptions;
        public void set(ClipData data) { clip = data; if (listener != null) listener.onPrimaryClipChanged(); }
        public ClipData getPrimaryClip() { reads++; return clip; }
        public boolean denied;
        public ClipDescription getPrimaryClipDescription() {
            descriptions++;
            if (denied) throw new SecurityException();
            return clip == null ? null : clip.description;
        }
        public void addPrimaryClipChangedListener(OnPrimaryClipChangedListener l) { listener = l; }
        public void removePrimaryClipChangedListener(OnPrimaryClipChangedListener l) {
            assert listener == l;
            listener = null;
        }
    """,
    "android.content.ClipData": """
        public ClipDescription description;
        public android.net.Uri uri;
        public int count = 1;
        public ClipData(String type, String location) {
            uri = location == null ? null : new android.net.Uri(location);
            description = new ClipDescription("private", new String[]{"text/uri-list", type});
        }
        public ClipDescription getDescription() { return description; }
        public int getItemCount() { return count; }
        public ClipData getItemAt(int i) { return this; }
        public android.net.Uri getUri() { return uri; }
    """,
    "android.content.ClipDescription": """
        public static final String EXTRA_IS_SENSITIVE = "sensitive";
        public boolean sensitive;
        public long timestamp = 41;
        public final String label;
        public final String[] types;
        public ClipDescription(String label, String[] types) { this.label = label; this.types = types; }
        public int getMimeTypeCount() { return types.length; }
        public String getMimeType(int i) { return types[i]; }
        public long getTimestamp() { return timestamp; }
        public ClipDescription getExtras() { return this; }
        public boolean getBoolean(String key) { return EXTRA_IS_SENSITIVE.equals(key) && sensitive; }
        public boolean hasMimeType(String type) {
            for (String item : types) if (compareMimeTypes(item, type)) return true;
            return false;
        }
        public static boolean compareMimeTypes(String actual, String desired) {
            return actual.equals(desired) || desired.equals("*/*") ||
                   (desired.equals("image/*") && actual.startsWith("image/"));
        }
    """,
    "android.content.ContentResolver": """
        public String type = "image/png";
        public final Thread main = Thread.currentThread();
        public int calls;
        public String getType(android.net.Uri uri) {
            assert Thread.currentThread() != main;
            calls++;
            if (type == null) throw new SecurityException();
            return type;
        }
    """,
}


class ClipboardImageTest(unittest.TestCase):
    @unittest.skipUnless(SDK.is_file(), "requires Android SDK")
    def test_image_action(self):
        with TemporaryDirectory() as temp:
            sources = [JAVA / "org/ungoogled/samsungkeyboard/ClipboardImages.java", HERE / "ImageChecks.java"]
            for name, body in STUBS.items():
                package, _, cls = name.rpartition(".")
                path = Path(temp, cls + ".java")
                parent = " extends android.view.View" if cls == "ImageButton" else ""
                path.write_text(f"package {package}; public class {cls}{parent} {{ {body} }}")
                sources.append(path)
            subprocess.run(["java", "-m", "jdk.compiler/com.sun.tools.javac.Main", "-classpath", SDK,
                            "-sourcepath", JAVA, "-d", temp, *sources], check=True)
            subprocess.run(["java", "-ea", "-cp", temp, "org.ungoogled.samsungkeyboard.ImageChecks"], check=True)
            subprocess.run(["java", "-ea", "-cp", temp, "org.ungoogled.samsungkeyboard.ResumeChecks"], check=True)


if __name__ == "__main__":
    unittest.main()
