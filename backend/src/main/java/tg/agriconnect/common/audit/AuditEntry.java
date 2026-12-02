package tg.agriconnect.common.audit;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Entrée du journal d'audit.
 *
 * @param action action effectuée
 * @param actorId auteur ; {@code null} = utilisateur authentifié de la requête (ou anonyme)
 * @param targetType type de la ressource visée (ex. {@code USER}), {@code null} si aucune
 * @param targetId identifiant de la ressource visée, {@code null} si aucune
 * @param before état avant (champs utiles seulement, jamais de secret), {@code null} si aucun
 * @param after état après ou détails (jamais de secret ni de numéro complet), {@code null} si aucun
 */
public record AuditEntry(
        AuditAction action,
        UUID actorId,
        String targetType,
        UUID targetId,
        Map<String, Object> before,
        Map<String, Object> after) {

    public AuditEntry {
        Objects.requireNonNull(action, "action");
        if ((targetType == null) != (targetId == null)) {
            throw new IllegalArgumentException("targetType et targetId vont ensemble");
        }
    }

    public static AuditEntry of(AuditAction action) {
        return new AuditEntry(action, null, null, null, null, null);
    }

    public AuditEntry actor(UUID actor) {
        return new AuditEntry(action, actor, targetType, targetId, before, after);
    }

    public AuditEntry target(String type, UUID id) {
        return new AuditEntry(action, actorId, type, id, before, after);
    }

    public AuditEntry before(Map<String, Object> state) {
        return new AuditEntry(action, actorId, targetType, targetId, state, after);
    }

    public AuditEntry after(Map<String, Object> state) {
        return new AuditEntry(action, actorId, targetType, targetId, before, state);
    }
}
