package tg.agriconnect.identity.application;

import java.net.InetAddress;

/** Informations sur le client HTTP, enregistrées avec la session et le consentement. */
public record ClientInfo(InetAddress ipAddress, String userAgent) {}
