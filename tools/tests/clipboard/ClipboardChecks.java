package org.ungoogled.samsungkeyboard;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Binder;
import android.util.Log;

public class ClipboardChecks {
    public static void main(String[] args) {
        Context context = new Context();
        String pkg = context.getPackageName();
        LocalClipboard.get(context); // No service.
        ClipboardManager manager = context.service = new ClipboardManager();
        LocalClipboard.get(context); // Registration denied.
        LocalClipboard.get(context);
        LocalClipboard.get(context);
        assert manager.registrations == 2 && manager.listener != null : "retry once after failure";

        Runnable notify = manager.listener::onPrimaryClipChanged;
        notify.run(); // Cleared.
        assert manager.reads == 0 : "missing metadata";
        ClipData clip = manager.clip = new ClipData();
        clip.description.timestamp = 1;
        notify.run(); // No plain text. An image URI alone cannot be saved as text.
        clip.item.text = "synthetic-secret";
        clip.description.sensitive = true;
        int reads = manager.reads;
        notify.run();
        assert manager.reads == reads : "sensitive metadata must prevent a history read";
        assert context.resolver.calls == 0 : "filtered content";

        manager.announced = new ClipData().getDescription(); // Clip changes between the two binder calls.
        notify.run();
        assert manager.reads == reads + 1 && context.resolver.calls == 0 : "recheck the actual clip";
        assert manager.clip == clip && !Log.output.contains(clip.item.text);
        manager.announced = null;

        clip.description.sensitive = false;
        notify.run(); // Provider throws.
        assert !Log.output.contains(clip.item.text) : "provider exception leaked";
        notify.run(); // Provider returns null.
        notify.run(); // Provider succeeds.
        notify.run(); // Same clip classified.
        assert context.resolver.calls == 3 : "deduplicate only successful writes";
        assert context.resolver.target.equals("content://" + pkg + ".provider.RichcontentProvider/clipboard");
        assert context.resolver.values.get("clip_text").equals(clip.item.text);
        assert context.resolver.values.get("clip_mimetypes").equals("text/plain");

        clip.description.timestamp++;
        clip.item.html = "<b>synthetic-secret</b>";
        notify.run();
        assert context.resolver.calls == 4 : "recopy with HTML";
        assert context.resolver.values.get("clip_html").equals(clip.item.html);
        assert context.resolver.values.get("clip_mimetypes").equals("text/html,text/plain");

        assert LocalClipboard.isSelf(context, pkg) && LocalClipboard.isSelfPackage(pkg);
        assert !LocalClipboard.isSelf(context, pkg + ".other") && !LocalClipboard.isSelfPackage(null);
        Binder.uid++;
        assert !LocalClipboard.isSelf(context, pkg) && !LocalClipboard.isSelfPackage(pkg);
    }
}
