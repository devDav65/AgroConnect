package tg.agriconnect.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class BackupCodesTest {

    @Test
    void generatesTenDistinctUnambiguousCodes() {
        List<String> codes = BackupCodes.generate();

        assertThat(codes).hasSize(10).doesNotHaveDuplicates();
        assertThat(codes).allMatch(code -> code.matches("^[A-HJKMNP-Z2-9]{5}-[A-HJKMNP-Z2-9]{5}$"));
    }

    @Test
    void normalizesUserInput() {
        assertThat(BackupCodes.normalize(" abcde-fghjk ")).isEqualTo("ABCDEFGHJK");
        assertThat(BackupCodes.looksLikeBackupCode("abcde fghjk")).isTrue();
        assertThat(BackupCodes.looksLikeBackupCode("123456")).isFalse();
        assertThat(BackupCodes.normalize(null)).isEmpty();
    }
}
