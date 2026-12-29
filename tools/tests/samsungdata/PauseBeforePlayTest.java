package com.samsung.android.media;

import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Looper;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowMediaPlayer;
import org.robolectric.shadows.util.DataSource;

import java.lang.reflect.Field;

import static org.junit.Assert.*;

/** Pausing a video that has not played yet put Android's player into its error state. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE, shadows = PauseBeforePlayTest.Counting.class)
public class PauseBeforePlayTest {
    @Test
    public void aPreparedVideoCanBePausedAndThenPlayed() throws Exception {
        Uri uri = Uri.parse("content://synthetic/video");
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(RuntimeEnvironment.getApplication(), uri),
                new ShadowMediaPlayer.MediaInfo(60_000, 0));
        SemMediaPlayer player = new SemMediaPlayer();
        player.init(RuntimeEnvironment.getApplication(), uri);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        Field f = SemMediaPlayer.class.getDeclaredField("player");
        f.setAccessible(true);
        ShadowMediaPlayer shadow = Shadows.shadowOf((MediaPlayer) f.get(player));
        assertEquals(ShadowMediaPlayer.State.PREPARED, shadow.getState());
        player.pause();
        assertEquals("not passed on", 0, Counting.pauses);
        assertEquals(ShadowMediaPlayer.State.PREPARED, shadow.getState());
        player.start();
        assertEquals(ShadowMediaPlayer.State.STARTED, shadow.getState());
        player.pause();
        assertEquals(ShadowMediaPlayer.State.PAUSED, shadow.getState());
        assertEquals(1, Counting.pauses);
    }

    /** Robolectric's player takes a pause in any state. */
    @Implements(MediaPlayer.class)
    public static class Counting extends ShadowMediaPlayer {
        static int pauses;

        @Implementation
        @Override
        protected void _pause() {
            pauses++;
            super._pause();
        }
    }
}
