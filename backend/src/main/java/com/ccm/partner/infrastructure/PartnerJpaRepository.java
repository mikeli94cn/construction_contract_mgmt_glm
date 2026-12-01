package com.ccm.partner.infrastructure;

import com.ccm.partner.domain.Partner;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Spring Data JPA interface; wrapped by {@link PartnerRepositoryImpl}. */
public interface PartnerJpaRepository extends JpaRepository<Partner, Long>, JpaSpecificationExecutor<Partner> {

    boolean existsByOrganizationIdAndCode(Long organizationId, String code);

    java.util.List<Partner> findByOrganizationIdAndIdIn(Long organizationId, java.util.Collection<Long> ids);
}
