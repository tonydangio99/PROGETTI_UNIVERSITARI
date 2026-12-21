package it.unina.picus.identity.domain;

import java.util.Optional;
import java.util.UUID;

public interface UserAccountRepository {
    Optional<UserAccount> findById(UUID id);
    Optional<UserAccount> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByEmailAndIdNot(String email, UUID excludingId);
    void save(UserAccount user);
    void deleteById(UUID id);
}
