package com.miui.notes.backup.modern;

import android.content.Context;

/** Room can return a handle before its database file exists. */
public final class RestoreHelper {
    public static final RestoreHelper INSTANCE = new RestoreHelper();

    public Context openRoomDb(Context context) {
        return new Handle(context);
    }

    public static final class Handle extends android.content.ContextWrapper {
        Handle(Context context) {
            super(context);
        }

        public Context getDb() {
            return getBaseContext();
        }
    }
}
