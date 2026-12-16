package android.app;

public class Application extends android.content.Context {
    public static String getProcessName() { return System.getProperty("test.process"); }
}
