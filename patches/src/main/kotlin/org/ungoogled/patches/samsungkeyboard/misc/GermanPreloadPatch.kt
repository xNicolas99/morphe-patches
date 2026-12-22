package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.filePathOption
import app.morphe.patcher.patch.resourcePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import org.ungoogled.patches.samsungkeyboard.SamsungKeyboardConstants.COMPATIBILITY_SAMSUNG_KEYBOARD_594075400
import org.ungoogled.patches.samsungkeyboard.sboard.argumentRegisters
import org.ungoogled.patches.samsungkeyboard.sboard.call
import org.ungoogled.patches.samsungkeyboard.sboard.calls
import org.ungoogled.patches.samsungkeyboard.sboard.instructions
import org.ungoogled.patches.samsungkeyboard.sboard.isStatic
import org.ungoogled.patches.samsungkeyboard.sboard.key
import org.ungoogled.patches.samsungkeyboard.sboard.mutable
import org.ungoogled.patches.samsungkeyboard.sboard.strings
import org.ungoogled.honeyboardexport.LanguagePackPolicy
import java.io.File
import java.io.IOException
import java.util.logging.Logger

// Scope the root and locale mapping to the private preload scan. Keep all availability checks.
internal val germanPreloadHook = bytecodePatch(description = "Offers private language packs to Honeyboard.") {
    extendWith(SAMSUNG_KEYBOARD_EXTENSION)
    execute {
        fun unsupported(): Nothing = throw PatchException(
            "[HB-LP-001] Unexpected language scanner. Select the unpatched Samsung Keyboard APK from storage (5.9.40.75, build 594075400, 134890556 bytes)."
        )
        val detected = packageMetadata.versionCode.toString().takeIf { it.matches(Regex("[0-9]{1,12}")) } ?: "unknown"
        if (detected != "594075400" || packageMetadata.versionName != "5.9.40.75") {
            throw PatchException(
                "[HB-LP-002] Selected APK build $detected. Choose Samsung Keyboard 5.9.40.75 build 594075400 (134890556 bytes) " +
                    "from storage instead of the cached APK. The language ZIP has not been opened."
            )
        }
        val owner = classDefByOrNull("Lo50/u;") ?: unsupported()
        val scan = owner.methods.singleOrNull { it.key() == "Lo50/u;->S()V" && !it.isStatic } ?: unsupported()
        val code = scan.instructions()
        if (owner.superclass != "Lo50/a;" || scan.implementation?.registerCount != 8 ||
            "loadPreloadLanguageList" !in scan.strings() ||
            "Lo50/a;->q()Landroid/content/Context;" !in owner.methods.flatMap { it.calls() } ||
            "Lo50/u;->Y(Ljava/lang/String;Ljava/lang/String;)Z" !in scan.calls() ||
            code.size <= 32 || code[8].opcode != Opcode.INVOKE_STATIC ||
            code[8].call() != "Lto/b;->g()Ljava/lang/String;" ||
            code[9].opcode != Opcode.MOVE_RESULT_OBJECT || (code[9] as? OneRegisterInstruction)?.registerA != 0 ||
            code[10].opcode != Opcode.NEW_INSTANCE || (code[10] as? OneRegisterInstruction)?.registerA != 2 ||
            code[11].call() != "Ljava/io/File;-><init>(Ljava/lang/String;)V" ||
            code[11].argumentRegisters() != listOf(2, 0) || code[12].call() != "Ljava/io/File;->listFiles()[Ljava/io/File;" ||
            code[31].call() != "Lo50/u;->Y(Ljava/lang/String;Ljava/lang/String;)Z" ||
            code[31].argumentRegisters() != listOf(7, 0, 5) || code[32].opcode != Opcode.MOVE_RESULT ||
            (code[32] as? OneRegisterInstruction)?.registerA != 5
        ) unsupported()
        val register = owner.methods.singleOrNull {
            it.key() == "Lo50/u;->Y(Ljava/lang/String;Ljava/lang/String;)Z" && !it.isStatic
        } ?: unsupported()
        val registration = register.instructions()
        if (register.implementation?.registerCount != 7 || registration.size < 75 ||
            registration[0].opcode != Opcode.INVOKE_STATIC ||
            registration[0].call() != "Lo50/p;->d(Ljava/lang/String;)Ljava/lang/String;" ||
            registration[0].argumentRegisters() != listOf(6) ||
            registration[1].opcode != Opcode.MOVE_RESULT_OBJECT ||
            (registration[1] as? OneRegisterInstruction)?.registerA != 0 ||
            registration[3].call() != "Lo50/u;->P(Ljava/lang/String;)Ljava/lang/String;" ||
            registration[3].argumentRegisters() != listOf(4, 0) ||
            registration[5].call() != "Lo50/u;->N(Ljava/lang/String;)Ljava/lang/String;" ||
            registration[5].argumentRegisters() != listOf(4, 0) ||
            registration[14].call() != "Lgi/w;->e(Ljava/lang/String;Ljava/lang/String;)I" ||
            registration[52].argumentRegisters() != listOf(3, 5) ||
            registration[53].argumentRegisters() != listOf(3, 6) ||
            registration[72].call() != "Lo50/p;->c(Ljava/lang/String;Lcom/samsung/android/honeyboard/base/languagepack/language/Language;)Ljava/lang/String;"
        ) unsupported()
        // Only v0 (locale lookup) changes. p1 and p2 stay intact for Samsung's path construction.
        mutable(register).addInstructions(2, """
            invoke-static {p1, p2, v0}, Lorg/ungoogled/samsungkeyboard/GermanPreload;->locale(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;
            move-result-object v0
        """.trimIndent())
        // Observe the result of Y without changing it or copying a path into the log.
        mutable(scan).addInstructions(33, """
            invoke-static {v0, v5}, Lorg/ungoogled/samsungkeyboard/GermanPreload;->registration(Ljava/lang/String;Z)V
        """.trimIndent())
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
    name = "Import Samsung language packs",
    description = "Choose the original 134890556-byte APK, build 594075400. Imports Galaxy SwiftKey packs with numbered parts and configuration-based filename checks. No models included. Experimental.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD_594075400)
    dependsOn(germanPreloadHook)
    val source = filePathOption(
        key = "germanModel",
        title = "Language pack ZIP",
        description = "Choose Honeyboard-Sprachen.zip or your existing Honeyboard-DE-TF.zip. Keep the ZIP and resulting APK private.",
        allowedExtensions = listOf("zip"),
        required = true,
    )
    execute {
        val path = source.value?.takeIf { it.isNotBlank() }
            ?: throw PatchException("[HB-LP-003] Select your Language pack ZIP or disable Import Samsung language packs.")
        val count = try {
            val catalog = get("res/raw/language.json")
            if (!catalog.isFile) throw PatchException("[HB-LP-004] The selected APK has no Samsung language catalog.")
            val languages = catalog.inputStream().use { LanguagePackPolicy.catalog(it) }
            Logger.getLogger("SamsungKeyboard").info("Samsung language catalog: ${languages.size} identifiers.")
            packageGermanModel(File(path), languages) { get("assets/honeyboard_de/$it") }
        } catch (_: IOException) {
            throw PatchException("[HB-LP-005] Cannot read the Language pack ZIP or write the private assets. Check file access and space.")
        }
        Logger.getLogger("SamsungKeyboard").info("Galaxy language packs embedded: $count. Native model loading needs an offline device test.")
    }
}
