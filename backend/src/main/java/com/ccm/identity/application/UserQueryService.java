package com.ccm.identity.application;

import com.ccm.identity.domain.User;
import com.ccm.identity.domain.UserRepository;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-model query service — the entry point other modules use to read users
 * (docs/ARCHITECTURE.md §2.3: cross-module reads go through the owning module's
 * application service, never through its repositories).
 */
@Service
@Transactional(readOnly = true)
public class UserQueryService {

    private final UserRepository users;

    public UserQueryService(UserRepository users) {
        this.users = users;
    }

    /**
     * Users with the given ids, restricted to {@code organizationId}
     * (pass {@code null} for no organization filter). Unknown ids and users of
     * other organizations are simply absent from the result.
     */
    public Map<Long, UserSummary> findUsers(Long organizationId, Collection<Long> ids) {
        Map<Long, UserSummary> result = new LinkedHashMap<>();
        for (User user : users.findByIdIn(ids)) {
            if (organizationId != null && !organizationId.equals(user.getOrganization().getId())) {
                continue;
            }
            result.put(user.getId(), toSummary(user));
        }
        return result;
    }

    /** Active users of an organization matching a keyword — the member picker source. */
    public Page<UserSummary> searchActiveDirectory(Long organizationId, String keyword, Pageable pageable) {
        return users.searchActive(organizationId, keyword, pageable).map(UserQueryService::toSummary);
    }

    static UserSummary toSummary(User user) {
        return new UserSummary(user.getId(), user.getUsername(), user.getFullName(), user.getStatus(),
                user.getOrganization() != null ? user.getOrganization().getId() : null);
    }
}
