package org.ungoogled.samsungsystem;

import android.content.Context;
import android.content.ContextWrapper;

import java.lang.reflect.Field;

/** An app Context that reports another package name, as in a copy patched with "Change package name". */
public final class Renamed extends ContextWrapper {
    private final String name;

    public Renamed(Context base, String name) {
        super(base);
        this.name = name;
    }

    @Override public String getPackageName() {
        return name;
    }

    @Override public Context getApplicationContext() {
        return this;
    }

    /** Sets the static [field] of [owner] (an extension's cached app Context, a singleton). */
    public static void put(Class<?> owner, String field, Object value) throws Exception {
        Field f = owner.getDeclaredField(field);
        f.setAccessible(true);
        f.set(null, value);
    }
}
