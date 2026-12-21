package it.unina.picus.organizations.application;

import it.unina.picus.identity.api.AccountProvisioningService;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.Role;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.api.RecipientType;
import it.unina.picus.organizations.domain.CodiceFiscaleCalculator;
import it.unina.picus.organizations.domain.Iban;
import it.unina.picus.organizations.domain.MunicipalityRepository;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import it.unina.picus.organizations.domain.TaxCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Caso d'uso di provisioning e gestione account in organizations.application (ADR-022).
 * Orchestra nella stessa transazione la scrittura di Recipient e UserAccount tramite
 * identity.api.AccountProvisioningService.
 */
@Service
public class AccountAdministrationService {

    private static final Logger log = LoggerFactory.getLogger(AccountAdministrationService.class);
    private static final String DEFAULT_CITY = "Non specificato";

    private final RecipientRepository recipientRepository;
    private final MunicipalityRepository municipalityRepository;
    private final AccountProvisioningService accountProvisioningService;
    private final CodiceFiscaleCalculator codiceFiscaleCalculator;
    private final CurrentUserProvider currentUserProvider;

    public AccountAdministrationService(RecipientRepository recipientRepository,
                                        MunicipalityRepository municipalityRepository,
                                        AccountProvisioningService accountProvisioningService,
                                        CodiceFiscaleCalculator codiceFiscaleCalculator,
                                        CurrentUserProvider currentUserProvider) {
        this.recipientRepository = recipientRepository;
        this.municipalityRepository = municipalityRepository;
        this.accountProvisioningService = accountProvisioningService;
        this.codiceFiscaleCalculator = codiceFiscaleCalculator;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional
    public UUID createAccount(CreateAccountCommand cmd) {
        if (cmd == null || cmd.role() == null || cmd.role() == Role.BANCO) {
            throw new IllegalArgumentException("Selezionare un ruolo valido (OPT oppure Operatore)");
        }
        String normalizedEmail = normalizeEmail(cmd.email());

        if (accountProvisioningService.isEmailTaken(normalizedEmail, null)) {
            throw new DuplicateEmailException("Email già presente");
        }

        UUID newId = UUID.randomUUID();
        Recipient recipient = buildNewRecipient(newId, normalizedEmail, cmd);
        assertTaxCodeNotTaken(recipient.getTaxCode(), null, recipient.getType());

        try {
            recipientRepository.save(recipient);
            accountProvisioningService.createAccount(newId, normalizedEmail, cmd.role());
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateEmailException("Email già presente");
        }

        log.info("AUDIT | event=ACCOUNT_CREATED | accountId={} | role={} | actor={}",
                newId, cmd.role(), resolveActorId());
        return newId;
    }

    @Transactional(readOnly = true)
    public EditAccountView getManagedAccountForEdit(UUID accountId) {
        Recipient target = recipientRepository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("Utente non trovato: " + accountId));
        Role role = target.getType() == RecipientType.OPT ? Role.OPT : Role.OPERATORE;
        return new EditAccountView(
                target.getId(),
                target.getName(),
                role,
                target.getContactEmail(),
                target.getMunicipalityCode(),
                target.getAddress(),
                role == Role.OPT ? target.getName() : null,
                target.getTaxCode(),
                target.getOperatorCategory(),
                target.getFirstName(),
                target.getLastName(),
                target.getGender(),
                target.getBirthDate(),
                target.getBirthPlace(),
                target.getIban(),
                target.getPhone()
        );
    }

    @Transactional
    public void updateAccount(UUID accountId, UpdateAccountCommand cmd) {
        if (cmd == null || cmd.role() == null || cmd.role() == Role.BANCO) {
            throw new IllegalArgumentException("Selezionare un ruolo valido (OPT oppure Operatore)");
        }
        Recipient existing = recipientRepository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("Utente non trovato: " + accountId));

        String normalizedEmail = normalizeEmail(cmd.email());
        if (accountProvisioningService.isEmailTaken(normalizedEmail, accountId)) {
            throw new DuplicateEmailException("Email già presente");
        }

        Recipient updated = buildUpdatedRecipient(existing, normalizedEmail, cmd);
        assertTaxCodeNotTaken(updated.getTaxCode(), accountId, updated.getType());
        try {
            recipientRepository.save(updated);
            accountProvisioningService.updateAccount(accountId, normalizedEmail, cmd.role());
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateEmailException("Email già presente");
        }

        log.info("AUDIT | event=ACCOUNT_UPDATED | accountId={} | role={} | actor={}",
                accountId, cmd.role(), resolveActorId());
    }

    @Transactional
    public void resendCredentials(UUID accountId) {
        Recipient target = recipientRepository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("Utente non trovato: " + accountId));
        if (!target.isActive()) {
            throw new IllegalStateException("Non è possibile reinviare le credenziali a un account disattivato");
        }
        accountProvisioningService.regenerateTemporaryPassword(accountId);
        log.info("AUDIT | event=CREDENTIALS_RESENT | accountId={} | actor={}",
                accountId, resolveActorId());
    }

    @Transactional
    public void deleteAccount(UUID accountId) {
        Recipient target = recipientRepository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("Utente non trovato: " + accountId));
        accountProvisioningService.deleteAccount(target.getId());
        recipientRepository.deleteById(target.getId());
        log.info("AUDIT | event=ACCOUNT_DELETED | accountId={} | actor={}",
                accountId, resolveActorId());
    }

    @Transactional(readOnly = true)
    public List<ManagedAccountView> listAllManagedAccounts() {
        return recipientRepository.findAllActive().stream()
                .map(r -> {
                    String categoryLabel;
                    if (r.getOperatorCategory() != null) {
                        categoryLabel = r.getOperatorCategory().getLabel();
                    } else if (r.getType() == RecipientType.OPERATORE) {
                        categoryLabel = "Operatore";
                    } else {
                        categoryLabel = "OPT";
                    }
                    return new ManagedAccountView(
                            r.getId(),
                            r.getName(),
                            r.getType(),
                            r.getOperatorCategory(),
                            categoryLabel,
                            r.getContactEmail(),
                            r.getTaxCode(),
                            r.getIban(),
                            r.getCity(),
                            r.getAddress(),
                            r.isActive(),
                            r.getPhone()
                    );
                })
                .toList();
    }

    private Recipient buildNewRecipient(UUID id, String normalizedEmail, CreateAccountCommand cmd) {
        ResolvedCity resolvedCity = resolveCity(cmd.municipalityCode());
        String normalizedAddress = normalizeAddress(cmd.address());
        String normalizedPhone = normalizePhone(cmd.phone());

        if (cmd.role() == Role.OPT) {
            if (cmd.structureName() == null || cmd.structureName().isBlank()) {
                throw new IllegalArgumentException("Il nome della struttura OPT è obbligatorio");
            }
            TaxCode referentTaxCode = TaxCode.of(cmd.taxCode());
            return Recipient.createOpt(
                    id,
                    cmd.structureName().trim(),
                    resolvedCity.cityName(),
                    resolvedCity.istatCode(),
                    normalizedAddress,
                    normalizedEmail,
                    referentTaxCode.value(),
                    normalizedPhone
            );
        }

        OperatorCategory category = cmd.operatorCategory();
        if (category == null) {
            throw new IllegalArgumentException("Selezionare la tipologia di Operatore");
        }
        if (cmd.firstName() == null || cmd.firstName().isBlank()) {
            throw new IllegalArgumentException("Il nome dell'Operatore è obbligatorio");
        }
        if (cmd.lastName() == null || cmd.lastName().isBlank()) {
            throw new IllegalArgumentException("Il cognome dell'Operatore è obbligatorio");
        }
        String gender = normalizeGender(cmd.gender());
        LocalDate birthDate = cmd.birthDate();
        if (birthDate == null) {
            throw new IllegalArgumentException("La data di nascita è obbligatoria");
        }
        if (cmd.birthPlace() == null || cmd.birthPlace().isBlank()) {
            throw new IllegalArgumentException("Il luogo di nascita è obbligatorio");
        }

        TaxCode resolvedTaxCode = (cmd.taxCodeOverride() != null && !cmd.taxCodeOverride().isBlank())
                ? TaxCode.of(cmd.taxCodeOverride())
                : codiceFiscaleCalculator.calculate(
                        cmd.firstName().trim(),
                        cmd.lastName().trim(),
                        gender,
                        birthDate,
                        cmd.birthPlace().trim());

        String normalizedIban = null;
        if (category.requiresIban()) {
            normalizedIban = Iban.of(cmd.iban()).value();
        }

        String displayName = cmd.firstName().trim() + " " + cmd.lastName().trim();
        return Recipient.createOperatore(
                id,
                displayName,
                category,
                cmd.firstName().trim(),
                cmd.lastName().trim(),
                gender,
                cmd.birthPlace().trim(),
                birthDate,
                resolvedTaxCode.value(),
                normalizedIban,
                resolvedCity.cityName(),
                resolvedCity.istatCode(),
                normalizedAddress,
                normalizedEmail,
                normalizedPhone
        );
    }

    private Recipient buildUpdatedRecipient(Recipient existing, String normalizedEmail, UpdateAccountCommand cmd) {
        ResolvedCity resolvedCity = resolveCity(cmd.municipalityCode());
        String resolvedAddress = normalizeOptionalOrExistingAddress(cmd.address(), existing.getAddress());
        // Null phone (command built without it) keeps the existing number; an explicit
        // empty value from the form clears it.
        String normalizedPhone = cmd.phone() == null ? existing.getPhone() : normalizePhone(cmd.phone());

        if (cmd.role() == Role.OPT) {
            if (cmd.structureName() == null || cmd.structureName().isBlank()) {
                throw new IllegalArgumentException("Il nome della struttura OPT è obbligatorio");
            }
            String resolvedTaxCode = (cmd.taxCode() != null && !cmd.taxCode().isBlank())
                    ? TaxCode.of(cmd.taxCode()).value()
                    : (existing.getType() == RecipientType.OPT ? existing.getTaxCode() : null);
            return existing.withAdminOptUpdate(
                    cmd.structureName().trim(),
                    resolvedTaxCode,
                    resolvedCity.cityName(),
                    resolvedCity.istatCode(),
                    resolvedAddress,
                    normalizedEmail,
                    normalizedPhone
            );
        }

        OperatorCategory category = cmd.operatorCategory();
        if (category == null) {
            throw new IllegalArgumentException("Selezionare la tipologia di Operatore");
        }
        if (cmd.firstName() == null || cmd.firstName().isBlank()) {
            throw new IllegalArgumentException("Il nome dell'Operatore è obbligatorio");
        }
        if (cmd.lastName() == null || cmd.lastName().isBlank()) {
            throw new IllegalArgumentException("Il cognome dell'Operatore è obbligatorio");
        }
        String gender = normalizeGender(cmd.gender());
        LocalDate birthDate = cmd.birthDate();
        if (birthDate == null) {
            throw new IllegalArgumentException("La data di nascita è obbligatoria");
        }
        if (cmd.birthPlace() == null || cmd.birthPlace().isBlank()) {
            throw new IllegalArgumentException("Il luogo di nascita è obbligatorio");
        }

        TaxCode resolvedTaxCode = (cmd.taxCodeOverride() != null && !cmd.taxCodeOverride().isBlank())
                ? TaxCode.of(cmd.taxCodeOverride())
                : codiceFiscaleCalculator.calculate(
                        cmd.firstName().trim(),
                        cmd.lastName().trim(),
                        gender,
                        birthDate,
                        cmd.birthPlace().trim());

        String normalizedIban = category.requiresIban()
                ? Iban.of(cmd.iban()).value()
                : null;

        String displayName = cmd.firstName().trim() + " " + cmd.lastName().trim();
        return existing.withAdminOperatoreUpdate(
                displayName,
                category,
                cmd.firstName().trim(),
                cmd.lastName().trim(),
                gender,
                cmd.birthPlace().trim(),
                birthDate,
                resolvedTaxCode.value(),
                normalizedIban,
                resolvedCity.cityName(),
                resolvedCity.istatCode(),
                resolvedAddress,
                normalizedEmail,
                normalizedPhone
        );
    }

    /** Acceptance criterion: a tax code already present in the system blocks creation/update.
     *  The message names the field as the form does: "Codice Fiscale o P.IVA" for an OPT
     *  (referente), plain "Codice Fiscale" for an Operatore. */
    private void assertTaxCodeNotTaken(String taxCode, UUID excludingId, RecipientType type) {
        if (taxCode != null && recipientRepository.existsByTaxCode(taxCode, excludingId)) {
            throw new DuplicateTaxCodeException(
                    type == RecipientType.OPT ? "Codice Fiscale o P.IVA già presente" : "Codice Fiscale già presente");
        }
    }

    private static String normalizeOptionalOrExistingAddress(String address, String existingAddress) {
        if (address == null || address.isBlank()) {
            return existingAddress;
        }
        String trimmed = address.trim();
        if (trimmed.length() > 255) {
            throw new IllegalArgumentException("L'indirizzo non può superare 255 caratteri");
        }
        return trimmed;
    }

    private ResolvedCity resolveCity(String municipalityCode) {
        if (municipalityCode == null || municipalityCode.isBlank()) {
            return new ResolvedCity(DEFAULT_CITY, null);
        }
        String trimmed = municipalityCode.trim();
        return municipalityRepository.findByIstatCode(trimmed)
                .map(m -> new ResolvedCity(m.name(), m.istatCode()))
                .orElse(new ResolvedCity(DEFAULT_CITY, null));
    }

    private static String normalizeAddress(String address) {
        if (address == null || address.isBlank()) {
            throw new IllegalArgumentException("L'indirizzo è obbligatorio");
        }
        String trimmed = address.trim();
        if (trimmed.length() > 255) {
            throw new IllegalArgumentException("L'indirizzo non può superare 255 caratteri");
        }
        return trimmed;
    }

    private static String normalizePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String trimmed = phone.trim();
        long digits = trimmed.chars().filter(Character::isDigit).count();
        if (trimmed.length() > 20 || digits < 6 || !trimmed.matches("^\\+?[0-9][0-9 .\\-/]*$")) {
            throw new IllegalArgumentException("Numero di telefono non valido");
        }
        return trimmed;
    }

    private static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("L'email è obbligatoria");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeGender(String gender) {
        if (gender == null || gender.isBlank()) {
            throw new IllegalArgumentException("Il sesso è obbligatorio");
        }
        String g = gender.trim().toUpperCase(Locale.ROOT);
        if (!"M".equals(g) && !"F".equals(g)) {
            throw new IllegalArgumentException("Il sesso deve essere M o F");
        }
        return g;
    }

    private String resolveActorId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return "system";
        }
        try {
            return String.valueOf(currentUserProvider.currentUserId());
        } catch (Exception ex) {
            return "system";
        }
    }

    private record ResolvedCity(String cityName, String istatCode) {}
}
