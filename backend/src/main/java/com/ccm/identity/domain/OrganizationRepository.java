package com.ccm.identity.domain;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Port for organization persistence. */
public interface OrganizationRepository {

    Optional<Organization> findById(Long id);

    boolean existsByCode(String code);

    Organization save(Organization organization);

    Page<Organization> findAll(Pageable pageable);
}
