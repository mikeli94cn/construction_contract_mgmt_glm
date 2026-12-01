package com.ccm.partner.infrastructure;

import com.ccm.partner.domain.Partner;
import com.ccm.partner.domain.PartnerQuery;
import com.ccm.partner.domain.PartnerRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** JPA adapter for {@link PartnerRepository}. */
@Repository
@Transactional(readOnly = true)
public class PartnerRepositoryImpl implements PartnerRepository {

    private final PartnerJpaRepository jpa;
    private final EntityManager entityManager;

    public PartnerRepositoryImpl(PartnerJpaRepository jpa, EntityManager entityManager) {
        this.jpa = jpa;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public Partner save(Partner partner) {
        if (entityManager.contains(partner)) {
            // Managed aggregate: flush instead of merge. Merge would copy NEW contacts (or
            // status/detail changes) into fresh managed instances, so the caller's originals
            // would never receive their generated identifiers.
            entityManager.flush();
            return partner;
        }
        // Transient aggregate (registration): persist and flush immediately.
        return jpa.saveAndFlush(partner);
    }

    @Override
    public Optional<Partner> findById(Long id) {
        return jpa.findById(id);
    }

    @Override
    public boolean existsByOrganizationIdAndCode(Long organizationId, String code) {
        return jpa.existsByOrganizationIdAndCode(organizationId, code);
    }

    @Override
    public Page<Partner> search(PartnerQuery query, Pageable pageable) {
        return jpa.findAll(specification(query), pageable);
    }

    @Override
    public List<Partner> findByIdIn(Long organizationId, Collection<Long> ids) {
        return ids == null || ids.isEmpty() ? List.of() : jpa.findByOrganizationIdAndIdIn(organizationId, ids);
    }

    private static Specification<Partner> specification(PartnerQuery query) {
        return (root, criteriaQuery, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Tenant scope (A8): partners are a directory of the caller's organization.
            predicates.add(cb.equal(root.get("organizationId"), query.organizationId()));

            if (query.type() != null) {
                predicates.add(cb.equal(root.get("type"), query.type()));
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
