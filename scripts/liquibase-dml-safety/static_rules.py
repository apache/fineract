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
"""Layer 1: static DML rules DML-01 to DML-12, applied with sqlglot to the changed changesets."""

import re
from dataclasses import asdict, dataclass, field

import sqlglot
from sqlglot import exp
from sqlglot.errors import ParseError

from catalog import is_low_selectivity

BLOCKING, WARNING, REVIEW = "BLOCKING", "WARNING", "REVIEW"

RULES = {
    "DML-01": (BLOCKING, "UPDATE or DELETE without a WHERE clause"),
    "DML-02": (BLOCKING, "Filter or join only on columns that are not the leading column of an index (full table scan)"),
    "DML-03": (BLOCKING, "Filter that cannot use an index (function or expression on the column, leading wildcard, OR, <>, NOT)"),
    "DML-04": (BLOCKING, "Low-selectivity filter: only a status, type or flag column, or a reference to a small table"),
    "DML-05": (BLOCKING, "Correlated subquery into a high-volume table without an index on its correlation columns"),
    "DML-06": (BLOCKING, "INSERT ... SELECT, UPDATE ... FROM/JOIN or DELETE ... USING backfill that is not batched"),
    "DML-07": (BLOCKING, "Recursive CTE, GROUP BY, DISTINCT, aggregate or sort over a high-volume table without a restrictive indexed filter"),
    "DML-08": (BLOCKING, "Large write in one transaction"),
    "DML-09": (WARNING, "Batch loop that re-scans from the start or uses OFFSET; use keyset pagination (id > last id)"),
    "DML-10": (BLOCKING, "Precondition (sqlCheck) that scans a high-volume table"),
    "DML-11": (BLOCKING, "Explicit lock on a high-volume table"),
    "DML-12": (REVIEW, "Code that the checker cannot analyse"),
}

DIALECTS = {"postgresql": "postgres", "mysql": "mysql"}
UNBOUNDED = ("none", "nonsarg", "low")
IGNORED_COMMANDS = re.compile(
    r"^\s*(ALTER|CREATE|DROP|COMMENT|GRANT|REVOKE|ANALYZE|VACUUM|SET|CALL|REINDEX|CLUSTER|TRUNCATE|RENAME|OPTIMIZE|DELIMITER)\b",
    re.I,
)
LOOP = re.compile(r"\b(LOOP|WHILE|REPEAT|FOR)\b", re.I)
# Statements in a procedural block that read or write rows, or that run SQL the checker cannot see.
ROW_ACCESS = re.compile(
    r"\b(INSERT|UPDATE|DELETE|MERGE|UPSERT|SELECT|COPY|LOAD|TRUNCATE|CALL|EXECUTE|PREPARE|FROM)\b"
    r"|\bREPLACE\b(?!\s*\()|\bLOCK\b(?!\s*=)|\bHANDLER\s+[\w`\".]+\s+(OPEN|READ)\b",
    re.I,
)
# DDL clauses that contain DML words but do not read or write rows: ON UPDATE and ON DELETE of a
# foreign key or a column, and CREATE OR REPLACE. LOCK=NONE of a MySQL ALTER TABLE and the
# REPLACE() function are excluded in ROW_ACCESS.
DDL_CLAUSES = re.compile(r"\bON\s+(UPDATE|DELETE)\b|\bOR\s+REPLACE\b", re.I)
# A function can run DML that the checker cannot see. Thus a DDL-only block calls only these
# functions. The list also has type names and keywords that can come before "(".
SAFE_CALLS = frozenset(
    """
    pg_sleep set_config current_setting sleep concat concat_ws format coalesce nullif ifnull if
    greatest least now clock_timestamp current_timestamp length char_length lower upper trim
    substring substr replace round abs mod cast convert to_char
    varchar char character numeric decimal dec binary varbinary bit float double real
    int integer tinyint smallint mediumint bigint timestamp datetime time
    elsif elseif when and or not in while until return
    """.split()
)
CALL = re.compile(r"([\w.$]+)\s*\(")
# Words that start or end a part of a procedural block. The call check splits the block at them.
BLOCK_PARTS = re.compile(r";|\b(BEGIN|THEN|ELSE|LOOP|DO|REPEAT|DECLARE|EXCEPTION)\b", re.I)
# Statements that change the schema. The DDL safety check examines them, so the call check
# ignores them (for example REFERENCES m_office (id) or VARCHAR(255)).
DDL_STATEMENT = re.compile(r"^\s*(ALTER|CREATE|DROP|COMMENT|RENAME|GRANT|REVOKE)\b", re.I)
DOLLAR_QUOTE = re.compile(r"(?<![\w$])\$([A-Za-z_][\w]*)?\$")


@dataclass
class Finding:
    rule: str
    severity: str
    file: str
    changeset: str
    line: int
    table: str
    databases: list = field(default_factory=list)
    detail: str = ""
    statement: str = ""
    layer: str = "static"

    def to_dict(self):
        return asdict(self)


def excerpt(sql, limit=160):
    text = re.sub(r"\s+", " ", sql).strip()
    return text if len(text) <= limit else text[: limit - 3] + "..."


def conjuncts(condition):
    if condition is None:
        return []
    if isinstance(condition, exp.Where):
        condition = condition.this
    while isinstance(condition, exp.Paren):
        condition = condition.this
    if isinstance(condition, exp.And):
        return conjuncts(condition.left) + conjuncts(condition.right)
    return [condition]


def own_nodes(node):
    """The node and its descendants, without entering nested queries."""
    stack = [node]
    while stack:
        current = stack.pop()
        yield current
        for child in current.iter_expressions():
            if isinstance(child, (exp.Select, exp.Subquery, exp.Union, exp.Exists)) and child is not node:
                continue
            stack.append(child)


def strip_parens(node):
    while isinstance(node, exp.Paren):
        node = node.this
    return node


class TableRef:
    def __init__(self, table, alias):
        self.table = table
        self.alias = alias


class Scope:
    """One SELECT, UPDATE or DELETE with its own tables and conditions."""

    def __init__(self, node, cte_names):
        self.node = node
        self.refs = []
        self.conditions = []
        self.has_join_source = False
        sources = []
        if isinstance(node, (exp.Update, exp.Delete)):
            sources.append(node.this)
            for join in node.this.args.get("joins") or []:
                sources.append(join.this)
                self.conditions += conjuncts(join.args.get("on"))
                self.has_join_source = True
            for item in node.args.get("using") or []:
                sources.append(item)
                self.has_join_source = True
        source_from = node.args.get("from_") or node.args.get("from")
        if source_from is not None:
            sources.append(source_from.this)
            if isinstance(node, (exp.Update, exp.Delete)):
                self.has_join_source = True
        for join in node.args.get("joins") or []:
            sources.append(join.this)
            self.conditions += conjuncts(join.args.get("on"))
            if isinstance(node, (exp.Update, exp.Delete)):
                self.has_join_source = True
        self.conditions += conjuncts(node.args.get("where"))
        self.aliases = set()
        for source in sources:
            if isinstance(source, exp.Table):
                alias = source.alias_or_name.lower()
                self.aliases.add(alias)
                if source.name.lower() not in cte_names:
                    self.refs.append(TableRef(source.name.lower(), alias))
            elif source is not None and source.alias_or_name:
                self.aliases.add(source.alias_or_name.lower())

    def outer_qualifiers(self):
        """Table qualifiers that this scope uses but does not define (a correlated subquery)."""
        result = set()
        for condition in self.conditions:
            for node in own_nodes(condition):
                if isinstance(node, exp.Column) and node.table and node.table.lower() not in self.aliases:
                    result.add(node.table.lower())
        return result


class StatementAnalyzer:
    def __init__(self, catalog, high_volume, exempt):
        self.catalog = catalog
        self.high_volume = high_volume
        self.exempt = exempt

    def is_hv(self, table):
        return table in self.high_volume and table not in self.exempt

    def owner(self, column, scope):
        qualifier = column.table.lower() if column.table else ""
        if qualifier:
            return qualifier
        matches = [r.alias for r in scope.refs if column.name.lower() in self.catalog.columns(r.table)]
        if len(matches) == 1:
            return matches[0]
        if len(scope.refs) == 1:
            return scope.refs[0].alias
        return ""

    def predicates(self, ref, scope):
        """(column, kind, driven_by_constant, partner aliases) for each condition that touches the table."""
        result = []
        for condition in scope.conditions:
            condition = strip_parens(condition)
            mine = [n for n in own_nodes(condition) if isinstance(n, exp.Column) and self.owner(n, scope) == ref.alias]
            if not mine:
                continue
            if isinstance(condition, exp.Column):
                result.append((condition.name.lower(), "eq", True, set()))
                continue
            if isinstance(condition, (exp.Or, exp.Not, exp.NEQ)):
                result += [(c.name.lower(), "nonsarg", True, set()) for c in mine]
                continue
            kind = None
            if isinstance(condition, (exp.EQ, exp.NullSafeEQ, exp.In)):
                kind = "eq"
            elif isinstance(condition, (exp.GT, exp.GTE, exp.LT, exp.LTE, exp.Between)):
                kind = "range"
            elif isinstance(condition, exp.Is):
                kind = "isnull"
            elif isinstance(condition, (exp.Like, exp.ILike)):
                pattern = condition.expression
                leading_wildcard = isinstance(pattern, exp.Literal) and pattern.this[:1] in ("%", "_")
                kind = "nonsarg" if leading_wildcard or not isinstance(pattern, exp.Literal) else "range"
            if kind is None:
                continue
            sides = [strip_parens(condition.this)]
            others = [condition.args.get("expression")] + list(condition.args.get("expressions") or [])
            if condition.args.get("query") is not None:
                others.append(condition.args["query"])
            if isinstance(condition, (exp.EQ, exp.NullSafeEQ)):
                sides.append(strip_parens(condition.expression))
                others = [condition.this, condition.expression]
            added = False
            for i, side in enumerate(sides):
                if isinstance(side, exp.Column) and self.owner(side, scope) == ref.alias:
                    rest = [o for j, o in enumerate(others) if o is not None and o is not side]
                    if any(
                        isinstance(n, exp.Column) and self.owner(n, scope) == ref.alias
                        for o in rest
                        for n in own_nodes(o)
                    ):
                        continue
                    constant = not any(
                        isinstance(n, (exp.Column, exp.Subquery, exp.Select)) for o in rest for n in o.walk()
                    )
                    partners = {
                        self.owner(n, scope) or "?"
                        for o in rest
                        for n in own_nodes(o)
                        if isinstance(n, exp.Column)
                    }
                    if any(isinstance(n, (exp.Subquery, exp.Select)) for o in rest for n in o.walk()):
                        partners.add("<subquery>")
                    result.append((side.name.lower(), kind, constant, partners))
                    added = True
                    break
            if not added:
                result += [(c.name.lower(), "nonsarg", True, set()) for c in mine]
        return result

    def scope_access(self, scope):
        """Access of every high-volume table of the scope, with joins resolved.

        A table reached only through a join is bounded when one of its join partners is
        bounded, a small table, a subquery or a table of an outer query. Joins between
        unbounded tables (for example a self-join on a foreign key) stay unbounded.
        """
        result = {}
        for ref in scope.refs:
            if self.is_hv(ref.table):
                result[ref.alias] = list(self.access(ref, scope))
        hv_aliases = set(result)
        bounded = {a for a, (how, _) in result.items() if how in ("bounded", "range")}
        changed = True
        while changed:
            changed = False
            for alias, (how, preds) in result.items():
                if how != "join" or alias in bounded:
                    continue
                indexed = self.catalog.leading_index_columns(next(r.table for r in scope.refs if r.alias == alias))
                for col, kind, _constant, partners in preds:
                    if kind != "eq" or col not in indexed:
                        continue
                    if any(p in bounded or p not in hv_aliases for p in partners if p != alias):
                        bounded.add(alias)
                        changed = True
                        break
        for alias, entry in result.items():
            if entry[0] == "join" and alias not in bounded:
                entry[0] = "none"
        return result

    def access(self, ref, scope):
        """How the table is reached: bounded, join, range, low, nonsarg or none."""
        indexed = self.catalog.leading_index_columns(ref.table)
        preds = self.predicates(ref, scope)
        low = lambda col: is_low_selectivity(self.catalog, ref.table, col, self.high_volume)  # noqa: E731
        selective = [p for p in preds if p[1] == "eq" and p[0] in indexed and not low(p[0])]
        if any(p[2] for p in selective):
            return "bounded", preds
        if selective:
            return "join", preds
        if any(p[1] in ("eq", "isnull") and p[0] in indexed for p in preds):
            return "low", preds
        if any(p[1] == "range" and p[0] in indexed for p in preds):
            return "range", preds
        if any(p[1] == "nonsarg" and p[0] in indexed for p in preds):
            return "nonsarg", preds
        return "none", preds

    def analyze(self, tree, origin):
        """Return [(rule, table, detail)] for one parsed statement."""
        found = []
        cte_names = {cte.alias_or_name.lower() for cte in tree.find_all(exp.CTE)}
        recursive = any(w.args.get("recursive") for w in tree.find_all(exp.With))
        scopes = [Scope(n, cte_names) for n in tree.find_all(exp.Select, exp.Update, exp.Delete)]
        unbounded = set()

        for scope in scopes:
            correlated = bool(scope.outer_qualifiers()) and scope.node is not tree
            accesses = self.scope_access(scope)
            for ref in scope.refs:
                if ref.alias not in accesses:
                    continue
                how, preds = accesses[ref.alias]
                if how not in UNBOUNDED:
                    continue
                unbounded.add(ref.table)
                cols = sorted({p[0] for p in preds})
                detail = f"filter columns: {', '.join(cols)}" if cols else "no filter on this table"
                if origin == "sqlCheck":
                    found.append(("DML-10", ref.table, detail))
                elif isinstance(scope.node, (exp.Update, exp.Delete)) and scope.node.this.name.lower() == ref.table and not scope.conditions:
                    found.append(("DML-01", ref.table, "no WHERE clause"))
                elif correlated:
                    found.append(("DML-05", ref.table, detail))
                else:
                    found.append(({"none": "DML-02", "nonsarg": "DML-03", "low": "DML-04"}[how], ref.table, detail))
                if origin == "sqlCheck":
                    continue
                if isinstance(scope.node, exp.Select):
                    if scope.node.args.get("locks"):
                        found.append(("DML-11", ref.table, "SELECT ... FOR UPDATE"))
                    heavy = [
                        name
                        for name, present in (
                            ("GROUP BY", scope.node.args.get("group")),
                            ("DISTINCT", scope.node.args.get("distinct")),
                            ("ORDER BY", scope.node.args.get("order")),
                            ("aggregate", any(isinstance(n, exp.AggFunc) for e in scope.node.expressions for n in own_nodes(e))),
                        )
                        if present
                    ]
                    if heavy:
                        found.append(("DML-07", ref.table, " and ".join(heavy)))
                if recursive:
                    found.append(("DML-07", ref.table, "recursive CTE"))

        if origin == "sqlCheck" or not unbounded:
            return dedupe(found)

        target = None
        if isinstance(tree, (exp.Update, exp.Delete)):
            target = tree.this.name.lower()
        elif isinstance(tree, (exp.Insert, exp.Create)):
            table = tree.this.this if isinstance(tree.this, exp.Schema) else tree.this
            target = table.name.lower() if isinstance(table, exp.Table) else None
        backfill = (
            (isinstance(tree, exp.Insert) and tree.expression is not None and not isinstance(tree.expression, exp.Values))
            or isinstance(tree, exp.Create)
            or (isinstance(tree, (exp.Update, exp.Delete)) and scopes and scopes[0].node is tree and scopes[0].has_join_source)
        )
        if backfill:
            found.append(("DML-06", target or "", "reads: " + ", ".join(sorted(unbounded))))
        if target and self.is_hv(target) and (target in unbounded or isinstance(tree, exp.Insert)):
            found.append(("DML-08", target, "one statement, one transaction over the table"))
        return dedupe(found)


def dedupe(items):
    seen, result = set(), []
    for item in items:
        key = (item[0], item[1])
        if key not in seen:
            seen.add(key)
            result.append(item)
    return result


def mentioned_tables(text, tables):
    return sorted(t for t in tables if re.search(r"(?<![\w$])" + re.escape(t) + r"(?![\w$])", text, re.I))


def code_without_literals(text, db):
    """The code of a procedural block without comments and string literals, for one database.

    The function follows the lexical rules of the database, so that a quote in a comment or in a
    string cannot hide code. It keeps text when it is not sure:

    - PostgreSQL: the content of a dollar-quoted string ($$ or $tag$) is examined as code, because
      the body of a DO block or a function is one. A backslash is an escape character only in E'...'.
    - MySQL: # and "-- " start a comment. A backslash is an escape character in a string.
    - MySQL: a backslash is also an escape character in "...", which is a string without ANSI_QUOTES.
    - Both: text in double quotes or backticks is kept, and a string with no end keeps the
      remaining text.
    """
    mysql = db == "mysql"
    result, i = [], 0
    while i < len(text):
        ch = text[i]
        dollar = None if mysql else DOLLAR_QUOTE.match(text, i)
        if dollar:
            tag = dollar.group(0)
            end = text.find(tag, dollar.end())
            if end < 0:
                result.append(" " + code_without_literals(text[dollar.end() :], db))
                break
            result.append(" " + code_without_literals(text[dollar.end() : end], db) + " ")
            i = end + len(tag)
        elif ch == "'":
            escapes = mysql or (i > 0 and text[i - 1] in "eE" and (i < 2 or not re.match(r"[\w$]", text[i - 2])))
            j = i + 1
            while j < len(text):
                if text[j] == "\\" and escapes:
                    j += 2
                elif text.startswith("''", j):
                    j += 2
                elif text[j] == "'":
                    break
                else:
                    j += 1
            if j >= len(text):
                result.append(text[i + 1 :])
                break
            result.append("''")
            i = j + 1
        elif ch in ('"', "`"):
            # MySQL reads "..." as a string with backslash escapes (without ANSI_QUOTES). The text
            # is kept in both cases, so that DML words in it are examined.
            j = i + 1
            while j < len(text) and text[j] != ch:
                j += 2 if mysql and ch == '"' and text[j] == "\\" else 1
            end = min(j + 1, len(text))
            result.append(text[i:end])
            i = end
        elif text.startswith("--", i) and (not mysql or i + 2 == len(text) or text[i + 2].isspace()):
            end = text.find("\n", i)
            i = len(text) if end < 0 else end
        elif mysql and ch == "#":
            end = text.find("\n", i)
            i = len(text) if end < 0 else end
        elif text.startswith("/*", i):
            end = text.find("*/", i + 2)
            i = len(text) if end < 0 else end + 2
            result.append(" ")
        else:
            result.append(ch)
            i += 1
    return "".join(result)


def unknown_calls(code):
    """Names of the functions that the code calls and that are not in SAFE_CALLS. DDL statements are ignored."""
    names = set()
    for part in BLOCK_PARTS.split(code):
        if not part or DDL_STATEMENT.match(part):
            continue
        names |= {name.lower() for name in CALL.findall(part) if name.lower() not in SAFE_CALLS}
    return names


def is_ddl_only(text, db):
    """True if the block has no statement that reads or writes rows, no dynamic SQL and no unknown function.

    Such a block can only change the schema, for example ALTER TABLE in a loop that tries again
    when it cannot get the lock. The DDL safety check examines that DDL.
    """
    code = DDL_CLAUSES.sub(" ", code_without_literals(text, db))
    return not ROW_ACCESS.search(code) and not unknown_calls(code)


def analyze_procedural(cs, stmt, db, high_volume, exempt):
    """Rules for PL/pgSQL DO blocks and stored procedures."""
    tables = [t for t in mentioned_tables(stmt.sql, high_volume) if t not in exempt]
    if not tables:
        return []
    text = stmt.sql
    if is_ddl_only(text, db):
        return []
    has_loop = bool(LOOP.search(text)) and re.search(r"\bLIMIT\b", text, re.I)
    has_commit = re.search(r"\bCOMMIT\b", text, re.I)
    table = ", ".join(tables)
    if has_loop and has_commit and not cs.run_in_transaction:
        found = []
        if re.search(r"\bOFFSET\b", text, re.I):
            found.append(("DML-09", table, "batch query uses OFFSET"))
        elif not re.search(r"\b(\w+\.)?id\s*>\s*", text, re.I):
            found.append(("DML-09", table, "batch query has no keyset predicate (id > last id); each batch re-scans the table"))
        return found
    if has_loop:
        reason = 'runInTransaction is not "false"' if has_commit else "no COMMIT per batch"
        return [("DML-08", table, f"batch loop runs in one transaction ({reason})")]
    return [("DML-12", table, "procedural block that is not a batched loop")]


def analyze_changesets(changesets, catalogs, high_volume_by_db):
    """Apply the static rules to every changeset, for every database it runs on."""
    exempt = {t for cs in changesets for t in cs.created_tables}
    merged = {}
    for cs in changesets:
        for opaque in cs.opaque:
            add(merged, cs, "DML-12", "", "all", f"{opaque.kind} {opaque.detail}".strip(), "")
        for stmt in cs.statements:
            for db in stmt.databases:
                if db not in catalogs:
                    continue
                high_volume = high_volume_by_db[db]
                if stmt.procedural:
                    for rule, table, detail in analyze_procedural(cs, stmt, db, high_volume, exempt):
                        add(merged, cs, rule, table, db, detail, stmt.sql)
                    continue
                for rule, table, detail in analyze_sql(stmt, db, catalogs[db], high_volume, exempt):
                    add(merged, cs, rule, table, db, detail, stmt.sql)
    return list(merged.values())


def analyze_sql(stmt, db, catalog, high_volume, exempt):
    try:
        trees = sqlglot.parse(stmt.sql, read=DIALECTS[db])
    except (ParseError, ValueError, RecursionError) as error:
        tables = [t for t in mentioned_tables(stmt.sql, high_volume) if t not in exempt]
        if not tables:
            return []
        return [("DML-12", ", ".join(tables), f"cannot parse: {str(error).splitlines()[0][:120]}")]
    analyzer = StatementAnalyzer(catalog, high_volume, exempt)
    found = []
    for tree in trees:
        if tree is None:
            continue
        if isinstance(tree, exp.Command):
            text = tree.sql(dialect=DIALECTS[db])
            lock = re.match(r"\s*LOCK\s+TABLES?\s+(.*)", text, re.I | re.S)
            if lock:
                tables = [t for t in mentioned_tables(lock.group(1), high_volume) if t not in exempt]
                found += [("DML-11", t, "LOCK TABLE") for t in tables]
            elif not IGNORED_COMMANDS.match(text):
                tables = [t for t in mentioned_tables(text, high_volume) if t not in exempt]
                if tables:
                    found.append(("DML-12", ", ".join(tables), "statement that the parser does not support"))
            continue
        if isinstance(tree, (exp.Select, exp.Update, exp.Delete, exp.Insert, exp.Union, exp.Merge)) or is_create_as(tree):
            found += analyzer.analyze(tree, stmt.origin)
    return found


def is_create_as(tree):
    """CREATE [TEMPORARY] TABLE ... AS SELECT: the SELECT reads the source tables like an INSERT ... SELECT."""
    return isinstance(tree, exp.Create) and isinstance(tree.expression, (exp.Select, exp.Union))


def add(merged, cs, rule, table, db, detail, sql):
    key = (cs.key, rule, table, detail)
    if key in merged:
        if db not in merged[key].databases:
            merged[key].databases.append(db)
        return
    severity = RULES[rule][0]
    merged[key] = Finding(
        rule=rule,
        severity=severity,
        file=cs.file,
        changeset=cs.id,
        line=cs.line,
        table=table,
        databases=[db],
        detail=detail,
        statement=excerpt(sql) if sql else "",
    )
