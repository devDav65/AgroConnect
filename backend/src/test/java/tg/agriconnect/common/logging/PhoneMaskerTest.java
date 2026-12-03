package tg.agriconnect.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PhoneMaskerTest {

    @Test
    void masksTogoleseNumbers() {
        assertThat(PhoneMasker.mask("+22890123456")).isEqualTo("+228 90 •• •• 56");
    }

    @Test
    void masksOtherOrInvalidNumbersWithoutLeakingThem() {
        assertThat(PhoneMasker.mask("+33612345678")).isEqualTo("+336 •• 78");
        assertThat(PhoneMasker.mask("123")).isEqualTo("••••");
        assertThat(PhoneMasker.mask(null)).isEqualTo("••••");
    }
}
