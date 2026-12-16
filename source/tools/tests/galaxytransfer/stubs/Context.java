package android.content;

public class Context {
    public java.io.File getNoBackupFilesDir() { return new java.io.File(System.getProperty("test.private")); }
    public <T> T getSystemService(Class<T> type) { return null; }
}
