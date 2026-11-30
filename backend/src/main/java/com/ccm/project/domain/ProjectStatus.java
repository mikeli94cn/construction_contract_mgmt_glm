package com.ccm.project.domain;

/** Lifecycle of a project. Only ACTIVE projects can be modified. */
public enum ProjectStatus {
    /** Open for business (contracts, change orders, payments). */
    ACTIVE,
    /** Finished; can be reopened. */
    COMPLETED,
    /** Cancelled — final. */
    CANCELLED
}
