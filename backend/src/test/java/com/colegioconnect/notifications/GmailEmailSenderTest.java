package com.colegioconnect.notifications;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(OutputCaptureExtension.class)
class GmailEmailSenderTest {
    private static final String FROM = "sender@example.test";
    private static final EmailMessage MESSAGE = new EmailMessage("student@upr.edu", "Verificación ✓", "¡Hola!\nCódigo 482913");
    private final AtomicInteger grants = new AtomicInteger();
    private final AtomicInteger sends = new AtomicInteger();
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.EPOCH);
    private volatile String form, auth, payload, contentType, tokenError;
    private volatile int status = 200;
    private HttpServer server;
    private GmailEmailSender sender;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/token", exchange -> {
            int n = grants.incrementAndGet();
            form = new String(exchange.getRequestBody().readAllBytes(), UTF_8);
            contentType = exchange.getRequestHeaders().getFirst("Content-Type");
            String response = tokenError == null
                    ? "{\"access_token\":\"access-" + n + "\",\"expires_in\":3600,\"token_type\":\"Bearer\"}"
                    : tokenError;
            byte[] bytes = response.getBytes(UTF_8);
            exchange.sendResponseHeaders(response.contains("invalid_grant") ? 400 : 200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.createContext("/send", exchange -> {
            sends.incrementAndGet();
            auth = exchange.getRequestHeaders().getFirst("Authorization");
            payload = new String(exchange.getRequestBody().readAllBytes(), UTF_8);
            if (status != 0) {
                byte[] bytes = (status == 200 ? "{\"id\":\"receipt\"}" : "secret-key access-1 482913").getBytes(UTF_8);
                exchange.getResponseHeaders().set("Location", "/send");
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        server.start();
        URI base = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        sender = new GmailEmailSender("test+id", "secret-key", "refresh&=", FROM,
                base.resolve("/token"), base.resolve("/send"), now::get);
    }

    @AfterEach void stop() { server.stop(0); }

    @Test void conditionalConfigurationAndMissingCredentials() {
        var runner = new ApplicationContextRunner().withUserConfiguration(GmailEmailSender.class);
        runner.run(ctx -> assertThat(ctx).doesNotHaveBean(EmailSender.class));
        runner.withPropertyValues("app.mail.provider=gmail", "GMAIL_CLIENT_ID=id",
                "GMAIL_CLIENT_SECRET=secret-key", "GMAIL_REFRESH_TOKEN=grant", "APP_MAIL_FROM=" + FROM)
                .run(ctx -> assertThat(ctx).hasSingleBean(EmailSender.class));
        assertThatIllegalArgumentException().isThrownBy(() -> new GmailEmailSender("", "key", "grant", FROM));
        assertThatIllegalArgumentException().isThrownBy(() -> new GmailEmailSender("id", " ", "grant", FROM));
        assertThatIllegalArgumentException().isThrownBy(() -> new GmailEmailSender("id", "key", null, FROM));
        assertThatIllegalArgumentException().isThrownBy(() -> new GmailEmailSender("id", "key", "grant", ""));
    }

    @Test void sendsUtf8MimeAndRefreshesBeforeExpiry() throws Exception {
        sender.send(MESSAGE);
        assertThat(form).contains("client_id=test%2Bid", "client_secret=secret-key",
                "refresh_token=refresh%26%3D", "grant_type=refresh_token");
        assertThat(contentType).startsWith("application/x-www-form-urlencoded");
        assertThat(auth).isEqualTo("Bearer access-1");
        String raw = new ObjectMapper().readTree(payload).get("raw").asString();
        assertThat(raw).matches("[A-Za-z0-9_-]+");
        var mime = new MimeMessage(Session.getInstance(new Properties()),
                new ByteArrayInputStream(Base64.getUrlDecoder().decode(raw)));
        assertThat(mime.getFrom()[0].toString()).isEqualTo(FROM);
        assertThat(mime.getAllRecipients()).hasSize(1);
        assertThat(mime.getAllRecipients()[0].toString()).isEqualTo(MESSAGE.to());
        assertThat(mime.getSubject()).isEqualTo(MESSAGE.subject());
        assertThat(mime.getMessageID()).endsWith("@example.test>");
        assertThat(mime.getContentType()).containsIgnoringCase("utf-8");
        assertThat(mime.getContent().toString().replace("\r\n", "\n")).isEqualTo(MESSAGE.body());
        now.set(Instant.EPOCH.plusSeconds(3000));
        sender.send(MESSAGE);
        assertThat(grants.get()).isOne();
        now.set(Instant.EPOCH.plusSeconds(3590));
        sender.send(MESSAGE);
        assertThat(auth).isEqualTo("Bearer access-2");
        assertThat(sends.get()).isEqualTo(3);
    }

    @Test void simultaneousSendsShareOneRefresh() throws Exception {
        var start = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var tasks = java.util.stream.IntStream.range(0, 12).mapToObj(i -> pool.submit(() -> {
                start.await();
                sender.send(MESSAGE);
                return true;
            })).toList();
            start.countDown();
            for (var task : tasks) assertThat(task.get(15, TimeUnit.SECONDS)).isTrue();
        }
        assertThat(grants.get()).isOne();
        assertThat(sends.get()).isEqualTo(12);
    }

    @ParameterizedTest
    @ValueSource(strings = {"a@example.test\r\nBcc: bad@example.test", "a@example.test,b@example.test",
            "Name <a@example.test>", "invalid", "group:a@example.test;"})
    void rejectsNonMailboxInputBeforeNetwork(String address) {
        assertThatIllegalArgumentException().isThrownBy(() -> new GmailEmailSender("id", "key", "grant", address));
        assertThatIllegalArgumentException().isThrownBy(() -> sender.send(new EmailMessage(address, "OK", "text")));
        assertThatIllegalArgumentException().isThrownBy(() ->
                sender.send(new EmailMessage(FROM, "Test\nBcc: other@example.test", "text")));
        assertThat(grants.get()).isZero();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 302, 401, 403, 429, 500, 503})
    void neverReplaysAnUncertainSendOrLogsPayload(int failure, CapturedOutput output) {
        status = failure;
        var notifications = new NotificationService(sender);
        assertThatThrownBy(() -> notifications.sendVerificationCode(MESSAGE.to(), "482913", Duration.ofMinutes(5)))
                .isInstanceOf(EmailDeliveryException.class).hasNoCause();
        assertThat(sends.get()).isOne();
        assertThat(output).contains("FAILURE").doesNotContain("secret-key", "access-1", "482913", MESSAGE.to(), "refresh&=");
        if (failure == 401) {
            status = 200;
            sender.send(MESSAGE);
            assertThat(auth).isEqualTo("Bearer access-2");
        }
    }

    @Test void rejectedRecipientCannotInjectLogLines(CapturedOutput output) {
        assertThatThrownBy(() -> new NotificationService(sender).sendVerificationCode(
                "student@upr.edu\r\nBcc: hidden@example.test", "482913", Duration.ofMinutes(5)))
                .isInstanceOf(EmailDeliveryException.class);
        assertThat(output).contains("FAILURE").doesNotContain("Bcc:", "hidden@example.test", "482913");
        assertThat(grants.get()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"invalid_grant secret-key", "not-json secret-key", "{}",
            "{\"token_type\":\"Bearer\",\"access_token\":\"secret-key\",\"expires_in\":0}",
            "{\"token_type\":\"Bearer\",\"access_token\":\"secret-key\\r\\n\",\"expires_in\":3600}"})
    void rejectsRevokedOrMalformedGrant(String error) {
        tokenError = error;
        assertThatThrownBy(() -> sender.send(MESSAGE)).isInstanceOf(IllegalStateException.class)
                .hasNoCause().hasMessageNotContaining("secret-key");
        assertThat(sends.get()).isZero();
    }

    @Test void existingNotificationsUseOneTransport() {
        var service = new NotificationService(sender);
        service.sendVerificationCode(MESSAGE.to(), "482913", Duration.ofMinutes(5));
        service.sendInvitation(MESSAGE.to(), "https://example.test/register");
        service.companyDecision(new CompanyDecisionNotice(MESSAGE.to(), "Lab", "APPROVED", null));
        service.applicationChanged(new ApplicationNotice(MESSAGE.to()));
        service.interestReceived(new InterestReceived(MESSAGE.to()));
        assertThat(sends.get()).isEqualTo(5);
        assertThat(grants.get()).isOne();
    }
}
