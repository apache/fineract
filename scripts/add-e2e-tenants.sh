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

# Adds tenants to a Fineract stack on PostgreSQL, MariaDB or MySQL, so that several test workers can share one server and one
# database server. Each new tenant gets a copy of the database of the default tenant, so run this before any test.
#
# Usage: add-e2e-tenants.sh <db container> <fineract container> <tenant>...
# Use "-" for the Fineract container if the server is not started yet. Otherwise this restarts it.

set -euo pipefail

if [ $# -lt 3 ]; then
  echo "Usage: $0 <db container> <fineract container> <tenant>..." >&2
  exit 2
fi
DB_CONTAINER=$1
FINERACT_CONTAINER=$2
shift 2

in_db() {
  docker exec -i "$DB_CONTAINER" sh -c "$@"
}

if in_db 'command -v psql' > /dev/null; then
  run_sql() {
    in_db 'PGPASSWORD="$POSTGRES_PASSWORD" psql -v ON_ERROR_STOP=1 -q -U "$POSTGRES_USER" -d "$1"' sh "$1"
  }
  # A database can only be copied while nothing is connected to it
  copy_database() {
    run_sql postgres <<< "CREATE DATABASE $2 TEMPLATE $1 OWNER postgres;"
  }
else
  # The MariaDB image has the clients with other names than the MySQL image
  CLIENT=mysql
  DUMP=mysqldump
  if in_db 'command -v mariadb' > /dev/null; then CLIENT=mariadb DUMP=mariadb-dump; fi
  run_sql() {
    in_db 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" "$1" -uroot "$2"' sh "$CLIENT" "$1"
  }
  copy_database() {
    in_db 'set -e
      export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"
      "$1" -uroot -e "CREATE DATABASE $3"
      dump=$(mktemp)
      "$4" -uroot --single-transaction --routines --triggers "$2" > "$dump"
      { echo "SET foreign_key_checks=0, unique_checks=0;"; cat "$dump"; } | "$1" -uroot "$3"
      rm "$dump"' sh "$CLIENT" "$1" "$2" "$DUMP"
  }
fi

for tenant in "$@"; do
  if ! [[ "$tenant" =~ ^[a-z][a-z0-9_]{0,30}$ ]]; then
    echo "Error: invalid tenant name: $tenant" >&2
    exit 2
  fi
done

# Nothing may change a database while it is copied, and the server reads its tenants at startup
if [ "$FINERACT_CONTAINER" != "-" ]; then docker stop "$FINERACT_CONTAINER" > /dev/null; fi
for tenant in "$@"; do
  copy_database fineract_default "fineract_$tenant"
  run_sql fineract_tenants <<SQL
CREATE TEMPORARY TABLE new_connection AS SELECT * FROM tenant_server_connections WHERE id = 1;
UPDATE new_connection SET id = (SELECT MAX(id) + 1 FROM tenant_server_connections), schema_name = 'fineract_$tenant';
INSERT INTO tenant_server_connections SELECT * FROM new_connection;
INSERT INTO tenants (id, identifier, name, timezone_id, oltp_id, report_id)
  SELECT (SELECT MAX(id) + 1 FROM tenants), '$tenant', '$tenant', d.timezone_id, c.id, c.id
  FROM tenants d, new_connection c WHERE d.id = 1;
SQL
  echo "Added tenant $tenant"
done
if [ "$FINERACT_CONTAINER" != "-" ]; then docker start "$FINERACT_CONTAINER" > /dev/null; fi
