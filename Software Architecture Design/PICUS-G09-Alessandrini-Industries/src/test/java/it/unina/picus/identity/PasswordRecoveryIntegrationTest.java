package it.unina.picus.identity;

import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.application.IdentityService;
import it.unina.picus.identity.domain.PasswordResetToken;
import it.unina.picus.identity.domain.PasswordResetTokenRepository;
import it.unina.picus.identity.domain.UserAccount;
import it.unina.picus.identity.domain.UserAccountRepository;
import it.unina.picus.mail.api.MailService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PasswordRecoveryIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IdentityService identityService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private PasswordResetTokenRepository tokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private MailService mailService;

    @Test
    void loginPageLinksToForgotPassword() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/forgot-password\"")));
    }

    @Test
    void unknownEmailProducesNeutralResponseWithoutSendingMail() throws Exception {
        mockMvc.perform(post("/forgot-password")
                        .with(csrf())
                        .param("email", "inesistente-" + UUID.randomUUID() + "@picus.it"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forgot-password?sent"));

        verifyNoInteractions(mailService);
    }

    @Test
    void fullRecoveryFlowResetsPasswordUnlocksAccountAndInvalidatesToken() throws Exception {
        String email = "recover-" + UUID.randomUUID() + "@picus.it";
        UUID userId = identityService.registerUser(email, "VecchiaPass!2026", Role.OPT);

        // Simula account bloccato per 5 tentativi falliti e con mustChangePassword=true
        UserAccount initial = userAccountRepository.findById(userId).orElseThrow();
        userAccountRepository.save(new UserAccount(
                initial.getId(),
                initial.getEmail(),
                initial.getPasswordHash(),
                initial.getRole(),
                true,
                5,
                Instant.now().plus(Duration.ofMinutes(15)),
                true,
                Instant.now().plus(Duration.ofHours(24))
        ));

        // 1. Prima richiesta: genera token e invia email
        mockMvc.perform(post("/forgot-password")
                        .with(csrf())
                        .param("email", email.toUpperCase()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forgot-password?sent"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> modelCaptor = ArgumentCaptor.forClass(Map.class);
        // L'email parte in modo asincrono (@Async): si attende l'invio invece di verificare subito
        verify(mailService, timeout(5000).times(1)).send(eq(email), eq("password-reset"), modelCaptor.capture());
        String firstResetUrl = (String) modelCaptor.getValue().get("resetUrl");
        String firstRawToken = firstResetUrl.substring("/reset-password?token=".length());

        // 2. Seconda richiesta: invalida il primo token e ne emette uno nuovo
        mockMvc.perform(post("/forgot-password")
                        .with(csrf())
                        .param("email", email))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forgot-password?sent"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> secondModelCaptor = ArgumentCaptor.forClass(Map.class);
        verify(mailService, timeout(5000).times(2)).send(eq(email), eq("password-reset"), secondModelCaptor.capture());
        String secondResetUrl = (String) secondModelCaptor.getValue().get("resetUrl");
        String secondRawToken = secondResetUrl.substring("/reset-password?token=".length());
        assertThat(secondRawToken).isNotEqualTo(firstRawToken);

        // Il primo token non è più utilizzabile
        mockMvc.perform(get("/reset-password").param("token", firstRawToken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("RICHIEDI UN NUOVO LINK")));

        // Il secondo token è utilizzabile
        mockMvc.perform(get("/reset-password").param("token", secondRawToken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("NUOVA PASSWORD")));

        // 3. Password debole rifiutata con errori espliciti
        mockMvc.perform(post("/reset-password")
                        .with(csrf())
                        .param("token", secondRawToken)
                        .param("newPassword", "debole")
                        .param("confirmPassword", "diversa"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("almeno 12 caratteri")))
                .andExpect(content().string(containsString("non coincide")));

        // 4. Reset valido: aggiorna password, sblocca account e azzera mustChangePassword
        mockMvc.perform(post("/reset-password")
                        .with(csrf())
                        .param("token", secondRawToken)
                        .param("newPassword", "NuovaSicura!2026")
                        .param("confirmPassword", "NuovaSicura!2026"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?reset"));

        UserAccount updated = userAccountRepository.findById(userId).orElseThrow();
        assertThat(passwordEncoder.matches("NuovaSicura!2026", updated.getPasswordHash())).isTrue();
        assertThat(updated.getFailedAttempts()).isZero();
        assertThat(updated.getLockedUntil()).isNull();
        assertThat(updated.isMustChangePassword()).isFalse();

        // 5. Token monouso: un secondo tentativo viene rifiutato
        mockMvc.perform(post("/reset-password")
                        .with(csrf())
                        .param("token", secondRawToken)
                        .param("newPassword", "AltraPass!2026")
                        .param("confirmPassword", "AltraPass!2026"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("RICHIEDI UN NUOVO LINK")));
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        String email = "expired-" + UUID.randomUUID() + "@picus.it";
        UUID userId = identityService.registerUser(email, "Password!2026", Role.OPERATORE);
        String rawToken = "expired-token-" + UUID.randomUUID();
        String hash = java.util.HexFormat.of().formatHex(
                java.security.MessageDigest.getInstance("SHA-256")
                        .digest(rawToken.getBytes(java.nio.charset.StandardCharsets.UTF_8))
        );
        tokenRepository.save(new PasswordResetToken(
                UUID.randomUUID(),
                userId,
                hash,
                Instant.now().minus(Duration.ofMinutes(1)),
                null,
                Instant.now().minus(Duration.ofMinutes(31))
        ));

        mockMvc.perform(get("/reset-password").param("token", rawToken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("RICHIEDI UN NUOVO LINK")));
    }
}
