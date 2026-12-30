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
# Checks the licenses of the release artifact against the CycloneDX SBOM that './gradlew cyclonedxBom' writes.
#
# Every library of the SBOM needs a license that the ASF allows in a binary release, and every library inside the
# server jar must be in the SBOM. "A OR B" passes if one of the licenses is allowed, "A AND B" needs both.
#
# Usage: check-sbom-licenses.py <bom.json> <server jar> <violations file>

import json
import os
import re
import sys
import zipfile

# Categories A and B of https://www.apache.org/legal/resolved.html. LGPL and GPL are in category X, except GPL with the
# Classpath exception, which the allowlist in check-dependency-licenses.sh accepts too.
ALLOWED = {
    "0BSD",
    "Apache-2.0",
    "BSD-2-Clause",
    "BSD-3-Clause",
    "CC0-1.0",
    "CDDL-1.0",
    "CDDL-1.1",
    "EPL-1.0",
    "EPL-2.0",
    "GPL-2.0-only WITH Classpath-exception-2.0",
    "ISC",
    "LicenseRef-Public-Domain",
    "MIT",
    "MIT-0",
    "MPL-1.1",
    "MPL-2.0",
    "Unicode-3.0",
    "W3C",
}

# The Spring Boot plugin adds this Apache-2.0 library while it packs the jar, so it is no dependency and not in the SBOM
ADDED_BY_PACKAGING = re.compile(r"spring-boot-jarmode-tools-[^/]+\.jar")


def is_allowed(expression):
    """Evaluates an SPDX expression. WITH binds tighter than AND, and AND tighter than OR."""
    tokens = re.findall(r"\(|\)|[^\s()]+", expression)

    def peek():
        return tokens[0] if tokens else None

    def term():
        token = tokens.pop(0)
        if token == "(":
            result = any_of()
            if not tokens or tokens.pop(0) != ")":
                raise ValueError(f"Unbalanced parentheses in '{expression}'")
            return result
        if peek() == "WITH":
            tokens.pop(0)
            token += " WITH " + tokens.pop(0)
        return token in ALLOWED

    def all_of():
        result = term()
        while peek() == "AND":
            tokens.pop(0)
            result = term() and result
        return result

    def any_of():
        result = all_of()
        while peek() == "OR":
            tokens.pop(0)
            result = all_of() or result
        return result

    result = any_of()
    if tokens:
        raise ValueError(f"Cannot read the license expression '{expression}'")
    return result


def license_of(component):
    """The licenses of a component as one expression. Several entries all apply."""
    entries = []
    for entry in component.get("licenses", []):
        name = entry.get("expression")
        if not name:
            item = entry["license"]
            name = item.get("id") or "LicenseRef-" + re.sub(r"[^A-Za-z0-9.-]+", "-", item.get("name", "unknown"))
        entries.append(name)
    return entries[0] if len(entries) == 1 else " AND ".join(f"({entry})" for entry in entries)


def jar_names(component):
    base = f"{component['name']}-{component.get('version')}"
    classifier = re.search(r"[?&]classifier=([^&]+)", component.get("purl", ""))
    return {f"{base}.jar"} | ({f"{base}-{classifier.group(1)}.jar"} if classifier else set())


def main():
    bom_file, jar_file, violations_file = sys.argv[1:4]
    with open(bom_file, encoding="utf-8") as file:
        components = json.load(file).get("components", [])
    with zipfile.ZipFile(jar_file) as jar:
        bundled = {n.rsplit("/", 1)[-1] for n in jar.namelist() if n.startswith("BOOT-INF/lib/") and n.endswith(".jar")}
    if not components or not bundled:
        sys.exit(f"Nothing to check: {len(components)} components in the SBOM, {len(bundled)} libraries in the jar.")

    violations = []
    known = set()
    checked = 0
    for component in components:
        known |= jar_names(component)
        # The modules of Fineract itself
        if "project_path=" in component.get("purl", ""):
            continue
        checked += 1
        expression = license_of(component)
        if not expression or not is_allowed(expression):
            name = f"{component.get('group', '')}:{component['name']}"
            violations.append((name, component.get("version", ""), expression or "no license in the SBOM"))
    unknown = sorted(name for name in bundled - known if not ADDED_BY_PACKAGING.fullmatch(name))
    violations += [(name, "", "in the server jar, but not in the SBOM") for name in unknown]

    with open(violations_file, "w", encoding="utf-8") as file:
        file.writelines("\t".join(violation) + "\n" for violation in violations)

    lines = [
        "",
        "## License check: release artifact (binary)",
        "The CycloneDX SBOM of the release: only the libraries that users download.",
        "",
        f"Checked: {checked} libraries in the SBOM, {len(bundled)} files in the server jar. Problems: {len(violations)}",
        "",
    ]
    lines += [f"- {name} {version}: {reason}" for name, version, reason in violations]
    print("\n".join(lines))
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as file:
            file.write("\n".join(lines) + "\n")
    return 1 if violations else 0


if __name__ == "__main__":
    sys.exit(main())
