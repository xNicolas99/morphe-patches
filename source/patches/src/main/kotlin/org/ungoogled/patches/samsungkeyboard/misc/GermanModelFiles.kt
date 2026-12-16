package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.patch.PatchException
import org.ungoogled.honeyboardexport.LanguagePackPolicy as Policy
import java.io.File
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipFile

/** Never pass an archive path to the resource patcher. Verify each language independently. */
internal fun packageGermanModel(source: File, languages: Set<String>, asset: (String) -> File): Int {
    fun checkModel(reason: String, valid: Boolean) {
        if (!valid) throw PatchException("$reason Choose a complete Honeyboard-Sprachen.zip or an original German export.")
    }
    checkModel("[HB-ZP-001] File missing, empty or too large.", source.isFile && source.length() in 1..Policy.MAX_BYTES + 1048576)
    return ZipFile(source).use { zip ->
        checkModel("[HB-ZP-002] Invalid ZIP entry count.", zip.size() in 2..1024)
        val entries = zip.entries().toList().sortedBy { it.name }
        val packs = entries.groupBy { it.name.substringBefore('/') }
        checkModel("[HB-ZP-003] Duplicate language or more than 16 packs.", packs.size in 1..Policy.MAX_PACKS && packs.keys.map { it.removeSuffix("_tf") }.toSet().size == packs.size)
        checkModel("[HB-ZP-004] Invalid model size or total over 128 MiB.", entries.all { it.size in 1..Policy.MAX_MODEL } && entries.sumOf { it.size } <= Policy.MAX_BYTES)
        checkModel("[HB-ZP-005] Duplicate entry.", entries.map { it.name.lowercase() }.distinct().size == entries.size)
        val checks = mutableMapOf<String, Policy.BinaryCheck>()
        for ((root, group) in packs) {
            checkModel("[HB-ZP-006] Unsupported language, file count or pack size.", Policy.supported(root, languages) && group.size in 2..64 && group.sumOf { it.size } <= Policy.MAX_MODEL)
            checkModel("[HB-ZP-007] Invalid path or JSON size.", group.all { entry ->
                entry.name.startsWith("$root/") && (!entry.name.endsWith(".json") || entry.size <= 65536)
            })
            val paths = group.map { it.name.substringAfter('/') }
            checkModel("[HB-ZP-008] Unexpected model structure.", Policy.problem(root, paths) == null)
            paths.singleOrNull { Policy.companion(it) }?.let { name ->
                val metadata = group.single { it.name == "$root/.config" }
                checkModel("[HB-ZP-009] Extra file not declared in .config.", zip.getInputStream(metadata).use { Policy.declared(name, it) })
            }
            checks[root] = Policy.BinaryCheck(root, paths)
            val config = group.singleOrNull { it.name == "$root/config.xml" } ?: throw PatchException("[HB-ZP-018] A language pack is missing config.xml.")
            checkModel("[HB-ZP-010] Oversized config.xml.", config.size <= 65536)
            val xml = zip.getInputStream(config).use { it.readNBytes(65537).toString(Charsets.UTF_8) }
            checkModel("[HB-ZP-011] Invalid config.xml version or declaration.", !xml.contains("<!", true) && Regex("""<Version>\s*[0-9]+(\.[0-9]+)*\s*</Version>""").containsMatchIn(xml))
        }
        val index = StringBuilder("#packs-v1\n")
        val buffer = ByteArray(32768)
        for ((i, entry) in entries.withIndex()) {
            val folder = entry.name.substringBefore('/')
            var zero = false
            val target = asset("$i.bin")
            checkModel("[HB-ZP-012] Target asset already exists.", !target.exists())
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
                        checkModel("[HB-ZP-013] Entry exceeds declared size.", size <= entry.size)
                        if (size == n.toLong()) checkModel("[HB-ZP-014] Unexpected file header.", !Policy.blockedHeader(buffer, n))
                        if (!zero && entry.size >= 4096) zero = (0 until n).any { buffer[it] == 0.toByte() }
                        hash.update(buffer, 0, n)
                        crc.update(buffer, 0, n)
                        out.write(buffer, 0, n)
                    }
                }
            }
            checkModel("[HB-ZP-015] Size or CRC mismatch.", size == entry.size && crc.value == entry.crc)
            checks.getValue(folder).observe(entry.name.substringAfter('/'), size, zero)
            index.append(hash.digest().joinToString("") { "%02x".format(it) })
                .append(' ').append(entry.name).append('\n')
        }
        checkModel("[HB-ZP-016] No valid main model or invalid companion.", checks.values.all { it.problem() == null })
        val target = asset("index")
        checkModel("[HB-ZP-017] Target index already exists.", !target.exists())
        target.writeText(index.toString())
        packs.size
    }
}
