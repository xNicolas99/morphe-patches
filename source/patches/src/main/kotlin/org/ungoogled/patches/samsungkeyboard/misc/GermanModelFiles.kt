package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.patch.PatchException
import java.io.File
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipFile

private const val MAX_MODEL = 96L * 1024 * 1024

/** Only accept a single private Galaxy export. No raw Store APKs or learned data. */
internal fun packageGermanModel(source: File, asset: (String) -> File) {
    fun checkModel(valid: Boolean) {
        if (!valid) throw PatchException("Select the original Honeyboard-DE.zip or Honeyboard-DE-TF.zip from your Galaxy. The model folder, configuration and static data must be complete.")
    }
    checkModel(source.isFile && source.length() in 1..MAX_MODEL)
    ZipFile(source).use { zip ->
        checkModel(zip.size() in 2..64)
        val entries = zip.entries().toList().sortedBy { it.name }
        val tf = entries.first().name.startsWith("de_tf/")
        val root = if (tf) "de_tf/" else "de/"
        val allowed = if (tf)
            Regex("""de_tf/(config\.xml|(emoji_search/)?(\.config|[A-Za-z0-9._+-]{1,100}\.(lm[123]?|config|bin|dat|model|json|zlib)))""")
        else Regex("""de/(config\.xml|\.config|[A-Za-z0-9._-]{1,100}\.(lm|config|bin|dat|model))""")
        val excluded = listOf("..", "dynamic", "learned", "personal", "original.lm", "user", "history", "backup", "account", "private")
        checkModel(entries.all { entry ->
            allowed.matches(entry.name) && entry.size in 1..MAX_MODEL &&
                (!entry.name.endsWith(".json") || entry.size <= 65536) &&
                excluded.none { entry.name.contains(it, ignoreCase = true) }
        })
        if (tf) {
            val paths = entries.map { it.name.removePrefix(root) }
            val search = paths.filter { it.startsWith("emoji_search/") }
            if (search.isNotEmpty()) checkModel("emoji_search/.config" in search && search.any { it.endsWith(".lm") })
            checkModel(listOf(".config", ".lm", ".lm1", ".lm2", ".lm3", ".json").all { suffix ->
                paths.any { '/' !in it && it.endsWith(suffix) }
            })
        }
        checkModel(entries.map { it.name.lowercase() }.distinct().size == entries.size && entries.sumOf { it.size } <= MAX_MODEL)
        val config = entries.singleOrNull { it.name == root + "config.xml" } ?: throw PatchException("Missing German config.xml.")
        checkModel(config.size <= 65536)
        val xml = zip.getInputStream(config).use { it.readNBytes(65537).toString(Charsets.UTF_8) }
        checkModel(!xml.contains("<!", true) && Regex("""<Version>\s*[0-9]+(\.[0-9]+)*\s*</Version>""").containsMatchIn(xml))
        // Never pass archive paths to the resource patcher. Use a digest per file for first-run staging.
        val index = StringBuilder(if (tf) "#de_tf\n" else "")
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
                        if (entry !== config && (!tf || (entry.name.endsWith(".lm") &&
                            !entry.name.startsWith("de_tf/emoji_search/"))) && entry.size >= 4096 && !binary)
                            binary = (0 until n).any { buffer[it] == 0.toByte() }
                        hash.update(buffer, 0, n)
                        crc.update(buffer, 0, n)
                        out.write(buffer, 0, n)
                    }
                }
            }
            checkModel(size == entry.size && crc.value == entry.crc)
            index.append(hash.digest().joinToString("") { "%02x".format(it) })
                .append(' ').append(entry.name.removePrefix(root)).append('\n')
        }
        checkModel(binary)
        val target = asset("index")
        checkModel(!target.exists())
        target.writeText(index.toString())
    }
}
