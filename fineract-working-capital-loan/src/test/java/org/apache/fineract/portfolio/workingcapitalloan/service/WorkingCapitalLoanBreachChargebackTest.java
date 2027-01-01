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
package org.apache.fineract.portfolio.workingcapitalloan.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.data.TransactionDateAndAmountHolder;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBalance;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBreachSchedule;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodFrequencyType;
import org.apache.fineract.portfolio.workingcapitalloan.mapper.WorkingCapitalLoanBreachScheduleMapper;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBalanceRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBreachActionRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBreachScheduleRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanNearBreachActionRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.apache.fineract.portfolio.workingcapitalloanbreach.domain.WorkingCapitalBreach;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalBreachAmountCalculationType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * The effect of a chargeback on the breach schedule: 30-day periods from 1 January 2026 with a minimum payment of
 * 1,000. The repository queries run against the list of periods.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkingCapitalLoanBreachChargebackTest {

    private static final Long LOAN_ID = 1L;
    private static final BigDecimal BASE = new BigDecimal("1000");
    private static final LocalDate START = LocalDate.of(2026, 1, 1);

    @Mock
    private WorkingCapitalLoanChargebackAfterMaturityResolver chargebackAfterMaturityResolver;
    @Mock
    private WorkingCapitalLoanChargedBackChargeTracker chargedBackChargeTracker;
    @Mock
    private WorkingCapitalLoanBreachScheduleRepository repository;
    @Mock
    private WorkingCapitalLoanBreachScheduleMapper mapper;
    @Mock
    private WorkingCapitalLoanRepository loanRepository;
    @Mock
    private WorkingCapitalLoanBreachActionRepository breachActionRepository;
    @Mock
    private WorkingCapitalLoanNearBreachActionRepository nearBreachActionRepository;
    @Mock
    private WorkingCapitalLoanTransactionRepository transactionRepository;
    @Mock
    private WorkingCapitalLoanBalanceRepository balanceRepository;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private WorkingCapitalLoanNearBreachEvaluationService nearBreachEvaluationService;
    @Mock
    private WorkingCapitalBreach breach;
    @Mock
    private WorkingCapitalLoanBalance balance;

    private final List<WorkingCapitalLoanBreachSchedule> periods = new ArrayList<>();
    private final WorkingCapitalLoanProductRelatedDetails details = new WorkingCapitalLoanProductRelatedDetails();
    private final WorkingCapitalLoan loan = new WorkingCapitalLoan();
    private WorkingCapitalLoanBreachScheduleServiceImpl underTest;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        MoneyHelper.initializeTenantRoundingMode("default", 4);
        underTest = new WorkingCapitalLoanBreachScheduleServiceImpl(repository, mapper, loanRepository, breachActionRepository,
                nearBreachActionRepository, transactionRepository, balanceRepository, businessEventNotifierService,
                new WorkingCapitalLoanActiveBreachResetResolver(breachActionRepository),
                new WorkingCapitalLoanNearBreachRederivation(nearBreachEvaluationService, businessEventNotifierService),
                chargebackAfterMaturityResolver, chargedBackChargeTracker);
        when(breach.getBreachAmount()).thenReturn(BASE);
        when(breach.getBreachAmountCalculationType()).thenReturn(WorkingCapitalBreachAmountCalculationType.FLAT);
        when(breach.getBreachFrequency()).thenReturn(30);
        when(breach.getBreachFrequencyType()).thenReturn(WorkingCapitalLoanPeriodFrequencyType.DAYS);
        details.setBreach(breach);
        loan.setId(LOAN_ID);
        loan.setLoanStatus(LoanStatus.ACTIVE);
        loan.setLoanProductRelatedDetails(details);
        when(balance.getWcLoan()).thenReturn(loan);
        when(balanceRepository.findByWcLoan_Id(LOAN_ID)).thenReturn(Optional.of(balance));
        principalOutstanding("8050");
        when(nearBreachEvaluationService.resolveParameters(loan)).thenReturn(Optional.empty());

        when(repository.findByLoanIdOrderByPeriodNumberAsc(LOAN_ID)).thenAnswer(invocation -> List.copyOf(periods));
        when(repository.findTopByLoanIdOrderByPeriodNumberDesc(LOAN_ID)).thenAnswer(invocation -> Optional.of(periods.getLast()));
        when(repository.findByLoanIdAndBreachIsNullAndToDateLessThanEqualOrderByPeriodNumberAsc(any(), any()))
                .thenAnswer(invocation -> periods.stream().filter(period -> period.getBreach() == null)
                        .filter(period -> !period.getToDate().isAfter(invocation.getArgument(1))).toList());
        when(repository.saveAllAndFlush(any())).thenAnswer(invocation -> {
            final Iterable<WorkingCapitalLoanBreachSchedule> saved = invocation.getArgument(0);
            saved.forEach(period -> {
                if (!periods.contains(period)) {
                    period.setId((long) period.getPeriodNumber());
                    periods.add(period);
                }
            });
            return List.copyOf(periods);
        });
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCacheForTenant("default");
    }

    @Test
    void chargebackRaisesTheMinimumPaymentOfItsPeriod() {
        addPeriod(1, "1000", false);

        postChargeback(20, "50");

        assertPeriod(1, "1050", "1000", "50", null);
        assertThat(period(1).getBaseMinPaymentAmount()).isEqualByComparingTo(BASE);
        assertThat(period(1).getChargebackAmount()).isEqualByComparingTo("50");
    }

    @Test
    void chargebackInTheSecondPeriodGeneratesItAndDoesNotChangeTheFirstPeriod() {
        addPeriod(1, "1000", false);

        postChargeback(40, "50");

        assertThat(periods).hasSize(2);
        assertPeriod(1, "1000", "1000", "0", false);
        assertPeriod(2, "1050", "0", "1050", null);
    }

    @Test
    void chargebackOnTheLastDayOfAPeriodStaysInThatPeriod() {
        addPeriod(1, "1000", false);

        postChargeback(29, "50");

        assertThat(periods).hasSize(1);
        assertPeriod(1, "1050", "1000", "50", null);
    }

    @Test
    void settingOffLeavesTheMinimumPaymentOnChargebackUndoAndReplay() {
        details.setChargebackRaisesBreachMinimumPayment(false);
        addPeriod(1, "1000", false);

        postChargeback(20, "50");
        underTest.reprocessBreachSchedule(loan);
        assertPeriod(1, "1000", "0", "1000", null);
        period(1).setPaidAmount(BASE);
        undoChargeback();

        assertPeriod(1, "1000", "1000", "0", false);
        assertThat(period(1).getChargebackAmount()).isEqualByComparingTo("0");
        verify(transactionRepository, never()).findActiveChargebackAmounts(any());
    }

    @Test
    void delinquencySettingDoesNotAffectBreach() {
        details.setChargebackRaisesDelinquencyMinimumPayment(false);
        addPeriod(1, "1000", false);

        postChargeback(20, "50");

        assertPeriod(1, "1050", "1000", "50", null);
    }

    @Test
    void undoTakesTheChargebackBackFromAnEndedPeriod() {
        addPeriod(1, "1000", false);
        postChargeback(20, "50");
        addPeriod(2, "0", null);
        businessDate(40);
        period(1).setBreach(true);

        undoChargeback();

        assertPeriod(1, "1000", "1000", "0", false);
        assertPeriod(2, "1000", "0", "1000", null);
    }

    /** A backdated repayment made an overpayment of 20 before the chargeback, and it pays 20 of the chargeback back. */
    @Test
    void overpaymentBeforeTheChargebackCountsOnce() {
        addPeriod(1, "1020", false);
        principalOutstanding("30");

        postChargeback(20, "50");

        assertPeriod(1, "1050", "1020", "30", null);
    }

    @Test
    void reprocessKeepsTheChargeback() {
        addPeriod(1, "1000", false);
        postChargeback(20, "50");
        when(transactionRepository.fetchTransactionDateAndAmount(LOAN_ID, LoanTransactionType.getRepaymentLikeTransactionTypes()))
                .thenReturn(List.of(new TransactionDateAndAmountHolder(START.plusDays(5), BASE)));

        underTest.reprocessBreachSchedule(loan);
        underTest.recalculateMinimumPayment(loan);

        assertPeriod(1, "1050", "1000", "50", null);
    }

    @Test
    void newMinimumPaymentKeepsTheChargeback() {
        addPeriod(1, "1000", false);
        postChargeback(20, "50");
        when(breach.getBreachAmount()).thenReturn(new BigDecimal("1200"));

        underTest.recalculateMinimumPayment(loan);

        assertPeriod(1, "1250", "1000", "250", null);
        assertThat(period(1).getBaseMinPaymentAmount()).isEqualByComparingTo("1200");
    }

    @Test
    void raisedMinimumPaymentIsNotMoreThanTheBalance() {
        addPeriod(1, "0", null);
        principalOutstanding("80");

        postChargeback(20, "50");

        assertPeriod(1, "80", "0", "80", null);
    }

    /** Near the end of the loan: 30 of principal and 20 of a charged-back fee are left. */
    @Test
    void theMinimumPaymentIncludesTheOutstandingChargedBackCharges() {
        addPeriod(1, "0", null);
        principalOutstanding("30");
        when(balance.hasChargedBackCharges()).thenReturn(true);
        when(chargedBackChargeTracker.outstanding(LOAN_ID)).thenReturn(new BigDecimal("20"));

        postChargeback(20, "50");

        assertPeriod(1, "50", "0", "50", null);
    }

    @Test
    void breachedPeriodBeforeTheChargebackStaysBreached() {
        addPeriod(1, "400", true);
        addPeriod(2, "0", null);

        postChargeback(40, "50");

        assertPeriod(1, "1000", "400", "600", true);
        assertPeriod(2, "1050", "0", "1050", null);
    }

    /**
     * The overpayment pays the full chargeback, so no period starts. The undo of the payoff opens the loan again, and
     * the COB then makes the periods. The breach flag stays empty until the evaluation, which reports the change.
     */
    @Test
    void aPeriodGeneratedAfterTheChargebackIncludesIt() {
        addPeriod(1, "1000", false);
        principalOutstanding("0");
        postChargeback(40, "50");
        assertThat(periods).hasSize(1);

        principalOutstanding("8050");
        businessDate(65);
        assertThat(underTest.generateNextPeriodIfNeeded(loan, START.plusDays(65))).isTrue();

        assertThat(periods).hasSize(3);
        assertPeriod(1, "1000", "1000", "0", false);
        assertPeriod(2, "1050", "0", "1050", null);
        assertThat(period(2).getBaseMinPaymentAmount()).isEqualByComparingTo(BASE);
        assertThat(period(2).getChargebackAmount()).isEqualByComparingTo("50");
        assertPeriod(3, "1000", "0", "1000", null);

        assertThat(underTest.evaluateBreach(loan, START.plusDays(65))).isTrue();
        assertPeriod(2, "1050", "0", "1050", true);
    }

    /**
     * The customer paid while the loan was overpaid, so the repayments were in no period. The loan is open again when
     * the COB makes the periods. The repayment in period 2 is less than the raised minimum payment, and the repayment
     * in period 3 is sufficient.
     */
    @Test
    void aPeriodGeneratedAfterARepaymentCountsIt() {
        addPeriod(1, "0", true);
        businessDate(65);
        chargebacks(chargeback(40, "50"));
        when(transactionRepository.fetchTransactionDateAndAmount(LOAN_ID, LoanTransactionType.getRepaymentLikeTransactionTypes()))
                .thenReturn(List.of(new TransactionDateAndAmountHolder(START.plusDays(5), new BigDecimal("7")),
                        new TransactionDateAndAmountHolder(START.plusDays(41), new BigDecimal("30")),
                        new TransactionDateAndAmountHolder(START.plusDays(42), BASE),
                        new TransactionDateAndAmountHolder(START.plusDays(62), new BigDecimal("1200"))));

        underTest.generateNextPeriodIfNeeded(loan, START.plusDays(65));

        assertThat(periods).hasSize(3);
        assertPeriod(1, "1000", "0", "1000", true);
        assertPeriod(2, "1050", "1030", "20", null);
        assertPeriod(3, "1000", "1200", "0", false);
    }

    @Test
    void aPeriodGeneratedAfterTheChargebackIgnoresItWhenTheSettingIsOff() {
        details.setChargebackRaisesBreachMinimumPayment(false);
        addPeriod(1, "1000", false);
        businessDate(65);
        chargebacks(chargeback(40, "50"));

        underTest.generateNextPeriodIfNeeded(loan, START.plusDays(35));

        assertPeriod(2, "1000", "0", "1000", null);
    }

    @Test
    void disabledBreachEvaluationLeavesTheSchedule() {
        when(breachActionRepository.isBreachDisabled(LOAN_ID)).thenReturn(true);
        addPeriod(1, "1000", false);

        postChargeback(20, "50");

        assertPeriod(1, "1000", "1000", "0", false);
    }

    private void postChargeback(final int day, final String amount) {
        businessDate(day);
        chargebacks(chargeback(day, amount));
        underTest.applyChargeback(loan, START.plusDays(day));
        underTest.recalculatePastDueAmount(loan);
    }

    private void undoChargeback() {
        chargebacks();
        underTest.syncChargebackAmounts(loan);
        underTest.recalculatePastDueAmount(loan);
    }

    private void addPeriod(final int number, final String paid, final Boolean breached) {
        final BigDecimal paidAmount = new BigDecimal(paid);
        final WorkingCapitalLoanBreachSchedule period = new WorkingCapitalLoanBreachSchedule();
        period.setId((long) number);
        period.setLoan(loan);
        period.setPeriodNumber(number);
        period.setFromDate(START.plusDays(30L * (number - 1)));
        period.setToDate(START.plusDays(30L * number - 1));
        period.setBaseMinPaymentAmount(BASE);
        period.setMinPaymentAmount(BASE);
        period.setPaidAmount(paidAmount);
        period.setOutstandingAmount(BASE.subtract(paidAmount).max(BigDecimal.ZERO));
        period.setBreach(breached);
        periods.add(period);
    }

    private WorkingCapitalLoanBreachSchedule period(final int number) {
        return periods.get(number - 1);
    }

    private void principalOutstanding(final String amount) {
        when(balance.getPrincipalOutstanding()).thenReturn(new BigDecimal(amount));
        when(balance.getTotalOutstanding()).thenReturn(new BigDecimal(amount));
    }

    private void businessDate(final int day) {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, START.plusDays(day))));
    }

    private void chargebacks(final TransactionDateAndAmountHolder... chargebacks) {
        when(transactionRepository.findActiveChargebackAmounts(LOAN_ID)).thenReturn(List.of(chargebacks));
    }

    private static TransactionDateAndAmountHolder chargeback(final int day, final String amount) {
        return new TransactionDateAndAmountHolder(START.plusDays(day), new BigDecimal(amount));
    }

    private void assertPeriod(final int number, final String minimum, final String paid, final String outstanding, final Boolean breached) {
        final WorkingCapitalLoanBreachSchedule period = period(number);
        assertThat(period.getMinPaymentAmount()).as("minimum payment of period " + number).isEqualByComparingTo(minimum);
        assertThat(period.getPaidAmount()).as("paid amount of period " + number).isEqualByComparingTo(paid);
        assertThat(period.getOutstandingAmount()).as("outstanding amount of period " + number).isEqualByComparingTo(outstanding);
        assertThat(Optional.ofNullable(period.getBreach())).as("breach of period " + number).isEqualTo(Optional.ofNullable(breached));
    }
}
