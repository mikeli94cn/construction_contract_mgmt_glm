package com.ccm.project.infrastructure;

import com.ccm.project.domain.Project;
import com.ccm.project.domain.ProjectMember;
import com.ccm.project.domain.ProjectQuery;
import com.ccm.project.domain.ProjectRepository;
import com.ccm.project.domain.ProjectRole;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** JPA adapter for {@link ProjectRepository}. */
@Repository
@Transactional(readOnly = true)
public class ProjectRepositoryImpl implements ProjectRepository {

    private final ProjectJpaRepository jpa;
    private final EntityManager entityManager;

    public ProjectRepositoryImpl(ProjectJpaRepository jpa, EntityManager entityManager) {
        this.jpa = jpa;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public Project save(Project project) {
        if (entityManager.contains(project)) {
            // Managed aggregate: flush instead of merge, so that new members and the bumped
            // version land on the SAME instances the caller holds (merge would copy new
            // collection elements into fresh managed instances).
            entityManager.flush();
            return project;
        }
        return jpa.saveAndFlush(project);
    }

    @Override
    public Optional<Project> findById(Long id) {
        return jpa.findById(id);
    }

    @Override
    public boolean existsByOrganizationIdAndCode(Long organizationId, String code) {
        return jpa.existsByOrganizationIdAndCode(organizationId, code);
    }

    @Override
    public Page<Project> search(ProjectQuery query, Pageable pageable) {
        return jpa.findAll(specification(query), pageable);
    }

    @Override
    public Map<Long, ProjectRole> findMemberRoles(Long userId, Collection<Long> projectIds) {
        Map<Long, ProjectRole> roles = new LinkedHashMap<>();
        if (userId == null || projectIds == null || projectIds.isEmpty()) {
            return roles;
        }
        for (Object[] row : jpa.findMemberRoles(userId, projectIds)) {
            roles.put((Long) row[0], (ProjectRole) row[1]);
        }
        return roles;
    }

    private static Specification<Project> specification(ProjectQuery query) {
        return (root, criteriaQuery, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Tenant scope (A8): never return another organization's projects.
            predicates.add(cb.equal(root.get("organizationId"), query.organizationId()));

            // Row-level visibility: non-administrators only see projects they belong to.
            if (query.memberUserId() != null) {
                Subquery<Long> membership = criteriaQuery.subquery(Long.class);
                jakarta.persistence.criteria.Root<ProjectMember> member = membership.from(ProjectMember.class);
                membership.select(member.get("project").get("id"))
                        .where(cb.equal(member.get("userId"), query.memberUserId()));
                predicates.add(root.get("id").in(membership));
            }

            if (query.status() != null) {
                predicates.add(cb.equal(root.get("status"), query.status()));
            }
            if (query.keyword() != null) {
                String pattern = "%" + query.keyword().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("code")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
