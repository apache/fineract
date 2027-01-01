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

set -euo pipefail

version=$(python3 scripts/check-release-markers.py --print-version)
if [[ -z "$version" ]]; then
    echo "No release markers yet. Skipping database check."
    exit 0
fi

# An upgrade can append migrations after a marker already present in the base.
# Fresh installs and upgrades introducing a new marker must end with that marker.
order_check=""
if [[ "$version" != "${BASE_MARKER:-}" ]]; then
    order_check="AND orderexecuted = (SELECT MAX(orderexecuted) FROM DATABASECHANGELOG)"
fi

query() {
    # The upgrade job uses a PostgreSQL service container instead of Compose.
    local engine runner
    if [[ -n "${POSTGRES_CONTAINER:-}" ]]; then
        engine=postgresql
        runner=(docker exec -i "$POSTGRES_CONTAINER")
    else
        engine=$ORG_GRADLE_PROJECT_testDatabaseEngine
        runner=(docker compose -f "$COMPOSE_FILE" exec -T db)
    fi
    case "$engine" in
        postgresql)
            "${runner[@]}" sh -c 'PGPASSWORD="$POSTGRES_PASSWORD" psql -XAt -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$1"' sh "$1" ;;
        mysql|mariadb)
            "${runner[@]}" sh -c '"$1" -N -B -uroot -p"$MYSQL_ROOT_PASSWORD" "$2"' sh "$engine" "$1" ;;
        *) echo "Unknown database engine" >&2; return 1 ;;
    esac
}

for database in fineract_tenants fineract_default; do
    directory=tenant
    if [[ "$database" == fineract_tenants ]]; then
        directory=tenant-store
    fi
    result=$(query "$database" <<SQL
SELECT COUNT(*) FROM DATABASECHANGELOG
WHERE id = 'release-$version' AND author = 'fineract'
  AND filename = 'db/changelog/$directory/release-markers.xml'
  AND tag = '$version'
  $order_check
  AND (SELECT COUNT(*) FROM DATABASECHANGELOG WHERE id = 'release-$version') = 1;
SQL
)
    if [[ "$result" != 1 ]]; then
        echo "::error::$database must contain exactly one valid release-$version marker${order_check:+ in last position}"
        exit 1
    fi
done
