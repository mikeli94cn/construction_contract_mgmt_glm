package com.ccm.partner.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Port for partner aggregate persistence. Implemented by the JPA adapter in infrastructure. */
public interface PartnerRepository {

    /** Persists the aggregate (including contacts) and flushes, so version and audit fields are current. */
    Partner save(Partner partner);

    Optional<Partner> findById(Long id);

    boolean existsByOrganizationIdAndCode(Long organizationId, String code);

    /** Partners matching the criteria, scoped to one organization. */
    Page<Partner> search(PartnerQuery query, Pageable pageable);

    /** Partners of one organization with the given ids (other organizations' partners are omitted). */
    List<Partner> findByIdIn(Long organizationId, Collection<Long> ids);
}
