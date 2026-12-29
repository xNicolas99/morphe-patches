package org.ungoogled.patches.samsung

import org.w3c.dom.Document
import org.w3c.dom.Element

/** Requests [permissions] in this manifest where the app does not already; returns the ones added. */
internal fun Document.requestPermissions(vararg permissions: String): List<String> {
    val declared = getElementsByTagName("uses-permission").let { list ->
        (0 until list.length).map { (list.item(it) as Element).getAttribute("android:name") }.toSet()
    }
    val missing = permissions.filter { it !in declared }
    for (permission in missing) {
        documentElement.appendChild(createElement("uses-permission").apply { setAttribute("android:name", permission) })
    }
    return missing
}
