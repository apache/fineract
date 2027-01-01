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
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanDeferredChargeTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationIncomeType;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationPeriodType;
import org.apache.fineract.portfolio.loanaccount.data.AmortizationAllocationMappingDTO;
import org.apache.fineract.portfolio.loanaccount.domain.AmortizationType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeWindowHistoryRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanEffectiveRateCalculationRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.domain.DeleteSpecification;

@ExtendWith(MockitoExtension.class)
class LoanDeferredChargeWritePlatformServiceImplTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 1, 15);
    private static final LocalDate DISBURSEMENT_DATE = LocalDate.of(2026, 1, 10);
    private static final LocalDate DUE_DATE = LocalDate.of(2026, 1, 12);
    private static final LocalDate FIRST_REFUND_DATE = LocalDate.of(2026, 1, 11);
    private static final LocalDate SECOND_REFUND_DATE = LocalDate.of(2026, 1, 12);
    private static final LocalDate FUTURE_DUE_DATE = LocalDate.of(2026, 2, 1);
    private static final MonetaryCurrency CURRENCY = new MonetaryCurrency("EUR", 2, null);
    private static final BigDecimal CHARGE_AMOUNT = new BigDecimal("10.00");

    private static MockedStatic<MoneyHelper> moneyHelperMock;
    private static MockedStatic<DateUtils> dateUtilsMock;

    @Mock
    private LoanTransactionRepository loanTransactionRepository;
    @Mock
    private LoanDeferredChargeBalanceRepository deferredChargeBalanceRepository;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private ExternalIdFactory externalIdFactory;
    @Mock
    private LoanJournalEntryPoster journalEntryPoster;
    @Mock
    private LoanAmortizationAllocationService loanAmortizationAllocationService;
    @Mock
    private LoanAmortizationAllocationMappingRepository loanAmortizationAllocationMappingRepository;
    @Mock
    private LoanDeferredChargeWindowHistoryRepository loanDeferredChargeWindowHistoryRepository;
    @Mock
    private LoanEffectiveRateCalculationRepository loanEffectiveRateCalculationRepository;

    @InjectMocks
    private LoanDeferredChargeWritePlatformServiceImpl underTest;

    private Loan loan;

    @BeforeAll
    static void setUpStatics() {
        moneyHelperMock = mockStatic(MoneyHelper.class);
        moneyHelperMock.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        moneyHelperMock.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));
        dateUtilsMock = mockStatic(DateUtils.class, CALLS_REAL_METHODS);
        dateUtilsMock.when(DateUtils::getBusinessLocalDate).thenReturn(BUSINESS_DATE);
    }

    @AfterAll
    static void tearDownStatics() {
        moneyHelperMock.close();
        dateUtilsMock.close();
    }

    @BeforeEach
    void setUpLoan() {
        loan = mock(Loan.class);
        final Office office = mock(Office.class);
        lenient().when(loan.getCurrency()).thenReturn(CURRENCY);
        lenient().when(loan.getOffice()).thenReturn(office);
        lenient().when(externalIdFactory.create()).thenReturn(ExternalId.empty());
        lenient().when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(deferredChargeBalanceRepository.saveAndFlush(any(LoanDeferredChargeBalance.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createsDeferredChargeAndBalanceForDisbursementCharge() {
        final LoanCharge loanCharge = amortizedCharge(1L, false, null, ChargeAmortizationPeriodType.FULL_LOAN_TERM, null);

        underTest.createForEffectiveCharge(loan, loanCharge, DISBURSEMENT_DATE);

        final LoanTransaction transaction = captureSavedTransaction();
        assertThat(transaction.getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE);
        assertThat(transaction.getAmount()).isEqualByComparingTo(CHARGE_AMOUNT);
        assertThat(transaction.getTransactionDate()).isEqualTo(DISBURSEMENT_DATE);
        verify(loan).addLoanTransaction(transaction);

        final LoanDeferredChargeBalance balance = captureSavedBalance();
        assertThat(balance.getLoan()).isSameAs(loan);
        assertThat(balance.getLoanCharge()).isSameAs(loanCharge);
        assertThat(balance.getLoanTransaction()).isSameAs(transaction);
        assertThat(balance.getDate()).isEqualTo(DISBURSEMENT_DATE);
        assertThat(balance.getAmount()).isEqualByComparingTo(CHARGE_AMOUNT);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(CHARGE_AMOUNT);
        assertThat(balance.getPeriodType()).isEqualTo(ChargeAmortizationPeriodType.FULL_LOAN_TERM);
        assertThat(balance.getWindowEndDate()).isNull();
        verify(businessEventNotifierService).notifyPostBusinessEvent(any(LoanDeferredChargeTransactionCreatedBusinessEvent.class));
        verify(journalEntryPoster).postJournalEntriesForLoanTransaction(transaction, false, false);
    }

    @Test
    void createsOneBalancePerTrancheCharge() {
        final LoanCharge firstTrancheCharge = amortizedCharge(11L, false, null, ChargeAmortizationPeriodType.NUMBER_OF_DAYS, 30);
        final LoanCharge secondTrancheCharge = amortizedCharge(12L, false, null, ChargeAmortizationPeriodType.NUMBER_OF_DAYS, 30);

        underTest.createForEffectiveCharge(loan, firstTrancheCharge, DISBURSEMENT_DATE);
        underTest.createForEffectiveCharge(loan, secondTrancheCharge, BUSINESS_DATE);

        final ArgumentCaptor<LoanDeferredChargeBalance> balanceCaptor = ArgumentCaptor.forClass(LoanDeferredChargeBalance.class);
        verify(deferredChargeBalanceRepository, org.mockito.Mockito.times(2)).saveAndFlush(balanceCaptor.capture());
        assertThat(balanceCaptor.getAllValues()).extracting(LoanDeferredChargeBalance::getLoanCharge).containsExactly(firstTrancheCharge,
                secondTrancheCharge);
        assertThat(balanceCaptor.getAllValues()).extracting(LoanDeferredChargeBalance::getWindowEndDate)
                .containsExactly(DISBURSEMENT_DATE.plusDays(30), BUSINESS_DATE.plusDays(30));
    }

    @Test
    void createsDeferredChargeForSpecifiedDueDateOnOrBeforeBusinessDate() {
        final LoanCharge loanCharge = amortizedCharge(2L, true, DUE_DATE, ChargeAmortizationPeriodType.FULL_LOAN_TERM, null);

        underTest.createForEffectiveCharge(loan, loanCharge, DUE_DATE);

        final LoanTransaction transaction = captureSavedTransaction();
        assertThat(transaction.getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE);
        assertThat(transaction.getTransactionDate()).isEqualTo(DUE_DATE);
        verify(deferredChargeBalanceRepository).saveAndFlush(any(LoanDeferredChargeBalance.class));
    }

    @Test
    void createsSpecifiedDueDateChargeDueAfterBusinessDateWhenTransactionDateIsEventDate() {
        final LoanCharge loanCharge = amortizedCharge(30L, true, FUTURE_DUE_DATE, ChargeAmortizationPeriodType.FULL_LOAN_TERM, null);

        underTest.createForEffectiveCharge(loan, loanCharge, BUSINESS_DATE);

        final LoanTransaction transaction = captureSavedTransaction();
        assertThat(transaction.getTransactionDate()).isEqualTo(BUSINESS_DATE);
        verify(deferredChargeBalanceRepository).saveAndFlush(any(LoanDeferredChargeBalance.class));
    }

    @Test
    void skipsFutureSpecifiedDueDateCharge() {
        final LoanCharge loanCharge = amortizedCharge(3L, true, FUTURE_DUE_DATE, ChargeAmortizationPeriodType.FULL_LOAN_TERM, null);

        underTest.createForEffectiveCharge(loan, loanCharge, FUTURE_DUE_DATE);

        verify(loanTransactionRepository, never()).saveAndFlush(any());
        verify(deferredChargeBalanceRepository, never()).saveAndFlush(any());
        verify(businessEventNotifierService, never()).notifyPostBusinessEvent(any());
    }

    @Test
    void skipsWhenLoanChargedOff() {
        when(loan.isChargedOff()).thenReturn(true);
        final LoanCharge loanCharge = amortizedCharge(8L, true, DUE_DATE, ChargeAmortizationPeriodType.FULL_LOAN_TERM, null);

        underTest.createForEffectiveCharge(loan, loanCharge, DUE_DATE);

        verify(loanTransactionRepository, never()).saveAndFlush(any());
        verify(deferredChargeBalanceRepository, never()).saveAndFlush(any());
        verify(businessEventNotifierService, never()).notifyPostBusinessEvent(any());
    }

    @Test
    void skipsNonAmortizedCharge() {
        final LoanCharge loanCharge = mock(LoanCharge.class);
        when(loanCharge.isAmortized()).thenReturn(false);

        underTest.createForEffectiveCharge(loan, loanCharge, DISBURSEMENT_DATE);

        verify(loanTransactionRepository, never()).saveAndFlush(any());
        verify(deferredChargeBalanceRepository, never()).saveAndFlush(any());
    }

    @Test
    void skipsWaivedSpecifiedDueDateCharge() {
        final LoanCharge loanCharge = amortizedCharge(7L, true, DUE_DATE, ChargeAmortizationPeriodType.FULL_LOAN_TERM, null);
        when(loanCharge.isWaived()).thenReturn(true);

        underTest.createForEffectiveCharge(loan, loanCharge, DUE_DATE);

        verify(loanTransactionRepository, never()).saveAndFlush(any());
        verify(deferredChargeBalanceRepository, never()).saveAndFlush(any());
        verify(businessEventNotifierService, never()).notifyPostBusinessEvent(any());
    }

    @Test
    void skipsWhenNonDeletedBalanceAlreadyExists() {
        final LoanCharge loanCharge = amortizedCharge(4L, false, null, ChargeAmortizationPeriodType.FULL_LOAN_TERM, null);
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalse(4L))
                .thenReturn(Optional.of(new LoanDeferredChargeBalance()));

        underTest.createForEffectiveCharge(loan, loanCharge, DISBURSEMENT_DATE);

        verify(loanTransactionRepository, never()).saveAndFlush(any());
        verify(deferredChargeBalanceRepository, never()).saveAndFlush(any());
    }

    @Test
    void skipsWhenClosedBalanceAlreadyExists() {
        final LoanCharge loanCharge = amortizedCharge(8L, false, null, ChargeAmortizationPeriodType.FULL_LOAN_TERM, null);
        final LoanDeferredChargeBalance closedBalance = new LoanDeferredChargeBalance();
        closedBalance.setClosed(true);
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalse(8L)).thenReturn(Optional.of(closedBalance));

        underTest.createForEffectiveCharge(loan, loanCharge, DISBURSEMENT_DATE);

        verify(loanTransactionRepository, never()).saveAndFlush(any());
        verify(deferredChargeBalanceRepository, never()).saveAndFlush(any());
    }

    @Test
    void createDueSpecifiedDueDateDeferralsCreatesNotYetDueChargeOnAsOfDateWhenRequested() {
        final LoanCharge dueCharge = amortizedCharge(31L, true, DUE_DATE, ChargeAmortizationPeriodType.FULL_LOAN_TERM, null);
        final LoanCharge futureCharge = amortizedCharge(32L, true, FUTURE_DUE_DATE, ChargeAmortizationPeriodType.FULL_LOAN_TERM, null);
        when(dueCharge.isActive()).thenReturn(true);
        when(futureCharge.isActive()).thenReturn(true);
        when(loan.getCharges()).thenReturn(List.of(dueCharge, futureCharge));

        underTest.createDueSpecifiedDueDateDeferrals(loan, BUSINESS_DATE, true);

        final ArgumentCaptor<LoanTransaction> transactionCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository, org.mockito.Mockito.times(2)).saveAndFlush(transactionCaptor.capture());
        assertThat(transactionCaptor.getAllValues()).extracting(LoanTransaction::getTransactionDate).containsExactly(DUE_DATE,
                BUSINESS_DATE);
    }

    @Test
    void createDueSpecifiedDueDateDeferralsLeavesNotYetDueChargeUntilDueWhenNotRequested() {
        final LoanCharge futureCharge = amortizedCharge(33L, true, FUTURE_DUE_DATE, ChargeAmortizationPeriodType.FULL_LOAN_TERM, null);
        when(futureCharge.isActive()).thenReturn(true);
        when(loan.getCharges()).thenReturn(List.of(futureCharge));

        underTest.createDueSpecifiedDueDateDeferrals(loan, BUSINESS_DATE, false);

        verify(loanTransactionRepository, never()).saveAndFlush(any());
        verify(deferredChargeBalanceRepository, never()).saveAndFlush(any());
    }

    @Test
    void createDueSpecifiedDueDateDeferralsSkipsNotYetDueChargeSubmittedAfterAsOfDate() {
        final LoanCharge laterCharge = amortizedCharge(34L, true, FUTURE_DUE_DATE, ChargeAmortizationPeriodType.FULL_LOAN_TERM, null);
        when(laterCharge.isActive()).thenReturn(true);
        when(laterCharge.getSubmittedOnDate()).thenReturn(BUSINESS_DATE.plusDays(3));
        when(loan.getCharges()).thenReturn(List.of(laterCharge));

        underTest.createDueSpecifiedDueDateDeferrals(loan, BUSINESS_DATE, true, true);

        verify(loanTransactionRepository, never()).saveAndFlush(any());
        verify(deferredChargeBalanceRepository, never()).saveAndFlush(any());
    }

    @Test
    void createDueSpecifiedDueDateDeferralsCreatesNotYetDueChargeSubmittedAfterAsOfDateWhenSkipIsNotRequested() {
        final LoanCharge laterCharge = amortizedCharge(35L, true, FUTURE_DUE_DATE, ChargeAmortizationPeriodType.FULL_LOAN_TERM, null);
        when(laterCharge.isActive()).thenReturn(true);
        lenient().when(laterCharge.getSubmittedOnDate()).thenReturn(BUSINESS_DATE.plusDays(3));
        when(loan.getCharges()).thenReturn(List.of(laterCharge));

        underTest.createDueSpecifiedDueDateDeferrals(loan, BUSINESS_DATE, true);

        final ArgumentCaptor<LoanTransaction> transactionCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(transactionCaptor.capture());
        assertThat(transactionCaptor.getValue().getTransactionDate()).isEqualTo(BUSINESS_DATE);
    }

    @Test
    void resetBalanceDeletesAllBalancesForLoan() {
        underTest.resetBalance(99L);

        final InOrder order = inOrder(loanDeferredChargeWindowHistoryRepository, loanEffectiveRateCalculationRepository,
                deferredChargeBalanceRepository);
        order.verify(loanDeferredChargeWindowHistoryRepository).deleteByLoanId(99L);
        order.verify(loanEffectiveRateCalculationRepository).deletePeriodsByLoanId(99L);
        order.verify(loanEffectiveRateCalculationRepository).deleteChargesByLoanId(99L);
        order.verify(loanEffectiveRateCalculationRepository).deleteByLoanId(99L);
        order.verify(deferredChargeBalanceRepository)
                .delete(org.mockito.ArgumentMatchers.<DeleteSpecification<LoanDeferredChargeBalance>>any());
    }

    @Test
    void reverseForLoanChargeReversesTheDeferredChargeAndSoftDeletesTheBalance() {
        final LoanTransaction deferredCharge = LoanTransaction.deferredCharge(loan, Money.of(CURRENCY, CHARGE_AMOUNT), DISBURSEMENT_DATE,
                ExternalId.empty());
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoanTransaction(deferredCharge);
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalse(5L)).thenReturn(Optional.of(balance));

        final Optional<LoanTransaction> reversed = underTest.reverseForLoanCharge(5L);

        assertThat(reversed).containsSame(deferredCharge);
        assertThat(deferredCharge.isReversed()).isTrue();
        assertThat(balance.isDeleted()).isTrue();
        verify(deferredChargeBalanceRepository).saveAndFlush(balance);
    }

    @Test
    void reverseForLoanChargeReversesAClosedBalance() {
        final LoanTransaction deferredCharge = LoanTransaction.deferredCharge(loan, Money.of(CURRENCY, CHARGE_AMOUNT), DISBURSEMENT_DATE,
                ExternalId.empty());
        final LoanDeferredChargeBalance closedBalance = new LoanDeferredChargeBalance();
        closedBalance.setLoanTransaction(deferredCharge);
        closedBalance.setClosed(true);
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalse(9L)).thenReturn(Optional.of(closedBalance));

        final Optional<LoanTransaction> reversed = underTest.reverseForLoanCharge(9L);

        assertThat(reversed).containsSame(deferredCharge);
        assertThat(deferredCharge.isReversed()).isTrue();
        assertThat(closedBalance.isDeleted()).isTrue();
        verify(deferredChargeBalanceRepository).saveAndFlush(closedBalance);
    }

    @Test
    void reverseForLoanChargeDoesNothingWithoutANonDeletedBalance() {
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalse(6L)).thenReturn(Optional.empty());

        assertThat(underTest.reverseForLoanCharge(6L)).isEmpty();

        verify(deferredChargeBalanceRepository, never()).saveAndFlush(any());
    }

    @Test
    void amortizedWaiveStoresTheRecognizedLossAndTheStillDeferredPart() {
        final LoanCharge loanCharge = amortizedCharge(20L, true, DUE_DATE, ChargeAmortizationPeriodType.NUMBER_OF_DAYS, 10);
        when(loanCharge.getLoan()).thenReturn(loan);
        when(loanCharge.isPenaltyCharge()).thenReturn(false);
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        when(deferredCharge.getId()).thenReturn(100L);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setUnrecognizedAmount(new BigDecimal("7.00"));
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalseAndClosedFalse(20L)).thenReturn(Optional.of(balance));
        when(loan.getId()).thenReturn(1L);
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(100L, 1L)).thenReturn(new BigDecimal("3.00"));
        when(loanTransactionRepository.findAdjustments(deferredCharge)).thenReturn(List.of());
        final LoanTransaction waive = LoanTransaction.waiveLoanCharge(loan, loan.getOffice(), Money.of(CURRENCY, CHARGE_AMOUNT), DUE_DATE,
                Money.of(CURRENCY, CHARGE_AMOUNT), Money.zero(CURRENCY), null, ExternalId.empty());
        waive.updateOutstandingLoanBalance(new BigDecimal("1000.00"));

        underTest.applyChargeLifecycleAdjustment(loanCharge, waive, CHARGE_AMOUNT);

        assertThat(waive.getFeeChargesPortion()).isEqualByComparingTo("3.00");
        assertThat(waive.getUnrecognizedIncomePortion()).isEqualByComparingTo("7.00");
        assertThat(waive.getOutstandingLoanBalance()).isEqualByComparingTo("1000.00");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("7.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("0.00");
        assertThat(waive.getLoanTransactionRelations())
                .anyMatch(relation -> LoanTransactionRelationTypeEnum.ADJUSTMENT.equals(relation.getRelationType()));
    }

    @Test
    void amortizedChargeRefundStoresTheStillDeferredPartAndKeepsRecognizedIncome() {
        final LoanCharge loanCharge = amortizedCharge(24L, true, DUE_DATE, ChargeAmortizationPeriodType.NUMBER_OF_DAYS, 10);
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        when(deferredCharge.getId()).thenReturn(109L);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanCharge(loanCharge);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setUnrecognizedAmount(new BigDecimal("7.00"));
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalseAndClosedFalse(24L)).thenReturn(Optional.of(balance));
        when(loan.getId()).thenReturn(1L);
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(109L, 1L)).thenReturn(new BigDecimal("3.00"));
        stubRecognizedIncome(109L, recognized(DUE_DATE.minusDays(1), "3.00"));
        final LoanTransaction refund = chargeRefund(70L, "4.00", DUE_DATE);

        underTest.applyChargeRefund(loanCharge, refund);

        assertThat(refund.getUnrecognizedIncomePortion()).isEqualByComparingTo("1.00");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("1.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("6.00");
    }

    @Test
    void applyChargeLifecycleAdjustmentUpdatesBalanceAndLinksAdjustment() {
        final LoanCharge loanCharge = amortizedCharge(20L, true, DUE_DATE, ChargeAmortizationPeriodType.NUMBER_OF_DAYS, 10);
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        when(deferredCharge.getId()).thenReturn(100L);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setUnrecognizedAmount(CHARGE_AMOUNT);
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalseAndClosedFalse(20L)).thenReturn(Optional.of(balance));
        when(loan.getId()).thenReturn(1L);
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(100L, 1L)).thenReturn(BigDecimal.ZERO);

        final LoanTransaction waive = mock(LoanTransaction.class);
        final Set<LoanTransactionRelation> waiveRelations = new HashSet<>();
        when(waive.getLoanTransactionRelations()).thenReturn(waiveRelations);

        underTest.applyChargeLifecycleAdjustment(loanCharge, waive, new BigDecimal("4.00"));

        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("4.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("6.00");
        assertThat(waiveRelations).hasSize(1);
        verify(deferredChargeBalanceRepository).saveAndFlush(balance);
    }

    @Test
    void applyChargeLifecycleAdjustmentUsesAlreadyAmortizedInUnrecognizedFormula() {
        final LoanCharge loanCharge = amortizedCharge(22L, true, DUE_DATE, ChargeAmortizationPeriodType.FULL_LOAN_TERM, null);
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        when(deferredCharge.getId()).thenReturn(101L);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setUnrecognizedAmount(new BigDecimal("6.00"));
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalseAndClosedFalse(22L)).thenReturn(Optional.of(balance));
        when(loan.getId()).thenReturn(1L);
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(101L, 1L)).thenReturn(new BigDecimal("4.00"));

        final LoanTransaction waive = mock(LoanTransaction.class);
        when(waive.getLoanTransactionRelations()).thenReturn(new java.util.HashSet<>());

        underTest.applyChargeLifecycleAdjustment(loanCharge, waive, new BigDecimal("7.00"));

        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("7.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void applyChargeLifecycleAdjustmentIsNoOpWithoutOpenBalance() {
        final LoanCharge loanCharge = amortizedCharge(21L, true, DUE_DATE, ChargeAmortizationPeriodType.FULL_LOAN_TERM, null);
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalseAndClosedFalse(21L)).thenReturn(Optional.empty());
        final LoanTransaction waive = mock(LoanTransaction.class);

        underTest.applyChargeLifecycleAdjustment(loanCharge, waive, new BigDecimal("4.00"));

        verify(deferredChargeBalanceRepository, never()).saveAndFlush(any());
        verify(waive, never()).getLoanTransactionRelations();
    }

    @Test
    void applyChargeLifecycleAdjustmentIsNoOpWhenChargeNotAmortized() {
        final LoanCharge loanCharge = mock(LoanCharge.class);
        when(loanCharge.isAmortized()).thenReturn(false);
        final LoanTransaction waive = mock(LoanTransaction.class);

        underTest.applyChargeLifecycleAdjustment(loanCharge, waive, new BigDecimal("4.00"));

        verify(deferredChargeBalanceRepository, never()).findByLoanChargeIdAndDeletedFalseAndClosedFalse(any());
        verify(deferredChargeBalanceRepository, never()).saveAndFlush(any());
    }

    @Test
    void restoreChargeLifecycleAdjustmentRestoresAmountAdjustmentAndUnrecognized() {
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        when(deferredCharge.getId()).thenReturn(102L);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        final LoanTransaction lifecycleTxn = mock(LoanTransaction.class);
        when(lifecycleTxn.getId()).thenReturn(77L);
        when(lifecycleTxn.deferredChargeLifecycleAdjustmentAmount(any())).thenReturn(new BigDecimal("4.00"));
        when(deferredChargeBalanceRepository.findBalancesForAdjustment(77L)).thenReturn(List.of(balance));
        when(loan.getId()).thenReturn(1L);
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(102L, 1L)).thenReturn(new BigDecimal("4.00"));

        underTest.restoreChargeLifecycleAdjustment(lifecycleTxn);

        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("0.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("6.00");
        verify(deferredChargeBalanceRepository).saveAndFlush(balance);
    }

    @Test
    void applyChargeLifecycleAdjustmentForWaiveDatedAfterChargeOffUsesOpenLoanPath() {
        final LoanCharge loanCharge = amortizedCharge(23L, true, DUE_DATE, ChargeAmortizationPeriodType.NUMBER_OF_DAYS, 10);
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        when(deferredCharge.getId()).thenReturn(108L);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setAmountAdjustment(BigDecimal.ZERO);
        balance.setUnrecognizedAmount(new BigDecimal("10.00"));
        balance.setChargedOffAmount(BigDecimal.ZERO);
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalseAndClosedFalse(23L)).thenReturn(Optional.of(balance));
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getId()).thenReturn(1L);
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(108L, 1L)).thenReturn(BigDecimal.ZERO);
        final LoanTransaction waive = mock(LoanTransaction.class);
        when(waive.isChargesWaiver()).thenReturn(true);
        when(waive.getLoanTransactionRelations()).thenReturn(new java.util.HashSet<>());

        underTest.applyChargeLifecycleAdjustment(loanCharge, waive, new BigDecimal("10.00"), true);

        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("10.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(deferredChargeBalanceRepository).saveAndFlush(balance);
    }

    @Test
    void applyChargeLifecycleAdjustmentForWaiveAfterChargeOffIsNoOpWhenChargeOffStillIncludesTheFee() {
        final LoanCharge loanCharge = amortizedCharge(27L, true, DUE_DATE, ChargeAmortizationPeriodType.NUMBER_OF_DAYS, 10);
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setAmountAdjustment(BigDecimal.ZERO);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(BigDecimal.ZERO);
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalseAndClosedFalse(27L)).thenReturn(Optional.of(balance));
        when(loan.isChargedOff()).thenReturn(true);
        final LoanTransaction waive = mock(LoanTransaction.class);
        when(waive.isChargesWaiver()).thenReturn(true);

        underTest.applyChargeLifecycleAdjustment(loanCharge, waive, new BigDecimal("10.00"), false);

        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(deferredChargeBalanceRepository, never()).saveAndFlush(balance);
    }

    @Test
    void applyChargeLifecycleAdjustmentForWaiveDatedBeforeChargeOffUsesOpenLoanPath() {
        final LoanCharge loanCharge = amortizedCharge(25L, true, DUE_DATE, ChargeAmortizationPeriodType.NUMBER_OF_DAYS, 10);
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        when(deferredCharge.getId()).thenReturn(106L);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setAmountAdjustment(BigDecimal.ZERO);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("7.00"));
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalseAndClosedFalse(25L)).thenReturn(Optional.of(balance));
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getId()).thenReturn(1L);
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(106L, 1L)).thenReturn(new BigDecimal("3.00"));
        final LoanTransaction waive = mock(LoanTransaction.class);
        when(waive.isChargesWaiver()).thenReturn(true);
        when(waive.getLoanTransactionRelations()).thenReturn(new java.util.HashSet<>());

        underTest.applyChargeLifecycleAdjustment(loanCharge, waive, new BigDecimal("10.00"), true);

        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("10.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(deferredChargeBalanceRepository).saveAndFlush(balance);
    }

    @Test
    void applyChargeLifecycleAdjustmentForWaiveDatedOnChargeOffDateUsesOpenLoanPathAndLinksAdjustment() {
        final LoanCharge loanCharge = amortizedCharge(26L, true, DUE_DATE, ChargeAmortizationPeriodType.NUMBER_OF_DAYS, 10);
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        when(deferredCharge.getId()).thenReturn(107L);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setAmountAdjustment(BigDecimal.ZERO);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("9.00"));
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalseAndClosedFalse(26L)).thenReturn(Optional.of(balance));
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getId()).thenReturn(1L);
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(107L, 1L)).thenReturn(new BigDecimal("1.00"));
        final LoanTransaction waive = mock(LoanTransaction.class);
        when(waive.isChargesWaiver()).thenReturn(true);
        final Set<LoanTransactionRelation> waiveRelations = new HashSet<>();
        when(waive.getLoanTransactionRelations()).thenReturn(waiveRelations);

        underTest.applyChargeLifecycleAdjustment(loanCharge, waive, new BigDecimal("10.00"), true);

        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("10.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(waiveRelations).hasSize(1);
        verify(deferredChargeBalanceRepository).saveAndFlush(balance);
    }

    @Test
    void applyChargeLifecycleAdjustmentForWaiveDatedOnOrBeforeChargeOffIsNoOpWhenChargeOffStillIncludesTheFee() {
        final LoanCharge loanCharge = amortizedCharge(29L, true, DUE_DATE, ChargeAmortizationPeriodType.NUMBER_OF_DAYS, 10);
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setAmountAdjustment(BigDecimal.ZERO);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(BigDecimal.ZERO);
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalseAndClosedFalse(29L)).thenReturn(Optional.of(balance));
        when(loan.isChargedOff()).thenReturn(true);
        final LoanTransaction waive = mock(LoanTransaction.class);
        when(waive.isChargesWaiver()).thenReturn(true);

        underTest.applyChargeLifecycleAdjustment(loanCharge, waive, new BigDecimal("10.00"), false);

        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(deferredChargeBalanceRepository, never()).saveAndFlush(balance);
    }

    @Test
    void applyChargeLifecycleAdjustmentAfterChargeOffReducesChargedOffAndGrowsAdjustment() {
        final LoanCharge loanCharge = amortizedCharge(24L, true, DUE_DATE, ChargeAmortizationPeriodType.NUMBER_OF_DAYS, 10);
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        when(deferredCharge.getId()).thenReturn(103L);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("7.00"));
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalseAndClosedFalse(24L)).thenReturn(Optional.of(balance));
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getChargedOffOnDate()).thenReturn(DUE_DATE);
        when(loan.getId()).thenReturn(1L);
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(103L, 1L)).thenReturn(new BigDecimal("10.00"));
        stubChargeOffReleaseMapping(103L, 1L, new BigDecimal("7.00"));
        final LoanTransaction adjust = mock(LoanTransaction.class);
        when(adjust.isChargesWaiver()).thenReturn(false);
        when(adjust.isChargeAdjustment()).thenReturn(true);
        when(adjust.getTransactionDate()).thenReturn(DUE_DATE);
        final Set<LoanTransactionRelation> adjustRelations = new HashSet<>();
        when(adjust.getLoanTransactionRelations()).thenReturn(adjustRelations);

        underTest.applyChargeLifecycleAdjustment(loanCharge, adjust, new BigDecimal("4.00"));

        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("4.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("3.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("0.00");
        assertThat(adjustRelations).hasSize(1);
        verify(deferredChargeBalanceRepository).saveAndFlush(balance);
    }

    @Test
    void applyChargeLifecycleAdjustmentAfterChargeOffAboveChargedOffAmountKeepsTotalEqualToDeferredAmount() {
        final LoanCharge loanCharge = amortizedCharge(24L, true, DUE_DATE, ChargeAmortizationPeriodType.NUMBER_OF_DAYS, 10);
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        when(deferredCharge.getId()).thenReturn(103L);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("7.00"));
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalseAndClosedFalse(24L)).thenReturn(Optional.of(balance));
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getChargedOffOnDate()).thenReturn(DUE_DATE);
        when(loan.getId()).thenReturn(1L);
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(103L, 1L)).thenReturn(new BigDecimal("10.00"));
        stubChargeOffReleaseMapping(103L, 1L, new BigDecimal("7.00"));
        final LoanTransaction adjust = mock(LoanTransaction.class);
        when(adjust.isChargesWaiver()).thenReturn(false);
        when(adjust.isChargeAdjustment()).thenReturn(true);
        when(adjust.getTransactionDate()).thenReturn(DUE_DATE);
        final Set<LoanTransactionRelation> adjustRelations = new HashSet<>();
        when(adjust.getLoanTransactionRelations()).thenReturn(adjustRelations);

        underTest.applyChargeLifecycleAdjustment(loanCharge, adjust, CHARGE_AMOUNT);

        // Recognized 3 + charged off -3 + adjusted 10 = 10.
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("10.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("-3.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("0.00");
        assertThat(adjustRelations).hasSize(1);
        verify(deferredChargeBalanceRepository).saveAndFlush(balance);
    }

    @Test
    void restoreChargeLifecycleAdjustmentAfterChargeOffRestoresChargedOff() {
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        when(deferredCharge.getId()).thenReturn(104L);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("3.00"));
        final LoanTransaction lifecycleTxn = mock(LoanTransaction.class);
        when(lifecycleTxn.getId()).thenReturn(78L);
        when(lifecycleTxn.deferredChargeLifecycleAdjustmentAmount(any())).thenReturn(new BigDecimal("4.00"));
        when(deferredChargeBalanceRepository.findBalancesForAdjustment(78L)).thenReturn(List.of(balance));
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getId()).thenReturn(1L);
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(104L, 1L)).thenReturn(new BigDecimal("10.00"));
        stubChargeOffReleaseMapping(104L, 1L, new BigDecimal("7.00"));

        underTest.restoreChargeLifecycleAdjustment(lifecycleTxn);

        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("0.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("7.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("0.00");
        verify(deferredChargeBalanceRepository).saveAndFlush(balance);
    }

    @Test
    void restoreChargeLifecycleAdjustmentAfterChargeOffWhenAdjustmentExceededChargedOff() {
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        when(deferredCharge.getId()).thenReturn(105L);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("-3.00"));
        final LoanTransaction lifecycleTxn = mock(LoanTransaction.class);
        when(lifecycleTxn.getId()).thenReturn(79L);
        when(lifecycleTxn.deferredChargeLifecycleAdjustmentAmount(any())).thenReturn(new BigDecimal("10.00"));
        when(deferredChargeBalanceRepository.findBalancesForAdjustment(79L)).thenReturn(List.of(balance));
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getId()).thenReturn(1L);
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(105L, 1L)).thenReturn(new BigDecimal("10.00"));
        stubChargeOffReleaseMapping(105L, 1L, new BigDecimal("7.00"));

        underTest.restoreChargeLifecycleAdjustment(lifecycleTxn);

        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("0.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("7.00");
    }

    @Test
    void createForEffectiveChargeMovesEarlierChargeAdjustmentToDeferredIncome() {
        final LoanTransaction adjustment = deferWithEarlierChargeAdjustment(false);

        final LoanDeferredChargeBalance balance = lastSavedBalance();
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("4.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("6.00");
        assertThat(adjustment.getLoanTransactionRelations())
                .anyMatch(relation -> LoanTransactionRelationTypeEnum.ADJUSTMENT.equals(relation.getRelationType()));
        verify(journalEntryPoster).repostJournalEntriesForLoanTransaction(adjustment);
        // The amortization is calculated on the event, thus the adjustment must be applied first.
        final org.mockito.InOrder order = org.mockito.Mockito.inOrder(journalEntryPoster, businessEventNotifierService);
        order.verify(journalEntryPoster).repostJournalEntriesForLoanTransaction(adjustment);
        order.verify(businessEventNotifierService).notifyPostBusinessEvent(any(LoanDeferredChargeTransactionCreatedBusinessEvent.class));
    }

    @Test
    void createForEffectiveChargeKeepsEarlierChargeAdjustmentOnFeeIncomeWhenAccountingIsClosed() {
        final LoanTransaction adjustment = deferWithEarlierChargeAdjustment(true);

        assertThat(lastSavedBalance().getUnrecognizedAmount()).isEqualByComparingTo(CHARGE_AMOUNT);
        assertThat(adjustment.getLoanTransactionRelations())
                .noneMatch(relation -> LoanTransactionRelationTypeEnum.ADJUSTMENT.equals(relation.getRelationType()));
        verify(journalEntryPoster, never()).repostJournalEntriesForLoanTransaction(any());
    }

    @Test
    void applyFeeRefundPostsTheJournalEntriesAgainWhenTheReplayPostedThemWithoutTheSplit() {
        final LoanDeferredChargeBalance balance = downPaymentFeeBalance("0.00", "9.00");
        final LoanTransaction feeRefund = feeRefund(60L, "2.50");
        when(journalEntryPoster.hasJournalEntries(feeRefund)).thenReturn(true);

        underTest.applyFeeRefund(feeRefund);

        assertThat(feeRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("1.50");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("1.50");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("7.50");
        verify(journalEntryPoster).repostJournalEntriesForLoanTransaction(feeRefund);
    }

    @Test
    void applyFeeRefundPostsTheJournalEntriesAgainForFullyRecognizedInterestIncome() {
        final LoanDeferredChargeBalance balance = downPaymentFeeBalance("0.00", "0.00");
        when(balance.getLoanCharge().getAmortizationIncomeType()).thenReturn(ChargeAmortizationIncomeType.INTEREST);
        final LoanTransaction feeRefund = feeRefund(60L, "0.50");
        when(journalEntryPoster.hasJournalEntries(feeRefund)).thenReturn(true);

        underTest.applyFeeRefund(feeRefund);

        assertThat(feeRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("0.00");
        verify(journalEntryPoster).repostJournalEntriesForLoanTransaction(feeRefund);
    }

    @Test
    void applyFeeRefundLeavesThePostingToTheCallerWhenNothingIsPostedYet() {
        downPaymentFeeBalance("0.00", "9.00");
        final LoanTransaction feeRefund = feeRefund(60L, "2.50");

        underTest.applyFeeRefund(feeRefund);

        assertThat(feeRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("1.50");
        verify(journalEntryPoster, never()).repostJournalEntriesForLoanTransaction(any());
    }

    @Test
    void feeRefundDatedBeforeTheChargeOffCancelsChargedOffAmountAboveTheIncomeRecognizedBeforeItsDate() {
        final LoanDeferredChargeBalance balance = chargedOffDownPaymentFeeBalance(DUE_DATE.plusDays(2));
        stubChargeOffReleaseMapping(150L, 1L, new BigDecimal("6.00"));
        final LoanTransaction feeRefund = feeRefund(60L, "4.00");

        underTest.applyFeeRefund(feeRefund);

        assertThat(feeRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("3.00");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("3.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("3.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void chargeRefundDatedBeforeTheChargeOffCancelsChargedOffAmountAboveTheIncomeRecognizedBeforeItsDate() {
        final LoanDeferredChargeBalance balance = refundableChargeBalance();
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("5.83"));
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getChargedOffOnDate()).thenReturn(SECOND_REFUND_DATE);
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(151L, 1L)).thenReturn(CHARGE_AMOUNT);
        stubChargeOffReleaseMapping(151L, 1L, new BigDecimal("5.83"));

        final LoanTransaction refund = refundCharge(balance, 70L, "3.00", FIRST_REFUND_DATE);

        assertThat(refund.getUnrecognizedIncomePortion()).isEqualByComparingTo("2.00");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("2.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("3.83");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void feeRefundMadeOnTheChargeOffDateAfterTheChargeOffIsTakenFromIncomeOnly() {
        final LoanDeferredChargeBalance balance = chargedOffDownPaymentFeeBalance(DUE_DATE);
        final LoanTransaction feeRefund = feeRefund(60L, "4.00");

        underTest.applyFeeRefund(feeRefund);

        assertThat(feeRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("0.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("6.00");
    }

    @Test
    void reapplyFeeRefundReplacesTheEarlierShareWhenTheReplayChangedTheAmount() {
        final LoanDeferredChargeBalance balance = downPaymentFeeBalance("0.00", "9.00");
        final LoanTransaction oldFeeRefund = feeRefund(60L, "4.00");
        underTest.applyFeeRefund(oldFeeRefund);
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("3.00");
        final LoanTransaction newFeeRefund = replay(oldFeeRefund, 61L, "6.00");
        when(deferredChargeBalanceRepository.findBalancesForAdjustment(60L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(balance.getLoanTransaction())).thenReturn(List.of());
        when(journalEntryPoster.hasJournalEntries(newFeeRefund)).thenReturn(true);

        underTest.reapplyFeeRefund(oldFeeRefund, newFeeRefund);

        assertThat(newFeeRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("5.00");
        assertThat(newFeeRefund.deferredChargeLifecycleAdjustmentAmount(balance.getLoanCharge())).isEqualByComparingTo("5.00");
        assertThat(newFeeRefund.getLoanTransactionRelations())
                .filteredOn(relation -> LoanTransactionRelationTypeEnum.ADJUSTMENT.equals(relation.getRelationType())).hasSize(1);
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("5.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("4.00");
        verify(journalEntryPoster).repostJournalEntriesForLoanTransaction(newFeeRefund);
    }

    @Test
    void reapplyFeeRefundKeepsTheOtherFeeRefundWhenOneIsReversed() {
        final LoanDeferredChargeBalance balance = downPaymentFeeBalance("0.00", "9.00");
        final LoanTransaction reversedFeeRefund = feeRefund(60L, "4.00");
        underTest.applyFeeRefund(reversedFeeRefund);
        final LoanTransaction otherFeeRefund = feeRefund(62L, "2.00");
        when(loanTransactionRepository.findAdjustments(balance.getLoanTransaction())).thenReturn(List.of(reversedFeeRefund));
        underTest.applyFeeRefund(otherFeeRefund);
        assertThat(otherFeeRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("2.00");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("5.00");
        when(deferredChargeBalanceRepository.findBalancesForAdjustment(60L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(balance.getLoanTransaction())).thenReturn(List.of(otherFeeRefund));
        when(journalEntryPoster.hasJournalEntries(otherFeeRefund)).thenReturn(true);

        underTest.reapplyFeeRefund(reversedFeeRefund, null);

        assertThat(otherFeeRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("1.00");
        assertThat(otherFeeRefund.deferredChargeLifecycleAdjustmentAmount(balance.getLoanCharge())).isEqualByComparingTo("1.00");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("1.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("8.00");
        verify(journalEntryPoster).repostJournalEntriesForLoanTransaction(otherFeeRefund);
    }

    @Test
    void secondChargeRefundReversesOnlyTheIncomeThatTheFirstOneDidNotReverse() {
        final LoanDeferredChargeBalance balance = refundableChargeBalance();
        final LoanTransaction firstRefund = refundCharge(balance, 70L, "4.00", FIRST_REFUND_DATE);

        final LoanTransaction secondRefund = refundCharge(balance, 71L, "2.00", SECOND_REFUND_DATE, firstRefund);

        assertThat(firstRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("3.00");
        assertThat(secondRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("1.33");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("4.33");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("1.50");
    }

    @Test
    void undoOfAChargeRefundSplitsTheLaterRefundByTheIncomeRecognizedBeforeItsDate() {
        final LoanDeferredChargeBalance balance = refundableChargeBalance();
        final LoanTransaction firstRefund = refundCharge(balance, 70L, "4.00", FIRST_REFUND_DATE);
        final LoanTransaction secondRefund = refundCharge(balance, 71L, "2.00", SECOND_REFUND_DATE, firstRefund);
        when(deferredChargeBalanceRepository.findBalancesForAdjustment(70L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(balance.getLoanTransaction())).thenReturn(List.of(firstRefund, secondRefund));
        when(journalEntryPoster.hasJournalEntries(secondRefund)).thenReturn(true);

        underTest.restoreChargeLifecycleAdjustment(firstRefund);

        // 4.17 is recognized until now, but only 1.67 before the second refund.
        assertThat(secondRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("0.33");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("0.33");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("5.50");
        verify(journalEntryPoster).repostJournalEntriesForLoanTransaction(secondRefund);
    }

    @Test
    void backdatedChargeRefundSplitsTheLaterRefundAgain() {
        final LoanDeferredChargeBalance balance = refundableChargeBalance();
        final LoanTransaction laterRefund = refundCharge(balance, 70L, "2.00", SECOND_REFUND_DATE);
        assertThat(laterRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("0.33");
        when(journalEntryPoster.hasJournalEntries(laterRefund)).thenReturn(true);

        final LoanTransaction backdatedRefund = refundCharge(balance, 71L, "4.00", FIRST_REFUND_DATE, laterRefund);

        assertThat(backdatedRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("3.00");
        assertThat(laterRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("1.33");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("4.33");
        verify(journalEntryPoster).repostJournalEntriesForLoanTransaction(laterRefund);
    }

    @Test
    void changedChargeRefundLeavesLessIncomeForTheLaterRefund() {
        final LoanDeferredChargeBalance balance = refundableChargeBalance();
        final LoanTransaction oldRefund = refundCharge(balance, 70L, "0.50", FIRST_REFUND_DATE);
        final LoanTransaction laterRefund = refundCharge(balance, 71L, "2.00", SECOND_REFUND_DATE, oldRefund);
        assertThat(laterRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("0.83");
        when(deferredChargeBalanceRepository.findBalancesForAdjustment(70L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(balance.getLoanTransaction())).thenReturn(List.of(oldRefund, laterRefund));
        when(journalEntryPoster.hasJournalEntries(laterRefund)).thenReturn(true);

        underTest.restoreChargeLifecycleAdjustment(oldRefund);
        final LoanTransaction newRefund = refundCharge(balance, 72L, "3.00", FIRST_REFUND_DATE, laterRefund);

        assertThat(newRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("2.00");
        assertThat(laterRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("1.33");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("3.33");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("2.50");
    }

    @Test
    void reapplyFeeRefundKeepsTheSplitWhenTheReplayKeptTheAmount() {
        final LoanDeferredChargeBalance balance = downPaymentFeeBalance("0.00", "9.00");
        final LoanTransaction oldFeeRefund = feeRefund(60L, "4.00");
        underTest.applyFeeRefund(oldFeeRefund);
        final LoanTransaction newFeeRefund = replay(oldFeeRefund, 61L, "4.00");

        underTest.reapplyFeeRefund(oldFeeRefund, newFeeRefund);

        assertThat(newFeeRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("3.00");
        assertThat(newFeeRefund.deferredChargeLifecycleAdjustmentAmount(balance.getLoanCharge())).isEqualByComparingTo("3.00");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("3.00");
        verify(journalEntryPoster, never()).repostJournalEntriesForLoanTransaction(any());
    }

    @Test
    void feeOfALaterTrancheDoesNotChangeHowMuchIncomeAnEarlierFeeRefundReversed() {
        final LoanDeferredChargeBalance balance = downPaymentFeeBalance("0.00", "9.00");
        final LoanCharge fee = balance.getLoanCharge();
        final LoanTransaction firstFeeRefund = feeRefund(60L, "4.00");
        underTest.applyFeeRefund(firstFeeRefund);
        assertThat(firstFeeRefund.getUnrecognizedIncomePortion()).isEqualByComparingTo("3.00");
        final LocalDate laterTrancheDate = DUE_DATE.plusDays(1);
        final LoanCharge laterFee = mock(LoanCharge.class);
        when(laterFee.isActive()).thenReturn(true);
        when(laterFee.isDueAtDownPayment()).thenReturn(true);
        when(laterFee.getDueLocalDate()).thenReturn(laterTrancheDate);
        lenient().when(laterFee.getId()).thenReturn(52L);
        lenient().when(laterFee.amount()).thenReturn(CHARGE_AMOUNT);
        when(loan.getLoanCharges()).thenReturn(Set.of(fee, laterFee));
        when(loanTransactionRepository.findAdjustments(balance.getLoanTransaction())).thenReturn(List.of(firstFeeRefund));

        final LoanTransaction secondFeeRefund = LoanTransaction.feeRefund(loan, new BigDecimal("6.00"), laterTrancheDate, null,
                ExternalId.empty());
        secondFeeRefund.setId(61L);
        underTest.applyFeeRefund(secondFeeRefund);

        // Half of 6.00 belongs to the first fee. Its recognized 1.00 is already reversed, so all of it is deferred.
        assertThat(secondFeeRefund.deferredChargeLifecycleAdjustmentAmount(fee)).isEqualByComparingTo("3.00");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("6.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("3.00");
    }

    /** Down-payment fee of 10.00 with 1.00 already recognized. */
    private LoanDeferredChargeBalance downPaymentFeeBalance(final String adjustment, final String unrecognized) {
        final LoanCharge fee = amortizedCharge(50L, false, null, ChargeAmortizationPeriodType.NUMBER_OF_DAYS, 10);
        when(fee.isActive()).thenReturn(true);
        when(fee.isDueAtDownPayment()).thenReturn(true);
        when(loan.getLoanCharges()).thenReturn(java.util.Set.of(fee));
        when(loan.getId()).thenReturn(1L);
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        when(deferredCharge.getId()).thenReturn(150L);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanCharge(fee);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setAmountAdjustment(new BigDecimal(adjustment));
        balance.setUnrecognizedAmount(new BigDecimal(unrecognized));
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalseAndClosedFalse(50L)).thenReturn(Optional.of(balance));
        lenient().when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(150L, 1L)).thenReturn(new BigDecimal("1.00"));
        stubRecognizedIncome(150L, recognized(DUE_DATE.minusDays(1), "1.00"));
        return balance;
    }

    /**
     * Down-payment fee of 10.00: 1.00 recognized before the fee refund date, 4.00 until the charge-off, 6.00 released.
     */
    private LoanDeferredChargeBalance chargedOffDownPaymentFeeBalance(final LocalDate chargeOffDate) {
        final LoanDeferredChargeBalance balance = downPaymentFeeBalance("0.00", "0.00");
        balance.setChargedOffAmount(new BigDecimal("6.00"));
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getChargedOffOnDate()).thenReturn(chargeOffDate);
        lenient().when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(150L, 1L)).thenReturn(CHARGE_AMOUNT);
        return balance;
    }

    /** Charge of 10.00: 1.00 recognized before the first refund date, 1.67 before the second one, 4.17 until now. */
    private LoanDeferredChargeBalance refundableChargeBalance() {
        final LoanCharge charge = amortizedCharge(51L, true, DISBURSEMENT_DATE, ChargeAmortizationPeriodType.NUMBER_OF_DAYS, 10);
        final LoanTransaction deferredCharge = mock(LoanTransaction.class);
        when(deferredCharge.getId()).thenReturn(151L);
        when(loan.getId()).thenReturn(1L);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanCharge(charge);
        balance.setLoanTransaction(deferredCharge);
        balance.setAmount(CHARGE_AMOUNT);
        balance.setUnrecognizedAmount(new BigDecimal("5.83"));
        when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalseAndClosedFalse(51L)).thenReturn(Optional.of(balance));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(151L, 1L)).thenReturn(new BigDecimal("4.17"));
        stubRecognizedIncome(151L, recognized(FIRST_REFUND_DATE.minusDays(1), "1.00"), recognized(FIRST_REFUND_DATE, "0.67"),
                recognized(SECOND_REFUND_DATE, "2.50"));
        return balance;
    }

    private LoanTransaction refundCharge(final LoanDeferredChargeBalance balance, final Long id, final String amount, final LocalDate date,
            final LoanTransaction... otherRefunds) {
        when(loanTransactionRepository.findAdjustments(balance.getLoanTransaction())).thenReturn(List.of(otherRefunds));
        final LoanTransaction refund = chargeRefund(id, amount, date);
        underTest.applyChargeRefund(balance.getLoanCharge(), refund);
        return refund;
    }

    private LoanTransaction chargeRefund(final Long id, final String amount, final LocalDate date) {
        final LoanTransaction refund = LoanTransaction.repaymentType(LoanTransactionType.CHARGE_REFUND, loan.getOffice(),
                Money.of(CURRENCY, new BigDecimal(amount)), null, date, ExternalId.empty(), null);
        refund.updateLoan(loan);
        refund.setId(id);
        return refund;
    }

    private void stubRecognizedIncome(final Long baseTransactionId, final AmortizationAllocationMappingDTO... mappings) {
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(baseTransactionId, 1L))
                .thenReturn(List.of(mappings));
    }

    private static AmortizationAllocationMappingDTO recognized(final LocalDate date, final String amount) {
        return new AmortizationAllocationMappingDTO(null, null, date, AmortizationType.AM, new BigDecimal(amount));
    }

    private LoanTransaction feeRefund(final Long id, final String amount) {
        final LoanTransaction feeRefund = LoanTransaction.feeRefund(loan, new BigDecimal(amount), DUE_DATE, null, ExternalId.empty());
        feeRefund.setId(id);
        return feeRefund;
    }

    /**
     * The replay copies the split and the relations to the new transaction and clears the charges paid of the old one.
     */
    private static LoanTransaction replay(final LoanTransaction oldFeeRefund, final Long newId, final String newAmount) {
        final LoanTransaction newFeeRefund = LoanTransaction.copyTransactionProperties(oldFeeRefund);
        newFeeRefund.setId(newId);
        newFeeRefund.updateAmount(new BigDecimal(newAmount));
        newFeeRefund.copyLoanTransactionRelations(oldFeeRefund.getLoanTransactionRelations());
        oldFeeRefund.getLoanChargesPaid().clear();
        return newFeeRefund;
    }

    private LoanTransaction deferWithEarlierChargeAdjustment(final boolean accountingClosed) {
        final LoanCharge loanCharge = amortizedCharge(40L, true, DUE_DATE, ChargeAmortizationPeriodType.NUMBER_OF_DAYS, 10);
        final LoanTransaction adjustment = mock(LoanTransaction.class);
        final LoanTransactionRelation toCharge = mock(LoanTransactionRelation.class);
        when(toCharge.getRelationType()).thenReturn(LoanTransactionRelationTypeEnum.CHARGE_ADJUSTMENT);
        lenient().when(toCharge.getToCharge()).thenReturn(loanCharge);
        when(adjustment.isChargeAdjustment()).thenReturn(true);
        lenient().when(adjustment.getAmount()).thenReturn(new BigDecimal("4.00"));
        when(adjustment.getLoanTransactionRelations()).thenReturn(new java.util.HashSet<>(java.util.Set.of(toCharge)));
        when(loan.getLoanTransactions()).thenReturn(java.util.List.of(adjustment));
        when(journalEntryPoster.isAccountingClosedFor(adjustment)).thenReturn(accountingClosed);
        lenient().when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(any(), any())).thenReturn(BigDecimal.ZERO);
        lenient().when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalseAndClosedFalse(40L))
                .thenAnswer(_ -> Optional.of(lastSavedBalance()));

        underTest.createForEffectiveCharge(loan, loanCharge, DUE_DATE);
        return adjustment;
    }

    private LoanDeferredChargeBalance lastSavedBalance() {
        final ArgumentCaptor<LoanDeferredChargeBalance> captor = ArgumentCaptor.forClass(LoanDeferredChargeBalance.class);
        verify(deferredChargeBalanceRepository, org.mockito.Mockito.atLeastOnce()).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    private void stubChargeOffReleaseMapping(final Long baseTransactionId, final Long loanId, final BigDecimal releaseAmount) {
        final Long amTxnId = 900L + baseTransactionId;
        final LoanTransaction chargeOff = mock(LoanTransaction.class);
        when(chargeOff.isChargeOff()).thenReturn(true);
        final LoanTransactionRelation related = mock(LoanTransactionRelation.class);
        when(related.getRelationType()).thenReturn(LoanTransactionRelationTypeEnum.RELATED);
        when(related.getToTransaction()).thenReturn(chargeOff);
        final LoanTransaction amTxn = mock(LoanTransaction.class);
        when(amTxn.getId()).thenReturn(amTxnId);
        when(amTxn.isReversed()).thenReturn(false);
        when(amTxn.getLoanTransactionRelations()).thenReturn(java.util.Set.of(related));
        when(loanTransactionRepository.findAllById(java.util.List.of(amTxnId))).thenReturn(java.util.List.of(amTxn));
        when(loanAmortizationAllocationMappingRepository.findAmortizationMappingsByBaseTransactionAndLoan(baseTransactionId, loanId))
                .thenReturn(java.util.List
                        .of(new AmortizationAllocationMappingDTO(amTxnId, null, DUE_DATE, AmortizationType.AM, releaseAmount)));
    }

    private LoanCharge amortizedCharge(final Long id, final boolean specifiedDueDate, final LocalDate dueDate,
            final ChargeAmortizationPeriodType periodType, final Integer days) {
        final LoanCharge loanCharge = mock(LoanCharge.class);
        lenient().when(loanCharge.isAmortized()).thenReturn(true);
        lenient().when(loanCharge.getId()).thenReturn(id);
        lenient().when(loanCharge.amount()).thenReturn(CHARGE_AMOUNT);
        lenient().when(loanCharge.isSpecifiedDueDate()).thenReturn(specifiedDueDate);
        if (specifiedDueDate) {
            lenient().when(loanCharge.getDueLocalDate()).thenReturn(dueDate);
        }
        lenient().when(loanCharge.getAmortizationPeriodType()).thenReturn(periodType);
        lenient().when(loanCharge.getAmortizationCalculationType()).thenReturn(ChargeAmortizationCalculationType.FLAT);
        lenient().when(loanCharge.getAmortizationIncomeType()).thenReturn(ChargeAmortizationIncomeType.FEE);
        lenient().when(loanCharge.getAmortizationDays()).thenReturn(days);
        lenient().when(deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalse(id)).thenReturn(Optional.empty());
        return loanCharge;
    }

    private LoanTransaction captureSavedTransaction() {
        final ArgumentCaptor<LoanTransaction> captor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    private LoanDeferredChargeBalance captureSavedBalance() {
        final ArgumentCaptor<LoanDeferredChargeBalance> captor = ArgumentCaptor.forClass(LoanDeferredChargeBalance.class);
        verify(deferredChargeBalanceRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }
}
