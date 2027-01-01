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

# Usage: ./scripts/check-dependency-licenses.sh [--base-ref <ref>] [--explain-base-ref <ref>] [--check-jar] [--help]
set -e

BASE_REF=""
EXPLAIN_BASE_REF=""
CHECK_JAR=""
CLEANUP_WORKTREE=""
FAILED=0
RELEASE_PROJECT=":fineract-provider"
RELEASE_MODULE_DIR="fineract-provider"
SBOM_FILE="build/reports/cyclonedx/bom.json"
ARTIFACT_TASKS=("$RELEASE_PROJECT:bootJar" cyclonedxBom)

show_help() {
    cat << 'EOF'
Usage: ./scripts/check-dependency-licenses.sh [OPTIONS]

Options:
  --base-ref <ref>   Base ref to compare against: a branch, tag or commit SHA
                     (e.g. origin/develop). If specified, the script only gates
                     on new/changed violations. If not specified, the script
                     gates on all violations.
  --explain-base-ref <ref>
                     Gate on all violations. If there are any, also check this
                     base ref and list which violations are new.
  --check-jar        Also build the Fineract bootJar and the CycloneDX SBOM of
                     the release, and fail if a library in them has no license
                     that the ASF allows in a binary release. Unlike
                     --base-ref, this check is absolute: it does not diff
                     against a base branch, since a Category X dependency in
                     the release artifact is never acceptable regardless of
                     when it was introduced.
  --help             Show this help
EOF
}

while [[ $# -gt 0 ]]; do
    case $1 in
        --base-ref)
            if [ $# -lt 2 ]; then echo "--base-ref requires a <ref> argument" >&2; show_help; exit 1; fi
            BASE_REF="$2"; shift 2 ;;
        --explain-base-ref)
            if [ $# -lt 2 ]; then echo "--explain-base-ref requires a <ref> argument" >&2; show_help; exit 1; fi
            EXPLAIN_BASE_REF="$2"; shift 2 ;;
        --check-jar) CHECK_JAR="1"; shift ;;
        --help) show_help; exit 0 ;;
        *) echo "Unknown option: $1"; show_help; exit 1 ;;
    esac
done

# Ensure we run from repository root
cd "$(git rev-parse --show-toplevel)"

# Fail loudly on a base ref that does not resolve to a commit, rather than
# silently degrading to a full (non-diffed) check.
for ref in "$BASE_REF" "$EXPLAIN_BASE_REF"; do
    if [ -n "$ref" ] && ! git rev-parse --verify --quiet "$ref^{commit}" > /dev/null; then
        echo "'$ref' does not resolve to a commit in this repository." >&2
        echo "Pass a branch, tag or commit SHA that exists locally (fetch it first if needed)." >&2
        exit 1
    fi
done

# Temporary directories and files
export ALLOWED_LICENSES_FILE="$(pwd)/build/allowed-licenses.json"
export LICENSE_CHECK_INIT_SCRIPT="$(pwd)/build/license-check-init.gradle"
mkdir -p build

cleanup() {
    echo "Cleaning up temporary files and worktrees..."
    rm -f "$ALLOWED_LICENSES_FILE" "$LICENSE_CHECK_INIT_SCRIPT"
    if [ -z "$GITHUB_ACTIONS" ]; then
        rm -f head-violations.json base-violations.json new-violations.json
        rm -f bundled-violations.tsv
    fi
    if [ -n "$CLEANUP_WORKTREE" ] && [ -d "$CLEANUP_WORKTREE" ]; then
        git worktree remove "$CLEANUP_WORKTREE" --force || true
    fi
}
trap cleanup EXIT

# Tells the workflow the result of one check, so that each check can have a step of its own
set_result() {
    if [ -n "$GITHUB_OUTPUT" ]; then echo "$1=$2" >> "$GITHUB_OUTPUT"; fi
}

# Checks the base ref in a worktree and writes the violations that it does not have to new-violations.json
compare_with_base() {
    WORKTREE_PATH="../fineract-pr-base"
    CLEANUP_WORKTREE="$WORKTREE_PATH"
    git worktree add "$WORKTREE_PATH" "$1"

    echo "Checking licenses on base branch..."
    (cd "$WORKTREE_PATH" && ./gradlew checkLicense --init-script "$LICENSE_CHECK_INIT_SCRIPT" --continue -x aggregateLicenseReport) || true

    find "$WORKTREE_PATH" -path '*/build/reports/dependency-license/dependencies-without-allowed-license.json' -exec cat {} \; \
      | jq -s '[.[].dependenciesWithoutAllowedLicenses[]?] | unique_by(.moduleName + "::" + .moduleLicense)' \
      > base-violations.json

    jq -n --slurpfile head head-violations.json --slurpfile base base-violations.json '
      ($base[0] | map(.moduleName + "::" + .moduleLicense)) as $baseKeys
      | $head[0] | map(select((.moduleName + "::" + .moduleLicense) as $k | ($baseKeys | index($k)) == null))
    ' > new-violations.json
}

# 1. Write the allowed licenses configuration
cat > "$ALLOWED_LICENSES_FILE" <<'EOF'
{
  "allowedLicenses": [
    { "moduleLicense": "Apache-2.0" },
    { "moduleLicense": "Apache License, Version 2.0" },
    { "moduleLicense": "Apache License, version 2.0" },
    { "moduleLicense": "The Apache License, Version 2.0" },
    { "moduleLicense": "The Apache Software License, Version 2.0" },
    { "moduleLicense": "Apache Software License, version 2.0" },
    { "moduleLicense": "Apache License 2.0" },
    { "moduleLicense": "Apache License Version 2.0" },
    { "moduleLicense": "Apache 2.0" },
    { "moduleLicense": "Apache 2" },
    { "moduleLicense": "MIT" },
    { "moduleLicense": "MIT License" },
    { "moduleLicense": "The MIT License" },
    { "moduleLicense": "The MIT License (MIT)" },
    { "moduleLicense": "MIT-0" },
    { "moduleLicense": "BSD" },
    { "moduleLicense": "BSD 3" },
    { "moduleLicense": "BSD License" },
    { "moduleLicense": "BSD-2-Clause" },
    { "moduleLicense": "BSD-3-Clause" },
    { "moduleLicense": "BSD License 3" },
    { "moduleLicense": "BSD 2-Clause License" },
    { "moduleLicense": "BSD 3-clause New License" },
    { "moduleLicense": "BSD 3-clause License w/nuclear disclaimer" },
    { "moduleLicense": "The BSD 3-Clause License (BSD3)" },
    { "moduleLicense": "The (New) BSD License" },
    { "moduleLicense": "Eclipse Public License - v 1.0" },
    { "moduleLicense": "Eclipse Public License - v 2.0" },
    { "moduleLicense": "Eclipse Public License v. 2.0" },
    { "moduleLicense": "Eclipse Public License v2.0" },
    { "moduleLicense": "Eclipse Public License 1.0" },
    { "moduleLicense": "EPL 2.0" },
    { "moduleLicense": "EPL-2.0" },
    { "moduleLicense": "Eclipse Distribution License - v 1.0" },
    { "moduleLicense": "EDL 1.0" },
    { "moduleLicense": "Common Development and Distribution License" },
    { "moduleLicense": "CDDL/GPLv2+CE" },
    { "moduleLicense": "Bouncy Castle Licence" },
    { "moduleLicense": "Public Domain" },
    { "moduleLicense": "Public Domain, per Creative Commons CC0" },
    { "moduleLicense": "Unicode-3.0" },
    { "moduleLicense": "ISC" },
    { "moduleLicense": "LGPL 2.1" },
    { "moduleLicense": "LGPL-2.1-only" },
    { "moduleLicense": "LGPL-2.1-or-later" },
    { "moduleLicense": "LGPL-3.0-only" },
    { "moduleLicense": "LGPL-3.0-or-later" },
    { "moduleLicense": "GNU Lesser General Public License (LGPL), Version 2.1" },
    { "moduleLicense": "The GNU Lesser General Public License, Version 2.1" },
    { "moduleLicense": "GNU Library General Public License v2.1 or later" },
    { "moduleLicense": "Lesser General Public License, version 3 or greater" },
    { "moduleLicense": "GNU General Public License, version 2 with the GNU Classpath Exception" },
    { "moduleLicense": "GNU General Public License (GPL), version 2, with the Classpath exception" },
    { "moduleLicense": "GPL2 w/ CPE" },
    { "moduleLicense": "GNU LESSER GENERAL PUBLIC LICENSE, Version 2.1" },
    { "moduleLicense": "MPL 1.1" },
    { "moduleLicense": "Mozilla Public License Version 1.1" },
    { "moduleLicense": "Mozilla Public License Version 2.0" },
    { "moduleLicense": "Mozilla Public License, Version 2.0" },
    { "moduleName": "org\\.apache\\.fineract:.*" },
    { "moduleName": "com\\.acme\\.fineract.*" }
  ]
}
EOF

# Write the init script
cat > "$LICENSE_CHECK_INIT_SCRIPT" <<'EOF'
allprojects {
    plugins.withId('com.github.jk1.dependency-license-report') {
        licenseReport {
            allowedLicensesFile = new File(System.getenv('ALLOWED_LICENSES_FILE'))
        }
    }
}
EOF

# 2. Check licenses on PR head / current branch
echo "Checking licenses on current branch..."
# Reports of an earlier run must not hide a check that did not run
find . -path '*/build/reports/dependency-license/dependencies-without-allowed-license.json' -delete
rm -f "$SBOM_FILE"
# One Gradle run, so that it checks the dependencies and builds the bootJar and the SBOM in parallel
TASKS=(checkLicense)
if [ -n "$CHECK_JAR" ]; then TASKS+=("${ARTIFACT_TASKS[@]}"); fi
GRADLE_FAILED=0
./gradlew "${TASKS[@]}" --init-script "$LICENSE_CHECK_INIT_SCRIPT" --continue -x aggregateLicenseReport || GRADLE_FAILED=1
if [ ! -f "$RELEASE_MODULE_DIR/build/reports/dependency-license/dependencies-without-allowed-license.json" ]; then
    echo "The license check did not write its report, see the Gradle output above." >&2
    exit 1
fi

# Collect head violations
find . -path '*/build/reports/dependency-license/dependencies-without-allowed-license.json' -exec cat {} \; \
  | jq -s '[.[].dependenciesWithoutAllowedLicenses[]?] | unique_by(.moduleName + "::" + .moduleLicense)' \
  > head-violations.json

# Gradle failed, but not because of a violation: a module may be unchecked. Stop here if that happens again.
if [ "$GRADLE_FAILED" -eq 1 ] && [ "$(jq 'length' head-violations.json)" -eq 0 ]; then
    echo "Gradle failed without a license violation. Checking the licenses once more..."
    ./gradlew checkLicense --init-script "$LICENSE_CHECK_INIT_SCRIPT" --continue -x aggregateLicenseReport
fi

# 3. Handle base branch if BASE_REF is specified
if [ -n "$BASE_REF" ]; then
    echo "Comparing against base: $BASE_REF"
    # Gate on licenses that are new or changed relative to the base branch
    compare_with_base "$BASE_REF"
else
    # Gate on all violations if no base SHA is provided
    cp head-violations.json new-violations.json
fi

COUNT=$(jq 'length' new-violations.json)

if [ -n "$GITHUB_STEP_SUMMARY" ]; then
    {
      echo "## License check: dependencies"
      echo "All dependencies of all modules, also those used only for tests."
      echo ""
      echo "Not on the allowlist: $COUNT"
      echo ""
    } >> "$GITHUB_STEP_SUMMARY"
fi

if [ "$COUNT" -gt 0 ]; then
    if [ -n "$BASE_REF" ]; then
        echo "New/changed dependency licenses not on the allowlist, relative to the base branch ($BASE_REF):"
    else
        echo "Dependency licenses not on the allowlist:"
    fi
    jq -r '.[] | "- \(.moduleName) \(.moduleVersion): \(.moduleLicense)"' new-violations.json

    if [ -n "$GITHUB_STEP_SUMMARY" ]; then
        jq -r '.[] | "- \(.moduleName) \(.moduleVersion): \(.moduleLicense)"' new-violations.json >> "$GITHUB_STEP_SUMMARY"
    fi
    if [ -n "$EXPLAIN_BASE_REF" ]; then
        compare_with_base "$EXPLAIN_BASE_REF"
        NEW=$(jq -r '.[] | "- \(.moduleName) \(.moduleVersion): \(.moduleLicense)"' new-violations.json)
        if [ -n "$NEW" ]; then
            MESSAGE=$(printf 'Added or changed by this pull request:\n%s' "$NEW")
        else
            MESSAGE="The target branch has the same violations. This pull request did not add them."
        fi
        echo "$MESSAGE"
        if [ -n "$GITHUB_STEP_SUMMARY" ]; then printf '\n%s\n' "$MESSAGE" >> "$GITHUB_STEP_SUMMARY"; fi
    fi
    FAILED=1
    set_result dependencies failed
else
    set_result dependencies passed
    echo "No new or changed dependency licenses require review."
    if [ -n "$GITHUB_STEP_SUMMARY" ]; then
        echo "No new or changed dependency licenses require review." >> "$GITHUB_STEP_SUMMARY"
    fi
fi

# 4. Optionally check what is in the release artifact, with the CycloneDX SBOM of the release.
# This is absolute, not a diff: a Category X dependency that ends up in the
# distributed Fineract jar is never acceptable, whether it was introduced by
# this PR or has been there all along -- the dependency check above can't tell
# compile-only from bundled, so it isn't the one that should gate on that.
# Building the bootJar is expensive, hence opt-in via --check-jar.
if [ -n "$CHECK_JAR" ]; then
    echo "Checking the SBOM and what the $RELEASE_PROJECT bootJar actually bundles..."
    # A license violation also fails the Gradle run above. This stops the script if it was the bootJar or the SBOM that failed.
    if [ "$GRADLE_FAILED" -eq 1 ]; then ./gradlew "${ARTIFACT_TASKS[@]}"; fi

    BOOT_JAR=$(find "$RELEASE_MODULE_DIR/build/libs" -maxdepth 1 -name '*.jar' ! -name '*-plain.jar' ! -name '*-sources.jar' ! -name '*-javadoc.jar' | head -1)
    if [ -z "$BOOT_JAR" ]; then
        echo "Could not find the built bootJar under $RELEASE_MODULE_DIR/build/libs" >&2
        exit 1
    fi

    if ./scripts/check-sbom-licenses.py "$SBOM_FILE" "$BOOT_JAR" bundled-violations.tsv; then
        set_result artifact passed
    else
        FAILED=1
        set_result artifact failed
    fi
fi

exit $FAILED
