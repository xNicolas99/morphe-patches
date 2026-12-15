package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.removeInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.resource.ResourceType
import app.morphe.patcher.resource.hasResourceId
import app.morphe.patcher.resource.resourceId
import com.android.tools.smali.dexlib2.Opcode
import org.ungoogled.patches.samsungkeyboard.sboard.call
import org.ungoogled.patches.samsungkeyboard.sboard.instructions
import org.ungoogled.patches.samsungkeyboard.sboard.isStatic
import org.ungoogled.patches.samsungkeyboard.sboard.string

private const val HOLDER = "Lcom/samsung/android/honeyboard/textboard/candidate/view/CandidateTableLayout;"
private const val VOICE = "Lcom/samsung/android/honeyboard/icecone/multimodal/component/MultiModalVoiceComponent;"
private const val SESSION = "Lcom/samsung/android/honeyboard/base/session/HoneySessionComponentManager;"
private const val OPEN_MIC = "invoke-static {}, Lorg/ungoogled/samsungkeyboard/LocalSuggestions;->openMicFromKeyboard()V"

internal fun BytecodePatchContext.bindCandidateHolder() {
    val name = "candidates_holder"
    if (!hasResourceId(ResourceType.ID, name) || classDefByOrNull(HOLDER)?.superclass != "Landroid/widget/FrameLayout;")
        throw PatchException("[HB-SC-001] Unknown Samsung candidate layout. Turn off Prefer Samsung suggestion bar.")
    mutableClassDefBy("Lorg/ungoogled/samsungkeyboard/SamsungCandidates;").methods.single {
        it.name == "holderId" && it.parameterTypes.isEmpty() && it.returnType == "I" && it.isStatic
    }.addInstructions(0, "const v0, ${resourceId(ResourceType.ID, name)}\nreturn v0")
}

/** Only the two verified click-to-start paths of 594075400. Preserve long press and active-session stop. */
internal fun BytecodePatchContext.bindNavigationMic() {
    fun mismatch(): Nothing = throw PatchException("[HB-SC-002] Unknown Samsung voice controls. Turn off Use Samsung navigation microphone.")
    if (classDefByOrNull(VOICE) == null) mismatch()
    val component = mutableClassDefBy(VOICE)
    fun click(name: String) = component.methods.singleOrNull {
        it.name == name && it.returnType == "V" && it.parameterTypes.isEmpty() && !it.isStatic
    } ?: mismatch()

    val direct = click("onIntentClick")
    val honey = click("onIntentClickHoneyVoice")
    val calls = direct.instructions()
    val start = calls.indices.singleOrNull { calls[it].call() == "Lpl/b;->a(Ljava/lang/String;)V" } ?: mismatch()
    if (calls.count { it.call() == "$VOICE->onIntentClickHoneyVoice()V" } != 1 ||
        calls.getOrNull(start - 1)?.opcode != Opcode.CONST_4 ||
        calls[start].opcode != Opcode.INVOKE_INTERFACE ||
        calls.getOrNull(start + 1)?.opcode != Opcode.RETURN_VOID) mismatch()

    val code = honey.instructions()
    val idle = code.indices.singleOrNull { code[it].call() == "$VOICE->getHoneySessionComponentManager()$SESSION" } ?: mismatch()
    val launch = code.indices.singleOrNull { code[it].call() == "Lch/f;->c(Lkotlin/jvm/functions/Function0;)V" } ?: mismatch()
    if (code.getOrNull(idle - 2)?.call() != "Lch/f;->e()V" || code.getOrNull(idle - 1)?.opcode != Opcode.GOTO ||
        code[idle].opcode != Opcode.INVOKE_DIRECT || code.getOrNull(idle + 1)?.opcode != Opcode.MOVE_RESULT_OBJECT ||
        code.getOrNull(idle + 5)?.string() != "voiceInputCount" || launch != idle + 11 ||
        code[launch].opcode != Opcode.INVOKE_INTERFACE || code.getOrNull(launch + 1)?.opcode != Opcode.INVOKE_VIRTUAL)
        mismatch()

    direct.replaceInstruction(start, OPEN_MIC)
    // The branch to IDLE targets the first instruction. Keep its label and end before Samsung's start statistics.
    honey.replaceInstruction(idle, OPEN_MIC)
    honey.replaceInstruction(idle + 1, "return-void")
    honey.removeInstructions(idle + 2, launch - idle - 1)
}
