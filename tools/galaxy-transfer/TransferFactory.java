package org.ungoogled.honeyboardexport;

import android.app.AppComponentFactory;
import android.app.Application;

/** In this build AndroidX CoreComponentFactory is a pass-through. Keep the OEM
 * application in its original processes, but never initialize it in the launcher. */
public final class TransferFactory extends AppComponentFactory {
    static final String COPY = "org.ungoogled.galaxytest";
    static final String VERSION = "1.5";

    static boolean reportOnly(String process) {
        return (COPY + ":report").equals(process);
    }

    @Override public Application instantiateApplication(ClassLoader loader, String name)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        if (reportOnly(Application.getProcessName())) return new Application();
        return super.instantiateApplication(loader, name);
    }
}
