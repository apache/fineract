---
name: fineract-database
description: Add or change Apache Fineract database schema and seed data with Liquibase, covering where a changelog part goes and how it is included, the PostgreSQL and MySQL contexts, the DDL safety, registration and backward-compatibility checks, the generated aggregated and archived changelogs and the release markers, seed rows such as permissions and configurations, and how Java code reaches the database. Use when adding or editing a Liquibase changelog, a table, column, index or seed row, a JPA relationship or a native SQL query, or when a database check fails in CI.
---

# Fineract Database Changes

Paths are relative to the repository root, `db.changelog-master.xml` is
`fineract-provider/src/main/resources/db/changelog/db.changelog-master.xml`, and
`persistence.adoc` is `fineract-doc/src/docs/en/chapters/architecture/persistence.adoc`. Each
rule below comes from the file or check named next to it; if this skill and that source
disagree, the source wins.

## Where a change goes

Liquibase runs only the changelogs that `db.changelog-master.xml` reaches. Each tree has
its own `parts` directory, its own numbering and its own master changelog:

| Tables of | Parts directory | Included by |
| --- | --- | --- |
| The tenant database (core) | `fineract-provider/src/main/resources/db/changelog/tenant/parts` | `tenant/changelog-tenant.xml` |
| The tenant store (`fineract_tenants`) | `fineract-provider/src/main/resources/db/changelog/tenant-store/parts` | `tenant-store/changelog-tenant-store.xml` |
| A module with its own tree (loan, savings, progressive loan, working capital loan, loan origination, investor, command) | `<module>/src/main/resources/db/changelog/tenant/module/<name>/.../parts` | The `module-changelog-master.xml` that includes the other parts of that directory |

Never put a change in these places:

| Directory | What it holds |
| --- | --- |
| `fineract-provider/src/main/resources/db/changelog/<tenant\|tenant-store>/aggregated/<postgresql\|mysql>` | The aggregated changelogs (`ddl.xml`, `dml.xml`, `fk.xml`), generated after each release by `generateAggregatedChangelogs` (release step 13). They replace the standalone changesets of all earlier releases on a fresh install. The task also generates `tenant-store/aggregated/default-tenant.xml` and both `guard.xml` files. Keep the optional PostgreSQL trigram indexes in standalone part 0301 so Liquibase can retry them |
| `<module>/src/archive` | Standalone changelogs of earlier releases, moved there by `archiveReleaseChangelogs`. Outside the jar; nothing may include them |
| `fineract-provider/src/main/resources/db/changelog/<tenant\|tenant-store>/release-markers.xml` | The `release-<version>` marker changesets, added only by the release manager (release step 3). Their includes stay last in `db.changelog-master.xml` |

`persistence.adoc`, "Aggregated changelogs" and "Rules to follow", describes the layout.

1. Put the change in the tree of the module that owns the table. A core part that alters a
   module's tables goes in `tenant/final-changelog-tenant.xml`, which runs after the modules
   (comment in `db.changelog-master.xml`).
2. Name the file with the next free number of that directory and what it does, like
   `0248_add_dates_to_client_identifier.xml` in the core tree, and add its `<include>` at the
   end of the master changelog. Another open PR may take the same number first; renumber when
   you rebase.
3. Run `./scripts/check-liquibase-changelog-registration.sh --base-ref origin/develop`. It
   fails on a part that no master includes, a master that `db.changelog-master.xml` does not
   reach, a file included twice or an include of a missing file, and warns when a new part
   reuses a number. CI runs it in `.github/workflows/verify-liquibase-changelog-registration.yml`.
   It only looks at `src/main/resources`, so the archived changelogs in `src/archive` are
   left out, and only at numbered files under `parts/`, so it does not check the aggregated
   changelogs or their includes in `db.changelog-master.xml`. Once the aggregates are present,
   run `python3 scripts/check_aggregated_includes.py` to check their order and contexts.
   Run it again after resolving a conflict in a master changelog: a lost `<include>` breaks
   nothing visibly, the part just never runs.
4. Never edit, rename or move a changeset that is already on develop; add a new one.
   Liquibase identifies a changeset by its id, author and file path, so a moved file runs
   again, and it refuses to start when the checksum of a changeset it has run changes. The
   few old changesets that were edited carry `<validCheckSum>` entries, for example
   `fineract-provider/src/main/resources/db/changelog/tenant/parts/0015_add_business_date.xml`.
   The same goes for the aggregated changelogs: a fix to a table they create is a new
   standalone changeset, never an edit of `ddl.xml` or `dml.xml`. Only the release step
   regenerates them, and only the archive task moves files to `src/archive`.
5. Do not use `runOnChange` or `runAlways` in a new changeset. Once its release is archived,
   the changeset no longer exists for Liquibase, and the aggregated changelogs only hold the
   state it left (`persistence.adoc`, "Rules to follow").

## Databases and contexts

1. PostgreSQL is the supported database; MySQL and MariaDB are deprecated but still
   supported (`persistence.adoc`, "Database support"). CI runs the integration tests on all
   three (`.github/workflows/build-postgresql.yml` and its MySQL and MariaDB variants).
   The MySQL integration tests and database unit tests run only on develop and on `1.*`
   release tags, not on pull requests.
2. The contexts are `mysql`, `postgresql`, `tenant_db`, `tenant_store_db` and the active
   Spring profiles. Never use `initial_switch` (`persistence.adoc`, "Database schema
   migration"). The includes in `db.changelog-master.xml` already set `tenant_db` or
   `tenant_store_db`, so a part only needs `context="mysql"` or `context="postgresql"` on
   the changesets whose types or SQL differ.
3. Where the types differ, write one changeset per database. For example,
   `fineract-loan-origination/src/main/resources/db/changelog/tenant/module/loanorigination/parts/0005_wc_loan_originator_mapping.xml`
   declares `created_on_utc` as `DATETIME(6)` on MySQL and `TIMESTAMP WITH TIME ZONE` on
   PostgreSQL, with `created_by` and `last_modified_by` as foreign keys to `m_appuser`.
4. For the current date, the current time or a UUID in a changeset, use the
   `${current_date}`, `${current_datetime}` and `${uuid}` properties defined at the top of
   `db.changelog-master.xml`.
5. In Java, put a database-specific function in a native query through
   `DatabaseSpecificSQLGenerator`, and extend it when a function is missing
   (`persistence.adoc`, "Data-access layer").
6. Map every new JPA relationship with `FetchType.LAZY`; a PR that adds an `EAGER` one is
   rejected (`persistence.adoc`, "Data-access layer").

## DDL safety

`.github/workflows/verify-liquibase-ddl-safety.yml` runs `scripts/check-liquibase-ddl-safety.sh`
on the changelog files a PR changes. It leaves out the aggregated changelogs (`/aggregated/`)
and the archived ones (`src/archive`): the first are generated and only run on a fresh
install, the second are moved, not new. A PR that changes the aggregated or archived
changelogs is checked by `.github/workflows/verify-liquibase-aggregated-diff.yml` instead,
which compares a fresh install from the aggregated changelogs with one through the
release's changelogs on PostgreSQL, MySQL and MariaDB. Run it locally with
`./scripts/check-liquibase-ddl-safety.sh --base-ref origin/develop --head-ref HEAD`.

1. On MySQL, declare date-time columns as `DATETIME(6)`. A plain `DATETIME` blocks the
   build, because MySQL would drop the fractional seconds. On PostgreSQL, the `_utc` and
   audit columns are `TIMESTAMP WITH TIME ZONE`, so write one changeset per database for them
   (point 3 of "Databases and contexts").
2. An index on a table that the PR does not create must not lock it on PostgreSQL. Use raw
   `CREATE INDEX CONCURRENTLY` in a changeset with `runInTransaction="false"` and
   `context="postgresql"`, and a separate MySQL changeset, as
   `fineract-provider/src/main/resources/db/changelog/tenant/parts/0177_acc_journal_entry_index.xml`
   does. A `<createIndex>` on such a table blocks the build unless its changeset runs only
   on MySQL.
3. `dropColumn`, `dropTable`, `renameColumn`, `renameTable`, `modifyDataType`,
   `addNotNullConstraint`, and an `addColumn` with `nullable="false"` and no default block
   the build on the tables listed in `config/liquibase/critical-tables.txt`, and are
   warnings on other tables. `config/liquibase/dangerous-operations.txt` gives the reason for
   each. The check treats tables that the same PR creates as safe.
4. Some DDL reads or writes all rows of a table. On a high-volume table (see "DML safety"),
   these operations block the build: `addForeignKeyConstraint`, `addUniqueConstraint`,
   `addNotNullConstraint`, `modifyDataType`, an `addColumn` with a `value*` attribute, an
   `addColumn` with a `defaultValueComputed` that is not `NULL` or a constant (for example
   `CURRENT_TIMESTAMP` or a function call), and the same changes in raw `ALTER TABLE` SQL.
   On PostgreSQL, add a foreign key with `NOT VALID`, then use `VALIDATE CONSTRAINT` in a
   later changeset. Use `NULL` or a constant default value, and fill existing rows with a
   batched backfill.
5. The `ddl-safety-override` label makes the check report without blocking. Only a
   maintainer can add it, so explain in the PR why the operation is safe.

## DML safety

`.github/workflows/verify-liquibase-dml-safety.yml` runs `scripts/liquibase-dml-safety/check.py`
on the changesets that a PR adds or changes. The check finds `INSERT`, `UPDATE`, `DELETE`,
`SELECT` and `CREATE TABLE ... AS SELECT` statements with a run time that increases with the
size of a high-volume table.

1. The high-volume tables are the tables in `config/liquibase/high-volume-tables.txt` and
   all tables with a foreign key to one of them. The check calculates this list again from
   the schema in each run, so you do not add new child tables to the file.
2. Layer 1 parses each statement and compares it with the schema that the PR makes on
   PostgreSQL and on MySQL. A statement on a high-volume table blocks the build if it has no
   `WHERE` clause, or if the filter cannot use an index. A correlated subquery, a backfill
   from a join, and `GROUP BY`, `DISTINCT` or `ORDER BY` on all rows also block the build. The report gives the
   rule (`DML-01` to `DML-12`) and the database for each finding.
3. Layer 2 runs `EXPLAIN` on PostgreSQL. Before the run, the check sets the statistics of
   the high-volume tables to the row counts in `config/liquibase/volume-profile.txt`. A
   sequential scan of a high-volume table blocks the build. A row estimate above the
   warning threshold gives a warning, and an estimate above the blocking threshold blocks
   the build.
4. A batched backfill gives only a warning. A batched backfill uses one changeset for each
   database, `runInTransaction="false"`, keyset pagination on `id`, a `LIMIT` of about
   10,000 rows, and a `COMMIT` after each batch.
5. The check cannot parse `customChange`, `sqlFile` and some procedural SQL. If such a
   changeset uses a high-volume table, the check blocks the build until a person examines it.
   A procedural block with only DDL does not block the build. Such a block has no DML, no
   dynamic SQL and calls only known functions such as `pg_sleep` or `SLEEP`. An example is an
   `ALTER TABLE` in a loop that tries again for the lock.
6. The `dml-safety-override` label makes the check report without blocking. Only a
   maintainer can add it, so explain in the PR why the statement is safe.

To run the checker tests, use this command:
`python3 -m unittest discover -s scripts/liquibase-dml-safety/tests`.
The tests and the check need `sqlglot` from `scripts/liquibase-dml-safety/requirements.txt`.
The workflow runs the tests on each PR, also when no changeset contains DML.

## Backward compatibility

During a rolling upgrade the old code runs against the new schema, so add columns as
nullable or with a default, and drop or rename a column only after a release in which no
code uses it (`config/liquibase/dangerous-operations.txt`). These workflows, called from
`.github/workflows/full-build-ci.yml`, check the migrations:

1. `verify-liquibase-backward-compatibility.yml` starts the base commit's backend on a fresh
   PostgreSQL database, then starts the PR's backend on the same database, so every new
   changeset must run as an upgrade.
2. `regression-safety-db-changes.yml` runs on PRs that change a changelog. It runs the
   `@RegressionSafety` E2E scenarios three times: old code with the old schema, old code with
   the new schema, and new code with the new schema. A failure only in the second run means
   the old code cannot work with the new schema.
3. `liquibase-only-postgresql.yml` runs the migrations alone, with the `liquibase-only`
   Spring profile, on a fresh PostgreSQL database.

## Seed rows

Some changes need a row that the code expects to exist. Insert it in the same change:

| When you add | Insert a row into | Example |
| --- | --- | --- |
| A command or another action that checks a permission | `m_permission`, and for a write command also its `<CODE>_CHECKER` row | `fineract-working-capital-loan/src/main/resources/db/changelog/tenant/module/workingcapitalloan/parts/0084_wc_loan_missing_command_permissions.xml` |
| A global configuration | `c_configuration` | `fineract-provider/src/main/resources/db/changelog/tenant/parts/0267_add_retained_earning_wc_report_global_configuration.xml` |
| A scheduler job (`JobName` value) | `job` | `fineract-savings/src/main/resources/db/changelog/tenant/module/savings/parts/parts/2001_add_savings_accrual_job.xml` |
| An external business event type | `m_external_event_configuration`, with `enabled` false | `fineract-provider/src/main/resources/db/changelog/tenant/parts/0243_add_client_lifecycle_event_configuration.xml` |

1. Tests that run as the superuser do not notice a missing `m_permission` row. It fails only
   when maker-checker is enabled, where
   `ConfigurationDomainServiceJpa.isMakerCheckerEnabledForTask` throws
   `PermissionNotFoundException`, or for a role that needs to be granted the permission.
   Without the `<CODE>_CHECKER` row (`action_name` `<ACTION>_CHECKER`), only
   `CHECKER_SUPER_USER` can approve the command, because
   `PortfolioCommandSourceWritePlatformServiceImpl` checks `taskPermission + "_CHECKER"`. The
   0084 example adds such rows that were missing.
2. Guard an insert with `<preConditions onFail="MARK_RAN">` and a `sqlCheck` for the row, as
   the `m_permission` and `c_configuration` examples above do, so that a database that
   already has the row skips the changeset.
3. Integration tests compare some of these tables with lists kept by hand:
   `GlobalConfigurationHelper`, `SchedulerJobsTest` and `ExternalEventConfigurationTestData`
   in `integration-tests`. Update them in the same change.

## Verify

1. Run the registration and DDL safety scripts above.
2. Start the backend on a fresh database (`CONTRIBUTING.md`, "Cucumber E2E tests", shows
   `createPGDB` and `bootRun`) and read the log for the changesets that ran. Then start it on
   a database that develop created, to check the upgrade.
3. If you wrote a changeset for one database only, check the other one too, or watch the
   MariaDB jobs in CI: the PostgreSQL run cannot catch it. The MySQL integration tests
   and database unit tests do not run on pull requests, so run a MySQL-specific change
   locally on MySQL.
