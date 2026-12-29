package org.ungoogled.coloroscontacts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Looper;
import android.os.Process;
import android.os.storage.StorageManager;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.StorageVolumeBuilder;
import org.ungoogled.colorosclock.Consent;
import org.ungoogled.colorosdocuments.Documents;
import org.ungoogled.colorosnotes.LockActivity;

/** Small parts of the other ColorOS ports: Clock's question, Notes' lock and Documents' "Open folder". */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE, shadows = OtherAppsTest.Prompts.class)
public class OtherAppsTest {
    /** Android's screen-lock prompt: who asked, and whether it was taken back. */
    @Implements(BiometricPrompt.class)
    public static class Prompts {
        static final List<BiometricPrompt.AuthenticationCallback> asked = new ArrayList<>();
        static final List<CancellationSignal> signals = new ArrayList<>();

        @Implementation
        protected void authenticate(CancellationSignal cancel, Executor executor, BiometricPrompt.AuthenticationCallback callback) {
            asked.add(callback);
            signals.add(cancel);
        }
    }

    @Test
    public void clockAsksAgainAfterARotation() {
        ActivityController<Activity> first = Robolectric.buildActivity(Activity.class).setup();
        Consent.ask(first.get());
        AlertDialog question = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(question);
        Consent.ask(first.get());
        assertSame("asked twice", question, ShadowAlertDialog.getLatestAlertDialog());
        first.pause().stop().destroy();
        Activity second = Robolectric.buildActivity(Activity.class).setup().get();
        Consent.ask(second);
        AlertDialog again = ShadowAlertDialog.getLatestAlertDialog();
        assertNotSame("not asked again", question, again);
        again.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        Consent.ask(second);
        assertSame("asked after an answer", again, ShadowAlertDialog.getLatestAlertDialog());
    }

    @Test
    public void notesLockAsksAgainWhenMadeAgain() {
        Prompts.asked.clear();
        Prompts.signals.clear();
        Shadows.shadowOf(RuntimeEnvironment.getApplication().getSystemService(KeyguardManager.class)).setIsDeviceSecure(true);
        ActivityController<LockActivity> first = Robolectric.buildActivity(LockActivity.class).setup();
        assertEquals(1, Prompts.asked.size());
        Bundle saved = new Bundle();
        first.pause().stop().saveInstanceState(saved).destroy();
        ActivityController<LockActivity> second = Robolectric.buildActivity(LockActivity.class).create(saved).start().resume();
        assertEquals("no prompt", 2, Prompts.asked.size());
        assertTrue(Prompts.signals.get(0).isCanceled());
        assertFalse(Prompts.signals.get(1).isCanceled());
        Prompts.asked.get(0).onAuthenticationError(5, "cancelled");
        assertFalse(second.get().isFinishing());
        Prompts.asked.get(1).onAuthenticationSucceeded(null);
        assertTrue(second.get().isFinishing());
        assertEquals(Activity.RESULT_OK, Shadows.shadowOf(second.get()).getResultCode());
    }

    @Test
    public void notesLockKeepsWaitingForANewScreenLock() {
        Prompts.asked.clear();
        Shadows.shadowOf(RuntimeEnvironment.getApplication().getSystemService(KeyguardManager.class)).setIsDeviceSecure(false);
        ActivityController<LockActivity> first = Robolectric.buildActivity(LockActivity.class).setup();
        assertNotNull(Shadows.shadowOf(first.get()).getNextStartedActivity());
        Bundle saved = new Bundle();
        first.pause().stop().saveInstanceState(saved).destroy();
        LockActivity second = Robolectric.buildActivity(LockActivity.class).create(saved).start().resume().get();
        assertNull("the page was opened twice", Shadows.shadowOf(second).getNextStartedActivity());
        assertFalse(second.isFinishing());
    }

    @Test
    public void documentsOpensAFolderOnTheCard() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        File card = new File(context.getCacheDir(), "card");
        assertTrue(card.mkdirs());
        Shadows.shadowOf(context.getSystemService(StorageManager.class)).addStorageVolume(
                new StorageVolumeBuilder("card", card, "SD card", Process.myUserHandle(), "mounted").setIsPrimary(false).setFsUuid("1234-ABCD").build());
        ComponentName files = new ComponentName("com.example.files", "com.example.files.Files");
        Shadows.shadowOf(context.getPackageManager()).addActivityIfNotPresent(files);
        IntentFilter filter = new IntentFilter(Intent.ACTION_VIEW);
        filter.addCategory(Intent.CATEGORY_DEFAULT);
        filter.addDataScheme("content");
        filter.addDataType("vnd.android.document/directory");
        Shadows.shadowOf(context.getPackageManager()).addIntentFilterForActivity(files, filter);
        Intent stock = new Intent("oplus.example.OPEN_FOLDER").putExtra("CurrentDir", new File(card, "Scans/2026").getPath());
        assertEquals("content://com.android.externalstorage.documents/document/1234-ABCD%3AScans%2F2026",
                String.valueOf(Documents.folderIntent(stock).getData()));
        Intent elsewhere = new Intent("oplus.example.OPEN_FOLDER").putExtra("CurrentDir", "/data/example");
        assertSame(elsewhere, Documents.folderIntent(elsewhere));
    }
}
