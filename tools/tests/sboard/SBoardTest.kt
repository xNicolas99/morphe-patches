package org.ungoogled.patches.samsungkeyboard.sboard

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import org.ungoogled.patches.samsungkeyboard.misc.keyboardNameText
import org.ungoogled.patches.samsungkeyboard.misc.movedAffinity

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

/** float[] size(int) with [registers] registers: p0 is this, p1 the size type. */
private fun sizeGetter(registers: Int, body: String) =
    ImmutableMethod(
        "LTest;", "size", listOf(ImmutableMethodParameter("I", null, null)), "[F", AccessFlags.PUBLIC.value, null, null,
        MutableMethodImplementation(registers),
    ).toMutable().apply { addInstructionsWithLabels(0, body) }

private fun sizeTypeChecks() {
    // p1 untouched: the method stays as it is.
    val plain = sizeGetter(4, "iget-object v0, p0, LTest;->a:[F\nreturn-object v0")
    check(plain.keepIntParameter() == "p1" && plain.implementation!!.instructions.count() == 2)
    // p1 reused (v3), v0 named nowhere: kept there from the start.
    val reused = sizeGetter(4, "iget-object p1, p0, LTest;->a:[F\nreturn-object p1")
    check(reused.keepIntParameter() == "v0")
    val first = reused.implementation!!.instructions.first()
    check(first.opcode == Opcode.MOVE_FROM16 && (first as TwoRegisterInstruction).let { it.registerA == 0 && it.registerB == 3 })
    // The second half of a wide value is taken, too.
    val wide = sizeGetter(5, "const-wide/16 v0, 0x1\niget-object p1, p0, LTest;->a:[F\nreturn-object p1")
    check(wide.keepIntParameter() == "v2")
    // Nothing free: unchanged.
    val full = sizeGetter(3, "const/4 v0, 0x0\niget-object p1, p0, LTest;->a:[F\nreturn-object p1")
    check(full.keepIntParameter() == "p1" && full.implementation!!.instructions.count() == 3)
}

fun main() {
    sizeTypeChecks()
    val stock = "com.samsung.android.honeyboard"
    check(movedAffinity(stock, stock, "org.x.kb") == "org.x.kb")
    check(movedAffinity("$stock.settings", stock, "org.x.kb") == "org.x.kb.settings")
    for (kept in listOf("", ":x", "com.android.settings", "${stock}2", "@string/affinity")) check(movedAffinity(kept, stock, "org.x.kb") == null)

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
