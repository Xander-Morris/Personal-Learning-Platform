# 2. Change the database only through Flyway

**Status:** in use. Written down after it was built.

## Problem

Every copy of the database needs the same tables, and changes must not lose data.

## Options

| Option | For | Against |
|---|---|---|
| **Numbered SQL files (Flyway)** | Every change is visible, reviewable and runs in the same order everywhere | You write the SQL yourself |
| Let Hibernate update tables | No SQL to write | It can't tell a rename from a new column, and nothing records what changed |
| Change tables by hand | Quick once | Copies drift apart |

## Choice

Flyway makes every change. Hibernate only checks that the Java entities match the tables, and stops the backend if they don't. Mistakes appear at startup rather than when someone uses the feature.

## Cost

- A new field means changing both the SQL and the entity.
- A migration that has run can't be edited. Corrections need a new file.

See [how to change the database](../reference/database.md#changing-the-database).
