package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.patch.PatchException
import java.io.File
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipFile

private const val MAX_MODEL = 96L * 1024 * 1024

private const val MAX_BUNDLE = 128L * 1024 * 1024
private const val LANGUAGES = "de de_ch en_us en_gb en_au en_ca en_in es es_es es_us es_la es_mx fr fr_ca fr_fr fr_be fr_ch it it_ch nl nl_be pt pt_pt pt_br pl tr ro cs hr hu da nb fi sk sv el uk ru id vi he ar th ko"

/** Never pass an archive path to the resource patcher. Verify each language independently. */
internal fun packageGermanModel(source: File, asset: (String) -> File): Int {
    fun checkModel(valid: Boolean) {
        if (!valid) throw PatchException("Choose a complete Galaxy language ZIP. Use Honeyboard-Sprachen.zip or an original German export. Do not select the keyboard APK or its download ZIP.")
    }
    checkModel(source.isFile && source.length() in 1..MAX_BUNDLE + 1048576)
    return ZipFile(source).use { zip ->
        checkModel(zip.size() in 2..1024)
        val entries = zip.entries().toList().sortedBy { it.name }
        val packs = entries.groupBy { it.name.substringBefore('/') }
        val languages = LANGUAGES.split(" ").toSet()
        checkModel(packs.size in 1..16 && packs.keys.map { it.removeSuffix("_tf") }.toSet().size == packs.size)
        checkModel(entries.all { it.size in 1..MAX_MODEL } && entries.sumOf { it.size } <= MAX_BUNDLE)
        checkModel(entries.map { it.name.lowercase() }.distinct().size == entries.size)
        val excluded = listOf("..", "dynamic", "learned", "personal", "original.lm", "user", "history", "backup", "account", "private")
        val tfFile = Regex("""config\.xml|(emoji_search/)?(\.config|[A-Za-z0-9._+-]{1,100}\.(lm[123]?|config|bin|dat|model|json|zlib))""")
        val baseFile = Regex("""config\.xml|\.config|[A-Za-z0-9._-]{1,100}\.(lm|config|bin|dat|model)""")
        val koreanVector = Regex("""[A-Za-z0-9._+-]{0,100}\.vf""")
        val requireMainModel = mutableSetOf<String>()
        for ((root, group) in packs) {
            checkModel(root.removeSuffix("_tf") in languages && group.size in 2..64 && group.sumOf { it.size } <= MAX_MODEL)
            val tf = root.endsWith("_tf")
            val paths = group.map { it.name.substringAfter('/') }
            // Samsung also ships a non-Transformer ko directory with a .vf file and no .lm1.
            val korean = root == "ko" && paths.any { it.endsWith(".vf") }
            val allowed = if (tf || korean) tfFile else baseFile
            checkModel(group.all { entry ->
                val path = entry.name.substringAfter('/')
                entry.name.startsWith("$root/") && (allowed.matches(path) || korean && koreanVector.matches(path)) &&
                    (!entry.name.endsWith(".json") || entry.size <= 65536) &&
                    excluded.none { entry.name.contains(it, ignoreCase = true) }
            })
            if (tf || korean) {
                requireMainModel.add(root)
                val search = paths.filter { it.startsWith("emoji_search/") }
                if (search.isNotEmpty()) checkModel("emoji_search/.config" in search && search.any { it.endsWith(".lm") })
                val top = paths.filterNot { '/' in it }
                checkModel(listOf(".config", ".lm", ".lm2", ".lm3", ".json").all { suffix -> top.any { it.endsWith(suffix) } })
                if (korean) {
                    checkModel(".config" in top && top.count { it.endsWith(".vf") } == 1 && top.count { it.endsWith(".lm") } >= 2)
                } else checkModel(top.any { it.endsWith(".lm1") })
            }
            val config = group.singleOrNull { it.name == "$root/config.xml" } ?: throw PatchException("A language pack is missing config.xml.")
            checkModel(config.size <= 65536)
            val xml = zip.getInputStream(config).use { it.readNBytes(65537).toString(Charsets.UTF_8) }
            checkModel(!xml.contains("<!", true) && Regex("""<Version>\s*[0-9]+(\.[0-9]+)*\s*</Version>""").containsMatchIn(xml))
        }
        val index = StringBuilder("#packs-v1\n")
        val buffer = ByteArray(32768)
        val binary = mutableSetOf<String>()
        for ((i, entry) in entries.withIndex()) {
            val folder = entry.name.substringBefore('/')
            val isModel = entry.name.endsWith(".lm") && entry.name.count { it == '/' } == 1
            val candidate = entry.size >= 4096 && (isModel || (folder !in requireMainModel && !entry.name.endsWith("config.xml")))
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
                        if (candidate && folder !in binary && (0 until n).any { buffer[it] == 0.toByte() })
                            binary.add(folder)
                        hash.update(buffer, 0, n)
                        crc.update(buffer, 0, n)
                        out.write(buffer, 0, n)
                    }
                }
            }
            checkModel(size == entry.size && crc.value == entry.crc)
            index.append(hash.digest().joinToString("") { "%02x".format(it) })
                .append(' ').append(entry.name).append('\n')
        }
        checkModel(binary == packs.keys)
        val target = asset("index")
        checkModel(!target.exists())
        target.writeText(index.toString())
        packs.size
    }
}
