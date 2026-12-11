package com.colegioconnect.moderation;

import java.util.UUID;

import com.colegioconnect.roles.RoleAdminStateRepository;

import com.colegioconnect.accounts.entity.UserStatus;
import com.colegioconnect.audit.*;
import com.colegioconnect.listings.ListingLifecycleService;
import com.colegioconnect.security.AuthorizationPolicy;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountRestrictionService {
    public enum RestrictionAction { SUSPEND, CLEAR_POSTER_FLAG }
    @Schema(requiredProperties = {"status", "reviewRequired"})
    public record AccountRestrictions(UserStatus status, boolean reviewRequired) {}

    private final JdbcTemplate jdbc;
    private final AuthorizationPolicy authorization;
    private final ListingLifecycleService lifecycle;
    private final AuditService audit;
    private final RoleAdminStateRepository roleState;

    public AccountRestrictionService(JdbcTemplate jdbc, AuthorizationPolicy authorization,
                                    ListingLifecycleService lifecycle, AuditService audit, RoleAdminStateRepository roleState) {
        this.roleState = roleState;
        this.jdbc = jdbc;
        this.authorization = authorization;
        this.lifecycle = lifecycle;
        this.audit = audit;
    }

    public AccountRestrictions read(UUID id) {
        return jdbc.query("SELECT status, listing_review_required FROM users WHERE id=?",
                (rs, row) -> new AccountRestrictions(UserStatus.valueOf(rs.getString(1)), rs.getBoolean(2)), id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found."));
    }

    @Transactional
    public AccountRestrictions change(UUID actor, UUID id, RestrictionAction action) {
        if (action == RestrictionAction.CLEAR_POSTER_FLAG) {
            lifecycle.clearPosterFlag(actor, id);
        } else if (action == RestrictionAction.SUSPEND) {
            roleState.lock();
            if (!authorization.canModerateUser(actor)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            if (actor.equals(id)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot suspend yourself.");
            int changed = jdbc.update("UPDATE users SET status='SUSPENDED' WHERE id=? AND status='ACTIVE'", id);
            if (!authorization.canModerateUser(actor)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            if (changed == 0) {
                read(id);
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This account is already suspended.");
            }
            audit.record(actor, AuditAction.ACCOUNT_SUSPENDED, AuditTargetType.USER, id);
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an account action.");
        }
        return read(id);
    }
}
