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

"""Check Liquibase release invariants against a PR's base revision."""

import argparse
import re
import subprocess
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path("fineract-provider/src/main/resources/db/changelog")
MARKERS = [ROOT / directory / "release-markers.xml" for directory in ("tenant-store", "tenant")]


def git(*args):
    return subprocess.check_output(["git", *args])


def parse(path, base=None):
    try:
        if base:
            return ET.fromstring(git("show", f"{base}:{path}"))
        return ET.parse(path).getroot()
    except (ET.ParseError, OSError) as error:
        raise SystemExit(f"{path}: {error}") from None


def previous(base, path):
    if git("ls-tree", base, "--", path):
        return parse(path, base)
    return ET.Element("databaseChangeLog")


def marker_content(root):
    # Indentation after the former last changeset changes when another is appended.
    for node in root:
        node.tail = None
        yield ET.tostring(node)


def marker_version(path, root):
    if not len(root):
        raise SystemExit(f"{path}: expected a release marker")
    # Keep ordinary migrations out of the two files exempt from the release label.
    for node in root:
        if not node.tag.endswith("}changeSet") or len(node) != 1 or not node[0].tag.endswith("}tagDatabase"):
            raise SystemExit(f"{path}: expected a changeset containing only tagDatabase")
        version = node[0].get("tag", "")
        if not re.fullmatch(r"[0-9]+[.][0-9]+[.][0-9]+", version) or node.get("id") != f"release-{version}":
            raise SystemExit(f"{path}: expected a numeric tag and matching release-<version> id")
    return version


def check_markers(base=None):
    # ReleaseMarkerChangelogTest owns the include order, contexts and logical paths.
    if not any(path.exists() for path in MARKERS):
        if base and any(git("ls-tree", base, "--", path) for path in MARKERS):
            raise SystemExit("Release marker files cannot be removed")
        return ""

    versions = []
    for path in MARKERS:
        if not path.is_file():
            raise SystemExit(f"{path}: missing release marker file")
        new = parse(path)
        versions.append(marker_version(path, new))
        if base:
            old = previous(base, path)
            if list(marker_content(new))[:len(old)] != list(marker_content(old)):
                raise SystemExit(f"{path}: only append new release markers")
    if versions[0] != versions[1]:
        raise SystemExit(f"Release tags differ: tenant-store ends at {versions[0]}, tenant at {versions[1]}")
    return versions[0]


def changesets(root):
    for node in root.findall("{*}changeSet"):
        yield (node.get("author"), node.get("id"), node.get("context"), node.get("dbms")), node


def enabled(node, flag):
    return node is not None and node.get(flag, "").strip().lower() in ("true", "1")


def check_changesets(base, ddl):
    # Treat renames as additions because a new path can change Liquibase identity.
    paths = git("diff", "--name-only", "-z", "--no-renames", "--diff-filter=AM", base, "HEAD",
                "--", "**/db/changelog/**.xml", "**/db/custom-changelog/**.xml", ":(exclude)**/src/archive/**")
    for path in paths.decode().split("\0"):
        if not path or (not ddl and Path(path) in MARKERS):
            continue
        old = dict(changesets(previous(base, path)))
        for key, node in changesets(parse(path)):
            if not ddl and key not in old:
                raise SystemExit(f"{path}: new changeset {key} on a release branch requires the db-change-after-marker label")
            if ddl:
                for flag in ("runAlways", "runOnChange"):
                    if enabled(node, flag) and not enabled(old.get(key), flag):
                        raise SystemExit(f"{path}: changeset {key} cannot introduce {flag}=true")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("base", nargs="?")
    parser.add_argument("--print-version", action="store_true")
    parser.add_argument("--ddl", action="store_true")
    parser.add_argument("--release", action="store_true")
    args = parser.parse_args()
    if args.print_version:
        print(check_markers())
        raise SystemExit
    if not args.base:
        parser.error("base revision required")
    if not args.ddl:
        check_markers(args.base)
    if args.ddl or args.release:
        check_changesets(args.base, args.ddl)
