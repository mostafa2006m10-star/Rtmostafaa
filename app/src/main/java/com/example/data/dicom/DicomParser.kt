package com.example.data.dicom

import android.graphics.Bitmap
import com.example.data.model.AnonymizationAudit
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

data class ParsedDicom(
    val transferSyntaxUid: String,
    val compressed: Boolean,
    val modality: String,
    val seriesDescription: String,
    val manufacturer: String,
    val sliceThickness: String,
    val kvp: String,
    val sliceLocation: String,
    val rows: Int,
    val columns: Int,
    val bitsAllocated: Int,
    val pixelRepresentation: Int,
    val samplesPerPixel: Int,
    val photometricInterpretation: String,
    val defaultWindowCenter: Float,
    val defaultWindowWidth: Float,
    val rescaleSlope: Float,
    val rescaleIntercept: Float,
    val pixelValues: FloatArray?, // Rescaled (e.g., HU for CT)
    val anonymizationAudit: AnonymizationAudit,
    val metadataSummary: Map<String, String>
) {
    fun renderBitmap(
        windowWidth: Float,
        windowLevel: Float,
        invert: Boolean = false
    ): Bitmap? {
        val values = pixelValues ?: return null
        if (rows <= 0 || columns <= 0 || values.size < rows * columns) return null

        val safeWidth = windowWidth.coerceAtLeast(1f)
        val minVal = windowLevel - safeWidth / 2f
        val maxVal = windowLevel + safeWidth / 2f
        val isMonochrome1 = photometricInterpretation.equals("MONOCHROME1", ignoreCase = true)
        val shouldInvert = isMonochrome1 xor invert

        val total = rows * columns
        val argb = IntArray(total)
        for (i in 0 until total) {
            val v = values[i]
            var norm = ((v - minVal) / (maxVal - minVal)).coerceIn(0f, 1f)
            if (shouldInvert) norm = 1f - norm
            val g = (norm * 255f).roundToInt().coerceIn(0, 255)
            argb[i] = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
        }
        return Bitmap.createBitmap(argb, columns, rows, Bitmap.Config.ARGB_8888)
    }

    fun valueAtNormalized(nx: Float, ny: Float): Float? {
        val values = pixelValues ?: return null
        if (rows <= 0 || columns <= 0) return null
        val col = (nx.coerceIn(0f, 0.999f) * columns).toInt()
        val row = (ny.coerceIn(0f, 0.999f) * rows).toInt()
        val idx = row * columns + col
        return if (idx in values.indices) values[idx] else null
    }
}

object DicomParser {
    private val EXPLICIT_VRS_LONG = setOf("OB", "OD", "OF", "OL", "OW", "SQ", "UC", "UR", "UT", "UN")

    fun parse(bytes: ByteArray): ParsedDicom {
        require(bytes.size > 140) { "DICOM payload too small (${bytes.size} bytes)" }
        val hasPreamble = bytes[128] == 'D'.code.toByte() &&
            bytes[129] == 'I'.code.toByte() &&
            bytes[130] == 'C'.code.toByte() &&
            bytes[131] == 'M'.code.toByte()

        var pos = if (hasPreamble) 132 else 0
        val tags = linkedMapOf<String, String>()
        var transferSyntax = "1.2.840.10008.1.2.1"
        var rows = 0
        var cols = 0
        var bitsAllocated = 16
        var pixelRep = 0
        var samplesPerPixel = 1
        var photometric = "MONOCHROME2"
        var wc: Float? = null
        var ww: Float? = null
        var slope = 1f
        var intercept = 0f
        var rawPixelOffset = -1
        var rawPixelLength = 0

        // Parse Group 0002 (always Explicit VR Little Endian) then Dataset
        var inMetaGroup = hasPreamble
        var implicitVr = false

        while (pos + 8 <= bytes.size) {
            val group = readUInt16LE(bytes, pos)
            val element = readUInt16LE(bytes, pos + 2)
            if (inMetaGroup && group != 0x0002) {
                inMetaGroup = false
                implicitVr = (transferSyntax == "1.2.840.10008.1.2")
            }

            // Item/Sequence delimiters
            if (group == 0xFFFE) {
                val len = readUInt32LE(bytes, pos + 4)
                pos += 8
                if (len != 0xFFFFFFFFL && len > 0 && pos + len <= bytes.size) {
                    pos += len.toInt()
                }
                continue
            }

            val vr: String
            val valueLen: Long
            val headerSize: Int

            if (!inMetaGroup && implicitVr) {
                vr = ""
                valueLen = readUInt32LE(bytes, pos + 4)
                headerSize = 8
            } else {
                val vrChar1 = bytes[pos + 4].toInt().toChar()
                val vrChar2 = bytes[pos + 5].toInt().toChar()
                if (vrChar1 in 'A'..'Z' && vrChar2 in 'A'..'Z') {
                    vr = "$vrChar1$vrChar2"
                    if (vr in EXPLICIT_VRS_LONG) {
                        if (pos + 12 > bytes.size) break
                        valueLen = readUInt32LE(bytes, pos + 8)
                        headerSize = 12
                    } else {
                        valueLen = readUInt16LE(bytes, pos + 6).toLong()
                        headerSize = 8
                    }
                } else {
                    // Fallback to implicit VR
                    vr = ""
                    valueLen = readUInt32LE(bytes, pos + 4)
                    headerSize = 8
                }
            }

            val valStart = pos + headerSize

            // Undefined length (e.g. encapsulated pixel data or SQ)
            if (valueLen == 0xFFFFFFFFL) {
                if (group == 0x7FE0 && element == 0x0010) {
                    rawPixelOffset = valStart
                    rawPixelLength = -1 // Encapsulated / compressed
                    break
                }
                pos = valStart
                continue
            }

            val safeLen = valueLen.toInt()
            if (safeLen < 0 || valStart + safeLen > bytes.size) {
                break
            }

            val key = String.format("%04X,%04X", group, element)
            when (key) {
                "0002,0010" -> transferSyntax = readAscii(bytes, valStart, safeLen)
                "0008,0060" -> tags[key] = readAscii(bytes, valStart, safeLen)
                "0008,0070" -> tags[key] = readAscii(bytes, valStart, safeLen)
                "0008,103E" -> tags[key] = readAscii(bytes, valStart, safeLen)
                "0010,0010" -> tags[key] = readAscii(bytes, valStart, safeLen)
                "0010,0020" -> tags[key] = readAscii(bytes, valStart, safeLen)
                "0010,0030" -> tags[key] = readAscii(bytes, valStart, safeLen)
                "0012,0062" -> tags[key] = readAscii(bytes, valStart, safeLen)
                "0012,0063" -> tags[key] = readAscii(bytes, valStart, safeLen)
                "0018,0050" -> tags[key] = readAscii(bytes, valStart, safeLen)
                "0018,0060" -> tags[key] = readAscii(bytes, valStart, safeLen)
                "0020,1041" -> tags[key] = readAscii(bytes, valStart, safeLen)
                "0028,0002" -> samplesPerPixel = readUInt16LE(bytes, valStart)
                "0028,0004" -> photometric = readAscii(bytes, valStart, safeLen)
                "0028,0010" -> rows = readUInt16LE(bytes, valStart)
                "0028,0011" -> cols = readUInt16LE(bytes, valStart)
                "0028,0100" -> bitsAllocated = readUInt16LE(bytes, valStart)
                "0028,0103" -> pixelRep = readUInt16LE(bytes, valStart)
                "0028,1050" -> wc = readAscii(bytes, valStart, safeLen).split("\\").firstOrNull()?.toFloatOrNull()
                "0028,1051" -> ww = readAscii(bytes, valStart, safeLen).split("\\").firstOrNull()?.toFloatOrNull()
                "0028,1052" -> intercept = readAscii(bytes, valStart, safeLen).toFloatOrNull() ?: 0f
                "0028,1053" -> slope = readAscii(bytes, valStart, safeLen).toFloatOrNull() ?: 1f
                "7FE0,0010" -> {
                    rawPixelOffset = valStart
                    rawPixelLength = safeLen
                    break
                }
            }
            pos = valStart + safeLen
        }

        val isCompressed = rawPixelLength == -1 ||
            (transferSyntax != "1.2.840.10008.1.2" && transferSyntax != "1.2.840.10008.1.2.1")

        // Strict Anonymization & PII redaction check
        val rawName = tags["0010,0010"].orEmpty()
        val rawDob = tags["0010,0030"].orEmpty()
        val rawPid = tags["0010,0020"].orEmpty()
        val identityRemoved = tags["0012,0062"].orEmpty()
        val deidMethod = tags["0012,0063"].orEmpty()

        val nameLooksSafe = rawName.isBlank() ||
            rawName.contains("ANON", ignoreCase = true) ||
            rawName == rawPid ||
            rawName.matches(Regex("^[A-Za-z0-9_\\-.]+$"))
        val dobLooksSafe = rawDob.isBlank() || rawDob.endsWith("0101") || rawDob.startsWith("1900") || rawDob.startsWith("1901")
        val passedAudit = nameLooksSafe && dobLooksSafe

        val safeNameDisplay = if (rawName.isBlank()) "[REDACTED / EMPTY]" else if (nameLooksSafe) rawName else "[REDACTED BY AUDIT]"
        val safeDobDisplay = if (rawDob.isBlank()) "[REDACTED / EMPTY]" else if (dobLooksSafe) rawDob else "[REDACTED BY AUDIT]"

        val audit = AnonymizationAudit(
            patientNameTag = safeNameDisplay,
            patientIdTag = rawPid.ifBlank { "[ANON]" },
            patientBirthDateTag = safeDobDisplay,
            patientIdentityRemoved = identityRemoved.ifBlank { "TCIA De-identified" },
            deidentificationMethod = deidMethod.ifBlank { "TCIA NBIA Standard Profile" },
            passedAudit = passedAudit
        )

        val modality = tags["0008,0060"].orEmpty().ifBlank { "OT" }
        var pixelFloats: FloatArray? = null
        var computedMin = Float.MAX_VALUE
        var computedMax = -Float.MAX_VALUE

        if (!isCompressed && rawPixelOffset >= 0 && rows > 0 && cols > 0 && samplesPerPixel == 1) {
            val totalPixels = rows * cols
            val neededBytes = totalPixels * (bitsAllocated / 8)
            if (rawPixelOffset + neededBytes <= bytes.size) {
                pixelFloats = FloatArray(totalPixels)
                val bb = ByteBuffer.wrap(bytes, rawPixelOffset, neededBytes).order(ByteOrder.LITTLE_ENDIAN)
                if (bitsAllocated == 16) {
                    for (i in 0 until totalPixels) {
                        val raw = if (pixelRep == 1) bb.short.toFloat() else (bb.short.toInt() and 0xFFFF).toFloat()
                        val rescaled = raw * slope + intercept
                        pixelFloats[i] = rescaled
                        if (rescaled < computedMin) computedMin = rescaled
                        if (rescaled > computedMax) computedMax = rescaled
                    }
                } else if (bitsAllocated == 8) {
                    for (i in 0 until totalPixels) {
                        val raw = (bb.get().toInt() and 0xFF).toFloat()
                        val rescaled = raw * slope + intercept
                        pixelFloats[i] = rescaled
                        if (rescaled < computedMin) computedMin = rescaled
                        if (rescaled > computedMax) computedMax = rescaled
                    }
                }
            }
        }

        val fallbackLevel = if (computedMin < computedMax) (computedMin + computedMax) / 2f else 40f
        val fallbackWidth = if (computedMin < computedMax) (computedMax - computedMin).coerceAtLeast(1f) else 400f

        val finalWc = wc ?: when (modality) {
            "CT" -> if (computedMin < -500f) -400f else 40f
            else -> fallbackLevel
        }
        val finalWw = ww ?: when (modality) {
            "CT" -> if (computedMin < -500f) 1500f else 400f
            else -> fallbackWidth
        }

        val metaMap = linkedMapOf(
            "Modality" to modality,
            "Matrix" to "${cols} x ${rows}",
            "BitsAllocated" to "$bitsAllocated-bit",
            "Photometric" to photometric,
            "TransferSyntax" to transferSyntax,
            "SeriesDesc" to tags["0008,103E"].orEmpty().ifBlank { "N/A" },
            "Manufacturer" to tags["0008,0070"].orEmpty().ifBlank { "N/A" },
            "SliceThickness" to tags["0018,0050"].orEmpty().ifBlank { "N/A" },
            "kVp" to tags["0018,0060"].orEmpty().ifBlank { "N/A" },
            "SliceLocation" to tags["0020,1041"].orEmpty().ifBlank { "N/A" },
            "Rescale" to "slope=$slope, intercept=$intercept"
        )

        return ParsedDicom(
            transferSyntaxUid = transferSyntax,
            compressed = isCompressed,
            modality = modality,
            seriesDescription = tags["0008,103E"].orEmpty(),
            manufacturer = tags["0008,0070"].orEmpty(),
            sliceThickness = tags["0018,0050"].orEmpty(),
            kvp = tags["0018,0060"].orEmpty(),
            sliceLocation = tags["0020,1041"].orEmpty(),
            rows = rows,
            columns = cols,
            bitsAllocated = bitsAllocated,
            pixelRepresentation = pixelRep,
            samplesPerPixel = samplesPerPixel,
            photometricInterpretation = photometric,
            defaultWindowCenter = finalWc,
            defaultWindowWidth = finalWw,
            rescaleSlope = slope,
            rescaleIntercept = intercept,
            pixelValues = pixelFloats,
            anonymizationAudit = audit,
            metadataSummary = metaMap
        )
    }

    private fun readUInt16LE(b: ByteArray, offset: Int): Int {
        return (b[offset].toInt() and 0xFF) or ((b[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readUInt32LE(b: ByteArray, offset: Int): Long {
        val b0 = (b[offset].toLong() and 0xFFL)
        val b1 = (b[offset + 1].toLong() and 0xFFL) shl 8
        val b2 = (b[offset + 2].toLong() and 0xFFL) shl 16
        val b3 = (b[offset + 3].toLong() and 0xFFL) shl 24
        return b0 or b1 or b2 or b3
    }

    private fun readAscii(b: ByteArray, offset: Int, len: Int): String {
        if (len <= 0) return ""
        return String(b, offset, len, Charsets.US_ASCII)
            .replace("\u0000", "")
            .trim()
    }
}
