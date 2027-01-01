package dorm.p2;

import dorm.card.ApduBuilder;
import dorm.card.StatusWords;
import dorm.issuer.IssuerService;
import java.nio.ByteBuffer;
import java.util.Arrays;
import javax.smartcardio.CommandAPDU;
import org.junit.jupiter.api.Test;

import static dorm.p2.CardFixture.*;
import static org.junit.jupiter.api.Assertions.*;

class TerminalSessionTest {
    private static final byte[] EMPTY = new byte[0];

    /** Log the APDU header and lengths only. Never log credentials or proof bytes. */
    private static byte[] exchange(CardFixture f, String name, CommandAPDU cmd, int sw) {
        var reply = f.send(cmd);
        System.out.printf("[APDU] %-14s %02X %02X %02X %02X  Nc=%2d  Ne=%2d  Nr=%2d  SW=%04X%n",
                name, cmd.getCLA(), cmd.getINS(), cmd.getP1(), cmd.getP2(),
                cmd.getNc(), cmd.getNe(), reply.getNr(), reply.getSW());
        assertEquals(sw, reply.getSW(), name);
        return reply.getData();
    }

    @Test
    void oneCashierChallengeGrantsOneSessionAndCannotAuthorizeGate() throws Exception {
        var f = new CardFixture();
        try {
            exchange(f, "SELECT", ApduBuilder.select(), StatusWords.OK);
            byte[] status = exchange(f, "GET_STATUS",
                    ApduBuilder.command(0x24, 0, 0, EMPTY, 12), StatusWords.OK);
            assertEquals(12, status.length);
            byte[] id = Arrays.copyOfRange(status, 3, 11);
            assertArrayEquals(f.cardId, id);
            byte[] nonce = exchange(f, "GET_CHALLENGE",
                    ApduBuilder.command(0x71, 1, 0, EMPTY, 16), StatusWords.OK);
            assertEquals(16, nonce.length);
            byte[] terminal = ByteBuffer.allocate(4).putInt((int) CASHIER_ID).array();
            byte[] proof = IssuerService.createTerminalProof(f.cashierKey, id,
                    IssuerService.CASHIER, terminal, nonce);
            byte[] data = ByteBuffer.allocate(37).put((byte) IssuerService.CASHIER)
                    .put(terminal).put(proof).array();
            var auth = ApduBuilder.command(0x72, 0, 0, data, 0);
            exchange(f, "AUTH_TERMINAL", auth, StatusWords.OK);
            var balance = ApduBuilder.command(0x40, 0, 0, EMPTY, 8);
            assertArrayEquals(new byte[8], exchange(f, "BALANCE", balance, StatusWords.OK));
            byte[] time = ByteBuffer.allocate(4).putInt((int) NOW).array();
            exchange(f, "ENTER", ApduBuilder.command(0x50, 0, 0, time, 0), StatusWords.NOT_AUTHORIZED);
            exchange(f, "AUTH_AGAIN", auth, StatusWords.CONDITIONS);
            exchange(f, "BALANCE", balance, StatusWords.NOT_AUTHORIZED);
        } finally {
            f.simulator.reset();
        }
    }
}
