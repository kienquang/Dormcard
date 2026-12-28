package com.dormcard.android.ui

import com.dormcard.android.data.CardViewDto
import com.dormcard.android.data.InvoiceDetailDto
import com.dormcard.android.data.InvoiceDto
import com.dormcard.android.data.TopupOrderDto
import com.dormcard.android.data.VirtualCardApplet
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class UnpaidSummary(
    val count: Int,
    val totalAmount: Long,
    val hint: String,
    val isEnough: Boolean
)

object DisplayFormatters {
    private val viLocale = Locale("vi", "VN")

    fun formatVnd(amount: Long): String {
        val formatter = NumberFormat.getInstance(viLocale)
        return "${formatter.format(amount)} ₫"
    }

    fun formatEpoch(epochSec: Long?): String {
        if (epochSec == null || epochSec <= 0L) return "—"
        val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", viLocale)
        return sdf.format(Date(epochSec * 1000L))
    }

    fun formatEpochDate(epochSec: Long?): String {
        if (epochSec == null || epochSec <= 0L) return "—"
        val sdf = SimpleDateFormat("dd/MM/yyyy", viLocale)
        return sdf.format(Date(epochSec * 1000L))
    }

    fun formatDateStr(raw: String?): String {
        if (raw.isNullOrBlank()) return "—"
        val trimmed = raw.trim()
        if (trimmed.length == 8 && trimmed.all { it.isDigit() }) {
            return "${trimmed.substring(0, 2)}/${trimmed.substring(2, 4)}/${trimmed.substring(4, 8)}"
        }
        val parts = trimmed.take(10).split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else trimmed
    }

    fun formatIsoTimestamp(iso: String?): String {
        if (iso.isNullOrBlank()) return "—"
        val clean = iso.trim()
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                val parser = SimpleDateFormat(pattern, Locale.US).apply {
                    if (pattern.endsWith("'Z'")) {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                }
                parser.parse(clean)
            }.getOrNull()
            if (parsed != null) {
                return SimpleDateFormat("dd/MM/yyyy HH:mm", viLocale).format(parsed)
            }
        }
        return formatDateStr(clean)
    }

    fun formatCurfew(startMinute: Int?, endMinute: Int?): String {
        if (startMinute == null || endMinute == null || startMinute == endMinute) {
            return "Không giới nghiêm"
        }
        return "${formatMinutes(startMinute)} – ${formatMinutes(endMinute)}"
    }

    private fun formatMinutes(minutes: Int): String {
        val clamped = minutes.coerceIn(0, 1439)
        return String.format(Locale.US, "%02d:%02d", clamped / 60, clamped % 60)
    }

    fun translateServiceCode(code: Int, type: Int): String {
        if (type == 1) return "Nạp tiền vào ví"
        return when (code) {
            1 -> "Tiền điện"
            2 -> "Tiền nước"
            3 -> "Tiền phòng"
            4 -> "Giặt là"
            5 -> "Căng tin / Dịch vụ"
            else -> "Thanh toán dịch vụ"
        }
    }

    fun translateInvoiceKind(kind: String): String = when (kind) {
        "ELECTRIC" -> "Tiền điện"
        "WATER" -> "Tiền nước"
        "ROOM" -> "Tiền phòng"
        else -> "Khoản thu khác"
    }

    fun translateRequestType(type: String): String = when (type) {
        "UPDATE_PROFILE" -> "Cập nhật hồ sơ"
        "REISSUE_CARD" -> "Cấp lại thẻ"
        "UNLOCK_PIN" -> "Mở khóa PIN"
        "CHANGE_ROOM" -> "Đổi phòng"
        "EXTEND_CONTRACT" -> "Gia hạn hợp đồng"
        else -> "Hỗ trợ khác"
    }

    fun translateRequestStatus(status: String): String = when (status) {
        "PENDING" -> "Chờ duyệt"
        "APPROVED" -> "Đã duyệt, đang xử lý"
        "REJECTED" -> "Từ chối"
        "DONE" -> "Hoàn tất"
        else -> status
    }

    fun translateOrderStatus(status: String): String = when (status) {
        "WAITING_PAYMENT" -> "Chờ nộp tiền"
        "PAID" -> "Đã nhận tiền, chờ quẹt thẻ"
        "APPLYING" -> "Đang ghi vào thẻ"
        "APPLIED" -> "Đã vào thẻ"
        "CANCELLED" -> "Đã hủy"
        else -> status
    }

    fun topupOrderReference(order: TopupOrderDto, fallbackStudentCode: String? = null): String {
        if (!order.sourceCard.isNullOrBlank()) {
            return "Chuyển từ thẻ cũ ${order.sourceCard}"
        }
        val code = order.studentCode?.takeIf { it.isNotBlank() } ?: fallbackStudentCode.orEmpty()
        return if (code.isNotBlank()) "KTX${order.id} $code" else "KTX${order.id}"
    }

    fun formatMeterSummary(detail: InvoiceDetailDto?): String? {
        if (detail == null) return null
        val roomPrefix = detail.roomCode?.takeIf { it.isNotBlank() }?.let { "Phòng $it · " }.orEmpty()
        val meterPart = if (detail.previousReading != null && detail.currentReading != null) {
            "Chỉ số ${detail.previousReading} → ${detail.currentReading} · "
        } else {
            ""
        }
        return if (detail.quantity > 0 || meterPart.isNotEmpty()) {
            "${roomPrefix}${meterPart}SL: ${detail.quantity} × ${formatVnd(detail.unitPrice)} (chia ${detail.occupants} người)"
        } else {
            null
        }
    }

    fun summarizeUnpaidInvoices(invoices: List<InvoiceDto>, card: CardViewDto?): UnpaidSummary {
        val unpaid = invoices.filterNot { it.paid }
        val total = unpaid.sumOf { it.amount }
        if (unpaid.isEmpty()) {
            return UnpaidSummary(0, 0L, "Bạn đã hoàn tất tất cả các khoản thu.", true)
        }
        if (card == null) {
            return UnpaidSummary(
                count = unpaid.size,
                totalAmount = total,
                hint = "Bạn chưa có thẻ. Liên hệ Ban quản lý KTX để được phát hành thẻ trước khi đóng tiền.",
                isEnough = false
            )
        }
        if (card.blacklisted || card.state != VirtualCardApplet.STATE_ACTIVE) {
            return UnpaidSummary(
                count = unpaid.size,
                totalAmount = total,
                hint = "Thẻ hiện không ở trạng thái hoạt động. Liên hệ Ban quản lý KTX trước khi đến quầy đóng tiền.",
                isEnough = false
            )
        }
        if (card.balance < total) {
            val missing = total - card.balance
            return UnpaidSummary(
                count = unpaid.size,
                totalAmount = total,
                hint = "Số dư thẻ ${formatVnd(card.balance)}, còn thiếu ${formatVnd(missing)}. Hãy tạo lệnh nạp hoặc nạp thêm tại quầy.",
                isEnough = false
            )
        }
        return UnpaidSummary(
            count = unpaid.size,
            totalAmount = total,
            hint = "Số dư thẻ ${formatVnd(card.balance)}, đủ để đóng tất cả. Mang thẻ tới quầy thu phí để thanh toán.",
            isEnough = true
        )
    }
}
