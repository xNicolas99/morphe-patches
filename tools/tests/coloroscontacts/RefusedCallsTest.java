package org.ungoogled.coloroscontacts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;

import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.provider.Settings;
import android.telephony.TelephonyManager;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/** Calls Android refuses an ordinary app, or a device without mobile network. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE, shadows = {RefusedCallsTest.UnknownKey.class, RefusedCallsTest.Tablet.class})
public class RefusedCallsTest {
    @Implements(Settings.System.class)
    public static class UnknownKey {
        @Implementation
        protected static boolean putString(ContentResolver r, String name, String value) {
            throw new IllegalArgumentException("You cannot keep your settings in the secure settings.");
        }

        @Implementation
        protected static boolean putInt(ContentResolver r, String name, int value) {
            throw new IllegalArgumentException("You cannot keep your settings in the secure settings.");
        }
    }

    @Implements(TelephonyManager.class)
    public static class Tablet {
        @Implementation
        protected int getSubscriptionId() {
            throw new UnsupportedOperationException("no telephony");
        }
    }

    @Test
    public void aSettingAndroidDoesNotKnowIsRefusedQuietly() {
        ContentResolver r = RuntimeEnvironment.getApplication().getContentResolver();
        assertFalse(SettingsAccess.systemPutInt(r, "oplus_example", 1));
        assertFalse(SettingsAccess.systemPutString(r, "oplus_example", "x"));
    }

    @Test
    public void aTabletWithoutMobileNetworkHasNoSubscription() {
        TelephonyManager phone = RuntimeEnvironment.getApplication().getSystemService(TelephonyManager.class);
        assertEquals(android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID, Telephony.getSubscriptionId(phone));
    }

    /** The template with "Remove telemetry" on (see run.sh): Android gets the connection, but no service to start. */
    @Test
    public void aDroppedStatisticsBindStillRegistersTheConnection() {
        Intent[] bound = new Intent[1];
        ServiceConnection[] with = new ServiceConnection[1];
        Context context = new ContextWrapper(RuntimeEnvironment.getApplication()) {
            @Override
            public boolean bindService(Intent service, ServiceConnection connection, int flags) {
                bound[0] = service;
                with[0] = connection;
                return false;
            }
        };
        ServiceConnection connection = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder service) {
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
            }
        };
        assertFalse(quiet.ColorOS.bindService(context, new Intent("track").setPackage("com.nearme.statistics.rom"), connection, 1));
        assertSame(connection, with[0]);
        assertEquals(context.getPackageName(), bound[0].getComponent().getPackageName());
        Intent other = new Intent("other").setPackage("com.example.other");
        quiet.ColorOS.bindService(context, other, connection, 1);
        assertSame(other, bound[0]);
        assertNotEquals(null, with[0]);
    }
}
