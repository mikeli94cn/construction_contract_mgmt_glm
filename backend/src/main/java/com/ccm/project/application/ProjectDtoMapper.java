package com.ccm.project.application;

import com.ccm.identity.application.UserSummary;
import com.ccm.project.api.dto.ProjectDtos.ProjectMemberResponse;
import com.ccm.project.api.dto.ProjectDtos.ProjectResponse;
import com.ccm.project.domain.Project;
import com.ccm.project.domain.ProjectMember;
import com.ccm.project.domain.ProjectRole;

/** Explicit DTO mapping for projects (hand-written per the mapping decision in §2.2). */
final class ProjectDtoMapper {

    private ProjectDtoMapper() {
    }

    static ProjectResponse toResponse(Project project, ProjectRole myRole, boolean canEdit) {
        return new ProjectResponse(
                project.getId(),
                project.getCode(),
                project.getName(),
                project.getOwner(),
                project.getLocation(),
                project.getStartDate(),
                project.getPlannedEndDate(),
                project.getStatus().name(),
                project.getBudget() != null ? project.getBudget().amount() : null,
                project.getBudget() != null ? project.getBudget().currencyCode() : null,
                project.getDescription(),
                project.getOrganizationId(),
                myRole != null ? myRole.name() : null,
                canEdit,
                project.getVersion(),
                project.getCreatedAt(),
                project.getUpdatedAt());
    }

    static ProjectMemberResponse toResponse(ProjectMember member, UserSummary user) {
        return new ProjectMemberResponse(
                member.getUserId(),
                user != null ? user.username() : null,
                user != null ? user.fullName() : null,
                member.getRole().name(),
                user != null ? user.status().name() : null,
                member.getCreatedAt());
    }
}
