package vn.kma.ktx.gateway;

/** The tra ve status word khac 9000. */
public class CardException extends RuntimeException {
    private final int statusWord;

    public CardException(int statusWord) {
        super(String.format("Thẻ trả SW %04X", statusWord));
        this.statusWord = statusWord;
    }

    public int statusWord() {
        return statusWord;
    }
}
