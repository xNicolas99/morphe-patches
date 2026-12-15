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
        val checks = mutableMapOf<String, Policy.BinaryCheck>()
        for ((root, group) in packs) {
            checkModel(Policy.supported(root, languages) && group.size in 2..64 && group.sumOf { it.size } <= Policy.MAX_MODEL)
            checkModel(group.all { entry ->
                entry.name.startsWith("$root/") && (!entry.name.endsWith(".json") || entry.size <= 65536)
            })
            val paths = group.map { it.name.substringAfter('/') }
            checkModel(Policy.problem(root, paths) == null)
            paths.singleOrNull { Policy.companion(it) }?.let { name ->
                val metadata = group.single { it.name == "$root/.config" }
                checkModel(zip.getInputStream(metadata).use { Policy.declared(name, it) })
            }
            checks[root] = Policy.BinaryCheck(root, paths)
            val config = group.singleOrNull { it.name == "$root/config.xml" } ?: throw PatchException("A language pack is missing config.xml.")
            checkModel(config.size <= 65536)
            val xml = zip.getInputStream(config).use { it.readNBytes(65537).toString(Charsets.UTF_8) }
            checkModel(!xml.contains("<!", true) && Regex("""<Version>\s*[0-9]+(\.[0-9]+)*\s*</Version>""").containsMatchIn(xml))
        }
        val index = StringBuilder("#packs-v1\n")
        val buffer = ByteArray(32768)
        for ((i, entry) in entries.withIndex()) {
            val folder = entry.name.substringBefore('/')
            var zero = false
            val target = asset("$i.bin")
            checkModel(!target.exists())
            target.parentFile.mkdirs()
            val hash = MessageDigest.getInstance("SHA-256")
            val crc = CRC32()
            var size = 0L
            zip.getInputStream(entry).use { input ->
                target.outputStream().use { out ->
                    while (true) {
                        val n = input.readNBytes(buffer, 0, buffer.size)
                        if (n == 0) break
                        size += n
                        checkModel(size <= entry.size)
                        if (size == n.toLong()) checkModel(!Policy.blockedHeader(buffer, n))
                        if (!zero && entry.size >= 4096) zero = (0 until n).any { buffer[it] == 0.toByte() }
                        hash.update(buffer, 0, n)
                        crc.update(buffer, 0, n)
                        out.write(buffer, 0, n)
                    }
                }
            }
            checkModel(size == entry.size && crc.value == entry.crc)
            checks.getValue(folder).observe(entry.name.substringAfter('/'), size, zero)
            index.append(hash.digest().joinToString("") { "%02x".format(it) })
                .append(' ').append(entry.name).append('\n')
        }
        checkModel(checks.values.all { it.problem() == null })
        val target = asset("index")
        checkModel(!target.exists())
        target.writeText(index.toString())
        packs.size
    }
}
