package tg.agriconnect.identity.infrastructure;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.identity.domain.User;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByPhoneE164(String phoneE164);

    boolean existsByPhoneE164(String phoneE164);
}
