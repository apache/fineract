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
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.investor.domain.ExternalAssetOwnerTransferRepository;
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
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMapping;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeWindowHistory;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeWindowHistoryRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class LoanDeferredChargeAmortizationProcessingServiceImplTest {

    private static final MonetaryCurrency EUR = new MonetaryCurrency("EUR", 2, null);
    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private static final LocalDate MATURITY = LocalDate.of(2026, 1, 31);

    @Mock
    private LoanTransactionRepository loanTransactionRepository;
    @Mock
    private LoanDeferredChargeBalanceRepository loanDeferredChargeBalanceRepository;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private LoanJournalEntryPoster journalEntryPoster;
    @Mock
    private ExternalIdFactory externalIdFactory;
    @Mock
    private LoanAmortizationAllocationService loanAmortizationAllocationService;
    @Mock
    private LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService;
    @Mock
    private ExternalAssetOwnerTransferRepository externalAssetOwnerTransferRepository;
    @Mock
    private LoanAmortizationAllocationMappingRepository loanAmortizationAllocationMappingRepository;
    @Mock
    private LoanDeferredChargeWindowHistoryRepository loanDeferredChargeWindowHistoryRepository;
    @Mock
    private LoanDeferredChargeEffectiveRateService loanDeferredChargeEffectiveRateService;

    private LoanDeferredChargeAmortizationProcessingServiceImpl underTest;
    private FineractPlatformTenant originalTenant;

    @BeforeEach
    void setUp() {
        originalTenant = ThreadLocalContextUtil.getTenant();
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(
                new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, START, BusinessDateType.COB_DATE, START.minusDays(1))));
        MoneyHelper.initializeTenantRoundingMode("test", RoundingMode.HALF_EVEN.ordinal());
        underTest = new LoanDeferredChargeAmortizationProcessingServiceImpl(loanTransactionRepository, loanDeferredChargeBalanceRepository,
                businessEventNotifierService, journalEntryPoster, externalIdFactory, loanAmortizationAllocationService,
                loanDeferredChargeWritePlatformService, externalAssetOwnerTransferRepository, loanAmortizationAllocationMappingRepository,
                loanDeferredChargeWindowHistoryRepository, loanDeferredChargeEffectiveRateService);
        lenient().when(loanDeferredChargeEffectiveRateService.hasOpenEffectiveRateBalances(any())).thenReturn(false);
        lenient().when(loanDeferredChargeWindowHistoryRepository.findFirstByBalanceIdOrderByIdDesc(any())).thenReturn(Optional.empty());
        lenient().when(loanDeferredChargeWritePlatformService.reverseForLoanCharge(any())).thenReturn(Optional.empty());
        lenient().when(externalIdFactory.create()).thenReturn(ExternalId.generate());
        lenient().when(loanAmortizationAllocationService.fetchLoanTransactionAllocationByAmortizationLoanTransactionId(any(), any()))
                .thenReturn(List.of());
        lenient()
                .when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(any(), any()))
                .thenReturn(List.of());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        ThreadLocalContextUtil.setTenant(originalTenant);
        MoneyHelper.clearCache();
    }

    @Test
    void flatFullLoanTerm_firstDayCreatesAmortizationAndUpdatesUnrecognized() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, START, true);

        // 10 over 30 days → 1 day recognizable = 0.33
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("9.67");
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction amortization = txnCaptor.getValue();
        assertThat(amortization.getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION);
        assertThat(amortization.getAmount()).isEqualByComparingTo("0.33");
        assertThat(amortization.getFeeChargesPortion()).isEqualByComparingTo("0.33");
        verify(businessEventNotifierService)
                .notifyPostBusinessEvent(any(LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent.class));
        verify(journalEntryPoster).postJournalEntriesForLoanTransaction(amortization, false, false);
    }

    @Test
    void secondCallSameTillDate_isIdempotent() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(new BigDecimal("9.67"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("0.33"));

        underTest.processDeferredChargeAmortizationTillDate(loan, START, true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        verify(businessEventNotifierService, never()).notifyPostBusinessEvent(any());
    }

    @Test
    void noBalances_noop() {
        final Loan loan = org.mockito.Mockito.mock(Loan.class);
        when(loan.getId()).thenReturn(1L);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of());

        underTest.processDeferredChargeAmortizationTillDate(loan, START, true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void feeAndInterestBalances_oneTransactionWithBothPortions() {
        final Loan loan = mockLoan();
        final LoanTransaction feeTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 10L);
        final LoanTransaction interestTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 11L);
        final LoanDeferredChargeBalance feeBalance = openBalance(loan, feeTxn, new BigDecimal("10.00"), START, START.plusDays(10),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        final LoanDeferredChargeBalance interestBalance = openBalance(loan, interestTxn, new BigDecimal("10.00"), START, START.plusDays(10),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.INTEREST);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(feeBalance, interestBalance));
        when(loanTransactionRepository.findAdjustments(any())).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(any(), eq(1L))).thenReturn(BigDecimal.ZERO);
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(any(), any(),
                eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, ((LoanTransaction) inv.getArgument(0)).getId(), null, null,
                        AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, START, false);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction amortization = txnCaptor.getValue();
        assertThat(amortization.getAmount()).isEqualByComparingTo("2.00");
        assertThat(amortization.getFeeChargesPortion()).isEqualByComparingTo("1.00");
        assertThat(amortization.getInterestPortion()).isEqualByComparingTo("1.00");
        verify(loanAmortizationAllocationService, times(2)).createAmortizationAllocationMappingWithBaseLoanTransaction(any(), any(),
                eq(AmortizationType.AM));
        verify(journalEntryPoster, never()).postJournalEntriesForLoanTransaction(any(), anyBoolean(), anyBoolean());
    }

    @Test
    void twoFeeBalancesSameDirection_oneAmortizationWithSummedFeePortion() {
        final Loan loan = mockLoan();
        final LoanTransaction feeTxnA = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 10L);
        final LoanTransaction feeTxnB = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 11L);
        final LoanDeferredChargeBalance feeBalanceA = openBalance(loan, feeTxnA, new BigDecimal("10.00"), START, START.plusDays(10),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        final LoanDeferredChargeBalance feeBalanceB = openBalance(loan, feeTxnB, new BigDecimal("10.00"), START, START.plusDays(10),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(feeBalanceA, feeBalanceB));
        when(loanTransactionRepository.findAdjustments(any())).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(any(), eq(1L))).thenReturn(BigDecimal.ZERO);
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(any(), any(),
                eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, ((LoanTransaction) inv.getArgument(0)).getId(), null, null,
                        AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, START, false);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction amortization = txnCaptor.getValue();
        assertThat(amortization.getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION);
        assertThat(amortization.getAmount()).isEqualByComparingTo("2.00");
        assertThat(amortization.getFeeChargesPortion()).isEqualByComparingTo("2.00");
        assertThat(amortization.getInterestPortion()).isNull();
        verify(loanAmortizationAllocationService, times(2)).createAmortizationAllocationMappingWithBaseLoanTransaction(any(),
                eq(new BigDecimal("1.00")), eq(AmortizationType.AM));
        verify(loanAmortizationAllocationService, times(2)).setAmortizationTransactionDataAndSaveAmortizationAllocationMapping(any(),
                eq(amortization));
    }

    @Test
    void oppositeSignFeeAndInterest_createsAmortizationAndAdjustment() {
        // FEE 30 over 3-day FULL_LOAN_TERM: day-1 recognizable = 10; already 15 -> AM_ADJ 5.
        // INTEREST 10 over 1-day NUMBER_OF_DAYS window: day-1 recognizable = 10 -> AM 10.
        final Loan loan = mockLoan();
        when(loan.getMaturityDate()).thenReturn(START.plusDays(3));
        final LoanTransaction feeTxn = mockDeferredChargeTxn(loan, new BigDecimal("30.00"), 10L);
        final LoanTransaction interestTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 11L);
        final LoanDeferredChargeBalance feeBalance = openBalance(loan, feeTxn, new BigDecimal("30.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        feeBalance.setUnrecognizedAmount(new BigDecimal("15.00"));
        final LoanDeferredChargeBalance interestBalance = openBalance(loan, interestTxn, new BigDecimal("10.00"), START, START.plusDays(1),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.INTEREST);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(feeBalance, interestBalance));
        when(loanTransactionRepository.findAdjustments(any())).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("15.00"));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(11L, 1L)).thenReturn(BigDecimal.ZERO);
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(any(), any(), any()))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, ((LoanTransaction) inv.getArgument(0)).getId(), null, null,
                        inv.getArgument(2), inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, START, false);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository, times(2)).saveAndFlush(txnCaptor.capture());
        final List<LoanTransaction> txns = txnCaptor.getAllValues();
        final LoanTransaction amortization = txns.stream().filter(t -> t.getTypeOf() == LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION)
                .findFirst().orElseThrow();
        final LoanTransaction adjustment = txns.stream()
                .filter(t -> t.getTypeOf() == LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT).findFirst().orElseThrow();
        assertThat(amortization.getAmount()).isEqualByComparingTo("10.00");
        assertThat(amortization.getInterestPortion()).isEqualByComparingTo("10.00");
        assertThat(amortization.getFeeChargesPortion()).isNull();
        assertThat(adjustment.getAmount()).isEqualByComparingTo("5.00");
        assertThat(adjustment.getFeeChargesPortion()).isEqualByComparingTo("5.00");
        verify(loanAmortizationAllocationService).createAmortizationAllocationMappingWithBaseLoanTransaction(eq(feeTxn),
                eq(new BigDecimal("5.00")), eq(AmortizationType.AM_ADJ));
        verify(loanAmortizationAllocationService).createAmortizationAllocationMappingWithBaseLoanTransaction(eq(interestTxn),
                eq(new BigDecimal("10.00")), eq(AmortizationType.AM));
        verify(loanAmortizationAllocationService, times(2)).setAmortizationTransactionDataAndSaveAmortizationAllocationMapping(any(),
                any());
    }

    @Test
    void sameFeeTypeOppositeSigns_keepsBothMappingsOnAmAndAmAdj() {
        // FEE A: already 15, recognizable 10 → AM_ADJ 5. FEE B: 3 over 1-day window → AM 3.
        // Gross posting must keep both mappings even though feeNet would be -2.
        final Loan loan = mockLoan();
        when(loan.getMaturityDate()).thenReturn(START.plusDays(3));
        final LoanTransaction feeAdjTxn = mockDeferredChargeTxn(loan, new BigDecimal("30.00"), 10L);
        final LoanTransaction feeAmTxn = mockDeferredChargeTxn(loan, new BigDecimal("3.00"), 11L);
        final LoanDeferredChargeBalance feeAdjBalance = openBalance(loan, feeAdjTxn, new BigDecimal("30.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        feeAdjBalance.setUnrecognizedAmount(new BigDecimal("15.00"));
        final LoanDeferredChargeBalance feeAmBalance = openBalance(loan, feeAmTxn, new BigDecimal("3.00"), START, START.plusDays(1),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(feeAdjBalance, feeAmBalance));
        when(loanTransactionRepository.findAdjustments(any())).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("15.00"));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(11L, 1L)).thenReturn(BigDecimal.ZERO);
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(any(), any(), any()))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, ((LoanTransaction) inv.getArgument(0)).getId(), null, null,
                        inv.getArgument(2), inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, START, false);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository, times(2)).saveAndFlush(txnCaptor.capture());
        final List<LoanTransaction> txns = txnCaptor.getAllValues();
        final LoanTransaction amortization = txns.stream().filter(t -> t.getTypeOf() == LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION)
                .findFirst().orElseThrow();
        final LoanTransaction adjustment = txns.stream()
                .filter(t -> t.getTypeOf() == LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT).findFirst().orElseThrow();
        assertThat(amortization.getAmount()).isEqualByComparingTo("3.00");
        assertThat(amortization.getFeeChargesPortion()).isEqualByComparingTo("3.00");
        assertThat(adjustment.getAmount()).isEqualByComparingTo("5.00");
        assertThat(adjustment.getFeeChargesPortion()).isEqualByComparingTo("5.00");
        assertThat(feeAmBalance.getUnrecognizedAmount()).isEqualByComparingTo("0.00");
        assertThat(feeAdjBalance.getUnrecognizedAmount()).isEqualByComparingTo("20.00");
        verify(loanAmortizationAllocationService).createAmortizationAllocationMappingWithBaseLoanTransaction(eq(feeAmTxn),
                eq(new BigDecimal("3.00")), eq(AmortizationType.AM));
        verify(loanAmortizationAllocationService).createAmortizationAllocationMappingWithBaseLoanTransaction(eq(feeAdjTxn),
                eq(new BigDecimal("5.00")), eq(AmortizationType.AM_ADJ));
        verify(loanAmortizationAllocationService).setAmortizationTransactionDataAndSaveAmortizationAllocationMapping(any(),
                eq(amortization));
        verify(loanAmortizationAllocationService).setAmortizationTransactionDataAndSaveAmortizationAllocationMapping(any(), eq(adjustment));
    }

    @Test
    void sameFeeTypeOppositeSigns_zeroNet_stillPostsBothTransactionsAndMappings() {
        // AM 3 and AM_ADJ 3 on FEE → feeNet 0, but both transactions and mappings must remain.
        final Loan loan = mockLoan();
        when(loan.getMaturityDate()).thenReturn(START.plusDays(3));
        final LoanTransaction feeAdjTxn = mockDeferredChargeTxn(loan, new BigDecimal("18.00"), 10L);
        final LoanTransaction feeAmTxn = mockDeferredChargeTxn(loan, new BigDecimal("3.00"), 11L);
        final LoanDeferredChargeBalance feeAdjBalance = openBalance(loan, feeAdjTxn, new BigDecimal("18.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        // already 9, recognizable day-1 over 3 days = 6 → AM_ADJ 3
        feeAdjBalance.setUnrecognizedAmount(new BigDecimal("9.00"));
        final LoanDeferredChargeBalance feeAmBalance = openBalance(loan, feeAmTxn, new BigDecimal("3.00"), START, START.plusDays(1),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(feeAdjBalance, feeAmBalance));
        when(loanTransactionRepository.findAdjustments(any())).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("9.00"));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(11L, 1L)).thenReturn(BigDecimal.ZERO);
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(any(), any(), any()))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, ((LoanTransaction) inv.getArgument(0)).getId(), null, null,
                        inv.getArgument(2), inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, START, false);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository, times(2)).saveAndFlush(txnCaptor.capture());
        final List<LoanTransaction> txns = txnCaptor.getAllValues();
        assertThat(txns).extracting(LoanTransaction::getTypeOf).containsExactlyInAnyOrder(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION,
                LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(txns).allSatisfy(t -> assertThat(t.getAmount()).isEqualByComparingTo("3.00"));
        verify(loanAmortizationAllocationService, times(2)).setAmortizationTransactionDataAndSaveAmortizationAllocationMapping(any(),
                any());
    }

    @Test
    void numberOfDaysWindow_cappedAtMaturity() {
        final LocalDate storedWindowEnd = MATURITY.plusDays(20);
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setPeriodType(ChargeAmortizationPeriodType.NUMBER_OF_DAYS);
        balance.setWindowEndDate(storedWindowEnd);

        assertThat(LoanDeferredChargeAmortizationProcessingServiceImpl.resolveWindowEnd(balance, MATURITY)).isEqualTo(MATURITY);
    }

    @Test
    void deletedBalance_createsAmortizationAdjustmentAndCloses() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setDeleted(true);
        balance.setAmountAdjustment(new BigDecimal("5.00"));
        balance.setUnrecognizedAmount(new BigDecimal("4.67"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("0.33"));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationForDeletedBalances(loan, START, true);

        assertThat(balance.isClosed()).isTrue();
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction adjustment = txnCaptor.getValue();
        assertThat(adjustment.getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(adjustment.getAmount()).isEqualByComparingTo("0.33");
        verify(businessEventNotifierService)
                .notifyPostBusinessEvent(any(LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent.class));
    }

    @Test
    void deletedOnly_doesNotAmortizeRemainingOpenBalances() {
        final Loan loan = mockLoan();
        final LoanTransaction remainingTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 10L);
        final LoanTransaction deletedTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 11L);
        final LoanDeferredChargeBalance remaining = openBalance(loan, remainingTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        remaining.setUnrecognizedAmount(new BigDecimal("9.67"));
        final LoanDeferredChargeBalance deleted = openBalance(loan, deletedTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        deleted.setDeleted(true);
        deleted.setUnrecognizedAmount(new BigDecimal("9.67"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(remaining, deleted));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(11L, 1L)).thenReturn(new BigDecimal("0.33"));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deletedTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 11L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationForDeletedBalances(loan, START, false);

        assertThat(remaining.getUnrecognizedAmount()).isEqualByComparingTo("9.67");
        assertThat(remaining.isClosed()).isFalse();
        assertThat(deleted.isClosed()).isTrue();
        verify(loanAmortizationAllocationService, never()).createAmortizationAllocationMappingWithBaseLoanTransaction(eq(remainingTxn),
                any(), any());
    }

    @Test
    void effectiveRateBalance_firstDayCreatesAmortizationAndUpdatesUnrecognized() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanDeferredChargeEffectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        when(loanDeferredChargeEffectiveRateService.recognizableTillDate(eq(loan), eq(START.plusDays(1)), eq(START)))
                .thenReturn(Map.of(balance, new BigDecimal("0.33")));
        when(loanDeferredChargeEffectiveRateService.alreadyAmortized(loan, balance)).thenReturn(BigDecimal.ZERO);
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, START, true);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("9.67");
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("0.33");
    }

    @Test
    void effectiveRateNegativePeriodAmountPostsAdjustment() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        balance.setUnrecognizedAmount(new BigDecimal("9.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanDeferredChargeEffectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        when(loanDeferredChargeEffectiveRateService.recognizableTillDate(eq(loan), eq(START.plusDays(1)), eq(START)))
                .thenReturn(Map.of(balance, new BigDecimal("0.50")));
        when(loanDeferredChargeEffectiveRateService.alreadyAmortized(loan, balance)).thenReturn(new BigDecimal("1.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, START, true);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("0.50");
    }

    @Test
    void combinedFlatAndEffectiveRateStillCreateOneAmortizationTransaction() {
        final Loan loan = mockLoan();
        final LoanTransaction flatTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 10L);
        final LoanTransaction erTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 11L);
        final LoanDeferredChargeBalance flat = openBalance(loan, flatTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        final LoanDeferredChargeBalance effectiveRate = openBalance(loan, erTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        effectiveRate.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(flat, effectiveRate));
        when(loanTransactionRepository.findAdjustments(flatTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        when(loanDeferredChargeEffectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        when(loanDeferredChargeEffectiveRateService.recognizableTillDate(eq(loan), eq(START.plusDays(1)), eq(START)))
                .thenReturn(Map.of(effectiveRate, new BigDecimal("0.33")));
        when(loanDeferredChargeEffectiveRateService.alreadyAmortized(loan, effectiveRate)).thenReturn(BigDecimal.ZERO);
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(any(LoanTransaction.class),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, START, true);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository, times(1)).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("0.66");
    }

    @Test
    void specifiedDueDateEffectiveRateChargeIsNotRecognizedBeforeItsDeferredChargeDate() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START.plusDays(10), null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        final LoanCharge charge = org.mockito.Mockito.mock(LoanCharge.class);
        when(charge.isSpecifiedDueDate()).thenReturn(true);
        when(charge.getDueLocalDate()).thenReturn(START.plusDays(10));
        balance.setLoanCharge(charge);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanDeferredChargeEffectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        when(loanDeferredChargeEffectiveRateService.recognizableTillDate(eq(loan), eq(START.plusDays(1)), eq(START)))
                .thenReturn(Map.of(balance, new BigDecimal("0.33")));

        underTest.processDeferredChargeAmortizationTillDate(loan, START, true);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("10.00");
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void afterMaturityEffectiveRateDailyAmountIsZero() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        balance.setUnrecognizedAmount(new BigDecimal("0.43"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanDeferredChargeEffectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        when(loanDeferredChargeEffectiveRateService.recognizableTillDate(eq(loan), eq(MATURITY.plusDays(1)), eq(MATURITY)))
                .thenReturn(Map.of(balance, new BigDecimal("9.57")));
        when(loanDeferredChargeEffectiveRateService.alreadyAmortized(loan, balance)).thenReturn(new BigDecimal("9.57"));

        underTest.processDeferredChargeAmortizationTillDate(loan, MATURITY, true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void laterCobKeepsEffectiveRateIncomeAlreadyRecognizedOnSale() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanDeferredChargeEffectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        when(loanDeferredChargeEffectiveRateService.recognizableTillDate(eq(loan), eq(START.plusDays(2)), eq(START.plusDays(1))))
                .thenReturn(Map.of(balance, new BigDecimal("0.66")));
        when(loanDeferredChargeEffectiveRateService.keepsReleasedIncome(loan, balance)).thenReturn(true);

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(1), true);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void closureReleasesEffectiveRateRemainder() {
        final Loan loan = mockLoan();
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);
        when(loan.getClosedOnDate()).thenReturn(START.plusDays(1));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        balance.setUnrecognizedAmount(new BigDecimal("9.67"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("0.33"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanClosure(loan, true);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("9.67");
    }

    @Test
    void cobAfterFullChargeAdjustmentReversesAlreadyRecognizedIncome() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanDeferredChargeEffectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        when(loanDeferredChargeEffectiveRateService.recognizableTillDate(eq(loan), eq(START.plusDays(2)), eq(START.plusDays(1))))
                .thenReturn(Map.of(balance, BigDecimal.ZERO));
        when(loanDeferredChargeEffectiveRateService.alreadyAmortized(loan, balance)).thenReturn(new BigDecimal("2.55"));
        when(loanDeferredChargeEffectiveRateService.keepsReleasedIncome(loan, balance)).thenReturn(false);
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(1), true);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("2.55");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void cobAfterEffectiveRateWaiveKeepsAlreadyRecognizedIncome() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        balance.setAmountAdjustment(new BigDecimal("7.45"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanDeferredChargeEffectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        when(loanDeferredChargeEffectiveRateService.recognizableTillDate(eq(loan), eq(START.plusDays(2)), eq(START.plusDays(1))))
                .thenReturn(Map.of(balance, new BigDecimal("2.55")));
        when(loanDeferredChargeEffectiveRateService.alreadyAmortized(loan, balance)).thenReturn(new BigDecimal("2.55"));
        when(loanDeferredChargeEffectiveRateService.keepsReleasedIncome(loan, balance)).thenReturn(false);

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(1), true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void closureAfterFullChargeAdjustmentReversesAlreadyRecognizedIncome() {
        final Loan loan = mockLoan();
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);
        when(loan.getClosedOnDate()).thenReturn(START.plusDays(1));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("2.55"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanClosure(loan, true);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("2.55");
    }

    @Test
    void closureAfterEffectiveRateWaiveKeepsAlreadyRecognizedIncome() {
        final Loan loan = mockLoan();
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);
        when(loan.getClosedOnDate()).thenReturn(START.plusDays(1));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        balance.setAmountAdjustment(new BigDecimal("7.45"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("2.55"));

        underTest.processDeferredChargeAmortizationOnLoanClosure(loan, true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void saleAfterFullChargeAdjustmentReversesAlreadyRecognizedIncome() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("2.55"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanSale(loan, START.plusDays(1), true);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("2.55");
    }

    @Test
    void saleAfterEffectiveRateWaiveKeepsAlreadyRecognizedIncome() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        balance.setAmountAdjustment(new BigDecimal("7.45"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("2.55"));

        underTest.processDeferredChargeAmortizationOnLoanSale(loan, START.plusDays(1), true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void closure_releasesRemainingUnrecognizedOnClosedOnDate() {
        final Loan loan = mockLoan();
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);
        when(loan.getClosedOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(new BigDecimal("9.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("1.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanClosure(loan, true);

        verify(loanDeferredChargeWritePlatformService).createDueSpecifiedDueDateDeferrals(loan, START.plusDays(2), true);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.isClosed()).isFalse();
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction amortization = txnCaptor.getValue();
        assertThat(amortization.getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION);
        assertThat(amortization.getAmount()).isEqualByComparingTo("9.00");
        assertThat(amortization.getTransactionDate()).isEqualTo(START.plusDays(2));
        verify(journalEntryPoster).postJournalEntriesForLoanTransaction(eq(amortization), eq(false), eq(false));
        verify(businessEventNotifierService)
                .notifyPostBusinessEvent(any(LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent.class));
    }

    @Test
    void closure_usesOverpaidOnDateAndSkipsJournalWhenAddJournalFalse() {
        final Loan loan = mockLoan();
        when(loan.getStatus()).thenReturn(LoanStatus.OVERPAID);
        when(loan.getOverpaidOnDate()).thenReturn(START.plusDays(5));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(new BigDecimal("4.50"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("5.50"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanClosure(loan, false);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTransactionDate()).isEqualTo(START.plusDays(5));
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("4.50");
        verify(journalEntryPoster, never()).postJournalEntriesForLoanTransaction(any(), anyBoolean(), anyBoolean());
    }

    @Test
    void closure_usesWrittenOffOnDate() {
        final Loan loan = mockLoan();
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_WRITTEN_OFF);
        when(loan.getWrittenOffOnDate()).thenReturn(START.plusDays(3));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(new BigDecimal("7.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanClosure(loan, true);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTransactionDate()).isEqualTo(START.plusDays(3));
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("7.00");
    }

    @Test
    void closure_combinesFeeAndInterestPortionsInOneAmortization() {
        final Loan loan = mockLoan();
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);
        when(loan.getClosedOnDate()).thenReturn(START.plusDays(1));
        final LoanTransaction feeTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 10L);
        final LoanTransaction interestTxn = mockDeferredChargeTxn(loan, new BigDecimal("20.00"), 11L);
        final LoanDeferredChargeBalance feeBalance = openBalance(loan, feeTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        feeBalance.setUnrecognizedAmount(new BigDecimal("8.00"));
        final LoanDeferredChargeBalance interestBalance = openBalance(loan, interestTxn, new BigDecimal("20.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.INTEREST);
        interestBalance.setUnrecognizedAmount(new BigDecimal("15.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(feeBalance, interestBalance));
        when(loanTransactionRepository.findAdjustments(any())).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("2.00"));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(11L, 1L)).thenReturn(new BigDecimal("5.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(any(), any(BigDecimal.class),
                eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, ((LoanTransaction) inv.getArgument(0)).getId(), null, null,
                        AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanClosure(loan, false);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction amortization = txnCaptor.getValue();
        assertThat(amortization.getFeeChargesPortion()).isEqualByComparingTo("8.00");
        assertThat(amortization.getInterestPortion()).isEqualByComparingTo("15.00");
        assertThat(amortization.getAmount()).isEqualByComparingTo("23.00");
    }

    @Test
    void closure_secondCallIsIdempotentWhenUnrecognizedAlreadyZero() {
        final Loan loan = mockLoan();
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);
        when(loan.getClosedOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("10.00"));

        underTest.processDeferredChargeAmortizationOnLoanClosure(loan, true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        verify(journalEntryPoster, never()).postJournalEntriesForLoanTransaction(any(), anyBoolean(), anyBoolean());
    }

    @Test
    void closure_afterFullWaivePostsAmAdjForAlreadyRecognizedIncome() {
        final Loan loan = mockLoan();
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);
        when(loan.getClosedOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 20L);
        stubAdjustmentDate(waive, START.plusDays(1));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("1.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanClosure(loan, true);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("1.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void closure_afterWaiveKeepsRecognizedIncome() {
        final Loan loan = mockLoan();
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);
        when(loan.getClosedOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("9.00"), START.plusDays(1));
        lenient().when(waive.getTypeOf()).thenReturn(LoanTransactionType.WAIVE_CHARGES);
        lenient().when(waive.getUnrecognizedIncomePortion()).thenReturn(new BigDecimal("9.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("9.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("1.00"));

        underTest.processDeferredChargeAmortizationOnLoanClosure(loan, true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void closure_afterFullWaiveStillPostsAmAdjWhenPayoffMovesActualMaturityToTheCloseDate() {
        final Loan loan = mockLoan();
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);
        when(loan.getClosedOnDate()).thenReturn(START.plusDays(1));
        when(loan.getMaturityDate()).thenReturn(START.plusDays(1));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("10.00"), START.plusDays(1));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(10),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(new BigDecimal("9.00"));
        balance.setAppliedWindowEndDate(START.plusDays(10));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("1.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanClosure(loan, true);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("1.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getWindowStartDate()).isNull();
    }

    @Test
    void closure_onChargedOffLoanSkipsNonDeletedBalancesEvenWhenAdjustmentLinked() {
        final Loan loan = mockLoan();
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);
        when(loan.getClosedOnDate()).thenReturn(START.plusDays(3));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction adjustment = mockDeferredChargeTxn(loan, new BigDecimal("7.00"), 20L);
        stubAdjustmentDate(adjustment, START.plusDays(2));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("7.00"));
        balance.setChargedOffAmount(BigDecimal.ZERO);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        lenient().when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(adjustment));
        lenient().when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("10.00"));

        underTest.processDeferredChargeAmortizationOnLoanClosure(loan, true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        verify(journalEntryPoster, never()).postJournalEntriesForLoanTransaction(any(), anyBoolean(), anyBoolean());
    }

    @Test
    void tillDate_fullyAmortizedOnClosureWithAdjustmentsUsesWindowEndAndMayCreateAmAdj() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction adjustment = mockDeferredChargeTxn(loan, new BigDecimal("2.00"), 20L);
        stubAdjustmentDate(adjustment, START);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("2.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(adjustment));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("10.00"));
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("10.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(1), false);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("2.00");
    }

    @Test
    void tillDate_dayOneFullWaiveCreatesNoFurtherAmortization() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 20L);
        stubAdjustmentDate(waive, START);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);

        underTest.processDeferredChargeAmortizationTillDate(loan, START, true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void tillDate_afterWaiveKeepsRecognizedIncomeAndPostsNoAmAdj() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("7.00"), START.plusDays(1));
        lenient().when(waive.getTypeOf()).thenReturn(LoanTransactionType.WAIVE_CHARGES);
        lenient().when(waive.getUnrecognizedIncomePortion()).thenReturn(new BigDecimal("7.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("7.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(2), true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void tillDate_afterPartialAmortizationFullAdjustmentPostsAmAdjDelta() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction adjustment = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 20L);
        stubAdjustmentDate(adjustment, START.plusDays(1));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(adjustment));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("1.00"));
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("1.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(1), true);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("1.00");
    }

    @Test
    void tillDate_recognizedPlusAdjustedPlusUnrecognizedEqualsAmount() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction adjustment = mockDeferredChargeTxn(loan, new BigDecimal("4.00"), 20L);
        stubAdjustmentDate(adjustment, START);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        balance.setUnrecognizedAmount(new BigDecimal("6.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(adjustment));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, START, true);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final BigDecimal recognized = txnCaptor.getValue().getAmount();
        assertThat(recognized.add(balance.getAmountAdjustment()).add(balance.getUnrecognizedAmount()))
                .isEqualByComparingTo(balance.getAmount());
    }

    @Test
    void chargeOff_releasesUnrecognizedOnChargedOffOnDateWithRelatedLink() {
        final Loan loan = mockLoan();
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(new BigDecimal("9.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanChargeOff(loan, chargeOffTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("9.00");
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction amortization = txnCaptor.getValue();
        assertThat(amortization.getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION);
        assertThat(amortization.getAmount()).isEqualByComparingTo("9.00");
        assertThat(amortization.getTransactionDate()).isEqualTo(START.plusDays(2));
        assertThat(amortization.getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && chargeOffTxn.equals(rel.getToTransaction()));
        verify(journalEntryPoster).postJournalEntriesForLoanTransaction(eq(amortization), eq(false), eq(false));
        verify(businessEventNotifierService)
                .notifyPostBusinessEvent(any(LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent.class));
    }

    @Test
    void chargeOff_combinesFeeAndInterestPortionsInOneAmortization() {
        final Loan loan = mockLoan();
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(1));
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(1));
        final LoanTransaction feeTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 10L);
        final LoanTransaction interestTxn = mockDeferredChargeTxn(loan, new BigDecimal("20.00"), 11L);
        final LoanDeferredChargeBalance feeBalance = openBalance(loan, feeTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        feeBalance.setUnrecognizedAmount(new BigDecimal("8.00"));
        final LoanDeferredChargeBalance interestBalance = openBalance(loan, interestTxn, new BigDecimal("20.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.INTEREST);
        interestBalance.setUnrecognizedAmount(new BigDecimal("15.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(feeBalance, interestBalance));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(any(), any(BigDecimal.class),
                eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, ((LoanTransaction) inv.getArgument(0)).getId(), null, null,
                        AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanChargeOff(loan, chargeOffTxn);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction amortization = txnCaptor.getValue();
        assertThat(amortization.getFeeChargesPortion()).isEqualByComparingTo("8.00");
        assertThat(amortization.getInterestPortion()).isEqualByComparingTo("15.00");
        assertThat(amortization.getAmount()).isEqualByComparingTo("23.00");
    }

    @Test
    void chargeOff_withZeroUnrecognizedCreatesNoAmortization() {
        final Loan loan = mockLoan();
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(1));
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(1));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnLoanChargeOff(loan, chargeOffTxn);

        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void beforeChargeOff_createsDueDeferralsThenCatchesUpThroughChargeOffDate() {
        final Loan loan = mockLoan();
        final LocalDate chargeOffDate = START.plusDays(2);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of());

        underTest.processDeferredChargeAmortizationBeforeChargeOff(loan, chargeOffDate);

        verify(loanDeferredChargeWritePlatformService).createDueSpecifiedDueDateDeferrals(loan, chargeOffDate, true);
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void beforeChargeOff_reversesDeferredChargeAndAmortizationAfterChargeOffDate() {
        final Loan loan = mockLoan();
        final LocalDate chargeOffDate = START.plusDays(1);
        final LoanTransaction deferredTxn = LoanTransaction.deferredCharge(loan, Money.of(EUR, new BigDecimal("10.00")), START.plusDays(3),
                ExternalId.generate());
        loan.addLoanTransaction(deferredTxn);
        final LoanTransaction amortization = LoanTransaction.deferredChargeAmortization(loan, START.plusDays(3), new BigDecimal("1.00"),
                BigDecimal.ZERO, ExternalId.generate());
        loan.addLoanTransaction(amortization);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START.plusDays(3),
                START.plusDays(12), ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        // reverse reads open balances; tillDate must not see the removed balance
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance)).thenReturn(List.of());

        underTest.processDeferredChargeAmortizationBeforeChargeOff(loan, chargeOffDate);

        assertThat(amortization.isReversed()).isTrue();
        assertThat(deferredTxn.isReversed()).isTrue();
        assertThat(balance.isDeleted()).isTrue();
        assertThat(balance.isClosed()).isTrue();
        verify(loanDeferredChargeWritePlatformService).createDueSpecifiedDueDateDeferrals(loan, chargeOffDate, true);
        verify(journalEntryPoster, atLeastOnce()).postJournalEntriesForLoanTransaction(eq(amortization), eq(false), eq(false));
        verify(journalEntryPoster, atLeastOnce()).postJournalEntriesForLoanTransaction(eq(deferredTxn), eq(false), eq(false));
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void beforeChargeOffSkipsCatchUpWhenSpecifiedDueDateIsAfterChargeOffDate() {
        final Loan loan = mockLoan();
        final LocalDate chargeOffDate = START.plusDays(2);
        final LocalDate chargeDueDate = START.plusDays(7);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanCharge charge = org.mockito.Mockito.mock(LoanCharge.class);
        when(charge.isSpecifiedDueDate()).thenReturn(true);
        when(charge.getDueLocalDate()).thenReturn(chargeDueDate);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), chargeOffDate, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setLoanCharge(charge);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationBeforeChargeOff(loan, chargeOffDate);

        verify(loanDeferredChargeWritePlatformService).createDueSpecifiedDueDateDeferrals(loan, chargeOffDate, true);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("10.00");
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void beforeChargeOff_restoresUnrecognizedWhenReversingPostChargeOffAmortization() {
        final Loan loan = mockLoan();
        final LocalDate chargeOffDate = START.plusDays(4);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 10L);
        final LoanTransaction amortizationAfter = LoanTransaction.deferredChargeAmortization(loan, START.plusDays(7),
                new BigDecimal("5.00"), BigDecimal.ZERO, ExternalId.generate());
        ReflectionTestUtils.setField(amortizationAfter, "id", 77L);
        loan.addLoanTransaction(amortizationAfter);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanAmortizationAllocationService.fetchLoanTransactionAllocationByAmortizationLoanTransactionId(77L, 1L)).thenReturn(List
                .of(new LoanAmortizationAllocationMapping(1L, 10L, START.plusDays(7), 77L, AmortizationType.AM, new BigDecimal("5.00"))));
        when(loanDeferredChargeBalanceRepository.findByLoanTransactionId(10L)).thenReturn(Optional.of(balance));
        // No open post-date deferred charges; tillDate left empty so this test only covers reverse + restore.
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of());

        underTest.processDeferredChargeAmortizationBeforeChargeOff(loan, chargeOffDate);

        assertThat(amortizationAfter.isReversed()).isTrue();
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("5.00");
        verify(loanDeferredChargeBalanceRepository).saveAll(anyList());
    }

    @Test
    void beforeChargeOff_reversesDeletedBalanceAdjustmentAndRecreatesAsOfChargeOffDate() {
        final Loan loan = mockLoan();
        final LocalDate chargeOffDate = START.plusDays(1);
        final LoanTransaction deletedDeferred = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 20L);
        final LoanTransaction adjustment = LoanTransaction.deferredChargeAmortizationAdjustment(loan, START.plusDays(5),
                new BigDecimal("3.00"), BigDecimal.ZERO, ExternalId.generate());
        ReflectionTestUtils.setField(adjustment, "id", 88L);
        loan.addLoanTransaction(adjustment);
        final LoanDeferredChargeBalance deletedBalance = openBalance(loan, deletedDeferred, new BigDecimal("10.00"), START,
                START.plusDays(9), ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        deletedBalance.setDeleted(true);
        deletedBalance.setClosed(true);
        deletedBalance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanAmortizationAllocationService.fetchLoanTransactionAllocationByAmortizationLoanTransactionId(88L, 1L)).thenReturn(List.of(
                new LoanAmortizationAllocationMapping(1L, 20L, START.plusDays(5), 88L, AmortizationType.AM_ADJ, new BigDecimal("3.00"))));
        when(loanDeferredChargeBalanceRepository.findByLoanTransactionId(20L)).thenReturn(Optional.of(deletedBalance));
        // Remaining recognized after reversing the post-date adjustment (amortization on/before charge-off date).
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(20L, 1L)).thenReturn(new BigDecimal("3.00"));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of())
                .thenReturn(List.of(deletedBalance));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deletedDeferred),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 20L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationBeforeChargeOff(loan, chargeOffDate);

        assertThat(adjustment.isReversed()).isTrue();
        assertThat(deletedBalance.isClosed()).isTrue();
        assertThat(deletedBalance.isDeleted()).isTrue();
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("3.00");
        assertThat(txnCaptor.getValue().getTransactionDate()).isEqualTo(chargeOffDate);
    }

    @Test
    void chargeOff_releasesEffectiveRateRemainder() {
        final Loan loan = mockLoan();
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(1));
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(1));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        balance.setUnrecognizedAmount(new BigDecimal("9.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanChargeOff(loan, chargeOffTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("9.00");
        verify(loanTransactionRepository).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void undoChargeOff_reversesRelatedAmortizationAndRestoresUnrecognized() {
        final Loan loan = mockLoan();
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(new BigDecimal("9.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanChargeOff(loan, chargeOffTxn);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnLoanUndoChargeOff(chargeOffTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("9.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        final LoanTransaction amortization = loan.getLoanTransactions().stream()
                .filter(t -> LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION.equals(t.getTypeOf())).findFirst().orElseThrow();
        assertThat(amortization.isReversed()).isTrue();
        verify(journalEntryPoster, times(2)).postJournalEntriesForLoanTransaction(eq(amortization), eq(false), eq(false));
        verify(businessEventNotifierService).notifyPostBusinessEvent(any(LoanAdjustTransactionBusinessEvent.class));
    }

    @Test
    void undoChargeOff_doesNotReverseNonRelatedAmortizationOnSameDate() {
        final Loan loan = mockLoan();
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction catchUp = LoanTransaction.deferredChargeAmortization(loan, START.plusDays(2), new BigDecimal("1.00"),
                BigDecimal.ZERO, ExternalId.generate());
        loan.addLoanTransaction(catchUp);

        final LoanDeferredChargeBalance balance = openBalance(loan, mockDeferredChargeTxn(loan, new BigDecimal("10.00")),
                new BigDecimal("10.00"), START, null, ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setChargedOffAmount(new BigDecimal("8.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnLoanUndoChargeOff(chargeOffTxn);

        assertThat(catchUp.isReversed()).isFalse();
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("8.00");
        verify(journalEntryPoster, never()).postJournalEntriesForLoanTransaction(eq(catchUp), anyBoolean(), anyBoolean());
    }

    @Test
    void undoChargeOff_followsReplayedRelationWhenChargeOffWasReplaced() {
        final Loan loan = mockLoan();
        final LoanTransaction originalChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction replayedChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransactionRelation replayedRelation = org.mockito.Mockito.mock(LoanTransactionRelation.class);
        when(replayedRelation.getRelationType()).thenReturn(LoanTransactionRelationTypeEnum.REPLAYED);
        when(replayedRelation.getToTransaction()).thenReturn(originalChargeOff);
        when(replayedChargeOff.getLoanTransactionRelations()).thenReturn(new java.util.HashSet<>(List.of(replayedRelation)));

        final LoanTransaction release = LoanTransaction.deferredChargeAmortization(loan, START.plusDays(2), new BigDecimal("7.00"),
                BigDecimal.ZERO, ExternalId.generate());
        LoanTransactionRelation.linkToTransaction(release, originalChargeOff, LoanTransactionRelationTypeEnum.RELATED);
        loan.addLoanTransaction(release);

        final LoanDeferredChargeBalance balance = openBalance(loan, mockDeferredChargeTxn(loan, new BigDecimal("10.00")),
                new BigDecimal("10.00"), START, null, ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setChargedOffAmount(new BigDecimal("7.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnLoanUndoChargeOff(replayedChargeOff);

        assertThat(release.isReversed()).isTrue();
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("7.00");
        verify(journalEntryPoster).postJournalEntriesForLoanTransaction(eq(release), eq(false), eq(false));
    }

    @Test
    void undoChargeOff_restoresEffectiveRateUnrecognizedReleasedAtChargeOff() {
        final Loan loan = mockLoan();
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(1));
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(1));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("100.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("100.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        balance.setUnrecognizedAmount(new BigDecimal("100.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));
        underTest.processDeferredChargeAmortizationOnLoanChargeOff(loan, chargeOffTxn);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("100.00");

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        underTest.processDeferredChargeAmortizationOnLoanUndoChargeOff(chargeOffTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("100.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void undoChargeOff_addsChargedOffAmountOntoExistingUnrecognized() {
        final Loan loan = mockLoan();
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(1));
        final LoanDeferredChargeBalance balance = openBalance(loan, mockDeferredChargeTxn(loan, new BigDecimal("30.00")),
                new BigDecimal("30.00"), START.plusDays(9), START.plusDays(18), ChargeAmortizationPeriodType.NUMBER_OF_DAYS,
                ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(new BigDecimal("25.00"));
        balance.setChargedOffAmount(null);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnLoanUndoChargeOff(chargeOffTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("25.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void undoChargeOff_waivedChargeFoldsChargedOffIntoAdjustmentWithoutRestoringUnrecognized() {
        final Loan loan = mockLoan();
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanCharge waivedCharge = org.mockito.Mockito.mock(LoanCharge.class);
        when(waivedCharge.getAmountWaived(EUR)).thenReturn(Money.of(EUR, new BigDecimal("10.00")));
        final LoanDeferredChargeBalance balance = openBalance(loan, mockDeferredChargeTxn(loan, new BigDecimal("10.00")),
                new BigDecimal("10.00"), START, null, ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setLoanCharge(waivedCharge);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("7.00"));
        balance.setAmountAdjustment(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnLoanUndoChargeOff(chargeOffTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("7.00");
    }

    @Test
    void undoChargeOffReversesSpecifiedDueDateDeferralCreatedBeforeDueDate() {
        final Loan loan = mockLoan();
        final LocalDate chargeOffDate = START.plusDays(2);
        final LocalDate chargeDueDate = START.plusDays(7);
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, chargeOffDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        LoanTransactionRelation.linkToTransaction(deferredTxn, chargeOffTxn, LoanTransactionRelationTypeEnum.RELATED);
        final LoanCharge charge = org.mockito.Mockito.mock(LoanCharge.class);
        when(charge.getId()).thenReturn(22L);
        when(charge.isSpecifiedDueDate()).thenReturn(true);
        when(charge.getDueLocalDate()).thenReturn(chargeDueDate);
        when(charge.getAmountWaived(EUR)).thenReturn(Money.zero(EUR));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), chargeOffDate, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setLoanCharge(charge);
        balance.setChargedOffAmount(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnLoanUndoChargeOff(chargeOffTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("10.00");
        verify(loanDeferredChargeWritePlatformService).reverseForLoanCharge(22L);
        verify(loanDeferredChargeWritePlatformService, never()).createForEffectiveCharge(any(), any(), any());
    }

    @Test
    void undoChargeOffKeepsSpecifiedDueDateDeferralCreatedByContractTermination() {
        final Loan loan = mockLoan();
        final LocalDate terminationDate = START.plusDays(4);
        final LocalDate chargeOffDate = START.plusDays(7);
        final LocalDate chargeDueDate = START.plusDays(14);
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, chargeOffDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        LoanTransactionRelation.linkToTransaction(deferredTxn, terminationTxn, LoanTransactionRelationTypeEnum.RELATED);
        final LoanCharge charge = org.mockito.Mockito.mock(LoanCharge.class);
        when(charge.getId()).thenReturn(22L);
        when(charge.isSpecifiedDueDate()).thenReturn(true);
        when(charge.getDueLocalDate()).thenReturn(chargeDueDate);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), terminationDate, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setLoanCharge(charge);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnLoanUndoChargeOff(chargeOffTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(loanDeferredChargeWritePlatformService, never()).reverseForLoanCharge(any());
    }

    @Test
    void chargeOffReplay_reversesOldRelatedReleaseAndReleasesAgainstNewChargeOff() {
        final Loan loan = mockLoan();
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction oldChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction newChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(new BigDecimal("7.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));

        underTest.processDeferredChargeAmortizationOnLoanChargeOff(loan, oldChargeOff);

        final LoanTransaction oldRelease = loan.getLoanTransactions().stream()
                .filter(t -> LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION.equals(t.getTypeOf())).findFirst().orElseThrow();
        assertThat(oldRelease.getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && oldChargeOff.equals(rel.getToTransaction()));

        underTest.processDeferredChargeAmortizationOnChargeOffReplay(oldChargeOff, newChargeOff);

        assertThat(oldRelease.isReversed()).isTrue();
        final List<LoanTransaction> releases = loan.getLoanTransactions().stream()
                .filter(t -> LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION.equals(t.getTypeOf())).toList();
        assertThat(releases).hasSize(2);
        final LoanTransaction newRelease = releases.stream().filter(t -> !t.isReversed()).findFirst().orElseThrow();
        assertThat(newRelease.getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && newChargeOff.equals(rel.getToTransaction()));
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("7.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void chargeOffReplay_skipsRereleaseWhenChargeAlreadyWaived() {
        final Loan loan = mockLoan();
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction oldChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction newChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanCharge loanCharge = org.mockito.Mockito.mock(LoanCharge.class);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setLoanCharge(loanCharge);
        balance.setUnrecognizedAmount(new BigDecimal("7.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanChargeOff(loan, oldChargeOff);
        when(loanCharge.getAmountWaived(EUR)).thenReturn(Money.of(EUR, new BigDecimal("10.00")));
        underTest.processDeferredChargeAmortizationOnChargeOffReplay(oldChargeOff, newChargeOff);

        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("7.00");
        assertThat(loan.getLoanTransactions().stream().filter(t -> LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION.equals(t.getTypeOf()))
                .filter(t -> !t.isReversed()).count()).isZero();
    }

    @Test
    void chargeOffReplay_repostsAmAdjOfEarlierWaiveAgainstReplayedChargeOff() {
        final Loan loan = mockLoan();
        when(loan.isChargedOff()).thenReturn(true);
        final LoanTransaction oldChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction newChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        when(loan.findChargedOffTransaction()).thenReturn(oldChargeOff);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("10.00"), START);
        final LoanCharge loanCharge = org.mockito.Mockito.mock(LoanCharge.class);
        when(loanCharge.getAmountWaived(EUR)).thenReturn(Money.of(EUR, new BigDecimal("10.00")));
        when(waive.isChargesWaiver()).thenReturn(true);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setLoanCharge(loanCharge);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findBalanceForAdjustment(30L)).thenReturn(balance);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(waive);
        underTest.processDeferredChargeAmortizationOnChargeOffReplay(oldChargeOff, newChargeOff);

        final List<LoanTransaction> adjustments = loan.getLoanTransactions().stream()
                .filter(t -> LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT.equals(t.getTypeOf())).toList();
        assertThat(adjustments).hasSize(2);
        assertThat(adjustments.getFirst().isReversed()).isTrue();
        final LoanTransaction reposted = adjustments.getLast();
        assertThat(reposted.isReversed()).isFalse();
        assertThat(reposted.getAmount()).isEqualByComparingTo("3.00");
        assertThat(reposted.getTransactionDate()).isEqualTo(START.plusDays(2));
        assertThat(reposted.getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && newChargeOff.equals(rel.getToTransaction()));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void tillDate_skipsWhenUnrecognizedZeroAndNoAdjustmentRelationsEvenIfAmountAdjustmentFolded() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setAmountAdjustment(new BigDecimal("7.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(4), true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void closure_usesUnpairedAmountAdjustmentSoFoldedChargeOffDoesNotRecognizeAgain() {
        final Loan loan = mockLoan();
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);
        when(loan.getClosedOnDate()).thenReturn(START.plusDays(5));
        when(loan.isChargedOff()).thenReturn(false);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        // After undo charge-off following a post-charge-off waive: charged_off folded into amount_adjustment, no
        // ADJUSTMENT relation; already amortized equals the pre-charge-off fee income.
        balance.setAmountAdjustment(new BigDecimal("7.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));

        underTest.processDeferredChargeAmortizationOnLoanClosure(loan, true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void chargedOffLifecycleAdjustment_newWaiveKeepsRecognizedIncomeAndPostsNoAdjustment() {
        final Loan loan = mockLoan();
        when(loan.isChargedOff()).thenReturn(true);
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        when(loan.findChargedOffTransaction()).thenReturn(chargeOffTxn);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("10.00"), START);
        when(waive.isChargesWaiver()).thenReturn(true);
        when(waive.getUnrecognizedIncomePortion()).thenReturn(new BigDecimal("7.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("7.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("7.00"));

        when(loanDeferredChargeBalanceRepository.findBalanceForAdjustment(30L)).thenReturn(balance);
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(waive);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("7.00");
    }

    @Test
    void chargedOffLifecycleAdjustment_newWaiveReleasesTheAmountStillDeferredAfterTheWaiver() {
        final Loan loan = mockLoan();
        when(loan.isChargedOff()).thenReturn(true);
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(7));
        when(loan.findChargedOffTransaction()).thenReturn(chargeOffTxn);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("5.00"), START.plusDays(9));
        when(waive.isChargesWaiver()).thenReturn(true);
        when(waive.getUnrecognizedIncomePortion()).thenReturn(new BigDecimal("5.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START.plusDays(8),
                START.plusDays(27), ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("5.00"));
        balance.setUnrecognizedAmount(new BigDecimal("5.00"));
        balance.setChargedOffAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findBalanceForAdjustment(30L)).thenReturn(balance);
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(waive);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction release = txnCaptor.getValue();
        assertThat(release.getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION);
        assertThat(release.getAmount()).isEqualByComparingTo("5.00");
        assertThat(release.getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && chargeOffTxn.equals(rel.getToTransaction()));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("5.00");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("5.00");
    }

    @Test
    void chargedOffLifecycleAdjustment_newWaiveReleasesTheChargeAdjustmentMadeAfterTheChargeOff() {
        final Loan loan = mockLoan();
        when(loan.isChargedOff()).thenReturn(true);
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        when(loan.findChargedOffTransaction()).thenReturn(chargeOffTxn);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction adjustment = mockDeferredChargeTxn(loan, new BigDecimal("7.00"), 31L);
        stubAdjustmentDate(adjustment, START.plusDays(3));
        // The rest of the charge is recognized already, so the waiver has no deferred part.
        final LoanTransaction waive = mockNewWaive(loan, "3.00", "0.00", START);
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        balance.setAmountAdjustment(new BigDecimal("7.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findBalanceForAdjustment(30L)).thenReturn(balance);
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(adjustment, waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));
        stubAmortizationSaves(deferredTxn);

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(waive);

        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION, "7.00");
        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void chargeOffReplay_keepsRecognizedIncomeOfAnEarlierNewWaive() {
        final Loan loan = mockLoan();
        final LoanTransaction oldChargeOff = mockChargeOffTxn(loan, START);
        final LoanTransaction newChargeOff = mockChargeOffTxn(loan, START);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockNewWaive(loan, "10.00", "9.00", START);
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        balance.setAmountAdjustment(new BigDecimal("9.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("1.00"));

        underTest.processDeferredChargeAmortizationOnChargeOffReplay(oldChargeOff, newChargeOff);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    private LoanTransaction mockNewWaive(final Loan loan, final String amount, final String deferredPart, final LocalDate transactionDate) {
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal(amount), transactionDate);
        when(waive.isChargesWaiver()).thenReturn(true);
        when(waive.getTypeOf()).thenReturn(LoanTransactionType.WAIVE_CHARGES);
        when(waive.getUnrecognizedIncomePortion()).thenReturn(new BigDecimal(deferredPart));
        return waive;
    }

    @Test
    void chargedOffLifecycleAdjustment_postsAmAdjForIncomeAboveTargetOnChargeOffDateRelatedToChargeOff() {
        final Loan loan = mockLoan();
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        when(loan.findChargedOffTransaction()).thenReturn(chargeOffTxn);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("10.00"), START);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        // State after the due-date waive: charge-off release reversed on replay, waive applied on the open-loan path.
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findBalanceForAdjustment(30L)).thenReturn(balance);
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(waive);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction adjustment = txnCaptor.getValue();
        assertThat(adjustment.getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(adjustment.getAmount()).isEqualByComparingTo("3.00");
        assertThat(adjustment.getTransactionDate()).isEqualTo(START.plusDays(2));
        assertThat(adjustment.getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && chargeOffTxn.equals(rel.getToTransaction()));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(journalEntryPoster).postJournalEntriesForLoanTransaction(eq(adjustment), eq(false), eq(false));
        verify(businessEventNotifierService)
                .notifyPostBusinessEvent(any(LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent.class));
    }

    @Test
    void chargedOffLifecycleAdjustment_postsAmAdjWhenDatedOnChargeOffDate() {
        final Loan loan = mockLoan();
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getChargedOffOnDate()).thenReturn(START);
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START);
        when(loan.findChargedOffTransaction()).thenReturn(chargeOffTxn);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("10.00"), START);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        // State after the due-date waive: charge-off release reversed on replay, waive applied on the open-loan path.
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findBalanceForAdjustment(30L)).thenReturn(balance);
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("1.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(waive);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction adjustment = txnCaptor.getValue();
        assertThat(adjustment.getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(adjustment.getAmount()).isEqualByComparingTo("1.00");
        assertThat(adjustment.getTransactionDate()).isEqualTo(START);
        assertThat(adjustment.getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && chargeOffTxn.equals(rel.getToTransaction()));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(journalEntryPoster).postJournalEntriesForLoanTransaction(eq(adjustment), eq(false), eq(false));
        verify(businessEventNotifierService)
                .notifyPostBusinessEvent(any(LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent.class));
    }

    @Test
    void chargedOffLifecycleAdjustment_noOpWhenDatedAfterChargeOff() {
        final Loan loan = lenientChargedOffLoan(true);
        final LoanTransaction lifecycle = mockLifecycleTxn(loan, new BigDecimal("7.00"), START.plusDays(3));

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(lifecycle);

        verify(loanDeferredChargeBalanceRepository, never()).findBalanceForAdjustment(any());
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void chargedOffLifecycleAdjustment_noOpWhenWaiveDatedAfterChargeOffHasNoAdjustmentLink() {
        final Loan loan = lenientChargedOffLoan(true);
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        when(loan.findChargedOffTransaction()).thenReturn(chargeOffTxn);
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("10.00"), START.plusDays(3));
        when(waive.isChargesWaiver()).thenReturn(true);
        when(loanDeferredChargeBalanceRepository.findBalanceForAdjustment(30L)).thenReturn(null);

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(waive);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void chargedOffLifecycleAdjustment_noOpWhenLoanNotChargedOff() {
        final Loan loan = lenientChargedOffLoan(false);
        final LoanTransaction lifecycle = mockLifecycleTxn(loan, new BigDecimal("10.00"), START);

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(lifecycle);

        verify(loanDeferredChargeBalanceRepository, never()).findBalanceForAdjustment(any());
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void chargedOffLifecycleAdjustment_noOpWhenNothingRecognizedAboveTarget() {
        final Loan loan = mockLoan();
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        when(loan.findChargedOffTransaction()).thenReturn(chargeOffTxn);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("10.00"), START);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findBalanceForAdjustment(30L)).thenReturn(balance);
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(waive);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void lengtheningMaturitySpreadsRemainingOverDaysLeftWithoutClawback() {
        final LocalDate originalMaturity = START.plusDays(5);
        final Loan loan = mockLoan();
        when(loan.getMaturityDate()).thenReturn(MATURITY);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(originalMaturity);
        balance.setUnrecognizedAmount(new BigDecimal("4.00"));
        stubRecognizedWindow(balance, deferredTxn, new BigDecimal("6.00"),
                List.of(mapping(START, "2.00"), mapping(START.plusDays(1), "2.00"), mapping(START.plusDays(2), "2.00")));
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(3), true);

        final BigDecimal remainingDay = org.apache.fineract.portfolio.loanaccount.util.EqualAmortizationUtil
                .calculateTotalAmortizationTillDate(new BigDecimal("4.00"), START.plusDays(3), List.of(), MATURITY, START.plusDays(4), EUR)
                .getAmount();
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(new BigDecimal("4.00").subtract(remainingDay));
        assertThat(balance.getWindowStartDate()).isEqualTo(START.plusDays(3));
        assertThat(balance.getRecognizedBeforeWindow()).isEqualByComparingTo("6.00");
        assertThat(balance.getAppliedWindowEndDate()).isEqualTo(MATURITY);
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo(remainingDay);
        verify(loanTransactionRepository, times(1)).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void shorteningMaturityBooksTheRemainderWhenTheNewEndIsReached() {
        final Loan loan = mockLoan();
        when(loan.getMaturityDate()).thenReturn(START.plusDays(3));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(START.plusDays(5));
        balance.setUnrecognizedAmount(new BigDecimal("4.00"));
        stubRecognizedWindow(balance, deferredTxn, new BigDecimal("6.00"),
                List.of(mapping(START, "2.00"), mapping(START.plusDays(1), "2.00"), mapping(START.plusDays(2), "2.00")));
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(3), true);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("4.00");
    }

    @Test
    void numberOfDaysWindowUnchangedWhenMaturityMovesPastStoredEnd() {
        final Loan loan = mockLoan();
        when(loan.getMaturityDate()).thenReturn(MATURITY);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(10),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(START.plusDays(10));
        balance.setUnrecognizedAmount(new BigDecimal("9.00"));
        stubRecognizedWindow(balance, deferredTxn, new BigDecimal("1.00"), List.of(mapping(START, "1.00")));
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(1), true);

        assertThat(balance.getWindowStartDate()).isNull();
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("8.00");
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("1.00");
    }

    @Test
    void numberOfDaysCapMovesWhenMaturityShortensBelowStoredEnd() {
        final Loan loan = mockLoan();
        when(loan.getMaturityDate()).thenReturn(START.plusDays(4));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(10),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(START.plusDays(10));
        balance.setUnrecognizedAmount(new BigDecimal("8.00"));
        stubRecognizedWindow(balance, deferredTxn, new BigDecimal("2.00"),
                List.of(mapping(START, "1.00"), mapping(START.plusDays(1), "1.00")));
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(2), true);

        final BigDecimal remainingDay = org.apache.fineract.portfolio.loanaccount.util.EqualAmortizationUtil
                .calculateTotalAmortizationTillDate(new BigDecimal("8.00"), START.plusDays(2), List.of(), START.plusDays(4),
                        START.plusDays(3), EUR)
                .getAmount();
        assertThat(balance.getWindowStartDate()).isEqualTo(START.plusDays(2));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(new BigDecimal("8.00").subtract(remainingDay));
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo(remainingDay);
    }

    @Test
    void adjustmentAfterRebaseReducesRemainingFromTheAdjustmentDate() {
        final Loan loan = mockLoan();
        when(loan.getMaturityDate()).thenReturn(MATURITY);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(MATURITY);
        balance.setWindowStartDate(START.plusDays(3));
        balance.setRecognizedBeforeWindow(new BigDecimal("6.00"));
        balance.setAmountAdjustment(new BigDecimal("1.00"));
        balance.setUnrecognizedAmount(new BigDecimal("3.00"));
        final LoanTransaction adjustment = mockLifecycleTxn(loan, new BigDecimal("1.00"), START.plusDays(3));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(adjustment));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("6.00"));
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("6.00"));
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(10L, 1L))
                .thenReturn(List.of(mapping(START, "2.00"), mapping(START.plusDays(1), "2.00"), mapping(START.plusDays(2), "2.00")));
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(3), true);

        final BigDecimal remainingDay = org.apache.fineract.portfolio.loanaccount.util.EqualAmortizationUtil
                .calculateTotalAmortizationTillDate(new BigDecimal("4.00"), START.plusDays(3),
                        List.of(new org.apache.fineract.portfolio.loanaccount.util.EqualAmortizationUtil.AmortizationAdjustment(
                                START.plusDays(3), new BigDecimal("1.00"))),
                        MATURITY, START.plusDays(4), EUR)
                .getAmount();
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(new BigDecimal("3.00").subtract(remainingDay));
    }

    @Test
    void tillDateBeforeALaterAdjustmentAfterRebaseKeepsRecognizedIncomeAndBooksTheRemainingDay() {
        final Loan loan = mockLoan();
        when(loan.getMaturityDate()).thenReturn(MATURITY);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(MATURITY);
        balance.setWindowStartDate(START.plusDays(3));
        balance.setRecognizedBeforeWindow(new BigDecimal("6.00"));
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        final LoanTransaction adjustment = mockLifecycleTxn(loan, new BigDecimal("10.00"), START.plusDays(5));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(adjustment));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("6.00"));
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("6.00"));
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(10L, 1L))
                .thenReturn(List.of(mapping(START, "2.00"), mapping(START.plusDays(1), "2.00"), mapping(START.plusDays(2), "2.00")));
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(3), true);

        final BigDecimal remainingDay = org.apache.fineract.portfolio.loanaccount.util.EqualAmortizationUtil
                .calculateTotalAmortizationTillDate(new BigDecimal("4.00"), START.plusDays(3), List.of(), MATURITY, START.plusDays(4), EUR)
                .getAmount();
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo(remainingDay);
        assertThat(txnCaptor.getValue().getTransactionDate()).isEqualTo(START.plusDays(3));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(new BigDecimal("4.00").subtract(remainingDay));
    }

    @Test
    void fullWaiveAfterRebaseClawsBackIncomeRecognizedBeforeTheNewWindow() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(MATURITY);
        balance.setWindowStartDate(START.plusDays(3));
        balance.setRecognizedBeforeWindow(new BigDecimal("6.00"));
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(new BigDecimal("4.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("10.00"), START.plusDays(4));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("6.00"));
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("6.00"));
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(10L, 1L))
                .thenReturn(List.of(mapping(START, "2.00"), mapping(START.plusDays(1), "2.00"), mapping(START.plusDays(2), "2.00")));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(4), true);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("6.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void secondRescheduleRebasesTheThenRemainingAmount() {
        final Loan loan = mockLoan();
        when(loan.getMaturityDate()).thenReturn(MATURITY.plusDays(10));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(MATURITY);
        balance.setWindowStartDate(START.plusDays(3));
        balance.setRecognizedBeforeWindow(new BigDecimal("6.00"));
        balance.setUnrecognizedAmount(new BigDecimal("3.85"));
        stubRecognizedWindow(balance, deferredTxn, new BigDecimal("6.15"), List.of(mapping(START, "2.00"),
                mapping(START.plusDays(1), "2.00"), mapping(START.plusDays(2), "2.00"), mapping(START.plusDays(3), "0.15")));
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(4), true);

        final BigDecimal remainingDay = org.apache.fineract.portfolio.loanaccount.util.EqualAmortizationUtil
                .calculateTotalAmortizationTillDate(new BigDecimal("3.85"), START.plusDays(4), List.of(), MATURITY.plusDays(10),
                        START.plusDays(5), EUR)
                .getAmount();
        assertThat(balance.getWindowStartDate()).isEqualTo(START.plusDays(4));
        assertThat(balance.getRecognizedBeforeWindow()).isEqualByComparingTo("6.15");
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo(remainingDay);
    }

    @Test
    void undoRescheduleSpreadsRemainingOverTheRestoredWindow() {
        final Loan loan = mockLoan();
        when(loan.getMaturityDate()).thenReturn(START.plusDays(5));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(MATURITY);
        balance.setWindowStartDate(START.plusDays(3));
        balance.setRecognizedBeforeWindow(new BigDecimal("6.00"));
        balance.setUnrecognizedAmount(new BigDecimal("3.85"));
        stubRecognizedWindow(balance, deferredTxn, new BigDecimal("6.15"), List.of(mapping(START, "2.00"),
                mapping(START.plusDays(1), "2.00"), mapping(START.plusDays(2), "2.00"), mapping(START.plusDays(3), "0.15")));
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(4), true);

        // Restored window ends 06 Jan; remaining 3.85 over 04-06 Jan, till 05 Jan is day 04.
        final BigDecimal remainingDay = org.apache.fineract.portfolio.loanaccount.util.EqualAmortizationUtil
                .calculateTotalAmortizationTillDate(new BigDecimal("3.85"), START.plusDays(4), List.of(), START.plusDays(5),
                        START.plusDays(5), EUR)
                .getAmount();
        assertThat(balance.getAppliedWindowEndDate()).isEqualTo(START.plusDays(5));
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo(remainingDay);
    }

    @Test
    void chargeAddedAfterRescheduleUsesItsOwnDateAndCurrentMaturity() {
        final Loan loan = mockLoan();
        when(loan.getMaturityDate()).thenReturn(MATURITY);
        final LoanTransaction existingTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 10L);
        final LoanTransaction addedTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 11L);
        final LoanDeferredChargeBalance existing = openBalance(loan, existingTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        existing.setAppliedWindowEndDate(START.plusDays(5));
        existing.setUnrecognizedAmount(new BigDecimal("4.00"));
        final LoanDeferredChargeBalance added = openBalance(loan, addedTxn, new BigDecimal("10.00"), START.plusDays(3), START.plusDays(13),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(existing, added));
        when(loanTransactionRepository.findAdjustments(any())).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("6.00"));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(11L, 1L)).thenReturn(BigDecimal.ZERO);
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(any(), eq(1L))).thenReturn(BigDecimal.ZERO);
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(10L, 1L))
                .thenReturn(List.of(mapping(START, "2.00"), mapping(START.plusDays(1), "2.00"), mapping(START.plusDays(2), "2.00")));
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(11L, 1L))
                .thenReturn(List.of());
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(any(), any(BigDecimal.class),
                eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, ((LoanTransaction) inv.getArgument(0)).getId(), null, null,
                        AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(3), true);

        assertThat(added.getAppliedWindowEndDate()).isEqualTo(START.plusDays(13));
        assertThat(added.getWindowStartDate()).isNull();
        assertThat(added.getUnrecognizedAmount()).isEqualByComparingTo("9.00");
    }

    @Test
    void contractTerminationCatchUpThenReleasesRemainingWithRelatedLink() {
        final Loan loan = mockLoan();
        final LocalDate terminationDate = START.plusDays(3);
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(MATURITY);
        balance.setUnrecognizedAmount(new BigDecimal("10.00"));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationOnContractTermination(loan, terminationTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getChargedOffAmount()).isNull();
        assertThat(balance.isClosed()).isFalse();
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository, times(2)).saveAndFlush(txnCaptor.capture());
        final LoanTransaction release = txnCaptor.getAllValues().get(1);
        assertThat(release.getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION);
        assertThat(release.getTransactionDate()).isEqualTo(terminationDate);
        assertThat(release.getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && terminationTxn.equals(rel.getToTransaction()));
        assertThat(balance.isProcessedByContractTermination()).isTrue();
    }

    @Test
    void contractTerminationCatchUpKeepsTheAppliedWindowWhenTerminationShortensMaturity() {
        final Loan loan = mockLoan();
        final LocalDate originalMaturity = START.plusDays(5);
        final LocalDate terminationDate = START.plusDays(3);
        when(loan.getMaturityDate()).thenReturn(terminationDate);
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(originalMaturity);
        balance.setUnrecognizedAmount(new BigDecimal("4.00"));
        stubRecognizedWindow(balance, deferredTxn, new BigDecimal("6.00"),
                List.of(mapping(START, "2.00"), mapping(START.plusDays(1), "2.00"), mapping(START.plusDays(2), "2.00")));
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationOnContractTermination(loan, terminationTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getAppliedWindowEndDate()).isEqualTo(originalMaturity);
        assertThat(balance.getWindowStartDate()).isNull();
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository, times(2)).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getAllValues().get(0).getAmount()).isEqualByComparingTo("2.00");
        assertThat(txnCaptor.getAllValues().get(0).getLoanTransactionRelations()).isEmpty();
        final LoanTransaction release = txnCaptor.getAllValues().get(1);
        assertThat(release.getAmount()).isEqualByComparingTo("2.00");
        assertThat(release.getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && terminationTxn.equals(rel.getToTransaction()));
    }

    @Test
    void contractTerminationCatchUpSkipsABalanceAlreadyReleasedAfterALaterAdjustment() {
        final Loan loan = mockLoan();
        final LocalDate originalMaturity = START.plusDays(5);
        final LocalDate terminationDate = START.plusDays(4);
        when(loan.getMaturityDate()).thenReturn(terminationDate);
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(originalMaturity);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnContractTermination(loan, terminationTxn);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.isProcessedByContractTermination()).isTrue();
    }

    @Test
    void tillDateAfterContractTerminationPostsAdjustmentOnTheAdjustmentDate() {
        final Loan loan = mockLoan();
        when(loan.isContractTermination()).thenReturn(true);
        final LocalDate originalMaturity = START.plusDays(90);
        final LocalDate terminationDate = START.plusDays(4);
        final LocalDate adjustmentDate = START.plusDays(5);
        when(loan.getMaturityDate()).thenReturn(terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction adjustment = mockLifecycleTxn(loan, new BigDecimal("10.00"), adjustmentDate);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(originalMaturity);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(adjustment));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("10.00"));
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("10.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, adjustmentDate, true);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("10.00");
        assertThat(txnCaptor.getValue().getTransactionDate()).isEqualTo(adjustmentDate);
    }

    @Test
    void tillDateAfterContractTerminationPostsAdjustmentWhenSpecifiedDueDateIsStillLater() {
        final Loan loan = mockLoan();
        when(loan.isContractTermination()).thenReturn(true);
        final LocalDate originalMaturity = START.plusDays(20);
        final LocalDate terminationDate = START.plusDays(4);
        final LocalDate adjustmentDate = START.plusDays(5);
        final LocalDate chargeDueDate = START.plusDays(14);
        when(loan.getMaturityDate()).thenReturn(terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction adjustment = mockLifecycleTxn(loan, new BigDecimal("4.00"), adjustmentDate);
        final LoanCharge charge = org.mockito.Mockito.mock(LoanCharge.class);
        when(charge.isSpecifiedDueDate()).thenReturn(true);
        when(charge.getDueLocalDate()).thenReturn(chargeDueDate);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), terminationDate, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setLoanCharge(charge);
        balance.setAppliedWindowEndDate(originalMaturity);
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(adjustment));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("10.00"));
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("10.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationTillDate(loan, adjustmentDate, true);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("4.00");
        assertThat(txnCaptor.getValue().getTransactionDate()).isEqualTo(adjustmentDate);
    }

    @Test
    void tillDateOnDueDateAfterContractTerminationRecognizesChargeAddedAfterTerminationInOneShot() {
        final Loan loan = mockLoan();
        when(loan.isContractTermination()).thenReturn(true);
        final LocalDate terminationDate = START.plusDays(4);
        final LocalDate dueDate = START.plusDays(14);
        when(loan.getMaturityDate()).thenReturn(terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanCharge charge = org.mockito.Mockito.mock(LoanCharge.class);
        when(charge.isSpecifiedDueDate()).thenReturn(true);
        when(charge.getDueLocalDate()).thenReturn(dueDate);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), dueDate, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setLoanCharge(charge);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationTillDate(loan, dueDate, true);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("10.00");
        assertThat(txnCaptor.getValue().getTransactionDate()).isEqualTo(dueDate);
    }

    @Test
    void tillDateBeforeALaterAdjustmentAfterContractTerminationDoesNotPostAmAdj() {
        final Loan loan = mockLoan();
        when(loan.isContractTermination()).thenReturn(true);
        final LocalDate originalMaturity = START.plusDays(90);
        final LocalDate terminationDate = START.plusDays(4);
        final LocalDate adjustmentDate = START.plusDays(5);
        when(loan.getMaturityDate()).thenReturn(terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction adjustment = mockLifecycleTxn(loan, new BigDecimal("10.00"), adjustmentDate);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(originalMaturity);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(adjustment));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("10.00"));
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("10.00"));

        underTest.processDeferredChargeAmortizationTillDate(loan, terminationDate, true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("10.00");
    }

    @Test
    void undoContractTerminationFollowsReplayedRelationWhenTerminationWasReplaced() {
        final Loan loan = mockLoan();
        final LocalDate terminationDate = START.plusDays(3);
        final LoanTransaction originalTermination = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction replayedTermination = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransactionRelation replayedRelation = org.mockito.Mockito.mock(LoanTransactionRelation.class);
        when(replayedRelation.getRelationType()).thenReturn(LoanTransactionRelationTypeEnum.REPLAYED);
        when(replayedRelation.getToTransaction()).thenReturn(originalTermination);
        when(replayedTermination.getLoanTransactionRelations()).thenReturn(new java.util.HashSet<>(List.of(replayedRelation)));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction release = LoanTransaction.deferredChargeAmortization(loan, terminationDate, new BigDecimal("6.00"),
                BigDecimal.ZERO, ExternalId.generate());
        ReflectionTestUtils.setField(release, "id", 88L);
        LoanTransactionRelation.linkToTransaction(release, originalTermination, LoanTransactionRelationTypeEnum.RELATED);
        loan.addLoanTransaction(release);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanAmortizationAllocationService.fetchLoanTransactionAllocationByAmortizationLoanTransactionId(88L, 1L)).thenReturn(
                List.of(new LoanAmortizationAllocationMapping(1L, 10L, terminationDate, 88L, AmortizationType.AM, new BigDecimal("6.00"))));
        when(loanDeferredChargeBalanceRepository.findByLoanTransactionId(10L)).thenReturn(Optional.of(balance));

        underTest.processDeferredChargeAmortizationOnUndoContractTermination(replayedTermination);

        assertThat(release.isReversed()).isTrue();
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("6.00");
    }

    @Test
    void balanceWithoutAppliedWindowContinuesOnTheOriginalWindowAndRebasesAtTheNextMaturityChange() {
        final Loan loan = mockLoan();
        final LocalDate originalMaturity = START.plusDays(5);
        final LocalDate lengthenedMaturity = START.plusDays(11);
        when(loan.getMaturityDate()).thenReturn(originalMaturity);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        ReflectionTestUtils.setField(balance, "id", 55L);
        balance.setUnrecognizedAmount(new BigDecimal("6.00"));
        stubRecognizedWindow(balance, deferredTxn, new BigDecimal("4.00"),
                List.of(mapping(START, "2.00"), mapping(START.plusDays(1), "2.00")));
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(2), true);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("4.00");
        assertThat(balance.getAppliedWindowEndDate()).isEqualTo(originalMaturity);
        assertThat(balance.getWindowStartDate()).isNull();
        verify(loanDeferredChargeWindowHistoryRepository, never()).save(any(LoanDeferredChargeWindowHistory.class));

        when(loan.getMaturityDate()).thenReturn(lengthenedMaturity);
        stubRecognizedWindow(balance, deferredTxn, new BigDecimal("6.00"),
                List.of(mapping(START, "2.00"), mapping(START.plusDays(1), "2.00"), mapping(START.plusDays(2), "2.00")));

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(3), true);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("3.50");
        assertThat(balance.getAppliedWindowEndDate()).isEqualTo(lengthenedMaturity);
        assertThat(balance.getWindowStartDate()).isEqualTo(START.plusDays(3));
        assertThat(balance.getRecognizedBeforeWindow()).isEqualByComparingTo("6.00");
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository, times(2)).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getAllValues().getFirst().getAmount()).isEqualByComparingTo("2.00");
        assertThat(txnCaptor.getAllValues().get(1).getAmount()).isEqualByComparingTo("0.50");
    }

    @Test
    void backdatedChargeOffBeforeTwoReschedulesRestoresTheOriginalWindow() {
        final LocalDate originalMaturity = START.plusDays(20);
        final LocalDate firstLengthenedMaturity = START.plusDays(40);
        final LocalDate secondLengthenedMaturity = START.plusDays(60);
        final Loan loan = mockLoan();
        when(loan.getMaturityDate()).thenReturn(secondLengthenedMaturity);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("20.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("20.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        ReflectionTestUtils.setField(balance, "id", 55L);
        balance.setAppliedWindowEndDate(originalMaturity);
        final LoanDeferredChargeWindowHistory original = LoanDeferredChargeWindowHistory.snapshot(balance);
        balance.setAppliedWindowEndDate(firstLengthenedMaturity);
        balance.setWindowStartDate(START.plusDays(5));
        balance.setRecognizedBeforeWindow(new BigDecimal("5.00"));
        final LoanDeferredChargeWindowHistory afterFirstReschedule = LoanDeferredChargeWindowHistory.snapshot(balance);
        balance.setAppliedWindowEndDate(secondLengthenedMaturity);
        balance.setWindowStartDate(START.plusDays(8));
        balance.setRecognizedBeforeWindow(new BigDecimal("6.29"));
        balance.setUnrecognizedAmount(new BigDecimal("17.00"));
        when(loanDeferredChargeWindowHistoryRepository.findFirstByBalanceIdOrderByIdDesc(55L)).thenReturn(Optional.of(afterFirstReschedule),
                Optional.of(original));
        stubRecognizedWindow(balance, deferredTxn, new BigDecimal("3.00"),
                List.of(mapping(START, "1.00"), mapping(START.plusDays(1), "1.00"), mapping(START.plusDays(2), "1.00")));

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(2), true);

        assertThat(balance.getAppliedWindowEndDate()).isEqualTo(originalMaturity);
        assertThat(balance.getWindowStartDate()).isNull();
        assertThat(balance.getRecognizedBeforeWindow()).isNull();
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("17.00");
        verify(loanDeferredChargeWindowHistoryRepository).delete(afterFirstReschedule);
        verify(loanDeferredChargeWindowHistoryRepository).delete(original);
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void backdatedChargeOffBetweenTwoReschedulesRestoresOnlyTheLaterWindow() {
        final LocalDate firstLengthenedMaturity = START.plusDays(40);
        final Loan loan = mockLoan();
        when(loan.getMaturityDate()).thenReturn(START.plusDays(60));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("20.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("20.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        ReflectionTestUtils.setField(balance, "id", 55L);
        balance.setAppliedWindowEndDate(firstLengthenedMaturity);
        balance.setWindowStartDate(START.plusDays(5));
        balance.setRecognizedBeforeWindow(new BigDecimal("5.00"));
        final LoanDeferredChargeWindowHistory afterFirstReschedule = LoanDeferredChargeWindowHistory.snapshot(balance);
        balance.setAppliedWindowEndDate(START.plusDays(60));
        balance.setWindowStartDate(START.plusDays(8));
        balance.setRecognizedBeforeWindow(new BigDecimal("6.29"));
        when(loanDeferredChargeWindowHistoryRepository.findFirstByBalanceIdOrderByIdDesc(55L))
                .thenReturn(Optional.of(afterFirstReschedule));
        stubRecognizedWindow(balance, deferredTxn, new BigDecimal("5.00"), List.of(mapping(START.plusDays(4), "5.00")));
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationTillDate(loan, START.plusDays(6), true);

        assertThat(balance.getAppliedWindowEndDate()).isEqualTo(firstLengthenedMaturity);
        assertThat(balance.getWindowStartDate()).isEqualTo(START.plusDays(5));
        assertThat(balance.getRecognizedBeforeWindow()).isEqualByComparingTo("5.00");
        // 15.00 remains for the 35 days from START + 5 to START + 40. Two of these days are recognized.
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("14.14");
        verify(loanDeferredChargeWindowHistoryRepository, times(1)).delete(any(LoanDeferredChargeWindowHistory.class));
    }

    @Test
    void backdatedChargeOffRestoresTheWindowInEffectBeforeTheReschedule() {
        final LocalDate originalMaturity = START.plusDays(20);
        final LocalDate lengthenedMaturity = START.plusDays(40);
        final LocalDate chargeOffDate = START.plusDays(2);
        final Loan loan = mockLoan();
        when(loan.getMaturityDate()).thenReturn(lengthenedMaturity);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("20.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("20.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        ReflectionTestUtils.setField(balance, "id", 55L);
        balance.setAppliedWindowEndDate(lengthenedMaturity);
        balance.setWindowStartDate(START.plusDays(5));
        balance.setRecognizedBeforeWindow(new BigDecimal("5.00"));
        balance.setUnrecognizedAmount(new BigDecimal("17.00"));
        final LoanDeferredChargeWindowHistory previous = LoanDeferredChargeWindowHistory.snapshot(balance);
        previous.setAppliedWindowEndDate(originalMaturity);
        previous.setWindowStartDate(null);
        previous.setRecognizedBeforeWindow(null);
        when(loanDeferredChargeWindowHistoryRepository.findFirstByBalanceIdOrderByIdDesc(55L)).thenReturn(Optional.of(previous));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(10L, 1L))
                .thenReturn(List.of(mapping(START, "1.00"), mapping(START.plusDays(1), "1.00"), mapping(START.plusDays(2), "1.00")));

        underTest.processDeferredChargeAmortizationTillDate(loan, chargeOffDate, true);

        assertThat(balance.getAppliedWindowEndDate()).isEqualTo(originalMaturity);
        assertThat(balance.getWindowStartDate()).isNull();
        assertThat(balance.getRecognizedBeforeWindow()).isNull();
        verify(loanDeferredChargeWindowHistoryRepository).delete(previous);
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void undoContractTerminationReversesOnlyTheRelatedRelease() {
        final Loan loan = mockLoan();
        final LocalDate terminationDate = START.plusDays(3);
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction catchUp = LoanTransaction.deferredChargeAmortization(loan, terminationDate, new BigDecimal("1.00"),
                BigDecimal.ZERO, ExternalId.generate());
        loan.addLoanTransaction(catchUp);
        final LoanTransaction release = LoanTransaction.deferredChargeAmortization(loan, terminationDate, new BigDecimal("6.00"),
                BigDecimal.ZERO, ExternalId.generate());
        ReflectionTestUtils.setField(release, "id", 88L);
        LoanTransactionRelation.linkToTransaction(release, terminationTxn, LoanTransactionRelationTypeEnum.RELATED);
        loan.addLoanTransaction(release);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanAmortizationAllocationService.fetchLoanTransactionAllocationByAmortizationLoanTransactionId(88L, 1L)).thenReturn(
                List.of(new LoanAmortizationAllocationMapping(1L, 10L, terminationDate, 88L, AmortizationType.AM, new BigDecimal("6.00"))));
        when(loanDeferredChargeBalanceRepository.findByLoanTransactionId(10L)).thenReturn(Optional.of(balance));

        underTest.processDeferredChargeAmortizationOnUndoContractTermination(terminationTxn);

        assertThat(release.isReversed()).isTrue();
        assertThat(catchUp.isReversed()).isFalse();
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("6.00");
    }

    @Test
    void contractTerminationRecognizesSpecifiedDueDateDueThatDayInOneShot() {
        final Loan loan = mockLoan();
        final LocalDate terminationDate = START.plusDays(4);
        when(loan.getMaturityDate()).thenReturn(terminationDate);
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), terminationDate,
                terminationDate.plusDays(10), ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(terminationDate.plusDays(10));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationOnContractTermination(loan, terminationTxn);

        verify(loanDeferredChargeWritePlatformService).createDueSpecifiedDueDateDeferrals(loan, terminationDate, true, true);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction release = txnCaptor.getValue();
        assertThat(release.getAmount()).isEqualByComparingTo("10.00");
        assertThat(release.getTransactionDate()).isEqualTo(terminationDate);
        assertThat(release.getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && terminationTxn.equals(rel.getToTransaction()));
        verify(loanTransactionRepository, never()).findAdjustments(deferredTxn);
    }

    @Test
    void contractTerminationReleasesSpecifiedDueDateDueAfterTerminationOnTheTerminationDate() {
        final Loan loan = mockLoan();
        final LocalDate terminationDate = START.plusDays(3);
        when(loan.getMaturityDate()).thenReturn(terminationDate);
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), terminationDate, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationOnContractTermination(loan, terminationTxn);

        verify(loanDeferredChargeWritePlatformService).createDueSpecifiedDueDateDeferrals(loan, terminationDate, true, true);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction release = txnCaptor.getValue();
        assertThat(release.getAmount()).isEqualByComparingTo("10.00");
        assertThat(release.getTransactionDate()).isEqualTo(terminationDate);
        assertThat(release.getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && terminationTxn.equals(rel.getToTransaction()));
        verify(loanTransactionRepository, never()).findAdjustments(deferredTxn);
    }

    @Test
    void contractTerminationDoesNotReleaseADeferredChargeDatedAfterTermination() {
        final Loan loan = mockLoan();
        final LocalDate terminationDate = START.plusDays(4);
        when(loan.getMaturityDate()).thenReturn(terminationDate);
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START.plusDays(14), null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnContractTermination(loan, terminationTxn);

        verify(loanDeferredChargeWritePlatformService).createDueSpecifiedDueDateDeferrals(loan, terminationDate, true, true);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("10.00");
        assertThat(balance.isProcessedByContractTermination()).isFalse();
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void undoContractTerminationReversesRelatedReleaseAndEarlySpecifiedDueDateDeferral() {
        final Loan loan = mockLoan();
        final LocalDate terminationDate = START.plusDays(3);
        final LocalDate chargeDueDate = START.plusDays(7);
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        LoanTransactionRelation.linkToTransaction(deferredTxn, terminationTxn, LoanTransactionRelationTypeEnum.RELATED);
        final LoanCharge charge = org.mockito.Mockito.mock(LoanCharge.class);
        when(charge.getId()).thenReturn(21L);
        when(charge.isSpecifiedDueDate()).thenReturn(true);
        when(charge.getDueLocalDate()).thenReturn(chargeDueDate);
        final LoanTransaction release = LoanTransaction.deferredChargeAmortization(loan, terminationDate, new BigDecimal("10.00"),
                BigDecimal.ZERO, ExternalId.generate());
        ReflectionTestUtils.setField(release, "id", 88L);
        LoanTransactionRelation.linkToTransaction(release, terminationTxn, LoanTransactionRelationTypeEnum.RELATED);
        loan.addLoanTransaction(release);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), terminationDate, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setLoanCharge(charge);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanAmortizationAllocationService.fetchLoanTransactionAllocationByAmortizationLoanTransactionId(88L, 1L)).thenReturn(List
                .of(new LoanAmortizationAllocationMapping(1L, 10L, terminationDate, 88L, AmortizationType.AM, new BigDecimal("10.00"))));
        when(loanDeferredChargeBalanceRepository.findByLoanTransactionId(10L)).thenReturn(Optional.of(balance));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnUndoContractTermination(terminationTxn);

        assertThat(release.isReversed()).isTrue();
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("10.00");
        verify(loanDeferredChargeWritePlatformService).reverseForLoanCharge(21L);
        verify(loanDeferredChargeWritePlatformService, never()).createForEffectiveCharge(any(), any(), any());
    }

    @Test
    void undoContractTerminationClearsProcessedByContractTermination() {
        final Loan loan = mockLoan();
        final LocalDate terminationDate = START.plusDays(3);
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setProcessedByContractTermination(true);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalse(1L)).thenReturn(List.of(balance));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnUndoContractTermination(terminationTxn);

        assertThat(balance.isProcessedByContractTermination()).isFalse();
    }

    @Test
    void beforeChargeOffOnContractTerminatedLoanKeepsAppliedWindowForSpecifiedDueDateDueThatDay() {
        final Loan loan = mockLoan();
        final LocalDate originalMaturity = START.plusDays(20);
        final LocalDate terminationDate = START.plusDays(4);
        final LocalDate chargeOffDate = START.plusDays(7);
        when(loan.isContractTermination()).thenReturn(true);
        when(loan.getMaturityDate()).thenReturn(terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), chargeOffDate, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setAppliedWindowEndDate(originalMaturity);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationBeforeChargeOff(loan, chargeOffDate);

        // Window 08–21 Jan is 13 days: first day 0.77, remainder stays unrecognized for the charge-off release.
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("9.23");
        assertThat(balance.getAppliedWindowEndDate()).isEqualTo(originalMaturity);
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("0.77");
        assertThat(txnCaptor.getValue().getTransactionDate()).isEqualTo(chargeOffDate);
        assertThat(txnCaptor.getValue().getLoanTransactionRelations()).isEmpty();
    }

    @Test
    void chargeOffAfterTerminationDoesNotReleaseTheDeferredChargeAgain() {
        final Loan loan = mockLoan();
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(4));
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(4));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnLoanChargeOff(loan, chargeOffTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void contractTerminationLinksEarlySpecifiedDueDateDeferralToTheTermination() {
        final Loan loan = mockLoan();
        final LocalDate terminationDate = START.plusDays(3);
        final LocalDate chargeDueDate = START.plusDays(7);
        when(loan.getMaturityDate()).thenReturn(terminationDate);
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanCharge charge = org.mockito.Mockito.mock(LoanCharge.class);
        when(charge.isSpecifiedDueDate()).thenReturn(true);
        when(charge.getDueLocalDate()).thenReturn(chargeDueDate);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), terminationDate, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setLoanCharge(charge);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        stubAmortizationSave(deferredTxn);
        when(loanTransactionRepository.saveAndFlush(deferredTxn)).thenAnswer(inv -> inv.getArgument(0));

        underTest.processDeferredChargeAmortizationOnContractTermination(loan, terminationTxn);

        assertThat(deferredTxn.getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && terminationTxn.equals(rel.getToTransaction()));
    }

    @Test
    void chargeOffLinksEarlySpecifiedDueDateDeferralToTheChargeOff() {
        final Loan loan = mockLoan();
        final LocalDate chargeOffDate = START.plusDays(2);
        final LocalDate chargeDueDate = START.plusDays(7);
        when(loan.getChargedOffOnDate()).thenReturn(chargeOffDate);
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, chargeOffDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanCharge charge = org.mockito.Mockito.mock(LoanCharge.class);
        when(charge.isSpecifiedDueDate()).thenReturn(true);
        when(charge.getDueLocalDate()).thenReturn(chargeDueDate);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), chargeOffDate, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setLoanCharge(charge);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        stubAmortizationSave(deferredTxn);
        when(loanTransactionRepository.saveAndFlush(deferredTxn)).thenAnswer(inv -> inv.getArgument(0));

        underTest.processDeferredChargeAmortizationOnLoanChargeOff(loan, chargeOffTxn);

        assertThat(deferredTxn.getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && chargeOffTxn.equals(rel.getToTransaction()));
    }

    @Test
    void laterRestoredUnrecognizedAfterContractTerminationIsRecognizedOnTheBusinessDate() {
        final Loan loan = mockLoan();
        final LocalDate terminationDate = START.plusDays(4);
        final LocalDate cobDate = START.plusDays(7);
        ThreadLocalContextUtil.setBusinessDates(
                new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, cobDate, BusinessDateType.COB_DATE, cobDate.minusDays(1))));
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), terminationDate, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(new BigDecimal("4.00"));
        balance.setProcessedByContractTermination(true);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationOnContractTermination(loan, terminationTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction release = txnCaptor.getValue();
        assertThat(release.getAmount()).isEqualByComparingTo("4.00");
        assertThat(release.getTransactionDate()).isEqualTo(cobDate);
        assertThat(release.getLoanTransactionRelations()).isEmpty();
        verify(loanTransactionRepository, never()).findAdjustments(deferredTxn);
    }

    @Test
    void laterRestoredUnrecognizedIsRecognizedOnTheBusinessDateEvenWhenTheFirstTerminationReleasedNothing() {
        final Loan loan = mockLoan();
        final LocalDate terminationDate = START.plusDays(4);
        final LocalDate cobDate = START.plusDays(7);
        ThreadLocalContextUtil.setBusinessDates(
                new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, cobDate, BusinessDateType.COB_DATE, cobDate.minusDays(1))));
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(3),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnContractTermination(loan, terminationTxn);

        assertThat(balance.isProcessedByContractTermination()).isTrue();
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));

        balance.setUnrecognizedAmount(new BigDecimal("4.00"));
        stubAmortizationSave(deferredTxn);

        underTest.processDeferredChargeAmortizationOnContractTermination(loan, terminationTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction release = txnCaptor.getValue();
        assertThat(release.getAmount()).isEqualByComparingTo("4.00");
        assertThat(release.getTransactionDate()).isEqualTo(cobDate);
        assertThat(release.getLoanTransactionRelations()).isEmpty();
    }

    @Test
    void sameDayChargeAddedAfterContractTerminationIsReleasedRelatedToTheTermination() {
        final Loan loan = mockLoan();
        final LocalDate terminationDate = START.plusDays(4);
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction firstDeferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance firstBalance = openBalance(loan, firstDeferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        firstBalance.setUnrecognizedAmount(BigDecimal.ZERO);
        firstBalance.setProcessedByContractTermination(true);
        final LoanTransaction secondDeferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 11L);
        final LoanDeferredChargeBalance secondBalance = openBalance(loan, secondDeferredTxn, new BigDecimal("10.00"), terminationDate, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(firstBalance, secondBalance));
        stubAmortizationSave(secondDeferredTxn);

        underTest.processDeferredChargeAmortizationOnContractTermination(loan, terminationTxn);

        assertThat(secondBalance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(secondBalance.isProcessedByContractTermination()).isTrue();
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction release = txnCaptor.getValue();
        assertThat(release.getAmount()).isEqualByComparingTo("10.00");
        assertThat(release.getTransactionDate()).isEqualTo(terminationDate);
        assertThat(release.getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && terminationTxn.equals(rel.getToTransaction()));
    }

    @Test
    void chargeOff_partlyPaidThenWaivedChargeReleasesPaidPart() {
        final Loan loan = mockLoan();
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        // Fee 10: 4 paid, 6 waived, 1.20 recognized before the charge-off.
        final LoanCharge loanCharge = org.mockito.Mockito.mock(LoanCharge.class);
        lenient().when(loanCharge.isWaived()).thenReturn(true);
        balance.setLoanCharge(loanCharge);
        balance.setAmountAdjustment(new BigDecimal("6.00"));
        balance.setUnrecognizedAmount(new BigDecimal("2.80"));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        stubAmortizationSaves(deferredTxn);

        underTest.processDeferredChargeAmortizationOnLoanChargeOff(loan, chargeOffTxn);

        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION, "2.80");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("2.80");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void contractTermination_partlyPaidThenWaivedChargeReleasesPaidPart() {
        final Loan loan = mockLoan();
        final LocalDate terminationDate = START.plusDays(7);
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("5.00"), START);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("5.00"));
        balance.setUnrecognizedAmount(new BigDecimal("5.00"));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        stubAmortizationSaves(deferredTxn);

        underTest.processDeferredChargeAmortizationOnContractTermination(loan, terminationTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.isProcessedByContractTermination()).isTrue();
        assertThat(activeAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION).stream().reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("5.00");
        final LoanTransaction release = loan.getLoanTransactions().getLast();
        assertThat(release.getTransactionDate()).isEqualTo(terminationDate);
        assertThat(release.getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && terminationTxn.equals(rel.getToTransaction()));
    }

    @Test
    void undoChargeOff_partlyPaidThenWaivedChargeRestoresPaidPartToUnrecognized() {
        final Loan loan = mockLoan();
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("6.00"), START);
        when(waive.isChargesWaiver()).thenReturn(true);
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        balance.setLoanCharge(chargeWithWaivedAmount("6.00"));
        balance.setAmountAdjustment(new BigDecimal("6.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("2.80"));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));

        underTest.processDeferredChargeAmortizationOnLoanUndoChargeOff(chargeOffTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("2.80");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("6.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void chargeOffReplay_releasesAmountOfChargeAdjustmentMadeAfterChargeOff() {
        final Loan loan = mockLoan();
        final LoanTransaction oldChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction newChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction adjustment = mockLifecycleTxn(loan, new BigDecimal("7.00"), START.plusDays(3));
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        balance.setAmountAdjustment(new BigDecimal("7.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(adjustment));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));
        stubAmortizationSaves(deferredTxn);

        underTest.processDeferredChargeAmortizationOnChargeOffReplay(oldChargeOff, newChargeOff);

        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION, "7.00");
        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void chargeOffReplay_chargeAdjustmentOnChargeOffDateReducesReleaseOnlyWhenMadeBeforeChargeOff() {
        assertThat(releasedOnReplayWithSameDayChargeAdjustment(30L)).isEqualByComparingTo("3.00");
        assertThat(releasedOnReplayWithSameDayChargeAdjustment(50L)).isEqualByComparingTo("7.00");
    }

    private BigDecimal releasedOnReplayWithSameDayChargeAdjustment(final Long adjustmentId) {
        final Loan loan = mockLoan();
        final LoanTransaction oldChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        when(oldChargeOff.getId()).thenReturn(40L);
        final LoanTransaction newChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        lenient().when(newChargeOff.getId()).thenReturn(60L);
        final LoanTransactionRelation replayed = org.mockito.Mockito.mock(LoanTransactionRelation.class);
        when(replayed.getRelationType()).thenReturn(LoanTransactionRelationTypeEnum.REPLAYED);
        when(replayed.getToTransaction()).thenReturn(oldChargeOff);
        when(newChargeOff.getLoanTransactionRelations()).thenReturn(Set.of(replayed));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction adjustment = mockDeferredChargeTxn(loan, new BigDecimal("4.00"), adjustmentId);
        stubAdjustmentDate(adjustment, START.plusDays(2));
        when(adjustment.isChargeAdjustment()).thenReturn(true);
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        balance.setAmountAdjustment(new BigDecimal("4.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(adjustment));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));
        stubAmortizationSaves(deferredTxn);

        underTest.processDeferredChargeAmortizationOnChargeOffReplay(oldChargeOff, newChargeOff);

        return activeAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION).stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .subtract(activeAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT).stream().reduce(BigDecimal.ZERO,
                        BigDecimal::add));
    }

    @Test
    void chargedOffLifecycleAdjustment_partlyPaidThenWaivedChargeAdjustsIncomeAndReleasesPaidPart() {
        final Loan loan = mockLoan();
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        when(loan.findChargedOffTransaction()).thenReturn(chargeOffTxn);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("6.00"), START);
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        balance.setAmountAdjustment(new BigDecimal("6.00"));
        balance.setUnrecognizedAmount(new BigDecimal("1.00"));
        when(loanDeferredChargeBalanceRepository.findBalanceForAdjustment(30L)).thenReturn(balance);
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));
        stubAmortizationSaves(deferredTxn);

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(waive);

        // Target of the remaining 4 on day 3 of 10 is 1.20.
        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT, "1.80");
        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION, "2.80");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("2.80");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void chargedOffLifecycleAdjustment_partlyPaidThenWaivedAfterChargeOffReleasesPaidPart() {
        final Loan loan = mockLoan();
        when(loan.isChargedOff()).thenReturn(true);
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        when(loan.findChargedOffTransaction()).thenReturn(chargeOffTxn);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("5.00"), START.plusDays(3));
        when(waive.isChargesWaiver()).thenReturn(true);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START.plusDays(3),
                START.plusDays(13), ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("5.00"));
        balance.setUnrecognizedAmount(new BigDecimal("5.00"));
        when(loanDeferredChargeBalanceRepository.findBalanceForAdjustment(30L)).thenReturn(balance);
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        stubAmortizationSaves(deferredTxn);

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(waive);

        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION, "5.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("5.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(loan.getLoanTransactions().getLast().getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && chargeOffTxn.equals(rel.getToTransaction()));
    }

    @Test
    void chargedOffLifecycleAdjustment_changedChargeAdjustmentReplacesReleaseOfChargeOff() {
        final Loan loan = mockLoan();
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        when(loan.findChargedOffTransaction()).thenReturn(chargeOffTxn);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction adjustment = mockLifecycleTxn(loan, new BigDecimal("6.00"), START);
        when(adjustment.isChargeAdjustment()).thenReturn(true);
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        when(loanDeferredChargeBalanceRepository.findBalanceForAdjustment(30L)).thenReturn(balance);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("1.20"));
        stubAmortizationSaves(deferredTxn);
        // The replay released 8.80 before the changed charge adjustment was linked.
        balance.setUnrecognizedAmount(new BigDecimal("8.80"));
        underTest.processDeferredChargeAmortizationOnLoanChargeOff(loan, chargeOffTxn);
        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION, "8.80");
        balance.setAmountAdjustment(new BigDecimal("6.00"));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(adjustment));

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(adjustment);

        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION, "2.80");
        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("2.80");
    }

    /**
     * Fee of 10.00 over 10 days, charged off on day 5: 5.00 recognized and 5.00 released. A refund of 4.00 on day 3
     * cancels 2.00 of the deferred income, so 2.00 + 6.00 * 3 / 8 = 4.25 stays recognized.
     */
    @ParameterizedTest
    @EnumSource(value = LoanTransactionType.class, names = { "FEE_REFUND", "CHARGE_REFUND" })
    void chargedOffLifecycleAdjustment_refundDatedBeforeChargeOffReplacesReleaseOfChargeOff(final LoanTransactionType refundType) {
        final Loan loan = mockLoan();
        final LocalDate chargeOffDate = START.plusDays(4);
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getChargedOffOnDate()).thenReturn(chargeOffDate);
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, chargeOffDate);
        when(loan.findChargedOffTransaction()).thenReturn(chargeOffTxn);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("5.00"));
        stubAmortizationSaves(deferredTxn);
        balance.setUnrecognizedAmount(new BigDecimal("5.00"));
        underTest.processDeferredChargeAmortizationOnLoanChargeOff(loan, chargeOffTxn);
        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION, "5.00");
        final LoanTransaction refund = mockLifecycleTxn(loan, new BigDecimal("4.00"), START.plusDays(2));
        when(refund.isFeeRefund()).thenReturn(refundType.isFeeRefund());
        lenient().when(refund.isChargeRefund()).thenReturn(refundType.isChargeRefund());
        when(refund.getTypeOf()).thenReturn(refundType);
        when(refund.getUnrecognizedIncomePortion()).thenReturn(new BigDecimal("2.00"));
        lenient().when(refund.deferredChargeLifecycleAdjustmentAmount(any())).thenReturn(new BigDecimal("2.00"));
        balance.setAmountAdjustment(new BigDecimal("2.00"));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(refund));

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(refund);

        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION, "3.75");
        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT, "0.75");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("3.75");
    }

    @Test
    void chargeOffReplay_flushesReversedReleaseBeforeRecognizedAmountIsRead() {
        final Loan loan = mockLoan();
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction oldChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction newChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        balance.setUnrecognizedAmount(new BigDecimal("7.00"));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        stubAmortizationSaves(deferredTxn);
        underTest.processDeferredChargeAmortizationOnLoanChargeOff(loan, oldChargeOff);
        // The database still counts the release until the flush, as it does without accounting.
        final AtomicBoolean flushed = new AtomicBoolean();
        org.mockito.Mockito.doAnswer(_ -> {
            flushed.set(true);
            return null;
        }).when(loanTransactionRepository).flush();
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L))
                .thenAnswer(_ -> new BigDecimal(flushed.get() ? "3.00" : "10.00"));

        underTest.processDeferredChargeAmortizationOnChargeOffReplay(oldChargeOff, newChargeOff);

        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION, "7.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("7.00");
    }

    @Test
    void chargedOffLifecycleAdjustment_adjustedAndWaivedAboveChargeAmountReversesIncomeWithoutRelease() {
        final Loan loan = mockLoan();
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        when(loan.findChargedOffTransaction()).thenReturn(chargeOffTxn);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction adjustment = mockLifecycleTxn(loan, new BigDecimal("7.00"), START);
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("10.00"), START);
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        balance.setAmountAdjustment(new BigDecimal("17.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findBalanceForAdjustment(30L)).thenReturn(balance);
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(adjustment, waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));
        stubAmortizationSaves(deferredTxn);

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(waive);

        // Recognized -7 + adjusted 17 = 10.
        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT, "10.00");
        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION);
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void chargeOffReplay_recognizesMissingIncomeAsFeeIncomeWhenEarlierAdjustmentIsReversed() {
        final Loan loan = mockLoan();
        final LoanTransaction oldChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction newChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("2.11"));
        stubAmortizationSaves(deferredTxn);

        underTest.processDeferredChargeAmortizationOnChargeOffReplay(oldChargeOff, newChargeOff);

        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION, "0.89", "7.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("7.00");
        // Only the release belongs to the charge-off. The missing income stays when the charge-off is undone.
        assertThat(loan.getLoanTransactions().getFirst().getLoanTransactionRelations()).isEmpty();
        assertThat(loan.getLoanTransactions().getLast().getLoanTransactionRelations())
                .anyMatch(rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType())
                        && newChargeOff.equals(rel.getToTransaction()));
    }

    @Test
    void chargeOffReplay_leavesBalanceOfChangedChargeAdjustmentForItsLifecycleAdjustment() {
        final Loan loan = mockLoan();
        final LoanTransaction oldChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction newChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanCharge loanCharge = chargeWithWaivedAmount("0.00");
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        balance.setLoanCharge(loanCharge);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("7.89"));
        final LoanTransaction changedAdjustment = mockLifecycleTxn(loan, new BigDecimal("6.00"), START.plusDays(1));
        when(changedAdjustment.isChargeAdjustment()).thenReturn(true);
        final LoanTransactionRelation toCharge = org.mockito.Mockito.mock(LoanTransactionRelation.class);
        when(toCharge.getRelationType()).thenReturn(LoanTransactionRelationTypeEnum.CHARGE_ADJUSTMENT);
        when(toCharge.getToCharge()).thenReturn(loanCharge);
        when(changedAdjustment.getLoanTransactionRelations()).thenReturn(Set.of(toCharge));
        loan.getLoanTransactions().add(changedAdjustment);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnChargeOffReplay(oldChargeOff, newChargeOff);

        assertThat(loan.getLoanTransactions()).containsExactly(changedAdjustment);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("7.89");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void beforeChargeOff_storesWindowEndThatSettlementUsesAfterMaturityIsAccelerated() {
        final Loan loan = mockLoan();
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        when(loan.findChargedOffTransaction()).thenReturn(chargeOffTxn);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("6.00"), START);
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        underTest.processDeferredChargeAmortizationBeforeChargeOff(loan, START.plusDays(2));
        assertThat(balance.getChargeOffWindowEndDate()).isEqualTo(START.plusDays(10));

        when(loan.getMaturityDate()).thenReturn(START.plusDays(2));
        balance.setAmountAdjustment(new BigDecimal("6.00"));
        balance.setUnrecognizedAmount(new BigDecimal("1.00"));
        when(loanDeferredChargeBalanceRepository.findBalanceForAdjustment(30L)).thenReturn(balance);
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("3.00"));
        stubAmortizationSaves(deferredTxn);

        underTest.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(waive);

        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT, "1.80");
        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION, "2.80");
    }

    @Test
    void chargeOffLift_reversesReleaseAndDoesNotFoldTheWaiveThatCausedIt() {
        final Loan loan = mockLoan();
        when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(2));
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        balance.setUnrecognizedAmount(new BigDecimal("7.00"));
        balance.setChargeOffWindowEndDate(START.plusDays(10));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));
        stubAmortizationSaves(deferredTxn);
        underTest.processDeferredChargeAmortizationOnLoanChargeOff(loan, chargeOffTxn);
        balance.setLoanCharge(chargeWithWaivedAmount("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("10.00"), START);
        when(waive.isChargesWaiver()).thenReturn(true);
        loan.getLoanTransactions().add(waive);

        underTest.processDeferredChargeAmortizationOnChargeOffLift(chargeOffTxn);

        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION);
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo("7.00");
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getChargeOffWindowEndDate()).isNull();
    }

    @Test
    void undoChargeOff_negativeChargedOffAmountLeavesNothingToRecognize() {
        final Loan loan = mockLoan();
        final LoanTransaction chargeOffTxn = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, mockDeferredChargeTxn(loan, new BigDecimal("10.00")));
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        balance.setChargedOffAmount(new BigDecimal("-3.00"));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnLoanUndoChargeOff(chargeOffTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getAmountAdjustment()).isEqualByComparingTo("10.00");
    }

    @Test
    void chargeOffReplay_releasesNotYetDueSpecifiedDueDateChargeInFullWithoutIncome() {
        final Loan loan = mockLoan();
        final LoanTransaction oldChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction newChargeOff = mockChargeOffTxn(loan, START.plusDays(2));
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = tenDayBalance(loan, deferredTxn);
        balance.setDate(START.plusDays(2));
        balance.setLoanCharge(specifiedDueDateCharge(START.plusDays(7), "0.00"));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);
        stubAmortizationSaves(deferredTxn);

        underTest.processDeferredChargeAmortizationOnChargeOffReplay(oldChargeOff, newChargeOff);

        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION, "10.00");
        assertRelatedTo(loan.getLoanTransactions().getLast(), newChargeOff);
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo("10.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    private static LoanCharge specifiedDueDateCharge(final LocalDate dueDate, final String waivedAmount) {
        final LoanCharge loanCharge = chargeWithWaivedAmount(waivedAmount);
        lenient().when(loanCharge.isSpecifiedDueDate()).thenReturn(true);
        lenient().when(loanCharge.getDueLocalDate()).thenReturn(dueDate);
        lenient().when(loanCharge.isWaived()).thenReturn(new BigDecimal(waivedAmount).signum() > 0);
        return loanCharge;
    }

    private static void assertRelatedTo(final LoanTransaction transaction, final LoanTransaction chargeOff) {
        assertThat(transaction.getLoanTransactionRelations()).anyMatch(
                rel -> LoanTransactionRelationTypeEnum.RELATED.equals(rel.getRelationType()) && chargeOff.equals(rel.getToTransaction()));
    }

    private void stubAmortizationSaves(final LoanTransaction deferredTxn) {
        lenient().when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient()
                .when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                        any(BigDecimal.class), any(AmortizationType.class)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, inv.getArgument(2), inv.getArgument(1)));
    }

    private static List<BigDecimal> activeAmounts(final Loan loan, final LoanTransactionType type) {
        return loan.getLoanTransactions().stream().filter(t -> type.equals(t.getTypeOf()) && !t.isReversed())
                .map(LoanTransaction::getAmount).toList();
    }

    private static void assertActiveAmounts(final Loan loan, final LoanTransactionType type, final String... expected) {
        assertThat(activeAmounts(loan, type)).usingElementComparator(BigDecimal::compareTo)
                .containsExactly(Arrays.stream(expected).map(BigDecimal::new).toArray(BigDecimal[]::new));
    }

    private static LoanCharge chargeWithWaivedAmount(final String amount) {
        final LoanCharge loanCharge = org.mockito.Mockito.mock(LoanCharge.class);
        when(loanCharge.getAmountWaived(EUR)).thenReturn(Money.of(EUR, new BigDecimal(amount)));
        return loanCharge;
    }

    private LoanDeferredChargeBalance tenDayBalance(final Loan loan, final LoanTransaction deferredTxn) {
        return openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(10),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
    }

    private Loan lenientChargedOffLoan(final boolean chargedOff) {
        final Loan loan = org.mockito.Mockito.mock(Loan.class);
        lenient().when(loan.isChargedOff()).thenReturn(chargedOff);
        lenient().when(loan.getChargedOffOnDate()).thenReturn(START.plusDays(2));
        return loan;
    }

    private LoanTransaction mockLifecycleTxn(final Loan loan, final BigDecimal amount, final LocalDate transactionDate) {
        final LoanTransaction txn = mockDeferredChargeTxn(loan, amount, 30L);
        stubAdjustmentDate(txn, transactionDate);
        return txn;
    }

    private LoanTransaction mockChargeOffTxn(final Loan loan, final LocalDate transactionDate) {
        final LoanTransaction txn = org.mockito.Mockito.mock(LoanTransaction.class);
        lenient().when(txn.getLoan()).thenReturn(loan);
        lenient().when(txn.getTransactionDate()).thenReturn(transactionDate);
        lenient().when(txn.isChargeOff()).thenReturn(true);
        lenient().when(txn.getTypeOf()).thenReturn(LoanTransactionType.CHARGE_OFF);
        lenient().when(txn.getLoanTransactionRelations()).thenReturn(new java.util.HashSet<>());
        return txn;
    }

    @Test
    void sale_releasesRemainingUnrecognizedOnSettlementDateAndLeavesBalanceOpen() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(new BigDecimal("8.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("2.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanSale(loan, START.plusDays(1), true);

        verify(loanDeferredChargeWritePlatformService).createDueSpecifiedDueDateDeferrals(loan, START.plusDays(1), false);
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.isClosed()).isFalse();
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction amortization = txnCaptor.getValue();
        assertThat(amortization.getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION);
        assertThat(amortization.getAmount()).isEqualByComparingTo("8.00");
        assertThat(amortization.getTransactionDate()).isEqualTo(START.plusDays(1));
        verify(journalEntryPoster).postJournalEntriesForLoanTransaction(eq(amortization), eq(false), eq(false));
        verify(businessEventNotifierService)
                .notifyPostBusinessEvent(any(LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent.class));
    }

    @Test
    void sale_secondCallIsIdempotentWhenAlreadyRecognizedToWindowEnd() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("10.00"));

        underTest.processDeferredChargeAmortizationOnLoanSale(loan, START.plusDays(1), true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        verify(journalEntryPoster, never()).postJournalEntriesForLoanTransaction(any(), anyBoolean(), anyBoolean());
    }

    @Test
    void sale_skipsJournalWhenAddJournalFalse() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(new BigDecimal("8.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("2.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanSale(loan, START.plusDays(1), false);

        verify(loanTransactionRepository).saveAndFlush(any(LoanTransaction.class));
        verify(journalEntryPoster, never()).postJournalEntriesForLoanTransaction(any(), anyBoolean(), anyBoolean());
    }

    @Test
    void sale_combinesFeeAndInterestPortionsInOneAmortization() {
        final Loan loan = mockLoan();
        final LoanTransaction feeTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 10L);
        final LoanTransaction interestTxn = mockDeferredChargeTxn(loan, new BigDecimal("20.00"), 11L);
        final LoanDeferredChargeBalance feeBalance = openBalance(loan, feeTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        feeBalance.setUnrecognizedAmount(new BigDecimal("8.00"));
        final LoanDeferredChargeBalance interestBalance = openBalance(loan, interestTxn, new BigDecimal("20.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.INTEREST);
        interestBalance.setUnrecognizedAmount(new BigDecimal("15.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(feeBalance, interestBalance));
        when(loanTransactionRepository.findAdjustments(any())).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("2.00"));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(11L, 1L)).thenReturn(new BigDecimal("5.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(any(), any(BigDecimal.class),
                eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, ((LoanTransaction) inv.getArgument(0)).getId(), null, null,
                        AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanSale(loan, START.plusDays(1), false);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction amortization = txnCaptor.getValue();
        assertThat(amortization.getFeeChargesPortion()).isEqualByComparingTo("8.00");
        assertThat(amortization.getInterestPortion()).isEqualByComparingTo("15.00");
        assertThat(amortization.getAmount()).isEqualByComparingTo("23.00");
        assertThat(amortization.getTransactionDate()).isEqualTo(START.plusDays(1));
    }

    @Test
    void sale_noOpenBalancesCreatesNothing() {
        final Loan loan = mockLoan();
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of());

        underTest.processDeferredChargeAmortizationOnLoanSale(loan, START.plusDays(1), true);

        verify(loanDeferredChargeWritePlatformService).createDueSpecifiedDueDateDeferrals(loan, START.plusDays(1), false);
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void sale_releasesEffectiveRateRemainder() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanSale(loan, START.plusDays(1), true);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(loanTransactionRepository).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void contractTerminationReleasesEffectiveRateRemainder() {
        final Loan loan = mockLoan();
        final LocalDate terminationDate = START.plusDays(3);
        final LoanTransaction terminationTxn = mockContractTerminationTxn(loan, terminationDate);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setCalculationType(ChargeAmortizationCalculationType.EFFECTIVE_RATE);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanDeferredChargeEffectiveRateService.hasOpenEffectiveRateBalances(1L)).thenReturn(true);
        when(loanDeferredChargeEffectiveRateService.recognizableTillDate(eq(loan), eq(terminationDate.plusDays(1)), eq(terminationDate)))
                .thenReturn(Map.of(balance, new BigDecimal("1.32")));
        when(loanDeferredChargeEffectiveRateService.alreadyAmortized(loan, balance)).thenReturn(BigDecimal.ZERO);
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnContractTermination(loan, terminationTxn);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.isProcessedByContractTermination()).isTrue();
    }

    @Test
    void sale_afterFullWaivePostsNothingWhenNoIncomeWasRecognized() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 20L);
        stubAdjustmentDate(waive, START);
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(BigDecimal.ZERO);

        underTest.processDeferredChargeAmortizationOnLoanSale(loan, START.plusDays(1), true);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        verify(journalEntryPoster, never()).postJournalEntriesForLoanTransaction(any(), anyBoolean(), anyBoolean());
    }

    @Test
    void sale_afterPartialWaiveRecognizesOnlyTheNonWaivedAmount() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockDeferredChargeTxn(loan, new BigDecimal("6.00"), 20L);
        stubAdjustmentDate(waive, START.plusDays(1));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("6.00"));
        balance.setUnrecognizedAmount(new BigDecimal("2.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("2.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanSale(loan, START.plusDays(1), true);

        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("2.00");
        verify(journalEntryPoster).postJournalEntriesForLoanTransaction(eq(txnCaptor.getValue()), eq(false), eq(false));
    }

    @Test
    void sale_afterFullWaivePostsAmAdjForAlreadyRecognizedIncome() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockDeferredChargeTxn(loan, new BigDecimal("10.00"), 20L);
        stubAdjustmentDate(waive, START.plusDays(1));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("10.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("1.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanSale(loan, START.plusDays(1), true);

        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("1.00");
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void sale_afterWaiveKeepsRecognizedIncome() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanTransaction waive = mockLifecycleTxn(loan, new BigDecimal("9.00"), START.plusDays(1));
        lenient().when(waive.getTypeOf()).thenReturn(LoanTransactionType.WAIVE_CHARGES);
        lenient().when(waive.getUnrecognizedIncomePortion()).thenReturn(new BigDecimal("9.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setAmountAdjustment(new BigDecimal("9.00"));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of(waive));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("1.00"));

        underTest.processDeferredChargeAmortizationOnLoanSale(loan, START.plusDays(1), true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        assertThat(balance.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void sale_onChargedOffLoanSkipsNonDeletedBalances() {
        final Loan loan = mockLoan();
        when(loan.isChargedOff()).thenReturn(true);
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, START.plusDays(9),
                ChargeAmortizationPeriodType.NUMBER_OF_DAYS, ChargeAmortizationIncomeType.FEE);
        balance.setUnrecognizedAmount(BigDecimal.ZERO);

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));

        underTest.processDeferredChargeAmortizationOnLoanSale(loan, START.plusDays(1), true);

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        verify(journalEntryPoster, never()).postJournalEntriesForLoanTransaction(any(), anyBoolean(), anyBoolean());
    }

    @Test
    void sale_deletedBalanceCreatesAmortizationAdjustmentAndCloses() {
        final Loan loan = mockLoan();
        final LoanTransaction deferredTxn = mockDeferredChargeTxn(loan, new BigDecimal("10.00"));
        final LoanDeferredChargeBalance balance = openBalance(loan, deferredTxn, new BigDecimal("10.00"), START, null,
                ChargeAmortizationPeriodType.FULL_LOAN_TERM, ChargeAmortizationIncomeType.FEE);
        balance.setDeleted(true);
        balance.setUnrecognizedAmount(new BigDecimal("9.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("1.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM_ADJ)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM_ADJ, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationOnLoanSale(loan, START.plusDays(1), true);

        assertThat(balance.isClosed()).isTrue();
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        final LoanTransaction adjustment = txnCaptor.getValue();
        assertThat(adjustment.getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(adjustment.getAmount()).isEqualByComparingTo("1.00");
        assertThat(adjustment.getTransactionDate()).isEqualTo(START.plusDays(1));
    }

    @Test
    void afterSale_releasesOnlyTheChargesThatTheSaleIncluded() {
        final LocalDate settlementDate = START.plusDays(2);
        final LocalDate undoDate = START.plusDays(5);
        final Loan loan = mockLoan();
        final LoanDeferredChargeBalance sold = balanceOfCharge(loan, 10L, START, START);
        final LoanDeferredChargeBalance dueAfterSale = balanceOfCharge(loan, 11L, settlementDate.plusDays(1), START);
        final LoanDeferredChargeBalance addedAfterSale = balanceOfCharge(loan, 12L, START, settlementDate.plusDays(1));
        sold.setUnrecognizedAmount(new BigDecimal("2.00"));
        dueAfterSale.setUnrecognizedAmount(new BigDecimal("7.00"));
        addedAfterSale.setUnrecognizedAmount(new BigDecimal("6.00"));

        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(sold, dueAfterSale, addedAfterSale));
        when(loanTransactionRepository.findAdjustments(sold.getLoanTransaction())).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal("8.00"));
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(sold.getLoanTransaction()),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, 10L, null, null, AmortizationType.AM, inv.getArgument(1)));

        underTest.processDeferredChargeAmortizationAfterLoanSale(loan, settlementDate, undoDate, true);

        verify(loanDeferredChargeWritePlatformService).createDueSpecifiedDueDateDeferrals(loan, settlementDate, false);
        assertThat(sold.getUnrecognizedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(dueAfterSale.getUnrecognizedAmount()).isEqualByComparingTo("7.00");
        assertThat(addedAfterSale.getUnrecognizedAmount()).isEqualByComparingTo("6.00");
        final ArgumentCaptor<LoanTransaction> txnCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(loanTransactionRepository).saveAndFlush(txnCaptor.capture());
        assertThat(txnCaptor.getValue().getTypeOf()).isEqualTo(LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION);
        assertThat(txnCaptor.getValue().getAmount()).isEqualByComparingTo("2.00");
        assertThat(txnCaptor.getValue().getTransactionDate()).isEqualTo(undoDate);
    }

    @Test
    void afterSale_createsNothingWhenAllChargesAreFromAfterTheSale() {
        final LocalDate settlementDate = START.plusDays(2);
        final Loan loan = mockLoan();
        final LoanDeferredChargeBalance dueAfterSale = balanceOfCharge(loan, 11L, settlementDate.plusDays(1), settlementDate.plusDays(1));
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(dueAfterSale));

        underTest.processDeferredChargeAmortizationAfterLoanSale(loan, settlementDate, START.plusDays(5), true);

        assertThat(dueAfterSale.getUnrecognizedAmount()).isEqualByComparingTo("10.00");
        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
    }

    @Test
    void chargeOffReplay_keepsIncomeThatTheSaleReleasedBeforeTheChargeOff() {
        final Loan loan = mockLoan();

        final LoanDeferredChargeBalance balance = replayChargeOffAfterFullRelease(loan, "4.00", "6.00", START, START.plusDays(2));

        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION);
        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT);
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void chargeOffReplay_reversesOnlyTheSaleIncomeAboveTheAdjustedAmount() {
        final Loan loan = mockLoan();

        final LoanDeferredChargeBalance balance = replayChargeOffAfterFullRelease(loan, "6.00", "6.00", START, START.plusDays(2));

        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION);
        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT, "2.00");
        assertThat(balance.getChargedOffAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void chargeOffReplay_usesChargeOffDateTargetForChargeAddedAfterTheSale() {
        final Loan loan = mockLoan();

        replayChargeOffAfterFullRelease(loan, "4.00", "6.00", START.plusDays(3), START.plusDays(2));

        final BigDecimal reversed = activeAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT).getFirst();
        assertThat(reversed).isPositive();
        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION, reversed.toPlainString());
    }

    @Test
    void chargeOffReplay_usesChargeOffDateTargetWhenNoSaleCameBeforeTheChargeOff() {
        final Loan loan = mockLoan();

        replayChargeOffAfterFullRelease(loan, "4.00", "6.00", START, null);

        final BigDecimal reversed = activeAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION_ADJUSTMENT).getFirst();
        assertThat(reversed).isPositive();
        assertActiveAmounts(loan, LoanTransactionType.DEFERRED_CHARGE_AMORTIZATION, reversed.toPlainString());
    }

    private LoanDeferredChargeBalance replayChargeOffAfterFullRelease(final Loan loan, final String adjusted, final String recognized,
            final LocalDate submittedOnDate, final LocalDate settlementDate) {
        final LocalDate chargeOffDate = START.plusDays(3);
        final LoanTransaction oldChargeOff = mockChargeOffTxn(loan, chargeOffDate);
        final LoanTransaction newChargeOff = mockChargeOffTxn(loan, chargeOffDate);
        // The replay creates a new charge-off. Only the first charge-off shows if the sale came before it.
        final OffsetDateTime chargeOffCreatedDate = OffsetDateTime.of(chargeOffDate, LocalTime.NOON, ZoneOffset.UTC);
        when(oldChargeOff.getCreatedDate()).thenReturn(Optional.of(chargeOffCreatedDate));
        final LoanTransactionRelation replayed = org.mockito.Mockito.mock(LoanTransactionRelation.class);
        when(replayed.getRelationType()).thenReturn(LoanTransactionRelationTypeEnum.REPLAYED);
        when(replayed.getToTransaction()).thenReturn(oldChargeOff);
        when(newChargeOff.getLoanTransactionRelations()).thenReturn(Set.of(replayed));
        final LoanTransaction adjustment = mockLifecycleTxn(loan, new BigDecimal(adjusted), START.plusDays(1));
        final LoanDeferredChargeBalance balance = balanceOfCharge(loan, 10L, START, submittedOnDate);
        balance.getLoanCharge().setAmountWaived(BigDecimal.ZERO);
        balance.setAmountAdjustment(new BigDecimal(adjusted));
        balance.setUnrecognizedAmount(BigDecimal.ZERO);
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(balance.getLoanTransaction())).thenReturn(List.of(adjustment));
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(10L, 1L)).thenReturn(new BigDecimal(recognized));
        when(externalAssetOwnerTransferRepository.findLatestSettlementDateUntil(eq(1L), any(), eq(chargeOffDate), eq(chargeOffCreatedDate)))
                .thenReturn(Optional.ofNullable(settlementDate));
        stubAmortizationSaves(balance.getLoanTransaction());

        underTest.processDeferredChargeAmortizationOnChargeOffReplay(oldChargeOff, newChargeOff);
        return balance;
    }

    private LoanDeferredChargeBalance balanceOfCharge(final Loan loan, final Long transactionId, final LocalDate date,
            final LocalDate submittedOnDate) {
        final LoanCharge charge = new LoanCharge();
        charge.setSubmittedOnDate(submittedOnDate);
        final LoanDeferredChargeBalance balance = openBalance(loan, mockDeferredChargeTxn(loan, new BigDecimal("10.00"), transactionId),
                new BigDecimal("10.00"), date, date.plusDays(10), ChargeAmortizationPeriodType.NUMBER_OF_DAYS,
                ChargeAmortizationIncomeType.FEE);
        balance.setLoanCharge(charge);
        return balance;
    }

    private Loan mockLoan() {
        final Loan loan = org.mockito.Mockito.mock(Loan.class);
        final Office office = org.mockito.Mockito.mock(Office.class);
        final List<LoanTransaction> transactions = new ArrayList<>();
        when(loan.getId()).thenReturn(1L);
        lenient().when(loan.getCurrency()).thenReturn(EUR);
        lenient().when(loan.getOffice()).thenReturn(office);
        lenient().when(loan.getMaturityDate()).thenReturn(MATURITY);
        lenient().when(loan.getLoanTransactions()).thenReturn(transactions);
        lenient().doAnswer(inv -> {
            transactions.add(inv.getArgument(0));
            return null;
        }).when(loan).addLoanTransaction(any());
        return loan;
    }

    private LoanTransaction mockDeferredChargeTxn(final Loan loan, final BigDecimal amount) {
        return mockDeferredChargeTxn(loan, amount, 10L);
    }

    private LoanTransaction mockDeferredChargeTxn(final Loan loan, final BigDecimal amount, final Long id) {
        final LoanTransaction txn = org.mockito.Mockito.mock(LoanTransaction.class);
        lenient().when(txn.getId()).thenReturn(id);
        lenient().when(txn.getLoan()).thenReturn(loan);
        lenient().when(txn.getAmount()).thenReturn(amount);
        lenient().when(txn.getLoanTransactionRelations()).thenReturn(new java.util.HashSet<>());
        return txn;
    }

    private void stubAdjustmentDate(final LoanTransaction txn, final LocalDate transactionDate) {
        lenient().when(txn.getTransactionDate()).thenReturn(transactionDate);
        lenient().when(txn.getDateOf()).thenReturn(transactionDate);
        lenient().when(txn.deferredChargeAdjustmentSpreadDate()).thenReturn(transactionDate);
    }

    private LoanDeferredChargeBalance openBalance(final Loan loan, final LoanTransaction deferredTxn, final BigDecimal amount,
            final LocalDate date, final LocalDate windowEnd, final ChargeAmortizationPeriodType periodType,
            final ChargeAmortizationIncomeType incomeType) {
        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanTransaction(deferredTxn);
        balance.setAmount(amount);
        balance.setAmountAdjustment(BigDecimal.ZERO);
        balance.setUnrecognizedAmount(amount);
        balance.setDate(date);
        balance.setWindowEndDate(windowEnd);
        balance.setPeriodType(periodType);
        balance.setCalculationType(ChargeAmortizationCalculationType.FLAT);
        balance.setIncomeType(incomeType);
        balance.setDeleted(false);
        balance.setClosed(false);
        return balance;
    }

    private void stubRecognizedWindow(final LoanDeferredChargeBalance balance, final LoanTransaction deferredTxn,
            final BigDecimal alreadyAmortized, final List<AmortizationAllocationMappingDTO> mappings) {
        when(loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(1L)).thenReturn(List.of(balance));
        when(loanTransactionRepository.findAdjustments(deferredTxn)).thenReturn(List.of());
        when(loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(deferredTxn.getId(), 1L)).thenReturn(alreadyAmortized);
        when(loanAmortizationAllocationService.calculateGrossAmortizedAmount(deferredTxn.getId(), 1L)).thenReturn(alreadyAmortized);
        when(loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(deferredTxn.getId(), 1L))
                .thenReturn(mappings);
    }

    private void stubAmortizationSave(final LoanTransaction deferredTxn) {
        when(loanTransactionRepository.saveAndFlush(any(LoanTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(eq(deferredTxn),
                any(BigDecimal.class), eq(AmortizationType.AM)))
                .thenAnswer(inv -> new LoanAmortizationAllocationMapping(1L, deferredTxn.getId(), null, null, AmortizationType.AM,
                        inv.getArgument(1)));
    }

    private AmortizationAllocationMappingDTO mapping(final LocalDate date, final String amount) {
        return new AmortizationAllocationMappingDTO(99L, ExternalId.empty(), date, AmortizationType.AM, new BigDecimal(amount));
    }

    private LoanTransaction mockContractTerminationTxn(final Loan loan, final LocalDate transactionDate) {
        final LoanTransaction txn = org.mockito.Mockito.mock(LoanTransaction.class);
        lenient().when(txn.getLoan()).thenReturn(loan);
        lenient().when(txn.getTransactionDate()).thenReturn(transactionDate);
        lenient().when(txn.getTypeOf()).thenReturn(LoanTransactionType.CONTRACT_TERMINATION);
        lenient().when(txn.isContractTermination()).thenReturn(true);
        lenient().when(txn.getLoanTransactionRelations()).thenReturn(new java.util.HashSet<>());
        return txn;
    }

}
