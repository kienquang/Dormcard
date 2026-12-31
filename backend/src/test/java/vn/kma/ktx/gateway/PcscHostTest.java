package vn.kma.ktx.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.web.ApiException;

/** jCardSim dong vai the dang nam trong dau doc, nen khong can dau doc that. */
class PcscHostTest {
    private static final String READER = "Test Reader";
    private static final byte[] CARD_ID = {1, 2, 3, 4, 5, 6, 7, 8};
    private static final byte[] KEY = new byte[16];

    @Test
    void should_accept_a_blank_card_for_issuing() {
        PcscHost host = host(READER + " 0");

        host.requireBlankCard();

        assertThat(host.holds(CARD_ID)).isFalse();
    }

    @Test
    void should_recognise_the_card_after_it_is_personalized() throws Exception {
        PcscHost host = host(READER + " 0");

        host.personalize(CARD_ID, "123456", issuer(), KEY, KEY);

        assertThat(host.holds(CARD_ID)).isTrue();
        assertThat(host.holds(new byte[8])).isFalse();
    }

    @Test
    void should_refuse_to_issue_onto_a_used_card() throws Exception {
        PcscHost host = host(READER + " 0");
        host.personalize(CARD_ID, "123456", issuer(), KEY, KEY);

        assertThatThrownBy(host::requireBlankCard).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.code()).isEqualTo("READER_CARD_NOT_BLANK"));
    }

    @Test
    void should_reach_an_already_issued_card_without_personalizing_again() throws Exception {
        PcscHost host = host(READER + " 0");
        host.personalize(CARD_ID, "123456", issuer(), KEY, KEY);

        SimulatedCard attached = host.attach(CARD_ID, "123456", KEY);

        assertThat(attached.status().pinTries()).isEqualTo(3);
        assertThat(attached.publicKeyModulus()).hasSize(256);
    }

    @Test
    void should_report_not_ready_when_the_reader_is_missing() {
        PcscHost host = host("Another reader");

        assertThat(host.holds(CARD_ID)).isFalse();
        assertThatThrownBy(host::requireBlankCard).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.code()).isEqualTo("READER_NOT_READY"));
    }

    private static PcscHost host(String installedReader) {
        return new PcscHost(READER, new TestReader(), () -> List.of(installedReader));
    }

    private static RSAPublicKey issuer() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return (RSAPublicKey) generator.generateKeyPair().getPublic();
    }
}
