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
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.ErrorHandler;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformServiceUnavailableException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksWritePlatformService;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.holiday.domain.HolidayRepositoryWrapper;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.staff.domain.StaffRepositoryWrapper;
import org.apache.fineract.organisation.workingdays.domain.WorkingDaysRepositoryWrapper;
import org.apache.fineract.portfolio.account.domain.StandingInstructionRepository;
import org.apache.fineract.portfolio.account.service.AccountAssociationsReadPlatformService;
import org.apache.fineract.portfolio.account.service.AccountTransfersReadPlatformService;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeRepositoryWrapper;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.client.domain.ClientTransactionRepository;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.savings.SavingsAccountTransactionType;
import org.apache.fineract.portfolio.savings.data.SavingsAccountChargeDataValidator;
import org.apache.fineract.portfolio.savings.data.SavingsAccountData;
import org.apache.fineract.portfolio.savings.data.SavingsAccountDataValidator;
import org.apache.fineract.portfolio.savings.data.SavingsAccountTransactionData;
import org.apache.fineract.portfolio.savings.data.SavingsAccountTransactionDataValidator;
import org.apache.fineract.portfolio.savings.domain.DepositAccountOnHoldTransaction;
import org.apache.fineract.portfolio.savings.domain.DepositAccountOnHoldTransactionRepository;
import org.apache.fineract.portfolio.savings.domain.GSIMRepositoy;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountAssembler;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountCharge;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountChargeRepositoryWrapper;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransactionRepository;
import org.apache.fineract.portfolio.savings.exception.InsufficientAccountBalanceException;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountBlockedException;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountCreditsBlockedException;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountDebitsBlockedException;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountTransactionNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepositoryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SavingsAccountWritePlatformServiceJpaRepositoryImplTest {

    private static final Long INTEREST_ON_SAVINGS_GL_ACCOUNT_ID = 101L;
    private static final Long SAVINGS_CONTROL_GL_ACCOUNT_ID = 102L;
    private static final Long INTEREST_PAYABLE_GL_ACCOUNT_ID = 103L;
    private static final Long INCOME_FROM_INTEREST_GL_ACCOUNT_ID = 105L;
    private static final Long OVERDRAFT_PORTFOLIO_GL_ACCOUNT_ID = 106L;
    private static final Long INTEREST_RECEIVABLE_GL_ACCOUNT_ID = 107L;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private SavingsAccountDataValidator fromApiJsonDeserializer;
    @Mock
    private SavingsAccountRepositoryWrapper savingAccountRepositoryWrapper;
    @Mock
    private StaffRepositoryWrapper staffRepository;
    @Mock
    private SavingsAccountTransactionRepository savingsAccountTransactionRepository;
    @Mock
    private SavingsAccountAssembler savingAccountAssembler;
    @Mock
    private SavingsAccountTransactionDataValidator savingsAccountTransactionDataValidator;
    @Mock
    private SavingsAccountChargeDataValidator savingsAccountChargeDataValidator;
    @Mock
    private PaymentDetailWritePlatformService paymentDetailWritePlatformService;
    @Mock
    private SavingsAccountDomainService savingsAccountDomainService;
    @Mock
    private NoteRepository noteRepository;
    @Mock
    private AccountTransfersReadPlatformService accountTransfersReadPlatformService;
    @Mock
    private AccountAssociationsReadPlatformService accountAssociationsReadPlatformService;
    @Mock
    private ChargeRepositoryWrapper chargeRepository;
    @Mock
    private SavingsAccountChargeRepositoryWrapper savingsAccountChargeRepository;
    @Mock
    private HolidayRepositoryWrapper holidayRepository;
    @Mock
    private WorkingDaysRepositoryWrapper workingDaysRepository;
    @Mock
    private ConfigurationDomainService configurationDomainService;
    @Mock
    private DepositAccountOnHoldTransactionRepository depositAccountOnHoldTransactionRepository;
    @Mock
    private EntityDatatableChecksWritePlatformService entityDatatableChecksWritePlatformService;
    @Mock
    private AppUserRepositoryWrapper appuserRepository;
    @Mock
    private StandingInstructionRepository standingInstructionRepository;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private GSIMRepositoy gsimRepository;
    @Mock
    private SavingsAccountInterestPostingService savingsAccountInterestPostingService;
    @Mock
    private SavingsAccountPostInterestService savingsAccountPostInterestService;
    @Mock
    private SavingsAccountInterestCalculationService savingsAccountInterestCalculationService;
    @Mock
    private SavingsAccountActivationService savingsAccountActivationService;
    @Mock
    private ExternalIdFactory externalIdFactory;
    @Mock
    private ErrorHandler errorHandler;
    @Mock
    private ClientTransactionRepository clientTransactionRepository;

    @InjectMocks
    private SavingsAccountWritePlatformServiceJpaRepositoryImpl service;

    private Method validateTransactionsForTransfer;
    private Method undoWithdrawalFee;
    private Method getLastChargePayment;

    @BeforeEach
    void setUp() throws Exception {
        validateTransactionsForTransfer = SavingsAccountWritePlatformServiceJpaRepositoryImpl.class
                .getDeclaredMethod("validateTransactionsForTransfer", SavingsAccount.class, LocalDate.class);
        validateTransactionsForTransfer.setAccessible(true);
        undoWithdrawalFee = SavingsAccountWritePlatformServiceJpaRepositoryImpl.class.getDeclaredMethod("undoWithdrawalFee",
                SavingsAccount.class, SavingsAccountTransaction.class);
        undoWithdrawalFee.setAccessible(true);
        getLastChargePayment = SavingsAccountWritePlatformServiceJpaRepositoryImpl.class.getDeclaredMethod("getLastChargePayment",
                List.class);
        getLastChargePayment.setAccessible(true);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCache();
    }

    @Test
    void applyChargeDueOnHeldAccount_insufficientBalance_skipsWithoutTouchingTheAccount() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2024, 2, 2))));
        SavingsAccount account = mock(SavingsAccount.class);
        when(account.getId()).thenReturn(1L);
        SavingsAccountCharge charge = dueChargeOf(account, LocalDate.of(2024, 1, 31), new BigDecimal("100"));
        doThrow(new InsufficientAccountBalanceException("transactionAmount", BigDecimal.ZERO, null, new BigDecimal("100"))).when(account)
                .validateAccountBalanceDoesNotViolateOverdraft(any(), any());

        service.applyChargeDue(account, charge);

        // skipped before the payment is applied: nothing on the entity, nothing persisted
        verify(account, never()).payCharge(any(), any(), any(), any(), anyBoolean(), any());
        verify(savingAccountRepositoryWrapper, never()).saveAndFlush(any());
    }

    @Test
    void applyChargeDueOnHeldAccount_chargeOfAnotherAccount_isRejectedBeforeAnyPayment() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2024, 2, 2))));
        SavingsAccount account = mock(SavingsAccount.class);
        when(account.getId()).thenReturn(1L);
        SavingsAccount otherAccount = mock(SavingsAccount.class);
        SavingsAccountCharge charge = dueChargeOf(otherAccount, LocalDate.of(2024, 1, 31), new BigDecimal("100"));

        assertThatThrownBy(() -> service.applyChargeDue(account, charge)).isInstanceOf(IllegalArgumentException.class);

        verify(otherAccount, never()).payCharge(any(), any(), any(), any(), anyBoolean(), any());
        verify(savingAccountRepositoryWrapper, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void cobCharge_minimumBalanceShortfall_skipsBeforeMutatingManagedAccount(final boolean annual) {
        final LocalDate today = LocalDate.of(2024, 2, 2);
        final LocalDate dueDate = LocalDate.of(2024, 1, 15);
        chargeContext(today);
        final SavingsAccount account = mock(SavingsAccount.class);
        final SavingsAccount preview = mock(SavingsAccount.class);
        final BigDecimal amount = new BigDecimal("100");
        final SavingsAccountCharge charge = dueChargeOf(account, dueDate, amount);
        when(charge.amount()).thenReturn(amount);
        when(account.getOnHoldFunds()).thenReturn(BigDecimal.ZERO);
        final LocalDate paymentDate = annual ? dueDate : today;
        when(account.copyForChargeValidation(charge, amount, paymentDate)).thenReturn(preview);
        when(preview.hasBalanceForCharge(null, false, 0L)).thenReturn(false);

        if (annual) {
            service.applyAnnualFee(account, charge);
        } else {
            service.applyChargeDue(account, charge);
        }

        verify(account).copyForChargeValidation(charge, amount, paymentDate);
        verify(account, never()).payCharge(any(), any(), any(), any(), anyBoolean(), any());
        verify(savingAccountRepositoryWrapper, never()).saveAndFlush(any());
        verify(savingsAccountInterestCalculationService, never()).calculateInterestUsing(org.mockito.ArgumentMatchers.eq(account), any(),
                any(), anyBoolean(), anyBoolean(), any(), any(), anyBoolean(), anyBoolean());
        verify(depositAccountOnHoldTransactionRepository, never()).findBySavingsAccountAndReversedFalseOrderByCreatedDateAsc(any());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void cobCharge_datedHoldShortfall_usesHoldsAndInterestCorrectionsOnSnapshotOnly(final boolean annual) {
        final LocalDate today = LocalDate.of(2024, 2, 2);
        final LocalDate dueDate = LocalDate.of(2024, 1, 15);
        chargeContext(today);
        final SavingsAccount account = mock(SavingsAccount.class);
        final SavingsAccount preview = mock(SavingsAccount.class);
        final BigDecimal amount = new BigDecimal("100");
        final SavingsAccountCharge charge = dueChargeOf(account, dueDate, amount);
        when(charge.amount()).thenReturn(amount);
        when(account.getOnHoldFunds()).thenReturn(new BigDecimal("200"));
        final List<DepositAccountOnHoldTransaction> holds = List
                .of(DepositAccountOnHoldTransaction.hold(account, new BigDecimal("200"), dueDate));
        when(depositAccountOnHoldTransactionRepository.findBySavingsAccountAndReversedFalseOrderByCreatedDateAsc(account))
                .thenReturn(holds);
        final LocalDate paymentDate = annual ? dueDate : today;
        when(account.copyForChargeValidation(charge, amount, paymentDate)).thenReturn(preview);
        when(preview.isBeforeLastPostingPeriod(paymentDate, false)).thenReturn(true);
        when(configurationDomainService.isForceWithdrawalOnSavingsAccountEnabled()).thenReturn(true);
        when(configurationDomainService.getForceWithdrawalOnSavingsAccountLimit()).thenReturn(200L);
        when(preview.hasBalanceForCharge(holds, true, 200L)).thenReturn(false);

        if (annual) {
            service.applyAnnualFee(account, charge);
        } else {
            service.applyChargeDue(account, charge);
        }

        verify(preview).hasBalanceForCharge(holds, true, 200L);
        verify(savingsAccountPostInterestService).postInterest(org.mockito.ArgumentMatchers.eq(preview), any(),
                org.mockito.ArgumentMatchers.eq(today), anyBoolean(), anyBoolean(), any(), any(), anyBoolean(), anyBoolean());
        verify(savingsAccountPostInterestService, never()).postInterest(org.mockito.ArgumentMatchers.eq(account), any(), any(),
                anyBoolean(), anyBoolean(), any(), any(), anyBoolean(), anyBoolean());
        verify(account, never()).payCharge(any(), any(), any(), any(), anyBoolean(), any());
        verify(savingAccountRepositoryWrapper, never()).saveAndFlush(any());
    }

    @Test
    void cobCharge_unexpectedPreviewError_propagatesWithoutPayment() {
        final LocalDate today = LocalDate.of(2024, 2, 2);
        chargeContext(today);
        final SavingsAccount account = mock(SavingsAccount.class);
        final SavingsAccountCharge charge = dueChargeOf(account, today.minusDays(1), BigDecimal.TEN);
        when(account.getOnHoldFunds()).thenReturn(BigDecimal.ZERO);
        when(account.copyForChargeValidation(charge, BigDecimal.TEN, today)).thenThrow(new IllegalStateException("preview failure"));

        assertThatThrownBy(() -> service.applyChargeDue(account, charge)).isInstanceOf(IllegalStateException.class)
                .hasMessage("preview failure");
        verify(account, never()).payCharge(any(), any(), any(), any(), anyBoolean(), any());
    }

    @Test
    void cobCharge_affordableInstallmentCommitsAndNextUnaffordableInstallmentIsSkipped() {
        final LocalDate today = LocalDate.of(2024, 2, 2);
        chargeContext(today);
        final SavingsAccount account = mock(SavingsAccount.class);
        final SavingsAccount affordable = mock(SavingsAccount.class);
        final SavingsAccount unaffordable = mock(SavingsAccount.class);
        final SavingsAccountTransaction payment = mock(SavingsAccountTransaction.class);
        final SavingsAccountCharge charge = dueChargeOf(account, today.minusDays(2), BigDecimal.TEN);
        when(account.getOnHoldFunds()).thenReturn(BigDecimal.ZERO);
        when(account.copyForChargeValidation(charge, BigDecimal.TEN, today)).thenReturn(affordable, unaffordable);
        when(affordable.hasBalanceForCharge(null, false, 0L)).thenReturn(true);
        when(unaffordable.hasBalanceForCharge(null, false, 0L)).thenReturn(false);
        when(account.payCharge(any(), any(), any(), any(), anyBoolean(), any())).thenAnswer(invocation -> {
            when(charge.getDueDate()).thenReturn(today.minusDays(1));
            return payment;
        });

        service.applyChargeDue(account, charge);

        verify(account, times(2)).copyForChargeValidation(charge, BigDecimal.TEN, today);
        verify(account, times(1)).payCharge(any(), any(), any(), any(), anyBoolean(), any());
        verify(savingsAccountTransactionRepository).saveAndFlush(payment);
        verify(savingAccountRepositoryWrapper).saveAndFlush(account);
        verify(savingsAccountDomainService).postJournalEntries(org.mockito.ArgumentMatchers.eq(account), any(), any(),
                org.mockito.ArgumentMatchers.eq(false));
        assertThat(charge.getDueDate()).isEqualTo(today.minusDays(1));
    }

    private static void chargeContext(final LocalDate date) {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, date)));
    }

    private static SavingsAccountCharge dueChargeOf(SavingsAccount account, LocalDate dueDate, BigDecimal outstanding) {
        SavingsAccountCharge charge = mock(SavingsAccountCharge.class);
        when(charge.getId()).thenReturn(7L);
        when(charge.savingsAccount()).thenReturn(account);
        when(charge.isNotFullyPaid()).thenReturn(true);
        when(charge.getDueDate()).thenReturn(dueDate);
        when(charge.amoutOutstanding()).thenReturn(outstanding);
        return charge;
    }

    @Test
    void bulkReversalOfFeeRejectsLinkedFundingWithdrawal() {
        Long savingsId = 1L;
        Long feeId = 2L;
        Long withdrawalId = 3L;
        JsonCommand command = mock(JsonCommand.class);
        SavingsAccount account = mock(SavingsAccount.class);
        SavingsAccountTransaction fee = mock(SavingsAccountTransaction.class);
        SavingsAccountTransaction withdrawal = mock(SavingsAccountTransaction.class);
        when(command.booleanPrimitiveValueOfParameterNamed("isBulk")).thenReturn(true);
        when(savingAccountAssembler.assembleFromInUserScope(savingsId, false)).thenReturn(account);
        when(savingsAccountTransactionRepository.findOneByIdAndSavingsAccountId(feeId, savingsId)).thenReturn(fee);
        when(account.allowModify()).thenReturn(true);
        when(fee.getId()).thenReturn(feeId);
        when(fee.getRefNo()).thenReturn("funding-reference");
        when(withdrawal.getId()).thenReturn(withdrawalId);
        when(savingsAccountTransactionRepository.findByRefNo("funding-reference")).thenReturn(List.of(fee, withdrawal));
        when(clientTransactionRepository.existsByFundingSavingsTransactionId(withdrawalId)).thenReturn(true);

        assertThatThrownBy(() -> service.reverseTransaction(savingsId, feeId, false, command))
                .isInstanceOf(PlatformServiceUnavailableException.class).hasMessageContaining("update not allowed");
        verify(savingsAccountDomainService, never()).handleReversal(any(), any(), anyBoolean());
    }

    @Test
    void validateTransactionsForTransfer_nullTransferDate_doesNotThrowNullPointerException() {
        LocalDate transactionDate = LocalDate.of(2024, 1, 10);

        SavingsAccountTransaction transaction = mock(SavingsAccountTransaction.class);
        when(transaction.getTransactionDate()).thenReturn(transactionDate);
        when(transaction.getSubmittedOnDate()).thenReturn(transactionDate);

        SavingsAccount savingsAccount = mock(SavingsAccount.class);
        when(savingsAccount.getTransactions()).thenReturn(List.of(transaction));

        assertThatThrownBy(() -> validateTransactionsForTransfer.invoke(service, savingsAccount, null))
                .isInstanceOf(InvocationTargetException.class).hasCauseInstanceOf(GeneralPlatformDomainRuleException.class)
                .satisfies(e -> assertThat(e.getCause()).isNotInstanceOf(NullPointerException.class));
    }

    @Test
    void validateTransactionsForTransfer_transactionWithNullDate_doesNotThrow() {
        LocalDate transferDate = LocalDate.of(2024, 1, 15);

        SavingsAccountTransaction transaction = mock(SavingsAccountTransaction.class);
        when(transaction.getTransactionDate()).thenReturn(null);
        when(transaction.getSubmittedOnDate()).thenReturn(null);

        SavingsAccount savingsAccount = mock(SavingsAccount.class);
        when(savingsAccount.getTransactions()).thenReturn(List.of(transaction));

        assertThatNoException().isThrownBy(() -> validateTransactionsForTransfer.invoke(service, savingsAccount, transferDate));
    }

    @Test
    void validateTransactionsForTransfer_transactionDateEqualsTransferDate_throwsGeneralPlatformDomainRuleException() {
        LocalDate transferDate = LocalDate.of(2024, 1, 15);

        SavingsAccountTransaction transaction = mock(SavingsAccountTransaction.class);
        when(transaction.getTransactionDate()).thenReturn(transferDate);
        when(transaction.getSubmittedOnDate()).thenReturn(transferDate);

        SavingsAccount savingsAccount = mock(SavingsAccount.class);
        when(savingsAccount.getTransactions()).thenReturn(List.of(transaction));

        assertThatThrownBy(() -> validateTransactionsForTransfer.invoke(service, savingsAccount, transferDate))
                .isInstanceOf(InvocationTargetException.class).hasCauseInstanceOf(GeneralPlatformDomainRuleException.class);
    }

    @Test
    void validateTransactionsForTransfer_transactionDateAfterTransferDate_throwsGeneralPlatformDomainRuleException() {
        LocalDate transferDate = LocalDate.of(2024, 1, 15);
        LocalDate futureDate = transferDate.plusDays(1);

        SavingsAccountTransaction transaction = mock(SavingsAccountTransaction.class);
        when(transaction.getTransactionDate()).thenReturn(futureDate);

        SavingsAccount savingsAccount = mock(SavingsAccount.class);
        when(savingsAccount.getTransactions()).thenReturn(List.of(transaction));

        assertThatThrownBy(() -> validateTransactionsForTransfer.invoke(service, savingsAccount, transferDate))
                .isInstanceOf(InvocationTargetException.class).hasCauseInstanceOf(GeneralPlatformDomainRuleException.class);
    }

    @Test
    void validateTransactionsForTransfer_transactionDateBeforeTransferDate_doesNotThrow() {
        LocalDate transferDate = LocalDate.of(2024, 1, 15);
        LocalDate pastDate = transferDate.minusDays(1);

        SavingsAccountTransaction transaction = mock(SavingsAccountTransaction.class);
        when(transaction.getTransactionDate()).thenReturn(pastDate);
        when(transaction.getSubmittedOnDate()).thenReturn(pastDate);

        SavingsAccount savingsAccount = mock(SavingsAccount.class);
        when(savingsAccount.getTransactions()).thenReturn(List.of(transaction));

        assertThatNoException().isThrownBy(() -> validateTransactionsForTransfer.invoke(service, savingsAccount, transferDate));
    }

    @Test
    void getLastChargePayment_backdatedLaterPayment_picksHighestId() throws Exception {
        final SavingsAccountTransaction laterBackdated = mock(SavingsAccountTransaction.class);
        when(laterBackdated.getId()).thenReturn(2L);
        when(laterBackdated.getTransactionDate()).thenReturn(LocalDate.of(2026, 10, 10));
        final SavingsAccountTransaction earlier = mock(SavingsAccountTransaction.class);
        when(earlier.getId()).thenReturn(1L);
        when(earlier.getTransactionDate()).thenReturn(LocalDate.of(2026, 10, 20));

        assertThat(getLastChargePayment.invoke(service, List.of(laterBackdated, earlier))).isSameAs(laterBackdated);
        assertThat(getLastChargePayment.invoke(service, List.of())).isNull();
    }

    @Test
    void holdAmount_shouldUpdateTransactionExternalId() {
        Long savingsId = 1L;
        LocalDate transactionDate = LocalDate.of(2024, 4, 2);
        BigDecimal amount = BigDecimal.TEN;
        ExternalId externalId = new ExternalId("hold-external-id");

        setupTenantContext(transactionDate);

        AppUser submittedBy = mock(AppUser.class);
        JsonCommand command = mock(JsonCommand.class);
        SavingsAccount account = mock(SavingsAccount.class);
        SavingsAccountTransaction transaction = mock(SavingsAccountTransaction.class);
        MonetaryCurrency currency = new MonetaryCurrency("USD", 2, 0);

        when(context.authenticatedUser()).thenReturn(submittedBy);
        when(savingAccountAssembler.getPivotConfigStatus()).thenReturn(false);
        when(savingAccountAssembler.assembleFromInUserScope(savingsId, false)).thenReturn(account);
        when(command.localDateValueOfParameterNamed("transactionDate")).thenReturn(transactionDate);
        when(command.bigDecimalValueOfParameterNamed("transactionAmount")).thenReturn(amount);
        when(command.booleanPrimitiveValueOfParameterNamed("lienAllowed")).thenReturn(false);
        when(command.stringValueOfParameterNamed("reasonForBlock")).thenReturn("manual hold");
        when(command.json()).thenReturn("{\"externalId\":\"hold-external-id\"}");
        when(externalIdFactory.createFromCommand(command, "externalId")).thenReturn(externalId);
        when(account.getClient()).thenReturn(null);
        when(account.group()).thenReturn(null);
        when(account.getCurrency()).thenReturn(currency);
        when(account.getAccountBalance()).thenReturn(BigDecimal.valueOf(100));
        when(account.getSavingsHoldAmount()).thenReturn(null);
        when(account.officeId()).thenReturn(1L);
        when(account.clientId()).thenReturn(2L);
        when(account.groupId()).thenReturn(3L);
        when(savingsAccountDomainService.handleHold(account, amount, transactionDate, false)).thenReturn(transaction);
        when(transaction.getTransactionDate()).thenReturn(transactionDate);
        when(transaction.getId()).thenReturn(44L);

        service.holdAmount(savingsId, command);

        verify(transaction).updateExternalId(externalId);
        verify(transaction).setRunningBalance(argThat(balance -> balance.getAmount().compareTo(BigDecimal.valueOf(100)) == 0));
        verify(savingsAccountTransactionRepository).saveAndFlush(transaction);
    }

    @Test
    void releaseAmount_shouldUpdateTransactionExternalId() {
        Long savingsId = 1L;
        Long holdTransactionId = 7L;
        LocalDate transactionDate = LocalDate.of(2024, 4, 3);
        ExternalId externalId = new ExternalId("release-external-id");

        setupTenantContext(transactionDate);

        JsonCommand command = mock(JsonCommand.class);
        SavingsAccount account = mock(SavingsAccount.class);
        SavingsAccountTransaction holdTransaction = mock(SavingsAccountTransaction.class);
        SavingsAccountTransaction releaseTransaction = mock(SavingsAccountTransaction.class);
        MonetaryCurrency currency = new MonetaryCurrency("USD", 2, 0);

        when(context.authenticatedUser()).thenReturn(mock(AppUser.class));
        when(savingsAccountTransactionRepository.findOneByIdAndSavingsAccountId(holdTransactionId, savingsId)).thenReturn(holdTransaction);
        when(savingsAccountTransactionDataValidator.validateReleaseAmountAndAssembleForm(holdTransaction)).thenReturn(releaseTransaction);
        when(externalIdFactory.createFromCommand(command, "externalId")).thenReturn(externalId);
        when(savingAccountAssembler.getPivotConfigStatus()).thenReturn(false);
        when(savingAccountAssembler.assembleFromInUserScope(savingsId, false)).thenReturn(account);
        when(account.getClient()).thenReturn(null);
        when(account.group()).thenReturn(null);
        when(account.getCurrency()).thenReturn(currency);
        when(account.getAccountBalance()).thenReturn(BigDecimal.valueOf(100));
        when(account.getSavingsHoldAmount()).thenReturn(BigDecimal.TEN);
        when(account.officeId()).thenReturn(1L);
        when(account.clientId()).thenReturn(2L);
        when(account.groupId()).thenReturn(3L);
        when(account.getId()).thenReturn(savingsId);
        when(releaseTransaction.getAmount()).thenReturn(BigDecimal.TEN);
        when(releaseTransaction.getTransactionDate()).thenReturn(transactionDate);
        when(releaseTransaction.getId()).thenReturn(88L);

        service.releaseAmount(savingsId, holdTransactionId, command);

        verify(savingsAccountTransactionDataValidator).validateReleaseAmount(command);
        verify(releaseTransaction).updateExternalId(externalId);
        verify(releaseTransaction).setRunningBalance(argThat(balance -> balance.getAmount().compareTo(BigDecimal.valueOf(100)) == 0));
        verify(savingsAccountTransactionRepository).saveAndFlush(releaseTransaction);
        verify(holdTransaction).updateReleaseId(88L);
    }

    @Test
    void releaseAmount_shouldThrowNotFoundWhenTransactionDoesNotBelongToSavingsAccount() {
        Long savingsId = 1L;
        Long holdTransactionId = 7L;
        JsonCommand command = mock(JsonCommand.class);

        when(context.authenticatedUser()).thenReturn(mock(AppUser.class));
        when(command.json()).thenReturn("{\"externalId\":\"release-external-id\"}");
        when(savingsAccountTransactionRepository.findOneByIdAndSavingsAccountId(holdTransactionId, savingsId)).thenReturn(null);

        assertThatThrownBy(() -> service.releaseAmount(savingsId, holdTransactionId, command))
                .isInstanceOf(SavingsAccountTransactionNotFoundException.class);
    }

    @Test
    void undoTransaction_shouldCheckUserScopeWhenCalledByUser() {
        Long savingsId = 1L;
        Long transactionId = 7L;

        when(savingAccountAssembler.assembleFromInUserScope(savingsId, false)).thenReturn(mock(SavingsAccount.class));

        assertThatThrownBy(() -> service.undoTransaction(savingsId, transactionId, false))
                .isInstanceOf(SavingsAccountTransactionNotFoundException.class);
        verify(savingAccountAssembler).assembleFromInUserScope(savingsId, false);
        verify(savingAccountAssembler, never()).assembleFrom(savingsId, false);
    }

    @Test
    void undoTransaction_shouldSkipUserScopeForAccountTransferReversal() {
        Long savingsId = 1L;
        Long transactionId = 7L;

        when(savingAccountAssembler.assembleFrom(savingsId, false)).thenReturn(mock(SavingsAccount.class));

        assertThatThrownBy(() -> service.undoTransaction(savingsId, transactionId, true))
                .isInstanceOf(SavingsAccountTransactionNotFoundException.class);
        verify(savingAccountAssembler).assembleFrom(savingsId, false);
        verify(savingAccountAssembler, never()).assembleFromInUserScope(anyLong(), anyBoolean());
    }

    @Test
    void activate_shouldRejectUserOutsideAccountOfficeHierarchy() {
        Long savingsId = 1L;
        JsonCommand command = mock(JsonCommand.class);

        when(savingAccountAssembler.assembleFromInUserScope(savingsId, false))
                .thenThrow(new NoAuthorizationException("The user doesn't have enough permissions to access the resource."));

        assertThatThrownBy(() -> service.activate(savingsId, command)).isInstanceOf(NoAuthorizationException.class);
        verify(savingAccountAssembler, never()).assembleFrom(anyLong(), anyBoolean());
        verify(savingAccountRepositoryWrapper, never()).saveAndFlush(any());
    }

    @Test
    void blockAccount_shouldLoadSavingsAccountInUserScope() {
        Long savingsId = 1L;
        SavingsAccount account = mock(SavingsAccount.class);
        JsonCommand command = mock(JsonCommand.class);
        when(savingAccountAssembler.assembleFromInUserScope(savingsId, false)).thenReturn(account);
        when(account.block()).thenThrow(new IllegalStateException("Stop after loading the account"));

        assertThatThrownBy(() -> service.blockAccount(savingsId, command)).isInstanceOf(IllegalStateException.class);

        verify(savingAccountAssembler).assembleFromInUserScope(savingsId, false);
        verify(savingAccountAssembler, never()).assembleFrom(savingsId, false);
    }

    @Test
    void postInterest_shouldValidateRequestAndUpdateManualInterestPostingExternalId() {
        Long savingsId = 1L;
        LocalDate transactionDate = LocalDate.of(2024, 4, 5);
        ExternalId externalId = new ExternalId("interest-posting-external-id");

        setupTenantContext(transactionDate);

        JsonCommand command = mock(JsonCommand.class);
        SavingsAccount account = mock(SavingsAccount.class);
        SavingsAccountTransaction postingTransaction = mock(SavingsAccountTransaction.class);
        MonetaryCurrency currency = new MonetaryCurrency("USD", 2, 0);
        List<SavingsAccountTransaction> transactions = new ArrayList<>();

        when(command.getSavingsId()).thenReturn(savingsId);
        when(command.booleanPrimitiveValueOfParameterNamed("isPostInterestAsOn")).thenReturn(true);
        when(command.localDateValueOfParameterNamed("transactionDate")).thenReturn(transactionDate);
        when(externalIdFactory.createFromCommand(command, "externalId")).thenReturn(externalId);
        when(savingAccountAssembler.getPivotConfigStatus()).thenReturn(false);
        when(savingAccountAssembler.assembleFromInUserScope(savingsId, false)).thenReturn(account);
        when(account.getClient()).thenReturn(null);
        when(account.group()).thenReturn(null);
        when(account.getTransactions()).thenReturn(transactions);
        when(account.accountSubmittedOrActivationDate()).thenReturn(transactionDate.minusDays(1));
        when(account.getNominalAnnualInterestRate()).thenReturn(BigDecimal.ONE);
        when(account.allowOverdraft()).thenReturn(false);
        when(account.findExistingTransactionIds()).thenReturn(new HashSet<>());
        when(account.findExistingReversedTransactionIds()).thenReturn(new HashSet<>());
        when(account.getCurrency()).thenReturn(currency);
        when(account.deriveAccountingBridgeData(any(), any(), any(), anyBoolean(), anyBoolean())).thenReturn(Collections.emptyMap());
        when(account.officeId()).thenReturn(1L);
        when(account.clientId()).thenReturn(2L);
        when(account.groupId()).thenReturn(3L);
        when(configurationDomainService.isSavingsInterestPostingAtCurrentPeriodEnd()).thenReturn(false);
        when(configurationDomainService.retrieveFinancialYearBeginningMonth()).thenReturn(1);
        when(postingTransaction.getId()).thenReturn(null);
        when(postingTransaction.getDateOf()).thenReturn(transactionDate);
        when(postingTransaction.getTransactionDate()).thenReturn(transactionDate);
        when(postingTransaction.isInterestPosting()).thenReturn(true);
        when(postingTransaction.isManualTransaction()).thenReturn(true);

        Mockito.doAnswer(invocation -> {
            transactions.add(postingTransaction);
            return null;
        }).when(savingsAccountPostInterestService).postInterest(any(), any(), any(), anyBoolean(), anyBoolean(), any(), any(), anyBoolean(),
                anyBoolean());

        service.postInterest(command);

        verify(savingsAccountTransactionDataValidator).validatePostInterest(command);
        verify(postingTransaction).updateExternalId(externalId);
        verify(savingsAccountTransactionRepository).save(postingTransaction);
    }

    @Test
    void calculateInterest_shouldPersistBeforePostingReplacementAwareJournalEntries() {
        final Long savingsId = 1L;
        final LocalDate businessDate = LocalDate.of(2024, 4, 5);
        final SavingsAccount account = mock(SavingsAccount.class);

        setupTenantContext(businessDate);
        when(savingAccountAssembler.getPivotConfigStatus()).thenReturn(false);
        when(savingAccountAssembler.assembleFromInUserScope(savingsId, false)).thenReturn(account);
        when(account.findExistingTransactionIds()).thenReturn(Set.of(10L));
        when(account.findExistingReversedTransactionIds()).thenReturn(Set.of(11L));
        when(account.officeId()).thenReturn(1L);
        when(account.clientId()).thenReturn(2L);
        when(account.groupId()).thenReturn(3L);
        when(configurationDomainService.isSavingsInterestPostingAtCurrentPeriodEnd()).thenReturn(false);
        when(configurationDomainService.retrieveFinancialYearBeginningMonth()).thenReturn(1);

        service.calculateInterest(savingsId);

        final var inOrder = Mockito.inOrder(savingAccountRepositoryWrapper, savingsAccountDomainService);
        inOrder.verify(savingAccountRepositoryWrapper).saveAndFlush(account);
        inOrder.verify(savingsAccountDomainService).postJournalEntries(account, Set.of(10L), Set.of(11L), false);
    }

    private void setupTenantContext(final LocalDate businessDate) {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test Tenant", "UTC", null));
        MoneyHelper.initializeTenantRoundingMode("test", 6);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, businessDate)));
    }

    @Test
    void payCharge_shouldReturnTransactionIdInResult() {
        // Given
        final Long savingsAccountId = 1L;
        final Long chargeId = 2L;
        final Long expectedTransactionId = 42L;
        final LocalDate transactionDate = LocalDate.of(2024, 3, 15);

        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, transactionDate)));

        JsonCommand command = mock(JsonCommand.class);
        when(command.json()).thenReturn("{}");
        when(command.extractLocale()).thenReturn(java.util.Locale.ENGLISH);
        when(command.dateFormat()).thenReturn("dd MMMM yyyy");
        when(command.bigDecimalValueOfParameterNamed("amount")).thenReturn(BigDecimal.TEN);
        when(command.localDateValueOfParameterNamed("dueAsOfDate")).thenReturn(transactionDate);
        when(command.stringValueOfParameterNamed("note")).thenReturn(null);

        SavingsAccount savingsAccount = mock(SavingsAccount.class);
        when(savingsAccount.getId()).thenReturn(savingsAccountId);
        when(savingsAccount.officeId()).thenReturn(1L);
        Office office = mock(Office.class);
        when(office.getHierarchy()).thenReturn(".");
        when(savingsAccount.office()).thenReturn(office);
        when(savingsAccount.clientId()).thenReturn(1L);
        when(savingsAccount.groupId()).thenReturn(1L);
        when(savingsAccount.findExistingTransactionIds()).thenReturn(new HashSet<>());
        when(savingsAccount.findExistingReversedTransactionIds()).thenReturn(new HashSet<>());
        when(savingsAccount.getOnHoldFunds()).thenReturn(BigDecimal.ZERO);
        when(savingsAccount.isBeforeLastPostingPeriod(any(LocalDate.class), anyBoolean())).thenReturn(false);
        MonetaryCurrency currency = mock(MonetaryCurrency.class);
        when(currency.getCode()).thenReturn("USD");
        when(savingsAccount.getCurrency()).thenReturn(currency);
        when(savingsAccount.deriveAccountingBridgeData(any(), any(), any(), anyBoolean(), anyBoolean())).thenReturn(new HashMap<>());

        SavingsAccountCharge savingsAccountCharge = mock(SavingsAccountCharge.class);
        when(savingsAccountCharge.getId()).thenReturn(chargeId);
        when(savingsAccountCharge.savingsAccount()).thenReturn(savingsAccount);

        SavingsAccountTransaction chargeTransaction = mock(SavingsAccountTransaction.class);
        when(chargeTransaction.getId()).thenReturn(expectedTransactionId);

        when(savingsAccountChargeRepository.findOneWithNotFoundDetection(chargeId, savingsAccountId)).thenReturn(savingsAccountCharge);
        when(configurationDomainService.allowTransactionsOnHolidayEnabled()).thenReturn(true);
        when(configurationDomainService.allowTransactionsOnNonWorkingDayEnabled()).thenReturn(true);
        when(configurationDomainService.isSavingsInterestPostingAtCurrentPeriodEnd()).thenReturn(false);
        when(configurationDomainService.retrieveFinancialYearBeginningMonth()).thenReturn(1);
        when(savingsAccountTransactionRepository.findBySavingsAccountIdAndLessThanDateOfAndReversedIsFalse(anyLong(), any(LocalDate.class),
                any())).thenReturn(Collections.emptyList());
        when(savingsAccount.payCharge(any(), any(), any(), any(), anyBoolean(), any())).thenReturn(chargeTransaction);

        // When
        CommandProcessingResult result = service.payCharge(savingsAccountId, chargeId, command);

        // Then
        assertThat(result.getTransactionId()).isEqualTo(expectedTransactionId.toString());
        verify(savingsAccount).validateForAccountBlock();
        verify(savingsAccount).validateForDebitBlock();
    }

    @Test
    void payCharge_debitBlockedAccount_isRefusedBeforeAnythingIsPaid() {
        final SavingsAccount savingsAccount = accountRefusingPayCharge();
        doThrow(new SavingsAccountDebitsBlockedException(1L)).when(savingsAccount).validateForDebitBlock();

        assertThatThrownBy(() -> service.payCharge(1L, 2L, payChargeCommand())).isInstanceOf(SavingsAccountDebitsBlockedException.class);

        verify(savingsAccount, never()).payCharge(any(), any(), any(), any(), anyBoolean(), any());
        verify(savingsAccountTransactionRepository, never()).saveAndFlush(any());
    }

    @Test
    void payCharge_fullyBlockedAccount_isRefusedBeforeAnythingIsPaid() {
        final SavingsAccount savingsAccount = accountRefusingPayCharge();
        doThrow(new SavingsAccountBlockedException(1L)).when(savingsAccount).validateForAccountBlock();

        assertThatThrownBy(() -> service.payCharge(1L, 2L, payChargeCommand())).isInstanceOf(SavingsAccountBlockedException.class);

        verify(savingsAccount, never()).payCharge(any(), any(), any(), any(), anyBoolean(), any());
        verify(savingsAccountTransactionRepository, never()).saveAndFlush(any());
    }

    /**
     * The blocked sub-status is checked before the balance is read, so only what payCharge touches up to that point
     * needs stubbing. See FINERACT-3350.
     */
    private SavingsAccount accountRefusingPayCharge() {
        final SavingsAccount savingsAccount = mock(SavingsAccount.class);
        final Office office = mock(Office.class);
        when(office.getHierarchy()).thenReturn(".");
        when(savingsAccount.office()).thenReturn(office);

        final SavingsAccountCharge savingsAccountCharge = mock(SavingsAccountCharge.class);
        when(savingsAccountCharge.savingsAccount()).thenReturn(savingsAccount);
        when(savingsAccountChargeRepository.findOneWithNotFoundDetection(2L, 1L)).thenReturn(savingsAccountCharge);
        return savingsAccount;
    }

    private JsonCommand payChargeCommand() {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.json()).thenReturn("{}");
        when(command.extractLocale()).thenReturn(java.util.Locale.ENGLISH);
        when(command.dateFormat()).thenReturn("dd MMMM yyyy");
        when(command.bigDecimalValueOfParameterNamed("amount")).thenReturn(BigDecimal.TEN);
        when(command.localDateValueOfParameterNamed("dueAsOfDate")).thenReturn(LocalDate.of(2024, 3, 15));
        return command;
    }

    @Test
    void undoWithdrawalFee_feeSavedBeforeTheWithdrawal_isFoundByRefNo() throws Exception {
        SavingsAccount savingsAccount = mock(SavingsAccount.class);
        when(savingsAccount.getId()).thenReturn(1L);
        SavingsAccountTransaction withdrawal = transaction(14L, "ref-1", savingsAccount, false);
        SavingsAccountTransaction fee = transaction(13L, "ref-1", savingsAccount, true);
        when(savingsAccountTransactionRepository.findByRefNo("ref-1")).thenReturn(List.of(fee, withdrawal));

        undoWithdrawalFee.invoke(service, savingsAccount, withdrawal);

        verify(savingsAccount).undoTransaction(13L);
        verify(savingsAccount, never()).undoTransaction(14L);
        verify(savingsAccountTransactionRepository, never()).findOneByIdAndSavingsAccountId(anyLong(), anyLong());
    }

    @Test
    void undoWithdrawalFee_ignoresFeesOfOtherAccountsAndReversedFees() throws Exception {
        SavingsAccount savingsAccount = mock(SavingsAccount.class);
        when(savingsAccount.getId()).thenReturn(1L);
        SavingsAccount otherAccount = mock(SavingsAccount.class);
        when(otherAccount.getId()).thenReturn(2L);
        SavingsAccountTransaction withdrawal = transaction(20L, "ref-2", savingsAccount, false);
        SavingsAccountTransaction otherAccountFee = transaction(21L, "ref-2", otherAccount, true);
        SavingsAccountTransaction reversedFee = transaction(19L, "ref-2", savingsAccount, false);
        when(savingsAccountTransactionRepository.findByRefNo("ref-2")).thenReturn(List.of(withdrawal, otherAccountFee, reversedFee));

        undoWithdrawalFee.invoke(service, savingsAccount, withdrawal);

        verify(savingsAccount, never()).undoTransaction(anyLong());
    }

    @Test
    void undoWithdrawalFee_withoutRefNo_usesTheNextTransaction() throws Exception {
        SavingsAccount savingsAccount = mock(SavingsAccount.class);
        when(savingsAccount.getId()).thenReturn(1L);
        SavingsAccountTransaction withdrawal = transaction(30L, null, savingsAccount, false);
        SavingsAccountTransaction fee = transaction(31L, null, savingsAccount, true);
        when(savingsAccountTransactionRepository.findOneByIdAndSavingsAccountId(31L, 1L)).thenReturn(fee);

        undoWithdrawalFee.invoke(service, savingsAccount, withdrawal);

        verify(savingsAccount).undoTransaction(31L);
        verify(savingsAccountTransactionRepository, never()).findByRefNo(any());
    }

    private static SavingsAccountTransaction transaction(Long id, String refNo, SavingsAccount savingsAccount,
            boolean withdrawalFeeAndNotReversed) {
        SavingsAccountTransaction transaction = mock(SavingsAccountTransaction.class);
        when(transaction.getId()).thenReturn(id);
        when(transaction.getRefNo()).thenReturn(refNo);
        when(transaction.getSavingsAccount()).thenReturn(savingsAccount);
        when(transaction.isWithdrawalFeeAndNotReversed()).thenReturn(withdrawalFeeAndNotReversed);
        return transaction;
    }

    @Test
    void selectAccountId_interestPosting_leavesTheAccountsToTheSharedRules() {
        final SavingsAccountTransactionData transaction = transactionOfType(SavingsAccountTransactionType.INTEREST_POSTING);

        service.selectAccountId(transaction, savingsAccountWithGlAccounts(true));
        service.selectAccountId(transaction, savingsAccountWithGlAccounts(false));

        verify(transaction, never()).setAccountDebit(any());
        verify(transaction, never()).setAccountCredit(any());
    }

    @Test
    void selectAccountId_cashBasedOverdraftInterestOnNegativeBalance_debitsOverdraftPortfolio() {
        final SavingsAccountTransactionData transaction = transactionOfType(SavingsAccountTransactionType.OVERDRAFT_INTEREST);
        when(transaction.getRunningBalance()).thenReturn(new BigDecimal("-100"));

        service.selectAccountId(transaction, savingsAccountWithGlAccounts(true));

        verify(transaction).setAccountDebit(OVERDRAFT_PORTFOLIO_GL_ACCOUNT_ID);
        verify(transaction).setAccountCredit(INCOME_FROM_INTEREST_GL_ACCOUNT_ID);
    }

    @Test
    void selectAccountId_cashBasedOverdraftInterestOnPositiveBalance_debitsSavingsControl() {
        final SavingsAccountTransactionData transaction = transactionOfType(SavingsAccountTransactionType.OVERDRAFT_INTEREST);
        when(transaction.getRunningBalance()).thenReturn(new BigDecimal("100"));

        service.selectAccountId(transaction, savingsAccountWithGlAccounts(true));

        verify(transaction).setAccountDebit(SAVINGS_CONTROL_GL_ACCOUNT_ID);
        verify(transaction).setAccountCredit(INCOME_FROM_INTEREST_GL_ACCOUNT_ID);
    }

    @Test
    void selectAccountId_accrualOverdraftInterest_creditsInterestReceivable() {
        final SavingsAccountTransactionData transaction = transactionOfType(SavingsAccountTransactionType.OVERDRAFT_INTEREST);
        when(transaction.getRunningBalance()).thenReturn(new BigDecimal("-100"));

        service.selectAccountId(transaction, savingsAccountWithGlAccounts(false));

        verify(transaction).setAccountDebit(OVERDRAFT_PORTFOLIO_GL_ACCOUNT_ID);
        verify(transaction).setAccountCredit(INTEREST_RECEIVABLE_GL_ACCOUNT_ID);
    }

    @ParameterizedTest(name = "backdatedTxnsAllowedTill={0}")
    @ValueSource(booleans = { false, true })
    void postInterestForJob_newPosting_getsGlAccountsWithAndWithoutPivotDateConfig(final boolean backdatedTxnsAllowedTill) {
        setupTenantContext(LocalDate.of(2025, 4, 1));
        final SavingsAccountData account = savingsAccountWithGlAccounts(false);
        final SavingsAccountTransactionData existingDeposit = transactionOfType(SavingsAccountTransactionType.DEPOSIT);
        when(existingDeposit.getId()).thenReturn(1L);
        // the job books overdraft interest from the accounts chosen here; an interest posting is booked from
        // SavingsInterestPostingLegs and gets none (selectAccountId_interestPosting_leavesTheAccountsToTheSharedRules)
        final SavingsAccountTransactionData newPosting = transactionOfType(SavingsAccountTransactionType.OVERDRAFT_INTEREST);
        when(newPosting.getId()).thenReturn(null);
        when(newPosting.getRunningBalance()).thenReturn(new BigDecimal("-100"));
        when(account.getNominalAnnualInterestRate()).thenReturn(new BigDecimal("5"));
        when(account.getSavingsAccountTransactionData()).thenReturn(List.of(existingDeposit, newPosting));
        when(configurationDomainService.retrieveFinancialYearBeginningMonth()).thenReturn(1);
        when(savingsAccountInterestPostingService.postInterest(any(), any(), anyBoolean(), anyBoolean(), any(), any(),
                Mockito.eq(backdatedTxnsAllowedTill), Mockito.same(account))).thenReturn(account);

        service.postInterest(account, false, null, backdatedTxnsAllowedTill);

        verify(newPosting).setAccountDebit(OVERDRAFT_PORTFOLIO_GL_ACCOUNT_ID);
        verify(newPosting).setAccountCredit(INTEREST_RECEIVABLE_GL_ACCOUNT_ID);
        verify(existingDeposit, never()).setAccountDebit(any());
        verify(existingDeposit, never()).setAccountCredit(any());
    }

    private static SavingsAccountTransactionData transactionOfType(final SavingsAccountTransactionType type) {
        final SavingsAccountTransactionData transaction = mock(SavingsAccountTransactionData.class);
        when(transaction.getTransactionType()).thenReturn(SavingsEnumerations.transactionType(type));
        return transaction;
    }

    private static SavingsAccountData savingsAccountWithGlAccounts(final boolean cashBasedAccounting) {
        final SavingsAccountData account = mock(SavingsAccountData.class);
        when(account.isCashBasedAccountingEnabledOnSavingsProduct()).thenReturn(cashBasedAccounting);
        when(account.getGlAccountIdForInterestOnSavings()).thenReturn(INTEREST_ON_SAVINGS_GL_ACCOUNT_ID);
        when(account.getGlAccountIdForSavingsControl()).thenReturn(SAVINGS_CONTROL_GL_ACCOUNT_ID);
        when(account.getGlAccountIdForInterestPayable()).thenReturn(INTEREST_PAYABLE_GL_ACCOUNT_ID);
        when(account.getGlAccountIdForIncomeFromInterest()).thenReturn(INCOME_FROM_INTEREST_GL_ACCOUNT_ID);
        when(account.getGlAccountIdForOverdraftPorfolio()).thenReturn(OVERDRAFT_PORTFOLIO_GL_ACCOUNT_ID);
        when(account.getGlAccountIdForInterestReceivable()).thenReturn(INTEREST_RECEIVABLE_GL_ACCOUNT_ID);
        return account;
    }

    @Test
    void applyChargeDueShouldCollectOneRecurringInstallmentAndReturnTheNextDueDate() {
        Long savingsAccountId = 1L;
        Long chargeId = 2L;
        LocalDate businessDate = LocalDate.of(2026, 9, 17);
        LocalDate firstDueDate = LocalDate.of(2026, 9, 1);
        LocalDate nextDueDate = LocalDate.of(2026, 9, 8);
        setupTenantContext(businessDate);

        SavingsAccount account = mock(SavingsAccount.class);
        SavingsAccountCharge charge = mock(SavingsAccountCharge.class);
        SavingsAccountTransaction transaction = mock(SavingsAccountTransaction.class);
        MonetaryCurrency currency = new MonetaryCurrency("USD", 2, 0);

        when(savingsAccountChargeRepository.findOneWithNotFoundDetection(chargeId, savingsAccountId)).thenReturn(charge);
        when(charge.savingsAccount()).thenReturn(account);
        when(charge.isNotFullyPaid()).thenReturn(true);
        when(charge.getDueDate()).thenReturn(firstDueDate, nextDueDate);
        when(charge.amoutOutstanding()).thenReturn(BigDecimal.valueOf(100));
        when(account.getId()).thenReturn(savingsAccountId);
        when(account.getCurrency()).thenReturn(currency);
        when(account.getOnHoldFunds()).thenReturn(BigDecimal.ZERO);
        when(account.findExistingTransactionIds()).thenReturn(Collections.emptySet());
        when(account.findExistingReversedTransactionIds()).thenReturn(Collections.emptySet());
        when(account.isBeforeLastPostingPeriod(any(LocalDate.class), anyBoolean())).thenReturn(false);
        when(account.payCharge(any(), any(), any(), any(), anyBoolean(), any())).thenReturn(transaction);
        when(account.deriveAccountingBridgeData(any(), any(), any(), anyBoolean(), anyBoolean())).thenReturn(Collections.emptyMap());
        when(savingsAccountTransactionRepository.findBySavingsAccountIdAndLessThanDateOfAndReversedIsFalse(anyLong(), any(), any()))
                .thenReturn(Collections.emptyList());
        when(configurationDomainService.isSavingsInterestPostingAtCurrentPeriodEnd()).thenReturn(false);
        when(configurationDomainService.retrieveFinancialYearBeginningMonth()).thenReturn(1);

        LocalDate result = service.applyChargeDue(chargeId, savingsAccountId);

        assertThat(result).isEqualTo(nextDueDate);
        verify(account, times(1)).payCharge(any(), any(), any(), any(), anyBoolean(), any());
        verify(savingAccountRepositoryWrapper).saveAndFlush(account);
    }

    @Test
    void updateSavingsAccountCharge_changedFields_areAppliedAndReportedWithTheirFormatAndLocale() {
        final SavingsAccountCharge charge = annualFeeCharge();

        final Map<String, Object> changes = service.updateSavingsAccountCharge(charge, chargeUpdateCommand("""
                {"dueDate": "15 April 2025", "dateFormat": "dd MMMM yyyy", "feeOnMonthDay": "15 April", "monthDayFormat": "dd MMMM",
                 "amount": 20, "locale": "en"}
                """));

        assertThat(changes).containsExactly(entry("dueDate", "15 April 2025"), entry("dateFormat", "dd MMMM yyyy"), entry("locale", "en"),
                entry("feeOnMonthDay", "15 April"), entry("amount", new BigDecimal("20")));
        assertThat(charge.getDueDate()).isEqualTo(LocalDate.of(2025, 4, 15));
        assertThat(charge.amount()).isEqualByComparingTo("20");
    }

    @Test
    void updateSavingsAccountCharge_amountOnly_reportsAmountAndLocale() {
        final SavingsAccountCharge charge = annualFeeCharge();

        final Map<String, Object> changes = service.updateSavingsAccountCharge(charge, chargeUpdateCommand("""
                {"amount": 20, "locale": "en"}
                """));

        assertThat(changes).containsExactly(entry("amount", new BigDecimal("20")), entry("locale", "en"));
    }

    @Test
    void updateSavingsAccountCharge_unchangedValues_reportNoChanges() {
        final SavingsAccountCharge charge = annualFeeCharge();

        final Map<String, Object> changes = service.updateSavingsAccountCharge(charge, chargeUpdateCommand("""
                {"feeOnMonthDay": "01 January", "monthDayFormat": "dd MMMM", "amount": 10, "locale": "en"}
                """));

        assertThat(changes).isEmpty();
        assertThat(charge.amount()).isEqualByComparingTo("10");
    }

    private static SavingsAccountCharge annualFeeCharge() {
        final Charge chargeDefinition = mock(Charge.class);
        when(chargeDefinition.getChargeTimeType()).thenReturn(ChargeTimeType.ANNUAL_FEE.getValue());
        when(chargeDefinition.getChargeCalculation()).thenReturn(ChargeCalculationType.FLAT.getValue());
        return SavingsAccountCharge.createNewWithoutSavingsAccount(chargeDefinition, new BigDecimal("10"), ChargeTimeType.ANNUAL_FEE,
                ChargeCalculationType.FLAT, null, true, MonthDay.of(1, 1), null);
    }

    private static JsonCommand chargeUpdateCommand(final String json) {
        final FromJsonHelper fromJsonHelper = new FromJsonHelper();
        return JsonCommand.from(json, fromJsonHelper.parse(json), fromJsonHelper, "savingsaccountcharge", 1L, null, null, null, null, 1L,
                null, null, null, null, null, null, null);
    }

    /**
     * Adjusting a withdrawal writes a new withdrawal, so a debit-blocked account must be refused before the original
     * transaction is undone. The status checks on that path read the status, and the block is a sub-status, so a
     * blocked account is still active and still passes them. See FINERACT-3388.
     */
    @Test
    void adjustSavingsTransaction_withdrawalOnADebitBlockedAccount_isRefusedBeforeAnythingIsUndone() {
        final SavingsAccount account = accountUnderAdjustment(false);
        doThrow(new SavingsAccountDebitsBlockedException(1L)).when(account).validateForDebitBlock();

        assertThatThrownBy(() -> service.adjustSavingsTransaction(1L, 2L, mock(JsonCommand.class)))
                .isInstanceOf(SavingsAccountDebitsBlockedException.class);

        verify(account, never()).undoTransaction(anyLong());
        verify(savingAccountRepositoryWrapper, never()).saveAndFlush(any());
    }

    /**
     * The credit side of the same gap: adjusting a deposit writes a new deposit, which a credit-blocked account must
     * not receive.
     */
    @Test
    void adjustSavingsTransaction_depositOnACreditBlockedAccount_isRefusedBeforeAnythingIsUndone() {
        final SavingsAccount account = accountUnderAdjustment(true);
        doThrow(new SavingsAccountCreditsBlockedException(1L)).when(account).validateForCreditBlock();

        assertThatThrownBy(() -> service.adjustSavingsTransaction(1L, 2L, mock(JsonCommand.class)))
                .isInstanceOf(SavingsAccountCreditsBlockedException.class);

        verify(account, never()).undoTransaction(anyLong());
        verify(savingAccountRepositoryWrapper, never()).saveAndFlush(any());
    }

    @Test
    void adjustSavingsTransaction_fullyBlockedAccount_isRefusedBeforeAnythingIsUndone() {
        final SavingsAccount account = accountUnderAdjustment(false);
        doThrow(new SavingsAccountBlockedException(1L)).when(account).validateForAccountBlock();

        assertThatThrownBy(() -> service.adjustSavingsTransaction(1L, 2L, mock(JsonCommand.class)))
                .isInstanceOf(SavingsAccountBlockedException.class);

        verify(account, never()).undoTransaction(anyLong());
        verify(savingAccountRepositoryWrapper, never()).saveAndFlush(any());
    }

    /**
     * Only the direction being written is checked, so a block on the other direction does not refuse the adjustment.
     * The call is allowed to fail further on — what is pinned here is which guards it consulted.
     */
    @Test
    void adjustSavingsTransaction_checksTheWithdrawalAgainstTheDebitBlockOnly() {
        final SavingsAccount account = accountUnderAdjustment(false);

        catchThrowable(() -> service.adjustSavingsTransaction(1L, 2L, mock(JsonCommand.class)));

        verify(account).validateForAccountBlock();
        verify(account).validateForDebitBlock();
        verify(account, never()).validateForCreditBlock();
    }

    @Test
    void adjustSavingsTransaction_checksTheDepositAgainstTheCreditBlockOnly() {
        final SavingsAccount account = accountUnderAdjustment(true);

        catchThrowable(() -> service.adjustSavingsTransaction(1L, 2L, mock(JsonCommand.class)));

        verify(account).validateForAccountBlock();
        verify(account).validateForCreditBlock();
        verify(account, never()).validateForDebitBlock();
    }

    /**
     * An active account whose transaction 2 is adjustable: everything adjustSavingsTransaction reads before it reaches
     * the blocked sub-status, and no more.
     */
    private SavingsAccount accountUnderAdjustment(final boolean deposit) {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2024, 2, 2))));

        final SavingsAccountTransaction transaction = mock(SavingsAccountTransaction.class);
        when(transaction.isDeposit()).thenReturn(deposit);
        when(transaction.isWithdrawal()).thenReturn(!deposit);
        when(savingsAccountTransactionRepository.findOneByIdAndSavingsAccountId(2L, 1L)).thenReturn(transaction);

        final SavingsAccount account = mock(SavingsAccount.class);
        when(account.isNotActive()).thenReturn(false);
        when(account.allowModify()).thenReturn(true);
        when(savingAccountAssembler.assembleFromInUserScope(1L, false)).thenReturn(account);
        return account;
    }
}
