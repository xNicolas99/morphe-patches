package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.patch.PatchException
import org.ungoogled.honeyboardexport.LanguagePackPolicy
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.util.zip.ZipFile

fun main(args: Array<String>) {
    val root = File(args.single())
    val catalog = File(root, "language.json").inputStream().use { LanguagePackPolicy.catalog(it) }
    fun pack(source: File, asset: (String) -> File) = packageGermanModel(source, catalog, asset)
    check(pack(File(root, "catalog.zip")) { File(root, "catalog-assets/$it") } == 12)
    check(pack(File(root, "batch.zip")) { File(root, "batch-assets/$it") } == 16)
    check(pack(File(root, "batch-legacy.zip")) { File(root, "batch-legacy-assets/$it") } == 16)
    val sample = ZipFile(File(root, "batch-legacy.zip")).use { archive ->
        archive.entries().toList().filter { it.name.substringBefore('/') in setOf("hi","vi","pl") }
            .associate { it.name to archive.getInputStream(it).readBytes() }
    }
    val alternate = ZipFile(File(root, "batch.zip")).use { archive ->
        archive.entries().toList().filter { it.name.startsWith("ar/") }
            .associate { it.name to archive.getInputStream(it).readBytes() }
    }
    for (replacement in listOf(
        "ar/.config" to """{"name":"ar_SA.morph-table"}""".toByteArray(),
        "ar/.config" to """{"path":"ar_SA.morph-table.bak"}""".toByteArray(),
        "ar/ar_SA.morph-table" to ByteArray(4096) { 65 },
        "ar/ar_SA.morph-table" to ("dex\n".toByteArray() + ByteArray(8192)),
        "ar/second.vocab-filter" to ByteArray(4096),
        "ar/emoji_search/ar_SA.morph-table" to ByteArray(4096)
    )) {
        val bad = File(root, "bad-extra.zip")
        ZipOutputStream(bad.outputStream()).use { out ->
            for ((path, bytes) in alternate + replacement) {
                out.putNextEntry(ZipEntry(path))
                out.write(bytes)
            }
        }
        val rejected = File(root, "reject-extra")
        try {
            pack(bad) { File(rejected, it) }
            error("Unexpected acceptance of a changed companion")
        } catch (_: PatchException) {
            check(!File(rejected, "index").exists())
            rejected.deleteRecursively()
        }
    }
    for ((name, value) in listOf(
        "hi/mock.lm1" to null, "hi/mock.lm2" to null, "hi/second.lm3" to ByteArray(5000) { 65 },
        "hi/.config" to null, "vi/mock.lm1" to null, "pl/.config" to "\"table.lm\"".toByteArray(),
        "pl/.config" to null, "pl/table" to ByteArray(8000) { 65 }, "pl/table" to "dex\n".toByteArray(),
        "pl/table" to null, "pl/other" to ByteArray(4096), "pl/emoji_search/table" to ByteArray(8192),
        "pl/dynamic" to ByteArray(8192), "pl/../table" to ByteArray(8192), "pl/.env" to ByteArray(8192)
    )) {
        val bad = File(root, "bad-batch.zip")
        val files = if (value == null) sample - name else sample + (name to value)
        ZipOutputStream(bad.outputStream()).use { out ->
            for ((path, bytes) in files) {
                out.putNextEntry(ZipEntry(path))
                out.write(bytes)
            }
        }
        val rejected = File(root, "reject-batch")
        try {
            pack(bad) { File(rejected, it) }
            error("Unexpected acceptance of $name")
        } catch (_: PatchException) {
            check(!File(rejected, "index").exists())
            rejected.deleteRecursively()
        }
    }
    println("Complete batch imported. Invalid numbered parts and unconfirmed files rejected")
    val expected = File(root, "assets")
    pack(File(root, "export.zip")) { File(expected, it) }
    for (pack in listOf("factory", "adb", "alias")) {
        pack(File(root, "$pack.zip")) { File(root, "$pack/$it") }
        for (file in expected.listFiles()!!) check(file.readBytes().contentEquals(File(root, "$pack/${file.name}").readBytes()))
    }
    val config = "<Config><Version>1.3.8</Version></Config>".toByteArray()
    pack(File(root, "tf.zip")) { File(root, "tf-assets/$it") }
    check(pack(File(root, "multi.zip")) { File(root, "multi-assets/$it") } == 3)
    check(pack(File(root, "large-config.zip")) { File(root, "large-assets/$it") } == 1)
    check(pack(File(root, "trio.zip")) { File(root, "trio-assets/$it") } == 3)
    check(pack(File(root, "korean.zip")) { File(root, "ko-assets/$it") } == 1)
    val korean = ZipFile(File(root, "korean.zip")).use { archive ->
        archive.entries().toList().associate { it.name to archive.getInputStream(it).readBytes() }
    }
    check(korean.size == 12 && korean["ko/sample.vf"]?.size == 1932871)
    for (name in listOf("ko/other.vf", "ko/emoji_search/file.vf", "ko/dynamic.vf", "ko/bad.json",
        "ko/sample.lm2", "ko/two.lm", "ko/.config", "ko/sample.vf", "ko/emoji_search/.config", "ko/no.vf")) {
        val contents = when (name) {
            "ko/bad.json" -> korean + (name to ByteArray(65537))
            "ko/no.vf" -> korean - "ko/sample.vf"
            "ko/sample.vf" -> korean + (name to "dex\n".toByteArray())
            in korean -> korean - name
            else -> korean + (name to ByteArray(100))
        }
        val zip = File(root, "bad-ko.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            for ((path, bytes) in contents) {
                out.putNextEntry(ZipEntry(path))
                out.write(bytes)
            }
        }
        try {
            pack(zip) { File(root, "reject-ko/$it") }
            error("Unexpected acceptance of $name")
        } catch (_: PatchException) {
            check(!File(root, "reject-ko/index").exists())
            File(root, "reject-ko").deleteRecursively()
        }
    }
    println("Korean model integrity checks and three-language ZIP passed")
    val valid = ZipFile(File(root, "tf.zip")).use { archive ->
        archive.entries().toList().associate { it.name to archive.getInputStream(it).readBytes() }
    }
    check(valid.size == 15 && valid["de_tf/sample.lm"]?.size == 7503609)
    check(valid["de_tf/.config"]?.size == 982 && valid["de_tf/emoji_search/.config"]?.size == 696)
    check(valid.values.sumOf { it.size } == 9183505)
    for (name in listOf("de/config.xml", "de_tf/user.json", "de_tf/learned.json", "de_tf/backup/original.lm",
        "de_tf/../x.json", "de_tf//test.json", "de_tf/a/b/c.json", "de_tf/extra/x.json", "de_tf/x.so",
        "de_tf/emoji_search/learned.json", "de_tf/emoji_search/../test.lm", "de_tf/absent", "de_tf/emoji", "en_us_tf/config.xml", "unlisted/config.xml",
        "de_tf/secret.json", "de_tf/truncated", "de_tf/payload.lm1", "de_tf/sample.vf")) {
        val zip = File(root, "bad-tf.zip")
        val contents = when (name) {
            "de_tf/truncated" -> valid - "de_tf/sample.lm2"
            "de_tf/absent" -> valid - "de_tf/.config"
            "de_tf/emoji" -> valid - "de_tf/emoji_search/.config"
            "de_tf/payload.lm1" -> valid + (name to "dex\n".toByteArray())
            "de_tf/secret.json" -> valid + (name to ByteArray(65537))
            else -> valid + (name to "{}".toByteArray())
        }
        ZipOutputStream(zip.outputStream()).use { out ->
            for ((path, bytes) in contents) {
                out.putNextEntry(ZipEntry(path))
                out.write(bytes)
            }
        }
        val rejected = File(root, "reject-tf")
        try {
            pack(zip) { File(rejected, it) }
            error("Unexpected acceptance of $name")
        } catch (_: PatchException) {
            check(!File(rejected, "index").exists())
            rejected.deleteRecursively()
        }
    }
    for ((name, bytes) in listOf(
        "../escape.lm" to ByteArray(5000), "en/test.lm" to ByteArray(5000), "de/words.txt" to ByteArray(5000),
        "de/dynamic.lm" to ByteArray(5000), "de/learned.json" to ByteArray(5000), "de/lib.so" to ByteArray(5000),
        "de/test.lm" to "words".repeat(2000).toByteArray(), "de/test.bin" to ("dex\n".toByteArray() + ByteArray(5000)),
        "de/test.lm" to ByteArray(0), "de/CONFIG.xml" to ByteArray(5000), "de/missing.lm" to ByteArray(5000)
    )) {
        val zip = File(root, "bad.zip")
        ZipOutputStream(zip.outputStream()).use {
            it.putNextEntry(ZipEntry("de/config.xml"))
            it.write(if (name == "de/missing.lm") "<Config/>".toByteArray() else config)
            it.putNextEntry(ZipEntry(name))
            it.write(bytes)
        }
        try {
            pack(zip) { File(root, "rejected/$it") }
            error("Unexpected acceptance of $name")
        } catch (_: PatchException) {
            check(!File(root, "rejected/index").exists())
            File(root, "rejected").deleteRecursively()
        }
    }
    println("Four export paths agree. Invalid ZIP structures, learned data and disguised text rejected")
}
