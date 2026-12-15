package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import org.ungoogled.patches.samsungkeyboard.SamsungKeyboardConstants.COMPATIBILITY_SAMSUNG_KEYBOARD
import org.ungoogled.patches.samsungkeyboard.sboard.argumentRegisters
import org.ungoogled.patches.samsungkeyboard.sboard.call

private const val DOWNLOADS = "Lorg/ungoogled/samsungkeyboard/Downloads;"
private const val LANGUAGES = "Lorg/ungoogled/samsungkeyboard/Languages;"
private const val DOWNLOAD_MANAGER = "Lcom/samsung/android/honeyboard/base/languagedownload/lmdownload/LanguageDownloadManager;"
private const val LANGUAGE = "Lcom/samsung/android/honeyboard/base/languagepack/language/Language;"

/** Logged by the keyboard's request to Samsung's Galaxy Store server when it cannot close the answer's stream. */
private const val FETCH_LOG = "failed to close session"

/** The Languages page's row for one language (its toString names it), and the label of its "preloaded" flag there. */
private const val LANGUAGE_ROW = "LanguageDownloadItem(language="
private const val PRELOADED_LABEL = ", isPreloaded="

/** Logged by a language download that ends without a download address from Samsung. */
private const val FILE_INFO_ERROR = "LM_DOWNLOAD_FILE_INFO_ERROR"

private fun Method.strings() =
    implementation?.instructions?.mapNotNull { ((it as? ReferenceInstruction)?.reference as? StringReference)?.string }
        ?: emptyList()

/** Leave the stock availability, registration and request decisions intact. */
internal val languageDownloadsPatch = bytecodePatch(
    description = "Reports Samsung language service errors and clears failed downloads.",
) {
    extendWith(SAMSUNG_KEYBOARD_EXTENSION)

    execute {
        val service = mutableClassDefBy("Lcom/samsung/android/honeyboard/service/HoneyBoardService;")
        service.methods.singleOrNull { it.name == "onCreate" && it.parameterTypes.isEmpty() && it.returnType == "V" }
            ?.addInstruction(0, "invoke-static/range { p0 .. p0 }, $DOWNLOADS->attach(Landroid/content/Context;)V")
            ?: throw PatchException("[HB-LD-001] HoneyBoardService.onCreate not found")

        // The request: String(String url), the server's answer as text ("" when the request failed). Static in the
        // ...300 builds, an instance method in the ...400 ones.
        val fetches = mutableListOf<Method>()
        classDefForEach { c ->
            c.methods.filterTo(fetches) { m ->
                m.returnType == "Ljava/lang/String;" && m.parameterTypes.map(CharSequence::toString) == listOf("Ljava/lang/String;") &&
                    FETCH_LOG in m.strings()
            }
        }
        val fetch = fetches.singleOrNull() ?: throw PatchException("[HB-LD-002] Galaxy Store request not found (${fetches.size} candidates)")
        val key = "${fetch.definingClass}->${fetch.name}(Ljava/lang/String;)Ljava/lang/String;"
        fun Any.calls() = this is ReferenceInstruction && (reference as? MethodReference)?.let { r ->
            "${r.definingClass}->${r.name}(${r.parameterTypes.joinToString("")})${r.returnType}" == key
        } == true

        // Every use of the answer: right after the call's result is taken.
        val sites = mutableListOf<Pair<String, Method>>()
        classDefForEach { c ->
            if (c.type.startsWith("Lorg/ungoogled/")) return@classDefForEach
            c.methods.filter { m ->
                m.implementation?.instructions?.any { it.calls() } == true
            }.forEach { sites += c.type to it }
        }
        var answers = 0
        for ((type, method) in sites) {
            // Samsung also requests the same service for background version checks.
            // Classify at build time. Never pass the request URL to the extension.
            val markers = method.strings()
            val callback = when {
                "[getDownloadInfo] url = " in markers -> "downloadAnswer"
                "[update Check] url = " in markers || "[updateCheck] url: " in markers -> "updateAnswer"
                else -> "answer"
            }
            val mutable = mutableClassDefBy(type).methods.first {
                it.name == method.name && it.parameterTypes == method.parameterTypes && it.returnType == method.returnType
            }
            val instructions = mutable.implementation!!.instructions
            for (index in instructions.indices.reversed()) {
                if (!instructions[index].calls()) continue
                val result = instructions.getOrNull(index + 1)
                if (result?.opcode != Opcode.MOVE_RESULT_OBJECT) continue
                // The range form, since the result's register may be past v15.
                val register = "v${(result as OneRegisterInstruction).registerA}"
                mutable.addInstruction(index + 2, "invoke-static/range { $register .. $register }, $DOWNLOADS->$callback(Ljava/lang/String;)V")
                answers++
            }
        }
        // Measured against 5.9.40.48 and 5.9.40.12: the download, the update check and the update check for several
        // languages.
        if (answers == 0) throw PatchException("[HB-LD-003] no use of the Galaxy Store answer found")

        // The download's end in error: (int code, String detail) in the class that names its codes.
        val ends = mutableListOf<Method>()
        classDefForEach { c ->
            c.methods.filterTo(ends) { m ->
                m.returnType == "V" && m.parameterTypes.map(CharSequence::toString) == listOf("I", "Ljava/lang/String;") &&
                    FILE_INFO_ERROR in m.strings()
            }
        }
        val end = ends.singleOrNull() ?: throw PatchException("[HB-LD-004] language download error handler not found (${ends.size} candidates)")
        if (AccessFlags.STATIC.isSet(end.accessFlags)) throw PatchException("[HB-LD-005] language download error handler is static")
        // The list of running downloads the settings pages show: its method that ends one, by language, is the one that
        // tells the download manager both to fail and to cancel it. Each list hands itself and that method to Downloads.
        val ending = mutableListOf<Method>()
        classDefForEach { c ->
            c.methods.filterTo(ending) { m ->
                val calls = m.implementation?.instructions?.mapNotNull {
                    ((it as? ReferenceInstruction)?.reference as? MethodReference)?.takeIf { r -> r.definingClass == DOWNLOAD_MANAGER }?.name
                } ?: emptyList()
                !AccessFlags.STATIC.isSet(m.accessFlags) && m.returnType == "V" &&
                    m.parameterTypes.map(CharSequence::toString) == listOf(LANGUAGE, "Z") &&
                    "failToDownload" in calls && "cancelDownload" in calls
            }
        }
        val ender = ending.singleOrNull() ?: throw PatchException("[HB-LD-006] running downloads list not found (${ending.size} candidates)")
        // In 594075400 two enqueue paths register a job by language ID. Retain the identity of the
        // live table so a late callback cannot cancel a different job for the same language.
        var callback = "failed"
        val queue = "Lo50/h;"
        if (end.definingClass == "Lo50/c;" && ender.definingClass == "Lei/i;" && classDefByOrNull(queue) != null) {
            val registrations = mutableClassDefBy(queue).methods.mapNotNull { m ->
                val code = m.implementation?.instructions ?: return@mapNotNull null
                val put = code.indices.singleOrNull {
                    code[it].call() == "Landroid/util/SparseArray;->put(ILjava/lang/Object;)V"
                } ?: return@mapNotNull null
                val add = code.getOrNull(put - 4) ?: return@mapNotNull null
                if (add.call() !in setOf("Lei/i;->f(${LANGUAGE}Lru0/f;Z)V", "Lei/i;->e(${LANGUAGE}Lru0/f;Z)V") ||
                    code[put - 2].call() != "$LANGUAGE->getId()I") return@mapNotNull null
                val list = add.argumentRegisters().first()
                val map = code[put].argumentRegisters().first()
                if (map > 15 || list > 15 || (put - 3 until put).any { i ->
                        code[i].opcode.setsRegister() && (code[i] as? OneRegisterInstruction)?.registerA == list
                    }) return@mapNotNull null
                Triple(m, put + 1, "invoke-static { v$list, v$map }, $DOWNLOADS->active(Ljava/lang/Object;Landroid/util/SparseArray;)V")
            }
            if (registrations.size == 2) {
                for ((method, at, call) in registrations) method.addInstruction(at, call)
                callback = "failedTracked"
            }
        }

        // The download itself (it holds the language) and the code: this and the int, consecutive.
        mutableClassDefBy(end.definingClass).methods.first {
            it.name == end.name && it.parameterTypes == end.parameterTypes && it.returnType == end.returnType
        }.addInstruction(0, "invoke-static/range { p0 .. p1 }, $DOWNLOADS->$callback(Ljava/lang/Object;I)V")

        var lists = 0
        for (constructor in mutableClassDefBy(ender.definingClass).methods.filter { it.name == "<init>" }) {
            val implementation = constructor.implementation ?: continue
            // Two registers that are free once the constructor returns.
            val words = constructor.parameterTypes.sumOf { if (it.toString() == "J" || it.toString() == "D") 2 else 1 }
            if (implementation.registerCount - words - 1 < 2) {
                throw PatchException("[HB-LD-007] no free registers in ${ender.definingClass} constructor")
            }
            val returns = implementation.instructions.withIndex().filter { it.value.opcode == Opcode.RETURN_VOID }.map { it.index }
            for (index in returns.reversed()) {
                // Replaced in place, so a branch to the return runs it too.
                constructor.replaceInstruction(index, "move-object/from16 v0, p0")
                constructor.addInstructions(
                    index + 1,
                    """
                        const-string v1, "${ender.name}"
                        invoke-static/range { v0 .. v1 }, $DOWNLOADS->downloads(Ljava/lang/Object;Ljava/lang/String;)V
                        return-void
                    """,
                )
                lists++
            }
        }
        if (lists == 0) throw PatchException("[HB-LD-008] ${ender.definingClass} has no constructor")

        java.util.logging.Logger.getLogger("SamsungKeyboard").info("Galaxy Store answers: $answers; download lists: $lists")
    }
}

/**
 * Some builds load the row's flags up front. Trace the register passed to append(boolean) for
 * this specific label, never the first boolean read after the label (it may be a different flag).
 */
internal fun printedPreloadedField(method: Method): FieldReference {
    fun mismatch(): Nothing = throw PatchException("[HB-LD-009] ${method.definingClass}: cannot trace $PRELOADED_LABEL to one boolean field")
    val code = method.implementation?.instructions?.toList() ?: mismatch()
    val label = code.indices.singleOrNull { i ->
        ((code[i] as? ReferenceInstruction)?.reference as? StringReference)?.string == PRELOADED_LABEL
    } ?: mismatch()
    val labelRegister = (code[label] as? OneRegisterInstruction)?.registerA ?: mismatch()
    val builder = "Ljava/lang/StringBuilder;"
    val appendLabel = code.getOrNull(label + 1)?.takeIf {
        it.call() == "$builder->append(Ljava/lang/String;)$builder"
    }?.argumentRegisters()?.takeIf { it.size == 2 && it[1] == labelRegister } ?: mismatch()
    val appendValue = (label + 2 until minOf(code.size, label + 6)).firstOrNull {
        code[it].call() != null
    } ?: mismatch()
    val value = code[appendValue]
    if (value.call() != "$builder->append(Z)$builder") mismatch()
    val target = value.argumentRegisters().takeIf { it.size == 2 } ?: mismatch()
    var receiver = appendLabel[0]
    for (i in label + 2 until appendValue) {
        val insn = code[i]
        if (insn.opcode == Opcode.NOP) continue
        if (insn.opcode == Opcode.MOVE_RESULT_OBJECT && i == label + 2) {
            receiver = (insn as OneRegisterInstruction).registerA
        } else if (insn.opcode != Opcode.IGET_BOOLEAN || (insn as TwoRegisterInstruction).registerA == receiver) mismatch()
    }
    if (receiver != target[0]) mismatch()
    val source = target[1]
    for (i in appendValue - 1 downTo 0) {
        val insn = code[i]
        if (insn is OffsetInstruction || !insn.opcode.canContinue()) mismatch()
        if (!insn.opcode.setsRegister()) continue
        val dest = (insn as? OneRegisterInstruction)?.registerA ?: mismatch()
        if (insn.opcode.setsWideRegister() && dest + 1 == source) mismatch()
        if (dest != source) continue
        if (insn.opcode != Opcode.IGET_BOOLEAN) mismatch()
        return ((insn as ReferenceInstruction).reference as? FieldReference)?.takeIf {
            it.definingClass == method.definingClass && it.type == "Z"
        } ?: mismatch()
    }
    mismatch()
}

/** An explicit fallback for users who cannot obtain models. Only the settings row is affected. */
@Suppress("unused")
val bundledTypingLayoutsPatch = bytecodePatch(
    name = "Use bundled typing layouts",
    description = "Replaces download buttons with layout switches where possible. No prediction models are installed. Leave off to try regular downloads.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SAMSUNG_KEYBOARD)
    extendWith(SAMSUNG_KEYBOARD_EXTENSION)

    execute {
        // The Languages page's row: the field its toString prints after ", isPreloaded=", and each constructor that
        // stores a parameter there gets that parameter from Languages.preloaded first.
        val rowClasses = mutableListOf<com.android.tools.smali.dexlib2.iface.ClassDef>()
        classDefForEach { c ->
            if (c.methods.any { it.name == "toString" && it.parameterTypes.isEmpty() && LANGUAGE_ROW in it.strings() }) rowClasses += c
        }
        val rowClass = rowClasses.singleOrNull() ?: throw PatchException("[HB-LD-010] Languages page row ($LANGUAGE_ROW): ${rowClasses.size} candidates")
        val toString = rowClass.methods.first { it.name == "toString" && it.parameterTypes.isEmpty() }
        val preloadedField = printedPreloadedField(toString)
        var rows = 0
        for (constructor in mutableClassDefBy(rowClass.type).methods.filter { it.name == "<init>" }) {
            val implementation = constructor.implementation ?: continue
            val parameters = constructor.parameterTypes.map(CharSequence::toString)
            // Parameter registers: p0 is this, then one per parameter (two for long and double).
            val firstParameter = implementation.registerCount - 1 - parameters.sumOf { if (it == "J" || it == "D") 2 else 1 }
            fun parameterRegister(index: Int) =
                firstParameter + 1 + parameters.take(index).sumOf { if (it == "J" || it == "D") 2 else 1 }
            val languageIndex = parameters.indexOf(LANGUAGE)
            if (languageIndex < 0) continue
            val store = implementation.instructions.firstOrNull {
                it.opcode == Opcode.IPUT_BOOLEAN && ((it as ReferenceInstruction).reference as FieldReference).let { f ->
                    f.definingClass == preloadedField.definingClass && f.name == preloadedField.name
                }
            } as? TwoRegisterInstruction ?: continue
            val preloadedIndex = parameters.indices.firstOrNull { parameters[it] == "Z" && parameterRegister(it) == store.registerA } ?: continue
            val language = parameterRegister(languageIndex)
            val preloaded = parameterRegister(preloadedIndex)
            if (language > 15 || preloaded > 15) throw PatchException("[HB-LD-011] ${rowClass.type}.<init>: parameters past v15")
            constructor.addInstructions(
                0,
                """
                    invoke-static { v$language, v$preloaded }, $LANGUAGES->preloaded(Ljava/lang/Object;Z)Z
                    move-result v$preloaded
                """,
            )
            rows++
        }
        // Measured against 5.9.40.48 (one constructor) and 5.9.40.12 (the full one; Kotlin's defaults one delegates).
        if (rows == 0) throw PatchException("[HB-LD-012] ${rowClass.type}: no constructor stores the preloaded flag")

        java.util.logging.Logger.getLogger("SamsungKeyboard").info(
            "Layout-only language rows: ${rowClass.type} ($rows)",
        )
    }
}
