package tg.agriconnect.notification;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * Sessions de l'application encore actives (ADR 0013, décision 7). Défini ici et implémenté par le
 * module {@code identity}, qui dépend déjà de {@code notification} : un push n'est envoyé qu'aux
 * appareils d'une session active.
 */
public interface PushSessions {

    /** Parmi {@code sessionIds}, celles qui sont actives (non révoquées). */
    Set<UUID> active(Collection<UUID> sessionIds);
}
