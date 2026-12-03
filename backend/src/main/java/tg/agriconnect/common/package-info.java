/**
 * Module partagé : socle technique utilisé par tous les modules métier.
 *
 * <p>Contient la classe de base des entités (UUID v7, champs d'audit, verrouillage optimiste), la
 * gestion globale des erreurs au format Problem Details (RFC 9457) avec code métier, la
 * configuration de sécurité HTTP (CORS, en-têtes), la pagination ({@code PageQuery}, {@code
 * PageResponse}) et le journal d'audit ({@code audit_logs} : écriture et lecture filtrée).
 *
 * <p>Module ouvert : ses sous-packages sont utilisables par tous les autres modules. Il ne doit
 * dépendre d'aucun module métier.
 */
@ApplicationModule(displayName = "Common", type = ApplicationModule.Type.OPEN)
package tg.agriconnect.common;

import org.springframework.modulith.ApplicationModule;
