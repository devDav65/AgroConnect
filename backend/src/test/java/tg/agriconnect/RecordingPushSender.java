package tg.agriconnect;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CopyOnWriteArraySet;
import tg.agriconnect.notification.application.PushSender;

/** Fournisseur push de test : garde les envois ; certains jetons peuvent être déclarés refusés. */
public class RecordingPushSender implements PushSender {

    public record Push(PushMessage message, List<String> tokens) {}

    private final List<Push> sent = new CopyOnWriteArrayList<>();
    private final Set<String> rejected = new CopyOnWriteArraySet<>();

    @Override
    public Set<String> send(PushMessage message, List<String> tokens) {
        sent.add(new Push(message, List.copyOf(tokens)));
        return tokens.stream().filter(rejected::contains).collect(java.util.stream.Collectors.toSet());
    }

    /** Push reçus par ce jeton. */
    public List<Push> sentTo(String token) {
        return sent.stream().filter(push -> push.tokens().contains(token)).toList();
    }

    /** FCM refusera désormais ce jeton (appareil désinscrit). */
    public void reject(String token) {
        rejected.add(token);
    }
}
