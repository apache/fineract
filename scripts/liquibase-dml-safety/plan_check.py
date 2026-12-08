#
# Licensed to the Apache Software Foundation (ASF) under one
# or more contributor license agreements. See the NOTICE file
# distributed with this work for additional information
# regarding copyright ownership. The ASF licenses this file
# to you under the Apache License, Version 2.0 (the
# "License"); you may not use this file except in compliance
# with the License. You may obtain a copy of the License at
#
# http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing,
# software distributed under the License is distributed on an
# "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
# KIND, either express or implied. See the License for the
# specific language governing permissions and limitations
# under the License.
#
"""Layer 2: PostgreSQL plan check with synthetic row counts.

The schema is empty, so the planner would estimate zero rows. The check gives each
high-volume table one physical page (a dummy row), then imports synthetic statistics
with pg_restore_relation_stats() and pg_restore_attribute_stats() (PostgreSQL 18), and
reads EXPLAIN (FORMAT JSON) of each new statement. EXPLAIN without ANALYZE runs nothing.
"""

import json

import sqlglot
from sqlglot import exp
from sqlglot.errors import ParseError

from catalog import ENTITY, is_low_selectivity, run_db_cli
from static_rules import BLOCKING, WARNING, Finding, excerpt, is_create_as

PLAN_RULES = {
    "PLAN-01": "Seq Scan on a high-volume table",
    "PLAN-02": "Estimated rows above the threshold",
}

def quote(value):
    return "'" + str(value).replace("'", "''") + "'"


def column_distinct(catalog, table, column, data_type, rows, tiers, profile):
    """Synthetic n_distinct for a column (negative values are a fraction of the rows)."""
    if column in catalog.unique_leading_columns(table):
        return -1.0
    target = catalog.foreign_key_target(table, column)
    if target in tiers:
        return float(min(rows, profile.rows(target, tiers[target])))
    if data_type.lower().startswith("bool"):
        return 2.0
    if is_low_selectivity(catalog, table, column, tiers):
        return float(profile.number("ndistinct.low_selectivity", 10))
    if data_type.lower().startswith(("date", "timestamp")):
        return float(profile.number("ndistinct.date", 3650))
    return -float(profile.number("ndistinct.other_percent", 10)) / 100.0


def statistics_sql(catalog, tiers, profile):
    """SQL that gives each high-volume table a page and synthetic statistics."""
    lines = ["SET session_replication_role = replica;"]
    for table, tier in sorted(tiers.items()):
        if not catalog.has_table(table):
            continue
        rows = profile.rows(table, tier)
        lines.append(
            "DO $seed$ BEGIN\n"
            f"  IF pg_relation_size({quote(table)}) = 0 THEN\n"
            f"    EXECUTE (SELECT format('INSERT INTO %I (%s) VALUES (%s)', {quote(table)},\n"
            "        COALESCE(string_agg(quote_ident(column_name), ','), ''),\n"
            "        COALESCE(string_agg(v, ','), ''))\n"
            "      FROM (SELECT column_name, CASE\n"
            + "".join(
                f"        WHEN data_type LIKE {quote(prefix + '%')} THEN {quote(value)}\n"
                for prefix, value in (
                    ("smallint", "1"), ("integer", "1"), ("bigint", "1"), ("numeric", "1"), ("real", "1"),
                    ("double", "1"), ("boolean", "false"), ("timestamp", "now()"), ("date", "current_date"),
                    ("time", "current_time"), ("bytea", "'\\x00'::bytea"), ("json", "'{}'"), ("uuid", "gen_random_uuid()"),
                )
            )
            + "        ELSE '''x''' END AS v\n"
            "        FROM information_schema.columns\n"
            f"        WHERE table_schema = 'public' AND table_name = {quote(table)}\n"
            "          AND is_nullable = 'NO' AND column_default IS NULL AND is_identity = 'NO'\n"
            "          AND is_generated = 'NEVER') c);\n"
            "  END IF;\n"
            "EXCEPTION WHEN OTHERS THEN\n"
            f"  RAISE WARNING 'dml-safety: no dummy row in %: %', {quote(table)}, SQLERRM;\n"
            "END $seed$;"
        )
        lines.append(
            "SELECT pg_restore_relation_stats('schemaname', 'public', 'relname', "
            f"{quote(table)}, 'relpages', GREATEST(1, (pg_relation_size({quote(table)}) / 8192))::integer, "
            f"'reltuples', {rows}::real, 'relallvisible', 0::integer);"
        )
        for column, data_type in sorted(catalog.columns(table).items()):
            distinct = column_distinct(catalog, table, column, data_type, rows, tiers, profile)
            lines.append(
                "SELECT pg_restore_attribute_stats('schemaname', 'public', 'relname', "
                f"{quote(table)}, 'attname', {quote(column)}, 'inherited', false, "
                f"'null_frac', 0::real, 'avg_width', 8::integer, 'n_distinct', {distinct}::real);"
            )
    lines.append("SET session_replication_role = DEFAULT;")
    return "\n".join(lines)


def walk_plan(node, loops=1.0):
    """Yield (node, rows per run, number of runs) for every plan node.

    Without ANALYZE the plan gives rows per run. The inner side of a nested loop and a
    correlated SubPlan run once for each row of the outer side.
    """
    yield node, float(node.get("Plan Rows", 0)), loops
    children = node.get("Plans", [])
    outer_rows = None
    for child in children:
        if child.get("Parent Relationship") == "Outer":
            outer_rows = float(child.get("Plan Rows", 0))
    for child in children:
        runs = loops
        relationship = child.get("Parent Relationship")
        if node.get("Node Type") == "Nested Loop" and relationship == "Inner" and outer_rows is not None:
            runs = loops * max(outer_rows, 1.0)
        elif relationship == "SubPlan":
            runs = loops * max(float(node.get("Plan Rows", 1)), 1.0)
        yield from walk_plan(child, runs)


def amount(value):
    return "more than 10^12" if value > 1e12 else f"about {int(value):,}"


def evaluate_plan(plan, table_rows, warning_rows, blocking_rows):
    """Return [(rule, severity, table, detail)] for one EXPLAIN plan.

    `table_rows` maps each high-volume table to its synthetic row count.
    """
    found = {}
    for node, rows, runs in walk_plan(plan):
        table = (node.get("Relation Name") or "").lower()
        if table not in table_rows:
            continue
        node_type = node.get("Node Type", "")
        repeated = f", run {amount(runs)} times" if runs > 1 else ""
        if node_type == "Seq Scan":
            found[("PLAN-01", table)] = (BLOCKING, f"Seq Scan reads {amount(table_rows[table])} rows{repeated}")
        total = rows * runs
        if total >= blocking_rows:
            severity = BLOCKING
        elif total >= warning_rows:
            severity = WARNING
        else:
            continue
        key = ("PLAN-02", table)
        current = found.get(key)
        if current is None or current[0] != BLOCKING:
            found[key] = (severity, f"{node_type} returns {amount(total)} rows in total{repeated}")
    return [(rule, severity, table, detail) for (rule, table), (severity, detail) in found.items()]


def explainable(stmt):
    """Single SQL statements that EXPLAIN accepts, regenerated by sqlglot.

    Returns (sql, creates) pairs. creates is True for CREATE TABLE ... AS SELECT:
    later statements of the changeset can read the table that it creates.
    """
    if stmt.procedural:
        return []
    try:
        trees = sqlglot.parse(stmt.sql, read="postgres")
    except (ParseError, ValueError, RecursionError):
        return []
    return [
        (tree.sql(dialect="postgres"), is_create_as(tree))
        for tree in trees
        if isinstance(tree, (exp.Select, exp.Update, exp.Delete, exp.Insert, exp.Union)) or is_create_as(tree)
    ]


def explain(psql, sql, created):
    """EXPLAIN one statement. The tables that earlier CREATE TABLE ... AS statements of the
    changeset make are created empty first, in a transaction that is rolled back."""
    if created:
        setup = "".join(f"{create} WITH NO DATA;\n" for create in created)
        try:
            return run_db_cli(psql, "postgresql", f"BEGIN;\n{setup}EXPLAIN (FORMAT JSON) {sql};\nROLLBACK;\n")
        except RuntimeError:
            pass
    return run_db_cli(psql, "postgresql", f"EXPLAIN (FORMAT JSON) {sql}")


def run_plan_check(changesets, catalog, tiers, profile, psql):
    """Import the statistics, EXPLAIN every new PostgreSQL statement and return findings."""
    run_db_cli(psql, "postgresql", statistics_sql(catalog, tiers, profile))
    warning_rows = profile.number("threshold.warning", 10000)
    blocking_rows = profile.number("threshold.blocking", 100000)
    exempt = {t for cs in changesets for t in cs.created_tables}
    active = {t: profile.rows(t, tier) for t, tier in tiers.items() if t not in exempt}
    findings = {}
    errors = []
    for cs in changesets:
        created = []
        for stmt in cs.statements:
            if "postgresql" not in stmt.databases:
                continue
            for sql, creates in explainable(stmt):
                try:
                    rows = explain(psql, sql, created)
                except RuntimeError as error:
                    errors.append(f"{cs.file} {cs.id}: {str(error).splitlines()[0][:200]}")
                    continue
                finally:
                    if creates:
                        created.append(sql)
                plan = json.loads("".join("\t".join(r) for r in rows))[0]["Plan"]
                for rule, severity, table, detail in evaluate_plan(plan, active, warning_rows, blocking_rows):
                    key = (cs.key, rule, table, sql)
                    findings[key] = Finding(
                        rule=rule,
                        severity=severity,
                        file=cs.file,
                        changeset=cs.id,
                        line=cs.line,
                        table=table,
                        databases=["postgresql"],
                        detail=detail,
                        statement=excerpt(sql),
                        layer="plan",
                    )
    return list(findings.values()), errors


def tier_rows_summary(tiers, profile):
    counts = {}
    for table, tier in tiers.items():
        counts.setdefault(tier, 0)
        counts[tier] += 1
    return ", ".join(
        f"{tier}: {count} tables x {profile.rows('', tier):,} rows"
        for tier, count in sorted(counts.items(), key=lambda i: i[0] != ENTITY)
    )

