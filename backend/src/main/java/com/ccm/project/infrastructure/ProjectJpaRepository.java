package com.ccm.project.infrastructure;

import com.ccm.project.domain.Project;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data JPA interface; wrapped by {@link ProjectRepositoryImpl}. */
public interface ProjectJpaRepository extends JpaRepository<Project, Long>, JpaSpecificationExecutor<Project> {

    boolean existsByOrganizationIdAndCode(Long organizationId, String code);

    /** Rows of {@code [projectId, projectRole]} for the user's memberships in the given projects. */
    @Query("select m.project.id, m.role from ProjectMember m "
            + "where m.userId = :userId and m.project.id in :projectIds")
    List<Object[]> findMemberRoles(@Param("userId") Long userId,
                                   @Param("projectIds") Collection<Long> projectIds);
}
