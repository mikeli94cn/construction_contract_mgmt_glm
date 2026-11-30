package com.ccm.identity.infrastructure;

import com.ccm.identity.domain.User;
import com.ccm.identity.domain.UserRepository;
import com.ccm.identity.domain.UserStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** JPA adapter for {@link UserRepository}. */
@Repository
@Transactional(readOnly = true)
public class UserRepositoryImpl implements UserRepository {

    private final UserJpaRepository jpa;

    public UserRepositoryImpl(UserJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<User> findById(Long id) {
        return jpa.findById(id);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return jpa.findByUsername(username);
    }

    @Override
    public boolean existsByUsername(String username) {
        return jpa.existsByUsername(username);
    }

    @Override
    @Transactional
    public User save(User user) {
        return jpa.save(user);
    }

    @Override
    public Page<User> search(String keyword, Pageable pageable) {
        String value = keyword == null || keyword.isBlank() ? null : keyword.trim();
        return jpa.search(value, pageable);
    }

    @Override
    public List<User> findByIdIn(Collection<Long> ids) {
        return ids == null || ids.isEmpty() ? List.of() : jpa.findByIdIn(ids);
    }

    @Override
    public Page<User> searchActive(Long organizationId, String keyword, Pageable pageable) {
        String value = keyword == null || keyword.isBlank() ? null : keyword.trim();
        return jpa.searchActive(organizationId, UserStatus.ACTIVE, value, pageable);
    }
}
