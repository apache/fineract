#!/bin/bash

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

# ---------------------------------------------------------------------------
# check-liquibase-ddl-safety.sh
#
# Scans Liquibase XML changesets introduced in a PR for dangerous DDL
# operations on critical tables, invalid DATETIME precision, and index creation
# that would lock a table on PostgreSQL. Designed for CI but also runs locally.
#
# Uses only bash builtins + grep/sed (no xmllint dependency).
#
# Usage:
#   ./scripts/check-liquibase-ddl-safety.sh \
#       --base-ref origin/develop \
#       --head-ref HEAD \
#       --config config/liquibase \
#       --output-dir /tmp/ddl-safety-report \
#       --high-volume-tables /tmp/high-volume-tables.txt
#
# The high-volume table list is optional. Generate it with:
#   python3 scripts/liquibase-dml-safety/check.py high-volume-tables --output FILE
#
# Exit codes:
#   0 — No blocking violations found (may have warnings)
#   1 — Blocking violations found on critical tables
#   2 — Script error / bad arguments
# ---------------------------------------------------------------------------
set -euo pipefail

# ---- Defaults ----
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
CONFIG_DIR="$REPO_ROOT/config/liquibase"
OUTPUT_DIR=""
BASE_REF=""
HEAD_REF=""
FILES_OVERRIDE=""  # For local testing: pass specific files instead of using git diff
HIGH_VOLUME_FILE="" # Optional: one table name per line (see scripts/liquibase-dml-safety)

# ---- Argument parsing ----
while [[ $# -gt 0 ]]; do
    case "$1" in
        --base-ref)   BASE_REF="$2"; shift 2 ;;
        --head-ref)   HEAD_REF="$2"; shift 2 ;;
        --config)     CONFIG_DIR="$2"; shift 2 ;;
        --output-dir) OUTPUT_DIR="$2"; shift 2 ;;
        --files)      FILES_OVERRIDE="$2"; shift 2 ;;
        --high-volume-tables) HIGH_VOLUME_FILE="$2"; shift 2 ;;
        -h|--help)
            echo "Usage: $0 --base-ref <ref> --head-ref <ref> [--config <dir>] [--output-dir <dir>] [--files <file1,file2,...>] [--high-volume-tables <file>]"
            exit 0
            ;;
        *) echo "Unknown argument: $1"; exit 2 ;;
    esac
done

# ---- Validate inputs ----
if [[ -z "$FILES_OVERRIDE" ]] && { [[ -z "$BASE_REF" ]] || [[ -z "$HEAD_REF" ]]; }; then
    echo "Error: Either --base-ref + --head-ref or --files is required."
    exit 2
fi

if [[ -n "$OUTPUT_DIR" ]]; then
    mkdir -p "$OUTPUT_DIR"
fi

if [[ -n "$HIGH_VOLUME_FILE" ]] && [[ ! -f "$HIGH_VOLUME_FILE" ]]; then
    echo "Error: High-volume table list not found: $HIGH_VOLUME_FILE"
    exit 2
fi

# ---- Load configuration ----
CRITICAL_TABLES_FILE="$CONFIG_DIR/critical-tables.txt"
DANGEROUS_OPS_FILE="$CONFIG_DIR/dangerous-operations.txt"

if [[ ! -f "$CRITICAL_TABLES_FILE" ]]; then
    echo "Error: Critical tables config not found: $CRITICAL_TABLES_FILE"
    exit 2
fi
if [[ ! -f "$DANGEROUS_OPS_FILE" ]]; then
    echo "Error: Dangerous operations config not found: $DANGEROUS_OPS_FILE"
    exit 2
fi

# Load critical tables into array (skip comments and blank lines)
CRITICAL_TABLES=()
while IFS= read -r line; do
    line="${line%%#*}"    # strip inline comments
    line="$(echo "$line" | tr -d '[:space:]')"
    [[ -z "$line" ]] && continue
    CRITICAL_TABLES+=("$line")
done < "$CRITICAL_TABLES_FILE"

# Load dangerous operations into indexed arrays. Avoid associative arrays so
# this script can also start on macOS' default Bash 3.
OP_ELEMENTS=()
OP_SEVERITIES=()
OP_RISKS=()
while IFS='|' read -r element severity risk; do
    element="${element%%#*}"
    element="$(echo "$element" | tr -d '[:space:]')"
    [[ -z "$element" ]] && continue
    severity="$(echo "$severity" | tr -d '[:space:]')"
    risk="$(echo "$risk" | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
    OP_ELEMENTS+=("$element")
    OP_SEVERITIES+=("$severity")
    OP_RISKS+=("$risk")
done < "$DANGEROUS_OPS_FILE"

# ---- Find changed XML files ----
CHANGED_FILES=()
MERGE_BASE=""
if [[ -n "$FILES_OVERRIDE" ]]; then
    IFS=',' read -ra CHANGED_FILES <<< "$FILES_OVERRIDE"
else
    MERGE_BASE=$(git -C "$REPO_ROOT" merge-base "$BASE_REF" "$HEAD_REF" 2>/dev/null || echo "$BASE_REF")
    # Not checked: the aggregated changelogs (generated, they create every table of a fresh install and never run on an
    # existing database; verify-liquibase-aggregated-diff.yml checks them) and the archived changelogs (moved, not new).
    while IFS= read -r f; do
        [[ -n "$f" ]] && CHANGED_FILES+=("$f")
    done < <(git -C "$REPO_ROOT" diff --name-only --diff-filter=AM "$MERGE_BASE".."$HEAD_REF" -- '*.xml' \
        | grep -E '/db/(changelog|custom-changelog)/' | grep -Ev '/db/changelog/.*/aggregated/|/src/archive/' || true)
fi

if [[ ${#CHANGED_FILES[@]} -eq 0 ]]; then
    echo "No Liquibase changelog XML files changed."
    if [[ -n "$OUTPUT_DIR" ]]; then
        echo "No Liquibase changelog XML files changed in this PR." > "$OUTPUT_DIR/report.md"
        echo '{"violations":[],"summary":{"total":0,"critical":0,"warnings":0}}' > "$OUTPUT_DIR/report.json"
    fi
    exit 0
fi

echo "Found ${#CHANGED_FILES[@]} changed Liquibase XML file(s):"
printf "  %s\n" "${CHANGED_FILES[@]}"
echo ""

# ---- Helper functions ----
is_critical_table() {
    local table="$1"
    for ct in "${CRITICAL_TABLES[@]}"; do
        if [[ "$table" == "$ct" ]]; then
            return 0
        fi
    done
    return 1
}

# ---- Helper: flatten multiline XML tags into single lines ----
# Liquibase tags like <renameColumn\n  tableName="X"\n  oldColumnName="Y"/> span
# multiple lines. This function joins lines between '<tagName' and the closing
# '>' or '/>' so that grep can match attributes regardless of line breaks.
flatten_xml_tags() {
    local content="$1"
    echo "$content" | awk '
    BEGIN { buf="" }
    {
        if (buf != "") {
            buf = buf " " $0
            if (match(buf, />/)) {
                print buf
                buf = ""
            }
        } else if (match($0, /<[a-zA-Z]/) && !match($0, />/)) {
            buf = $0
        } else {
            print $0
        }
    }
    END { if (buf != "") print buf }
    '
}

# Track tables created in the same PR (for false-positive mitigation)
CREATED_TABLES=()
for file in "${CHANGED_FILES[@]}"; do
    local_file="$REPO_ROOT/$file"
    [[ -f "$local_file" ]] || continue
    flat=$(flatten_xml_tags "$(cat "$local_file")")
    while IFS= read -r tbl; do
        [[ -n "$tbl" ]] && CREATED_TABLES+=("$tbl")
    done < <(echo "$flat" | grep -oP '<createTable[^>]*tableName="\K[^"]+' 2>/dev/null || true)
done

is_created_in_pr() {
    local table="$1"
    if [[ ${#CREATED_TABLES[@]} -eq 0 ]]; then
        return 1
    fi

    for ct in "${CREATED_TABLES[@]}"; do
        if [[ "$table" == "$ct" ]]; then
            return 0
        fi
    done
    return 1
}

# ---- Violation tracking ----
declare -a VIOLATIONS=()
BLOCKING_COUNT=0
WARNING_COUNT=0

add_violation() {
    local severity="$1"
    local file="$2"
    local operation="$3"
    local table="$4"
    local risk="$5"
    local detail="${6:-}"

    # False positive check: table created in same PR
    if is_created_in_pr "$table"; then
        severity="INFO"
        risk="$risk (table created in same PR - likely safe)"
    fi

    local effective_severity="$severity"
    if [[ "$severity" == "BLOCKING" ]]; then
        ((BLOCKING_COUNT++)) || true
    elif [[ "$severity" == "CRITICAL" ]] || [[ "$severity" == "HIGH" ]]; then
        if is_critical_table "$table"; then
            effective_severity="CRITICAL"
            ((BLOCKING_COUNT++)) || true
        else
            effective_severity="WARNING"
            ((WARNING_COUNT++)) || true
        fi
    elif [[ "$severity" == "INFO" ]]; then
        ((WARNING_COUNT++)) || true
    fi

    local detail_str=""
    if [[ -n "$detail" ]]; then
        detail_str=" ($detail)"
    fi

    VIOLATIONS+=("${effective_severity}|${file}|${operation}|${table}${detail_str}|${risk}")
}

find_invalid_datetime_precision() {
    local local_file="$1"
    awk '
    BEGIN {}
    {
        remaining = $0
        while (match(remaining, /(type|columnDataType)[[:space:]]*=[[:space:]]*"[^"]*"/)) {
            attr = substr(remaining, RSTART, RLENGTH)
            value = attr
            sub(/^[^"]*"/, "", value)
            sub(/"$/, "", value)

            normalized = toupper(value)
            gsub(/[[:space:]]/, "", normalized)

            if (normalized ~ /^DATETIME(\([0-9]+\))?$/ && normalized != "DATETIME(6)") {
                print FNR "|" attr
            }

            remaining = substr(remaining, RSTART + RLENGTH)
        }
    }
    ' "$local_file"
}

find_invalid_datetime_precision_in_sql_blocks() {
    local local_file="$1"
    awk '
    BEGIN { in_sql = 0 }
    /<sql([[:space:]>]|$)/ { in_sql = 1 }
    in_sql {
        remaining = $0
        while (match(toupper(remaining), /(^|[^[:alnum:]_])DATETIME[[:space:]]*(\([[:space:]]*[0-9]+[[:space:]]*\))?([^[:alnum:]_]|$)/)) {
            token = substr(remaining, RSTART, RLENGTH)
            gsub(/^[^[:alnum:]_]+/, "", token)
            gsub(/[^[:alnum:]_)]+$/, "", token)
            normalized = toupper(token)
            gsub(/[[:space:]]/, "", normalized)

            if (normalized != "DATETIME(6)") {
                print FNR "|" token
            }

            remaining = substr(remaining, RSTART + RLENGTH)
        }
    }
    /<\/sql>/ { in_sql = 0 }
    ' "$local_file"
}

# Line numbers this PR added to a file, one per line. Empty output means "no
# diff available" (--files mode), and callers then scan the whole file.
added_lines_of() {
    local file="$1"
    [[ -z "$MERGE_BASE" ]] && return 0
    git -C "$REPO_ROOT" diff -U0 "$MERGE_BASE".."$HEAD_REF" -- "$file" 2>/dev/null \
        | awk '
        /^@@/ {
            # @@ -old,count +new,count @@ — $3 is the "+new,count" field.
            split($3, hunk, ",")
            start = substr(hunk[1], 2) + 0
            count = (hunk[2] == "" ? 1 : hunk[2] + 0)
            for (i = 0; i < count; i++) print start + i
        }' || true
}

# Index creation that would take an ACCESS EXCLUSIVE lock on PostgreSQL.
#
# CREATE INDEX blocks every reader and writer of the table until the index is
# built. On a large table in a live deployment that is an outage. PostgreSQL's
# CREATE INDEX CONCURRENTLY builds without the lock, but it cannot run inside a
# transaction block, so its changeSet must carry runInTransaction="false".
# Liquibase's <createIndex> element has no way to emit CONCURRENTLY, which makes
# it unusable for PostgreSQL; the MySQL form belongs in its own context="mysql"
# changeSet.
#
# Emits: <line>|<kind>|<table>|<detail>
# Kinds: createIndex | raw-sql | concurrent-in-transaction
find_unsafe_index_creation() {
    local local_file="$1"
    local added_file="$2"
    awk -v added_file="$added_file" '
    function lc_strip(s) { s = tolower(s); gsub(/[ \t\r\n]/, "", s); return s }

    # Value of attribute `name` within the already-collected tag text `t`.
    function attr(t, name,    v, p) {
        if (match(t, "[ \t]" name "[ \t]*=[ \t]*\"")) {
            v = substr(t, RSTART + RLENGTH)
            p = index(v, "\"")
            if (p > 0) return substr(v, 1, p - 1)
        }
        return ""
    }

    # Text of the <tagname ...> opening on line `start`, joined across line
    # breaks so attributes spread over several lines are still visible.
    function collect_tag(start, tagname,    i, s, p, t) {
        t = ""
        for (i = start; i <= n; i++) {
            s = lines[i]
            if (i == start) {
                p = index(s, "<" tagname)
                if (p == 0) return ""
                s = substr(s, p)
            }
            t = t " " s
            if (index(s, ">") > 0) break
        }
        p = index(t, ">")
        if (p > 0) t = substr(t, 1, p)
        return t
    }

    # Can a changeSet carrying these context/dbms attributes reach PostgreSQL?
    function targets_postgres(ctx, dbms,    c, d, i, count, toks, tok) {
        d = lc_strip(dbms)
        if (d != "") {
            if (substr(d, 1, 1) == "!") {
                if (index(d, "postgres") > 0) return 0
            } else {
                return (index(d, "postgres") > 0) ? 1 : 0
            }
        }
        c = lc_strip(ctx)
        if (c == "") return 1
        if (index(c, "postgres") > 0) return 1
        # Rule the changeSet out only when every token names another database.
        # Functional contexts (tenant_db, initial_switch, ...) do reach PostgreSQL.
        gsub(/[()]/, "", c)
        count = split(c, toks, /,|and|or/)
        for (i = 1; i <= count; i++) {
            tok = toks[i]
            if (tok == "") continue
            if (tok != "mysql" && tok != "mariadb" && tok != "!postgresql") return 1
        }
        return 0
    }

    # Table named by the ON clause of a CREATE INDEX statement. `rest` is the
    # upper-cased tail used for matching, `raw` the same tail in original case.
    function sql_table(rest, raw,    t) {
        if (!match(rest, /[ \t]ON[ \t]+/)) return "unknown"
        t = substr(raw, RSTART + RLENGTH)
        sub(/[ \t(;].*$/, "", t)
        gsub(/["`]/, "", t)
        return (t == "") ? "unknown" : tolower(t)
    }

    # Report only on what this PR touched: either the offending line itself or
    # the opening tag of its changeSet, so flipping an existing changeSet to a
    # PostgreSQL context is caught too. Pre-existing changesets stay silent.
    function touched(line_no) {
        if (!have_diff) return 1
        return ((line_no in added) || (cs_line in added))
    }

    BEGIN {
        have_diff = 0
        if (added_file != "") {
            while ((getline a < added_file) > 0) { added[a + 0] = 1; have_diff = 1 }
            close(added_file)
        }
    }

    { lines[NR] = $0 }

    END {
        n = NR
        in_cs = 0
        for (i = 1; i <= n; i++) {
            line = lines[i]

            if (!in_cs) {
                if (index(line, "<changeSet") > 0) {
                    tag = collect_tag(i, "changeSet")
                    cs_line = i
                    cs_id = attr(tag, "id")
                    cs_ctx = attr(tag, "context")
                    if (cs_ctx == "") cs_ctx = attr(tag, "contextFilter")
                    cs_pg = targets_postgres(cs_ctx, attr(tag, "dbms"))
                    cs_tx = lc_strip(attr(tag, "runInTransaction"))
                    in_cs = 1
                }
                continue
            }

            if (index(line, "</changeSet>") > 0) { in_cs = 0; continue }
            if (!cs_pg || !touched(i)) continue

            if (index(line, "<createIndex") > 0) {
                itag = collect_tag(i, "createIndex")
                tbl = attr(itag, "tableName")
                if (tbl == "") tbl = "unknown"
                print i "|createIndex|" tolower(tbl) "|changeSet id=" cs_id
            }

            # Raw SQL CREATE [UNIQUE] INDEX, possibly more than one per line.
            u = toupper(line)
            off = 0
            while (1) {
                seg = substr(u, off + 1)
                if (!match(seg, /CREATE[ \t]+(UNIQUE[ \t]+)?INDEX[ \t]/)) break
                start = RSTART; len = RLENGTH
                rest = substr(seg, start + len)
                raw = substr(line, off + start + len)
                tbl = sql_table(rest, raw)
                if (match(rest, /^CONCURRENTLY([ \t]|$)/)) {
                    if (cs_tx != "false")
                        print i "|concurrent-in-transaction|" tbl "|changeSet id=" cs_id
                } else {
                    print i "|raw-sql|" tbl "|changeSet id=" cs_id
                }
                off = off + start + len - 1
            }
        }
    }
    ' "$local_file"
}

# DDL whose run time grows with the number of rows, on a high-volume table.
#
# These operations read or rewrite every row of the table. On a tenant with
# hundreds of millions of rows they run for hours and hold locks meanwhile:
#   addForeignKeyConstraint  validates every row (PostgreSQL: ADD ... NOT VALID,
#                            then VALIDATE CONSTRAINT in a later changeSet)
#   addUniqueConstraint      builds a unique index under a write lock
#   addNotNullConstraint     scans every row
#   modifyDataType           rewrites the table on most type changes
#   addColumn + value*       Liquibase runs UPDATE <table> SET <column> on every row
#   addColumn + defaultValueComputed
#                            an expression default (for example a function
#                            call) can rewrite the table. NULL and literal
#                            constants are metadata-only on PostgreSQL 11+
#                            and MySQL 8, so they are not reported.
# Raw SQL ALTER TABLE statements with the same effect are reported too.
# Only lines that this PR touched are reported (see find_unsafe_index_creation).
#
# Emits: <line>|<kind>|<table>|<detail>
find_row_proportional_ddl() {
    local local_file="$1"
    local added_file="$2"
    local high_volume_file="$3"
    awk -v added_file="$added_file" -v hv_file="$high_volume_file" -v q="'" '
    function attr(t, name,    v, p) {
        if (match(t, "[ \t]" name "[ \t]*=[ \t]*\"")) {
            v = substr(t, RSTART + RLENGTH)
            p = index(v, "\"")
            if (p > 0) return substr(v, 1, p - 1)
        }
        return ""
    }

    function collect_tag(start, tagname,    i, s, p, t) {
        t = ""
        for (i = start; i <= n; i++) {
            s = lines[i]
            if (i == start) {
                p = index(s, "<" tagname)
                if (p == 0) return ""
                s = substr(s, p)
            }
            t = t " " s
            if (index(s, ">") > 0) break
        }
        p = index(t, ">")
        if (p > 0) t = substr(t, 1, p)
        return t
    }

    # Text from the <tagname opening on line `start` up to its end: "/>" of
    # the opening tag, or the closing </tagname>.
    function collect_block(start, tagname,    i, t, open_tag) {
        open_tag = collect_tag(start, tagname)
        if (open_tag ~ /\/>$/) return open_tag
        t = ""
        for (i = start; i <= n; i++) {
            t = t " " lines[i]
            if (index(lines[i], "</" tagname ">") > 0) break
        }
        return t
    }

    function touched(line_no) {
        if (!have_diff) return 1
        return ((line_no in added) || (cs_line in added))
    }

    # 1 if a defaultValueComputed value is NULL or a literal constant:
    # a number, TRUE, FALSE or a quoted string.
    function constant_default(v,    u) {
        u = toupper(v)
        gsub(/^[ \t]+|[ \t]+$/, "", u)
        if (u ~ /^(NULL|TRUE|FALSE)$/) return 1
        if (u ~ /^[+-]?[0-9]+(\.[0-9]+)?$/) return 1
        if (u ~ ("^" q "[^" q "]*" q "$")) return 1
        return 0
    }

    # 1 if a defaultValueComputed value in the block is not a constant.
    function computed_default(block,    rest, m) {
        rest = block
        while (match(rest, /[ \t]defaultValueComputed[ \t]*=[ \t]*"[^"]*"/)) {
            m = substr(rest, RSTART, RLENGTH)
            rest = substr(rest, RSTART + RLENGTH)
            sub(/^[^"]*"/, "", m)
            sub(/"$/, "", m)
            gsub(/&apos;/, q, m)
            if (!constant_default(m)) return 1
        }
        return 0
    }

    function report(line_no, kind, tbl) {
        tbl = tolower(tbl)
        gsub(/["`]/, "", tbl)
        if ((tbl in hv) && touched(line_no)) print line_no "|" kind "|" tbl "|changeSet id=" cs_id
    }

    BEGIN {
        have_diff = 0
        if (added_file != "") {
            while ((getline a < added_file) > 0) { added[a + 0] = 1; have_diff = 1 }
            close(added_file)
        }
        while ((getline h < hv_file) > 0) {
            gsub(/[ \t\r]/, "", h)
            if (h != "" && substr(h, 1, 1) != "#") hv[tolower(h)] = 1
        }
        close(hv_file)
    }

    { lines[NR] = $0 }

    END {
        n = NR
        in_cs = 0
        alter_tbl = ""
        for (i = 1; i <= n; i++) {
            line = lines[i]

            if (!in_cs) {
                if (index(line, "<changeSet") > 0) {
                    cs_line = i
                    cs_id = attr(collect_tag(i, "changeSet"), "id")
                    in_cs = 1
                    alter_tbl = ""
                }
                continue
            }
            if (index(line, "</changeSet>") > 0) { in_cs = 0; continue }

            if (index(line, "<addForeignKeyConstraint") > 0)
                report(i, "addForeignKeyConstraint", attr(collect_tag(i, "addForeignKeyConstraint"), "baseTableName"))
            if (index(line, "<addUniqueConstraint") > 0)
                report(i, "addUniqueConstraint", attr(collect_tag(i, "addUniqueConstraint"), "tableName"))
            if (index(line, "<addNotNullConstraint") > 0)
                report(i, "addNotNullConstraint", attr(collect_tag(i, "addNotNullConstraint"), "tableName"))
            if (index(line, "<modifyDataType") > 0)
                report(i, "modifyDataType", attr(collect_tag(i, "modifyDataType"), "tableName"))
            if (index(line, "<addColumn") > 0) {
                block = collect_block(i, "addColumn")
                tbl = attr(collect_tag(i, "addColumn"), "tableName")
                if (block ~ /[ \t]value(Numeric|Boolean|Date|Computed)?[ \t]*=/)
                    report(i, "addColumn-value", tbl)
                if (computed_default(block))
                    report(i, "addColumn-defaultValueComputed", tbl)
            }

            # Raw SQL: remember the table of the open ALTER TABLE statement.
            u = toupper(line)
            if (match(u, /ALTER[ \t]+TABLE[ \t]+(ONLY[ \t]+)?(IF[ \t]+EXISTS[ \t]+)?/)) {
                alter_tbl = substr(line, RSTART + RLENGTH)
                sub(/[ \t(;].*$/, "", alter_tbl)
                alter_line = i
            }
            if (alter_tbl != "") {
                if (u ~ /FOREIGN[ \t]+KEY/ && u !~ /NOT[ \t]+VALID/) report(i, "raw-SQL-foreign-key", alter_tbl)
                if (u ~ /ADD[ \t]+(CONSTRAINT[ \t]+[^ \t]+[ \t]+)?UNIQUE/) report(i, "raw-SQL-unique", alter_tbl)
                if (u ~ /SET[ \t]+NOT[ \t]+NULL/) report(i, "raw-SQL-not-null", alter_tbl)
                if (u ~ /(ALTER[ \t]+COLUMN[ \t]+[^ \t]+[ \t]+(SET[ \t]+DATA[ \t]+)?TYPE[ \t])|([ \t]MODIFY[ \t]+(COLUMN[ \t]+)?[^ \t]+[ \t])|([ \t]CHANGE[ \t]+(COLUMN[ \t]+)?[^ \t]+[ \t])/)
                    report(i, "raw-SQL-type-change", alter_tbl)
                if (index(line, ";") > 0 || index(line, "</sql>") > 0) alter_tbl = ""
            }
        }
    }
    ' "$local_file"
}

# ---- Scan each changed file ----
for file in "${CHANGED_FILES[@]}"; do
    local_file="$REPO_ROOT/$file"
    if [[ ! -f "$local_file" ]]; then
        echo "Warning: File not found (deleted?): $file"
        continue
    fi

    # Validate it's actually a Liquibase changelog
    if ! grep -q 'databaseChangeLog' "$local_file"; then
        continue
    fi

    echo "Scanning: $file"

    # Flatten multiline XML tags so attribute matching works across line breaks
    FLAT_CONTENT=$(flatten_xml_tags "$(cat "$local_file")")

    # ---- Check DATETIME precision ----
    # MySQL DATETIME defaults to precision 0. Use DATETIME(6) explicitly in
    # Liquibase changelogs to preserve microsecond precision.
    while IFS='|' read -r line match; do
        [[ -z "$line" ]] && continue
        add_violation "BLOCKING" "$file" "datetime-precision" "n/a" \
            "Use DATETIME(6) instead of DATETIME; MySQL DATETIME defaults to precision 0" \
            "line: $line, match: $match"
    done < <(find_invalid_datetime_precision "$local_file")

    while IFS='|' read -r line match; do
        [[ -z "$line" ]] && continue
        add_violation "BLOCKING" "$file" "raw-SQL-datetime-precision" "n/a" \
            "Use DATETIME(6) instead of DATETIME in raw SQL blocks; MySQL DATETIME defaults to precision 0" \
            "line: $line, match: $match"
    done < <(find_invalid_datetime_precision_in_sql_blocks "$local_file")

    # ---- Check simple dangerous operations ----
    for op_index in "${!OP_ELEMENTS[@]}"; do
        op="${OP_ELEMENTS[$op_index]}"
        op_severity="${OP_SEVERITIES[$op_index]}"
        op_risk="${OP_RISKS[$op_index]}"
        # Find all occurrences of <operation ... tableName="xxx" ...> or <operation ... tableName="xxx"/>
        while IFS= read -r table; do
            [[ -z "$table" ]] && continue

            # Try to get extra detail depending on operation type
            detail=""
            case "$op" in
                dropColumn)
                    # <dropColumn tableName="X" columnName="Y"/> or nested <column name="Y"/>
                    col=$(echo "$FLAT_CONTENT" | grep -oP "<dropColumn[^>]*tableName=\"${table}\"[^>]*columnName=\"\K[^\"]*" 2>/dev/null | head -1 || true)
                    if [[ -z "$col" ]]; then
                        col=$(echo "$FLAT_CONTENT" | grep -A5 "<dropColumn[^>]*tableName=\"${table}\"" 2>/dev/null | grep -oP '<column[^>]*name="\K[^"]+' | paste -sd',' || true)
                    fi
                    [[ -n "$col" ]] && detail="column: $col"
                    ;;
                renameColumn)
                    old=$(echo "$FLAT_CONTENT" | grep -oP "<renameColumn[^>]*tableName=\"${table}\"[^>]*oldColumnName=\"\K[^\"]*" 2>/dev/null | head -1 || true)
                    new=$(echo "$FLAT_CONTENT" | grep -oP "<renameColumn[^>]*tableName=\"${table}\"[^>]*newColumnName=\"\K[^\"]*" 2>/dev/null | head -1 || true)
                    [[ -n "$old" ]] && detail="$old -> $new"
                    ;;
                addNotNullConstraint)
                    col=$(echo "$FLAT_CONTENT" | grep -oP "<addNotNullConstraint[^>]*tableName=\"${table}\"[^>]*columnName=\"\K[^\"]*" 2>/dev/null | paste -sd',' || true)
                    [[ -n "$col" ]] && detail="column: $col"
                    ;;
                modifyDataType)
                    col=$(echo "$FLAT_CONTENT" | grep -oP "<modifyDataType[^>]*tableName=\"${table}\"[^>]*columnName=\"\K[^\"]*" 2>/dev/null | head -1 || true)
                    [[ -n "$col" ]] && detail="column: $col"
                    ;;
            esac

            add_violation "$op_severity" "$file" "$op" "$table" "$op_risk" "$detail"
        done < <(echo "$FLAT_CONTENT" | grep -oP "<${op}[^>]*tableName=\"\K[^\"]*" 2>/dev/null | sort -u || true)
    done

    # ---- Check addColumn with NOT NULL and no default ----
    # Strategy: find <addColumn tableName="X"> blocks, then check for nullable="false" without defaultValue
    while IFS= read -r table; do
        [[ -z "$table" ]] && continue
        # Extract the block from <addColumn tableName="X"> to next </addColumn> or />
        block=$(sed -n "/<addColumn[^>]*tableName=\"${table}\"/,/<\/addColumn>/p" "$local_file" 2>/dev/null || true)
        if [[ -z "$block" ]]; then
            continue
        fi
        # Check for nullable="false"
        if echo "$block" | grep -qi 'nullable="false"'; then
            # Check if any defaultValue variant is present
            if ! echo "$block" | grep -qiP 'defaultValue|defaultValueNumeric|defaultValueBoolean|defaultValueDate|defaultValueComputed|valueComputed'; then
                add_violation "HIGH" "$file" "addColumn+NOT_NULL" "$table" \
                    "Adding a NOT NULL column without default value breaks old code INSERTs"
            fi
        fi
    done < <(echo "$FLAT_CONTENT" | grep -oP '<addColumn[^>]*tableName="\K[^"]+' 2>/dev/null | sort -u || true)

    # ---- Check index creation concurrency (PostgreSQL) ----
    # A plain CREATE INDEX locks the table against all reads and writes for as
    # long as the build takes. Only lines this PR touched are reported, so the
    # many pre-existing <createIndex> changesets stay quiet unless edited.
    ADDED_LINES_FILE=""
    if [[ -z "$FILES_OVERRIDE" ]]; then
        ADDED_LINES_FILE="$(mktemp)"
        added_lines_of "$file" > "$ADDED_LINES_FILE"
    fi

    while IFS='|' read -r idx_line idx_kind idx_table idx_detail; do
        [[ -z "$idx_line" ]] && continue
        case "$idx_kind" in
            createIndex)
                add_violation "BLOCKING" "$file" "createIndex-not-concurrent" "$idx_table" \
                    "<createIndex> cannot emit CONCURRENTLY; on PostgreSQL it locks the table against reads and writes while the index builds" \
                    "line: $idx_line, $idx_detail"
                ;;
            raw-sql)
                add_violation "BLOCKING" "$file" "raw-SQL-index-not-concurrent" "$idx_table" \
                    "CREATE INDEX without CONCURRENTLY locks the table against reads and writes while the index builds" \
                    "line: $idx_line, $idx_detail"
                ;;
            concurrent-in-transaction)
                add_violation "BLOCKING" "$file" "index-concurrent-in-transaction" "n/a" \
                    "CREATE INDEX CONCURRENTLY cannot run inside a transaction block; the changeSet needs runInTransaction=\"false\"" \
                    "line: $idx_line, table: $idx_table, $idx_detail"
                ;;
        esac
    done < <(find_unsafe_index_creation "$local_file" "$ADDED_LINES_FILE")

    # ---- Check row-proportional DDL on high-volume tables ----
    if [[ -n "$HIGH_VOLUME_FILE" ]]; then
        while IFS='|' read -r rp_line rp_kind rp_table rp_detail; do
            [[ -z "$rp_line" ]] && continue
            case "$rp_kind" in
                addForeignKeyConstraint|raw-SQL-foreign-key)
                    rp_risk="Adding a foreign key reads every row of a high-volume table under a lock. On PostgreSQL add it NOT VALID, then VALIDATE CONSTRAINT in a later changeSet" ;;
                addUniqueConstraint|raw-SQL-unique)
                    rp_risk="Adding a unique constraint builds an index on a high-volume table and blocks writes. Create a unique index CONCURRENTLY first" ;;
                addNotNullConstraint|raw-SQL-not-null)
                    rp_risk="Adding NOT NULL scans every row of a high-volume table under an exclusive lock" ;;
                modifyDataType|raw-SQL-type-change)
                    rp_risk="Changing the data type can rewrite every row of a high-volume table under an exclusive lock" ;;
                addColumn-value)
                    rp_risk="A value on <addColumn> makes Liquibase UPDATE every row of a high-volume table in one transaction. Use a default value or a batched backfill" ;;
                addColumn-defaultValueComputed)
                    rp_risk="An expression default (for example a function call) can rewrite every row of a high-volume table. Use NULL or a constant default value" ;;
                *) rp_risk="Row-proportional DDL on a high-volume table" ;;
            esac
            add_violation "BLOCKING" "$file" "$rp_kind" "$rp_table" "$rp_risk" "line: $rp_line, $rp_detail"
        done < <(find_row_proportional_ddl "$local_file" "$ADDED_LINES_FILE" "$HIGH_VOLUME_FILE")
    fi

    if [[ -n "$ADDED_LINES_FILE" ]]; then
        rm -f "$ADDED_LINES_FILE"
    fi

    # ---- Check raw SQL blocks for dangerous DDL ----
    # Extract text between <sql> and </sql> tags
    sql_content=$(sed -n '/<sql>/,/<\/sql>/p' "$local_file" 2>/dev/null || true)
    if [[ -n "$sql_content" ]]; then
        while IFS= read -r sql_match; do
            [[ -z "$sql_match" ]] && continue
            sql_match="$(echo "$sql_match" | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
            # Try to extract table name from the SQL match (e.g., "DROP TABLE m_loan" -> "m_loan")
            sql_table=$(echo "$sql_match" | grep -ioP '(DROP\s+TABLE\s+|ALTER\s+TABLE\s+)\K\S+' | head -1 || true)
            sql_table="${sql_table//\`/}"  # strip backticks
            sql_table="${sql_table//\"/}"  # strip quotes
            sql_table="${sql_table//;/}"   # strip semicolons
            [[ -z "$sql_table" ]] && sql_table="unknown"
            add_violation "HIGH" "$file" "raw-SQL" "$sql_table" \
                "Raw SQL contains potentially dangerous DDL: $sql_match"
        done < <(echo "$sql_content" | grep -ioP '(DROP\s+(TABLE|COLUMN)\s+\S+|ALTER\s+TABLE\s+\S+\s+(RENAME|DROP)\s+\S+)' 2>/dev/null || true)
    fi
done

echo ""

# ---- Generate reports ----
TOTAL_VIOLATIONS=${#VIOLATIONS[@]}

if [[ $TOTAL_VIOLATIONS -eq 0 ]]; then
    echo "No Liquibase safety violations detected."
    if [[ -n "$OUTPUT_DIR" ]]; then
        cat > "$OUTPUT_DIR/report.md" << 'MDEOF'
## Liquibase DDL Safety Check - PASSED

No Liquibase safety violations detected in this PR's Liquibase migrations.
All migrations are safe for rolling deployments.
MDEOF
        echo '{"violations":[],"summary":{"total":0,"critical":0,"warnings":0}}' > "$OUTPUT_DIR/report.json"
    fi
    exit 0
fi

# Build markdown report
MD_REPORT=""
if [[ $BLOCKING_COUNT -gt 0 ]]; then
    MD_REPORT+="## Liquibase DDL Safety Check - BLOCKED"$'\n\n'
    MD_REPORT+="**${BLOCKING_COUNT} blocking violation(s) found**."$'\n'
    MD_REPORT+="These changes violate Liquibase migration safety rules and must be reviewed."$'\n\n'
else
    MD_REPORT+="## Liquibase DDL Safety Check - WARNINGS"$'\n\n'
    MD_REPORT+="**${WARNING_COUNT} warning(s) found** (non-blocking)."$'\n\n'
fi

MD_REPORT+="| Severity | File | Operation | Table | Risk |"$'\n'
MD_REPORT+="|----------|------|-----------|-------|------|"$'\n'

JSON_VIOLATIONS="["
first_json=true

for v in "${VIOLATIONS[@]}"; do
    IFS='|' read -r sev vfile op tbl risk <<< "$v"

    # Shorten file path for readability
    short_file="${vfile#fineract-provider/src/main/resources/}"
    short_file="${short_file#fineract-loan/src/main/resources/}"
    short_file="${short_file#fineract-investor/src/main/resources/}"
    short_file="${short_file#fineract-savings/src/main/resources/}"
    short_file="${short_file#fineract-progressive-loan/src/main/resources/}"

    MD_REPORT+="| $sev | \`$short_file\` | $op | \`$tbl\` | $risk |"$'\n'

    # JSON
    if [[ "$first_json" == "true" ]]; then
        first_json=false
    else
        JSON_VIOLATIONS+=","
    fi
    # Escape JSON-special characters
    json_risk="${risk//\\/\\\\}"
    json_risk="${json_risk//\"/\\\"}"
    json_risk="${json_risk//$'\n'/\\n}"
    json_risk="${json_risk//$'\t'/\\t}"
    json_tbl="${tbl//\\/\\\\}"
    json_tbl="${json_tbl//\"/\\\"}"
    JSON_VIOLATIONS+="{\"severity\":\"$sev\",\"file\":\"$vfile\",\"operation\":\"$op\",\"table\":\"$json_tbl\",\"risk\":\"$json_risk\"}"
done

JSON_VIOLATIONS+="]"

MD_REPORT+=$'\n'
MD_REPORT+="**Total: $TOTAL_VIOLATIONS violation(s) ($BLOCKING_COUNT blocking, $WARNING_COUNT warnings)**"$'\n\n'

if [[ $BLOCKING_COUNT -gt 0 ]]; then
    MD_REPORT+="### How to resolve"$'\n\n'
    MD_REPORT+="If this change is **intentional** and has been reviewed for rolling deployment safety:"$'\n'
    MD_REPORT+="- Add the \`ddl-safety-override\` label to this PR"$'\n\n'
    MD_REPORT+="For **safe migration patterns**, consider:"$'\n'
    MD_REPORT+="- **Instead of DROP COLUMN**: Mark as deprecated, remove in a future release after all instances are updated"$'\n'
    MD_REPORT+="- **Instead of RENAME COLUMN**: Add new column, backfill, update code, drop old column in a later release"$'\n'
    MD_REPORT+="- **Instead of ADD NOT NULL**: Add as nullable first, backfill defaults, add constraint in a later release"$'\n'
    MD_REPORT+="- **Instead of row-proportional DDL on a high-volume table**: add a foreign key \`NOT VALID\` and validate it later, create unique indexes \`CONCURRENTLY\`, use constant defaults, and backfill data in batches"$'\n'
    MD_REPORT+="- **Instead of DATETIME**: Use \`DATETIME(6)\` to preserve MySQL microsecond precision"$'\n'
    MD_REPORT+="- **Instead of \`<createIndex>\` / plain \`CREATE INDEX\`**: split the index into two changesets — \`context=\"postgresql\"\` with \`runInTransaction=\"false\"\` running \`CREATE INDEX CONCURRENTLY\` as raw \`<sql>\`, and \`context=\"mysql\"\` with the MySQL form"$'\n'
fi

# Print to console
echo "========================================"
echo "$MD_REPORT"
echo "========================================"

# Write to files
if [[ -n "$OUTPUT_DIR" ]]; then
    echo "$MD_REPORT" > "$OUTPUT_DIR/report.md"
    cat > "$OUTPUT_DIR/report.json" << JSONEOF
{"violations":$JSON_VIOLATIONS,"summary":{"total":$TOTAL_VIOLATIONS,"critical":$BLOCKING_COUNT,"warnings":$WARNING_COUNT}}
JSONEOF
    echo "Reports written to $OUTPUT_DIR/"
fi

# Exit code
if [[ $BLOCKING_COUNT -gt 0 ]]; then
    echo ""
    echo "FAILED: $BLOCKING_COUNT blocking violation(s)."
    exit 1
else
    echo ""
    echo "PASSED with $WARNING_COUNT warning(s) (non-blocking)."
    exit 0
fi
