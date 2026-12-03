package tg.agriconnect.identity.application;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tg.agriconnect.common.audit.AuditEntry;
import tg.agriconnect.common.audit.AuditLogger;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.logging.PhoneMasker;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.domain.UserCredential;
import tg.agriconnect.identity.infrastructure.UserCredentialRepository;
import tg.agriconnect.identity.infrastructure.UserRepository;

/**
 * Crée le premier super-admin au démarrage, de façon idempotente (CLAUDE.md §5) :
 *
 * <ul>
 *   <li>numéro non renseigné → rien ;
 *   <li>numéro déjà super-admin → rien (le mot de passe existant n'est jamais écrasé) ;
 *   <li>numéro utilisé par un compte non super-admin → <b>échec du démarrage</b> (jamais
 *       d'élévation silencieuse d'un compte existant) ;
 *   <li>sinon → création du compte avec le rôle {@code SUPER_ADMIN}, consignée dans l'audit.
 * </ul>
 *
 * Toute configuration invalide (numéro mal formé, mot de passe absent ou faible) fait échouer le
 * démarrage : l'erreur est visible tout de suite. Le mot de passe n'est jamais journalisé.
 */
@Component
class SuperAdminBootstrap implements ApplicationRunner {

    enum Outcome {
        SKIPPED,
        ALREADY_EXISTS,
        CREATED
    }

    private static final Logger log = LoggerFactory.getLogger(SuperAdminBootstrap.class);

    private final BootstrapAdminProperties properties;
    private final UserRepository users;
    private final UserCredentialRepository credentials;
    private final PasswordPolicy passwordPolicy;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogger auditLogger;
    private final TransactionTemplate transaction;

    SuperAdminBootstrap(
            BootstrapAdminProperties properties,
            UserRepository users,
            UserCredentialRepository credentials,
            PasswordPolicy passwordPolicy,
            PasswordEncoder passwordEncoder,
            AuditLogger auditLogger,
            TransactionTemplate transaction) {
        this.properties = properties;
        this.users = users;
        this.credentials = credentials;
        this.passwordPolicy = passwordPolicy;
        this.passwordEncoder = passwordEncoder;
        this.auditLogger = auditLogger;
        this.transaction = transaction;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureSuperAdmin(properties.phone(), properties.password(), properties.displayName());
    }

    Outcome ensureSuperAdmin(String phone, String password, String displayName) {
        if (phone == null || phone.isBlank()) {
            log.info("BOOTSTRAP_ADMIN_PHONE vide : aucun super-admin créé au démarrage");
            return Outcome.SKIPPED;
        }
        String phoneE164 = phone.strip();
        if (!User.TOGO_PHONE_E164.matcher(phoneE164).matches()) {
            throw new IllegalStateException("BOOTSTRAP_ADMIN_PHONE doit être au format +228XXXXXXXX");
        }
        Optional<User> existing = users.findByPhoneE164(phoneE164);
        if (existing.isPresent()) {
            return alreadyExisting(existing.get());
        }
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("BOOTSTRAP_ADMIN_PASSWORD est requis pour créer le super-admin");
        }
        try {
            passwordPolicy.check(password, phoneE164);
        } catch (BusinessException weak) {
            throw new IllegalStateException("BOOTSTRAP_ADMIN_PASSWORD refusé par la politique de mot de passe : "
                    + weak.getProperties().get(PasswordPolicy.REASON));
        }

        try {
            User admin = transaction.execute(status -> {
                Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
                User created = users.saveAndFlush(
                        User.createInternal(phoneE164, displayName, RoleCode.SUPER_ADMIN, null, now));
                credentials.save(new UserCredential(created.getId(), passwordEncoder.encode(password), now));
                return created;
            });
            auditLogger.record(
                    AuditEntry.of(IdentityAuditAction.SUPER_ADMIN_BOOTSTRAPPED).target("USER", admin.getId()));
            log.warn(
                    "Super-admin créé ({}). Retirez BOOTSTRAP_ADMIN_PASSWORD de l'environnement ;"
                            + " connexion par le back-office avec MFA (lot 3).",
                    PhoneMasker.mask(phoneE164));
            return Outcome.CREATED;
        } catch (DataIntegrityViolationException createdConcurrently) {
            // Une autre instance l'a créé au même moment : même vérification qu'au démarrage suivant.
            return alreadyExisting(users.findByPhoneE164(phoneE164).orElseThrow(() -> createdConcurrently));
        }
    }

    private static Outcome alreadyExisting(User user) {
        if (!user.roleCodes().contains(RoleCode.SUPER_ADMIN)) {
            throw new IllegalStateException("BOOTSTRAP_ADMIN_PHONE (" + PhoneMasker.mask(user.getPhoneE164())
                    + ") appartient à un compte qui n'est pas super-admin : refus de l'élever automatiquement");
        }
        log.info("Super-admin déjà présent ({}) : rien à faire", PhoneMasker.mask(user.getPhoneE164()));
        return Outcome.ALREADY_EXISTS;
    }
}
