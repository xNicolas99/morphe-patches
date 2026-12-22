package org.ungoogled.samsunggallery.search;

import android.content.Context;
import android.util.Log;
import org.ungoogled.samsunginternet.TermsGate;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;

/** All HTTPS requests end in a local stream. No Samsung services, APK or network required. */
public class NetworkChecks {
    private static int opens;

    static class LocalHandler extends URLStreamHandler {
        protected URLConnection openConnection(URL url) {
            opens++;
            return new HttpURLConnection(url) {
                public void disconnect() {}
                public boolean usingProxy() { return false; }
                public void connect() {}
                public int getResponseCode() {
                    return getRequestProperty("Range") == null ? HTTP_OK : HTTP_PARTIAL;
                }
                public InputStream getInputStream() {
                    return new ByteArrayInputStream(new byte[32 * 1024]) {
                        public int read(byte[] b, int off, int len) {
                            if (available() == 0) throw new AssertionError("Read past expected size");
                            return super.read(b, off, len);
                        }
                    };
                }
            };
        }
    }

    private static void checkHeld(URL url) {
        try {
            TermsGate.openConnection(url);
            throw new AssertionError("Connected before terms were accepted");
        } catch (IOException expected) {
            assert opens == 0 && !Log.messages.contains(url.getHost());
        }
    }

    public static void main(String[] args) throws Exception {
        URL.setURLStreamHandlerFactory(p -> p.equals("https") ? new LocalHandler() : null);
        Context context = new Context();
        URL url = new URL("https://private.invalid/");
        TermsGate.install(context);
        checkHeld(url);
        if (args[0].equals("missing")) return;

        System.setProperty("test.agreement", "error");
        checkHeld(url);
        System.setProperty("test.agreement", "accepted");
        TermsGate.openConnection(url);
        assert opens == 1;

        var download = Class.forName("org.ungoogled.samsunggallery.ocr.Models").getDeclaredMethod("download", Context.class);
        download.setAccessible(true);
        assert Boolean.FALSE.equals(download.invoke(null, context));
        assert opens == 2 && new File(context.getFilesDir(), "extract_text").list().length == 0;

        File part = SearchModel.file(context, "model_quantized.onnx.part");
        assert part.getParentFile().mkdirs();
        try (RandomAccessFile file = new RandomAccessFile(part, "rw")) {
            file.setLength(SearchModel.size() - 10);
        }
        assert !SearchModel.prepare(context, () -> false);
        assert opens == 3 && SearchModel.mismatched() && !part.exists();
        assert !SearchModel.prepare(context, () -> true);
        assert opens == 4 && !SearchModel.mismatched() && part.length() == 32 * 1024;
    }
}
