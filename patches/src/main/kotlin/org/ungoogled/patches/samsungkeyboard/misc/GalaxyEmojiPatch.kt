package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.filePathOption
import app.morphe.patcher.patch.resourcePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import org.ungoogled.honeyboardexport.EmojiFontFile
import org.ungoogled.patches.samsungkeyboard.SamsungKeyboardConstants.COMPATIBILITY_SAMSUNG_KEYBOARD_594075400
import org.ungoogled.patches.samsungkeyboard.sboard.argumentRegisters
import org.ungoogled.patches.samsungkeyboard.sboard.call
import org.ungoogled.patches.samsungkeyboard.sboard.calls
import org.ungoogled.patches.samsungkeyboard.sboard.instructions
import org.ungoogled.patches.samsungkeyboard.sboard.isStatic
import org.ungoogled.patches.samsungkeyboard.sboard.key
import org.ungoogled.patches.samsungkeyboard.sboard.mutable
import java.io.File
import java.io.IOException
import java.util.logging.Logger
import java.util.zip.ZipException
import java.util.zip.ZipFile

private const val VIEWS = "Lcom/samsung/android/honeyboard/textboard/friends/emoticon/view/"
private const val STYLE = "Lorg/ungoogled/samsungkeyboard/GalaxyEmoji;->apply"
private const val STYLE_VIEW = "invoke-static {v0}, ${STYLE}(Landroid/widget/TextView;)V"

internal val galaxyEmojiViews = bytecodePatch(description = "Use a private font in Samsung emoji views.") {
    extendWith(SAMSUNG_KEYBOARD_EXTENSION)
    execute {
        fun unsupported(): Nothing = throw PatchException(
            "[HB-EM-001] Galaxy emoji style needs the original Samsung Keyboard 5.9.40.75, build 594075400 (134890556 bytes)."
        )
        if (packageMetadata.versionCode.toString() != "594075400" || packageMetadata.versionName != "5.9.40.75") unsupported()

        // Bind once at inflation, before the adapter sets the Unicode text. The same
        // TextView is recycled in the grid, search results and recent emoji.
        val views = listOf("item/EmoticonItemView;", "bubble/EmoticonBubbleView;").map { suffix ->
            val owner = classDefByOrNull(VIEWS + suffix) ?: unsupported()
            val m = owner.methods.singleOrNull { it.key() == "${owner.type}->onFinishInflate()V" && !it.isStatic } ?: unsupported()
            val code = m.instructions()
            val put = code.getOrNull(5) as? TwoRegisterInstruction ?: unsupported()
            if (m.implementation?.registerCount != 2 || code[2].call() != "Landroid/view/View;->findViewById(I)Landroid/view/View;" ||
                code[4].opcode != Opcode.CHECK_CAST || (code[4] as? ReferenceInstruction)?.reference.toString() != "Landroid/widget/TextView;" ||
                put.opcode != Opcode.IPUT_OBJECT || put.registerA != 0 || put.registerB != 1 ||
                (put as? ReferenceInstruction)?.reference.toString() != "${owner.type}->a:Landroid/widget/TextView;") unsupported()
            m
        }
        val preview = classDefByOrNull("Lwc0/a\$a;")?.methods?.singleOrNull {
            it.key() == "Lwc0/a\$a;->b(Ljava/lang/CharSequence;)Landroid/widget/TextView;" && !it.isStatic
        } ?: unsupported()
        val p = preview.instructions()
        if (preview.implementation?.registerCount != 4 ||
            p.getOrNull(4)?.call() != "Landroid/widget/TextView;-><init>(Landroid/content/Context;)V" ||
            p[4].argumentRegisters() != listOf(0, 1) ||
            p.getOrNull(6)?.call() != "Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V" ||
            p[6].argumentRegisters() != listOf(0, 3)) unsupported()

        val picker = classDefByOrNull("Lvc0/e;") ?: unsupported()
        val bitmap = picker.methods.singleOrNull {
            it.key() == "Lvc0/e;->b(Ljava/lang/String;)Landroid/graphics/drawable/Drawable;" && !it.isStatic
        } ?: unsupported()
        val b = bitmap.instructions()
        if (picker.superclass != "Landroid/widget/LinearLayout;" || bitmap.implementation?.registerCount != 10 ||
            b.getOrNull(3)?.call() != "Landroid/graphics/Paint;-><init>()V" || b[3].argumentRegisters() != listOf(1) ||
            b.getOrNull(18)?.call() != "Landroid/graphics/Paint;->getTextBounds(Ljava/lang/String;IILandroid/graphics/Rect;)V" ||
            b[18].argumentRegisters().firstOrNull() != 1 ||
            "Landroid/graphics/Canvas;->drawText(Ljava/lang/String;FFLandroid/graphics/Paint;)V" !in bitmap.calls()) unsupported()

        views.forEach { mutable(it).addInstructions(6, STYLE_VIEW) }
        mutable(preview).addInstructions(5, STYLE_VIEW)
        mutable(bitmap).addInstructions(4, "invoke-static {p0, v1}, ${STYLE}(Landroid/view/View;Landroid/graphics/Paint;)V")
    }
}

@Suppress("unused")
val galaxyEmojiStylePatch = resourcePatch(
    name = "Galaxy emoji style",
    description = "Use your own Galaxy emoji font for the keyboard grid and previews on build 594075400. Other apps render sent emoji independently.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD_594075400)
    dependsOn(galaxyEmojiViews)
    val source = filePathOption(
        key = "galaxyEmoji",
        title = "Emoji font ZIP",
        description = "Choose Honeyboard-Emojis.zip exported from your Galaxy. Keep the font ZIP and patched APK private.",
        allowedExtensions = listOf("zip"),
        required = true,
    )
    execute {
        val path = source.value?.takeIf { it.isNotBlank() }
            ?: throw PatchException("[HB-EM-002] Choose Honeyboard-Emojis.zip or disable Galaxy emoji style.")
        try {
            val input = File(path)
            if (!input.isFile || !input.canRead())
                throw PatchException("[HB-EM-004] Emoji ZIP unavailable. Select Honeyboard-Emojis.zip from local storage.")
            if (input.length() !in 1..97L * 1024 * 1024)
                throw PatchException("[HB-EM-005] Emoji ZIP empty or larger than 97 MiB. Export the font again.")
            ZipFile(input).use { zip ->
                if (zip.size() == 1 && zip.entries().nextElement().name.endsWith(".apk", ignoreCase = true))
                    throw PatchException("[HB-EM-006] Installer ZIP selected. Open the Galaxy helper and export Honeyboard-Emojis.zip.")
                if (zip.size() != 1 || zip.getEntry("emoji.ttf") == null)
                    throw PatchException("[HB-EM-007] Expected one emoji.ttf in Honeyboard-Emojis.zip. Import combined backups in Honeyboard Manager.")
            }
            EmojiFontFile.extract(input, get("assets/honeyboard_emoji/emoji.ttf"))
        } catch (_: ZipException) {
            throw PatchException("[HB-EM-008] Invalid emoji archive. Copy Honeyboard-Emojis.zip again.")
        } catch (_: IOException) {
            throw PatchException("[HB-EM-003] Cannot import the emoji font. Select the original Honeyboard-Emojis.zip from the Galaxy helper. Check file access and space.")
        }
        Logger.getLogger("SamsungKeyboard").info("Galaxy emoji font embedded. Verified grid and preview hooks.")
    }
}
