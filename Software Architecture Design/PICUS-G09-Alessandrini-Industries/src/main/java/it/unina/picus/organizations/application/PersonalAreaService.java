package it.unina.picus.organizations.application;

import it.unina.picus.identity.api.AccountProvisioningService;
import it.unina.picus.identity.api.CurrentUserProvider;
import it.unina.picus.identity.api.IdentityQueryService;
import it.unina.picus.identity.api.Role;
import it.unina.picus.identity.api.UserView;
import it.unina.picus.organizations.api.OperatorCategory;
import it.unina.picus.organizations.domain.CodiceFiscaleCalculator;
import it.unina.picus.organizations.domain.Iban;
import it.unina.picus.organizations.domain.MunicipalityRepository;
import it.unina.picus.organizations.domain.Recipient;
import it.unina.picus.organizations.domain.RecipientRepository;
import it.unina.picus.organizations.domain.TaxCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

/**
 * Caso d'uso di consultazione e aggiornamento dell'Area Personale (ADR-022).
 */
@Service
public class PersonalAreaService {

    private static final Logger log = LoggerFactory.getLogger(PersonalAreaService.class);
    private static final String DEFAULT_CITY = "Non specificato";

    private final CurrentUserProvider currentUserProvider;
    private final IdentityQueryService identityQueryService;
    private final AccountProvisioningService accountProvisioningService;
    private final RecipientRepository recipientRepository;
    private final MunicipalityRepository municipalityRepository;
    private final CodiceFiscaleCalculator codiceFiscaleCalculator;

    public PersonalAreaService(CurrentUserProvider currentUserProvider,
                               IdentityQueryService identityQueryService,
                               AccountProvisioningService accountProvisioningService,
                               RecipientRepository recipientRepository,
                               MunicipalityRepository municipalityRepository,
                               CodiceFiscaleCalculator codiceFiscaleCalculator) {
        this.currentUserProvider = currentUserProvider;
        this.identityQueryService = identityQueryService;
        this.accountProvisioningService = accountProvisioningService;
        this.recipientRepository = recipientRepository;
        this.municipalityRepository = municipalityRepository;
        this.codiceFiscaleCalculator = codiceFiscaleCalculator;
    }

    @Transactional(readOnly = true)
    public PersonalAreaView getCurrentPersonalArea() {
        UUID userId = currentUserProvider.currentUserId();
        Role role = currentUserProvider.currentRole();
        UserView user = identityQueryService.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Account non trovato: " + userId));

        boolean hasAvatar = identityQueryService.hasAvatar(userId);

        if (role == Role.BANCO) {
            return new PersonalAreaView(
                    userId,
                    role,
                    user.roleLabel(),
                    user.email(),
                    null,
                    false,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    hasAvatar,
                    null
            );
        }

        Recipient recipient = recipientRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Profilo erogatore non trovato: " + userId));

        String roleLabel = (role == Role.OPERATORE && recipient.getOperatorCategory() != null)
                ? recipient.getOperatorCategory().getLabel()
                : user.roleLabel();
        boolean ibanEditable = role == Role.OPERATORE
                && recipient.getOperatorCategory() != null
                && recipient.getOperatorCategory().requiresIban();

        return new PersonalAreaView(
                userId,
                role,
                roleLabel,
                user.email(),
                recipient.getOperatorCategory(),
                ibanEditable,
                role == Role.OPT ? recipient.getName() : null,
                recipient.getFirstName(),
                recipient.getLastName(),
                recipient.getGender(),
                recipient.getBirthPlace(),
                recipient.getBirthDate(),
                recipient.getTaxCode(),
                recipient.getIban(),
                recipient.getCity(),
                recipient.getMunicipalityCode(),
                recipient.getAddress(),
                hasAvatar,
                recipient.getPhone()
        );
    }

    @Transactional
    public void updateCurrentPersonalArea(UpdatePersonalAreaCommand cmd) {
        if (cmd == null) {
            throw new IllegalArgumentException("Dati del profilo mancanti");
        }
        UUID userId = currentUserProvider.currentUserId();
        Role role = currentUserProvider.currentRole();
        String normalizedEmail = normalizeEmail(cmd.email());

        if (accountProvisioningService.isEmailTaken(normalizedEmail, userId)) {
            throw new DuplicateEmailException("Email già presente");
        }

        if (role == Role.BANCO) {
            updateAccountEmailSafely(userId, normalizedEmail);
            log.info("AUDIT | event=PERSONAL_AREA_UPDATED | accountId={} | role=BANCO", userId);
            return;
        }

        Recipient target = recipientRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Profilo erogatore non trovato: " + userId));

        // Null phone (command built without it) keeps the existing number; an explicit
        // empty value from the form clears it.
        String normalizedPhone = cmd.phone() == null ? target.getPhone() : normalizePhone(cmd.phone());

        Recipient updated;
        if (role == Role.OPT) {
            if (cmd.structureName() == null || cmd.structureName().isBlank()) {
                throw new IllegalArgumentException("Il nome della struttura OPT è obbligatorio");
            }
            String resolvedTaxCode = (cmd.taxCode() != null && !cmd.taxCode().isBlank())
                    ? TaxCode.of(cmd.taxCode()).value()
                    : target.getTaxCode();
            ResolvedCity resolvedCity = resolveCity(cmd.municipalityCode(), target);
            String resolvedAddress = normalizeOptionalOrExistingAddress(cmd.address(), target.getAddress());

            updated = target.withOptPersonalDetails(
                    cmd.structureName().trim(),
                    resolvedTaxCode,
                    resolvedCity.cityName(),
                    resolvedCity.istatCode(),
                    resolvedAddress,
                    normalizedEmail,
                    normalizedPhone
            );
        } else {
            if (cmd.firstName() == null || cmd.firstName().isBlank()) {
                throw new IllegalArgumentException("Il nome è obbligatorio");
            }
            if (cmd.lastName() == null || cmd.lastName().isBlank()) {
                throw new IllegalArgumentException("Il cognome è obbligatorio");
            }
            String firstName = cmd.firstName().trim();
            String lastName = cmd.lastName().trim();
            String gender = normalizeGender(cmd.gender());

            OperatorCategory category = target.getOperatorCategory();
            boolean requiresIban = category != null && category.requiresIban();
            String resolvedIban = requiresIban ? Iban.of(cmd.iban()).value() : null;

            String resolvedTaxCode = (target.getBirthDate() != null
                    && target.getBirthPlace() != null && !target.getBirthPlace().isBlank())
                    ? codiceFiscaleCalculator.calculate(
                            firstName,
                            lastName,
                            gender,
                            target.getBirthDate(),
                            target.getBirthPlace()
                    ).value()
                    : target.getTaxCode();

            updated = target.withOperatorePersonalDetails(
                    firstName,
                    lastName,
                    gender,
                    resolvedTaxCode,
                    resolvedIban,
                    normalizedEmail,
                    normalizedPhone
            );
        }

        recipientRepository.save(updated);
        updateAccountEmailSafely(userId, normalizedEmail);
        log.info("AUDIT | event=PERSONAL_AREA_UPDATED | accountId={} | role={}", userId, role);
    }

    private void updateAccountEmailSafely(UUID userId, String normalizedEmail) {
        try {
            accountProvisioningService.updateOwnEmail(userId, normalizedEmail);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateEmailException("Email già presente");
        } catch (IllegalArgumentException ex) {
            if ("Email già presente".equals(ex.getMessage())) {
                throw new DuplicateEmailException(ex.getMessage());
            }
            throw ex;
        }
    }

    private ResolvedCity resolveCity(String municipalityCode, Recipient existing) {
        if (municipalityCode == null || municipalityCode.isBlank()) {
            return new ResolvedCity(
                    existing.getCity() != null ? existing.getCity() : DEFAULT_CITY,
                    existing.getMunicipalityCode()
            );
        }
        String trimmed = municipalityCode.trim();
        return municipalityRepository.findByIstatCode(trimmed)
                .map(m -> new ResolvedCity(m.name(), m.istatCode()))
                .orElse(new ResolvedCity(DEFAULT_CITY, null));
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

    private record ResolvedCity(String cityName, String istatCode) {}
}
