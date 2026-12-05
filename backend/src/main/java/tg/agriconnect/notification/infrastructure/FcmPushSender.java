package tg.agriconnect.notification.infrastructure;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.MulticastMessage;
import com.google.firebase.messaging.Notification;
import com.google.firebase.messaging.SendResponse;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tg.agriconnect.notification.application.PushSender;

/**
 * Push par Firebase Cloud Messaging (ADR 0013, D1-A), Android seulement. Le compte de service est
 * lu depuis le fichier {@code FIREBASE_CREDENTIALS}, jamais depuis le dépôt.
 *
 * <p>TODO(verify) : projet Firebase à créer ; non testé contre FCM réel tant qu'il n'existe pas.
 */
@Component
@ConditionalOnProperty(name = "app.push.provider", havingValue = "fcm")
class FcmPushSender implements PushSender, DisposableBean {

    /** Canal Android créé par l'application mobile. */
    static final String ANDROID_CHANNEL = "default";

    /** Limite de FCM par envoi groupé. */
    static final int BATCH = 500;

    private static final Set<MessagingErrorCode> GONE = Set.of(
            MessagingErrorCode.UNREGISTERED,
            MessagingErrorCode.INVALID_ARGUMENT,
            MessagingErrorCode.SENDER_ID_MISMATCH);

    private final FirebaseApp app;
    private final FirebaseMessaging messaging;

    FcmPushSender(@Value("${app.push.firebase-credentials:}") String credentialsPath) throws IOException {
        if (credentialsPath == null || credentialsPath.isBlank()) {
            throw new IllegalStateException(
                    "PUSH_PROVIDER=fcm exige FIREBASE_CREDENTIALS (chemin du compte de service)");
        }
        try (InputStream credentials = Files.newInputStream(Path.of(credentialsPath))) {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(credentials))
                    .build();
            this.app = FirebaseApp.initializeApp(options, "agriconnect-push");
        }
        this.messaging = FirebaseMessaging.getInstance(app);
    }

    @Override
    public Set<String> send(PushMessage message, List<String> tokens) {
        Set<String> rejected = new HashSet<>();
        for (int from = 0; from < tokens.size(); from += BATCH) {
            List<String> batch = tokens.subList(from, Math.min(tokens.size(), from + BATCH));
            try {
                BatchResponse response = messaging.sendEachForMulticast(multicast(message, batch));
                rejected.addAll(rejectedTokens(batch, response.getResponses()));
            } catch (FirebaseMessagingException failure) {
                throw new IllegalStateException("FCM indisponible : " + failure.getMessagingErrorCode(), failure);
            }
        }
        return rejected;
    }

    static MulticastMessage multicast(PushMessage message, List<String> tokens) {
        return MulticastMessage.builder()
                .addAllTokens(tokens)
                .setNotification(Notification.builder()
                        .setTitle(message.title())
                        .setBody(message.body())
                        .build())
                .putAllData(message.data())
                .setAndroidConfig(AndroidConfig.builder()
                        .setPriority(AndroidConfig.Priority.HIGH)
                        .setNotification(AndroidNotification.builder()
                                .setChannelId(ANDROID_CHANNEL)
                                .setTag(message.tag())
                                .build())
                        .build())
                .build();
    }

    /** Jetons à oublier : réponses (dans l'ordre des jetons) en échec définitif. */
    static Set<String> rejectedTokens(List<String> tokens, List<SendResponse> responses) {
        Set<String> rejected = new HashSet<>();
        for (int i = 0; i < responses.size() && i < tokens.size(); i++) {
            SendResponse response = responses.get(i);
            if (!response.isSuccessful()
                    && response.getException() != null
                    && GONE.contains(response.getException().getMessagingErrorCode())) {
                rejected.add(tokens.get(i));
            }
        }
        return rejected;
    }

    @Override
    public void destroy() {
        app.delete();
    }
}
