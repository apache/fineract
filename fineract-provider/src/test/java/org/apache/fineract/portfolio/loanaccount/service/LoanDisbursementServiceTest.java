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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.configuration.service.TemporaryConfigurationServiceContainer;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargePaymentMode;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleProcessingWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanSummary;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.exception.LoanDisbursalException;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanDisbursementValidator;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementService.DownPaymentFeesPreparation;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

public class LoanDisbursementServiceTest {

    private static final LocalDate JAN_1 = LocalDate.of(2026, 1, 1);
    private static final LocalDate JAN_2 = LocalDate.of(2026, 1, 2);
    private static final BigDecimal PRINCIPAL = BigDecimal.valueOf(500);
    private static final BigDecimal FEE_AMOUNT = BigDecimal.TEN;

    private static final MockedStatic<MoneyHelper> MONEY_HELPER = mockStatic(MoneyHelper.class);

    private final MonetaryCurrency currency = MonetaryCurrency.fromCurrencyData(new CurrencyData("EUR"));
    private final LoanChargeService loanChargeService = mock(LoanChargeService.class);
    private final ConfigurationDomainService configurationDomainService = mock(ConfigurationDomainService.class);
    private final LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService = mock(
            LoanDeferredChargeWritePlatformService.class);
    private final LoanBalanceService loanBalanceService = mock(LoanBalanceService.class);
    private final LoanJournalEntryPoster loanJournalEntryPoster = mock(LoanJournalEntryPoster.class);
    private final LoanTransactionRepository loanTransactionRepository = mock(LoanTransactionRepository.class);
    private final LoanDisbursementValidator loanDisbursementValidator = mock(LoanDisbursementValidator.class);
    private final LoanDisbursementService underTest = new LoanDisbursementService(mock(LoanChargeValidator.class),
            loanDisbursementValidator, loanChargeService, loanBalanceService, loanJournalEntryPoster, loanTransactionRepository,
            configurationDomainService, loanDeferredChargeWritePlatformService);
    private final Charge flatFee = mockDefinition(1L);
    private final Charge otherFee = mockDefinition(2L);

    @BeforeAll
    public static void init() {
        MONEY_HELPER.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        MONEY_HELPER.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));
    }

    @AfterAll
    public static void destruct() {
        MONEY_HELPER.close();
    }

    @Test
    public void disbursingAllTranchesWithoutAnAmountChecksTheirTotalAgainstTheApprovedAmount() {
        final Loan loan = mock(Loan.class, RETURNS_DEEP_STUBS);
        final LoanDisbursementDetails first = new LoanDisbursementDetails(JAN_1, null, BigDecimal.valueOf(5000), null, false);
        final LoanDisbursementDetails second = new LoanDisbursementDetails(JAN_2, null, BigDecimal.valueOf(300), null, false);
        final Money approved = Money.of(currency, BigDecimal.valueOf(1000));
        when(loan.getLoanRepaymentScheduleDetail().getPrincipal()).thenReturn(approved);
        when(loan.fetchUndisbursedDetail()).thenReturn(List.of(first, second));
        when(loan.getDisbursementDetails()).thenReturn(List.of(first, second));
        final LoanDisbursalException refused = new LoanDisbursalException("exceeding", "exceeding");
        doThrow(refused).when(loanDisbursementValidator).compareDisbursedToApprovedOrProposedPrincipal(eq(loan),
                argThat(total -> total.compareTo(BigDecimal.valueOf(5300)) == 0));

        assertSame(refused,
                assertThrows(LoanDisbursalException.class, () -> underTest.adjustDisburseAmount(loan, mock(JsonCommand.class), JAN_1)));
    }

    @Test
    public void testUndoDeactivatesTheFeesOfTheUndoneTrancheOnly() {
        // same date and principal: equal by LoanDisbursementDetails.equals, still different tranches
        final LoanDisbursementDetails firstTranche = tranche(JAN_1);
        final LoanDisbursementDetails undoneTranche = tranche(JAN_1);
        final LoanCharge firstTrancheFee = mockFee(10L, flatFee, firstTranche);
        final LoanCharge undoneFee = mockFee(20L, flatFee, undoneTranche);
        final LoanCharge undoneOtherFee = mockFee(30L, otherFee, undoneTranche);
        final Loan loan = mockLoan(firstTrancheFee, undoneFee, undoneOtherFee);

        underTest.deactivateDownPaymentFeesOfTranche(loan, undoneTranche);

        verifyDeactivated(undoneFee);
        verifyDeactivated(undoneOtherFee);
        verifyUntouched(firstTrancheFee);
    }

    @Test
    public void testUndoOfTrancheDisbursedWithoutFeeKeepsTheFeesOfOtherTranches() {
        final LoanCharge firstTrancheFee = mockFee(10L, flatFee, tranche(JAN_1));
        final Loan loan = mockLoan(firstTrancheFee);

        underTest.deactivateDownPaymentFeesOfTranche(loan, tranche(JAN_1));

        verifyUntouched(firstTrancheFee);
    }

    @Test
    public void testRemovingTranchesRemovesTheirFeesOnly() {
        final LoanDisbursementDetails keptTranche = tranche(JAN_1);
        final LoanDisbursementDetails removedTranche = tranche(JAN_1);
        final LoanCharge keptFee = mockFee(10L, flatFee, keptTranche);
        final LoanCharge removedFee = mockFee(20L, flatFee, removedTranche);
        final LoanCharge inactiveRemovedFee = mockFee(30L, otherFee, removedTranche);
        when(inactiveRemovedFee.isActive()).thenReturn(false);
        final LoanCharge applicationFee = mockFee(40L, flatFee, null);
        final Loan loan = mockLoan(keptFee, removedFee, inactiveRemovedFee, applicationFee);

        underTest.removeDownPaymentFeesOfTranches(loan, List.of(removedTranche));

        verify(loanChargeService).removeLoanCharge(loan, removedFee);
        verify(loanChargeService).removeLoanCharge(loan, inactiveRemovedFee);
        verify(loanChargeService, never()).removeLoanCharge(loan, keptFee);
        verify(loanChargeService, never()).removeLoanCharge(loan, applicationFee);
    }

    @Test
    public void testCloseDeactivatesTheUnpaidFeesOfTheUndisbursedTranchesOnly() {
        final LoanDisbursementDetails disbursed = tranche(JAN_1);
        final LoanDisbursementDetails undisbursed = new LoanDisbursementDetails(JAN_2, null, PRINCIPAL, null, false);
        final LoanCharge disbursedTrancheFee = mockFee(10L, flatFee, disbursed);
        final LoanCharge undisbursedTrancheFee = mockFee(20L, flatFee, undisbursed);
        final LoanCharge paidUndisbursedTrancheFee = mockFee(30L, otherFee, undisbursed);
        when(paidUndisbursedTrancheFee.isPaid()).thenReturn(true);
        final LoanCharge applicationFee = mockFee(40L, flatFee, null);
        final Loan loan = mockLoan(disbursedTrancheFee, undisbursedTrancheFee, paidUndisbursedTrancheFee, applicationFee);
        when(loan.getDisbursementDetails()).thenReturn(List.of(disbursed, undisbursed));

        try (MockedConstruction<LoanRepaymentScheduleProcessingWrapper> wrapper = mockConstruction(
                LoanRepaymentScheduleProcessingWrapper.class)) {
            underTest.deactivateDownPaymentFeesOfUndisbursedTranches(loan);
            assertEquals(1, wrapper.constructed().size());
        }

        verify(undisbursedTrancheFee).setActive(false);
        verify(paidUndisbursedTrancheFee, never()).setActive(false);
        verify(disbursedTrancheFee, never()).setActive(false);
        verify(applicationFee, never()).setActive(false);
    }

    @Test
    public void testSkipDeactivatesTheUnpaidFeesOfTheDisbursedTranchesOnly() {
        final LoanDisbursementDetails disbursed = tranche(JAN_2);
        final LoanCharge disbursedTrancheFee = mockFee(10L, flatFee, disbursed);
        final LoanCharge applicationFee = mockFee(20L, flatFee, null);
        final LoanCharge expectedTrancheFee = mockFee(30L, flatFee, tranche(JAN_2));
        final Loan loan = mockLoan(disbursedTrancheFee, applicationFee, expectedTrancheFee);
        when(loan.isApproved()).thenReturn(true);

        final boolean deactivated;
        try (MockedConstruction<LoanRepaymentScheduleProcessingWrapper> wrapper = mockConstruction(
                LoanRepaymentScheduleProcessingWrapper.class)) {
            deactivated = underTest.prepareDownPaymentFeesForDisbursement(loan, List.of(disbursed), JAN_2, true, null).feesDeactivated();
            assertEquals(1, wrapper.constructed().size());
        }

        assertTrue(deactivated);
        verify(disbursedTrancheFee).setActive(false);
        verify(applicationFee).setActive(false);
        verify(expectedTrancheFee, never()).setActive(false);
    }

    @Test
    public void testFirstDisbursementMovesTheUnpaidFeesOfItsTrancheAndTheApplicationFee() {
        final LoanDisbursementDetails disbursed = tranche(JAN_2);
        final LoanCharge disbursedTrancheFee = mockFee(10L, flatFee, disbursed);
        final LoanCharge applicationFee = mockFee(20L, otherFee, null);
        final LoanCharge otherTrancheFee = mockFee(30L, flatFee, tranche(JAN_1));
        final Loan loan = mockLoan(disbursedTrancheFee, applicationFee, otherTrancheFee);
        when(loan.isApproved()).thenReturn(true);

        final boolean deactivated = underTest.prepareDownPaymentFeesForDisbursement(loan, List.of(disbursed), JAN_2, false, null)
                .feesDeactivated();

        assertFalse(deactivated);
        verify(loanChargeService).updateDownPaymentFee(eq(loan), eq(disbursedTrancheFee), eq(JAN_2));
        // like a disbursement fee, the application fee is not linked to a tranche
        verify(applicationFee, never()).setDisbursementDetail(any());
        verify(loanChargeService).updateDownPaymentFee(eq(loan), eq(applicationFee), eq(JAN_2));
        verify(loanChargeService, never()).updateDownPaymentFee(eq(loan), eq(otherTrancheFee), any());
    }

    @Test
    public void testLaterDisbursementLeavesTheUnpaidApplicationFee() {
        final LoanCharge applicationFee = mockFee(20L, flatFee, null);
        final Loan loan = mockLoan(applicationFee);

        underTest.prepareDownPaymentFeesForDisbursement(loan, List.of(tranche(JAN_2)), JAN_2, false, null);
        underTest.prepareDownPaymentFeesForDisbursement(loan, List.of(tranche(JAN_2)), JAN_2, true, null);

        verify(loanChargeService, never()).updateDownPaymentFee(eq(loan), eq(applicationFee), any());
        verify(applicationFee, never()).setActive(false);
    }

    @Test
    public void testFirstDisbursementTakesTheApplicationFeeInsteadOfCreatingOne() {
        final LoanCharge applicationFee = mockFee(20L, flatFee, null);
        when(applicationFee.getDueLocalDate()).thenReturn(JAN_1);
        final Loan loan = mockLoan(applicationFee);
        when(loan.isApproved()).thenReturn(true);

        disburse(loan, tranche(JAN_1), JAN_1);

        verify(loanChargeService, never()).create(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
        verify(applicationFee, never()).setDisbursementDetail(any());
    }

    @Test
    public void testNextTrancheCreatesItsOwnFeeAndKeepsTheUnpaidFeeOfTheDisbursedTranche() {
        final LoanCharge firstTrancheFee = mockFee(10L, flatFee, tranche(JAN_1));
        final Loan loan = mockLoan(firstTrancheFee);
        final LoanDisbursementDetails nextTranche = tranche(JAN_2);
        final LoanCharge newFee = mockFee(20L, flatFee, null);
        when(loanChargeService.create(eq(loan), eq(flatFee), any(), any(), any(), any(), eq(JAN_2), any(), any(), any(), any()))
                .thenReturn(newFee);

        disburse(loan, nextTranche, JAN_2);

        verify(newFee).setDisbursementDetail(nextTranche);
        verify(loanChargeService).addLoanCharge(loan, newFee);
        verify(loanChargeService, never()).updateDownPaymentFee(eq(loan), eq(firstTrancheFee), any());
        verify(firstTrancheFee, never()).setActive(false);
    }

    @Test
    public void testSameDayTrancheDisbursedLaterDoesNotGiveTheSkippedTrancheAFee() {
        final LoanCharge firstTrancheFee = mockFee(10L, flatFee, tranche(JAN_1));
        // the second tranche of the day was disbursed with skipDownPaymentFee and has no fee
        final Loan loan = mockLoan(firstTrancheFee);
        final LoanCharge newFee = mockFee(30L, flatFee, null);
        when(loanChargeService.create(eq(loan), eq(flatFee), any(), any(), any(), any(), eq(JAN_1), any(), any(), any(), any()))
                .thenReturn(newFee);

        disburse(loan, tranche(JAN_1), JAN_1);

        verify(loanChargeService).create(eq(loan), eq(flatFee), any(), any(), any(), any(), eq(JAN_1), any(), any(), any(), any());
    }

    @Test
    public void testOverrideReplacesTheConfiguredFeeWithAFlatFeeLinkedToIt() {
        final LoanDisbursementDetails disbursed = tranche(JAN_1);
        final LoanCharge configuredFee = mockFee(10L, flatFee, disbursed);
        final Loan loan = mockLoan(configuredFee);
        when(loan.isApproved()).thenReturn(true);
        when(loanChargeService.calculateDownPaymentAmountBase(loan, disbursed)).thenReturn(BigDecimal.valueOf(250));
        final BigDecimal override = BigDecimal.valueOf(15);
        final LoanCharge overrideFee = mockFee(20L, flatFee, null);
        when(loanChargeService.create(eq(loan), eq(flatFee), any(), eq(override), any(), eq(ChargeCalculationType.FLAT), eq(JAN_1), any(),
                any(), any(), any())).thenReturn(overrideFee);

        final DownPaymentFeesPreparation preparation;
        try (MockedConstruction<LoanRepaymentScheduleProcessingWrapper> wrapper = mockConstruction(
                LoanRepaymentScheduleProcessingWrapper.class)) {
            preparation = underTest.prepareDownPaymentFeesForDisbursement(loan, List.of(disbursed), JAN_1, false, override);
            assertEquals(1, wrapper.constructed().size());
        }
        // the configured fee is deactivated unchanged
        assertTrue(preparation.feesDeactivated());
        assertEquals(configuredFee, preparation.replacedFee());
        verify(configuredFee).setActive(false);
        verify(loanChargeService, never()).updateDownPaymentFee(any(), eq(configuredFee), any());
        when(loan.getActiveCharges()).thenReturn(Set.of());

        try (MockedStatic<TemporaryConfigurationServiceContainer> configuration = mockStatic(
                TemporaryConfigurationServiceContainer.class)) {
            configuration.when(TemporaryConfigurationServiceContainer::isExternalIdAutoGenerationEnabled).thenReturn(false);
            underTest.completeDownPaymentFeesForDisbursement(loan, List.of(disbursed), JAN_1, false, override, preparation.replacedFee());
        }

        verify(overrideFee).setDisbursementDetail(disbursed);
        verify(overrideFee).setReplacedLoanCharge(configuredFee);
        verify(overrideFee).setDownPaymentFeeOverride(true);
        verify(loanChargeService).addLoanCharge(loan, overrideFee);
    }

    @Test
    public void testOverrideIsRejectedWhenTheDisbursementHasTwoFeesOfTheSameCharge() {
        final LoanDisbursementDetails disbursed = tranche(JAN_1);
        final LoanCharge firstFee = mockFee(10L, flatFee, null);
        final LoanCharge secondFee = mockFee(20L, flatFee, null);
        final Loan loan = mockLoan(firstFee, secondFee);
        when(loan.isApproved()).thenReturn(true);
        when(loanChargeService.calculateDownPaymentAmountBase(loan, disbursed)).thenReturn(BigDecimal.valueOf(250));

        assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.prepareDownPaymentFeesForDisbursement(loan, List.of(disbursed), JAN_1, false, BigDecimal.valueOf(15)));

        verifyUntouched(firstFee);
        verifyUntouched(secondFee);
    }

    @Test
    public void testFullUndoRestoresTheConfiguredFeeReplacedByTheOverride() {
        final LoanCharge configuredFee = mockFee(10L, flatFee, tranche(JAN_1));
        when(configuredFee.isActive()).thenReturn(false);
        final LoanCharge overrideFee = mockFee(20L, flatFee, tranche(JAN_1));
        when(overrideFee.isDownPaymentFeeOverride()).thenReturn(true);
        when(overrideFee.getReplacedLoanCharge()).thenReturn(configuredFee);
        final LoanCharge otherTrancheFee = mockFee(30L, flatFee, tranche(JAN_2));
        final Loan loan = mockLoan(overrideFee, otherTrancheFee);

        underTest.restoreDownPaymentFeesReplacedByOverride(loan);

        verifyDeactivated(overrideFee);
        verify(configuredFee).setActive(true);
        verifyUntouched(otherTrancheFee);
    }

    @Test
    public void testFullUndoDeactivatesAnOverrideFeeWithoutAReplacedFeeAndKeepsAConfiguredFee() {
        final LoanCharge overrideFee = mockFee(20L, flatFee, tranche(JAN_1));
        when(overrideFee.isDownPaymentFeeOverride()).thenReturn(true);
        final LoanCharge configuredFee = mockFee(30L, flatFee, tranche(JAN_2));
        final Loan loan = mockLoan(overrideFee, configuredFee);

        underTest.restoreDownPaymentFeesReplacedByOverride(loan);

        verifyDeactivated(overrideFee);
        verifyUntouched(configuredFee);
    }

    @Test
    public void testDisbursementDefersASpecifiedDueDateChargeAndStillAppliesItsUpfrontAccrual() {
        final LoanCharge specifiedDueDateFee = mock(LoanCharge.class);
        when(specifiedDueDateFee.getCharge()).thenReturn(flatFee);
        when(specifiedDueDateFee.isSpecifiedDueDate()).thenReturn(true);
        when(specifiedDueDateFee.getDueLocalDate()).thenReturn(JAN_2);
        final Loan loan = mockLoan(specifiedDueDateFee);
        when(loan.getActualDisbursementDate()).thenReturn(JAN_1);
        when(loan.isUpfrontAccrualAccountingEnabledOnLoanProduct()).thenReturn(true);

        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, JAN_2)));
        try {
            underTest.handleDisbursementTransaction(loan, JAN_1, null, false);
        } finally {
            ThreadLocalContextUtil.reset();
        }

        // the deferral is created on the due date, and the upfront accrual of a cumulative loan is not skipped
        verify(loanDeferredChargeWritePlatformService).createForEffectiveCharge(loan, specifiedDueDateFee, JAN_2);
        verify(loanChargeService).handleChargeAppliedTransaction(loan, specifiedDueDateFee, JAN_1);
    }

    @Test
    public void testAmortizedDisbursementFeeCreatesRepaymentAtDisbursement() {
        final LoanCharge amortizedFee = mockDisbursementFee(flatFee, true);
        final Loan loan = mockLoanForDisbursementCharges(amortizedFee);

        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, JAN_1)));
        try {
            underTest.handleDisbursementTransaction(loan, JAN_1, null, false);
        } finally {
            ThreadLocalContextUtil.reset();
        }

        verify(loanDeferredChargeWritePlatformService).createForEffectiveCharge(loan, amortizedFee, JAN_1);
        verify(amortizedFee).markAsFullyPaid();
        final ArgumentCaptor<LoanTransaction> transactionCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loan).addLoanTransaction(transactionCaptor.capture());
        assertTrue(transactionCaptor.getValue().isRepaymentAtDisbursement());
        assertEquals(0, FEE_AMOUNT.compareTo(transactionCaptor.getValue().getAmount()));
        verify(loanJournalEntryPoster).postJournalEntriesForLoanTransaction(transactionCaptor.getValue(), false, false);
        verify(loanBalanceService).updateLoanOutstandingBalances(loan);
    }

    @Test
    public void testAmortizedDownPaymentFeeCreatesDeferredChargeWithoutRepaymentAtDisbursement() {
        final LoanCharge amortizedDownPaymentFee = mockDownPaymentFee(flatFee, true);
        final Loan loan = mockLoanForDisbursementCharges(amortizedDownPaymentFee);

        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, JAN_1)));
        try {
            underTest.handleDisbursementTransaction(loan, JAN_1, null, false);
        } finally {
            ThreadLocalContextUtil.reset();
        }

        verify(loanDeferredChargeWritePlatformService).createForEffectiveCharge(loan, amortizedDownPaymentFee, JAN_1);
        verify(amortizedDownPaymentFee, never()).markAsFullyPaid();
        verify(loan, never()).addLoanTransaction(any(LoanTransaction.class));
    }

    @Test
    public void testNonAmortizedDisbursementFeeStillCreatesRepaymentAtDisbursement() {
        final LoanCharge nonAmortizedFee = mockDisbursementFee(flatFee, false);
        final Loan loan = mockLoanForDisbursementCharges(nonAmortizedFee);

        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, JAN_1)));
        try {
            underTest.handleDisbursementTransaction(loan, JAN_1, null, false);
        } finally {
            ThreadLocalContextUtil.reset();
        }

        verify(loanDeferredChargeWritePlatformService).createForEffectiveCharge(loan, nonAmortizedFee, JAN_1);
        verify(nonAmortizedFee).markAsFullyPaid();
        final ArgumentCaptor<LoanTransaction> transactionCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loan).addLoanTransaction(transactionCaptor.capture());
        assertTrue(transactionCaptor.getValue().isRepaymentAtDisbursement());
        assertEquals(0, FEE_AMOUNT.compareTo(transactionCaptor.getValue().getAmount()));
        verify(loanJournalEntryPoster).postJournalEntriesForLoanTransaction(transactionCaptor.getValue(), false, false);
        verify(loanBalanceService).updateLoanOutstandingBalances(loan);
    }

    @Test
    public void testMixedDisbursementFeesBothEnterRepaymentAtDisbursement() {
        final LoanCharge amortizedFee = mockDisbursementFee(flatFee, true);
        final LoanCharge nonAmortizedFee = mockDisbursementFee(otherFee, false);
        when(nonAmortizedFee.amount()).thenReturn(BigDecimal.valueOf(5));
        final Loan loan = mockLoanForDisbursementCharges(amortizedFee, nonAmortizedFee);

        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, JAN_1)));
        try {
            underTest.handleDisbursementTransaction(loan, JAN_1, null, false);
        } finally {
            ThreadLocalContextUtil.reset();
        }

        verify(amortizedFee).markAsFullyPaid();
        verify(nonAmortizedFee).markAsFullyPaid();
        final ArgumentCaptor<LoanTransaction> transactionCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loan).addLoanTransaction(transactionCaptor.capture());
        final LoanTransaction repaymentAtDisbursement = transactionCaptor.getValue();
        assertTrue(repaymentAtDisbursement.isRepaymentAtDisbursement());
        assertEquals(0, FEE_AMOUNT.add(BigDecimal.valueOf(5)).compareTo(repaymentAtDisbursement.getAmount()));
        assertEquals(2, repaymentAtDisbursement.getLoanChargesPaid().size());
    }

    private void disburse(final Loan loan, final LoanDisbursementDetails tranche, final LocalDate date) {
        try (MockedStatic<TemporaryConfigurationServiceContainer> configuration = mockStatic(
                TemporaryConfigurationServiceContainer.class)) {
            configuration.when(TemporaryConfigurationServiceContainer::isExternalIdAutoGenerationEnabled).thenReturn(false);
            underTest.prepareDownPaymentFeesForDisbursement(loan, List.of(tranche), date, false, null);
            underTest.completeDownPaymentFeesForDisbursement(loan, List.of(tranche), date, false, null, null);
        }
    }

    private void verifyDeactivated(final LoanCharge fee) {
        verify(fee).resetPaidAmount(currency);
        verify(fee).setActive(false);
    }

    private void verifyUntouched(final LoanCharge fee) {
        verify(fee, never()).resetPaidAmount(currency);
        verify(fee, never()).setActive(false);
    }

    private Loan mockLoan(final LoanCharge... charges) {
        final Loan loan = mock(Loan.class, RETURNS_DEEP_STUBS);
        final Set<LoanCharge> loanCharges = new LinkedHashSet<>(List.of(charges));
        when(loan.getActiveCharges()).thenReturn(loanCharges);
        when(loan.getCharges()).thenReturn(loanCharges);
        when(loan.getLoanCharges()).thenReturn(loanCharges);
        when(loan.getCurrency()).thenReturn(currency);
        when(loan.getLoanRepaymentScheduleDetail().isEnableDownPayment()).thenReturn(true);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of());
        when(loan.getLoanProductRelatedDetail()).thenReturn(mock(LoanProductRelatedDetail.class));
        return loan;
    }

    private Loan mockLoanForDisbursementCharges(final LoanCharge... charges) {
        final Loan loan = mockLoan(charges);
        final LoanSummary summary = mock(LoanSummary.class);
        final Money feeChargesDueAtDisbursement = Money.of(currency, FEE_AMOUNT);
        when(loan.getOffice()).thenReturn(mock(Office.class));
        when(loan.getSummary()).thenReturn(summary);
        when(summary.getTotalFeeChargesDueAtDisbursement(any(MonetaryCurrency.class))).thenReturn(feeChargesDueAtDisbursement);
        when(loan.getExpectedFirstRepaymentOnDate()).thenReturn(JAN_2);
        for (final LoanCharge charge : charges) {
            when(loan.getActualDisbursementDate(charge)).thenReturn(JAN_1);
        }
        return loan;
    }

    private static LoanDisbursementDetails tranche(final LocalDate date) {
        return new LoanDisbursementDetails(date, date, PRINCIPAL, null, false);
    }

    private static Charge mockDefinition(final Long id) {
        final Charge charge = mock(Charge.class);
        when(charge.getId()).thenReturn(id);
        return charge;
    }

    private LoanCharge mockDisbursementFee(final Charge definition, final boolean amortized) {
        final LoanCharge fee = mock(LoanCharge.class);
        when(fee.getCharge()).thenReturn(definition);
        when(definition.getChargeTimeType()).thenReturn(ChargeTimeType.DISBURSEMENT.getValue());
        when(fee.isWaived()).thenReturn(false);
        when(fee.isFullyPaid()).thenReturn(false);
        when(fee.isSpecifiedDueDate()).thenReturn(false);
        when(fee.isDueAtDownPayment()).thenReturn(false);
        when(fee.getChargePaymentMode()).thenReturn(ChargePaymentMode.REGULAR);
        when(fee.amount()).thenReturn(FEE_AMOUNT);
        when(fee.isAmortized()).thenReturn(amortized);
        return fee;
    }

    private LoanCharge mockDownPaymentFee(final Charge definition, final boolean amortized) {
        final LoanCharge fee = mock(LoanCharge.class);
        when(fee.getCharge()).thenReturn(definition);
        when(definition.getChargeTimeType()).thenReturn(ChargeTimeType.DOWN_PAYMENT.getValue());
        when(fee.isWaived()).thenReturn(false);
        when(fee.isFullyPaid()).thenReturn(false);
        when(fee.isSpecifiedDueDate()).thenReturn(false);
        when(fee.isDueAtDownPayment()).thenReturn(true);
        when(fee.getChargePaymentMode()).thenReturn(ChargePaymentMode.REGULAR);
        when(fee.amount()).thenReturn(FEE_AMOUNT);
        when(fee.isAmortized()).thenReturn(amortized);
        return fee;
    }

    private static LoanCharge mockFee(final Long id, final Charge definition, final LoanDisbursementDetails tranche) {
        final LoanCharge fee = mock(LoanCharge.class);
        when(fee.getId()).thenReturn(id);
        when(fee.getCharge()).thenReturn(definition);
        when(fee.isActive()).thenReturn(true);
        when(fee.isDueAtDownPayment()).thenReturn(true);
        when(fee.getDisbursementDetail()).thenReturn(tranche);
        if (tranche != null) {
            when(fee.getDueLocalDate()).thenReturn(tranche.actualOrExpectedDisbursementDate());
            when(fee.isDownPaymentFeeOf(same(tranche))).thenReturn(true);
        }
        return fee;
    }
}
