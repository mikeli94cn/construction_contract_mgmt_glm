# ADR-0004: Project access model (row-level visibility)

**Status:** Accepted (2026-11-29)

## Context

Phase 2 requires that "project managers can only see/edit their projects"
(docs/ARCHITECTURE.md §6) and §2.4 calls for resource-level authorization in
application services on top of global RBAC roles.

## Decision

`ProjectAccessService` (project module, application layer) is the single place that decides
what a caller may do with a project. Later modules reuse it for their own objects.

| Caller | List / read | Modify (details, members, status) |
| --- | --- | --- |
| Global `ADMIN`, same organization | every project of the organization | yes |
| Project member with project role `MANAGER` | own projects | yes |
| Project member with any other project role | own projects | no (403) |
| Not a member | nothing | nothing |

- **Projects are created** by `ADMIN` or `CONTRACT_MANAGER`; the creator automatically becomes
  the project's first `MANAGER`.
- **Non-members get 404**, not 403: a project they may not see is indistinguishable from one
  that does not exist, so the API never discloses its existence.
- **Organization scope (A8):** projects belong to the creator's organization, members must be
  active users of that organization, and even administrators only see their own organization.
- **List filtering happens in the query** (membership subquery), not by post-filtering a page,
  so totals and pagination stay correct.
- **Invariants in the aggregate:** a project always keeps at least one `MANAGER`; a user is a
  member at most once; only `ACTIVE` projects change (`COMPLETED` can be reopened,
  `CANCELLED` is final).

## Consequences

- `canEdit` / `myRole` are returned with each project so the UI can act without extra calls.
- Membership changes take effect immediately (they are read from the database, not from the JWT).
- `identity`'s admin endpoints (users, organizations) are currently *not* organization-scoped;
  aligning them with A8 is follow-up work (see ADR-0005 for the boundary).
