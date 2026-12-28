package com.dormcard.android.ui

import com.dormcard.android.data.CardViewDto
import com.dormcard.android.data.InvoiceDetailDto
import com.dormcard.android.data.InvoiceDto
import com.dormcard.android.data.TopupOrderDto
import com.dormcard.android.data.VirtualCardApplet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayFormattersTest {

    @Test
    fun formatsCurfewAndDatesCorrectly() {
        assertEquals("23:00 – 05:00", DisplayFormatters.formatCurfew(23 * 60, 5 * 60))
        assertEquals("Không giới nghiêm", DisplayFormatters.formatCurfew(600, 600))
        assertEquals("Không giới nghiêm", DisplayFormatters.formatCurfew(null, null))
        assertEquals("27/08/2004", DisplayFormatters.formatDateStr("2004-08-27"))
        assertEquals("27/08/2004", DisplayFormatters.formatDateStr("27082004"))
    }

    @Test
    fun formatsTopupOrderReferenceAndStatuses() {
        val normalOrder = TopupOrderDto(
            id = 12L,
            studentId = 1L,
            studentCode = "DM0001",
            amount = 200_000L,
            status = "WAITING_PAYMENT"
        )
        assertEquals("KTX12 DM0001", DisplayFormatters.topupOrderReference(normalOrder))
        assertEquals("Chờ nộp tiền", DisplayFormatters.translateOrderStatus(normalOrder.status))

        val transferOrder = normalOrder.copy(sourceCard = "AABBCCDDEEFF0011", status = "PAID")
        assertEquals("Chuyển từ thẻ cũ AABBCCDDEEFF0011", DisplayFormatters.topupOrderReference(transferOrder))
        assertEquals("Đã nhận tiền, chờ quẹt thẻ", DisplayFormatters.translateOrderStatus(transferOrder.status))
        assertEquals("Chờ duyệt", DisplayFormatters.translateRequestStatus("PENDING"))
        assertEquals("Hoàn tất", DisplayFormatters.translateRequestStatus("DONE"))
    }

    @Test
    fun formatsMeterSummaryAndSummarizesUnpaidInvoices() {
        val detail = InvoiceDetailDto(
            roomCode = "A101",
            previousReading = 120,
            currentReading = 160,
            quantity = 40,
            unitPrice = 3_000,
            occupants = 4
        )
        val meter = DisplayFormatters.formatMeterSummary(detail)!!
        assertTrue(meter.contains("Phòng A101"))
        assertTrue(meter.contains("120 → 160"))
        assertTrue(meter.contains("chia 4 người"))

        val invoices = listOf(
            InvoiceDto(id = 1, studentId = 1, kind = "ELECTRIC", period = "2026-12", amount = 50_000, paid = false, detail = detail),
            InvoiceDto(id = 2, studentId = 1, kind = "WATER", period = "2026-12", amount = 30_000, paid = false),
            InvoiceDto(id = 3, studentId = 1, kind = "ROOM", period = "2026-11", amount = 500_000, paid = true)
        )
        val cardLow = CardViewDto(
            cardId = "1122334455667788",
            studentId = 1,
            studentCode = "DM0001",
            fullName = "Test",
            state = VirtualCardApplet.STATE_ACTIVE,
            balance = 40_000,
            lastCounter = 1
        )
        val lowSummary = DisplayFormatters.summarizeUnpaidInvoices(invoices, cardLow)
        assertEquals(2, lowSummary.count)
        assertEquals(80_000L, lowSummary.totalAmount)
        assertFalse(lowSummary.isEnough)
        assertTrue(lowSummary.hint.contains("còn thiếu"))

        val okSummary = DisplayFormatters.summarizeUnpaidInvoices(invoices, cardLow.copy(balance = 100_000))
        assertTrue(okSummary.isEnough)
        assertTrue(okSummary.hint.contains("đủ để đóng"))

        val noCardSummary = DisplayFormatters.summarizeUnpaidInvoices(invoices, null)
        assertFalse(noCardSummary.isEnough)
        assertTrue(noCardSummary.hint.contains("chưa có thẻ"))
    }
}
