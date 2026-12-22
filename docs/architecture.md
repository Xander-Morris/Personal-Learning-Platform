# Architecture

## The parts

```mermaid
flowchart LR
    Browser["Website in your browser<br/>React"] -->|"/api requests"| Vite["Vite dev server<br/>port 5173"]
    Vite -->|forwards /api| Backend["Backend<br/>Spring Boot, port 8080"]
    Backend --> DB[("PostgreSQL<br/>port 5432")]
    Backend --> Files["Course files<br/>local folder"]
    Backend --> Ollama["Ollama, a local AI model<br/>port 11434"]
    Browser <-->|messages| Ext["Browser extension"]
    Ext -->|reads| Canvas["School's Canvas"]
    Ext -->|"uploads through /api"| Vite
```

| Part | Folder | Job |
|---|---|---|
| Website | `frontend/` | Shows pages, collects input, keeps fetched data fresh |
| Extension | `extension/` | Reads classes from Canvas with your own login, and uploads them |
| Shared types | `shared/` | The messages between the website and the extension |
| Backend | `backend/` | Checks who you are, applies the rules, reads and writes data |
| Database | `backend/src/main/resources/db/migration/` | Stores data and enforces basic rules, such as unique emails |

| Ollama | Installed separately | Runs the model that finds topics and explains them. [Why](decisions/0007-local-model.md) |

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

- **Security** (`config/SecurityConfig.java`) turns away requests that aren't allowed. Only creating an account and logging in are open to everyone; new endpoints require a login by default. Uploads from the extension have separate rules in `canvas/UploadSecurityConfig.java`.
- **Controllers** translate between HTTP and Java, and hold no business rules.
- **Services** hold the rules, and run each operation in a database transaction.
- **Repositories** read and write the database. Most use JPA entities. `study/` uses plain SQL, because its questions join many tables.
- **DTOs** (the `dto/` folders) define what may come in and go out. The `User` entity is never returned directly, so a stored password hash can't slip into a response.

Backend code is grouped by feature. Users are in `user/`, syncing in `canvas/`, classes in `course/`, file contents in `storage/`, and topics, ranking and tips in `study/`, rather than spread across folders for controllers and services. A new feature gets its own package.

## How errors reach the page

When a field is wrong, the backend names it:

```json
{ "status": 409, "detail": "An account with this email already exists",
  "errors": { "email": "An account with this email already exists" } }
```

`ApiExceptionHandler` builds this response. In the website, `api/client.ts` turns it into an `ApiError`, and the form shows the message beside the matching input. Rules are therefore defined by the backend, and the page doesn't need a copy of every message.

If the backend can't be reached, the page says so and offers to try again.

## How the website handles data

TanStack Query fetches and caches backend data. The signed-in user is stored under the key `['me']`, and `App.tsx` uses it to decide what to show:

| Value | Page |
|---|---|
| A user | The page for the address: Today, a topic, or Settings |
| `null` | Log in |
| An error | The message, with a "Try again" button |

Nothing about the login is kept in browser storage. After a reload, the website simply asks the backend who is signed in.

## Work in the background

Reading course material with the model takes from seconds to an hour, so it runs on one background thread in the backend. What still has to be read is worked out from the database each time. Nothing is lost when the backend restarts, and no separate queue is needed. [How reading works](features/study-guidance.md#reading).

## Planned

These ideas are not built, and may change:

- **Cloud storage** for course files, in place of the local folder.
- **Search** that combines matching words with matching meaning.
- **Links between topics**, from ideas to the ones they build on.
