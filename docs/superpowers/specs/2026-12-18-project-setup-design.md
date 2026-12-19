# Project setup design

**Status:** approved 2026-12-18

## Intent
A runnable full-stack base for the Personal Learning Platform: a Spring Boot backend, a React frontend and a real SQL connection, with every piece free to use. Features such as document upload are built on top of it later.

## Goals
- One page shows whether the backend and the database are connected, or a clear error.
- The database password never enters git.
- Table changes are versioned from the first table onward.

## Non-goals
Login, uploads, the job queue, AI processing and hosting.

## Constraints
- No paid services.
- Java 27, Spring Boot 4.2.1, Maven through its wrapper, package `com.learningplatform`.
- React, TypeScript, Vite, Tailwind and TanStack Query (from the README), using npm.
- PostgreSQL 19, already installed on the development PC.

## Approaches considered
| Where PostgreSQL runs | Trade-off |
|---|---|
| **Installed locally (chosen)** | Least setup, offline, no usage caps. Adding the pgvector extension later takes extra work. |
| Docker Desktop | Easy to reset and to add pgvector, but also needs WSL. |
| Hosted free tier | No install, but needs internet and has caps that can change. |

## Design
- **Databases:** `learning_platform` and `learning_platform_test`, owned by a `learning_platform` role that is not a superuser. A setup script creates them and writes the git-ignored `backend/application-local.properties`.
- **Migrations:** Flyway, in `backend/src/main/resources/db/migration`. None exist yet.
- **API:** `GET /api/status` always returns 200 with `{"backend":"UP","database":"UP"|"DOWN"}`. `/actuator/health` is also available.
- **Startup:** the backend needs the database in order to start, because Flyway runs first. `DOWN` therefore means the database was lost after startup.
- **Frontend:** Vite forwards `/api` to `localhost:8080` in development, so no cross-origin setup is needed.

## Decided for later
The job queue described in `docs/backend.md` will use PostgreSQL at first, rather than a separate service.

## Left to the builder
File layout, styling of the status page, and test tooling. Plain JDBC is used for now; JPA can be added with the first stored entity.
