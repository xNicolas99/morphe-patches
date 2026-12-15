import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.ungoogled.honeyboardexport.EmojiFontFile;

/** Structure checks only. The optional second input is a real, local test font. */
public class EmojiFontCheck {
    private static byte[] fixture() {
        ByteBuffer b = ByteBuffer.allocate(192);
        b.putInt(0x00010000).putShort((short)4);
        b.position(12);
        b.putInt(0x43424454).putInt(0).putInt(80).putInt(4);
        b.putInt(0x43424c43).putInt(0).putInt(84).putInt(4);
        b.putInt(0x6d617870).putInt(0).putInt(88).putInt(6);
        b.putInt(0x636d6170).putInt(0).putInt(96).putInt(40);
        b.putShort(92, (short) 2);
        b.position(96);
        b.putInt(1).putInt(0x3000a).putInt(12);
        b.putInt(12 << 16).putInt(28).putInt(0).putInt(1);
        b.putInt(0x1f600).putInt(0x1f600).putInt(1);
        return b.array();
    }
    private static void invalid(byte[] f) throws Exception {
        try {
            EmojiFontFile.validate(ByteBuffer.wrap(f));
            throw new AssertionError("Invalid font accepted");
        } catch (IOException expected) {}
    }
    public static void main(String[] args) throws Exception {
        Path dir = Paths.get(args[0]);
        File dest = dir.resolve("embedded.ttf").toFile();
        byte[] f = fixture();
        EmojiFontFile.validate(ByteBuffer.wrap(f));
        for (int i = 0; i < 136; i++) invalid(Arrays.copyOf(f, i));
        for (int index : new int[]{0, 4, 12, 20, 24, 60, 68, 72, 96, 104, 112, 120, 124, 132}) {
            byte[] copy = f.clone();
            ByteBuffer.wrap(copy).putInt(index, Integer.MAX_VALUE);
            invalid(copy);
        }
        for (String names : new String[]{"../emoji.ttf", "emoji.ttf,unrelated", "de_tf/config.xml", "emoji.ttf/other"}) {
            File bad = dir.resolve("bad.zip").toFile();
            try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(bad))) {
                for (String name : names.split(",")) {
                    zip.putNextEntry(new ZipEntry(name));
                    zip.write(f);
                    zip.closeEntry();
                }
            }
            try {
                EmojiFontFile.extract(bad, dest);
                throw new AssertionError("Accepted " + names);
            } catch (IOException expected) {}
            if (dest.exists()) throw new AssertionError("Unexpected output");
        }
        if (args.length > 1) f = Files.readAllBytes(Paths.get(args[1]));
        File zip = dir.resolve("Honeyboard-Emojis.zip").toFile();
        ByteBuffer data = ByteBuffer.wrap(f).asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN);
        EmojiFontFile.write(data, new FileOutputStream(zip));
        EmojiFontFile.extract(zip, dest);
        if (!Arrays.equals(f, Files.readAllBytes(dest.toPath())) || data.position() != 0) throw new AssertionError();
        System.out.println("Emoji ZIP round trip and negative checks passed (" + f.length + " bytes)");
    }
}
