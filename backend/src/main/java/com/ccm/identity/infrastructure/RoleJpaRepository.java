package com.ccm.identity.infrastructure;

import com.ccm.identity.domain.Role;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA interface; wrapped by {@link RoleRepositoryImpl}. */
public interface RoleJpaRepository extends JpaRepository<Role, Long> {

    java.util.Optional<Role> findByCode(String code);

    boolean existsByCode(String code);

    java.util.List<Role> findByCodeIn(java.util.Collection<String> codes);
}
