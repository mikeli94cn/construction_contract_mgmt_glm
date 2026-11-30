package com.ccm.project.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ccm.project.domain.Project;
import com.ccm.project.domain.ProjectRepository;
import com.ccm.project.domain.ProjectRole;
import com.ccm.shared.error.ForbiddenException;
import com.ccm.shared.error.NotFoundException;
import com.ccm.shared.security.CurrentUser;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Authorization matrix of the resource-level checks (RBAC role × project membership × organization). */
class ProjectAccessServiceTest {

    private static final long PROJECT_ID = 10L;

    private final CurrentUser admin = new CurrentUser(1L, "admin", 1L, List.of("ADMIN"));
    private final CurrentUser adminOfOtherOrg = new CurrentUser(9L, "root", 2L, List.of("ADMIN"));
    private final CurrentUser manager = new CurrentUser(2L, "pm", 1L, List.of("CONTRACT_MANAGER"));
    private final CurrentUser engineer = new CurrentUser(3L, "eng", 1L, List.of("VIEWER"));
    private final CurrentUser outsider = new CurrentUser(4L, "outsider", 1L, List.of("CONTRACT_MANAGER"));
    private final CurrentUser adminWhoIsAlsoMember = new CurrentUser(5L, "boss", 1L, List.of("ADMIN", "VIEWER"));

    private ProjectRepository projects;
    private ProjectAccessService access;
    private Project project;

    @BeforeEach
    void setUp() {
        projects = mock(ProjectRepository.class);
        access = new ProjectAccessService(projects);
        project = new Project(1L);
        project.addMember(manager.userId(), ProjectRole.MANAGER);
        project.addMember(engineer.userId(), ProjectRole.ENGINEER);
        project.addMember(adminWhoIsAlsoMember.userId(), ProjectRole.VIEWER);
        when(projects.findById(PROJECT_ID)).thenReturn(Optional.of(project));
    }

    @Test
    void adminReadsAndWritesEveryProjectOfTheOrganization() {
        assertThat(access.canRead(project, admin)).isTrue();
        assertThat(access.canWrite(project, admin)).isTrue();
    }

    @Test
    void adminOfAnotherOrganizationHasNoAccess() {
        assertThat(access.canRead(project, adminOfOtherOrg)).isFalse();
        assertThat(access.canWrite(project, adminOfOtherOrg)).isFalse();
        assertThatThrownBy(() -> access.requireReadable(PROJECT_ID, adminOfOtherOrg))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void projectManagerReadsAndWrites() {
        assertThat(access.canRead(project, manager)).isTrue();
        assertThat(access.canWrite(project, manager)).isTrue();
    }

    @Test
    void ordinaryMemberReadsButCannotWrite() {
        assertThat(access.canRead(project, engineer)).isTrue();
        assertThat(access.canWrite(project, engineer)).isFalse();

        assertThatThrownBy(() -> access.requireWritable(PROJECT_ID, engineer))
                .isInstanceOf(ForbiddenException.class);
        assertThat(access.requireReadable(PROJECT_ID, engineer)).isSameAs(project);
    }

    @Test
    void nonMemberCannotEvenSeeTheProject() {
        assertThat(access.canRead(project, outsider)).isFalse();
        assertThat(access.canWrite(project, outsider)).isFalse();
        assertThatThrownBy(() -> access.requireReadable(PROJECT_ID, outsider))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> access.requireWritable(PROJECT_ID, outsider))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void adminMembershipRoleDoesNotLimitTheAdmin() {
        // adminWhoIsAlsoMember is only VIEWER in the project, but admins may still modify it
        assertThat(access.canWrite(project, adminWhoIsAlsoMember)).isTrue();
    }

    @Test
    void unknownProjectIsNotFound() {
        when(projects.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> access.requireReadable(99L, admin)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void onlyAdminAndContractManagerCanCreateProjects() {
        assertThat(access.canCreate(admin)).isTrue();
        assertThat(access.canCreate(manager)).isTrue();
        assertThat(access.canCreate(engineer)).isFalse();
        assertThatThrownBy(() -> access.requireProjectCreator(engineer)).isInstanceOf(ForbiddenException.class);
    }
}
