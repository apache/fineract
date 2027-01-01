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
package org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.impl;

import static org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType.REPAYMENT;
import static org.apache.fineract.portfolio.loanproduct.domain.AllocationType.FEE;
import static org.apache.fineract.portfolio.loanproduct.domain.AllocationType.INTEREST;
import static org.apache.fineract.portfolio.loanproduct.domain.AllocationType.PENALTY;
import static org.apache.fineract.portfolio.loanproduct.domain.AllocationType.PRINCIPAL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.ArgumentMatchers.refEq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.loanaccount.data.LoanTermVariationsData;
import org.apache.fineract.portfolio.loanaccount.data.TransactionChangeData;
import org.apache.fineract.portfolio.loanaccount.domain.ChangedTransactionDetail;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargeOffBehaviour;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargePaidBy;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCreditAllocationRule;
import org.apache.fineract.portfolio.loanaccount.domain.LoanInstallmentCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanInterestRecalculationDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanPaymentAllocationRule;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleProcessingWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTermVariationType;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTermVariations;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionToRepaymentScheduleMapping;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.MoneyHolder;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.TransactionCtx;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleProcessingType;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.ScheduledDateGenerator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.loanaccount.service.InterestRefundService;
import org.apache.fineract.portfolio.loanaccount.service.LoanBalanceService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeService;
import org.apache.fineract.portfolio.loanaccount.service.LoanMeetingCalendarService;
import org.apache.fineract.portfolio.loanaccount.service.schedule.LoanScheduleComponent;
import org.apache.fineract.portfolio.loanproduct.calc.EMICalculator;
import org.apache.fineract.portfolio.loanproduct.calc.ProgressiveEMICalculator;
import org.apache.fineract.portfolio.loanproduct.calc.data.PeriodDueDetails;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.apache.fineract.portfolio.loanproduct.calc.data.RepaymentPeriod;
import org.apache.fineract.portfolio.loanproduct.domain.AllocationType;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationStrategy;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationTransactionType;
import org.apache.fineract.portfolio.loanproduct.domain.FutureInstallmentAllocationRule;
import org.apache.fineract.portfolio.loanproduct.domain.ILoanConfigurationDetails;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.apache.fineract.portfolio.loanproduct.domain.PaymentAllocationTransactionType;
import org.apache.fineract.portfolio.loanproduct.domain.PaymentAllocationType;
import org.apache.fineract.portfolio.loanproduct.domain.RecalculationFrequencyType;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AdvancedPaymentScheduleTransactionProcessorTest {

    private final LocalDate transactionDate = LocalDate.of(2023, 7, 11);
    private static final LocalDate JAN_15 = LocalDate.of(2026, 1, 15);
    private static final MonetaryCurrency MONETARY_CURRENCY = new MonetaryCurrency("USD", 2, 1);
    private static final MockedStatic<MoneyHelper> MONEY_HELPER = mockStatic(MoneyHelper.class);
    private AdvancedPaymentScheduleTransactionProcessor underTest;
    private static final EMICalculator emiCalculator = Mockito.mock(EMICalculator.class);

    @BeforeAll
    public static void init() {
        MONEY_HELPER.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        MONEY_HELPER.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));
    }

    @AfterAll
    public static void destruct() {
        MONEY_HELPER.close();
    }

    @BeforeEach
    public void setUp() {
        // The EMI calculator mock is shared by every test in this class, so its stubs and recorded invocations must not
        // leak from one test to the next
        Mockito.reset(emiCalculator);
        underTest = new AdvancedPaymentScheduleTransactionProcessor(emiCalculator, Mockito.mock(InterestRefundService.class),
                Mockito.mock(ExternalIdFactory.class), Mockito.mock(LoanScheduleComponent.class), Mockito.mock(LoanChargeValidator.class),
                Mockito.mock(LoanBalanceService.class), Mockito.mock(LoanChargeService.class), Mockito.mock(ScheduledDateGenerator.class),
                Mockito.mock(ConfigurationDomainService.class), Mockito.mock(LoanMeetingCalendarService.class));

        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, transactionDate)));
    }

    @AfterEach
    public void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    public void chargePaymentTransactionTestWithExactAmount() {
        final BigDecimal chargeAmount = BigDecimal.valueOf(100);
        LocalDate disbursementDate = LocalDate.of(2023, 1, 1);
        LocalDate transactionDate = LocalDate.of(2023, 1, 5);
        LoanTransaction loanTransaction = mock(LoanTransaction.class);
        MonetaryCurrency currency = MONETARY_CURRENCY;
        LoanCharge charge = mock(LoanCharge.class);
        LoanChargePaidBy chargePaidBy = mock(LoanChargePaidBy.class);
        Money overpaidAmount = Money.zero(currency);
        Money zero = Money.zero(currency);
        Loan loan = mock(Loan.class);
        Money chargeAmountMoney = Money.of(currency, chargeAmount);
        LoanRepaymentScheduleInstallment installment = spy(
                new LoanRepaymentScheduleInstallment(loan, 1, disbursementDate, disbursementDate.plusMonths(1), BigDecimal.valueOf(0L),
                        BigDecimal.valueOf(0L), chargeAmount, BigDecimal.valueOf(0L), false, null, BigDecimal.ZERO));

        when(loanTransaction.getTypeOf()).thenReturn(LoanTransactionType.CHARGE_PAYMENT);
        when(chargePaidBy.getLoanCharge()).thenReturn(charge);
        when(loanTransaction.getLoanChargesPaid()).thenReturn(Set.of(chargePaidBy));
        when(loanTransaction.getAmount()).thenReturn(chargeAmount);
        when(loanTransaction.getAmount(currency)).thenReturn(chargeAmountMoney);
        when(loanTransaction.getTransactionDate()).thenReturn(transactionDate);
        when(charge.getAmountOutstanding(currency)).thenReturn(chargeAmountMoney);
        when(charge.isDueInPeriod(disbursementDate, installment.getDueDate(), true)).thenReturn(true);
        when(installment.getInstallmentNumber()).thenReturn(1);
        when(charge.updatePaidAmountBy(refEq(chargeAmountMoney), eq(1), refEq(zero))).thenReturn(chargeAmountMoney);
        when(loanTransaction.isPenaltyPayment()).thenReturn(false);

        underTest.processLatestTransaction(loanTransaction, new TransactionCtx(currency, List.of(installment), Set.of(charge),
                new MoneyHolder(overpaidAmount), null, new ArrayList<>()));

        Mockito.verify(installment, times(1)).payFeeChargesComponent(eq(transactionDate), eq(chargeAmountMoney));
        Mockito.verify(loanTransaction, times(1)).updateComponents(refEq(zero), refEq(zero), refEq(chargeAmountMoney), refEq(zero));
        assertEquals(0, chargeAmount.compareTo(installment.getFeeChargesCharged(currency).getAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(installment.getFeeChargesOutstanding(currency).getAmount()));
        Mockito.verify(loan, times(0)).getPaymentAllocationRules();
    }

    @Test
    public void chargePaymentTransactionTestWithLessTransactionAmount() {
        BigDecimal chargeAmount = BigDecimal.valueOf(100.00);
        LocalDate disbursementDate = LocalDate.of(2023, 1, 1);
        LocalDate transactionDate = LocalDate.of(2023, 1, 5);
        LoanTransaction loanTransaction = mock(LoanTransaction.class);
        MonetaryCurrency currency = MONETARY_CURRENCY;
        LoanCharge charge = mock(LoanCharge.class);
        LoanChargePaidBy chargePaidBy = mock(LoanChargePaidBy.class);
        Money overpaidAmount = Money.zero(currency);
        Money zero = Money.zero(currency);
        Loan loan = mock(Loan.class);
        Money chargeAmountMoney = Money.of(currency, chargeAmount);
        BigDecimal transactionAmount = BigDecimal.valueOf(20.00);
        Money transactionAmountMoney = Money.of(currency, transactionAmount);
        LoanRepaymentScheduleInstallment installment = spy(
                new LoanRepaymentScheduleInstallment(loan, 1, disbursementDate, disbursementDate.plusMonths(1), BigDecimal.valueOf(0L),
                        BigDecimal.valueOf(0L), chargeAmount, BigDecimal.valueOf(0L), false, null, BigDecimal.ZERO));

        when(loanTransaction.getTypeOf()).thenReturn(LoanTransactionType.CHARGE_PAYMENT);
        when(chargePaidBy.getLoanCharge()).thenReturn(charge);
        when(loanTransaction.getLoanChargesPaid()).thenReturn(Set.of(chargePaidBy));
        when(loanTransaction.getAmount()).thenReturn(transactionAmount);
        when(loanTransaction.getAmount(currency)).thenReturn(transactionAmountMoney);
        when(loanTransaction.getTransactionDate()).thenReturn(transactionDate);
        when(charge.getAmountOutstanding(currency)).thenReturn(chargeAmountMoney);
        when(charge.isDueInPeriod(disbursementDate, installment.getDueDate(), true)).thenReturn(true);
        when(installment.getInstallmentNumber()).thenReturn(1);
        when(charge.updatePaidAmountBy(refEq(transactionAmountMoney), eq(1), refEq(zero))).thenReturn(transactionAmountMoney);
        when(loanTransaction.isPenaltyPayment()).thenReturn(false);

        underTest.processLatestTransaction(loanTransaction, new TransactionCtx(currency, List.of(installment), Set.of(charge),
                new MoneyHolder(overpaidAmount), null, new ArrayList<>()));

        Mockito.verify(installment, times(1)).payFeeChargesComponent(eq(transactionDate), eq(transactionAmountMoney));
        Mockito.verify(loanTransaction, times(1)).updateComponents(refEq(zero), refEq(zero), refEq(transactionAmountMoney), refEq(zero));
        assertEquals(0, chargeAmount.compareTo(installment.getFeeChargesCharged(currency).getAmount()));
        assertEquals(0, BigDecimal.valueOf(80.00).compareTo(installment.getFeeChargesOutstanding(currency).getAmount()));
        Mockito.verify(loan, times(0)).getPaymentAllocationRules();
    }

    @Test
    public void chargePaymentTransactionTestWithMoreTransactionAmount() {
        BigDecimal chargeAmount = BigDecimal.valueOf(100.00);
        LocalDate disbursementDate = LocalDate.of(2023, 1, 1);
        LocalDate transactionDate = disbursementDate.plusMonths(1);
        LoanTransaction loanTransaction = mock(LoanTransaction.class);
        MonetaryCurrency currency = MONETARY_CURRENCY;
        LoanCharge charge = mock(LoanCharge.class);
        LoanChargePaidBy chargePaidBy = mock(LoanChargePaidBy.class);
        Money overpaidAmount = Money.zero(currency);
        Money zero = Money.zero(currency);
        Loan loan = mock(Loan.class);
        LoanProductRelatedDetail loanProductRelatedDetail = mock(LoanProductRelatedDetail.class);
        Money chargeAmountMoney = Money.of(currency, chargeAmount);
        BigDecimal transactionAmount = BigDecimal.valueOf(120.00);
        Money transactionAmountMoney = Money.of(currency, transactionAmount);
        LoanPaymentAllocationRule loanPaymentAllocationRule = mock(LoanPaymentAllocationRule.class);
        LoanRepaymentScheduleInstallment installment = spy(new LoanRepaymentScheduleInstallment(loan, 1, disbursementDate, transactionDate,
                BigDecimal.valueOf(100L), BigDecimal.valueOf(0L), chargeAmount, BigDecimal.valueOf(0L), false, null, BigDecimal.ZERO));

        when(loanTransaction.getTypeOf()).thenReturn(LoanTransactionType.CHARGE_PAYMENT);
        when(chargePaidBy.getLoanCharge()).thenReturn(charge);
        when(loanTransaction.getLoanChargesPaid()).thenReturn(Set.of(chargePaidBy));
        when(loanTransaction.getAmount()).thenReturn(transactionAmount);
        when(loanTransaction.getAmount(currency)).thenReturn(transactionAmountMoney);
        when(loanTransaction.getTransactionDate()).thenReturn(transactionDate);
        when(charge.getAmountOutstanding(currency)).thenReturn(chargeAmountMoney);
        when(loanTransaction.getLoan()).thenReturn(loan);
        when(loan.getCurrency()).thenReturn(currency);
        when(loan.getLoanProductRelatedDetail()).thenReturn(loanProductRelatedDetail);
        when(loanProductRelatedDetail.getLoanScheduleProcessingType()).thenReturn(LoanScheduleProcessingType.HORIZONTAL);
        when(charge.isDueInPeriod(disbursementDate, installment.getDueDate(), true)).thenReturn(true);
        when(installment.getInstallmentNumber()).thenReturn(1);
        when(charge.updatePaidAmountBy(refEq(chargeAmountMoney), eq(1), refEq(zero))).thenReturn(chargeAmountMoney);
        when(loanTransaction.isPenaltyPayment()).thenReturn(false);
        when(loan.getPaymentAllocationRules()).thenReturn(List.of(loanPaymentAllocationRule));
        when(loanPaymentAllocationRule.getTransactionType()).thenReturn(PaymentAllocationTransactionType.DEFAULT);
        when(loanPaymentAllocationRule.getAllocationTypes()).thenReturn(List.of(PaymentAllocationType.DUE_PRINCIPAL));
        when(loanTransaction.isOn(transactionDate)).thenReturn(true);

        underTest.processLatestTransaction(loanTransaction, new TransactionCtx(currency, List.of(installment), Set.of(charge),
                new MoneyHolder(overpaidAmount), null, new ArrayList<>()));

        Mockito.verify(installment, times(1)).payFeeChargesComponent(transactionDate, chargeAmountMoney);
        Mockito.verify(loanTransaction, times(1)).updateComponents(refEq(zero), refEq(zero), refEq(chargeAmountMoney), refEq(zero));
        assertEquals(0, chargeAmount.compareTo(installment.getFeeChargesCharged(currency).getAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(installment.getFeeChargesOutstanding(currency).getAmount()));
        assertEquals(0, BigDecimal.valueOf(80).compareTo(installment.getPrincipalOutstanding(currency).getAmount()));
        Mockito.verify(loan, times(2)).getPaymentAllocationRules();
    }

    @Test
    public void chargePaymentTransactionIsAllocatedToTheInstallmentWhereTheChargeIsDue() {
        // A charge due within installment #2's period must stay attributed to installment #2, not fall through
        // to installment #3 just because the old code widened every installment's "from" to the disbursement
        // date (see FINERACT-3014). The mock delegates to the real isInPeriod logic so the charge's actual due
        // date - not a per-call stub - decides the outcome, the same way production code decides it.
        final BigDecimal chargeAmount = BigDecimal.valueOf(50);
        LocalDate disbursementDate = LocalDate.of(2023, 1, 1);
        LocalDate chargeDueDate = LocalDate.of(2023, 2, 15);
        LocalDate transactionDate = LocalDate.of(2023, 1, 10);
        LoanTransaction loanTransaction = mock(LoanTransaction.class);
        MonetaryCurrency currency = MONETARY_CURRENCY;
        LoanCharge charge = mock(LoanCharge.class);
        LoanChargePaidBy chargePaidBy = mock(LoanChargePaidBy.class);
        Money overpaidAmount = Money.zero(currency);
        Money zero = Money.zero(currency);
        Loan loan = mock(Loan.class);
        Money chargeAmountMoney = Money.of(currency, chargeAmount);

        LoanRepaymentScheduleInstallment installment1 = spy(
                new LoanRepaymentScheduleInstallment(loan, 1, disbursementDate, disbursementDate.plusMonths(1), BigDecimal.valueOf(0L),
                        BigDecimal.valueOf(0L), BigDecimal.ZERO, BigDecimal.valueOf(0L), false, null, BigDecimal.ZERO));
        LoanRepaymentScheduleInstallment installment2 = spy(new LoanRepaymentScheduleInstallment(loan, 2, disbursementDate.plusMonths(1),
                disbursementDate.plusMonths(2), BigDecimal.valueOf(0L), BigDecimal.valueOf(0L), chargeAmount, BigDecimal.valueOf(0L), false,
                null, BigDecimal.ZERO));
        LoanRepaymentScheduleInstallment installment3 = spy(new LoanRepaymentScheduleInstallment(loan, 3, disbursementDate.plusMonths(2),
                disbursementDate.plusMonths(3), BigDecimal.valueOf(0L), BigDecimal.valueOf(0L), BigDecimal.ZERO, BigDecimal.valueOf(0L),
                false, null, BigDecimal.ZERO));
        List<LoanRepaymentScheduleInstallment> installments = List.of(installment1, installment2, installment3);

        when(loanTransaction.getTypeOf()).thenReturn(LoanTransactionType.CHARGE_PAYMENT);
        when(chargePaidBy.getLoanCharge()).thenReturn(charge);
        when(loanTransaction.getLoanChargesPaid()).thenReturn(Set.of(chargePaidBy));
        when(loanTransaction.getAmount()).thenReturn(chargeAmount);
        when(loanTransaction.getAmount(currency)).thenReturn(chargeAmountMoney);
        when(loanTransaction.getTransactionDate()).thenReturn(transactionDate);
        when(charge.getAmountOutstanding(currency)).thenReturn(chargeAmountMoney);
        // Stubbed leniently (unlike the pre-FINERACT-3014 version of this test) so that reverting the fix fails
        // this test via the installment-attribution assertions below, not an unrelated NPE on an un-stubbed call.
        // The fixed production code never calls these, hence lenient().
        lenient().when(loanTransaction.getLoan()).thenReturn(loan);
        lenient().when(loan.getDisbursementDate()).thenReturn(disbursementDate);
        // Delegate to the real isInPeriod logic with a fixed charge due date, instead of stubbing one exact
        // call - this is what makes the test actually exercise the fromDate-vs-disbursementDate distinction.
        when(charge.isDueInPeriod(any(), any(), anyBoolean())).thenAnswer(invocation -> LoanRepaymentScheduleProcessingWrapper
                .isInPeriod(chargeDueDate, invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2)));
        when(charge.updatePaidAmountBy(refEq(chargeAmountMoney), eq(2), refEq(zero))).thenReturn(chargeAmountMoney);
        // Lenient: only a reverted fix calls this (it would wrongly match installment #3 too), and it must not
        // NPE downstream so the test fails on the verify() assertions below with a clear message, not a stack trace.
        lenient().when(charge.updatePaidAmountBy(refEq(chargeAmountMoney), eq(3), refEq(zero))).thenReturn(chargeAmountMoney);
        when(loanTransaction.isPenaltyPayment()).thenReturn(false);

        underTest.processLatestTransaction(loanTransaction, new TransactionCtx(currency, installments, Set.of(charge),
                new MoneyHolder(overpaidAmount), null, loan.getActiveLoanTermVariations()));

        Mockito.verify(installment1, never()).payFeeChargesComponent(any(), any());
        Mockito.verify(installment2, times(1)).payFeeChargesComponent(eq(transactionDate), eq(chargeAmountMoney));
        Mockito.verify(installment3, never()).payFeeChargesComponent(any(), any());
        // The old code (using disbursementDate as every installment's "from") would have matched both
        // installment #2 and #3, paying the charge twice.
        Mockito.verify(charge, times(1)).updatePaidAmountBy(any(), any(), any());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<LoanChargePaidBy>> chargesPaidCaptor = ArgumentCaptor.forClass(Set.class);
        Mockito.verify(loanTransaction, times(1)).setLoanChargesPaid(chargesPaidCaptor.capture());
        LoanChargePaidBy paidBy = chargesPaidCaptor.getValue().iterator().next();
        assertEquals(2, paidBy.getInstallmentNumber());
        assertEquals(0, chargeAmount.compareTo(paidBy.getAmount()));
        Mockito.verify(loan, times(0)).getPaymentAllocationRules();
    }

    @Test
    public void testProcessCreditTransactionWithAllocationRulePrincipalPenaltyFeeInterest() {
        // given
        Loan loan = mock(Loan.class);
        LoanTransaction chargebackTransaction = createChargebackTransaction(loan, 25.0);

        LoanCreditAllocationRule creditAllocationRule = createRuleBasedCreditAllocationRule(PRINCIPAL, PENALTY, FEE, INTEREST);
        when(loan.getCreditAllocationRules()).thenReturn(List.of(creditAllocationRule));
        LoanTransaction repayment = createRepayment(loan, chargebackTransaction, 10, 0, 20, 5);
        lenient().when(loan.getLoanTransactions()).thenReturn(List.of(repayment));

        MoneyHolder overpaymentHolder = new MoneyHolder(Money.zero(MONETARY_CURRENCY));
        List<LoanRepaymentScheduleInstallment> installments = new ArrayList<>();
        LoanRepaymentScheduleInstallment installment = createMockInstallment(LocalDate.of(2023, 1, 31), false);
        installments.add(installment);

        // when
        TransactionCtx ctx = new TransactionCtx(MONETARY_CURRENCY, installments, null, overpaymentHolder, null, new ArrayList<>());
        underTest.processCreditTransaction(chargebackTransaction, ctx);

        // verify principal
        Mockito.verify(installment, times(1)).addToCreditedPrincipal(new BigDecimal("10.00"));
        ArgumentCaptor<LocalDate> localDateArgumentCaptor = ArgumentCaptor.forClass(LocalDate.class);
        ArgumentCaptor<Money> moneyCaptor = ArgumentCaptor.forClass(Money.class);
        Mockito.verify(installment, times(1)).addToPrincipal(localDateArgumentCaptor.capture(), moneyCaptor.capture());
        Assertions.assertEquals(LocalDate.of(2023, 1, 1), localDateArgumentCaptor.getValue());
        assertEquals(0, moneyCaptor.getValue().getAmount().compareTo(BigDecimal.valueOf(10.0)));

        // verify charges on installment
        Mockito.verify(installment, times(1)).addToCreditedFee(new BigDecimal("10.00"));
        Mockito.verify(installment, times(1)).addToCreditedPenalty(new BigDecimal("5.00"));

        ArgumentCaptor<Money> feeCaptor = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> penaltyCaptor = ArgumentCaptor.forClass(Money.class);
        Mockito.verify(installment, times(2)).addToChargePortion(feeCaptor.capture(), any(), any(), penaltyCaptor.capture(), any(), any());
        assertEquals(2, feeCaptor.getAllValues().size());
        assertEquals(2, penaltyCaptor.getAllValues().size());

        assertEquals(0, feeCaptor.getAllValues().get(0).getAmount().compareTo(BigDecimal.valueOf(10.0)));
        assertEquals(0, feeCaptor.getAllValues().get(1).getAmount().compareTo(BigDecimal.ZERO));

        assertEquals(0, penaltyCaptor.getAllValues().get(0).getAmount().compareTo(BigDecimal.ZERO));
        assertEquals(0, penaltyCaptor.getAllValues().get(1).getAmount().compareTo(BigDecimal.valueOf(5.0)));

        // verify transaction
        ArgumentCaptor<Money> principal = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> interest = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> fee = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> penalty = ArgumentCaptor.forClass(Money.class);
        Mockito.verify(chargebackTransaction, times(1)).updateComponents(principal.capture(), interest.capture(), fee.capture(),
                penalty.capture());
        assertEquals(0, principal.getValue().getAmount().compareTo(BigDecimal.valueOf(10.0)));
        assertEquals(0, fee.getValue().getAmount().compareTo(BigDecimal.valueOf(10.0)));
        assertEquals(0, penalty.getValue().getAmount().compareTo(BigDecimal.valueOf(5.0)));
        assertEquals(0, interest.getValue().getAmount().compareTo(BigDecimal.ZERO));
    }

    @Test
    public void testProcessCreditTransactionWithPrincipalOnlyAllocationRule() {
        // given
        Loan loan = mock(Loan.class);
        LoanTransaction chargebackTransaction = createChargebackTransaction(loan, 25.0);

        LoanCreditAllocationRule creditAllocationRule = createPrincipalOnlyCreditAllocationRule();
        when(loan.getCreditAllocationRules()).thenReturn(List.of(creditAllocationRule));
        LoanTransaction repayment = createRepayment(loan, chargebackTransaction, 10, 0, 20, 5);
        lenient().when(loan.getLoanTransactions()).thenReturn(List.of(repayment));

        MoneyHolder overpaymentHolder = new MoneyHolder(Money.zero(MONETARY_CURRENCY));
        List<LoanRepaymentScheduleInstallment> installments = new ArrayList<>();
        LoanRepaymentScheduleInstallment installment = createMockInstallment(LocalDate.of(2023, 1, 31), false);
        installments.add(installment);

        // when
        TransactionCtx ctx = new TransactionCtx(MONETARY_CURRENCY, installments, null, overpaymentHolder, null,
                loan.getActiveLoanTermVariations());
        underTest.processCreditTransaction(chargebackTransaction, ctx);

        // then the full amount is recognized as principal, regardless of the original repayment portions
        Mockito.verify(installment, times(1)).addToCreditedPrincipal(new BigDecimal("25.00"));
        ArgumentCaptor<Money> moneyCaptor = ArgumentCaptor.forClass(Money.class);
        Mockito.verify(installment, times(1)).addToPrincipal(eq(LocalDate.of(2023, 1, 1)), moneyCaptor.capture());
        assertEquals(0, moneyCaptor.getValue().getAmount().compareTo(BigDecimal.valueOf(25.0)));
        Mockito.verify(installment, never()).addToCreditedFee(any());
        Mockito.verify(installment, never()).addToCreditedPenalty(any());
        Mockito.verify(installment, never()).addToCreditedInterest(any());

        verifyChargebackComponents(chargebackTransaction, 25.0, 0.0, 0.0, 0.0);
    }

    @Test
    public void testProcessCreditTransactionWithEmiCalculatorAndPrincipalOnlyAllocationRule() {
        // given
        Loan loan = mock(Loan.class);
        when(loan.isInterestRecalculationEnabled()).thenReturn(true);
        LoanTransaction chargebackTransaction = createChargebackTransaction(loan, 25.0);

        LoanCreditAllocationRule creditAllocationRule = createPrincipalOnlyCreditAllocationRule();
        when(loan.getCreditAllocationRules()).thenReturn(List.of(creditAllocationRule));
        LoanTransaction repayment = createRepayment(loan, chargebackTransaction, 10, 0, 20, 5);
        lenient().when(loan.getLoanTransactions()).thenReturn(List.of(repayment));

        List<LoanRepaymentScheduleInstallment> installments = new ArrayList<>();
        LoanRepaymentScheduleInstallment installment = createMockInstallment(LocalDate.of(2023, 1, 31), false);
        lenient().when(installment.getFromDate()).thenReturn(LocalDate.of(2023, 1, 1));
        installments.add(installment);

        ProgressiveLoanInterestScheduleModel model = mock(ProgressiveLoanInterestScheduleModel.class);
        when(model.getMaturityDate()).thenReturn(LocalDate.of(2023, 1, 31));

        // when
        ProgressiveTransactionCtx ctx = new ProgressiveTransactionCtx(MONETARY_CURRENCY, installments, Set.of(),
                new MoneyHolder(Money.zero(MONETARY_CURRENCY)), null, model, loan.getActiveLoanTermVariations());
        underTest.processCreditTransaction(chargebackTransaction, ctx);

        // then the full amount is credited as principal
        ArgumentCaptor<Money> principalCaptor = ArgumentCaptor.forClass(Money.class);
        Mockito.verify(emiCalculator, times(1)).creditPrincipal(eq(model), eq(LocalDate.of(2023, 1, 1)), principalCaptor.capture());
        assertEquals(0, principalCaptor.getValue().getAmount().compareTo(BigDecimal.valueOf(25.0)));
        Mockito.verify(emiCalculator, never()).creditInterest(any(), any(), any());
        Mockito.verify(installment, never()).addToCreditedFee(any());
        Mockito.verify(installment, never()).addToCreditedPenalty(any());

        verifyChargebackComponents(chargebackTransaction, 25.0, 0.0, 0.0, 0.0);
    }

    @Test
    public void testProcessCreditTransactionWithAllocationRulePenaltyFeePrincipalInterest() {
        // given
        Loan loan = mock(Loan.class);
        LoanTransaction chargebackTransaction = createChargebackTransaction(loan, 25.0);

        LoanCreditAllocationRule creditAllocationRule = createRuleBasedCreditAllocationRule(PENALTY, FEE, PRINCIPAL, INTEREST);
        when(loan.getCreditAllocationRules()).thenReturn(List.of(creditAllocationRule));
        LoanTransaction repayment = createRepayment(loan, chargebackTransaction, 10, 0, 20, 5);
        lenient().when(loan.getLoanTransactions()).thenReturn(List.of(repayment));

        MoneyHolder overpaymentHolder = new MoneyHolder(Money.zero(MONETARY_CURRENCY));
        List<LoanRepaymentScheduleInstallment> installments = new ArrayList<>();
        LoanRepaymentScheduleInstallment installment = createMockInstallment(LocalDate.of(2023, 1, 31), false);
        installments.add(installment);

        // when
        TransactionCtx ctx = new TransactionCtx(MONETARY_CURRENCY, installments, null, overpaymentHolder, null, new ArrayList<>());
        underTest.processCreditTransaction(chargebackTransaction, ctx);

        // verify charges on installment
        Mockito.verify(installment, times(1)).addToCreditedFee(new BigDecimal("20.00"));
        Mockito.verify(installment, times(1)).addToCreditedPenalty(new BigDecimal("5.00"));

        ArgumentCaptor<Money> feeCaptor = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> penaltyCaptor = ArgumentCaptor.forClass(Money.class);
        Mockito.verify(installment, times(2)).addToChargePortion(feeCaptor.capture(), any(), any(), penaltyCaptor.capture(), any(), any());
        assertEquals(2, feeCaptor.getAllValues().size());
        assertEquals(2, penaltyCaptor.getAllValues().size());

        assertEquals(0, feeCaptor.getAllValues().get(0).getAmount().compareTo(BigDecimal.valueOf(20.0)));
        assertEquals(0, feeCaptor.getAllValues().get(1).getAmount().compareTo(BigDecimal.ZERO));

        assertEquals(0, penaltyCaptor.getAllValues().get(0).getAmount().compareTo(BigDecimal.ZERO));
        assertEquals(0, penaltyCaptor.getAllValues().get(1).getAmount().compareTo(BigDecimal.valueOf(5.0)));

        // verify transaction
        ArgumentCaptor<Money> principal = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> interest = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> fee = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> penalty = ArgumentCaptor.forClass(Money.class);
        Mockito.verify(chargebackTransaction, times(1)).updateComponents(principal.capture(), interest.capture(), fee.capture(),
                penalty.capture());
        assertEquals(0, principal.getValue().getAmount().compareTo(BigDecimal.valueOf(0)));
        assertEquals(0, interest.getValue().getAmount().compareTo(BigDecimal.valueOf(0)));
        assertEquals(0, fee.getValue().getAmount().compareTo(BigDecimal.valueOf(20.0)));
        assertEquals(0, penalty.getValue().getAmount().compareTo(BigDecimal.valueOf(5.0)));
    }

    @Test
    public void testProcessCreditTransactionWithAllocationRulePrincipalAndInterestWithAdditionalInstallment() {
        // given
        Loan loan = mock(Loan.class);
        LoanTransaction chargebackTransaction = createChargebackTransaction(loan, 25.0);

        LoanCreditAllocationRule creditAllocationRule = createRuleBasedCreditAllocationRule(PRINCIPAL, PENALTY, FEE, INTEREST);
        when(loan.getCreditAllocationRules()).thenReturn(List.of(creditAllocationRule));
        LoanTransaction repayment = createRepayment(loan, chargebackTransaction, 10, 0, 20, 5);
        lenient().when(loan.getLoanTransactions()).thenReturn(List.of(repayment));

        MoneyHolder overpaymentHolder = new MoneyHolder(Money.zero(MONETARY_CURRENCY));
        List<LoanRepaymentScheduleInstallment> installments = new ArrayList<>();

        LoanRepaymentScheduleInstallment installment1 = createMockInstallment(LocalDate.of(2022, 12, 20), false);
        LoanRepaymentScheduleInstallment installment2 = createMockInstallment(LocalDate.of(2022, 12, 27), true);
        installments.add(installment1);
        installments.add(installment2);

        // when
        TransactionCtx ctx = new TransactionCtx(MONETARY_CURRENCY, installments, null, overpaymentHolder, null, new ArrayList<>());
        underTest.processCreditTransaction(chargebackTransaction, ctx);

        // verify principal
        Mockito.verify(installment2, times(1)).addToCreditedPrincipal(new BigDecimal("10.00"));
        ArgumentCaptor<LocalDate> localDateArgumentCaptor = ArgumentCaptor.forClass(LocalDate.class);
        ArgumentCaptor<Money> moneyCaptor = ArgumentCaptor.forClass(Money.class);
        Mockito.verify(installment2, times(1)).addToPrincipal(localDateArgumentCaptor.capture(), moneyCaptor.capture());
        Assertions.assertEquals(LocalDate.of(2023, 1, 1), localDateArgumentCaptor.getValue());
        assertEquals(0, moneyCaptor.getValue().getAmount().compareTo(BigDecimal.valueOf(10.0)));

        // verify charges on installment
        Mockito.verify(installment2, times(1)).addToCreditedFee(new BigDecimal("10.00"));
        Mockito.verify(installment2, times(1)).addToCreditedPenalty(new BigDecimal("5.00"));

        ArgumentCaptor<Money> feeCaptor = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> penaltyCaptor = ArgumentCaptor.forClass(Money.class);
        Mockito.verify(installment2, times(2)).addToChargePortion(feeCaptor.capture(), any(), any(), penaltyCaptor.capture(), any(), any());
        assertEquals(2, feeCaptor.getAllValues().size());
        assertEquals(2, penaltyCaptor.getAllValues().size());

        assertEquals(0, feeCaptor.getAllValues().get(0).getAmount().compareTo(BigDecimal.valueOf(10.0)));
        assertEquals(0, feeCaptor.getAllValues().get(1).getAmount().compareTo(BigDecimal.ZERO));

        assertEquals(0, penaltyCaptor.getAllValues().get(0).getAmount().compareTo(BigDecimal.ZERO));
        assertEquals(0, penaltyCaptor.getAllValues().get(1).getAmount().compareTo(BigDecimal.valueOf(5.0)));

        // verify transaction
        ArgumentCaptor<Money> principal = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> interest = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> fee = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> penalty = ArgumentCaptor.forClass(Money.class);
        Mockito.verify(chargebackTransaction, times(1)).updateComponents(principal.capture(), interest.capture(), fee.capture(),
                penalty.capture());
        assertEquals(0, principal.getValue().getAmount().compareTo(BigDecimal.valueOf(10.0)));
        assertEquals(0, fee.getValue().getAmount().compareTo(BigDecimal.valueOf(10.0)));
        assertEquals(0, penalty.getValue().getAmount().compareTo(BigDecimal.valueOf(5.0)));
        assertEquals(0, interest.getValue().getAmount().compareTo(BigDecimal.ZERO));
    }

    @Test
    public void testProcessLatestTransaction_PassesThroughHandlingPaymentAllocationForInterestBearingProgressiveLoan() {
        // Set up transaction amount, currency, and dates
        BigDecimal transactionAmount = BigDecimal.valueOf(100.00);
        LocalDate disbursementDate = LocalDate.of(2023, 1, 1);
        LocalDate transactionDate = disbursementDate.plusMonths(1);

        MonetaryCurrency currency = MONETARY_CURRENCY;
        Money transactionAmountMoney = Money.of(currency, transactionAmount);

        // Set up LoanTransaction
        LoanTransaction loanTransaction = mock(LoanTransaction.class);
        when(loanTransaction.getTypeOf()).thenReturn(LoanTransactionType.CHARGE_PAYMENT);
        when(loanTransaction.getAmount()).thenReturn(transactionAmount);
        when(loanTransaction.getAmount(currency)).thenReturn(transactionAmountMoney);
        when(loanTransaction.getTransactionDate()).thenReturn(transactionDate);

        // Set up Loan and related details
        Loan loan = mock(Loan.class);
        LoanProductRelatedDetail loanProductRelatedDetail = mock(LoanProductRelatedDetail.class);
        LoanPaymentAllocationRule loanPaymentAllocationRule = mock(LoanPaymentAllocationRule.class);
        when(loan.getLoanProductRelatedDetail()).thenReturn(loanProductRelatedDetail);
        when(loanProductRelatedDetail.getLoanScheduleProcessingType()).thenReturn(LoanScheduleProcessingType.HORIZONTAL);
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(Boolean.TRUE);

        when(loanTransaction.getLoan()).thenReturn(loan);
        when(loan.getCurrency()).thenReturn(currency);
        when(loan.getPaymentAllocationRules()).thenReturn(List.of(loanPaymentAllocationRule));
        LoanInterestRecalculationDetails loanInterestRecalculationDetails = mock(LoanInterestRecalculationDetails.class);
        when(loanInterestRecalculationDetails.disallowInterestCalculationOnPastDue()).thenReturn(false);
        when(loan.getLoanInterestRecalculationDetails()).thenReturn(loanInterestRecalculationDetails);

        when(loanPaymentAllocationRule.getTransactionType()).thenReturn(PaymentAllocationTransactionType.DEFAULT);
        when(loanPaymentAllocationRule.getAllocationTypes())
                .thenReturn(List.of(PaymentAllocationType.DUE_PRINCIPAL, PaymentAllocationType.DUE_INTEREST));

        // Create an installment that is due
        LoanRepaymentScheduleInstallment installment = spy(
                new LoanRepaymentScheduleInstallment(loan, 1, disbursementDate, transactionDate, BigDecimal.valueOf(100L),
                        BigDecimal.valueOf(0L), BigDecimal.valueOf(100L), BigDecimal.valueOf(0L), false, null, BigDecimal.ZERO));

        // Let's set up a credit transaction so that its transaction date coincides with the payment due date
        when(loanTransaction.getTransactionDate()).thenReturn(transactionDate);
        when(loanTransaction.isOn(transactionDate)).thenReturn(true);

        List<LoanRepaymentScheduleInstallment> installments = List.of(installment);
        MoneyHolder overpaymentHolder = new MoneyHolder(Money.zero(currency));
        ProgressiveLoanInterestScheduleModel model = mock(ProgressiveLoanInterestScheduleModel.class);
        when(model.getMaturityDate()).thenReturn(LocalDate.of(2023, 12, 31));
        ChangedTransactionDetail changedTransactionDetail = mock(ChangedTransactionDetail.class);

        // Set up TransactionCtx with installments and charges
        TransactionCtx ctx = new ProgressiveTransactionCtx(currency, installments, Set.of(), overpaymentHolder, changedTransactionDetail,
                model, new ArrayList<>());

        // Mock additional necessary methods
        LoanCharge loanCharge = mock(LoanCharge.class);
        when(loanTransaction.getLoanChargesPaid())
                .thenReturn(Set.of(new LoanChargePaidBy(loanTransaction, loanCharge, transactionAmount, 1)));
        when(loanCharge.getAmountOutstanding(currency)).thenReturn(transactionAmountMoney);
        when(loanTransaction.isAfter(any(LocalDate.class))).thenReturn(true); // Mock to simulate past due date check

        // Run the processLatestTransaction method
        underTest.processLatestTransaction(loanTransaction, ctx);

        // Verification of expected behavior
        ArgumentCaptor<Money> paidPortionCaptor = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<LocalDate> payDateCaptor = ArgumentCaptor.forClass(LocalDate.class);

        final LocalDate repaymentPeriodFromDate = transactionDate.minusMonths(1);
        // Verify `payPrincipal` is called when allocation type is DUE_PRINCIPAL
        Mockito.verify(emiCalculator, atLeastOnce()).payPrincipal(eq(model), eq(repaymentPeriodFromDate), eq(transactionDate),
                payDateCaptor.capture(), paidPortionCaptor.capture());
        Money paidPortion = paidPortionCaptor.getValue();
        LocalDate payDate = payDateCaptor.getValue();

        // Assert that `paidPortion` and `payDate` match expected values
        assertNotNull(paidPortion);
        assertNotNull(payDate);
        assertEquals(transactionAmountMoney.toString(), paidPortion.toString());
    }

    @Test
    public void testDisbursementAfterMaturityDateWithEMICalculator() {
        LocalDate disbursementDate = LocalDate.of(2023, 1, 1);
        LocalDate maturityDate = LocalDate.of(2023, 6, 1);
        LocalDate postMaturityDisbursementDate = LocalDate.of(2023, 7, 15); // After maturity date

        MonetaryCurrency currency = MONETARY_CURRENCY;
        BigDecimal postMaturityDisbursementAmount = BigDecimal.valueOf(500.0);
        Money disbursementMoney = Money.of(currency, postMaturityDisbursementAmount);

        LoanProductRelatedDetail loanProductRelatedDetail = mock(LoanProductRelatedDetail.class);
        when(loanProductRelatedDetail.getInstallmentAmountInMultiplesOf()).thenReturn(null);
        when(loanProductRelatedDetail.isEnableDownPayment()).thenReturn(false);

        Loan loan = mock(Loan.class);
        when(loan.getLoanRepaymentScheduleDetail()).thenReturn(loanProductRelatedDetail);
        when(loan.isInterestBearing()).thenReturn(true);

        LoanRepaymentScheduleInstallment installment1 = spy(
                new LoanRepaymentScheduleInstallment(loan, 1, disbursementDate, disbursementDate.plusMonths(1), BigDecimal.valueOf(200.0),
                        BigDecimal.valueOf(10.0), BigDecimal.valueOf(0.0), BigDecimal.valueOf(0.0), false, null, BigDecimal.ZERO));

        LoanRepaymentScheduleInstallment installment2 = spy(new LoanRepaymentScheduleInstallment(loan, 2, disbursementDate.plusMonths(1),
                disbursementDate.plusMonths(2), BigDecimal.valueOf(200.0), BigDecimal.valueOf(10.0), BigDecimal.valueOf(0.0),
                BigDecimal.valueOf(0.0), false, null, BigDecimal.ZERO));

        LoanRepaymentScheduleInstallment installment3 = spy(
                new LoanRepaymentScheduleInstallment(loan, 3, disbursementDate.plusMonths(2), maturityDate, BigDecimal.valueOf(600.0),
                        BigDecimal.valueOf(10.0), BigDecimal.valueOf(0.0), BigDecimal.valueOf(0.0), false, null, BigDecimal.ZERO));

        List<LoanRepaymentScheduleInstallment> installments = new ArrayList<>(Arrays.asList(installment1, installment2, installment3));

        List<LoanRepaymentScheduleInstallment> spyInstallments = spy(installments);

        LoanTransaction disbursementTransaction = mock(LoanTransaction.class);
        when(disbursementTransaction.getTypeOf()).thenReturn(LoanTransactionType.DISBURSEMENT);
        when(disbursementTransaction.getTransactionDate()).thenReturn(postMaturityDisbursementDate);
        when(disbursementTransaction.getAmount(currency)).thenReturn(disbursementMoney);
        when(disbursementTransaction.getLoan()).thenReturn(loan);

        ArgumentCaptor<LoanRepaymentScheduleInstallment> installmentCaptor = ArgumentCaptor
                .forClass(LoanRepaymentScheduleInstallment.class);
        Mockito.doNothing().when(loan).addLoanRepaymentScheduleInstallment(installmentCaptor.capture());

        ProgressiveLoanInterestScheduleModel model = mock(ProgressiveLoanInterestScheduleModel.class);
        when(model.getMaturityDate()).thenReturn(LocalDate.of(2023, 12, 31));

        TransactionCtx ctx = new ProgressiveTransactionCtx(currency, spyInstallments, Set.of(), new MoneyHolder(Money.zero(currency)),
                mock(ChangedTransactionDetail.class), model, Money.zero(currency), new ArrayList<>());

        underTest.processLatestTransaction(disbursementTransaction, ctx);

        Mockito.verify(emiCalculator).addDisbursement(eq(model), eq(postMaturityDisbursementDate), eq(disbursementMoney));
        Mockito.verify(loan).addLoanRepaymentScheduleInstallment(any(LoanRepaymentScheduleInstallment.class));

        LoanRepaymentScheduleInstallment newInstallment = installmentCaptor.getValue();
        assertNotNull(newInstallment);
        assertTrue(newInstallment.isAdditional());
        assertEquals(postMaturityDisbursementDate, newInstallment.getDueDate());

        assertEquals(0, newInstallment.getPrincipal(currency).getAmount().compareTo(postMaturityDisbursementAmount));
    }

    /**
     * The Interest Refund simulation (FINERACT-3014) tells the processor how much principal to treat as never disbursed
     * via {@link ProgressiveTransactionCtx#setAmortizablePrincipalReduction}. That reduction must shrink only the
     * amortizable part of the disbursement: the down-payment installment keeps matching the full disbursement amount,
     * exactly like the real (unreduced) DOWN_PAYMENT transaction copy does.
     */
    @Test
    public void disbursementWithDownPaymentReducesOnlyTheAmortizableAmount() {
        final MonetaryCurrency currency = MONETARY_CURRENCY;
        final LocalDate disbursementDate = LocalDate.of(2023, 1, 1);
        final BigDecimal disbursedAmount = BigDecimal.valueOf(1000);
        // Money.of() reads the statically mocked MoneyHelper, so it must not be evaluated inside a when() call
        final Money disbursementMoney = Money.of(currency, disbursedAmount);
        final Money zeroMoney = Money.zero(currency);
        final Money reduction = Money.of(currency, BigDecimal.valueOf(750));

        LoanProductRelatedDetail detail = mock(LoanProductRelatedDetail.class);
        when(detail.getInstallmentAmountInMultiplesOf()).thenReturn(null);
        when(detail.isEnableDownPayment()).thenReturn(true);
        when(detail.getDisbursedAmountPercentageForDownPayment()).thenReturn(BigDecimal.valueOf(25));

        Loan loan = mock(Loan.class);
        when(loan.getLoanRepaymentScheduleDetail()).thenReturn(detail);

        LoanRepaymentScheduleInstallment downPaymentInstallment = new LoanRepaymentScheduleInstallment(loan, 1, disbursementDate,
                disbursementDate, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, null, BigDecimal.ZERO, true);
        LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 2, disbursementDate,
                disbursementDate.plusMonths(1), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, null,
                BigDecimal.ZERO);
        List<LoanRepaymentScheduleInstallment> installments = new ArrayList<>(List.of(downPaymentInstallment, installment));

        LoanTransaction disbursementTransaction = mock(LoanTransaction.class);
        when(disbursementTransaction.getTypeOf()).thenReturn(LoanTransactionType.DISBURSEMENT);
        when(disbursementTransaction.getTransactionDate()).thenReturn(disbursementDate);
        when(disbursementTransaction.getAmount()).thenReturn(disbursedAmount);
        when(disbursementTransaction.getAmount(currency)).thenReturn(disbursementMoney);
        when(disbursementTransaction.getLoan()).thenReturn(loan);

        ProgressiveLoanInterestScheduleModel model = mock(ProgressiveLoanInterestScheduleModel.class);
        when(model.getMaturityDate()).thenReturn(disbursementDate.plusMonths(1));

        ProgressiveTransactionCtx ctx = new ProgressiveTransactionCtx(currency, installments, Set.of(), new MoneyHolder(zeroMoney),
                mock(ChangedTransactionDetail.class), model, zeroMoney, loan.getActiveLoanTermVariations());
        ctx.setAmortizablePrincipalReduction(reduction);

        underTest.processLatestTransaction(disbursementTransaction, ctx);

        assertEquals(0, downPaymentInstallment.getPrincipal(currency).getAmount().compareTo(BigDecimal.valueOf(250)));
        // Money has no equals()/hashCode(), and minus() returns a new instance whenever the subtrahend isn't zero, so
        // the amount must be compared by value instead of eq(zeroMoney).
        Mockito.verify(emiCalculator).addDisbursement(eq(model), eq(disbursementDate),
                argThat(m -> m.getAmount().compareTo(BigDecimal.ZERO) == 0));
        assertEquals(0, ctx.getAmortizablePrincipalReduction().getAmount().compareTo(BigDecimal.ZERO));
    }

    /**
     * Same as above, but the reduction is smaller than the amortizable amount: only part of it is consumed, and the
     * down-payment installment is still unaffected.
     */
    @Test
    public void disbursementWithDownPaymentPartiallyReducesTheAmortizableAmount() {
        final MonetaryCurrency currency = MONETARY_CURRENCY;
        final LocalDate disbursementDate = LocalDate.of(2023, 1, 1);
        final BigDecimal disbursedAmount = BigDecimal.valueOf(1000);
        // Money.of() reads the statically mocked MoneyHelper, so it must not be evaluated inside a when() call
        final Money disbursementMoney = Money.of(currency, disbursedAmount);
        final Money zeroMoney = Money.zero(currency);
        final Money reduction = Money.of(currency, BigDecimal.valueOf(300));
        final BigDecimal expectedAmortizableAmount = BigDecimal.valueOf(450);

        LoanProductRelatedDetail detail = mock(LoanProductRelatedDetail.class);
        when(detail.getInstallmentAmountInMultiplesOf()).thenReturn(null);
        when(detail.isEnableDownPayment()).thenReturn(true);
        when(detail.getDisbursedAmountPercentageForDownPayment()).thenReturn(BigDecimal.valueOf(25));

        Loan loan = mock(Loan.class);
        when(loan.getLoanRepaymentScheduleDetail()).thenReturn(detail);

        LoanRepaymentScheduleInstallment downPaymentInstallment = new LoanRepaymentScheduleInstallment(loan, 1, disbursementDate,
                disbursementDate, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, null, BigDecimal.ZERO, true);
        LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 2, disbursementDate,
                disbursementDate.plusMonths(1), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, null,
                BigDecimal.ZERO);
        List<LoanRepaymentScheduleInstallment> installments = new ArrayList<>(List.of(downPaymentInstallment, installment));

        LoanTransaction disbursementTransaction = mock(LoanTransaction.class);
        when(disbursementTransaction.getTypeOf()).thenReturn(LoanTransactionType.DISBURSEMENT);
        when(disbursementTransaction.getTransactionDate()).thenReturn(disbursementDate);
        when(disbursementTransaction.getAmount()).thenReturn(disbursedAmount);
        when(disbursementTransaction.getAmount(currency)).thenReturn(disbursementMoney);
        when(disbursementTransaction.getLoan()).thenReturn(loan);

        ProgressiveLoanInterestScheduleModel model = mock(ProgressiveLoanInterestScheduleModel.class);
        when(model.getMaturityDate()).thenReturn(disbursementDate.plusMonths(1));

        ProgressiveTransactionCtx ctx = new ProgressiveTransactionCtx(currency, installments, Set.of(), new MoneyHolder(zeroMoney),
                mock(ChangedTransactionDetail.class), model, zeroMoney, loan.getActiveLoanTermVariations());
        ctx.setAmortizablePrincipalReduction(reduction);

        underTest.processLatestTransaction(disbursementTransaction, ctx);

        assertEquals(0, downPaymentInstallment.getPrincipal(currency).getAmount().compareTo(BigDecimal.valueOf(250)));
        Mockito.verify(emiCalculator).addDisbursement(eq(model), eq(disbursementDate),
                argThat(m -> m.getAmount().compareTo(expectedAmortizableAmount) == 0));
        assertEquals(0, ctx.getAmortizablePrincipalReduction().getAmount().compareTo(BigDecimal.ZERO));
    }

    /**
     * Two tranches, each with its own down-payment installment: the reduction is consumed greedily, tranche by tranche,
     * and each tranche must pick a different (still zero-principal) down-payment installment instead of overwriting the
     * one the previous tranche already populated.
     */
    @Test
    public void multipleDisbursementsConsumeTheAmortizablePrincipalReductionInOrderWithoutReusingTheSameDownPaymentInstallment() {
        final MonetaryCurrency currency = MONETARY_CURRENCY;
        final LocalDate firstDisbursementDate = LocalDate.of(2023, 1, 1);
        final LocalDate secondDisbursementDate = LocalDate.of(2023, 2, 1);
        final BigDecimal disbursedAmount = BigDecimal.valueOf(1000);
        // Money.of() reads the statically mocked MoneyHelper, so it must not be evaluated inside a when() call
        final Money disbursementMoney = Money.of(currency, disbursedAmount);
        final Money zeroMoney = Money.zero(currency);
        final Money reduction = Money.of(currency, BigDecimal.valueOf(900));
        final BigDecimal expectedSecondAmortizableAmount = BigDecimal.valueOf(600);

        LoanProductRelatedDetail detail = mock(LoanProductRelatedDetail.class);
        when(detail.getInstallmentAmountInMultiplesOf()).thenReturn(null);
        when(detail.isEnableDownPayment()).thenReturn(true);
        when(detail.getDisbursedAmountPercentageForDownPayment()).thenReturn(BigDecimal.valueOf(25));

        Loan loan = mock(Loan.class);
        when(loan.getLoanRepaymentScheduleDetail()).thenReturn(detail);

        LoanRepaymentScheduleInstallment downPaymentInstallment1 = new LoanRepaymentScheduleInstallment(loan, 1, firstDisbursementDate,
                firstDisbursementDate, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, null, BigDecimal.ZERO,
                true);
        LoanRepaymentScheduleInstallment downPaymentInstallment2 = new LoanRepaymentScheduleInstallment(loan, 2, secondDisbursementDate,
                secondDisbursementDate, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, null, BigDecimal.ZERO,
                true);
        LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 3, firstDisbursementDate,
                secondDisbursementDate.plusMonths(1), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, null,
                BigDecimal.ZERO);
        List<LoanRepaymentScheduleInstallment> installments = new ArrayList<>(
                List.of(downPaymentInstallment1, downPaymentInstallment2, installment));

        LoanTransaction firstDisbursementTransaction = mock(LoanTransaction.class);
        when(firstDisbursementTransaction.getTypeOf()).thenReturn(LoanTransactionType.DISBURSEMENT);
        when(firstDisbursementTransaction.getTransactionDate()).thenReturn(firstDisbursementDate);
        when(firstDisbursementTransaction.getAmount()).thenReturn(disbursedAmount);
        when(firstDisbursementTransaction.getAmount(currency)).thenReturn(disbursementMoney);
        when(firstDisbursementTransaction.getLoan()).thenReturn(loan);

        LoanTransaction secondDisbursementTransaction = mock(LoanTransaction.class);
        when(secondDisbursementTransaction.getTypeOf()).thenReturn(LoanTransactionType.DISBURSEMENT);
        when(secondDisbursementTransaction.getTransactionDate()).thenReturn(secondDisbursementDate);
        when(secondDisbursementTransaction.getAmount()).thenReturn(disbursedAmount);
        when(secondDisbursementTransaction.getAmount(currency)).thenReturn(disbursementMoney);
        when(secondDisbursementTransaction.getLoan()).thenReturn(loan);

        ProgressiveLoanInterestScheduleModel model = mock(ProgressiveLoanInterestScheduleModel.class);
        when(model.getMaturityDate()).thenReturn(secondDisbursementDate.plusMonths(1));

        ProgressiveTransactionCtx ctx = new ProgressiveTransactionCtx(currency, installments, Set.of(), new MoneyHolder(zeroMoney),
                mock(ChangedTransactionDetail.class), model, zeroMoney, loan.getActiveLoanTermVariations());
        ctx.setAmortizablePrincipalReduction(reduction);

        underTest.processLatestTransaction(firstDisbursementTransaction, ctx);
        underTest.processLatestTransaction(secondDisbursementTransaction, ctx);

        assertEquals(0, downPaymentInstallment1.getPrincipal(currency).getAmount().compareTo(BigDecimal.valueOf(250)));
        assertEquals(0, downPaymentInstallment2.getPrincipal(currency).getAmount().compareTo(BigDecimal.valueOf(250)));
        Mockito.verify(emiCalculator).addDisbursement(eq(model), eq(firstDisbursementDate),
                argThat(m -> m.getAmount().compareTo(BigDecimal.ZERO) == 0));
        Mockito.verify(emiCalculator).addDisbursement(eq(model), eq(secondDisbursementDate),
                argThat(m -> m.getAmount().compareTo(expectedSecondAmortizableAmount) == 0));
        assertEquals(0, ctx.getAmortizablePrincipalReduction().getAmount().compareTo(BigDecimal.ZERO));
    }

    /**
     * A Merchant Issued Refund allocated with the LAST_INSTALLMENT rule picks the highest numbered installment which is
     * still due after the transaction date. On a loan which carries an additional installment - inserted by an earlier
     * chargeback, credit balance refund or due date charge - and whose maturity date was later pushed beyond that
     * installment by a re-age, the highest numbered installment is the additional one. Additional installments are
     * filtered out of the interest schedule model, so they must be paid through plain payment allocation instead of
     * being handed to the EMI calculator, which would fail to resolve them to a repayment period.
     */
    @Test
    public void testMerchantIssuedRefundWithLastInstallmentRuleDoesNotPayAdditionalInstallmentThroughEmiCalculator() {
        final MonetaryCurrency currency = MONETARY_CURRENCY;
        final LocalDate disbursementDate = LocalDate.of(2026, 4, 21);
        final LocalDate refundDate = LocalDate.of(2026, 6, 10);
        // The re-age extended the schedule well beyond the additional installment below
        final LocalDate maturityDate = LocalDate.of(2027, 4, 10);
        final BigDecimal refundAmount = BigDecimal.valueOf(100.00);
        // Money.of() reads the statically mocked MoneyHelper, so it must not be evaluated inside a when() call
        final Money refundMoney = Money.of(currency, refundAmount);
        final Money zeroMoney = Money.zero(currency);

        final Loan loan = mock(Loan.class);
        final LoanProductRelatedDetail loanProductRelatedDetail = mock(LoanProductRelatedDetail.class);
        when(loanProductRelatedDetail.getLoanScheduleProcessingType()).thenReturn(LoanScheduleProcessingType.HORIZONTAL);
        when(loan.getLoanProductRelatedDetail()).thenReturn(loanProductRelatedDetail);
        when(loan.getCurrency()).thenReturn(currency);
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(Boolean.TRUE);
        final LoanInterestRecalculationDetails interestRecalculationDetails = mock(LoanInterestRecalculationDetails.class);
        when(interestRecalculationDetails.disallowInterestCalculationOnPastDue()).thenReturn(Boolean.FALSE);
        // Only consulted on the EMI calculator branch, which the additional installment must not take
        lenient().when(interestRecalculationDetails.getRestFrequencyType()).thenReturn(RecalculationFrequencyType.DAILY);
        when(loan.getLoanInterestRecalculationDetails()).thenReturn(interestRecalculationDetails);

        final LoanPaymentAllocationRule merchantIssuedRefundRule = mock(LoanPaymentAllocationRule.class);
        when(merchantIssuedRefundRule.getTransactionType()).thenReturn(PaymentAllocationTransactionType.MERCHANT_ISSUED_REFUND);
        when(merchantIssuedRefundRule.getAllocationTypes()).thenReturn(List.of(PaymentAllocationType.IN_ADVANCE_PRINCIPAL));
        when(merchantIssuedRefundRule.getFutureInstallmentAllocationRule()).thenReturn(FutureInstallmentAllocationRule.LAST_INSTALLMENT);
        // getAllocationRule() resolves the default rule eagerly through orElse(), so the product needs to carry one
        final LoanPaymentAllocationRule defaultRule = mock(LoanPaymentAllocationRule.class);
        when(defaultRule.getTransactionType()).thenReturn(PaymentAllocationTransactionType.DEFAULT);
        when(loan.getPaymentAllocationRules()).thenReturn(List.of(defaultRule, merchantIssuedRefundRule));

        // Down payment, one settled period, one re-aged period still open, and the leftover additional installment
        final LoanRepaymentScheduleInstallment downPayment = new LoanRepaymentScheduleInstallment(loan, 1, disbursementDate,
                disbursementDate, BigDecimal.valueOf(150.00), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, null,
                BigDecimal.ZERO, true);
        final LoanRepaymentScheduleInstallment settledInstallment = new LoanRepaymentScheduleInstallment(loan, 2, disbursementDate,
                LocalDate.of(2026, 5, 21), BigDecimal.valueOf(150.00), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, null,
                BigDecimal.ZERO);
        final LoanRepaymentScheduleInstallment reAgedInstallment = LoanRepaymentScheduleInstallment.newReAgedInstallment(loan, 3,
                LocalDate.of(2026, 5, 21), LocalDate.of(2026, 7, 10), BigDecimal.valueOf(300.00), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO);
        final LoanRepaymentScheduleInstallment additionalInstallment = new LoanRepaymentScheduleInstallment(loan, 4,
                LocalDate.of(2026, 8, 21), LocalDate.of(2026, 9, 15), refundAmount, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                false, null, BigDecimal.ZERO);
        additionalInstallment.markAsAdditional();

        final List<LoanRepaymentScheduleInstallment> installments = new ArrayList<>(
                List.of(downPayment, settledInstallment, reAgedInstallment, additionalInstallment));

        final LoanTransaction merchantIssuedRefund = mock(LoanTransaction.class);
        when(merchantIssuedRefund.getTypeOf()).thenReturn(LoanTransactionType.MERCHANT_ISSUED_REFUND);
        when(merchantIssuedRefund.getLoan()).thenReturn(loan);
        when(merchantIssuedRefund.getAmount()).thenReturn(refundAmount);
        when(merchantIssuedRefund.getAmount(currency)).thenReturn(refundMoney);
        when(merchantIssuedRefund.getTransactionDate()).thenReturn(refundDate);
        when(merchantIssuedRefund.isBefore(any(LocalDate.class))).thenAnswer(i -> refundDate.isBefore(i.getArgument(0)));
        when(merchantIssuedRefund.isAfter(any(LocalDate.class))).thenAnswer(i -> refundDate.isAfter(i.getArgument(0)));
        lenient().when(merchantIssuedRefund.isOn(any(LocalDate.class))).thenAnswer(i -> refundDate.isEqual(i.getArgument(0)));

        // The maturity date check is lenient on purpose: the additional installment check short circuits before it, and
        // it is exactly the check which used to let the additional installment through once a re-age moved the maturity
        // date past its due date
        final ProgressiveLoanInterestScheduleModel model = mock(ProgressiveLoanInterestScheduleModel.class);
        lenient().when(model.getMaturityDate()).thenReturn(maturityDate);

        // Reproduce what the real calculator does when it cannot resolve the installment to a repayment period
        lenient().when(emiCalculator.getDueAmounts(any(), any(), any(), any())).thenThrow(new NoSuchElementException("No value present"));

        final ProgressiveTransactionCtx ctx = new ProgressiveTransactionCtx(currency, installments, Set.of(), new MoneyHolder(zeroMoney),
                mock(ChangedTransactionDetail.class), model, zeroMoney, new ArrayList<>());

        underTest.processLatestTransaction(merchantIssuedRefund, ctx);

        // The additional installment must never reach the EMI calculator
        Mockito.verify(emiCalculator, Mockito.never()).getDueAmounts(any(), any(), any(), any());
        Mockito.verify(emiCalculator, Mockito.never()).payPrincipal(any(), any(), any(), any(), any());
        assertTrue(ctx.getSkipRepaymentScheduleInstallments().contains(additionalInstallment));

        // ... and the refund still gets allocated to it
        assertEquals(0, additionalInstallment.getPrincipalCompleted(currency).getAmount().compareTo(refundAmount));
        assertEquals(0, reAgedInstallment.getPrincipalCompleted(currency).getAmount().compareTo(BigDecimal.ZERO));
    }

    /**
     * When the recalculated-till-date view of the interest schedule model diverges from the repayment schedule by a
     * rounding cent (e.g. the last re-aged period carries a remainder-cent EMI adjustment which the recalculated copy
     * re-derives away), a LAST_INSTALLMENT allocation used to ping-pong forever: it paid the recalculated amount, the
     * model sync restored the outstanding cent on the installment, the installment was re-selected with nothing left to
     * allocate, and the LoopGuard aborted the whole transaction with an IllegalStateException. The allocation loop must
     * instead mark the starved installment as skipped and move on to the remaining installments.
     */
    @Test
    public void testMerchantIssuedRefundWithLastInstallmentRuleTerminatesWhenModelDuesDivergeByARoundingCent() {
        final MonetaryCurrency currency = MONETARY_CURRENCY;
        final LocalDate disbursementDate = LocalDate.of(2026, 4, 21);
        final LocalDate refundDate = LocalDate.of(2026, 6, 10);
        final LocalDate maturityDate = LocalDate.of(2027, 4, 10);
        final BigDecimal refundAmount = BigDecimal.valueOf(100.00);
        // Money.of() reads the statically mocked MoneyHelper, so it must not be evaluated inside a when() call
        final Money refundMoney = Money.of(currency, refundAmount);
        final Money zeroMoney = Money.zero(currency);
        final Money lastPeriodModelDuePrincipal = Money.of(currency, BigDecimal.valueOf(45.00));
        final Money lastPeriodModelDueInterest = Money.of(currency, BigDecimal.valueOf(0.42));
        final Money lastPeriodRecalculatedEmi = Money.of(currency, BigDecimal.valueOf(45.41));
        // One rounding cent below the model dues the installment is synced from
        final Money lastPeriodRecalculatedDuePrincipal = Money.of(currency, BigDecimal.valueOf(44.99));
        final Money middlePeriodDuePrincipal = Money.of(currency, BigDecimal.valueOf(300.00));

        final Loan loan = mock(Loan.class);
        final LoanProductRelatedDetail loanProductRelatedDetail = mock(LoanProductRelatedDetail.class);
        when(loanProductRelatedDetail.getLoanScheduleProcessingType()).thenReturn(LoanScheduleProcessingType.HORIZONTAL);
        when(loan.getLoanProductRelatedDetail()).thenReturn(loanProductRelatedDetail);
        when(loan.getCurrency()).thenReturn(currency);
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(Boolean.TRUE);
        final LoanInterestRecalculationDetails interestRecalculationDetails = mock(LoanInterestRecalculationDetails.class);
        when(interestRecalculationDetails.disallowInterestCalculationOnPastDue()).thenReturn(Boolean.FALSE);
        lenient().when(interestRecalculationDetails.getRestFrequencyType()).thenReturn(RecalculationFrequencyType.DAILY);
        when(loan.getLoanInterestRecalculationDetails()).thenReturn(interestRecalculationDetails);

        final LoanPaymentAllocationRule merchantIssuedRefundRule = mock(LoanPaymentAllocationRule.class);
        when(merchantIssuedRefundRule.getTransactionType()).thenReturn(PaymentAllocationTransactionType.MERCHANT_ISSUED_REFUND);
        when(merchantIssuedRefundRule.getAllocationTypes()).thenReturn(List.of(PaymentAllocationType.IN_ADVANCE_PRINCIPAL));
        when(merchantIssuedRefundRule.getFutureInstallmentAllocationRule()).thenReturn(FutureInstallmentAllocationRule.LAST_INSTALLMENT);
        final LoanPaymentAllocationRule defaultRule = mock(LoanPaymentAllocationRule.class);
        when(defaultRule.getTransactionType()).thenReturn(PaymentAllocationTransactionType.DEFAULT);
        when(loan.getPaymentAllocationRules()).thenReturn(List.of(defaultRule, merchantIssuedRefundRule));

        // Down payment, one settled period and two open re-aged periods; the refund targets the last one
        final LoanRepaymentScheduleInstallment downPayment = new LoanRepaymentScheduleInstallment(loan, 1, disbursementDate,
                disbursementDate, BigDecimal.valueOf(150.00), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, null,
                BigDecimal.ZERO, true);
        final LoanRepaymentScheduleInstallment settledInstallment = new LoanRepaymentScheduleInstallment(loan, 2, disbursementDate,
                LocalDate.of(2026, 5, 21), BigDecimal.valueOf(150.00), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, null,
                BigDecimal.ZERO);
        final LoanRepaymentScheduleInstallment middleReAgedInstallment = LoanRepaymentScheduleInstallment.newReAgedInstallment(loan, 3,
                LocalDate.of(2026, 5, 21), LocalDate.of(2026, 7, 10), BigDecimal.valueOf(300.00), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO);
        final LoanRepaymentScheduleInstallment lastReAgedInstallment = LoanRepaymentScheduleInstallment.newReAgedInstallment(loan, 4,
                LocalDate.of(2027, 3, 10), LocalDate.of(2027, 4, 10), BigDecimal.valueOf(45.00), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO);

        final List<LoanRepaymentScheduleInstallment> installments = new ArrayList<>(
                List.of(downPayment, settledInstallment, middleReAgedInstallment, lastReAgedInstallment));

        final LoanTransaction merchantIssuedRefund = mock(LoanTransaction.class);
        when(merchantIssuedRefund.getTypeOf()).thenReturn(LoanTransactionType.MERCHANT_ISSUED_REFUND);
        when(merchantIssuedRefund.getLoan()).thenReturn(loan);
        when(merchantIssuedRefund.getAmount()).thenReturn(refundAmount);
        when(merchantIssuedRefund.getAmount(currency)).thenReturn(refundMoney);
        when(merchantIssuedRefund.getTransactionDate()).thenReturn(refundDate);
        when(merchantIssuedRefund.isBefore(any(LocalDate.class))).thenAnswer(i -> refundDate.isBefore(i.getArgument(0)));
        when(merchantIssuedRefund.isAfter(any(LocalDate.class))).thenAnswer(i -> refundDate.isAfter(i.getArgument(0)));
        lenient().when(merchantIssuedRefund.isOn(any(LocalDate.class))).thenAnswer(i -> refundDate.isEqual(i.getArgument(0)));

        // The model still carries the contractual dues of the last re-aged period; every EMI-branch payment triggers a
        // sync which restores them on the installment, re-creating the one-cent outstanding
        final RepaymentPeriod lastModelPeriod = mock(RepaymentPeriod.class);
        lenient().when(lastModelPeriod.getFromDate()).thenReturn(LocalDate.of(2027, 3, 10));
        lenient().when(lastModelPeriod.getDueDate()).thenReturn(LocalDate.of(2027, 4, 10));
        lenient().when(lastModelPeriod.getDuePrincipal()).thenReturn(lastPeriodModelDuePrincipal);
        lenient().when(lastModelPeriod.getDueInterest()).thenReturn(lastPeriodModelDueInterest);
        lenient().when(lastModelPeriod.getCreditedPrincipal()).thenReturn(zeroMoney);
        lenient().when(lastModelPeriod.getCreditedInterest()).thenReturn(zeroMoney);

        final ProgressiveLoanInterestScheduleModel model = mock(ProgressiveLoanInterestScheduleModel.class);
        lenient().when(model.getMaturityDate()).thenReturn(maturityDate);
        lenient().when(model.repaymentPeriods()).thenReturn(List.of(lastModelPeriod));

        // The recalculated-till-date view underpays the last period by one rounding cent
        lenient().when(emiCalculator.getDueAmounts(any(), eq(LocalDate.of(2027, 3, 10)), eq(LocalDate.of(2027, 4, 10)), any())).thenReturn(
                new PeriodDueDetails(lastPeriodRecalculatedEmi, lastPeriodRecalculatedDuePrincipal, lastPeriodModelDueInterest));
        lenient().when(emiCalculator.getDueAmounts(any(), eq(LocalDate.of(2026, 5, 21)), eq(LocalDate.of(2026, 7, 10)), any()))
                .thenReturn(new PeriodDueDetails(middlePeriodDuePrincipal, middlePeriodDuePrincipal, zeroMoney));

        final ProgressiveTransactionCtx ctx = new ProgressiveTransactionCtx(currency, installments, Set.of(), new MoneyHolder(zeroMoney),
                mock(ChangedTransactionDetail.class), model, zeroMoney, new ArrayList<>());

        // Used to spin until "Loop exceeded N iterations" - must now terminate and cascade to the previous installment
        underTest.processLatestTransaction(merchantIssuedRefund, ctx);

        assertTrue(ctx.getSkipRepaymentScheduleInstallments().contains(lastReAgedInstallment),
                "the starved installment must be skip-listed so the allocation moves on");
        assertEquals(0, lastReAgedInstallment.getPrincipalCompleted(currency).getAmount().compareTo(BigDecimal.valueOf(44.99)));
        assertEquals(0, middleReAgedInstallment.getPrincipalCompleted(currency).getAmount().compareTo(BigDecimal.valueOf(55.01)));
    }

    private LoanRepaymentScheduleInstallment createMockInstallment(LocalDate localDate, boolean isAdditional) {
        LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        lenient().when(installment.isAdditional()).thenReturn(isAdditional);
        lenient().when(installment.getDueDate()).thenReturn(localDate);
        Money interestCharged = Money.of(MONETARY_CURRENCY, BigDecimal.ZERO);
        lenient().when(installment.getInterestCharged(MONETARY_CURRENCY)).thenReturn(interestCharged);
        return installment;
    }

    @Test
    public void fixPercentageDueDateChargesSortOrderReturnsOriginalListWhenNoDisbursementExists() {
        // given
        ChangeOperation percentageDueDateCharge = new ChangeOperation(
                dueDateCharge(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), BigDecimal.TEN));
        ChangeOperation repayment = new ChangeOperation(transaction(LocalDate.of(2024, 1, 3), false));
        ChangeOperation flatDueDateCharge = new ChangeOperation(dueDateCharge(LocalDate.of(2024, 1, 2), LocalDate.of(2024, 2, 1), null));
        List<ChangeOperation> changeOperations = new ArrayList<>(List.of(percentageDueDateCharge, repayment, flatDueDateCharge));

        // when
        List<ChangeOperation> result = invokeFixPercentageDueDateChargesSortOrderBeforeFirstDisbursement(changeOperations);

        // then
        assertSame(changeOperations, result);
        Assertions.assertIterableEquals(List.of(percentageDueDateCharge, repayment, flatDueDateCharge), result);
    }

    @Test
    public void fixPercentageDueDateChargesSortOrderMovesPercentageDueDateChargeAfterFirstDisbursement() {
        // given
        ChangeOperation percentageDueDateCharge = new ChangeOperation(
                dueDateCharge(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), BigDecimal.TEN));
        ChangeOperation disbursement = new ChangeOperation(transaction(LocalDate.of(2024, 1, 2), true));
        ChangeOperation repayment = new ChangeOperation(transaction(LocalDate.of(2024, 1, 3), false));
        List<ChangeOperation> changeOperations = new ArrayList<>(List.of(percentageDueDateCharge, disbursement, repayment));

        // when
        List<ChangeOperation> result = invokeFixPercentageDueDateChargesSortOrderBeforeFirstDisbursement(changeOperations);

        // then
        Assertions.assertIterableEquals(List.of(disbursement, percentageDueDateCharge, repayment), result);
    }

    @Test
    public void fixPercentageDueDateChargesSortOrderMovesMultiplePercentageDueDateChargesAfterFirstDisbursementKeepingRelativeOrder() {
        // given
        ChangeOperation percentageDueDateChargeA = new ChangeOperation(
                dueDateCharge(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), BigDecimal.TEN));
        ChangeOperation percentageDueDateChargeB = new ChangeOperation(
                dueDateCharge(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 3, 1), BigDecimal.ONE));
        ChangeOperation disbursement = new ChangeOperation(transaction(LocalDate.of(2024, 1, 2), true));
        ChangeOperation repayment = new ChangeOperation(transaction(LocalDate.of(2024, 1, 3), false));
        List<ChangeOperation> changeOperations = new ArrayList<>(
                List.of(percentageDueDateChargeA, percentageDueDateChargeB, disbursement, repayment));

        // when
        List<ChangeOperation> result = invokeFixPercentageDueDateChargesSortOrderBeforeFirstDisbursement(changeOperations);

        // then
        Assertions.assertIterableEquals(List.of(disbursement, percentageDueDateChargeA, percentageDueDateChargeB, repayment), result);
    }

    @Test
    public void fixPercentageDueDateChargesSortOrderKeepsFlatDueDateChargeBeforeDisbursement() {
        // given
        ChangeOperation flatDueDateCharge = new ChangeOperation(dueDateCharge(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), null));
        ChangeOperation percentageDueDateCharge = new ChangeOperation(
                dueDateCharge(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), BigDecimal.TEN));
        ChangeOperation disbursement = new ChangeOperation(transaction(LocalDate.of(2024, 1, 2), true));
        ChangeOperation repayment = new ChangeOperation(transaction(LocalDate.of(2024, 1, 3), false));
        List<ChangeOperation> changeOperations = new ArrayList<>(
                List.of(flatDueDateCharge, percentageDueDateCharge, disbursement, repayment));

        // when
        List<ChangeOperation> result = invokeFixPercentageDueDateChargesSortOrderBeforeFirstDisbursement(changeOperations);

        // then
        Assertions.assertIterableEquals(List.of(flatDueDateCharge, disbursement, percentageDueDateCharge, repayment), result);
    }

    @Test
    public void fixPercentageDueDateChargesSortOrderDoesNotMovePercentageDueDateChargeAfterFirstDisbursement() {
        // given
        ChangeOperation disbursement = new ChangeOperation(transaction(LocalDate.of(2024, 1, 1), true));
        ChangeOperation repayment = new ChangeOperation(transaction(LocalDate.of(2024, 1, 2), false));
        ChangeOperation percentageDueDateCharge = new ChangeOperation(
                dueDateCharge(LocalDate.of(2024, 1, 3), LocalDate.of(2024, 2, 1), BigDecimal.TEN));
        List<ChangeOperation> changeOperations = new ArrayList<>(List.of(disbursement, repayment, percentageDueDateCharge));

        // when
        List<ChangeOperation> result = invokeFixPercentageDueDateChargesSortOrderBeforeFirstDisbursement(changeOperations);

        // then
        assertSame(changeOperations, result);
        Assertions.assertIterableEquals(List.of(disbursement, repayment, percentageDueDateCharge), result);
    }

    @Test
    public void createSortedChangeListAppliesPercentageDueDateChargeOrderingFixAfterSorting() {
        // given
        LoanCharge percentageDueDateCharge = dueDateCharge(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), BigDecimal.TEN);
        LoanTransaction disbursement = transaction(LocalDate.of(2024, 1, 2), true);
        LoanTransaction repayment = transaction(LocalDate.of(2024, 1, 3), false);

        // when
        List<ChangeOperation> result = invokeCreateSortedChangeList(List.of(), List.of(repayment, disbursement),
                new LinkedHashSet<>(Set.of(percentageDueDateCharge)));

        // then
        assertEquals(3, result.size());
        assertSame(disbursement, result.get(0).getLoanTransaction().orElseThrow());
        assertSame(percentageDueDateCharge, result.get(1).getLoanCharge().orElseThrow());
        assertSame(repayment, result.get(2).getLoanTransaction().orElseThrow());
    }

    @Test
    public void createSortedChangeListKeepsPercentageDueDateChargeWhenNoDisbursementExists() {
        // given
        LoanCharge percentageDueDateCharge = dueDateCharge(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), BigDecimal.TEN);
        LoanTransaction repayment = transaction(LocalDate.of(2024, 1, 3), false);

        // when
        List<ChangeOperation> result = invokeCreateSortedChangeList(List.of(), List.of(repayment),
                new LinkedHashSet<>(Set.of(percentageDueDateCharge)));

        // then
        assertEquals(2, result.size());
        assertSame(percentageDueDateCharge, result.get(0).getLoanCharge().orElseThrow());
        assertSame(repayment, result.get(1).getLoanTransaction().orElseThrow());
    }

    @Test
    public void createSortedChangeListHandlesNullCharges() {
        // given
        LoanTransaction disbursement = transaction(LocalDate.of(2024, 1, 1), true);
        LoanTransaction repayment = transaction(LocalDate.of(2024, 1, 2), false);

        // when
        List<ChangeOperation> result = invokeCreateSortedChangeList(List.of(), List.of(repayment, disbursement), null);

        // then
        assertEquals(2, result.size());
        assertSame(disbursement, result.get(0).getLoanTransaction().orElseThrow());
        assertSame(repayment, result.get(1).getLoanTransaction().orElseThrow());
    }

    @Test
    public void createSortedChangeListHandlesNullTransactions() {
        // given
        LoanCharge percentageDueDateCharge = dueDateCharge(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 2, 1), BigDecimal.TEN);
        LoanCharge flatDueDateCharge = dueDateCharge(LocalDate.of(2024, 1, 2), LocalDate.of(2024, 2, 1), null);

        // when
        List<ChangeOperation> result = invokeCreateSortedChangeList(List.of(), null,
                new LinkedHashSet<>(List.of(flatDueDateCharge, percentageDueDateCharge)));

        // then
        assertEquals(2, result.size());
        assertSame(percentageDueDateCharge, result.get(0).getLoanCharge().orElseThrow());
        assertSame(flatDueDateCharge, result.get(1).getLoanCharge().orElseThrow());
    }

    @SuppressWarnings("unchecked")
    private List<ChangeOperation> invokeFixPercentageDueDateChargesSortOrderBeforeFirstDisbursement(
            final List<ChangeOperation> changeOperations) {
        return ReflectionTestUtils.invokeMethod(underTest, "fixPercentageDueDAteChargesSortOrderBeforeFirstDisbursement", changeOperations);
    }

    @SuppressWarnings("unchecked")
    private List<ChangeOperation> invokeCreateSortedChangeList(final List<?> loanTermVariations,
            final List<LoanTransaction> loanTransactions, final Set<LoanCharge> charges) {
        return ReflectionTestUtils.invokeMethod(underTest, "createSortedChangeList", loanTermVariations, loanTransactions, charges);
    }

    private LoanTransaction transaction(final LocalDate transactionDate, final boolean disbursement) {
        LoanTransaction loanTransaction = mock(LoanTransaction.class);
        lenient().when(loanTransaction.isDisbursement()).thenReturn(disbursement);
        lenient().when(loanTransaction.getTransactionDate()).thenReturn(transactionDate);
        lenient().when(loanTransaction.getSubmittedOnDate()).thenReturn(transactionDate);
        lenient().when(loanTransaction.getCreatedDate())
                .thenReturn(Optional.of(DateUtils.getOffsetDateTimeOfTenantFromLocalDate(transactionDate)));
        lenient().when(loanTransaction.isAccrualActivity()).thenReturn(false);
        return loanTransaction;
    }

    private LoanCharge dueDateCharge(final LocalDate submittedOnDate, final LocalDate dueDate, final BigDecimal percentage) {
        LoanCharge loanCharge = mock(LoanCharge.class);
        lenient().when(loanCharge.isDueDateCharge()).thenReturn(true);
        lenient().when(loanCharge.isInstalmentFee()).thenReturn(false);
        lenient().when(loanCharge.getSubmittedOnDate()).thenReturn(submittedOnDate);
        lenient().when(loanCharge.getDueDate()).thenReturn(dueDate);
        lenient().when(loanCharge.getDueLocalDate()).thenReturn(dueDate);
        lenient().when(loanCharge.getPercentage()).thenReturn(percentage);
        lenient().when(loanCharge.getCreatedDate())
                .thenReturn(Optional.of(DateUtils.getOffsetDateTimeOfTenantFromLocalDate(submittedOnDate)));
        return loanCharge;
    }

    @NonNull
    private LoanCreditAllocationRule createRuleBasedCreditAllocationRule(AllocationType... allocationTypes) {
        return new LoanCreditAllocationRule(null, CreditAllocationTransactionType.CHARGEBACK, Arrays.asList(allocationTypes),
                CreditAllocationStrategy.RULE_BASED);
    }

    @NonNull
    private LoanCreditAllocationRule createPrincipalOnlyCreditAllocationRule() {
        return new LoanCreditAllocationRule(null, CreditAllocationTransactionType.CHARGEBACK, List.of(),
                CreditAllocationStrategy.PRINCIPAL_ONLY);
    }

    private void verifyChargebackComponents(LoanTransaction chargebackTransaction, double expectedPrincipal, double expectedInterest,
            double expectedFee, double expectedPenalty) {
        ArgumentCaptor<Money> principal = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> interest = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> fee = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> penalty = ArgumentCaptor.forClass(Money.class);
        Mockito.verify(chargebackTransaction, times(1)).updateComponents(principal.capture(), interest.capture(), fee.capture(),
                penalty.capture());
        assertEquals(0, principal.getValue().getAmount().compareTo(BigDecimal.valueOf(expectedPrincipal)));
        assertEquals(0, interest.getValue().getAmount().compareTo(BigDecimal.valueOf(expectedInterest)));
        assertEquals(0, fee.getValue().getAmount().compareTo(BigDecimal.valueOf(expectedFee)));
        assertEquals(0, penalty.getValue().getAmount().compareTo(BigDecimal.valueOf(expectedPenalty)));
    }

    private LoanTransaction createRepayment(Loan loan, LoanTransaction toTransaction, double principalPortion, double interestPortion,
            double feePortion, double penaltyPortion) {
        LoanTransaction repayment = mock(LoanTransaction.class);
        lenient().when(repayment.getLoan()).thenReturn(loan);
        lenient().when(repayment.isRepayment()).thenReturn(true);
        lenient().when(repayment.getTypeOf()).thenReturn(REPAYMENT);
        lenient().when(repayment.getPrincipalPortion()).thenReturn(BigDecimal.valueOf(principalPortion));
        lenient().when(repayment.getInterestPortion()).thenReturn(BigDecimal.valueOf(interestPortion));
        lenient().when(repayment.getFeeChargesPortion()).thenReturn(BigDecimal.valueOf(feePortion));
        lenient().when(repayment.getPenaltyChargesPortion()).thenReturn(BigDecimal.valueOf(penaltyPortion));

        LoanTransactionRelation relation = mock(LoanTransactionRelation.class);
        lenient().when(relation.getRelationType()).thenReturn(LoanTransactionRelationTypeEnum.CHARGEBACK);
        lenient().when(relation.getToTransaction()).thenReturn(toTransaction);

        lenient().when(repayment.getLoanTransactionRelations()).thenReturn(Set.of(relation));
        return repayment;
    }

    private LoanTransaction createChargebackTransaction(Loan loan, double transactionAmount) {
        LoanTransaction chargeback = mock(LoanTransaction.class);
        lenient().when(chargeback.isChargeback()).thenReturn(true);
        lenient().when(chargeback.getTypeOf()).thenReturn(LoanTransactionType.CHARGEBACK);
        lenient().when(chargeback.getLoan()).thenReturn(loan);
        lenient().when(chargeback.getAmount()).thenReturn(BigDecimal.valueOf(transactionAmount));
        Money money = Money.of(MONETARY_CURRENCY, BigDecimal.valueOf(transactionAmount));
        lenient().when(chargeback.getAmount(MONETARY_CURRENCY)).thenReturn(money);
        lenient().when(chargeback.getTransactionDate()).thenReturn(LocalDate.of(2023, 1, 1));
        lenient().when(chargeback.getId()).thenReturn(1L);
        return chargeback;
    }

    /**
     * The recalculation can decrease the due amount of an installment to the amount that is already paid. Such an
     * installment is complete on the calculation date. The other installments do not change.
     */
    @Test
    public void testRecalculationMarksInstallmentWithNothingOutstandingAsMet() {
        final MonetaryCurrency currency = MONETARY_CURRENCY;
        final LocalDate disbursementDate = LocalDate.of(2023, 1, 1);
        final LocalDate firstDueDate = LocalDate.of(2023, 2, 1);
        final LocalDate secondDueDate = LocalDate.of(2023, 3, 1);
        final LocalDate thirdDueDate = LocalDate.of(2023, 4, 1);
        final LocalDate earlierPaymentDate = LocalDate.of(2023, 3, 15);
        // Money.of() reads the statically mocked MoneyHelper, so it must not be evaluated inside a when() call
        final Money zeroMoney = Money.zero(currency);
        final Money ten = Money.of(currency, BigDecimal.valueOf(10.00));
        final Money one = Money.of(currency, BigDecimal.valueOf(1.00));

        final Loan loan = mock(Loan.class);
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(Boolean.TRUE);
        final LoanInterestRecalculationDetails interestRecalculationDetails = mock(LoanInterestRecalculationDetails.class);
        when(interestRecalculationDetails.disallowInterestCalculationOnPastDue()).thenReturn(Boolean.FALSE);
        when(loan.getLoanInterestRecalculationDetails()).thenReturn(interestRecalculationDetails);

        // Installment 1: the principal and 1.00 of the 2.00 interest are paid
        final LoanRepaymentScheduleInstallment lowered = new LoanRepaymentScheduleInstallment(loan, 1, disbursementDate, firstDueDate,
                BigDecimal.valueOf(10.00), BigDecimal.valueOf(2.00), BigDecimal.ZERO, BigDecimal.ZERO, false, null, BigDecimal.ZERO);
        lowered.payPrincipalComponent(earlierPaymentDate, ten);
        lowered.payInterestComponent(earlierPaymentDate, one);
        // Installment 2: not paid
        final LoanRepaymentScheduleInstallment unpaid = new LoanRepaymentScheduleInstallment(loan, 2, firstDueDate, secondDueDate,
                BigDecimal.valueOf(10.00), BigDecimal.valueOf(1.00), BigDecimal.ZERO, BigDecimal.ZERO, false, null, BigDecimal.ZERO);
        // Installment 3: complete on an earlier date
        final LoanRepaymentScheduleInstallment alreadyMet = new LoanRepaymentScheduleInstallment(loan, 3, secondDueDate, thirdDueDate,
                BigDecimal.valueOf(10.00), BigDecimal.valueOf(1.00), BigDecimal.ZERO, BigDecimal.ZERO, false, null, BigDecimal.ZERO);
        alreadyMet.payPrincipalComponent(earlierPaymentDate, ten);
        alreadyMet.payInterestComponent(earlierPaymentDate, one);

        Assertions.assertFalse(lowered.isObligationsMet());
        Assertions.assertFalse(unpaid.isObligationsMet());
        assertTrue(alreadyMet.isObligationsMet());

        // The recalculation decreases the interest of installment 1 to the 1.00 that is paid
        final List<RepaymentPeriod> periods = List.of(repaymentPeriod(disbursementDate, firstDueDate, ten, one),
                repaymentPeriod(firstDueDate, secondDueDate, ten, one), repaymentPeriod(secondDueDate, thirdDueDate, ten, one));
        final ProgressiveLoanInterestScheduleModel model = mock(ProgressiveLoanInterestScheduleModel.class);
        when(model.repaymentPeriods()).thenReturn(periods);
        when(emiCalculator.recalculateModelOverdueAmountsTillDate(any(), any(), Mockito.anyBoolean())).thenReturn(true);

        final ProgressiveTransactionCtx ctx = new ProgressiveTransactionCtx(currency, List.of(lowered, unpaid, alreadyMet), Set.of(),
                new MoneyHolder(zeroMoney), mock(ChangedTransactionDetail.class), model, zeroMoney, loan.getActiveLoanTermVariations());

        final LocalDate recalculationDate = LocalDate.of(2023, 5, 1);
        underTest.recalculateInterestForDate(recalculationDate, ctx);

        assertEquals(0, lowered.getTotalOutstanding(currency).getAmount().compareTo(BigDecimal.ZERO));
        assertTrue(lowered.isObligationsMet());
        assertEquals(recalculationDate, lowered.getObligationsMetOnDate());

        assertEquals(0, unpaid.getTotalOutstanding(currency).getAmount().compareTo(BigDecimal.valueOf(11.00)));
        Assertions.assertFalse(unpaid.isObligationsMet());

        assertTrue(alreadyMet.isObligationsMet());
        assertEquals(earlierPaymentDate, alreadyMet.getObligationsMetOnDate());
    }

    private static RepaymentPeriod repaymentPeriod(final LocalDate fromDate, final LocalDate dueDate, final Money duePrincipal,
            final Money dueInterest) {
        final RepaymentPeriod period = mock(RepaymentPeriod.class);
        lenient().when(period.getFromDate()).thenReturn(fromDate);
        lenient().when(period.getDueDate()).thenReturn(dueDate);
        lenient().when(period.getDuePrincipal()).thenReturn(duePrincipal);
        lenient().when(period.getDueInterest()).thenReturn(dueInterest);
        return period;
    }

    @Test
    public void calculateChargebackAllocationMap() {
        Map<AllocationType, Money> result;
        MonetaryCurrency currency = new MonetaryCurrency("usd", 2, null);

        result = underTest.calculateChargebackAllocationMap(allocationMap(50.0, 100.0, 200.0, 12.0, currency), BigDecimal.valueOf(50.0),
                List.of(PRINCIPAL, INTEREST, FEE, PENALTY), currency);
        verify(allocationMap(50.0, 0, 0, 0, currency), result);

        result = underTest.calculateChargebackAllocationMap(allocationMap(40.0, 100.0, 200.0, 12.0, currency), BigDecimal.valueOf(50.0),
                List.of(PRINCIPAL, INTEREST, FEE, PENALTY), currency);
        verify(allocationMap(40.0, 10, 0, 0, currency), result);

        result = underTest.calculateChargebackAllocationMap(allocationMap(40.0, 100.0, 200.0, 12.0, currency), BigDecimal.valueOf(50.0),
                List.of(PRINCIPAL, FEE, PENALTY, INTEREST), currency);
        verify(allocationMap(40.0, 0, 10, 0, currency), result);

        result = underTest.calculateChargebackAllocationMap(allocationMap(40.0, 100.0, 200.0, 12.0, currency), BigDecimal.valueOf(340.0),
                List.of(PRINCIPAL, FEE, PENALTY, INTEREST), currency);
        verify(allocationMap(40.0, 88.0, 200.0, 12.0, currency), result);

        result = underTest.calculateChargebackAllocationMap(allocationMap(40.0, 100.0, 200.0, 12.0, currency), BigDecimal.valueOf(352.0),
                List.of(PRINCIPAL, FEE, PENALTY, INTEREST), currency);
        verify(allocationMap(40.0, 100.0, 200.0, 12.0, currency), result);
    }

    private void verify(Map<AllocationType, Money> expected, Map<AllocationType, Money> actual) {
        Assertions.assertEquals(expected.size(), actual.size());
        expected.forEach((k, v) -> {
            Assertions.assertEquals(0, v.getAmount().compareTo(actual.get(k).getAmount()), "Not matching for " + k);
        });
    }

    private Map<AllocationType, Money> allocationMap(double principal, double interest, double fee, double penalty,
            MonetaryCurrency currency) {
        Map<AllocationType, Money> allocationMap = new HashMap<>();
        allocationMap.put(AllocationType.PRINCIPAL, Money.of(currency, BigDecimal.valueOf(principal)));
        allocationMap.put(AllocationType.INTEREST, Money.of(currency, BigDecimal.valueOf(interest)));
        allocationMap.put(AllocationType.FEE, Money.of(currency, BigDecimal.valueOf(fee)));
        allocationMap.put(AllocationType.PENALTY, Money.of(currency, BigDecimal.valueOf(penalty)));
        return allocationMap;
    }

    @Test
    public void testFindOriginalTransactionShouldFindOriginalInLoansTransactionWhenIdProvided() {
        // given
        LoanTransaction chargebackTransaction = mock(LoanTransaction.class);
        when(chargebackTransaction.getId()).thenReturn(123L);
        Loan loan = mock(Loan.class);
        when(chargebackTransaction.getLoan()).thenReturn(loan);
        LoanTransaction repayment1 = mock(LoanTransaction.class);
        LoanTransaction repayment2 = mock(LoanTransaction.class);
        when(loan.getLoanTransactions()).thenReturn(List.of(chargebackTransaction, repayment1, repayment2));

        LoanTransactionRelation relation = mock(LoanTransactionRelation.class);
        when(relation.getToTransaction()).thenReturn(chargebackTransaction);
        when(relation.getRelationType()).thenReturn(LoanTransactionRelationTypeEnum.CHARGEBACK);
        when(repayment2.getLoanTransactionRelations()).thenReturn(Set.of(relation));
        TransactionCtx ctx = mock(TransactionCtx.class);

        // when
        LoanTransaction originalTransaction = underTest.findChargebackOriginalTransaction(chargebackTransaction, ctx);

        // then
        Assertions.assertEquals(originalTransaction, repayment2);
    }

    @Test
    public void testFindOriginalTransactionThrowsRuntimeExceptionWhenIdProvidedAndRelationsAreMissing() {
        // given
        LoanTransaction chargebackTransaction = mock(LoanTransaction.class);
        when(chargebackTransaction.getId()).thenReturn(123L);
        Loan loan = mock(Loan.class);
        when(chargebackTransaction.getLoan()).thenReturn(loan);
        LoanTransaction repayment1 = mock(LoanTransaction.class);
        LoanTransaction repayment2 = mock(LoanTransaction.class);
        when(loan.getLoanTransactions()).thenReturn(List.of(chargebackTransaction, repayment1, repayment2));

        when(repayment2.getLoanTransactionRelations()).thenReturn(Set.of());

        TransactionCtx ctx = mock(TransactionCtx.class);

        // when + then
        RuntimeException runtimeException = Assertions.assertThrows(RuntimeException.class,
                () -> underTest.findChargebackOriginalTransaction(chargebackTransaction, ctx));
        Assertions.assertEquals("Chargeback transaction must have an original transaction", runtimeException.getMessage());
    }

    @Test
    public void testFindOriginalTransactionShouldFindOriginalInLoansTransactionFromTransactionCtxWhenIdIsNotProvided() {
        // given
        LoanTransaction chargebackReplayed = mock(LoanTransaction.class);
        when(chargebackReplayed.getId()).thenReturn(null);
        LoanTransaction repayment1 = mock(LoanTransaction.class);
        LoanTransaction repayment2 = mock(LoanTransaction.class);

        LoanTransaction originalChargeback = mock(LoanTransaction.class);
        when(originalChargeback.getId()).thenReturn(123L);
        LoanTransactionRelation relation = mock(LoanTransactionRelation.class);
        when(relation.getToTransaction()).thenReturn(originalChargeback);
        when(relation.getRelationType()).thenReturn(LoanTransactionRelationTypeEnum.CHARGEBACK);
        when(repayment2.getLoanTransactionRelations()).thenReturn(Set.of(relation));

        Loan loan = mock(Loan.class);
        when(chargebackReplayed.getLoan()).thenReturn(loan);
        when(loan.getLoanTransactions()).thenReturn(List.of(repayment1, repayment2));
        TransactionChangeData transactionChange = new TransactionChangeData(originalChargeback, chargebackReplayed);
        ChangedTransactionDetail changedTransactionDetail = mock(ChangedTransactionDetail.class);
        when(changedTransactionDetail.getTransactionChanges()).thenReturn(List.of(transactionChange));
        TransactionCtx ctx = mock(TransactionCtx.class);
        when(ctx.getChangedTransactionDetail()).thenReturn(changedTransactionDetail);

        // when
        LoanTransaction originalTransaction = underTest.findChargebackOriginalTransaction(chargebackReplayed, ctx);

        // then
        Assertions.assertEquals(originalTransaction, repayment2);
    }

    @Test
    public void testFindOriginalTransactionShouldFindOriginalInLoansTransactionFromTransactionCtxWhenIdIsNotProvidedFallbackToPersistedTransactions() {
        // given
        LoanTransaction chargebackReplayed = mock(LoanTransaction.class);
        when(chargebackReplayed.getId()).thenReturn(null);
        LoanTransaction repayment1 = mock(LoanTransaction.class);
        LoanTransaction repayment2 = mock(LoanTransaction.class);
        Loan loan = mock(Loan.class);
        when(chargebackReplayed.getLoan()).thenReturn(loan);
        when(loan.getLoanTransactions()).thenReturn(List.of(repayment1, repayment2));

        LoanTransaction originalChargeback = mock(LoanTransaction.class);
        when(originalChargeback.getId()).thenReturn(123L);
        LoanTransactionRelation relation = mock(LoanTransactionRelation.class);
        when(relation.getToTransaction()).thenReturn(originalChargeback);
        when(relation.getRelationType()).thenReturn(LoanTransactionRelationTypeEnum.CHARGEBACK);
        when(repayment2.getLoanTransactionRelations()).thenReturn(Set.of(relation));

        TransactionCtx ctx = mock(TransactionCtx.class);
        ChangedTransactionDetail changedTransactionDetail = mock(ChangedTransactionDetail.class);
        when(ctx.getChangedTransactionDetail()).thenReturn(changedTransactionDetail);
        when(changedTransactionDetail.getTransactionChanges())
                .thenReturn(List.of(new TransactionChangeData(originalChargeback, chargebackReplayed)));

        // when
        LoanTransaction originalTransaction = underTest.findChargebackOriginalTransaction(chargebackReplayed, ctx);

        // then
        Assertions.assertEquals(originalTransaction, repayment2);
    }

    @Test
    public void handleFeeRefundRecalculatesAReplayCopyFromTheRelationOfTheOriginal() {
        final Loan loan = feeRefundLoan();
        final LoanTransaction feeRefund = feeRefund(loan, 5L, "10", refund(loan, "600", JAN_15));
        final LoanTransaction copy = LoanTransaction.copyTransactionProperties(feeRefund);
        final ProgressiveTransactionCtx ctx = feeRefundCtx();
        ctx.getChangedTransactionDetail().addTransactionChange(new TransactionChangeData(feeRefund, copy));

        underTest.processLatestTransaction(copy, ctx);

        Assertions.assertEquals(0, new BigDecimal("15").compareTo(copy.getAmount()));
        Assertions.assertEquals(0, BigDecimal.TEN.compareTo(feeRefund.getAmount()));
    }

    @Test
    public void handleFeeRefundRecalculatesANewFeeRefundInPlace() {
        final Loan loan = feeRefundLoan();
        final LoanTransaction feeRefund = feeRefund(loan, null, "10", refund(loan, "600", JAN_15));

        underTest.processLatestTransaction(feeRefund, feeRefundCtx());

        Assertions.assertEquals(0, new BigDecimal("15").compareTo(feeRefund.getAmount()));
    }

    @Test
    public void handleFeeRefundIsCappedByTheEarlierRefunds() {
        final Loan loan = feeRefundLoan();
        // counts although its Fee refund is missing: it is created on the next replay
        refund(loan, "600", LocalDate.of(2026, 1, 10));
        refund(loan, "800", LocalDate.of(2026, 1, 12)).reverse();
        refund(loan, "800", LocalDate.of(2026, 1, 20));
        final LoanTransaction feeRefund = feeRefund(loan, null, "25", refund(loan, "1000", JAN_15));

        underTest.processLatestTransaction(feeRefund, feeRefundCtx());

        Assertions.assertEquals(0, BigDecimal.TEN.compareTo(feeRefund.getAmount()));
    }

    @Test
    public void handleFeeRefundDoesNotCountLaterFeeRefundsAlreadyReplayed() {
        // accelerated maturity replay: a Fee refund is replayed again after the later ones were processed
        final Loan loan = feeRefundLoan();
        final LoanTransaction laterFeeRefund = feeRefund(loan, 6L, "20", refund(loan, "800", LocalDate.of(2026, 1, 20)));
        loan.getLoanTransactions().add(laterFeeRefund);
        final LoanTransaction feeRefund = feeRefund(loan, 5L, "5", refund(loan, "200", JAN_15));
        loan.getLoanTransactions().add(feeRefund);
        final LoanTransaction copy = LoanTransaction.copyTransactionProperties(feeRefund);
        final ProgressiveTransactionCtx ctx = feeRefundCtx();
        ctx.getChangedTransactionDetail().addTransactionChange(new TransactionChangeData(feeRefund, copy));
        ctx.getAlreadyProcessedTransactions().add(laterFeeRefund);
        ctx.getAlreadyProcessedTransactions().add(feeRefund);

        underTest.processLatestTransaction(copy, ctx);

        Assertions.assertTrue(copy.isNotReversed());
        Assertions.assertEquals(0, new BigDecimal("5").compareTo(copy.getAmount()));
    }

    @Test
    public void handleFeeRefundReversesWithoutAllocationWhenNothingIsLeftToRefund() {
        final Loan loan = feeRefundLoan();
        refund(loan, "1000", LocalDate.of(2026, 1, 10));
        final LoanTransaction feeRefund = feeRefund(loan, null, "10", refund(loan, "400", JAN_15));

        underTest.processLatestTransaction(feeRefund, feeRefundCtx());

        Assertions.assertTrue(feeRefund.isReversed());
        Mockito.verify(loan, never()).getPaymentAllocationRules();
    }

    @Test
    public void handleFeeRefundKeepsTheAmountWithoutARelatedRefund() {
        final LoanTransaction simulated = LoanTransaction.feeRefund(feeRefundLoan(), BigDecimal.TEN, JAN_15, null);

        underTest.processLatestTransaction(simulated, feeRefundCtx());

        Assertions.assertEquals(0, BigDecimal.TEN.compareTo(simulated.getAmount()));
    }

    @Test
    public void handleFeeRefundKeepsTheAmountOfTheLatestTransactionWithoutProgressiveContext() {
        final Loan loan = feeRefundLoan();
        final LoanTransaction feeRefund = feeRefund(loan, null, "10", refund(loan, "600", JAN_15));

        underTest.processLatestTransaction(feeRefund, new TransactionCtx(MONETARY_CURRENCY, List.of(), Set.of(),
                new MoneyHolder(Money.zero(MONETARY_CURRENCY)), null, List.of()));

        Assertions.assertEquals(0, BigDecimal.TEN.compareTo(feeRefund.getAmount()));
    }

    @Test
    public void accelerateMaturityReplayAddsTransactionOnlyOnTheCurrentInstallment() {
        final LoanRepaymentScheduleInstallment current = accelerateInstallment(1, JAN_15.minusDays(14), JAN_15.plusDays(16));
        final LoanRepaymentScheduleInstallment future = accelerateInstallment(2, JAN_15.plusDays(16), JAN_15.plusDays(46));
        final LoanTransaction spilling = accelerateTransaction(JAN_15.minusDays(5), current, future);
        final LoanTransaction currentOnly = accelerateTransaction(JAN_15.minusDays(4), current);

        final List<LoanTransaction> replayed = new ArrayList<>(List.of(spilling));
        final List<LoanRepaymentScheduleInstallment> reset = selectForAccelerateMaturity(current, List.of(current, future), replayed,
                spilling, currentOnly);

        Assertions.assertEquals(List.of(current), reset);
        Assertions.assertEquals(List.of(spilling, currentOnly), replayed);
    }

    @Test
    public void accelerateMaturityReplayResetsEveryInstallmentOfAnAddedTransaction() {
        final LoanRepaymentScheduleInstallment past = accelerateInstallment(1, JAN_15.minusDays(44), JAN_15.minusDays(14));
        final LoanRepaymentScheduleInstallment current = accelerateInstallment(2, JAN_15.minusDays(14), JAN_15.plusDays(16));
        final LoanRepaymentScheduleInstallment future = accelerateInstallment(3, JAN_15.plusDays(16), JAN_15.plusDays(46));
        final LoanTransaction spilling = accelerateTransaction(JAN_15.minusDays(2), current, future);
        final LoanTransaction pastAndCurrent = accelerateTransaction(JAN_15.minusDays(10), past, current);
        final LoanTransaction pastOnly = accelerateTransaction(JAN_15.minusDays(20), past);

        final List<LoanTransaction> replayed = new ArrayList<>(List.of(spilling));
        final List<LoanRepaymentScheduleInstallment> reset = selectForAccelerateMaturity(current, List.of(past, current, future), replayed,
                spilling, pastAndCurrent, pastOnly);

        Assertions.assertEquals(List.of(past, current), reset);
        Assertions.assertEquals(Set.of(spilling, pastAndCurrent, pastOnly), Set.copyOf(replayed));
    }

    @Test
    public void accelerateMaturityReplayDoesNotAddChargeback() {
        final LoanRepaymentScheduleInstallment current = accelerateInstallment(1, JAN_15.minusDays(14), JAN_15.plusDays(16));
        final LoanRepaymentScheduleInstallment future = accelerateInstallment(2, JAN_15.plusDays(16), JAN_15.plusDays(46));
        final LoanTransaction spilling = accelerateTransaction(JAN_15.minusDays(5), current, future);
        final LoanTransaction chargeback = accelerateTransaction(JAN_15.minusDays(4), current);
        Mockito.lenient().when(chargeback.isChargeback()).thenReturn(true);

        final List<LoanTransaction> replayed = new ArrayList<>(List.of(spilling));
        selectForAccelerateMaturity(current, List.of(current, future), replayed, spilling, chargeback);

        Assertions.assertEquals(List.of(spilling), replayed);
    }

    @Test
    public void accelerateMaturityWithoutFutureAllocationReplaysNothing() {
        final LoanRepaymentScheduleInstallment current = accelerateInstallment(1, JAN_15.minusDays(14), JAN_15.plusDays(16));
        final LoanTransaction currentOnly = accelerateTransaction(JAN_15.minusDays(4), current);

        final List<LoanTransaction> replayed = new ArrayList<>();
        final List<LoanRepaymentScheduleInstallment> reset = selectForAccelerateMaturity(current, List.of(current), replayed, currentOnly);

        Assertions.assertTrue(reset.isEmpty());
        Assertions.assertTrue(replayed.isEmpty());
    }

    @Test
    public void accelerateMaturityResetKeepsChargeWaiversAndCredits() {
        final LoanRepaymentScheduleInstallment installment = accelerateInstallment(1, JAN_15.minusDays(14), JAN_15.plusDays(16));
        installment.setFeeChargesWaived(BigDecimal.TEN);
        installment.setPenaltyChargesWaived(BigDecimal.ONE);
        installment.setPrincipalCompleted(BigDecimal.TEN);
        final BigDecimal credited = BigDecimal.valueOf(50);
        installment.setPrincipal(installment.getPrincipal().add(credited));
        installment.setCreditedPrincipal(credited);
        final BigDecimal principal = installment.getPrincipal();

        installment.resetPaidComponents();

        Assertions.assertEquals(0, BigDecimal.TEN.compareTo(installment.getFeeChargesWaived(MONETARY_CURRENCY).getAmount()));
        Assertions.assertEquals(0, BigDecimal.ONE.compareTo(installment.getPenaltyChargesWaived(MONETARY_CURRENCY).getAmount()));
        Assertions.assertTrue(installment.getPrincipalCompleted(MONETARY_CURRENCY).isZero());
        // A chargeback is not replayed, so its credit stays on the installment
        Assertions.assertEquals(0, principal.compareTo(installment.getPrincipal()));
        Assertions.assertEquals(0, credited.compareTo(installment.getCreditedPrincipal()));
    }

    @Test
    public void accelerateMaturityUndoesOnlyPositiveChargePayments() {
        final LoanTransaction transaction = mock(LoanTransaction.class);
        final LoanCharge charge = mock(LoanCharge.class);
        final LoanChargePaidBy paid = mock(LoanChargePaidBy.class);
        final LoanChargePaidBy undone = mock(LoanChargePaidBy.class);
        when(paid.getAmount()).thenReturn(BigDecimal.TEN);
        when(paid.getLoanCharge()).thenReturn(charge);
        when(paid.getInstallmentNumber()).thenReturn(2);
        when(undone.getAmount()).thenReturn(BigDecimal.TEN.negate());
        when(transaction.getLoanChargesPaid()).thenReturn(new LinkedHashSet<>(List.of(paid, undone)));

        ReflectionTestUtils.invokeMethod(underTest, "undoChargePayments", transaction, MONETARY_CURRENCY);

        Mockito.verify(charge, Mockito.times(1)).undoPaidOrPartiallyAmountBy(
                Mockito.argThat(amount -> BigDecimal.TEN.compareTo(amount.getAmount()) == 0), Mockito.eq(2), Mockito.any());
    }

    @Test
    public void accelerateMaturityKeepsDownPaymentFeePaidWhenFeeRefundIsReplayed() {
        final LoanCharge downPaymentFee = mock(LoanCharge.class);
        when(downPaymentFee.isAmortized()).thenReturn(true);
        when(downPaymentFee.isDueAtDownPayment()).thenReturn(true);
        final LoanCharge laterFee = mock(LoanCharge.class);
        final LoanTransaction feeRefund = mock(LoanTransaction.class);
        when(feeRefund.isFeeRefund()).thenReturn(true);
        final LoanChargePaidBy deferredShare = new LoanChargePaidBy(feeRefund, downPaymentFee, BigDecimal.valueOf(2), null);
        final LoanChargePaidBy paidLaterFee = new LoanChargePaidBy(feeRefund, laterFee, BigDecimal.ONE, 3);
        when(feeRefund.getLoanChargesPaid()).thenReturn(new LinkedHashSet<>(List.of(deferredShare, paidLaterFee)));

        ReflectionTestUtils.invokeMethod(underTest, "undoChargePayments", feeRefund, MONETARY_CURRENCY);

        Mockito.verify(downPaymentFee, Mockito.never()).undoPaidOrPartiallyAmountBy(Mockito.any(), Mockito.any(), Mockito.any());
        Mockito.verify(laterFee, Mockito.times(1)).undoPaidOrPartiallyAmountBy(
                Mockito.argThat(amount -> BigDecimal.ONE.compareTo(amount.getAmount()) == 0), Mockito.eq(3), Mockito.any());
    }

    // Identity on purpose: picks the mapping that is not the very one on the past installment
    @SuppressWarnings("ReferenceEquality")
    @Test
    public void accelerateMaturityWithClosedCurrentMovesMappingToCurrentInstallment() {
        final LoanRepaymentScheduleInstallment past = accelerateInstallment(1, JAN_15.minusDays(44), JAN_15.minusDays(14));
        final LoanRepaymentScheduleInstallment current = accelerateInstallment(2, JAN_15.minusDays(14), JAN_15);
        final LoanRepaymentScheduleInstallment removed = accelerateInstallment(3, JAN_15.plusDays(16), JAN_15.plusDays(46));
        final LoanTransaction transaction = mock(LoanTransaction.class);
        final LoanTransactionToRepaymentScheduleMapping onPast = mapping(transaction, past, 40L);
        final LoanTransactionToRepaymentScheduleMapping onRemoved = mapping(transaction, removed, 60L);
        final Set<LoanTransactionToRepaymentScheduleMapping> mappings = new LinkedHashSet<>(List.of(onPast, onRemoved));
        when(transaction.getLoanTransactionToRepaymentScheduleMappings()).thenReturn(mappings);

        ReflectionTestUtils.invokeMethod(underTest, "moveMappingsToCurrentInstallment", List.of(transaction), List.of(removed), current,
                MONETARY_CURRENCY);

        Assertions.assertEquals(2, mappings.size());
        Assertions.assertTrue(mappings.contains(onPast));
        Assertions.assertFalse(mappings.contains(onRemoved));
        Assertions.assertSame(removed, onRemoved.getInstallment());
        final LoanTransactionToRepaymentScheduleMapping onCurrent = mappings.stream().filter(mapping -> mapping != onPast).findFirst()
                .orElseThrow();
        Assertions.assertSame(current, onCurrent.getInstallment());
        Assertions.assertSame(transaction, onCurrent.getLoanTransaction());
        Assertions.assertEquals(0, BigDecimal.valueOf(60L).compareTo(onCurrent.getAmount()));
    }

    @Test
    public void accelerateMaturityWithClosedCurrentAddsMappingToExistingCurrentMapping() {
        final LoanRepaymentScheduleInstallment current = accelerateInstallment(2, JAN_15.minusDays(14), JAN_15);
        final LoanRepaymentScheduleInstallment removed = accelerateInstallment(3, JAN_15.plusDays(16), JAN_15.plusDays(46));
        final LoanTransaction transaction = mock(LoanTransaction.class);
        final LoanTransactionToRepaymentScheduleMapping onCurrent = mapping(transaction, current, 145L);
        final LoanTransactionToRepaymentScheduleMapping onRemoved = mapping(transaction, removed, 255L);
        final Set<LoanTransactionToRepaymentScheduleMapping> mappings = new LinkedHashSet<>(List.of(onCurrent, onRemoved));
        when(transaction.getLoanTransactionToRepaymentScheduleMappings()).thenReturn(mappings);

        ReflectionTestUtils.invokeMethod(underTest, "moveMappingsToCurrentInstallment", List.of(transaction), List.of(removed), current,
                MONETARY_CURRENCY);

        Assertions.assertEquals(Set.of(onCurrent), mappings);
        Assertions.assertEquals(0, BigDecimal.valueOf(400L).compareTo(onCurrent.getAmount()));
        Assertions.assertEquals(0, BigDecimal.valueOf(400L).compareTo(onCurrent.getPrincipalPortion()));
    }

    @Test
    public void accelerateMaturityWithClosedCurrentKeepsPaidAmountsOfRemovedPeriods() {
        final RepaymentPeriod removedPeriod = acceleratePeriod(JAN_15.plusDays(16));
        final Money paidPrincipal = Money.of(MONETARY_CURRENCY, BigDecimal.valueOf(255L));
        final Money paidInterest = Money.of(MONETARY_CURRENCY, BigDecimal.ONE);
        when(removedPeriod.getPaidPrincipal()).thenReturn(paidPrincipal);
        when(removedPeriod.getPaidInterest()).thenReturn(paidInterest);
        final RepaymentPeriod currentPeriod = updatePeriodsAfterAccelerateMaturity(removedPeriod, true);

        Mockito.verify(currentPeriod)
                .addPaidPrincipalAmount(Mockito.argThat(amount -> BigDecimal.valueOf(255L).compareTo(amount.getAmount()) == 0));
        Mockito.verify(currentPeriod).addPaidInterestAmount(Mockito.argThat(amount -> BigDecimal.ONE.compareTo(amount.getAmount()) == 0));
    }

    @Test
    public void accelerateMaturityWithOpenCurrentDoesNotMovePaidAmountsOfRemovedPeriods() {
        final RepaymentPeriod currentPeriod = updatePeriodsAfterAccelerateMaturity(acceleratePeriod(JAN_15.plusDays(16)), false);

        Mockito.verify(currentPeriod, never()).addPaidPrincipalAmount(any());
        Mockito.verify(currentPeriod, never()).addPaidInterestAmount(any());
    }

    // Runs the model part of accelerate maturity on JAN_15 with a current period and one removed period
    private RepaymentPeriod updatePeriodsAfterAccelerateMaturity(final RepaymentPeriod removedPeriod, final boolean currentClosed) {
        final RepaymentPeriod currentPeriod = acceleratePeriod(JAN_15.minusDays(14));
        final ProgressiveLoanInterestScheduleModel model = mock(ProgressiveLoanInterestScheduleModel.class);
        when(model.repaymentPeriods()).thenReturn(new ArrayList<>(List.of(currentPeriod, removedPeriod)));
        final Money zero = Money.zero(MONETARY_CURRENCY);
        when(emiCalculator.getPeriodInterestTillDate(any(), any(), any(), any(), Mockito.anyBoolean(), Mockito.anyBoolean()))
                .thenReturn(zero);
        final ProgressiveTransactionCtx ctx = new ProgressiveTransactionCtx(MONETARY_CURRENCY, List.of(), Set.of(),
                new MoneyHolder(Money.zero(MONETARY_CURRENCY)), new ChangedTransactionDetail(), model, List.of());

        ReflectionTestUtils.invokeMethod(underTest, "updateRepaymentPeriodsAfterAccelerateMaturityDate", ctx, JAN_15, List.of(), List.of(),
                currentClosed);
        return currentPeriod;
    }

    private static RepaymentPeriod acceleratePeriod(final LocalDate fromDate) {
        final RepaymentPeriod period = mock(RepaymentPeriod.class);
        final Money zero = Money.zero(MONETARY_CURRENCY);
        Mockito.lenient().when(period.getFromDate()).thenReturn(fromDate);
        Mockito.lenient().when(period.getDuePrincipal()).thenReturn(zero);
        Mockito.lenient().when(period.getInterestPeriods()).thenReturn(new ArrayList<>());
        return period;
    }

    private static LoanTransactionToRepaymentScheduleMapping mapping(final LoanTransaction transaction,
            final LoanRepaymentScheduleInstallment installment, final long principal) {
        return LoanTransactionToRepaymentScheduleMapping.createFrom(transaction, installment,
                Money.of(MONETARY_CURRENCY, BigDecimal.valueOf(principal)), Money.zero(MONETARY_CURRENCY), Money.zero(MONETARY_CURRENCY),
                Money.zero(MONETARY_CURRENCY));
    }

    private List<LoanRepaymentScheduleInstallment> selectForAccelerateMaturity(final LoanRepaymentScheduleInstallment current,
            final List<LoanRepaymentScheduleInstallment> installments, final List<LoanTransaction> replayed,
            final LoanTransaction... loanTransactions) {
        final Loan loan = mock(Loan.class);
        Mockito.lenient().when(loan.getLoanTransactions()).thenReturn(new ArrayList<>(List.of(loanTransactions)));
        final LoanTransaction chargeOff = mock(LoanTransaction.class);
        Mockito.lenient().when(chargeOff.getLoan()).thenReturn(loan);
        Mockito.lenient().when(chargeOff.getTransactionDate()).thenReturn(JAN_15);
        final TransactionCtx ctx = new TransactionCtx(MONETARY_CURRENCY, installments, Set.of(),
                new MoneyHolder(Money.zero(MONETARY_CURRENCY)), new ChangedTransactionDetail(), List.of());
        return ReflectionTestUtils.invokeMethod(underTest, "addTransactionsOfInstallmentsToReset", chargeOff, ctx, current, replayed);
    }

    private static LoanRepaymentScheduleInstallment accelerateInstallment(final int number, final LocalDate fromDate,
            final LocalDate dueDate) {
        return new LoanRepaymentScheduleInstallment(mock(Loan.class), number, fromDate, dueDate, BigDecimal.valueOf(100L), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, false, null, BigDecimal.ZERO);
    }

    private static LoanTransaction accelerateTransaction(final LocalDate date, final LoanRepaymentScheduleInstallment... allocatedTo) {
        final LoanTransaction transaction = mock(LoanTransaction.class);
        final Set<LoanTransactionToRepaymentScheduleMapping> mappings = new LinkedHashSet<>();
        for (final LoanRepaymentScheduleInstallment installment : allocatedTo) {
            final LoanTransactionToRepaymentScheduleMapping mapping = mock(LoanTransactionToRepaymentScheduleMapping.class);
            Mockito.lenient().when(mapping.getInstallment()).thenReturn(installment);
            mappings.add(mapping);
        }
        Mockito.lenient().when(transaction.getTransactionDate()).thenReturn(date);
        Mockito.lenient().when(transaction.getLoanTransactionToRepaymentScheduleMappings()).thenReturn(mappings);
        return transaction;
    }

    private static ProgressiveTransactionCtx feeRefundCtx() {
        return new ProgressiveTransactionCtx(MONETARY_CURRENCY, List.of(), Set.of(), new MoneyHolder(Money.zero(MONETARY_CURRENCY)),
                new ChangedTransactionDetail(), null, List.of());
    }

    // 1000 disbursed with a fee of 25, Fee refund on Merchant issued refund; refunds are added to its transactions
    private static Loan feeRefundLoan() {
        final Loan loan = mock(Loan.class);
        final LoanTransaction disbursement = mock(LoanTransaction.class);
        lenient().when(disbursement.isNotReversed()).thenReturn(true);
        lenient().when(disbursement.isDisbursement()).thenReturn(true);
        lenient().when(disbursement.getTypeOf()).thenReturn(LoanTransactionType.DISBURSEMENT);
        lenient().when(disbursement.getTransactionDate()).thenReturn(LocalDate.of(2026, 1, 1));
        lenient().when(disbursement.getAmount()).thenReturn(BigDecimal.valueOf(1000));
        final LoanCharge fee = mock(LoanCharge.class);
        lenient().when(fee.isActive()).thenReturn(true);
        lenient().when(fee.isDueAtDownPayment()).thenReturn(true);
        lenient().when(fee.getDueLocalDate()).thenReturn(LocalDate.of(2026, 1, 1));
        lenient().when(fee.amount()).thenReturn(BigDecimal.valueOf(25));
        lenient().when(loan.getLoanTransactions()).thenReturn(new ArrayList<>(List.of(disbursement)));
        lenient().when(loan.getLoanCharges()).thenReturn(Set.of(fee));
        lenient().when(loan.getCurrency()).thenReturn(MONETARY_CURRENCY);
        lenient().when(loan.getSupportedFeeRefundTransactionTypes()).thenReturn(List.of(LoanTransactionType.MERCHANT_ISSUED_REFUND));
        final LoanPaymentAllocationRule allocationRule = mock(LoanPaymentAllocationRule.class);
        lenient().when(allocationRule.getTransactionType()).thenReturn(PaymentAllocationTransactionType.DEFAULT);
        lenient().when(loan.getPaymentAllocationRules()).thenReturn(List.of(allocationRule));
        final LoanProductRelatedDetail productDetail = mock(LoanProductRelatedDetail.class);
        lenient().when(productDetail.getLoanScheduleProcessingType()).thenReturn(LoanScheduleProcessingType.HORIZONTAL);
        lenient().when(loan.getLoanProductRelatedDetail()).thenReturn(productDetail);
        return loan;
    }

    // Merchant issued refund of the loan
    private static LoanTransaction refund(final Loan loan, final String amount, final LocalDate date) {
        final LoanTransaction refund = LoanTransaction.refund(loan, LoanTransactionType.MERCHANT_ISSUED_REFUND, new BigDecimal(amount),
                null, date, null);
        loan.getLoanTransactions().add(refund);
        return refund;
    }

    // Fee refund on the date of its refund
    private static LoanTransaction feeRefund(final Loan loan, final Long id, final String amount, final LoanTransaction refund) {
        final LoanTransaction feeRefund = LoanTransaction.feeRefund(loan, new BigDecimal(amount), refund.getTransactionDate(), null);
        ReflectionTestUtils.setField(feeRefund, "id", id);
        feeRefund.getLoanTransactionRelations()
                .add(LoanTransactionRelation.linkToTransaction(feeRefund, refund, LoanTransactionRelationTypeEnum.RELATED));
        return feeRefund;
    }

    @Test
    public void useOldTransactionIfApplicableKeepsOriginalWaiveChargesWhenSameDayTransactionWasReplaced() {
        // given
        final LoanTransaction replacedRepayment = mock(LoanTransaction.class);
        when(replacedRepayment.getId()).thenReturn(1L);
        final LoanTransaction replayedRepayment = mock(LoanTransaction.class);

        final LoanTransaction originalWaive = mock(LoanTransaction.class);
        when(originalWaive.getId()).thenReturn(2L);
        when(originalWaive.getTypeOf()).thenReturn(LoanTransactionType.WAIVE_CHARGES);
        final LoanTransaction replayedWaive = mock(LoanTransaction.class);

        final ChangedTransactionDetail changedTransactionDetail = new ChangedTransactionDetail();
        changedTransactionDetail.addTransactionChange(new TransactionChangeData(replacedRepayment, replayedRepayment));
        changedTransactionDetail.addTransactionChange(new TransactionChangeData(originalWaive, replayedWaive));
        final TransactionCtx ctx = mock(TransactionCtx.class);
        when(ctx.getCurrency()).thenReturn(MONETARY_CURRENCY);
        when(ctx.getChangedTransactionDetail()).thenReturn(changedTransactionDetail);

        // when
        final LoanTransaction result = AdvancedPaymentScheduleTransactionProcessor.useOldTransactionIfApplicable(originalWaive,
                replayedWaive, ctx);

        // then
        Assertions.assertSame(originalWaive, result);
        Assertions.assertEquals(1, changedTransactionDetail.getTransactionChanges().size());
        Assertions.assertSame(replayedRepayment, changedTransactionDetail.getTransactionChanges().get(0).getNewTransaction());
        Mockito.verify(originalWaive, never()).updateLoanChargePaidMappings(any());
    }

    @Test
    public void useOldTransactionIfApplicableReplacesRepaymentWhenSameDayTransactionWasReplaced() {
        // given
        final LoanTransaction replacedRepayment = mock(LoanTransaction.class);
        when(replacedRepayment.getId()).thenReturn(1L);
        final LoanTransaction replayedRepayment = mock(LoanTransaction.class);
        when(replayedRepayment.getTransactionDate()).thenReturn(transactionDate);

        final LoanTransaction originalRepayment = mock(LoanTransaction.class);
        when(originalRepayment.getId()).thenReturn(2L);
        when(originalRepayment.getTypeOf()).thenReturn(LoanTransactionType.REPAYMENT);
        when(originalRepayment.getTransactionDate()).thenReturn(transactionDate);
        final Money amount = Money.of(MONETARY_CURRENCY, BigDecimal.TEN);
        when(originalRepayment.getAmount(MONETARY_CURRENCY)).thenReturn(amount);
        final LoanTransaction replayedOriginalRepayment = mock(LoanTransaction.class);
        when(replayedOriginalRepayment.getAmount(MONETARY_CURRENCY)).thenReturn(amount);
        final Money zero = Money.zero(MONETARY_CURRENCY);
        for (LoanTransaction transaction : List.of(originalRepayment, replayedOriginalRepayment)) {
            when(transaction.getPrincipalPortion(MONETARY_CURRENCY)).thenReturn(zero);
            when(transaction.getInterestPortion(MONETARY_CURRENCY)).thenReturn(zero);
            when(transaction.getFeeChargesPortion(MONETARY_CURRENCY)).thenReturn(zero);
            when(transaction.getPenaltyChargesPortion(MONETARY_CURRENCY)).thenReturn(zero);
            when(transaction.getOverPaymentPortion(MONETARY_CURRENCY)).thenReturn(zero);
        }

        final ChangedTransactionDetail changedTransactionDetail = new ChangedTransactionDetail();
        changedTransactionDetail.addTransactionChange(new TransactionChangeData(replacedRepayment, replayedRepayment));
        changedTransactionDetail.addTransactionChange(new TransactionChangeData(originalRepayment, replayedOriginalRepayment));
        final TransactionCtx ctx = mock(TransactionCtx.class);
        when(ctx.getCurrency()).thenReturn(MONETARY_CURRENCY);
        when(ctx.getChangedTransactionDetail()).thenReturn(changedTransactionDetail);

        // when
        final LoanTransaction result = AdvancedPaymentScheduleTransactionProcessor.useOldTransactionIfApplicable(originalRepayment,
                replayedOriginalRepayment, ctx);

        // then
        Assertions.assertNull(result);
        Assertions.assertEquals(2, changedTransactionDetail.getTransactionChanges().size());
    }

    @Test
    public void handleZeroInterestChargeOffSkipsAdditionalInstallmentStraddlingChargeOffDate() {
        // given
        final LocalDate chargeOffDate = LocalDate.of(2024, 2, 10);
        final LocalDate additionalFromDate = LocalDate.of(2024, 2, 1);
        final LocalDate additionalDueDate = LocalDate.of(2024, 2, 15);

        final Loan loan = mock(Loan.class);
        final LoanProductRelatedDetail loanProductRelatedDetail = mock(LoanProductRelatedDetail.class);
        when(loan.getLoanProductRelatedDetail()).thenReturn(loanProductRelatedDetail);
        when(loanProductRelatedDetail.getChargeOffBehaviour()).thenReturn(LoanChargeOffBehaviour.ZERO_INTEREST);
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(true);
        when(loan.isNpa()).thenReturn(true);
        when(loan.getCurrency()).thenReturn(MONETARY_CURRENCY);
        // Money.of() reads the statically mocked MoneyHelper, so it must not be evaluated inside a when() call
        final Money loanPrincipal = Money.of(MONETARY_CURRENCY, BigDecimal.valueOf(1000.00));
        when(loan.getPrincipal()).thenReturn(loanPrincipal);

        final LoanRepaymentScheduleInstallment additionalInstallment = new LoanRepaymentScheduleInstallment(loan, 3, additionalFromDate,
                additionalDueDate, BigDecimal.valueOf(50.00), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, true, false, false);
        final List<LoanRepaymentScheduleInstallment> installments = List.of(additionalInstallment);

        final LoanTransaction chargeOffTransaction = mock(LoanTransaction.class);
        when(chargeOffTransaction.getTypeOf()).thenReturn(LoanTransactionType.CHARGE_OFF);
        when(chargeOffTransaction.getLoan()).thenReturn(loan);
        when(chargeOffTransaction.getTransactionDate()).thenReturn(chargeOffDate);
        lenient().when(chargeOffTransaction.isRepaymentLikeType()).thenReturn(false);
        lenient().when(chargeOffTransaction.isNotReversed()).thenReturn(true);

        final ProgressiveLoanInterestScheduleModel model = mock(ProgressiveLoanInterestScheduleModel.class);

        final MoneyHolder overpaymentHolder = new MoneyHolder(Money.zero(MONETARY_CURRENCY));
        final ChangedTransactionDetail changedTransactionDetail = mock(ChangedTransactionDetail.class);
        final ProgressiveTransactionCtx ctx = new ProgressiveTransactionCtx(MONETARY_CURRENCY, installments, Set.of(), overpaymentHolder,
                changedTransactionDetail, model, new ArrayList<>());

        // then
        Assertions.assertDoesNotThrow(() -> underTest.processLatestTransaction(chargeOffTransaction, ctx));
    }

    @Test
    public void dueDateChangeShiftsInstallmentDatesWhenPeriodIsMissingFromScheduleModel() {
        // given
        LoanTransaction loanTransaction = mock(LoanTransaction.class);
        Loan loan = mock(Loan.class);
        ProgressiveLoanInterestScheduleModel scheduleModel = mock(ProgressiveLoanInterestScheduleModel.class);
        LoanProductRelatedDetail productRelatedDetail = mock(LoanProductRelatedDetail.class);
        LoanTermVariations loanTermVariations = mock(LoanTermVariations.class);
        LoanPaymentAllocationRule loanPaymentAllocationRule = mock(LoanPaymentAllocationRule.class);

        List<LoanTransaction> loanTransactionList = List.of(loanTransaction);
        List<LoanRepaymentScheduleInstallment> installments = new ArrayList<>();

        LocalDate fromDate = LocalDate.of(2000, 3, 1);
        LocalDate originalDueDate = LocalDate.of(2000, 4, 1);
        LocalDate secondDueDate = LocalDate.of(2000, 5, 1);
        LocalDate thirdDueDate = LocalDate.of(2000, 6, 1);
        LocalDate disbursementDate = LocalDate.of(2000, 1, 1);

        installments.add(new LoanRepaymentScheduleInstallment(loan, 1, fromDate, originalDueDate, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, false, null, BigDecimal.ZERO));
        installments.add(new LoanRepaymentScheduleInstallment(loan, 2, originalDueDate, secondDueDate, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, false, null, BigDecimal.ZERO));
        installments.add(new LoanRepaymentScheduleInstallment(loan, 3, secondDueDate, thirdDueDate, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, false, null, BigDecimal.ZERO));

        LocalDate targetDueDate = secondDueDate;
        LocalDate newDueDate = LocalDate.of(2000, 9, 1);

        LoanTermVariationsData loanTermVariationsData = new LoanTermVariationsData(null, LoanTermVariationType.DUE_DATE.getValue(),
                targetDueDate, null, newDueDate, false);

        when(loan.getActiveLoanTermVariations()).thenReturn(List.of(loanTermVariations));
        when(loanTransaction.getLoan()).thenReturn(loan);
        when(emiCalculator.generateInstallmentInterestScheduleModel(anyList(), any(ILoanConfigurationDetails.class),
                nullable(Integer.class), any(MathContext.class))).thenReturn(scheduleModel);
        when(loan.getLoanProductRelatedDetail()).thenReturn(productRelatedDetail);
        when(productRelatedDetail.getInstallmentAmountInMultiplesOf()).thenReturn(1);
        when(loan.getCurrency()).thenReturn(MONETARY_CURRENCY);
        when(loanTermVariations.toData()).thenReturn(loanTermVariationsData);
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);
        when(loanTransaction.getTypeOf()).thenReturn(REPAYMENT);
        when(loan.getPaymentAllocationRules()).thenReturn(List.of(loanPaymentAllocationRule));
        when(loanPaymentAllocationRule.getTransactionType()).thenReturn(PaymentAllocationTransactionType.DEFAULT);
        when(productRelatedDetail.getLoanScheduleProcessingType()).thenReturn(LoanScheduleProcessingType.HORIZONTAL);
        when(loanTransaction.getTransactionDate()).thenReturn(LocalDate.of(2000, 1, 5));
        when(productRelatedDetail.getRepayEvery()).thenReturn(2);
        when(productRelatedDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);

        // when
        underTest.reprocessProgressiveLoanTransactions(disbursementDate, newDueDate, loanTransactionList, MONETARY_CURRENCY, installments,
                Set.of());

        // then
        assertEquals(LocalDate.of(2000, 4, 1), installments.get(0).getDueDate());
        assertEquals(LocalDate.of(2000, 9, 1), installments.get(1).getDueDate());
        assertEquals(LocalDate.of(2000, 11, 1), installments.get(2).getDueDate());
        assertEquals(fromDate, installments.get(0).getFromDate());
        assertEquals(originalDueDate, installments.get(1).getFromDate());
        assertEquals(newDueDate, installments.get(2).getFromDate());
        assertEquals(3, installments.size());
    }

    @Test
    void waivedChargesOfInstallmentsDueFromSumsTheRegularInstallmentsTheReAgeDrops() {
        final LocalDate reAgeDate = LocalDate.of(2026, 8, 20);
        final List<LoanRepaymentScheduleInstallment> installments = List.of(
                waivedInstallment(1, reAgeDate.minusDays(1), false, false, "1", "1"),
                waivedInstallment(2, reAgeDate, false, false, "2", "1"),
                waivedInstallment(3, reAgeDate.plusMonths(1), false, false, "3", "0"),
                waivedInstallment(4, reAgeDate.plusMonths(2), true, false, "5", "5"),
                waivedInstallment(5, reAgeDate.plusMonths(2), false, true, "7", "7"));

        final AdvancedPaymentScheduleTransactionProcessor.WaivedCharges waived = AdvancedPaymentScheduleTransactionProcessor
                .waivedChargesOfInstallmentsDueFrom(installments, reAgeDate, MONETARY_CURRENCY);

        assertEquals(0, waived.fee().getAmount().compareTo(BigDecimal.valueOf(5)));
        assertEquals(0, waived.penalty().getAmount().compareTo(BigDecimal.ONE));
    }

    @Test
    void waivedChargesOfSumsTheInstallmentsTheReAgeRemoves() {
        final LocalDate dueDate = LocalDate.of(2026, 10, 14);
        final List<LoanRepaymentScheduleInstallment> installments = List.of(waivedInstallment(6, dueDate, false, false, "2", "0"),
                waivedInstallment(7, dueDate.plusMonths(1), false, false, "1.5", "1"));

        final AdvancedPaymentScheduleTransactionProcessor.WaivedCharges waived = AdvancedPaymentScheduleTransactionProcessor
                .waivedChargesOf(installments, MONETARY_CURRENCY);

        assertEquals(0, waived.fee().getAmount().compareTo(new BigDecimal("3.5")));
        assertEquals(0, waived.penalty().getAmount().compareTo(BigDecimal.ONE));
        assertTrue(AdvancedPaymentScheduleTransactionProcessor.waivedChargesOf(List.of(), MONETARY_CURRENCY).fee().isZero());
    }

    @Test
    void keepWaivedChargesKeepsThemChargedAndWaived() {
        final LoanRepaymentScheduleInstallment installment = waivedInstallment(5, LocalDate.of(2026, 8, 20), false, false, "0", "0");
        installment.setFeeChargesPaid(BigDecimal.valueOf(2));
        installment.setPenaltyCharges(BigDecimal.ZERO);

        AdvancedPaymentScheduleTransactionProcessor.keepWaivedCharges(installment,
                new AdvancedPaymentScheduleTransactionProcessor.WaivedCharges(Money.of(MONETARY_CURRENCY, BigDecimal.valueOf(3)),
                        Money.of(MONETARY_CURRENCY, BigDecimal.ONE)));

        assertEquals(0, installment.getFeeChargesCharged().compareTo(BigDecimal.valueOf(5)));
        assertEquals(0, installment.getFeeChargesWaived().compareTo(BigDecimal.valueOf(3)));
        assertEquals(0, installment.getPenaltyCharges().compareTo(BigDecimal.valueOf(1)));
        assertEquals(0, installment.getPenaltyChargesWaived().compareTo(BigDecimal.ONE));
        assertTrue(installment.getFeeChargesOutstanding(MONETARY_CURRENCY).isZero());
        assertTrue(installment.getPenaltyChargesOutstanding(MONETARY_CURRENCY).isZero());
    }

    @Test
    void keepWaivedChargesLeavesTheInstallmentAloneWhenNothingWasWaived() {
        final LoanRepaymentScheduleInstallment installment = waivedInstallment(5, LocalDate.of(2026, 8, 20), false, false, "0", "0");

        AdvancedPaymentScheduleTransactionProcessor.keepWaivedCharges(installment,
                AdvancedPaymentScheduleTransactionProcessor.WaivedCharges.none(MONETARY_CURRENCY));

        assertEquals(0, installment.getFeeChargesCharged().compareTo(BigDecimal.valueOf(2)));
        assertEquals(0, installment.getPenaltyCharges().compareTo(BigDecimal.ONE));
        assertTrue(installment.getFeeChargesWaived(MONETARY_CURRENCY).isZero());
        assertTrue(installment.getPenaltyChargesWaived(MONETARY_CURRENCY).isZero());
    }

    private static LoanRepaymentScheduleInstallment waivedInstallment(final int number, final LocalDate dueDate, final boolean additional,
            final boolean downPayment, final String feeWaived, final String penaltyWaived) {
        final LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(mock(Loan.class), number,
                dueDate.minusMonths(1), dueDate, BigDecimal.valueOf(100), BigDecimal.ZERO, BigDecimal.valueOf(2), BigDecimal.ONE, null,
                null, null, null, additional, downPayment, false);
        installment.setFeeChargesWaived(new BigDecimal(feeWaived));
        installment.setPenaltyChargesWaived(new BigDecimal(penaltyWaived));
        return installment;
    }

    /**
     * A default re-age drops two installments with an installment fee of 2 each, one paid in full, the other one paid
     * 0.50. What was paid stays paid on the installment that holds the amounts paid in advance, the 1.50 outstanding is
     * spread over the three re-aged installments, and the installment charges of the loan charge follow the schedule.
     */
    @Test
    @SuppressWarnings("ReferenceEquality")
    void moveInstallmentFeesOfDroppedInstallmentsKeepsPaidFeeAndSpreadsOutstandingFeeOnce() {
        final Loan loan = mock(Loan.class);
        final LocalDate reAgeDate = LocalDate.of(2026, 8, 20);
        when(emiCalculator.calculateEqualAmortizationValues(any(Money.class), any(Integer.class), nullable(Integer.class),
                any(MonetaryCurrency.class)))
                .thenAnswer(invocation -> new ProgressiveEMICalculator(mock(ScheduledDateGenerator.class))
                        .calculateEqualAmortizationValues(invocation.getArgument(0), invocation.getArgument(1), null, MONETARY_CURRENCY));

        final LoanRepaymentScheduleInstallment keptInstallment = new LoanRepaymentScheduleInstallment(loan, 1, LocalDate.of(2026, 7, 14),
                LocalDate.of(2026, 8, 14), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.valueOf(2), BigDecimal.ZERO, false, null,
                BigDecimal.ZERO);
        final LoanRepaymentScheduleInstallment paidDroppedInstallment = new LoanRepaymentScheduleInstallment(loan, 2,
                LocalDate.of(2026, 8, 14), LocalDate.of(2026, 9, 14), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.valueOf(2),
                BigDecimal.ZERO, false, null, BigDecimal.ZERO);
        final LoanRepaymentScheduleInstallment partlyPaidDroppedInstallment = new LoanRepaymentScheduleInstallment(loan, 3,
                LocalDate.of(2026, 9, 14), LocalDate.of(2026, 10, 14), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.valueOf(2),
                BigDecimal.ZERO, false, null, BigDecimal.ZERO);
        final LoanRepaymentScheduleInstallment installmentWithMovedPaidAmounts = LoanRepaymentScheduleInstallment
                .newInstallmentWithMovedPaidAmountDuringReAging(loan, 2, LocalDate.of(2026, 8, 14), reAgeDate, BigDecimal.ZERO,
                        BigDecimal.ZERO);
        final List<LoanRepaymentScheduleInstallment> reAgedInstallments = List.of(
                LoanRepaymentScheduleInstallment.newReAgedInstallment(loan, 3, reAgeDate, LocalDate.of(2026, 9, 20), BigDecimal.TEN, null,
                        null, null),
                LoanRepaymentScheduleInstallment.newReAgedInstallment(loan, 4, LocalDate.of(2026, 9, 20), LocalDate.of(2026, 10, 20),
                        BigDecimal.TEN, null, null, null),
                LoanRepaymentScheduleInstallment.newReAgedInstallment(loan, 5, LocalDate.of(2026, 10, 20), LocalDate.of(2026, 11, 20),
                        BigDecimal.TEN, null, null, null));
        final List<LoanRepaymentScheduleInstallment> installments = new ArrayList<>(
                List.of(keptInstallment, installmentWithMovedPaidAmounts));
        installments.addAll(reAgedInstallments);

        final LoanCharge installmentFee = mock(LoanCharge.class);
        when(installmentFee.isInstalmentFee()).thenReturn(true);
        final Set<LoanInstallmentCharge> installmentCharges = new LinkedHashSet<>();
        when(installmentFee.getLoanInstallmentCharge()).thenReturn(installmentCharges);
        final LoanInstallmentCharge keptCharge = new LoanInstallmentCharge(BigDecimal.valueOf(2), installmentFee, keptInstallment);
        final LoanInstallmentCharge paidCharge = new LoanInstallmentCharge(BigDecimal.valueOf(2), installmentFee, paidDroppedInstallment);
        paidCharge.updatePaidAmountBy(Money.of(MONETARY_CURRENCY, BigDecimal.valueOf(2)), Money.zero(MONETARY_CURRENCY));
        final LoanInstallmentCharge partlyPaidCharge = new LoanInstallmentCharge(BigDecimal.valueOf(2), installmentFee,
                partlyPaidDroppedInstallment);
        partlyPaidCharge.updatePaidAmountBy(Money.of(MONETARY_CURRENCY, new BigDecimal("0.5")), Money.zero(MONETARY_CURRENCY));
        installmentCharges.addAll(List.of(keptCharge, paidCharge, partlyPaidCharge));

        final Map<LoanCharge, List<LoanInstallmentCharge>> droppedInstallmentCharges = AdvancedPaymentScheduleTransactionProcessor
                .installmentChargesOf(List.of(installmentFee), List.of(paidDroppedInstallment, partlyPaidDroppedInstallment));
        assertEquals(List.of(paidCharge, partlyPaidCharge), droppedInstallmentCharges.get(installmentFee));

        underTest.moveInstallmentFeesOfDroppedInstallments(droppedInstallmentCharges, installments, installmentWithMovedPaidAmounts,
                reAgeDate, MONETARY_CURRENCY);

        assertEquals(0, new BigDecimal("2.5").compareTo(installmentWithMovedPaidAmounts.getFeeChargesCharged()));
        assertEquals(0, new BigDecimal("2.5").compareTo(installmentWithMovedPaidAmounts.getFeeChargesPaid()));
        assertTrue(installmentWithMovedPaidAmounts.getFeeChargesOutstanding(MONETARY_CURRENCY).isZero());
        reAgedInstallments.forEach(installment -> assertEquals(0, new BigDecimal("0.5").compareTo(installment.getFeeChargesCharged())));
        assertEquals(0, BigDecimal.valueOf(2).compareTo(keptInstallment.getFeeChargesCharged()));

        assertTrue(installmentCharges.contains(keptCharge));
        assertTrue(installmentCharges.stream().noneMatch(charge -> charge == paidCharge || charge == partlyPaidCharge),
                "The installment charges of the dropped installments leave the loan charge");
        assertEquals(0,
                BigDecimal.valueOf(6).compareTo(
                        installmentCharges.stream().map(LoanInstallmentCharge::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add)),
                "The installment charges still add up to the loan charge");
        final LoanInstallmentCharge settledCharge = installmentCharges.stream()
                .filter(charge -> charge.getInstallment() == installmentWithMovedPaidAmounts).findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("2.5").compareTo(settledCharge.getAmountPaid()));
        assertTrue(settledCharge.isPaid());
        reAgedInstallments.forEach(installment -> {
            final LoanInstallmentCharge charge = installmentCharges.stream().filter(c -> c.getInstallment() == installment).findFirst()
                    .orElseThrow();
            assertEquals(0, new BigDecimal("0.5").compareTo(charge.getAmountOutstanding()));
            assertTrue(installment.getInstallmentCharges().contains(charge));
        });
    }

    @Test
    void recalculateInstallmentFeeChargesUpdatesPenaltyChargesWithoutTouchingFeeChargesWhenKeepingOtherFees() {
        final Loan loan = mock(Loan.class);
        final LocalDate submittedOnDate = LocalDate.of(2026, 1, 1);
        final LocalDate txDate = LocalDate.of(2026, 3, 15);
        final LoanTransaction transaction = mock(LoanTransaction.class);
        when(transaction.getLoan()).thenReturn(loan);
        when(transaction.getTransactionDate()).thenReturn(txDate);

        final LoanCharge installmentPenalty = mock(LoanCharge.class);
        when(installmentPenalty.isInstalmentFee()).thenReturn(true);
        when(installmentPenalty.isPenaltyCharge()).thenReturn(true);
        when(installmentPenalty.getSubmittedOnDate()).thenReturn(submittedOnDate);
        when(loan.getActiveCharges()).thenReturn(Set.of(installmentPenalty));

        final LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 1, LocalDate.of(2026, 2, 1), txDate,
                BigDecimal.valueOf(500), BigDecimal.ZERO, BigDecimal.valueOf(20), BigDecimal.valueOf(15), null, null, null, null, false,
                false, false);
        final LoanInstallmentCharge oldInstallmentPenalty = new LoanInstallmentCharge(BigDecimal.valueOf(5), installmentPenalty,
                installment);
        installment.getInstallmentCharges().add(oldInstallmentPenalty);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));

        final LoanChargeService loanChargeService = (LoanChargeService) ReflectionTestUtils.getField(underTest, "loanChargeService");
        Mockito.doAnswer(invocation -> {
            installment.getInstallmentCharges().clear();
            installment.getInstallmentCharges().add(new LoanInstallmentCharge(BigDecimal.valueOf(8), installmentPenalty, installment));
            return null;
        }).when(loanChargeService).recalculateParticularChargesAfterTransactionOccurs(loan, List.of(installmentPenalty), txDate);

        ReflectionTestUtils.invokeMethod(underTest, "recalculateInstallmentFeeCharges", transaction, true);

        // Non-installment fee (20) stays untouched; non-installment penalty (10) + recalculated installment penalty (8)
        // = 18
        assertEquals(0, BigDecimal.valueOf(20).compareTo(installment.getFeeChargesCharged()));
        assertEquals(0, BigDecimal.valueOf(18).compareTo(installment.getPenaltyCharges()));
    }

    @Test
    void recalculateInstallmentFeeChargesWithKeepOtherFeesFalseDoesNotCopyPenaltyIntoFeeChargesOrWipeNonInstallmentFees() {
        final Loan loan = mock(Loan.class);
        final LocalDate submittedOnDate = LocalDate.of(2026, 1, 1);
        final LocalDate txDate = LocalDate.of(2026, 1, 15);
        final LoanTransaction transaction = mock(LoanTransaction.class);
        when(transaction.getLoan()).thenReturn(loan);
        when(transaction.getTransactionDate()).thenReturn(txDate);

        final LoanCharge installmentPenalty = mock(LoanCharge.class);
        when(installmentPenalty.isInstalmentFee()).thenReturn(true);
        when(installmentPenalty.isPenaltyCharge()).thenReturn(true);
        when(installmentPenalty.getSubmittedOnDate()).thenReturn(submittedOnDate);
        when(loan.getActiveCharges()).thenReturn(Set.of(installmentPenalty));

        final LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 1, LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 2, 1), BigDecimal.valueOf(250), BigDecimal.ZERO, BigDecimal.valueOf(20), BigDecimal.valueOf(5), null,
                null, null, null, false, false, false);
        installment.getInstallmentCharges().add(new LoanInstallmentCharge(BigDecimal.valueOf(5), installmentPenalty, installment));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));

        final LoanChargeService loanChargeService = (LoanChargeService) ReflectionTestUtils.getField(underTest, "loanChargeService");
        Mockito.doAnswer(invocation -> {
            installment.getInstallmentCharges().clear();
            installment.getInstallmentCharges().add(new LoanInstallmentCharge(BigDecimal.valueOf(7), installmentPenalty, installment));
            return null;
        }).when(loanChargeService).recalculateParticularChargesAfterTransactionOccurs(loan, List.of(installmentPenalty), txDate);

        ReflectionTestUtils.invokeMethod(underTest, "recalculateInstallmentFeeCharges", transaction, false);

        assertEquals(0, BigDecimal.valueOf(20).compareTo(installment.getFeeChargesCharged()));
        assertEquals(0, BigDecimal.valueOf(7).compareTo(installment.getPenaltyCharges()));
    }

    @Test
    void recalculateInstallmentFeeChargesClearsStalePenaltyWhenRecalculatedToZeroAndKeepingOtherFees() {
        final Loan loan = mock(Loan.class);
        final LocalDate submittedOnDate = LocalDate.of(2026, 1, 1);
        final LocalDate txDate = LocalDate.of(2026, 3, 15);
        final LoanTransaction transaction = mock(LoanTransaction.class);
        when(transaction.getLoan()).thenReturn(loan);
        when(transaction.getTransactionDate()).thenReturn(txDate);

        final LoanCharge installmentPenalty = mock(LoanCharge.class);
        when(installmentPenalty.isInstalmentFee()).thenReturn(true);
        when(installmentPenalty.isPenaltyCharge()).thenReturn(true);
        when(installmentPenalty.getSubmittedOnDate()).thenReturn(submittedOnDate);
        when(loan.getActiveCharges()).thenReturn(Set.of(installmentPenalty));

        final LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 1, LocalDate.of(2026, 2, 1), txDate,
                BigDecimal.valueOf(500), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.valueOf(5), null, null, null, null, false, false,
                false);
        installment.getInstallmentCharges().add(new LoanInstallmentCharge(BigDecimal.valueOf(5), installmentPenalty, installment));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));

        final LoanChargeService loanChargeService = (LoanChargeService) ReflectionTestUtils.getField(underTest, "loanChargeService");
        Mockito.doAnswer(invocation -> {
            installment.getInstallmentCharges().clear();
            installment.getInstallmentCharges().add(new LoanInstallmentCharge(BigDecimal.ZERO, installmentPenalty, installment));
            return null;
        }).when(loanChargeService).recalculateParticularChargesAfterTransactionOccurs(loan, List.of(installmentPenalty), txDate);

        ReflectionTestUtils.invokeMethod(underTest, "recalculateInstallmentFeeCharges", transaction, true);

        // LoanRepaymentScheduleInstallment.setScaleAndDefaultToNullIfZero stores null for zero charges
        Assertions.assertNull(installment.getFeeChargesCharged());
        Assertions.assertNull(installment.getPenaltyCharges());
    }

    @Test
    void recalculateInstallmentFeeChargesWithKeepOtherFeesFalsePreservesNonInstallmentPenalties() {
        final Loan loan = mock(Loan.class);
        final LocalDate submittedOnDate = LocalDate.of(2026, 1, 1);
        final LocalDate txDate = LocalDate.of(2026, 1, 15);
        final LoanTransaction transaction = mock(LoanTransaction.class);
        when(transaction.getLoan()).thenReturn(loan);
        when(transaction.getTransactionDate()).thenReturn(txDate);

        final LoanCharge installmentPenalty = mock(LoanCharge.class);
        when(installmentPenalty.isInstalmentFee()).thenReturn(true);
        when(installmentPenalty.isPenaltyCharge()).thenReturn(true);
        when(installmentPenalty.getSubmittedOnDate()).thenReturn(submittedOnDate);
        when(loan.getActiveCharges()).thenReturn(Set.of(installmentPenalty));

        // Installment has fee=20 (non-installment) and penalty=15 (5 installment penalty + 10 overdue/due-date penalty)
        final LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 1, LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 2, 1), BigDecimal.valueOf(250), BigDecimal.ZERO, BigDecimal.valueOf(20), BigDecimal.valueOf(15), null,
                null, null, null, false, false, false);
        installment.getInstallmentCharges().add(new LoanInstallmentCharge(BigDecimal.valueOf(5), installmentPenalty, installment));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));

        final LoanChargeService loanChargeService = (LoanChargeService) ReflectionTestUtils.getField(underTest, "loanChargeService");
        Mockito.doAnswer(invocation -> {
            installment.getInstallmentCharges().clear();
            installment.getInstallmentCharges().add(new LoanInstallmentCharge(BigDecimal.valueOf(7), installmentPenalty, installment));
            return null;
        }).when(loanChargeService).recalculateParticularChargesAfterTransactionOccurs(loan, List.of(installmentPenalty), txDate);

        ReflectionTestUtils.invokeMethod(underTest, "recalculateInstallmentFeeCharges", transaction, false);

        assertEquals(0, BigDecimal.valueOf(20).compareTo(installment.getFeeChargesCharged()));
        // Non-installment penalty (10) + recalculated installment penalty (7) = 17
        assertEquals(0, BigDecimal.valueOf(17).compareTo(installment.getPenaltyCharges()));
    }

    @Test
    void handleChargeOffPreservesNonInstallmentFeesAndPenaltiesAlongsideRecalculatedInstallmentPenalty() {
        final Loan loan = mock(Loan.class);
        final LoanProductRelatedDetail detail = mock(LoanProductRelatedDetail.class);
        when(loan.getLoanProductRelatedDetail()).thenReturn(detail);
        when(detail.getChargeOffBehaviour()).thenReturn(LoanChargeOffBehaviour.REGULAR);
        when(loan.getCurrency()).thenReturn(MONETARY_CURRENCY);
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(false);

        final LocalDate submittedOnDate = LocalDate.of(2026, 1, 1);
        final LocalDate chargeOffDate = LocalDate.of(2026, 2, 15);
        final LoanTransaction chargeOffTx = mock(LoanTransaction.class);
        when(chargeOffTx.getLoan()).thenReturn(loan);
        when(chargeOffTx.getTransactionDate()).thenReturn(chargeOffDate);
        when(chargeOffTx.getTypeOf()).thenReturn(LoanTransactionType.CHARGE_OFF);

        final LoanCharge installmentPenalty = mock(LoanCharge.class);
        when(installmentPenalty.isInstalmentFee()).thenReturn(true);
        when(installmentPenalty.isPenaltyCharge()).thenReturn(true);
        when(installmentPenalty.getSubmittedOnDate()).thenReturn(submittedOnDate);
        when(loan.getActiveCharges()).thenReturn(Set.of(installmentPenalty));

        // Installment has principal=100, non-installment fee=20, and penalty=15 (5 installment + 10 specified-due-date)
        final LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 1, LocalDate.of(2026, 2, 1),
                LocalDate.of(2026, 3, 1), BigDecimal.valueOf(100), BigDecimal.ZERO, BigDecimal.valueOf(20), BigDecimal.valueOf(15), null,
                null, null, null, false, false, false);
        installment.getInstallmentCharges().add(new LoanInstallmentCharge(BigDecimal.valueOf(5), installmentPenalty, installment));
        final List<LoanRepaymentScheduleInstallment> installments = List.of(installment);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(installments);

        final LoanChargeService loanChargeService = (LoanChargeService) ReflectionTestUtils.getField(underTest, "loanChargeService");
        Mockito.doAnswer(invocation -> {
            installment.getInstallmentCharges().clear();
            installment.getInstallmentCharges().add(new LoanInstallmentCharge(BigDecimal.valueOf(8), installmentPenalty, installment));
            return null;
        }).when(loanChargeService).recalculateParticularChargesAfterTransactionOccurs(loan, List.of(installmentPenalty), chargeOffDate);

        final TransactionCtx ctx = new TransactionCtx(MONETARY_CURRENCY, installments, Set.of(),
                new MoneyHolder(Money.zero(MONETARY_CURRENCY)), mock(ChangedTransactionDetail.class), new ArrayList<>());
        underTest.processLatestTransaction(chargeOffTx, ctx);

        assertEquals(0, BigDecimal.valueOf(20).compareTo(installment.getFeeChargesCharged()));
        assertEquals(0, BigDecimal.valueOf(18).compareTo(installment.getPenaltyCharges()));
        ArgumentCaptor<Money> principal = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> interest = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> fee = ArgumentCaptor.forClass(Money.class);
        ArgumentCaptor<Money> penalty = ArgumentCaptor.forClass(Money.class);
        Mockito.verify(chargeOffTx, times(1)).updateComponentsAndTotal(principal.capture(), interest.capture(), fee.capture(),
                penalty.capture());
        assertEquals(0, BigDecimal.valueOf(100).compareTo(principal.getValue().getAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(interest.getValue().getAmount()));
        assertEquals(0, BigDecimal.valueOf(20).compareTo(fee.getValue().getAmount()));
        assertEquals(0, BigDecimal.valueOf(18).compareTo(penalty.getValue().getAmount()));
    }
}
