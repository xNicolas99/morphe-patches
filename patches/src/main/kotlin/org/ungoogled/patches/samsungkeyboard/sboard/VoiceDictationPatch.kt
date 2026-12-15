package org.ungoogled.patches.samsungkeyboard.sboard

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import org.ungoogled.patches.samsungkeyboard.SamsungKeyboardConstants.COMPATIBILITY_SAMSUNG_KEYBOARD
import org.ungoogled.patches.samsungkeyboard.misc.SAMSUNG_KEYBOARD_EXTENSION

/**
 * Android's selection menu supplies an explicit entry point even on ROMs with no Samsung voice service.
 * Keep this separate from Samsung's navigation bar guide and leave the user's selected IME alone.
 */
@Suppress("unused")
val onDeviceDictationPatch = bytecodePatch(
    name = "On-device dictation for selected text",
    description = "Adds an Offline dictation action to the Android text selection menu for German and US English. Requires microphone access and an on-device recognizer.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD)
    category(SBOARD)
    extendWith(SAMSUNG_KEYBOARD_EXTENSION)
    dependsOn(resourcePatch {
        execute {
            document("AndroidManifest.xml").use { manifest ->
                addDictation(manifest) { throw PatchException("[HB-VD-001] $it") }
            }
        }
    })
}
