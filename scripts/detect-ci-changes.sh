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

# Prints which CI jobs a pull request needs, as key=value lines for GITHUB_OUTPUT.
#
# Usage: ./scripts/detect-ci-changes.sh BASE HEAD
#
# tests=false      only documentation or repository metadata changed
# database=false   no Liquibase changelog changed
# all_databases=false   no change can behave differently on MySQL or MariaDB than on PostgreSQL

set -euo pipefail

# Java code that makes SQL, directly or through JPA. A change to it can pass on PostgreSQL and fail on
# MySQL or MariaDB.
DATABASE_CODE='jakarta\.persistence|@Entity|@Table|@Column|@JoinColumn|@Embeddable|@MappedSuperclass|@NamedQuery'
# "JpaRepository<" and not "JpaRepository": many service classes have JpaRepository in their name.
DATABASE_CODE+='|EntityManager|CriteriaBuilder|CriteriaQuery|JpaRepository<|JpaSpecificationExecutor<'
DATABASE_CODE+='|org\.springframework\.data\.jpa|JdbcTemplate|java\.sql\.|querydsl|nativeQuery|createNativeQuery'
DATABASE_CODE+='|DatabaseSpecificSQL|DatabaseType|@Query|RowMapper'

BASE="$1"
HEAD="$2"

# A failure of git diff must stop the script. A process substitution hides the failure, and CI then
# skips the tests. Thus, a file holds the list.
files="$(mktemp)"
trap 'rm -f "$files"' EXIT
git diff --name-only --no-renames -z "$BASE" "$HEAD" > "$files"

tests=false
database=false
all_databases=false

# Reads the old version of the file too, because a change can remove the database code. A file that does
# not exist in one version gives no text for it. An error of grep stops the script, thus a failed check
# never skips the MySQL and MariaDB tests.
has_database_code() {
  local status=0
  { git show "$HEAD:$1" 2> /dev/null || true; git show "$BASE:$1" 2> /dev/null || true; } |
    grep -qE "$DATABASE_CODE" || status=$?
  if [ "$status" -gt 1 ]; then
    echo "grep failed with status $status for $1" >&2
    exit "$status"
  fi
  return "$status"
}

while IFS= read -r -d '' file; do
  case "$file" in
    */db/*.xml) database=true ;;
  esac
  case "$file" in
    */db/*.xml | *.sql | docker-compose-mysql*.yml | docker-compose-mariadb*.yml | config/docker/mysql/* | \
      config/docker/mariadb/* | config/docker/compose/mysql.yml | config/docker/compose/mariadb.yml | \
      config/docker/env/*mysql* | config/docker/env/*mariadb* | build.gradle | \
      buildSrc/src/main/groovy/org.apache.fineract.dependencies.gradle | scripts/detect-ci-changes.sh | \
      scripts/split-tests.sh | .github/workflows/full-build-ci.yml | .github/workflows/build-core.yml | \
      .github/workflows/build-mysql.yml | .github/workflows/build-mariadb.yml) all_databases=true ;;
    *.java) if has_database_code "$file"; then all_databases=true; fi ;;
  esac
  case "$file" in
    *.md | *.adoc | fineract-doc/* | .agents/* | .claude/* | .asf.yaml | .mailmap | .all-contributorsrc | renovate.json | \
      .github/dependabot.yml | .github/ISSUE_TEMPLATE/* | .github/workflows/cleanup-artifacts.yml | \
      .github/workflows/pr-title-check.yml | .github/workflows/stale.yml | .github/workflows/verify-commits.yml | \
      .github/workflows/verify-liquibase-changelog-registration.yml | .github/workflows/zizmor.yml) ;;
    *) tests=true ;;
  esac
done < "$files"

echo "tests=$tests"
echo "database=$database"
echo "all_databases=$all_databases"
