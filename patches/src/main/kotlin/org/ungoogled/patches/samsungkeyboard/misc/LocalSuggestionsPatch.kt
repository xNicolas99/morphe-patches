package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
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
private const val LOCAL = "Lorg/ungoogled/samsungkeyboard/LocalSuggestions;"

private val localWords = resourcePatch(description = "Adds public-domain word lists and attribution.") {
    execute {
        for (file in listOf("de.txt", "en.txt", "LICENSE", "NOTICE.txt")) {
            val stream = SamsungKeyboardConstants::class.java.classLoader.getResourceAsStream("samsungkeyboard/words/$file")
                ?: throw PatchException("Missing local dictionary asset $file")
            stream.use { input ->
                val target = get("assets/local_words/$file")
                if (target.exists()) throw PatchException("Refusing to overwrite local_words/$file")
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
        val next = base?.let(parent) ?: throw PatchException("Cannot verify IME parent $base")
        if (next.type == type || next in ancestors) throw PatchException("Invalid IME hierarchy")
        ancestors += next
        base = next.superclass
    }
    for (owner in ancestors + this) {
        for (m in owner.methods) {
            if (m.name == "onCreateCandidatesView" || m.implementation?.instructions?.any {
                val ref = (it as? ReferenceInstruction)?.reference as? MethodReference
                ref?.name == "setCandidatesView" || ref?.name == "setCandidatesViewShown"
            } == true) throw PatchException("The keyboard manages Android's candidate view. Disable Local word completion.")
        }
    }

    fun hook(name: String, parameters: List<String>, call: String) {
        fun ClassDef.find() = methods.singleOrNull { m ->
            m.name == name && m.returnType == "V" && m.parameterTypes.map(CharSequence::toString) == parameters
        }
        val declared = find()
        val inherited = ancestors.firstNotNullOfOrNull { it.find() }
        if (declared != null) {
            val target = methods.single { it == declared }
            if (target.implementation == null || AccessFlags.STATIC.isSet(target.accessFlags)) {
                throw PatchException("Invalid IME callback $name")
            }
            target.addInstruction(0, call)
        } else {
            if (inherited != null && (AccessFlags.FINAL.isSet(inherited.accessFlags) || inherited.implementation == null)) {
                throw PatchException("Cannot override $name")
            }
            val method = ImmutableMethod(type, name, parameters.map { ImmutableMethodParameter(it, null, null) },
                "V", AccessFlags.PUBLIC.value, null, null, MutableMethodImplementation(parameters.size + 1)).toMutable()
            val descriptor = parameters.joinToString("")
            val last = parameters.size
            method.addInstructions(0, "$call\ninvoke-super/range { p0 .. p$last }, $superclass->$name($descriptor)V\nreturn-void")
            if (method.implementation!!.instructions.size != 3 || !methods.add(method)) {
                throw PatchException("Could not install IME callback $name")
            }
        }
    }
    val clear = "invoke-static/range { p0 .. p0 }, $LOCAL->clear($IME)V"
    hook("onStartInput", listOf("Landroid/view/inputmethod/EditorInfo;", "Z"), clear)
    hook("onFinishInputView", listOf("Z"), clear)
    hook("onFinishInput", emptyList(), clear)
    hook("onUpdateSelection", List(6) { "I" }, "invoke-static/range { p0 .. p4 }, $LOCAL->changed($IME" + "IIII)V")
}

@Suppress("unused")
val localSuggestionsPatch = bytecodePatch(
    name = "Local word completion",
    description = "Experimental German and English prefix suggestions in Android's candidate row. Tap to complete. No Samsung models, learning or automatic replacements.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD)
    dependsOn(localWords)
    extendWith(SAMSUNG_KEYBOARD_EXTENSION)
    execute {
        mutableClassDefBy(SERVICE).addLocalSuggestions { classDefByOrNull(it) }
    }
}
