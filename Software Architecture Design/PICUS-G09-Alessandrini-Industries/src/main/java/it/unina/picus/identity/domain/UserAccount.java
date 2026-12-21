package it.unina.picus.identity.domain;

import it.unina.picus.identity.api.Role;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Access data of a user (ADR-005, ADR-023). There is no organization id: for OPT and Operatori
 * this id is also the id of their Recipient in the organizations module.
 */
public class UserAccount {
    public static final int MAX_FAILED_ATTEMPTS = 5;
    public static final int LOCK_DURATION_MINUTES = 15;
    public static final Duration TEMPORARY_PASSWORD_TTL = Duration.ofHours(72);

    private final UUID id;
    private final String email;
    private final String passwordHash;
    private final Role role;
    private final boolean active;
    private int failedAttempts;
    private Instant lockedUntil;
    private final boolean mustChangePassword;
    private final Instant temporaryPasswordExpiresAt;
    private final UUID avatarFileId;

    public UserAccount(UUID id, String email, String passwordHash,
                       Role role, boolean active) {
        this(id, email, passwordHash, role, active, 0, null, false, null, null);
    }

    public UserAccount(UUID id, String email, String passwordHash,
                       Role role, boolean active,
                       int failedAttempts, Instant lockedUntil) {
        this(id, email, passwordHash, role, active, failedAttempts, lockedUntil, false, null, null);
    }

    public UserAccount(UUID id, String email, String passwordHash,
                       Role role, boolean active,
                       int failedAttempts, Instant lockedUntil,
                       boolean mustChangePassword, Instant temporaryPasswordExpiresAt) {
        this(id, email, passwordHash, role, active, failedAttempts, lockedUntil,
                mustChangePassword, temporaryPasswordExpiresAt, null);
    }

    public UserAccount(UUID id, String email, String passwordHash,
                       Role role, boolean active,
                       int failedAttempts, Instant lockedUntil,
                       boolean mustChangePassword, Instant temporaryPasswordExpiresAt,
                       UUID avatarFileId) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.active = active;
        this.failedAttempts = failedAttempts;
        this.lockedUntil = lockedUntil;
        this.mustChangePassword = mustChangePassword;
        this.temporaryPasswordExpiresAt = temporaryPasswordExpiresAt;
        this.avatarFileId = avatarFileId;
    }

    public UserAccount withAvatarFileId(UUID newAvatarFileId) {
        return new UserAccount(
                id,
                email,
                passwordHash,
                role,
                active,
                failedAttempts,
                lockedUntil,
                mustChangePassword,
                temporaryPasswordExpiresAt,
                newAvatarFileId
        );
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    public boolean isTemporaryPasswordExpired(Instant now) {
        return mustChangePassword
                && temporaryPasswordExpiresAt != null
                && !now.isBefore(temporaryPasswordExpiresAt);
    }

    public void registerFailedAttempt(Instant now) {
        if (lockedUntil != null && !now.isBefore(lockedUntil)) {
            this.failedAttempts = 0;
            this.lockedUntil = null;
        }
        this.failedAttempts++;
        if (this.failedAttempts >= MAX_FAILED_ATTEMPTS) {
            this.lockedUntil = now.plus(Duration.ofMinutes(LOCK_DURATION_MINUTES));
        }
    }

    public void resetFailedAttempts() {
        this.failedAttempts = 0;
        this.lockedUntil = null;
    }

    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public boolean isActive() { return active; }
    public int getFailedAttempts() { return failedAttempts; }
    public Instant getLockedUntil() { return lockedUntil; }
    public boolean isMustChangePassword() { return mustChangePassword; }
    public Instant getTemporaryPasswordExpiresAt() { return temporaryPasswordExpiresAt; }
    public UUID getAvatarFileId() { return avatarFileId; }
}
