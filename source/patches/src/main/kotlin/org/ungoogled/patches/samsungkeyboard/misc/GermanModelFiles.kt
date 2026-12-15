package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.patch.PatchException
import java.io.File
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipFile

private const val MAX_MODEL = 96L * 1024 * 1024

/** Only accept a flat factory directory exported from a trusted device. No raw Store APKs or learned data. */
internal fun packageGermanModel(source: File, asset: (String) -> File) {
    fun checkModel(valid: Boolean) {
        if (!valid) throw PatchException("Expected a complete static SwiftKey/de export with config.xml and binary data. Use tools/export_german_model.py.")
    }
    checkModel(source.isFile && source.length() in 1..MAX_MODEL)
    ZipFile(source).use { zip ->
        checkModel(zip.size() in 2..64)
        val entries = zip.entries().toList().sortedBy { it.name }
        val allowed = Regex("""de/(config\.xml|[A-Za-z0-9._-]{1,100}\.(lm|config|bin|dat|model))""")
        checkModel(entries.all { allowed.matches(it.name) && it.size in 1..MAX_MODEL &&
            !it.name.contains("..") && !it.name.contains("dynamic", true) && !it.name.contains("learned", true) })
        checkModel(entries.map { it.name.lowercase() }.distinct().size == entries.size && entries.sumOf { it.size } <= MAX_MODEL)
        val config = entries.singleOrNull { it.name == "de/config.xml" } ?: throw PatchException("Missing de/config.xml.")
        checkModel(config.size <= 65536)
        val xml = zip.getInputStream(config).use { it.readNBytes(65537).toString(Charsets.UTF_8) }
        checkModel(!xml.contains("<!", true) && Regex("""<Version>[0-9]+(\.[0-9]+)*</Version>""").containsMatchIn(xml))
        // Never pass archive paths to the resource patcher. Use a digest per file for first-run staging.
        val index = StringBuilder()
        val buffer = ByteArray(32768)
        var binary = false
        for ((i, entry) in entries.withIndex()) {
            val target = asset("$i.bin")
            checkModel(!target.exists())
            target.parentFile.mkdirs()
            val hash = MessageDigest.getInstance("SHA-256")
            val crc = CRC32()
            var size = 0L
            zip.getInputStream(entry).use { input ->
                target.outputStream().use { out ->
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        size += n
                        checkModel(size <= entry.size)
                        if (size == n.toLong()) {
                            val magic = String(buffer, 0, minOf(n, 4), Charsets.ISO_8859_1)
                            checkModel(magic !in listOf("\u007fELF", "dex\n", "PK\u0003\u0004", "\u00ca\u00fe\u00ba\u00be"))
                        }
                        if (entry !== config && entry.size >= 4096 && !binary)
                            binary = (0 until n).any { buffer[it] == 0.toByte() }
                        hash.update(buffer, 0, n)
                        crc.update(buffer, 0, n)
                        out.write(buffer, 0, n)
                    }
                }
            }
            checkModel(size == entry.size && crc.value == entry.crc)
            index.append(hash.digest().joinToString("") { "%02x".format(it) })
                .append(' ').append(entry.name.removePrefix("de/")).append('\n')
        }
        checkModel(binary)
        val target = asset("index")
        checkModel(!target.exists())
        target.writeText(index.toString())
    }
}
