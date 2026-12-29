package org.ungoogled.waze;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.location.LocationManager;
import android.os.Looper;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Collections;
import java.util.List;

/** The camera alerts' start and the average speed zone bar. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class DriveTest {
    /** Stands in for Waze's SegmentInsightUpdate and its parts: within one average speed zone. */
    public static final class Zone {
        private final int remaining;
        Zone(int remaining) { this.remaining = remaining; }
        public List<Zone> getInfoList() { return Collections.singletonList(this); }
        public Zone getId() { return this; }
        public int getSegmentTypeValue() { return 7; }
        public int getPositionRelativeToSegmentValue() { return 1; }
        public int getRemainingDistanceMeters() { return remaining; }
    }

    /** Stands in for Waze's AverageSpeedCameraZoneUpdate. */
    public static final class OldZone {
        private final int percent, left;
        OldZone(int percent, int left) { this.percent = percent; this.left = left; }
        public int getPercent() { return percent; }
        public int getLeftDistance() { return left; }
    }

    private Application app;

    @Before public void init() {
        app = RuntimeEnvironment.getApplication();
        for (String f : new String[] {"flockCameras", "speedCameras", "zoneBar"}) Customization.feature(f);
        Customization.init(app);
        Customization.setForTest("zoneBar", true);
    }

    @After public void done() {
        ZoneBar.switched(false);
        ZoneBar.virtualNow = -1;
    }

    private int listeners() {
        shadowOf(Looper.getMainLooper()).idle();
        LocationManager lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
        return shadowOf(lm).getLocationUpdateListeners(LocationManager.PASSIVE_PROVIDER).size();
    }

    @Test public void camerasListenOnceTheLocationPermissionIsGiven() {
        app.getSharedPreferences("x", 0);
        Customization.setForTest("speedCameras", true);
        Customization.setForTest("flockCameras", true);
        assertEquals(0, listeners());

        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
        Robolectric.buildActivity(Activity.class).setup();
        assertEquals(2, listeners());
        Robolectric.buildActivity(Activity.class).setup();
        assertEquals("listens twice", 2, listeners());

        Customization.setForTest("speedCameras", false);
        Customization.setForTest("flockCameras", false);
        assertEquals(0, listeners());
        Robolectric.buildActivity(Activity.class).setup();
        assertEquals("switched off", 0, listeners());
    }

    private static void at(long seconds, Object update) {
        ZoneBar.virtualNow = seconds * 1000;
        if (update instanceof Zone) ZoneBar.insights(update);
        else ZoneBar.legacy(update);
    }

    @Test public void adjoiningZoneStartsItsOwnAverage() {
        at(0, new Zone(1000));
        at(50, new Zone(5));                        // about 20 m/s
        at(51, new Zone(3000));                     // the next zone, with no word in between
        at(101, new Zone(2000));                    // 1000 m in 50 s
        assertEquals(20 * 3.6f, ZoneBar.average(), 0.1f);
    }

    @Test public void roughPositionKeepsTheZone() {
        at(0, new Zone(1000));
        at(10, new Zone(800));
        at(11, new Zone(840));
        at(50, new Zone(0));
        assertEquals(20 * 3.6f, ZoneBar.average(), 0.1f);
    }

    @Test public void adjoiningZoneOnTheOlderDisplay() {
        at(0, new OldZone(0, 1000));
        at(50, new OldZone(100, 0));
        at(51, new OldZone(0, 3000));
        at(151, new OldZone(50, 1500));
        assertEquals(15 * 3.6f, ZoneBar.average(), 0.1f);
    }
}
