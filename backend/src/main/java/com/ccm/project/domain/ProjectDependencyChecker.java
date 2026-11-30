package com.ccm.project.domain;

/**
 * Checks whether other aggregates depend on a project. Implemented outside the project
 * module (dependency inversion): the contract module will report its contracts so that
 * a project with contracts cannot be cancelled (docs/ARCHITECTURE.md §5: "DELETE = cancel,
 * only if no contracts").
 */
public interface ProjectDependencyChecker {

    /** Whether at least one contract exists for the project. */
    boolean hasContracts(Long projectId);
}
