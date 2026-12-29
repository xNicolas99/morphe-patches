package org.ungoogled.patches.shared

/** Whether [name] can be an app's label: an empty one would leave the launcher icon without a name. */
internal fun isAppName(name: String?): Boolean = !name.isNullOrBlank()

/**
 * [name], trimmed, as the text of an Android string resource: backslashes, quotes and apostrophes escaped, a
 * leading @ or ? too, which would otherwise be read as a reference to another resource.
 */
internal fun appNameText(name: String): String {
    val escaped = name.trim().replace("\\", "\\\\").replace("\"", "\\\"").replace("'", "\\'")
    return if (escaped.startsWith("@") || escaped.startsWith("?")) "\\$escaped" else escaped
}
