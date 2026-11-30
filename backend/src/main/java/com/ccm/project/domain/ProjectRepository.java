package com.ccm.project.domain;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Port for project aggregate persistence. Implemented by the JPA adapter in infrastructure. */
public interface ProjectRepository {

    /** Persists the aggregate (including members) and flushes, so version and audit fields are current. */
    Project save(Project project);

    Optional<Project> findById(Long id);

    boolean existsByOrganizationIdAndCode(Long organizationId, String code);

    /** Projects matching the criteria, scoped to one organization. */
    Page<Project> search(ProjectQuery query, Pageable pageable);

    /**
     * Project role of {@code userId} for each of the given projects where the user is a
     * member (projects without membership are absent). Used to compute per-row
     * visibility without loading every aggregate's members.
     */
    Map<Long, ProjectRole> findMemberRoles(Long userId, Collection<Long> projectIds);
}
