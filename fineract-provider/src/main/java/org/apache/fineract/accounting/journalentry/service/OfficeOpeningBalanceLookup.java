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

import static org.apache.fineract.query.QAccGlJournalEntry.accGlJournalEntry;

import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.DatePath;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.core.types.dsl.Param;
import com.querydsl.sql.SQLExpressions;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.accounting.journalentry.domain.OfficeOpeningBalance;
import org.apache.fineract.accounting.journalentry.domain.OfficeOpeningBalanceProjection;
import org.apache.fineract.query.QAccGlJournalEntry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OfficeOpeningBalanceLookup {

    private final SQLQueryFactory queryFactory;

    @Transactional(readOnly = true)
    public List<OfficeOpeningBalance> find(final Long officeId, final LocalDate cutoff) {
        return openingBalancesQuery(officeId, cutoff).fetch();
    }

    SQLQuery<OfficeOpeningBalance> openingBalancesQuery(final Long officeId, final LocalDate cutoff) {
        final QAccGlJournalEntry dailyEntry = new QAccGlJournalEntry("dailyEntry");
        final QAccGlJournalEntry accountEntry = new QAccGlJournalEntry("accountEntry");
        final Path<Object> daily = Expressions.path(Object.class, "daily");
        final Path<Object> latest = Expressions.path(Object.class, "latest");
        final NumberPath<Long> dailyId = Expressions.numberPath(Long.class, daily, "id");
        final DatePath<Date> latestDate = Expressions.datePath(Date.class, latest, "latest_date");
        final Param<Date> before = new Param<>(Date.class, "cutoff");

        final SQLQuery<Long> dailyIds = SQLExpressions.select(dailyEntry.id.max().as("id")).from(dailyEntry)
                .where(dailyEntry.officeId.eq(officeId), dailyEntry.entryDate.lt(before))
                .groupBy(dailyEntry.accountId, dailyEntry.entryDate);
        final SQLQuery<Date> latestDates = SQLExpressions.select(accountEntry.entryDate.max().as("latest_date")).from(accountEntry)
                .where(accountEntry.officeId.eq(officeId), accountEntry.entryDate.lt(before)).groupBy(accountEntry.accountId);

        return queryFactory.select(new OfficeOpeningBalanceProjection()).from(accGlJournalEntry).innerJoin(dailyIds, daily)
                .on(dailyId.eq(accGlJournalEntry.id)).innerJoin(latestDates, latest).on(accGlJournalEntry.entryDate.eq(latestDate))
                .groupBy(accGlJournalEntry.id).orderBy(accGlJournalEntry.entryDate.desc()).limit(10000)
                .set(before, cutoff == null ? null : Date.valueOf(cutoff));
    }
}
