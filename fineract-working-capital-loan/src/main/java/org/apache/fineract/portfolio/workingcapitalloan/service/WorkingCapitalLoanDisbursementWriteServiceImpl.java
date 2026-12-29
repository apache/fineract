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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanBalanceChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanDisbursalBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanStatusChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanUndoDisbursalBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanAccrualAdjustmentTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanDisbursalTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanDiscountFeeAdjustmentTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanDiscountFeeTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanUndoDisbursalTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotActiveException;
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
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanDisbursementDetails;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanEvent;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanLifecycleStateMachine;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanNote;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodPaymentRateChange;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionAllocation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelationRepository;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBalanceRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanChargeRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanNoteRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanPeriodPaymentRateChangeRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionAllocationRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.apache.fineract.portfolio.workingcapitalloan.serialization.WorkingCapitalLoanDataValidator;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class WorkingCapitalLoanDisbursementWriteServiceImpl implements WorkingCapitalLoanDisbursementWriteService {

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
    private final WorkingCapitalLoanBalanceUpdater balanceUpdater;
    private final WorkingCapitalLoanAmortizationScheduleWriteService amortizationScheduleWriteService;
    private final CodeValueRepository codeValueRepository;
    private final BusinessEventNotifierService businessEventNotifierService;
    private final WorkingCapitalLoanAccountingProcessor accountingProcessor;
    private final WorkingCapitalLoanTransactionRelationRepository relationRepository;
    private final WorkingCapitalLoanPeriodPaymentRateChangeRepository rateChangeRepository;
    private final WorkingCapitalLoanTransactionReprocessingService transactionReprocessingService;
    private final WorkingCapitalLoanAdjustTransactionEventPublisher adjustTransactionEventPublisher;
    private final WorkingCapitalLoanChargeRepository chargeRepository;
    private final WorkingCapitalLoanDelinquencyRangeScheduleService delinquencyRangeScheduleService;
    private final WorkingCapitalLoanDelinquencyClassificationService delinquencyClassificationService;
    private final WorkingCapitalLoanBreachScheduleService breachScheduleService;
    private final WorkingCapitalLoanTransactionProcessor transactionProcessor;
    private final WorkingCapitalLoanChargeAccrualService chargeAccrualService;

    @Transactional
    @Override
    public CommandProcessingResult disburseLoan(final Long loanId, final JsonCommand command) {
        final WorkingCapitalLoan loan = this.loanRepository.findById(loanId)
                .orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        context.validateAccessRights(loan.getOffice().getHierarchy());

        if (!this.stateMachine.canTransition(WorkingCapitalLoanEvent.LOAN_DISBURSED, loan)) {
            throw new PlatformApiDataValidationException("validation.msg.wc.loan.transition.not.allowed",
                    "Disbursement is not allowed from current status " + loan.getLoanStatus(), "loanStatus");
        }

        this.validator.validateDisbursement(command.json(), loan);

        final AppUser currentUser = this.context.getAuthenticatedUserIfPresent();

        final LocalDate actualDisbursementDate = command
                .localDateValueOfParameterNamed(WorkingCapitalLoanConstants.actualDisbursementDateParamName);
        final BigDecimal transactionAmount = this.fromApiJsonHelper
                .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.transactionAmountParamName, command.parsedJson());
        final Long classificationId = this.fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanConstants.classificationIdParamName,
                command.parsedJson());
        final CodeValue classification = classificationId != null
                ? this.codeValueRepository.findByCodeNameAndId(WorkingCapitalLoanConstants.DISBURSEMENT_CLASSIFICATION_CODE_NAME,
                        classificationId)
                : null;

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put(WorkingCapitalLoanConstants.actualDisbursementDateParamName, actualDisbursementDate);
        changes.put(WorkingCapitalLoanConstants.transactionAmountParamName, transactionAmount);
        changes.put(WorkingCapitalLoanConstants.classificationIdParamName, classificationId);
        final PaymentDetail paymentDetail = createAndPersistPaymentDetailFromCommand(command, changes);

        final LoanStatus oldStatus = loan.getLoanStatus();
        this.stateMachine.transition(WorkingCapitalLoanEvent.LOAN_DISBURSED, loan, actualDisbursementDate);

        if (!loan.getDisbursementDetails().isEmpty()) {
            loan.getDisbursementDetails().getFirst().setActualDisbursementDate(actualDisbursementDate);
            loan.getDisbursementDetails().getFirst().setActualAmount(transactionAmount);
            loan.getDisbursementDetails().getFirst().setDisbursedBy(currentUser);
        }

        // The active contractual principal becomes the amount actually disbursed.
        loan.getLoanProductRelatedDetails().setPrincipal(transactionAmount);

        // Discount amount (optional, can only be reduced per requirement)
        BigDecimal discount = null;
        if (!loan.getLoanProduct().getConfigurableAttributes().isDiscountDefaultOverridable()) {
            // if default discount is NOT overridable, then we set the approved discount value as default.
            if (loan.getLoanProductRelatedDetails().getDiscountApproved() != null) {
                discount = loan.getLoanProductRelatedDetails().getDiscountApproved();
            }
        } else if (command.parameterExists(WorkingCapitalLoanConstants.discountAmountParamName)) {
            discount = this.fromApiJsonHelper.extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.discountAmountParamName,
                    command.parsedJson());
            if (discount != null) {
                loan.getLoanProductRelatedDetails().setDiscount(discount);
                changes.put(WorkingCapitalLoanConstants.discountAmountParamName, discount);
            }
        }

        final ExternalId txnExternalId = this.externalIdFactory.createFromCommand(command,
                WorkingCapitalLoanConstants.externalIdParameterName);
        final WorkingCapitalLoanTransaction disbursementTransaction = WorkingCapitalLoanTransaction.disbursement(loan, transactionAmount,
                paymentDetail, actualDisbursementDate, txnExternalId, classification);
        this.transactionRepository.saveAndFlush(disbursementTransaction);
        businessEventNotifierService
                .notifyPostBusinessEvent(new WorkingCapitalLoanDisbursalTransactionBusinessEvent(disbursementTransaction, loan.getId()));

        final WorkingCapitalLoanTransactionAllocation allocation = WorkingCapitalLoanTransactionAllocation
                .forPrincipalAllocation(disbursementTransaction, transactionAmount);
        this.allocationRepository.saveAndFlush(allocation);

        Long discountTransactionId = null;
        ExternalId discountTxnExternalId = null;

        if (discount != null && discount.compareTo(BigDecimal.ZERO) > 0) {
            final ExternalId discountExternalId = externalIdFactory.createFromCommand(command,
                    WorkingCapitalLoanConstants.discountExternalIdParameterName);
            final WorkingCapitalLoanTransaction discountTransaction = createAndPersistDiscountFeeTransaction(loan, disbursementTransaction,
                    discountExternalId, discount, actualDisbursementDate, null, null);
            discountTransactionId = discountTransaction.getId();
            discountTxnExternalId = discountTransaction.getExternalId();
        }
        updateBalanceOnDisburse(loan, transactionAmount);
        amortizationScheduleWriteService.generateAndSaveAmortizationScheduleOnDisbursement(loan, transactionAmount, actualDisbursementDate);
        generateInitialDelinquencyAndBreachPeriods(loan);
        // A disbursement backdated past the end of the starting period leaves periods that have already ended: they are
        // generated and evaluated now, so the classification below sees the same schedule the next COB would.
        final WorkingCapitalLoanDelinquencyClassificationMode delinquencyClassification = delinquencyRangeScheduleService
                .reprocessSchedulePeriodsIfAnyEnded(loan);

        accountingProcessor.postJournalEntries(loan, disbursementTransaction, allocation, false);

        this.loanRepository.saveAndFlush(loan);
        changes.put("status", loan.getLoanStatus());
        handleNote(loan, command, changes);
        // Classified after the status transition and the loan save, as on every other transaction. It only has
        // work to do on a backdated disbursement: the ended periods are tagged now rather than at the next COB.
        delinquencyClassificationService.classifyDelinquencyOnFinalState(loan, delinquencyClassification);

        businessEventNotifierService.notifyPostBusinessEvent(new WorkingCapitalLoanDisbursalBusinessEvent(loan));
        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, oldStatus);

        log.debug("Working capital loan {} disbursed by user {}", loanId, currentUser != null ? currentUser.getId() : "system");

        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withLoanId(loanId).withLoanExternalId(loan.getExternalId()).withEntityId(disbursementTransaction.getId()) //
                .withEntityExternalId(disbursementTransaction.getExternalId()) //
                .withSubEntityId(discountTransactionId) //
                .withSubEntityExternalId(discountTxnExternalId) //
                .withOfficeId(loan.getOfficeId()) //
                .withClientId(loan.getClientId()) //
                .withLoanId(loanId) //
                .with(changes) //
                .build();
    }

    @Override
    public CommandProcessingResult undoDisbursal(final Long loanId, final JsonCommand command) {
        final WorkingCapitalLoan loan = this.loanRepository.findById(loanId)
                .orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        context.validateAccessRights(loan.getOffice().getHierarchy());

        this.validator.validateUndoDisbursal(command.json());

        if (loan.getClient() != null && loan.getClient().isNotActive()) {
            throw new ClientNotActiveException(loan.getClient().getId());
        }

        ensureUndoDisbursalAllowed(loan);

        final LoanStatus oldStatus = loan.getLoanStatus();
        this.stateMachine.transition(WorkingCapitalLoanEvent.LOAN_DISBURSAL_UNDO, loan, DateUtils.getBusinessLocalDate());

        final WorkingCapitalLoanTransaction reversedTransaction = reverseDisbursementTransactions(loan);
        businessEventNotifierService
                .notifyPostBusinessEvent(new WorkingCapitalLoanUndoDisbursalTransactionBusinessEvent(reversedTransaction, loan.getId()));

        if (loan.getDisbursementDetails() != null) {
            for (WorkingCapitalLoanDisbursementDetails detail : loan.getDisbursementDetails()) {
                if (detail.getActualDisbursementDate() != null) {
                    detail.setActualDisbursementDate(null);
                    detail.setActualAmount(null);
                    detail.setDisbursedBy(null);
                }
            }
        }
        loan.getLoanProductRelatedDetails().setDiscount(null);
        // Nothing is disbursed any more, so the active contractual principal falls back to the approved one.
        loan.getLoanProductRelatedDetails().setPrincipal(loan.getApprovedPrincipal());
        resetToApprovedState(loan);

        this.loanRepository.saveAndFlush(loan);

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("status", loan.getLoanStatus());
        changes.put(WorkingCapitalLoanConstants.actualDisbursementDateParamName, null);
        changes.put("actualAmount", null);
        handleNote(loan, command, changes);

        businessEventNotifierService.notifyPostBusinessEvent(new WorkingCapitalLoanUndoDisbursalBusinessEvent(loan));
        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, oldStatus);

        log.debug("Working capital loan {} disbursal undone", loanId);

        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withEntityId(loanId) //
                .withEntityExternalId(loan.getExternalId()) //
                .withLoanId(loanId) //
                .with(changes) //
                .build();
    }

    @Override
    public CommandProcessingResult makeDiscountFee(final Long loanId, final JsonCommand command) {
        final WorkingCapitalLoan loan = loanRepository.findById(loanId).orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        context.validateAccessRights(loan.getOffice().getHierarchy());
        validator.validateRelatedResourceIdIsPositiveNumber(command.parsedJson());
        validator.validateRelatedExternalResourceId(command.parsedJson());
        return processDiscountFee(loan, relatedTransactionFromBody(command), command);
    }

    @Override
    public CommandProcessingResult makeDiscountFeeForDisbursement(final Long loanId, final Long disbursementTransactionId,
            final JsonCommand command) {
        final WorkingCapitalLoan loan = loanRepository.findById(loanId).orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        context.validateAccessRights(loan.getOffice().getHierarchy());
        validator.validateRelatedResourceIsNotInBody(command.parsedJson());
        return processDiscountFee(loan,
                new TransactionReference(disbursementTransactionId, ExternalId.empty(), WorkingCapitalLoanConstants.transactionIdParamName),
                command);
    }

    @Override
    public CommandProcessingResult makeDiscountFeeAdjustment(final Long loanId, final JsonCommand command) {
        final WorkingCapitalLoan loan = loanRepository.findById(loanId).orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        context.validateAccessRights(loan.getOffice().getHierarchy());
        validator.validateRelatedResourceIdIsPositiveNumber(command.parsedJson());
        validator.validateRelatedExternalResourceId(command.parsedJson());
        return processDiscountFeeAdjustment(loan, relatedTransactionFromBody(command), command);
    }

    @Override
    public CommandProcessingResult makeDiscountFeeAdjustmentForDiscountFee(final Long loanId, final Long discountFeeTransactionId,
            final JsonCommand command) {
        final WorkingCapitalLoan loan = loanRepository.findById(loanId).orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        context.validateAccessRights(loan.getOffice().getHierarchy());
        validator.validateRelatedResourceIsNotInBody(command.parsedJson());
        return processDiscountFeeAdjustment(loan,
                new TransactionReference(discountFeeTransactionId, ExternalId.empty(), WorkingCapitalLoanConstants.transactionIdParamName),
                command);
    }

    WorkingCapitalLoanTransaction resolveRelatedDisbursementTransaction(final Long loanId, final TransactionReference reference,
            final LocalDate requestedTransactionDate) {
        if (reference.isMissing() && requestedTransactionDate == null) {
            throw new PlatformApiDataValidationException("validation.msg.wc.loan.related.resource.id.required",
                    "Related disbursement transaction ID, external ID or transaction date is required for discount fee transaction",
                    reference.paramName());
        }
        final WorkingCapitalLoanTransaction relatedDisbursementTransaction = reference.isMissing()
                ? findActiveDisbursementTransactionOn(loanId, requestedTransactionDate)
                : findRelatedDisbursementTransaction(loanId, reference);
        if (requestedTransactionDate != null
                && !DateUtils.isEqual(requestedTransactionDate, relatedDisbursementTransaction.getTransactionDate())) {
            throw new PlatformApiDataValidationException("validation.msg.wc.loan.transaction.date.must.be.equal.disbursement.date",
                    "Discount fee transaction date must be equal to the disbursement date",
                    WorkingCapitalLoanConstants.transactionDateParamName);
        }
        return relatedDisbursementTransaction;
    }

    private void saveNewTransactionRelation(WorkingCapitalLoanTransaction fromTxn, WorkingCapitalLoanTransaction toTxn,
            LoanTransactionRelationTypeEnum relationType) {
        WorkingCapitalLoanTransactionRelation relation = new WorkingCapitalLoanTransactionRelation(fromTxn, toTxn, relationType);
        fromTxn.getLoanTransactionRelations().add(relation);
        transactionRepository.saveAndFlush(fromTxn);
    }

    private WorkingCapitalLoanTransaction createAndPersistDiscountFeeTransaction(final WorkingCapitalLoan loan,
            final WorkingCapitalLoanTransaction disbursementTransaction, ExternalId txnExternalId, BigDecimal amount,
            LocalDate transactionDate, CodeValue classification, PaymentDetail paymentDetail) {
        if (amount != null) {
            loan.getLoanProductRelatedDetails().setDiscount(amount);
        }

        WorkingCapitalLoanTransaction discountTransaction = WorkingCapitalLoanTransaction.discountFee(loan, txnExternalId, amount,
                transactionDate, classification, paymentDetail);

        saveNewTransactionRelation(discountTransaction, disbursementTransaction, LoanTransactionRelationTypeEnum.RELATED);

        final WorkingCapitalLoanTransactionAllocation allocation = WorkingCapitalLoanTransactionAllocation
                .forDisbursementDiscount(discountTransaction, amount);
        allocationRepository.saveAndFlush(allocation);

        amortizationScheduleWriteService.applyDiscountFeeAdjustment(loan);

        accountingProcessor.postJournalEntriesForDiscountFee(loan, discountTransaction);

        businessEventNotifierService
                .notifyPostBusinessEvent(new WorkingCapitalLoanDiscountFeeTransactionBusinessEvent(discountTransaction));
        return discountTransaction;
    }

    private TransactionReference relatedTransactionFromBody(final JsonCommand command) {
        final ExternalId externalId = ExternalIdFactory.produce(
                fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanConstants.relatedExternalResourceIdParamName, command.parsedJson()));
        final Long transactionId = fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanConstants.relatedResourceIdParamName,
                command.parsedJson());
        final String paramName = externalId.isEmpty() ? WorkingCapitalLoanConstants.relatedResourceIdParamName
                : WorkingCapitalLoanConstants.relatedExternalResourceIdParamName;
        return new TransactionReference(transactionId, externalId, paramName);
    }

    private Optional<WorkingCapitalLoanTransaction> findRelatedTransaction(final TransactionReference reference, final Long loanId) {
        return reference.externalId().isEmpty() ? transactionRepository.findByIdAndWcLoan_Id(reference.transactionId(), loanId)
                : transactionRepository.findByWcLoan_IdAndExternalId(loanId, reference.externalId());
    }

    private CommandProcessingResult processDiscountFee(final WorkingCapitalLoan loan, final TransactionReference reference,
            final JsonCommand command) {
        final Long loanId = loan.getId();

        BigDecimal amount = fromApiJsonHelper.extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.transactionAmountParamName,
                command.parsedJson());
        if (amount == null) {
            amount = loan.getLoanProductRelatedDetails().getDiscount();
        }
        final String note = this.fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanConstants.noteParamName, command.parsedJson());

        if (loan.isChargedOff()) {
            throw new GeneralPlatformDomainRuleException("error.msg.wc.loan.is.charged.off",
                    "Discount fee on Working Capital Loan " + loanId + " is not allowed. The loan is charged off.", loanId);
        }

        validator.validateDiscountTransaction(loan, command.json(), amount, note);

        if (!loan.isOpen()) {
            throw new PlatformApiDataValidationException("validation.msg.wc.loan.transition.not.allowed",
                    "Add discount is allowed only for disbursed (active) loans", "loanStatus");
        }

        final LocalDate requestedTransactionDate = command
                .localDateValueOfParameterNamed(WorkingCapitalLoanConstants.transactionDateParamName);
        final WorkingCapitalLoanTransaction relatedDisbursementTransaction = resolveRelatedDisbursementTransaction(loanId, reference,
                requestedTransactionDate);

        // Loan-scoped, not disbursement-scoped: the discount, the amortization schedule and the unrealized income are
        // all held on the loan, so a second discount fee against any disbursement would desynchronize them for good.
        final boolean alreadyHasDiscount = !transactionRepository.findActiveByTypeOrderByIdDesc(loanId, LoanTransactionType.DISCOUNT_FEE)
                .isEmpty();
        if (alreadyHasDiscount) {
            throw new PlatformApiDataValidationException("validation.msg.wc.loan.discount.already.set.before.disbursement",
                    "Discount was already set before disbursement and cannot be added again",
                    WorkingCapitalLoanConstants.discountAmountParamName);
        }

        final Long classificationId = fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanConstants.classificationIdParamName,
                command.parsedJson());
        final CodeValue classification = classificationId != null ? Optional
                .ofNullable(codeValueRepository.findByCodeNameAndId(WorkingCapitalLoanConstants.DISCOUNT_FEE_CLASSIFICATION_CODE_NAME,
                        classificationId))
                .orElseThrow(() -> new PlatformApiDataValidationException("validation.msg.wc.loan.classification.not.found",
                        "Classification with ID " + classificationId + " not found", "classificationId"))
                : null;

        final Map<String, Object> changes = new LinkedHashMap<>();

        final ExternalId txnExternalId = externalIdFactory.createFromCommand(command, WorkingCapitalLoanConstants.externalIdParameterName);
        final PaymentDetail paymentDetail = createAndPersistPaymentDetailFromCommand(command, changes);
        handleNote(loan, command, changes);

        changes.put(WorkingCapitalLoanConstants.transactionAmountParamName, amount);
        changes.put(WorkingCapitalLoanConstants.relatedResourceIdParamName, relatedDisbursementTransaction.getId());
        changes.put(WorkingCapitalLoanConstants.transactionDateParamName, relatedDisbursementTransaction.getTransactionDate());
        changes.put(WorkingCapitalLoanConstants.transactionTypeParamName, LoanTransactionType.DISCOUNT_FEE);
        changes.put(WorkingCapitalLoanConstants.externalIdParameterName, txnExternalId);
        changes.put(WorkingCapitalLoanConstants.classificationIdParamName, classificationId);

        WorkingCapitalLoanTransaction discountTransaction = createAndPersistDiscountFeeTransaction(loan, relatedDisbursementTransaction,
                txnExternalId, amount, relatedDisbursementTransaction.getTransactionDate(), classification, paymentDetail);

        updateBalanceForDiscountChange(loan, amount, false);
        delinquencyRangeScheduleService.recalculateBaseExpectedAmount(loan);
        // The principal change moves the remaining-balance cap, so the delinquency schedule must be re-derived.
        final WorkingCapitalLoanDelinquencyClassificationMode delinquencyClassification = delinquencyRangeScheduleService
                .reprocessSchedulePeriods(loan);
        breachScheduleService.syncPeriodsWithChargebacksAfterMaturity(loan);
        breachScheduleService.recalculateMinimumPayment(loan);
        loanRepository.saveAndFlush(loan);
        delinquencyClassificationService.classifyDelinquencyOnFinalState(loan, delinquencyClassification);

        notifyBalanceChanged(loan);

        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(discountTransaction.getId())
                .withEntityExternalId(discountTransaction.getExternalId()).withOfficeId(loan.getOfficeId()).withClientId(loan.getClientId())
                .withLoanId(loanId).with(changes).build();
    }

    private WorkingCapitalLoanTransaction findActiveDisbursementTransactionOn(final Long loanId, final LocalDate transactionDate) {
        return transactionRepository.findActiveByTypeAndTransactionDate(loanId, LoanTransactionType.DISBURSEMENT, transactionDate)
                .orElseThrow(() -> new PlatformApiDataValidationException("validation.msg.wc.loan.disbursement.transaction.not.found",
                        "No active disbursement transaction on the transaction date",
                        WorkingCapitalLoanConstants.transactionDateParamName));
    }

    private WorkingCapitalLoanTransaction findRelatedDisbursementTransaction(final Long loanId, final TransactionReference reference) {
        final WorkingCapitalLoanTransaction relatedDisbursementTransaction = findRelatedTransaction(reference, loanId)
                .orElseThrow(() -> new PlatformApiDataValidationException("validation.msg.wc.loan.disbursement.transaction.not.found",
                        "Disbursement transaction not found", reference.paramName()));
        if (!relatedDisbursementTransaction.getTypeOf().isDisbursement() || relatedDisbursementTransaction.isReversed()) {
            throw new PlatformApiDataValidationException("validation.msg.wc.loan.disbursement.transaction.invalid",
                    "Related transaction must be an active disbursement transaction of the same loan", reference.paramName());
        }
        return relatedDisbursementTransaction;
    }

    private CommandProcessingResult processDiscountFeeAdjustment(final WorkingCapitalLoan loan, final TransactionReference reference,
            final JsonCommand command) {
        final Long loanId = loan.getId();
        if (reference.isMissing()) {
            throw new PlatformApiDataValidationException("validation.msg.wc.loan.related.resource.id.required",
                    "Related discount transaction ID or external ID is required for discount fee adjustment", reference.paramName());
        }
        final WorkingCapitalLoanTransaction relatedDiscountTransaction = findRelatedTransaction(reference, loanId)
                .orElseThrow(() -> new PlatformApiDataValidationException("validation.msg.wc.loan.discount.transaction.not.found",
                        "Discount transaction not found", reference.paramName()));
        if (!relatedDiscountTransaction.getTypeOf().isDiscountFee() || relatedDiscountTransaction.isReversed()) {
            throw new PlatformApiDataValidationException("validation.msg.wc.loan.discount.transaction.invalid",
                    "Related transaction must be an active discount fee transaction", reference.paramName());
        }
        final BigDecimal amount = fromApiJsonHelper.extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.transactionAmountParamName,
                command.parsedJson());
        final BigDecimal totalAdjusted = relationRepository
                .findAllByToTransactionAndFromTransactionReversedAndFromTransactionTransactionType(relatedDiscountTransaction, false,
                        LoanTransactionType.DISCOUNT_FEE_ADJUSTMENT)
                .stream().map(relation -> relation.getFromTransaction().getTransactionAmount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        final BigDecimal remainingDiscountAmount = relatedDiscountTransaction.getTransactionAmount().subtract(totalAdjusted);

        final LocalDate requestedTransactionDate = command
                .localDateValueOfParameterNamed(WorkingCapitalLoanConstants.transactionDateParamName);
        final LocalDate transactionDate = requestedTransactionDate != null ? requestedTransactionDate
                : relatedDiscountTransaction.getTransactionDate();
        // Charge-off is a terminal write-off: a discount-fee adjustment dated on or after the charge-off date is
        // rejected. Only a backdated adjustment (before the charge-off date) is allowed, since it corrects something
        // that happened before the loan was written off -- the charge-off's final amortization is restated below to
        // account for it.
        if (loan.isChargedOff() && loan.getChargedOffOnDate() != null && !transactionDate.isBefore(loan.getChargedOffOnDate())) {
            throw new GeneralPlatformDomainRuleException("error.msg.wc.loan.is.charged.off",
                    "Discount fee adjustment on Working Capital Loan " + loanId
                            + " is not allowed on or after the charge-off date. The loan is charged off.",
                    loanId);
        }
        validator.validateDiscountAdjustmentTransaction(loan, command.json(), amount, relatedDiscountTransaction, remainingDiscountAmount,
                transactionDate);
        final Long classificationId = command.longValueOfParameterNamed(WorkingCapitalLoanConstants.classificationIdParamName);
        final CodeValue classification = classificationId != null ? Optional
                .ofNullable(codeValueRepository.findByCodeNameAndId(WorkingCapitalLoanConstants.DISCOUNT_FEE_CLASSIFICATION_CODE_NAME,
                        classificationId))
                .orElseThrow(() -> new PlatformApiDataValidationException("validation.msg.wc.loan.classification.not.found",
                        "Classification with ID " + classificationId + " not found", "classificationId"))
                : null;
        final ExternalId txnExternalId = externalIdFactory.createFromCommand(command, WorkingCapitalLoanConstants.externalIdParameterName);
        final Map<String, Object> changes = new LinkedHashMap<>();
        final PaymentDetail paymentDetail = createAndPersistPaymentDetailFromCommand(command, changes);
        final WorkingCapitalLoanTransaction adjustmentTransaction = WorkingCapitalLoanTransaction.discountFeeAdjustment(loan, txnExternalId,
                amount, transactionDate, classification, paymentDetail);
        transactionRepository.saveAndFlush(adjustmentTransaction);
        saveNewTransactionRelation(adjustmentTransaction, relatedDiscountTransaction, LoanTransactionRelationTypeEnum.RELATED);
        allocationRepository.saveAndFlush(WorkingCapitalLoanTransactionAllocation.forDiscountFeeAdjustment(adjustmentTransaction, amount));

        accountingProcessor.postJournalEntriesForDiscountFeeAdjustment(loan, adjustmentTransaction);

        if (loan.getLoanProductRelatedDetails() == null) {
            throw new PlatformApiDataValidationException("validation.msg.wc.loan.discount.not.available",
                    "Discount adjustment is not available when loan product details are missing", "loanProductRelatedDetails");
        }
        final BigDecimal currentDiscount = loan.getLoanProductRelatedDetails().getDiscount();
        loan.getLoanProductRelatedDetails()
                .setDiscount((currentDiscount != null ? currentDiscount : BigDecimal.ZERO).subtract(amount).max(BigDecimal.ZERO));

        amortizationScheduleWriteService.applyDiscountFeeAdjustment(loan);
        updateBalanceForDiscountChange(loan, amount, true);

        // Backdated adjustment on an already charged-off loan (validated above to predate the charge-off): reprocess
        // to replay the charge-off's final lump-sum amortization against the reduced discount pool, the same way a
        // backdated repayment reprocess replays the charge-off transaction itself.
        // if the loan has active charges, then reprocess is mandatory to properly allocate transactions
        // if the loan has an overpayment amount, then partial reprocess is mandatory to properly allocate transactions
        // to overpayment
        final List<WorkingCapitalLoanCharge> charges = chargeRepository.findByLoanIdAndActiveTrueOrderByDueDateAscIdAsc(loanId);
        if (!charges.isEmpty() || loan.isChargedOff()
                || (loan.getBalance() != null && MathUtil.isGreaterThanZero(loan.getBalance().getOverpaymentAmount()))) {
            transactionReprocessingService.reprocessTransactions(loan);
        }
        // The principal change moves the remaining-balance cap, so the delinquency schedule must be re-derived from the
        // balance the replay above leaves behind.
        final WorkingCapitalLoanDelinquencyClassificationMode delinquencyClassification = delinquencyRangeScheduleService
                .reprocessSchedulePeriods(loan);
        breachScheduleService.syncPeriodsWithChargebacksAfterMaturity(loan);

        final LoanStatus oldStatus = loan.getLoanStatus();

        stateMachine.determineAndTransition(loan, transactionDate);
        transactionProcessor.recalculateOverpaidOnDate(loan, adjustmentTransaction);
        transactionProcessor.recalculateSettlementDates(loan);
        transactionProcessor.triggerInlineAmortizationIfLoanClosed(loan, transactionDate);
        // A discount-fee adjustment can pay down principal and close the loan, so accrue any pending charge income.
        chargeAccrualService.accrueOnClosure(loan, transactionProcessor.closureIncomeDate(loan, transactionDate));
        changes.put("status", loan.getLoanStatus());

        loanRepository.saveAndFlush(loan);

        final String noteText = command.stringValueOfParameterNamed(WorkingCapitalLoanConstants.noteParamName);
        createNote(noteText, loan);
        changes.put(WorkingCapitalLoanConstants.transactionAmountParamName, amount);
        changes.put(WorkingCapitalLoanConstants.relatedResourceIdParamName, relatedDiscountTransaction.getId());
        changes.put(WorkingCapitalLoanConstants.transactionDateParamName, transactionDate);
        changes.put(WorkingCapitalLoanConstants.transactionTypeParamName, LoanTransactionType.DISCOUNT_FEE_ADJUSTMENT);
        changes.put(WorkingCapitalLoanConstants.classificationIdParamName, classificationId);
        if (StringUtils.isNotBlank(noteText)) {
            changes.put(WorkingCapitalLoanConstants.noteParamName, noteText);
        }
        delinquencyClassificationService.classifyDelinquencyOnFinalState(loan, delinquencyClassification);
        businessEventNotifierService
                .notifyPostBusinessEvent(new WorkingCapitalLoanDiscountFeeAdjustmentTransactionBusinessEvent(adjustmentTransaction));
        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, oldStatus);
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(adjustmentTransaction.getId())
                .withEntityExternalId(adjustmentTransaction.getExternalId()).withSubEntityId(relatedDiscountTransaction.getId())
                .withSubEntityExternalId(relatedDiscountTransaction.getExternalId()).withOfficeId(loan.getOfficeId())
                .withClientId(loan.getClientId()).withLoanId(loanId).with(changes).build();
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

    private void generateInitialDelinquencyAndBreachPeriods(final WorkingCapitalLoan loan) {
        if (!delinquencyRangeScheduleService.hasSchedule(loan.getId())) {
            delinquencyRangeScheduleService.generateInitialPeriod(loan);
        }
        if (!breachScheduleService.hasSchedule(loan.getId())) {
            breachScheduleService.generateInitialPeriod(loan);
        }
    }

    private void updateBalanceOnDisburse(final WorkingCapitalLoan loan, final BigDecimal disbursedAmount) {
        final WorkingCapitalLoanBalance balance = this.balanceRepository.findByWcLoan_Id(loan.getId())
                .orElseGet(() -> WorkingCapitalLoanBalance.createFor(loan));
        balance.applyDisbursement(disbursedAmount);
        this.balanceRepository.saveAndFlush(balance);
    }

    private void updateBalanceForDiscountChange(final WorkingCapitalLoan loan, final BigDecimal discountAmount,
            final boolean isAdjustment) {
        final WorkingCapitalLoanBalance balance = this.balanceRepository.findByWcLoan_Id(loan.getId())
                .orElseGet(() -> WorkingCapitalLoanBalance.createFor(loan));
        this.balanceUpdater.applyDiscountChange(balance, discountAmount, isAdjustment);
        this.balanceRepository.saveAndFlush(balance);
    }

    private WorkingCapitalLoanTransaction reverseDisbursementTransactions(final WorkingCapitalLoan loan) {
        final List<WorkingCapitalLoanTransaction> transactions = this.transactionRepository
                .findByWcLoan_IdOrderByTransactionDateAscIdAsc(loan.getId());
        final List<WorkingCapitalLoanTransaction> activeDisbursements = transactions.stream()
                .filter(txn -> txn.getTypeOf() == LoanTransactionType.DISBURSEMENT && !txn.isReversed()).toList();
        if (activeDisbursements.isEmpty()) {
            throw new PlatformApiDataValidationException("validation.msg.wc.loan.undo.disbursal.not.allowed",
                    "Undo disbursal is not allowed when there is no active disbursement transaction", "loanId");
        }
        if (activeDisbursements.size() > 1) {
            throw new PlatformApiDataValidationException("validation.msg.wc.loan.undo.disbursal.not.allowed",
                    "Multiple active disbursement transactions found while only single disbursement is supported", "loanId");
        }
        final WorkingCapitalLoanTransaction txn = activeDisbursements.getFirst();

        // Only the still-live transactions are reversed: one undone earlier keeps its own reversal date and external
        // id, and its journal entries are already cancelled. Each reversal also backs its journal entries out, so the
        // discount fee (and adjustments), amortization (and adjustments) and charge accruals leave the ledger together
        // with the disbursement.
        final List<WorkingCapitalLoanTransaction> reversedTransactions = new ArrayList<>();
        for (final WorkingCapitalLoanTransaction transaction : transactions) {
            if (transaction.isReversed()) {
                continue;
            }
            markReversed(transaction);
            accountingProcessor.postReversalJournalEntries(loan, transaction);
            reversedTransactions.add(transaction);
        }

        this.transactionRepository.saveAll(reversedTransactions);
        this.transactionRepository.flush();

        // The disbursement's own reversal is announced by the caller's undo disbursal transaction event.
        for (final WorkingCapitalLoanTransaction reversed : reversedTransactions) {
            if (reversed.getTypeOf() == LoanTransactionType.ACCRUAL) {
                businessEventNotifierService
                        .notifyPostBusinessEvent(new WorkingCapitalLoanAccrualAdjustmentTransactionBusinessEvent(reversed, loan.getId()));
            } else if (reversed.getTypeOf() != LoanTransactionType.DISBURSEMENT) {
                adjustTransactionEventPublisher.publishReversal(loan.getId(), reversed);
            }
        }
        return txn;
    }

    private void resetToApprovedState(final WorkingCapitalLoan loan) {
        delinquencyRangeScheduleService.deleteScheduleAndActions(loan.getId());
        breachScheduleService.deleteScheduleAndActions(loan.getId());
        reverseRateChanges(loan);
        deactivateCharges(loan);
        replaceBalance(loan);
        amortizationScheduleWriteService.regenerateAmortizationScheduleOnUndoDisbursal(loan);
    }

    private void deactivateCharges(final WorkingCapitalLoan loan) {
        final List<WorkingCapitalLoanCharge> charges = chargeRepository.findByLoanIdAndActiveTrueOrderByDueDateAscIdAsc(loan.getId());
        charges.forEach(charge -> charge.setActive(false));
        chargeRepository.saveAll(charges);
    }

    private void replaceBalance(final WorkingCapitalLoan loan) {
        final WorkingCapitalLoanBalance staleBalance = loan.getBalance();
        if (staleBalance != null) {
            loan.setBalance(null);
            balanceRepository.delete(staleBalance);
            balanceRepository.flush();
        }
        final WorkingCapitalLoanBalance freshBalance = WorkingCapitalLoanBalance.createFor(loan);
        loan.setBalance(freshBalance);
        balanceRepository.saveAndFlush(freshBalance);
    }

    private void ensureUndoDisbursalAllowed(final WorkingCapitalLoan loan) {
        final List<WorkingCapitalLoanTransaction> transactions = this.transactionRepository
                .findByWcLoan_IdOrderByTransactionDateAscIdAsc(loan.getId());

        for (WorkingCapitalLoanTransaction txn : transactions) {
            if (txn.isReversed()) {
                continue;
            }
            if (txn.getTypeOf() != LoanTransactionType.DISBURSEMENT && txn.getTypeOf() != LoanTransactionType.DISCOUNT_FEE
                    && txn.getTypeOf() != LoanTransactionType.DISCOUNT_FEE_ADJUSTMENT
                    && txn.getTypeOf() != LoanTransactionType.DISCOUNT_FEE_AMORTIZATION
                    && txn.getTypeOf() != LoanTransactionType.DISCOUNT_FEE_AMORTIZATION_ADJUSTMENT
                    && txn.getTypeOf() != LoanTransactionType.ACCRUAL) {
                throw new PlatformApiDataValidationException("validation.msg.wc.loan.undo.disbursal.not.allowed",
                        "Undo disbursal is not allowed when there are other monetary transactions on the loan", "loanId");
            }
        }
    }

    private void reverseRateChanges(final WorkingCapitalLoan loan) {
        final List<WorkingCapitalLoanPeriodPaymentRateChange> activeChanges = rateChangeRepository
                .findByWorkingCapitalLoanIdAndReversedFalse(loan.getId());
        if (activeChanges.isEmpty()) {
            return;
        }
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        activeChanges.forEach(change -> change.reverse(businessDate));
        rateChangeRepository.saveAll(activeChanges);
    }

    private void markReversed(final WorkingCapitalLoanTransaction txn) {
        txn.setReversed(true);
        txn.setReversedOnDate(DateUtils.getBusinessLocalDate());
        txn.setReversalExternalId(ExternalId.generate());
    }

    private void handleNote(WorkingCapitalLoan loan, JsonCommand command, Map<String, Object> changes) {
        final String noteText = command.stringValueOfParameterNamed(WorkingCapitalLoanConstants.noteParamName);
        if (StringUtils.isNotBlank(noteText)) {
            changes.put(WorkingCapitalLoanConstants.noteParamName, noteText);
            createNote(noteText, loan);
        }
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
