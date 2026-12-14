package com.colegioconnect.notifications;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Properties;
import java.util.function.Supplier;

import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** Submit once per notification. An interrupted send may already have reached Gmail. */
@Component
@ConditionalOnProperty(name = "app.mail.provider", havingValue = "gmail")
public final class GmailEmailSender implements EmailSender {
    private static final URI TOKEN = URI.create("https://oauth2.googleapis.com/token");
    private static final URI SEND = URI.create("https://gmail.googleapis.com/gmail/v1/users/me/messages/send");
    private static final Duration TIMEOUT = Duration.ofSeconds(15);

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final ObjectMapper json = new ObjectMapper();
    private final Session session;
    private final InternetAddress from;
    private final URI tokenEndpoint;
    private final URI sendEndpoint;
    private final Supplier<Instant> now;
    private final String grant;

    // Guarded by this. Never hold the refresh lock during message delivery.
    private String accessToken;
    private Instant refreshAt;

    @Autowired
    public GmailEmailSender(@Value("${GMAIL_CLIENT_ID:}") String clientId,
            @Value("${GMAIL_CLIENT_SECRET:}") String secret,
            @Value("${GMAIL_REFRESH_TOKEN:}") String refreshToken,
            @Value("${APP_MAIL_FROM:}") String from) {
        this(clientId, secret, refreshToken, from, TOKEN, SEND, Instant::now);
    }

    // Only tests substitute loopback endpoints or a controllable clock.
    GmailEmailSender(String clientId, String secret, String refreshToken, String from,
            URI tokenEndpoint, URI sendEndpoint, Supplier<Instant> now) {
        this.from = mailbox(from);
        // Generate Message-ID using the sender domain, without looking up the container hostname.
        var properties = new Properties();
        properties.setProperty("mail.from", from);
        this.session = Session.getInstance(properties);
        this.tokenEndpoint = tokenEndpoint;
        this.sendEndpoint = sendEndpoint;
        this.now = now;
        grant = "grant_type=refresh_token&client_id=" + credential(clientId)
                + "&client_secret=" + credential(secret) + "&refresh_token=" + credential(refreshToken);
    }

    private static String credential(String value) {
        if (value == null || value.isBlank() || value.chars().anyMatch(c ->
                Character.isISOControl(c) || Character.isWhitespace(c))) {
            throw new IllegalArgumentException("Missing or invalid Gmail OAuth configuration");
        }
        return URLEncoder.encode(value, UTF_8);
    }

    private static InternetAddress mailbox(String value) {
        if (value == null || value.isBlank() || value.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid Gmail mailbox");
        }
        try {
            var address = new InternetAddress(value, true);
            if (!address.isGroup() && value.equals(address.getAddress())) {
                address.validate();
                return address;
            }
        } catch (AddressException ignored) {
            // Jakarta Mail includes the original address in parse errors.
        }
        throw new IllegalArgumentException("Expected a single mailbox");
    }

    @Override
    public void send(EmailMessage message) {
        String body = encode(message);
        String token = token();
        var request = HttpRequest.newBuilder(sendEndpoint).timeout(TIMEOUT)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        int status = exchange(request, HttpResponse.BodyHandlers.discarding()).statusCode();
        if (status == 401) {
            synchronized (this) {
                // A delayed 401 must not invalidate a newer grant.
                if (token == accessToken) accessToken = null;
            }
        }
        if (status != 200) throw new IllegalStateException("Gmail submission failed (HTTP " + status + ")");
    }

    private String encode(EmailMessage message) {
        if (message.subject() == null || message.subject().chars().anyMatch(Character::isISOControl)
                || message.body() == null) {
            throw new IllegalArgumentException("Invalid Gmail message");
        }
        try {
            var mime = new MimeMessage(session);
            mime.setFrom(from);
            mime.setRecipient(Message.RecipientType.TO, mailbox(message.to()));
            mime.setSubject(message.subject(), UTF_8.name());
            mime.setText(message.body(), UTF_8.name());
            mime.setHeader("Content-Transfer-Encoding", "base64");
            var bytes = new ByteArrayOutputStream();
            mime.writeTo(bytes);
            String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
            return json.writeValueAsString(Map.of("raw", raw));
        } catch (MessagingException | IOException | JacksonException ignored) {
            throw new IllegalStateException("Gmail message encoding failed");
        }
    }

    private synchronized String token() {
        Instant start = now.get();
        if (accessToken != null && start.isBefore(refreshAt)) return accessToken;

        var request = HttpRequest.newBuilder(tokenEndpoint).timeout(TIMEOUT)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(grant)).build();
        var response = exchange(request, HttpResponse.BodyHandlers.ofString(UTF_8));
        if (response.statusCode() != 200) {
            throw new IllegalStateException("Gmail authorization failed (HTTP " + response.statusCode() + ")");
        }
        try {
            var data = json.readTree(response.body());
            String value = data.path("access_token").asString("");
            long seconds = data.path("expires_in").asLong(0);
            if ("Bearer".equalsIgnoreCase(data.path("token_type").asString(""))
                    && value.matches("[A-Za-z0-9._~+/\\-]+=*") && seconds > 0 && seconds <= 86400) {
                refreshAt = start.plusSeconds(seconds - Math.min(60, seconds / 2));
                accessToken = value;
                return value;
            }
        } catch (JacksonException ignored) {
            // Never propagate a provider payload, even on malformed JSON.
        }
        throw new IllegalStateException("Invalid Gmail authorization response");
    }

    private <T> HttpResponse<T> exchange(HttpRequest request, HttpResponse.BodyHandler<T> handler) {
        try {
            return client.send(request, handler);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Gmail request interrupted");
        } catch (IOException ignored) {
            throw new IllegalStateException("Gmail connection failed");
        }
    }
}
