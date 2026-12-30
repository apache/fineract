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

set -euo pipefail

BASE="$1"
HEAD="$2"

# A failure of git diff must stop the script. A process substitution hides the failure, and CI then
# skips the tests. Thus, a file holds the list.
files="$(mktemp)"
trap 'rm -f "$files"' EXIT
git diff --name-only --no-renames -z "$BASE" "$HEAD" > "$files"

tests=false
database=false

while IFS= read -r -d '' file; do
  case "$file" in
    */db/*.xml) database=true ;;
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
