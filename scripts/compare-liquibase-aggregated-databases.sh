#!/usr/bin/env bash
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
# Compares two databases of the same kind (tenant or tenant store) in one database container:
#   A: built through the standalone changelogs of a release (db.changelog-master.xml),
#   B: installed from the generated changelogs and retained indexes (installAggregatedChangelogs).
# Used by .github/workflows/verify-liquibase-aggregated-diff.yml.
#
# Schema: tables and columns (type, nullability, default), indexes and constraints by name, foreign keys with their
# rules, check constraints, row counts, and the sequence positions (PostgreSQL) or AUTO_INCREMENT values (MySQL,
# MariaDB). Data: every row of every table, sorted. Liquibase's own tables are left out, and so are the columns whose
# values differ on every install: the install time (job.create_time, m_appuser.last_time_password_updated) and the
# encrypted tenant passwords (new IV and salt each time).
#
# Any difference fails the check, except the lines listed in the known differences file for this engine and database.
#
# Usage: compare-liquibase-aggregated-databases.sh <postgresql|mysql|mariadb> <container> <tenant|tenant-store>
#            <database A> <database B> <output dir> [known differences file]
# The client inside the container is used (docker exec). DB_USER and DB_PASSWORD are read from the environment
# (default root / postgres on PostgreSQL, root / mysql on MySQL and MariaDB).

set -euo pipefail

if [[ $# -lt 6 || $# -gt 7 ]]; then
  sed -n '/^# Usage:/,/^# (default/p' "$0" | sed 's/^# \{0,1\}//' >&2
  exit 2
fi

ENGINE=$1
CONTAINER=$2
DATABASE_KIND=$3
DB_A=$4
DB_B=$5
OUT=$6
KNOWN=${7:-}

case "$ENGINE" in
  postgresql) DB_USER=${DB_USER:-root}; DB_PASSWORD=${DB_PASSWORD:-postgres} ;;
  mysql|mariadb) DB_USER=${DB_USER:-root}; DB_PASSWORD=${DB_PASSWORD:-mysql} ;;
  *) echo "Unknown engine: $ENGINE (postgresql, mysql or mariadb)" >&2; exit 2 ;;
esac
case "$DATABASE_KIND" in
  tenant|tenant-store) ;;
  *) echo "Unknown database kind: $DATABASE_KIND (tenant or tenant-store)" >&2; exit 2 ;;
esac

# Columns left out of the data compare: table<TAB>column
MASKED_COLUMNS="('job','create_time'),('m_appuser','last_time_password_updated'),('tenant_server_connections','schema_password'),('tenant_server_connections','master_password_hash')"

# Runs one query, prints the rows tab separated, one per line.
query() {
  local db=$1 sql=$2
  case "$ENGINE" in
    postgresql) docker exec -e PGPASSWORD="$DB_PASSWORD" "$CONTAINER" psql -X -q -v ON_ERROR_STOP=1 -U "$DB_USER" -At -F $'\t' -d "$db" -c "$sql" ;;
    mysql) docker exec -e MYSQL_PWD="$DB_PASSWORD" "$CONTAINER" mysql -u"$DB_USER" -N --batch "$db" -e "$sql" ;;
    mariadb) docker exec -e MYSQL_PWD="$DB_PASSWORD" "$CONTAINER" mariadb -u"$DB_USER" -N --batch "$db" -e "$sql" ;;
  esac
}

schema_postgresql() {
  local db=$1
  query "$db" "SELECT 'table', tablename FROM pg_tables WHERE schemaname = current_schema() AND tablename NOT LIKE 'databasechangelog%' ORDER BY 2"
  # The column order, not ordinal_position: PostgreSQL keeps the positions of dropped columns.
  query "$db" "SELECT 'column', table_name, column_name, row_number() OVER (PARTITION BY table_name ORDER BY ordinal_position), data_type, coalesce(character_maximum_length::text, ''),
      coalesce(numeric_precision::text, ''), coalesce(numeric_scale::text, ''), coalesce(datetime_precision::text, ''), is_nullable,
      coalesce(column_default, '<none>'), is_identity
    FROM information_schema.columns WHERE table_schema = current_schema() AND table_name NOT LIKE 'databasechangelog%' ORDER BY 2, 4"
  query "$db" "SELECT 'index', tablename, indexname, indexdef FROM pg_indexes
    WHERE schemaname = current_schema() AND tablename NOT LIKE 'databasechangelog%' ORDER BY 2, 3"
  # NOT NULL constraints (contype n, PostgreSQL 18) are left out: nullability is in the column list, and their names
  # come from the column and table name at creation and stay when a column or table is renamed, so they differ.
  query "$db" "SELECT 'constraint', t.relname, c.conname, c.contype, pg_get_constraintdef(c.oid) FROM pg_constraint c
    JOIN pg_class t ON t.oid = c.conrelid WHERE c.connamespace = current_schema()::regnamespace AND c.contype <> 'n'
    AND t.relname NOT LIKE 'databasechangelog%' ORDER BY 2, 3"
  # The state is read from the sequence itself: pg_sequences.last_value is null when is_called is false.
  query "$db" "SELECT 'sequence', s.sequencename, coalesce(t.relname, ''), coalesce(a.attname, ''),
      (xpath('/row/last_value/text()', v.state))[1]::text, (xpath('/row/is_called/text()', v.state))[1]::text
    FROM pg_sequences s
    CROSS JOIN LATERAL (SELECT query_to_xml(format('SELECT last_value, is_called FROM %I.%I', s.schemaname, s.sequencename), false, true, '') AS state) v
    JOIN pg_class c ON c.relname = s.sequencename AND c.relkind = 'S' AND c.relnamespace = to_regnamespace(s.schemaname)
    LEFT JOIN pg_depend d ON d.objid = c.oid AND d.classid = 'pg_class'::regclass AND d.refclassid = 'pg_class'::regclass AND d.deptype IN ('a', 'i')
    LEFT JOIN pg_class t ON t.oid = d.refobjid
    LEFT JOIN pg_attribute a ON a.attrelid = t.oid AND a.attnum = d.refobjsubid
    WHERE s.schemaname = current_schema() ORDER BY 3, 4, 2"
  query "$db" "SELECT 'rows', tablename FROM pg_tables WHERE schemaname = current_schema() AND tablename NOT LIKE 'databasechangelog%' ORDER BY 2" |
    while IFS=$'\t' read -r _ table; do
      count=$(query "$db" "SELECT count(*) FROM \"$table\"")
      printf 'rows\t%s\t%s\n' "$table" "$count"
    done
}

schema_mysql() {
  local db=$1
  # The row counts come first: they open every table, and MySQL reports no AUTO_INCREMENT for a table it has not
  # opened since the server started.
  query "$db" "SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE'
      AND table_name NOT LIKE 'DATABASECHANGELOG%' ORDER BY 1" |
    while read -r table; do
      count=$(query "$db" "SELECT count(*) FROM \`$table\`")
      printf 'rows\t%s\t%s\n' "$table" "$count"
    done
  # MySQL caches AUTO_INCREMENT in information_schema for a day unless told otherwise; MariaDB has no such cache.
  local fresh_stats=""
  [[ "$ENGINE" == mysql ]] && fresh_stats="SET SESSION information_schema_stats_expiry = 0; "
  query "$db" "${fresh_stats}SELECT 'table', table_name, engine, table_collation, coalesce(auto_increment, '') FROM information_schema.tables
    WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE' AND table_name NOT LIKE 'DATABASECHANGELOG%' ORDER BY 2"
  query "$db" "SELECT 'column', table_name, column_name, ordinal_position, column_type, is_nullable, coalesce(column_default, '<none>'), extra,
      coalesce(character_set_name, ''), coalesce(collation_name, '')
    FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name NOT LIKE 'DATABASECHANGELOG%' ORDER BY 2, 4"
  query "$db" "SELECT 'index', table_name, index_name, non_unique, group_concat(concat(column_name, ' ', coalesce(collation, ''), ' ', coalesce(sub_part, ''))
      ORDER BY seq_in_index SEPARATOR ', ')
    FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name NOT LIKE 'DATABASECHANGELOG%'
    GROUP BY table_name, index_name, non_unique ORDER BY 2, 3"
  query "$db" "SELECT 'constraint', table_name, constraint_name, constraint_type FROM information_schema.table_constraints
    WHERE table_schema = DATABASE() AND table_name NOT LIKE 'DATABASECHANGELOG%' ORDER BY 2, 3"
  # A foreign key without a rule is NO ACTION on MySQL and RESTRICT on MariaDB, and InnoDB treats both the same.
  query "$db" "SELECT 'foreign key', r.table_name, r.constraint_name, r.referenced_table_name,
      group_concat(concat(k.column_name, ' -> ', k.referenced_column_name) ORDER BY k.ordinal_position SEPARATOR ', '),
      replace(r.update_rule, 'RESTRICT', 'NO ACTION'), replace(r.delete_rule, 'RESTRICT', 'NO ACTION')
    FROM information_schema.referential_constraints r
    JOIN information_schema.key_column_usage k ON k.constraint_schema = r.constraint_schema AND k.table_name = r.table_name
      AND k.constraint_name = r.constraint_name
    WHERE r.constraint_schema = DATABASE()
    GROUP BY r.table_name, r.constraint_name, r.referenced_table_name, r.update_rule, r.delete_rule ORDER BY 2, 3"
  query "$db" "SELECT 'check', t.table_name, t.constraint_name, c.check_clause FROM information_schema.table_constraints t
    JOIN information_schema.check_constraints c ON c.constraint_schema = t.constraint_schema AND c.constraint_name = t.constraint_name
    WHERE t.constraint_schema = DATABASE() AND t.constraint_type = 'CHECK' ORDER BY 2, 3"
  query "$db" "SELECT 'database', @@character_set_database, @@collation_database"
}

data_postgresql() {
  local db=$1
  query "$db" "SELECT table_name, string_agg(quote_ident(column_name), ',' ORDER BY ordinal_position) FROM information_schema.columns
      WHERE table_schema = current_schema() AND table_name NOT LIKE 'databasechangelog%' AND (table_name, column_name) NOT IN ($MASKED_COLUMNS)
      GROUP BY 1 ORDER BY 1" |
    while IFS=$'\t' read -r table columns; do
      query "$db" "SELECT x::text FROM (SELECT $columns FROM \"$table\") x" | LC_ALL=C sort | sed "s/^/$table\t/"
    done
}

data_mysql() {
  local db=$1
  query "$db" "SET SESSION group_concat_max_len = 1000000; SELECT table_name, group_concat(concat('\`', column_name, '\`') ORDER BY ordinal_position)
      FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name NOT LIKE 'DATABASECHANGELOG%'
      AND (table_name, column_name) NOT IN ($MASKED_COLUMNS) GROUP BY 1 ORDER BY 1" |
    while IFS=$'\t' read -r table columns; do
      query "$db" "SELECT $columns FROM \`$table\`" | LC_ALL=C sort | sed "s/^/$table\t/"
    done
}

# Tabs become " | " so the dumps, the diff and the known differences file are easy to read.
readable() {
  sed $'s/\t/ | /g'
}

dump() {
  local kind=$1 db=$2
  case "$kind:$ENGINE" in
    schema:postgresql) schema_postgresql "$db" ;;
    schema:*) schema_mysql "$db" ;;
    data:postgresql) data_postgresql "$db" ;;
    data:*) data_mysql "$db" ;;
  esac | readable
}

mkdir -p "$OUT"
status=0
for kind in schema data; do
  dump "$kind" "$DB_A" > "$OUT/$DATABASE_KIND-$kind-a.txt"
  dump "$kind" "$DB_B" > "$OUT/$DATABASE_KIND-$kind-b.txt"
  if ! grep -q '^table | ' "$OUT/$DATABASE_KIND-schema-a.txt" || ! grep -q '^table | ' "$OUT/$DATABASE_KIND-schema-b.txt"; then
    echo "::error::$ENGINE $DATABASE_KIND: database A ($DB_A) or B ($DB_B) has no tables"
    status=1
    continue
  fi
  # Only the changed lines, "< " for A (release changelogs), "> " for B (aggregated changelogs).
  diff --old-line-format='< %L' --new-line-format='> %L' --unchanged-line-format='' \
    "$OUT/$DATABASE_KIND-$kind-a.txt" "$OUT/$DATABASE_KIND-$kind-b.txt" > "$OUT/$DATABASE_KIND-$kind-diff.txt" || [[ $? == 1 ]]
  # Known differences: "<engine> <database> <schema|data> <diff line>", engine * for all.
  : > "$OUT/$DATABASE_KIND-$kind-known.txt"
  if [[ -n "$KNOWN" ]]; then
    awk -v engine="$ENGINE" -v database="$DATABASE_KIND" -v kind="$kind" '
      /^#/ || NF == 0 { next }
      ($1 == engine || $1 == "*") && $2 == database && $3 == kind { sub(/^[^ ]+ [^ ]+ [^ ]+ /, ""); print }' "$KNOWN" > "$OUT/$DATABASE_KIND-$kind-known.txt"
  fi
  grep -vxF -f "$OUT/$DATABASE_KIND-$kind-known.txt" "$OUT/$DATABASE_KIND-$kind-diff.txt" > "$OUT/$DATABASE_KIND-$kind-unexpected.txt" || [[ $? == 1 ]]
  lines=$(wc -l < "$OUT/$DATABASE_KIND-$kind-a.txt")
  differences=$(wc -l < "$OUT/$DATABASE_KIND-$kind-diff.txt")
  unexpected=$(wc -l < "$OUT/$DATABASE_KIND-$kind-unexpected.txt")
  echo "$ENGINE $DATABASE_KIND $kind: $lines lines, $differences different, $((differences - unexpected)) of them known"
  if [[ "$unexpected" -gt 0 ]]; then
    echo "::error::$ENGINE $DATABASE_KIND $kind: $unexpected unexpected differences between the release changelogs (<) and the aggregated changelogs (>)"
    head -n 50 "$OUT/$DATABASE_KIND-$kind-unexpected.txt"
    status=1
  fi
  # A known difference that no longer shows up should be removed from the list.
  grep -vxF -f "$OUT/$DATABASE_KIND-$kind-diff.txt" "$OUT/$DATABASE_KIND-$kind-known.txt" | sed "s/^/::warning::$ENGINE $DATABASE_KIND $kind: known difference not seen: /" || true
done
exit $status
