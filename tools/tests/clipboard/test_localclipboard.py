"""Run LocalClipboard on a JVM with test doubles only for its Android dependencies."""

from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import unittest


HERE = Path(__file__).resolve().parent
JAVA = HERE.parents[2] / "extensions/samsungkeyboard/src/main/java"
SAMSUNG = JAVA / "com/samsung/android/content/clipboard"

# Generated only in a temporary directory, never in the extension's source tree.
STUBS = {
    "android.content.Context": """
        public final ContentResolver resolver = new ContentResolver();
        public ClipboardManager service;
        public Context getApplicationContext() { return this; }
        public String getPackageName() { return System.getProperty("test.package"); }
        public ContentResolver getContentResolver() { return resolver; }
        public <T> T getSystemService(Class<T> type) { return type.cast(service); }
    """,
    "android.content.ClipboardManager": """
        public interface OnPrimaryClipChangedListener { void onPrimaryClipChanged(); }
        public OnPrimaryClipChangedListener listener;
        public int registrations, reads;
        public ClipData clip;
        public ClipDescription announced;
        public ClipDescription getPrimaryClipDescription() {
            if (announced != null) return announced;
            return clip == null ? null : clip.getDescription();
        }
        public ClipData getPrimaryClip() { reads++; return clip; }
        public void addPrimaryClipChangedListener(OnPrimaryClipChangedListener next) {
            if (++registrations == 1) throw new SecurityException();
            listener = next;
        }
    """,
    "android.content.ClipDescription": """
        public static final String EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE";
        public static final String MIMETYPE_TEXT_PLAIN = "text/plain", MIMETYPE_TEXT_HTML = "text/html";
        public long timestamp;
        public boolean sensitive;
        public long getTimestamp() { return timestamp; }
        public ClipDescription getExtras() { return this; }
        public boolean getBoolean(String key) { return EXTRA_IS_SENSITIVE.equals(key) && sensitive; }
        public CharSequence getLabel() { return "test"; }
        public int getMimeTypeCount() { return 2; }
        public String getMimeType(int n) { return n == 0 ? MIMETYPE_TEXT_PLAIN : "image/png"; }
    """,
    "android.content.ClipData": """
        public static class Item {
            public String text, html;
            public CharSequence getText() { return text; }
            public String getHtmlText() { return html; }
        }
        public final Item item = new Item();
        public final ClipDescription description = new ClipDescription();
        public ClipDescription getDescription() { return description; }
        public int getItemCount() { return 1; }
        public Item getItemAt(int i) { return item; }
    """,
    "android.content.ContentResolver": """
        public int calls;
        public String target;
        public ContentValues values;
        public android.net.Uri insert(android.net.Uri uri, ContentValues row) {
            if (++calls == 1) throw new IllegalStateException(row.get("clip_text").toString());
            if (calls == 2) return null;
            target = uri.toString();
            values = row;
            return uri;
        }
    """,
    "android.content.ContentValues": """
        private final java.util.Map<String, Object> map = new java.util.HashMap<>();
        public void put(String key, Object value) { map.put(key, value); }
        public Object get(String key) { return map.get(key); }
    """,
    "android.net.Uri": """
        private String text;
        public static Uri parse(String text) { Uri uri = new Uri(); uri.text = text; return uri; }
        public String toString() { return text; }
    """,
    "android.util.Log": """
        public static String output = "";
        public static int w(String tag, String message) { output += message; return 0; }
        public static int w(String tag, String message, Throwable e) { return w(tag, message + e); }
    """,
    "android.app.Application": """
        public static String getProcessName() { return System.getProperty("test.package") + ":ime"; }
    """,
    "android.os.Process": """
        public static int myUid() { return 12345; }
        public static Object myUserHandle() { return Integer.valueOf(0); }
    """,
    "android.os.Binder": """
        public static int uid = Process.myUid();
        public static int getCallingUid() { return uid; }
    """,
}


class LocalClipboardTest(unittest.TestCase):
    def test_clipboard(self):
        with TemporaryDirectory() as temp:
            sources = [JAVA / "org/ungoogled/samsungkeyboard/LocalClipboard.java",
                       SAMSUNG / "SemClipboardManager.java", SAMSUNG / "SemClipboardEventListener.java",
                       HERE / "ClipboardChecks.java"]
            for name, body in STUBS.items():
                package, _, cls = name.rpartition(".")
                path = Path(temp, cls + ".java")
                path.write_text(f"package {package}; public class {cls} {{ {body} }}")
                sources.append(path)
            subprocess.run(["java", "-m", "jdk.compiler/com.sun.tools.javac.Main", "-d", temp, *sources], check=True)
            for package in ("com.samsung.android.honeyboard", "org.ungoogled.honeyboard", "org.ungoogled.sboard"):
                with self.subTest(package=package):
                    subprocess.run(["java", "-ea", "-cp", temp, f"-Dtest.package={package}",
                                    "org.ungoogled.samsungkeyboard.ClipboardChecks"], check=True)


if __name__ == "__main__":
    unittest.main()
