package it.unina.picus.identity.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PasswordResetTokenRepository {
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);
    void invalidateUnusedTokensForUser(UUID userId, Instant usedAt);
    void deleteByUserId(UUID userId);
    void save(PasswordResetToken token);
}
