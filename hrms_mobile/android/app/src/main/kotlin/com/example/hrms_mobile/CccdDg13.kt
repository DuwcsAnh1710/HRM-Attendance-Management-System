package com.example.hrms_mobile

import org.bouncycastle.asn1.ASN1Encodable
import org.bouncycastle.asn1.ASN1InputStream
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.ASN1OctetString
import org.bouncycastle.asn1.ASN1Sequence
import org.bouncycastle.asn1.ASN1Set
import org.bouncycastle.asn1.ASN1String
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

internal object CccdDg13 {
    // Vietnamese DG13 variant with ASN.1 sequences of (INTEGER field id, text value).
    const val NUMBER = 1
    const val NAME = 2
    const val BIRTH = 3
    const val GENDER = 4
    const val NATIONALITY = 5
    const val ORIGIN = 8
    const val ADDRESS = 9
    const val ISSUE = 11
    const val EXPIRY = 12

    private val fields = setOf(NUMBER, NAME, BIRTH, GENDER, NATIONALITY, ORIGIN, ADDRESS, ISSUE, EXPIRY)
    private val privateTags = mapOf(
        0xC0 to NUMBER, 0xC2 to NAME, 0xC3 to BIRTH, 0xC4 to GENDER,
        0xC5 to NATIONALITY, 0xC8 to ORIGIN, 0xC9 to ADDRESS,
    )

    fun decode(bytes: ByteArray): Map<Int, String> {
        require(bytes.isNotEmpty() && bytes[0].toInt() == 0x6D)
        val (start, length) = readLength(bytes, 1)
        require(length > 0 && length == bytes.size - start)
        val result = mutableMapOf<Int, String>()
        if ((bytes[start].toInt() and 0xC0) == 0xC0) {
            var offset = start
            while (offset < bytes.size) {
                val tag = bytes[offset++].toInt() and 0xFF
                if (tag and 0x1F == 0x1F) {
                    do {
                        require(offset < bytes.size)
                        val more = (bytes[offset++].toInt() and 0x80) != 0
                    } while (more)
                }
                val (valueStart, valueLength) = readLength(bytes, offset)
                if (tag and 0x1F != 0x1F) {
                    privateTags[tag]?.let { key ->
                        put(result, key, utf8(ByteBuffer.wrap(bytes, valueStart, valueLength)))
                    }
                }
                offset = valueStart + valueLength
            }
            return result
        }
        ASN1InputStream(bytes.inputStream(start, length)).use { input ->
            while (true) {
                val value = input.readObject() ?: break
                collect(value, result, 0)
            }
        }
        return result
    }

    private fun readLength(bytes: ByteArray, index: Int): Pair<Int, Int> {
        require(index < bytes.size)
        var start = index + 1
        var length = bytes[index].toInt() and 0xFF
        if (length >= 128) {
            val width = length and 0x7F
            require(width in 1..3 && bytes.size >= start + width)
            length = 0
            repeat(width) { length = (length shl 8) or (bytes[start++].toInt() and 0xFF) }
        }
        require(length <= bytes.size - start)
        return start to length
    }

    private fun collect(value: ASN1Encodable, result: MutableMap<Int, String>, depth: Int) {
        require(depth <= 8)
        when (val node = value.toASN1Primitive()) {
            is ASN1Sequence -> {
                val id = if (node.size() == 2) node.getObjectAt(0) as? ASN1Integer else null
                if (id != null) {
                    if (id.value.bitLength() > 31) return
                    val key = id.value.toInt()
                    if (key in fields) {
                        val content = node.getObjectAt(1).toASN1Primitive()
                        val text = when (content) {
                            is ASN1String -> content.string
                            is ASN1OctetString -> utf8(ByteBuffer.wrap(content.octets))
                            else -> null
                        }
                        if (text != null) put(result, key, text)
                    }
                } else {
                    node.forEach { collect(it, result, depth + 1) }
                }
            }
            is ASN1Set -> node.forEach { collect(it, result, depth + 1) }
        }
    }

    private fun put(result: MutableMap<Int, String>, key: Int, value: String) {
        val text = value.trim()
        if (text.isNotEmpty() && text.none { it.isISOControl() }) {
            require(result.put(key, text) == null)
        }
    }

    private fun utf8(buffer: ByteBuffer): String = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(buffer).toString()
}
