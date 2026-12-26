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

import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.Param;
import com.querydsl.sql.SQLExpressions;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.dml.SQLUpdateClause;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.accounting.common.AccountingEnumerations;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.journalentry.api.JournalEntryJsonInputParams;
import org.apache.fineract.accounting.journalentry.data.JournalEntryData;
import org.apache.fineract.accounting.journalentry.data.JournalEntryDataValidator;
import org.apache.fineract.accounting.journalentry.data.OfficeAccountOpeningBalance;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.accounting.journalentry.domain.OfficeAccountOpeningBalanceProjection;
import org.apache.fineract.accounting.journalentry.domain.OfficeOpeningBalance;
import org.apache.fineract.accounting.journalentry.domain.OfficeOpeningBalanceProjection;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.query.QAccGlJournalEntry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class JournalEntryRunningBalanceUpdateServiceImpl implements JournalEntryRunningBalanceUpdateService {

    private final JdbcTemplate jdbcTemplate;

    private final SQLQueryFactory queryFactory;

    private final OfficeRepositoryWrapper officeRepositoryWrapper;

    private final JournalEntryDataValidator dataValidator;

    private final FromJsonHelper fromApiJsonHelper;

    private final GLJournalEntryMapper entryMapper = new GLJournalEntryMapper();

    private final PlatformSecurityContext platformSecurityContext;

    @Override
    @Transactional
    public void updateRunningBalance() {
        final QAccGlJournalEntry je = new QAccGlJournalEntry("je");
        final Date entityDate = this.queryFactory.select(je.entryDate.min()).from(je).where(je.isRunningBalanceCalculated.isFalse())
                .fetchOne();
        updateOrganizationRunningBalance(entityDate == null ? null : entityDate.toLocalDate());
    }

    @Override
    @Transactional
    public CommandProcessingResult updateOfficeRunningBalance(JsonCommand command) {
        this.dataValidator.validateForUpdateRunningBalance(command);
        final Long officeId = this.fromApiJsonHelper.extractLongNamed(JournalEntryJsonInputParams.OFFICE_ID.getValue(),
                command.parsedJson());
        CommandProcessingResultBuilder commandProcessingResultBuilder = new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId());
        if (officeId == null) {
            updateRunningBalance();
        } else {
            this.officeRepositoryWrapper.findOneWithNotFoundDetection(officeId);
            final QAccGlJournalEntry je = new QAccGlJournalEntry("je");
            final Date entityDate = this.queryFactory.select(je.entryDate.min()).from(je)
                    .where(je.isRunningBalanceCalculated.isFalse(), je.officeId.eq(officeId)).fetchOne();
            updateRunningBalance(officeId, entityDate == null ? null : entityDate.toLocalDate());
            commandProcessingResultBuilder.withOfficeId(officeId);
        }
        return commandProcessingResultBuilder.build();
    }

    /**
     * Returns, for each account, the organization running balance of its latest journal entry before the given date:
     * the latest entry date wins, and the highest id wins within that date. Both conditions use grouped, uncorrelated
     * subqueries, the same shape as the legacy SQL, so each is evaluated once rather than per row.
     */
    Map<Long, BigDecimal> findOrganizationRunningBalances(final LocalDate entityDate) {
        final Map<Long, BigDecimal> runningBalances = new HashMap<>();
        if (entityDate == null) {
            return runningBalances;

        }
        final Date cutoff = Date.valueOf(entityDate);
        final QAccGlJournalEntry je = new QAccGlJournalEntry("je");
        final QAccGlJournalEntry latestDay = new QAccGlJournalEntry("latest_day");
        final QAccGlJournalEntry sameDay = new QAccGlJournalEntry("same_day");
        final SQLQuery<Tuple> latestDayPerAccount = SQLExpressions.select(latestDay.accountId, latestDay.entryDate.max()).from(latestDay)
                .where(latestDay.entryDate.lt(cutoff)).groupBy(latestDay.accountId);
        final SQLQuery<Long> latestIdPerAccountAndDay = SQLExpressions.select(sameDay.id.max()).from(sameDay)
                .where(sameDay.entryDate.lt(cutoff)).groupBy(sameDay.accountId, sameDay.entryDate);
        final List<Tuple> rows = queryFactory.select(je.accountId, je.organizationRunningBalance).from(je)
                .where(je.id.in(latestIdPerAccountAndDay), Expressions.list(je.accountId, je.entryDate).in(latestDayPerAccount)).fetch();
        for (final Tuple row : rows) {
            runningBalances.put(row.get(je.accountId), row.get(je.organizationRunningBalance));
        }
        return runningBalances;
    }

    private void updateOrganizationRunningBalance(LocalDate entityDate) {
        final Map<Long, BigDecimal> runningBalanceMap = findOrganizationRunningBalances(entityDate);
        Map<Long, Map<Long, BigDecimal>> officesRunningBalance = new HashMap<>();

        for (final OfficeAccountOpeningBalance openingBalance : officeOpeningBalances(entityDate)) {
            officesRunningBalance.computeIfAbsent(openingBalance.officeId(), key -> new HashMap<>()).put(openingBalance.accountId(),
                    openingBalance.balance());
        }

        List<JournalEntryData> entryDataList = jdbcTemplate.query(entryMapper.organizationRunningBalanceSchema(), entryMapper, entityDate);
        if (entryDataList.size() > 0) {
            // run a batch update of 1000 SQL statements at a time
            final int batchUpdateSize = 1000;
            int batchIndex = 0;
            final QAccGlJournalEntry glJournalEntry = new QAccGlJournalEntry("glJournalEntry");
            SQLUpdateClause update = null;

            for (int index = 0; index < entryDataList.size(); index++) {
                JournalEntryData entryData = entryDataList.get(index);
                Map<Long, BigDecimal> officeRunningBalanceMap;
                if (officesRunningBalance.containsKey(entryData.getOfficeId())) {
                    officeRunningBalanceMap = officesRunningBalance.get(entryData.getOfficeId());
                } else {
                    officeRunningBalanceMap = new HashMap<>();
                    officesRunningBalance.put(entryData.getOfficeId(), officeRunningBalanceMap);
                }
                BigDecimal officeRunningBalance = calculateRunningBalance(entryData, officeRunningBalanceMap);
                BigDecimal runningBalance = calculateRunningBalance(entryData, runningBalanceMap);

                if (update == null) {
                    update = this.queryFactory.update(glJournalEntry);
                }

                update.set(glJournalEntry.isRunningBalanceCalculated, true).set(glJournalEntry.organizationRunningBalance, runningBalance)
                        .set(glJournalEntry.officeRunningBalance, officeRunningBalance)
                        .set(glJournalEntry.lastModifiedBy, platformSecurityContext.authenticatedUser().getId())
                        .set(glJournalEntry.lastModifiedOnUtc, Timestamp.from(DateUtils.getAuditOffsetDateTime().toInstant()))
                        .where(glJournalEntry.id.eq(entryData.getId())).addBatch();

                batchIndex++;
                if (batchIndex == batchUpdateSize || index == entryDataList.size() - 1) {
                    update.execute();
                    // reset batch counter and clear update builder reference
                    batchIndex = 0;
                    update = null;
                }
            }
        }

    }

    List<OfficeAccountOpeningBalance> officeOpeningBalances(final LocalDate entityDate) {
        final QAccGlJournalEntry dailyEntries = new QAccGlJournalEntry("dailyEntries");
        final QAccGlJournalEntry latestEntries = new QAccGlJournalEntry("latestEntries");
        final Param<Date> cutoff = new Param<>(Date.class, "cutoff");

        final SQLQuery<Long> dailyEntryIds = SQLExpressions.select(dailyEntries.id.max()).from(dailyEntries)
                .where(dailyEntries.entryDate.lt(cutoff)).groupBy(dailyEntries.officeId, dailyEntries.accountId, dailyEntries.entryDate);
        final SQLQuery<Tuple> latestDates = SQLExpressions
                .select(latestEntries.officeId, latestEntries.accountId, latestEntries.entryDate.max()).from(latestEntries)
                .where(latestEntries.entryDate.lt(cutoff)).groupBy(latestEntries.officeId, latestEntries.accountId);

        return queryFactory.select(new OfficeAccountOpeningBalanceProjection()).from(accGlJournalEntry)
                .where(accGlJournalEntry.id.in(dailyEntryIds), Expressions
                        .list(accGlJournalEntry.officeId, accGlJournalEntry.accountId, accGlJournalEntry.entryDate).in(latestDates))
                .set(cutoff, entityDate == null ? null : Date.valueOf(entityDate)).fetch();
    }

    SQLQuery<OfficeOpeningBalance> openingBalancesQuery(final Long officeId, final LocalDate cutoff) {
        final QAccGlJournalEntry dailyEntry = new QAccGlJournalEntry("dailyEntry");
        final QAccGlJournalEntry accountEntry = new QAccGlJournalEntry("accountEntry");
        final Param<Date> before = new Param<>(Date.class, "cutoff");

        final SQLQuery<Long> latestIdPerAccountAndDay = SQLExpressions.select(dailyEntry.id.max()).from(dailyEntry)
                .where(dailyEntry.officeId.eq(officeId), dailyEntry.entryDate.lt(before))
                .groupBy(dailyEntry.accountId, dailyEntry.entryDate);
        final SQLQuery<Tuple> latestDayPerAccount = SQLExpressions.select(accountEntry.accountId, accountEntry.entryDate.max())
                .from(accountEntry).where(accountEntry.officeId.eq(officeId), accountEntry.entryDate.lt(before))
                .groupBy(accountEntry.accountId);

        return queryFactory.select(new OfficeOpeningBalanceProjection()).from(accGlJournalEntry)
                .where(accGlJournalEntry.id.in(latestIdPerAccountAndDay),
                        Expressions.list(accGlJournalEntry.accountId, accGlJournalEntry.entryDate).in(latestDayPerAccount))
                .set(before, cutoff == null ? null : Date.valueOf(cutoff));
    }

    private void updateRunningBalance(final Long officeId, final LocalDate entityDate) {
        final Map<Long, BigDecimal> runningBalanceMap = new HashMap<>(5);
        for (final OfficeOpeningBalance openingBalance : openingBalancesQuery(officeId, entityDate).fetch()) {
            runningBalanceMap.put(openingBalance.accountId(), openingBalance.balance());
        }
        List<JournalEntryData> entryDataList = jdbcTemplate.query(entryMapper.officeRunningBalanceSchema(), entryMapper, officeId,
                entityDate);
        final QAccGlJournalEntry je = new QAccGlJournalEntry("je");
        final SQLUpdateClause update = this.queryFactory.update(je);
        for (JournalEntryData entryData : entryDataList) {
            BigDecimal runningBalance = calculateRunningBalance(entryData, runningBalanceMap);
            update.set(je.officeRunningBalance, runningBalance).set(je.lastModifiedBy, platformSecurityContext.authenticatedUser().getId())
                    .set(je.lastModifiedOnUtc, Timestamp.from(DateUtils.getAuditOffsetDateTime().toInstant()))
                    .where(je.id.eq(entryData.getId())).addBatch();
        }
        if (!update.isEmpty()) {
            update.execute();
        }
    }

    private BigDecimal calculateRunningBalance(JournalEntryData entry, Map<Long, BigDecimal> runningBalanceMap) {
        BigDecimal runningBalance = BigDecimal.ZERO;
        if (runningBalanceMap.containsKey(entry.getGlAccountId())) {
            runningBalance = runningBalanceMap.get(entry.getGlAccountId());
        }
        GLAccountType accountType = GLAccountType.fromInt(entry.getGlAccountType().getId().intValue());
        JournalEntryType entryType = JournalEntryType.fromInt(entry.getEntryType().getId().intValue());
        boolean isIncrease = false;
        switch (accountType) {
            case ASSET:
            case EXPENSE:
                if (entryType.isDebitType()) {
                    isIncrease = true;
                }
            break;
            case EQUITY:
            case INCOME:
            case LIABILITY:
                if (entryType.isCreditType()) {
                    isIncrease = true;
                }
            break;
        }
        if (isIncrease) {
            runningBalance = runningBalance.add(entry.getAmount());
        } else {
            runningBalance = runningBalance.subtract(entry.getAmount());
        }
        runningBalanceMap.put(entry.getGlAccountId(), runningBalance);
        return runningBalance;
    }

    private static final class GLJournalEntryMapper implements RowMapper<JournalEntryData> {

        private String officeRunningBalanceSchema() {
            return "select je.id as id,je.account_id as glAccountId,je.type_enum as entryType,je.amount as amount, "
                    + "glAccount.classification_enum as classification,je.office_id as officeId "
                    + "from acc_gl_journal_entry je , acc_gl_account glAccount " + "where je.account_id = glAccount.id "
                    + "and je.office_id=? and je.entry_date >= ? order by je.entry_date,je.id";
        }

        private String organizationRunningBalanceSchema() {
            return "select je.id as id,je.account_id as glAccountId," + "je.type_enum as entryType,je.amount as amount, "
                    + "glAccount.classification_enum as classification,je.office_id as officeId  "
                    + "from acc_gl_journal_entry je , acc_gl_account glAccount " + "where je.account_id = glAccount.id "
                    + "and je.entry_date >= ? order by je.entry_date,je.id";
        }

        @Override
        public JournalEntryData mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum) throws SQLException {

            final Long id = rs.getLong("id");
            final Long glAccountId = rs.getLong("glAccountId");
            final Long officeId = rs.getLong("officeId");
            final int accountTypeId = JdbcSupport.getInteger(rs, "classification");
            final EnumOptionData accountType = AccountingEnumerations.gLAccountType(accountTypeId);
            final BigDecimal amount = rs.getBigDecimal("amount");
            final int entryTypeId = JdbcSupport.getInteger(rs, "entryType");
            final EnumOptionData entryType = AccountingEnumerations.journalEntryType(entryTypeId);

            return new JournalEntryData(id, officeId, null, null, glAccountId, null, accountType, null, entryType, amount, null, null, null,
                    null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        }
    }

}
