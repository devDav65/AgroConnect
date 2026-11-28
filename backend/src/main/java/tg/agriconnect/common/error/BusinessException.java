package tg.agriconnect.common.error;

import java.util.Map;

/**
 * Exception métier : convertie en Problem Details avec le statut et le code de son {@link
 * ErrorCode}. Le message est destiné aux développeurs ; les clients traduisent à partir du code.
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Map<String, Object> properties;

    public BusinessException(ErrorCode errorCode, String message) {
        this(errorCode, message, Map.of());
    }

    /** {@code properties} : informations supplémentaires sûres à exposer (ex. délai d'attente). */
    public BusinessException(ErrorCode errorCode, String message, Map<String, Object> properties) {
        super(message);
        this.errorCode = errorCode;
        this.properties = Map.copyOf(properties);
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public Map<String, Object> getProperties() {
        return properties;
    }
}
