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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.accounting.journalentry.service.JournalEntryWritePlatformService;
import org.apache.fineract.cob.service.AccountLockService;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.ErrorHandler;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksWritePlatformService;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.holiday.domain.HolidayRepositoryWrapper;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.teller.data.CashierTransactionDataValidator;
import org.apache.fineract.organisation.workingdays.domain.WorkingDaysRepositoryWrapper;
import org.apache.fineract.portfolio.account.domain.AccountAssociationsRepository;
import org.apache.fineract.portfolio.account.domain.AccountTransferDetailRepository;
import org.apache.fineract.portfolio.account.domain.AccountTransferRepository;
import org.apache.fineract.portfolio.account.service.AccountAssociationsReadPlatformService;
import org.apache.fineract.portfolio.account.service.AccountTransfersReadPlatformService;
import org.apache.fineract.portfolio.account.service.AccountTransfersWritePlatformService;
import org.apache.fineract.portfolio.calendar.domain.CalendarInstanceRepository;
import org.apache.fineract.portfolio.calendar.domain.CalendarRepository;
import org.apache.fineract.portfolio.loanaccount.contract.LoanNoteWriteService;
import org.apache.fineract.portfolio.loanaccount.data.ScheduleGeneratorDTO;
import org.apache.fineract.portfolio.loanaccount.domain.GLIMAccountInfoRepository;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAccountDomainService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargePaidBy;
import org.apache.fineract.portfolio.loanaccount.domain.LoanLifecycleStateMachine;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallmentRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleTransactionProcessorFactory;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanaccount.exception.LoanChargeAdjustmentException;
import org.apache.fineract.portfolio.loanaccount.guarantor.service.GuarantorDomainService;
import org.apache.fineract.portfolio.loanaccount.loanschedule.service.LoanScheduleHistoryWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanApplicationValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanTransactionValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanUpdateCommandFromApiJsonDeserializer;
import org.apache.fineract.portfolio.loanaccount.service.adjustment.LoanAdjustmentParameter;
import org.apache.fineract.portfolio.loanaccount.service.adjustment.LoanAdjustmentServiceImpl;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.repaymentwithpostdatedchecks.domain.PostDatedChecksRepository;
import org.apache.fineract.portfolio.repaymentwithpostdatedchecks.service.RepaymentWithPostDatedChecksAssembler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanAdjustmentServiceImplTest {

    @InjectMocks
    private LoanAdjustmentServiceImpl underTest;

    @Mock
    private LoanRepaymentScheduleTransactionProcessorFactory transactionProcessorFactory;
    @Mock
    private PlatformSecurityContext context;
    @Mock
    private LoanTransactionValidator loanTransactionValidator;
    @Mock
    private LoanUpdateCommandFromApiJsonDeserializer loanUpdateCommandFromApiJsonDeserializer;
    @Mock
    private LoanRepositoryWrapper loanRepositoryWrapper;
    @Mock
    private LoanAccountDomainService loanAccountDomainService;
    @Mock
    private LoanNoteWriteService loanNoteWriteService;
    @Mock
    private LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService;
    @Mock
    private LoanDeferredChargeAmortizationProcessingService loanDeferredChargeAmortizationProcessingService;
    @Mock
    private LoanTransactionRepository loanTransactionRepository;
    @Mock
    private LoanTransactionRelationRepository loanTransactionRelationRepository;
    @Mock
    private LoanAssembler loanAssembler;
    @Mock
    private JournalEntryWritePlatformService journalEntryWritePlatformService;
    @Mock
    private CalendarInstanceRepository calendarInstanceRepository;
    @Mock
    private PaymentDetailWritePlatformService paymentDetailWritePlatformService;
    @Mock
    private HolidayRepositoryWrapper holidayRepository;
    @Mock
    private ConfigurationDomainService configurationDomainService;
    @Mock
    private WorkingDaysRepositoryWrapper workingDaysRepository;
    @Mock
    private AccountTransfersWritePlatformService accountTransfersWritePlatformService;
    @Mock
    private AccountTransfersReadPlatformService accountTransfersReadPlatformService;
    @Mock
    private AccountAssociationsReadPlatformService accountAssociationsReadPlatformService;
    @Mock
    private LoanReadPlatformService loanReadPlatformService;
    @Mock
    private FromJsonHelper fromApiJsonHelper;
    @Mock
    private CalendarRepository calendarRepository;
    @Mock
    private LoanScheduleHistoryWritePlatformService loanScheduleHistoryWritePlatformService;
    @Mock
    private LoanApplicationValidator loanApplicationCommandFromApiJsonHelper;
    @Mock
    private AccountAssociationsRepository accountAssociationRepository;
    @Mock
    private AccountTransferDetailRepository accountTransferDetailRepository;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private GuarantorDomainService guarantorDomainService;
    @Mock
    private LoanUtilService loanUtilService;
    @Mock
    private EntityDatatableChecksWritePlatformService entityDatatableChecksWritePlatformService;
    @Mock
    private LoanRepaymentScheduleTransactionProcessorFactory transactionProcessingStrategy;
    @Mock
    private CodeValueRepositoryWrapper codeValueRepository;
    @Mock
    private CashierTransactionDataValidator cashierTransactionDataValidator;
    @Mock
    private GLIMAccountInfoRepository glimRepository;
    @Mock
    private LoanRepository loanRepository;
    @Mock
    private RepaymentWithPostDatedChecksAssembler repaymentWithPostDatedChecksAssembler;
    @Mock
    private PostDatedChecksRepository postDatedChecksRepository;
    @Mock
    private LoanRepaymentScheduleInstallmentRepository loanRepaymentScheduleInstallmentRepository;
    @Mock
    private LoanLifecycleStateMachine loanLifecycleStateMachine;
    @Mock
    private AccountLockService loanAccountLockService;
    @Mock
    private ExternalIdFactory externalIdFactory;
    @Mock
    private ReplayedTransactionBusinessEventService replayedTransactionBusinessEventService;
    @Mock
    private LoanAccrualTransactionBusinessEventService loanAccrualTransactionBusinessEventService;
    @Mock
    private ErrorHandler errorHandler;
    @Mock
    private LoanDownPaymentHandlerService loanDownPaymentHandlerService;
    @Mock
    private AccountTransferRepository accountTransferRepository;
    @Mock
    private LoanTransactionAssembler loanTransactionAssembler;
    @Mock
    private LoanAccrualsProcessingService loanAccrualsProcessingService;
    @Mock
    private LoanChargeValidator loanChargeValidator;
    @Mock
    private LoanJournalEntryPoster journalEntryPoster;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "test", "Test", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 1, 2))));
        MoneyHelper.initializeTenantRoundingMode("test", RoundingMode.HALF_EVEN.ordinal());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCache();
    }

    @Test
    void givenMerchantIssuedRefundTransactionWithRelatedTransactions_whenAdjustExistingTransaction_thenRelatedTransactionsAreReversedAndEventsTriggered() {
        // Arrange
        Loan loan = mock(Loan.class);
        LoanTransaction transactionForAdjustment = mock(LoanTransaction.class);
        LoanTransaction newTransactionDetail = mock(LoanTransaction.class);
        ScheduleGeneratorDTO scheduleGeneratorDTO = mock(ScheduleGeneratorDTO.class);
        ExternalId reversalExternalId = ExternalId.generate();

        // Mock transaction type
        when(transactionForAdjustment.getTypeOf()).thenReturn(LoanTransactionType.MERCHANT_ISSUED_REFUND);
        when(transactionForAdjustment.isNotRepaymentLikeType()).thenReturn(false);

        // Mock transaction date
        when(transactionForAdjustment.getTransactionDate()).thenReturn(LocalDate.now(ZoneId.systemDefault()));

        // Mock the non-reversed interest / fee refunds related to the adjusted one
        LoanTransaction relatedInterestRefund = mock(LoanTransaction.class);
        LoanTransaction relatedFeeRefund = mock(LoanTransaction.class);
        when(loanTransactionRelationRepository.findNonReversedInterestRefundsRelatedTo(transactionForAdjustment))
                .thenReturn(List.of(relatedInterestRefund));
        when(loanTransactionRelationRepository.findNonReversedFeeRefundsRelatedTo(transactionForAdjustment))
                .thenReturn(List.of(relatedFeeRefund));

        doNothing().when(loanTransactionValidator).validateActivityNotBeforeClientOrGroupTransferDate(any(), any(), any());
        when(loan.isClosedWrittenOff()).thenReturn(false);
        when(newTransactionDetail.isRepaymentLikeType()).thenReturn(true);

        // Act
        underTest.adjustExistingTransaction(loan, newTransactionDetail, transactionForAdjustment, scheduleGeneratorDTO, reversalExternalId);

        // Assert
        verify(relatedInterestRefund).reverse();
        verify(relatedInterestRefund).manuallyAdjustedOrReversed();
        verify(relatedFeeRefund).reverse();
        verify(relatedFeeRefund).manuallyAdjustedOrReversed();

        ArgumentCaptor<LoanAdjustTransactionBusinessEvent> eventCaptor = ArgumentCaptor.forClass(LoanAdjustTransactionBusinessEvent.class);
        verify(businessEventNotifierService, times(2)).notifyPostBusinessEvent(eventCaptor.capture());

        assertEquals(List.of(relatedInterestRefund, relatedFeeRefund),
                eventCaptor.getAllValues().stream().map(e -> e.get().getTransactionToAdjust()).toList());
    }

    @Test
    void givenNonMerchantIssuedRefundTransaction_whenAdjustExistingTransaction_thenNoRelatedTransactionsReversed() {
        // Arrange
        Loan loan = mock(Loan.class);
        LoanTransaction transactionForAdjustment = mock(LoanTransaction.class);
        LoanTransaction newTransactionDetail = mock(LoanTransaction.class);
        ScheduleGeneratorDTO scheduleGeneratorDTO = mock(ScheduleGeneratorDTO.class);
        ExternalId reversalExternalId = ExternalId.generate();

        // Mock transaction type
        when(transactionForAdjustment.getTypeOf()).thenReturn(LoanTransactionType.REPAYMENT);
        when(transactionForAdjustment.isNotRepaymentLikeType()).thenReturn(false);

        // Mock transaction date
        when(transactionForAdjustment.getTransactionDate()).thenReturn(LocalDate.now(ZoneId.systemDefault()));

        // Mock loan transactions
        LoanTransaction unrelatedTransaction = mock(LoanTransaction.class);

        // Mock methods called inside adjustExistingTransaction
        doNothing().when(loanTransactionValidator).validateActivityNotBeforeClientOrGroupTransferDate(any(), any(), any());
        when(loan.isClosedWrittenOff()).thenReturn(false);
        when(newTransactionDetail.isRepaymentLikeType()).thenReturn(true);

        // Act
        underTest.adjustExistingTransaction(loan, newTransactionDetail, transactionForAdjustment, scheduleGeneratorDTO, reversalExternalId);

        // Assert
        // Verify that no related transactions are reversed
        verify(unrelatedTransaction, never()).reverse();
        verify(unrelatedTransaction, never()).manuallyAdjustedOrReversed();
        verify(businessEventNotifierService, never()).notifyPostBusinessEvent(any(LoanAdjustTransactionBusinessEvent.class));
    }

    @Test
    void givenListenerRejectsTheAdjustment_whenAdjustLoanTransaction_thenTheTransactionIsNotReversed() {
        final LoanTransaction transaction = mock(LoanTransaction.class);
        doThrow(new IllegalStateException("rejected")).when(businessEventNotifierService)
                .notifyPreBusinessEvent(any(LoanAdjustTransactionBusinessEvent.class));

        assertThrows(IllegalStateException.class, () -> underTest.adjustLoanTransaction(mock(Loan.class), transaction,
                LoanAdjustmentParameter.builder().transactionAmount(BigDecimal.ZERO).build(), null, new HashMap<>()));

        verify(transaction, never()).reverse(any());
    }

    @Test
    void givenChargeAdjustmentWithoutChargeLink_whenValidateReplacement_thenAdjustmentIsRejected() {
        LoanTransaction unlinked = chargeAdjustment(Set.of());
        doCallRealMethod().when(loanChargeValidator).getAdjustedCharge(any());

        LoanChargeAdjustmentException exception = assertThrows(LoanChargeAdjustmentException.class,
                () -> underTest.validateReplacement(mock(Loan.class), unlinked, BigDecimal.TEN, LocalDate.of(2024, 2, 10)));
        assertEquals("error.msg.loan.charge.adjustment.charge.not.found", exception.getGlobalisationMessageCode());
    }

    @Test
    void givenChargeAdjustmentWithoutChargeLink_whenValidateReplacementForReversal_thenReversalIsAllowed() {
        LoanTransaction unlinked = chargeAdjustment(Set.of());

        assertDoesNotThrow(() -> underTest.validateReplacement(mock(Loan.class), unlinked, BigDecimal.ZERO, LocalDate.of(2024, 2, 10)));
        verify(loanChargeValidator, never()).getAdjustedCharge(any());
    }

    @Test
    void givenLinkedChargeAdjustment_whenValidateReplacement_thenChargeValidationsRun() {
        Loan loan = mock(Loan.class);
        LoanCharge loanCharge = mock(LoanCharge.class);
        LoanTransactionRelation chargeLink = mock(LoanTransactionRelation.class);
        when(chargeLink.getRelationType()).thenReturn(LoanTransactionRelationTypeEnum.CHARGE_ADJUSTMENT);
        when(chargeLink.getToCharge()).thenReturn(loanCharge);
        LoanTransaction linked = chargeAdjustment(Set.of(chargeLink));
        doCallRealMethod().when(loanChargeValidator).getAdjustedCharge(any());
        doCallRealMethod().when(loanChargeValidator).validateChargeAdjustmentDate(any(), any());
        when(loanCharge.getSubmittedOnDate()).thenReturn(LocalDate.of(2024, 2, 15));
        when(loanCharge.getDueLocalDate()).thenReturn(LocalDate.of(2024, 1, 15));

        assertDoesNotThrow(() -> underTest.validateReplacement(loan, linked, BigDecimal.TEN, LocalDate.of(2024, 1, 15)));
        verify(loanChargeValidator).validateLoanStatusForChargeAdjustment(loan);
        verify(loanChargeValidator).validateChargeAdjustmentAmount(loanCharge, BigDecimal.TEN, 5L);

        LoanChargeAdjustmentException exception = assertThrows(LoanChargeAdjustmentException.class,
                () -> underTest.validateReplacement(loan, linked, BigDecimal.TEN, LocalDate.of(2024, 1, 14)));
        assertEquals("error.msg.loan.charge.adjustment.date.before.charge.date", exception.getGlobalisationMessageCode());
    }

    @Test
    void givenChargeRefund_whenAdjustLoanTransaction_thenTheNewRefundIsLinkedToTheChargeAndSplitBeforePosting() {
        final MonetaryCurrency currency = new MonetaryCurrency("EUR", 2, null);
        final LocalDate refundDate = LocalDate.of(2026, 1, 2);
        final Loan loan = mock(Loan.class, RETURNS_DEEP_STUBS);
        when(loan.getCurrency()).thenReturn(currency);
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(false);
        when(loanUtilService.buildScheduleGeneratorDTO(any(), any())).thenReturn(mock(ScheduleGeneratorDTO.class, RETURNS_DEEP_STUBS));
        when(loanRepositoryWrapper.saveAndFlush(loan)).thenReturn(loan);
        final LoanCharge loanCharge = mock(LoanCharge.class);
        final Set<LoanChargePaidBy> paidByOfCharge = new HashSet<>();
        when(loanCharge.getLoanChargePaidBySet()).thenReturn(paidByOfCharge);
        final LoanTransaction oldRefund = LoanTransaction.repaymentType(LoanTransactionType.CHARGE_REFUND, loan.getOffice(),
                Money.of(currency, new BigDecimal("4.00")), null, refundDate, ExternalId.empty(), "F");
        oldRefund.updateLoan(loan);
        // The refund pays another charge and refunds this one.
        oldRefund.getLoanChargesPaid().add(new LoanChargePaidBy(oldRefund, mock(LoanCharge.class), new BigDecimal("1.00"), 1));
        oldRefund.getLoanChargesPaid().add(new LoanChargePaidBy(oldRefund, loanCharge, new BigDecimal("-4.00"), 2));

        underTest.adjustLoanTransaction(loan, oldRefund, LoanAdjustmentParameter.builder().transactionAmount(new BigDecimal("3.00"))
                .transactionDate(refundDate).txnExternalId(ExternalId.empty()).build(), null, new HashMap<>());

        final ArgumentCaptor<LoanTransaction> newRefund = ArgumentCaptor.forClass(LoanTransaction.class);
        final InOrder order = inOrder(loanTransactionRepository, loanDeferredChargeWritePlatformService, journalEntryPoster,
                loanDeferredChargeAmortizationProcessingService);
        order.verify(loanDeferredChargeWritePlatformService).restoreChargeLifecycleAdjustment(oldRefund);
        order.verify(loanTransactionRepository).saveAndFlush(newRefund.capture());
        order.verify(loanDeferredChargeWritePlatformService).applyChargeRefund(loanCharge, newRefund.getValue());
        order.verify(journalEntryPoster).postJournalEntriesForLoanTransaction(newRefund.getValue(), false, false);
        order.verify(loanDeferredChargeAmortizationProcessingService)
                .processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(newRefund.getValue());
        assertEquals(1, newRefund.getValue().getLoanChargesPaid().size());
        final LoanChargePaidBy refundedCharge = newRefund.getValue().getLoanChargesPaid().iterator().next();
        assertEquals(loanCharge, refundedCharge.getLoanCharge());
        assertEquals(new BigDecimal("-3.00"), refundedCharge.getAmount().setScale(2));
        assertEquals(2, refundedCharge.getInstallmentNumber());
        assertEquals(Set.of(refundedCharge), paidByOfCharge);
    }

    private static LoanTransaction chargeAdjustment(Set<LoanTransactionRelation> relations) {
        LoanTransaction transaction = mock(LoanTransaction.class);
        lenient().when(transaction.getId()).thenReturn(5L);
        when(transaction.isChargeAdjustment()).thenReturn(true);
        lenient().when(transaction.getLoanTransactionRelations()).thenReturn(relations);
        return transaction;
    }
}
