import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import java.io.File;
import java.util.HashSet;
import java.util.Map;

/** Check the panel, both theme paths and the refresh bridge on a locally patched 594075400 APK. */
public class DesignControlsChecks {
    private static final String RUNTIME = "Lorg/ungoogled/samsungkeyboard/KosmicRuntime;";
    private static final String STYLE = RUNTIME + "->style(Ljava/lang/Object;Landroid/content/Context;I)I";
    private static final String FRAGMENT = "Lcom/samsung/android/honeyboard/settings/styleandlayout/theme/" +
            "KeyboardThemesFragment;->onCreateView(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;" +
            "Landroid/os/Bundle;)Landroid/view/View;";
    private static final Map<String, String> CALLS = Map.of(
            FRAGMENT, "Lorg/ungoogled/samsungkeyboard/KosmicSettings;->attach(Landroid/view/View;)V",
            "Lfg/f;->f()Landroid/content/Context;", STYLE,
            "Lfg/f;->h(Landroid/content/Context;I)V", STYLE,
            RUNTIME + "->refresh(Ljava/lang/Object;IZ)V", "Lfg/f;->access$updateThemeContext(Lfg/f;IZ)V");

    public static void main(String[] args) throws Exception {
        boolean enabled = switch (args[1]) {
            case "kosmic" -> true;
            case "stock" -> false;
            default -> throw new IllegalArgumentException("Expected kosmic or stock");
        };
        var apk = DexFileFactory.loadDexContainer(new File(args[0]), Opcodes.getDefault());
        var missing = new HashSet<>(CALLS.keySet());
        var found = new HashSet<String>();
        for (String file : apk.getDexEntryNames()) {
            for (var c : apk.getEntry(file).getDexFile().getClasses()) {
                for (var m : c.getMethods()) {
                    if (m.getImplementation() == null) continue;
                    String id = m.toString();
                    String target = CALLS.get(id);
                    if (target == null) continue;
                    found.add(id);
                    for (var i : m.getImplementation().getInstructions()) {
                        if (i.getOpcode() != Opcode.INVOKE_STATIC ||
                                !target.equals(((ReferenceInstruction) i).getReference().toString())) continue;
                        if (!enabled || !missing.remove(id)) throw new AssertionError("Unexpected call in " + id);
                    }
                }
            }
        }
        if (enabled && !missing.isEmpty()) throw new AssertionError("Missing calls in " + missing);
        if (!found.contains(FRAGMENT) || !found.contains("Lfg/f;->f()Landroid/content/Context;") ||
                !found.contains("Lfg/f;->h(Landroid/content/Context;I)V"))
            throw new AssertionError("Missing original Samsung methods");
        System.out.println("Design controls verified for " + args[1]);
    }
}
