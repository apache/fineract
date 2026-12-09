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
package org.apache.fineract.portfolio.loanaccount.service;

import static org.apache.fineract.query.QMLoan.mLoan;
import static org.apache.fineract.query.QMLoanArrearsAging.mLoanArrearsAging;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLBindings;
import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.event.business.BusinessEventListener;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanDisbursalBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.api.TestReporter;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@TestInstance(Lifecycle.PER_CLASS)
@Import(LoanArrearsAgingServiceImpl.class)
class LoanArrearsAgingCurrentScheduleDeleteDatabaseTest extends QuerydslDatabaseTest {

    private static final long TARGET = 4701L;
    private static final long CONTROL = 4702L;
    private static final String TENANT = "arrears-test";
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 9);
    private static final LocalDate YESTERDAY = TODAY.minusDays(1);
    private static final MonetaryCurrency USD = new MonetaryCurrency("USD", 2, 1);

    private final LoanArrearsAgingService service;
    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;
    private final DataSource dataSource;

    @MockitoBean
    private BusinessEventNotifierService eventNotifier;
    @MockitoBean
    private DatabaseSpecificSQLGenerator sqlGenerator;

    private TransactionTemplate transaction;
    private boolean fixturesCommitted;
    private BusinessEventListener<LoanDisbursalBusinessEvent> disbursalListener;

    @BeforeAll
    void initialize(final TestReporter reporter) throws SQLException {
        transaction = new TransactionTemplate(transactionManager);
        final ArgumentCaptor<BusinessEventListener<LoanDisbursalBusinessEvent>> listener = ArgumentCaptor.captor();
        verify(eventNotifier).addPostBusinessEventListener(eq(LoanDisbursalBusinessEvent.class), listener.capture());
        disbursalListener = listener.getValue();
        try (Connection connection = dataSource.getConnection()) {
            reporter.publishEntry("Database", connection.getMetaData().getDatabaseProductName());
            reporter.publishEntry("Driver", connection.getMetaData().getDriverVersion());
        }
    }

    @BeforeEach
    void createLoans() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, TENANT, "Arrears test", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(Map.of(BusinessDateType.BUSINESS_DATE, TODAY));
        MoneyHelper.initializeTenantRoundingMode(TENANT, 4);
        transaction.executeWithoutResult(status -> {
            insertLoan(TARGET);
            insertLoan(CONTROL);
            insertArrears(CONTROL, BigDecimal.ONE);
        });
        fixturesCommitted = true;
    }

    @AfterEach
    void cleanUp() {
        try {
            if (fixturesCommitted) {
                transaction.executeWithoutResult(status -> {
                    queryFactory.delete(mLoanArrearsAging).where(mLoanArrearsAging.loanId.in(TARGET, CONTROL)).execute();
                    queryFactory.delete(mLoan).where(mLoan.id.in(TARGET, CONTROL)).execute();
                });
            }
        } finally {
            fixturesCommitted = false;
            MoneyHelper.clearCacheForTenant(TENANT);
            ThreadLocalContextUtil.reset();
        }
    }

    @Test
    void bindsOneLoanIdForEveryCurrentScheduleDelete() {
        for (final Long id : Arrays.asList(CONTROL, TARGET, null)) {
            final SQLBindings bindings = LoanArrearsAgingServiceImpl.currentScheduleArrearsDelete(queryFactory, id);
            assertThat(bindings.getSQL().replaceAll("\\s+", " ").trim())
                    .matches("(?i)delete from m_loan_arrears_aging where (?:m_loan_arrears_aging\\.)?loan_id = \\?");
            assertThat(bindings.getNullFriendlyBindings()).isEqualTo(Collections.singletonList(id));
        }
    }

    @Test
    void removesPaidArrearsOutsideATransactionAndExcludesInstallmentsDueToday() {
        transaction.executeWithoutResult(status -> insertArrears(TARGET, BigDecimal.TEN));
        final Loan loan = loan(TARGET);
        final LoanRepaymentScheduleInstallment paid = installment(loan, YESTERDAY, BigDecimal.TEN);
        paid.setPrincipalCompleted(BigDecimal.TEN);
        paid.setObligationsMet(true);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(paid, installment(loan, TODAY, BigDecimal.ONE)));

        service.updateLoanArrearsAgeingDetails(loan);

        transaction.executeWithoutResult(status -> assertOnlyControlHasArrears());
    }

    @Test
    void deletingAbsentArrearsSucceedsOnRepeatedCalls() {
        final Loan loan = loan(TARGET);
        transaction.executeWithoutResult(status -> assertOnlyControlHasArrears());
        service.updateLoanArrearsAgeingDetails(loan);
        transaction.executeWithoutResult(status -> assertOnlyControlHasArrears());
        service.updateLoanArrearsAgeingDetails(loan);
        transaction.executeWithoutResult(status -> assertOnlyControlHasArrears());
    }

    @Test
    void deletesArrearsInsertedAfterTheInitialCount() {
        final Loan loan = loan(TARGET);
        transaction.executeWithoutResult(status -> assertOnlyControlHasArrears());
        when(loan.getRepaymentScheduleInstallments()).thenAnswer(invocation -> {
            transaction.executeWithoutResult(status -> insertArrears(TARGET, BigDecimal.TEN));
            return List.of();
        });

        service.updateLoanArrearsAgeingDetails(loan);

        verify(loan).getRepaymentScheduleInstallments();
        transaction.executeWithoutResult(status -> assertOnlyControlHasArrears());
    }

    @Test
    void nullLoanAndNullLoanIdPreserveExistingArrears() {
        transaction.executeWithoutResult(status -> insertArrears(TARGET, BigDecimal.TEN));
        service.updateLoanArrearsAgeingDetails(null);
        service.updateLoanArrearsAgeingDetails(loan(null));
        transaction.executeWithoutResult(status -> {
            assertArrears(TARGET, BigDecimal.TEN);
            assertArrears(CONTROL, BigDecimal.ONE);
        });
    }

    @Test
    void insertsAndUpdatesArrearsForOutstandingPastInstallments() {
        final Loan loan = loan(TARGET);
        final LoanRepaymentScheduleInstallment overdue = installment(loan, YESTERDAY, BigDecimal.TEN);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(overdue));
        service.updateLoanArrearsAgeingDetails(loan);
        transaction.executeWithoutResult(status -> assertArrears(TARGET, BigDecimal.TEN));

        overdue.setPrincipalCompleted(BigDecimal.ONE);
        service.updateLoanArrearsAgeingDetails(loan);
        transaction.executeWithoutResult(status -> {
            assertArrears(TARGET, BigDecimal.valueOf(9));
            assertArrears(CONTROL, BigDecimal.ONE);
        });
    }

    @Test
    void rollingBackTheCallerRestoresDeletedArrears() {
        transaction.executeWithoutResult(status -> insertArrears(TARGET, BigDecimal.TEN));
        transaction.executeWithoutResult(status -> {
            service.updateLoanArrearsAgeingDetails(loan(TARGET));
            assertOnlyControlHasArrears();
            status.setRollbackOnly();
        });
        transaction.executeWithoutResult(status -> {
            assertArrears(TARGET, BigDecimal.TEN);
            assertArrears(CONTROL, BigDecimal.ONE);
        });
    }

    @Test
    void disbursementListenerDeletesUncommittedArrearsInThePublisherTransaction() {
        transaction.executeWithoutResult(status -> {
            insertArrears(TARGET, BigDecimal.TEN);
            disbursalListener.onBusinessEvent(new LoanDisbursalBusinessEvent(loan(TARGET)));
            assertOnlyControlHasArrears();
        });
        transaction.executeWithoutResult(status -> {
            assertOnlyControlHasArrears();
            assertThat(queryFactory.select(mLoan.id).from(mLoan).where(mLoan.id.eq(TARGET)).fetchOne()).isEqualTo(TARGET);
        });
    }

    private static Loan loan(final Long id) {
        final Loan loan = mock(Loan.class);
        when(loan.getId()).thenReturn(id);
        when(loan.getCurrency()).thenReturn(USD);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of());
        return loan;
    }

    private static LoanRepaymentScheduleInstallment installment(final Loan loan, final LocalDate due, final BigDecimal principal) {
        return new LoanRepaymentScheduleInstallment(loan, 1, due.minusMonths(1), due, principal, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, false, null);
    }

    private void insertLoan(final long id) {
        final Timestamp auditTime = Timestamp.valueOf(TODAY.atStartOfDay());
        queryFactory.insert(mLoan).set(mLoan.id, id).set(mLoan.accountNo, "arrears-" + id).set(mLoan.loanStatusId, 300)
                .set(mLoan.loanTypeEnum, 1).set(mLoan.currencyCode, "USD").set(mLoan.currencyDigits, 2)
                .set(mLoan.principalAmountProposed, BigDecimal.TEN).set(mLoan.principalAmount, BigDecimal.TEN)
                .set(mLoan.approvedPrincipal, BigDecimal.TEN).set(mLoan.netDisbursalAmount, BigDecimal.TEN).set(mLoan.interestMethodEnum, 0)
                .set(mLoan.repayEvery, 1).set(mLoan.repaymentPeriodFrequencyEnum, 2).set(mLoan.numberOfRepayments, 2)
                .set(mLoan.amortizationMethodEnum, 1).set(mLoan.createdBy, 1L).set(mLoan.createdOnUtc, auditTime)
                .set(mLoan.lastModifiedBy, 1L).set(mLoan.lastModifiedOnUtc, auditTime).execute();
    }

    private void insertArrears(final long id, final BigDecimal principal) {
        queryFactory.insert(mLoanArrearsAging).set(mLoanArrearsAging.loanId, id).set(mLoanArrearsAging.principalOverdueDerived, principal)
                .set(mLoanArrearsAging.interestOverdueDerived, BigDecimal.ZERO)
                .set(mLoanArrearsAging.feeChargesOverdueDerived, BigDecimal.ZERO)
                .set(mLoanArrearsAging.penaltyChargesOverdueDerived, BigDecimal.ZERO).set(mLoanArrearsAging.totalOverdueDerived, principal)
                .set(mLoanArrearsAging.overdueSinceDateDerived, Date.valueOf(YESTERDAY)).execute();
        assertArrears(id, principal);
    }

    private void assertOnlyControlHasArrears() {
        assertThat(queryFactory.select(mLoanArrearsAging.loanId).from(mLoanArrearsAging).where(mLoanArrearsAging.loanId.in(TARGET, CONTROL))
                .fetch()).containsExactly(CONTROL);
        assertArrears(CONTROL, BigDecimal.ONE);
    }

    private void assertArrears(final long id, final BigDecimal principal) {
        final Tuple row = queryFactory
                .select(mLoanArrearsAging.principalOverdueDerived, mLoanArrearsAging.interestOverdueDerived,
                        mLoanArrearsAging.feeChargesOverdueDerived, mLoanArrearsAging.penaltyChargesOverdueDerived,
                        mLoanArrearsAging.totalOverdueDerived, mLoanArrearsAging.overdueSinceDateDerived)
                .from(mLoanArrearsAging).where(mLoanArrearsAging.loanId.eq(id)).fetchOne();
        assertThat(row).isNotNull();
        assertThat(row.get(mLoanArrearsAging.principalOverdueDerived)).isEqualByComparingTo(principal);
        assertThat(row.get(mLoanArrearsAging.interestOverdueDerived)).isZero();
        assertThat(row.get(mLoanArrearsAging.feeChargesOverdueDerived)).isZero();
        assertThat(row.get(mLoanArrearsAging.penaltyChargesOverdueDerived)).isZero();
        assertThat(row.get(mLoanArrearsAging.totalOverdueDerived)).isEqualByComparingTo(principal);
        assertThat(row.get(mLoanArrearsAging.overdueSinceDateDerived)).isEqualTo(Date.valueOf(YESTERDAY));
    }
}
