package org.ungoogled.patches.samsung

import app.morphe.patcher.PackageMetadata
import app.morphe.patcher.PatcherConfig
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.util.PatchClasses
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.value.IntEncodedValue
import com.android.tools.smali.dexlib2.iface.value.StringEncodedValue
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef
import com.android.tools.smali.dexlib2.immutable.ImmutableField
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.value.ImmutableIntEncodedValue
import com.android.tools.smali.dexlib2.immutable.value.ImmutableStringEncodedValue
import org.ungoogled.patches.coloroslauncher.misc.redirectHiddenMembers
import java.io.File

private const val APP = "Lfixture/App;"
private const val HELPER = "Lorg/ungoogled/fixture/Helper;"
private const val SHIM = "Lorg/ungoogled/fixture/Shim;"
private const val INT = "Landroid/fixture/Test;->semValue:I"
private const val LONG = "Landroid/fixture/Test;->semWide:J"
private const val STATIC_INT = "Landroid/fixture/Test;->SEM_VALUE:I"
private const val STATIC_LONG = "Landroid/fixture/Test;->SEM_WIDE:J"

/** Exercise the real Morphe transformations on an in-memory class with colliding dex field names. */
private fun exercise(colorOs: Boolean) {
    val context = BytecodePatchContext(PatcherConfig(File("unused")), PackageMetadata("fixture", "1", "1", null))
    val static = AccessFlags.STATIC.value
    val fields = listOf(
        ImmutableField(APP, "a", "I", static, ImmutableIntEncodedValue(7), null, null),
        ImmutableField(APP, "a", "Ljava/lang/String;", static, ImmutableStringEncodedValue("before"), null, null),
    )
    val method = ImmutableMethod(APP, "write", emptyList(), "V", static, null, null, MutableMethodImplementation(257))
        .toMutable().apply {
            addInstructions(
                0,
                """
                    iput v15, v0, $INT
                    iput-wide v14, v0, $LONG
                    iput-wide v15, v14, $LONG
                    sput v15, $STATIC_INT
                    sput v16, $STATIC_INT
                    sput-wide v255, $STATIC_LONG
                    return-void
                """,
            )
        }
    context.patchClasses = PatchClasses(setOf(
        ImmutableClassDef(APP, 0, "Ljava/lang/Object;", null, null, null, fields, listOf(method)),
        ImmutableClassDef(SHIM, 0, "Ljava/lang/Object;", null, null, null, null, null),
    ))

    check(context.rewriteStringLiterals { if (it == "before") "after" else null } == 1)
    val updated = context.classDefBy(APP).staticFields.associateBy { it.type }
    check((updated.getValue("I").initialValue as IntEncodedValue).value == 7)
    check((updated.getValue("Ljava/lang/String;").initialValue as StringEncodedValue).value == "after")

    val moved = if (colorOs) context.redirectHiddenMembers(HELPER, SHIM, setOf(INT, LONG, STATIC_INT, STATIC_LONG))
                else context.redirectOneUiMembers(HELPER, SHIM)
    check(moved.second == 6)
    val registers = context.classDefBy(APP).methods.single().implementation!!.instructions.take(6).map {
        when (it) {
            is FiveRegisterInstruction -> listOf(it.registerC, it.registerD, it.registerE).take(it.registerCount)
            is RegisterRangeInstruction -> List(it.registerCount) { i -> it.startRegister + i }
            else -> error("Expected setter call, got ${it.opcode}")
        }
    }
    check(registers == listOf(listOf(0, 15), listOf(0, 14, 15), listOf(14, 15, 16), listOf(15), listOf(16), listOf(255, 256)))
    check(fieldSetterCall(0, 15, true, "unused") == null)
}

fun main() {
    exercise(colorOs = false)
    exercise(colorOs = true)
}
