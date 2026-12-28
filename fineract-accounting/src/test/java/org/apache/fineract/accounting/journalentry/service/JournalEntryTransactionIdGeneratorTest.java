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
package org.apache.fineract.accounting.journalentry.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class JournalEntryTransactionIdGeneratorTest {

    private static final long TIME = 1796400627068L;
    private static final int COLUMN_LENGTH = 50;

    @Test
    void idThatFitsALongKeepsItsFormat() {
        assertThat(JournalEntryTransactionIdGenerator.toTransactionId(TIME, 1L, 1L)).isEqualTo(Long.toHexString(179640062706811L));
    }

    @Test
    void idBeyondTheRangeOfALongIsGenerated() {
        assertThat(JournalEntryTransactionIdGenerator.toTransactionId(TIME, 4321L, 765432L)).matches("[0-9a-f]+")
                .hasSizeLessThanOrEqualTo(COLUMN_LENGTH);
    }

    @Test
    void largestIdsFitTheColumn() {
        assertThat(JournalEntryTransactionIdGenerator.toTransactionId(TIME, Long.MAX_VALUE, Long.MAX_VALUE))
                .hasSizeLessThanOrEqualTo(COLUMN_LENGTH);
    }

    @Test
    void idsGeneratedInTheSameMillisecondDiffer() {
        final Set<String> ids = new HashSet<>();
        for (int i = 0; i < 10_000; i++) {
            ids.add(JournalEntryTransactionIdGenerator.generate(4321L, 765432L));
        }
        assertThat(ids).hasSize(10_000);
    }
}
