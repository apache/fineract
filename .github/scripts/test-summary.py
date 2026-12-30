#!/usr/bin/env python3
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
# Adds the test results of a job to the job summary: new, run, passed, failed and skipped tests.
#
# A test is new if the target branch of the pull request does not have it. This is the first parent of the merge commit
# that GitHub checks out, or the commit in --base. The script never fails the job, because the test step does that.
#
# A test that failed and then passed in a file named repeat-*.xml is flaky, and not failed.
#
# Usage: test-summary.py [--base <commit>] <title> <glob of JUnit XML files>...

import glob
import html
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

MAX_LISTED = 50
JAVA_TEST = re.compile(
    r"@(?:Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate)\b(.*?)\b(\w+)\s*\(([^()]*)\)\s*(?:throws [\w\s.,]+)?\{", re.S)
DISPLAY_NAME = re.compile(r'@DisplayName\(\s*"((?:[^"\\]|\\.)*)"')
SCENARIO = re.compile(r"^\s*Scenario(?: Outline| Template)?:\s*(.*?)\s*$", re.M)


def git(*args):
    result = subprocess.run(["git", *args], capture_output=True, text=True, encoding="utf-8", errors="replace")
    return result.stdout if result.returncode == 0 else None


def find_base():
    parents = (git("rev-list", "--parents", "-n", "1", "HEAD") or "").split()[1:]
    return parents[0] if os.environ.get("GITHUB_EVENT_NAME") == "pull_request" and len(parents) == 2 else None


def tests_in(path, source):
    """The tests of one file: (class, method, display name, first parameter) for Java, (None, name, None, None) for a scenario."""
    if path.endswith(".feature"):
        return {(None, name, None, None) for name in SCENARIO.findall(source)}
    tests = set()
    for match in JAVA_TEST.finditer(source):
        # The display name can be before or after @Test, but not before the end of the previous method
        before = re.split(r"[;{}]\s*\n", source[: match.start()])[-1]
        display = DISPLAY_NAME.search(before + match.group(1))
        parameter = match.group(3).split(",")[0].split()
        tests.add((os.path.basename(path)[:-5], match.group(2), display.group(1) if display else None,
                   parameter[-1] if parameter else None))
    return tests


def new_tests(base):
    """Returns the tests that only HEAD has, and the names of the test classes that only HEAD has."""
    before, after, old_classes, classes = set(), set(), set(), set()
    changes = git("diff", "--name-status", "--no-renames", base, "HEAD", "--", "*.java", "*.feature")
    if changes is None:
        return None
    for line in changes.splitlines():
        status, path = line.split("\t", 1)
        if "/src/test/" not in f"/{path}":
            continue
        name = os.path.basename(path)[:-5] if path.endswith(".java") else None
        if status != "A":
            before |= tests_in(path, git("show", f"{base}:{path}") or "")
            old_classes.add(name)
        if status != "D":
            after |= tests_in(path, git("show", f"HEAD:{path}") or "")
            classes.add(name)
    known = {t[:2] for t in before}
    # The result of a parameterized test has only the name of the parameter. It is not clear if an older test uses it too.
    old_parameters = {(t[0], t[3]) for t in after if t[:2] in known}
    new = {t if (t[0], t[3]) not in old_parameters else (*t[:3], None) for t in after if t[:2] not in known}
    return new, classes - old_classes - {None}


def is_new(class_name, name, tests, classes):
    simple = class_name.rsplit(".", 1)[-1].split("$")[0]
    if simple in classes:
        return True
    for owner, test, display, parameter in tests:
        if owner is None and (name == test or name.startswith(test + " - ")):
            return True
        if owner == simple and (re.match(rf"{re.escape(test)}(\W|$)", name) or (display and name == display)):
            return True
        if owner == simple and parameter and re.match(rf"\[\d+\] {re.escape(parameter)} = ", name):
            return True
    return False


def cell(text, limit=300):
    text = " ".join((text or "").split())
    text = text[:limit] + ("…" if len(text) > limit else "")
    return html.escape(text, quote=False).replace("|", "&#124;").replace("`", "&#96;").replace("[", "&#91;")


def listing(title, rows, header, is_open=False):
    lines = [f"<details{' open' if is_open else ''}><summary>{title}: {len(rows)}</summary>", "", *header]
    lines += rows[:MAX_LISTED]
    if len(rows) > MAX_LISTED:
        lines += ["", f"{len(rows) - MAX_LISTED} more are in the log of the job."]
    return lines + ["", "</details>", ""]


def main():
    args = sys.argv[1:]
    base = args[1] if args[0] == "--base" else find_base()
    title, *patterns = args[2:] if args[0] == "--base" else args

    cases, repeats, unreadable = [], {}, 0
    for path in sorted({p for pattern in patterns for p in glob.glob(pattern, recursive=True)}):
        try:
            root = ET.parse(path).getroot()
        except ET.ParseError:
            unreadable += 1
            continue
        for case in root.iter("testcase"):
            problem = case.find("failure")
            problem = case.find("error") if problem is None else problem
            skipped = case.find("skipped")
            result = "failed" if problem is not None else "skipped" if skipped is not None else "passed"
            detail = problem if problem is not None else skipped
            message = "" if detail is None else detail.get("message") or detail.text or ""
            seconds = float((case.get("time") or "0").replace(",", ""))
            if os.path.basename(path).startswith("repeat-"):
                repeats[case.get("classname", ""), case.get("name", "")] = result
            else:
                cases.append((case.get("classname", ""), case.get("name", ""), result, message, seconds))
    cases = [(*c[:2], "flaky", *c[3:]) if c[2] == "failed" and repeats.get(c[:2]) == "passed" else c for c in cases]

    found = new_tests(base) if base else None
    new = [c for c in cases if found and is_new(c[0], c[1], *found)]
    of = {r: [c for c in cases if c[2] == r] for r in ("passed", "failed", "flaky", "skipped")}
    run = len(cases) - len(of["skipped"])
    minutes, seconds = divmod(round(sum(c[4] for c in cases)), 60)

    icon = "❌" if of["failed"] else "✅" if run else "⚠️"
    lines = [f"### {icon} {cell(title)}", ""]
    if cases:
        lines += ["| New | Run | Passed | Failed | Flaky | Skipped | Test time |", "|---:|---:|---:|---:|---:|---:|---:|",
                  f"| {len(new) if found else 'n/a'} | {run} | {len(of['passed'])} | {len(of['failed'])} | {len(of['flaky'])} | {len(of['skipped'])} "
                  f"| {minutes} min {seconds} s |", ""]
    else:
        lines += ["No test results were found. See the log of the job.", ""]
    if unreadable:
        lines += [f"{unreadable} result files are not complete, so tests are missing here.", ""]
    if of["failed"]:
        rows = [f"| {cell(c[0].rsplit('.', 1)[-1])} | {cell(c[1])} | {cell(c[3])} |" for c in of["failed"]]
        lines += listing("Failed", rows, ["| Class or feature | Test | Message |", "|---|---|---|"], True)
    if of["flaky"]:
        rows = [f"| {cell(c[0].rsplit('.', 1)[-1])} | {cell(c[1])} | {cell(c[3])} |" for c in of["flaky"]]
        lines += listing("⚠️ Flaky, passed when it ran again", rows,
                         ["| Class or feature | Test | Message of the first run |", "|---|---|---|"], True)
    if new:
        rows = [f"| {cell(c[0].rsplit('.', 1)[-1])} | {cell(c[1])} | {c[2]} |" for c in new]
        lines += listing("New", rows, ["| Class or feature | Test | Result |", "|---|---|---|"])
    if of["skipped"]:
        rows = [f"| {cell(c[0].rsplit('.', 1)[-1])} | {cell(c[1])} | {cell(c[3])} |" for c in of["skipped"]]
        lines += listing("Skipped", rows, ["| Class or feature | Test | Reason |", "|---|---|---|"])

    text = "\n".join(lines) + "\n"
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as file:
            file.write(text)
    print(f"{title}: {len(new) if found else 'n/a'} new, {run} run, {len(of['passed'])} passed, {len(of['failed'])} failed, "
          f"{len(of['flaky'])} flaky, {len(of['skipped'])} skipped")
    for case in of["failed"]:
        print(f"  failed: {case[0]} {case[1]}")


if __name__ == "__main__":
    main()
