package org.ungoogled.samsungnotes.account;

import java.net.URI;
import java.util.Locale;

/** Shared origin policy for account callbacks and server values, including values saved by older builds. */
final class AccountEndpoints {
    private AccountEndpoints() {}

    static boolean trusted(String address) {
        if (address == null) return false;
        try {
            URI uri = URI.create(address);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null
                    || uri.getHost() == null || (uri.getPort() != -1 && uri.getPort() != 443)) return false;
            String h = uri.getHost().toLowerCase(Locale.ROOT);
            return h.equals("samsung.com") || h.endsWith(".samsung.com") ||
                    h.endsWith(".samsungosp.com") || h.endsWith(".samsungaccount.com");
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static String server(String server) {
        if (server == null || server.trim().isEmpty()) return null;
        String s = server.trim();
        if (s.startsWith("http://")) s = "https://" + s.substring(7);
        if (!s.contains("://")) s = "https://" + s;
        if (!trusted(s) || s.contains("?") || s.contains("#")) return null;
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }
}
