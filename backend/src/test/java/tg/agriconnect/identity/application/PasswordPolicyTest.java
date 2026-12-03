package tg.agriconnect.identity.application;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tg.agriconnect.common.error.BusinessException;

class PasswordPolicyTest {

    private static final String PHONE = "+22890123456";
    private final PasswordPolicy policy = new PasswordPolicy();

    @ParameterizedTest
    @CsvSource({
        "court7!, TOO_SHORT",
        "password, TOO_COMMON",
        "PassWord, TOO_COMMON",
        "12345678, TOO_COMMON",
        "moi90123456, CONTAINS_PHONE_NUMBER",
        "x9-01-23-45-6y, CONTAINS_PHONE_NUMBER"
    })
    void rejectsWeakPasswordsWithAReason(String password, String reason) {
        assertThatThrownBy(() -> policy.check(password, PHONE))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        ex -> org.assertj.core.api.Assertions.assertThat(ex.getProperties())
                                .containsEntry(PasswordPolicy.REASON, reason));
    }

    @Test
    void rejectsTooLongPasswords() {
        assertThatThrownBy(() -> policy.check("a".repeat(PasswordPolicy.MAX_LENGTH + 1), PHONE))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("TOO_LONG");
    }

    @Test
    void acceptsLongPassphrasesWithoutCompositionRules() {
        assertThatCode(() -> policy.check("mangue du jardin de Kpalimé", PHONE)).doesNotThrowAnyException();
        assertThatCode(() -> policy.check("igname-kara-2026", PHONE)).doesNotThrowAnyException();
    }
}
