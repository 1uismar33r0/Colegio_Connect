package com.colegioconnect.notifications;

import org.springframework.transaction.event.TransactionalEventListener;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    // Anything shaped like an email address, e.g. inside an SMTP error message
    private static final Pattern EMAIL_LIKE = Pattern.compile("[^\\s@<>\"',;:=\\[\\]()]+@[^\\s@<>\"',;:=\\[\\]()]+");

    private static final int MAX_ERROR_LENGTH = 300;

    private final EmailSender sender;

    public NotificationService(EmailSender sender) {
        this.sender = sender;
    }

    public void sendInvitation(String email, String registrationUrl) {
        String body = "You are invited to Colegio Connect. Open " + registrationUrl
                + " and create a UPRM account using this address. Choose your own password and verify"
                + " the code sent to you. Never share your code or password. You may ignore this invitation.";
        deliver("account-invitation", new EmailMessage(email, "Join Colegio Connect", body));
    }

    public void sendVerificationCode(String email, String code, Duration lifetime) {
        deliver("verification-code", EmailTemplates.verificationCode(email, code, lifetime));
    }

    @TransactionalEventListener
    public void companyDecision(CompanyDecisionNotice notice) {
        String body = notice.organization() + " registration: " + notice.decision()
                + (notice.reason() == null ? "" : "\nReason: " + notice.reason());
        try {
            deliver("company-decision", new EmailMessage(notice.email(), "Colegio Connect company decision", body));
        } catch (EmailDeliveryException ignored) {
            // Delivery was logged. The owner can also read the decision on the dashboard.
        }
    }

    @TransactionalEventListener
    public void applicationChanged(ApplicationNotice notice) {
        try {
            deliver("application-update", new EmailMessage(notice.recipient(), "Colegio Connect application update",
                    "Sign in to Colegio Connect to view your application updates."));
        } catch (EmailDeliveryException ignored) {
            // The dashboard is authoritative. The delivery adapter logs a masked failure.
        }
    }

    @TransactionalEventListener
    public void interestReceived(InterestReceived notice) {
        try {
            deliver("interest-received", new EmailMessage(notice.recipient(),
                    "Colegio Connect: Express Interest received",
                    "A company offered support. Sign in and open Sponsorship requests in your student dashboard."));
        } catch (EmailDeliveryException ignored) {
            // Already logged with a masked address. Continue delivery to other members.
        }
    }

    private void deliver(String template, EmailMessage message) {
        String provider = sender.getClass().getSimpleName();
        String recipient = mask(message.to());
        try {
            sender.send(message);
            log.info("Email delivery SUCCESS template={} provider={} to={}", template, provider, recipient);
        } catch (RuntimeException e) {
            // Provider errors (e.g. MailSendException) often list recipient addresses, so only a
            // redacted message is logged and the original exception is not passed on.
            log.error("Email delivery FAILURE template={} provider={} to={} error={}: {}",
                    template, provider, recipient, e.getClass().getSimpleName(), summary(e.getMessage()));
            throw new EmailDeliveryException(template, provider);
        }
    }

    static String mask(String email) {
        // Even rejected input reaches the failure log. Never echo extra recipients or line breaks.
        if (email == null || !EMAIL_LIKE.matcher(email).matches()
                || email.chars().anyMatch(Character::isISOControl)) {
            return "***";
        }
        int at = email.indexOf('@');
        return email.charAt(0) + "***" + email.substring(at);
    }

    /**
     * First line of a provider error, redacted and capped. MailSendException messages embed the
     * stack traces of every failed message, which would otherwise flood the log.
     */
    static String summary(String message) {
        String redacted = redact(message).strip();
        int newline = redacted.indexOf('\n');
        String firstLine = (newline >= 0 ? redacted.substring(0, newline) : redacted).strip();
        return firstLine.length() > MAX_ERROR_LENGTH ? firstLine.substring(0, MAX_ERROR_LENGTH) + "…" : firstLine;
    }

    /** Masks every email-shaped part of a message. */
    static String redact(String text) {
        if (text == null) {
            return "";
        }
        return EMAIL_LIKE.matcher(text).replaceAll(match -> Matcher.quoteReplacement(mask(match.group())));
    }

}
