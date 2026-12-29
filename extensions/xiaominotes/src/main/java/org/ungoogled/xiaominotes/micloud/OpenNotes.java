package org.ungoogled.xiaominotes.micloud;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Whether another screen of Notes than its list is in front, which may be a note being edited: its editor keeps the
 * text it opened and saves the whole note later, so sync leaves notes it would replace for the next run meanwhile.
 */
final class OpenNotes implements Application.ActivityLifecycleCallbacks {
    private static final Set<Activity> STARTED = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static volatile Class<?> list;

    private OpenNotes() {
    }

    /** Called with the note list, the first screen that can start a sync. */
    static synchronized void watch(Activity noteList) {
        if (list != null) return;
        list = noteList.getClass();
        noteList.getApplication().registerActivityLifecycleCallbacks(new OpenNotes());
    }

    static boolean any() {
        return !STARTED.isEmpty();
    }

    @Override
    public void onActivityStarted(Activity activity) {
        if (activity.getClass() != list && !activity.getClass().getName().startsWith("org.ungoogled.")) STARTED.add(activity);
    }

    @Override
    public void onActivityStopped(Activity activity) {
        STARTED.remove(activity);
    }

    @Override
    public void onActivityCreated(Activity activity, Bundle state) {
    }

    @Override
    public void onActivityResumed(Activity activity) {
    }

    @Override
    public void onActivityPaused(Activity activity) {
    }

    @Override
    public void onActivitySaveInstanceState(Activity activity, Bundle state) {
    }

    @Override
    public void onActivityDestroyed(Activity activity) {
        STARTED.remove(activity);
    }
}
