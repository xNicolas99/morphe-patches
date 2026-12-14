import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import java.io.File;
import java.util.Arrays;
import java.util.Set;

/** Optional regression check against a locally patched 594075400 with non-One UI support enabled. */
public class Build594075400 {
    private static void expect(String name, int observed, int expected) {
        if (observed != expected) throw new AssertionError(name + " expected " + expected + ", got " + observed);
    }

    public static void main(String[] args) throws Exception {
        var options = Set.copyOf(Arrays.asList(args).subList(1, args.length));
        var container = DexFileFactory.loadDexContainer(new File(args[0]), Opcodes.getDefault());
        int answers = 0, registrations = 0, errors = 0, flags = 0, logs = 0;
        int mic = 0, stop = 0, samsung = 0, holders = 0;
        String local = "Lorg/ungoogled/samsungkeyboard/";
        for (String file : container.getDexEntryNames()) {
            for (var c : container.getEntry(file).getDexFile().getClasses()) {
                String type = c.getType();
                boolean voice = type.endsWith("/icecone/multimodal/component/MultiModalVoiceComponent;");
                if (!voice && !type.equals(local + "SamsungCandidates;") &&
                        !Set.of("Lo50/c;", "Lo50/h;", "Lkl/e;", "Lm70/a;").contains(type)) continue;
                for (var m : c.getMethods()) {
                    if (m.getImplementation() == null) continue;
                    var code = m.getImplementation().getInstructions();
                    if (type.equals(local + "SamsungCandidates;") && m.getName().equals("holderId")) {
                        int id = ((NarrowLiteralInstruction) code.iterator().next()).getNarrowLiteral();
                        expect("Samsung candidate holder ID", id, options.contains("bar") ? 0x7f0a01d1 : 0);
                        holders++;
                    }
                    for (var instruction : code) {
                        if (!(instruction instanceof ReferenceInstruction ref) ||
                                !(ref.getReference() instanceof MethodReference call)) continue;
                        String key = call.getDefiningClass() + "->" + call.getName();
                        if (type.equals("Lkl/e;")) {
                            if (key.equals(local + "Downloads;->answer")) answers++;
                            if (key.equals("Llo/b;->j") || key.equals("Llo/b;->H")) logs++;
                        }
                        if (type.equals("Lo50/h;") && key.equals(local + "Downloads;->active")) registrations++;
                        if (type.equals("Lo50/c;") && key.equals(local + "Downloads;->failedTracked")) errors++;
                        if (type.equals("Lm70/a;") && key.equals(local + "Languages;->preloaded")) {
                            var argsList = (FiveRegisterInstruction) instruction;
                            expect("Language", argsList.getRegisterC(), 2);
                            expect("isPreloaded", argsList.getRegisterD(), 4);
                            flags++;
                        }
                        if (voice && Set.of("onIntentClick", "onIntentClickHoneyVoice").contains(m.getName())) {
                            if (key.equals(local + "LocalSuggestions;->openMicFromKeyboard")) mic++;
                            if (key.equals("Lch/f;->e")) stop++;
                            if (key.equals("Lch/f;->c") || key.equals("Lpl/b;->a")) samsung++;
                        }
                    }
                }
            }
        }
        expect("Store answer observers", answers, 3);
        expect("Queue registration hooks", registrations, 2);
        expect("Error hooks", errors, 1);
        expect("Layout flags", flags, options.contains("layout") ? 1 : 0);
        expect("Logging calls", logs, options.contains("privacy") ? 1 : 5);
        expect("Local dialog entries", mic, options.contains("mic") ? 2 : 0);
        expect("Samsung starts", samsung, options.contains("mic") ? 0 : 2);
        expect("Samsung stop retained", stop, 1);
        expect("Candidate ID methods", holders, 1);
    }
}
