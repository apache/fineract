#!/usr/bin/env python3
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
"""Liquibase DML safety check: catch changesets whose run time grows with the size of a high-volume table.

Subcommands, in the order the CI workflow runs them:

  extract             find the changesets that the PR adds or changes
  catalog             read columns, indexes and foreign keys from a database
  plan                layer 2: EXPLAIN the new statements on PostgreSQL with synthetic row counts
  analyze             layer 1: static rules, then merge the plan findings and write the report
  high-volume-tables  print the high-volume tables, computed from the changelog XML (for the DDL check)

Exit codes: 0 no blocking finding, 1 blocking or review findings, 2 error.
"""

import argparse
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from catalog import Catalog, HighVolumeConfig, VolumeProfile, changelog_foreign_keys, compute_high_volume, dump_catalog  # noqa: E402
from changesets import ChangeSet, find_changed_changesets  # noqa: E402

REPO_ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
DEFAULT_CONFIG = os.path.join(REPO_ROOT, "config", "liquibase")


def write_json(path, data):
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    with open(path, "w", encoding="utf-8") as handle:
        json.dump(data, handle, indent=2, sort_keys=True)
        handle.write("\n")


def read_json(path):
    with open(path, encoding="utf-8") as handle:
        return json.load(handle)


def load_changesets(path):
    return [ChangeSet.from_dict(c) for c in read_json(path)]


def tiers_for(catalog, config_dir):
    config = HighVolumeConfig(os.path.join(config_dir, "high-volume-tables.txt"))
    return compute_high_volume(catalog.child_edges(), config, known_tables=set(catalog.tables))


def cmd_extract(args):
    files = [f for f in (args.files or "").split(",") if f]
    changesets = find_changed_changesets(args.repo, args.base_ref, args.head_ref, files or None)
    write_json(args.output, [c.to_dict() for c in changesets])
    statements = sum(len(c.statements) + len(c.opaque) for c in changesets)
    print(f"{len(changesets)} changed changeset(s), {statements} statement(s) to check.")
    if args.github_output:
        with open(args.github_output, "a", encoding="utf-8") as handle:
            handle.write(f"has_statements={'true' if statements else 'false'}\n")
    return 0


def cmd_catalog(args):
    data = dump_catalog(args.db_cli, args.dbms)
    write_json(args.output, data)
    print(f"{args.dbms}: {len(data['tables'])} tables in the catalog.")
    return 0


def cmd_plan(args):
    from plan_check import run_plan_check, tier_rows_summary

    catalog = Catalog.load(args.catalog)
    tiers = tiers_for(catalog, args.config)
    profile = VolumeProfile(os.path.join(args.config, "volume-profile.txt"))
    findings, errors = run_plan_check(load_changesets(args.changesets), catalog, tiers, profile, args.psql)
    write_json(
        args.output,
        {"findings": [f.to_dict() for f in findings], "errors": errors, "profile": tier_rows_summary(tiers, profile)},
    )
    print(f"Plan check: {len(findings)} finding(s), {len(errors)} statement(s) not explained.")
    return 0


def cmd_analyze(args):
    from report import write_reports
    from static_rules import Finding, analyze_changesets

    changesets = load_changesets(args.changesets)
    catalogs, tiers = {}, {}
    for dbms, path in (("postgresql", args.catalog_postgresql), ("mysql", args.catalog_mysql)):
        if path:
            catalogs[dbms] = Catalog.load(path)
            tiers[dbms] = tiers_for(catalogs[dbms], args.config)
    if not catalogs:
        print("Error: give at least one catalog.", file=sys.stderr)
        return 2
    findings = analyze_changesets(changesets, catalogs, tiers)
    plan_errors, profile = [], ""
    if args.plan_findings and os.path.exists(args.plan_findings):
        plan = read_json(args.plan_findings)
        findings += [Finding(**f) for f in plan.get("findings", [])]
        plan_errors = plan.get("errors", [])
        profile = plan.get("profile", "")
    blocking = write_reports(args.output_dir, changesets, findings, plan_errors, profile)
    return 1 if blocking else 0


def cmd_high_volume_tables(args):
    edges, tables = changelog_foreign_keys(args.repo)
    config = HighVolumeConfig(os.path.join(args.config, "high-volume-tables.txt"))
    tiers = compute_high_volume(edges, config, known_tables=tables)
    lines = sorted(tiers)
    if args.output:
        with open(args.output, "w", encoding="utf-8") as handle:
            handle.write("\n".join(lines) + "\n")
    else:
        print("\n".join(lines))
    return 0


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(dest="command", required=True)

    p = sub.add_parser("extract")
    p.add_argument("--repo", default=REPO_ROOT)
    p.add_argument("--base-ref")
    p.add_argument("--head-ref", default="HEAD")
    p.add_argument("--files", help="comma-separated changelog files; every changeset in them is checked")
    p.add_argument("--output", required=True)
    p.add_argument("--github-output", default=os.environ.get("GITHUB_OUTPUT"))
    p.set_defaults(func=cmd_extract)

    p = sub.add_parser("catalog")
    p.add_argument("--dbms", choices=("postgresql", "mysql"), required=True)
    p.add_argument("--db-cli", required=True, help='client command, for example "psql -h localhost -U root -d fineract_default"')
    p.add_argument("--output", required=True)
    p.set_defaults(func=cmd_catalog)

    p = sub.add_parser("plan")
    p.add_argument("--changesets", required=True)
    p.add_argument("--catalog", required=True)
    p.add_argument("--config", default=DEFAULT_CONFIG)
    p.add_argument("--psql", required=True)
    p.add_argument("--output", required=True)
    p.set_defaults(func=cmd_plan)

    p = sub.add_parser("analyze")
    p.add_argument("--changesets", required=True)
    p.add_argument("--catalog-postgresql")
    p.add_argument("--catalog-mysql")
    p.add_argument("--plan-findings")
    p.add_argument("--config", default=DEFAULT_CONFIG)
    p.add_argument("--output-dir", required=True)
    p.set_defaults(func=cmd_analyze)

    p = sub.add_parser("high-volume-tables")
    p.add_argument("--repo", default=REPO_ROOT)
    p.add_argument("--config", default=DEFAULT_CONFIG)
    p.add_argument("--output")
    p.set_defaults(func=cmd_high_volume_tables)

    args = parser.parse_args(argv)
    if args.command == "extract" and not args.files and not args.base_ref:
        parser.error("extract needs --base-ref or --files")
    try:
        return args.func(args)
    except (OSError, RuntimeError, ValueError) as error:
        print(f"Error: {error}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
