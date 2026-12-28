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
package org.apache.fineract.portfolio.savings.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.accounting.closure.domain.GLClosureRepository;
import org.apache.fineract.accounting.journalentry.exception.JournalEntryInvalidException;
import org.apache.fineract.accounting.journalentry.exception.JournalEntryInvalidException.GlJournalEntryInvalidReason;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.jobs.exception.JobExecutionException;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.savings.SavingsCompoundingInterestPeriodType;
import org.apache.fineract.portfolio.savings.SavingsInterestCalculationDaysInYearType;
import org.apache.fineract.portfolio.savings.SavingsInterestCalculationType;
import org.apache.fineract.portfolio.savings.SavingsPostingInterestPeriodType;
import org.apache.fineract.portfolio.savings.data.SavingsAccrualData;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountAssembler;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.apache.fineract.portfolio.savings.domain.SavingsHelper;
import org.apache.fineract.portfolio.savings.domain.interest.SavingsAccountTransactionDetailsForPostingPeriod;
import org.apache.fineract.portfolio.savings.service.SavingsAccrualWritePlatformServiceImpl.ActiveAccrual;
import org.apache.fineract.portfolio.savings.service.SavingsAccrualWritePlatformServiceImpl.PeriodAccrual;
import org.apache.fineract.portfolio.savings.service.SavingsAccrualWritePlatformServiceImpl.PlannedAccrual;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

class SavingsAccrualWritePlatformServiceImplTest {

    private static final int SAVINGS_DEPOSIT = 100;
    private static final LocalDate TILL_DATE = LocalDate.of(2026, 11, 10);

    private final SavingsAccountReadPlatformService readService = mock(SavingsAccountReadPlatformService.class);
    private final SavingsAccountAssembler savingsAccountAssembler = mock(SavingsAccountAssembler.class);
    private final SavingsAccountRepositoryWrapper savingsAccountRepository = mock(SavingsAccountRepositoryWrapper.class);
    private final SavingsHelper savingsHelper = mock(SavingsHelper.class);
    private final ConfigurationDomainService configurationDomainService = mock(ConfigurationDomainService.class);
    private final SavingsAccountDomainService savingsAccountDomainService = mock(SavingsAccountDomainService.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final GLClosureRepository glClosureRepository = mock(GLClosureRepository.class);
    private final List<String> transactionLog = new ArrayList<>();
    private SavingsAccrualWritePlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TILL_DATE)));
        MoneyHelper.initializeTenantRoundingMode("default", 6); // HALF_EVEN
        when(configurationDomainService.retrieveFinancialYearBeginningMonth()).thenReturn(1);
        when(transactionManager.getTransaction(any())).thenAnswer(invocation -> {
            transactionLog.add("begin");
            return mock(TransactionStatus.class);
        });
        doAnswer(invocation -> transactionLog.add("commit")).when(transactionManager).commit(any());
        doAnswer(invocation -> transactionLog.add("rollback")).when(transactionManager).rollback(any());

        service = spy(new SavingsAccrualWritePlatformServiceImpl(readService, savingsAccountAssembler, savingsAccountRepository,
                savingsHelper, configurationDomainService, savingsAccountDomainService, transactionManager, glClosureRepository));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void eachAccountIsAccruedInItsOwnNewTransaction() throws Exception {
        List<SavingsAccrualData> accounts = List.of(account(1L), account(2L), account(3L));
        when(readService.retrievePeriodicAccrualData(TILL_DATE, null)).thenReturn(accounts);
        doAnswer(invocation -> transactionLog.add("accrue " + invocation.<SavingsAccrualData>getArgument(0).getId())).when(service)
                .addAccrualEntriesFor(any(), eq(TILL_DATE), eq(1), anyBoolean(), any());

        service.addAccrualEntries(TILL_DATE);

        assertThat(transactionLog).containsExactly("begin", "accrue 1", "commit", "begin", "accrue 2", "commit", "begin", "accrue 3",
                "commit");
        ArgumentCaptor<TransactionDefinition> definitions = ArgumentCaptor.forClass(TransactionDefinition.class);
        verify(transactionManager, times(3)).getTransaction(definitions.capture());
        assertThat(definitions.getAllValues()).allSatisfy(
                definition -> assertThat(definition.getPropagationBehavior()).isEqualTo(TransactionDefinition.PROPAGATION_REQUIRES_NEW));
    }

    @Test
    void aFailingAccountRollsBackAloneAndTheOthersStillCommit() {
        List<SavingsAccrualData> accounts = List.of(account(1L), account(2L), account(3L));
        when(readService.retrievePeriodicAccrualData(TILL_DATE, null)).thenReturn(accounts);
        doAnswer(invocation -> transactionLog.add("accrue " + invocation.<SavingsAccrualData>getArgument(0).getId())).when(service)
                .addAccrualEntriesFor(any(), eq(TILL_DATE), eq(1), anyBoolean(), any());
        doThrow(new IllegalStateException("Journal entry cannot be made prior to last account closing date")).when(service)
                .addAccrualEntriesFor(eq(accounts.get(1)), eq(TILL_DATE), eq(1), anyBoolean(), any());

        assertThatThrownBy(() -> service.addAccrualEntries(TILL_DATE)).isInstanceOf(JobExecutionException.class);

        assertThat(transactionLog).containsExactly("begin", "accrue 1", "commit", "begin", "rollback", "begin", "accrue 3", "commit");
    }

    @Test
    void anOverdraftAccountThatIsNotInterestReceivableOpensNoTransaction() throws Exception {
        SavingsAccrualData overdraft = new SavingsAccrualData(1L, "000000001", null, false, true, SAVINGS_DEPOSIT);
        when(readService.retrievePeriodicAccrualData(TILL_DATE, null)).thenReturn(List.of(overdraft));

        service.addAccrualEntries(TILL_DATE);

        verify(transactionManager, never()).getTransaction(any());
        verify(service, never()).addAccrualEntriesFor(any(), any(), any(), anyBoolean(), any());
    }

    @Test
    void theSingleAccountOverloadRunsInTheCallersTransaction() throws Exception {
        SavingsAccount savingsAccount = mock(SavingsAccount.class);
        when(readService.retrievePeriodicAccrualData(TILL_DATE, savingsAccount)).thenReturn(List.of(account(1L)));
        doAnswer(invocation -> transactionLog.add("accrue " + invocation.<SavingsAccrualData>getArgument(0).getId())).when(service)
                .addAccrualEntriesFor(any(), eq(TILL_DATE), eq(1), anyBoolean(), any());

        service.addAccrualEntries(savingsAccount, TILL_DATE);

        assertThat(transactionLog).containsExactly("accrue 1");
        verify(transactionManager, never()).getTransaction(any());
    }

    @Test
    void anAccountInAClosedPeriodDoesNotFailTheJob() throws Exception {
        List<SavingsAccrualData> accounts = List.of(account(1L), account(2L));
        when(readService.retrievePeriodicAccrualData(TILL_DATE, null)).thenReturn(accounts);
        doAnswer(invocation -> transactionLog.add("accrue " + invocation.<SavingsAccrualData>getArgument(0).getId())).when(service)
                .addAccrualEntriesFor(any(), eq(TILL_DATE), eq(1), anyBoolean(), any());
        doThrow(new JournalEntryInvalidException(GlJournalEntryInvalidReason.ACCOUNTING_CLOSED, LocalDate.of(2026, 10, 31), null, null))
                .when(service).addAccrualEntriesFor(eq(accounts.get(0)), eq(TILL_DATE), eq(1), anyBoolean(), any());

        service.addAccrualEntries(TILL_DATE);

        assertThat(transactionLog).containsExactly("begin", "rollback", "begin", "accrue 2", "commit");
    }

    @Test
    void anAccountingClosedFailureInTheCallersTransactionIsNotSwallowed() {
        SavingsAccount savingsAccount = mock(SavingsAccount.class);
        when(readService.retrievePeriodicAccrualData(TILL_DATE, savingsAccount)).thenReturn(List.of(account(1L)));
        doThrow(new JournalEntryInvalidException(GlJournalEntryInvalidReason.ACCOUNTING_CLOSED, LocalDate.of(2026, 10, 31), null, null))
                .when(service).addAccrualEntriesFor(any(), eq(TILL_DATE), eq(1), anyBoolean(), any());

        assertThatThrownBy(() -> service.addAccrualEntries(savingsAccount, TILL_DATE)).isInstanceOf(JobExecutionException.class);
    }

    @Test
    void withoutAClosureEveryMissingPeriodIsAccruedOnItsEndDate() {
        List<PlannedAccrual> planned = SavingsAccrualWritePlatformServiceImpl.planAccruals(
                List.of(period(9, 30, "10.00", true), period(10, 31, "11.00", true), period(11, 30, "0", true)), List.of(),
                LocalDate.of(2026, 9, 1), null, TILL_DATE);

        assertThat(planned).extracting(PlannedAccrual::date, PlannedAccrual::amount, PlannedAccrual::catchUp).containsExactly(
                tuple(LocalDate.of(2026, 9, 30), new BigDecimal("10.00"), false),
                tuple(LocalDate.of(2026, 10, 31), new BigDecimal("11.00"), false));
    }

    @Test
    void theClosedPeriodsAreAccruedOnceOnTheFirstOpenDay() {
        LocalDate fromDate = LocalDate.of(2026, 8, 1);
        List<PeriodAccrual> periods = List.of(period(8, 31, "9.00", false), period(9, 30, "10.00", true), period(10, 31, "11.00", true));
        List<ActiveAccrual> active = new ArrayList<>(List.of(new ActiveAccrual(LocalDate.of(2026, 8, 31), new BigDecimal("9.00"))));

        List<PlannedAccrual> firstRun = SavingsAccrualWritePlatformServiceImpl.planAccruals(periods, active, fromDate,
                LocalDate.of(2026, 10, 15), TILL_DATE);

        assertThat(firstRun).extracting(PlannedAccrual::date, PlannedAccrual::amount, PlannedAccrual::catchUp).containsExactly(
                tuple(LocalDate.of(2026, 10, 16), new BigDecimal("10.00"), true),
                tuple(LocalDate.of(2026, 10, 31), new BigDecimal("11.00"), false));

        firstRun.forEach(plannedAccrual -> active.add(new ActiveAccrual(plannedAccrual.date(), plannedAccrual.amount())));
        List<PeriodAccrual> afterFirstRun = List.of(period(8, 31, "9.00", false), period(9, 30, "10.00", true),
                period(10, 31, "11.00", false));
        assertThat(
                SavingsAccrualWritePlatformServiceImpl.planAccruals(afterFirstRun, active, fromDate, LocalDate.of(2026, 10, 15), TILL_DATE))
                .isEmpty();

        assertThat(
                SavingsAccrualWritePlatformServiceImpl.planAccruals(afterFirstRun, active, fromDate, LocalDate.of(2026, 11, 5), TILL_DATE))
                .isEmpty();
    }

    @Test
    void aPeriodEndingOnTheFirstOpenDayIsAccruedTogetherWithTheClosedPeriods() {
        List<PlannedAccrual> planned = SavingsAccrualWritePlatformServiceImpl.planAccruals(
                List.of(period(9, 30, "10.00", true), period(10, 31, "11.00", true)), List.of(), LocalDate.of(2026, 9, 1),
                LocalDate.of(2026, 10, 30), TILL_DATE);

        assertThat(planned).extracting(PlannedAccrual::date, PlannedAccrual::amount, PlannedAccrual::catchUp)
                .containsExactly(tuple(LocalDate.of(2026, 10, 31), new BigDecimal("21.00"), true));
    }

    @Test
    void noCatchUpIsDatedAfterTheRunDate() {
        List<PlannedAccrual> planned = SavingsAccrualWritePlatformServiceImpl.planAccruals(List.of(period(9, 30, "10.00", true)), List.of(),
                LocalDate.of(2026, 9, 1), TILL_DATE, TILL_DATE);

        assertThat(planned).isEmpty();
    }

    @Test
    void averageDailyBalanceAccountGeneratesDailyAccruals() {
        LocalDate fromDate = LocalDate.of(2025, 1, 1);
        LocalDate tillDate = LocalDate.of(2025, 1, 3);
        SavingsAccount savingsAccount = mockSavingsAccountForAccrual(fromDate, tillDate,
                SavingsInterestCalculationType.AVERAGE_DAILY_BALANCE, SavingsCompoundingInterestPeriodType.DAILY,
                SavingsPostingInterestPeriodType.MONTHLY);
        SavingsAccrualData accrualData = new SavingsAccrualData(1L, "000000001", fromDate, false, false, SAVINGS_DEPOSIT);
        when(savingsAccountAssembler.assembleFrom(1L, false)).thenReturn(savingsAccount);

        service.addAccrualEntriesFor(accrualData, tillDate, 1, false, new MathContext(10, RoundingMode.HALF_EVEN));

        ArgumentCaptor<SavingsAccountTransaction> txCaptor = ArgumentCaptor.forClass(SavingsAccountTransaction.class);
        verify(savingsAccount, times(3)).addTransaction(txCaptor.capture());
        assertThat(txCaptor.getAllValues()).extracting(SavingsAccountTransaction::getTransactionDate).containsExactly(fromDate,
                fromDate.plusDays(1), tillDate);
        assertThat(txCaptor.getAllValues()).allSatisfy(tx -> assertThat(tx.getAmount()).isPositive());
    }

    @Test
    void anniversaryPostingAccountPostsNonZeroAccrualsUsingCompoundingPeriodType() {
        LocalDate fromDate = LocalDate.of(2025, 1, 1);
        LocalDate tillDate = LocalDate.of(2025, 1, 3);
        SavingsAccount savingsAccount = mockSavingsAccountForAccrual(fromDate, tillDate, SavingsInterestCalculationType.DAILY_BALANCE,
                SavingsCompoundingInterestPeriodType.DAILY, SavingsPostingInterestPeriodType.ANNIVERSARY_MONTHLY);
        SavingsAccrualData accrualData = new SavingsAccrualData(1L, "000000001", fromDate, false, false, SAVINGS_DEPOSIT);
        when(savingsAccountAssembler.assembleFrom(1L, false)).thenReturn(savingsAccount);

        service.addAccrualEntriesFor(accrualData, tillDate, 1, false, new MathContext(10, RoundingMode.HALF_EVEN));

        ArgumentCaptor<SavingsAccountTransaction> txCaptor = ArgumentCaptor.forClass(SavingsAccountTransaction.class);
        verify(savingsAccount, times(3)).addTransaction(txCaptor.capture());
        assertThat(txCaptor.getAllValues()).extracting(SavingsAccountTransaction::getTransactionDate).containsExactly(fromDate,
                fromDate.plusDays(1), tillDate);
        assertThat(txCaptor.getAllValues()).allSatisfy(tx -> assertThat(tx.getAmount()).isPositive());
        verify(savingsAccount).getInterestCompoundingPeriodType();
        verify(savingsAccount, never()).getInterestPostingPeriodType();
    }

    private SavingsAccount mockSavingsAccountForAccrual(LocalDate fromDate, LocalDate tillDate,
            SavingsInterestCalculationType calculationType, SavingsCompoundingInterestPeriodType compoundingType,
            SavingsPostingInterestPeriodType postingType) {
        MonetaryCurrency currency = new MonetaryCurrency("USD", 2, null);
        BigDecimal balance = new BigDecimal("10000.00");
        SavingsAccountTransactionDetailsForPostingPeriod deposit = new SavingsAccountTransactionDetailsForPostingPeriod(1L, fromDate,
                tillDate, balance, balance, currency, 1, true, false, false, false, false);
        Office office = mock(Office.class);
        when(office.getId()).thenReturn(1L);

        SavingsAccount savingsAccount = mock(SavingsAccount.class);
        when(savingsAccount.getId()).thenReturn(1L);
        when(savingsAccount.findExistingTransactionIds()).thenReturn(Set.of());
        when(savingsAccount.findExistingReversedTransactionIds()).thenReturn(Set.of());
        when(savingsAccount.getManualPostingDates()).thenReturn(List.of());
        when(savingsAccount.getInterestCalculationType()).thenReturn(calculationType.getValue());
        when(savingsAccount.getInterestCompoundingPeriodType()).thenReturn(compoundingType.getValue());
        when(savingsAccount.getInterestPostingPeriodType()).thenReturn(postingType.getValue());
        when(savingsAccount.getInterestCalculationDaysInYearType())
                .thenReturn(SavingsInterestCalculationDaysInYearType.DAYS_365.getValue());
        when(savingsAccount.getCurrency()).thenReturn(currency);
        when(savingsAccount.getEffectiveInterestRateAsFractionAccrual(any(), eq(tillDate))).thenReturn(new BigDecimal("0.10"));
        when(savingsAccount.getMinBalanceForInterestCalculation()).thenReturn(BigDecimal.ZERO);
        when(savingsAccount.toSavingsAccountTransactionDetailsForPostingPeriodList()).thenReturn(List.of(deposit));
        when(savingsAccount.getNominalAnnualInterestRateOverdraft()).thenReturn(BigDecimal.ZERO);
        when(savingsAccount.retrieveOrderedAccrualTransactions()).thenReturn(List.of());
        when(savingsAccount.office()).thenReturn(office);
        when(savingsHelper.fetchPostInterestTransactionIds(1L)).thenReturn(List.of());
        return savingsAccount;
    }

    private static PeriodAccrual period(int month, int day, String interest, boolean missing) {
        return new PeriodAccrual(LocalDate.of(2026, month, day), new BigDecimal(interest), null, null, missing);
    }

    private static SavingsAccrualData account(long id) {
        return new SavingsAccrualData(id, String.format("%09d", id), TILL_DATE.minusDays(1), false, false, SAVINGS_DEPOSIT);
    }
}
