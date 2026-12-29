package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import org.ungoogled.patches.samsungkeyboard.sboard.addDictation
import java.util.WeakHashMap
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import org.ungoogled.patches.shared.addInstructionsAtLabel
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import org.ungoogled.patches.samsungkeyboard.SamsungKeyboardConstants
import org.ungoogled.patches.samsungkeyboard.SamsungKeyboardConstants.COMPATIBILITY_SAMSUNG_KEYBOARD

private const val SERVICE = "Lcom/samsung/android/honeyboard/service/HoneyBoardService;"
private const val IME = "Landroid/inputmethodservice/InputMethodService;"
private const val INSETS = "Landroid/inputmethodservice/InputMethodService\$Insets;"
private const val LOCAL = "Lorg/ungoogled/samsungkeyboard/LocalSuggestions;"

private val localWords = resourcePatch(description = "Adds DE/EN dictionaries, context predictions and licenses.") {
    execute {
        for (file in listOf("de.txt", "en.txt", "context.txt", "LICENSE", "NOTICE.txt", "GPL-3.txt", "SCOWL.txt")) {
            val stream = SamsungKeyboardConstants::class.java.classLoader.getResourceAsStream("samsungkeyboard/words/$file")
                ?: throw PatchException("[HB-LS-001] Missing local dictionary asset $file")
            stream.use { input ->
                val target = get("assets/local_words/$file")
                if (target.exists()) throw PatchException("[HB-LS-002] Refusing to overwrite local_words/$file")
                target.parentFile.mkdirs()
                target.outputStream().use { input.copyTo(it) }
            }
        }
    }
}

/** Hook only public IME callbacks. Preserve existing bodies and dispatch inherited calls to the direct parent. */
internal fun MutableClass.addLocalSuggestions(parent: (String) -> ClassDef?) {
    val ancestors = mutableListOf<ClassDef>()
    var base = superclass
    while (base != IME) {
        val next = base?.let(parent) ?: throw PatchException("[HB-LS-003] Cannot verify IME parent $base")
        if (next.type == type || next in ancestors) throw PatchException("[HB-LS-004] Invalid IME hierarchy")
        ancestors += next
        base = next.superclass
    }
    for (owner in ancestors + this) {
        for (m in owner.methods) {
            if (m.name == "onCreateCandidatesView" || m.implementation?.instructions?.any {
                val ref = (it as? ReferenceInstruction)?.reference as? MethodReference
                ref?.name == "setCandidatesView" || ref?.name == "setCandidatesViewShown"
            } == true) throw PatchException("[HB-LS-005] The keyboard manages Android's candidate view. Disable Local word completion.")
        }
    }

    fun hook(name: String, parameters: List<String>, call: String, after: Boolean = false) {
        fun ClassDef.find() = methods.singleOrNull { m ->
            m.name == name && m.returnType == "V" && m.parameterTypes.map(CharSequence::toString) == parameters
        }
        val declared = find()
        val inherited = ancestors.firstNotNullOfOrNull { it.find() }
        if (declared != null) {
            val target = methods.single { it == declared }
            if (target.implementation == null || AccessFlags.STATIC.isSet(target.accessFlags)) {
                throw PatchException("[HB-LS-006] Invalid IME callback $name")
            }
            if (after) {
                // Honeyboard replaces Android's insets and recycles p0. Only use the unmodified last
                // argument, at the common return label, after the vendor has finished calculating.
                val body = target.implementation!!
                val arg = body.registerCount - 1
                val code = body.instructions
                if (code.any { insn ->
                        insn.opcode.setsRegister() && ((insn as? OneRegisterInstruction)?.registerA
                            ?: arg) >= arg - (if (insn.opcode.setsWideRegister()) 1 else 0)
                    }) throw PatchException("[HB-LS-007] Honeyboard reuses the Insets parameter")
                val ends = code.indices.filter { code[it].opcode == Opcode.RETURN_VOID }
                if (ends.isEmpty()) throw PatchException("[HB-LS-008] No return in onComputeInsets")
                for (i in ends.reversed()) target.addInstructionsAtLabel(i, call)
            } else {
                target.addInstruction(0, call)
            }
        } else {
            if (inherited != null && (AccessFlags.FINAL.isSet(inherited.accessFlags) || inherited.implementation == null)) {
                throw PatchException("[HB-LS-009] Cannot override $name")
            }
            val method = ImmutableMethod(type, name, parameters.map { ImmutableMethodParameter(it, null, null) },
                "V", AccessFlags.PUBLIC.value, null, null, MutableMethodImplementation(parameters.size + 1)).toMutable()
            val descriptor = parameters.joinToString("")
            val last = parameters.size
            val original = "invoke-super/range { p0 .. p$last }, $superclass->$name($descriptor)V"
            method.addInstructions(0, if (after) "$original\n$call\nreturn-void" else "$call\n$original\nreturn-void")
            if (method.implementation!!.instructions.size != 3 || !methods.add(method)) {
                throw PatchException("[HB-LS-010] Could not install IME callback $name")
            }
        }
    }
    val clear = "invoke-static/range { p0 .. p0 }, $LOCAL->clear($IME)V"
    hook("onStartInput", listOf("Landroid/view/inputmethod/EditorInfo;", "Z"),
        "invoke-static/range { p0 .. p2 }, $LOCAL->begin(${IME}Landroid/view/inputmethod/EditorInfo;Z)V")
    hook("onStartInputView", listOf("Landroid/view/inputmethod/EditorInfo;", "Z"),
        "invoke-static/range { p0 .. p0 }, $LOCAL->start($IME)V")
    hook("onFinishInputView", listOf("Z"), clear)
    hook("onFinishInput", emptyList(), clear)
    hook("onWindowHidden", emptyList(), clear)
    hook("onComputeInsets", listOf(INSETS), "invoke-static/range { p1 .. p1 }, $LOCAL->insets($INSETS)V", after = true)
    hook("onUpdateSelection", List(6) { "I" }, "invoke-static/range { p0 .. p4 }, $LOCAL->changed($IME" + "IIII)V")
}

// Morphe resolves this dependency once, even if several optional controls are enabled.
private val localBar = bytecodePatch(description = "Connects optional keyboard controls to Android IME sessions.") {
    extendWith(SAMSUNG_KEYBOARD_EXTENSION)
    execute {
        mutableClassDefBy(SERVICE).addLocalSuggestions { classDefByOrNull(it) }
    }
}

private fun BytecodePatchContext.enableLocal(flag: String, owner: String = LOCAL) {
    val method = mutableClassDefBy(owner).methods.singleOrNull {
        it.name == flag && it.returnType == "Z" && it.parameterTypes.isEmpty() && AccessFlags.STATIC.isSet(it.accessFlags)
    } ?: throw PatchException("[HB-LS-011] Missing local keyboard option $flag")
    if ((method.implementation?.registerCount ?: 0) < 1) throw PatchException("[HB-LS-012] No register for $flag")
    method.addInstructions(0, "const/4 v0, 0x1\nreturn v0")
}

private val privacyModes = WeakHashMap<BytecodePatchContext, Boolean>()

internal fun BytecodePatchContext.checkLocalPrivacy(incognito: Boolean) {
    synchronized(privacyModes) {
        if (privacyModes.put(this, incognito)?.let { it != incognito } == true)
            throw PatchException("[HB-LS-013] Choose either Always incognito or Personal local dictionary.")
    }
}

val localSuggestionsPatch = bytecodePatch(
    name = "Local word completion",
    description = "Keeps a steady row for German and English suggestions from the first letter. Offers punctuation when no suggestion fits. Works offline.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD)
    dependsOn(localWords, localBar)
    val preferSamsungBar = booleanOption(
        key = "preferSamsungBar", default = false, required = true,
        title = "Prefer Samsung suggestion bar",
        description = "Experimental on 5.9.40.75. Use the visible Samsung row when empty, otherwise use the extra keyboard row.",
    )
    execute {
        enableLocal("useWords")
        if (preferSamsungBar.value == true) bindCandidateHolder()
    }
}

@Suppress("unused")
val localCorrectionPatch = bytecodePatch(
    name = "Local autocorrect",
    description = "Corrects selected high-confidence typos after a space on Android 14+. Includes Local word completion. Tap the undo suggestion to revert.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD)
    dependsOn(localSuggestionsPatch)
    execute { enableLocal("useAuto") }
}

@Suppress("unused")
val personalWordsPatch = bytecodePatch(
    name = "Personal local dictionary",
    description = "Tap + to save individual words on this device or − to remove them. Includes Local word completion. Incompatible with Always incognito.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD)
    dependsOn(localSuggestionsPatch)
    execute {
        checkLocalPrivacy(false)
        enableLocal("usePersonal")
    }
}

@Suppress("unused")
val localKeyboardMicPatch = bytecodePatch(
    name = "On-device keyboard microphone",
    description = "Adds a keyboard microphone for offline German or US English dictation with confirmation. Requires a local speech service and microphone access.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD)
    dependsOn(localBar, resourcePatch {
        execute {
            document("AndroidManifest.xml").use { manifest ->
                addDictation(manifest, selectionAction = false) { throw PatchException("[HB-LS-014] $it") }
            }
        }
    })
    val samsungNavigationMic = booleanOption(
        key = "samsungNavigationMic", default = false, required = true,
        title = "Use Samsung navigation microphone",
        description = "Experimental on build 594075400. Open the offline dialog from Samsung’s navigation mic when available. Keep the extra button.",
    )
    execute {
        enableLocal("useMic")
        if (samsungNavigationMic.value == true) bindNavigationMic()
    }
}

@Suppress("unused")
val imageClipPatch = bytecodePatch(
    name = "Paste clipboard images",
    description = "Save copied images and recent screenshots in Samsung’s clipboard. Tap the central preview to open history. Paste sensitive plain text once within 60 seconds without saving it to history. Hold the clipboard title for settings.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD)
    dependsOn(localBar, resourcePatch {
        execute {
            document("AndroidManifest.xml").use { manifest ->
                val root = manifest.documentElement
                val app = root.getElementsByTagName("application").item(0)
                    ?: throw PatchException("[HB-CL-001] Missing keyboard application")
                app.appendChild(manifest.createElement("activity").apply {
                    setAttribute("android:name", "org.ungoogled.samsungkeyboard.ClipPicker")
                    setAttribute("android:exported", "false")
                    setAttribute("android:excludeFromRecents", "true")
                    setAttribute("android:theme", "@android:style/Theme.Translucent.NoTitleBar")
                })
                app.appendChild(manifest.createElement("provider").apply {
                    setAttribute("android:name", "org.ungoogled.samsungkeyboard.ClipProvider")
                    setAttribute("android:authorities", root.getAttribute("package") + ".hb.clipimages")
                    setAttribute("android:exported", "false")
                    setAttribute("android:grantUriPermissions", "true")
                })
            }
        }
    })
    execute { enableLocal("useImages") }
    // Samsung's clipboard provider trusts Samsung's signature. Only Enable non-One UI ROM support adds the keyboard
    // itself. Without that hook the hand-off still runs, and the local diagnostics say that it is probably refused.
    finalize {
        var trusted = false
        classDefForEach { c ->
            if (!trusted && !c.type.startsWith("Lorg/ungoogled/")) trusted = c.methods.any { m ->
                m.returnType == "Z" && m.parameterTypes.map(CharSequence::toString) == listOf("Landroid/content/Context;", "Ljava/lang/String;") &&
                    m.implementation?.instructions?.any {
                        ((it as? ReferenceInstruction)?.reference as? MethodReference)?.let { call ->
                            call.definingClass == "Lorg/ungoogled/samsungkeyboard/LocalClipboard;" && call.name == "isSelf"
                        } == true
                    } == true
            }
        }
        if (!trusted) enableLocal("refusesOwnCalls", "Lorg/ungoogled/samsungkeyboard/ClipBridge;")
    }
}
