package tg.agriconnect.identity.admin;

import tg.agriconnect.identity.domain.AccountStatus;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.VerificationStatus;

/**
 * Critères de la liste des utilisateurs du back-office ; un critère {@code null} est ignoré.
 *
 * @param query nom (contient, sans casse) ou chiffres du numéro
 */
public record UserSearchCriteria(String query, RoleCode role, AccountStatus status, VerificationStatus verification) {}
