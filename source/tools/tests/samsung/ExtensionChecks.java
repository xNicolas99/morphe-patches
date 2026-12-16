package org.ungoogled.samsungcapture;

import android.app.ActivityThread;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.os.SystemClock;
import org.ungoogled.samsungclone.Siblings;

public class ExtensionChecks {
    public static void main(String[] args) {
        AudioRecord.Builder record = new AudioRecord.Builder();
        int playback = Audio.inputSource(12);
        try {
            Audio.setAudioSource(record, playback);
            throw new AssertionError("Playback without consent succeeded");
        } catch (UnsupportedOperationException expected) {
            assert record.source == -1 && !record.playback;
        }
        Projection.current = new MediaProjection();
        assert Audio.setAudioSource(record, playback) == record;
        assert record.playback && record.source == -1;
        AudioRecord.Builder mic = new AudioRecord.Builder();
        Audio.setAudioSource(mic, MediaRecorder.AudioSource.MIC);
        assert !mic.playback && mic.source == MediaRecorder.AudioSource.MIC;

        assert "stock".equals(Siblings.pick("stock", "clone", "test.sibling"));
        ActivityThread.app = new Context();
        PackageManager pm = ActivityThread.app.getPackageManager();
        pm.signature = PackageManager.SIGNATURE_MATCH;
        assert "clone".equals(Siblings.pick("stock", "clone", "test.sibling"));
        pm.signature = PackageManager.SIGNATURE_UNKNOWN_PACKAGE;
        assert "stock".equals(Siblings.pick("stock", "clone", "test.sibling"));
        pm.signature = PackageManager.SIGNATURE_MATCH;
        assert "stock".equals(Siblings.pick("stock", "clone", "test.sibling"));
        SystemClock.now += 15_000;
        assert "clone".equals(Siblings.pick("stock", "clone", "test.sibling"));
        pm.signature = PackageManager.SIGNATURE_NO_MATCH;
        assert "stock".equals(Siblings.pick("stock", "clone", "test.sibling"));
    }
}
