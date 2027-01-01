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
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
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
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationCalculationType;
import org.apache.fineract.portfolio.loanaccount.data.AmortizationAllocationMappingDTO;
import org.apache.fineract.portfolio.loanaccount.domain.AmortizationType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanEffectiveRateCalculation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanEffectiveRateCalculationCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanEffectiveRateCalculationTrigger;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanEffectiveRateCalculationRepository;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanDeferredChargeEffectiveRateServiceTest {

    private static final MonetaryCurrency EUR = new MonetaryCurrency("EUR", 2, null);
    private static final LocalDate START = LocalDate.of(2026, 1, 1);

    @Mock
    private LoanEffectiveRateCalculationRepository calculationRepository;
    @Mock
    private LoanDeferredChargeBalanceRepository balanceRepository;
    @Mock
    private LoanAmortizationAllocationMappingRepository mappingRepository;
    @Mock
    private LoanAmortizationAllocationService amortizationAllocationService;
    @Mock
    private LoanDeferredChargeEffectiveRateCalculator calculator;

    private LoanDeferredChargeEffectiveRateService underTest;
    private FineractPlatformTenant originalTenant;

    @BeforeEach
    void setUp() {
        originalTenant = ThreadLocalContextUtil.getTenant();
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(
                new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, START, BusinessDateType.COB_DATE, START.minusDays(1))));
        MoneyHelper.initializeTenantRoundingMode("test", RoundingMode.HALF_EVEN.ordinal());
        underTest = new LoanDeferredChargeEffectiveRateService(calculationRepository, balanceRepository, mappingRepository,
                amortizationAllocationService, calculator);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        ThreadLocalContextUtil.setTenant(originalTenant);
        MoneyHelper.clearCache();
    }

    @Test
    void cobWithoutTriggerReusesTheStoredRateAndDoesNotSolveAgain() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "10.00");
        final LoanEffectiveRateCalculation stored = storedSolve(loan);
        when(calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(1L)).thenReturn(Optional.of(stored));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(calculationRepository.findFirstByLoanIdAndAsOfDateLessThanEqualOrderByAsOfDateDescIdDesc(1L, START))
                .thenReturn(Optional.of(stored));
        when(calculator.planFromStored(stored)).thenReturn(plan());
        when(calculator.groupRecognizable(any(), eq(START.plusDays(1)), eq(EUR))).thenReturn(new BigDecimal("0.33"));

        final Map<LoanDeferredChargeBalance, BigDecimal> recognizable = underTest.recognizableTillDate(loan, START.plusDays(1), START);

        assertThat(recognizable.get(balance)).isEqualByComparingTo("0.33");
        verify(calculator, never()).solve(any(), any(), any(), anyBoolean());
    }

    @Test
    void groupSplitFollowsUnrecognizedAndTheLastChargeByIdTakesTheRemainder() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance first = balance(loan, 21L, 10L, "6.00");
        final LoanDeferredChargeBalance second = balance(loan, 22L, 11L, "4.00");
        final LoanDeferredChargeBalance zero = balance(loan, 23L, 12L, "0.00");
        final LoanEffectiveRateCalculation stored = storedSolve(loan);
        stored.setUnrecognizedAmount(new BigDecimal("10.00"));
        when(calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(1L)).thenReturn(Optional.of(stored));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(first, second, zero));
        when(calculationRepository.findFirstByLoanIdAndAsOfDateLessThanEqualOrderByAsOfDateDescIdDesc(1L, START))
                .thenReturn(Optional.of(stored));
        when(calculator.planFromStored(stored)).thenReturn(plan());
        when(calculator.groupRecognizable(any(), eq(START.plusDays(1)), eq(EUR))).thenReturn(new BigDecimal("1.00"));

        final Map<LoanDeferredChargeBalance, BigDecimal> recognizable = underTest.recognizableTillDate(loan, START.plusDays(1), START);

        assertThat(recognizable.get(first)).isEqualByComparingTo("0.60");
        assertThat(recognizable.get(second)).isEqualByComparingTo("0.40");
        assertThat(recognizable.get(zero)).isEqualByComparingTo("0.00");
    }

    @Test
    void laterSolveKeepsIncomeRecognizedBeforeTheAsOfDate() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "9.00");
        final LocalDate asOf = START.plusDays(10);
        final LoanEffectiveRateCalculation stored = storedSolve(loan);
        stored.setAsOfDate(asOf);
        stored.setTriggerType(LoanEffectiveRateCalculationTrigger.WAIVE);
        when(calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(1L)).thenReturn(Optional.of(stored));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(calculationRepository.findFirstByLoanIdAndAsOfDateLessThanEqualOrderByAsOfDateDescIdDesc(1L, asOf))
                .thenReturn(Optional.of(stored));
        when(calculator.planFromStored(stored)).thenReturn(plan());
        when(calculator.groupRecognizable(any(), eq(asOf.plusDays(1)), eq(EUR))).thenReturn(new BigDecimal("0.20"));
        when(mappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(10L, 1L))
                .thenReturn(List.of(new AmortizationAllocationMappingDTO(99L, null, START, AmortizationType.AM, new BigDecimal("1.00"))));

        final Map<LoanDeferredChargeBalance, BigDecimal> recognizable = underTest.recognizableTillDate(loan, asOf.plusDays(1), asOf);

        assertThat(recognizable.get(balance)).isEqualByComparingTo("1.20");
    }

    @Test
    void projectedAmountsUseTheStoredSolveForEachInstallmentDay() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "10.00");
        final LoanRepaymentScheduleInstallment installment = org.mockito.Mockito.mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getFromDate()).thenReturn(START);
        when(installment.getDueDate()).thenReturn(START.plusDays(2));
        final LoanEffectiveRateCalculation stored = storedSolve(loan);
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(calculationRepository.findByLoanIdOrderByAsOfDateAscIdAsc(1L)).thenReturn(List.of(stored));
        when(calculator.planFromStored(stored)).thenReturn(plan());
        when(calculator.groupDailyAmount(any(), eq(START), eq(EUR))).thenReturn(new BigDecimal("0.33"));
        when(calculator.groupDailyAmount(any(), eq(START.plusDays(1)), eq(EUR))).thenReturn(new BigDecimal("0.33"));

        final List<BigDecimal> projected = underTest.projectedAmounts(loan, balance, List.of(installment));

        assertThat(projected).containsExactly(new BigDecimal("0.66"));
    }

    @Test
    void solveAndStorePersistsTheTrigger() {
        final Loan loan = loan();
        when(loan.getLoanProductRelatedDetail().isEnableChargeAmortization()).thenReturn(true);
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "10.00");
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(calculator.solve(eq(loan), eq(START), any(), eq(true))).thenReturn(plan());

        underTest.solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.RESCHEDULE);

        final ArgumentCaptor<LoanEffectiveRateCalculation> captor = ArgumentCaptor.forClass(LoanEffectiveRateCalculation.class);
        verify(calculationRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getTriggerType()).isEqualTo(LoanEffectiveRateCalculationTrigger.RESCHEDULE);
        assertThat(captor.getValue().getAsOfDate()).isEqualTo(START);
        assertThat(captor.getValue().getCharges()).hasSize(1);
    }

    @Test
    void groupSplitUsesTheStoredUnrecognizedSharesAfterTheCurrentAmountsChange() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance first = balance(loan, 21L, 10L, "5.00");
        first.setId(1L);
        first.setAmount(new BigDecimal("6.00"));
        final LoanDeferredChargeBalance second = balance(loan, 22L, 11L, "5.00");
        second.setId(2L);
        second.setAmount(new BigDecimal("4.00"));
        final LoanEffectiveRateCalculation stored = storedSolve(loan);
        stored.setUnrecognizedAmount(new BigDecimal("10.00"));
        stored.addCharge(snapshot(first, "6.00"));
        stored.addCharge(snapshot(second, "4.00"));
        when(calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(1L)).thenReturn(Optional.of(stored));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(first, second));
        when(calculationRepository.findFirstByLoanIdAndAsOfDateLessThanEqualOrderByAsOfDateDescIdDesc(1L, START))
                .thenReturn(Optional.of(stored));
        when(calculator.planFromStored(stored)).thenReturn(plan());
        when(calculator.groupRecognizable(any(), eq(START.plusDays(1)), eq(EUR))).thenReturn(new BigDecimal("1.00"));

        final Map<LoanDeferredChargeBalance, BigDecimal> recognizable = underTest.recognizableTillDate(loan, START.plusDays(1), START);

        assertThat(recognizable.get(first)).isEqualByComparingTo("0.60");
        assertThat(recognizable.get(second)).isEqualByComparingTo("0.40");
        verify(calculator, never()).solve(any(), any(), any(), anyBoolean());
    }

    @Test
    void projectionKeepsTheAmountsBookedBeforeALaterSolve() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "10.00");
        final LoanRepaymentScheduleInstallment first = org.mockito.Mockito.mock(LoanRepaymentScheduleInstallment.class);
        when(first.getFromDate()).thenReturn(START);
        when(first.getDueDate()).thenReturn(START.plusDays(2));
        final LoanRepaymentScheduleInstallment second = org.mockito.Mockito.mock(LoanRepaymentScheduleInstallment.class);
        when(second.getFromDate()).thenReturn(START.plusDays(2));
        when(second.getDueDate()).thenReturn(START.plusDays(4));
        final LoanEffectiveRateCalculation initial = storedSolve(loan);
        final LoanEffectiveRateCalculation later = storedSolve(loan);
        later.setAsOfDate(START.plusDays(2));
        later.setTriggerType(LoanEffectiveRateCalculationTrigger.DEFERRED_CHARGE);
        final LoanDeferredChargeEffectiveRatePlan initialPlan = plan();
        final LoanDeferredChargeEffectiveRatePlan laterPlan = new LoanDeferredChargeEffectiveRatePlan(new BigDecimal("0.20"),
                new BigDecimal("980"), new BigDecimal("8"), START.plusDays(2), List.of());
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(calculationRepository.findByLoanIdOrderByAsOfDateAscIdAsc(1L)).thenReturn(List.of(initial, later));
        when(calculator.planFromStored(initial)).thenReturn(initialPlan);
        when(calculator.planFromStored(later)).thenReturn(laterPlan);
        when(calculator.groupDailyAmount(eq(initialPlan), eq(START), eq(EUR))).thenReturn(new BigDecimal("0.33"));
        when(calculator.groupDailyAmount(eq(initialPlan), eq(START.plusDays(1)), eq(EUR))).thenReturn(new BigDecimal("0.33"));
        when(calculator.groupDailyAmount(eq(laterPlan), eq(START.plusDays(2)), eq(EUR))).thenReturn(new BigDecimal("0.20"));
        when(calculator.groupDailyAmount(eq(laterPlan), eq(START.plusDays(3)), eq(EUR))).thenReturn(new BigDecimal("0.20"));

        final List<BigDecimal> projected = underTest.projectedAmounts(loan, balance, List.of(first, second));

        assertThat(projected).containsExactly(new BigDecimal("0.66"), new BigDecimal("0.40"));
    }

    @Test
    void fullyRecognizedIncomeIsNotSolvedAgain() {
        final Loan loan = loan();
        when(loan.getLoanProductRelatedDetail().isEnableChargeAmortization()).thenReturn(true);
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "0.00");
        balance.setAmount(new BigDecimal("10.00"));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(amortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("10.00"));

        underTest.solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.WAIVE);

        verify(calculator, never()).solve(any(), any(), any(), anyBoolean());
        verify(calculationRepository, never()).saveAndFlush(any());
    }

    @Test
    void waiveAfterPartialRecognitionIsNotTreatedAsFullyRecognized() {
        final Loan loan = loan();
        when(loan.getLoanProductRelatedDetail().isEnableChargeAmortization()).thenReturn(true);
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "0.00");
        balance.setAmount(new BigDecimal("10.00"));
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(1L)).thenReturn(Optional.of(storedSolve(loan)));
        when(calculator.solve(eq(loan), eq(START), any(), eq(false))).thenReturn(plan());

        underTest.solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.WAIVE);

        verify(calculator).solve(eq(loan), eq(START), any(), eq(false));
        verify(calculationRepository).saveAndFlush(any());
        when(amortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("2.55"));
        assertThat(underTest.keepsReleasedIncome(loan, balance)).isFalse();
    }

    @Test
    void recognizableTillDateAfterWaiveDoesNotKeepTheAlreadyRecognizedIncome() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "0.00");
        balance.setId(1L);
        balance.setAmount(new BigDecimal("10.00"));
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        final LoanEffectiveRateCalculation stored = storedSolve(loan);
        stored.addCharge(snapshot(balance, "0.00"));
        when(calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(1L)).thenReturn(Optional.of(stored));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(calculationRepository.findFirstByLoanIdAndAsOfDateLessThanEqualOrderByAsOfDateDescIdDesc(1L, START))
                .thenReturn(Optional.of(stored));
        when(calculator.planFromStored(stored)).thenReturn(plan());
        when(calculator.groupRecognizable(any(), eq(START.plusDays(1)), eq(EUR))).thenReturn(BigDecimal.ZERO);
        when(amortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("2.55"));

        final Map<LoanDeferredChargeBalance, BigDecimal> recognizable = underTest.recognizableTillDate(loan, START.plusDays(1), START);

        assertThat(underTest.keepsReleasedIncome(loan, balance)).isFalse();
        assertThat(recognizable.get(balance)).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void saleKeepsTheIncomeAlreadyReleasedWhenTheChargeWasNotWaived() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "0.00");
        balance.setAmount(new BigDecimal("10.00"));
        when(amortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("10.00"));

        assertThat(underTest.keepsReleasedIncome(loan, balance)).isTrue();
    }

    @Test
    void saleKeepsTheIncomeAlreadyReleasedWhenTheChargeWasAdjustedBefore() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "0.00");
        balance.setAmount(new BigDecimal("10.00"));
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        when(amortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("6.00"));

        assertThat(underTest.keepsReleasedIncome(loan, balance)).isTrue();
    }

    @Test
    void adjustmentOnTheDayOfTheSaleReversesOnlyTheExcess() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "0.00");
        balance.setId(1L);
        balance.setAmount(new BigDecimal("10.00"));
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        final LoanEffectiveRateCalculation stored = storedSolve(loan);
        stored.addCharge(snapshot(balance, "0.00"));
        when(calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(1L)).thenReturn(Optional.of(stored));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(calculationRepository.findFirstByLoanIdAndAsOfDateLessThanEqualOrderByAsOfDateDescIdDesc(1L, START))
                .thenReturn(Optional.of(stored));
        when(calculator.planFromStored(stored)).thenReturn(plan());
        when(calculator.groupRecognizable(any(), eq(START.plusDays(1)), eq(EUR))).thenReturn(BigDecimal.ZERO);
        when(amortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("10.00"));

        final Map<LoanDeferredChargeBalance, BigDecimal> recognizable = underTest.recognizableTillDate(loan, START.plusDays(1), START);

        assertThat(recognizable.get(balance)).isEqualByComparingTo("6.00");
    }

    @Test
    void backdatedTriggerSolvesOnTheBusinessDateWhenIncomeWasBookedAfterIt() {
        final Loan loan = loan();
        final LocalDate requested = START.plusDays(30);
        final LocalDate businessDate = START.plusDays(60);
        businessDate(businessDate);
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "30.00");
        when(calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(1L)).thenReturn(Optional.of(storedSolve(loan)));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(mappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(10L, 1L)).thenReturn(
                List.of(new AmortizationAllocationMappingDTO(99L, null, requested, AmortizationType.AM, new BigDecimal("1.00"))));
        when(calculator.solve(eq(loan), eq(businessDate), any(), eq(false))).thenReturn(plan());

        underTest.solveAndStore(loan, requested, LoanEffectiveRateCalculationTrigger.PREPAYMENT);

        assertThat(savedSolve().getAsOfDate()).isEqualTo(businessDate);
    }

    @Test
    void backdatedTriggerSolvesOnTheBusinessDateWhenALaterSolveExists() {
        final Loan loan = loan();
        final LocalDate businessDate = START.plusDays(60);
        businessDate(businessDate);
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "30.00");
        final LoanEffectiveRateCalculation later = storedSolve(loan);
        later.setAsOfDate(START.plusDays(45));
        when(calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(1L)).thenReturn(Optional.of(later));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(calculator.solve(eq(loan), eq(businessDate), any(), eq(false))).thenReturn(plan());

        underTest.solveAndStore(loan, START.plusDays(30), LoanEffectiveRateCalculationTrigger.PREPAYMENT);

        assertThat(savedSolve().getAsOfDate()).isEqualTo(businessDate);
    }

    @Test
    void backdatedDisbursementKeepsItsDateWhenNoIncomeWasBooked() {
        final Loan loan = loan();
        businessDate(START.plusDays(60));
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "90.00");
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(calculator.solve(eq(loan), eq(START), any(), eq(true))).thenReturn(plan());

        underTest.solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.DISBURSEMENT);

        assertThat(savedSolve().getAsOfDate()).isEqualTo(START);
    }

    @Test
    void incomeBookedOnTheDayOfTheSolveStaysPartOfTheRecognizedAmount() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "7.00");
        balance.setId(1L);
        balance.setAmount(new BigDecimal("10.00"));
        final LoanEffectiveRateCalculation stored = storedSolve(loan);
        stored.addCharge(snapshot(balance, "7.00"));
        // A charge-off on the day of the solve booked 1.00, thus only 2.00 has an earlier date.
        mockBooking(loan, balance, stored, "0.20",
                new AmortizationAllocationMappingDTO(99L, null, START.minusDays(1), AmortizationType.AM, new BigDecimal("2.00")),
                new AmortizationAllocationMappingDTO(100L, null, START, AmortizationType.AM, new BigDecimal("1.00")));

        assertThat(underTest.recognizableTillDate(loan, START.plusDays(1), START).get(balance)).isEqualByComparingTo("3.20");
    }

    @Test
    void incomeOfAnEarlierDayThatIsBookedAfterTheSolveIsNotReversed() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "7.50");
        balance.setId(1L);
        balance.setAmount(new BigDecimal("10.00"));
        final LoanEffectiveRateCalculation stored = storedSolve(loan);
        stored.addCharge(snapshot(balance, "10.00"));
        mockBooking(loan, balance, stored, "0.20",
                new AmortizationAllocationMappingDTO(99L, null, START.minusDays(1), AmortizationType.AM, new BigDecimal("2.50")));

        assertThat(underTest.recognizableTillDate(loan, START.plusDays(1), START).get(balance)).isEqualByComparingTo("2.70");
    }

    @Test
    void solveOfAChargedOffLoanStoresTheDeferredAmountWithoutTheChargedOffPart() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "0.00");
        balance.setAmount(new BigDecimal("10.00"));
        balance.setAmountAdjustment(new BigDecimal("2.00"));
        balance.setChargedOffAmount(new BigDecimal("5.00"));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(calculator.solve(eq(loan), eq(START), any(), eq(true))).thenReturn(plan());

        underTest.solveAndStore(loan, START, LoanEffectiveRateCalculationTrigger.CHARGE_ADJUSTMENT);

        assertThat(savedSolve().getCharges()).singleElement()
                .satisfies(charge -> assertThat(charge.getDeferredAmount()).isEqualByComparingTo("3.00"));
    }

    @Test
    void ensureSolveStoresANewSolveWhenTheDeferredAmountChanged() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "6.00");
        balance.setId(1L);
        balance.setAmount(new BigDecimal("10.00"));
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        final LoanEffectiveRateCalculation stored = storedSolve(loan);
        stored.addCharge(snapshot(balance, "10.00"));

        assertThatEnsureSolveSolvesAgain(loan, stored, List.of(balance));
    }

    @Test
    void ensureSolveStoresANewSolveWhenAChargeOfTheSolveIsNotOpenAnymore() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance open = balance(loan, 21L, 10L, "10.00");
        open.setId(1L);
        final LoanDeferredChargeBalance removed = balance(loan, 22L, 11L, "10.00");
        removed.setId(2L);
        final LoanEffectiveRateCalculation stored = storedSolve(loan);
        stored.addCharge(snapshot(open, "10.00"));
        stored.addCharge(snapshot(removed, "10.00"));

        assertThatEnsureSolveSolvesAgain(loan, stored, List.of(open));
    }

    @Test
    void ensureSolveKeepsTheStoredSolveWhileTheLoanIsChargedOff() {
        final Loan loan = loan();
        when(loan.isChargedOff()).thenReturn(true);
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "0.00");
        balance.setId(1L);
        balance.setAmount(new BigDecimal("10.00"));
        balance.setChargedOffAmount(new BigDecimal("7.00"));
        final LoanEffectiveRateCalculation stored = storedSolve(loan);
        stored.addCharge(snapshot(balance, "10.00"));
        when(calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(1L)).thenReturn(Optional.of(stored));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(calculator.hasSavedModel(loan)).thenReturn(true);

        underTest.ensureSolve(loan, START);

        verify(calculationRepository, never()).saveAndFlush(any());
    }

    @Test
    void projectionShowsTheAmountOfASolveAfterMaturityInTheLastInstallment() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "10.00");
        final LoanRepaymentScheduleInstallment installment = org.mockito.Mockito.mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getFromDate()).thenReturn(START);
        when(installment.getDueDate()).thenReturn(START.plusDays(2));
        final LocalDate afterMaturity = START.plusDays(9);
        final LoanEffectiveRateCalculation stored = storedSolve(loan);
        stored.setAsOfDate(afterMaturity);
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(calculationRepository.findByLoanIdOrderByAsOfDateAscIdAsc(1L)).thenReturn(List.of(stored));
        when(calculator.planFromStored(stored)).thenReturn(plan());
        when(calculator.groupDailyAmount(any(), eq(afterMaturity), eq(EUR))).thenReturn(new BigDecimal("10.00"));

        assertThat(underTest.projectedAmounts(loan, balance, List.of(installment))).singleElement()
                .satisfies(amount -> assertThat(amount).isEqualByComparingTo("10.00"));
    }

    @Test
    void projectionIncludesTheIncomeThatAChargeOffBookedOnTheDayOfTheSolve() {
        final Loan loan = loan();
        final LoanDeferredChargeBalance balance = balance(loan, 21L, 10L, "7.00");
        balance.setId(1L);
        balance.setAmount(new BigDecimal("10.00"));
        final LoanRepaymentScheduleInstallment installment = org.mockito.Mockito.mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getFromDate()).thenReturn(START);
        when(installment.getDueDate()).thenReturn(START.plusDays(2));
        final LoanEffectiveRateCalculation initial = storedSolve(loan);
        initial.addCharge(snapshot(balance, "10.00"));
        final LoanEffectiveRateCalculation later = storedSolve(loan);
        later.setAsOfDate(START.plusDays(1));
        later.addCharge(snapshot(balance, "7.00"));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(calculationRepository.findByLoanIdOrderByAsOfDateAscIdAsc(1L)).thenReturn(List.of(initial, later));
        when(calculator.planFromStored(any())).thenReturn(plan());
        when(calculator.groupDailyAmount(any(), eq(START), eq(EUR))).thenReturn(new BigDecimal("2.00"));
        when(calculator.groupDailyAmount(any(), eq(START.plusDays(1)), eq(EUR))).thenReturn(new BigDecimal("7.00"));

        assertThat(underTest.projectedAmounts(loan, balance, List.of(installment))).singleElement()
                .satisfies(amount -> assertThat(amount).isEqualByComparingTo("10.00"));
    }

    private void mockBooking(final Loan loan, final LoanDeferredChargeBalance balance, final LoanEffectiveRateCalculation stored,
            final String planAmount, final AmortizationAllocationMappingDTO... mappings) {
        when(calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(1L)).thenReturn(Optional.of(stored));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(calculationRepository.findFirstByLoanIdAndAsOfDateLessThanEqualOrderByAsOfDateDescIdDesc(1L, START))
                .thenReturn(Optional.of(stored));
        when(calculator.planFromStored(stored)).thenReturn(plan());
        when(calculator.groupRecognizable(any(), eq(START.plusDays(1)), eq(EUR))).thenReturn(new BigDecimal(planAmount));
        when(mappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(10L, 1L)).thenReturn(List.of(mappings));
    }

    private void assertThatEnsureSolveSolvesAgain(final Loan loan, final LoanEffectiveRateCalculation stored,
            final List<LoanDeferredChargeBalance> open) {
        when(calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(1L)).thenReturn(Optional.of(stored));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(open);
        when(calculator.hasSavedModel(loan)).thenReturn(true);
        when(calculator.solve(eq(loan), eq(START), any(), eq(false))).thenReturn(plan());

        underTest.ensureSolve(loan, START);

        verify(calculationRepository).saveAndFlush(any());
    }

    @Test
    void ensureSolveStoresANewSolveWhenAnOpenChargeIsMissingFromTheSnapshot() {
        final Loan loan = loan();
        when(loan.getLoanProductRelatedDetail().isEnableChargeAmortization()).thenReturn(true);
        final LoanDeferredChargeBalance first = balance(loan, 21L, 10L, "10.00");
        first.setId(1L);
        final LoanDeferredChargeBalance later = balance(loan, 22L, 11L, "10.00");
        later.setId(2L);
        final LoanEffectiveRateCalculation stored = storedSolve(loan);
        stored.addCharge(snapshot(first, "10.00"));
        when(calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(1L)).thenReturn(Optional.of(stored));
        when(balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(first, later));
        when(calculator.hasSavedModel(loan)).thenReturn(true);
        when(calculator.solve(eq(loan), eq(START), any(), eq(false))).thenReturn(plan());

        underTest.ensureSolve(loan, START);

        verify(calculator).solve(eq(loan), eq(START), any(), eq(false));
        verify(calculationRepository).saveAndFlush(any());
    }

    private static void businessDate(final LocalDate businessDate) {
        ThreadLocalContextUtil.setBusinessDates(
                new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, businessDate, BusinessDateType.COB_DATE, businessDate.minusDays(1))));
    }

    private LoanEffectiveRateCalculation savedSolve() {
        final ArgumentCaptor<LoanEffectiveRateCalculation> captor = ArgumentCaptor.forClass(LoanEffectiveRateCalculation.class);
        verify(calculationRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    private Loan loan() {
        final Loan loan = org.mockito.Mockito.mock(Loan.class);
        final LoanProductRelatedDetail detail = org.mockito.Mockito.mock(LoanProductRelatedDetail.class);
        org.mockito.Mockito.lenient().when(loan.getId()).thenReturn(1L);
        org.mockito.Mockito.lenient().when(loan.getCurrency()).thenReturn(EUR);
        org.mockito.Mockito.lenient().when(loan.getLoanProductRelatedDetail()).thenReturn(detail);
        org.mockito.Mockito.lenient().when(detail.isEnableChargeAmortization()).thenReturn(true);
        return loan;
    }

    private LoanDeferredChargeBalance balance(final Loan loan, final Long chargeId, final Long txnId, final String unrecognized) {
        final LoanCharge charge = org.mockito.Mockito.mock(LoanCharge.class);
        org.mockito.Mockito.lenient().when(charge.getId()).thenReturn(chargeId);
        final LoanTransaction txn = org.mockito.Mockito.mock(LoanTransaction.class);
        org.mockito.Mockito.lenient().when(txn.getId()).thenReturn(txnId);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanCharge(charge);
        balance.setLoanTransaction(txn);
        balance.setAmount(new BigDecimal(unrecognized.equals("0.00") ? "4.00" : unrecognized));
        balance.setUnrecognizedAmount(new BigDecimal(unrecognized));
        balance.setDate(START);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        return balance;
    }

    private static LoanEffectiveRateCalculation storedSolve(final Loan loan) {
        final LoanEffectiveRateCalculation stored = new LoanEffectiveRateCalculation();
        stored.setLoan(loan);
        stored.setAsOfDate(START);
        stored.setEffectiveRate(new BigDecimal("0.12"));
        stored.setCarryingAmount(new BigDecimal("990"));
        stored.setUnrecognizedAmount(new BigDecimal("10"));
        stored.setTriggerType(LoanEffectiveRateCalculationTrigger.INITIAL);
        return stored;
    }

    private static LoanEffectiveRateCalculationCharge snapshot(final LoanDeferredChargeBalance balance, final String unrecognized) {
        final LoanEffectiveRateCalculationCharge charge = new LoanEffectiveRateCalculationCharge();
        charge.setBalance(balance);
        charge.setDeferredAmount(balance.getAmount());
        charge.setUnrecognizedAmount(new BigDecimal(unrecognized));
        return charge;
    }

    private static LoanDeferredChargeEffectiveRatePlan plan() {
        return new LoanDeferredChargeEffectiveRatePlan(new BigDecimal("0.12"), new BigDecimal("990"), new BigDecimal("10"), START,
                List.of());
    }
}
