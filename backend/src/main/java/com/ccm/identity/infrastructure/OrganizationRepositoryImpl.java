package com.ccm.identity.infrastructure;

import com.ccm.identity.domain.Organization;
import com.ccm.identity.domain.OrganizationRepository;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** JPA adapter for {@link OrganizationRepository}. */
@Repository
@Transactional(readOnly = true)
public class OrganizationRepositoryImpl implements OrganizationRepository {

    private final OrganizationJpaRepository jpa;

    public OrganizationRepositoryImpl(OrganizationJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Organization> findById(Long id) {
        return jpa.findById(id);
    }

    @Override
    public boolean existsByCode(String code) {
        return jpa.existsByCode(code);
    }

    @Override
    @Transactional
    public Organization save(Organization organization) {
        return jpa.save(organization);
    }

    @Override
    public Page<Organization> findAll(Pageable pageable) {
        return jpa.findAll(pageable);
    }
}
