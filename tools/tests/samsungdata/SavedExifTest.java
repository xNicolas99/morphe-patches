package org.ungoogled.samsungphotoeditor;

import org.junit.Test;

import static org.junit.Assert.*;

/** The EXIF data Photo Editor hands over with a photo to save, in each of the forms it can have. */
public class SavedExifTest {
    private static final byte[] TIFF = {'I', 'I', 42, 0, 8, 0, 0, 0, 0, 0, 0, 0, 0, 0};

    private static byte[] join(byte[]... parts) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        for (byte[] p : parts) out.write(p, 0, p.length);
        return out.toByteArray();
    }

    @Test
    public void everyFormGivesTheSameSegment() {
        byte[] content = join(new byte[]{'E', 'x', 'i', 'f', 0, 0}, TIFF);
        byte[] segment = join(new byte[]{(byte) 0xFF, (byte) 0xE1, 0, (byte) (content.length + 2)}, content);
        assertArrayEquals(segment, QuramCodec.exifSegment(TIFF));
        assertArrayEquals(segment, QuramCodec.exifSegment(content));
        assertArrayEquals(segment, QuramCodec.exifSegment(segment));
    }

    @Test
    public void anythingElseIsLeftOut() {
        assertNull(QuramCodec.exifSegment(null));
        assertNull(QuramCodec.exifSegment(new byte[3]));
        assertNull(QuramCodec.exifSegment(new byte[100]));
        assertNull(QuramCodec.exifSegment(new byte[]{(byte) 0xFF, (byte) 0xE1, 0, 9, 'I', 'I', 42, 0}));
        assertNull(QuramCodec.exifSegment(join(TIFF, new byte[70_000])));
    }
}
