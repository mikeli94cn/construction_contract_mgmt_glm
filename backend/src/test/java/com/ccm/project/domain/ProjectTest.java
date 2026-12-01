package com.ccm.project.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ccm.shared.error.BusinessException;
import com.ccm.shared.error.ErrorCodes;
import com.ccm.shared.money.Money;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Unit tests of the Project aggregate: state machine and membership invariants. */
class ProjectTest {

    private static final long MANAGER_ID = 1L;
    private static final long ENGINEER_ID = 2L;
    private static final long OTHER_MANAGER_ID = 3L;

    private static Project project() {
        Project project = new Project(7L);
        project.updateDetails("PRJ-1", "Tower", null, null, null, null, null, null);
        return project;
    }

    private static Project projectWithManager() {
        Project project = project();
        project.addMember(MANAGER_ID, ProjectRole.MANAGER);
        return project;
    }

    private static void assertCode(Throwable thrown, String code) {
        assertThat(thrown).isInstanceOfSatisfying(com.ccm.shared.error.ApiException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(code));
    }

    // -- creation / details ----------------------------------------------------------------

    @Test
    void newProjectIsActive() {
        assertThat(project().getStatus()).isEqualTo(ProjectStatus.ACTIVE);
        assertThat(project().getOrganizationId()).isEqualTo(7L);
    }

    @Test
    void codeAndNameMustNotBeBlank() {
        Project project = project();

        assertCode(assertThatThrownBy(() -> project.updateDetails(" ", "Tower", null, null, null, null, null, null))
                .actual(), ErrorCodes.VALIDATION_FAILED);
        assertCode(assertThatThrownBy(() -> project.updateDetails("PRJ-1", "", null, null, null, null, null, null))
                .actual(), ErrorCodes.VALIDATION_FAILED);
    }

    @Test
    void surroundingWhitespaceIsTrimmedAndBlankOptionalsBecomeNull() {
        Project project = project();
        project.updateDetails(" PRJ-2 ", " Tower ", "  ", "Berlin", null, null, null, "desc");

        assertThat(project.getCode()).isEqualTo("PRJ-2");
        assertThat(project.getName()).isEqualTo("Tower");
        assertThat(project.getOwner()).isNull();
        assertThat(project.getLocation()).isEqualTo("Berlin");
        assertThat(project.getDescription()).isEqualTo("desc");
    }

    @Test
    void plannedEndBeforeStartIsRejected() {
        Project project = project();
        LocalDate start = LocalDate.of(2026, 3, 1);

        assertCode(assertThatThrownBy(() -> project.updateDetails("PRJ-1", "Tower", null, null, start,
                start.minusDays(1), null, null)).actual(), ErrorCodes.VALIDATION_FAILED);
        // same day is allowed
        project.updateDetails("PRJ-1", "Tower", null, null, start, start, null, null);
        assertThat(project.getPlannedEndDate()).isEqualTo(start);
    }

    @Test
    void negativeBudgetIsRejectedAndPositiveBudgetKeepsItsCurrency() {
        Project project = project();

        assertCode(assertThatThrownBy(() -> project.updateDetails("PRJ-1", "Tower", null, null, null, null,
                Money.of("-1", "CNY"), null)).actual(), ErrorCodes.VALIDATION_FAILED);

        project.updateDetails("PRJ-1", "Tower", null, null, null, null, Money.of("1500.5", "USD"), null);
        assertThat(project.getBudget().amount()).isEqualByComparingTo("1500.50");
        assertThat(project.getBudget().currencyCode()).isEqualTo("USD");
    }

    // -- membership ------------------------------------------------------------------------

    @Test
    void memberIsAddedOnce() {
        Project project = project();
        ProjectMember member = project.addMember(ENGINEER_ID, ProjectRole.ENGINEER);

        assertThat(member.getUserId()).isEqualTo(ENGINEER_ID);
        assertThat(project.hasMemberWithRole(ENGINEER_ID, ProjectRole.ENGINEER)).isTrue();
        assertCode(assertThatThrownBy(() -> project.addMember(ENGINEER_ID, ProjectRole.VIEWER)).actual(),
                ErrorCodes.DUPLICATE);
        assertThat(project.countMembersWithRole(ProjectRole.ENGINEER)).isEqualTo(1);
    }

    @Test
    void lastManagerCannotBeRemovedOrDemoted() {
        Project project = projectWithManager();

        assertCode(assertThatThrownBy(() -> project.removeMember(MANAGER_ID)).actual(), ErrorCodes.INVALID_STATE);
        assertCode(assertThatThrownBy(() -> project.changeMemberRole(MANAGER_ID, ProjectRole.ENGINEER)).actual(),
                ErrorCodes.INVALID_STATE);
        assertThat(project.hasMemberWithRole(MANAGER_ID, ProjectRole.MANAGER)).isTrue();
    }

    @Test
    void managerCanBeRemovedOrDemotedOnceAnotherManagerExists() {
        Project project = projectWithManager();
        project.addMember(OTHER_MANAGER_ID, ProjectRole.MANAGER);

        project.changeMemberRole(MANAGER_ID, ProjectRole.ENGINEER);
        assertThat(project.membershipRoleOf(MANAGER_ID)).isEqualTo(ProjectRole.ENGINEER);
        assertThat(project.hasMemberWithRole(OTHER_MANAGER_ID, ProjectRole.MANAGER)).isTrue();

        // now only one manager is left again
        assertCode(assertThatThrownBy(() -> project.removeMember(OTHER_MANAGER_ID)).actual(),
                ErrorCodes.INVALID_STATE);
    }

    @Test
    void nonManagerMembersCanBeRemovedFreely() {
        Project project = projectWithManager();
        project.addMember(ENGINEER_ID, ProjectRole.FINANCE);

        project.removeMember(ENGINEER_ID);

        assertThat(project.hasMember(ENGINEER_ID)).isFalse();
        assertThat(project.membershipRoleOf(ENGINEER_ID)).isNull();
    }

    @Test
    void unknownMemberIsReportedAsNotFound() {
        Project project = projectWithManager();

        assertCode(assertThatThrownBy(() -> project.removeMember(99L)).actual(), ErrorCodes.NOT_FOUND);
        assertCode(assertThatThrownBy(() -> project.changeMemberRole(99L, ProjectRole.MANAGER)).actual(),
                ErrorCodes.NOT_FOUND);
    }

    // -- status ----------------------------------------------------------------------------

    @Test
    void completedProjectIsReadOnlyUntilReopened() {
        Project project = projectWithManager();
        project.addMember(ENGINEER_ID, ProjectRole.ENGINEER);
        project.changeStatus(ProjectStatus.COMPLETED);
        assertThat(project.getStatus()).isEqualTo(ProjectStatus.COMPLETED);

        assertCode(assertThatThrownBy(() -> project.updateDetails("PRJ-1", "New name", null, null, null, null,
                null, null)).actual(), ErrorCodes.INVALID_STATE);
        assertCode(assertThatThrownBy(() -> project.addMember(OTHER_MANAGER_ID, ProjectRole.MANAGER)).actual(),
                ErrorCodes.INVALID_STATE);
        assertCode(assertThatThrownBy(() -> project.removeMember(ENGINEER_ID)).actual(), ErrorCodes.INVALID_STATE);
        assertCode(assertThatThrownBy(() -> project.changeMemberRole(ENGINEER_ID, ProjectRole.VIEWER)).actual(),
                ErrorCodes.INVALID_STATE);

        project.changeStatus(ProjectStatus.ACTIVE);
        assertThat(project.getStatus()).isEqualTo(ProjectStatus.ACTIVE);
        project.updateDetails("PRJ-1", "New name", null, null, null, null, null, null);
        assertThat(project.getName()).isEqualTo("New name");
    }

    @Test
    void completedProjectCannotBeCancelled() {
        Project project = projectWithManager();
        project.changeStatus(ProjectStatus.COMPLETED);

        assertCode(assertThatThrownBy(() -> project.changeStatus(ProjectStatus.CANCELLED)).actual(),
                ErrorCodes.INVALID_STATE);
    }

    @Test
    void cancelledProjectIsFinal() {
        Project project = projectWithManager();
        project.changeStatus(ProjectStatus.CANCELLED);

        assertCode(assertThatThrownBy(() -> project.changeStatus(ProjectStatus.ACTIVE)).actual(),
                ErrorCodes.INVALID_STATE);
        assertCode(assertThatThrownBy(() -> project.removeMember(MANAGER_ID)).actual(), ErrorCodes.INVALID_STATE);
        assertThat(project.getStatus()).isEqualTo(ProjectStatus.CANCELLED);
    }

    @Test
    void settingTheCurrentStatusAgainIsANoOp() {
        Project project = projectWithManager();

        project.changeStatus(ProjectStatus.ACTIVE);

        assertThat(project.getStatus()).isEqualTo(ProjectStatus.ACTIVE);
    }
}
