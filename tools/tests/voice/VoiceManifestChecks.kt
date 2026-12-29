package org.ungoogled.patches.samsungkeyboard.sboard

import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

fun main() {
    val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
    fun manifest(pkg: String, entries: String) = builder.parse("""
        <manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$pkg">
            $entries
            <application><service android:name="Original"/></application>
        </manifest>
    """.trimIndent().byteInputStream())
    val permission = """<uses-permission android:name="android.permission.RECORD_AUDIO"/>"""
    val query = """<queries><intent><action android:name="android.speech.RecognitionService"/></intent></queries>"""
    for (pkg in listOf("com.samsung.android.honeyboard", "org.ungoogled.honeyboard", "org.ungoogled.sboard")) {
        for (extra in listOf("", permission, query, permission + query)) {
            val xml = manifest(pkg, extra)
            addDictation(xml) { error(it) }
            fun only(name: String) = xml.getElementsByTagName(name).let { list ->
                check(list.length == 1)
                list.item(0) as Element
            }
            check(xml.documentElement.getAttribute("package") == pkg)
            check(only("service").getAttribute("android:name") == "Original")
            check(only("uses-permission").getAttribute("android:name") == "android.permission.RECORD_AUDIO")
            check(only("intent").getElementsByTagName("action").length == 1)
            check(only("activity").getAttribute("android:name") == "org.ungoogled.samsungkeyboard.VoiceActivity")
            check(only("activity").getAttribute("android:exported") == "true")
            // Rotation, folding and dark mode must not recreate the dialog and lose its selection.
            check(only("activity").getAttribute("android:configChanges").split("|").containsAll(
                listOf("orientation", "screenSize", "smallestScreenSize", "screenLayout", "uiMode")))
            check(only("data").getAttribute("android:mimeType") == "text/plain")
            check((only("intent-filter").getElementsByTagName("action").item(0) as Element)
                .getAttribute("android:name") == "android.intent.action.PROCESS_TEXT")
            check(runCatching { addDictation(xml) { error(it) } }.isFailure)
        }
    }
    val limited = manifest("test", permission.replace("/>", """ android:maxSdkVersion="30"/>"""))
    check(runCatching { addDictation(limited) { error(it) } }.isFailure)
    check(limited.getElementsByTagName("activity").length == 0)
}
