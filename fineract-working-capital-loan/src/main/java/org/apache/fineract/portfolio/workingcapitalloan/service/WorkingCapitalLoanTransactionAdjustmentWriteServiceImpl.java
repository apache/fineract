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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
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
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanBalanceChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanStatusChangedBusinessEvent;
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
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanCharge;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanChargeWaiverDomainService;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanLifecycleStateMachine;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanNote;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionAllocation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelationRepository;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanTransactionAlreadyUndoneByExternalIdException;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanTransactionNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBalanceRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanChargeRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanNoteRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.apache.fineract.portfolio.workingcapitalloan.serialization.WorkingCapitalLoanDataValidator;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class WorkingCapitalLoanTransactionAdjustmentWriteServiceImpl implements WorkingCapitalLoanTransactionAdjustmentWriteService {

    private final PlatformSecurityContext context;
    private final WorkingCapitalLoanRepository loanRepository;
    private final WorkingCapitalLoanDataValidator validator;
    private final WorkingCapitalLoanLifecycleStateMachine stateMachine;
    private final FromJsonHelper fromApiJsonHelper;
    private final WorkingCapitalLoanNoteRepository noteRepository;
    private final ExternalIdFactory externalIdFactory;
    private final WorkingCapitalLoanTransactionRepository transactionRepository;
    private final PaymentDetailWritePlatformService paymentDetailService;
    private final WorkingCapitalLoanBalanceRepository balanceRepository;
    private final WorkingCapitalLoanBalanceUpdater balanceUpdater;
    private final WorkingCapitalLoanRecoveryPaymentWriteService recoveryPaymentWriteService;
    private final WorkingCapitalLoanAmortizationScheduleWriteService amortizationScheduleWriteService;
    private final CodeValueRepository codeValueRepository;
    private final BusinessEventNotifierService businessEventNotifierService;
    private final WorkingCapitalLoanAccountingProcessor accountingProcessor;
    private final WorkingCapitalLoanTransactionRelationRepository relationRepository;
    private final WorkingCapitalLoanDiscountFeeAmortizationService discountFeeAmortizationService;
    private final WorkingCapitalLoanTransactionReprocessingService transactionReprocessingService;
    private final WorkingCapitalLoanAdjustTransactionEventPublisher adjustTransactionEventPublisher;
    private final WorkingCapitalLoanChargeRepository chargeRepository;
    private final WorkingCapitalLoanDelinquencyRangeScheduleService delinquencyRangeScheduleService;
    private final WorkingCapitalLoanDelinquencyClassificationService delinquencyClassificationService;
    private final WorkingCapitalLoanBreachScheduleService breachScheduleService;
    private final WorkingCapitalLoanTransactionProcessor transactionProcessor;
    private final WorkingCapitalLoanChargeAccrualService chargeAccrualService;
    private final WorkingCapitalLoanChargeWaiverDomainService chargeWaiverDomainService;
    private final WorkingCapitalLoanChargeWritePlatformService chargeWritePlatformService;

    @Override
    public CommandProcessingResult undoTransaction(final Long loanId, final Long transactionId, final JsonCommand command) {
        final WorkingCapitalLoan loan = loanRepository.findById(loanId).orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        context.validateAccessRights(loan.getOffice().getHierarchy());
        final WorkingCapitalLoanTransaction transaction = findTransactionToReverse(loanId, transactionId, command);
        assertNoActiveChargeback(transaction);
        return switch (transaction.getTypeOf()) {
            case DISCOUNT_FEE_ADJUSTMENT -> undoDiscountFeeAdjustment(loan, transaction, command);
            case CHARGEBACK -> undoChargeback(loan, transaction, command);
            case CREDIT_BALANCE_REFUND -> undoCreditBalanceRefund(loan, transaction, command);
            // A recovery payment never entered the balance, so the generic undo (which rewinds an allocation and
            // replays the schedule) does not apply: it has its own reversal, allowed while the loan is written off.
            case RECOVERY_REPAYMENT -> recoveryPaymentWriteService.undoRecoveryPayment(loan, transaction, command);
            case WAIVE_CHARGES -> undoChargeWaiver(loan, transaction, command);
            case REPAYMENT, GOODWILL_CREDIT, CHARGE_ADJUSTMENT, PAYOUT_REFUND -> undoTransaction(loan, transaction, command);
            default -> throw new PlatformApiDataValidationException("validation.msg.wc.loan.transaction.undo.not.supported",
                    "Undo is not supported for transaction type " + transaction.getTypeOf(),
                    WorkingCapitalLoanConstants.transactionTypeParamName);
        };
    }

    @Override
    public CommandProcessingResult adjustByDeltaTransaction(final Long loanId, final Long transactionId, final JsonCommand command) {
        final WorkingCapitalLoan loan = loanRepository.findById(loanId).orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        context.validateAccessRights(loan.getOffice().getHierarchy());
        final WorkingCapitalLoanTransaction transaction = findTransactionToReverse(loanId, transactionId, command);
        assertNoActiveChargeback(transaction);

        return switch (transaction.getTypeOf()) {
            case REPAYMENT, GOODWILL_CREDIT, CHARGE_ADJUSTMENT, PAYOUT_REFUND ->
                adjustByDeltaRepaymentLikeTransaction(loan, transaction, command);
            default -> throw new PlatformApiDataValidationException("validation.msg.wc.loan.transaction.adjust.not.supported",
                    "Adjust is not supported for transaction type " + transaction.getTypeOf(),
                    WorkingCapitalLoanConstants.transactionTypeParamName);
        };
    }

    @Override
    public CommandProcessingResult adjustTransaction(final Long loanId, final Long transactionId, final JsonCommand command) {
        final WorkingCapitalLoan loan = loanRepository.findById(loanId).orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        context.validateAccessRights(loan.getOffice().getHierarchy());
        final WorkingCapitalLoanTransaction transaction = findTransactionToReverse(loanId, transactionId, command);
        assertNoActiveChargeback(transaction);

        return switch (transaction.getTypeOf()) {
            case REPAYMENT, GOODWILL_CREDIT, CHARGE_ADJUSTMENT, PAYOUT_REFUND ->
                adjustRepaymentLikeTransactionEntry(loan, transaction, command);
            default -> throw new PlatformApiDataValidationException("validation.msg.wc.loan.transaction.adjust.not.supported",
                    "Adjust is not supported for transaction type " + transaction.getTypeOf(),
                    WorkingCapitalLoanConstants.transactionTypeParamName);
        };
    }

    /**
     * Finds the transaction an undo or adjust command reverses. A command sent by transaction external id carries that
     * external id rather than a numeric id, and it is looked up here, inside the command execution, so every retry
     * attempt sees where the external id points now: a concurrent adjust may have moved it to its replacement. When it
     * is on a reversed transaction the attempt fails with an exception the retry policy retries; a numeric id is not
     * retried, since looking it up again finds the same reversed transaction.
     */
    private WorkingCapitalLoanTransaction findTransactionToReverse(final Long loanId, final Long transactionId, final JsonCommand command) {
        final ExternalId transactionExternalId = ExternalIdFactory.produce(command.getTransactionId());
        if (transactionExternalId.isEmpty()) {
            return transactionRepository.findByIdAndWcLoan_Id(transactionId, loanId)
                    .orElseThrow(() -> new PlatformApiDataValidationException("validation.msg.wc.loan.transaction.not.found",
                            "Working capital loan transaction not found", WorkingCapitalLoanConstants.transactionIdParamName));
        }
        final WorkingCapitalLoanTransaction transaction = transactionRepository.findByWcLoan_IdAndExternalId(loanId, transactionExternalId)
                .orElseThrow(() -> new WorkingCapitalLoanTransactionNotFoundException(transactionExternalId));
        if (transaction.isReversed()) {
            throw new WorkingCapitalLoanTransactionAlreadyUndoneByExternalIdException(transaction.getId(), transactionExternalId);
        }
        return transaction;
    }

    private CommandProcessingResult adjustByDeltaRepaymentLikeTransaction(final WorkingCapitalLoan loan,
            final WorkingCapitalLoanTransaction transactionToAdjust, final JsonCommand command) {
        this.validator.validateAdjustByDelta(command, loan, transactionToAdjust);

        final BigDecimal deltaAmount = this.fromApiJsonHelper
                .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.transactionAmountParamName, command.parsedJson());
        final BigDecimal newTransactionAmount = transactionToAdjust.getTransactionAmount().add(deltaAmount);

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("adjustByDelta", true);

        return adjustRepaymentLikeTransaction(loan, transactionToAdjust, newTransactionAmount, command, changes,
                LoanTransactionRelationTypeEnum.ADJUSTMENT);
    }

    /**
     * Deliberately not routed through the generic {@code undoTransaction}: none of its branches gives the waived bucket
     * back, and the two that rewind a balance reach {@code updateBalanceAfterUndo}, which throws on any type outside
     * the money-movers it knows.
     */
    private CommandProcessingResult undoChargeWaiver(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction waiverTransaction,
            final JsonCommand command) {
        validator.validateUndoTransaction(command, loan, waiverTransaction);

        final ExternalId reversalExternalId = externalIdFactory
                .create(command.stringValueOfParameterNamedAllowingNull(WorkingCapitalLoanConstants.reversalExternalIdParamName));
        reverseTransaction(waiverTransaction, reversalExternalId);

        final WorkingCapitalLoanCharge charge = waiverTransaction.getLoanTransactionRelations().stream()
                .map(WorkingCapitalLoanTransactionRelation::getToCharge).filter(Objects::nonNull).findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Charge waiver transaction " + waiverTransaction.getId() + " is missing its link to the waived charge"));
        final WorkingCapitalLoanBalance balance = balanceRepository.findByWcLoan_Id(loan.getId())
                .orElseThrow(() -> new GeneralPlatformDomainRuleException("error.msg.wc.loan.balance.not.found",
                        "No balance found for Working Capital Loan " + loan.getId(), loan.getId()));

        chargeWaiverDomainService.undoWaive(charge, balance, waiverTransaction.getTransactionAmount());
        chargeRepository.saveAndFlush(charge);
        balanceRepository.saveAndFlush(balance);

        // While the charge was waived the allocator saw nothing owed on it, so a repayment booked in that window
        // settled principal instead. The waived bucket applies to the whole history at once, so no date narrows what
        // has to be replayed - the full replay the generic undo runs whenever charges are involved. It also makes a
        // charge-off cover the restored charge again, and the principal it moves shifts the cap the delinquency
        // periods are built on.
        transactionReprocessingService.reprocessTransactions(loan);
        final WorkingCapitalLoanDelinquencyClassificationMode delinquencyClassification = delinquencyRangeScheduleService
                .reprocessSchedulePeriods(loan);
        breachScheduleService.syncPeriodsWithChargebacksAfterMaturity(loan);

        final LocalDate reversedOnDate = waiverTransaction.getReversedOnDate();
        final LoanStatus oldStatus = loan.getLoanStatus();
        stateMachine.determineAndTransition(loan, reversedOnDate);
        breachScheduleService.rederiveNearBreachIfReopened(loan, oldStatus);
        transactionProcessor.recalculateOverpaidOnDate(loan, waiverTransaction);
        loanRepository.saveAndFlush(loan);

        accountingProcessor.postReversalJournalEntries(loan, waiverTransaction);

        final String noteText = command.stringValueOfParameterNamed(WorkingCapitalLoanConstants.noteParamName);
        createNote(noteText, loan);
        delinquencyClassificationService.classifyDelinquencyOnFinalState(loan, delinquencyClassification);

        adjustTransactionEventPublisher.publishReversal(loan.getId(), waiverTransaction);
        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, oldStatus);

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("reversed", true);
        changes.put(WorkingCapitalLoanConstants.reversalExternalIdParamName, reversalExternalId);
        changes.put("reversedOnDate", reversedOnDate);
        changes.put("status", loan.getLoanStatus());
        if (StringUtils.isNotBlank(noteText)) {
            changes.put(WorkingCapitalLoanConstants.noteParamName, noteText);
        }
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(waiverTransaction.getId())
                .withEntityExternalId(waiverTransaction.getExternalId()).withOfficeId(loan.getOfficeId()).withClientId(loan.getClientId())
                .withLoanId(loan.getId()).with(changes).build();
    }

    private CommandProcessingResult adjustRepaymentLikeTransactionEntry(final WorkingCapitalLoan loan,
            final WorkingCapitalLoanTransaction transactionToAdjust, final JsonCommand command) {
        this.validator.validateAdjustTransaction(command, loan, transactionToAdjust);

        final BigDecimal newTransactionAmount = command
                .bigDecimalValueOfParameterNamed(WorkingCapitalLoanConstants.transactionAmountParamName);

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put(WorkingCapitalLoanConstants.transactionAmountParamName, newTransactionAmount);

        return adjustRepaymentLikeTransaction(loan, transactionToAdjust, newTransactionAmount, command, changes,
                LoanTransactionRelationTypeEnum.REPLAYED);
    }

    private CommandProcessingResult adjustRepaymentLikeTransaction(WorkingCapitalLoan loan,
            WorkingCapitalLoanTransaction transactionToAdjust, BigDecimal newTransactionAmount, JsonCommand command,
            final Map<String, Object> changes, final LoanTransactionRelationTypeEnum replacementRelationType) {
        final LocalDate businessLocalDate = DateUtils.getBusinessLocalDate();
        final LoanStatus oldStatus = loan.getStatus();
        final LocalDate originalTransactionDate = transactionToAdjust.getTransactionDate();

        ExternalId reversalExternalId = externalIdFactory
                .create(command.stringValueOfParameterNamedAllowingNull(WorkingCapitalLoanConstants.reversalExternalIdParamName));

        final boolean isReverseOnly = newTransactionAmount.compareTo(BigDecimal.ZERO) == 0;

        // Asking for the adjusted transaction's own external id moves it to the replacement, so the caller can keep
        // addressing the live transaction by it. The column is unique: the release is flushed before the replacement is
        // inserted. A full reversal has no replacement, so the external id stays on the reversed transaction.
        final boolean externalIdInherited = !isReverseOnly && transactionToAdjust.isExternalIdInheritedBy(ExternalIdFactory
                .produce(command.stringValueOfParameterNamedAllowingNull(WorkingCapitalLoanConstants.externalIdParameterName)));
        if (externalIdInherited) {
            transactionToAdjust.releaseExternalId();
            transactionRepository.saveAndFlush(transactionToAdjust);
        }

        final WorkingCapitalLoanTransaction newTransaction = !isReverseOnly
                ? resolveNewTransaction(loan, transactionToAdjust, newTransactionAmount, command, changes)
                : null;

        if (isReverseOnly) {
            changes.put("reversed", true);
            changes.put("reversalExternalId", reversalExternalId);
            changes.put("reversedOnDate", businessLocalDate);
            propagateChangesByTransaction(transactionToAdjust, changes);
        }

        transactionToAdjust.setReversed(true);
        transactionToAdjust.setReversalExternalId(reversalExternalId);
        transactionToAdjust.setReversedOnDate(businessLocalDate);

        final UndoOutcome undoOutcome = processUndoTransaction(loan, transactionToAdjust, newTransaction);
        final boolean replacementReplayed = undoOutcome.replacementReplayed();
        // The undo and the replacement update the delinquency schedule separately, but classification runs once, on the
        // state both of them leave behind.
        WorkingCapitalLoanDelinquencyClassificationMode delinquencyClassification = undoOutcome.delinquencyClassification();

        if (!isReverseOnly) {

            saveNewTransactionRelation(newTransaction, transactionToAdjust, replacementRelationType);

            if (replacementReplayed) {
                transactionProcessor.completeReplayedRepaymentLikeTransaction(loan, newTransaction, newTransaction.getTransactionDate(),
                        newTransactionAmount);
                // The undo capped the last breach period before the replacement's repayment was applied to it, so the
                // cap and the past due amount are re-derived on the final balance.
                breachScheduleService.recalculatePastDueAmount(loan);
                breachScheduleService.rederiveNearBreachIfReopened(loan, oldStatus);
            } else {
                delinquencyClassification = delinquencyClassification.combine(transactionProcessor.processRepaymentLikeTransaction(loan,
                        newTransaction, newTransaction.getTransactionDate(), newTransactionAmount));
            }

            final WorkingCapitalLoanTransaction overpaidOnDateProbe = DateUtils.isBefore(originalTransactionDate,
                    newTransaction.getTransactionDate()) ? transactionToAdjust : newTransaction;
            transactionProcessor.recalculateOverpaidOnDate(loan, overpaidOnDateProbe);
            transactionProcessor.recalculateSettlementDates(loan);

            propagateChangesByTransaction(newTransaction, changes);
            final Map<String, Object> adjustedTransactionChanges = new HashMap<>();
            adjustedTransactionChanges.put("id", transactionToAdjust.getId());
            changes.put("adjustedTransaction", propagateChangesByTransaction(transactionToAdjust, adjustedTransactionChanges));
            changes.put("externalIdInherited", externalIdInherited);
        }

        changes.put("status", loan.getLoanStatus());
        handleNote(loan, command, changes);

        this.loanRepository.saveAndFlush(loan);
        delinquencyClassificationService.classifyDelinquencyOnFinalState(loan, delinquencyClassification);

        if (isReverseOnly) {
            adjustTransactionEventPublisher.publishReversal(loan.getId(), transactionToAdjust);
        } else {
            adjustTransactionEventPublisher.publishAdjustment(loan.getId(), transactionToAdjust, newTransaction);
        }
        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, oldStatus);

        // The resource is the transaction the call leaves live: the replacement, or the reversed transaction after a
        // full
        // reversal. With a replacement, the sub-resource is the transaction that was actually reversed - when the call
        // came by external id, possibly not the one that external id pointed to when the request was sent.
        final CommandProcessingResultBuilder resultBuilder = new CommandProcessingResultBuilder();
        if (newTransaction != null) {
            resultBuilder.withEntityId(newTransaction.getId()).withEntityExternalId(newTransaction.getExternalId())
                    .withSubEntityId(transactionToAdjust.getId()).withSubEntityExternalId(transactionToAdjust.getExternalId());
        } else {
            resultBuilder.withEntityId(transactionToAdjust.getId()).withEntityExternalId(transactionToAdjust.getExternalId());
        }

        return resultBuilder //
                .withLoanId(loan.getId()) //
                .withLoanExternalId(loan.getExternalId()) //
                .withOfficeId(loan.getOfficeId()) //
                .withClientId(loan.getClientId()) //
                .withLoanId(loan.getId()) //
                .with(changes) //
                .build();
    }

    private Map<String, Object> propagateChangesByTransaction(final WorkingCapitalLoanTransaction transaction,
            final Map<String, Object> changes) {
        if (transaction.getExternalId() != null) {
            changes.put(WorkingCapitalLoanConstants.externalIdParameterName, transaction.getExternalId().getValue());
        }
        if (transaction.getReversalExternalId() != null) {
            changes.put(WorkingCapitalLoanConstants.reversalExternalIdParamName, transaction.getReversalExternalId().getValue());
        }
        changes.put(WorkingCapitalLoanConstants.transactionAmountParamName, transaction.getTransactionAmount());
        if (transaction.getClassification() != null) {
            changes.put(WorkingCapitalLoanConstants.classificationIdParamName, transaction.getClassification().getId());
        }
        return changes;
    }

    private WorkingCapitalLoanTransaction resolveNewTransaction(WorkingCapitalLoan loan, WorkingCapitalLoanTransaction transactionToAdjust,
            BigDecimal adjustedTransactionAmount, JsonCommand command, Map<String, Object> changes) {
        final ExternalId txnExternalId = this.externalIdFactory.createFromCommand(command,
                WorkingCapitalLoanConstants.externalIdParameterName);

        PaymentDetail paymentDetail = createAndPersistPaymentDetailFromCommand(command, changes);
        final PaymentDetail newPaymentDetail = paymentDetail == null ? transactionToAdjust.getPaymentDetail() : paymentDetail;

        final Long classificationId = command.longValueOfParameterNamed(WorkingCapitalLoanConstants.classificationIdParamName);
        final CodeValue newClassification = classificationId != null
                ? codeValueRepository.findByCodeNameAndId(WorkingCapitalLoanConstants.REPAYMENT_CLASSIFICATION_CODE_NAME,
                        classificationId.longValue())
                : transactionToAdjust.getClassification();
        changes.put(WorkingCapitalLoanConstants.classificationIdParamName, classificationId);

        final LocalDate transactionDate = command.localDateValueOfParameterNamed(WorkingCapitalLoanConstants.transactionDateParamName);
        final LocalDate newTransactionDate = transactionDate == null ? transactionToAdjust.getTransactionDate() : transactionDate;

        final WorkingCapitalLoanTransaction newTransaction = resolveNewTransaction(transactionToAdjust.getTransactionType(), loan,
                adjustedTransactionAmount, newPaymentDetail, newTransactionDate, newClassification, txnExternalId);

        final WorkingCapitalLoanCharge chargeAdjustmentCharge = LoanTransactionType.CHARGE_ADJUSTMENT
                .equals(transactionToAdjust.getTypeOf()) ? resolveChargeAdjustmentCharge(transactionToAdjust) : null;
        if (chargeAdjustmentCharge != null) {
            chargeWritePlatformService.validateChargeAdjustmentEntrance(loan, chargeAdjustmentCharge, adjustedTransactionAmount,
                    transactionToAdjust.getId());
            copyChargeAdjustmentRelation(newTransaction, chargeAdjustmentCharge);
        }
        return newTransaction;
    }

    /**
     * Charge adjustments stay linked to a specific charge. When replacing one via adjust, the new transaction must keep
     * that link so JE posting and available-amount checks continue to resolve the charge.
     */
    private void copyChargeAdjustmentRelation(final WorkingCapitalLoanTransaction newTransaction, final WorkingCapitalLoanCharge charge) {
        newTransaction.getLoanTransactionRelations().add(WorkingCapitalLoanTransactionRelation.linkToCharge(newTransaction, charge,
                LoanTransactionRelationTypeEnum.CHARGE_ADJUSTMENT));
    }

    private WorkingCapitalLoanCharge resolveChargeAdjustmentCharge(final WorkingCapitalLoanTransaction chargeAdjustmentTransaction) {
        return chargeAdjustmentTransaction.getLoanTransactionRelations().stream()
                .filter(relation -> LoanTransactionRelationTypeEnum.CHARGE_ADJUSTMENT.equals(relation.getRelationType())
                        && relation.getToCharge() != null)
                .map(WorkingCapitalLoanTransactionRelation::getToCharge).findFirst()
                .orElseThrow(() -> new PlatformApiDataValidationException("validation.msg.wc.loan.charge.adjustment.relation.not.found",
                        "Charge adjustment transaction is missing its charge relation",
                        WorkingCapitalLoanConstants.transactionIdParamName));
    }

    private CommandProcessingResult undoDiscountFeeAdjustment(final WorkingCapitalLoan loan,
            final WorkingCapitalLoanTransaction adjustmentTransaction, final JsonCommand command) {
        validator.validateUndoDiscountAdjustmentTransaction(loan, adjustmentTransaction);

        reverseTransaction(adjustmentTransaction);
        accountingProcessor.postReversalJournalEntries(loan, adjustmentTransaction);
        reverseDiscountFeeAmortizationAdjustments(loan, adjustmentTransaction);

        final BigDecimal currentDiscount = loan.getLoanProductRelatedDetails().getDiscount();
        loan.getLoanProductRelatedDetails().setDiscount(
                (currentDiscount != null ? currentDiscount : BigDecimal.ZERO).add(adjustmentTransaction.getTransactionAmount()));

        amortizationScheduleWriteService.applyDiscountFeeAdjustment(loan);
        updateBalanceForDiscountChange(loan, adjustmentTransaction.getTransactionAmount().negate(), true);

        // Undoing a backdated adjustment on an already charged-off loan must reprocess, so the charge-off's final
        // lump-sum amortization is replayed back up against the restored discount pool instead of being left stranded
        // at the smaller, adjusted amount.
        //
        // Deliberately narrower than makeDiscountFeeAdjustment, which also reprocesses when the loan has active
        // charges or an overpayment. An undo restores the discount, so it only ever raises the amount due: it cannot
        // reallocate money into an overpayment, and validateUndoDiscountAdjustmentTransaction rejects an OVERPAID loan
        // outright, so neither of those two cases has anything to correct here. By the same argument the transition
        // below can only reopen the loan to ACTIVE and never leave it OVERPAID, which is why this path -- unlike the
        // repayment undo -- needs no overpaidOnDate recalculation: the ACTIVE transition already clears the date.
        if (loan.isChargedOff()) {
            transactionReprocessingService.reprocessTransactions(loan);
        }
        // The principal change moves the remaining-balance cap, so the delinquency schedule must be re-derived from the
        // balance the replay above leaves behind.
        final WorkingCapitalLoanDelinquencyClassificationMode delinquencyClassification = delinquencyRangeScheduleService
                .reprocessSchedulePeriods(loan);
        breachScheduleService.syncPeriodsWithChargebacksAfterMaturity(loan);

        // Restoring the outstanding can reopen a loan the adjustment had closed, so re-run the status transition.
        final LocalDate reversedOnDate = adjustmentTransaction.getReversedOnDate();
        final LoanStatus oldStatus = loan.getLoanStatus();

        stateMachine.determineAndTransition(loan, reversedOnDate);
        breachScheduleService.rederiveNearBreachIfReopened(loan, oldStatus);

        loanRepository.saveAndFlush(loan);

        final String noteText = command.stringValueOfParameterNamed(WorkingCapitalLoanConstants.noteParamName);
        createNote(noteText, loan);
        delinquencyClassificationService.classifyDelinquencyOnFinalState(loan, delinquencyClassification);

        adjustTransactionEventPublisher.publishReversal(loan.getId(), adjustmentTransaction);
        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, oldStatus);

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("status", loan.getLoanStatus());
        if (StringUtils.isNotBlank(noteText)) {
            changes.put(WorkingCapitalLoanConstants.noteParamName, noteText);
        }
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(adjustmentTransaction.getId())
                .withEntityExternalId(adjustmentTransaction.getExternalId()).withOfficeId(loan.getOfficeId())
                .withClientId(loan.getClientId()).withLoanId(loan.getId()).with(changes).build();
    }

    /**
     * Undoes a chargeback. When nothing monetary follows it and no charge competes for the money, its stored allocation
     * is its whole effect and is taken back in place; otherwise the history is replayed without it.
     */
    private CommandProcessingResult undoChargeback(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction chargeback,
            final JsonCommand command) {
        validator.validateUndoTransaction(command, loan, chargeback);

        final LoanStatus oldStatus = loan.getLoanStatus();
        final ExternalId reversalExternalId = externalIdFactory
                .create(command.stringValueOfParameterNamedAllowingNull(WorkingCapitalLoanConstants.reversalExternalIdParamName));
        final boolean undoInPlace = transactionProcessor.isLastMonetaryAction(chargeback) && !isChargesInvolved(loan);
        reverseTransaction(chargeback, reversalExternalId);

        if (undoInPlace) {
            final WorkingCapitalLoanTransactionAllocation allocation = chargeback.getAllocation();
            final WorkingCapitalLoanBalance balance = balanceRepository.findByWcLoan_Id(loan.getId())
                    .orElseThrow(() -> new GeneralPlatformDomainRuleException("error.msg.wc.loan.balance.not.found",
                            "No balance found for Working Capital Loan " + loan.getId(), loan.getId()));
            amortizationScheduleWriteService.undoChargeback(loan, chargeback.getTransactionDate(),
                    MathUtil.nullToZero(allocation.getPrincipalPortion()));
            balance.undoChargeback(allocation.getPrincipalPortion(), allocation.getOverpaymentPortion());
            balanceRepository.saveAndFlush(balance);
        } else {
            transactionReprocessingService.reprocessTransactions(loan);
        }

        return completeUndoOfOverpaymentConsumer(loan, chargeback, oldStatus, command);
    }

    /**
     * Undoes a credit balance refund. The history is always replayed without it: the refunded amount becomes
     * overpayment again, the principal that the refund made due again is removed, and later refunds and chargebacks get
     * a new split.
     */
    private CommandProcessingResult undoCreditBalanceRefund(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction refund,
            final JsonCommand command) {
        validator.validateUndoTransaction(command, loan, refund);

        final LoanStatus oldStatus = loan.getLoanStatus();
        reverseTransaction(refund, externalIdFactory
                .create(command.stringValueOfParameterNamedAllowingNull(WorkingCapitalLoanConstants.reversalExternalIdParamName)));
        transactionReprocessingService.reprocessTransactions(loan);

        return completeUndoOfOverpaymentConsumer(loan, refund, oldStatus, command);
    }

    /**
     * Completes the undo of a transaction that used the overpayment: a chargeback or a credit balance refund. The
     * caller reversed the transaction and corrected the balance and the amortization schedule before this call.
     */
    private CommandProcessingResult completeUndoOfOverpaymentConsumer(final WorkingCapitalLoan loan,
            final WorkingCapitalLoanTransaction undoneTransaction, final LoanStatus oldStatus, final JsonCommand command) {
        final WorkingCapitalLoanDelinquencyClassificationMode delinquencyClassification = delinquencyRangeScheduleService
                .reprocessSchedulePeriodsAfterChargeback(loan);
        breachScheduleService.syncPeriodsWithChargebacksAfterMaturity(loan);
        breachScheduleService.syncChargebackAmounts(loan);
        breachScheduleService.recalculatePastDueAmount(loan);
        accountingProcessor.postReversalJournalEntries(loan, undoneTransaction);

        final LocalDate reversedOnDate = undoneTransaction.getReversedOnDate();
        stateMachine.determineAndTransition(loan, reversedOnDate);
        breachScheduleService.rederiveNearBreachIfReopened(loan, oldStatus);
        // The undone transaction can stop the overpayment. Then the undo makes the loan overpaid again, and the state
        // machine sets the overpaid-on date to the undo date. A later repayment can also make the loan overpaid again
        // before the undo. In both cases the undo can move the start of the overpaid period back, and the guarded
        // recalculation does not see this when the transactions have the same date as the undo. Thus, find the date
        // again without the guard.
        transactionProcessor.rederiveOverpaidOnDate(loan);
        transactionProcessor.recalculateSettlementDates(loan);
        // COB can post an amortization adjustment while the transaction is active. If the undo settles the loan, COB
        // does not process the loan again. Thus, recognize the remaining discount fee and charge income here.
        transactionProcessor.triggerInlineAmortizationIfLoanClosed(loan, reversedOnDate);
        chargeAccrualService.accrueOnClosure(loan, transactionProcessor.closureIncomeDate(loan, reversedOnDate));

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("reversed", true);
        changes.put(WorkingCapitalLoanConstants.reversalExternalIdParamName, undoneTransaction.getReversalExternalId());
        changes.put("reversedOnDate", reversedOnDate);
        changes.put("status", loan.getLoanStatus());
        handleNote(loan, command, changes);
        loanRepository.saveAndFlush(loan);

        delinquencyClassificationService.classifyDelinquencyOnFinalState(loan,
                loan.getLoanStatus() != oldStatus ? WorkingCapitalLoanDelinquencyClassificationMode.ALWAYS : delinquencyClassification);
        adjustTransactionEventPublisher.publishReversal(loan.getId(), undoneTransaction);
        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, oldStatus);

        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(undoneTransaction.getId())
                .withEntityExternalId(undoneTransaction.getExternalId()).withOfficeId(loan.getOfficeId()).withClientId(loan.getClientId())
                .withLoanId(loan.getId()).withLoanExternalId(loan.getExternalId()).with(changes).build();
    }

    /**
     * A repayment that has been charged back cannot be undone or adjusted while the chargeback stands: the chargeback
     * would be left pointing at money that was never paid. Undo the chargeback first.
     */
    private void assertNoActiveChargeback(final WorkingCapitalLoanTransaction transaction) {
        if (transaction.getTypeOf() != LoanTransactionType.REPAYMENT) {
            return;
        }
        final BigDecimal chargedBack = relationRepository.sumActiveTransactionAmountLinkedTo(transaction, LoanTransactionType.CHARGEBACK);
        if (MathUtil.isGreaterThanZero(chargedBack)) {
            throw new GeneralPlatformDomainRuleException("error.msg.wc.loan.transaction.has.active.chargeback",
                    "Transaction " + transaction.getId() + " has an active chargeback; undo the chargeback first", transaction.getId());
        }
    }

    private CommandProcessingResult undoTransaction(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction transaction,
            JsonCommand command) {
        validator.validateUndoTransaction(command, loan, transaction);

        final LoanStatus oldStatus = loan.getLoanStatus();
        Map<String, Object> changes = new HashMap<>();
        changes.put("reversed", true);
        transaction.setReversed(true);

        ExternalId reversalExternalId = externalIdFactory
                .create(command.stringValueOfParameterNamedAllowingNull(WorkingCapitalLoanConstants.reversalExternalIdParamName));
        transaction.setReversalExternalId(reversalExternalId);
        changes.put("reversalExternalId", reversalExternalId);

        LocalDate reversedOnDate = ThreadLocalContextUtil.getBusinessDate();
        transaction.setReversedOnDate(reversedOnDate);
        changes.put("reversedOnDate", reversedOnDate);

        final UndoOutcome undoOutcome = processUndoTransaction(loan, transaction);

        changes.put("status", loan.getLoanStatus());

        handleNote(loan, command, changes);
        this.loanRepository.saveAndFlush(loan);
        delinquencyClassificationService.classifyDelinquencyOnFinalState(loan, undoOutcome.delinquencyClassification());
        adjustTransactionEventPublisher.publishReversal(loan.getId(), transaction);
        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, oldStatus);

        return new CommandProcessingResultBuilder().withLoanId(loan.getId()).withLoanExternalId(loan.getExternalId())
                .withEntityId(transaction.getId()).withEntityExternalId(transaction.getExternalId()).with(changes).build();
    }

    private UndoOutcome processUndoTransaction(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction transaction) {
        return processUndoTransaction(loan, transaction, null);
    }

    /**
     * What
     * {@link #processUndoTransaction(WorkingCapitalLoan, WorkingCapitalLoanTransaction, WorkingCapitalLoanTransaction)}
     * leaves to its caller.
     *
     * @param replacementReplayed
     *            whether the replay already allocated the replacement, leaving its non-replay effects and the
     *            evaluation of the final state - status, near breach, settlement dates - to the caller
     * @param delinquencyClassification
     *            the delinquency classification the undo owes once the caller has saved the loan
     */
    private record UndoOutcome(boolean replacementReplayed, WorkingCapitalLoanDelinquencyClassificationMode delinquencyClassification) {
    }

    /**
     * Unwinds a reversed transaction. When an adjustment passes the replacement and the undo replays the history
     * anyway, the replacement is booked before that replay so the replay allocates it at its own date: the loan is
     * replayed once with both changes rather than once per change, so later transactions are restated (and reported)
     * once.
     *
     * @return whether the replay already allocated the replacement, and the delinquency classification the undo owes
     */
    private UndoOutcome processUndoTransaction(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction transaction,
            final WorkingCapitalLoanTransaction replacement) {
        final LoanStatus statusBeforeUndo = loan.getLoanStatus();
        final boolean lastMonetaryAction = transactionProcessor.isLastMonetaryAction(transaction);
        final boolean isAccountingOnly = isAccountingOnlyTransaction(transaction);
        final boolean isChargesInvolved = isChargesInvolved(loan);
        // Decided before the replacement is persisted, so the branch selection below is the plain undo's.
        final boolean replacementReplayed = replacement != null && !isAccountingOnly && !(lastMonetaryAction && !isChargesInvolved);
        if (replacementReplayed) {
            transactionRepository.saveAndFlush(replacement);
        }
        if (lastMonetaryAction && !isChargesInvolved) {
            // Nothing monetary sorts after this transaction and no charge competes for it, so its whole effect is its
            // own stored allocation: unwinding that in place is exact and no replay is needed.
            if (!isAccountingOnly) {
                amortizationScheduleWriteService.applyRepaymentUndo(loan, transaction.getTransactionDate(),
                        transaction.getAllocation().getPrincipalPortion());
            }
            // TODO: undo charges balances
            updateBalanceAfterUndo(loan, transaction);
        } else if (isAccountingOnly) {
            updateBalanceAfterUndo(loan, transaction);
        } else if (!isChargesInvolved) {
            // Later transactions depend on the order, but the loan is charge-free, so only the suffix on/after the
            // reversed transaction's date can have shifted; the prefix is never read. The reversed transaction is still
            // counted in the balance at this point, so it is passed in to be rewound (but not replayed). A replacement
            // dated earlier than the reversed transaction moves the boundary back to its own date.
            final LocalDate boundaryDate = replacementReplayed
                    && DateUtils.isBefore(replacement.getTransactionDate(), transaction.getTransactionDate())
                            ? replacement.getTransactionDate()
                            : transaction.getTransactionDate();
            transactionReprocessingService.reprocessChargeFreeSuffix(loan, boundaryDate, transaction);
        } else {
            // Charges reshuffle across the whole history: only a full reset+replay is correct.
            transactionReprocessingService.reprocessTransactions(loan);
        }

        WorkingCapitalLoanDelinquencyClassificationMode delinquencyClassification = WorkingCapitalLoanDelinquencyClassificationMode.NONE;
        if (!isAccountingOnly) {
            breachScheduleService.applyRepaymentUndo(loan, transaction.getTransactionDate(), transaction.getTransactionAmount());
            if (!replacementReplayed) {
                // This sets the amounts from all saved repayments. A replayed replacement is already saved, and the
                // caller applies it to the breach schedule afterwards, so here it would count twice. The caller makes
                // the same call after that.
                breachScheduleService.syncPeriodsWithChargebacksAfterMaturity(loan);
            }
            delinquencyClassification = delinquencyRangeScheduleService.reprocessSchedulePeriods(loan);
        }

        accountingProcessor.postReversalJournalEntries(loan, transaction);

        if (replacementReplayed) {
            // The balance already carries the replacement, so evaluating the status here would close or reopen the loan
            // as of the business date instead of the replacement's own date. The caller evaluates status, near breach
            // and settlement dates once, on the final state.
            return new UndoOutcome(true, delinquencyClassification);
        }

        stateMachine.determineAndTransition(loan, DateUtils.getBusinessLocalDate());
        if (!isAccountingOnly) {
            // The breach undo above ran while the loan was still closed, which the near breach evaluation skips.
            breachScheduleService.rederiveNearBreachIfReopened(loan, statusBeforeUndo);
        }
        transactionProcessor.recalculateOverpaidOnDate(loan, transaction);
        transactionProcessor.recalculateSettlementDates(loan);
        return new UndoOutcome(false, delinquencyClassification);
    }

    private boolean isChargesInvolved(WorkingCapitalLoan loan) {
        return !chargeRepository.findByLoanIdAndActiveTrueOrderByDueDateAscIdAsc(loan.getId()).isEmpty();
    }

    private boolean isAccountingOnlyTransaction(WorkingCapitalLoanTransaction transaction) {
        return switch (transaction.getTransactionType()) {
            case ACCRUAL, ACCRUAL_ACTIVITY, CHARGE_OFF, DISCOUNT_FEE_AMORTIZATION, DISCOUNT_FEE_AMORTIZATION_ADJUSTMENT -> true;
            default -> false;
        };
    }

    private WorkingCapitalLoanTransaction resolveNewTransaction(final LoanTransactionType transactionType, WorkingCapitalLoan loan,
            BigDecimal transactionAmount, PaymentDetail paymentDetail, LocalDate transactionDate, CodeValue classification,
            ExternalId txnExternalId) {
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

    private void saveNewTransactionRelation(WorkingCapitalLoanTransaction fromTxn, WorkingCapitalLoanTransaction toTxn,
            LoanTransactionRelationTypeEnum relationType) {
        WorkingCapitalLoanTransactionRelation relation = new WorkingCapitalLoanTransactionRelation(fromTxn, toTxn, relationType);
        fromTxn.getLoanTransactionRelations().add(relation);
        transactionRepository.saveAndFlush(fromTxn);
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

    private void updateBalanceForDiscountChange(final WorkingCapitalLoan loan, final BigDecimal discountAmount,
            final boolean isAdjustment) {
        final WorkingCapitalLoanBalance balance = this.balanceRepository.findByWcLoan_Id(loan.getId())
                .orElseGet(() -> WorkingCapitalLoanBalance.createFor(loan));
        this.balanceUpdater.applyDiscountChange(balance, discountAmount, isAdjustment);
        this.balanceRepository.saveAndFlush(balance);
    }

    private void updateBalanceAfterUndo(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction transaction) {
        final WorkingCapitalLoanBalance balance = loan.getBalance();

        switch (transaction.getTransactionType()) {
            case GOODWILL_CREDIT, PAYOUT_REFUND, REPAYMENT, CHARGE_ADJUSTMENT -> {
                balance.setPrincipalPaid(balance.getPrincipalPaid().subtract(transaction.getAllocation().getPrincipalPortion()));
                balance.setFeePaid(balance.getFeePaid().subtract(transaction.getAllocation().getFeeChargesPortion()));
                balance.setPenaltyPaid(balance.getPenaltyPaid().subtract(transaction.getAllocation().getPenaltyChargesPortion()));
                balance.setOverpaymentAmount(balance.getOverpaymentAmount().subtract(transaction.getAllocation().getOverpaymentPortion()));
            }
            case DISCOUNT_FEE -> {
                balance.setPrincipal(balance.getPrincipal().subtract(transaction.getAllocation().getPrincipalPortion()));
                balance.setTotalDiscountFee(balance.getTotalDiscountFee().subtract(transaction.getAllocation().getPrincipalPortion()));
            }
            case DISCOUNT_FEE_ADJUSTMENT -> {
                balance.setPrincipal(balance.getPrincipal().add(transaction.getAllocation().getPrincipalPortion()));
                balance.setTotalDiscountFee(balance.getTotalDiscountFee().add(transaction.getAllocation().getPrincipalPortion()));
            }
            case DISCOUNT_FEE_AMORTIZATION -> {
                balance.setRealizedIncomeFromDiscountFee(
                        balance.getRealizedIncomeFromDiscountFee().subtract(transaction.getTransactionAmount()));
            }
            case DISCOUNT_FEE_AMORTIZATION_ADJUSTMENT -> {
                balance.setRealizedIncomeFromDiscountFee(
                        balance.getRealizedIncomeFromDiscountFee().add(transaction.getTransactionAmount()));
            }
            case CHARGE_OFF, ACCRUAL -> {
            } // No-op

            default -> throw new IllegalStateException("Unsupported transaction type: " + transaction.getTransactionType());
        }

        this.balanceRepository.saveAndFlush(balance);
    }

    private void markReversed(final WorkingCapitalLoanTransaction txn) {
        txn.setReversed(true);
        txn.setReversedOnDate(DateUtils.getBusinessLocalDate());
        txn.setReversalExternalId(ExternalId.generate());
    }

    private void reverseTransaction(final WorkingCapitalLoanTransaction txn) {
        markReversed(txn);
        this.transactionRepository.save(txn);
        this.transactionRepository.flush();
    }

    private void reverseTransaction(final WorkingCapitalLoanTransaction txn, final ExternalId reversalExternalId) {
        markReversed(txn);
        txn.setReversalExternalId(reversalExternalId);
        this.transactionRepository.save(txn);
        this.transactionRepository.flush();
    }

    private void handleNote(WorkingCapitalLoan loan, JsonCommand command, Map<String, Object> changes) {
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

    private void reverseDiscountFeeAmortizationAdjustments(final WorkingCapitalLoan loan,
            final WorkingCapitalLoanTransaction discountAdjustment) {
        relationRepository.findAllByToTransactionAndFromTransactionReversedAndFromTransactionTransactionType(discountAdjustment, false,
                LoanTransactionType.DISCOUNT_FEE_AMORTIZATION_ADJUSTMENT).forEach(relation -> {
                    final WorkingCapitalLoanTransaction txn = relation.getFromTransaction();
                    reverseTransaction(txn);
                    accountingProcessor.postReversalJournalEntries(loan, txn);
                });
        // Realized income is recomputed from the (now-reversed) transactions by its single owner, not adjusted here.
        discountFeeAmortizationService.recalculateRealizedIncome(loan);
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
