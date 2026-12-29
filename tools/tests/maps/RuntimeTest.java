package org.ungoogled.ui;

import static org.junit.Assert.*;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.location.Location;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import android.widget.FrameLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowChoreographer;
import org.robolectric.shadows.ShadowLocationManager;
import org.robolectric.shadows.ShadowService;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The timeline recorder, the popup watch and the navigation zoom, without Maps. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class RuntimeTest {
    private Application c;

    @Before public void start() {
        c = RuntimeEnvironment.getApplication();
        Shadows.shadowOf(c).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(15));    // else a frame callback posting itself never lets go
        ShadowChoreographer.setPaused(true);
    }

    /** What an earlier test left scheduled is gone with its looper. */
    @Before public void newPopupWatch() throws Exception {
        popupWatch().setBoolean(null, false);
        for (Field f : Shapes.PopupTicker.class.getDeclaredFields()) {
            if (!f.getName().equals("framePending")) continue;
            Field watch = Shapes.class.getDeclaredField("POPUPS");
            watch.setAccessible(true);
            f.setAccessible(true);
            f.setBoolean(watch.get(null), false);
        }
    }

    /** Whether the watch goes on. */
    private static Field popupWatch() throws Exception {
        Field started = Shapes.class.getDeclaredField("popupTickerStarted");
        started.setAccessible(true);
        return started;
    }

    // ---- timeline ------------------------------------------------------------------------------

    /** Android 10 calls these on every listener, and its interface has no bodies for them. */
    @Test public void recorderHasEveryMethodAndroid10Calls() throws Exception {
        TimelineService.class.getDeclaredMethod("onStatusChanged", String.class, int.class, Bundle.class);
        TimelineService.class.getDeclaredMethod("onProviderEnabled", String.class);
        TimelineService.class.getDeclaredMethod("onProviderDisabled", String.class);
    }

    @Test public void recordingStartedWithLocationOffRecordsOnceItIsOn() {
        LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        ShadowLocationManager shadow = Shadows.shadowOf(lm);
        shadow.setProviderEnabled(LocationManager.GPS_PROVIDER, false);
        shadow.setProviderEnabled(LocationManager.NETWORK_PROVIDER, false);
        ServiceController<TimelineService> service = Robolectric.buildService(TimelineService.class,
                new Intent(TimelineService.ACTION_START)).create().startCommand(0, 1);
        shadow.setProviderEnabled(LocationManager.GPS_PROVIDER, true);
        Location l = new Location(LocationManager.GPS_PROVIDER);
        l.setLatitude(1); l.setLongitude(2); l.setAccuracy(5); l.setTime(System.currentTimeMillis());
        l.setElapsedRealtimeNanos(android.os.SystemClock.elapsedRealtimeNanos());
        shadow.simulateLocation(l);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        try (TimelineService.Db db = new TimelineService.Db(c)) {
            assertEquals(1, db.all().size());
        }
        service.destroy();
    }

    /** Android refusing the foreground start: from the background, or without the location permission. */
    @Implements(Service.class)
    public static class RefusingService extends ShadowService {
        @Implementation protected void startForeground(int id, Notification n) { throw new SecurityException("test"); }
        @Implementation protected void startForeground(int id, Notification n, int type) { throw new SecurityException("test"); }
    }

    @Test @Config(shadows = RefusingService.class) public void aStartAndroidRefusesEndsTheRecorderQuietly() {
        TimelineService.setWanted(c, true);
        ServiceController<TimelineService> service = Robolectric.buildService(TimelineService.class,
                new Intent(TimelineService.ACTION_START)).create();
        assertEquals(Service.START_NOT_STICKY, service.get().onStartCommand(new Intent(TimelineService.ACTION_START), 0, 1));
        assertTrue(Shadows.shadowOf(service.get()).isStoppedBySelf());
        assertFalse(TimelineService.isRunning());
        assertTrue("still wanted: Maps resumes it when opened", TimelineService.wanted(c));
        service.destroy();
    }

    @Test public void aGapInTheRecordingIsNoMove() {
        List<TimelineService.Db.Point> fixes = new ArrayList<>();
        for (int i = 0; i < 4; i++) fixes.add(new TimelineService.Db.Point(i * 60_000L, 1 + i * 0.01, 2));
        for (int i = 0; i < 4; i++) fixes.add(new TimelineService.Db.Point(9_000_000L + i * 60_000L, 5 + i * 0.01, 2));
        List<long[]> two = Arrays.asList(new long[]{0, 180_000}, new long[]{9_000_000, 9_180_000});
        assertEquals(2, TimelineActivity.group(fixes, two, 9_180_000, false).size());
        assertEquals("one session, one move", 1, TimelineActivity.group(fixes.subList(0, 4), two.subList(0, 1), 180_000, false).size());
    }

    // ---- Black theme's popup watch -------------------------------------------------------------------

    @Test public void popupWatchEndsWithTheBlackTheme() throws Exception {
        Field started = popupWatch();
        Shapes.BLACK = true;
        Shapes.startPopupTicker();
        assertTrue(started.getBoolean(null));
        Shapes.BLACK = false;
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        assertFalse(started.getBoolean(null));
    }

    @Test public void popupWatchRestsWithoutWindows() throws Exception {
        Field started = popupWatch();
        Shapes.BLACK = true;
        Shapes.startPopupTicker();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(40));
        assertFalse(started.getBoolean(null));
        Shapes.BLACK = false;
    }

    /** The text is light on the first frame after the popup is there, once the window under it has drawn. */
    @Test public void popupTextIsLightAtOnce() {
        Shapes.BLACK = true;
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        Shapes.startPopupTicker();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10));
        TextView t = new TextView(a);
        t.setTextColor(0xFF000000);
        a.getWindow().getDecorView().getViewTreeObserver().dispatchOnPreDraw();
        new PopupWindow(t, 100, 100).showAtLocation(a.getWindow().getDecorView(), 0, 0, 0);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(32));
        assertEquals(0xFFE8EAED, t.getCurrentTextColor());
        Shapes.BLACK = false;
    }

    // ---- navigation zoom ---------------------------------------------------------------------------------

    /** Picture-in-picture takes the tiles away first; navigation ending there must still drop the zoom. */
    @Test public void zoomDoesNotOutliveNavigationThatEndsInPictureInPicture() {
        Shapes.navTiles = new FrameLayout(c);
        Shapes.navZoom = 11f;
        Shapes.NAV_CAM = new Object();
        Shapes.hideTiles();
        assertNotNull("kept while guidance runs", Shapes.navZoom);
        Shapes.navEnded();
        assertNull(Shapes.navZoom);
        assertNull(Shapes.NAV_CAM);
    }

    /** Maps' camera classes of another build: the zoom tiles would do nothing, so they are not offered. */
    @Test public void zoomTilesGoWhenMapsCameraIsNotTheKnownOne() {
        Shapes.NAV_ZOOM_BUTTONS = true;
        Shapes.NAV_CAM = new Object();
        Shapes.navZoomStep(1f);
        assertFalse(Shapes.NAV_ZOOM_BUTTONS);
        assertNull(Shapes.navZoom);
    }
}
