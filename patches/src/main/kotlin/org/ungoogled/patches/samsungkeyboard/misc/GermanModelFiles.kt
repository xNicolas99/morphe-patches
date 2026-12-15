package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.patch.PatchException
import org.ungoogled.honeyboardexport.LanguagePackPolicy as Policy
import java.io.File
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipFile

/** Never pass an archive path to the resource patcher. Verify each language independently. */
internal fun packageGermanModel(source: File, languages: Set<String>, asset: (String) -> File): Int {
    fun checkModel(valid: Boolean) {
        if (!valid) throw PatchException("Choose a complete Galaxy language ZIP. Use Honeyboard-Sprachen.zip or an original German export. Do not select the keyboard APK or its download ZIP.")
    }
    checkModel(source.isFile && source.length() in 1..Policy.MAX_BYTES + 1048576)
    return ZipFile(source).use { zip ->
        checkModel(zip.size() in 2..1024)
        val entries = zip.entries().toList().sortedBy { it.name }
        val packs = entries.groupBy { it.name.substringBefore('/') }
        checkModel(packs.size in 1..Policy.MAX_PACKS && packs.keys.map { it.removeSuffix("_tf") }.toSet().size == packs.size)
        checkModel(entries.all { it.size in 1..Policy.MAX_MODEL } && entries.sumOf { it.size } <= Policy.MAX_BYTES)
        checkModel(entries.map { it.name.lowercase() }.distinct().size == entries.size)
        val requireMainModel = mutableSetOf<String>()
        for ((root, group) in packs) {
            checkModel(Policy.supported(root, languages) && group.size in 2..64 && group.sumOf { it.size } <= Policy.MAX_MODEL)
            checkModel(group.all { entry ->
                entry.name.startsWith("$root/") && (!entry.name.endsWith(".json") || entry.size <= 65536)
            })
            val paths = group.map { it.name.substringAfter('/') }
            checkModel(Policy.problem(root, paths) == null)
            if (Policy.needsMainModel(root, paths)) requireMainModel.add(root)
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
