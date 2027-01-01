package com.dormcard.android.data

import android.nfc.Tag
import android.nfc.tech.IsoDep
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * Giao tiếp NFC thật (ISO-DEP / ISO 14443-4) trực tiếp với applet Java Card
 * DormCard/src/dorm/DormApplet.java (AID 998877665500, CLA 0xB0).
 */
object NfcCardClient {
    private val AID = byteArrayOf(
        0x99.toByte(), 0x88.toByte(), 0x77.toByte(),
        0x66.toByte(), 0x55.toByte(), 0x00.toByte()
    )

    private const val CLA_DORM: Byte = 0xB0.toByte()
    private const val INS_VERIFY_PIN: Byte = 0x20
    private const val INS_CHANGE_PIN: Byte = 0x21
    private const val INS_UNBLOCK_PUK: Byte = 0x22
    private const val INS_GET_STATUS: Byte = 0x24
    private const val INS_LOGOUT: Byte = 0x25
    private const val INS_SET_FIELD: Byte = 0x30
    private const val INS_GET_FIELD: Byte = 0x31
    private const val INS_WRITE_PHOTO: Byte = 0x32
    private const val INS_READ_PHOTO: Byte = 0x33
    private const val INS_BALANCE: Byte = 0x40

    private const val FIELD_STUDENT_CODE: Byte = 0x01
    private const val FIELD_FULL_NAME: Byte = 0x02
    private const val FIELD_DOB: Byte = 0x03
    private const val FIELD_CLASS_NAME: Byte = 0x04
    private const val FIELD_ROOM_CODE: Byte = 0x05
    private const val FIELD_CONTRACT_END: Byte = 0x06
    private const val FIELD_PHOTO_LEN: Byte = 0x10

    private const val MAX_FULL_NAME_BYTES = 48
    private const val MAX_CLASS_NAME_BYTES = 32
    const val PHOTO_MAX = 4096
    private const val PHOTO_CHUNK = 192

    data class NfcCardSnapshot(
        val cardId: String,
        val state: Int,
        val pinTries: Int,
        val pukTries: Int,
        val version: Int
    )

    data class NfcBalance(
        val balance: Long,
        val counter: Long
    )

    data class NfcProfile(
        val studentCode: String? = null,
        val fullName: String? = null,
        val dateOfBirth: String? = null,
        val className: String? = null,
        val roomCode: String? = null,
        val contractEnd: String? = null,
        val photoBytes: ByteArray? = null
    ) {
        val hasAnyField: Boolean
            get() = !studentCode.isNullOrBlank() ||
                !fullName.isNullOrBlank() ||
                !dateOfBirth.isNullOrBlank() ||
                !className.isNullOrBlank() ||
                !roomCode.isNullOrBlank() ||
                !contractEnd.isNullOrBlank() ||
                (photoBytes != null && photoBytes.isNotEmpty())
    }

    data class NfcOpResult(
        val ok: Boolean,
        val sw: Int,
        val message: String,
        val snapshot: NfcCardSnapshot? = null,
        val balance: NfcBalance? = null,
        val profile: NfcProfile? = null
    ) {
        val swHex: String get() = String.format("0x%04X", sw)
    }

    fun readStatus(tag: Tag): NfcOpResult = withIsoDep(tag) { iso ->
        selectApplet(iso)
        val snap = getStatusInternal(iso)
        NfcOpResult(true, VirtualCardApplet.SW_OK, "Đã nhận thẻ NFC ${snap.cardId}.", snap)
    }

    fun verifyPinAndReadBalance(tag: Tag, pin: String): NfcOpResult = withIsoDep(tag) { iso ->
        selectApplet(iso)
        val pinBytes = pin.toByteArray(StandardCharsets.US_ASCII)
        val sw = sendApduSw(iso, buildApdu(CLA_DORM, INS_VERIFY_PIN, 0x00, 0x00, pinBytes))
        if (sw != VirtualCardApplet.SW_OK) {
            val snap = runCatching { getStatusInternal(iso) }.getOrNull()
            return@withIsoDep NfcOpResult(false, sw, describeSw(sw), snap)
        }
        val snap = getStatusInternal(iso)
        val bal = runCatching { readBalanceInternal(iso) }.getOrNull()
        val prof = runCatching { readProfileInternal(iso) }.getOrNull()?.takeIf { it.hasAnyField }
        runCatching { iso.transceive(buildApdu(CLA_DORM, INS_LOGOUT, 0x00, 0x00)) }
        NfcOpResult(true, VirtualCardApplet.SW_OK, "Xác thực PIN trên thẻ NFC thành công.", snap, bal, prof)
    }

    fun changePin(tag: Tag, oldPin: String, newPin: String): NfcOpResult = withIsoDep(tag) { iso ->
        selectApplet(iso)
        val oldBytes = oldPin.toByteArray(StandardCharsets.US_ASCII)
        val newBytes = newPin.toByteArray(StandardCharsets.US_ASCII)
        val verifySw = sendApduSw(iso, buildApdu(CLA_DORM, INS_VERIFY_PIN, 0x00, 0x00, oldBytes))
        if (verifySw != VirtualCardApplet.SW_OK) {
            val snap = runCatching { getStatusInternal(iso) }.getOrNull()
            return@withIsoDep NfcOpResult(false, verifySw, describeSw(verifySw), snap)
        }
        val payload = oldBytes + newBytes
        val changeSw = sendApduSw(iso, buildApdu(CLA_DORM, INS_CHANGE_PIN, 0x00, 0x00, payload))
        val snap = runCatching { getStatusInternal(iso) }.getOrNull()
        runCatching { iso.transceive(buildApdu(CLA_DORM, INS_LOGOUT, 0x00, 0x00)) }
        if (changeSw == VirtualCardApplet.SW_OK) {
            NfcOpResult(true, changeSw, "Đổi mã PIN trên thẻ NFC thành công.", snap)
        } else {
            NfcOpResult(false, changeSw, describeSw(changeSw), snap)
        }
    }

    fun unblockWithPuk(tag: Tag, puk: String, newPin: String): NfcOpResult = withIsoDep(tag) { iso ->
        selectApplet(iso)
        val payload = puk.toByteArray(StandardCharsets.US_ASCII) + newPin.toByteArray(StandardCharsets.US_ASCII)
        val sw = sendApduSw(iso, buildApdu(CLA_DORM, INS_UNBLOCK_PUK, 0x00, 0x00, payload))
        val snap = runCatching { getStatusInternal(iso) }.getOrNull()
        if (sw == VirtualCardApplet.SW_OK) {
            NfcOpResult(true, sw, "Mở khóa PIN bằng PUK trên thẻ NFC thành công.", snap)
        } else {
            NfcOpResult(false, sw, describeSw(sw), snap)
        }
    }

    /**
     * Ghi các trường sinh viên được phép sửa (Họ tên, Lớp) và ảnh thẻ xuống chip NFC sau khi xác thực PIN.
     */
    fun syncEditableProfileToChip(
        tag: Tag,
        pin: String,
        fullName: String?,
        className: String?,
        photoBytes: ByteArray?
    ): NfcOpResult = withIsoDep(tag) { iso ->
        selectApplet(iso)
        val pinBytes = pin.toByteArray(StandardCharsets.US_ASCII)
        val verifySw = sendApduSw(iso, buildApdu(CLA_DORM, INS_VERIFY_PIN, 0x00, 0x00, pinBytes))
        if (verifySw != VirtualCardApplet.SW_OK) {
            val snap = runCatching { getStatusInternal(iso) }.getOrNull()
            return@withIsoDep NfcOpResult(false, verifySw, describeSw(verifySw), snap)
        }

        if (!fullName.isNullOrBlank()) {
            val bytes = truncateUtf8(fullName.trim(), MAX_FULL_NAME_BYTES)
            val sw = sendApduSw(iso, buildApdu(CLA_DORM, INS_SET_FIELD, FIELD_FULL_NAME, 0x00, bytes))
            if (sw != VirtualCardApplet.SW_OK) {
                val snap = runCatching { getStatusInternal(iso) }.getOrNull()
                runCatching { iso.transceive(buildApdu(CLA_DORM, INS_LOGOUT, 0x00, 0x00)) }
                return@withIsoDep NfcOpResult(false, sw, describeSw(sw), snap)
            }
        }

        if (!className.isNullOrBlank()) {
            val bytes = truncateUtf8(className.trim(), MAX_CLASS_NAME_BYTES)
            val sw = sendApduSw(iso, buildApdu(CLA_DORM, INS_SET_FIELD, FIELD_CLASS_NAME, 0x00, bytes))
            if (sw != VirtualCardApplet.SW_OK) {
                val snap = runCatching { getStatusInternal(iso) }.getOrNull()
                runCatching { iso.transceive(buildApdu(CLA_DORM, INS_LOGOUT, 0x00, 0x00)) }
                return@withIsoDep NfcOpResult(false, sw, describeSw(sw), snap)
            }
        }

        if (photoBytes != null && photoBytes.isNotEmpty() && photoBytes.size <= PHOTO_MAX) {
            var offset = 0
            while (offset < photoBytes.size) {
                val end = minOf(offset + PHOTO_CHUNK, photoBytes.size)
                val chunk = photoBytes.copyOfRange(offset, end)
                val sw = sendApduSw(
                    iso,
                    buildApdu(
                        CLA_DORM,
                        INS_WRITE_PHOTO,
                        ((offset shr 8) and 0xFF).toByte(),
                        (offset and 0xFF).toByte(),
                        chunk
                    )
                )
                if (sw != VirtualCardApplet.SW_OK) {
                    val snap = runCatching { getStatusInternal(iso) }.getOrNull()
                    runCatching { iso.transceive(buildApdu(CLA_DORM, INS_LOGOUT, 0x00, 0x00)) }
                    return@withIsoDep NfcOpResult(false, sw, describeSw(sw), snap)
                }
                offset = end
            }
        }

        val snap = getStatusInternal(iso)
        val bal = runCatching { readBalanceInternal(iso) }.getOrNull()
        val prof = runCatching { readProfileInternal(iso) }.getOrNull()?.takeIf { it.hasAnyField }
        runCatching { iso.transceive(buildApdu(CLA_DORM, INS_LOGOUT, 0x00, 0x00)) }
        NfcOpResult(true, VirtualCardApplet.SW_OK, "Đã đồng bộ hồ sơ và ảnh xuống thẻ NFC thành công.", snap, bal, prof)
    }

    internal fun truncateUtf8(text: String, maxBytes: Int): ByteArray {
        val raw = text.toByteArray(StandardCharsets.UTF_8)
        if (raw.size <= maxBytes) return raw
        val sb = StringBuilder()
        var used = 0
        for (ch in text) {
            val chLen = ch.toString().toByteArray(StandardCharsets.UTF_8).size
            if (used + chLen > maxBytes) break
            sb.append(ch)
            used += chLen
        }
        return sb.toString().toByteArray(StandardCharsets.UTF_8)
    }

    private fun selectApplet(iso: IsoDep) {
        val resp = iso.transceive(buildApdu(0x00, 0xA4.toByte(), 0x04, 0x00, AID))
        val sw = extractSw(resp)
        if (sw != VirtualCardApplet.SW_OK) {
            throw IllegalStateException("Không nhận diện được thẻ ký túc xá.")
        }
    }

    private fun getStatusInternal(iso: IsoDep): NfcCardSnapshot {
        val resp = iso.transceive(buildApdu(CLA_DORM, INS_GET_STATUS, 0x00, 0x00, le = 12))
        val sw = extractSw(resp)
        if (sw != VirtualCardApplet.SW_OK || resp.size < 14) {
            throw IllegalStateException("Không thể đọc trạng thái thẻ NFC.")
        }
        val cardIdHex = (3 until 11).joinToString("") { String.format("%02X", resp[it].toInt() and 0xFF) }
        return NfcCardSnapshot(
            cardId = cardIdHex,
            state = resp[0].toInt() and 0xFF,
            pinTries = resp[1].toInt() and 0xFF,
            pukTries = resp[2].toInt() and 0xFF,
            version = resp[11].toInt() and 0xFF
        )
    }

    private fun readBalanceInternal(iso: IsoDep): NfcBalance {
        val resp = iso.transceive(buildApdu(CLA_DORM, INS_BALANCE, 0x00, 0x00, le = 8))
        val sw = extractSw(resp)
        if (sw != VirtualCardApplet.SW_OK || resp.size < 10) {
            throw IllegalStateException("Đọc số dư từ chip NFC thất bại (${String.format("SW %04X", sw)})")
        }
        val balance = readUInt32(resp, 0)
        val counter = readUInt32(resp, 4)
        return NfcBalance(balance, counter)
    }

    private fun readProfileInternal(iso: IsoDep): NfcProfile {
        val studentCode = readFieldString(iso, FIELD_STUDENT_CODE)
        val fullName = readFieldString(iso, FIELD_FULL_NAME)
        val dob = readFieldString(iso, FIELD_DOB)
        val className = readFieldString(iso, FIELD_CLASS_NAME)
        val roomCode = readFieldString(iso, FIELD_ROOM_CODE)
        val contractEnd = readFieldString(iso, FIELD_CONTRACT_END)
        val photoBytes = runCatching { readPhotoInternal(iso) }.getOrNull()
        return NfcProfile(
            studentCode = studentCode,
            fullName = fullName,
            dateOfBirth = dob,
            className = className,
            roomCode = roomCode,
            contractEnd = contractEnd,
            photoBytes = photoBytes
        )
    }

    private fun readFieldString(iso: IsoDep, fieldCode: Byte): String? {
        val resp = iso.transceive(buildApdu(CLA_DORM, INS_GET_FIELD, fieldCode, 0x00, le = 256))
        val sw = extractSw(resp)
        if (sw != VirtualCardApplet.SW_OK || resp.size <= 2) return null
        val text = String(resp, 0, resp.size - 2, StandardCharsets.UTF_8).trim()
        return text.ifBlank { null }
    }

    private fun readPhotoInternal(iso: IsoDep): ByteArray? {
        val lenResp = iso.transceive(buildApdu(CLA_DORM, INS_GET_FIELD, FIELD_PHOTO_LEN, 0x00, le = 2))
        if (extractSw(lenResp) != VirtualCardApplet.SW_OK || lenResp.size < 4) return null
        val photoLen = ((lenResp[0].toInt() and 0xFF) shl 8) or (lenResp[1].toInt() and 0xFF)
        if (photoLen <= 0 || photoLen > PHOTO_MAX) return null

        val out = ByteArrayOutputStream(photoLen)
        var offset = 0
        while (offset < photoLen) {
            val resp = iso.transceive(
                buildApdu(
                    CLA_DORM,
                    INS_READ_PHOTO,
                    ((offset shr 8) and 0xFF).toByte(),
                    (offset and 0xFF).toByte(),
                    le = PHOTO_CHUNK
                )
            )
            if (extractSw(resp) != VirtualCardApplet.SW_OK || resp.size <= 2) break
            val chunkLen = resp.size - 2
            out.write(resp, 0, chunkLen)
            offset += chunkLen
            if (chunkLen < PHOTO_CHUNK) break
        }
        val bytes = out.toByteArray()
        return if (bytes.isNotEmpty()) bytes else null
    }

    private fun readUInt32(data: ByteArray, offset: Int): Long {
        return ((data[offset].toLong() and 0xFF) shl 24) or
            ((data[offset + 1].toLong() and 0xFF) shl 16) or
            ((data[offset + 2].toLong() and 0xFF) shl 8) or
            (data[offset + 3].toLong() and 0xFF)
    }

    private fun buildApdu(
        cla: Byte,
        ins: Byte,
        p1: Byte,
        p2: Byte,
        data: ByteArray? = null,
        le: Int? = null
    ): ByteArray {
        val len = 4 + (if (data != null) 1 + data.size else 0) + (if (le != null) 1 else 0)
        val out = ByteArray(len)
        out[0] = cla
        out[1] = ins
        out[2] = p1
        out[3] = p2
        var pos = 4
        if (data != null) {
            out[pos++] = data.size.toByte()
            System.arraycopy(data, 0, out, pos, data.size)
            pos += data.size
        }
        if (le != null) {
            out[pos] = if (le == 256) 0x00 else (le and 0xFF).toByte()
        }
        return out
    }

    private fun sendApduSw(iso: IsoDep, apdu: ByteArray): Int = extractSw(iso.transceive(apdu))

    private fun extractSw(resp: ByteArray): Int {
        if (resp.size < 2) return 0x6F00
        val sw1 = resp[resp.size - 2].toInt() and 0xFF
        val sw2 = resp[resp.size - 1].toInt() and 0xFF
        return (sw1 shl 8) or sw2
    }

    private fun describeSw(sw: Int): String = when {
        (sw and 0xFFF0) == VirtualCardApplet.SW_WRONG_PIN_BASE -> {
            val left = sw and 0x000F
            if (left == 0) "Sai PIN/PUK lần cuối. Thẻ đã bị khóa PIN."
            else "Sai PIN/PUK. Còn $left lần thử."
        }
        sw == VirtualCardApplet.SW_PIN_BLOCKED -> "Thẻ đã bị khóa PIN/PUK."
        sw == VirtualCardApplet.SW_NOT_AUTHORIZED -> "Chưa xác thực PIN trên thẻ."
        sw == VirtualCardApplet.SW_CONDITIONS -> "Thẻ không ở trạng thái cho phép giao dịch."
        sw == VirtualCardApplet.SW_CARD_TERMINATED -> "Thẻ đã bị hủy vĩnh viễn."
        sw == VirtualCardApplet.SW_WRONG_LENGTH -> "Độ dài mã nhập vào không hợp lệ."
        sw == VirtualCardApplet.SW_BAD_DATA -> "Dữ liệu không hợp lệ."
        else -> "Thẻ NFC từ chối yêu cầu."
    }

    private inline fun withIsoDep(tag: Tag, block: (IsoDep) -> NfcOpResult): NfcOpResult {
        val iso = IsoDep.get(tag)
            ?: return NfcOpResult(false, 0x6F00, "Thẻ NFC không được hỗ trợ.")
        return try {
            iso.timeout = 5000
            iso.connect()
            block(iso)
        } catch (e: Exception) {
            NfcOpResult(false, 0x6F00, e.message ?: "Mất kết nối NFC với thẻ. Hãy giữ thẻ sát lưng máy.")
        } finally {
            runCatching { iso.close() }
        }
    }
}
