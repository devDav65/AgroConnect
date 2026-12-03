/**
 * API publique du module identity pour le back-office (lot 3) : recherche et fiche des
 * utilisateurs, suspension et réactivation, rôles, comptes internes. Utilisée par le module {@code
 * admin}, qui porte les endpoints {@code /api/v1/admin/**}. Les codes (rôles, statuts) sont les
 * énumérations du domaine exposées par l'interface nommée {@code codes}.
 */
@NamedInterface("admin")
package tg.agriconnect.identity.admin;

import org.springframework.modulith.NamedInterface;
