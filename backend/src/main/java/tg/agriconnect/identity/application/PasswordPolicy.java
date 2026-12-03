package tg.agriconnect.identity.application;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tg.agriconnect.common.error.BusinessException;

/**
 * Politique de mot de passe (OWASP ASVS niveau 2, sans règle de composition) : 8 à 128 caractères,
 * absent de la liste des mots de passe courants, ne contient pas le numéro de téléphone.
 */
@Component
public class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 128;

    static final String REASON = "reason";

    private final Set<String> commonPasswords;

    PasswordPolicy() {
        this.commonPasswords = loadCommonPasswords();
    }

    /**
     * @param phoneE164 numéro du titulaire ({@code +228XXXXXXXX})
     * @throws BusinessException {@code PASSWORD_TOO_WEAK} avec le motif ({@code reason})
     */
    public void check(String password, String phoneE164) {
        int length = password == null ? 0 : password.codePointCount(0, password.length());
        if (length < MIN_LENGTH) {
            throw weak("TOO_SHORT");
        }
        if (length > MAX_LENGTH) {
            throw weak("TOO_LONG");
        }
        if (commonPasswords.contains(password.toLowerCase(Locale.ROOT))) {
            throw weak("TOO_COMMON");
        }
        String localNumber = phoneE164.substring(phoneE164.length() - 8);
        if (password.replaceAll("\\D", "").contains(localNumber)) {
            throw weak("CONTAINS_PHONE_NUMBER");
        }
    }

    private static BusinessException weak(String reason) {
        return new BusinessException(
                IdentityErrorCode.PASSWORD_TOO_WEAK, "Mot de passe refusé : " + reason, Map.of(REASON, reason));
    }

    private static Set<String> loadCommonPasswords() {
        ClassPathResource resource = new ClassPathResource("security/common-passwords.txt");
        try (BufferedReader reader =
                new BufferedReader(new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            return reader.lines()
                    .map(String::strip)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .collect(Collectors.toUnmodifiableSet());
        } catch (IOException e) {
            throw new UncheckedIOException("Liste des mots de passe courants introuvable", e);
        }
    }
}
