package com.ccm.identity.infrastructure;

import com.ccm.identity.domain.User;
import com.ccm.identity.domain.UserStatus;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data JPA interface; wrapped by {@link UserRepositoryImpl}. */
public interface UserJpaRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    @Query("""
            select u from User u
            where :keyword is null
               or lower(u.username) like lower(concat('%', :keyword, '%'))
               or lower(u.fullName) like lower(concat('%', :keyword, '%'))
            """)
    Page<User> search(@Param("keyword") String keyword, Pageable pageable);

    // @EntityGraph fetches the organization in the same query so that callers can read
    // organization ids without triggering a lazy load per user.
    @Query("select u from User u where u.id in :ids")
    @EntityGraph(attributePaths = {"organization"})
    java.util.List<User> findByIdIn(@Param("ids") Collection<Long> ids);

    @Query("""
            select u from User u
            where u.organization.id = :organizationId and u.status = :status
              and (:keyword is null
                   or lower(u.username) like lower(concat('%', :keyword, '%'))
                   or lower(u.fullName) like lower(concat('%', :keyword, '%')))
            """)
    @EntityGraph(attributePaths = {"organization"})
    Page<User> searchActive(@Param("organizationId") Long organizationId,
                            @Param("status") UserStatus status,
                            @Param("keyword") String keyword,
                            Pageable pageable);
}
