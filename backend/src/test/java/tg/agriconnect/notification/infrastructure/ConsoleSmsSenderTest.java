package tg.agriconnect.notification.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.env.MockEnvironment;

@ExtendWith(OutputCaptureExtension.class)
class ConsoleSmsSenderTest {

    @Test
    void refusesToStartInProd() {
        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");

        assertThatThrownBy(() -> new ConsoleSmsSender(prod))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("interdit en prod");
    }

    @Test
    void writesTheMessageToTheLogsWithAMaskedNumber(CapturedOutput output) {
        MockEnvironment dev = new MockEnvironment();
        dev.setActiveProfiles("dev");

        new ConsoleSmsSender(dev).send("+22890123456", "AgriConnect : votre code est 123456.");

        assertThat(output).contains("+228 90 •• •• 56").contains("123456").doesNotContain("+22890123456");
    }
}
