package com.ccm.project.domain;

/**
 * Search criteria for projects. {@code memberUserId} restricts the result to projects
 * the user belongs to (null = every project of the organization, used for administrators).
 */
public record ProjectQuery(Long organizationId, Long memberUserId, String keyword, ProjectStatus status) {

    public ProjectQuery {
        if (organizationId == null) {
            throw new IllegalArgumentException("organizationId must not be null");
        }
        keyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
    }
}
