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
import unittest
from pathlib import Path
from tempfile import TemporaryDirectory

from check_aggregated_includes import check


class MasterIncludesTest(unittest.TestCase):
    def setUp(self):
        directory = TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.includes = []
        for db in ("tenant-store", "tenant"):
            self.include(db, "guard.xml")
            for kind in ("ddl", "dml", "fk"):
                if db == "tenant-store" and kind == "fk":
                    self.include(db, "aggregated/default-tenant.xml")
                for engine in ("mysql", "postgresql"):
                    self.include(db, f"aggregated/{engine}/{kind}.xml")
            self.include(db, f"changelog-{db}.xml")
        for db in ("tenant-store", "tenant"):
            self.include(db, "release-markers.xml")

    def include(self, db, name):
        path = self.root / db / name
        path.parent.mkdir(exist_ok=True, parents=True)
        path.touch()
        context = db.replace("-", "_") + "_db"
        self.includes.append(f'<include file="{db}/{name}" relativeToChangelogFile="true" '
                             f'context="{context} AND !initial_switch"/>')

    def verify(self, includes):
        (self.root / "db.changelog-master.xml").write_text(
            '<databaseChangeLog xmlns="http://www.liquibase.org/xml/ns/dbchangelog">'
            + "".join(includes) + "</databaseChangeLog>")
        check(self.root)

    def test_missing_and_duplicate_includes(self):
        self.verify(self.includes)
        for i, entry in enumerate(self.includes):
            with self.subTest(entry=entry):
                if "changelog-" not in entry:
                    with self.assertRaises(ValueError):
                        self.verify(self.includes[:i] + self.includes[i + 1:])
                    with self.assertRaises(ValueError):
                        self.verify(self.includes[:i] + [entry] + self.includes[i:])

    def test_foreign_keys_before_ddl(self):
        swapped = [line.replace("/ddl.xml", "/fk.xml") if "/ddl.xml" in line
                   else line.replace("/fk.xml", "/ddl.xml") for line in self.includes]
        with self.assertRaises(ValueError):
            self.verify(swapped)

    def test_standalone_before_guard(self):
        includes = self.includes.copy()
        index = next(i for i, line in enumerate(includes) if "tenant/changelog-tenant.xml" in line)
        includes.insert(0, includes.pop(index))
        with self.assertRaises(ValueError):
            self.verify(includes)

    def test_wrong_database_context_and_missing_file(self):
        with self.assertRaisesRegex(ValueError, "Wrong context"):
            self.verify([entry.replace("tenant_store_db", "tenant_db") for entry in self.includes])
        (self.root / "tenant/aggregated/mysql/dml.xml").unlink()
        with self.assertRaisesRegex(ValueError, "Missing"):
            self.verify(self.includes)


if __name__ == "__main__":
    unittest.main()
