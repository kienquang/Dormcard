package com.dormcard.android.ui

import com.dormcard.android.data.CardViewDto
import com.dormcard.android.data.InvoiceDetailDto
import com.dormcard.android.data.InvoiceDto
import com.dormcard.android.data.NfcCardClient
import com.dormcard.android.data.StudentDto
import com.dormcard.android.data.TopupOrderDto
import com.dormcard.android.data.TransactionDto
import com.dormcard.android.data.VirtualCardApplet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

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

    @Test
    fun summarizesTransactionsAndComparesChipWithServer() {
        val txs = listOf(
            TransactionDto(1, "AA", 1, type = 1, amount = 200_000, serviceCode = 0, balanceAfter = 200_000, timestamp = 1000, terminalId = 1),
            TransactionDto(2, "AA", 2, type = 2, amount = 35_000, serviceCode = 5, balanceAfter = 165_000, timestamp = 2000, terminalId = 1),
            TransactionDto(3, "AA", 3, type = 2, amount = 15_000, serviceCode = 4, balanceAfter = 150_000, timestamp = 3000, terminalId = 1)
        )
        val summary = DisplayFormatters.summarizeTransactions(txs)
        assertEquals(200_000L, summary.totalTopup)
        assertEquals(50_000L, summary.totalSpend)
        assertEquals(3, summary.count)

        val card = CardViewDto(
            cardId = "1122334455667788",
            studentId = 1,
            studentCode = "DM0001",
            fullName = "Nguyễn Văn An",
            state = VirtualCardApplet.STATE_ACTIVE,
            balance = 150_000,
            lastCounter = 3
        )
        val profile = StudentDto(
            id = 1,
            studentCode = "DM0001",
            fullName = "Nguyễn Văn An",
            dateOfBirth = "2004-08-27",
            className = "CT7A",
            roomCode = "A101",
            contractEnd = "2027-06-30"
        )
        val rows = DisplayFormatters.compareChipWithServer(
            card = card,
            profile = profile,
            nfcBalance = NfcCardClient.NfcBalance(balance = 140_000, counter = 3),
            nfcProfile = NfcCardClient.NfcProfile(
                studentCode = "DM0001",
                fullName = "Nguyễn Văn An",
                dateOfBirth = "27082004",
                className = "CT7A",
                roomCode = "A101",
                contractEnd = "30062027"
            )
        )
        assertEquals(8, rows.size)
        assertFalse(rows[0].matches) // balance mismatch 140k vs 150k
        assertTrue(rows[1].matches)  // counter match
        assertTrue(rows.drop(1).all { it.matches })

        // Verify UTF-8 safe truncation for Vietnamese names
        val truncated = NfcCardClient.truncateUtf8("Nguyễn Hoàng Phương Anh Minh Khôi Đức Thịnh", 32)
        assertTrue(truncated.size <= 32)
        val decoded = String(truncated, StandardCharsets.UTF_8)
        assertFalse(decoded.contains('\uFFFD'))
    }
}
