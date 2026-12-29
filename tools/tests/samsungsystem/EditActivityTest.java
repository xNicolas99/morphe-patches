package org.ungoogled.samsungcapture;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class EditActivityTest {
    private static final byte[] PICTURE = {1, 2, 3, 4};
    private static final Uri IMAGE = Uri.parse("content://org.example.pictures/1");
    private final Application app = RuntimeEnvironment.getApplication();

    /** A picture from the network: nothing to read until [ready]. */
    private static InputStream slow(CountDownLatch ready) {
        return new ByteArrayInputStream(PICTURE) {
            @Override public synchronized int read(byte[] b, int off, int len) {
                try {
                    ready.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    return -1;
                }
                return super.read(b, off, len);
            }
        };
    }

    private void provide(InputStream in) {
        Shadows.shadowOf(app.getContentResolver()).registerInputStream(IMAGE, in);
    }

    private static ActivityController<EditActivity> activity() {
        return Robolectric.buildActivity(EditActivity.class, new Intent(Intent.ACTION_EDIT, IMAGE));
    }

    private Intent editor(EditActivity activity) throws InterruptedException {
        for (int i = 0; i < 200 && !activity.isFinishing(); i++) {
            Thread.sleep(10);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue(activity.isFinishing());
        return Shadows.shadowOf(app).getNextStartedActivity();
    }

    private static void opens(Intent editor) throws IOException {
        assertArrayEquals(PICTURE, Files.readAllBytes(new File(editor.getStringExtra("savepath")).toPath()));
    }

    @Test public void slowPictureDoesNotHoldTheScreen() throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        provide(slow(ready));
        EditActivity activity = activity().setup().get();
        assertFalse("copied on the main thread", activity.isFinishing());
        ready.countDown();
        opens(editor(activity));
    }

    @Test public void rotationWhileCopyingOpensTheEditorOnce() throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        provide(slow(ready));
        ActivityController<EditActivity> first = activity().setup();
        Bundle state = new Bundle();
        first.saveInstanceState(state).pause().stop().destroy();
        provide(new ByteArrayInputStream(PICTURE));
        EditActivity second = activity().setup(state).get();
        opens(editor(second));
        ready.countDown();
        Thread.sleep(200);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertNull(Shadows.shadowOf(app).getNextStartedActivity());
    }

    @Test public void unreadablePictureEnds() throws Exception {
        provide(new InputStream() {
            @Override public int read() throws IOException {
                throw new IOException("gone");
            }
        });
        assertNull(editor(activity().setup().get()));
        assertEquals(0, new File(app.getCacheDir(), "edit").list().length);
    }
}
