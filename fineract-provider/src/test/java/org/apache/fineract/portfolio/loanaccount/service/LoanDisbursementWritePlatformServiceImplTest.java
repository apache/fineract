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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.account.data.PortfolioAccountData;
import org.apache.fineract.portfolio.account.domain.StandingInstructionRepository;
import org.apache.fineract.portfolio.account.domain.StandingInstructionStatus;
import org.apache.fineract.portfolio.account.service.AccountAssociationsReadPlatformService;
import org.apache.fineract.portfolio.account.service.AccountTransfersWritePlatformService;
import org.apache.fineract.portfolio.charge.domain.ChargePaymentMode;
import org.apache.fineract.portfolio.loanaccount.api.LoanApiConstants;
import org.apache.fineract.portfolio.loanaccount.data.ScheduleGeneratorDTO;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAccountDomainService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAccountService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanEvent;
import org.apache.fineract.portfolio.loanaccount.domain.LoanLifecycleStateMachine;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanSummary;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanDownPaymentTransactionValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanTransactionValidator;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementService.DownPaymentFeesPreparation;
import org.apache.fineract.portfolio.loanorigination.exception.LoanOriginatorNotActiveException;
import org.apache.fineract.portfolio.loanorigination.exception.LoanOriginatorNotFoundException;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProduct;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.apache.fineract.portfolio.loanproduct.exception.LinkedAccountRequiredException;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
public class LoanDisbursementWritePlatformServiceImplTest {

    @Mock
    private LoanAssembler loanAssembler;

    @Mock
    private LoanRepository loanRepository;

    @Mock
    private LoanTransactionRepository loanTransactionRepository;

    @Mock
    private ExternalIdFactory externalIdFactory;

    @Mock
    private LoanTransactionValidator loanTransactionValidator;

    @Mock
    private LoanDownPaymentTransactionValidator loanDownPaymentTransactionValidator;

    @Mock
    private LoanChargeValidator loanChargeValidator;

    @Mock
    private BusinessEventNotifierService businessEventNotifierService;

    @Mock
    private ReprocessLoanTransactionsService reprocessLoanTransactionsService;

    @Mock
    private LoanRepositoryWrapper loanRepositoryWrapper;

    @Mock
    private LoanJournalEntryPoster journalEntryPoster;

    @Mock
    private LoanBalanceService loanBalanceService;

    @Mock
    private AccountTransfersWritePlatformService accountTransfersWritePlatformService;

    @Mock
    private AccountAssociationsReadPlatformService accountAssociationsReadPlatformService;

    @Mock
    private LoanDisbursementService loanDisbursementService;

    @Mock
    private ConfigurationDomainService configurationDomainService;

    @Mock
    private LoanUtilService loanUtilService;

    @Mock
    private LoanAccountDomainService loanAccountDomainService;

    @Mock
    private LoanAccrualsProcessingService loanAccrualsProcessingService;

    @Mock
    private PaymentDetailWritePlatformService paymentDetailWritePlatformService;

    @Mock
    private LoanLifecycleStateMachine loanLifecycleStateMachine;

    @Mock
    private LoanScheduleService loanScheduleService;

    @Mock
    private LoanOriginatorLinkingService loanOriginatorLinkingService;

    @Mock
    private LoanChargeService loanChargeService;

    @Mock
    private LoanDownPaymentFeeEventNotifier loanDownPaymentFeeEventNotifier;

    @Mock
    private PlatformSecurityContext context;

    @Mock
    private LoanAccountService loanAccountService;

    @Mock
    private StandingInstructionRepository standingInstructionRepository;

    @InjectMocks
    private LoanDisbursementWritePlatformServiceImpl loanDisbursementWritePlatformService;

    private Loan loan;
    private JsonCommand command;
    private static final Long LOAN_ID = 1L;
    private static final Long LAST_DISBURSAL_TRANSACTION_ID = 1002L;
    private static final Long DOWN_PAYMENT_TRANSACTION_ID = 1003L;

    @BeforeEach
    public void setUp() {
        ThreadLocalContextUtil
                .setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, DateUtils.parseLocalDate("2025-05-20"))));
        ReflectionTestUtils.setField(loanDisbursementWritePlatformService, "loanWriteServiceHelper",
                new LoanWriteServiceHelper(context, loanRepositoryWrapper, null, null));
        ReflectionTestUtils.setField(loanDisbursementWritePlatformService, "loanCounterService",
                new LoanCounterServiceImpl(loanRepositoryWrapper));
        lenient().when(loanAccountService.saveAndFlushLoanAndInstallmentsWithDataIntegrityViolationChecks(any(Loan.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    public void undoLoanDisbursal_withStandingInstruction_shouldRejectBeforeChangingLoan() {
        Loan loan = mock(Loan.class);
        JsonCommand command = mock(JsonCommand.class);

        when(loanAssembler.assembleFromInUserScope(LOAN_ID)).thenReturn(loan);

        when(standingInstructionRepository.existsByLoanAccountAndStatuses(loan,
                List.of(StandingInstructionStatus.ACTIVE.getValue(), StandingInstructionStatus.DISABLED.getValue()))).thenReturn(true);

        GeneralPlatformDomainRuleException exception = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> loanDisbursementWritePlatformService.undoLoanDisbursal(LOAN_ID, command));

        assertEquals("error.msg.loan.undo.disbursal.standing.instruction.exists", exception.getGlobalisationMessageCode());

        verify(loan, never()).setActualDisbursementDate(any());

        verifyNoInteractions(businessEventNotifierService, loanAccountService, accountTransfersWritePlatformService);
    }

    @Test
    public void undoLoanDisbursal_withChargedOffLoan_shouldPreserveExistingValidation() {
        Loan loan = mock(Loan.class);
        when(loanAssembler.assembleFromInUserScope(LOAN_ID)).thenReturn(loan);
        when(loan.isChargedOff()).thenReturn(true);

        GeneralPlatformDomainRuleException exception = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> loanDisbursementWritePlatformService.undoLoanDisbursal(LOAN_ID, mock(JsonCommand.class)));

        assertEquals("error.msg.loan.is.charged.off", exception.getGlobalisationMessageCode());
        verifyNoInteractions(standingInstructionRepository, businessEventNotifierService);
    }

    @Nested
    class UndoLastDisbursement {

        @AfterEach
        void tearDown() {
            ThreadLocalContextUtil.reset();
        }

        @Test
        void undoLastLoanDisbursal_withSameDayTranches_shouldKeepFirstTrancheAndReverseLastTrancheTransfers() {
            final PreparedUndo prepared = prepareLastDisbursementUndo(true);

            final CommandProcessingResult result = loanDisbursementWritePlatformService.undoLastLoanDisbursal(LOAN_ID,
                    mock(JsonCommand.class));

            verify(prepared.firstDisbursal(), never()).reverse();
            final InOrder order = inOrder(loanAccountService, accountTransfersWritePlatformService);
            order.verify(loanAccountService).saveAndFlushLoanAndInstallmentsWithDataIntegrityViolationChecks(prepared.loan());
            order.verify(accountTransfersWritePlatformService)
                    .reverseTransfersWithLoanTransactions(List.of(LAST_DISBURSAL_TRANSACTION_ID, DOWN_PAYMENT_TRANSACTION_ID));
            assertEquals("true", result.getChanges().get("undolastdisbursal"));
        }

        @Test
        void undoLastLoanDisbursal_withInsufficientSavingsBalance_shouldPropagateFailureWithoutPostEvents() {
            final Loan loan = prepareLastDisbursementUndo(false).loan();
            final PlatformApiDataValidationException balanceFailure = new PlatformApiDataValidationException(
                    "validation.msg.savingsaccount.undotransaction.results.in.balance.going.negative",
                    "Undoing the deposit would make the savings balance negative.", "transactionId");
            doThrow(balanceFailure).when(accountTransfersWritePlatformService)
                    .reverseTransfersWithLoanTransactions(List.of(LAST_DISBURSAL_TRANSACTION_ID));

            final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                    () -> loanDisbursementWritePlatformService.undoLastLoanDisbursal(LOAN_ID, mock(JsonCommand.class)));

            assertSame(balanceFailure, exception);
            verify(loanAccountService).saveAndFlushLoanAndInstallmentsWithDataIntegrityViolationChecks(loan);
            verify(businessEventNotifierService, never()).notifyPostBusinessEvent(any());
        }

        private PreparedUndo prepareLastDisbursementUndo(final boolean includeDownPayment) {
            final Loan loan = mock(Loan.class);
            final LocalDate sameDisbursalDate = LocalDate.of(2025, 5, 20);
            final BigDecimal lastAmount = BigDecimal.valueOf(400);
            final LoanDisbursementDetails firstTranche = mock(LoanDisbursementDetails.class);
            final LoanDisbursementDetails lastTranche = mock(LoanDisbursementDetails.class);
            final LoanTransaction firstDisbursal = mock(LoanTransaction.class);
            final LoanTransaction lastDisbursal = mock(LoanTransaction.class);
            final List<LoanTransaction> allTransactions = new ArrayList<>(List.of(firstDisbursal, lastDisbursal));

            when(loanAssembler.assembleFromInUserScope(LOAN_ID)).thenReturn(loan);
            when(loan.isMultiDisburmentLoan()).thenReturn(true);
            when(firstTranche.actualDisbursementDate()).thenReturn(sameDisbursalDate);
            when(lastTranche.actualDisbursementDate()).thenReturn(sameDisbursalDate);
            when(loan.getDisbursementDetails()).thenReturn(List.of(firstTranche, lastTranche));
            when(loan.getDisbursementDetails(sameDisbursalDate, lastAmount)).thenReturn(lastTranche);
            when(firstDisbursal.getId()).thenReturn(1001L);
            when(firstDisbursal.getTransactionDate()).thenReturn(sameDisbursalDate);
            when(lastDisbursal.getId()).thenReturn(LAST_DISBURSAL_TRANSACTION_ID);
            when(lastDisbursal.getTransactionDate()).thenReturn(sameDisbursalDate);
            when(lastDisbursal.getAmount()).thenReturn(lastAmount);
            when(lastDisbursal.isAllowTypeTransactionAtTheTimeOfLastUndo()).thenReturn(true);
            if (includeDownPayment) {
                final LoanTransaction downPayment = mock(LoanTransaction.class);
                when(downPayment.getId()).thenReturn(DOWN_PAYMENT_TRANSACTION_ID);
                when(downPayment.getTransactionDate()).thenReturn(sameDisbursalDate);
                when(downPayment.isAllowTypeTransactionAtTheTimeOfLastUndo()).thenReturn(true);
                allTransactions.add(downPayment);
            }
            when(loan.retrieveListOfTransactionsByType(LoanTransactionType.DISBURSEMENT))
                    .thenReturn(new ArrayList<>(List.of(lastDisbursal, firstDisbursal)));
            when(loanTransactionRepository.findNonReversedMonetaryTransactionsByLoan(loan)).thenReturn(new ArrayList<>(allTransactions));
            when(loan.getLoanTransactions()).thenReturn(allTransactions);
            when(loan.getLoanTermVariations()).thenReturn(new ArrayList<>());
            return new PreparedUndo(loan, firstDisbursal);
        }

        private record PreparedUndo(Loan loan, LoanTransaction firstDisbursal) {
        }
    }

    private void setupMoneyHelper() {
        // Set up a test tenant context
        FineractPlatformTenant tenant = new FineractPlatformTenant(1L, "test", "Test Tenant", "Asia/Kolkata", null);
        ThreadLocalContextUtil.setTenant(tenant);

        // Initialize MoneyHelper with tenant configuration (HALF_EVEN = 6)
        MoneyHelper.initializeTenantRoundingMode("test", 6);
    }

    @Test
    @MockitoSettings(strictness = Strictness.LENIENT)
    public void disburseLoan_withAccountTransferDisbursementCharge_shouldRefreshLoanSummary() {
        setupMoneyHelper();

        final LocalDate disbursementDate = DateUtils.parseLocalDate("2025-05-20");
        final MonetaryCurrency currency = new MonetaryCurrency("KES", 2, null);

        // Setup loan product
        LoanProductRelatedDetail loanProductDetail = mock(LoanProductRelatedDetail.class);
        LoanProduct loanProduct = mock(LoanProduct.class);
        when(loanProduct.getLoanProductRelatedDetail()).thenReturn(loanProductDetail);
        when(loanProduct.isMultiDisburseLoan()).thenReturn(false);
        when(loanProduct.isDisallowExpectedDisbursements()).thenReturn(false);
        when(loanProduct.getId()).thenReturn(1L);
        when(loanProduct.isIncludeInBorrowerCycle()).thenReturn(false);

        // Setup disbursement charge with ACCOUNT_TRANSFER payment mode.
        // Charges with this mode are collected from the linked savings account via transferFunds().
        // After that loop, the LoanSummary must be refreshed — that's the bug fix under test.
        LoanCharge disbursementCharge = mock(LoanCharge.class);
        when(disbursementCharge.isDueAtDisbursement()).thenReturn(true);
        when(disbursementCharge.getChargePaymentMode()).thenReturn(ChargePaymentMode.ACCOUNT_TRANSFER);
        when(disbursementCharge.isChargePending()).thenReturn(true);
        when(disbursementCharge.amountOutstanding()).thenReturn(BigDecimal.valueOf(500));
        when(disbursementCharge.getId()).thenReturn(100L);
        when(disbursementCharge.isActive()).thenReturn(true);

        // Setup repayment schedule installment
        LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getDueDate()).thenReturn(disbursementDate.plusMonths(1));

        // Setup summary
        LoanSummary summary = mock(LoanSummary.class);
        when(summary.getTotalInterestCharged()).thenReturn(BigDecimal.ZERO);

        // Setup loan as mock for full control over method return values
        loan = mock(Loan.class);
        when(loan.getId()).thenReturn(LOAN_ID);
        when(loan.loanProduct()).thenReturn(loanProduct);
        when(loan.getLoanProduct()).thenReturn(loanProduct);
        when(loan.getLoanProductRelatedDetail()).thenReturn(loanProductDetail);
        when(loan.getLoanRepaymentScheduleDetail()).thenReturn(loanProductDetail);
        when(loan.getActiveCharges()).thenReturn(Set.of(disbursementCharge));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));
        when(loan.fetchRepaymentScheduleInstallment(1)).thenReturn(installment);
        when(loan.isGroupLoan()).thenReturn(false);
        when(loan.getClientId()).thenReturn(1L);
        when(loan.getStatus()).thenReturn(LoanStatus.APPROVED);
        when(loan.getLoanStatus()).thenReturn(LoanStatus.ACTIVE);
        when(loan.isMultiDisburmentLoan()).thenReturn(false);
        when(loan.isTopup()).thenReturn(false);
        when(loan.getPrincipal()).thenReturn(Money.of(currency, BigDecimal.valueOf(20000)));
        when(loan.getCurrency()).thenReturn(currency);
        when(loan.getSummary()).thenReturn(summary);
        when(loan.getNextPossibleRepaymentDateForRescheduling()).thenReturn(disbursementDate.plusMonths(1));
        when(loan.deriveSumTotalOfChargesDueAtDisbursement()).thenReturn(BigDecimal.valueOf(500));
        when(loan.shouldCreateStandingInstructionAtDisbursement()).thenReturn(false);
        when(loan.getIsFloatingInterestRate()).thenReturn(false);
        when(loan.getExternalId()).thenReturn(ExternalId.empty());

        // Setup command
        command = mock(JsonCommand.class);
        when(command.localDateValueOfParameterNamed("actualDisbursementDate")).thenReturn(disbursementDate);
        when(command.extractLocale()).thenReturn(Locale.ENGLISH);
        when(command.dateFormat()).thenReturn("dd MMMM yyyy");

        // Setup service mocks
        when(loanAssembler.assembleFromInUserScope(LOAN_ID)).thenReturn(loan);
        when(loanLifecycleStateMachine.dryTransition(any(), any())).thenReturn(LoanStatus.ACTIVE);
        when(loanDisbursementService.adjustDisburseAmount(any(), any(), any())).thenReturn(Money.of(currency, BigDecimal.valueOf(20000)));
        lenient().when(loanDisbursementService.prepareDownPaymentFeesForDisbursement(any(), any(), any(), anyBoolean(), any()))
                .thenReturn(new DownPaymentFeesPreparation(false, null));
        when(externalIdFactory.createFromCommand(any(), any())).thenReturn(ExternalId.empty());

        PortfolioAccountData linkedAccount = PortfolioAccountData.lookup(2L, "SA001");
        when(accountAssociationsReadPlatformService.retriveLoanLinkedAssociation(LOAN_ID)).thenReturn(linkedAccount);
        when(loanRepositoryWrapper.getClientOrJLGLoansDisbursedAfter(any(), anyLong())).thenReturn(List.of());
        when(loanRepositoryWrapper.saveAndFlush(any(Loan.class))).thenReturn(loan);

        // ACT
        loanDisbursementWritePlatformService.disburseLoan(LOAN_ID, command, true, false);

        // ASSERT: The private disburseLoan() calls updateLoanSummaryDerivedFields once.
        // Our fix adds a second call after the account-transfer charge loop.
        verify(loanBalanceService, times(2)).updateLoanSummaryDerivedFields(loan);
    }

    @Test
    @MockitoSettings(strictness = Strictness.LENIENT)
    public void disburseLoan_withAccountTransferDisbursementChargeButNoLinkedAccount_shouldThrowLinkedAccountRequired() {
        setupMoneyHelper();

        final LocalDate disbursementDate = DateUtils.parseLocalDate("2025-05-20");
        final MonetaryCurrency currency = new MonetaryCurrency("KES", 2, null);

        // Setup loan product
        LoanProductRelatedDetail loanProductDetail = mock(LoanProductRelatedDetail.class);
        LoanProduct loanProduct = mock(LoanProduct.class);
        when(loanProduct.getLoanProductRelatedDetail()).thenReturn(loanProductDetail);
        when(loanProduct.isMultiDisburseLoan()).thenReturn(false);
        when(loanProduct.isDisallowExpectedDisbursements()).thenReturn(false);
        when(loanProduct.getId()).thenReturn(1L);
        when(loanProduct.isIncludeInBorrowerCycle()).thenReturn(false);

        // A disbursement charge payable by ACCOUNT_TRANSFER — requires a linked savings account.
        LoanCharge disbursementCharge = mock(LoanCharge.class);
        when(disbursementCharge.isDueAtDisbursement()).thenReturn(true);
        when(disbursementCharge.getChargePaymentMode()).thenReturn(ChargePaymentMode.ACCOUNT_TRANSFER);
        when(disbursementCharge.isChargePending()).thenReturn(true);
        when(disbursementCharge.amountOutstanding()).thenReturn(BigDecimal.valueOf(500));
        when(disbursementCharge.getId()).thenReturn(100L);
        when(disbursementCharge.isActive()).thenReturn(true);

        // Setup repayment schedule installment
        LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getDueDate()).thenReturn(disbursementDate.plusMonths(1));

        // Setup summary
        LoanSummary summary = mock(LoanSummary.class);
        when(summary.getTotalInterestCharged()).thenReturn(BigDecimal.ZERO);

        // Setup loan as mock for full control over method return values
        loan = mock(Loan.class);
        when(loan.getId()).thenReturn(LOAN_ID);
        when(loan.loanProduct()).thenReturn(loanProduct);
        when(loan.getLoanProduct()).thenReturn(loanProduct);
        when(loan.getLoanProductRelatedDetail()).thenReturn(loanProductDetail);
        when(loan.getLoanRepaymentScheduleDetail()).thenReturn(loanProductDetail);
        when(loan.getActiveCharges()).thenReturn(Set.of(disbursementCharge));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));
        when(loan.fetchRepaymentScheduleInstallment(1)).thenReturn(installment);
        when(loan.isGroupLoan()).thenReturn(false);
        when(loan.getClientId()).thenReturn(1L);
        when(loan.getStatus()).thenReturn(LoanStatus.APPROVED);
        when(loan.getLoanStatus()).thenReturn(LoanStatus.ACTIVE);
        when(loan.isMultiDisburmentLoan()).thenReturn(false);
        when(loan.isTopup()).thenReturn(false);
        when(loan.getPrincipal()).thenReturn(Money.of(currency, BigDecimal.valueOf(20000)));
        when(loan.getCurrency()).thenReturn(currency);
        when(loan.getSummary()).thenReturn(summary);
        when(loan.getNextPossibleRepaymentDateForRescheduling()).thenReturn(disbursementDate.plusMonths(1));
        when(loan.deriveSumTotalOfChargesDueAtDisbursement()).thenReturn(BigDecimal.valueOf(500));
        when(loan.shouldCreateStandingInstructionAtDisbursement()).thenReturn(false);
        when(loan.getIsFloatingInterestRate()).thenReturn(false);
        when(loan.getExternalId()).thenReturn(ExternalId.empty());

        // Setup command
        command = mock(JsonCommand.class);
        when(command.localDateValueOfParameterNamed("actualDisbursementDate")).thenReturn(disbursementDate);
        when(command.extractLocale()).thenReturn(Locale.ENGLISH);
        when(command.dateFormat()).thenReturn("dd MMMM yyyy");

        // Setup service mocks
        when(loanAssembler.assembleFromInUserScope(LOAN_ID)).thenReturn(loan);
        when(loanLifecycleStateMachine.dryTransition(any(), any())).thenReturn(LoanStatus.ACTIVE);
        when(loanDisbursementService.adjustDisburseAmount(any(), any(), any())).thenReturn(Money.of(currency, BigDecimal.valueOf(20000)));
        lenient().when(loanDisbursementService.prepareDownPaymentFeesForDisbursement(any(), any(), any(), anyBoolean(), any()))
                .thenReturn(new DownPaymentFeesPreparation(false, null));
        when(externalIdFactory.createFromCommand(any(), any())).thenReturn(ExternalId.empty());

        // The loan has NO linked savings account — this is the bug scenario that used to NPE.
        when(accountAssociationsReadPlatformService.retriveLoanLinkedAssociation(LOAN_ID)).thenReturn(null);
        when(loanRepositoryWrapper.getClientOrJLGLoansDisbursedAfter(any(), anyLong())).thenReturn(List.of());
        when(loanRepositoryWrapper.saveAndFlush(any(Loan.class))).thenReturn(loan);

        // ACT + ASSERT: a clean domain-rule exception instead of a NullPointerException.
        assertThrows(LinkedAccountRequiredException.class,
                () -> loanDisbursementWritePlatformService.disburseLoan(LOAN_ID, command, true, false));

        // No funds transfer is attempted when the linked account is missing.
        verify(accountTransfersWritePlatformService, times(0)).transferFunds(any());
    }

    @Test
    @MockitoSettings(strictness = Strictness.LENIENT)
    public void disburseLoan_withoutAccountTransferDisbursementCharge_shouldNotRefreshLoanSummaryExtraTime() {
        setupMoneyHelper();

        final LocalDate disbursementDate = DateUtils.parseLocalDate("2025-05-20");
        final MonetaryCurrency currency = new MonetaryCurrency("KES", 2, null);

        // Setup loan product
        LoanProductRelatedDetail loanProductDetail = mock(LoanProductRelatedDetail.class);
        LoanProduct loanProduct = mock(LoanProduct.class);
        when(loanProduct.getLoanProductRelatedDetail()).thenReturn(loanProductDetail);
        when(loanProduct.isMultiDisburseLoan()).thenReturn(false);
        when(loanProduct.isDisallowExpectedDisbursements()).thenReturn(false);
        when(loanProduct.getId()).thenReturn(1L);
        when(loanProduct.isIncludeInBorrowerCycle()).thenReturn(false);

        // A regular (non-ACCOUNT_TRANSFER) disbursement charge — should NOT trigger the extra summary refresh.
        LoanCharge disbursementCharge = mock(LoanCharge.class);
        when(disbursementCharge.isDueAtDisbursement()).thenReturn(true);
        when(disbursementCharge.getChargePaymentMode()).thenReturn(ChargePaymentMode.REGULAR);
        when(disbursementCharge.isChargePending()).thenReturn(true);
        when(disbursementCharge.isActive()).thenReturn(true);

        // Setup repayment schedule installment
        LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getDueDate()).thenReturn(disbursementDate.plusMonths(1));

        // Setup summary
        LoanSummary summary = mock(LoanSummary.class);
        when(summary.getTotalInterestCharged()).thenReturn(BigDecimal.ZERO);

        // Setup loan
        loan = mock(Loan.class);
        when(loan.getId()).thenReturn(LOAN_ID);
        when(loan.loanProduct()).thenReturn(loanProduct);
        when(loan.getLoanProduct()).thenReturn(loanProduct);
        when(loan.getLoanProductRelatedDetail()).thenReturn(loanProductDetail);
        when(loan.getLoanRepaymentScheduleDetail()).thenReturn(loanProductDetail);
        when(loan.getActiveCharges()).thenReturn(Set.of(disbursementCharge));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));
        when(loan.fetchRepaymentScheduleInstallment(1)).thenReturn(installment);
        when(loan.isGroupLoan()).thenReturn(false);
        when(loan.getClientId()).thenReturn(1L);
        when(loan.getStatus()).thenReturn(LoanStatus.APPROVED);
        when(loan.getLoanStatus()).thenReturn(LoanStatus.ACTIVE);
        when(loan.isMultiDisburmentLoan()).thenReturn(false);
        when(loan.isTopup()).thenReturn(false);
        when(loan.getPrincipal()).thenReturn(Money.of(currency, BigDecimal.valueOf(20000)));
        when(loan.getCurrency()).thenReturn(currency);
        when(loan.getSummary()).thenReturn(summary);
        when(loan.getNextPossibleRepaymentDateForRescheduling()).thenReturn(disbursementDate.plusMonths(1));
        when(loan.deriveSumTotalOfChargesDueAtDisbursement()).thenReturn(BigDecimal.ZERO);
        when(loan.shouldCreateStandingInstructionAtDisbursement()).thenReturn(false);
        when(loan.getIsFloatingInterestRate()).thenReturn(false);
        when(loan.getExternalId()).thenReturn(ExternalId.empty());

        // Setup command
        command = mock(JsonCommand.class);
        when(command.localDateValueOfParameterNamed("actualDisbursementDate")).thenReturn(disbursementDate);
        when(command.extractLocale()).thenReturn(Locale.ENGLISH);
        when(command.dateFormat()).thenReturn("dd MMMM yyyy");

        // Setup service mocks
        when(loanAssembler.assembleFromInUserScope(LOAN_ID)).thenReturn(loan);
        when(loanLifecycleStateMachine.dryTransition(any(), any())).thenReturn(LoanStatus.ACTIVE);
        when(loanDisbursementService.adjustDisburseAmount(any(), any(), any())).thenReturn(Money.of(currency, BigDecimal.valueOf(20000)));
        lenient().when(loanDisbursementService.prepareDownPaymentFeesForDisbursement(any(), any(), any(), anyBoolean(), any()))
                .thenReturn(new DownPaymentFeesPreparation(false, null));
        when(externalIdFactory.createFromCommand(any(), any())).thenReturn(ExternalId.empty());
        PortfolioAccountData linkedAccount = PortfolioAccountData.lookup(2L, "SA001");
        when(accountAssociationsReadPlatformService.retriveLoanLinkedAssociation(LOAN_ID)).thenReturn(linkedAccount);
        when(loanRepositoryWrapper.getClientOrJLGLoansDisbursedAfter(any(), anyLong())).thenReturn(List.of());
        when(loanRepositoryWrapper.saveAndFlush(any(Loan.class))).thenReturn(loan);

        // ACT
        loanDisbursementWritePlatformService.disburseLoan(LOAN_ID, command, true, false);

        // ASSERT: With no ACCOUNT_TRANSFER disbursement charges, disBuLoanCharges is empty and
        // the fix block is skipped. updateLoanSummaryDerivedFields is called exactly once
        // (the standard call inside the private disburseLoan helper).
        verify(loanBalanceService, times(1)).updateLoanSummaryDerivedFields(loan);
    }

    @Test
    @MockitoSettings(strictness = Strictness.LENIENT)
    public void disburseLoan_withOmittedOriginators_shouldNotProcessOriginators() {
        final DisbursementFixture fixture = setupHappyPathDisbursement(null, null);

        final CommandProcessingResult result = loanDisbursementWritePlatformService.disburseLoan(LOAN_ID, fixture.command, false);

        assertEquals(LOAN_ID, result.getLoanId());
        verify(fixture.command, never()).arrayOfParameterNamed(LoanApiConstants.ORIGINATORS_PARAM);
        verify(loanOriginatorLinkingService, never()).processOriginatorsForLoanDisbursement(anyLong(), any());
    }

    @Test
    @MockitoSettings(strictness = Strictness.LENIENT)
    public void disburseLoan_withNullOriginators_shouldNotProcessOriginators() {
        final DisbursementFixture fixture = setupHappyPathDisbursement(JsonNull.INSTANCE, null);

        final CommandProcessingResult result = loanDisbursementWritePlatformService.disburseLoan(LOAN_ID, fixture.command, false);

        assertEquals(LOAN_ID, result.getLoanId());
        verify(fixture.command, never()).arrayOfParameterNamed(LoanApiConstants.ORIGINATORS_PARAM);
        verify(loanOriginatorLinkingService, never()).processOriginatorsForLoanDisbursement(anyLong(), any());
    }

    @Test
    @MockitoSettings(strictness = Strictness.LENIENT)
    public void disburseLoan_withEmptyOriginators_shouldProcessOriginators() {
        final JsonArray originators = new JsonArray();
        final DisbursementFixture fixture = setupHappyPathDisbursement(originators, originators);

        final CommandProcessingResult result = loanDisbursementWritePlatformService.disburseLoan(LOAN_ID, fixture.command, false);

        assertEquals(LOAN_ID, result.getLoanId());
        verify(loanOriginatorLinkingService).processOriginatorsForLoanDisbursement(eq(LOAN_ID), eq(originators));
    }

    @Test
    @MockitoSettings(strictness = Strictness.LENIENT)
    public void disburseLoan_withOriginatorsOnHappyPath_shouldReturnResultAndProcessOriginators() {
        final JsonArray originators = new JsonArray();
        final JsonObject originator = new JsonObject();
        originator.addProperty("externalId", "ORIGINATOR-A");
        originators.add(originator);
        final DisbursementFixture fixture = setupHappyPathDisbursement(originators, originators);

        final CommandProcessingResult result = loanDisbursementWritePlatformService.disburseLoan(LOAN_ID, fixture.command, false);

        verify(loanOriginatorLinkingService).processOriginatorsForLoanDisbursement(eq(LOAN_ID), eq(originators));
        assertEquals(LOAN_ID, result.getLoanId());
        assertEquals(2L, result.getClientId());
        verify(loanTransactionRepository).saveAndFlush(any(LoanTransaction.class));
        assertEquals(LoanTransactionType.DISBURSEMENT, fixture.loanTransactions.getFirst().getTypeOf());
    }

    @Test
    @MockitoSettings(strictness = Strictness.LENIENT)
    public void disburseLoan_whenOriginatorProcessingThrowsNotFound_shouldPropagateException() {
        final JsonArray originators = new JsonArray();
        final JsonObject originator = new JsonObject();
        originator.addProperty("id", 999L);
        originators.add(originator);
        final DisbursementFixture fixture = setupDisbursementThroughOriginatorProcessing(originators, originators);
        doThrow(new LoanOriginatorNotFoundException(999L)).when(loanOriginatorLinkingService)
                .processOriginatorsForLoanDisbursement(eq(LOAN_ID), eq(originators));

        assertThrows(LoanOriginatorNotFoundException.class,
                () -> loanDisbursementWritePlatformService.disburseLoan(LOAN_ID, fixture.command, false));

        verify(loanOriginatorLinkingService).processOriginatorsForLoanDisbursement(eq(LOAN_ID), eq(originators));
    }

    @Test
    @MockitoSettings(strictness = Strictness.LENIENT)
    public void disburseLoan_whenOriginatorProcessingThrowsNotActive_shouldPropagateException() {
        final JsonArray originators = new JsonArray();
        final JsonObject originator = new JsonObject();
        originator.addProperty("id", 5L);
        originators.add(originator);
        final DisbursementFixture fixture = setupDisbursementThroughOriginatorProcessing(originators, originators);
        doThrow(new LoanOriginatorNotActiveException(5L, "INACTIVE")).when(loanOriginatorLinkingService)
                .processOriginatorsForLoanDisbursement(eq(LOAN_ID), eq(originators));

        assertThrows(LoanOriginatorNotActiveException.class,
                () -> loanDisbursementWritePlatformService.disburseLoan(LOAN_ID, fixture.command, false));

        verify(loanOriginatorLinkingService).processOriginatorsForLoanDisbursement(eq(LOAN_ID), eq(originators));
    }

    @Test
    @MockitoSettings(strictness = Strictness.LENIENT)
    public void disburseLoan_withOriginators_shouldLinkOriginatorsBeforeAnyLoanTransactionIsCreated() {
        final JsonArray originators = new JsonArray();
        final JsonObject originator = new JsonObject();
        originator.addProperty("externalId", "ORIGINATOR-A");
        originators.add(originator);
        final DisbursementFixture fixture = setupHappyPathDisbursement(originators, originators);

        loanDisbursementWritePlatformService.disburseLoan(LOAN_ID, fixture.command, false);

        // Every transaction (and event) created during disbursement must already see the originator link.
        final InOrder inOrder = inOrder(loanOriginatorLinkingService, loanDisbursementService, loanTransactionRepository,
                journalEntryPoster);
        inOrder.verify(loanOriginatorLinkingService).processOriginatorsForLoanDisbursement(eq(LOAN_ID), eq(originators));
        inOrder.verify(loanDisbursementService).adjustDisburseAmount(any(), any(), any());
        inOrder.verify(loanTransactionRepository).saveAndFlush(any(LoanTransaction.class));
        inOrder.verify(journalEntryPoster).postJournalEntriesForLoanTransaction(any(LoanTransaction.class), eq(false), eq(false));
    }

    @Test
    @MockitoSettings(strictness = Strictness.LENIENT)
    public void disburseLoan_whenOriginatorProcessingFails_shouldNotCreateAnyLoanTransaction() {
        final JsonArray originators = new JsonArray();
        final JsonObject originator = new JsonObject();
        originator.addProperty("id", 999L);
        originators.add(originator);
        final DisbursementFixture fixture = setupHappyPathDisbursement(originators, originators);
        doThrow(new LoanOriginatorNotFoundException(999L)).when(loanOriginatorLinkingService)
                .processOriginatorsForLoanDisbursement(eq(LOAN_ID), eq(originators));

        assertThrows(LoanOriginatorNotFoundException.class,
                () -> loanDisbursementWritePlatformService.disburseLoan(LOAN_ID, fixture.command, false));

        verify(loanTransactionRepository, never()).saveAndFlush(any(LoanTransaction.class));
        verify(journalEntryPoster, never()).postJournalEntriesForLoanTransaction(any(LoanTransaction.class), anyBoolean(), anyBoolean());
    }

    private DisbursementFixture setupHappyPathDisbursement(final JsonElement originatorsElement, final JsonArray extractedOriginators) {
        final DisbursementFixture fixture = setupDisbursementThroughOriginatorProcessing(originatorsElement, extractedOriginators);
        stubPostOriginatorDisbursementSteps(fixture);
        return fixture;
    }

    private DisbursementFixture setupDisbursementThroughOriginatorProcessing(final JsonElement originatorsElement,
            final JsonArray extractedOriginators) {
        setupMoneyHelper();
        final LocalDate actualDisbursementDate = DateUtils.parseLocalDate("2025-05-20");
        final MonetaryCurrency currency = new MonetaryCurrency("USD", 2, 0);
        final Money principal = Money.of(currency, BigDecimal.valueOf(100));
        final DisbursementFixture fixture = new DisbursementFixture();
        final ScheduleGeneratorDTO scheduleGeneratorDTO = mock(ScheduleGeneratorDTO.class);
        final LoanProduct loanProduct = mock(LoanProduct.class);
        final LoanProductRelatedDetail loanProductRelatedDetail = mock(LoanProductRelatedDetail.class);
        final LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        final Office office = mock(Office.class);
        final Loan loan = mock(Loan.class);
        fixture.command = mock(JsonCommand.class);
        fixture.loan = loan;

        when(loanAssembler.assembleFromInUserScope(LOAN_ID)).thenReturn(loan);
        when(loan.loanProduct()).thenReturn(loanProduct);
        when(loan.getLoanProduct()).thenReturn(loanProduct);
        when(loan.getLoanProductRelatedDetail()).thenReturn(loanProductRelatedDetail);
        when(loan.getLoanRepaymentScheduleDetail()).thenReturn(loanProductRelatedDetail);
        when(loanProductRelatedDetail.getLoanScheduleType()).thenReturn(null);
        when(loanProductRelatedDetail.isEnableDownPayment()).thenReturn(false);
        when(loanProduct.isDisallowExpectedDisbursements()).thenReturn(false);
        when(loanProduct.isMultiDisburseLoan()).thenReturn(false);
        when(loanProduct.isIncludeInBorrowerCycle()).thenReturn(false);
        when(loanProduct.getId()).thenReturn(1L);
        when(loan.getCurrency()).thenReturn(currency);
        when(loan.getStatus()).thenReturn(LoanStatus.APPROVED);
        when(loan.getLoanStatus()).thenReturn(LoanStatus.ACTIVE);
        when(loanLifecycleStateMachine.dryTransition(LoanEvent.LOAN_DISBURSED, loan)).thenReturn(LoanStatus.ACTIVE);
        when(loanUtilService.buildScheduleGeneratorDTO(loan, null)).thenReturn(scheduleGeneratorDTO);
        when(configurationDomainService.isPaymentTypeApplicableForDisbursementCharge()).thenReturn(false);
        when(loan.getPrincipal()).thenReturn(principal);
        when(loanDisbursementService.adjustDisburseAmount(loan, fixture.command, actualDisbursementDate)).thenReturn(principal);
        lenient().when(loanDisbursementService.prepareDownPaymentFeesForDisbursement(any(), any(), any(), anyBoolean(), any()))
                .thenReturn(new DownPaymentFeesPreparation(false, null));
        when(externalIdFactory.createFromCommand(fixture.command, LoanApiConstants.externalIdParameterName)).thenReturn(ExternalId.empty());
        when(loan.getTotalOverpaidAsMoney()).thenReturn(Money.zero(currency));
        when(loan.getOffice()).thenReturn(office);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));
        when(loan.fetchRepaymentScheduleInstallment(1)).thenReturn(installment);
        when(installment.getDueDate()).thenReturn(actualDisbursementDate.plusMonths(1));
        when(loan.getSummary()).thenReturn(LoanSummary.create(BigDecimal.ZERO));
        when(loan.getClientId()).thenReturn(2L);
        when(loan.isGroupLoan()).thenReturn(false);
        when(loan.isMultiDisburmentLoan()).thenReturn(false);
        when(loan.isTopup()).thenReturn(false);
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(false);
        when(loan.isAutoRepaymentForDownPaymentEnabled()).thenReturn(false);
        when(loan.isDisbursementMissed()).thenReturn(false);
        when(loan.isCumulativeSchedule()).thenReturn(false);
        when(loan.isProgressiveSchedule()).thenReturn(false);
        when(loan.shouldCreateStandingInstructionAtDisbursement()).thenReturn(false);
        when(loan.deriveSumTotalOfChargesDueAtDisbursement()).thenReturn(BigDecimal.ZERO);
        when(loan.getActiveCharges()).thenReturn(Set.of());
        when(loan.getTermsCount()).thenReturn(0L);
        when(loan.getNextPossibleRepaymentDateForRescheduling()).thenReturn(actualDisbursementDate.plusMonths(1));
        when(loan.getExternalId()).thenReturn(ExternalId.empty());
        when(loan.getId()).thenReturn(LOAN_ID);
        when(loanRepositoryWrapper.getClientOrJLGLoansDisbursedAfter(any(), anyLong())).thenReturn(List.of());
        when(loanRepositoryWrapper.saveAndFlush(loan)).thenReturn(loan);
        when(fixture.command.commandId()).thenReturn(4L);
        when(fixture.command.localDateValueOfParameterNamed(anyString()))
                .thenAnswer(invocation -> "actualDisbursementDate".equals(invocation.getArgument(0)) ? actualDisbursementDate : null);
        when(fixture.command.bigDecimalValueOfParameterNamed(anyString())).thenReturn(null);
        when(fixture.command.extractLocale()).thenReturn(Locale.US);
        when(fixture.command.locale()).thenReturn("en");
        when(fixture.command.dateFormat()).thenReturn("MM/dd/yyyy");
        when(fixture.command.stringValueOfParameterNamed(anyString()))
                .thenAnswer(invocation -> "actualDisbursementDate".equals(invocation.getArgument(0)) ? "05/20/2025" : null);
        when(fixture.command.parameterExists("postDatedChecks")).thenReturn(false);
        when(fixture.command.hasNonNullParameter(LoanApiConstants.ORIGINATORS_PARAM))
                .thenReturn(originatorsElement != null && !originatorsElement.isJsonNull());
        if (extractedOriginators != null) {
            when(fixture.command.arrayOfParameterNamed(LoanApiConstants.ORIGINATORS_PARAM)).thenReturn(extractedOriginators);
        }
        doAnswer(invocation -> {
            final LoanTransaction loanTransaction = invocation.getArgument(0);
            fixture.loanTransactions.add(loanTransaction);
            return loanTransaction;
        }).when(loanTransactionRepository).saveAndFlush(any(LoanTransaction.class));

        return fixture;
    }

    private void stubPostOriginatorDisbursementSteps(final DisbursementFixture fixture) {
        final Loan loan = fixture.loan;
        when(loan.getLoanTransactions()).thenReturn(fixture.loanTransactions);
        when(loanRepositoryWrapper.saveAndFlush(loan)).thenReturn(loan);
        when(loan.getId()).thenReturn(LOAN_ID);
        when(loan.getOfficeId()).thenReturn(3L);
        when(loan.getGroupId()).thenReturn(null);
    }

    private static final class DisbursementFixture {

        private JsonCommand command;
        private Loan loan;
        private final List<LoanTransaction> loanTransactions = new ArrayList<>();
    }
}
