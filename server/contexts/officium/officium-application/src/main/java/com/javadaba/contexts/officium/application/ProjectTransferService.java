package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Project;
import com.javadaba.contexts.officium.domain.ProjectMember;
import com.javadaba.contexts.officium.domain.Team;
import com.javadaba.contexts.officium.domain.ports.OrganizationAccounts;
import com.javadaba.contexts.officium.domain.ports.ProjectMemberRepository;
import com.javadaba.contexts.officium.domain.ports.ProjectRepository;
import com.javadaba.contexts.officium.domain.ports.TeamRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Moving a project to an organization, or back to a person (JAVA-1010). The caller must run the project's
 * current owner (themself, or an organization they administer) and the new owner (themself, or an organization
 * they administer). The cards, documents and direct members go with it; the folder does not, because folders
 * belong to the old owner, and each team of the old owner that grants the project is copied to the new owner
 * (same name and members) and the grant moves to the copy. Every check runs before any write, and both owners'
 * seats are synced afterwards.
 */
@ApplicationScoped
public class ProjectTransferService {

    private final ProjectRepository projects;
    private final OrganizationAccounts organizations;
    private final SeatSync seats;
    private final CollaboratorQuotaService quota;
    private final ProjectMemberRepository members;
    private final TeamRepository teams;
    private final ActivityPublisher activity;

    public ProjectTransferService(ProjectRepository projects, OrganizationAccounts organizations, SeatSync seats,
            CollaboratorQuotaService quota, ProjectMemberRepository members, TeamRepository teams,
            ActivityPublisher activity) {
        this.projects = projects;
        this.organizations = organizations;
        this.seats = seats;
        this.quota = quota;
        this.members = members;
        this.teams = teams;
        this.activity = activity;
    }

    public void transfer(UUID caller, UUID projectId, UUID newOwner) {
        Project project = projects.findById(projectId).orElseThrow(ProjectTransferService::missing);
        UUID oldOwner = project.ownerAccountId();
        if (!acts(caller, oldOwner)) {
            throw missing();
        }
        if (!acts(caller, newOwner)) {
            throw OfficiumException.forbidden("not_target_owner", "You do not administer the new owner");
        }
        if (oldOwner.equals(newOwner)) {
            return;
        }
        if (project.isProtected()) {
            throw OfficiumException.conflict("project_protected", "This project never changes owner");
        }
        if (projects.existsKeyPrefix(newOwner, project.keyPrefix())) {
            throw OfficiumException.conflict("key_prefix_taken",
                    "The new owner already has a project with the key " + project.keyPrefix());
        }
        if (organizations.isOrganization(newOwner) && quota.capOf(newOwner) != null) {
            throw OfficiumException.forbidden("business_plan_required",
                    "An organization needs an active Business plan before a project moves into it");
        }
        Set<UUID> people = peopleOf(projectId);
        quota.requireRoomFor(newOwner, people);
        if (!projects.changeOwner(projectId, newOwner, project.version())) {
            throw OfficiumException.conflict("version_conflict", "The project changed, reload and try again");
        }
        moveTeamGrants(projectId, oldOwner, newOwner);
        activity.record(projectId, null, null, Actor.person(caller, "owner"), "project.transferred",
                "Project moved to a new owner", Instant.now());
        seats.sync(oldOwner);
        seats.sync(newOwner);
    }

    private Set<UUID> peopleOf(UUID projectId) {
        Set<UUID> people = new LinkedHashSet<>();
        members.listByProject(projectId).stream().map(ProjectMember::accountId).forEach(people::add);
        teams.grantsOnProject(projectId).forEach(grant -> people.add(grant.accountId()));
        return people;
    }

    /** A team belongs to its owner: the new owner gets a copy, and the grant on this project moves to it. */
    private void moveTeamGrants(UUID projectId, UUID oldOwner, UUID newOwner) {
        Set<String> taken = new LinkedHashSet<>();
        teams.listByOwner(newOwner).forEach(team -> taken.add(team.name()));
        Set<UUID> done = new LinkedHashSet<>();
        for (var grant : teams.grantsOnProject(projectId)) {
            if (!done.add(grant.teamId())) {
                continue;
            }
            Instant now = Instant.now();
            Team original = teams.findById(grant.teamId()).orElse(null);
            if (original == null || !original.ownerAccountId().equals(oldOwner)) {
                continue;
            }
            String name = original.name();
            while (taken.contains(name)) {
                name = name + " (2)";
            }
            taken.add(name);
            Team copy = teams.insert(new Team(UUID.randomUUID(), newOwner, name, original.description(), 0, now, now));
            teams.members(original.id())
                    .forEach(member -> teams.addMember(new Team.Member(copy.id(), member.accountId(), now)));
            teams.grant(new Team.Grant(copy.id(), projectId, grant.role(), now));
            teams.revoke(original.id(), projectId);
        }
    }

    private boolean acts(UUID caller, UUID owner) {
        return owner.equals(caller) || organizations.isAdmin(owner, caller);
    }

    private static OfficiumException missing() {
        return OfficiumException.notFound("project_not_found", "No such project");
    }
}
