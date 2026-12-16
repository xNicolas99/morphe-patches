import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.iface.instruction.*;
import java.io.File;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Run on a locally patched 594075400. Simulate both values of Samsung's UI night check. */
public class ThemePickerChecks {
    private static final String NIGHT = "Lml/o0;->a(Landroid/content/Context;)Z";
    private static final String FOCUS = "Lcom/samsung/android/honeyboard/settings/styleandlayout/theme/" +
            "KeyboardThemesSettings;->onWindowFocusChanged(Z)V";
    private static final String ENABLED = "Lx60/a;->R(Landroid/content/Context;)Z";
    private static final String SUMMARY = "Lx60/d;->q(Landroid/content/Context;Z)Lx60/c;";
    private static final Map<String, Integer> OFFSETS = Map.of(ENABLED, 44, SUMMARY, 9, FOCUS, 5);

    public static void main(String[] args) throws Exception {
        boolean kosmic = switch (args[1]) {
            case "kosmic" -> true;
            case "stock" -> false;
            default -> throw new IllegalArgumentException("Expected kosmic or stock");
        };
        var apk = DexFileFactory.loadDexContainer(new File(args[0]), Opcodes.getDefault());
        Set<String> missing = new HashSet<>(OFFSETS.keySet());
        int other = 0;
        for (String file : apk.getDexEntryNames()) {
            for (var c : apk.getEntry(file).getDexFile().getClasses()) {
                for (var m : c.getMethods()) {
                    if (m.getImplementation() == null) continue;
                    var it = m.getImplementation().getInstructions().iterator();
                    while (it.hasNext()) {
                        var i = it.next();
                        if (i.getOpcode() != Opcode.INVOKE_STATIC ||
                                !((ReferenceInstruction) i).getReference().toString().equals(NIGHT)) continue;
                        String id = m.toString();
                        var result = it.next();
                        if (!OFFSETS.containsKey(id)) {
                            if (result.getOpcode() != Opcode.MOVE_RESULT) throw new AssertionError(id);
                            other++;
                            continue;
                        }
                        if (!missing.remove(id)) throw new AssertionError("Repeated check " + id);
                        if (result.getOpcode() != (kosmic ? Opcode.CONST_4 : Opcode.MOVE_RESULT))
                            throw new AssertionError("Unexpected result in " + id);
                        var branch = it.next();
                        if (((OneRegisterInstruction) result).getRegisterA() != ((OneRegisterInstruction) branch).getRegisterA()
                                || ((OffsetInstruction) branch).getCodeOffset() != OFFSETS.get(id)
                                || branch.getOpcode() != (id.equals(ENABLED) ? Opcode.IF_NEZ : Opcode.IF_EQZ))
                            throw new AssertionError("Branch drift " + id);
                        for (int night = 0; night <= 1; night++) {
                            int value = kosmic ? ((NarrowLiteralInstruction) result).getNarrowLiteral() : night;
                            boolean jump = branch.getOpcode() == Opcode.IF_NEZ ? value != 0 : value == 0;
                            boolean blocked = id.equals(ENABLED) ? jump : !jump;
                            if (blocked != (night == 1 && !kosmic)) throw new AssertionError("Theme UI " + id);
                        }
                    }
                }
            }
        }
        if (!missing.isEmpty() || other != 8) throw new AssertionError("Missing " + missing + ", others " + other);
        System.out.println(args[1] + " day/night menu, summary and focus branches verified. 8 other calls retained.");
    }
}
