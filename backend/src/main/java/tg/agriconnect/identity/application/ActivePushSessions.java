package tg.agriconnect.identity.application;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.identity.domain.UserSession;
import tg.agriconnect.identity.infrastructure.UserSessionRepository;
import tg.agriconnect.notification.PushSessions;

/** Sessions encore actives, pour les push du module notification (ADR 0013, décision 7). */
@Component
class ActivePushSessions implements PushSessions {

    private final UserSessionRepository sessions;

    ActivePushSessions(UserSessionRepository sessions) {
        this.sessions = sessions;
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> active(Collection<UUID> sessionIds) {
        if (sessionIds.isEmpty()) {
            return Set.of();
        }
        return sessions.findAllById(sessionIds).stream()
                .filter(UserSession::isActive)
                .map(UserSession::getId)
                .collect(Collectors.toSet());
    }
}
