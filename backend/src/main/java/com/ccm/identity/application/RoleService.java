package com.ccm.identity.application;

import com.ccm.identity.api.dto.RoleDtos.RoleCreateRequest;
import com.ccm.identity.api.dto.RoleDtos.RoleResponse;
import com.ccm.identity.domain.Role;
import com.ccm.identity.domain.RoleRepository;
import com.ccm.shared.error.BusinessException;
import com.ccm.shared.error.ErrorCodes;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Role listing and creation. Platform roles are seeded by migration; new codes are additive. */
@Service
public class RoleService {

    private final RoleRepository roles;

    public RoleService(RoleRepository roles) {
        this.roles = roles;
    }

    @Transactional(readOnly = true)
    public List<RoleResponse> list() {
        return roles.findAll().stream()
                .map(r -> new RoleResponse(r.getId(), r.getCode(), r.getName(), r.getDescription()))
                .toList();
    }

    @Transactional
    public RoleResponse create(RoleCreateRequest request) {
        String code = request.code().trim();
        if (roles.existsByCode(code)) {
            throw new BusinessException(ErrorCodes.DUPLICATE, "Role code '%s' already exists".formatted(code));
        }
        Role saved = roles.save(new Role(code, request.name().trim(), request.description()));
        return new RoleResponse(saved.getId(), saved.getCode(), saved.getName(), saved.getDescription());
    }
}
