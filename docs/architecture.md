# Architecture

## The parts

```mermaid
flowchart LR
    Browser["Website in your browser<br/>React"] -->|"/api requests"| Vite["Vite dev server<br/>port 5173"]
    Vite -->|forwards /api| Backend["Backend<br/>Spring Boot, port 8080"]
    Backend --> DB[("PostgreSQL<br/>port 5432")]
```

| Part | Folder | Job |
|---|---|---|
| Website | `frontend/` | Shows pages, collects input, keeps fetched data fresh |
| Backend | `backend/` | Checks who you are, applies the rules, reads and writes data |
| Database | `backend/src/main/resources/db/migration/` | Stores data and enforces basic rules, such as unique emails |

This is the development setup. How the site would be hosted for real hasn't been decided.

**Why the website calls `/api` on its own address:** Vite forwards those requests to the backend, so the browser sees a single site. Login cookies then work without cross-site (CORS) rules. A hosted version needs the same arrangement.

## How a request moves through the backend

Changing your name is a good example:

```mermaid
sequenceDiagram
    participant Web as Website
    participant Security as Spring Security
    participant Controller as UserController
    participant Service as UserService
    participant DB as Database
    Web->>Security: PATCH /api/users/me
    Security->>Security: Check CSRF token and login session
    Security->>Controller: Signed-in user's ID
    Controller->>Controller: Check the submitted fields
    Controller->>Service: update(id, request)
    Service->>DB: Load and save the user
    Service-->>Web: UserResponse, without the password
```

Each layer has one job:

- **Security** (`config/SecurityConfig.java`) turns away requests that aren't allowed. Only creating an account and logging in are open to everyone; new endpoints require a login by default.
- **Controllers** translate between HTTP and Java, and hold no business rules.
- **Services** hold the rules, and run each operation in a database transaction.
- **Repositories** read and write the database.
- **DTOs** (`user/dto/`) define what may come in and go out. The `User` entity is never returned directly, so a stored password hash can't slip into a response.

Backend code is grouped by feature. Everything about users is in `user/`, rather than spread across folders for controllers and services. A new feature gets its own package.

## How errors reach the page

When a field is wrong, the backend names it:

```json
{ "status": 409, "detail": "An account with this email already exists",
  "errors": { "email": "An account with this email already exists" } }
```

`ApiExceptionHandler` builds this response. In the website, `api/client.ts` turns it into an `ApiError`, and the form shows the message beside the matching input. Rules are therefore defined by the backend, and the page doesn't need a copy of every message.

If the backend can't be reached, the page says so and offers to try again.

## How the website handles data

TanStack Query fetches and caches backend data. The signed-in user is stored under the key `['me']`, and `App.tsx` uses it to choose a page:

| Value | Page |
|---|---|
| A user | Home |
| `null` | Log in |
| An error | The message, with a "Try again" button |

Nothing about the login is kept in browser storage. After a reload, the website simply asks the backend who is signed in.

## Planned

These ideas are not built, and may change:

- **Canvas sync** through a browser extension. See the [design](designs/2026-12-21-canvas-sync.md).
- **Document processing** in the background with a job queue, so large files don't hold up a page.
- **File storage** outside the database.
- **Search** that combines matching words with matching meaning.
- **A concept graph** that links ideas to the ones they build on.
