package com.dormcard.android.data

/**
 * Mô phỏng chuẩn máy trạng thái & Status Words của P1 DormCard/src/dorm/DormApplet.java & Sw.java
 * cho luồng thẻ ảo trên Android (INS 0x20 VERIFY_PIN, 0x21 CHANGE_PIN, 0x22 UNBLOCK_PUK, 0x24 GET_STATUS).
 * PIN/PUK chỉ giữ tạm trong RAM phiên thẻ ảo (không lưu vào bộ nhớ bền vững của máy).
 */
class VirtualCardApplet {
    companion object {
        const val CLA_DORM = 0xB0
        const val INS_VERIFY_PIN = 0x20
        const val INS_CHANGE_PIN = 0x21
        const val INS_UNBLOCK_PUK = 0x22
        const val INS_GET_STATUS = 0x24

        const val STATE_BLANK = 0
        const val STATE_ACTIVE = 1
        const val STATE_LOCKED = 2
        const val STATE_TERMINATED = 3

        const val SW_OK = 0x9000
        const val SW_WRONG_PIN_BASE = 0x63C0
        const val SW_PIN_BLOCKED = 0x6983
        const val SW_NOT_AUTHORIZED = 0x6982
        const val SW_CONDITIONS = 0x6985
        const val SW_CARD_TERMINATED = 0x6400
        const val SW_WRONG_LENGTH = 0x6700
        const val SW_BAD_DATA = 0x6A80
    }

    data class ChipStatus(
        val cardId: String,
        val state: Int,
        val pinTriesRemaining: Int,
        val pukTriesRemaining: Int,
        val pinVerified: Boolean
    )

    data class ApduResult(
        val ok: Boolean,
        val sw: Int,
        val message: String,
        val status: ChipStatus
    ) {
        val swHex: String get() = String.format("0x%04X", sw)
    }

    private data class ChipSlot(
        val cardId: String,
        var state: Int,
        var pin: String = "123456",
        var puk: String = "12345678",
        var pinTries: Int = 3,
        var pukTries: Int = 10,
        var pinOk: Boolean = false
    )

    private val slots = mutableMapOf<String, ChipSlot>()

    fun syncFromServer(cards: List<CardViewDto>) {
        for (c in cards) {
            val existing = slots[c.cardId]
            if (existing == null) {
                slots[c.cardId] = ChipSlot(
                    cardId = c.cardId,
                    state = c.state,
                    pinTries = if (c.state == STATE_ACTIVE) 3 else 0
                )
            } else {
                existing.state = c.state
                if (c.state != STATE_ACTIVE) {
                    existing.pinOk = false
                }
            }
        }
    }

    fun getStatus(cardId: String): ChipStatus {
        val s = slots.getOrPut(cardId) { ChipSlot(cardId, STATE_ACTIVE) }
        return ChipStatus(s.cardId, s.state, s.pinTries, s.pukTries, s.pinOk)
    }

    fun applyExternalStatus(cardId: String, state: Int, pinTries: Int, pukTries: Int, pinVerified: Boolean? = null): ChipStatus {
        val s = slots.getOrPut(cardId) { ChipSlot(cardId, state) }
        s.state = state
        s.pinTries = pinTries
        s.pukTries = pukTries
        if (pinVerified != null) {
            s.pinOk = pinVerified
        } else if (state != STATE_ACTIVE || pinTries <= 0) {
            s.pinOk = false
        }
        return getStatus(cardId)
    }

    fun verifyPin(cardId: String, pin: String): ApduResult {
        val s = slots.getOrPut(cardId) { ChipSlot(cardId, STATE_ACTIVE) }
        val stateErr = checkActive(s)
        if (stateErr != null) return stateErr
        if (pin.length != 6) return fail(s, SW_WRONG_LENGTH, "Mã PIN phải gồm 6 chữ số.")
        if (!pin.all { it.isDigit() }) return fail(s, SW_BAD_DATA, "Mã PIN chỉ gồm ký tự số.")
        if (s.pinTries <= 0) {
            s.pinOk = false
            return fail(s, SW_PIN_BLOCKED, "Thẻ đã bị khóa PIN. Hãy dùng mã PUK để mở khóa.")
        }
        if (pin != s.pin) {
            s.pinTries = (s.pinTries - 1).coerceAtLeast(0)
            if (s.pinTries == 0) {
                s.pinOk = false
                return fail(s, SW_WRONG_PIN_BASE, "Sai PIN lần cuối. Thẻ đã bị khóa PIN, hãy dùng PUK để mở khóa.")
            }
            val sw = SW_WRONG_PIN_BASE or s.pinTries
            return fail(s, sw, "Sai mã PIN. Còn ${s.pinTries} lần thử.")
        }
        s.pinTries = 3
        s.pinOk = true
        return ApduResult(true, SW_OK, "Xác thực PIN thành công.", getStatus(cardId))
    }

    fun changePin(cardId: String, oldPin: String, newPin: String): ApduResult {
        val s = slots.getOrPut(cardId) { ChipSlot(cardId, STATE_ACTIVE) }
        val stateErr = checkActive(s)
        if (stateErr != null) return stateErr
        if (!s.pinOk) return fail(s, SW_NOT_AUTHORIZED, "Cần xác thực PIN trước khi đổi PIN.")
        if (oldPin.length != 6 || newPin.length != 6) return fail(s, SW_WRONG_LENGTH, "Mã PIN phải gồm 6 chữ số.")
        if (!oldPin.all { it.isDigit() } || !newPin.all { it.isDigit() }) return fail(s, SW_BAD_DATA, "Mã PIN chỉ gồm chữ số.")
        val verified = verifyPin(cardId, oldPin)
        if (!verified.ok) return verified
        s.pin = newPin
        return ApduResult(true, SW_OK, "Đổi mã PIN thành công.", getStatus(cardId))
    }

    fun unblockWithPuk(cardId: String, puk: String, newPin: String): ApduResult {
        val s = slots.getOrPut(cardId) { ChipSlot(cardId, STATE_ACTIVE) }
        val stateErr = checkActive(s)
        if (stateErr != null) return stateErr
        if (puk.length != 8 || newPin.length != 6) return fail(s, SW_WRONG_LENGTH, "Mã PUK gồm 8 chữ số và PIN mới gồm 6 chữ số.")
        if (!puk.all { it.isDigit() } || !newPin.all { it.isDigit() }) return fail(s, SW_BAD_DATA, "Mã PUK và PIN chỉ gồm chữ số.")
        if (s.pukTries <= 0) {
            return fail(s, SW_PIN_BLOCKED, "Thẻ đã hết lượt thử PUK. Vui lòng liên hệ Ban quản lý KTX.")
        }
        if (puk != s.puk) {
            s.pukTries = (s.pukTries - 1).coerceAtLeast(0)
            val sw = if (s.pukTries == 0) SW_PIN_BLOCKED else (SW_WRONG_PIN_BASE or s.pukTries)
            return fail(s, sw, "Sai mã PUK. Còn ${s.pukTries} lần thử.")
        }
        s.pin = newPin
        s.pinTries = 3
        s.pukTries = 10
        s.pinOk = false // Khớp DormApplet.unblockPuk(): session.clear() -> cần nhập PIN mới
        return ApduResult(true, SW_OK, "Mở khóa PIN bằng PUK thành công. Vui lòng nhập mã PIN mới.", getStatus(cardId))
    }

    fun resetSession(cardId: String? = null) {
        if (cardId == null) {
            slots.values.forEach { it.pinOk = false }
        } else {
            slots[cardId]?.pinOk = false
        }
    }

    private fun checkActive(s: ChipSlot): ApduResult? = when (s.state) {
        STATE_TERMINATED -> fail(s, SW_CARD_TERMINATED, "Thẻ đã bị hủy vĩnh viễn.")
        STATE_ACTIVE -> null
        STATE_LOCKED -> fail(s, SW_CONDITIONS, "Thẻ hiện đang bị khóa.")
        else -> fail(s, SW_CONDITIONS, "Thẻ chưa được kích hoạt.")
    }

    private fun fail(s: ChipSlot, sw: Int, msg: String): ApduResult =
        ApduResult(false, sw, msg, ChipStatus(s.cardId, s.state, s.pinTries, s.pukTries, s.pinOk))
}
