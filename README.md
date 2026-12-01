# Construction Contract Management System

A modular-monolith system for managing the lifecycle of construction contracts:
organizations & users, projects, business partners, contracts with approval
workflow, change orders, payments, final settlement, and audit.

> Specification: [`docs/PROJECT_SPEC.md`](docs/PROJECT_SPEC.md) ·
> Architecture & plan: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) ·
> Decisions: [`docs/adr/`](docs/adr/)

## Stack

| Layer      | Technology                                        |
| ---------- | ------------------------------------------------- |
| Backend    | Java 21 LTS, Spring Boot 3.5, Spring Security (JWT) |
| Database   | MySQL 8.4, Flyway migrations                      |
| Frontend   | Vue 3, TypeScript, Vite, Element Plus, Pinia, vue-i18n |
| Deployment | Docker Compose (MySQL + backend + nginx/SPA)      |
| Testing    | JUnit 5, Mockito, Testcontainers (MySQL 8.4), Vitest |

## Getting started (Docker Compose)

```bash
cp .env.example .env        # then edit: passwords + a JWT secret (openssl rand -base64 48)
docker compose up --build
```

- Web app: http://localhost:8014 (nginx serving the SPA, proxying `/api` to the backend)
- Swagger UI: http://localhost:8024/swagger-ui.html
- MySQL published at http://localhost:3346 for database clients
- Seeded admin: username `admin`, password `Admin@12345` — **change it / set
  `CCM_ADMIN_PASSWORD_HASH` in `.env` for anything beyond local development.**

## Local development (without Docker)

Backend (needs a running MySQL, e.g. the compose `mysql` service published on
host port 3346):

```bash
cd backend
DB_PASSWORD=... JWT_SECRET=$(openssl rand -base64 48) mvn spring-boot:run
```

Frontend (Vite dev server proxies `/api` to `http://localhost:8024`):

```bash
cd frontend
npm install
npm run dev
```

## Build & test

```bash
cd backend  && mvn verify          # unit + Testcontainers integration tests
cd frontend && npm test && npm run build
```

## Repository layout

```
├── docs/                     # specification, architecture, ADRs
├── docker-compose.yml        # mysql + backend + nginx(frontend)
├── .env.example              # template for credentials (real .env is git-ignored)
├── backend/                  # Spring Boot app, package-by-feature (com.ccm.*)
│   └── src/main/resources/db/migration/   # Flyway (V1__identity.sql, …)
└── frontend/                 # Vite + Vue 3 + TS + Element Plus SPA
    └── src/{api,components,i18n,layouts,router,stores,views}
```

## Implementation status

- [x] **Phase 0 — Skeleton**: Boot app + Flyway wiring, shared kernel (error model,
      security skeleton, OpenAPI), Docker Compose, SPA shell with login route.
- [x] **Phase 1 — Identity & auth**: V1 migration, login/refresh/me, user & role
      management, JWT issuance/validation, global error handling, unit + integration tests.
- [x] **Phase 2 — Projects**: V2 migration, project CRUD with optimistic locking,
      project members and roles, project-level access service (members only see their own
      projects; managers edit), status lifecycle, cancel guard port, list/detail UI.
- [x] **Phase 3 — Business partners**: V3 migration, partner & contact CRUD with the
      single-primary-contact rule, status lifecycle (`ACTIVE ⇄ SUSPENDED → BLACKLISTED`),
      organization-wide partner directory, list/detail UI with contact management.
- [ ] Phase 4 — Contracts & documents · [ ] Phase 5 — Approval
      workflow · [ ] Phase 6 — Change orders · [ ] Phase 7 — Payments · [ ] Phase 8 —
      Settlement · [ ] Phase 9 — Audit, reporting & hardening

### Project rules in short

| Who | Sees | Can modify |
| --- | --- | --- |
| `ADMIN` (own organization) | all projects of the organization | yes |
| Project member with role `MANAGER` | own projects | yes |
| Project member with another project role | own projects | no (403) |
| Not a member | nothing (404) | — |

Projects are created by `ADMIN` / `CONTRACT_MANAGER`; the creator becomes its first manager.
A project always keeps at least one manager, and only `ACTIVE` projects can be modified
(`COMPLETED` can be reopened, `CANCELLED` is final). See `docs/adr/0004` and `0005`.

Partners are an organization-wide directory: everyone in the organization can browse them,
`ADMIN` / `CONTRACT_MANAGER` manage them, and only `ACTIVE` partners are selectable for new
contracts (`ACTIVE ⇄ SUSPENDED → BLACKLISTED`, blacklist freezes the record). See `docs/adr/0006`.
