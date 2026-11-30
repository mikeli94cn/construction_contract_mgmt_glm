package com.ccm.project.application;

import com.ccm.project.domain.Project;
import com.ccm.project.domain.ProjectRepository;
import com.ccm.project.domain.ProjectRole;
import com.ccm.shared.error.ForbiddenException;
import com.ccm.shared.error.NotFoundException;
import com.ccm.shared.security.CurrentUser;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resource-level authorization for projects (layer 2 of the authorization model,
 * docs/ARCHITECTURE.md §2.4; RBAC roles are layer 1). Later modules (contracts, change
 * orders, payments…) reuse {@link #requireReadable} / {@link #requireWritable} to scope
 * their own objects to the project the caller may touch.
 *
 * <p>Rules:</p>
 * <ul>
 *   <li>ADMIN: every project of their own organization (decision A8);</li>
 *   <li>project member: may view; may modify only as project {@link ProjectRole#MANAGER};</li>
 *   <li>anyone else: no access — reported as "not found" so that the existence of a
 *       project is not disclosed to non-members.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class ProjectAccessService {

    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_CONTRACT_MANAGER = "CONTRACT_MANAGER";

    private final ProjectRepository projects;

    public ProjectAccessService(ProjectRepository projects) {
        this.projects = projects;
    }

    /** Loads a project the caller may view, or fails with 404. */
    public Project requireReadable(Long projectId, CurrentUser user) {
        Project project = load(projectId);
        if (!canRead(project, user)) {
            throw new NotFoundException("Project", projectId);
        }
        return project;
    }

    /** Loads a project the caller may modify, or fails with 404 (no access) / 403 (member without manager role). */
    public Project requireWritable(Long projectId, CurrentUser user) {
        Project project = load(projectId);
        if (!canRead(project, user)) {
            throw new NotFoundException("Project", projectId);
        }
        if (!canWrite(project, user)) {
            throw new ForbiddenException("Only project managers or administrators can modify this project");
        }
        return project;
    }

    /** Creating projects requires the global ADMIN or CONTRACT_MANAGER role. */
    public boolean canCreate(CurrentUser user) {
        return user.hasRole(ROLE_ADMIN) || user.hasRole(ROLE_CONTRACT_MANAGER);
    }

    public void requireProjectCreator(CurrentUser user) {
        if (!canCreate(user)) {
            throw new ForbiddenException("Only administrators and contract managers can create projects");
        }
    }

    public boolean isAdmin(CurrentUser user) {
        return user.hasRole(ROLE_ADMIN);
    }

    public boolean canRead(Project project, CurrentUser user) {
        return canRead(project, user, project.membershipRoleOf(user.userId()));
    }

    /** Variant with the caller's membership role already looked up (avoids loading all members). */
    public boolean canRead(Project project, CurrentUser user, ProjectRole membershipRole) {
        return (isAdmin(user) && isInOrganization(project, user)) || membershipRole != null;
    }

    public boolean canWrite(Project project, CurrentUser user) {
        return canWrite(project, user, project.membershipRoleOf(user.userId()));
    }

    public boolean canWrite(Project project, CurrentUser user, ProjectRole membershipRole) {
        return (isAdmin(user) && isInOrganization(project, user)) || membershipRole == ProjectRole.MANAGER;
    }

    private boolean isInOrganization(Project project, CurrentUser user) {
        return Objects.equals(project.getOrganizationId(), user.organizationId());
    }

    private Project load(Long projectId) {
        return projects.findById(projectId).orElseThrow(() -> new NotFoundException("Project", projectId));
    }
}
