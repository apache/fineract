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
"""Markdown and JSON reports of the DML safety check."""

import json
import os
import re

from plan_check import PLAN_RULES
from static_rules import BLOCKING, REVIEW, RULES, WARNING

SEVERITY_ORDER = {BLOCKING: 0, REVIEW: 1, WARNING: 2}
PREFIXES = re.compile(r"^[\w-]+/src/main/resources/")


def rule_text(rule):
    if rule in RULES:
        return RULES[rule][1]
    return PLAN_RULES.get(rule, "")


def cell(text):
    return str(text).replace("|", "\\|").replace("\n", " ")


def write_reports(output_dir, changesets, findings, plan_errors, profile):
    """Print and write report.md and report.json. Return True if the PR must be blocked."""
    findings = sorted(findings, key=lambda f: (SEVERITY_ORDER.get(f.severity, 9), f.file, f.line, f.rule, f.table))
    blocking = [f for f in findings if f.severity == BLOCKING]
    review = [f for f in findings if f.severity == REVIEW]
    warnings = [f for f in findings if f.severity == WARNING]

    if not changesets:
        md = "## Liquibase DML Safety Check - SKIPPED\n\nNo changed Liquibase changesets.\n"
    elif blocking or review:
        md = (
            "## Liquibase DML Safety Check - BLOCKED\n\n"
            f"**{len(blocking)} blocking and {len(review)} review finding(s)** in {len(changesets)} changed changeset(s). "
            "Review findings also block the PR.\n\n"
        )
        if blocking:
            md += "Blocking findings are statements that can run for a long time on a tenant with a large number of rows.\n"
        if review:
            md += (
                "Review findings are statements that the checker cannot analyse. A person must examine them, "
                "and then a maintainer can add the `dml-safety-override` label.\n"
            )
        md += "\n"
    elif warnings:
        md = f"## Liquibase DML Safety Check - WARNINGS\n\n**{len(warnings)} warning(s)** (not blocking).\n\n"
    else:
        md = (
            "## Liquibase DML Safety Check - PASSED\n\n"
            f"No slow DML found in {len(changesets)} changed changeset(s).\n"
        )

    if findings:
        md += "| Severity | Rule | File | Changeset | Table | DB | Detail | Statement |\n"
        md += "|---|---|---|---|---|---|---|---|\n"
        for f in findings:
            md += (
                f"| {f.severity} | {f.rule} | `{cell(PREFIXES.sub('', f.file))}:{f.line}` | `{cell(f.changeset)}` | "
                f"`{cell(f.table)}` | {', '.join(f.databases)} | {cell(f.detail)} | `{cell(f.statement)}` |\n"
            )
        md += "\n### Rules\n\n"
        for rule in sorted({f.rule for f in findings}):
            md += f"- **{rule}**: {rule_text(rule)}\n"
        md += (
            "\n### How to resolve\n\n"
            "- Filter on the primary key or an indexed column, and touch a bounded number of rows.\n"
            "- Create the index first (concurrently, in its own changeset), then run the DML.\n"
            "- Batch the backfill: one changeset for PostgreSQL and one for MySQL, `runInTransaction=\"false\"`, "
            "keyset pagination on `id`, about 10,000 rows per batch, `COMMIT` per batch.\n"
            "- Move the data fix out of Liquibase: compute it on read or write, in a COB business step, or in a job.\n"
            "- If the change is reviewed and safe, a maintainer adds the `dml-safety-override` label.\n"
        )
    if plan_errors:
        md += "\n### Statements that the plan check could not explain\n\n"
        md += "".join(f"- {cell(e)}\n" for e in plan_errors)
    if profile:
        md += f"\nPlan check volume profile: {profile}.\n"

    print("=" * 40)
    print(md)
    print("=" * 40)
    if output_dir:
        os.makedirs(output_dir, exist_ok=True)
        with open(os.path.join(output_dir, "report.md"), "w", encoding="utf-8") as handle:
            handle.write(md)
        with open(os.path.join(output_dir, "report.json"), "w", encoding="utf-8") as handle:
            json.dump(
                {
                    "violations": [f.to_dict() for f in findings],
                    "plan_errors": plan_errors,
                    "summary": {
                        "changesets": len(changesets),
                        "total": len(findings),
                        "blocking": len(blocking),
                        "review": len(review),
                        "warnings": len(warnings),
                    },
                },
                handle,
                indent=2,
            )
    return bool(blocking or review)
