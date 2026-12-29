import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Finds calls to Android APIs newer than an extension's minSdk in methods that never look at SDK_INT.
 * On an older phone such a call ends in NoSuchMethodError. A method that does read SDK_INT is not
 * examined further: this is a net for forgotten checks, no proof that a check is right.
 *
 * Arguments: api-versions.xml, the bundle, the extensions directory, known.txt.
 */
public class ApiCheck {
    static class Api {
        final Map<String, Integer> members = new HashMap<>();
        final List<Map.Entry<String, Integer>> parents = new ArrayList<>();
    }

    static final Map<String, Api> APIS = new HashMap<>();

    static int since(Element e, int inherited) {
        String text = e.getAttribute("since");
        return text.isEmpty() ? inherited : (int) Double.parseDouble(text);
    }

    static void read(Path xml) throws Exception {
        Element root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.toFile()).getDocumentElement();
        for (Node n = root.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (!(n instanceof Element type) || !type.getTagName().equals("class")) continue;
            Api api = new Api();
            int start = since(type, 1);
            APIS.put(type.getAttribute("name"), api);
            for (Node m = type.getFirstChild(); m != null; m = m.getNextSibling()) {
                if (!(m instanceof Element member)) continue;
                int level = since(member, start);
                switch (member.getTagName()) {
                    case "extends", "implements" -> api.parents.add(Map.entry(member.getAttribute("name"), level));
                    case "method", "field" -> api.members.put(member.getAttribute("name"), level);
                    default -> { }
                }
            }
        }
        if (APIS.size() < 1000) throw new IllegalStateException("Unexpected API list in " + xml);
    }

    /** The first version with this member on this class or anything it inherits from, or -1 if not public API. */
    static int find(String type, String member, int from) {
        Api api = APIS.get(type);
        if (api == null) return -1;
        Integer own = api.members.get(member);
        int best = own == null ? -1 : Math.max(own, from);
        for (Map.Entry<String, Integer> parent : api.parents) {
            int level = find(parent.getKey(), member, Math.max(from, parent.getValue()));
            if (level > 0 && (best < 0 || level < best)) best = level;
        }
        return best;
    }

    static String name(String descriptor) {
        return descriptor.startsWith("L") ? descriptor.substring(1, descriptor.length() - 1) : descriptor;
    }

    static Set<String> check(byte[] dex, int minimum) {
        DexBackedDexFile file = new DexBackedDexFile(Opcodes.getDefault(), ByteBuffer.wrap(dex));
        Set<String> own = new HashSet<>();
        for (ClassDef type : file.getClasses()) own.add(type.getType());
        Set<String> found = new TreeSet<>();
        for (ClassDef type : file.getClasses()) for (Method method : type.getMethods()) {
            if (method.getImplementation() == null) continue;
            boolean checked = false;
            Map<String, Integer> late = new TreeMap<>();
            for (Instruction instruction : method.getImplementation().getInstructions()) {
                if (!(instruction instanceof ReferenceInstruction holder)) continue;
                Reference reference = holder.getReference();
                String owner, member;
                if (reference instanceof MethodReference call) {
                    owner = call.getDefiningClass();
                    member = call.getName() + "(" + String.join("", call.getParameterTypes()) + ")" + call.getReturnType();
                } else if (reference instanceof FieldReference field) {
                    owner = field.getDefiningClass();
                    member = field.getName();
                    if (owner.equals("Landroid/os/Build$VERSION;") && member.startsWith("SDK_INT")) checked = true;
                } else continue;
                if (own.contains(owner)) continue;
                int level = find(name(owner), member, 0);
                if (level > minimum) late.put(name(owner) + "." + member, level);
            }
            if (checked) continue;
            late.forEach((call, level) -> found.add(name(type.getType()) + "." + method.getName() + " " + call + " " + level));
        }
        return found;
    }

    public static void main(String[] args) throws Exception {
        read(Path.of(args[0]));
        Map<String, Integer> minimums = new HashMap<>();
        try (var modules = Files.newDirectoryStream(Path.of(args[2]), Files::isDirectory)) {
            for (Path module : modules) {
                Path gradle = module.resolve("build.gradle.kts");
                if (!Files.exists(gradle)) continue;
                String text = Files.readString(gradle);
                Matcher name = Pattern.compile("name\\s*=\\s*\"(extensions/\\w+\\.mpe)\"").matcher(text);
                Matcher sdk = Pattern.compile("minSdk\\s*=\\s*(\\d+)").matcher(text);
                if (!name.find() || !sdk.find()) throw new IllegalStateException("No name or minSdk in " + gradle);
                minimums.put(name.group(1), Integer.parseInt(sdk.group(1)));
            }
        }
        // Each accepted line needs its reason in the comment above it.
        Set<String> known = new TreeSet<>();
        for (String line : Files.readAllLines(Path.of(args[3]))) {
            if (!line.isBlank() && !line.startsWith("#")) known.add(line.strip());
        }
        Set<String> found = new TreeSet<>();
        try (ZipFile bundle = new ZipFile(args[1])) {
            for (Map.Entry<String, Integer> module : minimums.entrySet()) {
                byte[] dex = bundle.getInputStream(bundle.getEntry(module.getKey())).readAllBytes();
                found.addAll(check(dex, module.getValue()));
            }
        }
        Set<String> fresh = new TreeSet<>(found), stale = new TreeSet<>(known);
        fresh.removeAll(known);
        stale.removeAll(found);
        fresh.forEach(line -> System.err.println("No SDK_INT check: " + line));
        stale.forEach(line -> System.err.println("No longer found, remove from known.txt: " + line));
        if (!fresh.isEmpty() || !stale.isEmpty()) System.exit(1);
        System.out.println("API levels checked in " + minimums.size() + " extensions, " + known.size() + " known exceptions");
    }
}
