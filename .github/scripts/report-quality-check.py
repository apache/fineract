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
# Shows what one quality check found in a Gradle run that contains several checks.
#
# Gradle runs the checks side by side with --continue and --console=plain. The workflow then calls this script one time
# for each check, in a step of its own, so the failed step names the check. The script adds the violations to the pull
# request as annotations and to the job summary, and exits with 1 if the check failed.
#
# Usage: report-quality-check.py <gradle log> <gradle exit code> <check>
# The check "other" fails if Gradle failed for a reason that is not one of the checks, such as a compiler error.

import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

CHECKS = {
    "checkstyle": ("Checkstyle", "checkstyle", "Fix the lines below. './gradlew spotlessApply' fixes some of them."),
    "spotless": ("Spotless", "spotless", "Run './gradlew spotlessApply' and commit the result."),
    "rat": ("RAT", "rat", "Add the ASF license header to the files below."),
    "javadoc": ("Javadoc", "javadoc", "Run './gradlew javadoc' to see the problem locally."),
    "spotbugs": ("SpotBugs", "spotbugs", "Fix the code below. Exclusions are in config/spotbugs/exclude.xml."),
}
# GitHub shows at most 10 error annotations for each step
MAX_ANNOTATIONS = 10
MAX_LISTED = 100


def escape(text, prop=False):
    text = text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")
    return text.replace(":", "%3A").replace(",", "%2C") if prop else text


def relative(path):
    return os.path.relpath(path) if os.path.isabs(path) else path


def checkstyle_violations(_):
    for report in sorted(glob.glob("**/build/reports/checkstyle/*.xml", recursive=True)):
        for file in ET.parse(report).getroot().iter("file"):
            for error in file.iter("error"):
                rule = error.get("source", "").rsplit(".", 1)[-1]
                yield relative(file.get("name")), int(error.get("line", 0)), f"{error.get('message')} [{rule}]"


def spotbugs_violations(_):
    for report in sorted(glob.glob("**/build/reports/spotbugs/*.xml", recursive=True)):
        root = ET.parse(report).getroot()
        source_dirs = [e.text for e in root.iter("SrcDir") if e.text]
        for bug in root.iter("BugInstance"):
            source = bug.find("SourceLine")
            if source is None:
                source = bug.find(".//SourceLine[@start]")
            if source is None:
                source = bug.find(".//SourceLine")
            path, line = "", 0
            if source is not None:
                path, line = source.get("sourcepath", ""), int(source.get("start", 0))
                for directory in source_dirs:
                    if directory.endswith(path) and os.path.isfile(directory):
                        path = relative(directory)
                    elif os.path.isfile(os.path.join(directory, path)):
                        path = relative(os.path.join(directory, path))
            yield path, line, f"{bug.findtext('LongMessage') or bug.get('type')} [{bug.get('type')}]"


def rat_violations(_):
    for report in sorted(glob.glob("**/build/reports/rat/rat-report.xml", recursive=True)):
        module = report[: report.index("build/reports/rat/")]
        for resource in ET.parse(report).getroot().iter("resource"):
            if any(e.get("approval") == "false" for e in resource.iter("license")):
                yield os.path.normpath(module + resource.get("name").lstrip("/")), 0, "The file has no approved license header"


def spotless_violations(reasons):
    for task, reason in reasons.items():
        module = task.rsplit(":", 1)[0].strip(":").replace(":", "/")
        for path in re.findall(r"^ {6}(\S.*)$", reason, re.M):
            yield os.path.normpath(os.path.join(module, path)), 0, "The file is not formatted"


VIOLATIONS = {
    "checkstyle": checkstyle_violations,
    "spotbugs": spotbugs_violations,
    "rat": rat_violations,
    "spotless": spotless_violations,
}


def main():
    log_path, exit_code, check = sys.argv[1], int(sys.argv[2]), sys.argv[3]
    with open(log_path, encoding="utf-8", errors="replace") as file:
        log = re.sub(r"\x1B\[[0-9;]*[mK]", "", file.read())

    failed = list(dict.fromkeys(re.findall(r"^> Task (\S+) FAILED", log, re.M)))
    # Gradle explains every failure at the end of its output
    reasons = dict(re.findall(r"^(?:Execution failed for task|A problem was found with the configuration of task) '([^']+)'.*\n"
                              r"((?:(?!^\* |^={20}|^BUILD ).*\n)*)", log, re.M))
    known = {t for t in failed for _, prefix, _ in CHECKS.values() if t.rsplit(":", 1)[-1].startswith(prefix)}
    unknown = [t for t in failed if t not in known]

    if check == "other":
        if exit_code == 0 or (known and not unknown):
            print("No other failures.")
            return 0
        title, tasks, violations = "Gradle", unknown, []
        advice = "Gradle failed before or outside the checks, so some checks may not have run."
        if not unknown:
            advice += " No failed task is in the log. The last lines are below."
            reasons[""] = "\n".join(log.splitlines()[-40:])
            tasks = [""]
    else:
        title, prefix, advice = CHECKS[check]
        tasks = [t for t in failed if t.rsplit(":", 1)[-1].startswith(prefix)]
        if not tasks:
            if unknown or (exit_code != 0 and not known):
                print(f"::warning title={title}::{title} reported nothing, but Gradle had other failures, so it may not have run completely.")
            else:
                print(f"{title} passed.")
            return 0
        violations = list(dict.fromkeys(VIOLATIONS.get(check, lambda _: [])({t: reasons.get(t, "") for t in tasks})))

    names = ", ".join(t for t in tasks if t)
    count = f"{len(violations)} violation{'s' if len(violations) > 1 else ''}" if violations else "failed"
    print(f"{title}: {count}{' in ' + names if names else ''}\n{advice}\n")
    summary = [f"### ❌ {title}: {count}", "", advice, ""]
    if names:
        summary += ["Failed tasks: " + ", ".join(f"`{t}`" for t in tasks), ""]

    for path, line, message in violations[:MAX_LISTED]:
        print(f"  {path}{':' + str(line) if line else ''}  {message}")
    for path, line, message in violations[:MAX_ANNOTATIONS]:
        location = f"file={escape(path, True)}," + (f"line={line}," if line else "")
        print(f"::error {location}title={title}::{escape(message)}")
    if violations:
        summary += ["```text"] + [f"{p}{':' + str(n) if n else ''}  {m}" for p, n, m in violations[:MAX_LISTED]] + ["```"]
        if len(violations) > MAX_LISTED:
            summary.append(f"{len(violations) - MAX_LISTED} more are in the reports of this job.")
    if not violations or check == "spotless":
        for task in tasks:
            reason = reasons.get(task, "").strip() or "See the Gradle output of this job."
            print(f"{task}\n{reason}\n")
            if not violations:
                print(f"::error title={title}::{escape((task + ': ' if task else '') + reason[:1500])}")
            summary += ["```text", reason[:6000], "```"]

    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as file:
            file.write("\n".join(summary) + "\n\n")
    return 1


if __name__ == "__main__":
    sys.exit(main())
