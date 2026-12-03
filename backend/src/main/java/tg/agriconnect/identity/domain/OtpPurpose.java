package tg.agriconnect.identity.domain;

/** Usage d'un code OTP : un code émis pour un usage n'est jamais valable pour un autre. */
public enum OtpPurpose {
    SIGNUP,
    PASSWORD_RESET
}
