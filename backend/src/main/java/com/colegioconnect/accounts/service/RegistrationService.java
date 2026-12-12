package com.colegioconnect.accounts.service;

import java.sql.SQLException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.colegioconnect.accounts.dto.RegisterRequest;
import com.colegioconnect.accounts.dto.ResendRequest;
import com.colegioconnect.accounts.dto.VerifyRequest;
import com.colegioconnect.accounts.entity.AccountType;
import com.colegioconnect.accounts.entity.EmailCode;
import com.colegioconnect.accounts.entity.User;
import com.colegioconnect.accounts.repository.EmailCodeRepository;
import com.colegioconnect.accounts.repository.UserRepository;
import com.colegioconnect.notifications.VerificationCodeRequested;

@Service
public class RegistrationService {

    static final String UPRM_DOMAIN = "@upr.edu";
    static final Duration CODE_LIFETIME = Duration.ofMinutes(10);
    static final int MAX_ATTEMPTS = 5;
    static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    static final int MAX_CODES_PER_HOUR = 5;
    private static final int BCRYPT_MAX_BYTES = 72;

    private static final String INVALID_CODE = "Invalid or expired code. Request a new one.";

    private final UserRepository userRepository;
    private final EmailCodeRepository emailCodeRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;
    private final JdbcTemplate jdbc;
    private final SecureRandom random = new SecureRandom();
    private final boolean registrationEnabled;
    private final String allowedEmail;

    public RegistrationService(UserRepository userRepository,
                               EmailCodeRepository emailCodeRepository,
                               PasswordEncoder passwordEncoder,
                               ApplicationEventPublisher events, JdbcTemplate jdbc,
                               @Value("${app.registration.enabled:true}") boolean registrationEnabled,
                               @Value("${app.registration.allowed-email:}") String allowedEmail) {
        this.jdbc = jdbc;
        this.userRepository = userRepository;
        this.emailCodeRepository = emailCodeRepository;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
        this.registrationEnabled = registrationEnabled;
        this.allowedEmail = allowedEmail.trim().toLowerCase();
    }

    @Transactional
    public void register(RegisterRequest request) {
        requireRegistrationEnabled();
        String email = normalize(request.email());

        requireAllowedEmail(email);

        if (request.company() == null && !email.endsWith(UPRM_DOMAIN)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Only UPRM institutional emails (" + UPRM_DOMAIN + ") can register.");
        }
        if (request.password().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is too long.");
        }
        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered.");
        }

        String passwordHash = passwordEncoder.encode(request.password());
        AccountType type = request.company() == null ? AccountType.UPRM_MEMBER : AccountType.EXTERNAL_ORGANIZATION;
        User user;
        try {
            user = userRepository.saveAndFlush(new User(email, passwordHash, type));
        } catch (DataIntegrityViolationException ex) {
            if (ex.getMostSpecificCause() instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered.");
            }
            throw ex;
        }
        if (request.company() != null) {
            jdbc.update("INSERT INTO company_registration_details(user_id, name, description) VALUES (?, ?, ?)",
                    user.getId(), request.company().name().strip(), request.company().description().strip());
        }

        sendNewCode(user);
    }

    // noRollbackFor: a wrong code must still count as an attempt
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public void verify(VerifyRequest request) {
        User user = userRepository.lockByEmail(normalize(request.email()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_CODE));

        if (user.isEmailVerified()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_CODE);
        }

        EmailCode emailCode = emailCodeRepository.findFirstByUserOrderByExpiresAtDesc(user)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_CODE));

        boolean used = emailCode.getUsedAt() != null;
        boolean expired = emailCode.getExpiresAt().isBefore(Instant.now());
        boolean tooManyAttempts = emailCode.getAttempts() >= MAX_ATTEMPTS;

        if (used || expired || tooManyAttempts) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_CODE);
        }

        if (!passwordEncoder.matches(request.code(), emailCode.getCodeHash())) {
            emailCode.addAttempt();
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_CODE);
        }

        emailCode.markUsed();
        user.setEmailVerified(true);
        // US1: a verified UPRM member gets UPRM (Student) permissions. Company accounts don't.
        if (user.getAccountType() == AccountType.UPRM_MEMBER) {
            jdbc.update("INSERT INTO role_assignments(user_id, role) VALUES (?, 'STUDENT') ON CONFLICT DO NOTHING",
                    user.getId());
        }
        jdbc.update("""
                WITH application AS (
                    INSERT INTO organizations(name, org_type, approval_status)
                    SELECT name, 'EXTERNAL_COMPANY', 'PENDING' FROM company_registration_details
                    WHERE user_id = ? AND organization_id IS NULL
                    RETURNING id
                ), verified AS (
                    UPDATE company_registration_details SET organization_id = application.id
                    FROM application WHERE user_id = ? RETURNING organization_id, user_id
                )
                INSERT INTO company_application_owners(organization_id, user_id) SELECT organization_id, user_id FROM verified
                """, user.getId(), user.getId());
    }

    @Transactional
    public void resend(ResendRequest request) {
        requireRegistrationEnabled();
        String email = normalize(request.email());
        requireAllowedEmail(email);
        User user = userRepository.findByEmail(email).orElse(null);

        // Do nothing for unknown or verified emails, so nobody can find out which emails exist
        if (user == null || user.isEmailVerified()) {
            return;
        }

        Instant now = Instant.now();

        emailCodeRepository.findFirstByUserOrderByExpiresAtDesc(user).ifPresent(last -> {
            if (last.getCreatedAt().isAfter(now.minus(RESEND_COOLDOWN))) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "Wait a minute before requesting a new code.");
            }
        });

        long codesLastHour = emailCodeRepository.countByUserAndCreatedAtAfter(user, now.minus(Duration.ofHours(1)));
        if (codesLastHour >= MAX_CODES_PER_HOUR) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many codes requested. Try again later.");
        }

        sendNewCode(user);
    }

    private void requireRegistrationEnabled() {
        if (!registrationEnabled) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Registration is unavailable in this staging environment.");
        }
    }

    private void requireAllowedEmail(String email) {
        if (!allowedEmail.isEmpty() && !allowedEmail.equals(email)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Registration is unavailable in this staging environment.");
        }
    }

    private void sendNewCode(User user) {
        String code = String.format("%06d", random.nextInt(1_000_000));
        String codeHash = passwordEncoder.encode(code);
        emailCodeRepository.save(new EmailCode(user, codeHash, Instant.now().plus(CODE_LIFETIME)));

        // Sent by VerificationEmailListener after this transaction commits
        events.publishEvent(new VerificationCodeRequested(user.getEmail(), code, CODE_LIFETIME));
    }

    private String normalize(String email) {
        return email.trim().toLowerCase();
    }
}
