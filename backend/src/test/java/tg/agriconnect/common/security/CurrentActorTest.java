package tg.agriconnect.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class CurrentActorTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void emptyWithoutAuthentication() {
        assertThat(CurrentActor.id()).isEmpty();
    }

    @Test
    void userIdComesFromAuthenticationName() {
        UUID id = UUID.randomUUID();
        TestingAuthenticationToken auth = new TestingAuthenticationToken(id.toString(), null, "ROLE_PRODUCER");
        SecurityContextHolder.getContext().setAuthentication(auth);

        assertThat(CurrentActor.id()).contains(id);
    }

    @Test
    void emptyForAnonymousOrNonUuidPrincipal() {
        SecurityContextHolder.getContext()
                .setAuthentication(new AnonymousAuthenticationToken(
                        "key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));
        assertThat(CurrentActor.id()).isEmpty();

        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("bob", null, "X"));
        assertThat(CurrentActor.id()).isEmpty();
    }
}
