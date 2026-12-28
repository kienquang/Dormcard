package com.dormcard.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VirtualCardAppletTest {
    private val cardId = "835EBB4F0E335E16"

    private fun activeCard(state: Int = VirtualCardApplet.STATE_ACTIVE) = CardViewDto(
        cardId = cardId,
        studentId = 1L,
        studentCode = "DM0001",
        fullName = "Nguyễn Văn An",
        state = state,
        balance = 200_000L,
        lastCounter = 3L
    )

    @Test
    fun verifyPinSuccessAndLockAfterThreeWrongAttempts() {
        val applet = VirtualCardApplet()
        applet.syncFromServer(listOf(activeCard()))

        val w1 = applet.verifyPin(cardId, "000000")
        assertFalse(w1.ok)
        assertEquals(0x63C2, w1.sw)
        assertEquals(2, w1.status.pinTriesRemaining)

        val w2 = applet.verifyPin(cardId, "000000")
        assertFalse(w2.ok)
        assertEquals(0x63C1, w2.sw)
        assertEquals(1, w2.status.pinTriesRemaining)

        val w3 = applet.verifyPin(cardId, "000000")
        assertFalse(w3.ok)
        assertEquals(0x63C0, w3.sw)
        assertEquals(0, w3.status.pinTriesRemaining)

        val blocked = applet.verifyPin(cardId, "123456")
        assertFalse(blocked.ok)
        assertEquals(VirtualCardApplet.SW_PIN_BLOCKED, blocked.sw)
    }

    @Test
    fun changePinAndUnblockWithPukFollowAppletStateMachine() {
        val applet = VirtualCardApplet()
        applet.syncFromServer(listOf(activeCard()))

        assertTrue(applet.verifyPin(cardId, "123456").ok)

        val changed = applet.changePin(cardId, "123456", "654321")
        assertTrue(changed.ok)
        assertEquals(VirtualCardApplet.SW_OK, changed.sw)

        // Lock PIN with 3 wrong tries using old PIN
        repeat(3) { applet.verifyPin(cardId, "123456") }
        assertEquals(0, applet.getStatus(cardId).pinTriesRemaining)

        val unblocked = applet.unblockWithPuk(cardId, "12345678", "112233")
        assertTrue(unblocked.ok)
        assertEquals(3, unblocked.status.pinTriesRemaining)
        assertFalse(unblocked.status.pinVerified)

        val loginNew = applet.verifyPin(cardId, "112233")
        assertTrue(loginNew.ok)
        assertTrue(loginNew.status.pinVerified)
    }

    @Test
    fun terminatedCardReturnsSw6400() {
        val applet = VirtualCardApplet()
        applet.syncFromServer(listOf(activeCard(state = VirtualCardApplet.STATE_TERMINATED)))

        val res = applet.verifyPin(cardId, "123456")
        assertFalse(res.ok)
        assertEquals(VirtualCardApplet.SW_CARD_TERMINATED, res.sw)
    }
}
