package it.unina.picus.shared.crypto;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM encryption of single fields (ADR-027). The key ({@code PICUS_DATA_KEY}, 32 bytes in Base64)
 * comes from the environment and never from the code or the database.
 * <p>
 * Stored format: {@code v1:<Base64(iv || ciphertext+tag)>}. A random IV per value makes equal values
 * produce different ciphertexts; the GCM tag stops the read if the bytes in the database were altered.
 * <p>
 * Without a key the application refuses to start, unless {@code picus.data-key-ephemeral-allowed} is true
 * (default profile and dev, with the in-memory H2 database lost at every restart anyway): then a random
 * key is generated for this run only.
 */
@Component
public class DataEncryptor {

    private static final Logger log = LoggerFactory.getLogger(DataEncryptor.class);
    private static final String PREFIX = "v1:";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    public DataEncryptor(@Value("${picus.data-key:}") String base64Key,
                         @Value("${picus.data-key-ephemeral-allowed:false}") boolean ephemeralAllowed) {
        this.key = base64Key == null || base64Key.isBlank()
                ? ephemeralKey(ephemeralAllowed)
                : parseKey(base64Key.trim());
    }

    private static SecretKey ephemeralKey(boolean allowed) {
        if (!allowed) {
            throw new IllegalStateException("PICUS_DATA_KEY mancante: impossibile avviare senza la chiave di cifratura (ADR-027)");
        }
        log.warn("PICUS_DATA_KEY non impostata: uso una chiave temporanea, valida solo per questa esecuzione (ADR-027)");
        try {
            KeyGenerator generator = KeyGenerator.getInstance("AES");
            generator.init(256);
            return generator.generateKey();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static SecretKey parseKey(String base64Key) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(base64Key);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("PICUS_DATA_KEY non è in Base64 (ADR-027)");
        }
        if (bytes.length != 32) {
            throw new IllegalStateException("PICUS_DATA_KEY deve essere di 256 bit (32 byte), ricevuti " + bytes.length);
        }
        return new SecretKeySpec(bytes, "AES");
    }

    public String encrypt(String plain) {
        if (plain == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
            return PREFIX + Base64.getEncoder().encodeToString(out);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cifratura non riuscita", e);
        }
    }

    public String decrypt(String stored) {
        if (stored == null) {
            return null;
        }
        if (!stored.startsWith(PREFIX)) {
            throw new IllegalStateException("Valore cifrato con versione di chiave sconosciuta");
        }
        try {
            byte[] in = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, in, 0, IV_BYTES));
            byte[] plain = cipher.doFinal(in, IV_BYTES, in.length - IV_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            // Wrong key or bytes altered in the database: never return a guessed value.
            throw new IllegalStateException("Decifratura non riuscita: chiave errata o dato manomesso", e);
        }
    }
}
