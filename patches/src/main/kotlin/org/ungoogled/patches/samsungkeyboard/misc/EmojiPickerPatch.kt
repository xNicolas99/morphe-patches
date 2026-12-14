package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.StringComparisonType
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.iface.Method
import org.ungoogled.patches.samsungkeyboard.SamsungKeyboardConstants.COMPATIBILITY_SAMSUNG_KEYBOARD
import org.ungoogled.patches.samsungkeyboard.sboard.calls
import org.ungoogled.patches.samsungkeyboard.sboard.key
import org.ungoogled.patches.samsungkeyboard.sboard.mutable
import org.ungoogled.patches.samsungkeyboard.sboard.strings
import java.util.logging.Logger

private const val EMOJI_17 = "EMOJI_17_0"

private fun Method.hasEmojiTables(): Boolean {
    val labels = strings()
    return EMOJI_17 in labels && "EMOJI_16_0" in labels
}

private fun Method.stringGetters() = calls().filter { it.endsWith("()Ljava/lang/String;") }

/**
 * On 594075400 Samsung gates Emoji 17 on SEM_PLATFORM_INT >= 170500. Follow the shared
 * getter from the category constructor and the separate emoji table initializers. Neither
 * the order of the getter's older versions nor the number of return sites is stable.
 */
@Suppress("unused")
val emojiPickerPatch = bytecodePatch(
    name = "Emoji 17 picker",
    description = "Selects Samsung’s built-in Emoji 17 tables. Requires a compatible font. Logs a warning and keeps the original picker if the tables cannot be verified.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD)
    execute {
        val log = Logger.getLogger("SamsungKeyboard")
        val categoryGetters = mutableSetOf<String>()
        val tableGetters = mutableSetOf<String>()
        var categories = 0

        for (owner in classDefByStrings(EMOJI_17, StringComparisonType.EQUALS).distinctBy { it.type }) {
            val methods = owner.methods.toList()
            val count = methods.count {
                it.parameterTypes.isEmpty() &&
                    (it.returnType == "Ljava/util/List;" || it.returnType == "Ljava/util/Map;") &&
                    it.hasEmojiTables()
            }
            categories = maxOf(categories, count)
            for (method in methods) {
                if (method.name == "<init>" && count >= 8) categoryGetters += method.stringGetters()
                if (method.name == "<clinit>" && method.hasEmojiTables()) tableGetters += method.stringGetters()
            }
        }

        val shared = categoryGetters.intersect(tableGetters)
        val selectors = shared.mapNotNull { key ->
            classDefByOrNull(key.substringBefore("->"))?.methods?.singleOrNull {
                it.key() == key && (it.implementation?.registerCount ?: 0) > 0 && it.hasEmojiTables()
            }
        }
        val selector = selectors.singleOrNull()
        if (selector == null) {
            log.warning(
                "Emoji 17 skipped. Original picker retained. Categories=$categories, " +
                    "shared getters=${shared.size}, verified selectors=${selectors.size}."
            )
            return@execute
        }

        mutable(selector).addInstructions(0, "const-string v0, \"$EMOJI_17\"\nreturn-object v0")
        log.info("Emoji 17 enabled. Verified $categories categories and the shared Samsung selector.")
    }
}
