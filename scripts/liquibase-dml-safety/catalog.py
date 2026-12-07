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
"""Schema catalog (columns, indexes, foreign keys) and the high-volume table set.

Only the Python standard library is used here.
"""

import json
import os
import re
import shlex
import subprocess
import xml.etree.ElementTree as ET
from collections import defaultdict, deque

ENTITY = "entity"
N_PLUS_ONE = "n+1"

LOW_SELECTIVITY_NAME = re.compile(r"(_enum$|_type$|_type_|^type_|status|^is_|_flag$|^has_)", re.I)

PG_QUERIES = {
    "columns": """
        SELECT c.relname, a.attname, format_type(a.atttypid, a.atttypmod)
        FROM pg_class c JOIN pg_attribute a ON a.attrelid = c.oid
        WHERE c.relkind IN ('r', 'p') AND c.relnamespace = 'public'::regnamespace
          AND a.attnum > 0 AND NOT a.attisdropped
        ORDER BY c.relname, a.attnum""",
    "indexes": """
        SELECT c.relname, ic.relname, i.indisunique, i.indisprimary, i.indpred IS NOT NULL,
               string_agg(COALESCE(a.attname, '<expr>'), ',' ORDER BY k.ord)
        FROM pg_index i
        JOIN pg_class c ON c.oid = i.indrelid
        JOIN pg_class ic ON ic.oid = i.indexrelid
        CROSS JOIN LATERAL unnest(i.indkey) WITH ORDINALITY AS k(attnum, ord)
        LEFT JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum = k.attnum
        WHERE c.relnamespace = 'public'::regnamespace AND k.ord <= i.indnkeyatts
        GROUP BY c.relname, ic.relname, i.indisunique, i.indisprimary, i.indpred
        ORDER BY 1, 2""",
    "foreign_keys": """
        SELECT c.relname, con.conname, rc.relname,
               string_agg(a.attname, ',' ORDER BY k.ord)
        FROM pg_constraint con
        JOIN pg_class c ON c.oid = con.conrelid
        JOIN pg_class rc ON rc.oid = con.confrelid
        CROSS JOIN LATERAL unnest(con.conkey) WITH ORDINALITY AS k(attnum, ord)
        JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum = k.attnum
        WHERE con.contype = 'f' AND c.relnamespace = 'public'::regnamespace
        GROUP BY c.relname, con.conname, rc.relname
        ORDER BY 1, 2""",
}

MYSQL_QUERIES = {
    "columns": """
        SELECT table_name, column_name, column_type
        FROM information_schema.columns
        WHERE table_schema = DATABASE()
        ORDER BY table_name, ordinal_position""",
    "indexes": """
        SELECT table_name, index_name, MIN(non_unique) = 0, index_name = 'PRIMARY', 0,
               GROUP_CONCAT(COALESCE(column_name, '<expr>') ORDER BY seq_in_index SEPARATOR ',')
        FROM information_schema.statistics
        WHERE table_schema = DATABASE()
        GROUP BY table_name, index_name
        ORDER BY 1, 2""",
    "foreign_keys": """
        SELECT table_name, constraint_name, referenced_table_name,
               GROUP_CONCAT(column_name ORDER BY ordinal_position SEPARATOR ',')
        FROM information_schema.key_column_usage
        WHERE table_schema = DATABASE() AND referenced_table_name IS NOT NULL
        GROUP BY table_name, constraint_name, referenced_table_name
        ORDER BY 1, 2""",
}


class Catalog:
    """Columns, indexes and foreign keys of one database schema."""

    def __init__(self, data):
        self.dbms = data.get("dbms", "postgresql")
        self.tables = {name.lower(): t for name, t in data.get("tables", {}).items()}

    @staticmethod
    def load(path):
        with open(path, encoding="utf-8") as handle:
            return Catalog(json.load(handle))

    def has_table(self, table):
        return table.lower() in self.tables

    def columns(self, table):
        return {c.lower(): t for c, t in self.tables.get(table.lower(), {}).get("columns", {}).items()}

    def column_type(self, table, column):
        return self.columns(table).get(column.lower(), "")

    def indexes(self, table):
        return self.tables.get(table.lower(), {}).get("indexes", [])

    def leading_index_columns(self, table):
        """First key column of every usable (not partial, not expression) index."""
        result = set()
        for index in self.indexes(table):
            cols = index.get("columns") or []
            if cols and cols[0] and cols[0] != "<expr>" and not index.get("partial"):
                result.add(cols[0].lower())
        if self.dbms == "mysql":
            # InnoDB indexes every foreign key column; the catalog already lists them,
            # this keeps hand-written catalogs (tests) consistent.
            for fk in self.foreign_keys(table):
                if fk["columns"]:
                    result.add(fk["columns"][0].lower())
        return result

    def unique_leading_columns(self, table):
        result = set()
        for index in self.indexes(table):
            cols = index.get("columns") or []
            if len(cols) == 1 and (index.get("unique") or index.get("primary")) and not index.get("partial"):
                result.add(cols[0].lower())
        return result

    def foreign_keys(self, table):
        return [
            {"columns": [c.lower() for c in fk.get("columns", [])], "references": fk.get("references", "").lower()}
            for fk in self.tables.get(table.lower(), {}).get("foreign_keys", [])
        ]

    def foreign_key_target(self, table, column):
        for fk in self.foreign_keys(table):
            if fk["columns"] and fk["columns"][0] == column.lower():
                return fk["references"]
        return None

    def child_edges(self):
        """Map a table to the tables that have a foreign key to it."""
        edges = defaultdict(set)
        for table in self.tables:
            for fk in self.foreign_keys(table):
                if fk["references"] and fk["references"] != table:
                    edges[fk["references"]].add(table)
        return edges


def run_db_cli(command, dbms, sql):
    """Run a query through the psql or mysql command line and return the rows."""
    args = shlex.split(command)
    if dbms == "postgresql":
        args += ["-X", "-q", "-A", "-t", "-F", "\t", "-v", "ON_ERROR_STOP=1"]
    else:
        args += ["-N", "-B"]
    result = subprocess.run(args, input=sql, capture_output=True, text=True, check=False)
    if result.returncode != 0:
        raise RuntimeError(f"{dbms} query failed: {result.stderr.strip()}")
    return [line.split("\t") for line in result.stdout.splitlines() if line.strip()]


def truthy(value):
    return str(value).strip().lower() in ("t", "true", "1")


def dump_catalog(command, dbms):
    queries = PG_QUERIES if dbms == "postgresql" else MYSQL_QUERIES
    tables = defaultdict(lambda: {"columns": {}, "indexes": [], "foreign_keys": []})
    for row in run_db_cli(command, dbms, queries["columns"]):
        tables[row[0].lower()]["columns"][row[1].lower()] = row[2]
    for table, name, unique, primary, partial, cols in run_db_cli(command, dbms, queries["indexes"]):
        tables[table.lower()]["indexes"].append(
            {
                "name": name,
                "unique": truthy(unique),
                "primary": truthy(primary),
                "partial": truthy(partial),
                "columns": [c.lower() for c in cols.split(",")],
            }
        )
    for table, name, references, cols in run_db_cli(command, dbms, queries["foreign_keys"]):
        tables[table.lower()]["foreign_keys"].append(
            {"name": name, "references": references.lower(), "columns": [c.lower() for c in cols.split(",")]}
        )
    return {"dbms": dbms, "tables": dict(tables)}


class HighVolumeConfig:
    """The seed tables, additions and exclusions of config/liquibase/high-volume-tables.txt."""

    SECTIONS = ("seed-entity", "seed-n+1", "add", "exclude", "low-selectivity")

    def __init__(self, path):
        self.sections = {name: [] for name in self.SECTIONS}
        section = None
        with open(path, encoding="utf-8") as handle:
            for raw in handle:
                line = raw.split("#", 1)[0].strip()
                if not line:
                    continue
                header = re.fullmatch(r"\[([a-z0-9+-]+)\]", line)
                if header:
                    section = header.group(1)
                    if section not in self.sections:
                        raise ValueError(f"{path}: unknown section [{section}]")
                    continue
                if section is None:
                    raise ValueError(f"{path}: '{line}' is not in a section")
                self.sections[section].append(line.lower())


class HighVolumeSet(dict):
    """{table: tier}, plus the configured low-selectivity columns."""

    def __init__(self, tiers, low_selectivity=()):
        super().__init__(tiers)
        self.low_selectivity = [p.lower() for p in low_selectivity]

    def is_configured_low(self, table, column):
        for pattern in self.low_selectivity:
            ptable, _, pcolumn = pattern.partition(".")
            if pcolumn == column and ptable in ("*", table):
                return True
        return False


def compute_high_volume(edges, config, known_tables=None):
    """Return {table: tier} from the seeds, the foreign-key children, the additions and the exclusions.

    `edges` maps a table to the tables that reference it.
    """
    tiers = {}
    for table in config.sections["seed-entity"]:
        tiers[table] = ENTITY
    for table in config.sections["seed-n+1"]:
        tiers[table] = N_PLUS_ONE
    excluded = set(config.sections["exclude"])
    queue = deque(tiers)
    while queue:
        parent = queue.popleft()
        for child in sorted(edges.get(parent, ())):
            if child not in tiers and child not in excluded:
                tiers[child] = N_PLUS_ONE
                queue.append(child)
    for pattern in config.sections["add"]:
        if "*" in pattern and known_tables is not None:
            regex = re.compile("^" + re.escape(pattern).replace(r"\*", ".*") + "$")
            for table in known_tables:
                if regex.match(table) and table not in excluded:
                    tiers.setdefault(table, N_PLUS_ONE)
        elif "*" not in pattern:
            tiers.setdefault(pattern, N_PLUS_ONE)
    for table in excluded:
        tiers.pop(table, None)
    return HighVolumeSet(tiers, config.sections["low-selectivity"])


def changelog_foreign_keys(repo_root):
    """Read foreign keys from the changelog XML files (used where no database is available)."""
    edges = defaultdict(set)
    tables = set()
    for dirpath, dirnames, filenames in os.walk(repo_root):
        dirnames[:] = [d for d in dirnames if d not in ("build", "node_modules", ".git", ".gradle", "worktrees")]
        if "/db/" not in dirpath.replace(os.sep, "/") + "/":
            continue
        for name in filenames:
            if not name.endswith(".xml"):
                continue
            with open(os.path.join(dirpath, name), encoding="utf-8", errors="ignore") as handle:
                text = handle.read()
            if "databaseChangeLog" not in text or re.search(r"<!\s*(DOCTYPE|ENTITY)", text, re.I):
                continue
            try:
                root = ET.fromstring(text)
            except ET.ParseError:
                continue
            for node in root.iter():
                tag = node.tag.rsplit("}", 1)[-1] if isinstance(node.tag, str) else ""
                if tag == "addForeignKeyConstraint":
                    base, ref = node.attrib.get("baseTableName"), node.attrib.get("referencedTableName")
                    if base and ref:
                        edges[ref.lower()].add(base.lower())
                elif tag == "createTable":
                    table = node.attrib.get("tableName", "").lower()
                    tables.add(table)
                    for constraint in node.iter():
                        ctag = constraint.tag.rsplit("}", 1)[-1] if isinstance(constraint.tag, str) else ""
                        if ctag != "constraints":
                            continue
                        ref = constraint.attrib.get("referencedTableName")
                        if not ref and "references" in constraint.attrib:
                            ref = constraint.attrib["references"].split("(", 1)[0]
                        if ref:
                            edges[ref.strip().lower()].add(table)
            for match in re.finditer(r"CREATE\s+TABLE\s+(?:IF\s+NOT\s+EXISTS\s+)?[`\"]?(\w+)[`\"]?(.*?)\)\s*(?:ENGINE|;|$)", text, re.I | re.S):
                table = match.group(1).lower()
                tables.add(table)
                for ref in re.finditer(r"REFERENCES\s+[`\"]?(\w+)", match.group(2), re.I):
                    edges[ref.group(1).lower()].add(table)
    for parent in list(edges):
        edges[parent].discard(parent)
    return edges, tables


class VolumeProfile:
    """Row counts and thresholds of config/liquibase/volume-profile.txt."""

    def __init__(self, path):
        self.values = {}
        with open(path, encoding="utf-8") as handle:
            for raw in handle:
                line = raw.split("#", 1)[0].strip()
                if not line:
                    continue
                key, _, value = line.partition("|")
                self.values[key.strip().lower()] = value.strip()

    def rows(self, table, tier):
        override = self.values.get(f"table.{table}")
        if override:
            return int(override)
        return int(self.values.get(f"tier.{tier}", "0"))

    def number(self, key, default):
        return int(self.values.get(key, default))


def is_low_selectivity(catalog, table, column, high_volume):
    """A status, type or flag column, a boolean, a configured column, or a reference to a small table."""
    if LOW_SELECTIVITY_NAME.search(column):
        return True
    if isinstance(high_volume, HighVolumeSet) and high_volume.is_configured_low(table, column):
        return True
    col_type = catalog.column_type(table, column).lower()
    if col_type.startswith("bool") or col_type in ("bit(1)", "tinyint(1)"):
        return True
    target = catalog.foreign_key_target(table, column)
    return bool(target) and target not in high_volume
