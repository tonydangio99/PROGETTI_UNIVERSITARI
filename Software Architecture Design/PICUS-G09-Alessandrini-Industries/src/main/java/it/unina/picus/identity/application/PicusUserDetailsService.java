package it.unina.picus.identity.application;

import it.unina.picus.identity.domain.UserAccount;
import it.unina.picus.identity.domain.UserAccountRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class PicusUserDetailsService implements UserDetailsService {

    private final UserAccountRepository userAccountRepository;

    public PicusUserDetailsService(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        UserAccount user = userAccountRepository.findByEmail(username.toLowerCase().trim())
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new UsernameNotFoundException("Utente non trovato: " + username));

        Instant now = Instant.now();
        boolean locked = user.isLocked(now);
        boolean credentialsExpired = user.isTemporaryPasswordExpired(now);

        return User.withUsername(user.getEmail())
                .password(user.getPasswordHash())
                .authorities("ROLE_" + user.getRole().name())
                .accountLocked(locked)
                .credentialsExpired(credentialsExpired)
                .disabled(!user.isActive())
                .build();
    }
}
