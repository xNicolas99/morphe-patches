package android.app;

public class AppComponentFactory {
    @SuppressWarnings("deprecation")
    public Application instantiateApplication(ClassLoader loader, String name)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        return loader.loadClass(name).asSubclass(Application.class).newInstance();
    }
}
