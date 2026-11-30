# ADR-0005: Cross-module references and validation status codes

**Status:** Accepted (2026-11-29)

## Context

The `project` module needs users (membership) but must not reach into `identity`'s
repositories or entities (docs/ARCHITECTURE.md §2.3). Two more questions appeared while
building Phase 2: how to represent "cancel only if no contracts" before the contract module
exists, and which HTTP status a business validation failure should have.

## Decision

**Cross-module reads** go through the owning module's read-model query service:

- `identity` exposes `UserQueryService` (`findUsers(organizationId, ids)`,
  `searchActiveDirectory(...)`) returning the small `UserSummary` read model.
- Other modules store foreign keys as plain ids (`project_member.user_id`,
  `project.organization_id`) with real database foreign keys, **without JPA associations** to
  the other module's entities. This keeps every module's object graph inside its own boundary
  and makes a later extraction mechanical.
- A minimal user directory (`GET /api/v1/users/directory`) is available to every signed-in
  user so that project managers who are not administrators can pick members. It returns only
  id / username / full name, only active users, and only of the caller's organization.

**Dependency inversion for a later module:** `ProjectDependencyChecker` is a port of the
`project` domain. `NoContractsDependencyChecker` (returns "no contracts") is registered until
the contract module (Phase 4) provides the real implementation; the default bean must be
deleted then — two implementations fail application start-up.

**Error contract:** `VALIDATION_FAILED` always means HTTP 400. Business rules that bean
validation cannot express (cross-field rules, value objects, unknown enum names) use
`BusinessException.validation(...)`; `409` is reserved for conflicts and state violations
(`DUPLICATE`, `INVALID_STATE`, `VERSION_CONFLICT`).

**Optimistic locking on full updates:** `PUT /projects/{id}` requires the `version` the client
loaded; a stale version is rejected with `409 VERSION_CONFLICT`. Discrete state changes
(status, members) rely on the aggregate's JPA `@Version` for true races.

## Consequences

- Deviation from the §4 sketch: currency codes are `VARCHAR(3)` (not `CHAR(3)`) so Hibernate
  schema validation matches the shared `Money` embeddable; status columns follow ADR-0002.
- `Phase 1` fix included: `PUT /users/{id}/status` with an unknown status now returns 400
  (was 409 with a `VALIDATION_FAILED` code).
- Follow-up: organization-scope the `identity` administration endpoints (currently global).
