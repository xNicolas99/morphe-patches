package org.ungoogled.honeyboardexport;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.util.Enumeration;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Shared by the offline Galaxy utility and Morphe. Only send a single color font. */
public final class EmojiFontFile {
    private static final String ENTRY = "emoji.ttf";
    private static final int LIMIT = 96 * 1024 * 1024;

    private EmojiFontFile() {}

    private static void check(boolean valid) throws IOException {
        if (!valid) throw new IOException("Expected a single color emoji font");
    }

    // Reject collections (a TTC could include other faces) and incomplete sfnt tables.
    // These are format checks, not a guarantee of trust. Only import your own export.
    public static void validate(ByteBuffer bytes) throws IOException {
        ByteBuffer b = bytes.slice().order(ByteOrder.BIG_ENDIAN);
        int size = b.remaining();
        check(size >= 12 && size <= LIMIT);
        int flavor = b.getInt(0);
        check(flavor == 0x00010000 || flavor == 0x4f54544f);
        int count = b.getShort(4) & 0xffff;
        check(count > 0 && count <= 256 && 12 + count * 16 <= size);
        boolean bitmap = false, locations = false, palette = false, layers = false, sbix = false;
        int cmap = -1, length = 0, glyphs = 0;
        for (int i = 0; i < count; i++) {
            int p = 12 + i * 16;
            int offset = b.getInt(p + 8), len = b.getInt(p + 12);
            check(offset >= 12 + count * 16 && len >= 0 && offset <= size - len);
            if (len < 4) continue;
            switch (b.getInt(p)) {
                case 0x43424454: bitmap = true; break; // CBDT
                case 0x43424c43: locations = true; break; // CBLC
                case 0x434f4c52: layers = true; break; // COLR
                case 0x4350414c: palette = true; break; // CPAL
                case 0x73626978: sbix = true; break;
                case 0x636d6170: cmap = offset; length = len; break;
                case 0x6d617870:
                    check(len >= 6);
                    glyphs = b.getShort(offset + 4) & 0xffff;
                    break;
            }
        }
        check((bitmap && locations) || (palette && layers) || sbix);
        check(cmap >= 0 && glyphs > 1 && b.getShort(cmap) == 0);
        int maps = b.getShort(cmap + 2) & 0xffff;
        check(maps <= 128 && 4 + maps * 8 <= length);
        for (int i = 0; i < maps; i++) {
            int off = b.getInt(cmap + 8 + i * 8);
            check(off >= 4 + maps * 8 && off <= length - 2);
            int sub = cmap + off;
            if (b.getShort(sub) != 12) continue;
            check(length - off >= 16);
            int entries = b.getInt(sub + 12), n = b.getInt(sub + 4);
            check(entries > 0 && entries <= 0x110000 && n == 16 + 12 * entries && n <= length - off);
            // The very same scalar used for font selection on the phone.
            int low = 0, high = entries - 1;
            while (low <= high) {
                int mid = (low + high) >>> 1, record = sub + 16 + mid * 12;
                int first = b.getInt(record), last = b.getInt(record + 4);
                check(first >= 0 && last >= first && last <= 0x10ffff);
                if (0x1f600 < first) high = mid - 1;
                else if (0x1f600 > last) low = mid + 1;
                else {
                    long id = (long) b.getInt(record + 8) + 0x1f600 - first;
                    check(id > 0 && id < glyphs);
                    return;
                }
            }
        }
        throw new IOException("Missing grinning face glyph");
    }

    public static void write(ByteBuffer font, OutputStream target) throws IOException {
        validate(font);
        ByteBuffer data = font.slice();
        try (ZipOutputStream zip = new ZipOutputStream(target)) {
            ZipEntry entry = new ZipEntry(ENTRY);
            zip.putNextEntry(entry);
            byte[] buf = new byte[65536];
            while (data.hasRemaining()) {
                int n = Math.min(data.remaining(), buf.length);
                data.get(buf, 0, n);
                zip.write(buf, 0, n);
            }
            zip.closeEntry();
        }
    }

    public static void extract(File source, File dest) throws IOException {
        check(source.isFile() && source.length() <= LIMIT + 1024 * 1024);
        try (ZipFile zip = new ZipFile(source)) {
            check(zip.size() == 1);
            Enumeration<? extends ZipEntry> files = zip.entries();
            ZipEntry entry = files.nextElement();
            check(ENTRY.equals(entry.getName()) && entry.getSize() > 0 && entry.getSize() <= LIMIT);
            File parent = dest.getParentFile();
            check(parent.isDirectory() || parent.mkdirs());
            CRC32 crc = new CRC32();
            long size = 0;
            try (java.io.InputStream in = zip.getInputStream(entry);
                 FileOutputStream out = new FileOutputStream(dest)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) != -1) {
                    size += n;
                    check(size <= entry.getSize());
                    out.write(buf, 0, n);
                    crc.update(buf, 0, n);
                }
            }
            check(size == entry.getSize() && crc.getValue() == entry.getCrc());
            try (FileInputStream input = new FileInputStream(dest)) {
                validate(input.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, size));
            }
        }
    }
}
