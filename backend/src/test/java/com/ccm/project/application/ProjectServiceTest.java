package com.ccm.project.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ccm.project.api.dto.ProjectDtos.ProjectCreateRequest;
import com.ccm.project.api.dto.ProjectDtos.ProjectStatusRequest;
import com.ccm.project.api.dto.ProjectDtos.ProjectUpdateRequest;
import com.ccm.project.domain.Project;
import com.ccm.project.domain.ProjectDependencyChecker;
import com.ccm.project.domain.ProjectRepository;
import com.ccm.project.domain.ProjectRole;
import com.ccm.project.domain.ProjectStatus;
import com.ccm.project.domain.event.ProjectCreatedEvent;
import com.ccm.project.domain.event.ProjectStatusChangedEvent;
import com.ccm.shared.error.BusinessException;
import com.ccm.shared.error.ForbiddenException;
import com.ccm.shared.security.CurrentUser;
import java.math.BigDecimal;
import java.util.List;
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

/** Unit tests of the project use cases with mocked persistence and event publishing. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProjectServiceTest {

    private static final long PROJECT_ID = 10L;
    private static final long ORG_ID = 1L;

    private final CurrentUser manager = new CurrentUser(2L, "pm", ORG_ID, List.of("CONTRACT_MANAGER"));
    private final CurrentUser viewer = new CurrentUser(3L, "viewer", ORG_ID, List.of("VIEWER"));

    @Mock
    private ProjectRepository projects;
    @Mock
    private ProjectDependencyChecker dependencies;
    @Mock
    private ApplicationEventPublisher events;

    private ProjectService service;
    private Project existing;

    @BeforeEach
    void setUp() {
        service = new ProjectService(projects, new ProjectAccessService(projects), dependencies, events);
        when(projects.save(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));

        existing = new Project(ORG_ID);
        existing.updateDetails("PRJ-10", "Tower", null, null, null, null, null, null);
        existing.addMember(manager.userId(), ProjectRole.MANAGER);
        when(projects.findById(PROJECT_ID)).thenReturn(Optional.of(existing));
    }

    private static ProjectCreateRequest createRequest(String code) {
        return new ProjectCreateRequest(code, "Tower", "ACME", "Berlin", null, null,
                new BigDecimal("1000.50"), "cny", null);
    }

    private static ProjectUpdateRequest updateRequest(String name, Long version) {
        return new ProjectUpdateRequest(version, "PRJ-10", name, null, null, null, null, null, null, null);
    }

    @Test
    void createMakesTheCreatorManagerAndPublishesAnEvent() {
        var response = service.create(createRequest("PRJ-NEW"), manager);

        assertThat(response.status()).isEqualTo("ACTIVE");
        assertThat(response.myRole()).isEqualTo("MANAGER");
        assertThat(response.canEdit()).isTrue();
        assertThat(response.budgetAmount()).isEqualByComparingTo("1000.50");
        assertThat(response.budgetCurrency()).isEqualTo("CNY");
        assertThat(response.organizationId()).isEqualTo(ORG_ID);

        ArgumentCaptor<Project> saved = ArgumentCaptor.forClass(Project.class);
        verify(projects).save(saved.capture());
        assertThat(saved.getValue().hasMemberWithRole(manager.userId(), ProjectRole.MANAGER)).isTrue();

        ArgumentCaptor<ProjectCreatedEvent> event = ArgumentCaptor.forClass(ProjectCreatedEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().code()).isEqualTo("PRJ-NEW");
        assertThat(event.getValue().createdById()).isEqualTo(manager.userId());
    }

    @Test
    void createIsRefusedWithoutTheContractManagerRole() {
        assertThatThrownBy(() -> service.create(createRequest("PRJ-NEW"), viewer))
                .isInstanceOf(ForbiddenException.class);
        verify(projects, never()).save(any());
    }

    @Test
    void createRejectsADuplicateCodeWithinTheOrganization() {
        when(projects.existsByOrganizationIdAndCode(ORG_ID, "PRJ-NEW")).thenReturn(true);

        assertThatThrownBy(() -> service.create(createRequest("PRJ-NEW"), manager))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("DUPLICATE"));
    }

    @Test
    void budgetNeedsACurrency() {
        ProjectCreateRequest noCurrency = new ProjectCreateRequest("PRJ-NEW", "Tower", null, null, null, null,
                BigDecimal.TEN, " ", null);

        assertThatThrownBy(() -> service.create(noCurrency, manager))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("VALIDATION_FAILED"));
    }

    @Test
    void updateAppliesTheDetails() {
        var response = service.update(PROJECT_ID, updateRequest("Renamed", 0L), manager);

        assertThat(response.name()).isEqualTo("Renamed");
        assertThat(existing.getName()).isEqualTo("Renamed");
    }

    @Test
    void updateWithAStaleVersionIsRejected() {
        assertThatThrownBy(() -> service.update(PROJECT_ID, updateRequest("Renamed", 5L), manager))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("VERSION_CONFLICT"));
        assertThat(existing.getName()).isEqualTo("Tower");
    }

    @Test
    void updateIsReadOnlyForOrdinaryMembers() {
        existing.addMember(viewer.userId(), ProjectRole.ENGINEER);

        assertThatThrownBy(() -> service.update(PROJECT_ID, updateRequest("Renamed", 0L), viewer))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void cancelIsRefusedWhileContractsExist() {
        when(dependencies.hasContracts(PROJECT_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.cancel(PROJECT_ID, manager))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("INVALID_STATE"));
        assertThat(existing.getStatus()).isEqualTo(ProjectStatus.ACTIVE);
        verify(events, never()).publishEvent(any(ProjectStatusChangedEvent.class));
    }

    @Test
    void cancelMarksTheProjectCancelledAndPublishesAnEvent() {
        when(dependencies.hasContracts(PROJECT_ID)).thenReturn(false);

        service.cancel(PROJECT_ID, manager);

        assertThat(existing.getStatus()).isEqualTo(ProjectStatus.CANCELLED);
        ArgumentCaptor<ProjectStatusChangedEvent> event = ArgumentCaptor.forClass(ProjectStatusChangedEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().from()).isEqualTo(ProjectStatus.ACTIVE);
        assertThat(event.getValue().to()).isEqualTo(ProjectStatus.CANCELLED);
    }

    @Test
    void cancelledProjectCannotBeCancelledTwice() {
        existing.changeStatus(ProjectStatus.CANCELLED);

        assertThatThrownBy(() -> service.cancel(PROJECT_ID, manager))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("INVALID_STATE"));
    }

    @Test
    void completeAndReopenPublishStatusChanges() {
        service.updateStatus(PROJECT_ID, new ProjectStatusRequest("COMPLETED"), manager);
        assertThat(existing.getStatus()).isEqualTo(ProjectStatus.COMPLETED);

        service.updateStatus(PROJECT_ID, new ProjectStatusRequest("ACTIVE"), manager);
        assertThat(existing.getStatus()).isEqualTo(ProjectStatus.ACTIVE);

        verify(events, org.mockito.Mockito.times(2)).publishEvent(any(ProjectStatusChangedEvent.class));
    }

    @Test
    void statusEndpointDoesNotAllowCancelling() {
        assertThatThrownBy(() -> service.updateStatus(PROJECT_ID, new ProjectStatusRequest("CANCELLED"), manager))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("VALIDATION_FAILED"));
        assertThatThrownBy(() -> service.updateStatus(PROJECT_ID, new ProjectStatusRequest("BOGUS"), manager))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("VALIDATION_FAILED"));
    }
}
