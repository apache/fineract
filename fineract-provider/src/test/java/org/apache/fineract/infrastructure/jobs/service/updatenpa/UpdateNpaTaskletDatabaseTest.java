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
package org.apache.fineract.infrastructure.jobs.service.updatenpa;

import static org.apache.fineract.portfolio.loanaccount.domain.LoanStatus.ACTIVE;
import static org.apache.fineract.portfolio.loanaccount.domain.LoanStatus.APPROVED;
import static org.apache.fineract.portfolio.loanaccount.domain.LoanStatus.CLOSED_OBLIGATIONS_MET;
import static org.apache.fineract.query.QMLoan.mLoan;
import static org.apache.fineract.query.QMLoanArrearsAging.mLoanArrearsAging;
import static org.apache.fineract.query.QMProductLoan.mProductLoan;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import({ UpdateNpaTasklet.class, UpdateNpaTaskletDatabaseTest.SqlConfiguration.class })
class UpdateNpaTaskletDatabaseTest extends QuerydslDatabaseTest {

    private static final Timestamp ORIGINAL_TIME = Timestamp.valueOf("2025-06-15 12:00:00");
    private static final Timestamp RESET_TIME = Timestamp.valueOf("2025-06-16 12:00:00");
    private static final long ORIGINAL_USER = 1L;
    private static final long RESET_USER = 2L;
    private static final long AUTOMATIC_RESET = 165_001L;
    private static final long RESET_AFTER_ARREARS = 165_002L;
    private static final long NO_NPA_THRESHOLD = 165_003L;

    private final SQLQueryFactory queryFactory;
    private final UpdateNpaTasklet tasklet;

    @MockitoBean
    private PlatformSecurityContext context;

    @Test
    @Transactional
    void resetsEligibleLoansAndUpdatesBothAuditFields() {
        insertProduct(AUTOMATIC_RESET, "NPA1", 30, false);
        insertProduct(RESET_AFTER_ARREARS, "NPA2", 30, true);
        insertProduct(NO_NPA_THRESHOLD, "NPA3", null, true);

        insertLoan(165_011L, ACTIVE, AUTOMATIC_RESET, true);
        insertArrears(165_011L, Date.valueOf("2025-06-01"));
        insertLoan(165_012L, APPROVED, AUTOMATIC_RESET, true);
        insertLoan(165_013L, ACTIVE, RESET_AFTER_ARREARS, true);
        insertLoan(165_014L, CLOSED_OBLIGATIONS_MET, RESET_AFTER_ARREARS, true);
        insertArrears(165_014L, null);
        insertLoan(165_015L, ACTIVE, RESET_AFTER_ARREARS, true);
        insertArrears(165_015L, Date.valueOf("2025-06-01"));
        insertLoan(165_016L, ACTIVE, NO_NPA_THRESHOLD, true);
        insertLoan(165_017L, ACTIVE, AUTOMATIC_RESET, false);
        insertLoan(165_018L, ACTIVE, null, true);

        assertThat(tasklet.resetNpa(RESET_USER, RESET_TIME)).isEqualTo(4);
        var loans = queryFactory.select(mLoan.id, mLoan.isNpa, mLoan.lastModifiedBy, mLoan.lastModifiedOnUtc).from(mLoan)
                .where(mLoan.id.in(List.of(165_011L, 165_012L, 165_013L, 165_014L, 165_015L, 165_016L, 165_017L, 165_018L)))
                .orderBy(mLoan.id.asc()).fetch();
        assertThat(loans).extracting(row -> row.get(mLoan.id), row -> row.get(mLoan.isNpa), row -> row.get(mLoan.lastModifiedBy),
                row -> row.get(mLoan.lastModifiedOnUtc)).containsExactly(tuple(165_011L, false, RESET_USER, RESET_TIME),
                        tuple(165_012L, true, ORIGINAL_USER, ORIGINAL_TIME), tuple(165_013L, false, RESET_USER, RESET_TIME),
                        tuple(165_014L, false, RESET_USER, RESET_TIME), tuple(165_015L, true, ORIGINAL_USER, ORIGINAL_TIME),
                        tuple(165_016L, true, ORIGINAL_USER, ORIGINAL_TIME), tuple(165_017L, false, RESET_USER, RESET_TIME),
                        tuple(165_018L, true, ORIGINAL_USER, ORIGINAL_TIME));
    }

    @Test
    @Transactional
    void canMarkAnOverdueLoanAgainAfterResettingItInTheSameTransaction() throws Exception {
        insertProduct(AUTOMATIC_RESET, "NPA1", 30, false);
        insertLoan(165_011L, ACTIVE, AUTOMATIC_RESET, true);
        insertArrears(165_011L, Date.valueOf("2025-04-01"));
        insertLoan(165_012L, ACTIVE, AUTOMATIC_RESET, true);
        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(RESET_USER);
        when(context.getAuthenticatedUserIfPresent()).thenReturn(user);
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2025, 6, 16)));
        try {
            tasklet.execute(null, null);
            var flags = queryFactory.select(mLoan.isNpa).from(mLoan).where(mLoan.id.in(165_011L, 165_012L)).orderBy(mLoan.id.asc()).fetch();
            assertThat(flags).containsExactly(true, false);
        } finally {
            ThreadLocalContextUtil.reset();
        }
    }

    private void insertProduct(long id, String name, Integer threshold, boolean resetAfterArrears) {
        queryFactory.insert(mProductLoan).set(mProductLoan.id, id).set(mProductLoan.shortName, name).set(mProductLoan.name, name)
                .set(mProductLoan.currencyCode, "USD").set(mProductLoan.currencyDigits, 2).set(mProductLoan.interestMethodEnum, 0)
                .set(mProductLoan.repayEvery, 1).set(mProductLoan.repaymentPeriodFrequencyEnum, 2).set(mProductLoan.numberOfRepayments, 5)
                .set(mProductLoan.amortizationMethodEnum, 1).set(mProductLoan.accountingType, 1)
                .set(mProductLoan.overdueDaysForNpa, threshold)
                .set(mProductLoan.accountMovesOutOfNpaOnlyOnArrearsCompletion, resetAfterArrears).execute();
    }

    private void insertLoan(long id, LoanStatus status, Long productId, boolean isNpa) {
        queryFactory.insert(mLoan).set(mLoan.id, id).set(mLoan.accountNo, "npa-" + id).set(mLoan.loanStatusId, status.getValue())
                .set(mLoan.loanTypeEnum, 1).set(mLoan.currencyCode, "USD").set(mLoan.currencyDigits, 2)
                .set(mLoan.principalAmountProposed, BigDecimal.TEN).set(mLoan.principalAmount, BigDecimal.TEN)
                .set(mLoan.approvedPrincipal, BigDecimal.TEN).set(mLoan.netDisbursalAmount, BigDecimal.TEN).set(mLoan.interestMethodEnum, 0)
                .set(mLoan.repayEvery, 1).set(mLoan.repaymentPeriodFrequencyEnum, 2).set(mLoan.numberOfRepayments, 5)
                .set(mLoan.amortizationMethodEnum, 1).set(mLoan.createdBy, ORIGINAL_USER).set(mLoan.createdOnUtc, ORIGINAL_TIME)
                .set(mLoan.lastModifiedBy, ORIGINAL_USER).set(mLoan.lastModifiedOnUtc, ORIGINAL_TIME).set(mLoan.productId, productId)
                .set(mLoan.isNpa, isNpa).set(mLoan.principalRepaidDerived, BigDecimal.ZERO)
                .set(mLoan.principalWrittenoffDerived, BigDecimal.ZERO).set(mLoan.interestRepaidDerived, BigDecimal.ZERO)
                .set(mLoan.interestWaivedDerived, BigDecimal.ZERO).set(mLoan.feeChargesRepaidDerived, BigDecimal.ZERO)
                .set(mLoan.feeChargesWaivedDerived, BigDecimal.ZERO).set(mLoan.penaltyChargesRepaidDerived, BigDecimal.ZERO)
                .set(mLoan.penaltyChargesWaivedDerived, BigDecimal.ZERO).execute();
    }

    private void insertArrears(long loanId, Date overdueSince) {
        queryFactory.insert(mLoanArrearsAging).set(mLoanArrearsAging.loanId, loanId)
                .set(mLoanArrearsAging.overdueSinceDateDerived, overdueSince).execute();
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableTransactionManagement(proxyTargetClass = true)
    static class SqlConfiguration {

        @Bean
        DatabaseTypeResolver databaseTypeResolver(@Value("${spring.datasource.platform}") String platform) {
            DatabaseTypeResolver resolver = mock(DatabaseTypeResolver.class);
            when(resolver.isPostgreSQL()).thenReturn("postgresql".equals(platform));
            when(resolver.isMySQL()).thenReturn("mysql".equals(platform));
            return resolver;
        }

        @Bean
        DatabaseSpecificSQLGenerator sqlGenerator(DatabaseTypeResolver resolver) {
            return new DatabaseSpecificSQLGenerator(resolver, mock(RoutingDataSource.class));
        }
    }
}
