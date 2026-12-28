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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.floatingrates.domain.FloatingRate;
import org.apache.fineract.portfolio.floatingrates.domain.FloatingRatePeriod;
import org.apache.fineract.portfolio.floatingrates.domain.FloatingRateRepository;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanInterestRecalculationDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.domain.LoanRescheduleRequestRepository;
import org.apache.fineract.portfolio.loanaccount.service.LoanWritePlatformService;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProduct;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductFloatingRates;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LoanInterestRecalculationCOBBusinessStepTest {

    private static final Long LOAN_ID = 1L;
    private static final LocalDate COB_DATE = LocalDate.of(2024, 1, 15);
    private static final LocalDate BUSINESS_DATE = LocalDate.of(2024, 1, 16);
    private static final OffsetDateTime YESTERDAY = OffsetDateTime.of(2024, 1, 15, 0, 0, 0, 0, ZoneOffset.UTC);

    @Mock
    private LoanWritePlatformService loanWritePlatformService;
    @Mock
    private FloatingRateRepository floatingRateRepository;
    @Mock
    private LoanRescheduleRequestRepository loanRescheduleRequestRepository;
    @Mock
    private Loan loan;
    @Mock
    private Loan recalculatedLoan;
    @Mock
    private LoanInterestRecalculationDetails recalculationDetails;
    @Mock
    private LoanProduct loanProduct;

    @InjectMocks
    private LoanInterestRecalculationCOBBusinessStep underTest;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.COB);
        ThreadLocalContextUtil.setBusinessDates(
                new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE, BusinessDateType.COB_DATE, COB_DATE)));
        when(loan.getId()).thenReturn(LOAN_ID);
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(true);
        when(loan.getLoanInterestRecalculationDetails()).thenReturn(recalculationDetails);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of());
        when(loan.getDisbursementDetails()).thenReturn(List.of());
        when(loan.getLoanProduct()).thenReturn(loanProduct);
        when(loanWritePlatformService.recalculateInterest(loan)).thenReturn(recalculatedLoan);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void loanWithOverdueInstallmentIsRecalculated() {
        givenOverdueInstallment();

        assertRecalculated();
    }

    @Test
    void loanWithNothingToRecalculateIsSkipped() {
        assertSkipped();
    }

    @Test
    void overdueLoanRecalculatedOnTheBusinessDateIsSkipped() {
        givenOverdueInstallment();
        when(loan.getInterestRecalculatedOn()).thenReturn(BUSINESS_DATE);

        assertSkipped();
    }

    @Test
    void overdueLoanRecalculatedOnTheCobDateIsRecalculated() {
        givenOverdueInstallment();
        when(loan.getInterestRecalculatedOn()).thenReturn(COB_DATE);

        assertRecalculated();
    }

    @Test
    void npaOrChargedOffOrInactiveLoanIsSkipped() {
        givenOverdueInstallment();
        when(loan.isNpa()).thenReturn(true);
        assertSkipped();

        when(loan.isNpa()).thenReturn(false);
        when(loan.isChargedOff()).thenReturn(true);
        assertSkipped();

        when(loan.isChargedOff()).thenReturn(false);
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);
        assertSkipped();
    }

    @Test
    void overdueLoanWithoutInterestCalculationOnPastDueIsSkipped() {
        givenOverdueInstallment();
        when(recalculationDetails.disallowInterestCalculationOnPastDue()).thenReturn(true);

        assertSkipped();
    }

    @Test
    void loanWithMissedDisbursementIsRecalculated() {
        when(loan.getDisbursementDetails()).thenReturn(List.of(disbursement(COB_DATE, null, false)));

        assertRecalculated();
    }

    @Test
    void loanWithoutMissedDisbursementIsSkipped() {
        when(loan.getDisbursementDetails()).thenReturn(List.of(disbursement(COB_DATE, COB_DATE, false), disbursement(COB_DATE, null, true),
                disbursement(BUSINESS_DATE, null, false), disbursement(null, null, false)));

        assertSkipped();
    }

    @Test
    void loanWithChangedFloatingRateIsRecalculatedWithoutInterestRecalculationEnabled() {
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(false);
        givenFloatingRate(true, period(COB_DATE, false, true, YESTERDAY));

        assertRecalculated();
    }

    @Test
    void loanWithChangedFloatingRateRecalculatedOnTheBusinessDateIsSkipped() {
        givenFloatingRate(true, period(COB_DATE, false, true, YESTERDAY));
        when(loan.getInterestRecalculatedOn()).thenReturn(BUSINESS_DATE);

        assertSkipped();
    }

    @Test
    void floatingRateChangeThatDoesNotApplyIsSkipped() {
        // The rate period is too old
        givenFloatingRate(true, period(COB_DATE, false, true, YESTERDAY.minusSeconds(1)));
        assertSkipped();

        // The rate period is not active
        givenFloatingRate(true, period(COB_DATE, false, false, YESTERDAY));
        assertSkipped();

        // The rate is not active
        givenFloatingRate(false, period(COB_DATE, false, true, YESTERDAY));
        assertSkipped();

        // The loan does not use the floating rate of its product
        givenFloatingRate(true, period(COB_DATE, false, true, YESTERDAY));
        when(loan.getIsFloatingInterestRate()).thenReturn(false);
        assertSkipped();
    }

    @Test
    void loanWithRescheduleRequestIsNotRecalculatedForFloatingRateChange() {
        givenFloatingRate(true, period(COB_DATE, false, true, YESTERDAY));
        when(loanRescheduleRequestRepository.existsByLoanId(LOAN_ID)).thenReturn(true);

        assertSkipped();
    }

    @Test
    void baseLendingRateChangeRecalculatesLoanWithDifferentialRate() {
        givenFloatingRate(true, period(COB_DATE, true, true, YESTERDAY.minusDays(30)));
        givenBaseLendingRate(period(COB_DATE, false, true, YESTERDAY));

        assertRecalculated();
    }

    @Test
    void baseLendingRateChangeThatDoesNotApplyIsSkipped() {
        // The rate is not a differential to the base lending rate
        givenBaseLendingRate(period(COB_DATE, false, true, YESTERDAY));
        givenFloatingRate(true, period(COB_DATE, false, true, YESTERDAY.minusDays(30)));
        assertSkipped();

        // The base lending rate period starts after the differential period
        givenBaseLendingRate(period(BUSINESS_DATE, false, true, YESTERDAY));
        givenFloatingRate(true, period(COB_DATE, true, true, YESTERDAY.minusDays(30)));
        assertSkipped();

        // The base lending rate period is not active
        givenBaseLendingRate(period(COB_DATE, false, false, YESTERDAY));
        givenFloatingRate(true, period(COB_DATE, true, true, YESTERDAY.minusDays(30)));
        assertSkipped();
    }

    private void assertRecalculated() {
        assertSame(recalculatedLoan, underTest.execute(loan));
        assertEquals(ActionContext.COB, ThreadLocalContextUtil.getActionContext());
    }

    private void assertSkipped() {
        assertSame(loan, underTest.execute(loan));
        verify(loanWritePlatformService, never()).recalculateInterest(any(Loan.class));
        assertEquals(ActionContext.COB, ThreadLocalContextUtil.getActionContext());
    }

    private void givenOverdueInstallment() {
        final LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getDueDate()).thenReturn(COB_DATE);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));
    }

    private void givenFloatingRate(final boolean active, final FloatingRatePeriod period) {
        final LoanProductFloatingRates productRates = new LoanProductFloatingRates();
        productRates.setFloatingRate(new FloatingRate("rate", false, active, List.of(period)));
        when(loan.getIsFloatingInterestRate()).thenReturn(true);
        when(loanProduct.getFloatingRates()).thenReturn(productRates);
    }

    private void givenBaseLendingRate(final FloatingRatePeriod period) {
        when(floatingRateRepository.retrieveBaseLendingRate()).thenReturn(new FloatingRate("base", true, true, List.of(period)));
    }

    private static FloatingRatePeriod period(final LocalDate fromDate, final boolean differential, final boolean active,
            final OffsetDateTime createdDate) {
        final FloatingRatePeriod period = new FloatingRatePeriod(fromDate, BigDecimal.ONE, differential, active);
        period.setCreatedDate(createdDate);
        return period;
    }

    private static LoanDisbursementDetails disbursement(final LocalDate expected, final LocalDate actual, final boolean reversed) {
        final LoanDisbursementDetails details = new LoanDisbursementDetails(expected, actual, BigDecimal.TEN, null, reversed);
        return details;
    }
}
