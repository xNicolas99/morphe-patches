package org.ungoogled.patches.samsung

/**
 * A static field write always has consecutive arguments. A receiver before a wide value can
 * also use /range if adjacent. Otherwise every word has to fit in the four-bit invoke format.
 */
internal fun fieldSetterCall(receiver: Int?, value: Int, wide: Boolean, target: String): String? {
    val last = if (wide) value + 1 else value
    if (receiver == null || receiver + 1 == value) {
        return "invoke-static/range { v${receiver ?: value} .. v$last }, $target"
    }
    if (receiver > 15 || last > 15) return null
    val args = if (wide) "v$value, v$last" else "v$value"
    return "invoke-static { v$receiver, $args }, $target"
}
