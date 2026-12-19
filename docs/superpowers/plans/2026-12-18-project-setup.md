# Project Setup Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** A Spring Boot backend, PostgreSQL database and React frontend that demonstrably talk to each other.

**Architecture:** The browser calls `/api/status` through Vite's dev proxy. The backend checks its connection pool and reports the result.

**Tech Stack:** Java 27, Spring Boot 4.2.1, Flyway, PostgreSQL 19, React, TypeScript, Vite, Tailwind, TanStack Query, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-18-project-setup-design.md`

## Global Constraints
- No paid services, and no secrets in git.
- Backend on port 8080, frontend on port 5173, API paths under `/api`.

## Review Focus
- Database stops while the app runs: status answers `DOWN` within seconds (Task 2).
- Backend not running: the page says so rather than loading forever (Task 3).
- Setup script run twice: it succeeds and the saved password still works (Task 1).
- Backend started from the repo root or from `backend/`: local settings are found either way (Task 2).

### Task 1: Database setup script
**Files:** Create `scripts/setup-database.ps1`, `backend/application-local.example.properties`
**Produces:** both databases, and `spring.datasource.password` in `backend/application-local.properties`
- [x] Write the script with `-Port` (default 5432) and `-AdminUser` (default `postgres`)
- [x] Run it twice against a temporary PostgreSQL server; both runs exit 0 and the role can log in

### Task 2: Backend
**Files:** Create `backend/` from Spring Initializr; `status/StatusController.java`, `status/StatusResponse.java`; tests `status/StatusControllerTests.java`, `BackendApplicationTests.java`
**Consumes:** Task 1's databases and settings file
**Produces:** `GET /api/status` returning `{"backend":"UP","database":"UP"|"DOWN"}`
- [x] Write tests: `UP` when the connection is valid, `DOWN` when it is invalid or throws; the app starts and health returns 200
- [x] Run `./mvnw test`; the status tests fail
- [x] Implement `StatusController.status(): StatusResponse` using `Connection.isValid`
- [x] Run `./mvnw test`; all pass

### Task 3: Frontend
**Files:** Create `frontend/` from the Vite `react-ts` template; `src/api/status.ts`, `src/App.tsx`, `src/App.test.tsx`
**Consumes:** `GET /api/status`
- [x] Write tests: both connected; database down; backend unreachable
- [x] Run `npm test`; they fail
- [x] Implement `fetchStatus(): Promise<Status>` and the page with `useQuery`
- [x] Run `npm test`, `npm run lint` and `npm run build`; all pass

### Task 4: End-to-end check and README
- [x] Run everything together; stop the database, then the backend, checking the status each time
- [x] Add setup and run instructions to the README, keeping the user's edits
