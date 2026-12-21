package org.ungoogled.samsungkeyboard;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.inputmethodservice.InputMethodService;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.Toast;

public final class ImageChecks {
    private static final String URI = "content://photos/screenshot/53";
    private static int refreshes;

    public static void main(String[] args) throws Exception {
        InputMethodService ime = new InputMethodService();
        ClipboardManager clipboard = ime.clipboard;
        InputConnection field = ime.connection;
        ClipData image = new ClipData("image/png", URI);
        assert ClipboardImages.create(ime) == null;
        ClipboardImages.watch(ime, service -> { assert service == ime; refreshes++; });
        assert ClipboardImages.create(ime) == null;
        clipboard.set(image);
        assert refreshes == 1;
        ime.editor.inputType = 0x81; // text password
        assert ClipboardImages.create(ime) == null;
        ime.editor.inputType = 1;
        ime.editor.imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
        assert ClipboardImages.create(ime) == null;
        ime.editor.imeOptions = 0;
        ime.editor.contentMimeTypes = null;
        assert ClipboardImages.create(ime) == null;
        ime.editor.contentMimeTypes = new String[]{"image/webp"};
        assert ClipboardImages.create(ime) == null;
        ime.editor.contentMimeTypes = new String[]{"image/*"};
        image.description.sensitive = true;
        clipboard.set(image);
        assert ClipboardImages.create(ime) == null;
        assert clipboard.reads == 0;
        assert ClipShelf.instance.status == ClipStatus.SENSITIVE;
        image.description.sensitive = false;
        for (String invalid : new String[]{null, "content:///x", "file:///x", "content://10@photos/x", "https://x/y"}) {
            clipboard.set(new ClipData("image/png", invalid));
            assert ClipboardImages.create(ime) == null;
        }
        clipboard.set(new ClipData("text/plain", URI));
        assert ClipboardImages.create(ime) == null;
        clipboard.set(new ClipData("image/svg+xml", URI));
        assert ClipboardImages.create(ime) == null;
        image.count = 2;
        clipboard.set(image);
        assert ClipboardImages.create(ime) == null;
        image.count = 1;
        ime.granted = false;
        clipboard.set(image);
        assert ClipboardImages.create(ime) == null;
        assert ClipShelf.instance.status == ClipStatus.GRANT;
        Runnable staleRetry = android.os.Handler.main.timeout;
        ime.granted = true;
        staleRetry.run();
        assert ClipboardImages.create(ime) != null;
        clipboard.set(image);
        int before = refreshes;
        staleRetry.run();
        assert refreshes == before;
        View action = ClipboardImages.create(ime);
        for (int kind : new int[]{0x80001, 0x10001, 0xa1, 0x80041}) {
            ime.editor.inputType = kind;
            assert ClipboardImages.create(ime) != null;
        }
        for (int blocked : new int[]{0x81, 0x91, 0xe1, 0x12, 0x21, 0x11, 0}) {
            ime.editor.inputType = blocked;
            assert ClipboardImages.create(ime) == null;
        }
        ime.editor.inputType = 1;
        int reads = clipboard.reads;
        assert action != null && ClipboardImages.create(ime) != null && clipboard.reads == reads;
        assert ime.resolver.calls == 0 && field.writes == 0;
        action.performClick();
        action.shown = false;
        View replacement = ClipboardImages.create(ime);
        replacement.performClick();
        assert replacement.enabled;
        action.handler.complete();
        action.handler.timeout.run();
        action.shown = true;
        assert field.writes == 1 && field.received.uri == image.uri;
        assert field.received.description.label.equals("Image");
        assert field.received.description.types.length == 1 && field.received.description.hasMimeType("image/png");
        assert Toast.errors == 0;

        action.performClick();
        ime.granted = false;
        action.handler.complete();
        ime.granted = true;
        action.performClick();
        image.description.sensitive = true;
        action.handler.complete();
        image.description.sensitive = false;
        action.performClick();
        ime.connection = new InputConnection();
        action.handler.complete();
        assert ime.connection.writes == 0;
        ime.connection = field;
        action.performClick();
        action.handler.timeout.run();
        action.handler.complete();
        for (String mismatch : new String[]{"text/plain", "image/jpeg", null}) {
            ime.resolver.type = mismatch;
            action.performClick();
            action.handler.complete();
        }
        ime.resolver.type = "image/png";
        action.performClick();
        image.description.timestamp++;
        action.handler.complete();
        assert field.writes == 1;
        clipboard.set(new ClipData("image/*", URI));
        action.performClick(); // stale action cannot paste a replacement clip
        assert action.enabled;
        View next = ClipboardImages.create(ime);
        field.accept = false;
        int errors = Toast.errors;
        next.performClick();
        next.handler.complete();
        assert field.writes == 2 && Toast.errors == errors + 1;
        assert ClipShelf.instance.status == ClipStatus.REJECTED;
        field.accept = true;
        next.performClick();
        ClipboardImages.stop(ime);
        next.handler.complete();
        assert field.writes == 2 && clipboard.listener == null && ClipboardImages.create(ime) == null;

        ClipboardImages.watch(ime, s -> refreshes++);
        for (String generic : new String[]{"text/uri-list", "application/octet-stream", "*/*"}) {
            clipboard.set(new ClipData(generic, URI));
            assert ClipboardImages.create(ime) == null;
            android.os.Handler.main.complete();
            assert ClipboardImages.create(ime) != null;
        }
        ime.resolver.type = "application/pdf";
        clipboard.set(new ClipData("text/uri-list", URI));
        assert ClipboardImages.create(ime) == null;
        android.os.Handler.main.complete();
        assert ClipboardImages.create(ime) == null;
        assert ClipShelf.instance.status == ClipStatus.TYPE;
        ime.resolver.type = null;
        clipboard.set(new ClipData("text/uri-list", URI));
        for (int attempt = 0; attempt < 3; attempt++) {
            assert ClipboardImages.create(ime) == null;
            android.os.Handler.main.complete();
            assert ClipShelf.instance.status == ClipStatus.BUSY;
            android.os.Handler.main.timeout.run();
        }
        int readsAfterRetries = clipboard.reads;
        assert ClipboardImages.create(ime) == null;
        assert readsAfterRetries == clipboard.reads;
        ime.resolver.type = "image/png";
        clipboard.set(new ClipData("text/uri-list", URI));
        assert ClipboardImages.create(ime) == null;
        clipboard.set(null);
        android.os.Handler.main.complete();
        assert ClipboardImages.create(ime) == null;
        ClipboardImages.stop(ime);

        // Default mode shows the current clip inside Samsung even if persistent history is off.
        ClipboardImages.watch(ime, ClipboardImages::update);
        ime.editor.contentMimeTypes = null;
        clipboard.set(image);
        assert ClipShelf.instance.preview == image.uri;
        android.os.Handler.main.complete();
        assert field.writes == 2;
        ime.editor.contentMimeTypes = new String[]{"image/jpeg"};
        ClipData jpg = new ClipData("image/jpg", URI);
        ime.resolver.type = "IMAGE/JPEG; charset=binary";
        clipboard.set(jpg);
        android.os.Handler.main.complete();
        assert ClipShelf.instance.preview == jpg.uri && field.writes == 2;
        // The toolbar never receives an editor action. Verify explicit paste separately.
        var explicit = ClipboardImages.create(ime);
        assert explicit != null;
        explicit.performClick();
        explicit.handler.complete();
        assert field.writes == 3 && field.received.description.hasMimeType("image/jpeg");
        jpg.description.sensitive = true;
        clipboard.set(jpg);
        assert ClipShelf.instance.preview == null && field.writes == 3;
        ClipboardImages.stop(ime);
    }
}
