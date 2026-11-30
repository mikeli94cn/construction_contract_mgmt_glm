package com.ccm.project.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ccm.identity.application.UserQueryService;
import com.ccm.identity.application.UserSummary;
import com.ccm.identity.domain.UserStatus;
import com.ccm.project.api.dto.ProjectDtos.ProjectMemberRequest;
import com.ccm.project.api.dto.ProjectDtos.ProjectMemberRoleRequest;
import com.ccm.project.domain.Project;
import com.ccm.project.domain.ProjectRepository;
import com.ccm.project.domain.ProjectRole;
import com.ccm.project.domain.event.ProjectMemberAddedEvent;
import com.ccm.project.domain.event.ProjectMemberRemovedEvent;
import com.ccm.project.domain.event.ProjectMemberRoleChangedEvent;
import com.ccm.shared.error.BusinessException;
import com.ccm.shared.error.ForbiddenException;
import com.ccm.shared.error.NotFoundException;
import com.ccm.shared.security.CurrentUser;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;

/** Unit tests of membership use cases with mocked persistence and identity read model. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProjectMemberServiceTest {

    private static final long PROJECT_ID = 10L;
    private static final long ORG_ID = 1L;
    private static final long MANAGER_ID = 2L;
    private static final long USER_ID = 3L;
    private static final long ENGINEER_ID = 4L;

    private final CurrentUser manager = new CurrentUser(MANAGER_ID, "pm", ORG_ID, List.of("CONTRACT_MANAGER"));
    private final CurrentUser engineer = new CurrentUser(ENGINEER_ID, "eng", ORG_ID, List.of("VIEWER"));

    @Mock
    private ProjectRepository projects;
    @Mock
    private UserQueryService userQueries;
    @Mock
    private ApplicationEventPublisher events;

    private ProjectMemberService service;
    private Project project;

    @BeforeEach
    void setUp() {
        service = new ProjectMemberService(projects, new ProjectAccessService(projects), userQueries, events);
        project = new Project(ORG_ID);
        project.addMember(MANAGER_ID, ProjectRole.MANAGER);
        when(projects.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projects.save(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static UserSummary user(long id, String username, UserStatus status) {
        return new UserSummary(id, username, username + " name", status, ORG_ID);
    }

    private static ProjectMemberRequest request(long userId, ProjectRole role) {
        return new ProjectMemberRequest(userId, role);
    }

    @Test
    void addResolvesTheUserThroughTheIdentityReadModelOfTheProjectsOrganization() {
        when(userQueries.findUsers(eq(ORG_ID), any()))
                .thenReturn(Map.of(USER_ID, user(USER_ID, "carol", UserStatus.ACTIVE)));

        var response = service.add(PROJECT_ID, request(USER_ID, ProjectRole.ENGINEER), manager);

        assertThat(response.userId()).isEqualTo(USER_ID);
        assertThat(response.username()).isEqualTo("carol");
        assertThat(response.projectRole()).isEqualTo("ENGINEER");
        assertThat(project.hasMemberWithRole(USER_ID, ProjectRole.ENGINEER)).isTrue();

        // The organization filter is applied by identity, not by loading foreign users here.
        verify(userQueries).findUsers(eq(ORG_ID), eq(List.of(USER_ID)));
        verify(events).publishEvent(any(ProjectMemberAddedEvent.class));
    }

    @Test
    void unknownUsersAreNotFound() {
        when(userQueries.findUsers(any(), any())).thenReturn(Map.of());

        assertThatThrownBy(() -> service.add(PROJECT_ID, request(99L, ProjectRole.VIEWER), manager))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void deactivatedUsersCannotBeAdded() {
        when(userQueries.findUsers(any(), any()))
                .thenReturn(Map.of(USER_ID, user(USER_ID, "carol", UserStatus.INACTIVE)));

        assertThatThrownBy(() -> service.add(PROJECT_ID, request(USER_ID, ProjectRole.VIEWER), manager))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("INVALID_STATE"));
        assertThat(project.hasMember(USER_ID)).isFalse();
    }

    @Test
    void aUserCanBeMemberOnlyOnce() {
        when(userQueries.findUsers(any(), any()))
                .thenReturn(Map.of(USER_ID, user(USER_ID, "carol", UserStatus.ACTIVE)));
        project.addMember(USER_ID, ProjectRole.VIEWER);

        assertThatThrownBy(() -> service.add(PROJECT_ID, request(USER_ID, ProjectRole.ENGINEER), manager))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("DUPLICATE"));
    }

    @Test
    void ordinaryMembersCannotManageMemberships() {
        project.addMember(ENGINEER_ID, ProjectRole.ENGINEER);

        assertThatThrownBy(() -> service.add(PROJECT_ID, request(USER_ID, ProjectRole.VIEWER), engineer))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.remove(PROJECT_ID, MANAGER_ID, engineer))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.changeRole(PROJECT_ID, MANAGER_ID,
                new ProjectMemberRoleRequest(ProjectRole.ENGINEER), engineer))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void theLastManagerCannotBeDemotedOrRemoved() {
        assertThatThrownBy(() -> service.changeRole(PROJECT_ID, MANAGER_ID,
                new ProjectMemberRoleRequest(ProjectRole.ENGINEER), manager))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("INVALID_STATE"));
        assertThatThrownBy(() -> service.remove(PROJECT_ID, MANAGER_ID, manager))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("INVALID_STATE"));
    }

    @Test
    void roleChangePublishesFromAndTo() {
        project.addMember(USER_ID, ProjectRole.MANAGER);

        service.changeRole(PROJECT_ID, USER_ID, new ProjectMemberRoleRequest(ProjectRole.FINANCE), manager);

        assertThat(project.membershipRoleOf(USER_ID)).isEqualTo(ProjectRole.FINANCE);
        ArgumentCaptor<ProjectMemberRoleChangedEvent> event = ArgumentCaptor.forClass(ProjectMemberRoleChangedEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().from()).isEqualTo(ProjectRole.MANAGER);
        assertThat(event.getValue().to()).isEqualTo(ProjectRole.FINANCE);
    }

    @Test
    void removingAMemberPublishesAnEvent() {
        project.addMember(USER_ID, ProjectRole.VIEWER);

        service.remove(PROJECT_ID, USER_ID, manager);

        assertThat(project.hasMember(USER_ID)).isFalse();
        verify(events).publishEvent(any(ProjectMemberRemovedEvent.class));
    }

    @Test
    void listRendersUserSummariesAndToleratesUsersMissingFromTheReadModel() {
        project.addMember(USER_ID, ProjectRole.VIEWER);
        when(userQueries.findUsers(any(), any()))
                .thenReturn(Map.of(MANAGER_ID, user(MANAGER_ID, "pm", UserStatus.ACTIVE)));

        var members = service.list(PROJECT_ID, manager);

        assertThat(members).hasSize(2);
        assertThat(members.get(0).username()).isEqualTo("pm");
        assertThat(members.get(0).projectRole()).isEqualTo("MANAGER");
        assertThat(members.get(1).username()).isNull();
        assertThat(members.get(1).userId()).isEqualTo(USER_ID);
    }
}
