# Settings

Shared settings are in `backend/src/main/resources/application.properties`. Passwords and anything specific to your computer go in files that Git ignores:

| File | Contains | Created by |
|---|---|---|
| `backend/application-local.properties` | The local database password | `scripts/setup-database.ps1` |
| `backend/.env` | `DATABASE_URL`, if you use another database | You |

Never commit either file.

## Choosing a database

Without `DATABASE_URL`, the backend uses the local `learning_platform` database. To use another one, add a line to `backend/.env`:

```
DATABASE_URL=postgres://user:password@host/db
```

- The `jdbc:postgresql://` form also works.
- In the `postgres://` form, write special characters in the password in percent-encoded form. For example, `@` becomes `%40`.
- A username and password in a `postgres://` address replace the local ones.

`DatabaseConfig.java` converts the address, because hosting providers use the first form and Java needs the second. If the address is invalid, its error message leaves the address out, so the password doesn't end up in a log.

**Tests ignore `DATABASE_URL`,** so they can't change real data. You need to run the setup script to run them, even if the app uses a hosted database.

## Course files

`app.storage.folder` is where downloaded course files are kept. By default it is `.learning-platform/files` in your user folder. To move it, set another path in `backend/application-local.properties`, and move the existing files there yourself. Tests use `backend/target/test-files`.

## Study guidance

| Setting | Meaning |
|---|---|
| `app.study.ollama-url` | Where Ollama runs. By default this computer, `http://localhost:11434`. |
| `app.study.model` | The model. Download another with `ollama pull` before changing this. What has been read isn't read again. |
| `app.clock.fixed` | Normally empty. A moment such as `2026-11-28T17:00:00Z` makes suggestions act as if it were then, to try out a class that has ended. |

To change one on your computer only, put it in `backend/application-local.properties`.

## Settings with a reason behind them

| Setting | Why |
|---|---|
| `hikari.connection-timeout=3000` | Reports an unavailable database after 3 seconds instead of 30 |
| `prepareThreshold=0` | Avoids server-side prepared statements, which can break with hosted connection poolers |
| `ddl-auto=validate` | Hibernate checks the tables but never changes them |
| `open-in-view=false` | Database work finishes in the service, not while the response is being written |
| `cookie.same-site=lax` | Limits when other websites can cause the login cookie to be sent |

## Common problems

| Message | Fix |
|---|---|
| `the password is an empty string` | Run `scripts/setup-database.ps1`. The local database password hasn't been saved. |
| `Could not reach the server` on the website | Start the backend. If it is running, look for an error in its terminal. |
| Port 5173 is already in use | Close the other copy of the website. The port is fixed on purpose. |
