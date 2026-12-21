package it.unina.picus.identity.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Token monouso a scadenza breve (30 minuti) per il recupero password dimenticata (ADR-023).
 * Memorizza solo l'hash SHA-256 del token grezzo.
 */
public class PasswordResetToken {

    public static final Duration TOKEN_TTL = Duration.ofMinutes(30);

    private final UUID id;
    private final UUID userId;
    private final String tokenHash;
    private final Instant expiresAt;
    private final Instant usedAt;
    private final Instant createdAt;

    public PasswordResetToken(UUID id,
                              UUID userId,
                              String tokenHash,
                              Instant expiresAt,
                              Instant usedAt,
                              Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.userId = Objects.requireNonNull(userId, "userId is required");
        this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash is required");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt is required");
        this.usedAt = usedAt;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
    }

    public static PasswordResetToken issue(UUID userId, String tokenHash, Instant now) {
        Objects.requireNonNull(now, "now is required");
        return new PasswordResetToken(
                UUID.randomUUID(),
                userId,
                tokenHash,
                now.plus(TOKEN_TTL),
                null,
                now
        );
    }

    public boolean isUsed() {
        return usedAt != null;
    }

    public boolean isExpired(Instant now) {
        Objects.requireNonNull(now, "now is required");
        return !now.isBefore(expiresAt);
    }

    public boolean isUsable(Instant now) {
        return !isUsed() && !isExpired(now);
    }

    public PasswordResetToken markUsed(Instant now) {
        Objects.requireNonNull(now, "now is required");
        return new PasswordResetToken(id, userId, tokenHash, expiresAt, now, createdAt);
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getTokenHash() { return tokenHash; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getUsedAt() { return usedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
