package org.ungoogled.patches.gmail

import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import org.ungoogled.patches.gmail.GmailConstants.GMAIL_EXTENSION

/** How many shortcut reads of this run's Gmail are guarded: two in the version Add microG-RE support was made for. */
internal var menuShortcutReads = 0
    private set

/**
 * Needed by every patch that opens Gmail's strings.xml. Rewriting it round-trips every string through XML, which
 * cannot hold a backspace: the Delete menu item's keyboard shortcut came back empty, and the menu inflater's
 * charAt(0) crashed every conversation. Its shortcut reads now treat an empty string as no shortcut.
 */
internal val gmailMenuShortcutPatch = bytecodePatch(
    description = "Lets Gmail's menus have a shortcut key that is empty.",
) {
    extendWith(GMAIL_EXTENSION)

    execute {
        menuShortcutReads = 0
        val inflaters = mutableListOf<String>()
        classDefForEach { c -> if (c.superclass == "Landroid/view/MenuInflater;") inflaters += c.type }
        for (type in inflaters) {
            for (m in mutableClassDefBy(type).methods) {
                val instructions = m.implementation?.instructions?.toList() ?: continue
                for ((index, insn) in instructions.withIndex()) {
                    val ref = (insn as? ReferenceInstruction)?.reference as? MethodReference ?: continue
                    if (insn.opcode != Opcode.INVOKE_VIRTUAL || ref.definingClass != "Ljava/lang/String;" || ref.name != "charAt") continue
                    val call = insn as Instruction35c
                    m.replaceInstruction(index, "invoke-static { v${call.registerC}, v${call.registerD} }, Lorg/ungoogled/gmail/Safe;->charAt(Ljava/lang/String;I)C")
                    menuShortcutReads++
                }
            }
        }
        java.util.logging.Logger.getLogger("Gmail").info("Menu shortcut keys guarded: $menuShortcutReads")
    }
}
