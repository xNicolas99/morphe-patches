package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.intOption
import app.morphe.patcher.patch.resourcePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import org.ungoogled.honeyboardexport.KosmicPalette
import org.ungoogled.patches.samsungkeyboard.SamsungKeyboardConstants.COMPATIBILITY_SAMSUNG_KEYBOARD
import org.ungoogled.patches.samsungkeyboard.sboard.KeyboardThemeSelection
import org.ungoogled.patches.samsungkeyboard.sboard.argumentRegisters
import org.ungoogled.patches.samsungkeyboard.sboard.call
import org.ungoogled.patches.samsungkeyboard.sboard.instructions
import org.ungoogled.patches.samsungkeyboard.sboard.isStatic
import org.ungoogled.patches.samsungkeyboard.sboard.key
import org.ungoogled.patches.samsungkeyboard.sboard.mutable
import org.w3c.dom.Element
import java.util.Locale
import java.util.logging.Logger

private const val KOSMIC = "Lorg/ungoogled/samsungkeyboard/Kosmic;"
private const val BOARD = "Lcom/samsung/android/honeyboard/textboard/"
private const val BINDING = "${BOARD}databinding/KeyViewBindingImpl;"
private const val DRAWABLE = "Landroid/graphics/drawable/Drawable;"
private const val APPLY = "$KOSMIC->bind(Landroid/view/View;$DRAWABLE)V"
private const val ORIGINAL = "Original-APK 5.9.40.75, Build 594075400 (134890556 Byte) aus dem Speicher wählen."

private fun fail(code: String, detail: String): Nothing =
    throw PatchException("[HB-KS-$code] $detail")

// Keep the code in the exception itself. Morphe Manager can show just the innermost patch failure.
private inline fun <T> checked(code: String, step: String, action: () -> T): T = try {
    action()
} catch (e: Exception) {
    if (e is PatchException && e.message?.startsWith("[HB-") == true) throw e
    fail(code, "$step (${e.javaClass.simpleName}). $ORIGINAL")
}

@Suppress("unused")
val kosmicShimmerPatch = bytecodePatch(
    name = "Kosmic Shimmer",
    description = "Purple keys with individual press feedback in Dark and Solid dark. Select design, glow and duration. Build 594075400 only.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD)
    extendWith(SAMSUNG_KEYBOARD_EXTENSION)

    val design = intOption(
        key = "kosmicDesign", title = "Design", default = 1, required = true,
        description = "Samsung-Tastatur auf Dunkel oder Einfarbig dunkel stellen.",
        values = mapOf("Kosmic Shimmer" to 1, "Deep Purple" to 2, "Klare Nacht" to 3),
    )
    val light = intOption(
        key = "kosmicLight", title = "Leuchtfarbe", default = 1, required = true,
        description = "Akzentfarbe für die gedrückte Taste.",
        values = mapOf("Eisblau" to 1, "Türkis" to 2, "Flieder" to 3),
    )
    val mode = intOption(
        key = "kosmicMode", title = "Leuchteffekt", default = 1, required = true,
        description = "Die Tastenfläche folgt der Berührung. Der Rand blendet sanft aus.",
        values = mapOf("Ganze Taste" to 1, "Nur Rand" to 2, "Aus" to 3),
    )
    val duration = intOption(
        key = "kosmicDuration", title = "Leuchtdauer", default = 140, required = true,
        description = "Leuchtdauer des Randes ab Tastendruck in Millisekunden.",
        values = (60..300 step 20).associateBy { "$it ms" },
    )

    fun config(): Int {
        val style = design.value?.takeIf { it in 1..3 } ?: fail("010", "Design neu auswählen.")
        val color = light.value?.takeIf { it in 1..3 } ?: fail("011", "Leuchtfarbe neu auswählen.")
        val effect = mode.value?.takeIf { it in 1..3 } ?: fail("012", "Leuchteffekt neu auswählen.")
        val ms = duration.value?.takeIf { it in 60..300 } ?: fail("013", "Leuchtdauer zwischen 60 und 300 ms wählen.")
        return KosmicPalette.encode(style, color, effect, ms)
    }

    dependsOn(resourcePatch(description = "Kosmic Shimmer · Farben prüfen und setzen.") {
        execute {
            checked("001", "APK-Metadaten fehlen") {
                val build = packageMetadata.versionCode.takeIf { it.matches(Regex("[0-9]{1,12}")) } ?: "?"
                if (build != "594075400" || packageMetadata.versionName != "5.9.40.75")
                    fail("002", "Falscher Build $build. $ORIGINAL")
            }
            KeyboardThemeSelection.select(this, "Kosmic Shimmer")
            val palette = checked("014", "Optionen nicht lesbar") { KosmicPalette(config()).colors() }
            checked("020", "res/values/colors.xml konnte nicht verarbeitet werden") {
                document("res/values/colors.xml").use { xml ->
                    val nodes = xml.getElementsByTagName("color")
                    val targets = mutableMapOf<String, Element>()
                    for (i in 0 until nodes.length) {
                        val node = nodes.item(i) as Element
                        val name = node.getAttribute("name")
                        if (name in palette && targets.put(name, node) != null)
                            fail("021", "Farbe $name ist mehrfach vorhanden. $ORIGINAL")
                    }
                    val missing = palette.keys - targets.keys
                    if (missing.isNotEmpty())
                        fail("022", "${missing.size} Farben fehlen, u. a. ${missing.first()}. $ORIGINAL")
                    for ((name, value) in palette) {
                        targets.getValue(name).textContent = String.format(Locale.ROOT, "#%08x", value)
                    }
                }
            }
        }
    })
    execute {
        val settings = checked("014", "Optionen nicht lesbar") { config() }
        val binding = checked("030", "Tastenansicht nicht lesbar") {
            val owner = classDefByOrNull(BINDING) ?: fail("031", "KeyViewBindingImpl fehlt. $ORIGINAL")
            val method = owner.methods.singleOrNull { it.key() == "$BINDING->executeBindings()V" && !it.isStatic }
                ?: fail("032", "executeBindings fehlt oder ist mehrdeutig. $ORIGINAL")
            val code = method.instructions()
            val setBackground = "Landroidx/databinding/adapters/ViewBindingAdapter;->setBackground(Landroid/view/View;$DRAWABLE)V"
            val field = code.getOrNull(38) as? TwoRegisterInstruction
            if (method.implementation?.registerCount != 19 || code.size != 58 ||
                code[33].call() != "${BOARD}keyboard/presenter/viewmodel/key/KeyViewModel;->getBindableDrawable()$DRAWABLE" ||
                code[34].opcode != Opcode.MOVE_RESULT_OBJECT || (code[34] as? OneRegisterInstruction)?.registerA != 15 ||
                code[38].opcode != Opcode.IGET_OBJECT || field?.registerA != 0 || field.registerB != 1 ||
                (field as? ReferenceInstruction)?.reference.toString() !=
                    "${BOARD}databinding/KeyViewBinding;->keyView:Landroidx/constraintlayout/widget/ConstraintLayout;" ||
                code[39].opcode != Opcode.INVOKE_STATIC || code[39].call() != setBackground ||
                code[39].argumentRegisters() != listOf(0, 15) || code.count { it.call() == setBackground } != 1)
                fail("033", "Tastenzeichnung weicht vom geprüften Build ab. $ORIGINAL")
            method
        }
        checked("040", "Erweiterung nicht lesbar") {
            val helper = mutableClassDefBy(KOSMIC)
            if (helper.methods.none { it.key() == APPLY && it.isStatic })
                fail("041", "Kosmic.bind fehlt. Patchquelle aktualisieren.")
            val getter = helper.methods.singleOrNull { it.key() == "$KOSMIC->configuration()I" && it.isStatic }
                ?: fail("042", "Kosmic.configuration fehlt. Patchquelle aktualisieren.")
            getter.addInstructions(0, "const v0, $settings\nreturn v0")
        }
        checked("050", "Tasteneffekt konnte nicht eingefügt werden") {
            val method = mutable(binding)
            // v0 and v15 are live on this branch only. Leave the branch that skips binding untouched.
            method.addInstructions(40, "invoke-static {v0, v15}, $APPLY")
            if (method.instructions().getOrNull(40)?.call() != APPLY)
                fail("051", "Prüfung der geänderten Tastenzeichnung fehlgeschlagen. $ORIGINAL")
        }
        Logger.getLogger("SamsungKeyboard").info("Kosmic Shimmer: design=${design.value}, light=${light.value}, mode=${mode.value}, rim=${duration.value} ms")
    }
}
