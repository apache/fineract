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
package org.apache.fineract.cob.savings;

import static org.apache.fineract.query.QMSavingsAccount.mSavingsAccount;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.cob.data.COBPartition;
import org.apache.fineract.cob.service.RetrieveIdService;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepository;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs the QueryDSL partition query of {@link RetrieveSavingsIdServiceImpl} and the native SQL it replaced against the
 * same database, and checks that both return the same partitions.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@TestInstance(Lifecycle.PER_CLASS)
@Import(RetrieveSavingsCOBPartitionsDatabaseTest.ServiceConfiguration.class)
class RetrieveSavingsCOBPartitionsDatabaseTest extends QuerydslDatabaseTest {

    private static final String NATIVE_SQL = """
            select min(id) as min, max(id) as max, page, count(id) as count from
              (select floor(((row_number() over(order by id))-1) / :pageSize) as page, t.* from
                  (select id from m_savings_account where status_enum in (:statusIds)
                   and (last_closed_business_date = :businessDate or last_closed_business_date is null) order by id) t) t2
            group by page
            order by page""";
    private static final String NATIVE_CATCH_UP_SQL = """
            select min(id) as min, max(id) as max, page, count(id) as count from
              (select floor(((row_number() over(order by id))-1) / :pageSize) as page, t.* from
                  (select id from m_savings_account where status_enum in (:statusIds)
                   and last_closed_business_date = :businessDate order by id) t) t2
            group by page
            order by page""";

    private static final LocalDate BUSINESS_DATE = LocalDate.parse("2025-06-15");
    private static final Date COB_DATE = Date.valueOf("2025-06-14");
    private static final Date OTHER_DATE = Date.valueOf("2025-06-10");
    private static final Timestamp CREATED_ON = Timestamp.valueOf("2025-06-15 12:00:00");
    private static final long FIRST_ID = 301L;
    private static final long LAST_ID = 315L;

    private final SQLQueryFactory queryFactory;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    private final PlatformTransactionManager transactionManager;
    private final RetrieveSavingsIdService retrieveSavingsIdService;

    @Configuration
    static class ServiceConfiguration {

        @Bean
        RetrieveSavingsIdService retrieveSavingsIdService(final SQLQueryFactory queryFactory) {
            return new RetrieveSavingsIdServiceImpl(mock(SavingsAccountRepository.class), queryFactory);
        }
    }

    @BeforeAll
    void insertFixtures() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            insertSavingsAccount(301L, 300, COB_DATE);
            insertSavingsAccount(302L, 300, COB_DATE);
            insertSavingsAccount(303L, 100, COB_DATE);
            insertSavingsAccount(304L, 300, null);
            insertSavingsAccount(305L, 200, COB_DATE);
            insertSavingsAccount(306L, 600, COB_DATE);
            insertSavingsAccount(307L, 303, COB_DATE);
            insertSavingsAccount(308L, 300, OTHER_DATE);
            insertSavingsAccount(309L, 304, null);
            insertSavingsAccount(310L, 300, COB_DATE);
            insertSavingsAccount(311L, 800, null);
            insertSavingsAccount(312L, 300, COB_DATE);
            insertSavingsAccount(313L, 100, null);
            insertSavingsAccount(314L, 300, COB_DATE);
            insertSavingsAccount(315L, 304, COB_DATE);
        });
    }

    @AfterAll
    void deleteFixtures() {
        new TransactionTemplate(transactionManager).executeWithoutResult(
                status -> queryFactory.delete(mSavingsAccount).where(mSavingsAccount.id.between(FIRST_ID, LAST_ID)).execute());
    }

    @ParameterizedTest
    @CsvSource({ "false, 1", "false, 2", "false, 3", "false, 4", "false, 100", "true, 1", "true, 2", "true, 3", "true, 4", "true, 100" })
    void returnsTheSamePartitionsAsTheNativeQuery(final boolean isCatchUp, final int partitionSize) {
        final List<COBPartition> expected = nativePartitions(isCatchUp, partitionSize);

        final List<COBPartition> actual = retrieveSavingsIdService.retrieveSavingsCOBPartitions(1L, BUSINESS_DATE, isCatchUp,
                partitionSize);

        assertThat(expected).isNotEmpty();
        assertThat(actual).isEqualTo(expected);
    }

    private List<COBPartition> nativePartitions(final boolean isCatchUp, final int partitionSize) {
        final MapSqlParameterSource parameters = new MapSqlParameterSource();
        parameters.addValue("pageSize", partitionSize);
        parameters.addValue("statusIds", List.of(100, 200, 300, 303, 304));
        parameters.addValue("businessDate", BUSINESS_DATE.minusDays(1));
        return namedParameterJdbcTemplate.query(isCatchUp ? NATIVE_CATCH_UP_SQL : NATIVE_SQL, parameters, RetrieveIdService::mapRow);
    }

    private void insertSavingsAccount(final long id, final int statusEnum, final Date lastClosedBusinessDate) {
        queryFactory.insert(mSavingsAccount).set(mSavingsAccount.id, id).set(mSavingsAccount.accountNo, "cob-partition-" + id)
                .set(mSavingsAccount.statusEnum, statusEnum).set(mSavingsAccount.subStatusEnum, 0)
                .set(mSavingsAccount.lastClosedBusinessDate, lastClosedBusinessDate).set(mSavingsAccount.accountTypeEnum, 1)
                .set(mSavingsAccount.depositTypeEnum, 100).set(mSavingsAccount.submittedonDate, COB_DATE)
                .set(mSavingsAccount.currencyCode, "USD").set(mSavingsAccount.currencyDigits, 2)
                .set(mSavingsAccount.nominalAnnualInterestRate, BigDecimal.ZERO).set(mSavingsAccount.interestCompoundingPeriodEnum, 1)
                .set(mSavingsAccount.interestPostingPeriodEnum, 4).set(mSavingsAccount.interestCalculationTypeEnum, 1)
                .set(mSavingsAccount.interestCalculationDaysInYearTypeEnum, 365).set(mSavingsAccount.allowOverdraft, false)
                .set(mSavingsAccount.enforceMinRequiredBalance, false).set(mSavingsAccount.withholdTax, false)
                .set(mSavingsAccount.isLienAllowed, false).set(mSavingsAccount.accountBalanceDerived, BigDecimal.ZERO)
                .set(mSavingsAccount.version, 1).set(mSavingsAccount.createdBy, 1L).set(mSavingsAccount.createdOnUtc, CREATED_ON)
                .set(mSavingsAccount.lastModifiedBy, 1L).set(mSavingsAccount.lastModifiedOnUtc, CREATED_ON).execute();
    }
}
