package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import org.ungoogled.patches.samsungkeyboard.SamsungKeyboardConstants.COMPATIBILITY_SAMSUNG_KEYBOARD
import org.ungoogled.patches.samsungkeyboard.sboard.instructions
import org.ungoogled.patches.samsungkeyboard.sboard.isStatic
import org.ungoogled.patches.samsungkeyboard.sboard.string

/**
 * Honeyboard 594075400 selects several native tables using a single version getter. In the
 * compatibility profile SEM_PLATFORM_INT is 140000, but Samsung selects Emoji 17 from 170500.
 * Select only the existing catalog. Keep the platform value and all unrelated switches intact.
 */
@Suppress("unused")
val emojiPickerPatch = bytecodePatch(
    name = "Emoji 17 picker",
    description = "Selects Samsung’s built-in Emoji 17 keyboard and skin tone tables. Requires a compatible system emoji font. Tested on build 594075400.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD)
    execute {
        val versions = listOf("EMOJI_17_0", "EMOJI_16_0", "EMOJI_15_1", "EMOJI_14_0", "EMOJI_13_1")
        val sources = mutableListOf<Pair<String, String>>()
        var categories = 0
        classDefForEach { owner ->
            for (method in owner.methods) {
                if (method.isStatic || method.parameterTypes.isNotEmpty()) continue
                when (method.returnType) {
                    "Ljava/lang/String;" -> {
                        val code = method.instructions()
                        if (code.mapNotNull { it.string() } != versions) continue
                        if (code.count { it.opcode == Opcode.RETURN_OBJECT } != versions.size) continue
                        sources += owner.type to method.name
                    }
                    "Ljava/util/List;", "Ljava/util/Map;" -> {
                        val labels = method.instructions().mapNotNull { it.string() }
                        if (versions.first() in labels && versions[1] in labels) categories++
                    }
                }
            }
        }
        val (type, name) = sources.singleOrNull()
            ?: throw PatchException("No unique Samsung Emoji 17 catalog selector. Disable Emoji 17 picker for this APK.")
        if (categories < 8) throw PatchException("Incomplete Samsung Emoji 17 tables. Disable Emoji 17 picker for this APK.")
        val selector = mutableClassDefBy(type).methods.single {
            it.name == name && it.returnType == "Ljava/lang/String;" && it.parameterTypes.isEmpty()
        }
        if (selector.implementation!!.registerCount < 2) throw PatchException("No local register for the emoji selector")
        selector.addInstructions(0, "const-string v0, \"EMOJI_17_0\"\nreturn-object v0")
    }
}
