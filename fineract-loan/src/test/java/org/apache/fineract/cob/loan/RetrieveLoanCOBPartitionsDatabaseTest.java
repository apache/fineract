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
package org.apache.fineract.cob.loan;

import static org.apache.fineract.query.QMLoan.mLoan;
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
import org.apache.fineract.cob.service.RetrieveLoanIdService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepository;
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
 * Runs the QueryDSL partition query of {@link RetrieveAllNonClosedIdServiceImpl} and the native SQL it replaced against
 * the same database, and checks that both return the same partitions.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@TestInstance(Lifecycle.PER_CLASS)
@Import(RetrieveLoanCOBPartitionsDatabaseTest.ServiceConfiguration.class)
class RetrieveLoanCOBPartitionsDatabaseTest extends QuerydslDatabaseTest {

    private static final String NATIVE_SQL = """
            select min(id) as min, max(id) as max, page, count(id) as count from
              (select floor(((row_number() over(order by id))-1) / :pageSize) as page, t.* from
                  (select id from m_loan where loan_status_id in (:statusIds)
                   and (last_closed_business_date = :businessDate or last_closed_business_date is null) order by id) t) t2
            group by page
            order by page""";
    private static final String NATIVE_CATCH_UP_SQL = """
            select min(id) as min, max(id) as max, page, count(id) as count from
              (select floor(((row_number() over(order by id))-1) / :pageSize) as page, t.* from
                  (select id from m_loan where loan_status_id in (:statusIds)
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
    private final RetrieveLoanIdService retrieveLoanIdService;

    @Configuration
    static class ServiceConfiguration {

        @Bean
        RetrieveLoanIdService retrieveLoanIdService(final SQLQueryFactory queryFactory) {
            return new RetrieveAllNonClosedIdServiceImpl(mock(LoanRepository.class), queryFactory);
        }
    }

    @BeforeAll
    void insertFixtures() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            insertLoan(301L, 300, COB_DATE);
            insertLoan(302L, 300, COB_DATE);
            insertLoan(303L, 100, COB_DATE);
            insertLoan(304L, 300, null);
            insertLoan(305L, 200, COB_DATE);
            insertLoan(306L, 600, COB_DATE);
            insertLoan(307L, 303, COB_DATE);
            insertLoan(308L, 300, OTHER_DATE);
            insertLoan(309L, 304, null);
            insertLoan(310L, 300, COB_DATE);
            insertLoan(311L, 700, null);
            insertLoan(312L, 300, COB_DATE);
            insertLoan(313L, 100, null);
            insertLoan(314L, 300, COB_DATE);
            insertLoan(315L, 304, COB_DATE);
        });
    }

    @AfterAll
    void deleteFixtures() {
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> queryFactory.delete(mLoan).where(mLoan.id.between(FIRST_ID, LAST_ID)).execute());
    }

    @ParameterizedTest
    @CsvSource({ "false, 1", "false, 2", "false, 3", "false, 4", "false, 100", "true, 1", "true, 2", "true, 3", "true, 4", "true, 100" })
    void returnsTheSamePartitionsAsTheNativeQuery(final boolean isCatchUp, final int partitionSize) {
        final List<COBPartition> expected = nativePartitions(isCatchUp, partitionSize);

        final List<COBPartition> actual = retrieveLoanIdService.retrieveLoanCOBPartitions(1L, BUSINESS_DATE, isCatchUp, partitionSize);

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

    private void insertLoan(final long id, final int loanStatusId, final Date lastClosedBusinessDate) {
        queryFactory.insert(mLoan).set(mLoan.id, id).set(mLoan.accountNo, "cob-partition-" + id).set(mLoan.loanStatusId, loanStatusId)
                .set(mLoan.lastClosedBusinessDate, lastClosedBusinessDate).set(mLoan.loanTypeEnum, 1).set(mLoan.currencyCode, "USD")
                .set(mLoan.currencyDigits, 2).set(mLoan.principalAmountProposed, BigDecimal.TEN).set(mLoan.principalAmount, BigDecimal.TEN)
                .set(mLoan.approvedPrincipal, BigDecimal.TEN).set(mLoan.netDisbursalAmount, BigDecimal.TEN).set(mLoan.interestMethodEnum, 0)
                .set(mLoan.repayEvery, 1).set(mLoan.repaymentPeriodFrequencyEnum, 2).set(mLoan.numberOfRepayments, 1)
                .set(mLoan.amortizationMethodEnum, 1).set(mLoan.createdBy, 1L).set(mLoan.createdOnUtc, CREATED_ON)
                .set(mLoan.lastModifiedBy, 1L).set(mLoan.lastModifiedOnUtc, CREATED_ON).execute();
    }
}
