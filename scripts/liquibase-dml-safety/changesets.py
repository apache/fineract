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
"""Find the Liquibase changesets that a PR adds or changes, and turn them into SQL.

Only the Python standard library is used here, so the extraction also runs where
sqlglot is not installed.
"""

import re
import subprocess
import xml.etree.ElementTree as ET
from dataclasses import asdict, dataclass, field

DATABASES = ("postgresql", "mysql")
CHANGELOG_PATH = re.compile(r"/src/main/resources/db/(changelog|custom-changelog)/")
DTD = re.compile(r"<!\s*(DOCTYPE|ENTITY)", re.I)
PROCEDURAL = re.compile(r"\$\$|\bCREATE\s+(OR\s+REPLACE\s+)?(PROCEDURE|FUNCTION|TRIGGER)\b|\bBEGIN\b", re.I)


@dataclass
class Statement:
    """One SQL statement of a changeset."""

    sql: str
    origin: str  # update, delete, sql, sqlCheck
    databases: list = field(default_factory=list)
    procedural: bool = False


@dataclass
class Opaque:
    """Code that the checker cannot read (customChange, sqlFile)."""

    kind: str
    detail: str


@dataclass
class ChangeSet:
    file: str
    id: str
    author: str
    line: int
    context: str = ""
    dbms: str = ""
    run_in_transaction: bool = True
    databases: list = field(default_factory=list)
    statements: list = field(default_factory=list)
    opaque: list = field(default_factory=list)
    created_tables: list = field(default_factory=list)

    @property
    def key(self):
        return f"{self.file}::{self.id}::{self.author}"

    def to_dict(self):
        return asdict(self)

    @staticmethod
    def from_dict(data):
        cs = ChangeSet(**{k: v for k, v in data.items() if k not in ("statements", "opaque")})
        cs.statements = [Statement(**s) for s in data.get("statements", [])]
        cs.opaque = [Opaque(**o) for o in data.get("opaque", [])]
        return cs


def local_name(tag):
    return tag.rsplit("}", 1)[-1] if isinstance(tag, str) else ""


def target_databases(context, dbms):
    """Return the databases (of postgresql and mysql) that a changeSet can run on."""
    dbms = (dbms or "").lower().replace(" ", "")
    if dbms:
        names = [d for d in dbms.split(",") if d]
        negated = [d[1:] for d in names if d.startswith("!")]
        positive = [d for d in names if not d.startswith("!")]
        result = set()
        if positive:
            for d in positive:
                if d.startswith("postgres"):
                    result.add("postgresql")
                elif d in ("mysql", "mariadb"):
                    result.add("mysql")
        else:
            result = set(DATABASES)
            for d in negated:
                if d.startswith("postgres"):
                    result.discard("postgresql")
                elif d in ("mysql", "mariadb"):
                    result.discard("mysql")
        return sorted(result)

    ctx = (context or "").lower().replace(" ", "")
    if not ctx:
        return sorted(DATABASES)
    if "!postgresql" in ctx:
        return ["mysql"]
    if "postgresql" in ctx:
        return ["postgresql"]
    if "mysql" in ctx or "mariadb" in ctx:
        return ["mysql"]
    return sorted(DATABASES)


def sql_literal(value):
    return "'" + value.replace("'", "''") + "'"


def column_value(col):
    for attr, render in (
        ("valueComputed", lambda v: v),
        ("valueNumeric", lambda v: v),
        ("valueBoolean", lambda v: "TRUE" if v.strip().lower() in ("true", "1") else "FALSE"),
        ("valueDate", sql_literal),
        ("value", sql_literal),
    ):
        if attr in col.attrib:
            return render(col.attrib[attr])
    return "NULL"


def element_where(elem):
    for child in elem:
        if local_name(child.tag) == "where" and (child.text or "").strip():
            return " WHERE " + child.text.strip()
    return ""


def split_sql(text, split_statements, end_delimiter):
    """Split the text of a <sql> element the way Liquibase does, but keep procedural blocks whole."""
    text = text.strip()
    if not text:
        return []
    if not split_statements or PROCEDURAL.search(text):
        return [text]
    delimiter = end_delimiter or ";"
    parts, current, quote = [], [], None
    i = 0
    while i < len(text):
        ch = text[i]
        if quote:
            current.append(ch)
            if ch == quote:
                quote = None
        elif ch in ("'", '"', "`"):
            quote = ch
            current.append(ch)
        elif ch == "-" and text.startswith("--", i):
            end = text.find("\n", i)
            i = len(text) if end < 0 else end
            continue
        elif text.startswith(delimiter, i):
            parts.append("".join(current))
            current = []
            i += len(delimiter)
            continue
        else:
            current.append(ch)
        i += 1
    parts.append("".join(current))
    return [p.strip() for p in parts if p.strip()]


def changeset_lines(text):
    """Map (id, author) to the line of the changeSet's opening tag."""
    lines = {}
    for match in re.finditer(r"<changeSet\b[^>]*>", text, re.S):
        tag = match.group(0)
        cid = re.search(r'\bid\s*=\s*"([^"]*)"', tag)
        author = re.search(r'\bauthor\s*=\s*"([^"]*)"', tag)
        if cid:
            key = (cid.group(1), author.group(1) if author else "")
            lines.setdefault(key, text.count("\n", 0, match.start()) + 1)
    return lines


def collect_sql_checks(elem):
    checks = []
    for node in elem.iter():
        if local_name(node.tag) == "sqlCheck" and (node.text or "").strip():
            checks.append(node.text.strip())
    return checks


def parse_changelog(path, text):
    """Parse a changelog XML text into ChangeSet objects.

    Liquibase changelogs never need a DTD, so a document with one is refused instead of
    expanded (no entity expansion, no external entities).
    """
    if DTD.search(text):
        raise ValueError(f"{path}: DOCTYPE and ENTITY declarations are not allowed in a changelog")
    try:
        root = ET.fromstring(text)
    except ET.ParseError:
        return []
    lines = changeset_lines(text)
    result = []

    changelog_checks = []
    for child in root:
        if local_name(child.tag) == "preConditions":
            changelog_checks.extend(collect_sql_checks(child))
    if changelog_checks:
        cs = ChangeSet(file=path, id="<databaseChangeLog preConditions>", author="", line=1)
        cs.databases = list(DATABASES)
        cs.statements = [Statement(sql=s, origin="sqlCheck", databases=list(DATABASES)) for s in changelog_checks]
        cs._canonical = canonical("".join(changelog_checks))
        result.append(cs)

    for elem in root:
        if local_name(elem.tag) != "changeSet":
            continue
        attrs = elem.attrib
        cid, author = attrs.get("id", ""), attrs.get("author", "")
        cs = ChangeSet(
            file=path,
            id=cid,
            author=author,
            line=lines.get((cid, author), 1),
            context=attrs.get("context", attrs.get("contextFilter", "")),
            dbms=attrs.get("dbms", ""),
            run_in_transaction=attrs.get("runInTransaction", "true").strip().lower() != "false",
        )
        cs.databases = target_databases(cs.context, cs.dbms)
        cs._canonical = canonical(ET.tostring(elem, encoding="unicode"))
        for change in elem:
            name = local_name(change.tag)
            if name == "preConditions":
                for check in collect_sql_checks(change):
                    cs.statements.append(Statement(sql=check, origin="sqlCheck", databases=list(cs.databases)))
            elif name == "update":
                sets = ", ".join(
                    f'{c.attrib.get("name")} = {column_value(c)}' for c in change if local_name(c.tag) == "column"
                )
                sql = f'UPDATE {change.attrib.get("tableName")} SET {sets}{element_where(change)}'
                cs.statements.append(Statement(sql=sql, origin="update", databases=list(cs.databases)))
            elif name == "delete":
                sql = f'DELETE FROM {change.attrib.get("tableName")}{element_where(change)}'
                cs.statements.append(Statement(sql=sql, origin="delete", databases=list(cs.databases)))
            elif name in ("sql", "createProcedure"):
                split = change.attrib.get("splitStatements", "true").strip().lower() != "false"
                dbms = change.attrib.get("dbms", "")
                databases = target_databases("", dbms) if dbms else list(cs.databases)
                databases = [d for d in databases if d in cs.databases]
                body = remove_comment_elements(change)
                if name == "createProcedure":
                    pieces = [body.strip()] if body.strip() else []
                else:
                    pieces = split_sql(body, split, change.attrib.get("endDelimiter"))
                for piece in pieces:
                    cs.statements.append(
                        Statement(
                            sql=piece,
                            origin=name,
                            databases=databases,
                            procedural=name == "createProcedure" or bool(PROCEDURAL.search(piece)),
                        )
                    )
            elif name == "customChange":
                cs.opaque.append(Opaque(kind="customChange", detail=change.attrib.get("class", "")))
            elif name == "sqlFile":
                cs.opaque.append(Opaque(kind="sqlFile", detail=change.attrib.get("path", "")))
            elif name == "createTable":
                cs.created_tables.append(change.attrib.get("tableName", "").lower())
        result.append(cs)
    return result


def remove_comment_elements(elem):
    parts = [elem.text or ""]
    for child in elem:
        if local_name(child.tag) != "comment":
            parts.append("".join(child.itertext()))
        parts.append(child.tail or "")
    return "".join(parts)


def canonical(text):
    return re.sub(r"\s+", " ", text).strip()


def git(repo, *args):
    return subprocess.run(["git", "-C", repo, *args], capture_output=True, text=True, check=False)


def changed_files(repo, base_ref, head_ref):
    merge_base = git(repo, "merge-base", base_ref, head_ref).stdout.strip() or base_ref
    out = git(repo, "diff", "--name-only", "--diff-filter=AM", f"{merge_base}..{head_ref}", "--", "*.xml").stdout
    return merge_base, [f for f in out.splitlines() if CHANGELOG_PATH.search(f)]


def file_at(repo, ref, path):
    result = git(repo, "show", f"{ref}:{path}")
    return result.stdout if result.returncode == 0 else None


def find_changed_changesets(repo, base_ref=None, head_ref=None, files=None):
    """Return the changesets that are new or changed between the merge base and the head.

    With `files`, every changeset of those files counts as changed (local runs and tests).
    """
    if files:
        result = []
        for path in files:
            with open(path, encoding="utf-8") as handle:
                result.extend(parse_changelog(path, handle.read()))
        return result

    merge_base, paths = changed_files(repo, base_ref, head_ref)
    result = []
    for path in paths:
        head_text = file_at(repo, head_ref, path)
        if head_text is None or "databaseChangeLog" not in head_text:
            continue
        base_text = file_at(repo, merge_base, path)
        base = {}
        if base_text:
            for cs in parse_changelog(path, base_text):
                base[(cs.id, cs.author)] = cs._canonical
        for cs in parse_changelog(path, head_text):
            if base.get((cs.id, cs.author)) != cs._canonical:
                result.append(cs)
    return result
