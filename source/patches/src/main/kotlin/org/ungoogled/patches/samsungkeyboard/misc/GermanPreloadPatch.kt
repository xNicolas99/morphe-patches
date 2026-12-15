package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.filePathOption
import app.morphe.patcher.patch.resourcePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import org.ungoogled.patches.samsungkeyboard.SamsungKeyboardConstants.COMPATIBILITY_SAMSUNG_KEYBOARD
import org.ungoogled.patches.samsungkeyboard.sboard.argumentRegisters
import org.ungoogled.patches.samsungkeyboard.sboard.call
import org.ungoogled.patches.samsungkeyboard.sboard.calls
import org.ungoogled.patches.samsungkeyboard.sboard.instructions
import org.ungoogled.patches.samsungkeyboard.sboard.isStatic
import org.ungoogled.patches.samsungkeyboard.sboard.key
import org.ungoogled.patches.samsungkeyboard.sboard.mutable
import org.ungoogled.patches.samsungkeyboard.sboard.strings
import java.io.File
import java.io.IOException
import java.util.logging.Logger

// Only change the root supplied to the stock preload scan, never the download or readiness checks.
private val germanPreloadHook = bytecodePatch(description = "Offers a private German preload folder to Honeyboard.") {
    extendWith(SAMSUNG_KEYBOARD_EXTENSION)
    execute {
        fun unsupported(): Nothing = throw PatchException(
            "German model import needs the original 5.9.40.75 (594075400) preload scanner. Disable this patch."
        )
        if (packageMetadata.versionCode != "594075400" || packageMetadata.versionName != "5.9.40.75") unsupported()
        val owner = classDefByOrNull("Lo50/u;") ?: unsupported()
        val scan = owner.methods.singleOrNull { it.key() == "Lo50/u;->S()V" && !it.isStatic } ?: unsupported()
        val code = scan.instructions()
        if (owner.superclass != "Lo50/a;" || scan.implementation?.registerCount != 8 ||
            "loadPreloadLanguageList" !in scan.strings() ||
            "Lo50/a;->q()Landroid/content/Context;" !in owner.methods.flatMap { it.calls() } ||
            "Lo50/u;->Y(Ljava/lang/String;Ljava/lang/String;)Z" !in scan.calls() ||
            code.size <= 13 || code[8].opcode != Opcode.INVOKE_STATIC ||
            code[8].call() != "Lto/b;->g()Ljava/lang/String;" ||
            code[9].opcode != Opcode.MOVE_RESULT_OBJECT || (code[9] as? OneRegisterInstruction)?.registerA != 0 ||
            code[10].opcode != Opcode.NEW_INSTANCE || (code[10] as? OneRegisterInstruction)?.registerA != 2 ||
            code[11].call() != "Ljava/io/File;-><init>(Ljava/lang/String;)V" ||
            code[11].argumentRegisters() != listOf(2, 0) || code[12].call() != "Ljava/io/File;->listFiles()[Ljava/io/File;"
        ) unsupported()
        // v2 is overwritten by new-instance immediately afterwards. v0 remains the path used by Y().
        mutable(scan).addInstructions(10, """
            invoke-virtual {p0}, Lo50/a;->q()Landroid/content/Context;
            move-result-object v2
            invoke-static {v2, v0}, Lorg/ungoogled/samsungkeyboard/GermanPreload;->root(Landroid/content/Context;Ljava/lang/String;)Ljava/lang/String;
            move-result-object v0
        """.trimIndent())
    }
}

@Suppress("unused")
val germanPreloadPatch = resourcePatch(
    name = "Import German Samsung model",
    description = "Experimental, build 594075400 only. Embeds your own Galaxy factory model in the private APK. No model included. Samsung engine support unverified.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD)
    dependsOn(germanPreloadHook)
    val source = filePathOption(
        key = "germanModel",
        title = "German factory model ZIP",
        description = "Choose the private Honeyboard-DE.zip exported from your own Galaxy. Never share the output APK.",
        allowedExtensions = listOf("zip"),
        required = true,
    )
    execute {
        val path = source.value?.takeIf { it.isNotBlank() }
            ?: throw PatchException("Select your German factory model ZIP or disable Import German Samsung model.")
        try {
            packageGermanModel(File(path)) { get("assets/honeyboard_de/$it") }
        } catch (_: IOException) {
            throw PatchException("Cannot read the German factory model ZIP or write the private assets. Check file access and space.")
        }
        Logger.getLogger("SamsungKeyboard").info("German preload packaged. Native model loading needs an offline device test.")
    }
}
