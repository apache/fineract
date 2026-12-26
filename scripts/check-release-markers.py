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
import subprocess
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path("fineract-provider/src/main/resources/db/changelog")
MARKERS = ["tenant-store/release-markers.xml", "tenant/release-markers.xml"]


def git(*args):
    return subprocess.check_output(["git", *args])


def previous(base, path):
    if git("ls-tree", base, "--", path):
        return ET.fromstring(git("show", f"{base}:{path}"))
    return ET.Element("databaseChangeLog")


def marker_content(root):
    # Indentation after the former last changeset changes when another is appended.
    for node in root:
        node.tail = None
        yield ET.tostring(node)


def check_markers(base):
    master = ET.parse(ROOT / "db.changelog-master.xml").getroot()
    includes = [node.get("file") for node in master.findall("{*}include")]
    # Allow this check to land before the first release markers, but never allow their removal.
    if not any(name in includes or (ROOT / name).exists() or git("ls-tree", base, "--", ROOT / name)
               for name in MARKERS):
        return
    last = [node.get("file") for node in master[-2:] if node.tag.endswith("}include")]
    if last != MARKERS or any(includes.count(p) != 1 for p in MARKERS):
        raise SystemExit("Include tenant-store and tenant release markers exactly once, last in the master changelog")

    for name in MARKERS:
        path = ROOT / name
        old = previous(base, path)
        new = ET.parse(path).getroot()
        if new.get("logicalFilePath") != f"db/changelog/{name}":
            raise SystemExit(f"{path}: keep the original logicalFilePath")
        if list(marker_content(new))[:len(old)] != list(marker_content(old)):
            raise SystemExit(f"{path}: only append new release markers")


def changesets(root):
    for node in root.findall("{*}changeSet"):
        yield (node.get("author"), node.get("id")), node


def enabled(node, flag):
    return node is not None and node.get(flag, "").strip().lower() in ("true", "1")


def check_changesets(base, ddl):
    paths = git("diff", "--name-only", "-z", "--no-renames", "--diff-filter=AM", base, "HEAD",
                "--", "**/db/changelog/**.xml", "**/db/custom-changelog/**.xml")
    for path in paths.decode().split("\0"):
        if not path:
            continue
        old = dict(changesets(previous(base, path)))
        for key, node in changesets(ET.parse(path).getroot()):
            if not ddl and key not in old:
                raise SystemExit(f"{path}: new changeset {key} on a release branch requires the db-change-after-marker label")
            if ddl:
                for flag in ("runAlways", "runOnChange"):
                    if enabled(node, flag) and not enabled(old.get(key), flag):
                        raise SystemExit(f"{path}: changeset {key} cannot introduce {flag}=true")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("base")
    parser.add_argument("--ddl", action="store_true")
    parser.add_argument("--release", action="store_true")
    args = parser.parse_args()
    if not args.ddl:
        check_markers(args.base)
    if args.ddl or args.release:
        check_changesets(args.base, args.ddl)
