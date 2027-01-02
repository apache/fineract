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
package org.apache.fineract.portfolio.savings.domain;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import org.apache.fineract.accounting.journalentry.service.JournalEntryWritePlatformService;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatRepositoryWrapper;
import org.apache.fineract.infrastructure.accountnumberformat.service.AccountNumberGeneratorService;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.calendar.domain.Calendar;
import org.apache.fineract.portfolio.calendar.domain.CalendarInstance;
import org.apache.fineract.portfolio.calendar.domain.CalendarInstanceRepository;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.apache.fineract.portfolio.savings.DepositsApiConstants;
import org.apache.fineract.portfolio.savings.SavingsApiConstants;
import org.apache.fineract.portfolio.savings.service.DepositAccountInterestCalculationService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountDomainService;
import org.apache.fineract.useradministration.domain.AppUser;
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
 * Closing a matured recurring deposit with a reinvestment opens a new recurring deposit. The opening deposit of the new
 * account must go through the savings domain service, which updates the balance and books the journal entries, and the
 * new account must not take over the external id of the closed one, because external ids are unique.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RecurringDepositAccountReinvestTest {

    private static final BigDecimal DEPOSIT_AMOUNT = new BigDecimal("300.00");
    private static final BigDecimal INTEREST = new BigDecimal("6.17");
    private static final BigDecimal MATURED_BALANCE = new BigDecimal("306.17");
    private static final LocalDate CLOSED_ON_DATE = LocalDate.of(2026, 9, 1);
    private static final MonetaryCurrency CURRENCY = new MonetaryCurrency("EUR", 2, null);
    private static final String TENANT = "default";

    private static final int WITHDRAW_DEPOSIT = 100;
    private static final int REINVEST_PRINCIPAL_AND_INTEREST = 300;
    private static final int REINVEST_PRINCIPAL_ONLY = 400;

    @Mock
    private SavingsAccountRepositoryWrapper savingsAccountRepository;
    @Mock
    private DepositAccountAssembler depositAccountAssembler;
    @Mock
    private SavingsAccountDomainService savingsAccountDomainService;
    @Mock
    private DepositAccountInterestCalculationService depositAccountInterestCalculationService;
    @Mock
    private ConfigurationDomainService configurationDomainService;
    @Mock
    private ExternalIdFactory externalIdFactory;
    @Mock
    private JournalEntryWritePlatformService journalEntryWritePlatformService;
    @Mock
    private CalendarInstanceRepository calendarInstanceRepository;
    @Mock
    private AccountNumberGeneratorService accountNumberGenerator;
    @Mock
    private AccountNumberFormatRepositoryWrapper accountNumberFormatRepository;
    @Mock
    private PaymentDetail paymentDetail;
    @Mock
    private RecurringDepositAccount account;
    @Mock
    private SavingsAccountSummary summary;
    @Mock
    private RecurringDepositAccount reinvestedDeposit;

    @InjectMocks
    private DepositAccountDomainServiceJpa domainService;

    private final ExternalId newExternalId = ExternalId.generate();

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, TENANT, "Default", "Asia/Kolkata", null));
        MoneyHelper.initializeTenantRoundingMode(TENANT, RoundingMode.HALF_EVEN.ordinal());

        when(account.getId()).thenReturn(1L);
        when(account.getDepositAmount()).thenReturn(DEPOSIT_AMOUNT);
        when(account.getSummary()).thenReturn(summary);
        maturedWith(MATURED_BALANCE, INTEREST, null);
        when(account.getCurrency()).thenReturn(CURRENCY);
        when(account.getTransactions()).thenReturn(new ArrayList<>());
        when(account.findExistingTransactionIds()).thenReturn(new ArrayList<>());
        when(account.findExistingReversedTransactionIds()).thenReturn(new ArrayList<>());

        when(externalIdFactory.create()).thenReturn(newExternalId);
        when(account.reInvest(any(), any())).thenAnswer(invocation -> {
            when(reinvestedDeposit.activateWithBalance()).thenReturn(Money.of(CURRENCY, invocation.getArgument(0)));
            return reinvestedDeposit;
        });
        when(reinvestedDeposit.getId()).thenReturn(2L);
        when(reinvestedDeposit.depositStartDate()).thenReturn(CLOSED_ON_DATE);
        when(reinvestedDeposit.isAccountNumberRequiresAutoGeneration()).thenReturn(true);

        final Calendar calendar = mock(Calendar.class);
        when(calendar.getRecurrence()).thenReturn("FREQ=MONTHLY");
        final CalendarInstance calendarInstance = mock(CalendarInstance.class);
        when(calendarInstance.getCalendar()).thenReturn(calendar);
        when(calendarInstanceRepository.findByEntityIdAndEntityTypeIdAndCalendarTypeId(eq(1L), anyInt(), anyInt()))
                .thenReturn(calendarInstance);
        when(savingsAccountDomainService.handleWithdrawal(any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenReturn(mock(SavingsAccountTransaction.class));
    }

    @AfterEach
    void tearDown() {
        MoneyHelper.clearCacheForTenant(TENANT);
        ThreadLocalContextUtil.reset();
    }

    @Test
    void reinvestPrincipalAndInterestDepositsTheMaturedBalanceOnTheNewAccount() {
        close(REINVEST_PRINCIPAL_AND_INTEREST);

        verifyOpeningDeposit(MATURED_BALANCE);
        verifyWithdrawal();
    }

    @Test
    void reinvestPrincipalOnlyDepositsThePrincipalOnTheNewAccount() {
        close(REINVEST_PRINCIPAL_ONLY);

        verifyOpeningDeposit(DEPOSIT_AMOUNT);
        verifyWithdrawal();
    }

    @Test
    void reinvestPrincipalOnlyLeavesOutTheInstalmentsThatWereNotPaid() {
        maturedWith(new BigDecimal("103.07"), new BigDecimal("3.07"), null);

        close(REINVEST_PRINCIPAL_ONLY);

        verifyOpeningDeposit(new BigDecimal("100.00"));
        verifyWithdrawal(new BigDecimal("103.07"));
    }

    @Test
    void reinvestPrincipalOnlyPaysOutWhatWasPaidOnTopOfThePlannedAmount() {
        maturedWith(new BigDecimal("357.20"), new BigDecimal("7.20"), null);

        close(REINVEST_PRINCIPAL_ONLY);

        verifyOpeningDeposit(DEPOSIT_AMOUNT);
        verifyWithdrawal(new BigDecimal("357.20"));
    }

    @Test
    void reinvestPrincipalOnlyOpensAnEmptyAccountWhenNothingWasPaid() {
        maturedWith(BigDecimal.ZERO, null, null);

        close(REINVEST_PRINCIPAL_ONLY);

        verify(account).reInvest(BigDecimal.ZERO, newExternalId);
        verifyNoOpeningDeposit();
    }

    @Test
    void reinvestPrincipalOnlyCountsTheInterestNetOfWithholdingTax() {
        // 100 paid in, 3.07 interest and 0.31 tax on it
        maturedWith(new BigDecimal("102.76"), new BigDecimal("3.07"), new BigDecimal("0.31"));

        close(REINVEST_PRINCIPAL_ONLY);

        verifyOpeningDeposit(new BigDecimal("100.00"));
    }

    @Test
    void reinvestPrincipalOnlyTakesThePrincipalHeldWhenNoAmountWasPlanned() {
        when(account.getDepositAmount()).thenReturn(null);

        close(REINVEST_PRINCIPAL_ONLY);

        verifyOpeningDeposit(new BigDecimal("300.00"));
    }

    @Test
    void theNewAccountGetsAnExternalIdOfItsOwn() {
        close(REINVEST_PRINCIPAL_AND_INTEREST);

        verify(account).reInvest(MATURED_BALANCE, newExternalId);
    }

    @Test
    void theNewAccountHasItsAccountNumberBeforeTheOpeningDepositIsAnnounced() {
        close(REINVEST_PRINCIPAL_AND_INTEREST);

        final InOrder order = inOrder(reinvestedDeposit, savingsAccountDomainService);
        order.verify(reinvestedDeposit).updateAccountNo(any());
        order.verify(savingsAccountDomainService).handleDeposit(eq(reinvestedDeposit), any(), any(), any(), any(), anyBoolean(),
                anyBoolean(), anyBoolean());
    }

    @Test
    void withdrawingTheDepositOpensNoNewAccount() {
        close(WITHDRAW_DEPOSIT);

        verify(account, never()).reInvest(any(), any());
        verifyNoOpeningDeposit();
        verifyWithdrawal();
    }

    private void maturedWith(final BigDecimal balance, final BigDecimal interestPosted, final BigDecimal withholdTax) {
        when(account.getAccountBalance()).thenReturn(balance);
        when(summary.getAccountBalance(CURRENCY)).thenReturn(Money.of(CURRENCY, balance));
        when(summary.getTotalInterestPosted()).thenReturn(interestPosted);
        when(summary.getTotalWithholdTax()).thenReturn(withholdTax);
    }

    private void verifyNoOpeningDeposit() {
        verify(savingsAccountDomainService, never()).handleDeposit(any(), any(), any(), any(), any(), anyBoolean(), anyBoolean(),
                anyBoolean());
    }

    private void verifyOpeningDeposit(final BigDecimal amount) {
        verify(savingsAccountDomainService).handleDeposit(eq(reinvestedDeposit), any(), eq(CLOSED_ON_DATE), eq(amount), eq(paymentDetail),
                eq(false), eq(false), eq(false));
    }

    private void verifyWithdrawal() {
        verifyWithdrawal(MATURED_BALANCE);
    }

    private void verifyWithdrawal(final BigDecimal amount) {
        verify(savingsAccountDomainService).handleWithdrawal(eq(account), any(), eq(CLOSED_ON_DATE), eq(amount), eq(paymentDetail), any(),
                eq(false));
    }

    private void close(final int onAccountClosureId) {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.extractLocale()).thenReturn(Locale.ENGLISH);
        when(command.dateFormat()).thenReturn("dd MMMM yyyy");
        when(command.localDateValueOfParameterNamed(SavingsApiConstants.closedOnDateParamName)).thenReturn(CLOSED_ON_DATE);
        when(command.integerValueOfParameterNamed(DepositsApiConstants.onAccountClosureIdParamName)).thenReturn(onAccountClosureId);

        domainService.handleRDAccountClosure(account, paymentDetail, mock(AppUser.class), command, new HashMap<>());
    }
}
