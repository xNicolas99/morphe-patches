package org.ungoogled.honorweather;

import android.content.Context;

/** Stands for the module's class of this name, which needs classes of the app. */
final class Weather {
    static Context context() {
        return MagicSettings.application();
    }

    static String noticeText(Context context) {
        return "";
    }
}
