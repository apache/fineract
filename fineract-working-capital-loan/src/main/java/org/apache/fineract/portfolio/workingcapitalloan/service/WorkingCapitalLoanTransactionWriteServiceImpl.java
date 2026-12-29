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
package org.apache.fineract.portfolio.workingcapitalloan.service;

import com.google.gson.JsonElement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.NotImplementedException;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepository;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.event.business.domain.BusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanBalanceChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanStatusChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanChargebackTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanCreditBalanceRefundTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanGoodwillCreditTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanPayoutRefundTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanRepaymentTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.workingcapitalloan.WorkingCapitalLoanConstants;
import org.apache.fineract.portfolio.workingcapitalloan.accounting.WorkingCapitalLoanAccountingProcessor;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBalance;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanEvent;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanLifecycleStateMachine;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanNote;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionAllocation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionFinder;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelationRepository;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanTransactionNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBalanceRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanNoteRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionAllocationRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.apache.fineract.portfolio.workingcapitalloan.serialization.WorkingCapitalLoanDataValidator;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class WorkingCapitalLoanTransactionWriteServiceImpl implements WorkingCapitalLoanTransactionWriteService {

    private final PlatformSecurityContext context;
    private final WorkingCapitalLoanRepository loanRepository;
    private final WorkingCapitalLoanDataValidator validator;
    private final WorkingCapitalLoanLifecycleStateMachine stateMachine;
    private final FromJsonHelper fromApiJsonHelper;
    private final WorkingCapitalLoanNoteRepository noteRepository;
    private final ExternalIdFactory externalIdFactory;
    private final WorkingCapitalLoanTransactionRepository transactionRepository;
    private final WorkingCapitalLoanTransactionAllocationRepository allocationRepository;
    private final PaymentDetailWritePlatformService paymentDetailService;
    private final WorkingCapitalLoanBalanceRepository balanceRepository;
    private final WorkingCapitalLoanAmortizationScheduleWriteService amortizationScheduleWriteService;
    private final CodeValueRepository codeValueRepository;
    private final BusinessEventNotifierService businessEventNotifierService;
    private final WorkingCapitalLoanAccountingProcessor accountingProcessor;
    private final WorkingCapitalLoanTransactionRelationRepository relationRepository;
    private final WorkingCapitalLoanDelinquencyRangeScheduleService delinquencyRangeScheduleService;
    private final WorkingCapitalLoanDelinquencyClassificationService delinquencyClassificationService;
    private final WorkingCapitalLoanBreachScheduleService breachScheduleService;
    private final WorkingCapitalLoanTransactionProcessor transactionProcessor;
    private final WorkingCapitalLoanChargeAccrualService chargeAccrualService;
    private final WorkingCapitalLoanTransactionFinder transactionFinder;

    @Override
    public CommandProcessingResult makeRepayment(final Long loanId, final JsonCommand command) {
        return makeRepaymentLikeTransaction(loanId, command, LoanTransactionType.REPAYMENT);
    }

    @Override
    public CommandProcessingResult makeGoodwillCredit(final Long loanId, final JsonCommand command) {
        return makeRepaymentLikeTransaction(loanId, command, LoanTransactionType.GOODWILL_CREDIT);
    }

    @Override
    public CommandProcessingResult makePayoutRefund(final Long loanId, final JsonCommand command) {
        return makeRepaymentLikeTransaction(loanId, command, LoanTransactionType.PAYOUT_REFUND);
    }

    @Override
    public CommandProcessingResult creditBalanceRefund(final Long loanId, final JsonCommand command) {
        final WorkingCapitalLoan loan = this.loanRepository.findById(loanId)
                .orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        context.validateAccessRights(loan.getOffice().getHierarchy());
        this.validator.validateCreditBalanceRefund(command.json(), loan);

        final LoanStatus oldStatus = loan.getLoanStatus();
        if (!loan.isOverpaid()) {
            throw new PlatformApiDataValidationException("validation.msg.wc.loan.transition.not.allowed",
                    "Credit balance refund is allowed only for overpaid loans", "loanStatus");
        }
        final WorkingCapitalLoanBalance currentBalance = this.balanceRepository.findByWcLoan_Id(loan.getId())
                .orElseGet(() -> WorkingCapitalLoanBalance.createFor(loan));
        final BigDecimal availableOverpayment = currentBalance.getOverpaymentAmount() != null ? currentBalance.getOverpaymentAmount()
                : BigDecimal.ZERO;
        if (availableOverpayment.compareTo(BigDecimal.ZERO) <= 0) {
            throw new PlatformApiDataValidationException("validation.msg.wc.loan.credit.balance.refund.not.allowed",
                    "Credit balance refund is allowed only when loan is overpaid", "transactionAmount");
        }

        final LocalDate transactionDate = command.localDateValueOfParameterNamed(WorkingCapitalLoanConstants.transactionDateParamName);
        final BigDecimal transactionAmount = this.fromApiJsonHelper
                .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.transactionAmountParamName, command.parsedJson());
        if (transactionAmount.compareTo(availableOverpayment) > 0) {
            throw new PlatformApiDataValidationException("validation.msg.wc.loan.credit.balance.refund.amount.invalid",
                    "Credit balance refund amount cannot exceed overpayment amount",
                    WorkingCapitalLoanConstants.transactionAmountParamName);
        }

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put(WorkingCapitalLoanConstants.transactionDateParamName, transactionDate);
        changes.put(WorkingCapitalLoanConstants.transactionAmountParamName, transactionAmount);
        final PaymentDetail paymentDetail = createAndPersistPaymentDetailFromCommand(command, changes);

        final Long classificationId = command.longValueOfParameterNamed(WorkingCapitalLoanConstants.classificationIdParamName);
        final CodeValue classification = classificationId != null
                ? codeValueRepository.findByCodeNameAndId(WorkingCapitalLoanConstants.CREDIT_BALANCE_REFUND_CLASSIFICATION_CODE_NAME,
                        classificationId)
                : null;
        changes.put(WorkingCapitalLoanConstants.classificationIdParamName, classificationId);

        final ExternalId txnExternalId = this.externalIdFactory.createFromCommand(command,
                WorkingCapitalLoanConstants.externalIdParameterName);
        final WorkingCapitalLoanTransaction creditBalanceRefundTransaction = WorkingCapitalLoanTransaction.creditBalanceRefund(loan,
                transactionAmount, paymentDetail, transactionDate, classification, txnExternalId);
        this.transactionRepository.saveAndFlush(creditBalanceRefundTransaction);

        // A booked refund can never exceed the overpayment (validated above), so it is fully funded by the overpayment
        // balance and moves no principal: the whole amount is its overpayment portion. Principal appears on a CBR only
        // when a later reprocess leaves part of the refund without overpayment behind it (the over-refund excess).
        final WorkingCapitalLoanTransactionAllocation allocation = WorkingCapitalLoanTransactionAllocation
                .forCreditBalanceRefund(creditBalanceRefundTransaction, BigDecimal.ZERO, transactionAmount);
        this.allocationRepository.saveAndFlush(allocation);

        updateBalanceOnCreditBalanceRefund(loan, transactionAmount);
        if (loan.getBalance() != null) {
            final BigDecimal principalOutstanding = loan.getBalance().getPrincipalOutstanding() != null
                    ? loan.getBalance().getPrincipalOutstanding()
                    : BigDecimal.ZERO;
            final BigDecimal overpaymentAmount = loan.getBalance().getOverpaymentAmount() != null ? loan.getBalance().getOverpaymentAmount()
                    : BigDecimal.ZERO;
            if (principalOutstanding.compareTo(BigDecimal.ZERO) == 0 && overpaymentAmount.compareTo(BigDecimal.ZERO) == 0) {
                this.stateMachine.transition(WorkingCapitalLoanEvent.LOAN_CREDIT_BALANCE_REFUND_IN_FULL, loan, transactionDate);
                // A refund is a real money movement, and until it happened the account was not closed - so the refund
                // is what closes the loan and both dates carry its own date, with no correction from the payment
                // history. This deliberately matches core: DefaultLoanLifecycleStateMachine stamps closedOnDate and
                // actualMaturityDate with the refund's date on the same transition. The WC transition stamps only the
                // closure, so the maturity is set here.
                loan.setMaturedOnDate(transactionDate);
            }
        }

        // Closing an overpaid loan via a full credit balance refund must still recognize any pending charge accrual.
        chargeAccrualService.accrueOnClosure(loan, transactionProcessor.closureIncomeDate(loan, transactionDate));
        changes.put("status", loan.getLoanStatus());
        handleNote(loan, command, changes);

        this.loanRepository.saveAndFlush(loan);

        accountingProcessor.postJournalEntries(loan, creditBalanceRefundTransaction, allocation,
                transactionFinder.isAfterActiveChargeOffForAccountingRouting(loan, creditBalanceRefundTransaction));
        // The refund moves no principal, so the delinquency schedule is unchanged. A refund that closes the loan
        // changes its status, so the delinquency is classified on the new status; a partial refund changes neither.
        if (loan.getLoanStatus() != oldStatus) {
            delinquencyClassificationService.classifyDelinquencyOnFinalState(loan, WorkingCapitalLoanDelinquencyClassificationMode.ALWAYS);
        }

        businessEventNotifierService.notifyPostBusinessEvent(
                new WorkingCapitalLoanCreditBalanceRefundTransactionBusinessEvent(creditBalanceRefundTransaction, loan.getId()));

        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, oldStatus);

        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withEntityId(creditBalanceRefundTransaction.getId()) //
                .withEntityExternalId(creditBalanceRefundTransaction.getExternalId()) //
                .withOfficeId(loan.getOfficeId()) //
                .withClientId(loan.getClientId()) //
                .withLoanId(loanId) //
                .withLoanExternalId(loan.getExternalId()) //
                .with(changes) //
                .build();
    }

    @Override
    public CommandProcessingResult chargebackTransaction(final Long loanId, final Long transactionId, final JsonCommand command) {
        final WorkingCapitalLoan loan = this.loanRepository.findById(loanId)
                .orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        context.validateAccessRights(loan.getOffice().getHierarchy());
        final WorkingCapitalLoanTransaction originalTransaction = transactionRepository.findByIdAndWcLoan_Id(transactionId, loanId)
                .orElseThrow(() -> new WorkingCapitalLoanTransactionNotFoundException(transactionId, loanId));
        final BigDecimal alreadyChargedBack = relationRepository.sumActiveTransactionAmountLinkedTo(originalTransaction,
                LoanTransactionType.CHARGEBACK);
        this.validator.validateChargeback(command.json(), loan, originalTransaction, alreadyChargedBack);

        final LoanStatus oldStatus = loan.getLoanStatus();
        final LocalDate transactionDate = DateUtils.getBusinessLocalDate();
        final BigDecimal transactionAmount = this.fromApiJsonHelper
                .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.transactionAmountParamName, command.parsedJson());

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put(WorkingCapitalLoanConstants.transactionDateParamName, transactionDate);
        changes.put(WorkingCapitalLoanConstants.transactionAmountParamName, transactionAmount);
        final PaymentDetail paymentDetail = createAndPersistPaymentDetailFromCommand(command, changes);
        final ExternalId txnExternalId = this.externalIdFactory.createFromCommand(command,
                WorkingCapitalLoanConstants.externalIdParameterName);

        final WorkingCapitalLoanTransaction chargeback = WorkingCapitalLoanTransaction.chargeback(loan, transactionAmount, paymentDetail,
                transactionDate, txnExternalId);
        this.transactionRepository.saveAndFlush(chargeback);
        saveNewTransactionRelation(chargeback, originalTransaction, LoanTransactionRelationTypeEnum.CHARGEBACK);

        // The overpayment pays the chargeback back as far as it reaches; the rest is principal owed again. The paid
        // columns are left alone: the charged-back repayment still counts as paid on its own date.
        final WorkingCapitalLoanBalance balance = this.balanceRepository.findByWcLoan_Id(loan.getId())
                .orElseThrow(() -> new GeneralPlatformDomainRuleException("error.msg.wc.loan.balance.not.found",
                        "No balance found for Working Capital Loan " + loan.getId(), loan.getId()));
        final BigDecimal overpaymentPortion = balance.applyChargeback(transactionAmount);
        final BigDecimal principalPortion = transactionAmount.subtract(overpaymentPortion);
        final WorkingCapitalLoanTransactionAllocation allocation = WorkingCapitalLoanTransactionAllocation.forChargeback(chargeback,
                principalPortion, overpaymentPortion);
        this.allocationRepository.saveAndFlush(allocation);
        this.balanceRepository.saveAndFlush(balance);

        // The principal owed again is a negative payment on the chargeback date in the amortization schedule: the money
        // collected goes down, the discount fee earned is read again at the lower total, and the expected payment of
        // the day goes up. The charged-back repayment and everything before today stay as they are.
        amortizationScheduleWriteService.applyChargeback(loan, transactionDate, principalPortion);

        stateMachine.determineAndTransition(loan, transactionDate);
        final boolean reopened = loan.getLoanStatus() != oldStatus && loan.getLoanStatus() == LoanStatus.ACTIVE;
        // A chargeback after the maturity date starts a new delinquency range period and a new breach period.
        delinquencyRangeScheduleService.startPeriodsAtChargebacksAfterMaturity(loan);
        breachScheduleService.syncPeriodsWithChargebacksAfterMaturity(loan);
        if (reopened) {
            // A closed or overpaid loan stopped its delinquency and breach periods at closure; the reopened loan needs
            // them up to the business date again, as when a charge reopens it. The periods started above already
            // contain it, so this is for a chargeback that is not after the maturity date.
            generateDelinquencyAndBreachPeriodsUpTo(loan, transactionDate);
        }
        final WorkingCapitalLoanDelinquencyClassificationMode delinquencyClassification = delinquencyRangeScheduleService
                .reprocessSchedulePeriodsAfterChargeback(loan);
        breachScheduleService.applyChargeback(loan, transactionDate);
        breachScheduleService.recalculatePastDueAmount(loan);
        breachScheduleService.rederiveNearBreachIfReopened(loan, oldStatus);
        transactionProcessor.recalculateOverpaidOnDate(loan, chargeback);
        transactionProcessor.recalculateSettlementDates(loan);

        changes.put("status", loan.getLoanStatus());
        changes.put(WorkingCapitalLoanConstants.relatedResourceIdParamName, originalTransaction.getId());
        handleNote(loan, command, changes);
        this.loanRepository.saveAndFlush(loan);

        accountingProcessor.postJournalEntries(loan, chargeback, allocation,
                transactionFinder.isAfterActiveChargeOffForAccountingRouting(loan, chargeback));
        delinquencyClassificationService.classifyDelinquencyOnFinalState(loan,
                loan.getLoanStatus() != oldStatus ? WorkingCapitalLoanDelinquencyClassificationMode.ALWAYS : delinquencyClassification);

        businessEventNotifierService.notifyPostBusinessEvent(new WorkingCapitalLoanChargebackTransactionBusinessEvent(chargeback, loanId));
        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, oldStatus);

        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withEntityId(chargeback.getId()) //
                .withEntityExternalId(chargeback.getExternalId()) //
                .withSubEntityId(originalTransaction.getId()) //
                .withSubEntityExternalId(originalTransaction.getExternalId()) //
                .withOfficeId(loan.getOfficeId()) //
                .withClientId(loan.getClientId()) //
                .withLoanId(loanId) //
                .withLoanExternalId(loan.getExternalId()) //
                .with(changes) //
                .build();
    }

    private CommandProcessingResult makeRepaymentLikeTransaction(final Long loanId, final JsonCommand command,
            final LoanTransactionType transactionType) {
        final WorkingCapitalLoan loan = this.loanRepository.findById(loanId)
                .orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        context.validateAccessRights(loan.getOffice().getHierarchy());
        this.validator.validateRepayment(command.json(), loan, transactionType);

        final LoanStatus oldStatus = loan.getLoanStatus();
        final LocalDate transactionDate = command.localDateValueOfParameterNamed(WorkingCapitalLoanConstants.transactionDateParamName);
        final BigDecimal transactionAmount = this.fromApiJsonHelper
                .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.transactionAmountParamName, command.parsedJson());
        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put(WorkingCapitalLoanConstants.transactionDateParamName, transactionDate);
        changes.put(WorkingCapitalLoanConstants.transactionAmountParamName, transactionAmount);
        final PaymentDetail paymentDetail = createAndPersistPaymentDetailFromCommand(command, changes);

        final Long classificationId = command.longValueOfParameterNamed(WorkingCapitalLoanConstants.classificationIdParamName);
        final CodeValue classification = classificationId != null
                ? codeValueRepository.findByCodeNameAndId(WorkingCapitalLoanConstants.REPAYMENT_CLASSIFICATION_CODE_NAME, classificationId)
                : null;
        changes.put(WorkingCapitalLoanConstants.classificationIdParamName, classificationId);

        final ExternalId txnExternalId = this.externalIdFactory.createFromCommand(command,
                WorkingCapitalLoanConstants.externalIdParameterName);
        final WorkingCapitalLoanTransaction transaction = resolveNewTransaction(transactionType, loan, transactionAmount, paymentDetail,
                transactionDate, classification, txnExternalId);
        this.transactionRepository.saveAndFlush(transaction);

        final WorkingCapitalLoanDelinquencyClassificationMode delinquencyClassification = transactionProcessor
                .processRepaymentLikeTransaction(loan, transaction, transactionDate, transactionAmount);

        changes.put("status", loan.getLoanStatus());

        handleNote(loan, command, changes);

        this.loanRepository.saveAndFlush(loan);
        delinquencyClassificationService.classifyDelinquencyOnFinalState(loan, delinquencyClassification);

        notifyPostBusinessEvent(transactionType, transaction, loan);
        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, oldStatus);

        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withEntityId(transaction.getId()) //
                .withEntityExternalId(transaction.getExternalId()) //
                .withOfficeId(loan.getOfficeId()) //
                .withClientId(loan.getClientId()) //
                .withLoanId(loanId) //
                .withLoanExternalId(loan.getExternalId()) //
                .with(changes) //
                .build();
    }

    private void notifyPostBusinessEvent(final LoanTransactionType transactionType, final WorkingCapitalLoanTransaction transaction,
            final WorkingCapitalLoan loan) {
        final BusinessEvent<?> businessEvent = switch (transactionType) {
            case REPAYMENT -> new WorkingCapitalLoanRepaymentTransactionBusinessEvent(transaction, loan.getId());
            case PAYOUT_REFUND -> new WorkingCapitalLoanPayoutRefundTransactionBusinessEvent(transaction, loan.getId());
            case GOODWILL_CREDIT -> new WorkingCapitalLoanGoodwillCreditTransactionBusinessEvent(transaction, loan.getId());
            default -> null;
        };
        if (businessEvent != null) {
            businessEventNotifierService.notifyPostBusinessEvent(businessEvent);
        }
    }

    private void updateBalanceOnCreditBalanceRefund(final WorkingCapitalLoan loan, final BigDecimal refundAmount) {
        final WorkingCapitalLoanBalance balance = this.balanceRepository.findByWcLoan_Id(loan.getId())
                .orElseGet(() -> WorkingCapitalLoanBalance.createFor(loan));
        final BigDecimal currentOverpayment = balance.getOverpaymentAmount() != null ? balance.getOverpaymentAmount() : BigDecimal.ZERO;
        balance.setOverpaymentAmount(currentOverpayment.subtract(refundAmount).max(BigDecimal.ZERO));
        this.balanceRepository.saveAndFlush(balance);
    }

    private void generateDelinquencyAndBreachPeriodsUpTo(final WorkingCapitalLoan loan, final LocalDate businessDate) {
        if (delinquencyRangeScheduleService.hasSchedule(loan.getId())) {
            delinquencyRangeScheduleService.generateNextPeriodIfNeeded(loan, businessDate);
        } else {
            delinquencyRangeScheduleService.generateInitialPeriod(loan);
        }
        if (breachScheduleService.hasSchedule(loan.getId())) {
            breachScheduleService.generateNextPeriodIfNeeded(loan, businessDate);
        } else {
            breachScheduleService.generateInitialPeriod(loan);
        }
    }

    private WorkingCapitalLoanTransaction resolveNewTransaction(final LoanTransactionType transactionType, final WorkingCapitalLoan loan,
            final BigDecimal transactionAmount, final PaymentDetail paymentDetail, final LocalDate transactionDate,
            final CodeValue classification, final ExternalId txnExternalId) {
        return switch (transactionType) {
            case REPAYMENT -> WorkingCapitalLoanTransaction.repayment(loan, transactionAmount, paymentDetail, transactionDate,
                    classification, txnExternalId);
            case GOODWILL_CREDIT -> WorkingCapitalLoanTransaction.goodwillCredit(loan, transactionAmount, paymentDetail, transactionDate,
                    classification, txnExternalId);
            case PAYOUT_REFUND -> WorkingCapitalLoanTransaction.payoutRefund(loan, transactionAmount, paymentDetail, transactionDate,
                    classification, txnExternalId);
            case CHARGE_ADJUSTMENT ->
                WorkingCapitalLoanTransaction.chargeAdjustment(loan, txnExternalId, transactionAmount, transactionDate, paymentDetail);
            default -> throw new NotImplementedException("Missing implementation for : " + transactionType.getCode());
        };
    }

    private PaymentDetail createAndPersistPaymentDetailFromCommand(final JsonCommand command, final Map<String, Object> changes) {
        final JsonElement paymentDetailsElement = command.jsonElement(WorkingCapitalLoanConstants.paymentDetailsParamName);
        if (paymentDetailsElement != null && paymentDetailsElement.isJsonNull()) {
            return null;
        }
        if (paymentDetailsElement != null && paymentDetailsElement.isJsonObject()) {
            final JsonCommand paymentDetailsCommand = JsonCommand.fromExistingCommand(command, paymentDetailsElement);
            return paymentDetailService.createPaymentDetail(paymentDetailsCommand, changes);
        }
        return paymentDetailService.createPaymentDetail(command, changes);
    }

    private void saveNewTransactionRelation(final WorkingCapitalLoanTransaction fromTxn, final WorkingCapitalLoanTransaction toTxn,
            final LoanTransactionRelationTypeEnum relationType) {
        final WorkingCapitalLoanTransactionRelation relation = new WorkingCapitalLoanTransactionRelation(fromTxn, toTxn, relationType);
        fromTxn.getLoanTransactionRelations().add(relation);
        transactionRepository.saveAndFlush(fromTxn);
    }

    private void handleNote(final WorkingCapitalLoan loan, final JsonCommand command, final Map<String, Object> changes) {
        final String noteText = command.stringValueOfParameterNamed(WorkingCapitalLoanConstants.noteParamName);
        if (StringUtils.isNotBlank(noteText)) {
            changes.put(WorkingCapitalLoanConstants.noteParamName, noteText);
        }
        createNote(noteText, loan);
    }

    private void createNote(final String noteText, final WorkingCapitalLoan loan) {
        if (StringUtils.isNotBlank(noteText)) {
            final WorkingCapitalLoanNote note = WorkingCapitalLoanNote.create(loan, noteText);
            this.noteRepository.save(note);
        }
    }

    private void notifyStatusChanged(final WorkingCapitalLoan loan, final LoanStatus oldStatus) {
        if (oldStatus != loan.getLoanStatus()) {
            businessEventNotifierService.notifyPostBusinessEvent(new WorkingCapitalLoanStatusChangedBusinessEvent(loan));
        }
    }

    private void notifyBalanceChanged(final WorkingCapitalLoan loan) {
        businessEventNotifierService.notifyPostBusinessEvent(new WorkingCapitalLoanBalanceChangedBusinessEvent(loan));
    }
}
