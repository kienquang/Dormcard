package dorm.card;

import java.util.HexFormat;
import javax.smartcardio.CommandAPDU;

/** Builders for the ISO SELECT command and the applet's short APDUs. */
public final class ApduBuilder {
    public static final int CLA = 0xB0;
    private static final byte[] AID = HexFormat.of().parseHex("998877665500");

    private ApduBuilder() { }

    public static byte[] aid() {
        return AID.clone();
    }

    public static CommandAPDU select() {
        return new CommandAPDU(0, 0xA4, 0x04, 0, AID);
    }

    public static CommandAPDU command(int ins, int p1, int p2, byte[] data, int expectedLength) {
        if (data.length > 255 || expectedLength < 0 || expectedLength > 256) {
            throw new IllegalArgumentException("Dormcard uses short APDUs only");
        }
        return new CommandAPDU(CLA, Protocol.u8(ins), Protocol.u8(p1), Protocol.u8(p2), data, expectedLength);
    }
}
