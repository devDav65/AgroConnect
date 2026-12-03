package tg.agriconnect.trade.application;

import java.util.UUID;

/** Partie d'une négociation ou d'une commande : nom affiché seulement, jamais le numéro. */
public record Party(UUID id, String displayName, boolean verified) {}
