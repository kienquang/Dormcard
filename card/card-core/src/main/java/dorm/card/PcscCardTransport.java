package dorm.card;

import java.util.List;
import javax.smartcardio.Card;
import javax.smartcardio.CardException;
import javax.smartcardio.CardTerminal;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;
import javax.smartcardio.TerminalFactory;

/** Connects to a named PC/SC reader through the JDK's Smart Card I/O API. */
public final class PcscCardTransport implements CardTransport {
    public List<String> readers() throws CardException {
        return TerminalFactory.getDefault().terminals().list().stream().map(CardTerminal::getName).toList();
    }

    @Override
    public Connection open(String endpoint) throws CardException {
        CardTerminal terminal = TerminalFactory.getDefault().terminals().getTerminal(endpoint);
        if (terminal == null) {
            throw new CardException("PC/SC reader not found: " + endpoint);
        }
        Card card = terminal.connect("*");
        try {
            card.beginExclusive();
        } catch (CardException | RuntimeException e) {
            disconnectAfterFailure(card, e);
            throw e;
        }
        return new Connection() {
            @Override
            public ResponseAPDU transmit(CommandAPDU command) throws CardException {
                return card.getBasicChannel().transmit(command);
            }

            @Override
            public void close() throws CardException {
                try {
                    card.endExclusive();
                } catch (CardException | RuntimeException e) {
                    disconnectAfterFailure(card, e);
                    throw e;
                }
                card.disconnect(false);
            }
        };
    }

    private static void disconnectAfterFailure(Card card, Exception failure) {
        try {
            card.disconnect(false);
        } catch (CardException | RuntimeException closeError) {
            failure.addSuppressed(closeError);
        }
    }
}
