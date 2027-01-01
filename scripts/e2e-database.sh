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

# Saves and restores the databases of the PostgreSQL E2E stack, so that the migrations and the test data
# initialization run one time and not for every shard.
#
# Usage: e2e-database.sh dump|restore <directory>
#   dump     Stops the server and writes the databases to the directory.
#   restore  Loads the databases into a new database container. Start only the "db" service before.
#
# COMPOSE_FILE selects the stack, as for docker compose.

set -euo pipefail

if [ $# -ne 2 ]; then
  echo "Usage: $0 dump|restore <directory>" >&2
  exit 2
fi
MODE=$1
DUMP_DIR=$2
DATABASES=(fineract_tenants fineract_default)

in_db() {
  docker compose exec -T db sh -c "export PGPASSWORD=\"\$POSTGRES_PASSWORD\"; $1"
}

case "$MODE" in
  dump)
    products=$(in_db 'psql -U "$POSTGRES_USER" -d fineract_default -Atc "SELECT COUNT(*) FROM m_product_loan"' < /dev/null)
    if [ "$products" -eq 0 ]; then
      echo "Error: the test data is missing, there are no loan products" >&2
      exit 1
    fi
    docker compose stop fineract
    mkdir -p "$DUMP_DIR"
    for database in "${DATABASES[@]}"; do
      in_db "pg_dump -U \"\$POSTGRES_USER\" -Fc $database" < /dev/null > "$DUMP_DIR/$database.dump"
    done
    echo "Saved the databases with $products loan products"
    ;;
  restore)
    # The server of the init scripts does not listen on TCP, thus this waits until those scripts are done
    timeout 120 bash -c 'until docker compose exec -T db pg_isready -q -h 127.0.0.1 < /dev/null; do sleep 1; done'
    for database in "${DATABASES[@]}"; do
      in_db "pg_restore -U \"\$POSTGRES_USER\" --exit-on-error -d $database" < "$DUMP_DIR/$database.dump"
    done
    echo "Restored ${DATABASES[*]}"
    ;;
  *)
    echo "Error: unknown mode: $MODE" >&2
    exit 2
    ;;
esac
