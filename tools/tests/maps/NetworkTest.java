package org.ungoogled.ui;

import static org.junit.Assert.*;

import android.content.Context;
import android.os.Looper;

import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowToast;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/** The extension's own requests: the proxy, the camera downloads and the way around Flock cameras. Local servers only. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class NetworkTest {
    /** A route north, 0.01 degrees long, with room for one camera on it. */
    private static final double[] ROUTE = {50.10, 8.10, 50.105, 8.10, 50.11, 8.10};
    private static final String NO_CAMERAS = "{\"elements\": []}";
    private static final String ONE_CAMERA = "{\"elements\": [{\"id\": 1, \"geometry\": {\"coordinates\": [8.10, 50.105]}, "
            + "\"tags\": {\"m\": \"Flock Safety\"}}]}";

    private Context c;
    /** One for all tests: the classes under test take its address once. */
    private static ServerSocket server;
    private static final List<String> asked = new CopyOnWriteArrayList<>();
    private static volatile int overpassCode, brouterCode;
    private static volatile String overpass;

    @BeforeClass public static void listen() throws Exception {
        server = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        Thread t = new Thread(() -> {
            while (!server.isClosed()) {
                try (Socket s = server.accept()) {
                    answer(s);
                } catch (Exception ignored) {}      // the next one is still answered
            }
        }, "test server");
        t.setDaemon(true);
        t.start();
        String here = "http://127.0.0.1:" + server.getLocalPort();
        System.setProperty("test.overpass", here + "/overpass");
        System.setProperty("test.brouter", here + "/brouter");
    }

    /** By hand: BRouter's addresses hold a bare "|", which the JDK's own server refuses. */
    private static void answer(Socket s) throws IOException {
        BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1));
        String uri = in.readLine().split(" ")[1];
        int length = 0;
        for (String h; !(h = in.readLine()).isEmpty(); ) {
            if (h.toLowerCase(Locale.ROOT).startsWith("content-length:")) length = Integer.parseInt(h.substring(15).trim());
        }
        while (length-- > 0) in.read();
        asked.add(uri);
        boolean camera = uri.contains("overpass");
        byte[] body = (camera ? overpass : "no answer").getBytes(StandardCharsets.UTF_8);
        OutputStream out = s.getOutputStream();
        out.write(("HTTP/1.1 " + (camera ? overpassCode : brouterCode) + " Test\r\nContent-Length: " + body.length
                + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
        out.write(body);
        out.flush();
    }

    @AfterClass public static void close() throws IOException {
        server.close();
    }

    @Before public void start() {
        c = RuntimeEnvironment.getApplication();
        asked.clear();
        overpassCode = brouterCode = 200;
        overpass = NO_CAMERAS;
        Shapes.setProxyParts(c, false, "", 0);
        c.getSharedPreferences(Shapes.PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(SpeedCameras.KEY_FLOCK, true).putBoolean(SpeedCameras.KEY_FLOCK_AVOID, true).commit();
        SpeedCameras.refresh(c);
    }

    @After public void stop() {
        for (String p : new String[]{"http.proxyHost", "http.proxyPort", "https.proxyHost", "https.proxyPort"}) System.clearProperty(p);
    }

    private static Object field(Class<?> of, Object on, String name) throws Exception {
        Field f = of.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(on);
    }

    private String post() throws Exception {
        Method post = SpeedCameras.class.getDeclaredMethod("post", String.class, String.class, int.class);
        post.setAccessible(true);
        try {
            return (String) post.invoke(null, System.getProperty("test.overpass"), "q", 5000);
        } catch (InvocationTargetException e) {
            throw (Exception) e.getCause();
        }
    }

    // ---- proxy ---------------------------------------------------------------------------------

    @Test public void withoutAProxyTheServerIsAskedDirectly() throws Exception {
        assertEquals(NO_CAMERAS, post());
        assertEquals("/overpass", asked.get(0));
    }

    @Test public void aProxyThatIsOnButNotSetUpStopsTheRequest() throws Exception {
        Shapes.setProxyParts(c, true, "", 0);
        try {
            post();
            fail("went out without the proxy");
        } catch (IOException expected) {}
        assertTrue(asked.isEmpty());
    }

    @Test public void aProxyThatIsDownStopsTheRequest() throws Exception {
        int closed;
        try (ServerSocket s = new ServerSocket(0)) { closed = s.getLocalPort(); }
        Shapes.setProxyParts(c, true, "127.0.0.1", closed);
        try {
            post();
            fail("went out without the proxy");
        } catch (IOException expected) {}
        assertTrue(asked.isEmpty());
    }

    @Test public void theProxyGetsTheRequest() throws Exception {
        Shapes.setProxyParts(c, true, "127.0.0.1", server.getLocalPort());
        post();
        assertTrue(asked.get(0), asked.get(0).startsWith("http://127.0.0.1:"));   // the whole URL: asked as a proxy
    }

    // ---- avoiding Flock cameras --------------------------------------------------------------------

    /** Plans [ROUTE], moved to squares of its own ([east] whole degrees on), and gives back the note shown. */
    private String plan(int east) throws Exception {
        double[] route = ROUTE.clone();
        for (int i = 1; i < route.length; i += 2) route[i] += east;
        overpass = overpass.replace("8.10", String.valueOf(8.10 + east));
        Object layer = field(SpeedCameras.class, null, "FLOCKS");
        Field retryAt = layer.getClass().getDeclaredField("retryAt");
        retryAt.setAccessible(true);
        retryAt.setLong(layer, 0);
        java.util.Arrays.fill((long[]) field(SpeedCameras.class, null, "SERVER_RESTING"), 0);
        for (Field f : Steer.class.getDeclaredFields()) {
            if (!f.getName().equals("brouterRestsUntil")) continue;
            f.setAccessible(true);
            f.setLong(null, 0);
        }
        ShadowToast.reset();
        Method plan = Steer.class.getDeclaredMethod("plan", double[].class);
        plan.setAccessible(true);
        plan.invoke(null, (Object) route);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        String said = ShadowToast.getTextOfLatestToast();
        return said == null ? "" : said;
    }

    private int declined() throws Exception {
        return ((Set<?>) field(Steer.class, null, "declined")).size();
    }

    @Test public void aRouteWithoutCamerasIsCalledThat() throws Exception {
        assertTrue(plan(1).contains("No Flock cameras on this route"));
    }

    @Test public void camerasThatCouldNotBeLoadedAreNotNone() throws Exception {
        overpassCode = 504;
        String said = plan(2);
        assertFalse(said, said.contains("No Flock cameras"));
        assertTrue(said, said.contains("Couldn't check"));
        overpassCode = 200;
        assertTrue(plan(2).contains("No Flock cameras on this route"));
    }

    @Test public void aRouterThatDoesNotAnswerIsNotNoWayAround() throws Exception {
        overpass = ONE_CAMERA;
        brouterCode = 503;
        int before = declined();
        String said = plan(3);
        assertTrue(asked.toString(), asked.get(asked.size() - 1).startsWith("/brouter"));
        assertTrue(said, said.contains("1 Flock camera"));
        assertFalse(said, said.contains("no way around"));
        assertEquals("not given up on", before, declined());
    }

    @Test public void aRouterThatFindsNoWayIsBelieved() throws Exception {
        overpass = ONE_CAMERA;
        brouterCode = 400;
        int before = declined();
        assertTrue(plan(4).contains("no way around"));
        assertEquals(before + 1, declined());
    }
}
