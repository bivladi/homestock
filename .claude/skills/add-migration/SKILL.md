---
name: add-migration
description: Use when the database schema of the Java app changes, such as a new table, column, index or constraint, or when existing rows need a new form
---

# Add a migration

Flyway runs every file in `backend/src/main/resources/db/migration` once, in order, when the backend starts. A database that has run a file never runs it again, so **a migration on `main` is never changed, renamed or deleted**. A hook and CI refuse it. A mistake is fixed by the next migration. One that exists only on your branch may still change, but then local databases that ran it need `just infra-reset`, which deletes all local data: ask the person first.

## 1. Name the file

`V<n>__<what>.sql`, such as `V3__invitation.sql`. `<n>` is the next free number, on `main` too:

```bash
git fetch -q origin && git ls-tree --name-only origin/main backend/src/main/resources/db/migration/
```

If `main` gets the same number before you merge, rename yours.

## 2. Write the test first

It fails because the table or column does not exist yet.

- **A new table:** a `*PersistenceIntegrationTest` that extends `DatabaseTest` and inserts rows with `JdbcClient`. Test what the database must refuse even when Java has a bug: a duplicate, an unknown status, a missing parent.
- **An index:** a test with as many rows as a large household has, next to a much larger one, and a limit in seconds. Run it with and without the index, and leave the index out when it makes no difference. A foreign key without one makes every deletion of the parent read the whole table.
- **A change to an existing table:** also a test with rows from before the change. Migrate a new empty schema to the previous version (`Flyway.configure()…target("<n-1>")`), insert rows, migrate to the end, and check the rows.

## 3. Write the SQL

- Ids: `uuid primary key default uuidv7()`. Creation times: `timestamptz not null default now()`.
- Text is `text`, without a length: Java checks lengths, because it counts characters as people do. Fixed values get a `check` with the full list.
- `references` for every id of another table in the `core` schema. An index for each way the table is searched, unless a primary key or unique index already starts with those columns.
- A comment on the table that names the spec section, and on every column whose meaning is not obvious, such as what null means.
- No personal data or test data.
- A table that a library owns is copied from the library as it is, with its name and version in a comment, and the library's own schema creation is turned off. A test that changes its rows by hand first looks at one the library wrote: it may fill columns you would leave empty.

### Existing rows

| Change | Safe way |
|---|---|
| New `not null` column | With a default, or: add it nullable, fill it, then `set not null`, all in this migration |
| New unique index, `check` or foreign key | First find rows that break it, and repair them in the same migration, or ask what to do with them |
| Rename or change of type | Add the new column and copy. Drop the old one in a later pull request, when no running version reads it |
| Drop a column or table | Only when nothing on `main` reads it. The data is gone, so ask first |

## 4. Java

Hibernate only checks the schema (`ddl-auto: validate`). Add a field to the entity for each column the app uses; columns with a database default get `@Generated`. The app does not start when an entity names a column that does not exist.

## Finish

- `just lint-java test-java`
- After committing: `uv run --no-project --python 3.13 python scripts/check_migrations.py --base origin/main` prints nothing.

The `ai` schema of the Python service will use Alembic, which is not set up yet. It comes with the first AI table.
