package vn.kma.ktx.crypto;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Khoa cua don vi phat hanh (ktx.keys.*), chi khai bao trong application-local.yml hoac bien moi truong. Thieu thi ung
 * dung van chay, rieng cac API can khoa tra 503.
 */
@ConfigurationProperties("ktx.keys")
public record KeyProperties(String issuerPrivateKey, String adminMaster, String terminalMaster) {

    @Override
    public String toString() {
        return "KeyProperties[an]";
    }
}
