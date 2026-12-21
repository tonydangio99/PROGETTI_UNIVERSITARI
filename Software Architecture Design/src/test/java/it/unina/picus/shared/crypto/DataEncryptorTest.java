package it.unina.picus.shared.crypto;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DataEncryptorTest {

    private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void sameValueGivesDifferentCiphertextsAndDecryptsBack() {
        DataEncryptor encryptor = new DataEncryptor(KEY, false);

        String a = encryptor.encrypt("RSSMRA80A01F839W");
        String b = encryptor.encrypt("RSSMRA80A01F839W");

        assertThat(a).startsWith("v1:").isNotEqualTo(b).doesNotContain("RSSMRA");
        assertThat(encryptor.decrypt(a)).isEqualTo("RSSMRA80A01F839W");
    }

    @Test
    void alteredCiphertextIsRejected() {
        DataEncryptor encryptor = new DataEncryptor(KEY, false);
        byte[] bytes = Base64.getDecoder().decode(encryptor.encrypt("Mario").substring(3));
        bytes[bytes.length - 1] ^= 1;

        assertThatThrownBy(() -> encryptor.decrypt("v1:" + Base64.getEncoder().encodeToString(bytes)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void missingOrShortKeyStopsTheStartup() {
        assertThatThrownBy(() -> new DataEncryptor("", false)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new DataEncryptor(Base64.getEncoder().encodeToString(new byte[16]), false))
                .isInstanceOf(IllegalStateException.class);
    }
}
