package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.resourcePatch
import org.ungoogled.honeyboardexport.LanguagePackPolicy
import org.ungoogled.patches.samsungkeyboard.SamsungKeyboardConstants.COMPATIBILITY_SAMSUNG_KEYBOARD_594075400

@Suppress("unused")
val honeyboardManagerPatch = resourcePatch(
    name = "Honeyboard Manager",
    description = "Manage your own language packs and Galaxy emoji font after installation. Keep them across in-place updates and back them up together. Build 594075400 only.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD_594075400)
    dependsOn(germanPreloadHook, galaxyEmojiViews)
    execute {
        val catalog = try {
            get("res/raw/language.json").inputStream().use { LanguagePackPolicy.catalog(it) }
        } catch (_: java.io.IOException) {
            throw PatchException("[HB-MG-002] Cannot read language.json. Choose the original 594075400 APK.")
        }
        if ("de" !in catalog) throw PatchException("[HB-MG-001] Unexpected Samsung language catalog.")
        try {
            get("assets/honeyboard_manager/languages").apply {
                parentFile.mkdirs()
                writeText(catalog.sorted().joinToString("\n"))
            }
        } catch (_: java.io.IOException) {
            throw PatchException("[HB-MG-003] Cannot write the manager catalog. Check free space and retry.")
        }
        document("AndroidManifest.xml").use { manifest ->
            val app = manifest.getElementsByTagName("application").item(0)
                ?: throw PatchException("[HB-MG-004] No application element in AndroidManifest.xml.")
            app.appendChild(manifest.createElement("activity").apply {
                setAttribute("android:name", "org.ungoogled.samsungkeyboard.HoneyboardManager")
                setAttribute("android:label", "Honeyboard Manager")
                setAttribute("android:theme", "@android:style/Theme.Material.NoActionBar")
                setAttribute("android:exported", "true")
                setAttribute("android:directBootAware", "false")
                // A new activity would drop an open import preview or backup.
                setAttribute(
                    "android:configChanges",
                    "orientation|screenSize|smallestScreenSize|screenLayout|keyboard|keyboardHidden|navigation|" +
                        "uiMode|density|fontScale|locale|layoutDirection",
                )
                appendChild(manifest.createElement("intent-filter").apply {
                    appendChild(manifest.createElement("action").apply {
                        setAttribute("android:name", "android.intent.action.MAIN")
                    })
                    appendChild(manifest.createElement("category").apply {
                        setAttribute("android:name", "android.intent.category.LAUNCHER")
                    })
                })
            })
        }
    }
}
