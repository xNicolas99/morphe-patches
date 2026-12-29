import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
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
        Set<String> enabled = new java.util.HashSet<>(java.util.Arrays.asList(args).subList(1, args.length));
        boolean layout = enabled.remove("layout");
        boolean forceEmoji = enabled.remove("emoji-renamed");
        boolean hasSelector = enabled.remove("emoji-ambiguous") || forceEmoji;
        enabled.remove("emoji-missing");
        // Without a provider check that accepts the keyboard, the image diagnostics must say so.
        boolean refused = !enabled.remove("trusted") && enabled.contains("useImages");
        int getters = 0;
        int matched = 0;
        int bridges = 0;
        var hooks = new HashMap<String, Integer>();
        var flags = new HashMap<String, Boolean>();
        for (String file : container.getDexEntryNames()) {
            for (var c : container.getEntry(file).getDexFile().getClasses()) {
                if (c.getType().equals("Lfixture/Selector;")) {
                    for (var m : c.getMethods()) {
                        if (!Set.of("version", "decoy").contains(m.getName())) continue;
                        var it = m.getImplementation().getInstructions().iterator();
                        boolean forced = it.next() instanceof ReferenceInstruction ref
                                && ref.getReference() instanceof StringReference literal
                                && literal.getString().equals("EMOJI_17_0")
                                && it.next().getOpcode() == Opcode.RETURN_OBJECT;
                        if (forced != (forceEmoji && m.getName().equals("version")))
                            throw new AssertionError("Unexpected Emoji 17 change in " + m);
                        getters++;
                    }
                }
                if (c.getType().equals("Lcom/samsung/android/honeyboard/service/Row;")) {
                    for (var m : c.getMethods()) {
                        if (!m.getName().equals("<init>")) continue;
                        var impl = m.getImplementation();
                        for (var insn : impl.getInstructions()) {
                            if (insn instanceof ReferenceInstruction ref && ref.getReference() instanceof MethodReference call
                                    && call.getDefiningClass().equals("Lorg/ungoogled/samsungkeyboard/Languages;")
                                    && call.getName().equals("preloaded")) {
                                var invoke = (FiveRegisterInstruction) insn;
                                if (invoke.getRegisterD() != impl.getRegisterCount() - 2)
                                    throw new AssertionError("Wrong language flag");
                                matched++;
                            }
                        }
                    }
                }
                if (c.getType().equals("Lorg/ungoogled/samsungkeyboard/ClipBridge;")) {
                    for (var m : c.getMethods()) {
                        if (!m.getName().equals("refusesOwnCalls")) continue;
                        var first = m.getImplementation().getInstructions().iterator().next();
                        if (!(first instanceof NarrowLiteralInstruction value) || (value.getNarrowLiteral() == 1) != refused)
                            throw new AssertionError("Wrong provider trust, expected refused " + refused);
                        bridges++;
                    }
                }
                boolean bar = c.getType().equals("Lorg/ungoogled/samsungkeyboard/SamsungCandidates;");
                if (!bar && !IME.equals(c.getType()) && !LOCAL.equals(c.getType())) continue;
                for (var m : c.getMethods()) {
                    if (m.getImplementation() == null) continue;
                    var code = m.getImplementation().getInstructions();
                    if (bar || LOCAL.equals(c.getType())) {
                        for (var instruction : code) {
                            if (instruction instanceof ReferenceInstruction ref && ref.getReference() instanceof MethodReference call
                                    && Set.of("setCandidatesViewShown", "setCandidatesView", "hideWindow", "showWindow").contains(call.getName()))
                                throw new AssertionError("Recursive IME window control " + call);
                        }
                    }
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
        if (bridges != 1) throw new AssertionError("Clipboard bridges: " + bridges);
        if (matched != (layout ? 1 : 0)) throw new AssertionError("Layout hooks: " + matched);
        if (getters != (hasSelector ? 2 : 0)) throw new AssertionError("Emoji getters: " + getters);
        var expected = Map.of("onStartInput/begin", 1, "onStartInputView/start", 1, "onFinishInput/clear", 1,
                "onFinishInputView/clear", 1, "onUpdateSelection/changed", 1,
                "onWindowHidden/clear", 1, "onComputeInsets/insets", 1);
        if (!hooks.equals(enabled.isEmpty() ? Map.of() : expected)) throw new AssertionError(hooks);
        if (!enabled.isEmpty() && !flags.keySet().equals(FLAGS)) throw new AssertionError(flags);
        flags.forEach((name, active) -> {
            if (enabled.contains(name) != active) throw new AssertionError("Expected " + enabled + ", got " + flags);
        });
    }
}
