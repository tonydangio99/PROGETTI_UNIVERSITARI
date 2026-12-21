package it.unina.picus.identity.infrastructure;

import it.unina.picus.identity.api.Role;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "picus_users")
public class UserAccountEntity {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(nullable = false)
    private boolean active;

    @Column(nullable = false)
    private int failedAttempts;

    private Instant lockedUntil;

    @Column(nullable = false)
    private boolean mustChangePassword;

    private Instant temporaryPasswordExpiresAt;

    @Column(name = "avatar_file_id")
    private UUID avatarFileId;

    protected UserAccountEntity() {}

    public UserAccountEntity(UUID id, String email, String passwordHash,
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
