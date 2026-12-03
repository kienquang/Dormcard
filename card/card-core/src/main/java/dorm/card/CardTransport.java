package dorm.card;

import javax.smartcardio.CardException;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;

/** Opens one connection to the card at the given endpoint. */
public interface CardTransport {
    Connection open(String endpoint) throws CardException;

    /** The same key must identify every connection to the same physical endpoint. */
    default Object sessionKey(String endpoint) {
        return endpoint;
    }

    interface Connection extends AutoCloseable {
        ResponseAPDU transmit(CommandAPDU command) throws CardException;

        @Override
        void close() throws CardException;
    }
}
