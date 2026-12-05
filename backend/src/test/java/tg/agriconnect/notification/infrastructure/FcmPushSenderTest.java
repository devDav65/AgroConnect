package tg.agriconnect.notification.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.SendResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tg.agriconnect.notification.application.PushSender.PushMessage;

class FcmPushSenderTest {

    private static SendResponse ok() {
        SendResponse response = mock(SendResponse.class);
        when(response.isSuccessful()).thenReturn(true);
        return response;
    }

    private static SendResponse failed(MessagingErrorCode code) {
        FirebaseMessagingException exception = mock(FirebaseMessagingException.class);
        when(exception.getMessagingErrorCode()).thenReturn(code);
        SendResponse response = mock(SendResponse.class);
        when(response.isSuccessful()).thenReturn(false);
        when(response.getException()).thenReturn(exception);
        return response;
    }

    @Test
    void forgetsOnlyTokensThatFcmRefusesForGood() {
        List<String> tokens = List.of("ok", "gone", "busy", "bad", "other-project");
        List<SendResponse> responses = List.of(
                ok(),
                failed(MessagingErrorCode.UNREGISTERED),
                failed(MessagingErrorCode.UNAVAILABLE),
                failed(MessagingErrorCode.INVALID_ARGUMENT),
                failed(MessagingErrorCode.SENDER_ID_MISMATCH));

        assertThat(FcmPushSender.rejectedTokens(tokens, responses))
                .containsExactlyInAnyOrder("gone", "bad", "other-project");
    }

    @Test
    void buildsAnAndroidMessageWithoutFailing() {
        var message =
                new PushMessage("Nouveau message", "Afi vous a écrit.", Map.of("type", "MESSAGE_RECEIVED"), "tag");
        assertThat(FcmPushSender.multicast(message, List.of("t1", "t2"))).isNotNull();
    }

    @Test
    void refusesToStartWithoutCredentials() {
        assertThatThrownBy(() -> new FcmPushSender(" "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("FIREBASE_CREDENTIALS");
    }
}
