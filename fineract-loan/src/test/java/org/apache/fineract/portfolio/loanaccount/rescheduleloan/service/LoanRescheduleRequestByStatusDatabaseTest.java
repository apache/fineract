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
package org.apache.fineract.portfolio.loanaccount.rescheduleloan.service;

import static org.apache.fineract.query.QMLoan.mLoan;
import static org.apache.fineract.query.QMLoanRescheduleRequest.mLoanRescheduleRequest;
import static org.apache.fineract.query.QMLoanRescheduleRequestTermVariationsMapping.mLoanRescheduleRequestTermVariationsMapping;
import static org.apache.fineract.query.QMLoanTermVariations.mLoanTermVariations;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.data.LoanTermVariationsData;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.exception.LoanNotFoundException;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.data.LoanRescheduleRequestData;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.api.TestReporter;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@TestInstance(Lifecycle.PER_CLASS)
@Import(LoanRescheduleRequestReadPlatformServiceImpl.class)
class LoanRescheduleRequestByStatusDatabaseTest extends QuerydslDatabaseTest {

    private static final long LOAN_ID = 4401L;
    private static final long OTHER_LOAN_ID = 4402L;
    private static final long APPROVED = 4411L;
    private static final long PENDING = 4412L;
    private static final long ALSO_PENDING = 4413L;
    private static final long WITHOUT_VARIATIONS = 4414L;
    private static final long OTHER_APPROVED = 4415L;
    private static final List<Long> LOANS = List.of(LOAN_ID, OTHER_LOAN_ID);
    private static final LocalDate REQUEST_DATE = LocalDate.of(2026, 3, 1);

    private final LoanRescheduleRequestReadPlatformService service;
    private final SQLQueryFactory queryFactory;
    private final DataSource dataSource;
    private final PlatformTransactionManager transactionManager;

    @MockitoBean
    private LoanRepositoryWrapper loanRepositoryWrapper;

    @MockitoBean
    private CodeValueReadPlatformService codeValueReadPlatformService;

    @BeforeAll
    void createRequests(final TestReporter reporter) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            reporter.publishEntry("Database", connection.getMetaData().getDatabaseProductName());
            reporter.publishEntry("Driver", connection.getMetaData().getDriverVersion());
        }
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            insertLoan(LOAN_ID);
            insertLoan(OTHER_LOAN_ID);
            insertRequest(APPROVED, LOAN_ID, 200);
            insertRequest(PENDING, LOAN_ID, 100);
            insertRequest(ALSO_PENDING, LOAN_ID, 100);
            insertRequest(WITHOUT_VARIATIONS, LOAN_ID, 200);
            insertRequest(OTHER_APPROVED, OTHER_LOAN_ID, 200);
            queryFactory.update(mLoanRescheduleRequest).set(mLoanRescheduleRequest.approvedByUserId, 2L)
                    .set(mLoanRescheduleRequest.approvedOnDate, Date.valueOf(REQUEST_DATE.plusDays(1)))
                    .where(mLoanRescheduleRequest.id.eq(APPROVED)).execute();
            insertVariation(4421L, LOAN_ID, APPROVED, null);
            insertVariation(4422L, LOAN_ID, APPROVED, null);
            insertVariation(4423L, LOAN_ID, APPROVED, 4421L);
            insertVariation(4424L, LOAN_ID, PENDING, null);
            insertVariation(4425L, LOAN_ID, ALSO_PENDING, null);
            insertVariation(4426L, OTHER_LOAN_ID, OTHER_APPROVED, null);
        });
    }

    @AfterAll
    void deleteRequests() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.delete(mLoanRescheduleRequestTermVariationsMapping)
                    .where(mLoanRescheduleRequestTermVariationsMapping.loanRescheduleRequestId.in(APPROVED, PENDING, ALSO_PENDING,
                            WITHOUT_VARIATIONS, OTHER_APPROVED))
                    .execute();
            queryFactory.delete(mLoanTermVariations).where(mLoanTermVariations.id.eq(4423L)).execute();
            queryFactory.delete(mLoanTermVariations).where(mLoanTermVariations.loanId.in(LOANS)).execute();
            queryFactory.delete(mLoanRescheduleRequest).where(mLoanRescheduleRequest.loanId.in(LOANS)).execute();
            queryFactory.delete(mLoan).where(mLoan.id.in(LOANS)).execute();
        });
    }

    @Test
    void filtersByLoanAndStatusAndGroupsRootVariations() {
        assertThat(service.readLoanRescheduleRequests(LOAN_ID, 200)).singleElement().satisfies(request -> {
            assertThat(request.getId()).isEqualTo(APPROVED);
            assertThat(request.getLoanId()).isEqualTo(LOAN_ID);
            assertThat(request.getLoanAccountNumber()).isEqualTo("reschedule-" + LOAN_ID);
            assertThat(request.getStatusEnum().id()).isEqualTo(200L);
            assertThat(request.getClientId()).isZero();
            assertThat(request.getRecalculateInterest()).isFalse();
            assertThat(request.getRescheduleReasonCodeValue().getId()).isNull();
            assertThat(request.getTimeline().getSubmittedOnDate()).isEqualTo(REQUEST_DATE);
            assertThat(request.getTimeline().getSubmittedByUsername()).isEqualTo("mifos");
            assertThat(request.getTimeline().getApprovedByUsername()).isEqualTo("system");
            assertThat(request.getTimeline().getApprovedOnDate()).isEqualTo(REQUEST_DATE.plusDays(1));
            assertThat(request.getTimeline().getRejectedByUsername()).isNull();
            assertThat(request.getLoanTermVariationsData()).extracting(LoanTermVariationsData::getId).containsExactlyInAnyOrder(4421L,
                    4422L);
            assertThat(request.getLoanTermVariationsData()).allSatisfy(variation -> {
                assertThat(variation.getDecimalValue()).isEqualByComparingTo(BigDecimal.TEN);
                assertThat(variation.getTermVariationApplicableFrom()).isEqualTo(REQUEST_DATE);
                assertThat(variation.getDateValue()).isNull();
            });
        });
    }

    @Test
    void readsMultipleRequestsWithTheSameStatus() {
        assertThat(service.readLoanRescheduleRequests(LOAN_ID, 100)).satisfiesExactlyInAnyOrder(request -> {
            assertThat(request.getId()).isEqualTo(PENDING);
            assertThat(request.getLoanTermVariationsData()).extracting(LoanTermVariationsData::getId).containsExactly(4424L);
        }, request -> {
            assertThat(request.getId()).isEqualTo(ALSO_PENDING);
            assertThat(request.getLoanTermVariationsData()).extracting(LoanTermVariationsData::getId).containsExactly(4425L);
        });
    }

    @Test
    void readsAllStatusesInRequestOrderWhenStatusIsOmitted() {
        assertThat(service.readLoanRescheduleRequests(LOAN_ID)).extracting(LoanRescheduleRequestData::getId).containsExactly(APPROVED,
                PENDING, ALSO_PENDING);
    }

    @Test
    void returnsEmptyForNullOrUnmatchedStatus() {
        assertThat(service.readLoanRescheduleRequests(LOAN_ID, null)).isEmpty();
        assertThat(service.readLoanRescheduleRequests(LOAN_ID, 300)).isEmpty();
    }

    @Test
    void validatesLoanBeforeFilteringByStatus() {
        final long missingId = 4499L;
        when(loanRepositoryWrapper.findOneWithNotFoundDetection(missingId)).thenThrow(new LoanNotFoundException(missingId));
        assertThatThrownBy(() -> service.readLoanRescheduleRequests(missingId, 100)).isInstanceOf(LoanNotFoundException.class);
        assertThatThrownBy(() -> service.readLoanRescheduleRequests(missingId, null)).isInstanceOf(LoanNotFoundException.class);
    }

    private void insertLoan(final long id) {
        final Timestamp auditTime = Timestamp.valueOf(REQUEST_DATE.atStartOfDay());
        queryFactory.insert(mLoan).set(mLoan.id, id).set(mLoan.accountNo, "reschedule-" + id).set(mLoan.loanStatusId, 300)
                .set(mLoan.loanTypeEnum, 1).set(mLoan.currencyCode, "USD").set(mLoan.currencyDigits, 2)
                .set(mLoan.principalAmountProposed, BigDecimal.TEN).set(mLoan.principalAmount, BigDecimal.TEN)
                .set(mLoan.approvedPrincipal, BigDecimal.TEN).set(mLoan.netDisbursalAmount, BigDecimal.TEN).set(mLoan.interestMethodEnum, 0)
                .set(mLoan.repayEvery, 1).set(mLoan.repaymentPeriodFrequencyEnum, 2).set(mLoan.numberOfRepayments, 5)
                .set(mLoan.amortizationMethodEnum, 1).set(mLoan.createdBy, 1L).set(mLoan.createdOnUtc, auditTime)
                .set(mLoan.lastModifiedBy, 1L).set(mLoan.lastModifiedOnUtc, auditTime).execute();
    }

    private void insertRequest(final long id, final long loanId, final int status) {
        final Date date = Date.valueOf(REQUEST_DATE);
        queryFactory.insert(mLoanRescheduleRequest).set(mLoanRescheduleRequest.id, id).set(mLoanRescheduleRequest.loanId, loanId)
                .set(mLoanRescheduleRequest.statusEnum, status).set(mLoanRescheduleRequest.rescheduleFromInstallment, 1)
                .set(mLoanRescheduleRequest.rescheduleFromDate, date).set(mLoanRescheduleRequest.submittedOnDate, date)
                .set(mLoanRescheduleRequest.submittedByUserId, 1L).execute();
    }

    private void insertVariation(final long id, final long loanId, final long requestId, final Long parentId) {
        queryFactory.insert(mLoanTermVariations).set(mLoanTermVariations.id, id).set(mLoanTermVariations.loanId, loanId)
                .set(mLoanTermVariations.termType, 2).set(mLoanTermVariations.applicableDate, Date.valueOf(REQUEST_DATE))
                .set(mLoanTermVariations.decimalValue, BigDecimal.TEN).set(mLoanTermVariations.isSpecificToInstallment, true)
                .set(mLoanTermVariations.appliedOnLoanStatus, 300).set(mLoanTermVariations.isActive, true)
                .set(mLoanTermVariations.parentId, parentId).execute();
        queryFactory.insert(mLoanRescheduleRequestTermVariationsMapping)
                .set(mLoanRescheduleRequestTermVariationsMapping.loanRescheduleRequestId, requestId)
                .set(mLoanRescheduleRequestTermVariationsMapping.loanTermVariationsId, id).execute();
    }
}
