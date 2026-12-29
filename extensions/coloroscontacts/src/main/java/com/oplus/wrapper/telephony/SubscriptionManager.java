package com.oplus.wrapper.telephony;

/** Generated stand-in (.github/scripts/coloros-standins): names and signatures OnePlus Contacts uses, answering "absent" off ColorOS (no OPPO code). */
public class SubscriptionManager {
    public static int[] getSubId(int p0) {
        try { if (android.os.Build.VERSION.SDK_INT >= 34) { int s = android.telephony.SubscriptionManager.getSubscriptionId(p0); return s == android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID ? null : new int[] { s }; } android.content.Context c = (android.content.Context) Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null); int[] ids = c.getSystemService(android.telephony.SubscriptionManager.class).getSubscriptionIds(p0); return ids == null || ids.length == 0 ? null : ids; } catch (ReflectiveOperationException | RuntimeException e) { return null; }
    }
}
