package org.ungoogled.patches.samsungkeyboard.sboard

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.InlineSmaliCompiler
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation

private const val FIELD = "LGuide;->setting:Lkotlin/Lazy;"

private fun reader(name: String, receiver: String = "v0", check: String = "button", range: Boolean = false): MutableMethod {
    val invoke = if (range) "invoke-virtual/range {v1 .. v1}" else "invoke-virtual {v1}"
    val code = InlineSmaliCompiler.compile("""
        const/4 v2, 0x0
        if-eqz p0, :merge
        iget-object v0, p0, $FIELD
        invoke-interface {$receiver}, Lkotlin/Lazy;->getValue()Ljava/lang/Object;
        move-result-object v1
        check-cast v1, LSettings;
        $invoke, LSettings;->$check()Z
        move-result v2
        :merge
        return v2
    """.trimIndent(), "", 4, false)
    val impl = ImmutableMethodImplementation(4, code, emptyList(), emptyList())
    return MutableMethod(ImmutableMethod("LGuide;", name, emptyList(), "Z", 1, emptySet(), emptySet(), impl))
}

fun main() {
    val fields = setOf(FIELD)
    val valid = listOf(reader("space"), reader("side", range = true))
    check(patchVoiceChecks(valid, fields) == 2)
    for (method in valid) {
        val instructions = method.implementation!!.instructions
        check(instructions[instructions.size - 2].opcode == Opcode.CONST_16)
        // The other path must still return false, skipping the inserted override.
        check((instructions[1] as BuilderOffsetInstruction).target.location.index == instructions.lastIndex)
    }
    check(patchVoiceChecks(listOf(reader("only")), fields) == 1)
    for (invalid in listOf(
        listOf(reader("mismatch", receiver = "v2")),
        listOf(reader("valid"), reader("ambiguous", check = "somethingElse")),
        listOf(reader("one"), reader("two"), reader("three")),
    )) {
        check(runCatching { patchVoiceChecks(invalid, fields) }.exceptionOrNull() is PatchException)
        check(invalid.none { m -> m.instructions().any { it.opcode == Opcode.CONST_16 } })
    }
}
