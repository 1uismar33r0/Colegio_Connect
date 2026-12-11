package com.colegioconnect.accounts.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import com.colegioconnect.accounts.dto.RegisterRequest;
import com.colegioconnect.accounts.dto.ResendRequest;
import com.colegioconnect.accounts.repository.EmailCodeRepository;
import com.colegioconnect.accounts.repository.UserRepository;

class RegistrationAllowlistTest {

    @Test
    void sandboxModeRejectsOtherRegistrationBeforeDatabaseAccess() {
        UserRepository users = mock(UserRepository.class);
        EmailCodeRepository codes = mock(EmailCodeRepository.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RegistrationService service = new RegistrationService(users, codes,
                mock(PasswordEncoder.class), mock(ApplicationEventPublisher.class), jdbc, true,
                "owner@upr.edu");

        assertThatThrownBy(() -> service.register(new RegisterRequest("other@upr.edu", "synthetic-pass", null)))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> org.assertj.core.api.Assertions.assertThat(
                        ((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        var company = new RegisterRequest.Company("Synthetic company", "Synthetic description");
        assertThatThrownBy(() -> service.register(new RegisterRequest("company@example.test", "synthetic-pass", company)))
                .isInstanceOfSatisfying(ResponseStatusException.class, e ->
                        org.assertj.core.api.Assertions.assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        verifyNoInteractions(users, codes, jdbc);
    }

    @Test
    void sandboxModeRejectsOtherResendBeforeDatabaseAccess() {
        UserRepository users = mock(UserRepository.class);
        EmailCodeRepository codes = mock(EmailCodeRepository.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RegistrationService service = new RegistrationService(users, codes,
                mock(PasswordEncoder.class), mock(ApplicationEventPublisher.class), jdbc, true,
                "OWNER@upr.edu");

        assertThatThrownBy(() -> service.resend(new ResendRequest("other@upr.edu")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> org.assertj.core.api.Assertions.assertThat(
                        ((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        verifyNoInteractions(users, codes, jdbc);
    }
}
