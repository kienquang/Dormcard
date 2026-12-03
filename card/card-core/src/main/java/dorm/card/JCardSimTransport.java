package dorm.card;

import com.licel.jcardsim.smartcardio.CardSimulator;
import java.util.Objects;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;

/** Uses a simulator on which the Dormcard applet is already installed. */
public final class JCardSimTransport implements CardTransport {
    private final CardSimulator simulator;

    public JCardSimTransport(CardSimulator simulator) {
        this.simulator = Objects.requireNonNull(simulator);
    }

    @Override
    public Object sessionKey(String endpoint) {
        return simulator;
    }

    @Override
    public Connection open(String endpoint) {
        return new Connection() {
            @Override
            public ResponseAPDU transmit(CommandAPDU command) {
                return simulator.transmitCommand(command);
            }

            @Override
            public void close() {
                simulator.reset();
            }
        };
    }
}
