package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.removeInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.intOption
import app.morphe.patcher.patch.resourcePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import org.ungoogled.honeyboardexport.KosmicPalette
import org.ungoogled.patches.samsungkeyboard.SamsungKeyboardConstants
import org.ungoogled.patches.samsungkeyboard.SamsungKeyboardConstants.COMPATIBILITY_SAMSUNG_KEYBOARD_594075400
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

private const val NIGHT = "Lml/o0;->a(Landroid/content/Context;)Z"
private const val THEMES = "Lcom/samsung/android/honeyboard/settings/styleandlayout/theme/KeyboardThemesSettings;"

// Only the three UI restrictions use the daytime path. Do not change Android's Configuration,
// the shared night helper or Samsung's selection of the dark and solid dark palettes.
private fun BytecodePatchContext.allowNightThemePicker() {
    fun unlock(
        code: String, step: String, methodKey: String, size: Int, index: Int, result: Int,
        branch: Opcode, anchor: String,
    ) = checked(code, step) {
        val owner = methodKey.substringBefore("->")
        val method = classDefByOrNull(owner)?.methods?.singleOrNull { it.key() == methodKey && !it.isStatic }
            ?: fail(code, "$step fehlt. $ORIGINAL")
        val ins = method.instructions()
        if (ins.size != size || ins.count { it.call() == NIGHT } != 1 ||
            ins[index].opcode != Opcode.INVOKE_STATIC || ins[index].call() != NIGHT ||
            ins[index + 1].opcode != Opcode.MOVE_RESULT ||
            (ins[index + 1] as? OneRegisterInstruction)?.registerA != result ||
            ins[index + 2].opcode != branch || (ins[index + 2] as? OneRegisterInstruction)?.registerA != result ||
            ins.none { it.call() == anchor })
            fail(code, "$step weicht vom geprüften Build ab. $ORIGINAL")

        // Replace the result, not the method's return. Other checks (IME, power, contrast)
        // and the branch labels remain intact. The invoke's unused result is discarded by ART.
        val target = mutable(method)
        target.replaceInstruction(index + 1, "const/4 v$result, 0x0")
        if (target.instructions()[index + 1].opcode != Opcode.CONST_4)
            fail("064", "Änderung für $step konnte nicht bestätigt werden. $ORIGINAL")
    }
    unlock("061", "Verfügbarkeit der Designauswahl", "Lx60/a;->R(Landroid/content/Context;)Z",
        33, 6, 2, Opcode.IF_NEZ, "Lml/u;->e(Landroid/content/Context;)Z")
    unlock("062", "Hinweis zur Designauswahl", "Lx60/d;->q(Landroid/content/Context;Z)Lx60/c;",
        52, 34, 2, Opcode.IF_EQZ, "Lsk/f;->W()Ljava/lang/String;")
    unlock("063", "Fokus der Designseite", "$THEMES->onWindowFocusChanged(Z)V",
        7, 1, 1, Opcode.IF_EQZ, "Lcom/samsung/android/honeyboard/settings/common/CommonSettingsActivity;->finish()V")
}

private const val FRAGMENT = "Lcom/samsung/android/honeyboard/settings/styleandlayout/theme/KeyboardThemesFragment;"
private const val PROVIDER = "Lfg/f;"
private const val RUNTIME = "Lorg/ungoogled/samsungkeyboard/KosmicRuntime;"
private const val STYLE = "$RUNTIME->style(Ljava/lang/Object;Landroid/content/Context;I)I"
private const val SETTINGS = "Lorg/ungoogled/samsungkeyboard/KosmicSettings;"
private const val ATTACH = "$SETTINGS->attach(Landroid/view/View;)V"
private const val REFRESH = "$PROVIDER->access\$updateThemeContext(Lfg/f;IZ)V"

private fun BytecodePatchContext.enableDesignControls() {
    fun method(id: String) = classDefByOrNull(id.substringBefore("->"))?.methods?.singleOrNull { it.key() == id }
    checked("080", "Erweiterung für die Designauswahl fehlt") {
        if (method(ATTACH)?.isStatic != true || method(STYLE)?.isStatic != true)
            fail("080", "Design-Erweiterung fehlt. Quelle aktualisieren.")
    }
    checked("081", "Designliste nicht lesbar") {
        val page = method("$FRAGMENT->onCreateView(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;")
            ?: fail("081", "Theme-Seite fehlt. $ORIGINAL")
        val code = page.instructions()
        val list = code.getOrNull(21) as? TwoRegisterInstruction
        if (page.implementation?.registerCount != 5 || code.size != 44 ||
            code[21].opcode != Opcode.IGET_OBJECT || list?.registerA != 2 || list.registerB != 2 ||
            (list as? ReferenceInstruction)?.reference.toString() !=
                "Lcom/samsung/android/honeyboard/settings/databinding/SettingsKeyboardThemesLayoutBinding;->androidList:Landroidx/recyclerview/widget/RecyclerView;" ||
            code[22].opcode != Opcode.IPUT_OBJECT || code[23].call() != "Landroidx/fragment/app/Fragment;->getContext()Landroid/content/Context;")
            fail("081", "Die Liste in der Theme-Seite weicht ab. $ORIGINAL")
        val edit = mutable(page)
        edit.addInstructions(23, "invoke-static {v2}, $ATTACH")
        if (edit.instructions()[23].call() != ATTACH) fail("082", "Einfügen der Designliste fehlgeschlagen.")
    }
    checked("083", "Start der Tastaturfarben weicht ab") {
        val make = method("$PROVIDER->f()Landroid/content/Context;") ?: fail("083", "Theme-Kontext fehlt. $ORIGINAL")
        val code = make.instructions()
        if (make.implementation?.registerCount != 3 || code.size != 12 || code[4].call() != "$PROVIDER->d(I)I" ||
            (code[6] as? ReferenceInstruction)?.reference.toString() != "$PROVIDER->currentThemeStyle:I" ||
            (code[8] as? ReferenceInstruction)?.reference.toString() != "$PROVIDER->appContext:Landroid/content/Context;" ||
            (code[9] as? ReferenceInstruction)?.reference.toString() != "$PROVIDER->currentThemeStyle:I" ||
            code[10].argumentRegisters() != listOf(0, 1, 2) ||
            code[10].call() != "Lfg/b;-><init>(Landroid/content/Context;I)V")
            fail("083", "Aufbau des Theme-Kontexts weicht ab. $ORIGINAL")
        // Keep the Samsung base ID on the provider. Only pass the derived style to the wrapper.
        val edit = mutable(make)
        edit.removeInstructions(8, 2)
        edit.addInstructions(7, """
            iget-object v1, v2, $PROVIDER->appContext:Landroid/content/Context;
            invoke-static {v2, v1, v0}, $STYLE
            move-result v2
        """.trimIndent())
    }
    checked("084", "Aktualisierung der Tastaturfarben weicht ab") {
        val apply = method("$PROVIDER->h(Landroid/content/Context;I)V") ?: fail("084", "Theme-Wechsel fehlt. $ORIGINAL")
        val code = apply.instructions()
        if (apply.isStatic || apply.implementation?.registerCount != 4 || code.size != 10 ||
            code[0].call() != "Landroid/content/Context;->getTheme()Landroid/content/res/Resources\$Theme;" ||
            code[7].call() != "Landroid/content/res/Resources\$Theme;->applyStyle(IZ)V" ||
            code[7].argumentRegisters() != listOf(2, 3, 0))
            fail("084", "Theme-Wechsel weicht ab. $ORIGINAL")
        mutable(apply).addInstructions(0, "invoke-static {v1, v2, v3}, $STYLE\nmove-result v3")
    }
    checked("085", "Aktualisierung der offenen Tastatur fehlt") {
        val callback = method(REFRESH)
        val bridge = mutableClassDefBy(RUNTIME).methods.singleOrNull { it.key() == "$RUNTIME->refresh(Ljava/lang/Object;IZ)V" }
        if (bridge == null || !bridge.isStatic || callback?.isStatic != true || callback.accessFlags and 1 == 0 ||
            callback.instructions().firstOrNull()?.call() != "$PROVIDER->i(IZ)V")
            fail("085", "Theme-Benachrichtigung weicht ab. $ORIGINAL")
        bridge.addInstructions(0, "check-cast p0, $PROVIDER\ninvoke-static {p0, p1, p2}, $REFRESH")
        if (bridge.instructions().count { it.call() == REFRESH } != 1) fail("086", "Theme-Benachrichtigung konnte nicht bestätigt werden.")
    }
}

@Suppress("unused")
val kosmicShimmerPatch = bytecodePatch(
    name = "Kosmic Shimmer",
    description = "Ten designs, animated backgrounds, RGB key light, companions and battery comparison in Samsung Keyboard → Theme. Build 594075400 only.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD_594075400)
    extendWith(SAMSUNG_KEYBOARD_EXTENSION)

    val design = intOption(
        key = "kosmicDesign", title = "Design", default = 1, required = true,
        description = "Startwert. Später in der Tastatur unter Theme → Tastendesign ändern. Dark Mode kann anbleiben.",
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
            checked("092", "Kosmic-Grafiken konnten nicht eingebettet werden") {
                val files = (1..11).map { "scene$it" } +
                    listOf("sun", "moon", "aqua", "violet", "ruby", "castle", "forest", "friends")
                for (id in files) {
                    val file = "kosmic/$id.webp"
                    val data = SamsungKeyboardConstants::class.java.classLoader
                        .getResourceAsStream("samsungkeyboard/$file")?.use { it.readBytes() }
                        ?: fail("093", "$file fehlt in der Patchquelle.")
                    if (data.size < 16 || String(data, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                        String(data, 8, 4, Charsets.US_ASCII) != "WEBP")
                        fail("094", "$file ist beschädigt. Patchquelle aktualisieren.")
                    val output = get("assets/$file")
                    if (output.exists()) fail("095", "$file existiert schon. $ORIGINAL")
                    output.parentFile.mkdirs()
                    output.writeBytes(data)
                }
            }
            // Inherit the two original dark styles. Only override their key palette.
            // Keep real color references because Samsung uses TypedValue.resourceId.
            checked("070", "Farbvarianten konnten nicht angelegt werden") {
                val choices = (1..KosmicPalette.COUNT).flatMap { d ->
                    val lights = if (d <= 3) 1..5 else 4..5
                    lights.flatMap { l -> (1..3).map { e ->
                    KosmicPalette(KosmicPalette.encode(d, l, e, 140))
                } }
                }
                val palettes = choices.associateWith { it.colors() }
                val tones = palettes.values.flatMap { it.values }.distinct().associateWith {
                    "kosmic_tone_" + Integer.toHexString(it)
                }
                document("res/values/colors.xml").use { xml ->
                    for ((argb, name) in tones) {
                        xml.documentElement.appendChild(xml.createElement("color").apply {
                            setAttribute("name", name)
                            textContent = String.format(Locale.ROOT, "#%08x", argb)
                        })
                    }
                }
                document("res/values/styles.xml").use { xml ->
                    val nodes = xml.getElementsByTagName("style")
                    val styles = (0 until nodes.length).map { nodes.item(it) as Element }
                    for (base in listOf("keyboard_dark_theme", "keyboard_dark_solid_theme")) {
                        val original = styles.singleOrNull { it.getAttribute("name") == base }
                            ?: fail("071", "Basisdesign $base fehlt oder ist doppelt. $ORIGINAL")
                        val items = original.getElementsByTagName("item")
                        val refs = (0 until items.length).map { items.item(it) as Element }.associate {
                            it.getAttribute("name") to it.textContent.trim().removePrefix("@color/")
                        }.filterValues { it in palette }
                        if (refs.size < 30 || !refs.keys.containsAll(listOf("keyboard_background", "text_key_background",
                                "text_key_background_pressed", "text_key_main_label", "text_key_main_label_pressed")))
                            fail("072", "$base hat nur " + refs.size + " passende Farbverweise. $ORIGINAL")
                        for ((choice, colors) in palettes) {
                            val layer = xml.createElement("style").apply {
                                setAttribute("name", choice.styleName(base))
                                setAttribute("parent", "@style/$base")
                            }
                            for ((attr, color) in refs) {
                                layer.appendChild(xml.createElement("item").apply {
                                    setAttribute("name", attr)
                                    textContent = "@color/" + tones.getValue(colors.getValue(color))
                                })
                            }
                            xml.documentElement.appendChild(layer)
                        }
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
        allowNightThemePicker()
        enableDesignControls()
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
        Logger.getLogger("SamsungKeyboard").info("Kosmic Shimmer: in-keyboard theme controls enabled, design=${design.value}, light=${light.value}, mode=${mode.value}, rim=${duration.value} ms")
    }
}
