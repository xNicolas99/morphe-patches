"""Compile against the real SDK, then exercise the IME dialog with isolated JVM doubles."""

import os
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import unittest

HERE = Path(__file__).parent.resolve()
BOARD = HERE.parents[2] / "extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard"
SDK = Path(os.getenv("ANDROID_JAR", os.getenv("ANDROID_HOME", "") + "/platforms/android-36/android.jar"))

# Only the callbacks and views used by the dialog. Generated outside the extension for this test.
DOUBLES = {
    "android.inputmethodservice.InputMethodService": """
        public android.view.inputmethod.InputConnection connection = new android.view.inputmethod.InputConnection();
        public android.view.inputmethod.EditorInfo field = new android.view.inputmethod.EditorInfo();
        public boolean shown = true;
        public int permission = -1;
        public android.view.inputmethod.InputConnection getCurrentInputConnection() { return connection; }
        public android.view.inputmethod.EditorInfo getCurrentInputEditorInfo() { return field; }
        public int checkSelfPermission(String s) { return permission; }
        public boolean getCurrentInputStarted() { return true; }
        public boolean isInputViewShown() { return shown; }
        public InputMethodService getResources() { return this; }
        public InputMethodService getDisplayMetrics() { return this; }
        public float density = 1;
        public String getPackageName() { return "test.keyboard"; }
        public void startActivity(android.content.Intent intent) {}
    """,
    "android.view.inputmethod.EditorInfo": """
        public static final int IME_FLAG_NO_PERSONALIZED_LEARNING = 0x1000000;
        public int inputType = 1, imeOptions;
    """,
    "android.view.inputmethod.InputConnection": """
        public String written = "";
        public Runnable duringFinish;
        public boolean finishComposingText() { if (duringFinish != null) duringFinish.run(); return true; }
        public boolean commitText(String value, int cursor) { written += value; return true; }
    """,
    "android.app.Dialog": """
        public static Dialog shown;
        public final android.view.Window window = new android.view.Window();
        public Dialog(Object ctx, int theme) { android.widget.Button.byLabel.clear(); }
        public void show() { shown = this; }
        public boolean isShowing() { return shown == this; }
        public void dismiss() { if (isShowing()) { shown = null; onStop(); } }
        public void onWindowFocusChanged(boolean value) {}
        protected void onStop() {}
        public android.view.Window getWindow() { return window; }
        public boolean dispatchTouchEvent(android.view.MotionEvent e) { return false; }
        public void setTitle(String s) {}
        public void setContentView(Object v) {}
        public Object getContext() { return this; }
    """,
    "android.view.Window": """
        public WindowManager.LayoutParams getAttributes() { return new WindowManager.LayoutParams(); }
        public void setAttributes(WindowManager.LayoutParams params) {}
        public void addFlags(int flags) {}
        public View getDecorView() { return new View(); }
    """,
    "android.view.WindowManager": """
        public static class LayoutParams {
            public static final int TYPE_APPLICATION_ATTACHED_DIALOG = 1003, FLAG_ALT_FOCUSABLE_IM = 1, FLAG_SECURE = 2;
            public int type;
            public Object token;
        }
    """,
    "android.view.View": """
        public static final int GONE=8, VISIBLE=0, ACCESSIBILITY_LIVE_REGION_POLITE=1, ACCESSIBILITY_DATA_SENSITIVE_YES=1,
            IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS=8, IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS=8;
        public interface OnClickListener { void onClick(View v); }
        public OnClickListener click;
        public int visibility;
        public void setVisibility(int i) { visibility=i; }
        public void setOnClickListener(OnClickListener handler) { click=handler; }
        public void tap() { click.onClick(this); }
        public Object getWindowToken() { return this; }
        public boolean isShown() { return true; }
        public boolean hasWindowFocus() { return true; }
    """,
    "android.widget.ImageButton extends android.view.View": """
        public ImageButton(Object c) {}
        public void setImageResource(int i) {}
        public void setContentDescription(String s) {}
        public void setFilterTouchesWhenObscured(boolean b) {}
        public void setMinimumHeight(int i) {}
        public void setMinimumWidth(int i) {}
    """,
    "android.widget.ScrollView": """
        public ScrollView(Object c) {}
        public void addView(Object v) {}
        public void setImportantForAutofill(int i) {}
        public void setImportantForContentCapture(int i) {}
    """,
    "android.widget.LinearLayout": """
        public LinearLayout(Object c) {}
        public static final int VERTICAL=1;
        public void addView(Object v) {}
        public void setOrientation(int i) {}
        public void setPadding(int a, int b, int c, int d) {}
    """,
    "android.widget.Button extends android.view.View": """
        public static java.util.Map<String, Button> byLabel=new java.util.HashMap<>();
        public Button(Object c) {}
        public void setText(String s) { byLabel.put(s, this); }
        public void setEnabled(boolean b) {}
    """,
    "android.widget.TextView": """
        public static String status;
        public TextView(Object c) {}
        public void setText(String s) { status=s; }
        public void setSaveEnabled(boolean b) {}
        public void setAccessibilityDataSensitive(int i) {}
        public void setAccessibilityLiveRegion(int i) {}
    """,
    "android.widget.Toast": """
        public static final int LENGTH_SHORT=0, LENGTH_LONG=1;
        public static Toast makeText(Object context, String msg, int duration) { return new Toast(); }
        public void show() {}
    """,
    "android.os.Build": "public static class VERSION { public static int SDK_INT=36; }",
    "android.os.Bundle": """
        public String value;
        public Bundle(String result) { value=result; }
        public java.util.ArrayList<String> getStringArrayList(String key) {
            return new java.util.ArrayList<>(java.util.List.of(value));
        }
    """,
    "android.os.SystemClock": "public static long now; public static long elapsedRealtime() { return now; }",
    "android.os.Handler": """
        public Handler(Looper looper) {}
        public static Runnable posted;
        public void postDelayed(Runnable r, int delay) { posted = r; }
        public void removeCallbacks(Runnable r) { if (posted == r) posted = null; }
    """,
    "android.os.Looper": "public static Looper getMainLooper() { return new Looper(); }",
    "android.net.Uri": "public static Uri fromParts(String a, String b, String c) { return new Uri(); }",
    "android.content.Intent": """
        public static final int FLAG_ACTIVITY_NEW_TASK=1;
        public java.util.Map<String,Object> extras = new java.util.HashMap<>();
        public Intent(String action, Object... args) {}
        public Intent addFlags(int flag) { return this; }
        public Intent putExtra(String name, Object value) { extras.put(name, value); return this; }
    """,
    "android.speech.SpeechRecognizer": """
        public static final String RESULTS_RECOGNITION="results";
        public static final int ERROR_NO_MATCH=7, ERROR_INSUFFICIENT_PERMISSIONS=9, ERROR_AUDIO=3,
            ERROR_LANGUAGE_NOT_SUPPORTED=12, ERROR_LANGUAGE_UNAVAILABLE=13;
        public static boolean available;
        public static SpeechRecognizer last;
        public RecognitionListener listener;
        public android.content.Intent intent;
        public boolean cancelled, destroyed;
        public static boolean isOnDeviceRecognitionAvailable(Object ctx) { return available; }
        public static SpeechRecognizer createOnDeviceSpeechRecognizer(Object ctx) { return last=new SpeechRecognizer(); }
        public void setRecognitionListener(RecognitionListener l) { listener=l; }
        public void startListening(android.content.Intent i) { intent=i; }
        public void cancel() { cancelled=true; }
        public void destroy() { destroyed=true; }
    """,
}


class KeyboardMicTest(unittest.TestCase):
    @unittest.skipUnless(SDK.is_file(), "requires Android SDK")
    def test_microphone(self):
        with TemporaryDirectory() as temp:
            compiler = ["java", "-m", "jdk.compiler/com.sun.tools.javac.Main", "-classpath", SDK, "-d", temp]
            sources = [BOARD / "KeyboardMic.java", BOARD / "CompletionWords.java"]
            subprocess.run([*compiler, *sources], check=True)
            for name, body in DOUBLES.items():
                package, _, cls = name.split()[0].rpartition(".")
                path = Path(temp, cls + ".java")
                path.write_text(f"package {package}; public class {name[len(package)+1:]} {{ {body} }}")
                sources.append(path)
            subprocess.run([*compiler, *sources, HERE / "KeyboardMicChecks.java"], check=True)
            subprocess.run(["java", "-ea", "-cp", os.pathsep.join([temp, str(SDK)]),
                            "org.ungoogled.samsungkeyboard.KeyboardMicChecks"], check=True)
