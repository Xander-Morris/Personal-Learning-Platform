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

## Canvas and course tables

Added for [Canvas sync](../designs/2026-12-21-canvas-sync.md).

```mermaid
erDiagram
    users ||--o| canvas_connections : "reads from"
    users ||--o{ canvas_syncs : runs
    users ||--o{ courses : owns
    courses ||--o{ course_modules : has
    course_modules ||--o{ module_items : has
    courses ||--o{ assignments : has
    courses ||--o{ pages : has
    courses ||--o{ announcements : has
    courses ||--o{ course_files : has
```

| Table | One row is | Worth knowing |
|---|---|---|
| `canvas_connections` | The Canvas site an account uses | One per account |
| `canvas_syncs` | One press of Sync | Holds progress, skipped parts, and a hash of the upload token |
| `courses` | A class | Unique per account, Canvas site and Canvas ID |
| `course_modules`, `module_items` | A module, and one line in it | `position` keeps Canvas's order |
| `assignments` | An assignment | `due_at` is empty when there is no due date |
| `pages`, `announcements` | A page or announcement | The HTML has already been cleaned |
| `course_files` | A file's details | The contents are [stored elsewhere](../decisions/0005-file-storage.md) |

- **Everything has two IDs.** `id` is ours. `canvas_id` is Canvas's, and is stored as text because Canvas sometimes uses IDs that aren't plain numbers.
- **`course_files` has two dates.** `canvas_updated_at` is the version Canvas has now, and `stored_updated_at` is the version we hold. When they differ, the next sync fetches the file again.
- **Deleting cascades.** Deleting an account or a class removes all its rows. The backend then deletes the stored files.

Column details are in `V2__create_canvas_sync.sql`.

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
