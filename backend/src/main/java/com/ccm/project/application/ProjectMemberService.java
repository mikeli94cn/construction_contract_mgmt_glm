package com.ccm.project.application;

import com.ccm.identity.application.UserQueryService;
import com.ccm.identity.application.UserSummary;
import com.ccm.project.api.dto.ProjectDtos.ProjectMemberRequest;
import com.ccm.project.api.dto.ProjectDtos.ProjectMemberResponse;
import com.ccm.project.api.dto.ProjectDtos.ProjectMemberRoleRequest;
import com.ccm.project.domain.Project;
import com.ccm.project.domain.ProjectMember;
import com.ccm.project.domain.ProjectRepository;
import com.ccm.project.domain.ProjectRole;
import com.ccm.project.domain.event.ProjectMemberAddedEvent;
import com.ccm.project.domain.event.ProjectMemberRemovedEvent;
import com.ccm.project.domain.event.ProjectMemberRoleChangedEvent;
import com.ccm.shared.error.BusinessException;
import com.ccm.shared.error.ErrorCodes;
import com.ccm.shared.error.NotFoundException;
import com.ccm.shared.security.CurrentUser;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Project membership use cases. Users are validated and rendered through the identity
 * module's {@link UserQueryService} (cross-module read model); membership invariants
 * ("at least one manager", "member at most once", "only while ACTIVE") live in the
 * {@link Project} aggregate.
 */
@Service
public class ProjectMemberService {

    private final ProjectRepository projects;
    private final ProjectAccessService access;
    private final UserQueryService userQueries;
    private final ApplicationEventPublisher events;

    public ProjectMemberService(ProjectRepository projects, ProjectAccessService access,
                                UserQueryService userQueries, ApplicationEventPublisher events) {
        this.projects = projects;
        this.access = access;
        this.userQueries = userQueries;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<ProjectMemberResponse> list(Long projectId, CurrentUser actor) {
        Project project = access.requireReadable(projectId, actor);
        Map<Long, UserSummary> users = userQueries.findUsers(project.getOrganizationId(),
                project.getMembers().stream().map(ProjectMember::getUserId).toList());
        return project.getMembers().stream()
                .sorted(Comparator.comparing(ProjectMember::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(member -> ProjectDtoMapper.toResponse(member, users.get(member.getUserId())))
                .toList();
    }

    @Transactional
    public ProjectMemberResponse add(Long projectId, ProjectMemberRequest request, CurrentUser actor) {
        Project project = access.requireWritable(projectId, actor);
        UserSummary user = userQueries.findUsers(project.getOrganizationId(), List.of(request.userId()))
                .get(request.userId());
        if (user == null) {
            // Unknown ids and users of other organizations are indistinguishable on purpose.
            throw new NotFoundException("User", request.userId());
        }
        if (!user.isActive()) {
            throw new BusinessException(ErrorCodes.INVALID_STATE,
                    "User '%s' is deactivated and cannot be added".formatted(user.username()));
        }
        project.addMember(user.id(), request.projectRole());
        project = projects.save(project);
        ProjectMember member = project.findMember(user.id()).orElseThrow();
        events.publishEvent(new ProjectMemberAddedEvent(project.getId(), user.id(), member.getRole(),
                Instant.now()));
        return ProjectDtoMapper.toResponse(member, user);
    }

    @Transactional
    public ProjectMemberResponse changeRole(Long projectId, Long userId, ProjectMemberRoleRequest request,
                                            CurrentUser actor) {
        Project project = access.requireWritable(projectId, actor);
        ProjectRole from = project.findMember(userId).map(ProjectMember::getRole)
                .orElseThrow(() -> new NotFoundException("Member", userId));
        project.changeMemberRole(userId, request.projectRole());
        project = projects.save(project);
        events.publishEvent(new ProjectMemberRoleChangedEvent(project.getId(), userId, from,
                request.projectRole(), Instant.now()));
        ProjectMember member = project.findMember(userId).orElseThrow();
        return ProjectDtoMapper.toResponse(member, lookup(project.getOrganizationId(), userId));
    }

    @Transactional
    public void remove(Long projectId, Long userId, CurrentUser actor) {
        Project project = access.requireWritable(projectId, actor);
        project.removeMember(userId);
        project = projects.save(project);
        events.publishEvent(new ProjectMemberRemovedEvent(project.getId(), userId, Instant.now()));
    }

    private UserSummary lookup(Long organizationId, Long userId) {
        return userQueries.findUsers(organizationId, List.of(userId)).get(userId);
    }
}
