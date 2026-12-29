package dorm;

import com.licel.jcardsim.base.SimulatorRuntime;
import com.licel.jcardsim.smartcardio.CardSimulator;
import java.util.HexFormat;
import javacard.framework.ISOException;
import javacard.framework.JCSystem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WalletCounterTest {
    @Test
    void lastCounterIsUsableButCannotWrapToZero() {
        // Unit test only. Seed the wallet just below the limit, without a test APDU.
        var sim = new CardSimulator(new SimulatorRuntime());
        try {
            var wallet = new Wallet();
            var hex = HexFormat.of();
            short zero = 0;
            short amountOffset = 4;
            JCSystem.beginTransaction();
            wallet.commitPrepared(hex.parseHex("FFFFFFFE"), zero);
            JCSystem.commitTransaction();
            byte[] last = hex.parseHex("FFFFFFFF00000001");
            wallet.prepare(true, last, zero, amountOffset);
            JCSystem.beginTransaction();
            wallet.commitPrepared(last, zero);
            JCSystem.commitTransaction();
            byte[] wrapped = hex.parseHex("0000000000000001");
            var error = assertThrows(ISOException.class,
                    () -> wallet.prepare(true, wrapped, zero, amountOffset));
            assertEquals(0x6985, error.getReason() & 0xffff);
            byte[] state = new byte[8];
            wallet.read(state, zero);
            assertArrayEquals(hex.parseHex("00000001FFFFFFFF"), state);
            System.out.printf("[P2] Counter unit | FFFFFFFE -> FFFFFFFF OK | wrap SW=%04X | balance=1%n",
                    error.getReason() & 0xffff);
        } finally {
            sim.reset();
        }
    }
}
