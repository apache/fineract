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
package org.apache.fineract.portfolio.loanaccount.domain;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanDownPaymentTransactionValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanForeclosureValidator;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccrualsProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanBalanceService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDownPaymentHandlerService;
import org.apache.fineract.portfolio.loanaccount.service.LoanForeclosureDetailService;
import org.apache.fineract.portfolio.loanaccount.service.LoanJournalEntryPoster;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * Foreclosure accruals must be persisted before existing accruals are reprocessed. Reprocessing reads accruals from
 * the database and updates the accrued amounts on the installments; if the foreclosure accrual is still unsaved at
 * that point, the installments keep their old accrued amounts and the accrual run on loan closure books the same
 * interest a second time (FINERACT-3439).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class LoanAccountDomainServiceJpaForeclosureTest {

    private static final LocalDate FORECLOSURE_DATE = LocalDate.of(2026, 3, 15);

    @InjectMocks
    private LoanAccountDomainServiceJpa loanAccountDomainService;

    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private LoanAccrualsProcessingService loanAccrualsProcessingService;
    @Mock
    private LoanForeclosureDetailService loanForeclosureDetailService;
    @Mock
    private LoanBalanceService loanBalanceService;
    @Mock
    private LoanForeclosureValidator loanForeclosureValidator;
    @Mock
    private LoanDownPaymentTransactionValidator loanDownPaymentTransactionValidator;
    @Mock
    private LoanDownPaymentHandlerService loanDownPaymentHandlerService;
    @Mock
    private LoanAccountService loanAccountService;
    @Mock
    private LoanJournalEntryPoster journalEntryPoster;

    @Mock
    private Loan loan;
    @Mock
    private Office office;
    @Mock
    private LoanRepaymentScheduleInstallment installment;
    @Mock
    private LoanRepaymentScheduleInstallment foreclosureDetail;
    @Mock
    private LoanTransaction foreclosureAccrual;

    private MonetaryCurrency currency;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "America/Mexico_City", null));
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        ThreadLocalContextUtil
                .setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, today, BusinessDateType.COB_DATE, today)));
        MoneyHelper.initializeTenantRoundingMode("test", 6);

        currency = new MonetaryCurrency("USD", 2, null);
        when(loan.getId()).thenReturn(1L);
        when(loan.isChargedOff()).thenReturn(false);
        when(loan.getCurrency()).thenReturn(currency);
        when(loan.getOffice()).thenReturn(office);
        when(loan.isProgressiveSchedule()).thenReturn(false);
        when(loan.getDisbursementDate()).thenReturn(LocalDate.of(2026, 1, 1));
        when(loan.getDisbursementDetails()).thenReturn(List.of());
        when(loan.getActiveCharges()).thenReturn(Set.of());
        when(loan.getLoanTransactions()).thenReturn(List.of());
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));

        when(installment.getDueDate()).thenReturn(LocalDate.of(2026, 4, 1));
        when(installment.getPrincipal(currency)).thenReturn(Money.of(currency, new BigDecimal("1000")));

        when(loanForeclosureDetailService.fetchForeclosureDetail(loan, FORECLOSURE_DATE)).thenReturn(foreclosureDetail);
        when(foreclosureDetail.getInterestCharged(currency)).thenReturn(Money.of(currency, new BigDecimal("39.76")));
        when(foreclosureDetail.getFeeChargesCharged(currency)).thenReturn(Money.zero(currency));
        when(foreclosureDetail.getPenaltyChargesCharged(currency)).thenReturn(Money.zero(currency));
        when(foreclosureDetail.getPrincipal(currency)).thenReturn(Money.of(currency, new BigDecimal("1000")));

        when(loanBalanceService.retrieveIncomeForOverlappingPeriod(loan, FORECLOSURE_DATE))
                .thenReturn(new Money[] { Money.of(currency, new BigDecimal("39.76")), Money.zero(currency), Money.zero(currency) });

        when(foreclosureAccrual.getId()).thenReturn(100L);
        when(loanAccountService.saveLoanTransactionWithDataIntegrityViolationChecks(any(LoanTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(loanAccountService.saveAndFlushLoanWithDataIntegrityViolationChecks(loan)).thenReturn(loan);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCache();
    }

    @Test
    void foreCloseLoan_savesForeclosureAccrualBeforeReprocessingExistingAccruals() {
        doAnswer(invocation -> {
            List<LoanTransaction> newTransactions = invocation.getArgument(2);
            newTransactions.add(foreclosureAccrual);
            return null;
        }).when(loanAccrualsProcessingService).processAccrualsOnLoanForeClosure(eq(loan), eq(FORECLOSURE_DATE), any());

        loanAccountDomainService.foreCloseLoan(loan, FORECLOSURE_DATE, null, ExternalId.empty(), new HashMap<>());

        InOrder inOrder = inOrder(loanAccountService, loanAccrualsProcessingService);
        inOrder.verify(loanAccountService).saveLoanTransactionWithDataIntegrityViolationChecks(foreclosureAccrual);
        inOrder.verify(loanAccrualsProcessingService).reprocessExistingAccruals(loan, true);
    }

    @Test
    void foreCloseLoan_reprocessesExistingAccrualsAfterSavingTransactionsWhenNoForeclosureAccrual() {
        loanAccountDomainService.foreCloseLoan(loan, FORECLOSURE_DATE, null, ExternalId.empty(), new HashMap<>());

        InOrder inOrder = inOrder(loanAccountService, loanAccrualsProcessingService);
        inOrder.verify(loanAccountService)
                .saveLoanTransactionWithDataIntegrityViolationChecks(argThat(t -> t.getTypeOf() == LoanTransactionType.REPAYMENT));
        inOrder.verify(loanAccrualsProcessingService).reprocessExistingAccruals(loan, true);
    }

    @Test
    void foreCloseLoan_processesIncomePostingAfterSavingTransactions() {
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(true);
        doAnswer(invocation -> {
            List<LoanTransaction> newTransactions = invocation.getArgument(2);
            newTransactions.add(foreclosureAccrual);
            return null;
        }).when(loanAccrualsProcessingService).processAccrualsOnLoanForeClosure(eq(loan), eq(FORECLOSURE_DATE), any());

        loanAccountDomainService.foreCloseLoan(loan, FORECLOSURE_DATE, null, ExternalId.empty(), new HashMap<>());

        InOrder inOrder = inOrder(loanAccountService, loanAccrualsProcessingService);
        inOrder.verify(loanAccountService).saveLoanTransactionWithDataIntegrityViolationChecks(foreclosureAccrual);
        inOrder.verify(loanAccrualsProcessingService).reprocessExistingAccruals(loan, true);
        inOrder.verify(loanAccrualsProcessingService).processIncomePostingAndAccruals(loan, true);
    }

    @Test
    void foreCloseLoan_postsJournalEntriesForForeclosureAccrual() {
        doAnswer(invocation -> {
            List<LoanTransaction> newTransactions = invocation.getArgument(2);
            newTransactions.add(foreclosureAccrual);
            return null;
        }).when(loanAccrualsProcessingService).processAccrualsOnLoanForeClosure(eq(loan), eq(FORECLOSURE_DATE), any());

        loanAccountDomainService.foreCloseLoan(loan, FORECLOSURE_DATE, null, ExternalId.empty(), new HashMap<>());

        verify(journalEntryPoster).postJournalEntriesForLoanTransaction(foreclosureAccrual, false, false);
        verify(loanAccountService).saveAndFlushLoanWithDataIntegrityViolationChecks(loan);
    }
}
