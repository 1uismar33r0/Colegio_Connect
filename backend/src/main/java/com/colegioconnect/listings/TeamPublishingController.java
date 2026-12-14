package com.colegioconnect.listings;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/student/teams")
public class TeamPublishingController {
    private final TeamPublishing teams;

    TeamPublishingController(TeamPublishing teams) {
        this.teams = teams;
    }

    public record TeamName(@NotBlank @Size(max=100) String name) {}
    public record TeamInvite(@NotBlank @Email @Size(max=255) String email) {}
    public record TeamAlias(@NotBlank @Size(max=60) String alias) {}

    private UUID actor(Authentication auth) {
        return UUID.fromString(auth.getName());
    }

    @GetMapping
    public List<TeamPublishing.StudentTeam> myTeams(Authentication auth) {
        return teams.mine(actor(auth));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UUID createTeam(Authentication auth, @Valid @RequestBody TeamName body) {
        return teams.create(actor(auth), body.name());
    }

    @PostMapping("/{team}/invitations")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void inviteStudent(Authentication auth, @PathVariable UUID team, @Valid @RequestBody TeamInvite body) {
        teams.invite(actor(auth), team, body.email());
    }

    @PostMapping("/{team}/invitations/withdraw")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdrawInvitation(Authentication auth, @PathVariable UUID team, @Valid @RequestBody TeamInvite body) {
        teams.withdraw(actor(auth), team, body.email());
    }

    @PostMapping("/{team}/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void joinTeam(Authentication auth, @PathVariable UUID team, @Valid @RequestBody TeamAlias body) {
        teams.accept(actor(auth), team, body.alias());
    }

    @DeleteMapping("/{team}/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leaveTeam(Authentication auth, @PathVariable UUID team) {
        teams.leave(actor(auth), team);
    }

    @DeleteMapping("/{team}/members/{membership}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(Authentication auth, @PathVariable UUID team, @PathVariable UUID membership) {
        teams.remove(actor(auth), team, membership);
    }

    @PostMapping("/{team}/projects")
    @ResponseStatus(HttpStatus.CREATED)
    public UUID createProject(Authentication auth, @PathVariable UUID team,
                              @Valid @RequestBody TeamPublishing.ProjectDraft draft) {
        return teams.save(actor(auth), team, null, draft);
    }

    @PutMapping("/{team}/projects/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void editProject(Authentication auth, @PathVariable UUID team, @PathVariable UUID id,
                            @Valid @RequestBody TeamPublishing.ProjectDraft draft) {
        teams.save(actor(auth), team, id, draft);
    }

    @PostMapping("/{team}/projects/{id}/{action}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void projectAction(Authentication auth, @PathVariable UUID team, @PathVariable UUID id,
                              @PathVariable TeamPublishing.Command action, @RequestParam long version) {
        teams.transition(actor(auth), team, id, action, version);
    }
}
