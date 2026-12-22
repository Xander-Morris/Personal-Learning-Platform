# Database

PostgreSQL stores the data. [Flyway](../decisions/0002-flyway-migrations.md) creates and updates the tables when the backend starts.

## `users`

| Column | Type | Notes |
|---|---|---|
| `id` | UUID | Primary key, created by the backend |
| `email` | Up to 100 characters | Unique, always trimmed and lowercase |
| `first_name`, `last_name` | Up to 100 characters | Required |
| `password` | Up to 255 characters | A bcrypt hash, never the password itself |
| `created_at`, `updated_at` | Time with time zone | Set by the backend |

The table is called `users` because `user` is a reserved word in PostgreSQL.

Flyway also keeps a table named `flyway_schema_history`, which records the changes that have run. Don't edit it.

## Changing the database

1. Add a file to `backend/src/main/resources/db/migration`, named with the next number: `V2__create_courses.sql`. Note the two underscores.
2. Update the matching Java entity.
3. Update this page.
4. Run the backend tests. The backend won't start if the entity and the table don't match.

Never edit a migration that has already run. Flyway notices the difference and stops the backend from starting. Add a new migration that corrects the old one.

## Databases on your computer

| Name | Used by |
|---|---|
| `learning_platform` | The running app, unless `DATABASE_URL` is set |
| `learning_platform_test` | Automated tests, always |

`scripts/setup-database.ps1` creates both. API tests undo their changes after each test.
