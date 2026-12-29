import android.app.SemStatusBarManager;
import android.os.storage.StorageVolume;
import android.widget.RemoteViews;
import org.ungoogled.samsungkeyboard.SystemAccess;
import org.ungoogled.samsunglauncher.OneUi;

public final class FrameworkAdaptersCheck {
    public int count;
    public boolean register(Runnable listener) { listener.run(); return true; }
    public void fail() { throw new IllegalArgumentException("inside method"); }

    private static void launcher() {
        var instance = new FrameworkAdaptersCheck();
        String owner = "LFrameworkAdaptersCheck;->";
        String method = owner + "register(Ljava/lang/Runnable;)Z";
        assert Boolean.FALSE.equals(OneUi.call(instance, method, new Object[]{new Object()}));
        assert instance.count == 0;
        assert Boolean.TRUE.equals(OneUi.call(instance, method, new Object[]{(Runnable) () -> instance.count++}));
        OneUi.set(instance, owner + "count:I", "wrong type");
        assert OneUi.get(new Object(), owner + "count:I").equals(0);
        assert OneUi.get(instance, owner + "count:I").equals(1);
        try {
            OneUi.call(instance, owner + "fail()V", new Object[0]);
            throw new AssertionError("A real exception from the target was swallowed");
        } catch (IllegalArgumentException expected) {
            assert "inside method".equals(expected.getMessage());
        }
    }

    private static final class Bar extends SemStatusBarManager {
        boolean denied;
        int seen;
        private void record(int mask) {
            seen |= mask;
            if (denied) throw new SecurityException("permission denied");
        }
        @Override public void collapsePanels() { record(1); }
        @Override public void disable(int flags) { assert flags == 23; record(2); }
        @Override public boolean isPanelExpanded() { record(4); return true; }
        @Override public void setNavigationBarShortcut(String name, RemoteViews v, int a, int b) {
            assert "settings".equals(name) && v == null && a == 5 && b == 7;
            record(8);
        }
    }

    private static void keyboard() {
        for (boolean denied : new boolean[]{true, false}) {
            Bar bar = new Bar();
            bar.denied = denied;
            SystemAccess.semStatusBarManagerCollapsePanels(bar);
            SystemAccess.semStatusBarManagerDisable(bar, 23);
            assert SystemAccess.semStatusBarManagerIsPanelExpanded(bar) == !denied;
            SystemAccess.semStatusBarManagerSetNavigationBarShortcut(bar, "settings", null, 5, 7);
            assert bar.seen == 15;
        }
    }

    private static void storage() {
        StorageVolume volume = new StorageVolume();
        String[] paths = {"/storage/public", "/storage/legacy", "/storage/legacy-string", ""};
        for (int i = 0; i <= paths.length; i++) {
            volume.mode = i;
            StorageVolume v = i == paths.length ? null : volume;
            String expected = v == null ? "" : paths[i];
            assert expected.equals(com.color.inner.os.storage.StorageVolumeWrapper.getPath(v));
            assert expected.equals(com.oplus.inner.os.storage.StorageVolumeWrapper.getPath(v));
        }
    }

    public static void main(String[] args) {
        launcher();
        keyboard();
        storage();
    }
}
