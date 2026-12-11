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
"""Tests of the Liquibase DML safety check.

Run: python3 -m unittest discover -s scripts/liquibase-dml-safety/tests
"""

import copy
import json
import os
import subprocess
import sys
import tempfile
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))

from catalog import Catalog, HighVolumeConfig, compute_high_volume  # noqa: E402
from changesets import find_changed_changesets, parse_changelog, target_databases  # noqa: E402
from plan_check import evaluate_plan  # noqa: E402
from report import write_reports  # noqa: E402
from static_rules import BLOCKING, REVIEW, Finding, analyze_changesets, is_ddl_only  # noqa: E402

REPO = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
CONFIG = os.path.join(REPO, "config", "liquibase", "high-volume-tables.txt")
FIXTURES = os.path.join(HERE, "fixtures")
TENANT = os.path.join(REPO, "fineract-provider/src/main/resources/db/changelog/tenant/parts")
LOAN = os.path.join(REPO, "fineract-loan/src/main/resources/db/changelog/tenant/module/loan/parts")


def load_catalogs():
    with open(os.path.join(FIXTURES, "catalog-postgresql.json"), encoding="utf-8") as handle:
        data = json.load(handle)
    mysql = copy.deepcopy(data)
    mysql["dbms"] = "mysql"
    catalogs = {"postgresql": Catalog(data), "mysql": Catalog(mysql)}
    config = HighVolumeConfig(CONFIG)
    tiers = {db: compute_high_volume(c.child_edges(), config, set(c.tables)) for db, c in catalogs.items()}
    return catalogs, tiers


def findings_for(paths):
    catalogs, tiers = load_catalogs()
    changesets = find_changed_changesets(REPO, files=paths)
    return analyze_changesets(changesets, catalogs, tiers)


def rules_by_changeset(findings):
    result = {}
    for f in findings:
        result.setdefault(f.changeset, set()).add(f.rule)
    return result


class MergedRegressionExamplesTest(unittest.TestCase):
    """Changesets already merged on develop that run for a long time on a large tenant."""

    def test_clear_npa_update_is_blocked(self):
        rules = rules_by_changeset(findings_for([os.path.join(TENANT, "0274_clear_npa_on_settled_loans.xml")]))
        self.assertEqual({"DML-04", "DML-08"}, rules["1"])

    def test_force_transaction_backfill_is_blocked(self):
        path = os.path.join(TENANT, "0288_add_is_force_transaction_to_savings_transaction.xml")
        rules = rules_by_changeset(findings_for([path]))
        self.assertTrue({"DML-02", "DML-05", "DML-08"} <= rules["FINERACT-2797-2"])
        self.assertTrue({"DML-02", "DML-06", "DML-08"} <= rules["FINERACT-2797-3-postgresql"])

    def test_recursive_charge_adjustment_scan_is_blocked(self):
        # The recursive scan is in CREATE TEMPORARY TABLE ... AS WITH RECURSIVE. The INSERT that follows reads
        # the small temporary table, so it does not scan a high-volume table (no DML-08).
        findings = findings_for([os.path.join(LOAN, "1036_link_unlinked_charge_adjustments.xml")])
        self.assertTrue({"DML-02", "DML-04", "DML-06", "DML-07"} <= rules_by_changeset(findings)["1036-1"])
        backfill = next(f for f in findings if f.changeset == "1036-1" and f.rule == "DML-06")
        self.assertEqual("tmp_1036_chain", backfill.table)

    def test_update_from_product_is_blocked_on_both_databases(self):
        findings = findings_for([os.path.join(LOAN, "1029_add_installment_amount_in_multiples_of_to_loan.xml")])
        rules = rules_by_changeset(findings)
        self.assertTrue({"DML-04", "DML-06", "DML-08"} <= rules["1029-3-postgresql"])
        self.assertTrue({"DML-04", "DML-06", "DML-08"} <= rules["1029-3-mysql"])

    def test_batched_backfill_only_warns(self):
        findings = findings_for([os.path.join(TENANT, "0233_backfill_repayment_start_date_type_on_loan.xml")])
        self.assertEqual({"DML-09"}, {f.rule for f in findings})
        self.assertEqual({"WARNING"}, {f.severity for f in findings})


class RulesTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.findings = findings_for([os.path.join(FIXTURES, "db/changelog/synthetic.xml")])
        cls.rules = rules_by_changeset(cls.findings)

    def test_safe_changesets_are_quiet(self):
        for changeset in (
            "safe-reference-data",
            "safe-primary-key-update",
            "safe-indexed-foreign-key",
            "safe-created-in-same-pr",
            "safe-batched-keyset",
        ):
            self.assertNotIn(changeset, self.rules, changeset)

    def test_each_rule(self):
        expected = {
            "dml-01-no-where": "DML-01",
            "dml-03-function-on-indexed-column": "DML-03",
            "dml-05-correlated-subquery": "DML-05",
            "dml-06-create-table-as": "DML-06",
            "dml-10-precondition": "DML-10",
            "dml-11-lock": "DML-11",
            "dml-12-custom-change": "DML-12",
            "dml-08-batch-loop-in-one-transaction": "DML-08",
        }
        for changeset, rule in expected.items():
            self.assertIn(rule, self.rules.get(changeset, set()), changeset)

    def test_precondition_is_not_also_reported_as_a_full_scan(self):
        self.assertEqual({"DML-10"}, self.rules["dml-10-precondition"])

    def test_custom_change_needs_review(self):
        finding = next(f for f in self.findings if f.changeset == "dml-12-custom-change")
        self.assertEqual("REVIEW", finding.severity)

    def test_index_differs_per_database(self):
        # created_by has a foreign key but no index on PostgreSQL; MySQL indexes every foreign key.
        found = {(f.rule, tuple(f.databases)) for f in self.findings if f.changeset == "per-database-index"}
        self.assertIn(("DML-02", ("postgresql",)), found)
        self.assertIn(("DML-04", ("mysql",)), found)


class ProceduralBlockTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.findings = findings_for([os.path.join(FIXTURES, "db/changelog/procedural-blocks.xml")])
        cls.rules = rules_by_changeset(cls.findings)

    def test_ddl_retry_loops_are_quiet(self):
        # The DDL retry loops of 0299_add_version_to_command_source.xml (FINERACT-3230) have no DML.
        for changeset in ("add-version-postgresql", "add-version-mysql"):
            self.assertNotIn(changeset, self.rules, changeset)

    def test_dml_words_in_literals_comments_and_ddl_clauses_are_quiet(self):
        for changeset in ("safe-ddl-only-message-with-dml-words", "safe-ddl-only-mysql-clauses"):
            self.assertNotIn(changeset, self.rules, changeset)

    def test_blocks_with_dml_or_dynamic_sql_need_review(self):
        for changeset, database in (
            ("dml-12-unbatched-update", "postgresql"),
            ("dml-12-mysql-unbatched-update", "mysql"),
            ("dml-12-dynamic-sql", "postgresql"),
            ("dml-12-perform-query", "postgresql"),
            ("dml-12-mysql-hash-comment-apostrophe", "mysql"),
            ("dml-12-dollar-quote-apostrophe", "postgresql"),
            ("dml-12-perform-unknown-function", "postgresql"),
            ("dml-12-mysql-do-unknown-function", "mysql"),
            ("dml-12-mysql-double-quote-escape", "mysql"),
        ):
            found = [f for f in self.findings if f.changeset == changeset]
            self.assertEqual(
                [("DML-12", REVIEW, "m_loan", [database])],
                [(f.rule, f.severity, f.table, f.databases) for f in found],
                changeset,
            )

    def test_quotes_follow_the_rules_of_the_database(self):
        update = "UPDATE m_loan SET is_npa = false;"
        # PostgreSQL: a backslash is an escape character only in E'...'.
        self.assertFalse(is_ddl_only(f"DO $$ BEGIN RAISE NOTICE 'C:\\'; {update} END $$;", "postgresql"))
        self.assertFalse(is_ddl_only(f"DO $$ BEGIN RAISE NOTICE E'it\\'s'; {update} END $$;", "postgresql"))
        # MySQL: a backslash is an escape character, and a quote in a # comment does not start a string.
        self.assertFalse(is_ddl_only(f"CREATE PROCEDURE p() BEGIN SET @m = 'it\\'s'; {update} END;", "mysql"))
        self.assertFalse(is_ddl_only(f"CREATE PROCEDURE p() BEGIN # it's\n {update} END;", "mysql"))
        # MySQL: a backslash is an escape character in a double-quoted string too.
        double_quoted = "SET @m = \"say \\\" don't\";"
        self.assertFalse(is_ddl_only(f"CREATE PROCEDURE p() BEGIN {double_quoted} {update} SET @x = 'y'; END;", "mysql"))
        # A quote in a backtick or double-quoted identifier does not start a string.
        self.assertFalse(is_ddl_only(f"CREATE PROCEDURE p() BEGIN SET @`it's` = 1; {update} SET @m = 'x'; END;", "mysql"))
        # A string with no end keeps the remaining text.
        self.assertFalse(is_ddl_only(f"DO $$ BEGIN RAISE NOTICE 'x; {update} END $$;", "postgresql"))
        # DML words in strings and comments are not code.
        alter = "ALTER TABLE m_loan ADD COLUMN x INT;"
        self.assertTrue(is_ddl_only(f"DO $$ BEGIN RAISE NOTICE 'it''s an UPDATE'; {alter} END $$;", "postgresql"))
        self.assertTrue(is_ddl_only(f"CREATE PROCEDURE p() BEGIN # UPDATE m_loan\n {alter} END;", "mysql"))

    def test_only_known_functions_are_safe(self):
        alter = "ALTER TABLE m_loan ADD COLUMN x INT;"
        retry = f"DO $$ BEGIN PERFORM set_config('lock_timeout', '3s', true); {alter} PERFORM pg_sleep(5); END $$;"
        self.assertTrue(is_ddl_only(retry, "postgresql"))
        self.assertTrue(is_ddl_only(f"CREATE PROCEDURE p() BEGIN DECLARE v VARCHAR(255); {alter} DO SLEEP(5); END;", "mysql"))
        self.assertFalse(is_ddl_only(f"DO $$ DECLARE v INT := fill_test_flag(); BEGIN {alter} END $$;", "postgresql"))
        self.assertFalse(is_ddl_only(f"CREATE PROCEDURE p() BEGIN {alter} SET @v = fill_test_flag(); END;", "mysql"))


class ReportTest(unittest.TestCase):
    def report(self, severities):
        findings = [
            Finding(rule="DML-12" if s == REVIEW else "DML-02", severity=s, file="f.xml", changeset="1", line=1, table="m_loan")
            for s in severities
        ]
        with tempfile.TemporaryDirectory() as out:
            with open(os.devnull, "w", encoding="utf-8") as devnull:
                stdout, sys.stdout = sys.stdout, devnull
                try:
                    blocked = write_reports(out, ["cs"], findings, [], "")
                finally:
                    sys.stdout = stdout
            with open(os.path.join(out, "report.md"), encoding="utf-8") as handle:
                return blocked, handle.read()

    def test_review_findings_block_and_the_report_says_so(self):
        blocked, md = self.report([REVIEW])
        self.assertTrue(blocked)
        self.assertIn("0 blocking and 1 review finding(s)", md)
        self.assertIn("Review findings also block the PR.", md)
        self.assertIn("cannot analyse", md)
        self.assertNotIn("can run for a long time", md)

    def test_blocking_findings_are_explained(self):
        blocked, md = self.report([BLOCKING])
        self.assertTrue(blocked)
        self.assertIn("can run for a long time", md)
        self.assertNotIn("cannot analyse", md)


class ChangesetDetectionTest(unittest.TestCase):
    HEADER = '<databaseChangeLog xmlns="http://www.liquibase.org/xml/ns/dbchangelog">'

    def write(self, repo, body):
        path = os.path.join(repo, "mod/src/main/resources/db/changelog/parts/0001_test.xml")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as handle:
            handle.write(self.HEADER + body + "</databaseChangeLog>")

    def git(self, repo, *args):
        subprocess.run(["git", "-C", repo, *args], check=True, capture_output=True)

    def test_only_added_and_changed_changesets(self):
        with tempfile.TemporaryDirectory() as repo:
            self.git(repo, "init", "-q", "-b", "main")
            self.git(repo, "config", "user.email", "test@example.org")
            self.git(repo, "config", "user.name", "test")
            self.git(repo, "config", "commit.gpgsign", "false")
            unchanged = '<changeSet id="a" author="t"><sql>UPDATE m_loan SET x = 1</sql></changeSet>'
            edited = '<changeSet id="b" author="t"><sql>UPDATE m_loan SET x = 2 WHERE id = 1</sql></changeSet>'
            self.write(repo, unchanged + edited)
            self.git(repo, "add", ".")
            self.git(repo, "commit", "-q", "-m", "base")
            self.git(repo, "checkout", "-q", "-b", "pr")
            edited_now = edited.replace("x = 2", "x = 3")
            added = '<changeSet id="c" author="t"><sql>DELETE FROM m_loan</sql></changeSet>'
            self.write(repo, unchanged + edited_now + added)
            self.git(repo, "commit", "-q", "-am", "pr")
            changed = find_changed_changesets(repo, "main", "pr")
            self.assertEqual(["b", "c"], sorted(c.id for c in changed))

    def test_doctype_is_refused(self):
        with self.assertRaises(ValueError):
            parse_changelog("x.xml", '<!DOCTYPE x [<!ENTITY a "b">]>' + self.HEADER + "</databaseChangeLog>")

    def test_target_databases(self):
        self.assertEqual(["postgresql"], target_databases("postgresql", ""))
        self.assertEqual(["mysql"], target_databases("!postgresql", ""))
        self.assertEqual(["mysql"], target_databases("", "mysql,mariadb"))
        self.assertEqual(["mysql", "postgresql"], target_databases("tenant_db", ""))
        self.assertEqual(["mysql"], target_databases("", "!postgresql"))


class HighVolumeTest(unittest.TestCase):
    def test_foreign_key_children_and_configured_tables(self):
        _, tiers = load_catalogs()
        hv = tiers["postgresql"]
        self.assertEqual("entity", hv["m_loan"])
        self.assertEqual("n+1", hv["m_loan_transaction"])
        self.assertEqual("n+1", hv["m_loan_transaction_relation"])
        self.assertIn("m_payment_detail", hv)
        self.assertNotIn("m_product_loan", hv)
        self.assertNotIn("m_permission", hv)
        self.assertTrue(hv.is_configured_low("m_portfolio_command_source", "action_name"))


class RowProportionalDdlTest(unittest.TestCase):
    """The DDL check blocks DDL that reads or writes every row of a high-volume table."""

    KINDS = {
        "addForeignKeyConstraint",
        "addUniqueConstraint",
        "addNotNullConstraint",
        "modifyDataType",
        "addColumn-value",
        "addColumn-defaultValueComputed",
        "raw-SQL-foreign-key",
        "raw-SQL-unique",
        "raw-SQL-not-null",
        "raw-SQL-type-change",
    }

    def test_ddl_check_reports_high_volume_tables_only(self):
        fixture = os.path.relpath(os.path.join(FIXTURES, "ddl", "row-proportional-ddl.xml"), REPO)
        with tempfile.TemporaryDirectory() as work:
            tables = os.path.join(work, "high-volume-tables.txt")
            check = os.path.join(HERE, "..", "check.py")
            subprocess.run([sys.executable, check, "high-volume-tables", "--output", tables], check=True)
            result = subprocess.run(
                [
                    os.path.join(REPO, "scripts", "check-liquibase-ddl-safety.sh"),
                    "--files",
                    fixture,
                    "--high-volume-tables",
                    tables,
                    "--output-dir",
                    work,
                ],
                capture_output=True,
                text=True,
            )
            self.assertEqual(1, result.returncode, result.stdout + result.stderr)
            with open(os.path.join(work, "report.json"), encoding="utf-8") as handle:
                report = json.load(handle)
        # The backward-compatibility rules (config/liquibase/dangerous-operations.txt) use the same
        # operation names on every table, so select the high-volume rule by its risk text.
        found = {
            (v["operation"], v["table"].split(" ")[0])
            for v in report["violations"]
            if v["operation"] in self.KINDS and "high-volume table" in v["risk"]
        }
        self.assertEqual(
            {
                ("addForeignKeyConstraint", "m_loan_transaction"),
                ("addUniqueConstraint", "m_loan"),
                ("addNotNullConstraint", "m_client"),
                ("modifyDataType", "m_savings_account"),
                ("addColumn-value", "m_loan"),
                ("addColumn-defaultValueComputed", "m_loan_transaction"),
                ("addColumn-defaultValueComputed", "m_savings_account"),
                ("raw-SQL-foreign-key", "m_loan"),
                ("raw-SQL-type-change", "m_loan"),
                ("raw-SQL-not-null", "m_loan"),
            },
            found,
        )


class PlanEvaluationTest(unittest.TestCase):
    def test_seq_scan_and_row_estimates(self):
        plan = {
            "Node Type": "Nested Loop",
            "Plan Rows": 1000,
            "Plans": [
                {"Node Type": "Index Scan", "Relation Name": "m_loan", "Parent Relationship": "Outer", "Plan Rows": 50000},
                {"Node Type": "Seq Scan", "Relation Name": "m_note", "Parent Relationship": "Inner", "Plan Rows": 1},
            ],
        }
        found = {(rule, severity, table) for rule, severity, table, _ in evaluate_plan(plan, {"m_loan": 10, "m_note": 10}, 10000, 100000)}
        self.assertIn(("PLAN-01", "BLOCKING", "m_note"), found)
        self.assertIn(("PLAN-02", "WARNING", "m_loan"), found)

    def test_small_tables_are_ignored(self):
        plan = {"Node Type": "Seq Scan", "Relation Name": "m_code_value", "Plan Rows": 10}
        self.assertEqual([], evaluate_plan(plan, {"m_loan": 10}, 10000, 100000))


if __name__ == "__main__":
    unittest.main()
