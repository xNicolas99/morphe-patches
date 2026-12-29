"""JVM-only candidate host test. The actual APK resource ID is checked by Build594075400.java."""
from pathlib import Path
import os
import subprocess
from tempfile import TemporaryDirectory

pkg = "org.ungoogled.samsungkeyboard"
samsung = "com.samsung.android.honeyboard.textboard.candidate.view"
extension = Path(__file__).resolve().parents[3] / "extensions/samsungkeyboard/src/main/java" / pkg.replace(".", "/")
stubs = {
    pkg + ".Kosmic": "class Kosmic { static int candidateInk(int c) {return c;} static int candidateBackground(int c) {return c;} }",
    "android.view.Gravity": "class Gravity { public static final int CENTER_VERTICAL=1, TOP=2, CENTER=3; }",
    "android.R": "class R { public static class id {public static int content=123;} }",
    "android.graphics.Rect": """
        class Rect {
            public int left, top, right, bottom;
            public void set(int l,int t,int r,int b) { left=l; top=t; right=r; bottom=b; }
        }""",
    "android.graphics.Region": """
        class Region {
            public boolean empty;
            public Rect union;
            public void union(Rect rect) { union=rect; }
            public boolean isEmpty() { return empty; }
        }""",
    "android.content.res.ColorStateList": """
        class ColorStateList {
            public static ColorStateList valueOf(int color) { return new ColorStateList(); }
        }""",
    "android.widget.TextView": """
        class TextView extends android.view.View {
            public TextView() {}
            public TextView(Object service) {}
            public String text;
            public void setTextColor(int color) {}
            public void setText(String s) { text=s; }
            public void setTextSize(float size) {}
            public void setGravity(int v) {}
        }""",
    "android.widget.ImageButton": """
        class ImageButton extends android.view.View {
            public void setImageTintList(android.content.res.ColorStateList color) {}
        }""",
    "android.view.ViewTreeObserver": """
        class ViewTreeObserver {
            public interface OnGlobalLayoutListener { void onGlobalLayout(); }
            public OnGlobalLayoutListener listener;
            public boolean isAlive() { return true; }
            public void addOnGlobalLayoutListener(OnGlobalLayoutListener l) { assert listener==null; listener=l; }
            public void removeOnGlobalLayoutListener(OnGlobalLayoutListener l) { assert listener==l; listener=null; }
        }""",
    "android.view.View": """
        class View {
            public static final int VISIBLE=0, INVISIBLE=4, GONE=8,
                IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS=8, IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS=8;
            public int visibility, width=320, height=48;
            public float translation;
            public View content;
            public int getHeight() { return height; }
            public int getLeft() { return 0; }
            public int getTop() { return 0; }
            public void setTranslationY(float y) { translation=y; }
            public void getLocationInWindow(int[] p) { p[0]=0; p[1]=20; }
            public void setBackgroundColor(int color) {}
            public void requestLayout() {}
            public View getConfiguration() { return this; }
            public boolean isNightModeActive() { return true; }
            public float density=1;
            public ViewGroup parent;
            public View holder;
            public ViewTreeObserver observer=new ViewTreeObserver();
            public ViewTreeObserver getViewTreeObserver() { return observer; }
            public View findViewById(int id) { return id==42 ? holder : content; }
            public boolean isAttachedToWindow() { return true; }
            public boolean isShown() { return visibility==0; }
            public float getAlpha() { return 1; }
            public int getWidth() { return width; }
            public Object getParent() { return parent; }
            public int getVisibility() { return visibility; }
            public void setVisibility(int value) { visibility=value; }
            public View getResources() { return this; }
            public View getDisplayMetrics() { return this; }
            public void setImportantForAutofill(int i) {}
            public void setImportantForContentCapture(int i) {}
        }""",
    "android.view.ViewGroup": """
        class ViewGroup extends View {
            final java.util.List<View> children=new java.util.ArrayList<>();
            public static class LayoutParams { public static final int MATCH_PARENT=-1, WRAP_CONTENT=-2; }
            public int removals;
            public int getChildCount() { return children.size(); }
            public View getChildAt(int i) { return children.get(i); }
            public void addView(View v, Object params) { assert v.parent==null; children.add(v); v.parent=this; }
            public void removeView(View v) { assert children.remove(v); removals++; v.parent=null; }
            public void removeAllViews() { while (!children.isEmpty()) removeView(children.get(0)); }
        }""",
    "android.widget.LinearLayout": """
        class LinearLayout extends android.view.ViewGroup {
            public static class LayoutParams extends android.view.ViewGroup.LayoutParams {
                public LayoutParams(int w,int h) {}
                public LayoutParams(int w,int h,float weight) {}
            }
            private final Object context;
            public LinearLayout(Object context) {this.context=context;}
            public Object getContext() {return context;}
            public void setGravity(int v) {}
        }""",
    "android.widget.FrameLayout": """
        class FrameLayout extends android.view.ViewGroup {
            public static class LayoutParams { public LayoutParams(int w,int h,int g) {} }
        }""",
    samsung + ".CandidateTableLayout": "class CandidateTableLayout extends android.widget.FrameLayout {}",
    "android.inputmethodservice.InputMethodService": """
        class InputMethodService {
            public android.view.View decor=new android.view.View();
            public static class Insets {
                public static final int TOUCHABLE_INSETS_REGION=3;
                public int contentTopInsets=500, visibleTopInsets=500, touchableInsets=3;
                public android.graphics.Region touchableRegion=new android.graphics.Region();
            }
            public Runnable posted;

            public boolean isInputViewShown() { return true; }
            public InputMethodService getWindow() { return this; }
            public android.view.View getDecorView() { return decor; }
            public void setCandidatesViewShown(boolean show) {
                throw new AssertionError("Re-entering the IME window lifecycle");
            }
            public void setCandidatesView(android.view.View v) { throw new AssertionError("Unexpected framework row"); }
            public java.util.concurrent.Executor getMainExecutor() { return r -> posted=r; }
        }""",
    pkg + ".LocalSuggestions": """
        class LocalSuggestions {
            static boolean current(SamsungCandidates row) { return true; }
            public static void main(String[] args) {
                var service=new android.inputmethodservice.InputMethodService();
                var row=new SamsungCandidates(service);
                var frame=new android.widget.FrameLayout();
                frame.height=1000;
                service.decor.content=frame;
                row.showRow();
                assert row.parent==null;
                row.addTool(new android.widget.ImageButton());
                row.showRow();
                assert row.parent==frame && !row.isShown();
                var out=new android.inputmethodservice.InputMethodService.Insets();
                row.position(out);
                assert row.isShown() && row.translation==432;
                assert out.visibleTopInsets==452 && out.contentTopInsets==452;
                assert out.touchableRegion.union.top==452 && out.touchableRegion.union.bottom==500;
                assert out.touchableRegion.union.left==0 && out.touchableRegion.union.right==320;
                out.visibleTopInsets=40;
                row.position(out);
                assert !row.isShown() && out.visibleTopInsets==40;
                out.visibleTopInsets=500;
                out.touchableRegion.empty=true;
                row.position(out);
                assert !row.isShown() && out.visibleTopInsets==500;
                out.touchableRegion.empty=false;
                row.position(out);
                assert row.isShown();
                var host=new com.samsung.android.honeyboard.textboard.candidate.view.CandidateTableLayout();
                var original=new android.view.ViewGroup();
                host.addView(original,null);
                host.addView(new android.view.ViewGroup(),null);
                service.decor.holder=host;
                host.width=70;
                row.showRow();
                assert row.parent==frame;
                host.width=320;
                row.showRow();
                assert row.parent==frame;
                row.hideRow();
                row.showIdle();
                row.showRow();
                assert frame.getChildCount()==0 && host.getChildCount()==3 && row.parent==host;
                original.addView(new android.view.View(),null);
                host.observer.listener.onGlobalLayout();
                assert !row.isShown();
                service.posted.run();
                assert row.parent==frame && host.observer.listener==null;
                assert host.getChildCount()==2 && original.getChildCount()==1;
                original.setVisibility(8);
                row.showRow();
                assert row.parent==frame && host.getChildCount()==2;
                row.hideRow();
                row.showIdle();
                assert row.parent==host;
                host.setVisibility(8);
                host.observer.listener.onGlobalLayout();
                row.hideRow();
                service.posted.run();
                assert frame.getChildCount()==0 && host.getChildCount()==2 && host.observer.listener==null;
                assert original.getChildCount()==1 && original.getVisibility()==8;
                row.showIdle();
                for (int i=0;i<1000;i++) {
                    if (i%2==0) {
                        row.removeAllViews();
                        row.addTool(new android.widget.TextView());
                        row.showRow();
                    } else row.showIdle();
                    out=new android.inputmethodservice.InputMethodService.Insets();
                    row.position(out);
                    assert row.isShown() && row.parent==frame && frame.getChildCount()==1;
                    assert out.contentTopInsets==452 && out.visibleTopInsets==452 && row.translation==432;
                }
                row.hideRow();
                for (int i=0;i<1000;i++) {
                    row.addTool(new android.widget.TextView());
                    row.showRow();
                    row.position(new android.inputmethodservice.InputMethodService.Insets());
                    assert row.isShown() && row.parent==frame;
                    row.hideRow();
                    row.hideRow();
                    assert row.parent==null && frame.getChildCount()==0 && row.getChildCount()==0;
                }
            }
        }""",
}

with TemporaryDirectory() as work:
    files = []
    for name, body in stubs.items():
        package, _, cls = name.rpartition(".")
        file = Path(work, cls + ".java")
        file.write_text(f"package {package}; public {body}")
        files.append(file)
    src = (extension / "SamsungCandidates.java").read_text()
    row = Path(work, "SamsungCandidates.java")
    row.write_text(src.replace("int holderId() { return 0; }", "int holderId() { return 42; }"))
    subprocess.run(["java", "-m", "jdk.compiler/com.sun.tools.javac.Main", "-d", work, row, *files], check=True)
    subprocess.run(["java", "-ea", "-cp", work, pkg + ".LocalSuggestions"], check=True)
    print("Candidate fallback, visibility, content preservation and teardown passed")


def session_test(work, sdk, auto, images_only=False, mic=False, words=True):
    """Run the actual IME callbacks against a controllable editor with real local dictionaries."""
    app = dict(stubs)
    del app[pkg + ".LocalSuggestions"]
    app["android.inputmethodservice.InputMethodService"] = app["android.inputmethodservice.InputMethodService"].replace(
        "public Runnable posted;", """
            public Runnable posted;
            public final android.view.inputmethod.EditorInfo info = new android.view.inputmethod.EditorInfo();
            public android.view.inputmethod.InputConnection editor = new android.view.inputmethod.InputConnection();
            public android.view.inputmethod.EditorInfo getCurrentInputEditorInfo() { return info; }
            public boolean disconnected;
            public android.view.inputmethod.InputConnection getCurrentInputConnection() { return disconnected ? null : editor; }
            public android.content.res.AssetManager getAssets() { return new android.content.res.AssetManager(); }
            public java.io.File getNoBackupFilesDir() { throw new AssertionError(); }
        """)
    app.update({
        "android.os.Build": "class Build { public static class VERSION { public static final int SDK_INT=34; } }",
        "android.view.inputmethod.EditorInfo": """class EditorInfo {
            public int inputType=1, imeOptions;
            public static final int IME_FLAG_NO_PERSONALIZED_LEARNING=0x1000000;
            public android.os.LocaleList hintLocales;
        }""",
        "android.view.inputmethod.SurroundingText": """record SurroundingText(String getText) {
            public int getSelectionStart() { return getText.length(); }
            public int getSelectionEnd() { return getSelectionStart(); }
            public int getOffset() { return 0; }
        }""",
        "android.view.inputmethod.InputConnection": """class InputConnection {
            public String text="";
            public SurroundingText getSurroundingText(int l,int r,int flags) {
                return text==null ? null : new SurroundingText(text);
            }
            public boolean finishComposingText() { return true; }
            public boolean commitText(String s,int pos) { text+=s; return true; }
            public boolean allowReplacement, reject;
            public int replacements;
            public boolean replaceText(int i,int j,String s,int pos,Object attr) {
                if (!allowReplacement) throw new AssertionError();
                replacements++;
                if (reject) return false;
                text=text.substring(0,i)+s+text.substring(j);
                return true;
            }
        }""",
        "android.content.res.AssetManager": """class AssetManager {
            public java.io.InputStream open(String path) throws java.io.IOException {
                return java.nio.file.Files.newInputStream(java.nio.file.Path.of(
                    "patches/src/main/resources/samsungkeyboard/words", path.substring(12)));
            }
        }""",
        "android.os.Handler": """class Handler {
            private static final java.util.Queue<Runnable> tasks=new java.util.concurrent.ConcurrentLinkedQueue<>();
            public Handler(Looper loop) {}
            public void post(Runnable r) { tasks.add(r); }
            public void postDelayed(Runnable r,int delay) { post(r); }
            public static void drainOne() { tasks.remove().run(); }
            public static void drain() { for(Runnable r; (r=tasks.poll())!=null;) r.run(); }
        }""",
        "android.os.Looper": """class Looper {
            public static Looper getMainLooper() {return null;} public static Looper myLooper() {return null;}
        }""",
        "android.text.TextUtils": "class TextUtils {public enum TruncateAt {END}}",
        "android.widget.Button": """class Button extends TextView {
            public Button(Object o) {}
            public java.util.function.Consumer<android.view.View> click;
            public void setOnClickListener(java.util.function.Consumer<android.view.View> f) {click=f;}
            public void setAllCaps(boolean v) {} public void setSingleLine() {}
            public void setMinWidth(int i) {} public void setMinimumWidth(int i) {}
            public void setPadding(int a,int b,int c,int d) {}
            public void setEllipsize(Object o) {} public void setFilterTouchesWhenObscured(boolean v) {}
        }""",
        "android.widget.Toast": """class Toast {
            public static final int LENGTH_LONG=1, LENGTH_SHORT=0;
            public static Toast makeText(Object s,String t,int l) { throw new AssertionError(t); }
            public void show() {}
        }""",
        pkg + ".KeyboardMic": """class KeyboardMic {
            static void open(Object s,Object v) { throw new AssertionError(); }
            static void stop(Object s) { throw new AssertionError(); }
            static android.view.View create(Object s) { throw new AssertionError(); }
        }""",
        pkg + ".ClipboardImages": """class ClipboardImages {
            static void update(Object s) { throw new AssertionError(); }
            static boolean prepareRestart(Object s, Object e) { throw new AssertionError(); }
            static void resumeIfNeeded(Object s) { throw new AssertionError(); }
            static boolean allowed(Object info) { throw new AssertionError(); }
            static void watch(Object s,java.util.function.Consumer<android.inputmethodservice.InputMethodService> f) {throw new AssertionError();}
            static void stop(Object s) { throw new AssertionError(); }
            static android.view.View create(Object s) { throw new AssertionError(); }
        }""",
    })
    if images_only:
        app[pkg + ".ClipboardImages"] = """class ClipboardImages {
            static boolean prepareRestart(Object s, Object e) { return false; }
            static int updates, stops, resumeChecks;
            static java.util.function.Consumer<android.inputmethodservice.InputMethodService> refresh;
            static void watch(Object service, java.util.function.Consumer<android.inputmethodservice.InputMethodService> callback) {
                refresh = callback;
            }
            static void update(Object service) { updates++; }
            static void resumeIfNeeded(Object service) { resumeChecks++; }
            static void stop(Object service) { stops++; }
            public static void main(String[] args) {
                var service = new android.inputmethodservice.InputMethodService();
                var frame = new android.widget.FrameLayout();
                frame.height = 1000;
                service.decor.content = frame;
                LocalSuggestions.start(service);
                android.os.Handler.drain();
                assert updates == 1;
                refresh.accept(service);
                LocalSuggestions.changed(service, 0, 0, 1, 1);
                android.os.Handler.drain();
                var out = new android.inputmethodservice.InputMethodService.Insets();
                LocalSuggestions.insets(out);
                assert resumeChecks == 2;
                assert updates == 2 && frame.getChildCount() == 0;
                assert out.contentTopInsets == 500 && out.visibleTopInsets == 500;
                LocalSuggestions.clear(service);
                LocalSuggestions.insets(out);
                LocalSuggestions.changed(service, 1, 1, 2, 2);
                assert resumeChecks == 2;
                assert stops == 1 && frame.getChildCount() == 0;
                System.out.println("Image-only session keeps Samsung insets and never creates a candidate row");
            }
        }"""
    if mic:
        app[pkg + ".KeyboardMic"] = """class KeyboardMic {
            static int stops, created;
            static void open(Object s, Object v) { throw new AssertionError(); }
            static void stop(Object s) { stops++; }
            static android.view.View create(Object s) { created++; return new android.widget.ImageButton(); }
            static boolean shows(SamsungCandidates row) {
                int buttons = 0;
                for (int i = 0; i < row.getChildCount(); i++) {
                    if (row.getChildAt(i) instanceof android.widget.ImageButton) buttons++;
                    assert !(row.getChildAt(i) instanceof android.widget.Button) : "a word for marked text";
                }
                return buttons == 1;
            }
            static void settle() throws Exception {
                android.os.Handler.drain();
                var worker = LocalSuggestions.class.getDeclaredField("WORKER");
                worker.setAccessible(true);
                ((java.util.concurrent.ExecutorService) worker.get(null)).submit(() -> {}).get(20, java.util.concurrent.TimeUnit.SECONDS);
                android.os.Handler.drain();
            }
            public static void main(String[] args) throws Exception {
                try { check(args); } catch (Throwable failure) { failure.printStackTrace(); System.exit(1); }
                System.exit(0);
            }
            static void check(String[] args) throws Exception {
                boolean words = Boolean.parseBoolean(args[1]);
                var service = new android.inputmethodservice.InputMethodService();
                var frame = new android.widget.FrameLayout();
                frame.height = 1000;
                service.decor.content = frame;
                LocalSuggestions.start(service);
                settle();
                assert frame.getChildCount() == 1;
                SamsungCandidates row = (SamsungCandidates) frame.getChildAt(0);
                int removals = frame.removals;
                service.editor.text = "Tasta";
                for (int end : new int[]{5, 3, 4}) {
                    int before = stops, buttons = created;
                    LocalSuggestions.changed(service, 5, 5, 0, end);
                    assert shows(row) && row.getParent() == frame;
                    assert stops == before + 1 : "a changed selection must end a recording";
                    assert words || created == buttons : "keep the same button while the handles move";
                    settle();
                    assert shows(row) && frame.removals == removals;
                    var out = new android.inputmethodservice.InputMethodService.Insets();
                    LocalSuggestions.insets(out);
                    assert out.contentTopInsets == 452 && out.visibleTopInsets == 452;
                }
                LocalSuggestions.changed(service, 0, 4, 5, 5);
                settle();
                assert row.getParent() == frame;
                // No button in a password field, after a private paste or once the session has ended.
                service.info.inputType = 0x81;
                LocalSuggestions.changed(service, 5, 5, 0, 5);
                assert words ? frame.getChildCount() == 0 : !LocalSuggestions.current(row) && frame.getChildCount() == 0;
                service.info.inputType = 1;
                LocalSuggestions.start(service);
                settle();
                LocalSuggestions.beforePrivatePaste(service);
                LocalSuggestions.changed(service, 5, 5, 0, 5);
                settle();
                assert frame.getChildCount() == 0;
                LocalSuggestions.clear(service);
                LocalSuggestions.changed(service, 5, 5, 0, 5);
                assert frame.getChildCount() == 0;
                System.out.println("Microphone stays available for marked text" + (words ? " beside the words" : " on its own"));
            }
        }"""
    files = [extension / (name + ".java") for name in ("SamsungCandidates", "CompletionWords", "PersonalWords", "WordWindow")]
    for name, body in app.items():
        package, _, cls = name.rpartition(".")
        file = Path(work, cls + ".java")
        file.write_text(f"package {package}; public {body}")
        files.append(file)
    local = Path(work, "LocalSuggestions.java")
    code = (extension / local.name).read_text()
    if images_only:
        local.write_text(code.replace("useImages() { return false;", "useImages() { return true;"))
    elif mic:
        code = code.replace("useMic() { return false;", "useMic() { return true;")
        if words:
            code = code.replace("useWords() { return false;", "useWords() { return true;")
        local.write_text(code)
    else:
        local.write_text(code.replace("useWords() { return false;", "useWords() { return true;")
                         .replace("useAuto() { return false;", "useAuto() { return " + str(auto).lower() + ";"))
        files.append(Path(__file__).with_name("SessionChecks.java"))
    subprocess.run(["javac", "-classpath", sdk, "-d", work, local, *files], check=True)
    test = "ClipboardImages" if images_only else "KeyboardMic" if mic else "SessionChecks"
    subprocess.run(["java", "-ea", "-cp", os.pathsep.join([work, sdk]), pkg + "." + test, str(auto), str(words)], check=True)


if "ANDROID_JAR" in os.environ:
    for auto in (False, True):
        with TemporaryDirectory() as work:
            session_test(work, os.environ["ANDROID_JAR"], auto)
    with TemporaryDirectory() as work:
        session_test(work, os.environ["ANDROID_JAR"], False, images_only=True)
    for words in (False, True):
        with TemporaryDirectory() as work:
            session_test(work, os.environ["ANDROID_JAR"], False, mic=True, words=words)
