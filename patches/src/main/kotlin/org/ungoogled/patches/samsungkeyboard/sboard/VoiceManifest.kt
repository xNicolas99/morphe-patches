package org.ungoogled.patches.samsungkeyboard.sboard

import org.w3c.dom.Document
import org.w3c.dom.Element

private const val DICTATION = "org.ungoogled.samsungkeyboard.VoiceActivity"
private const val RECORD_AUDIO = "android.permission.RECORD_AUDIO"
private const val SERVICE = "android.speech.RecognitionService"

internal fun addDictation(manifest: Document, selectionAction: Boolean = true, fail: (String) -> Nothing) {
    fun Element.elements(tag: String) = getElementsByTagName(tag).let { list ->
        (0 until list.length).map { list.item(it) as Element }
    }
    fun Element.named(tag: String, name: String) = elements(tag).filter { it.getAttribute("android:name") == name }
    fun Element.append(tag: String, name: String? = null) = manifest.createElement(tag).also {
        if (name != null) it.setAttribute("android:name", name)
        appendChild(it)
    }

    val root = manifest.documentElement
    val app = root.elements("application").singleOrNull() ?: fail("expected one keyboard application")
    if (selectionAction && app.named("activity", DICTATION).isNotEmpty()) fail("dictation activity already declared")

    val permissions = root.named("uses-permission", RECORD_AUDIO) + root.named("uses-permission-sdk-23", RECORD_AUDIO)
    if (permissions.isEmpty()) {
        val permission = manifest.createElement("uses-permission")
        permission.setAttribute("android:name", RECORD_AUDIO)
        root.insertBefore(permission, app)
    } else if (permissions.all { (it.getAttribute("android:maxSdkVersion").toIntOrNull() ?: Int.MAX_VALUE) < 33 }) {
        fail("keyboard restricts microphone access to older Android versions")
    }

    val queries = root.elements("queries").firstOrNull()
        ?: manifest.createElement("queries").also { root.insertBefore(it, app) }
    if (queries.named("action", SERVICE).isEmpty()) queries.append("intent").append("action", SERVICE)

    if (!selectionAction) return
    app.append("activity", DICTATION).apply {
        setAttribute("android:label", "Offline dictation")
        setAttribute("android:theme", "@android:style/Theme.DeviceDefault.DayNight")
        setAttribute("android:exported", "true")
        setAttribute("android:excludeFromRecents", "true")
        // A recreated dialog has no selection to answer any more. Turning the phone must not end the dictation.
        setAttribute("android:configChanges", "orientation|screenSize|smallestScreenSize|screenLayout|keyboardHidden|uiMode")
        append("intent-filter").apply {
            append("action", "android.intent.action.PROCESS_TEXT")
            append("category", "android.intent.category.DEFAULT")
            append("data").setAttribute("android:mimeType", "text/plain")
        }
    }
}
