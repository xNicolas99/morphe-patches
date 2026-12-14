"""JVM-only candidate host test. The actual APK resource ID is checked by Build594075400.java."""
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory

pkg = "org.ungoogled.samsungkeyboard"
samsung = "com.samsung.android.honeyboard.textboard.candidate.view"
extension = Path(__file__).resolve().parents[3] / "extensions/samsungkeyboard/src/main/java" / pkg.replace(".", "/")
stubs = {
    "android.view.Gravity": "class Gravity { public static final int CENTER_VERTICAL=1; }",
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
            public int visibility, width=320;
            public float density=1;
            public ViewGroup parent;
            public View holder;
            public ViewTreeObserver observer=new ViewTreeObserver();
            public ViewTreeObserver getViewTreeObserver() { return observer; }
            public View findViewById(int id) { return id==42 ? holder : null; }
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
            public int getChildCount() { return children.size(); }
            public View getChildAt(int i) { return children.get(i); }
            public void addView(View v, Object params) { assert v.parent==null; children.add(v); v.parent=this; }
            public void removeView(View v) { assert children.remove(v); v.parent=null; }
            public void removeAllViews() { while (!children.isEmpty()) removeView(children.get(0)); }
        }""",
    "android.widget.LinearLayout": """
        class LinearLayout extends android.view.ViewGroup { public LinearLayout(Object context) {} }""",
    "android.widget.FrameLayout": """
        class FrameLayout extends android.view.ViewGroup {
            public static class LayoutParams { public LayoutParams(int w,int h,int g) {} }
        }""",
    samsung + ".CandidateTableLayout": "class CandidateTableLayout extends android.widget.FrameLayout {}",
    "android.inputmethodservice.InputMethodService": """
        class InputMethodService {
            public android.view.View decor=new android.view.View();
            public android.view.ViewGroup androidRow=new android.view.ViewGroup();
            public Runnable posted;
            public boolean showing;
            public boolean isInputViewShown() { return true; }
            public InputMethodService getWindow() { return this; }
            public android.view.View getDecorView() { return decor; }
            public void setCandidatesViewShown(boolean show) { showing=show; }
            public void setCandidatesView(android.view.View v) { androidRow.addView(v,null); }
            public java.util.concurrent.Executor getMainExecutor() { return r -> posted=r; }
        }""",
    pkg + ".LocalSuggestions": """
        class LocalSuggestions {
            static boolean current(SamsungCandidates row) { return true; }
            public static void main(String[] args) {
                var service=new android.inputmethodservice.InputMethodService();
                var row=new SamsungCandidates(service);
                row.showRow();
                assert service.showing && row.parent==service.androidRow;
                var host=new com.samsung.android.honeyboard.textboard.candidate.view.CandidateTableLayout();
                var original=new android.view.ViewGroup();
                host.addView(original,null);
                host.addView(new android.view.ViewGroup(),null);
                service.decor.holder=host;
                host.width=70;
                row.showRow();
                assert service.showing && row.parent==service.androidRow;
                host.width=320;
                row.showRow();
                row.showRow();
                assert !service.showing && host.getChildCount()==3 && row.parent==host;
                original.addView(new android.view.View(),null);
                host.observer.listener.onGlobalLayout();
                assert !row.isShown();
                service.posted.run();
                assert service.showing && row.parent==service.androidRow && host.observer.listener==null;
                assert host.getChildCount()==2 && original.getChildCount()==1;
                original.setVisibility(8);
                row.showRow();
                assert row.parent==host;
                host.setVisibility(8);
                host.observer.listener.onGlobalLayout();
                row.hideRow();
                service.posted.run();
                assert !service.showing && host.getChildCount()==2 && host.observer.listener==null;
                assert original.getChildCount()==1 && original.getVisibility()==8;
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
