package com.ccm.identity.infrastructure;

import com.ccm.identity.domain.Role;
import com.ccm.identity.domain.RoleRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** JPA adapter for {@link RoleRepository}. */
@Repository
@Transactional(readOnly = true)
public class RoleRepositoryImpl implements RoleRepository {

    private final RoleJpaRepository jpa;

    public RoleRepositoryImpl(RoleJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public List<Role> findAll() {
        return jpa.findAll();
    }

    @Override
    public List<Role> findByCodeIn(Collection<String> codes) {
        return codes == null || codes.isEmpty() ? List.of() : jpa.findByCodeIn(codes);
    }

    @Override
    public Optional<Role> findByCode(String code) {
        return jpa.findByCode(code);
    }

    @Override
    public boolean existsByCode(String code) {
        return jpa.existsByCode(code);
    }

    @Override
    @Transactional
    public Role save(Role role) {
        return jpa.save(role);
    }
}
