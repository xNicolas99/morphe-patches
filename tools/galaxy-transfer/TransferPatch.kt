package org.ungoogled.galaxytransfer

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.*
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import org.ungoogled.patches.samsung.redirectOneUiMembers
import org.w3c.dom.Element

private const val OBSERVER = "Lorg/ungoogled/honeyboardexport/DownloadStatus;"
private const val TRACE = "Lorg/ungoogled/honeyboardexport/StartupTrace;"
private const val APPLICATION = "com.samsung.android.honeyboard.app.HoneyBoardApplication"
private const val ACTIVITY = "org.ungoogled.honeyboardexport.TransferActivity"
private const val SEARCH_PROVIDER = "com.samsung.android.honeyboard.settings.search.provider.HoneyIndexableSearchProvider"
private const val PREDICTION = "com.samsung.android.honeyboard.settings.smarttyping.predictivetext.PredictiveTextSettings"
private const val DOWNLOADS = "Lcom/samsung/android/honeyboard/base/languagedownload/lmdownload/LanguageDownloadManager;"

private val monitor = bytecodePatch(description = "Show numeric language download results in the private Galaxy test copy.") {
    extendWith("extensions/transfer.mpe")
    execute {
        if (packageMetadata.versionCode != "594075400" || packageMetadata.versionName != "5.9.40.75")
            throw PatchException("Only Honeyboard 594075400 is supported")
        // The Galaxy may expose fewer framework members to an ordinary app than to
        // the preinstalled keyboard. Reuse just the framework adapter from the repo.
        val (calls, fields) = redirectOneUiMembers("Lorg/ungoogled/samsungkeyboard/OneUi;",
            "Lorg/ungoogled/samsungkeyboard/Sem;")
        if (calls != 227 || fields != 25) throw PatchException("Unexpected One UI access sites: $calls/$fields")

        val app = mutableClassDefBy("L${APPLICATION.replace('.', '/')};")
        val attach = app.methods.single { it.name == "attachBaseContext" &&
            it.parameterTypes.map(CharSequence::toString) == listOf("Landroid/content/Context;") }
        attach.addInstruction(0, "invoke-static/range {p1 .. p1}, $TRACE->attach(Landroid/content/Context;)V")
        val start = app.methods.single { it.name == "onCreate" && it.parameterTypes.isEmpty() }
        start.addInstruction(0, "invoke-static {}, $TRACE->creating()V")
        val page = mutableClassDefBy("Lcom/samsung/android/honeyboard/settings/common/CommonSettingsActivity;")
        page.methods.single { it.name == "onCreate" && it.parameterTypes.size == 1 }
            .addInstruction(0, "invoke-static {}, $TRACE->settings()V")

        val prediction = "L${PREDICTION.replace('.', '/')}"
        val fragment = mutableClassDefBy("${prediction}Fragment;")
        fragment.methods.single { it.name == "onCreate" && it.parameterTypes.size == 1 }
            .addInstruction(0, "invoke-static {}, $TRACE->predictionPage()V")
        // The switch's original getId and availability check are consecutive. Observe
        // the two results before Samsung branches. Leave every register untouched.
        val toggle = fragment.methods.single { it.name == "y1" && it.returnType == "Z" }
        val switch = toggle.implementation!!.instructions
        val id = (switch[12] as? ReferenceInstruction)?.reference as? MethodReference
        val check = (switch[14] as? ReferenceInstruction)?.reference as? MethodReference
        if (id?.name != "getId" || id.returnType != "I" ||
            id.definingClass != "Lcom/samsung/android/honeyboard/base/languagepack/language/Language;" ||
            switch[13].opcode != Opcode.MOVE_RESULT || (switch[13] as OneRegisterInstruction).registerA != 2 ||
            check?.definingClass != DOWNLOADS || check.name != "isPreloadedOrDownloadedLanguage" ||
            check.returnType != "Z" || (switch[14] as? FiveRegisterInstruction)?.registerD != 2 ||
            switch[15].opcode != Opcode.MOVE_RESULT || (switch[15] as OneRegisterInstruction).registerA != 1 ||
            switch[16].opcode != Opcode.IF_NEZ || (switch[16] as OneRegisterInstruction).registerA != 1)
            throw PatchException("Unexpected Samsung prediction switch")
        toggle.addInstruction(16, "invoke-static {v2, v1}, $TRACE->prediction(IZ)V")

        val owner = mutableClassDefBy("Lo50/c;")
        val result = owner.methods.single { it.name == "r" && it.parameterTypes.isEmpty() && it.returnType == "Z" }
        val code = result.implementation!!.instructions
        val read = (code[5] as? ReferenceInstruction)?.reference as? MethodReference
        if (read?.definingClass != "Lkl/c;" || read.name != "c" || read.returnType != "Ljava/lang/String;" ||
            code[6].opcode != Opcode.MOVE_RESULT_OBJECT || (code[6] as OneRegisterInstruction).registerA != 1)
            throw PatchException("Language response getter not found")
        result.addInstruction(7, "invoke-static {v1}, $OBSERVER->answer(Ljava/lang/String;)V")
        val errors = owner.methods.single { it.name == "y" && it.returnType == "V" &&
            it.parameterTypes.map(CharSequence::toString) == listOf("I", "Ljava/lang/String;") }
        errors.addInstruction(0, "invoke-static/range {p1 .. p1}, $OBSERVER->failure(I)V")
    }
}

@Suppress("unused")
val transferPatch = resourcePatch(
    name = "Galaxy language test",
    description = "Private standalone settings and export test. Disables both input services in this copy.",
    default = false,
) {
    compatibleWith(Compatibility(name = "Samsung Keyboard", packageName = "com.samsung.android.honeyboard",
        apkFileType = ApkFileType.APK, targets = listOf(AppTarget(version = "5.9.40.75", minSdk = 33))))
    dependsOn(monitor)
    execute {
        document("AndroidManifest.xml").use { xml ->
            val app = xml.getElementsByTagName("application").item(0) as Element
            if (xml.documentElement.getAttribute("package") != "org.ungoogled.galaxytest" ||
                app.getAttribute("android:name") != APPLICATION ||
                app.getAttribute("android:appComponentFactory") != "androidx.core.app.CoreComponentFactory")
                throw PatchException("Unexpected test package or application")
            app.setAttribute("android:appComponentFactory", "org.ungoogled.honeyboardexport.TransferFactory")
            val pages = app.getElementsByTagName("activity")
            if ((0 until pages.length).count { (pages.item(it) as Element).getAttribute("android:name") == PREDICTION } != 1)
                throw PatchException("Expected one Samsung predictive text page")
            // Samsung's search indexer requires exported=true in attachInfo. The private
            // copy has no system search integration, so omit only that registration.
            val providers = app.getElementsByTagName("provider")
            val indexer = (0 until providers.length).map { providers.item(it) as Element }
                .singleOrNull { it.getAttribute("android:name") == SEARCH_PROVIDER }
                ?: throw PatchException("Expected one Samsung settings search provider")
            if (indexer.getAttribute("android:permission") != "android.permission.READ_SEARCH_INDEXABLES")
                throw PatchException("Unexpected settings search provider permission")
            app.removeChild(indexer)
            // This build is used for language settings only. Do not expose keyboard providers
            // or request access to the user's contacts, mic, camera, media or accounts.
            val keep = setOf(
                "android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.ACCESS_WIFI_STATE", "android.permission.WAKE_LOCK",
                "android.permission.FOREGROUND_SERVICE", "android.permission.VIBRATE",
                "com.sec.android.inputmethod.permission.RESOURCEMANAGER_LANGUAGE_UPDATE",
                "com.sec.android.app.samsungapps.accesspermisson.UPDATE_EXISTS",
                "com.samsung.android.settings.permission.MANAGE_LANGUAGE_PACK"
            )
            val own = xml.getElementsByTagName("permission")
            val local = (0 until own.length).map { (own.item(it) as Element).getAttribute("android:name") }.toSet()
            for (tag in listOf("uses-permission", "uses-permission-sdk-23")) {
                val uses = xml.getElementsByTagName(tag)
                for (i in uses.length - 1 downTo 0) {
                    val node = uses.item(i) as Element
                    val name = node.getAttribute("android:name")
                    if (name !in keep && name !in local) node.parentNode.removeChild(node)
                }
            }
            for (tag in listOf("activity", "activity-alias", "receiver", "service", "provider")) {
                val components = app.getElementsByTagName(tag)
                for (i in 0 until components.length) {
                    val component = components.item(i) as Element
                    if (component.getAttribute("android:process") == ":report" ||
                        component.getAttribute("android:multiprocess") == "true")
                        throw PatchException("Unexpected component sharing the report process")
                    component.setAttribute("android:exported", "false")
                }
            }
            val services = app.getElementsByTagName("service")
            var disabled = 0
            for (i in 0 until services.length) {
                val component = services.item(i) as Element
                if (component.getAttribute("android:permission") == "android.permission.BIND_INPUT_METHOD") {
                    component.setAttribute("android:enabled", "false")
                    disabled++
                }
            }
            if (disabled != 2) throw PatchException("Unexpected input services")
            val activity = xml.createElement("activity")
            activity.setAttribute("android:name", ACTIVITY)
            activity.setAttribute("android:process", ":report")
            activity.setAttribute("android:directBootAware", "false")
            activity.setAttribute("android:exported", "true")
            activity.setAttribute("android:label", "DE-Sprachtest")
            activity.setAttribute("android:theme", "@android:style/Theme.Material.NoActionBar")
            val filter = xml.createElement("intent-filter")
            for ((type, name) in listOf("action" to "android.intent.action.MAIN", "category" to "android.intent.category.LAUNCHER")) {
                filter.appendChild(xml.createElement(type).apply { setAttribute("android:name", name) })
            }
            activity.appendChild(filter)
            app.appendChild(activity)
        }
    }
}
