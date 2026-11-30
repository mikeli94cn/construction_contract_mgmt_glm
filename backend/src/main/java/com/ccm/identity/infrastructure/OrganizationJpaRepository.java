package com.ccm.identity.infrastructure;

import com.ccm.identity.domain.Organization;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA interface; wrapped by {@link OrganizationRepositoryImpl}. */
public interface OrganizationJpaRepository extends JpaRepository<Organization, Long> {

    boolean existsByCode(String code);
}
