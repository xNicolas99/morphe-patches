package org.ungoogled.samsungmessages;

import android.app.Application;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.telephony.SmsManager;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

/** A message Android refuses to send must read as failed, not stay "sending". */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE, shadows = SendRefusedTest.Refusing.class)
public class SendRefusedTest {
    @Test
    public void theAppIsTold() {
        Application app = RuntimeEnvironment.getApplication();
        List<Integer> answers = new ArrayList<>();
        app.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                answers.add(getResultCode());
            }
        }, new IntentFilter("sent"), Context.RECEIVER_NOT_EXPORTED);
        PendingIntent sent = PendingIntent.getBroadcast(app, 1, new Intent("sent").setPackage(app.getPackageName()), PendingIntent.FLAG_IMMUTABLE);
        SmsManager sms = app.getSystemService(SmsManager.class);
        Telephony.sendMultipartTextMessage(sms, "0", null, new ArrayList<>(Arrays.asList("a", "b")),
                new ArrayList<>(Arrays.asList(sent, null)), null);
        Telephony.sendMultimediaMessage(sms, app, Uri.EMPTY, null, new Bundle(), sent);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(Arrays.asList(SmsManager.RESULT_ERROR_GENERIC_FAILURE, SmsManager.RESULT_ERROR_GENERIC_FAILURE), answers);
    }

    @Implements(SmsManager.class)
    public static class Refusing {
        @Implementation
        public void sendMultipartTextMessage(String to, String from, ArrayList<String> parts, ArrayList<PendingIntent> sent,
                                             ArrayList<PendingIntent> delivered) {
            throw new SecurityException("synthetic");
        }

        @Implementation
        public void sendMultimediaMessage(Context context, Uri uri, String location, Bundle config, PendingIntent sent) {
            throw new SecurityException("synthetic");
        }
    }
}
