package com.ccm.identity.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Port for user persistence. Implemented by the JPA adapter in infrastructure. */
public interface UserRepository {

    Optional<User> findById(Long id);

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    User save(User user);

    Page<User> search(String keyword, Pageable pageable);

    /** Loads users by id regardless of status (organization fetched along, no lazy proxies). */
    List<User> findByIdIn(Collection<Long> ids);

    /** Active users of one organization matching username / full name (for member pickers). */
    Page<User> searchActive(Long organizationId, String keyword, Pageable pageable);
}
