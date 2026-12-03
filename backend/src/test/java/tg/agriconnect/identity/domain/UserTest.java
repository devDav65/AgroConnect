package tg.agriconnect.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class UserTest {

    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");

    @Test
    void selfRegistrationCreatesActiveUnverifiedUserWithVerifiedPhone() {
        User user =
                User.selfRegister("+22890123456", "  Kossi Mensah ", Set.of(RoleCode.PRODUCER, RoleCode.BUYER), NOW);

        assertThat(user.getDisplayName()).isEqualTo("Kossi Mensah");
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(user.getVerificationStatus()).isEqualTo(VerificationStatus.UNVERIFIED);
        assertThat(user.getPhoneVerifiedAt()).isEqualTo(NOW);
        assertThat(user.roleCodes()).containsExactlyInAnyOrder(RoleCode.PRODUCER, RoleCode.BUYER);
        assertThat(user.getRoleGrants()).allSatisfy(grant -> {
            assertThat(grant.getGrantedAt()).isEqualTo(NOW);
            assertThat(grant.getGrantedBy()).isNull();
        });
        assertThat(user.isActive()).isTrue();
        assertThat(user.isInternal()).isFalse();
    }

    @Test
    void atLeastOneRoleIsRequired() {
        assertThatThrownBy(() -> User.selfRegister("+22890123456", "Ama", Set.of(), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @EnumSource(
            value = RoleCode.class,
            names = {"PRODUCER", "BUYER", "SUPPLIER", "TRANSPORTER"},
            mode = EnumSource.Mode.EXCLUDE)
    void onlyFourRolesAreSelfAssignable(RoleCode role) {
        assertThat(role.isSelfAssignable()).isFalse();
        assertThatThrownBy(() -> User.selfRegister("+22890123456", "Ama", Set.of(RoleCode.BUYER, role), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"90123456", "+2289012345", "+229901234567", "+228 90123456", "+22890123456 "})
    void phoneMustBeTogoleseE164(String phone) {
        assertThatThrownBy(() -> User.selfRegister(phone, "Ama", Set.of(RoleCode.BUYER), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void displayNameIsRequired(String name) {
        assertThatThrownBy(() -> User.selfRegister("+22890123456", name, Set.of(RoleCode.BUYER), NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> User.selfRegister(
                        "+22890123456", "x".repeat(Limits.DISPLAY_NAME_MAX + 1), Set.of(RoleCode.BUYER), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void grantingAnInternalRoleMakesTheAccountInternalAndIsIdempotent() {
        User user = User.selfRegister("+22890123456", "Ama", Set.of(RoleCode.BUYER), NOW);
        UUID admin = UUID.randomUUID();

        user.grantRole(RoleCode.SUPPORT, admin, NOW);
        user.grantRole(RoleCode.SUPPORT, admin, NOW.plusSeconds(60));

        assertThat(user.roleCodes()).containsExactlyInAnyOrder(RoleCode.BUYER, RoleCode.SUPPORT);
        assertThat(user.isInternal()).isTrue();
    }

    @Test
    void internalAccountsOnlyGetInternalRoles() {
        User admin = User.createInternal("+22890123456", "Admin", RoleCode.SUPER_ADMIN, null, NOW);

        assertThat(admin.isInternal()).isTrue();
        assertThat(admin.getPhoneVerifiedAt()).isNull();
        assertThatThrownBy(() -> User.createInternal("+22890123456", "Admin", RoleCode.BUYER, null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
