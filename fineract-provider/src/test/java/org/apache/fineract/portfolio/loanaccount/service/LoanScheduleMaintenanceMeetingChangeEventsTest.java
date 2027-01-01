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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.domain.BusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanAccrualAdjustmentTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanAccrualTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.holiday.domain.HolidayRepositoryWrapper;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.workingdays.domain.WorkingDaysRepositoryWrapper;
import org.apache.fineract.portfolio.calendar.domain.Calendar;
import org.apache.fineract.portfolio.calendar.domain.CalendarInstance;
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAccountService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargePaidByRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanInterestRecalcualtionAdditionalDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanInterestRecalculationDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanproduct.domain.InterestRecalculationCompoundingMethod;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LoanScheduleMaintenanceMeetingChangeEventsTest {

    private static final LocalDate LAST_DUE_DATE = LocalDate.of(2026, 2, 11);
    private static final long ACCRUAL_ID = 10L;
    private static final long ADJUSTMENT_ID = 11L;
    private static final long REPLACED_ACCRUAL_ID = 12L;
    private static final long INCOME_POSTING_ID = 13L;
    private static final long NEW_ACCRUAL_ID = 14L;

    @Mock
    private Loan loan;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private LoanTransactionRepository loanTransactionRepository;
    @Mock
    private ConfigurationDomainService configurationDomainService;
    @Mock
    private LoanRepositoryWrapper loanRepositoryWrapper;
    @Mock
    private LoanJournalEntryPoster journalEntryPoster;
    @Mock
    private ExternalIdFactory externalIdFactory;
    @Mock
    private LoanAccrualsProcessingService loanAccrualsProcessingService;

    private final List<LoanTransaction> transactions = new ArrayList<>();
    private LoanScheduleMaintenanceWritePlatformServiceImpl underTest;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LAST_DUE_DATE)));
        MoneyHelper.initializeTenantRoundingMode("test", 6);

        final LoanRepaymentScheduleInstallment lastInstallment = mock(LoanRepaymentScheduleInstallment.class);
        when(lastInstallment.getDueDate()).thenReturn(LAST_DUE_DATE);
        when(loan.getId()).thenReturn(1L);
        when(loan.getLastLoanRepaymentScheduleInstallment()).thenReturn(lastInstallment);
        when(loan.isPeriodicAccrualAccountingEnabledOnLoanProduct()).thenReturn(true);
        when(loan.getOffice()).thenReturn(mock(Office.class));
        final LoanProductRelatedDetail scheduleDetail = mock(LoanProductRelatedDetail.class);
        when(scheduleDetail.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.WEEKS);
        when(scheduleDetail.getRepayEvery()).thenReturn(1);
        when(loan.getLoanRepaymentScheduleDetail()).thenReturn(scheduleDetail);
        when(loan.getLoanTransactions()).thenReturn(transactions);
        doAnswer(invocation -> transactions.add(invocation.getArgument(0))).when(loan).addLoanTransaction(any());
        when(externalIdFactory.create()).thenReturn(ExternalId.empty());

        // the accrual of 12 February is after the last due date once the meeting is moved to 11 February
        transactions.add(transaction(ACCRUAL_ID, LoanTransactionType.ACCRUAL, LAST_DUE_DATE.plusDays(1)));

        when(loanRepositoryWrapper.findByIdsAndLoanStatusAndLoanType(anyCollection(), anyCollection(), anyCollection()))
                .thenReturn(List.of(loan));
        when(loanTransactionRepository.findNonReversedByLoanAndTypes(eq(loan), anySet())).thenAnswer(i -> List.copyOf(transactions));
        when(loanTransactionRepository.findNonReversedByLoanAndTypesAndAfterDate(loan, Set.of(LoanTransactionType.ACCRUAL), LAST_DUE_DATE))
                .thenAnswer(
                        i -> transactions.stream().filter(tx -> tx.isAccrual() && tx.getTransactionDate().isAfter(LAST_DUE_DATE)).toList());
        when(loanTransactionRepository.saveAndFlush(any())).thenAnswer(i -> {
            final LoanTransaction saved = i.getArgument(0);
            saved.setId(ADJUSTMENT_ID);
            return saved;
        });

        final LoanAccrualTransactionService accrualTransactionService = new LoanAccrualTransactionServiceImpl(externalIdFactory,
                businessEventNotifierService, configurationDomainService, loanTransactionRepository, mock(LoanChargePaidByRepository.class),
                journalEntryPoster);
        final LoanAccrualReprocessingService reprocessingService = new LoanAccrualReprocessingServiceImpl(businessEventNotifierService,
                configurationDomainService, loanTransactionRepository, mock(LoanChargeService.class), journalEntryPoster,
                accrualTransactionService);
        doAnswer(i -> {
            reprocessingService.reprocessExistingAccruals(i.getArgument(0), i.getArgument(1));
            return null;
        }).when(loanAccrualsProcessingService).reprocessExistingAccruals(any(), anyBoolean());
        final LoanIncomePostingService incomePostingService = new LoanIncomePostingServiceImpl(businessEventNotifierService,
                configurationDomainService, loanRepositoryWrapper, loanTransactionRepository, mock(LoanBalanceService.class),
                journalEntryPoster, accrualTransactionService);
        doAnswer(i -> {
            incomePostingService.processIncomePostingAndAccruals(i.getArgument(0), i.getArgument(1));
            return null;
        }).when(loanAccrualsProcessingService).processIncomePostingAndAccruals(any(), anyBoolean());

        underTest = new LoanScheduleMaintenanceWritePlatformServiceImpl(loanRepositoryWrapper, mock(LoanAssembler.class),
                mock(HolidayRepositoryWrapper.class), configurationDomainService, mock(WorkingDaysRepositoryWrapper.class),
                businessEventNotifierService, mock(LoanUtilService.class), mock(LoanAccountService.class), loanAccrualsProcessingService,
                mock(LoanScheduleService.class), mock(LoanBalanceService.class), mock(LoanWriteServiceHelper.class));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCache();
    }

    @Test
    void meetingChangeRaisesTheEventOfAnAccrualAdjustmentOnce() {
        moveMeeting();

        assertEquals(List.of(ADJUSTMENT_ID), eventTransactionIds(LoanAccrualAdjustmentTransactionBusinessEvent.class));
        verify(journalEntryPoster).postJournalEntriesForLoanTransaction(any(), eq(false), eq(false));
    }

    @Test
    void meetingChangeDoesNotRaiseTheEventOfAnOldAccrualAgain() {
        moveMeeting();

        assertEquals(List.of(), eventTransactionIds(LoanAccrualTransactionCreatedBusinessEvent.class));
    }

    @Test
    void meetingChangePostsTheJournalEntriesOfAnAccrualReplacedForCompounding() {
        final LocalDate compoundingDate = LAST_DUE_DATE.minusDays(2);
        final LoanTransaction oldAccrual = transaction(REPLACED_ACCRUAL_ID, LoanTransactionType.ACCRUAL, compoundingDate);
        when(oldAccrual.getAmount()).thenReturn(BigDecimal.ONE);
        transactions.clear();
        transactions.add(oldAccrual);
        enableCompoundingPostedAsTransaction(compoundingDate, BigDecimal.TWO);
        when(loanTransactionRepository.findNonReversedByLoanAndTypesAndDate(loan,
                Set.of(LoanTransactionType.ACCRUAL, LoanTransactionType.ACCRUAL_ADJUSTMENT), compoundingDate))
                .thenReturn(Optional.of(oldAccrual));
        when(loanTransactionRepository.save(any())).thenAnswer(i -> {
            final LoanTransaction saved = i.getArgument(0);
            saved.setId(saved.isAccrual() ? NEW_ACCRUAL_ID : INCOME_POSTING_ID);
            return saved;
        });

        moveMeeting();

        final ArgumentCaptor<LoanTransaction> posted = ArgumentCaptor.captor();
        verify(journalEntryPoster, atLeast(1)).postJournalEntriesForLoanTransaction(posted.capture(), eq(false), eq(false));
        assertEquals(List.of(INCOME_POSTING_ID, REPLACED_ACCRUAL_ID, NEW_ACCRUAL_ID),
                posted.getAllValues().stream().map(LoanTransaction::getId).toList());
        assertEquals(List.of(REPLACED_ACCRUAL_ID), eventTransactionIds(LoanAccrualAdjustmentTransactionBusinessEvent.class));
        assertEquals(List.of(NEW_ACCRUAL_ID), eventTransactionIds(LoanAccrualTransactionCreatedBusinessEvent.class));
    }

    private void enableCompoundingPostedAsTransaction(final LocalDate compoundingDate, final BigDecimal amount) {
        final LoanInterestRecalculationDetails recalculationDetails = mock(LoanInterestRecalculationDetails.class);
        when(recalculationDetails.isCompoundingToBePostedAsTransaction()).thenReturn(true);
        when(recalculationDetails.getInterestRecalculationCompoundingMethod()).thenReturn(InterestRecalculationCompoundingMethod.INTEREST);
        final LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getDueDate()).thenReturn(LAST_DUE_DATE);
        when(installment.getLoanCompoundingDetails())
                .thenReturn(Set.of(new LoanInterestRecalcualtionAdditionalDetails(compoundingDate, amount)));
        when(loan.getCurrency()).thenReturn(new MonetaryCurrency("USD", 2, null));
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(true);
        when(loan.getLoanInterestRecalculationDetails()).thenReturn(recalculationDetails);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));
    }

    private void moveMeeting() {
        final Calendar calendar = mock(Calendar.class);
        when(calendar.getStartDateLocalDate()).thenReturn(LocalDate.of(2026, 1, 5));
        underTest.applyMeetingDateChanges(calendar, List.of(mock(CalendarInstance.class)));
    }

    private List<Long> eventTransactionIds(final Class<? extends LoanTransactionBusinessEvent> type) {
        final ArgumentCaptor<BusinessEvent<?>> events = ArgumentCaptor.captor();
        verify(businessEventNotifierService, atLeast(1)).notifyPostBusinessEvent(events.capture());
        return events.getAllValues().stream().filter(type::isInstance).map(event -> type.cast(event).get().getId()).toList();
    }

    private static LoanTransaction transaction(final long id, final LoanTransactionType type, final LocalDate date) {
        final LoanTransaction transaction = mock(LoanTransaction.class);
        when(transaction.getId()).thenReturn(id);
        when(transaction.getTypeOf()).thenReturn(type);
        when(transaction.isAccrual()).thenReturn(type == LoanTransactionType.ACCRUAL);
        when(transaction.isNotReversed()).thenReturn(true);
        when(transaction.getTransactionDate()).thenReturn(date);
        when(transaction.getInterestPortion()).thenReturn(new BigDecimal("0.67"));
        when(transaction.getFeeChargesPortion()).thenReturn(BigDecimal.ZERO);
        when(transaction.getPenaltyChargesPortion()).thenReturn(BigDecimal.ZERO);
        return transaction;
    }
}
