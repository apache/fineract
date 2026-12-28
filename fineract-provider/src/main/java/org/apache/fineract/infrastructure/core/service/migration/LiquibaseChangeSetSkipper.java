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

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import liquibase.changelog.ChangeSet;
import liquibase.changelog.DatabaseChangeLog;
import liquibase.precondition.core.PreconditionContainer;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

/**
 * Makes Liquibase record the configured changesets as MARK_RAN without running them.
 * <p>
 * Each entry identifies one changeset with the same values that Liquibase writes to the DATABASECHANGELOG table:
 * {@code <FILENAME>::<ID>::<AUTHOR>}. An example is
 * {@code db/changelog/tenant/parts/0300_add_deferred_charge_amortization_business_step.xml::1::fineract}.
 * <p>
 * The skipper replaces the preconditions of each changeset in the list with one precondition that always fails, with
 * {@code onFail="MARK_RAN"}. Liquibase then records the changeset as MARK_RAN and does not run its changes. This has no
 * effect on a changeset that ran before. The checksum of a changeset does not include its preconditions. Thus the
 * recorded checksum is correct.
 */
@Slf4j
public final class LiquibaseChangeSetSkipper {

    public static final String PROPERTY_NAME = "fineract.liquibase.skip-changesets";

    private static final String SEPARATOR = "::";
    private static final String CLASSPATH_PREFIX = "classpath:";

    private final Set<String> changeSetKeys;

    public LiquibaseChangeSetSkipper(Collection<String> entries) {
        Set<String> keys = new LinkedHashSet<>();
        if (entries != null) {
            for (String entry : entries) {
                if (StringUtils.isNotBlank(entry)) {
                    keys.add(parseEntry(entry));
                }
            }
        }
        this.changeSetKeys = Collections.unmodifiableSet(keys);
    }

    public boolean isEmpty() {
        return changeSetKeys.isEmpty();
    }

    public Set<String> getChangeSetKeys() {
        return changeSetKeys;
    }

    public void apply(DatabaseChangeLog changeLog) {
        if (isEmpty()) {
            return;
        }
        Set<String> foundKeys = new HashSet<>();
        for (ChangeSet changeSet : changeLog.getChangeSets()) {
            String key = toKey(changeSet.getStoredFilePath(), changeSet.getId(), changeSet.getAuthor());
            if (changeSetKeys.contains(key)) {
                changeSet.setPreconditions(createSkipPreconditions());
                foundKeys.add(key);
                log.debug("Liquibase changeset {} will be marked as ran without execution if it did not run before", key);
            }
        }
        for (String key : changeSetKeys) {
            if (!foundKeys.contains(key)) {
                log.warn("Liquibase changeset {} from {} is not in changelog {}", key, PROPERTY_NAME, changeLog.getPhysicalFilePath());
            }
        }
    }

    private static PreconditionContainer createSkipPreconditions() {
        PreconditionContainer preconditions = new PreconditionContainer();
        preconditions.setOnFail(PreconditionContainer.FailOption.MARK_RAN.toString());
        preconditions.setOnFailMessage("The changeset is skipped by " + PROPERTY_NAME);
        preconditions.addNestedPrecondition(new SkippedChangeSetPrecondition());
        return preconditions;
    }

    private static String parseEntry(String entry) {
        String[] parts = entry.trim().split(SEPARATOR, -1);
        if (parts.length != 3 || StringUtils.isAnyBlank(parts)) {
            throw new IllegalArgumentException(
                    "Invalid entry '" + entry + "' in " + PROPERTY_NAME + ". Use the format <file path>::<changeset id>::<author>.");
        }
        return toKey(parts[0], parts[1], parts[2]);
    }

    private static String toKey(String filePath, String id, String author) {
        return normalizePath(filePath) + SEPARATOR + StringUtils.trimToEmpty(id) + SEPARATOR + StringUtils.trimToEmpty(author);
    }

    private static String normalizePath(String filePath) {
        String path = StringUtils.trimToEmpty(filePath).replace('\\', '/');
        if (path.startsWith(CLASSPATH_PREFIX)) {
            path = path.substring(CLASSPATH_PREFIX.length());
        }
        while (path.startsWith("/")) {
            path = path.substring(1);
        }
        return path;
    }
}
