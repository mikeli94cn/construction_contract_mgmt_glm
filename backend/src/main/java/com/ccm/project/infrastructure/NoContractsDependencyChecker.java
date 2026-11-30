package com.ccm.project.infrastructure;

import com.ccm.project.domain.ProjectDependencyChecker;
import org.springframework.stereotype.Component;

/**
 * Default {@link ProjectDependencyChecker}: no module registers contracts yet, so no
 * project is blocked from cancellation. The contract module (Phase 4) provides the real
 * implementation; this bean must be removed at that point — two implementations would
 * make the application fail to start, which makes a forgotten swap impossible to miss.
 */
@Component
public class NoContractsDependencyChecker implements ProjectDependencyChecker {

    @Override
    public boolean hasContracts(Long projectId) {
        return false;
    }
}
