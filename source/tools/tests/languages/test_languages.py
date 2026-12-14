"""Run Honeyboard's real Java helpers with a queued main thread and KXmlParser from Morphe Desktop."""

import os
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import unittest

HERE = Path(__file__).resolve().parent
SRC = HERE.parents[2] / "extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard"
JAR = os.getenv("MORPHE_JAR")

# Test fixtures stay out of the extension. No Android device, APK, model or server is involved.
STUBS = {
    "android.content.Context": "public Context getApplicationContext() { return this; }",
    "android.content.SharedPreferences": """
        public int reads;
        public String getString(String key, String fallback) { reads++; return "stored-" + key; }
    """,
    "android.os.Build": 'public static String MANUFACTURER = "Xiaomi";',
    "android.os.SystemClock": """
        public static long now = 5000;
        public static long elapsedRealtime() { return now; }
    """,
    "android.os.Looper": "public static Looper getMainLooper() { return new Looper(); }",
    "android.os.Handler": """
        public static final java.util.Queue<Runnable> tasks = new java.util.ArrayDeque<>();
        public Handler(Looper main) {}
        public boolean post(Runnable task) { return tasks.add(task); }
        public static void drain() { while (!tasks.isEmpty()) tasks.remove().run(); }
    """,
    # Morphe shrinks the interface. Supply Android's inlined constants and nextText on top of KXmlParser.next.
    "org.xmlpull.v1.XmlPullParser": """
        String FEATURE_PROCESS_DOCDECL = "http://xmlpull.org/v1/doc/features.html#process-docdecl";
        int END_DOCUMENT = 1, START_TAG = 2, END_TAG = 3, TEXT = 4;
        String[] TYPES = {"START_DOCUMENT", "END_DOCUMENT", "START_TAG", "END_TAG", "TEXT", "CDSECT",
                          "ENTITY_REF", "IGNORABLE_WHITESPACE", "PROCESSING_INSTRUCTION", "COMMENT", "DOCDECL"};
        void setInput(java.io.Reader stream) throws XmlPullParserException;
        void setFeature(String name, boolean on) throws XmlPullParserException;
        String getPositionDescription();
        int getLineNumber();
        int getDepth();
        int getColumnNumber();
        String getName();
        String getText();
        int next() throws XmlPullParserException, java.io.IOException;
        default String nextText() throws XmlPullParserException, java.io.IOException {
            int event = next();
            if (event == END_TAG) return "";
            if (event != TEXT) throw new IllegalStateException();
            String text = getText();
            if (next() != END_TAG) throw new IllegalStateException();
            return text;
        }
    """,
    "android.util.SparseArray<T>": """
        private T value;
        public void put(int id, T v) { value=v; }
        public int size() { return value == null ? 0 : 1; }
        public T valueAt(int i) { return value; }
    """,
    "android.util.Xml": """
        public static org.xmlpull.v1.XmlPullParser newPullParser() throws org.xmlpull.v1.XmlPullParserException {
            org.xmlpull.v1.XmlPullParser parser = new com.reandroid.xml.kxml2.KXmlParser();
            parser.setFeature("http://xmlpull.org/v1/doc/features.html#process-namespaces", true);
            return parser;
        }
    """,
    "android.widget.Toast": """
        public static final int LENGTH_LONG = 1;
        public static final java.util.List<String> messages = new java.util.ArrayList<>();
        private String message;
        public static Toast makeText(android.content.Context app, String text, int length) {
            Toast toast = new Toast(); toast.message = text; return toast;
        }
        public void show() { messages.add(message); }
    """,
    "com.samsung.android.honeyboard.base.languagepack.language.Language": """
        private final int id;
        public Language(int id) { this.id = id; }
        public int getId() { return id; }
    """,
}


class LanguageTest(unittest.TestCase):
    @unittest.skipUnless(JAR, "set MORPHE_JAR to the Morphe Desktop jar")
    def test_helpers(self):
        with TemporaryDirectory() as temp:
            sources = [SRC / "Languages.java", SRC / "Downloads.java", HERE / "LanguageChecks.java"]
            for name, body in STUBS.items():
                package, _, cls = name.rpartition(".")
                path = Path(temp, cls.partition("<")[0] + ".java")
                kind = "interface" if name == "org.xmlpull.v1.XmlPullParser" else "class"
                path.write_text(f"package {package}; public {kind} {cls} {{ {body} }}")
                sources.append(path)
            subprocess.run(["java", "-m", "jdk.compiler/com.sun.tools.javac.Main", "-classpath", JAR,
                            "-d", temp, *sources], check=True)
            subprocess.run(["java", "-ea", "-cp", os.pathsep.join([temp, JAR]),
                            "org.ungoogled.samsungkeyboard.LanguageChecks"], check=True)


if __name__ == "__main__":
    unittest.main()
