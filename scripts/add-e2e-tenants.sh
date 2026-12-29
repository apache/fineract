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

# Adds tenants to a running Fineract stack on PostgreSQL, so that several E2E workers can share one server and one
# database server. Each new tenant gets a copy of the database of the default tenant, so run this before any test.
#
# Usage: add-e2e-tenants.sh <db container> <fineract container> <tenant>...

set -euo pipefail

if [ $# -lt 3 ]; then
  echo "Usage: $0 <db container> <fineract container> <tenant>..." >&2
  exit 2
fi
DB_CONTAINER=$1
FINERACT_CONTAINER=$2
shift 2

run_sql() {
  docker exec -i "$DB_CONTAINER" sh -c \
    'PGPASSWORD="$POSTGRES_PASSWORD" psql -v ON_ERROR_STOP=1 -q -U "$POSTGRES_USER" -d "$1"' sh "$1"
}

for tenant in "$@"; do
  if ! [[ "$tenant" =~ ^[a-z][a-z0-9_]{0,30}$ ]]; then
    echo "Error: invalid tenant name: $tenant" >&2
    exit 2
  fi
done

# A database can only be copied while nothing is connected to it, and the server reads its tenants at startup
docker stop "$FINERACT_CONTAINER" > /dev/null
for tenant in "$@"; do
  run_sql postgres <<SQL
CREATE DATABASE fineract_$tenant TEMPLATE fineract_default OWNER postgres;
SQL
  run_sql fineract_tenants <<SQL
CREATE TEMP TABLE new_connection AS SELECT * FROM tenant_server_connections WHERE id = 1;
UPDATE new_connection SET id = (SELECT MAX(id) + 1 FROM tenant_server_connections), schema_name = 'fineract_$tenant';
INSERT INTO tenant_server_connections SELECT * FROM new_connection;
INSERT INTO tenants (id, identifier, name, timezone_id, oltp_id, report_id)
  SELECT (SELECT MAX(id) + 1 FROM tenants), '$tenant', '$tenant', d.timezone_id, c.id, c.id
  FROM tenants d, new_connection c WHERE d.id = 1;
SQL
  echo "Added tenant $tenant"
done
docker start "$FINERACT_CONTAINER" > /dev/null
