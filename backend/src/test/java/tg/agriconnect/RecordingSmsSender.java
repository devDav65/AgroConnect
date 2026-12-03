package tg.agriconnect;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tg.agriconnect.notification.SmsSender;

/** Fournisseur SMS des tests : garde les messages en mémoire pour les relire (ex. l'OTP). */
public class RecordingSmsSender implements SmsSender {

    public record Sms(String phoneE164, String message) {}

    private static final Pattern OTP = Pattern.compile("\\b(\\d{6})\\b");

    private final List<Sms> sent = new CopyOnWriteArrayList<>();

    @Override
    public void send(String phoneE164, String message) {
        sent.add(new Sms(phoneE164, message));
    }

    public List<Sms> sentTo(String phoneE164) {
        return sent.stream().filter(sms -> sms.phoneE164().equals(phoneE164)).toList();
    }

    /** Dernier code à 6 chiffres envoyé à ce numéro. */
    public Optional<String> lastOtpFor(String phoneE164) {
        List<Sms> messages = sentTo(phoneE164);
        for (int i = messages.size() - 1; i >= 0; i--) {
            Matcher matcher = OTP.matcher(messages.get(i).message());
            if (matcher.find()) {
                return Optional.of(matcher.group(1));
            }
        }
        return Optional.empty();
    }
}
