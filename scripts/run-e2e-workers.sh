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

# Runs Cucumber E2E features with several workers against one server. Every worker is a JVM with its own tenant,
# because the business date, the jobs and the global configuration belong to a tenant. Features that change a setting of
# the whole server run at the end, on their own.
#
# Features wait in one queue, and a free worker takes the next ones.
#
# At the end, the failed scenarios run once more. If all of them pass, the script succeeds and lists them as flaky. It
# does not repeat them if more than E2E_MAX_REPEATS (10) failed, or if a worker crashed, because that is a real problem.
#
# Usage: run-e2e-workers.sh <file with feature paths> <tenant>...
# Feature paths are relative to fineract-e2e-tests-runner, as split-features.sh writes them. The first tenant is
# "default" in the usual setup; add the others with add-e2e-tenants.sh. The connection is configured with the same
# variables as for the cucumber task (BASE_URL, ACTIVEMQ_BROKER_URL, ...).

set -euo pipefail

if [ $# -lt 2 ]; then
  echo "Usage: $0 <file with feature paths> <tenant>..." >&2
  exit 2
fi
ROOT=$(cd "$(dirname "$0")/.." && pwd)
FEATURE_LIST=$(realpath "$1")
shift
TENANTS=("$@")
RUNNER_DIR="$ROOT/fineract-e2e-tests-runner"
WORK_DIR=${E2E_WORK_DIR:-"$RUNNER_DIR/build/e2e-workers"}
JAVA_ARGS_FILE="$RUNNER_DIR/build/e2e-workers/java.args"
JAVA_BIN=${JAVA_HOME:+$JAVA_HOME/bin/}java
SERVER_WIDE_TAG='@ApplicationCacheScenario'

if [ ! -f "$JAVA_ARGS_FILE" ]; then
  echo "Error: run ./gradlew :fineract-e2e-tests-runner:writeCucumberArgs first" >&2
  exit 1
fi
mkdir -p "$WORK_DIR"
rm -rf "$WORK_DIR"/*.input
rm -f "$WORK_DIR"/*.features "$WORK_DIR"/*.log "$WORK_DIR"/*.xml "$WORK_DIR"/*.rerun "$WORK_DIR"/*.tenant "$WORK_DIR/crashed"

# The number of steps, with a scenario outline counted once for each example, stands for the duration of a feature
weigh() {
  awk '
    function flush() { total += steps * (outline ? rows : 1); steps = 0; rows = 0; outline = 0; examples = 0 }
    /^[[:space:]]*#/ { next }
    /^[[:space:]]*Scenario( Outline)?:/ { flush(); outline = /Outline/; next }
    /^[[:space:]]*Examples:/ { examples = 1; header = 1; next }
    examples && /^[[:space:]]*\|/ { if (header) header = 0; else rows++; next }
    /^[[:space:]]*(Given|When|Then|And|But|\*)[[:space:]]/ { steps++ }
    END { flush(); print total + 1 }
  ' "$1"
}

server_wide=()
weighted=$(mktemp)
trap 'rm -f "$weighted"' EXIT
while IFS= read -r feature || [ -n "$feature" ]; do
  [ -z "$feature" ] && continue
  if grep -q -- "$SERVER_WIDE_TAG" "$RUNNER_DIR/$feature"; then
    server_wide+=("$feature")
  else
    group=2
    if grep -qE '^[[:space:]]*@Order' "$RUNNER_DIR/$feature"; then group=1; fi
    printf '%s\t%s\t%s\n' "$group" "$(weigh "$RUNNER_DIR/$feature")" "$feature" >> "$weighted"
  fi
done < "$FEATURE_LIST"

# The queue has one batch of features in each line. The @Order features come first, then the longest ones. A worker takes
# the next batch when it is free, so no worker waits long at the end. Starting Cucumber takes about ten seconds, thus
# short features share a batch.
QUEUE="$WORK_DIR/queue"
NEXT="$WORK_DIR/queue.next"
echo 1 > "$NEXT"
sort -t $'\t' -k1,1n -k2,2nr -k3,3 "$weighted" | awk -F '\t' -v workers=${#TENANTS[@]} '
  { group[NR] = $1; weight[NR] = $2; feature[NR] = $3; total += $2 }
  END {
    limit = total / (workers * 8)
    for (i = 1; i <= NR; i++) {
      if (i > 1 && (group[i] != group[i - 1] || load + weight[i] > limit)) { printf "\n"; load = 0 }
      printf "%s%s", (load ? "\t" : ""), feature[i]
      load += weight[i]
    }
    if (NR) printf "\n"
  }' > "$QUEUE"

# Prints the next batch, one feature in each line, and nothing when the queue is empty
next_batch() {
  (
    flock 9
    number=$(cat "$NEXT")
    echo $((number + 1)) > "$NEXT"
    sed -n "${number}p" "$QUEUE" | tr '\t' '\n'
  ) 9> "$WORK_DIR/queue.lock"
}

# Reads the output of a worker and prints only its progress: each scenario when it starts, and each failed step with the
# first lines of its error
show_progress() {
  awk -v name="$1" '
    /^[[:space:]]*Scenario( Outline)?:/ {
      error = 0; sub(/^[[:space:]]+/, ""); sub(/[[:space:]]+# file:.*/, ""); print name ": " $0; fflush(); next
    }
    /^[[:space:]]*✘/ { error = 6; sub(/[[:space:]]+# .*/, ""); print name ": FAILED " $0; fflush(); next }
    /^[[:space:]]*(✔|↷|■)/ { error = 0 }
    error > 0 && NF { error--; print name ":   " substr($0, 1, 300); fflush() }
  '
}

run_cucumber() {
  local name=$1 tenant=$2 features=$3
  local index=0 feature target
  local input_dir=$WORK_DIR/$name.input
  rm -rf "$input_dir"
  # Cucumber runs features in the order of their paths, so numbered directories keep the order of the list
  while IFS= read -r feature; do
    index=$((index + 1))
    target=$input_dir/$(printf '%03d' "$index")
    mkdir -p "$target"
    cp "$RUNNER_DIR/$feature" "$target/"
  done < "$features"
  if start_cucumber "$name" "$tenant" "$input_dir"; then return 0; fi
  # Cucumber writes the failed scenarios at the end. Without them, it did not finish.
  if [ -s "$WORK_DIR/$name.rerun" ]; then echo "$tenant" > "$WORK_DIR/$name.tenant"; else echo "$name" >> "$WORK_DIR/crashed"; fi
  return 1
}

# Runs Cucumber for a directory of features, or for a list of scenarios if the last argument starts with @
start_cucumber() {
  local name=$1 tenant=$2 features=$3
  local database=fineract_$tenant
  (
    cd "$RUNNER_DIR"
    TEST_TENANT_ID=$tenant TESTDB_NAME=$database "$JAVA_BIN" ${E2E_WORKER_JAVA_OPTS:--Xmx1g} \
      -Dallure.results.directory="${ALLURE_RESULTS:-build/allure-results}" "@$JAVA_ARGS_FILE" \
      io.cucumber.core.cli.Main --glue org.apache.fineract.test --tags "${CUCUMBER_TAGS:-not @Skip}" --monochrome \
      --plugin pretty --plugin "junit:$WORK_DIR/$name.xml" --plugin io.qameta.allure.cucumber8jvm.AllureCucumber8Jvm \
      --plugin "rerun:$WORK_DIR/$name.rerun" "$features"
  ) 2>&1 | tee "$WORK_DIR/$name.log" | show_progress "$name"
}

# Runs batches until the queue is empty. Only the first one creates the test data, if INITIALIZATION_ENABLED is set.
run_worker() {
  local worker=$1 tenant=$2
  local batch=0 result=0 name outcome features
  while true; do
    name=worker-$worker-$(printf '%02d' $((batch + 1)))
    next_batch > "$WORK_DIR/$name.features"
    if [ ! -s "$WORK_DIR/$name.features" ]; then
      rm "$WORK_DIR/$name.features"
      break
    fi
    batch=$((batch + 1))
    outcome=passed
    features=$(sed 's#.*/##; s#\.feature$##' "$WORK_DIR/$name.features" | paste -sd ' ')
    echo "[${SECONDS}s] $name started: $features"
    run_cucumber "$name" "$tenant" "$WORK_DIR/$name.features" || { outcome=FAILED; result=1; }
    echo "[${SECONDS}s] $name $outcome: $features"
    export INITIALIZATION_ENABLED=false
  done
  echo "Worker $worker ran $batch batches"
  return $result
}

echo "$(wc -l < "$weighted") features in $(wc -l < "$QUEUE") batches for ${#TENANTS[@]} workers"
status=0
pids=()
for i in "${!TENANTS[@]}"; do
  run_worker "$i" "${TENANTS[i]}" &
  pids[i]=$!
done
for i in "${!TENANTS[@]}"; do
  if wait "${pids[i]}"; then
    echo "Worker $i passed after ${SECONDS}s"
  else
    echo "Worker $i FAILED after ${SECONDS}s, see $WORK_DIR/worker-$i-*.log"
    status=1
  fi
done

if [ ${#server_wide[@]} -gt 0 ]; then
  printf '%s\n' "${server_wide[@]}" > "$WORK_DIR/server-wide.features"
  echo "Server-wide: ${#server_wide[@]} features on their own"
  # The test data of this tenant exists already if its worker had features
  if [ -f "$WORK_DIR/worker-0-01.log" ]; then export INITIALIZATION_ENABLED=false; fi
  if ! run_cucumber server-wide "${TENANTS[0]}" "$WORK_DIR/server-wide.features"; then
    echo "Server-wide features FAILED, see $WORK_DIR/server-wide.log"
    status=1
  fi
fi

# Repeats the failed scenarios of each batch with the tenant that they failed on. Returns 0 if all of them pass.
repeat_failed() {
  local file name failed result=0
  failed=$(cat "$WORK_DIR"/*.rerun | grep -oE '(:[0-9]+)+$' | tr -d '\n' | tr -cd ':' | wc -c)
  if [ -f "$WORK_DIR/crashed" ]; then
    echo "The failed scenarios are not repeated, because Cucumber did not finish: $(paste -sd ' ' "$WORK_DIR/crashed")"
    return 1
  fi
  if [ "$failed" -gt "${E2E_MAX_REPEATS:-10}" ]; then
    echo "The $failed failed scenarios are not repeated, because there are more than ${E2E_MAX_REPEATS:-10}"
    return 1
  fi
  echo "[${SECONDS}s] Repeating $failed failed scenarios"
  export INITIALIZATION_ENABLED=false
  for file in "$WORK_DIR"/*.tenant; do
    name=$(basename "$file" .tenant)
    start_cucumber "repeat-$name" "$(cat "$file")" "@$WORK_DIR/$name.rerun" || result=1
  done
  if [ "$result" -eq 0 ]; then
    echo "::warning title=Flaky E2E tests::$failed scenarios failed and then passed when they ran again. The job summary lists them."
  else
    echo "[${SECONDS}s] Scenarios FAILED again"
  fi
  return $result
}

if [ "$status" -ne 0 ] && repeat_failed; then status=0; fi

for log in "$WORK_DIR"/*.log; do
  echo "== $(basename "$log" .log)"
  grep -E '^[0-9]+ (scenarios|steps)|^Failed scenarios:|^file:.*#' "$log" || tail -n 20 "$log"
done
echo "Total: ${SECONDS}s"
exit $status
