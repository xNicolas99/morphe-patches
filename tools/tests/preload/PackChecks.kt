package org.ungoogled.patches.samsungkeyboard.misc

import app.morphe.patcher.patch.PatchException
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

fun main(args: Array<String>) {
    val root = File(args.single())
    val expected = File(root, "assets")
    packageGermanModel(File(root, "export.zip")) { File(expected, it) }
    for (pack in listOf("factory", "adb", "alias")) {
        packageGermanModel(File(root, "$pack.zip")) { File(root, "$pack/$it") }
        for (file in expected.listFiles()!!) check(file.readBytes().contentEquals(File(root, "$pack/${file.name}").readBytes()))
    }
    val config = "<Config><Version>1.3.8</Version></Config>".toByteArray()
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
            packageGermanModel(zip) { File(root, "rejected/$it") }
            error("Unexpected acceptance of $name")
        } catch (_: PatchException) {
            check(!File(root, "rejected/index").exists())
            File(root, "rejected").deleteRecursively()
        }
    }
    println("Four export paths agree. Invalid ZIP structures, learned data and disguised text rejected")
}
