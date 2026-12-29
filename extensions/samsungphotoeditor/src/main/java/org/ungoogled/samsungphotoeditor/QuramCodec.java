package org.ungoogled.samsungphotoeditor;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;

/**
 * One UI's Quram image codec, which Photo Editor decodes and saves photos with, on Android's own BitmapFactory and
 * Bitmap.compress (no Samsung code). 3.9 calls One UI's SemQrBitmapFactory (the app carries only its SDK stubs); 3.4
 * calls the bundled com.quramsoft.images.QrBitmapFactory, whose native code is One UI's libimagecodec.quram.so; the
 * patch points both here. Options are the app's own Options, read and written by field name. The codec's own extras
 * (thumbnail and region modes, YUV buffers, DNG data, ICC profiles) answer "not available".
 */
public final class QuramCodec {
    private static final String TAG = "UA";

    private QuramCodec() {
    }

    // ---- options -------------------------------------------------------------------------------------------------

    private static Object read(Object options, String name) {
        try {
            Field field = options.getClass().getField(name);
            return field.get(options);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static void write(Object options, String name, Object value) {
        try {
            options.getClass().getField(name).set(options, value);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Not in this build's options.
        }
    }

    private static BitmapFactory.Options android(Object options) {
        BitmapFactory.Options out = new BitmapFactory.Options();
        if (options == null) return out;
        Object bounds = read(options, "inJustDecodeBounds");
        out.inJustDecodeBounds = bounds instanceof Boolean && (Boolean) bounds;
        Object sample = read(options, "inSampleSize");
        if (sample instanceof Integer && (Integer) sample > 1) out.inSampleSize = (Integer) sample;
        Object config = read(options, "inPreferredConfig");
        if (config instanceof Integer && (Integer) config == 0) out.inPreferredConfig = Bitmap.Config.RGB_565;
        out.inMutable = true;
        return out;
    }

    private static Bitmap answer(Object options, BitmapFactory.Options decoded, Bitmap bitmap) {
        if (options != null) {
            write(options, "outWidth", decoded.outWidth);
            write(options, "outHeight", decoded.outHeight);
            write(options, "width", decoded.outWidth);
            write(options, "height", decoded.outHeight);
            write(options, "outMimeType", decoded.outMimeType);
        }
        return bitmap;
    }

    /** Samsung's sized decodes: the smallest power-of-two reduction still at least width x height. */
    private static void sample(BitmapFactory.Options options, int width, int height) {
        if (width <= 0 || height <= 0 || options.outWidth <= 0 || options.outHeight <= 0) return;
        int sample = 1;
        while (options.outWidth / (sample * 2) >= width && options.outHeight / (sample * 2) >= height) sample *= 2;
        options.inSampleSize = Math.max(options.inSampleSize, sample);
    }

    // ---- decoding ------------------------------------------------------------------------------------------------

    public static Bitmap decodeFile(String path, Object options) {
        BitmapFactory.Options decode = android(options);
        return answer(options, decode, BitmapFactory.decodeFile(path, decode));
    }

    public static Bitmap decodeFile(String path, Object options, int width, int height, int mode) {
        BitmapFactory.Options decode = android(options);
        if (!decode.inJustDecodeBounds) {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            decode.outWidth = bounds.outWidth;
            decode.outHeight = bounds.outHeight;
            sample(decode, width, height);
        }
        return answer(options, decode, BitmapFactory.decodeFile(path, decode));
    }

    public static Bitmap decodeStream(InputStream in, Object options) {
        BitmapFactory.Options decode = android(options);
        return answer(options, decode, BitmapFactory.decodeStream(in, null, decode));
    }

    public static Bitmap decodeStream(InputStream in, Rect padding, Object options) {
        BitmapFactory.Options decode = android(options);
        return answer(options, decode, BitmapFactory.decodeStream(in, padding, decode));
    }

    /** A stream can be read once: sized by sample size only when the caller already set one. */
    public static Bitmap decodeStream(InputStream in, int width, int height, Object options) {
        BitmapFactory.Options decode = android(options);
        return answer(options, decode, BitmapFactory.decodeStream(in, null, decode));
    }

    public static Bitmap decodeFileDescriptor(java.io.FileDescriptor fd, Rect padding, Object options) {
        BitmapFactory.Options decode = android(options);
        return answer(options, decode, BitmapFactory.decodeFileDescriptor(fd, padding, decode));
    }

    /** The photo's ICC profile: none (Android's decoder applies the embedded profile itself). */
    public static byte[] getICCProfile(String path) {
        return null;
    }

    /** Samsung's DNG EXIF reader: not available (-1). */
    public static int getExifInfoFromFile(String path, Object exif) {
        return -1;
    }

    public static Bitmap decodeByteArray(byte[] data, int offset, int length, Object options) {
        BitmapFactory.Options decode = android(options);
        return answer(options, decode, BitmapFactory.decodeByteArray(data, offset, length, decode));
    }

    // ---- saving --------------------------------------------------------------------------------------------------

    /** Quality is Samsung's 0-100 JPEG quality; anything outside that saves at 95. Returns 0 on success. */
    private static int save(Bitmap bitmap, String path, int quality, byte[] exif) {
        if (bitmap == null || path == null) return -1;
        byte[] jpeg = path.toLowerCase(java.util.Locale.ROOT).endsWith(".png") ? null : withExif(bitmap, quality, exif);
        if (jpeg != null) {
            try (FileOutputStream out = new FileOutputStream(path)) {
                out.write(jpeg);
                return 0;
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "Quram stand-in could not save: " + e.getClass().getSimpleName());
                return -1;
            }
        }
        try (FileOutputStream out = new FileOutputStream(path)) {
            boolean png = path.toLowerCase(java.util.Locale.ROOT).endsWith(".png");
            int q = quality >= 0 && quality <= 100 ? quality : 95;
            return bitmap.compress(png ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, q, out) ? 0 : -1;
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "Quram stand-in could not save: " + e.getClass().getSimpleName());
            return -1;
        }
    }

    /** The JPEG with the photo's EXIF data (date taken, place, camera), or null when there is none to add. */
    private static byte[] withExif(Bitmap bitmap, int quality, byte[] exif) {
        byte[] segment = exifSegment(exif);
        if (segment == null) return null;
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality >= 0 && quality <= 100 ? quality : 95, out)) return null;
            byte[] jpeg = out.toByteArray();
            if (jpeg.length < 2 || jpeg[0] != (byte) 0xFF || jpeg[1] != (byte) 0xD8) return null;
            byte[] all = new byte[jpeg.length + segment.length];
            all[0] = jpeg[0];
            all[1] = jpeg[1];
            System.arraycopy(segment, 0, all, 2, segment.length);
            System.arraycopy(jpeg, 2, all, 2 + segment.length, jpeg.length - 2);
            return all;
        } catch (RuntimeException | OutOfMemoryError e) {
            // Saved straight to the file, without it.
            return null;
        }
    }

    /**
     * EXIF data as a JPEG's APP1 segment: the app hands over the segment, its content ("Exif\0\0...") or only the TIFF
     * data in it. Null for anything else, or more than one segment can hold.
     */
    static byte[] exifSegment(byte[] exif) {
        if (exif == null || exif.length < 8) return null;
        byte[] name = {'E', 'x', 'i', 'f', 0, 0};
        int at = 0;
        if (exif[0] == (byte) 0xFF && exif[1] == (byte) 0xD8) at = 2;
        if (exif[at] == (byte) 0xFF && exif[at + 1] == (byte) 0xE1) at += 4;
        boolean named = exif.length - at > name.length;
        for (int i = 0; named && i < name.length; i++) named = exif[at + i] == name[i];
        if (named) at += name.length;
        int length = exif.length - at;
        if (length < 8 || length > 0xFFFF - 2 - name.length) return null;
        boolean little = exif[at] == 'I' && exif[at + 1] == 'I' && exif[at + 2] == 42 && exif[at + 3] == 0;
        boolean big = exif[at] == 'M' && exif[at + 1] == 'M' && exif[at + 2] == 0 && exif[at + 3] == 42;
        if (!little && !big) return null;
        int size = 2 + name.length + length;
        byte[] out = new byte[2 + size];
        out[0] = (byte) 0xFF;
        out[1] = (byte) 0xE1;
        out[2] = (byte) (size >> 8);
        out[3] = (byte) size;
        System.arraycopy(name, 0, out, 4, name.length);
        System.arraycopy(exif, at, out, 4 + name.length, length);
        return out;
    }

    public static int compressToFile(Bitmap bitmap, String format, String path, int quality, Object options) {
        return save(bitmap, path, quality, null);
    }

    public static int compressToFile(Bitmap bitmap, byte[] exif, String format, String path, int quality, Object options) {
        return save(bitmap, path, quality, exif);
    }

    /** width x height is the saved size; quality the last int. */
    public static int resizeCompressToFile(Bitmap bitmap, String format, String path, int width, int height, int mode,
                                           int quality, Object options) {
        return save(scaled(bitmap, width, height), path, quality, null);
    }

    public static int resizeCompressToFile(Bitmap bitmap, byte[] exif, String format, String path, int width, int height,
                                           int mode, int quality, Object options) {
        return save(scaled(bitmap, width, height), path, quality, exif);
    }

    private static Bitmap scaled(Bitmap bitmap, int width, int height) {
        if (bitmap == null || width <= 0 || height <= 0) return bitmap;
        if (bitmap.getWidth() == width && bitmap.getHeight() == height) return bitmap;
        return Bitmap.createScaledBitmap(bitmap, width, height, true);
    }
}
