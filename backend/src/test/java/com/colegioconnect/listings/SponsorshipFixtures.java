package com.colegioconnect.listings;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import com.colegioconnect.accounts.entity.User;
import com.colegioconnect.notifications.FakeEmailSender;
import com.colegioconnect.organizations.entity.ApprovalStatus;
import com.colegioconnect.organizations.entity.Role;

abstract class SponsorshipFixtures extends ListingLifecycleFixtures {
    @Autowired InterestService interests;
    @Autowired TeamPublishing teams;
    @Autowired FakeEmailSender mail;
    Publisher owner, sponsor;
    User peer, invited, unrelated;
    UUID project, request;

    @BeforeEach void pendingOffer() {
        mail.clear();
        owner = student();
        sponsor = company(ApprovalStatus.APPROVED);
        peer = activeVerifiedUser("member@upr.edu", Role.STUDENT);
        invited = activeVerifiedUser("invited@upr.edu", Role.STUDENT);
        unrelated = activeVerifiedUser("unrelated@upr.edu", Role.STUDENT);
        teams.invite(owner.id(), owner.team(), peer.getEmail());
        teams.accept(peer.getId(), owner.team(), "MemberAlias");
        teams.invite(owner.id(), owner.team(), invited.getEmail());
        project = teams.save(owner.id(), owner.team(), null, new TeamPublishing.ProjectDraft(
                "Water sensors","Monitoring streams","Lab access",FUTURE,0L));
        teams.transition(owner.id(),owner.team(),project,TeamPublishing.Command.SUBMIT,0);
        lifecycle.moderate(activeVerifiedUser("moderator@upr.edu", Role.MODERATOR).getId(),project,ListingModeration.APPROVE);
        request = interests.send(sponsor.id(), sponsor.org().getId(), project, "Equipment loans");
    }

    String requestState() {
        return jdbc.queryForObject("SELECT status FROM interest_requests WHERE id=?", String.class, request);
    }
}
