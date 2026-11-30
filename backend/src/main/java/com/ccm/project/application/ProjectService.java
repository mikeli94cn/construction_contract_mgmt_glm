package com.ccm.project.application;

import com.ccm.project.api.dto.ProjectDtos.ProjectCreateRequest;
import com.ccm.project.api.dto.ProjectDtos.ProjectResponse;
import com.ccm.project.api.dto.ProjectDtos.ProjectStatusRequest;
import com.ccm.project.api.dto.ProjectDtos.ProjectUpdateRequest;
import com.ccm.project.domain.Project;
import com.ccm.project.domain.ProjectDependencyChecker;
import com.ccm.project.domain.ProjectQuery;
import com.ccm.project.domain.ProjectRepository;
import com.ccm.project.domain.ProjectRole;
import com.ccm.project.domain.ProjectStatus;
import com.ccm.project.domain.event.ProjectCreatedEvent;
import com.ccm.project.domain.event.ProjectStatusChangedEvent;
import com.ccm.shared.api.PageDTO;
import com.ccm.shared.error.BusinessException;
import com.ccm.shared.error.ErrorCodes;
import com.ccm.shared.error.UnauthorizedException;
import com.ccm.shared.money.Money;
import com.ccm.shared.security.CurrentUser;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Project use cases: create, search (row-level visibility), read, update (optimistic
 * locking), status changes and cancellation. Authorization is delegated to
 * {@link ProjectAccessService}; business rules live in the {@link Project} aggregate.
 */
@Service
public class ProjectService {

    private final ProjectRepository projects;
    private final ProjectAccessService access;
    private final ProjectDependencyChecker dependencies;
    private final ApplicationEventPublisher events;

    public ProjectService(ProjectRepository projects, ProjectAccessService access,
                          ProjectDependencyChecker dependencies, ApplicationEventPublisher events) {
        this.projects = projects;
        this.access = access;
        this.dependencies = dependencies;
        this.events = events;
    }

    @Transactional
    public ProjectResponse create(ProjectCreateRequest request, CurrentUser actor) {
        access.requireProjectCreator(actor);
        Project project = new Project(requireOrganization(actor));
        project.updateDetails(request.code(), request.name(), request.owner(), request.location(),
                request.startDate(), request.plannedEndDate(),
                budgetOf(request.budgetAmount(), request.budgetCurrency()), request.description());
        assertCodeAvailable(project.getOrganizationId(), project.getCode());

        // The creator is responsible for the project from the start.
        project.addMember(actor.userId(), ProjectRole.MANAGER);
        project = projects.save(project);

        events.publishEvent(new ProjectCreatedEvent(project.getId(), project.getCode(), project.getName(),
                project.getOrganizationId(), actor.userId(), Instant.now()));
        return ProjectDtoMapper.toResponse(project, ProjectRole.MANAGER, true);
    }

    /** Administrators see every project of their organization; everyone else only their own memberships. */
    @Transactional(readOnly = true)
    public PageDTO<ProjectResponse> search(String keyword, ProjectStatus status, Pageable pageable,
                                           CurrentUser actor) {
        ProjectQuery query = new ProjectQuery(requireOrganization(actor),
                access.isAdmin(actor) ? null : actor.userId(), keyword, status);
        Page<Project> page = projects.search(query, pageable);

        Map<Long, ProjectRole> roles = projects.findMemberRoles(actor.userId(),
                page.getContent().stream().map(Project::getId).toList());
        List<ProjectResponse> content = page.getContent().stream()
                .map(p -> ProjectDtoMapper.toResponse(p, roles.get(p.getId()),
                        access.canWrite(p, actor, roles.get(p.getId()))))
                .toList();
        return PageDTO.of(content, page.getNumber(), page.getSize(), page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ProjectResponse get(Long id, CurrentUser actor) {
        Project project = access.requireReadable(id, actor);
        return toResponse(project, actor);
    }

    /** Full update of the details; the request must carry the version the caller loaded. */
    @Transactional
    public ProjectResponse update(Long id, ProjectUpdateRequest request, CurrentUser actor) {
        Project project = access.requireWritable(id, actor);
        long currentVersion = project.getVersion() == null ? 0L : project.getVersion();
        if (request.version() != currentVersion) {
            throw new BusinessException(ErrorCodes.VERSION_CONFLICT,
                    "The project was modified by someone else. Reload and retry.");
        }
        Money budget = budgetOf(request.budgetAmount(), request.budgetCurrency());
        String code = request.code().trim();
        if (!code.equals(project.getCode())) {
            assertCodeAvailable(project.getOrganizationId(), code);
        }
        project.updateDetails(code, request.name(), request.owner(), request.location(),
                request.startDate(), request.plannedEndDate(), budget, request.description());
        project = projects.save(project);
        return toResponse(project, actor);
    }

    /** ACTIVE → COMPLETED, or reopen a COMPLETED project. Cancelling is {@link #cancel}. */
    @Transactional
    public ProjectResponse updateStatus(Long id, ProjectStatusRequest request, CurrentUser actor) {
        ProjectStatus target = parseStatus(request.status());
        Project project = access.requireWritable(id, actor);
        ProjectStatus from = project.getStatus();
        project.changeStatus(target);
        project = projects.save(project);
        if (from != target) {
            events.publishEvent(new ProjectStatusChangedEvent(project.getId(), from, target, Instant.now()));
        }
        return toResponse(project, actor);
    }

    /** DELETE = cancel. Refused while the project still has contracts. */
    @Transactional
    public void cancel(Long id, CurrentUser actor) {
        Project project = access.requireWritable(id, actor);
        if (project.getStatus() == ProjectStatus.CANCELLED) {
            throw new BusinessException(ErrorCodes.INVALID_STATE,
                    "Project %s is already cancelled".formatted(project.getCode()));
        }
        if (dependencies.hasContracts(id)) {
            throw new BusinessException(ErrorCodes.INVALID_STATE,
                    "Project %s has contracts and cannot be cancelled".formatted(project.getCode()));
        }
        ProjectStatus from = project.getStatus();
        project.changeStatus(ProjectStatus.CANCELLED);
        project = projects.save(project);
        events.publishEvent(new ProjectStatusChangedEvent(project.getId(), from, ProjectStatus.CANCELLED,
                Instant.now()));
    }

    // -- helpers -----------------------------------------------------------------------------

    private ProjectResponse toResponse(Project project, CurrentUser actor) {
        ProjectRole role = project.membershipRoleOf(actor.userId());
        return ProjectDtoMapper.toResponse(project, role, access.canWrite(project, actor, role));
    }

    private void assertCodeAvailable(Long organizationId, String code) {
        if (projects.existsByOrganizationIdAndCode(organizationId, code)) {
            throw new BusinessException(ErrorCodes.DUPLICATE,
                    "Project code '%s' already exists in this organization".formatted(code));
        }
    }

    /** Budget is optional; when an amount is given its currency must be too. */
    static Money budgetOf(BigDecimal amount, String currency) {
        if (amount == null) {
            return null;
        }
        if (currency == null || currency.isBlank()) {
            throw BusinessException.validation("budgetCurrency is required when budgetAmount is set");
        }
        return Money.parse(amount, currency);
    }

    private static ProjectStatus parseStatus(String value) {
        final ProjectStatus target;
        try {
            target = ProjectStatus.valueOf(value.trim());
        } catch (IllegalArgumentException e) {
            throw BusinessException.validation("status must be one of ACTIVE, COMPLETED");
        }
        if (target == ProjectStatus.CANCELLED) {
            throw BusinessException.validation("Cancelling is only possible with DELETE /api/v1/projects/{id}");
        }
        return target;
    }

    private static Long requireOrganization(CurrentUser actor) {
        if (actor.organizationId() == null) {
            throw new UnauthorizedException(ErrorCodes.UNAUTHORIZED,
                    "Your account is not assigned to an organization");
        }
        return actor.organizationId();
    }
}
