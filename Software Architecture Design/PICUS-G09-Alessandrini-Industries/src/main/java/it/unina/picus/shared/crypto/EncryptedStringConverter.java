package it.unina.picus.shared.crypto;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * JPA converter that encrypts a column before it reaches the database (ADR-027).
 * Spring Boot lets Hibernate create it as a Spring bean, so the key is injected.
 * The encryptor is looked up on first use: the {@code @DataJpaTest} slices of the other modules
 * load every entity but not {@link DataEncryptor}, and never read or write a report.
 */
@Component
@Converter
public class EncryptedStringConverter implements AttributeConverter<String, String> {

    private final ObjectProvider<DataEncryptor> encryptor;

    public EncryptedStringConverter(ObjectProvider<DataEncryptor> encryptor) {
        this.encryptor = encryptor;
    }

    @Override
    public String convertToDatabaseColumn(String attribute) {
        return encryptor.getObject().encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        return encryptor.getObject().decrypt(dbData);
    }
}
