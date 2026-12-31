package vn.kma.ktx.gateway;

import dorm.card.CardCommandException;
import dorm.card.CardGateway;
import dorm.card.CardTransport;
import dorm.card.PcscCardTransport;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import vn.kma.ktx.web.ApiException;

/**
 * The nam trong dau doc PC/SC (dau doc that, hoac dau doc ao cua bo gia lap Java Card). Dau doc chi chua mot the moi
 * luc; du lieu nam tren the nen may chu chi can doc ma the de biet dang la the nao.
 */
@Component
@ConditionalOnProperty(name = "ktx.simulator.enabled", havingValue = "true")
public class PcscHost {
    private static final Logger LOG = LoggerFactory.getLogger(PcscHost.class);
    private static final int STATE_BLANK = 0;
    private static final int STATE_TERMINATED = 3;

    /** Tach rieng de kiem thu khong can dau doc. */
    interface Readers {
        List<String> names() throws javax.smartcardio.CardException;
    }

    private final CardTransport transport;
    private final Readers readers;
    private final String readerPrefix;

    @Autowired
    public PcscHost(@Value("${ktx.simulator.pcsc-reader:Oracle Java Card PCSC Reader}") String readerPrefix) {
        this(readerPrefix, new PcscCardTransport());
    }

    private PcscHost(String readerPrefix, PcscCardTransport pcsc) {
        this(readerPrefix, pcsc, pcsc::readers);
    }

    PcscHost(String readerPrefix, CardTransport transport, Readers readers) {
        this.readerPrefix = readerPrefix;
        this.transport = transport;
        this.readers = readers;
        LOG.info("The lam viec qua dau doc PC/SC co ten bat dau bang: {}", readerPrefix);
    }

    /** Nem ApiException neu chua the phat hanh (khong co the, hoac the khong con trang). */
    public void requireBlankCard() {
        CardGateway.CardStatus status;
        try {
            status = status();
        } catch (CardUnreachableException e) {
            LOG.warn("Khong doc duoc the trong dau doc: {}", e.getMessage());
            throw conflict("READER_NOT_READY", e.getMessage());
        }
        if (status.state() == STATE_TERMINATED) {
            throw conflict("READER_CARD_NOT_BLANK",
                    "Thẻ trong đầu đọc là thẻ đã hủy, không dùng lại được. Hãy đổi sang thẻ trắng");
        }
        if (status.state() != STATE_BLANK) {
            throw conflict("READER_CARD_NOT_BLANK",
                    "Thẻ trong đầu đọc đã được phát hành. Hãy đổi sang thẻ trắng rồi phát hành lại");
        }
    }

    public SimulatedCard personalize(byte[] cardId, String pin, RSAPublicKey issuer, byte[] adminKey,
            byte[] terminalMaster) {
        return SimulatedCard.personalizeOn(transport, reader(), cardId, pin, issuer, adminKey, terminalMaster);
    }

    /** The da phat hanh tu truoc. Chua gui lenh nao xuong the. */
    public SimulatedCard attach(byte[] cardId, String pin, byte[] adminKey) {
        // Ten dau doc co the chua co luc khoi dong; lay lai moi lan gui lenh.
        return SimulatedCard.attach(new CardTransport() {
            @Override
            public Object sessionKey(String endpoint) {
                return transport.sessionKey(endpoint);
            }

            @Override
            public Connection open(String endpoint) throws javax.smartcardio.CardException {
                return transport.open(reader());
            }
        }, readerPrefix, cardId, pin, adminKey);
    }

    /** The mang ma nay co dang nam trong dau doc khong. */
    public boolean holds(byte[] cardId) {
        try {
            CardGateway.CardStatus status = status();
            return status.state() != STATE_BLANK && Arrays.equals(status.cardId(), cardId);
        } catch (CardUnreachableException e) {
            LOG.debug("Dau doc chua san sang: {}", e.getMessage());
            return false;
        }
    }

    public String absentMessage() {
        return "Thẻ này không nằm trong đầu đọc. Hãy đặt đúng thẻ vào đầu đọc rồi thử lại";
    }

    public String description() {
        return "Đầu đọc PC/SC: " + readerPrefix;
    }

    private String reader() {
        try {
            return readers.names().stream().filter(name -> name.startsWith(readerPrefix)).findFirst()
                    .orElseThrow(() -> new CardUnreachableException("Không tìm thấy đầu đọc " + readerPrefix, null));
        } catch (javax.smartcardio.CardException e) {
            throw new CardUnreachableException("Không tìm thấy đầu đọc " + readerPrefix, e);
        }
    }

    private CardGateway.CardStatus status() {
        String reader = reader();
        try {
            return new CardGateway(transport).withSession(reader, CardGateway.Session::status);
        } catch (CardCommandException e) {
            throw new CardUnreachableException("Thẻ trong đầu đọc chưa cài applet DormCard", e);
        } catch (javax.smartcardio.CardException e) {
            throw new CardUnreachableException("Đầu đọc chưa có thẻ. Hãy bật thẻ rồi đợi vài giây cho Windows nhận", e);
        }
    }

    private static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
