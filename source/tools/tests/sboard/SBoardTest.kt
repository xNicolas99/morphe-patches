package org.ungoogled.patches.samsungkeyboard.sboard

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import org.ungoogled.patches.samsungkeyboard.misc.keyboardNameText

/** Synthetic method with a real dexlib branch and label. No Samsung APK or data needed. */
private fun stickerButton(op: String, visibility: String = "v1", target: String = "hidden") =
    ImmutableMethod(
        "LTest;", "stickerButton", null, "V", AccessFlags.STATIC.value, null, null, MutableMethodImplementation(4),
    ).toMutable().apply {
        addInstructionsWithLabels(0, """
            iget-boolean v0, v2, LTest;->flag:Z
            $op v0, :$target
            const/4 v1, 0x0
            :show
            invoke-virtual {v3, $visibility}, Landroid/view/View;->setVisibility(I)V
            :hidden
            return-void
        """)
    }

fun main() {
    for (op in listOf("if-eqz", "if-nez")) {
        val button = stickerButton(op)
        button.hideStickerStoreButton()
        val code = button.implementation!!.instructions
        val jump = code[1] as BuilderOffsetInstruction
        check(jump.opcode == Opcode.GOTO_16 && jump.target.location.index == code.lastIndex)
        for (invalid in listOf(stickerButton(op, "v2"), stickerButton(op, target = "show"))) {
            check(runCatching { invalid.hideStickerStoreButton() }.exceptionOrNull() is PatchException)
        }
    }

    check(keyboardNameText(" SBoard ") == "SBoard")
    check(keyboardNameText("""A\test""") == """A\\test""")
    check(keyboardNameText("@Sam's") == "\\@Sam\\'s")
    check(keyboardNameText("?A\\B\"") == "\\?A\\\\B\\\"")

    val run = Any()
    SBoardSelection.select(run)
    check(SBoardSelection.builds(run, "Change app name"))
    check(SBoardSelection.builds(run, "Change package name"))
    val otherRun = Any()
    check(!SBoardSelection.builds(otherRun, "Change package name"))
    check(runCatching { SBoardSelection.select(otherRun) }.exceptionOrNull() is PatchException)
    println("SBoard bytecode, labels and patch selection checks passed.")
}
