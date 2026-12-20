package org.ungoogled.patches.shared

import app.morphe.patcher.patch.PatchException
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream

/** A two-pixel, eight-bit PNG, constructed independently from the patcher's encoder. */
private fun image(type: Int, pixels: ByteArray, key: ByteArray? = null): ByteArray {
    val bytes = ByteArrayOutputStream()
    val out = DataOutputStream(bytes)
    fun chunk(name: String, data: ByteArray) {
        val tag = name.toByteArray(Charsets.US_ASCII)
        out.writeInt(data.size)
        out.write(tag)
        out.write(data)
        out.writeInt(CRC32().apply { update(tag); update(data) }.value.toInt())
    }
    out.write(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10))
    chunk("IHDR", byteArrayOf(0, 0, 0, 2, 0, 0, 0, 1, 8, type.toByte(), 0, 0, 0))
    if (type == 3) chunk("PLTE", byteArrayOf(1, 2, 3, 4, 5, 6))
    if (key != null) chunk("tRNS", key)
    val raw = ByteArrayOutputStream()
    DeflaterOutputStream(raw).use { it.write(0); it.write(pixels) }
    chunk("IDAT", raw.toByteArray())
    chunk("IEND", byteArrayOf())
    return bytes.toByteArray()
}

fun main() {
    fun expect(data: ByteArray, first: Int, second: Int) {
        val actual = Png.decode(data).argb
        check(actual.contentEquals(intArrayOf(first, second))) { actual.contentToString() }
    }

    val grey = byteArrayOf(-1, 0)
    val rgb = byteArrayOf(-1, 2, 3, -1, 2, 4)
    expect(image(0, grey, byteArrayOf(0, -1)), 0x00ffffff, 0xff000000.toInt())
    expect(image(2, rgb, byteArrayOf(0, -1, 0, 2, 0, 4)), 0xffff0203.toInt(), 0x00ff0204)
    expect(image(0, grey), 0xffffffff.toInt(), 0xff000000.toInt())
    expect(image(2, rgb), 0xffff0203.toInt(), 0xffff0204.toInt())
    expect(image(3, byteArrayOf(0, 1), byteArrayOf(127)), 0x7f010203, 0xff040506.toInt())
    check(runCatching { Png.decode(image(2, rgb, byteArrayOf(0, 1))) }.exceptionOrNull() is PatchException)
    check(runCatching { Png.decode(image(0, grey, byteArrayOf(1, 0))) }.exceptionOrNull() is PatchException)
    println("PNG transparency checks passed")
}
