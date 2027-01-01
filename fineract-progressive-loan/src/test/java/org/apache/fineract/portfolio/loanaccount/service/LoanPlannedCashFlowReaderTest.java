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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionToRepaymentScheduleMapping;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanproduct.calc.EMICalculator;
import org.apache.fineract.portfolio.loanproduct.calc.data.PlannedRepaymentPeriodData;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanPlannedCashFlowReaderTest {

    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private static final LocalDate FIRST_DUE = LocalDate.of(2026, 1, 31);

    @Mock
    private InterestScheduleModelRepositoryWrapper interestScheduleModelRepository;
    @Mock
    private EMICalculator emiCalculator;
    @Mock
    private LoanMeetingCalendarService loanMeetingCalendarService;
    @Mock
    private LoanTransactionRepository loanTransactionRepository;
    @Mock
    private Loan loan;
    @InjectMocks
    private LoanPlannedCashFlowReader underTest;

    private FineractPlatformTenant originalTenant;

    @BeforeEach
    void setUp() {
        originalTenant = ThreadLocalContextUtil.getTenant();
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "Asia/Kolkata", null));
        MoneyHelper.initializeTenantRoundingMode("test", RoundingMode.HALF_EVEN.ordinal());
        final LocalDate businessDate = LocalDate.of(2026, 2, 10);
        ThreadLocalContextUtil.setBusinessDates(
                new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, businessDate, BusinessDateType.COB_DATE, businessDate.minusDays(1))));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        ThreadLocalContextUtil.setTenant(originalTenant);
        MoneyHelper.clearCache();
    }

    @Test
    void aPaymentAfterThePastDateIsNotPrepaid() {
        mockModel(START);
        final LoanTransaction later = payment(FIRST_DUE, "330.00", "10.00");
        when(loan.getLoanTransactions()).thenReturn(List.of(later));

        final List<PlannedRepaymentPeriodData> periods = underTest.retrievePlannedPeriods(loan, START);

        assertThat(periods.getFirst().prepaidAmount()).isEqualByComparingTo("0");
        assertThat(periods.getFirst().cashFlow()).isEqualByComparingTo("340.00");
    }

    @Test
    void aPaymentUntilThePastDateStaysPrepaid() {
        final LocalDate fromDate = START.plusDays(10);
        mockModel(fromDate);
        final LoanTransaction earlier = payment(fromDate, "330.00", "10.00");
        when(loan.getLoanTransactions()).thenReturn(List.of(earlier));

        assertThat(underTest.retrievePlannedPeriods(loan, fromDate).getFirst().cashFlow()).isEqualByComparingTo("0");
    }

    @Test
    void theModelIsNotUsedAfterAReAgeWithoutInterestRecalculation() {
        when(loan.getDisbursementDate()).thenReturn(START);
        when(loanTransactionRepository.existsNonReversedByLoanAndTypesAndOnOrAfterDate(loan,
                Set.of(LoanTransactionType.REAGE, LoanTransactionType.REAMORTIZE), START)).thenReturn(true);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of());

        underTest.retrievePlannedPeriods(loan, START);

        verify(emiCalculator, never()).getPlannedRepaymentPeriods(any(), any());
    }

    @Test
    void theModelIsUsedAfterAReAgeWithInterestRecalculation() {
        mockModel(START);
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(true);
        when(loan.getLoanTransactions()).thenReturn(List.of());

        assertThat(underTest.retrievePlannedPeriods(loan, START)).hasSize(1);
    }

    private void mockModel(final LocalDate fromDate) {
        final ProgressiveLoanInterestScheduleModel model = mock(ProgressiveLoanInterestScheduleModel.class);
        when(interestScheduleModelRepository.extractModel(any())).thenReturn(Optional.of(model));
        when(emiCalculator.getPlannedRepaymentPeriods(model, fromDate)).thenReturn(List.of(new PlannedRepaymentPeriodData(fromDate,
                FIRST_DUE, new BigDecimal("0.083333"), new BigDecimal("340.00"), new BigDecimal("340.00"), new BigDecimal("10.00"))));
    }

    private static LoanTransaction payment(final LocalDate date, final String principal, final String interest) {
        final LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        lenient().when(installment.getDueDate()).thenReturn(FIRST_DUE);
        final LoanTransactionToRepaymentScheduleMapping mapping = mock(LoanTransactionToRepaymentScheduleMapping.class);
        lenient().when(mapping.getLoanRepaymentScheduleInstallment()).thenReturn(installment);
        lenient().when(mapping.getPrincipalPortion()).thenReturn(new BigDecimal(principal));
        lenient().when(mapping.getInterestPortion()).thenReturn(new BigDecimal(interest));
        final LoanTransaction payment = mock(LoanTransaction.class);
        when(payment.isNotReversed()).thenReturn(true);
        when(payment.isRepaymentLikeType()).thenReturn(true);
        when(payment.getTransactionDate()).thenReturn(date);
        lenient().when(payment.getLoanTransactionToRepaymentScheduleMappings()).thenReturn(Set.of(mapping));
        return payment;
    }
}
