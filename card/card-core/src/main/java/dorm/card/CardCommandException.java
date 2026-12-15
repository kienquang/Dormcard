package dorm.card;

import javax.smartcardio.CardException;

public final class CardCommandException extends CardException {
    private static final long serialVersionUID = 1L;
    private final int statusWord;

    public CardCommandException(int instruction, int statusWord) {
        super("Card command %02X returned %04X".formatted(instruction, statusWord));
        this.statusWord = statusWord;
    }

    public int statusWord() {
        return statusWord;
    }
}
