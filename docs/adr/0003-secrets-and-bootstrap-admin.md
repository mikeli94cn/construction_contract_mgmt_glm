# ADR-0003: JWT secrets and the seeded admin bootstrap

**Status:** Accepted (2026-11-28)

## Context

Engineering requirement: "Never hard-code credentials." The system still needs a
bootstrap admin to be able to log in after the first deployment (V1 migration).

## Decision

- All secrets enter through environment variables with `${ENV:default}` placeholders
  only (`application.yml`); `docker-compose.yml` reads them from the git-ignored `.env`
  and fails fast (`${VAR:?}`) when unset. `.env.example` documents every variable.
- The JWT secret must be ≥ 32 bytes; `JwtProperties` rejects a missing/short secret at
  startup (fail fast instead of silently insecure tokens).
- The initial `admin` account is seeded by migration V1 with a BCrypt hash supplied as
  a Flyway placeholder (`CCM_ADMIN_PASSWORD_HASH`). The committed default hash is the
  documented local-development bootstrap password `Admin@12345`; non-local environments
  MUST override it via `.env`. Password changes per user are a fast-follow (the service
  layer exposes `User.changePassword`; a dedicated endpoint lands with user-profile work).

## Consequences

- No credentials in the repository; deployments stay reproducible.
- The seeded-admin default is a known public value — it exists only to make the first
  login possible and must be replaced (or the account deactivated) in real deployments.
