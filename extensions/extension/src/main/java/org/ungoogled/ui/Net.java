package org.ungoogled.ui;

import android.content.Context;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;

/**
 * The extension's own requests: OpenStreetMap's cameras, BRouter, place photos. With the Proxy setting on
 * they go through that proxy or not at all. The JVM properties Shapes.applyProxy sets are not enough for
 * that: a connection that follows them goes direct when the proxy does not answer.
 */
final class Net {
    private Net() {}

    /** Why nothing may be asked now, or null: the proxy is switched on, but there is none to use. */
    static String blocked() {
        Context c = Shapes.appContext();
        return c != null && Shapes.proxyPatched() && Shapes.proxyOn(c) && Shapes.proxy(c).isEmpty()
                ? "the proxy is on, but its host or port is missing or not valid" : null;
    }

    /** A connection to [url], through the proxy when one is set. */
    static HttpURLConnection open(String url) throws IOException {
        String blocked = blocked();
        if (blocked != null) throw new IOException(blocked);
        Context c = Shapes.appContext();
        String proxy = !Shapes.proxyPatched() ? "" : c != null ? Shapes.proxy(c) : Shapes.proxyEffective();
        if (proxy.isEmpty()) return (HttpURLConnection) new URL(url).openConnection();
        int colon = proxy.lastIndexOf(':');
        int port;
        try {
            port = Integer.parseInt(proxy.substring(colon + 1).trim());
        } catch (NumberFormatException e) {
            throw new IOException("the proxy's port is not valid");
        }
        if (colon <= 0 || port <= 0 || port > 65535) throw new IOException("the proxy is not valid");
        // An explicit proxy is the only way tried: when it fails, so does the request.
        return (HttpURLConnection) new URL(url).openConnection(
                new Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved(proxy.substring(0, colon).trim(), port)));
    }
}
