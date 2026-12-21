import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Optional regression check against a locally patched 594075400 with non-One UI support enabled. */
public class Build594075400 {
    private static void expect(String name, int observed, int expected) {
        if (observed != expected) throw new AssertionError(name + " expected " + expected + ", got " + observed);
    }

    public static void main(String[] args) throws Exception {
        var options = Set.copyOf(Arrays.asList(args).subList(1, args.length));
        var container = DexFileFactory.loadDexContainer(new File(args[0]), Opcodes.getDefault());
        int downloads = 0, updates = 0, registrations = 0, errors = 0, flags = 0, logs = 0;
        // Eight additions without a skin-tone modifier in Unicode emoji-test.txt 17.0.
        var missing = new HashSet<>(Set.of("🫪", "🫯", "🫈", "🧑‍🩰", "🫍", "🛘", "🪊", "🪎"));
        int selectors = 0, categoryMethods = 0;
        int facePairs = 0;
        String ui = "Lcom/samsung/android/honeyboard/textboard/friends/emoticon/view/";
        Set<String> styles = new HashSet<>();
        if (options.contains("style") || options.contains("manager")) styles.addAll(Set.of(
                ui + "item/EmoticonItemView;->onFinishInflate",
                ui + "bubble/EmoticonBubbleView;->onFinishInflate", "Lwc0/a$a;->b", "Lvc0/e;->b"));
        int preload = 0, locale = 0, status = 0, begin = 0, mic = 0, stop = 0, samsung = 0, holders = 0;
        String local = "Lorg/ungoogled/samsungkeyboard/";
        for (String file : container.getDexEntryNames()) {
            for (var c : container.getEntry(file).getDexFile().getClasses()) {
                String type = c.getType();
                if (type.startsWith(ui) || type.startsWith("Lwc0/") || type.startsWith("Lvc0/")) {
                    for (var m : c.getMethods()) {
                        if (m.getImplementation() == null) continue;
                        for (var i : m.getImplementation().getInstructions()) {
                            if (!(i instanceof ReferenceInstruction ref) ||
                                    !(ref.getReference() instanceof MethodReference call) ||
                                    !call.getDefiningClass().equals(local + "GalaxyEmoji;")) continue;
                            if (!styles.remove(type + "->" + m.getName()) || !call.getName().equals("apply") ||
                                    i.getOpcode() != Opcode.INVOKE_STATIC) throw new AssertionError(m);
                            var args2 = (FiveRegisterInstruction) i;
                            boolean paint = type.equals("Lvc0/e;");
                            expect("Style arguments", args2.getRegisterCount(), paint ? 2 : 1);
                            expect("Style view register", args2.getRegisterC(), paint ? 8 : 0);
                            if (paint) expect("Style paint register", args2.getRegisterD(), 1);
                        }
                    }
                }
                if (type.startsWith("Lrc0/")) {
                    for (var m : c.getMethods()) {
                        if (m.getImplementation() == null) continue;
                        String previous = null;
                        for (var i : m.getImplementation().getInstructions()) {
                            if (i instanceof ReferenceInstruction ref && ref.getReference() instanceof StringReference literal) {
                                if ("🥺".equals(previous) && "🥹".equals(literal.getString())) facePairs++;
                                previous = literal.getString();
                                missing.remove(literal.getString());
                            }
                        }
                    }
                }
                boolean service = type.endsWith("/honeyboard/service/HoneyBoardService;");
                boolean selector = type.equals("Llc0/c;");
                boolean tables = type.equals("Llc0/a;");
                boolean voice = type.endsWith("/icecone/multimodal/component/MultiModalVoiceComponent;");
                if (!voice && !selector && !tables && !service && !type.equals(local + "SamsungCandidates;") &&
                        !Set.of("Lo50/u;", "Lo50/c;", "Lo50/h;", "Lkl/e;", "Lm70/a;").contains(type)) continue;
                for (var m : c.getMethods()) {
                    if (m.getImplementation() == null) continue;
                    var code = m.getImplementation().getInstructions();
                    if (selector && m.getName().equals("a") && m.getReturnType().equals("Ljava/lang/String;")) {
                        var it = code.iterator();
                        var first = it.next();
                        var second = it.next();
                        boolean forced = first.getOpcode() == Opcode.CONST_STRING
                                && ((ReferenceInstruction) first).getReference() instanceof StringReference literal
                                && literal.getString().equals("EMOJI_17_0") && second.getOpcode() == Opcode.RETURN_OBJECT
                                && ((OneRegisterInstruction) first).getRegisterA() == ((OneRegisterInstruction) second).getRegisterA();
                        if (forced != options.contains("emoji")) throw new AssertionError("Unexpected Emoji 17 selector");
                        selectors++;
                    }
                    if (tables) {
                        for (var i : code) {
                            if (i instanceof ReferenceInstruction ref && ref.getReference() instanceof StringReference str
                                    && str.getString().equals("EMOJI_17_0")) {
                                categoryMethods++;
                                break;
                            }
                        }
                    }
                    if (service && m.getName().equals("onComputeInsets")) {
                        boolean vendor = false, ours = false;
                        for (var i : code) {
                            if (i instanceof ReferenceInstruction ref && ref.getReference() instanceof MethodReference call) {
                                if (call.getDefiningClass().equals("Ln60/d;") && call.getName().equals("y")) vendor = true;
                                if (call.getDefiningClass().equals(local + "LocalSuggestions;") && call.getName().equals("insets")) {
                                    if (!vendor || ours) throw new AssertionError("Insets callback order");
                                    expect("Insets register", ((RegisterRangeInstruction) i).getStartRegister(), 2);
                                    ours = true;
                                }
                            }
                            if (i.getOpcode() == Opcode.RETURN_VOID && (!vendor || ours != options.contains("row")))
                                throw new AssertionError("Insets callback missing or unexpected");
                        }
                    }
                    if (type.equals(local + "SamsungCandidates;") && m.getName().equals("holderId")) {
                        int id = ((NarrowLiteralInstruction) code.iterator().next()).getNarrowLiteral();
                        expect("Samsung candidate holder ID", id, options.contains("bar") ? 0x7f0a01d1 : 0);
                        holders++;
                    }
                    for (var instruction : code) {
                        if (!(instruction instanceof ReferenceInstruction ref) ||
                                !(ref.getReference() instanceof MethodReference call)) continue;
                        String key = call.getDefiningClass() + "->" + call.getName();
                        if (type.equals("Lo50/u;") && key.equals(local + "GermanPreload;->root")) {
                            if (!m.getName().equals("S")) throw new AssertionError(m);
                            var args2 = (FiveRegisterInstruction) instruction;
                            expect("Preload context", args2.getRegisterC(), 2);
                            expect("Preload path", args2.getRegisterD(), 0);
                            preload++;
                        }
                        if (type.equals("Lo50/u;") && key.equals(local + "GermanPreload;->locale")) {
                            if (!m.getName().equals("Y")) throw new AssertionError(m);
                            var localeCall = (FiveRegisterInstruction) instruction;
                            expect("Lookup root", localeCall.getRegisterC(), 5);
                            expect("Folder", localeCall.getRegisterD(), 6);
                            expect("Parsed language", localeCall.getRegisterE(), 0);
                            locale++;
                        }
                        if (type.equals("Lo50/u;") && key.equals(local + "GermanPreload;->registration")) {
                            if (!m.getName().equals("S")) throw new AssertionError(m);
                            var result = (FiveRegisterInstruction) instruction;
                            expect("Preload root", result.getRegisterC(), 0);
                            expect("Registration result", result.getRegisterD(), 5);
                            status++;
                        }
                        if (service && key.equals(local + "LocalSuggestions;->begin")) {
                            if (!m.getName().equals("onStartInput")) throw new AssertionError(m);
                            var range = (RegisterRangeInstruction) instruction;
                            expect("Begin argument count", range.getRegisterCount(), 3);
                            expect("Begin arguments", range.getStartRegister(), m.getImplementation().getRegisterCount() - 3);
                            begin++;
                        }
                        if (type.equals("Lkl/e;")) {
                            if (key.equals(local + "Downloads;->downloadAnswer")) {
                                if (!m.getName().equals("a")) throw new AssertionError(m);
                                downloads++;
                            }
                            if (key.equals(local + "Downloads;->updateAnswer")) {
                                if (!Set.of("h", "i").contains(m.getName())) throw new AssertionError(m);
                                updates++;
                            }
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
        if (!styles.isEmpty()) throw new AssertionError("Missing emoji style hooks " + styles);
        try (var apk = new java.util.zip.ZipFile(args[0])) {
            if ((apk.getEntry("assets/honeyboard_manager/languages") != null) != options.contains("manager"))
                throw new AssertionError("Unexpected manager state");
            if ((apk.getEntry("assets/honeyboard_emoji/emoji.ttf") != null) != options.contains("style"))
                throw new AssertionError("Unexpected emoji font state");
        }
        if (!missing.isEmpty()) throw new AssertionError("Missing Emoji 17 base entries " + missing);
        expect("Preload hook", preload, options.contains("preload") ? 1 : 0);
        expect("Preload locale", locale, options.contains("preload") ? 1 : 0);
        expect("Preload status", status, options.contains("preload") ? 1 : 0);
        expect("Restart hook", begin, options.contains("row") ? 1 : 0);
        expect("Emoji version methods", selectors, 1);
        expect("Emoji 17 category methods", categoryMethods, 9);
        expect("Pleading face followed by face holding back tears", facePairs, 1);
        expect("Language download observer", downloads, 1);
        expect("Language update observers", updates, 2);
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
