/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.infrastructure.core.service.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import liquibase.changelog.ChangeSet;
import liquibase.changelog.DatabaseChangeLog;
import liquibase.exception.PreconditionFailedException;
import liquibase.precondition.core.PreconditionContainer;
import org.junit.jupiter.api.Test;

class LiquibaseChangeSetSkipperTest {

    private static final String FILE_PATH = "db/changelog/tenant/parts/0300_add_deferred_charge_amortization_business_step.xml";

    @Test
    void replacesThePreconditionsOfAListedChangeSet() throws Exception {
        DatabaseChangeLog changeLog = new DatabaseChangeLog(FILE_PATH);
        ChangeSet skipped = addChangeSet(changeLog, "1");
        ChangeSet notSkipped = addChangeSet(changeLog, "2");
        PreconditionContainer originalPreconditions = new PreconditionContainer();
        notSkipped.setPreconditions(originalPreconditions);

        new LiquibaseChangeSetSkipper(List.of(FILE_PATH + "::1::fineract")).apply(changeLog);

        PreconditionContainer preconditions = skipped.getPreconditions();
        assertThat(preconditions.getOnFail()).isEqualTo(PreconditionContainer.FailOption.MARK_RAN);
        assertThatThrownBy(() -> preconditions.check(null, changeLog, skipped, null)).isInstanceOf(PreconditionFailedException.class);
        assertThat(notSkipped.getPreconditions()).isSameAs(originalPreconditions);
    }

    @Test
    void matchesAPathWithClasspathPrefixAndSpaces() {
        DatabaseChangeLog changeLog = new DatabaseChangeLog(FILE_PATH);
        ChangeSet skipped = addChangeSet(changeLog, "1");

        new LiquibaseChangeSetSkipper(List.of(" classpath:/" + FILE_PATH + " :: 1 :: fineract ")).apply(changeLog);

        assertThat(skipped.getPreconditions()).isNotNull();
        assertThat(skipped.getPreconditions().getOnFail()).isEqualTo(PreconditionContainer.FailOption.MARK_RAN);
    }

    @Test
    void doesNotMatchAnotherAuthorOrFile() {
        DatabaseChangeLog changeLog = new DatabaseChangeLog(FILE_PATH);
        ChangeSet changeSet = addChangeSet(changeLog, "1");

        new LiquibaseChangeSetSkipper(List.of(FILE_PATH + "::1::someone", "db/changelog/other.xml::1::fineract")).apply(changeLog);

        assertThat(changeSet.getPreconditions()).isNull();
    }

    @Test
    void ignoresBlankEntries() {
        assertThat(new LiquibaseChangeSetSkipper(Arrays.asList("", "  ", null)).isEmpty()).isTrue();
        assertThat(new LiquibaseChangeSetSkipper(null).isEmpty()).isTrue();
    }

    @Test
    void rejectsAnEntryWithoutIdAndAuthor() {
        assertThatThrownBy(() -> new LiquibaseChangeSetSkipper(List.of(FILE_PATH))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(LiquibaseChangeSetSkipper.PROPERTY_NAME);
        assertThatThrownBy(() -> new LiquibaseChangeSetSkipper(List.of(FILE_PATH + "::1::"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LiquibaseChangeSetSkipper(List.of(FILE_PATH + "::1::fineract::x")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static ChangeSet addChangeSet(DatabaseChangeLog changeLog, String id) {
        ChangeSet changeSet = new ChangeSet(id, "fineract", false, false, FILE_PATH, null, null, changeLog);
        changeLog.addChangeSet(changeSet);
        return changeSet;
    }
}
