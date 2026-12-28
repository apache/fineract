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

import java.math.BigInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Generates the transaction id of journal entries that do not belong to a portfolio transaction: the hexadecimal form
 * of the digits {@code <epoch millis><user id><office id>}.
 * <p>
 * The digits can exceed the range of a {@code long} (a 13-digit time leaves room for only 6 digits of user and office
 * id), hence {@link BigInteger}. Even the largest user and office ids give at most 43 characters, within the 50 of
 * {@code acc_gl_journal_entry.transaction_id}.
 */
public final class JournalEntryTransactionIdGenerator {

    private static final AtomicLong LAST_TIME = new AtomicLong();

    private JournalEntryTransactionIdGenerator() {}

    public static String generate(final Long userId, final Long officeId) {
        // never the same time twice, so that ids generated within one millisecond differ
        final long time = LAST_TIME.updateAndGet(last -> Math.max(last + 1, System.currentTimeMillis()));
        return toTransactionId(time, userId, officeId);
    }

    static String toTransactionId(final long time, final Long userId, final Long officeId) {
        return new BigInteger(String.valueOf(time) + userId + officeId).toString(16);
    }
}
