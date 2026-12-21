package it.unina.picus.identity.infrastructure;

import it.unina.picus.identity.domain.PasswordResetToken;
import it.unina.picus.identity.domain.PasswordResetTokenRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JpaPasswordResetTokenRepository implements PasswordResetTokenRepository {

    private final SpringDataPasswordResetTokenRepository springData;

    public JpaPasswordResetTokenRepository(SpringDataPasswordResetTokenRepository springData) {
        this.springData = springData;
    }

    @Override
    public Optional<PasswordResetToken> findByTokenHash(String tokenHash) {
        return springData.findByTokenHash(tokenHash).map(JpaPasswordResetTokenRepository::toDomain);
    }

    @Override
    public void invalidateUnusedTokensForUser(UUID userId, Instant usedAt) {
        springData.markAllUnusedAsUsed(userId, usedAt);
    }

    @Override
    public void deleteByUserId(UUID userId) {
        springData.deleteByUserId(userId);
    }

    @Override
    public void save(PasswordResetToken token) {
        springData.save(new PasswordResetTokenEntity(
                token.getId(),
                token.getUserId(),
                token.getTokenHash(),
                token.getExpiresAt(),
                token.getUsedAt(),
                token.getCreatedAt()
        ));
    }

    private static PasswordResetToken toDomain(PasswordResetTokenEntity entity) {
        return new PasswordResetToken(
                entity.getId(),
                entity.getUserId(),
                entity.getTokenHash(),
                entity.getExpiresAt(),
                entity.getUsedAt(),
                entity.getCreatedAt()
        );
    }
}
