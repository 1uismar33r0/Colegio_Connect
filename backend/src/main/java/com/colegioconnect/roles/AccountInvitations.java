package com.colegioconnect.roles;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.colegioconnect.accounts.repository.UserRepository;
import com.colegioconnect.notifications.EmailDeliveryException;
import com.colegioconnect.notifications.NotificationService;

@Service
public class AccountInvitations {
    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final NotificationService notifications;
    private final String registrationUrl;

    public AccountInvitations(UserRepository users, JdbcTemplate jdbc, NotificationService notifications,
                              @Value("${app.registration-url:}") String registrationUrl) {
        this.users = users;
        this.jdbc = jdbc;
        this.notifications = notifications;
        this.registrationUrl = registrationUrl;
    }

    // No bearer credentials or pre-created accounts. The recipient registers and proves mailbox ownership.
    @Transactional
    public void invite(String address) {
        String email = address.strip().toLowerCase(Locale.ROOT);
        if (!email.endsWith("@upr.edu")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use an institutional @upr.edu address.");
        }
        if (!configured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Invitation delivery is unavailable.");
        }
        if (users.existsByEmail(email)) return;
        jdbc.update("DELETE FROM invitation_cooldowns WHERE expires_at <= CURRENT_TIMESTAMP");
        int reserved = jdbc.update("""
                INSERT INTO invitation_cooldowns (recipient_digest, expires_at)
                VALUES (sha256(convert_to(?, 'UTF8')), CURRENT_TIMESTAMP + INTERVAL '1 hour')
                ON CONFLICT DO NOTHING
                """, email);
        if (reserved == 0) return;
        try {
            notifications.sendInvitation(email, registrationUrl);
        } catch (EmailDeliveryException failure) {
            // Roll back the reservation so a failed delivery can be retried.
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Invitation delivery is unavailable.");
        }
    }

    private boolean configured() {
        try {
            URI url = URI.create(registrationUrl);
            return url.getHost() != null && url.getUserInfo() == null && url.getQuery() == null
                    && url.getFragment() == null && "/register".equals(url.getRawPath())
                    && ("https".equals(url.getScheme()) || ("http".equals(url.getScheme())
                    && Set.of("localhost", "127.0.0.1").contains(url.getHost())));
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }
}
