package com.ccm.project.domain;

/**
 * Role a user holds within one project (project-level authorization, on top of the
 * global RBAC roles). Only {@link #MANAGER} may modify the project and its members.
 */
public enum ProjectRole {
    MANAGER, ENGINEER, FINANCE, VIEWER
}
