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
"""Check the master wiring that the isolated aggregate installation does not exercise."""
from pathlib import Path
from xml.etree import ElementTree

ROOT = Path("fineract-provider/src/main/resources/db/changelog")
CONTEXTS = {"tenant-store": "tenant_store_db", "tenant": "tenant_db"}
ENGINES = ("postgresql", "mysql")


def check(root):
    master = ElementTree.parse(root / "db.changelog-master.xml")
    includes = []
    for node in master.getroot():
        if node.tag.split("}")[-1] not in ("include", "includeAll"):
            continue
        path = node.get("file", node.get("path", ""))
        if node.get("relativeToChangelogFile") != "true":
            path = ("/" + path.lstrip("/")).removeprefix("/db/changelog/")
        includes.append((path, node))

    markers = [f"{db}/release-markers.xml" for db in CONTEXTS]
    if [path for path, _ in includes[-2:]] != markers:
        raise ValueError("Keep tenant store and tenant release markers last")

    for db, context in CONTEXTS.items():
        guard = f"{db}/guard.xml"
        prefix = f"{db}/aggregated/"
        paths = []
        for path, node in includes:
            if path.startswith(prefix) or path in (guard, f"{db}/release-markers.xml"):
                if node.get("contextFilter", node.get("context")) != f"{context} AND !initial_switch":
                    raise ValueError(f"Wrong context for {path}")
                if node.get("ignore") == "true" or not (root / path).is_file():
                    raise ValueError(f"Missing or ignored include: {path}")
                paths.append(path)
            elif path.startswith(db + "/") and path != f"{db}/initial-switch-changelog-{db}.xml":
                paths.append("standalone")

        for engine in ENGINES:
            variant = prefix + engine + "/"
            expected = [guard, variant + "ddl.xml", variant + "dml.xml"]
            if db == "tenant-store":
                expected.append(prefix + "default-tenant.xml")
            expected.append(variant + "fk.xml")
            others = tuple(prefix + other + "/" for other in ENGINES if other != engine)
            actual = [path for path in paths if not path.startswith(others)]
            expected += ["standalone"] * actual.count("standalone") + [f"{db}/release-markers.xml"]
            if actual != expected:
                raise ValueError(f"{db} ({engine}) master includes: expected {expected}, got {actual}")


if __name__ == "__main__":
    check(ROOT)
