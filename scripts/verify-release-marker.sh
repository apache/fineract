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

root=fineract-provider/src/main/resources/db/changelog
if [[ ! -f "$root/tenant/release-markers.xml" && ! -f "$root/tenant-store/release-markers.xml" ]]; then
    echo "No release markers yet. Skipping database check."
    exit 0
fi

# Both databases must end at the same release.
version=$(python3 - "$root/tenant/release-markers.xml" <<'PYTHON'
import sys
import xml.etree.ElementTree as ET

print(ET.parse(sys.argv[1]).findall("{*}changeSet")[-1].find("{*}tagDatabase").attrib["tag"])
PYTHON
)
if [[ ! "$version" =~ ^[0-9]+[.][0-9]+[.][0-9]+$ ]]; then
    echo "::error::Expected a numeric release version"
    exit 1
fi

query() {
    local compose=(docker compose -f "$COMPOSE_FILE" exec -T db)
    case "$ORG_GRADLE_PROJECT_testDatabaseEngine" in
        postgresql)
            "${compose[@]}" sh -c 'PGPASSWORD="$POSTGRES_PASSWORD" psql -XAt -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$1"' sh "$1" ;;
        mysql|mariadb)
            "${compose[@]}" sh -c '"$1" -N -B -uroot -p"$MYSQL_ROOT_PASSWORD" "$2"' sh "$ORG_GRADLE_PROJECT_testDatabaseEngine" "$1" ;;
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
  AND orderexecuted = (SELECT MAX(orderexecuted) FROM DATABASECHANGELOG)
  AND (SELECT COUNT(*) FROM DATABASECHANGELOG WHERE id = 'release-$version') = 1;
SQL
)
    if [[ "$result" != 1 ]]; then
        echo "::error::$database must end with exactly one release-$version marker"
        exit 1
    fi
done
