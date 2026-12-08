package com.example.hrms_mobile

import android.app.Activity
import android.nfc.NfcAdapter
import android.nfc.TagLostException
import android.nfc.tech.IsoDep
import android.os.Handler
import android.os.Looper
import io.flutter.plugin.common.MethodChannel
import net.sf.scuba.smartcards.IsoDepCardService
import org.jmrtd.BACKey
import org.jmrtd.PACEKeySpec
import org.jmrtd.PassportService
import org.jmrtd.lds.CardAccessFile
import org.jmrtd.lds.PACEInfo
import org.jmrtd.lds.icao.DG1File
import org.jmrtd.lds.icao.MRZInfo
import java.io.InputStream
import java.net.SocketTimeoutException
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Level
import java.util.logging.Logger

internal class CccdNfcReader(
    private val activity: Activity,
    private val onReading: () -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val adapter get() = NfcAdapter.getDefaultAdapter(activity)
    private var pending: Session? = null

    init {
        // These libraries must not send card/APDU diagnostics to the Android log.
        Logger.getLogger("org.jmrtd").level = Level.OFF
        Logger.getLogger("net.sf.scuba").level = Level.OFF
    }

    fun availability(): Map<String, Boolean> {
        val nfc = adapter
        return mapOf("supported" to (nfc != null), "enabled" to (nfc?.isEnabled == true))
    }

    fun start(number: String?, birth: String?, expiry: String?, result: MethodChannel.Result) {
        if (pending != null) {
            result.error("BUSY", null, null)
            return
        }
        val nfc = adapter ?: return result.error("NFC_UNSUPPORTED", null, null)
        if (!nfc.isEnabled) return result.error("NFC_DISABLED", null, null)
        if (number == null || !Regex("[0-9]{9}").matches(number) ||
            birth == null || !validMrzDate(birth) || expiry == null || !validMrzDate(expiry)
        ) {
            result.error("INVALID_MRZ", null, null)
            return
        }

        val session = Session(result)
        pending = session
        session.timeout = Runnable { finish(session, error = "TIMEOUT") }
        try {
            nfc.enableReaderMode(activity, { tag ->
                val isoDep = IsoDep.get(tag) ?: return@enableReaderMode
                synchronized(session) {
                    if (session.finished.get() || session.tag != null) return@enableReaderMode
                    session.tag = isoDep
                }
                main.post {
                    if (pending === session) onReading()
                }
                worker.execute {
                    try {
                        val data = readCard(isoDep, number, birth, expiry, session)
                        main.post { finish(session, data = data) }
                    } catch (error: Exception) {
                        val code = (error as? NfcReadFailure)?.code ?: transportError(error) ?: "READ_FAILED"
                        main.post { finish(session, error = code) }
                    }
                }
            }, NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK, null)
            main.postDelayed(session.timeout, 30_000)
        } catch (_: Exception) {
            finish(session, error = "READ_FAILED")
        }
    }

    fun cancel() {
        pending?.let { finish(it, error = "CANCELLED") }
    }

    fun dispose() {
        cancel()
        worker.shutdown()
    }

    private fun finish(session: Session, data: Map<String, String>? = null, error: String? = null) {
        if (pending !== session) return
        val tag = synchronized(session) {
            session.finished.set(true)
            session.tag.also { session.tag = null }
        }
        pending = null
        main.removeCallbacks(session.timeout)
        runCatching { adapter?.disableReaderMode(activity) }
        if (error != null && tag != null) {
            // Closing the tech from another thread interrupts a pending transceive.
            Thread { runCatching { tag.close() } }.start()
        }
        if (error == null) session.result.success(data) else session.result.error(error, null, null)
    }

    private fun readCard(
        tag: IsoDep,
        number: String,
        birth: String,
        expiry: String,
        session: Session,
    ): Map<String, String> {
        val key = BACKey(number, birth, expiry)
        session.checkActive()
        var service = openService(tag)
        try {
            session.checkActive()
            val usedPace = try {
                performPace(service, key)
            } catch (error: Exception) {
                if (transportError(error) != null) throw error
                false
            }
            session.checkActive()
            try {
                if (usedPace) {
                    service.sendSelectApplet(true)
                } else {
                    // A fresh connection clears card/secure messaging state after a failed PACE.
                    service.close()
                    session.checkActive()
                    service = openService(tag)
                    service.sendSelectApplet(false)
                    service.doBAC(key)
                }
            } catch (error: Exception) {
                throw NfcReadFailure(transportError(error) ?: "AUTH_FAILED")
            }

            session.checkActive()
            val mrz = service.getInputStream(PassportService.EF_DG1, PassportService.DEFAULT_MAX_BLOCKSIZE)
                .use { DG1File(it).mrzInfo }
            if (mrz.issuingState != "VNM" || !mrz.documentCode.startsWith("ID") ||
                mrz.documentNumber.trimEnd('<').takeLast(9) != number ||
                mrz.dateOfBirth != birth || mrz.dateOfExpiry != expiry
            ) {
                throw NfcReadFailure("NOT_CCCD")
            }

            session.checkActive()
            val details = try {
                service.getInputStream(PassportService.EF_DG13, PassportService.DEFAULT_MAX_BLOCKSIZE)
                    .use { readDg13(it) }
            } catch (_: Exception) {
                // Optional on this document profile. DG1 remains usable on its own.
                emptyMap()
            }
            session.checkActive()
            return identity(mrz, number, details)
        } finally {
            runCatching { service.close() }
        }
    }

    private fun openService(tag: IsoDep): PassportService {
        val service = PassportService(
            IsoDepCardService(tag), PassportService.NORMAL_MAX_TRANCEIVE_LENGTH,
            PassportService.DEFAULT_MAX_BLOCKSIZE, false, true,
        )
        try {
            service.open()
            tag.timeout = 15_000
            return service
        } catch (error: Exception) {
            runCatching { service.close() }
            throw error
        }
    }

    private fun performPace(service: PassportService, key: BACKey): Boolean {
        val info = service.getInputStream(PassportService.EF_CARD_ACCESS, PassportService.DEFAULT_MAX_BLOCKSIZE)
            .use { CardAccessFile(it).securityInfos.filterIsInstance<PACEInfo>() }
            .firstOrNull { it.parameterId != null } ?: return false
        service.doPACE(
            PACEKeySpec.createMRZKey(key), info.objectIdentifier,
            PACEInfo.toParameterSpec(info.parameterId), info.parameterId,
        )
        return true
    }

    private fun readDg13(input: InputStream): Map<Int, String> {
        val bytes = ByteArray(4097)
        try {
            var length = 0
            while (length < bytes.size) {
                val count = input.read(bytes, length, bytes.size - length)
                if (count <= 0) break
                length += count
            }
            require(length < bytes.size)
            val encoded = bytes.copyOf(length)
            return try {
                CccdDg13.decode(encoded)
            } finally {
                encoded.fill(0)
            }
        } finally {
            bytes.fill(0)
        }
    }

    private fun identity(mrz: MRZInfo, suffix: String, details: Map<Int, String>): Map<String, String> {
        val fullNumber = Regex("[0-9]{12}")
        fun matchingNumber(value: String?) = value?.trim('<', ' ')
            ?.takeIf { fullNumber.matches(it) && it.endsWith(suffix) }

        val mrzNumber = listOf(mrz.documentNumber, mrz.personalNumber, mrz.optionalData1, mrz.optionalData2)
            .mapNotNull { matchingNumber(it) }.distinct()
        if (mrzNumber.size > 1) throw NfcReadFailure("NOT_CCCD")
        val fromDg13 = matchingNumber(details[CccdDg13.NUMBER])
        val id = mrzNumber.singleOrNull() ?: fromDg13 ?: throw NfcReadFailure("INCOMPLETE_ID")
        val birth = birthDate(mrz.dateOfBirth, id) ?: throw NfcReadFailure("INCOMPLETE_ID")
        val expiry = mrzDate(mrz.dateOfExpiry, LocalDate.now().year + 40) ?: throw NfcReadFailure("INCOMPLETE_ID")
        val gender = when (mrz.gender.name) {
            "MALE" -> "M"
            "FEMALE" -> "F"
            else -> "X"
        }
        val name = listOf(mrz.primaryIdentifier, mrz.secondaryIdentifier)
            .joinToString(" ").replace(Regex("[<\\s]+"), " ").trim()
        if (name.isEmpty()) throw NfcReadFailure("INCOMPLETE_ID")
        val result = mutableMapOf(
            "cccdNumber" to id,
            "fullName" to name,
            "dateOfBirth" to birth.toString(),
            "gender" to gender,
            "cccdExpiryDate" to expiry.toString(),
        )
        val nationality = mrz.nationality.trim('<', ' ')
        if (nationality.isNotEmpty()) {
            result["nationality"] = if (nationality == "VNM") "Việt Nam" else nationality
        }

        // Only apply DG13 extras if its ID and any overlapping dates agree with DG1.
        val dg13Birth = details[CccdDg13.BIRTH]?.let(::localDate)
        val dg13Expiry = details[CccdDg13.EXPIRY]?.let(::localDate)
        val dg13Gender = details[CccdDg13.GENDER]?.let { text ->
            when (fold(text)) {
                "m", "male", "nam" -> "M"
                "f", "female", "nu" -> "F"
                else -> null
            }
        }
        val consistent = fromDg13 == id &&
            (CccdDg13.BIRTH !in details || dg13Birth == birth) &&
            (CccdDg13.EXPIRY !in details || dg13Expiry == expiry) &&
            (CccdDg13.GENDER !in details || dg13Gender == gender)
        if (consistent) {
            details[CccdDg13.NAME]?.takeIf { it.length <= 150 && fold(it) == fold(name) }
                ?.let { result["fullName"] = it }
            details[CccdDg13.NATIONALITY]?.takeIf { it.length <= 100 }
                ?.let { result["nationality"] = if (it == "VNM") "Việt Nam" else it }
            details[CccdDg13.ORIGIN]?.takeIf { it.length <= 255 }?.let { result["placeOfOrigin"] = it }
            details[CccdDg13.ADDRESS]?.takeIf { it.length <= 500 }?.let { result["permanentAddress"] = it }
            details[CccdDg13.ISSUE]?.let(::localDate)
                ?.takeIf { !it.isBefore(birth) && !it.isAfter(expiry) }
                ?.let { result["cccdIssueDate"] = it.toString() }
        }
        return result
    }

    private fun fold(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT).replace('đ', 'd').replace(Regex("\\s+"), " ").trim()

    private fun birthDate(value: String, id: String): LocalDate? {
        if (!validMrzDate(value)) return null
        val year = 1900 + (id[3].digitToInt() / 2) * 100 + value.substring(0, 2).toInt()
        val date = mrzDate(value, year)
        return date?.takeIf { it.year == year && !it.isAfter(LocalDate.now()) && id.substring(4, 6) == value.take(2) }
            ?: mrzDate(value, LocalDate.now().year)?.takeIf { !it.isAfter(LocalDate.now()) }
    }

    private fun validMrzDate(value: String) = mrzDate(value, 2099) != null

    private fun mrzDate(value: String, cutoff: Int): LocalDate? {
        if (!Regex("[0-9]{6}").matches(value)) return null
        var year = cutoff / 100 * 100 + value.substring(0, 2).toInt()
        if (year > cutoff) year -= 100
        return runCatching {
            LocalDate.of(year, value.substring(2, 4).toInt(), value.substring(4, 6).toInt())
        }.getOrNull()
    }

    private fun localDate(value: String): LocalDate? {
        for (pattern in listOf("dd/MM/uuuu", "dd-MM-uuuu", "ddMMuuuu", "uuuu-MM-dd")) {
            val parsed = runCatching {
                LocalDate.parse(value, DateTimeFormatter.ofPattern(pattern).withResolverStyle(ResolverStyle.STRICT))
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun transportError(error: Throwable): String? {
        var cause: Throwable? = error
        repeat(10) {
            when (cause) {
                is TagLostException -> return "TAG_LOST"
                is SocketTimeoutException -> return "TIMEOUT"
            }
            cause = cause?.cause ?: return null
        }
        return null
    }

    private class NfcReadFailure(val code: String) : Exception()

    private class Session(val result: MethodChannel.Result) {
        val finished = AtomicBoolean()
        var tag: IsoDep? = null
        lateinit var timeout: Runnable

        fun checkActive() {
            if (finished.get()) throw NfcReadFailure("CANCELLED")
        }
    }
}
