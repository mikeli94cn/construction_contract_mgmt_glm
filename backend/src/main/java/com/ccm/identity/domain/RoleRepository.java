package com.ccm.identity.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Port for role persistence. */
public interface RoleRepository {

    List<Role> findAll();

    List<Role> findByCodeIn(Collection<String> codes);

    Optional<Role> findByCode(String code);

    boolean existsByCode(String code);

    Role save(Role role);
}
