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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationIncomeType;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationPeriodType;
import org.apache.fineract.portfolio.charge.exception.LoanChargeNotFoundException;
import org.apache.fineract.portfolio.loanaccount.data.AmortizationAllocationMappingDTO;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeAmortizationPeriod;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeAmortizationSchedule;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeCombinedAmortizationSchedule;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeDetails;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeSummaryTotals;
import org.apache.fineract.portfolio.loanaccount.domain.AmortizationType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargeRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.exception.LoanNotFoundException;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.util.EqualAmortizationUtil;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanDeferredChargeReadPlatformServiceImplTest {

    private static final MonetaryCurrency EUR = new MonetaryCurrency("EUR", 2, null);
    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private static final LocalDate MATURITY = LocalDate.of(2026, 1, 31);
    private static final Long LOAN_ID = 1L;
    private static final Long CHARGE_ID = 21L;
    private static final Long TXN_ID = 10L;

    @Mock
    private LoanRepositoryWrapper loanRepository;
    @Mock
    private LoanDeferredChargeBalanceRepository loanDeferredChargeBalanceRepository;
    @Mock
    private LoanChargeRepository loanChargeRepository;
    @Mock
    private LoanAmortizationAllocationMappingRepository loanAmortizationAllocationMappingRepository;
    @Mock
    private LoanDeferredChargeEffectiveRateService loanDeferredChargeEffectiveRateService;

    private LoanDeferredChargeReadPlatformServiceImpl underTest;
    private FineractPlatformTenant originalTenant;

    @BeforeEach
    void setUp() {
        originalTenant = ThreadLocalContextUtil.getTenant();
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(
                new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, START, BusinessDateType.COB_DATE, START.minusDays(1))));
        MoneyHelper.initializeTenantRoundingMode("test", 6);
        underTest = new LoanDeferredChargeReadPlatformServiceImpl(loanRepository, loanDeferredChargeBalanceRepository, loanChargeRepository,
                loanAmortizationAllocationMappingRepository, loanDeferredChargeEffectiveRateService);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        ThreadLocalContextUtil.setTenant(originalTenant);
        MoneyHelper.clearCache();
    }

    @Test
    void recognizedTreatsNullAdjustmentAndChargedOffAsZero() {
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setAmount(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(new BigDecimal("7.50"));
        balance.setAmountAdjustment(null);
        balance.setChargedOffAmount(null);

        assertThat(LoanDeferredChargeReadPlatformServiceImpl.recognizedAmount(balance)).isEqualByComparingTo("2.50");
    }

    @Test
    void listReturnsStoredBalancesAndRecognizedAmount() {
        final Loan loan = enabledLoan();
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        stubLoan(loan);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(LOAN_ID)).thenReturn(List.of(balance));

        final List<LoanDeferredChargeDetails> details = underTest.retrieveDeferredCharges(LOAN_ID);

        assertThat(details).hasSize(1);
        assertThat(details.getFirst().loanChargeId()).isEqualTo(CHARGE_ID);
        assertThat(details.getFirst().amount()).isEqualByComparingTo("10.00");
        assertThat(details.getFirst().unrecognized()).isEqualByComparingTo("10.00");
        assertThat(details.getFirst().recognized()).isEqualByComparingTo("0.00");
        assertThat(details.getFirst().adjustment()).isEqualByComparingTo("0.00");
        assertThat(details.getFirst().chargedOff()).isEqualByComparingTo("0.00");
        assertThat(details.getFirst().periodType()).isEqualTo("FULL_LOAN_TERM");
        assertThat(details.getFirst().windowEndDate()).isNull();
    }

    @Test
    void fullLoanTermScheduleProjectsTheWholeAmountAndBooksTheFirstCobDayAsActual() {
        final Loan loan = enabledLoan(singleInstallment());
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        stubSchedule(loan, balance, List.of(mapping(START, AmortizationType.AM, "0.33")));
        balance.setUnrecognizedAmount(new BigDecimal("9.67"));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods()).hasSize(1);
        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("10.00");
        assertThat(schedule.periods().getFirst().actualAmount()).isEqualByComparingTo("0.33");
        assertAc2(schedule.periods(), START.plusDays(1), balance, MATURITY);
    }

    @Test
    void combinedScheduleSumsTwoChargesOnTheSamePeriod() {
        final Loan loan = enabledLoan(singleInstallment());
        final LoanDeferredChargeBalance first = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        final LoanCharge secondCharge = mock(LoanCharge.class);
        lenient().when(secondCharge.getId()).thenReturn(22L);
        lenient().when(secondCharge.getLoan()).thenReturn(loan);
        final LoanTransaction secondTxn = mockTxn(11L);
        final LoanDeferredChargeBalance second = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        second.setLoanCharge(secondCharge);
        second.setLoanTransaction(secondTxn);
        stubLoan(loan);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(LOAN_ID)).thenReturn(List.of(first, second));
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(TXN_ID, LOAN_ID))
                .thenReturn(List.of());
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(11L, LOAN_ID))
                .thenReturn(List.of());

        final LoanDeferredChargeCombinedAmortizationSchedule combined = underTest.retrieveCombinedAmortizationSchedule(LOAN_ID);

        assertThat(combined.periods()).hasSize(1);
        assertThat(combined.periods().getFirst().projectedAmount()).isEqualByComparingTo("20.00");
        assertThat(combined.periods().getFirst().actualAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void threeThirtyDayPeriodsSplitTenAsThreeThirtyThreeThirtyFourThirtyThree() {
        final LocalDate firstDue = LocalDate.of(2026, 1, 31);
        final LocalDate secondDue = LocalDate.of(2026, 3, 2);
        final LocalDate maturity = LocalDate.of(2026, 4, 1);
        final Loan loan = enabledLoan(installment(1, START, firstDue), installment(2, firstDue, secondDue),
                installment(3, secondDue, maturity));
        when(loan.getExpectedMaturityDate()).thenReturn(maturity);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        stubSchedule(loan, balance, List.of());

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("3.33");
        assertThat(schedule.periods().get(1).projectedAmount()).isEqualByComparingTo("3.34");
        assertThat(schedule.periods().get(2).projectedAmount()).isEqualByComparingTo("3.33");
    }

    @Test
    void numberOfDaysWindowLeavesLaterPeriodsWithZeroProjectedAndKeepsAc2() {
        final LoanRepaymentScheduleInstallment first = installment(1, START, LocalDate.of(2026, 1, 16));
        final LoanRepaymentScheduleInstallment second = installment(2, LocalDate.of(2026, 1, 16), MATURITY);
        final Loan loan = enabledLoan(first, second);
        final LocalDate windowEnd = START.plusDays(10);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, windowEnd,
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationCalculationType.FLAT);
        stubSchedule(loan, balance, List.of());

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("10.00");
        assertThat(schedule.periods().get(1).projectedAmount()).isEqualByComparingTo("0.00");
        assertAc2(schedule.periods(), START, balance, windowEnd);
    }

    @Test
    void downPaymentInstallmentIsZeroAndDisbursementDaySitsInTheNextInstallment() {
        final LoanRepaymentScheduleInstallment downPayment = installment(1, START, START);
        final LoanRepaymentScheduleInstallment repayment = installment(2, START, MATURITY);
        final Loan loan = enabledLoan(downPayment, repayment);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, START.plusDays(10),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationCalculationType.FLAT);
        stubSchedule(loan, balance, List.of(mapping(START, AmortizationType.AM, "1.00")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("0.00");
        assertThat(schedule.periods().getFirst().actualAmount()).isEqualByComparingTo("0.00");
        assertThat(schedule.periods().get(1).actualAmount()).isEqualByComparingTo("1.00");
        assertThat(schedule.periods().get(1).projectedAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void payoffReleasePutsTheRemainderInActualAndKeepsTheContractualPlan() {
        final LoanRepaymentScheduleInstallment first = installment(1, START, LocalDate.of(2026, 1, 16));
        final LoanRepaymentScheduleInstallment second = installment(2, LocalDate.of(2026, 1, 16), MATURITY);
        final Loan loan = enabledLoan(first, second);
        final LocalDate closedOn = START.plusDays(2);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        stubSchedule(loan, balance, List.of(mapping(START, AmortizationType.AM, "0.33"), mapping(closedOn, AmortizationType.AM, "9.67")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertContractualTwoPeriodPlan(schedule);
        assertThat(schedule.periods().getFirst().actualAmount()).isEqualByComparingTo("10.00");
        final BigDecimal actual = schedule.periods().stream().map(LoanDeferredChargeAmortizationPeriod::actualAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(actual).isEqualByComparingTo("10.00");
    }

    @Test
    void chargeOffReleaseKeepsChargedOffOnTheListAndTheContractualPlan() {
        final Loan loan = enabledLoan(singleInstallment());
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("9.67"));
        stubLoan(loan);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(LOAN_ID)).thenReturn(List.of(balance));
        stubSchedule(loan, balance,
                List.of(mapping(START, AmortizationType.AM, "0.33"), mapping(START.plusDays(2), AmortizationType.AM, "9.67")));

        final List<LoanDeferredChargeDetails> details = underTest.retrieveDeferredCharges(LOAN_ID);
        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(details.getFirst().chargedOff()).isEqualByComparingTo("9.67");
        assertThat(details.getFirst().recognized()).isEqualByComparingTo("0.33");
        assertThat(schedule.periods().getFirst().actualAmount()).isEqualByComparingTo("10.00");
        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void effectiveRateScheduleReturnsProjectedFromStoredSolve() {
        final Loan loan = enabledLoan(singleInstallment());
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        stubLoan(loan);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(LOAN_ID)).thenReturn(List.of(balance));
        when(loanDeferredChargeBalanceRepository.findByLoanIdAndLoanChargeIdAndDeletedFalseAndClosedFalse(LOAN_ID, CHARGE_ID))
                .thenReturn(Optional.of(balance));
        when(loanDeferredChargeEffectiveRateService.projectedAmounts(eq(loan), eq(balance), any()))
                .thenReturn(List.of(new BigDecimal("10.00")));

        final List<LoanDeferredChargeDetails> details = underTest.retrieveDeferredCharges(LOAN_ID);
        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);
        final LoanDeferredChargeCombinedAmortizationSchedule combined = underTest.retrieveCombinedAmortizationSchedule(LOAN_ID);

        assertThat(details.getFirst().unrecognized()).isEqualByComparingTo("10.00");
        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("10.00");
        assertThat(combined.periods().getFirst().projectedAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void effectiveRateScheduleAfterAdjustmentKeepsTheStoredSolveAndDoesNotSubtractTheAdjustmentAgain() {
        final LoanRepaymentScheduleInstallment first = installment(1, START, LocalDate.of(2026, 1, 16));
        final LoanRepaymentScheduleInstallment second = installment(2, LocalDate.of(2026, 1, 16), MATURITY);
        final Loan loan = enabledLoan(first, second);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        stubLoan(loan);
        when(loanDeferredChargeBalanceRepository.findByLoanIdAndLoanChargeIdAndDeletedFalseAndClosedFalse(LOAN_ID, CHARGE_ID))
                .thenReturn(Optional.of(balance));
        when(loanDeferredChargeEffectiveRateService.projectedAmounts(eq(loan), eq(balance), any()))
                .thenReturn(List.of(new BigDecimal("4.00"), new BigDecimal("2.00")));
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(TXN_ID, LOAN_ID))
                .thenReturn(List.of());

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("4.00");
        assertThat(schedule.periods().get(1).projectedAmount()).isEqualByComparingTo("2.00");
    }

    @Test
    void effectiveRateScheduleCapsAStitchedPlanThatStillExceedsTheNetDeferredAmount() {
        final LoanRepaymentScheduleInstallment first = installment(1, START, LocalDate.of(2026, 1, 16));
        final LoanRepaymentScheduleInstallment second = installment(2, LocalDate.of(2026, 1, 16), MATURITY);
        final Loan loan = enabledLoan(first, second);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        stubLoan(loan);
        when(loanDeferredChargeBalanceRepository.findByLoanIdAndLoanChargeIdAndDeletedFalseAndClosedFalse(LOAN_ID, CHARGE_ID))
                .thenReturn(Optional.of(balance));
        when(loanDeferredChargeEffectiveRateService.projectedAmounts(eq(loan), eq(balance), any()))
                .thenReturn(List.of(new BigDecimal("7.00"), new BigDecimal("5.00")));
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(TXN_ID, LOAN_ID))
                .thenReturn(List.of());

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("6.00");
        assertThat(schedule.periods().get(1).projectedAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void featureOffRejectsDeferredChargeReadsAndSummaryTotalsStayZero() {
        final Loan loan = mock(Loan.class);
        final LoanProductRelatedDetail detail = mock(LoanProductRelatedDetail.class);
        when(loanRepository.findOneWithNotFoundDetection(LOAN_ID, true)).thenReturn(loan);
        when(loan.getLoanProductRelatedDetail()).thenReturn(detail);
        when(detail.isEnableChargeAmortization()).thenReturn(false);

        final GeneralPlatformDomainRuleException error = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> underTest.retrieveDeferredCharges(LOAN_ID));
        final LoanDeferredChargeSummaryTotals totals = underTest.retrieveSummaryTotals(loan);

        assertThat(error.getGlobalisationMessageCode()).isEqualTo("error.msg.loan.is.not.enabled.charge.amortization");
        assertThat(totals.totalDeferredChargeIncome()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(totals.totalDeferredChargeIncomeRecognized()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(totals.totalDeferredChargeIncomeUnrecognized()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void missingLoanIsNotFound() {
        when(loanRepository.findOneWithNotFoundDetection(LOAN_ID, true)).thenThrow(new LoanNotFoundException(LOAN_ID));
        assertThrows(LoanNotFoundException.class, () -> underTest.retrieveDeferredCharges(LOAN_ID));
    }

    @Test
    void missingOpenBalanceIsNotFound() {
        final Loan loan = enabledLoan(singleInstallment());
        stubLoan(loan);
        when(loanDeferredChargeBalanceRepository.findByLoanIdAndLoanChargeIdAndDeletedFalseAndClosedFalse(LOAN_ID, CHARGE_ID))
                .thenReturn(Optional.empty());

        final LoanChargeNotFoundException failure = assertThrows(LoanChargeNotFoundException.class,
                () -> underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID));

        assertThat(failure.getGlobalisationMessageCode()).isEqualTo("error.msg.loanCharge.id.invalid.for.given.loan");
    }

    @Test
    void chargeExternalIdOutsideTheLoanIsNotFoundByThatExternalId() {
        final Loan loan = enabledLoan(singleInstallment());
        stubLoan(loan);
        final ExternalId externalId = new ExternalId("charge-of-another-loan");
        when(loanChargeRepository.findIdByExternalIdAndLoanId(externalId, LOAN_ID)).thenReturn(Optional.empty());

        final LoanChargeNotFoundException failure = assertThrows(LoanChargeNotFoundException.class,
                () -> underTest.retrieveAmortizationSchedule(LOAN_ID, externalId));

        assertThat(failure.getGlobalisationMessageCode()).isEqualTo("error.msg.loanCharge.external.id.invalid");
        assertThat(failure.getDefaultUserMessage()).contains("charge-of-another-loan");
    }

    @Test
    void missingOpenBalanceByExternalIdDoesNotExposeTheInternalId() {
        final Loan loan = enabledLoan(singleInstallment());
        stubLoan(loan);
        final ExternalId externalId = new ExternalId("charge-without-balance");
        when(loanChargeRepository.findIdByExternalIdAndLoanId(externalId, LOAN_ID)).thenReturn(Optional.of(CHARGE_ID));
        when(loanDeferredChargeBalanceRepository.findByLoanIdAndLoanChargeIdAndDeletedFalseAndClosedFalse(LOAN_ID, CHARGE_ID))
                .thenReturn(Optional.empty());

        final LoanChargeNotFoundException failure = assertThrows(LoanChargeNotFoundException.class,
                () -> underTest.retrieveAmortizationSchedule(LOAN_ID, externalId));

        assertThat(failure.getGlobalisationMessageCode()).isEqualTo("error.msg.loanCharge.external.id.invalid");
    }

    @Test
    void balanceWithoutAppliedWindowKeepsTheContractualPlan() {
        final LocalDate middle = LocalDate.of(2026, 1, 16);
        final Loan loan = enabledLoan(installment(1, START, middle), installment(2, middle, MATURITY));
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        assertThat(balance.getAppliedWindowEndDate()).isNull();
        balance.setUnrecognizedAmount(new BigDecimal("9.33"));
        stubSchedule(loan, balance,
                List.of(mapping(START, AmortizationType.AM, "0.33"), mapping(START.plusDays(1), AmortizationType.AM, "0.34")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertContractualTwoPeriodPlan(schedule);
        assertThat(schedule.periods().getFirst().actualAmount()).isEqualByComparingTo("0.67");
        assertThat(schedule.periods().get(1).actualAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void summaryTotalsSumOpenBalancesWhenTheFeatureIsOn() {
        final Loan loan = enabledLoan();
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setUnrecognizedAmount(new BigDecimal("9.67"));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(LOAN_ID)).thenReturn(List.of(balance));

        final LoanDeferredChargeSummaryTotals totals = underTest.retrieveSummaryTotals(loan);

        assertThat(totals.totalDeferredChargeIncome()).isEqualByComparingTo("10.00");
        assertThat(totals.totalDeferredChargeIncomeRecognized()).isEqualByComparingTo("0.33");
        assertThat(totals.totalDeferredChargeIncomeUnrecognized()).isEqualByComparingTo("9.67");
    }

    @Test
    void mappingOnTheLastDueDateIsBookedOnTheLastInstallment() {
        final Loan loan = enabledLoan(singleInstallment());
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        stubSchedule(loan, balance, List.of(mapping(MATURITY, AmortizationType.AM, "1.00")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods().getFirst().actualAmount()).isEqualByComparingTo("1.00");
    }

    @Test
    void mappingAfterTheLastDueDateIsBookedOnTheLastInstallment() {
        final Loan loan = enabledLoan(singleInstallment());
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        stubSchedule(loan, balance, List.of(mapping(MATURITY.plusDays(5), AmortizationType.AM, "10.00")));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods().getFirst().actualAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void invertedWindowPutsThePlanOnThePeriodThatContainsTheChargeDate() {
        final LoanRepaymentScheduleInstallment first = installment(1, START, LocalDate.of(2026, 1, 16));
        final LoanRepaymentScheduleInstallment second = installment(2, LocalDate.of(2026, 1, 16), MATURITY);
        final Loan loan = enabledLoan(first, second);
        final LocalDate chargeDate = MATURITY.plusDays(5);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), chargeDate, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        stubSchedule(loan, balance, List.of(mapping(chargeDate, AmortizationType.AM, "10.00")));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("0.00");
        assertThat(schedule.periods().get(1).projectedAmount()).isEqualByComparingTo("10.00");
        assertThat(schedule.periods().get(1).actualAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void earlyPayoffKeepsTheContractualPlanWhenInstallmentsAreUnchanged() {
        final LoanRepaymentScheduleInstallment first = installment(1, START, LocalDate.of(2026, 1, 16));
        final LoanRepaymentScheduleInstallment second = installment(2, LocalDate.of(2026, 1, 16), MATURITY);
        final Loan loan = enabledLoan(first, second);
        final LocalDate closedOn = LocalDate.of(2026, 1, 16);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        stubSchedule(loan, balance, List.of(mapping(closedOn, AmortizationType.AM, "10.00")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertContractualTwoPeriodPlan(schedule);
        assertThat(schedule.periods().get(1).actualAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void overpayKeepsTheContractualPlanWhenActualMaturityIsCleared() {
        final LoanRepaymentScheduleInstallment first = installment(1, START, LocalDate.of(2026, 1, 16));
        final LoanRepaymentScheduleInstallment second = installment(2, LocalDate.of(2026, 1, 16), MATURITY);
        final Loan loan = enabledLoan(first, second);
        final LocalDate overpaidOn = LocalDate.of(2026, 1, 16);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        stubSchedule(loan, balance, List.of(mapping(overpaidOn, AmortizationType.AM, "10.00")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertContractualTwoPeriodPlan(schedule);
        assertThat(schedule.periods().get(1).actualAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void payoffAfterContractualMaturityKeepsTheContractualPlan() {
        final LoanRepaymentScheduleInstallment first = installment(1, START, LocalDate.of(2026, 1, 16));
        final LoanRepaymentScheduleInstallment second = installment(2, LocalDate.of(2026, 1, 16), MATURITY);
        final Loan loan = enabledLoan(first, second);
        final LocalDate closedOn = MATURITY.plusDays(5);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        stubSchedule(loan, balance, List.of(mapping(closedOn, AmortizationType.AM, "10.00")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertContractualTwoPeriodPlan(schedule);
        assertThat(schedule.periods().get(1).actualAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void chargeOffKeepsTheContractualPlanWhenInstallmentsAreUnchanged() {
        final LoanRepaymentScheduleInstallment first = installment(1, START, LocalDate.of(2026, 1, 16));
        final LoanRepaymentScheduleInstallment second = installment(2, LocalDate.of(2026, 1, 16), MATURITY);
        final Loan loan = enabledLoan(first, second);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("8.00"));
        stubSchedule(loan, balance,
                List.of(mapping(START.plusDays(1), AmortizationType.AM, "2.00"), mapping(START.plusDays(1), AmortizationType.AM, "8.00")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertContractualTwoPeriodPlan(schedule);
        assertThat(schedule.periods().getFirst().actualAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void accelerateMaturityRemapsThePlanOntoTheShortenedInstallments() {
        final LocalDate acceleratedDue = LocalDate.of(2026, 1, 10);
        final Loan loan = enabledLoan(installment(1, START, acceleratedDue));
        when(loan.getExpectedMaturityDate()).thenReturn(acceleratedDue);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setAppliedWindowEndDate(MATURITY);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("8.00"));
        stubSchedule(loan, balance, List.of(mapping(acceleratedDue, AmortizationType.AM, "10.00")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods()).hasSize(1);
        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("10.00");
        assertThat(schedule.periods().getFirst().actualAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void accelerateMaturityRemapsThePlanOntoTwoShortenedInstallments() {
        final LocalDate firstDue = LocalDate.of(2026, 1, 31);
        final LocalDate acceleratedDue = LocalDate.of(2026, 2, 15);
        final LocalDate originalMaturity = LocalDate.of(2026, 4, 1);
        final Loan loan = enabledLoan(installment(1, START, firstDue), installment(2, firstDue, acceleratedDue));
        when(loan.getExpectedMaturityDate()).thenReturn(acceleratedDue);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setAppliedWindowEndDate(originalMaturity);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("4.89"));
        stubSchedule(loan, balance, List.of(mapping(acceleratedDue, AmortizationType.AM, "10.00")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        final BigDecimal firstPeriod = EqualAmortizationUtil
                .calculateTotalAmortizationTillDate(new BigDecimal("10.00"), START, List.of(), acceleratedDue, firstDue, EUR).getAmount();
        assertThat(schedule.periods()).hasSize(2);
        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo(firstPeriod);
        assertThat(schedule.periods().get(1).projectedAmount()).isEqualByComparingTo(new BigDecimal("10.00").subtract(firstPeriod));
        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("6.67");
        assertThat(schedule.periods().get(1).projectedAmount()).isEqualByComparingTo("3.33");
    }

    @Test
    void contractTerminationProjectsTheFullAmountOnTheShortenedInstallment() {
        final LocalDate originalMaturity = LocalDate.of(2026, 1, 6);
        final LocalDate terminationDate = LocalDate.of(2026, 1, 4);
        final Loan loan = enabledLoan(installment(1, START, terminationDate));
        when(loan.getExpectedMaturityDate()).thenReturn(terminationDate);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setAppliedWindowEndDate(originalMaturity);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        stubSchedule(loan, balance,
                List.of(mapping(START, AmortizationType.AM, "2.00"), mapping(START.plusDays(1), AmortizationType.AM, "2.00"),
                        mapping(START.plusDays(2), AmortizationType.AM, "2.00"), mapping(terminationDate, AmortizationType.AM, "4.00")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods()).hasSize(1);
        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("10.00");
        assertThat(schedule.periods().getFirst().actualAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void reAgeSpreadsThePlanOverTheExtendedInstallments() {
        final LocalDate extendedMaturity = LocalDate.of(2026, 2, 15);
        final LoanRepaymentScheduleInstallment first = installment(1, START, LocalDate.of(2026, 1, 16));
        final LoanRepaymentScheduleInstallment second = installment(2, LocalDate.of(2026, 1, 16), MATURITY);
        final LoanRepaymentScheduleInstallment third = installment(3, MATURITY, extendedMaturity);
        final Loan loan = enabledLoan(first, second, third);
        when(loan.getExpectedMaturityDate()).thenReturn(extendedMaturity);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        stubSchedule(loan, balance, List.of());

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        final BigDecimal firstPeriod = EqualAmortizationUtil.calculateTotalAmortizationTillDate(new BigDecimal("10.00"), START, List.of(),
                extendedMaturity, LocalDate.of(2026, 1, 16), EUR).getAmount();
        final BigDecimal secondPeriod = EqualAmortizationUtil
                .calculateTotalAmortizationTillDate(new BigDecimal("10.00"), START, List.of(), extendedMaturity, MATURITY, EUR).getAmount()
                .subtract(firstPeriod);
        assertThat(schedule.periods()).hasSize(3);
        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo(firstPeriod);
        assertThat(schedule.periods().get(1).projectedAmount()).isEqualByComparingTo(secondPeriod);
        assertThat(schedule.periods().get(2).projectedAmount()).isGreaterThan(BigDecimal.ZERO);
        final BigDecimal planned = schedule.periods().stream().map(LoanDeferredChargeAmortizationPeriod::projectedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(planned).isEqualByComparingTo("10.00");
    }

    @Test
    void lengtheningAfterRecognitionKeepsElapsedPlanAndSpreadsRemainingOverDaysLeft() {
        final LocalDate originalMaturity = LocalDate.of(2026, 1, 6);
        final LocalDate extendedMaturity = LocalDate.of(2026, 1, 31);
        final LocalDate windowStart = LocalDate.of(2026, 1, 4);
        final Loan loan = enabledLoan(installment(1, START, windowStart), installment(2, windowStart, extendedMaturity));
        when(loan.getExpectedMaturityDate()).thenReturn(extendedMaturity);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setAppliedWindowEndDate(originalMaturity);
        balance.setUnrecognizedAmount(new BigDecimal("4.00"));
        stubSchedule(loan, balance, List.of(mapping(START, AmortizationType.AM, "2.00"),
                mapping(START.plusDays(1), AmortizationType.AM, "2.00"), mapping(START.plusDays(2), AmortizationType.AM, "2.00")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods()).hasSize(2);
        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("6.00");
        assertThat(schedule.periods().get(1).projectedAmount()).isEqualByComparingTo("4.00");
        assertThat(schedule.periods().getFirst().actualAmount()).isEqualByComparingTo("6.00");
        assertThat(schedule.periods().get(1).actualAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void fullyRecognizedLengthenedLoanKeepsTheStoredRemainingWindowPlan() {
        final LocalDate extendedMaturity = LocalDate.of(2026, 1, 31);
        final LocalDate windowStart = LocalDate.of(2026, 1, 4);
        final Loan loan = enabledLoan(installment(1, START, windowStart), installment(2, windowStart, extendedMaturity));
        when(loan.getExpectedMaturityDate()).thenReturn(extendedMaturity);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setAppliedWindowEndDate(extendedMaturity);
        balance.setWindowStartDate(windowStart);
        balance.setRecognizedBeforeWindow(new BigDecimal("6.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        stubSchedule(loan, balance,
                List.of(mapping(START, AmortizationType.AM, "2.00"), mapping(START.plusDays(1), AmortizationType.AM, "2.00"),
                        mapping(START.plusDays(2), AmortizationType.AM, "2.00"), mapping(windowStart, AmortizationType.AM, "4.00")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods()).hasSize(2);
        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("6.00");
        assertThat(schedule.periods().get(1).projectedAmount()).isEqualByComparingTo("4.00");
    }

    @Test
    void chargeOnMaturityProjectsTheFullAmountOnTheZeroLengthWindow() {
        final Loan loan = enabledLoan(singleInstallment());
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), MATURITY, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        stubSchedule(loan, balance, List.of(mapping(MATURITY, AmortizationType.AM, "10.00")));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("10.00");
        assertThat(schedule.periods().getFirst().actualAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void adjustmentAfterTheWindowEndReducesThePlanWhenThePeriodReachesMaturity() {
        final Loan loan = enabledLoan(singleInstallment());
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        stubLoan(loan);
        when(loanDeferredChargeBalanceRepository.findByLoanIdAndLoanChargeIdAndDeletedFalseAndClosedFalse(LOAN_ID, CHARGE_ID))
                .thenReturn(Optional.of(balance));
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(TXN_ID, LOAN_ID))
                .thenReturn(List.of());

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("6.00");
    }

    @Test
    void laterAdjustmentReducesTheLastPeriodFirst() {
        final LoanRepaymentScheduleInstallment first = installment(1, START, LocalDate.of(2026, 1, 16));
        final LoanRepaymentScheduleInstallment second = installment(2, LocalDate.of(2026, 1, 16), MATURITY);
        final Loan loan = enabledLoan(first, second);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        stubLoan(loan);
        when(loanDeferredChargeBalanceRepository.findByLoanIdAndLoanChargeIdAndDeletedFalseAndClosedFalse(LOAN_ID, CHARGE_ID))
                .thenReturn(Optional.of(balance));
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(TXN_ID, LOAN_ID))
                .thenReturn(List.of());

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("5.00");
        assertThat(schedule.periods().get(1).projectedAmount()).isEqualByComparingTo("1.00");
    }

    @Test
    void unpairedAmountAdjustmentReducesTheRemainingPlanLikeCob() {
        final Loan loan = enabledLoan(singleInstallment());
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        stubSchedule(loan, balance, List.of());

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void linkedWaiverAdjustmentIsIncludedInTheProjectedPlan() {
        final Loan loan = enabledLoan(singleInstallment());
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        stubLoan(loan);
        when(loanDeferredChargeBalanceRepository.findByLoanIdAndLoanChargeIdAndDeletedFalseAndClosedFalse(LOAN_ID, CHARGE_ID))
                .thenReturn(Optional.of(balance));
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(TXN_ID, LOAN_ID))
                .thenReturn(List.of());

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo("6.00");
    }

    @Test
    void midWindowAdjustmentReducesTheThreePeriodPlanFromTheLastPeriod() {
        final Loan loan = threePeriodLoan();
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        stubSchedule(loan, balance, List.of(mapping(LocalDate.of(2026, 1, 30), AmortizationType.AM, "3.33"),
                mapping(LocalDate.of(2026, 2, 15), AmortizationType.AM, "1.78")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertProjected(schedule, "3.33", "2.67", "0.00");
        assertActual(schedule, "3.33", "1.78", "0.00");
    }

    @Test
    void midWindowAdjustmentKeepsActualWhenTheBookedRowsStayNonNegative() {
        final Loan loan = threePeriodLoan();
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        stubSchedule(loan, balance,
                List.of(mapping(LocalDate.of(2026, 1, 30), AmortizationType.AM, "3.33"),
                        mapping(LocalDate.of(2026, 2, 15), AmortizationType.AM, "1.78"),
                        mapping(LocalDate.of(2026, 2, 15), AmortizationType.AM_ADJ, "0.09")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertProjected(schedule, "3.33", "2.67", "0.00");
        assertActual(schedule, "3.33", "1.69", "0.00");
    }

    @Test
    void adjustmentAfterFullRecognitionCarriesTheNegativeActualBackwards() {
        final Loan loan = threePeriodLoan();
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        stubSchedule(loan, balance,
                List.of(mapping(LocalDate.of(2026, 1, 30), AmortizationType.AM, "3.33"),
                        mapping(LocalDate.of(2026, 3, 1), AmortizationType.AM, "3.34"),
                        mapping(LocalDate.of(2026, 3, 31), AmortizationType.AM, "3.33")));

        final LoanDeferredChargeAmortizationSchedule beforeAdjustmentReversal = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertProjected(beforeAdjustmentReversal, "3.33", "2.67", "0.00");
        assertActual(beforeAdjustmentReversal, "3.33", "3.34", "3.33");

        stubSchedule(loan, balance,
                List.of(mapping(LocalDate.of(2026, 1, 30), AmortizationType.AM, "3.33"),
                        mapping(LocalDate.of(2026, 3, 1), AmortizationType.AM, "3.34"),
                        mapping(LocalDate.of(2026, 3, 31), AmortizationType.AM, "3.33"),
                        mapping(LocalDate.of(2026, 4, 10), AmortizationType.AM_ADJ, "4.00")));

        final LoanDeferredChargeAmortizationSchedule afterAdjustmentReversal = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertProjected(afterAdjustmentReversal, "3.33", "2.67", "0.00");
        assertActual(afterAdjustmentReversal, "3.33", "2.67", "0.00");
    }

    @Test
    void largeMidWindowAdjustmentCarriesTheNegativeRowsBackwards() {
        final Loan loan = threePeriodLoan();
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setAmountAdjustment(new BigDecimal("8.00"));
        stubSchedule(loan, balance,
                List.of(mapping(LocalDate.of(2026, 1, 30), AmortizationType.AM, "3.33"),
                        mapping(LocalDate.of(2026, 2, 15), AmortizationType.AM, "1.78"),
                        mapping(LocalDate.of(2026, 2, 15), AmortizationType.AM_ADJ, "3.11")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertProjected(schedule, "2.00", "0.00", "0.00");
        assertActual(schedule, "2.00", "0.00", "0.00");
    }

    @Test
    void numberOfDaysAdjustmentAfterTheWindowCarriesTheNegativeActualBackwards() {
        final LocalDate firstDue = LocalDate.of(2026, 1, 31);
        final LocalDate secondDue = LocalDate.of(2026, 3, 2);
        final LocalDate maturity = LocalDate.of(2026, 4, 1);
        final Loan loan = enabledLoan(installment(1, START, firstDue), installment(2, firstDue, secondDue),
                installment(3, secondDue, maturity));
        when(loan.getExpectedMaturityDate()).thenReturn(maturity);
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, START.plusDays(10),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationCalculationType.FLAT);
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        stubSchedule(loan, balance, List.of(mapping(START.plusDays(10), AmortizationType.AM, "10.00"),
                mapping(LocalDate.of(2026, 2, 15), AmortizationType.AM_ADJ, "4.00")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertProjected(schedule, "6.00", "0.00", "0.00");
        assertActual(schedule, "6.00", "0.00", "0.00");
    }

    @Test
    void combinedScheduleSumsChargesAfterEachChargeIsReduced() {
        final Loan loan = threePeriodLoan();
        final LoanDeferredChargeBalance first = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        first.setAmountAdjustment(new BigDecimal("4.00"));
        final LoanCharge secondCharge = mock(LoanCharge.class);
        lenient().when(secondCharge.getId()).thenReturn(22L);
        lenient().when(secondCharge.getLoan()).thenReturn(loan);
        final LoanTransaction secondTxn = mockTxn(11L);
        final LoanDeferredChargeBalance second = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        second.setLoanCharge(secondCharge);
        second.setLoanTransaction(secondTxn);
        stubLoan(loan);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(LOAN_ID)).thenReturn(List.of(first, second));
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(TXN_ID, LOAN_ID))
                .thenReturn(List.of(mapping(LocalDate.of(2026, 1, 30), AmortizationType.AM, "3.33"),
                        mapping(LocalDate.of(2026, 3, 1), AmortizationType.AM, "3.34"),
                        mapping(LocalDate.of(2026, 3, 31), AmortizationType.AM, "3.33"),
                        mapping(LocalDate.of(2026, 4, 10), AmortizationType.AM_ADJ, "4.00")));
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(11L, LOAN_ID))
                .thenReturn(List.of(mapping(LocalDate.of(2026, 1, 30), AmortizationType.AM, "3.33"),
                        mapping(LocalDate.of(2026, 3, 1), AmortizationType.AM, "3.34"),
                        mapping(LocalDate.of(2026, 3, 31), AmortizationType.AM, "3.33")));

        final LoanDeferredChargeCombinedAmortizationSchedule combined = underTest.retrieveCombinedAmortizationSchedule(LOAN_ID);

        assertThat(combined.periods().getFirst().projectedAmount()).isEqualByComparingTo("6.66");
        assertThat(combined.periods().get(1).projectedAmount()).isEqualByComparingTo("6.01");
        assertThat(combined.periods().get(2).projectedAmount()).isEqualByComparingTo("3.33");
        assertThat(combined.periods().getFirst().actualAmount()).isEqualByComparingTo("6.66");
        assertThat(combined.periods().get(1).actualAmount()).isEqualByComparingTo("6.01");
        assertThat(combined.periods().get(2).actualAmount()).isEqualByComparingTo("3.33");
    }

    @Test
    void waiveAfterFullRecognitionClearsEveryPeriod() {
        final Loan loan = threePeriodLoan();
        final LoanDeferredChargeBalance balance = openBalance(loan, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationCalculationType.FLAT);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        stubSchedule(loan, balance,
                List.of(mapping(LocalDate.of(2026, 1, 30), AmortizationType.AM, "3.33"),
                        mapping(LocalDate.of(2026, 3, 1), AmortizationType.AM, "3.34"),
                        mapping(LocalDate.of(2026, 3, 31), AmortizationType.AM, "3.33"),
                        mapping(LocalDate.of(2026, 4, 10), AmortizationType.AM_ADJ, "10.00")));

        final LoanDeferredChargeAmortizationSchedule schedule = underTest.retrieveAmortizationSchedule(LOAN_ID, CHARGE_ID);

        assertProjected(schedule, "0.00", "0.00", "0.00");
        assertActual(schedule, "0.00", "0.00", "0.00");
    }

    private void assertAc2(final List<LoanDeferredChargeAmortizationPeriod> periods, final LocalDate exclusiveElapsedEnd,
            final LoanDeferredChargeBalance balance, final LocalDate windowEnd) {
        final BigDecimal actual = periods.stream().map(LoanDeferredChargeAmortizationPeriod::actualAmount).reduce(BigDecimal.ZERO,
                BigDecimal::add);
        final BigDecimal remainder = EqualAmortizationUtil
                .calculateTotalAmortizationTillDate(balance.getAmount(), balance.getDate(), List.of(), windowEnd, windowEnd, EUR)
                .getAmount().subtract(EqualAmortizationUtil.calculateTotalAmortizationTillDate(balance.getAmount(), balance.getDate(),
                        List.of(), windowEnd, exclusiveElapsedEnd, EUR).getAmount());
        final BigDecimal deferred = balance.getAmount()
                .subtract(balance.getAmountAdjustment() == null ? BigDecimal.ZERO : balance.getAmountAdjustment());
        assertThat(actual.add(remainder)).isEqualByComparingTo(deferred);
    }

    private void stubLoan(final Loan loan) {
        when(loanRepository.findOneWithNotFoundDetection(LOAN_ID, true)).thenReturn(loan);
    }

    private void stubSchedule(final Loan loan, final LoanDeferredChargeBalance balance,
            final List<AmortizationAllocationMappingDTO> mappings) {
        stubLoan(loan);
        when(loanDeferredChargeBalanceRepository.findByLoanIdAndLoanChargeIdAndDeletedFalseAndClosedFalse(LOAN_ID, CHARGE_ID))
                .thenReturn(Optional.of(balance));
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(TXN_ID, LOAN_ID))
                .thenReturn(mappings);
    }

    private Loan threePeriodLoan() {
        final LocalDate firstDue = LocalDate.of(2026, 1, 31);
        final LocalDate secondDue = LocalDate.of(2026, 3, 2);
        final LocalDate maturity = LocalDate.of(2026, 4, 1);
        final Loan loan = enabledLoan(installment(1, START, firstDue), installment(2, firstDue, secondDue),
                installment(3, secondDue, maturity));
        when(loan.getExpectedMaturityDate()).thenReturn(maturity);
        return loan;
    }

    private void assertProjected(final LoanDeferredChargeAmortizationSchedule schedule, final String first, final String second,
            final String third) {
        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo(first);
        assertThat(schedule.periods().get(1).projectedAmount()).isEqualByComparingTo(second);
        assertThat(schedule.periods().get(2).projectedAmount()).isEqualByComparingTo(third);
    }

    private void assertActual(final LoanDeferredChargeAmortizationSchedule schedule, final String first, final String second,
            final String third) {
        assertThat(schedule.periods().getFirst().actualAmount()).isEqualByComparingTo(first);
        assertThat(schedule.periods().get(1).actualAmount()).isEqualByComparingTo(second);
        assertThat(schedule.periods().get(2).actualAmount()).isEqualByComparingTo(third);
    }

    private void assertContractualTwoPeriodPlan(final LoanDeferredChargeAmortizationSchedule schedule) {
        final BigDecimal firstPeriod = EqualAmortizationUtil
                .calculateTotalAmortizationTillDate(new BigDecimal("10.00"), START, List.of(), MATURITY, LocalDate.of(2026, 1, 16), EUR)
                .getAmount();
        assertThat(schedule.periods().getFirst().projectedAmount()).isEqualByComparingTo(firstPeriod);
        assertThat(schedule.periods().get(1).projectedAmount()).isEqualByComparingTo(new BigDecimal("10.00").subtract(firstPeriod));
    }

    private Loan enabledLoan(final LoanRepaymentScheduleInstallment... installments) {
        final Loan loan = mock(Loan.class);
        final LoanProductRelatedDetail detail = mock(LoanProductRelatedDetail.class);
        lenient().when(loan.getId()).thenReturn(LOAN_ID);
        when(loan.getLoanProductRelatedDetail()).thenReturn(detail);
        when(detail.isEnableChargeAmortization()).thenReturn(true);
        lenient().when(loan.getCurrency()).thenReturn(EUR);
        lenient().when(loan.getExpectedMaturityDate()).thenReturn(MATURITY);
        lenient().when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installments));
        return loan;
    }

    private LoanDeferredChargeBalance openBalance(final Loan loan, final BigDecimal amount, final LocalDate date, final LocalDate windowEnd,
            final ChargeAmortizationPeriodType periodType, final ChargeAmortizationCalculationType calculationType) {
        final LoanCharge loanCharge = mock(LoanCharge.class);
        lenient().when(loanCharge.getId()).thenReturn(CHARGE_ID);
        lenient().when(loanCharge.getLoan()).thenReturn(loan);
        lenient().when(loanCharge.getAmortizationDays()).thenReturn(periodType == ChargeAmortizationPeriodType.NUMBER_OF_DAYS ? 10 : null);
        final LoanTransaction deferredTxn = mockTxn(TXN_ID);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanCharge(loanCharge);
        balance.setLoanTransaction(deferredTxn);
        balance.setAmount(amount);
        balance.setAmountAdjustment(BigDecimal.ZERO);
        balance.setUnrecognizedAmount(amount);
        balance.setDate(date);
        balance.setWindowEndDate(windowEnd);
        balance.setPeriodType(periodType);
        balance.setCalculationType(calculationType);
        balance.setIncomeType(ChargeAmortizationIncomeType.FEE);
        return balance;
    }

    private LoanTransaction mockTxn(final Long id) {
        final LoanTransaction txn = mock(LoanTransaction.class);
        lenient().when(txn.getId()).thenReturn(id);
        return txn;
    }

    private LoanRepaymentScheduleInstallment singleInstallment() {
        return installment(1, START, MATURITY);
    }

    private LoanRepaymentScheduleInstallment installment(final int number, final LocalDate fromDate, final LocalDate dueDate) {
        final LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        lenient().when(installment.getInstallmentNumber()).thenReturn(number);
        lenient().when(installment.getFromDate()).thenReturn(fromDate);
        lenient().when(installment.getDueDate()).thenReturn(dueDate);
        return installment;
    }

    private AmortizationAllocationMappingDTO mapping(final LocalDate date, final AmortizationType type, final String amount) {
        return new AmortizationAllocationMappingDTO(99L, ExternalId.empty(), date, type, new BigDecimal(amount));
    }
}
