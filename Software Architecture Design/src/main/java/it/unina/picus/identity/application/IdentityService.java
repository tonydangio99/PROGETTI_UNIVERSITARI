package it.unina.picus.identity.application;

import it.unina.picus.identity.api.IdentityQueryService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.api.UserView;
import it.unina.picus.identity.domain.UserAccount;
import it.unina.picus.identity.domain.UserAccountRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class IdentityService implements IdentityQueryService {

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;

    public IdentityService(UserAccountRepository userAccountRepository, PasswordEncoder passwordEncoder) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Creates an account with a new id. For OPT and Operatori the Recipient in organizations must get
     * the same id (ADR-005): the account creation of US#2 will have to do both in one place.
     */
    @Transactional
    public UUID registerUser(String email, String rawPassword, Role role) {
        if (userAccountRepository.findByEmail(email.toLowerCase().trim()).isPresent()) {
            throw new IllegalArgumentException("Email già registrata: " + email);
        }
        UUID id = UUID.randomUUID();
        UserAccount user = new UserAccount(
                id,
                email.toLowerCase().trim(),
                passwordEncoder.encode(rawPassword),
                role,
                true
        );
        userAccountRepository.save(user);
        return id;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserView> findById(UUID userId) {
        return userAccountRepository.findById(userId).map(this::toView);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserView> findByEmail(String email) {
        return userAccountRepository.findByEmail(email.toLowerCase().trim()).map(this::toView);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasAvatar(UUID userId) {
        if (userId == null) {
            return false;
        }
        return userAccountRepository.findById(userId)
                .map(u -> u.getAvatarFileId() != null)
                .orElse(false);
    }

    private UserView toView(UserAccount u) {
        return new UserView(
                u.getId(),
                u.getEmail(),
                u.getRole().name(),
                u.getRole().getLabel()
        );
    }
}
