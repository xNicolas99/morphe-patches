package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.resourcePatch
import org.ungoogled.honeyboardexport.LanguagePackPolicy
import org.ungoogled.patches.samsungkeyboard.SamsungKeyboardConstants.COMPATIBILITY_SAMSUNG_KEYBOARD

@Suppress("unused")
val honeyboardManagerPatch = resourcePatch(
    name = "Honeyboard Manager",
    description = "Manage your own language packs and Galaxy emoji font after installation. Keep them across in-place updates and back them up together. Build 594075400 only.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD)
    dependsOn(germanPreloadHook, galaxyEmojiViews)
    execute {
        val catalog = get("res/raw/language.json").inputStream().use { LanguagePackPolicy.catalog(it) }
        if ("de" !in catalog) throw PatchException("Unexpected Samsung language catalog.")
        get("assets/honeyboard_manager/languages").apply {
            parentFile.mkdirs()
            writeText(catalog.sorted().joinToString("\n"))
        }
        document("AndroidManifest.xml").use { manifest ->
            val app = manifest.getElementsByTagName("application").item(0)
            app.appendChild(manifest.createElement("activity").apply {
                setAttribute("android:name", "org.ungoogled.samsungkeyboard.HoneyboardManager")
                setAttribute("android:label", "Honeyboard Manager")
                setAttribute("android:theme", "@android:style/Theme.Material.NoActionBar")
                setAttribute("android:exported", "true")
                setAttribute("android:directBootAware", "false")
                setAttribute("android:configChanges", "orientation|screenSize|keyboardHidden")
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
