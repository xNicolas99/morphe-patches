package org.ungoogled.alltrails;

import static org.junit.Assert.*;

import android.location.Location;
import android.os.SystemClock;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSystemClock;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.Collections;

/** The stats Better tracking writes. Places are made up: a walk straight north. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class BetterTrackingTest {
    /** Stands in for AllTrails' LineTimedGeoStats. */
    private static final class Line implements BetterTracking.Stats {
        double distance, average;
        long moving, gain, gainLegacy, loss, min, max;
        @Override public double getDistanceTotal() { return distance; }
        @Override public void setDistanceTotal(double v) { distance = v; }
        @Override public long getTimeMoving() { return moving; }
        @Override public void setTimeMoving(long v) { moving = v; }
        @Override public long getElevationGain() { return gain; }
        @Override public void setElevationGain(long v) { gain = v; }
        @Override public long getElevationGainLegacy() { return gainLegacy; }
        @Override public void setElevationGainLegacy(long v) { gainLegacy = v; }
        @Override public long getElevationLoss() { return loss; }
        @Override public void setElevationLoss(long v) { loss = v; }
        @Override public long getElevationMin() { return min; }
        @Override public void setElevationMin(long v) { min = v; }
        @Override public long getElevationMax() { return max; }
        @Override public void setElevationMax(long v) { max = v; }
        @Override public double getSpeedAverage() { return average; }
        @Override public void setSpeedAverage(double v) { average = v; }
    }

    private double metres;

    /** A new process: every static as the class was loaded, the switch on. */
    @Before public void restart() throws Exception {
        BetterTracking.newSegment();
        for (Field f : BetterTracking.class.getDeclaredFields()) {
            f.setAccessible(true);
            if (f.getName().equals("started")) f.set(null, false);
            if (f.getName().equals("enabled") || f.getName().equals("active")) f.set(null, true);
        }
        metres = 0;
    }

    /** [seconds] later and [moved] metres on, a fix at [speed] m/s. */
    private void fix(long seconds, double moved, float speed) {
        ShadowSystemClock.advanceBy(Duration.ofSeconds(seconds));
        metres += moved;
        Location l = new Location("gps");
        l.setLatitude(1 + metres / 110_574);
        l.setLongitude(2);
        l.setAccuracy(5);
        l.setSpeed(speed);
        l.setTime(1_700_000_000_000L + SystemClock.elapsedRealtime());
        l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        BetterTracking.record(Collections.emptyList(), l);
    }

    private static Line line(double distance, long moving) {
        Line out = new Line();
        out.distance = distance;
        out.moving = moving;
        return out;
    }

    @Test public void segmentResumedAfterARestartKeepsItsStats() {
        Line segment = line(5000, 3600), track = line(8000, 6000);
        fix(1, 0, 1.4f);
        fix(10, 14, 1.4f);
        BetterTracking.applyStats(segment, track);
        assertEquals(5000, segment.distance, 0);
        assertEquals(3600, segment.moving);
        assertEquals(8000, track.distance, 0);
        assertEquals(6000, track.moving);

        // The next segment is Better tracking's again.
        BetterTracking.newSegment();
        Line next = new Line();
        fix(1, 0, 1.4f);
        fix(10, 14, 1.4f);
        BetterTracking.applyStats(next, track);
        assertEquals(14, next.distance, 0.5);
        assertEquals(10, next.moving);
        assertEquals(8014, track.distance, 0.5);
        BetterTracking.applyStats(segment, track);
        assertEquals("the earlier segment", 5000, segment.distance, 0);
    }

    @Test public void aBreakWithoutGpsIsNotMovingTime() {
        BetterTracking.newSegment();
        Line segment = new Line();
        fix(1, 0, 1.4f);
        fix(10, 14, 1.4f);
        fix(30 * 60, 14, 1.4f);                 // half an hour in a hut, then 14 m further on
        BetterTracking.applyStats(segment, segment);
        assertEquals(20, segment.moving);
    }

    @Test public void walkingThroughAGapStillCounts() {
        BetterTracking.newSegment();
        Line segment = new Line();
        fix(1, 0, 1.4f);
        fix(10, 14, 1.4f);
        fix(600, 840, 1.4f);
        BetterTracking.applyStats(segment, segment);
        assertEquals(610, segment.moving, 5);
        assertEquals(854, segment.distance, 5);
    }
}
