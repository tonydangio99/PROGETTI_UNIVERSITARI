package it.unina.picus.identity.infrastructure;

import it.unina.picus.identity.domain.UserAccount;
import it.unina.picus.identity.domain.UserAccountRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class JpaUserAccountRepository implements UserAccountRepository {

    private final SpringDataUserAccountRepository springRepo;

    public JpaUserAccountRepository(SpringDataUserAccountRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public Optional<UserAccount> findById(UUID id) {
        return springRepo.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<UserAccount> findByEmail(String email) {
        return springRepo.findByEmail(email).map(this::toDomain);
    }

    @Override
    public boolean existsByEmail(String email) {
        return springRepo.existsByEmail(email);
    }

    @Override
    public boolean existsByEmailAndIdNot(String email, UUID excludingId) {
        return springRepo.existsByEmailAndIdNot(email, excludingId);
    }

    @Override
    public void save(UserAccount user) {
        springRepo.save(new UserAccountEntity(
                user.getId(),
                user.getEmail(),
                user.getPasswordHash(),
                user.getRole(),
                user.isActive(),
                user.getFailedAttempts(),
                user.getLockedUntil(),
                user.isMustChangePassword(),
                user.getTemporaryPasswordExpiresAt(),
                user.getAvatarFileId()
        ));
    }

    @Override
    public void deleteById(UUID id) {
        springRepo.deleteById(id);
    }

    private UserAccount toDomain(UserAccountEntity e) {
        return new UserAccount(
                e.getId(),
                e.getEmail(),
                e.getPasswordHash(),
                e.getRole(),
                e.isActive(),
                e.getFailedAttempts(),
                e.getLockedUntil(),
                e.isMustChangePassword(),
                e.getTemporaryPasswordExpiresAt(),
                e.getAvatarFileId()
        );
    }
}
