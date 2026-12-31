package vn.kma.ktx.gateway;

import com.licel.jcardsim.smartcardio.CardSimulator;
import com.licel.jcardsim.utils.AIDUtil;
import dorm.DormApplet;
import dorm.card.CardTransport;
import dorm.card.JCardSimTransport;
import java.util.List;
import javax.smartcardio.CardException;

/** Dau doc cho kiem thu: mot khe, the trong khe la chip jCardSim va doi duoc. */
public final class TestReader implements CardTransport {
    private static final String NAME = "Test Reader";

    private CardTransport card;

    public TestReader() {
        insertBlankCard();
    }

    public void insertBlankCard() {
        CardSimulator simulator = new CardSimulator();
        byte[] parameters = {0, 0, 0};
        simulator.installApplet(AIDUtil.create("998877665500"), DormApplet.class, parameters, (short) 0,
                (byte) parameters.length);
        card = new JCardSimTransport(simulator);
    }

    public PcscHost host() {
        return new PcscHost(NAME, this, () -> List.of(NAME + " 0"));
    }

    @Override
    public Connection open(String endpoint) throws CardException {
        return card.open(endpoint);
    }
}
