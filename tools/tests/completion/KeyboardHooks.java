import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class KeyboardHooks {
    private static final String IME = "Lcom/samsung/android/honeyboard/service/HoneyBoardService;";
    private static final String LOCAL = "Lorg/ungoogled/samsungkeyboard/LocalSuggestions;";
    private static final Set<String> FLAGS = Set.of("useWords", "usePersonal", "useAuto", "useMic", "useImages");

    public static void main(String[] args) throws Exception {
        var container = DexFileFactory.loadDexContainer(new File(args[0]), Opcodes.getDefault());
        Set<String> enabled = Set.copyOf(java.util.Arrays.asList(args).subList(1, args.length));
        var hooks = new HashMap<String, Integer>();
        var flags = new HashMap<String, Boolean>();
        for (String file : container.getDexEntryNames()) {
            for (var c : container.getEntry(file).getDexFile().getClasses()) {
                if (!IME.equals(c.getType()) && !LOCAL.equals(c.getType())) continue;
                for (var m : c.getMethods()) {
                    if (m.getImplementation() == null) continue;
                    var code = m.getImplementation().getInstructions();
                    if (IME.equals(c.getType())) {
                        for (var instruction : code) {
                            if (instruction instanceof ReferenceInstruction ref && ref.getReference() instanceof MethodReference call
                                    && LOCAL.equals(call.getDefiningClass())) {
                                hooks.merge(m.getName() + "/" + call.getName(), 1, Integer::sum);
                            }
                        }
                    } else if (FLAGS.contains(m.getName())) {
                        var first = code.iterator().next();
                        if (!(first instanceof NarrowLiteralInstruction value)) throw new AssertionError(m);
                        flags.put(m.getName(), value.getNarrowLiteral() == 1);
                    }
                }
            }
        }
        var expected = Map.of("onStartInput/clear", 1, "onStartInputView/start", 1, "onFinishInput/clear", 1,
                "onFinishInputView/clear", 1, "onUpdateSelection/changed", 1);
        if (!hooks.equals(enabled.isEmpty() ? Map.of() : expected)) throw new AssertionError(hooks);
        if (!enabled.isEmpty() && !flags.keySet().equals(FLAGS)) throw new AssertionError(flags);
        flags.forEach((name, active) -> {
            if (enabled.contains(name) != active) throw new AssertionError("Expected " + enabled + ", got " + flags);
        });
    }
}
