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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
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
import org.apache.fineract.infrastructure.event.business.domain.BusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanApprovedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanBalanceChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanDisbursalBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanPeriodPaymentRateChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanRejectedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanStatusChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanUndoApprovalBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanUndoDisbursalBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanAccrualAdjustmentTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanChargebackTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanCreditBalanceRefundTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanDisbursalTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanDiscountFeeAdjustmentTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanDiscountFeeTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanGoodwillCreditTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanPayoutRefundTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanRepaymentTransactionBusinessEvent;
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
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel.RateChangeSolve;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBalance;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanCharge;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanChargeWaiverDomainService;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanDisbursementDetails;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanEvent;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanLifecycleStateMachine;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanNote;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodPaymentRateChange;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodPaymentRateHistoryHelper;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionAllocation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionFinder;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelationRepository;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanTransactionAlreadyUndoneByExternalIdException;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanTransactionNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBalanceRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanChargePaidByRepository;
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
public class WorkingCapitalLoanWritePlatformServiceImpl implements WorkingCapitalLoanWritePlatformService {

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
    private final WorkingCapitalLoanRecoveryPaymentWriteService recoveryPaymentWriteService;
    private final WorkingCapitalLoanAmortizationScheduleWriteService amortizationScheduleWriteService;
    private final CodeValueRepository codeValueRepository;
    private final BusinessEventNotifierService businessEventNotifierService;
    private final WorkingCapitalLoanAccountingProcessor accountingProcessor;
    private final WorkingCapitalLoanTransactionRelationRepository relationRepository;
    private final WorkingCapitalLoanPeriodPaymentRateChangeRepository rateChangeRepository;
    private final WorkingCapitalLoanDiscountFeeAmortizationService discountFeeAmortizationService;
    private final WorkingCapitalLoanTransactionReprocessingService transactionReprocessingService;
    private final WorkingCapitalLoanAdjustTransactionEventPublisher adjustTransactionEventPublisher;
    private final WorkingCapitalLoanChargeRepository chargeRepository;
    private final WorkingCapitalLoanChargePaidByRepository chargePaidByRepository;
    private final WorkingCapitalLoanChargebackAllocator chargebackAllocator;
    private final WorkingCapitalLoanDelinquencyRangeScheduleService delinquencyRangeScheduleService;
    private final WorkingCapitalLoanDelinquencyClassificationService delinquencyClassificationService;
    private final WorkingCapitalLoanBreachScheduleService breachScheduleService;
    private final WorkingCapitalLoanTransactionProcessor transactionProcessor;
    private final WorkingCapitalLoanChargeAccrualService chargeAccrualService;
    private final WorkingCapitalLoanTransactionFinder transactionFinder;
    private final WorkingCapitalLoanChargeWaiverDomainService chargeWaiverDomainService;
    private final WorkingCapitalLoanChargeWritePlatformService chargeWritePlatformService;

    @Override
    public CommandProcessingResult approveApplication(final Long loanId, final JsonCommand command) {
        final WorkingCapitalLoan loan = this.loanRepository.findById(loanId)
                .orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));

        this.validator.validateApproval(command.json(), loan);

        final AppUser currentUser = this.context.authenticatedUser();

        // Approved date
        final LocalDate approvedOnDate = command.localDateValueOfParameterNamed(WorkingCapitalLoanConstants.approvedOnDateParamName);

        final LoanStatus oldStatus = loan.getLoanStatus();
        this.stateMachine.transition(WorkingCapitalLoanEvent.LOAN_APPROVED, loan, approvedOnDate);

        loan.setApprovedOnDate(approvedOnDate);
        loan.setApprovedBy(currentUser);

        // Principal amount (optional, defaults to proposed)
        if (command.parameterExists(WorkingCapitalLoanConstants.approvedLoanAmountParamName)) {
            final BigDecimal approvedAmount = this.fromApiJsonHelper
                    .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.approvedLoanAmountParamName, command.parsedJson());
            if (approvedAmount != null) {
                loan.setApprovedPrincipal(approvedAmount);
            }
        }
        if (loan.getApprovedPrincipal() == null || loan.getApprovedPrincipal().compareTo(BigDecimal.ZERO) <= 0) {
            loan.setApprovedPrincipal(loan.getProposedPrincipal());
        }

        // Expected disbursement date (mandatory, validated)
        final LocalDate expectedDisbursementDate = command
                .localDateValueOfParameterNamed(WorkingCapitalLoanConstants.expectedDisbursementDateParamName);
        if (expectedDisbursementDate != null && !loan.getDisbursementDetails().isEmpty()) {
            loan.getDisbursementDetails().getFirst().setExpectedDisbursementDate(expectedDisbursementDate);
        }

        // Discount amount (optional, can only be reduced per requirement)
        if (command.parameterExists(WorkingCapitalLoanConstants.discountAmountParamName)) {
            final BigDecimal discount = this.fromApiJsonHelper
                    .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.discountAmountParamName, command.parsedJson());
            loan.getLoanProductRelatedDetails().setDiscountApproved(discount);
        } else if (!loan.getLoanProduct().getConfigurableAttributes().isDiscountDefaultOverridable()) {
            loan.getLoanProductRelatedDetails().setDiscountApproved(loan.getLoanProductRelatedDetails().getDiscountProposed());
        }

        // Keep first tranche expected amount aligned with approved principal (submit stores proposed principal only).
        if (!loan.getDisbursementDetails().isEmpty()) {
            loan.getDisbursementDetails().getFirst().setExpectedAmount(loan.getApprovedPrincipal());
        }

        // The active contractual principal follows the approved amount from approval onwards.
        loan.getLoanProductRelatedDetails().setPrincipal(loan.getApprovedPrincipal());

        this.loanRepository.saveAndFlush(loan);

        this.amortizationScheduleWriteService.generateAndSaveAmortizationScheduleOnApproval(loan);

        createNote(command.stringValueOfParameterNamed(WorkingCapitalLoanConstants.noteParamName), loan);

        businessEventNotifierService.notifyPostBusinessEvent(new WorkingCapitalLoanApprovedBusinessEvent(loan));
        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, oldStatus);

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put(WorkingCapitalLoanConstants.approvedOnDateParamName, approvedOnDate);
        changes.put("status", loan.getLoanStatus());

        log.debug("Working capital loan {} approved by user {}", loanId, currentUser.getId());

        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withEntityId(loanId) //
                .withEntityExternalId(loan.getExternalId()) //
                .withOfficeId(loan.getOfficeId()) //
                .withClientId(loan.getClientId()) //
                .withLoanId(loanId) //
                .with(changes) //
                .build();
    }

    @Override
    public CommandProcessingResult undoApplicationApproval(final Long loanId, final JsonCommand command) {
        final WorkingCapitalLoan loan = this.loanRepository.findById(loanId)
                .orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));

        this.validator.validateUndoApproval(command.json());

        final LoanStatus oldStatus = loan.getLoanStatus();
        this.stateMachine.transition(WorkingCapitalLoanEvent.LOAN_APPROVAL_UNDO, loan, DateUtils.getBusinessLocalDate());

        loan.setApprovedOnDate(null);
        loan.setApprovedBy(null);
        loan.setApprovedPrincipal(BigDecimal.ZERO);

        // Reset discount to product default.
        // Note: if discount was customized at submission time, it resets to product default,
        // not the submission-time value, because we don't store a pre-approval snapshot.
        // The loan is back in SUBMITTED state and can be modified.
        loan.getLoanProductRelatedDetails().setDiscountApproved(null);

        this.amortizationScheduleWriteService.restoreScheduledFrequencyOnUndoApproval(loan);

        // The active contractual principal falls back to the proposed one while the loan is unapproved again.
        loan.getLoanProductRelatedDetails().setPrincipal(loan.getProposedPrincipal());

        // The expected disbursement amount follows it back, undoing the alignment done at approval.
        if (!loan.getDisbursementDetails().isEmpty()) {
            loan.getDisbursementDetails().getFirst().setExpectedAmount(loan.getProposedPrincipal());
        }

        // The approval-time projection goes with the approval: a submitted loan has none until it is approved again.
        this.amortizationScheduleWriteService.deleteAmortizationScheduleOnUndoApproval(loan);

        this.loanRepository.saveAndFlush(loan);

        createNote(command.stringValueOfParameterNamed(WorkingCapitalLoanConstants.noteParamName), loan);

        businessEventNotifierService.notifyPostBusinessEvent(new WorkingCapitalLoanUndoApprovalBusinessEvent(loan));
        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, oldStatus);

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("status", loan.getLoanStatus());

        log.debug("Working capital loan {} approval undone", loanId);

        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withEntityId(loanId) //
                .withEntityExternalId(loan.getExternalId()) //
                .withOfficeId(loan.getOfficeId()) //
                .withClientId(loan.getClientId()) //
                .withLoanId(loanId) //
                .with(changes) //
                .build();
    }

    @Override
    public CommandProcessingResult rejectApplication(final Long loanId, final JsonCommand command) {
        final WorkingCapitalLoan loan = this.loanRepository.findById(loanId)
                .orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));

        this.validator.validateRejection(command.json(), loan);

        final AppUser currentUser = this.context.authenticatedUser();

        final LocalDate rejectedOnDate = command.localDateValueOfParameterNamed(WorkingCapitalLoanConstants.rejectedOnDateParamName);

        final LoanStatus oldStatus = loan.getLoanStatus();
        this.stateMachine.transition(WorkingCapitalLoanEvent.LOAN_REJECTED, loan, rejectedOnDate);

        loan.setRejectedOnDate(rejectedOnDate);
        loan.setRejectedBy(currentUser);
        loan.setClosedOnDate(rejectedOnDate);
        loan.setClosedBy(currentUser);

        this.loanRepository.saveAndFlush(loan);

        createNote(command.stringValueOfParameterNamed(WorkingCapitalLoanConstants.noteParamName), loan);

        businessEventNotifierService.notifyPostBusinessEvent(new WorkingCapitalLoanRejectedBusinessEvent(loan));
        notifyStatusChanged(loan, oldStatus);

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put(WorkingCapitalLoanConstants.rejectedOnDateParamName, rejectedOnDate);
        changes.put("status", loan.getLoanStatus());

        log.debug("Working capital loan {} rejected by user {}", loanId, currentUser.getId());

        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withEntityId(loanId) //
                .withEntityExternalId(loan.getExternalId()) //
                .withOfficeId(loan.getOfficeId()) //
                .withClientId(loan.getClientId()) //
                .withLoanId(loanId) //
                .with(changes) //
                .build();
    }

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
        transactionProcessor.recalculateSettlementDates(loan);
        loanRepository.saveAndFlush(loan);

        accountingProcessor.postReversalJournalEntries(loan, waiverTransaction);

        // The undo makes the charge accrue again. COB does not process a loan that stays settled, because an
        // overpayment pays the charge. Thus, recognize the income here.
        transactionProcessor.triggerInlineAmortizationIfLoanClosed(loan, reversedOnDate);
        chargeAccrualService.accrueOnClosure(loan, transactionProcessor.closureIncomeDate(loan, reversedOnDate));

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

    @Override
    public CommandProcessingResult makeRepayment(final Long loanId, final JsonCommand command) {
        return makeRepaymentLikeTransaction(loanId, command, LoanTransactionType.REPAYMENT);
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

    private void notifyPostBusinessEvent(LoanTransactionType transactionType, WorkingCapitalLoanTransaction transaction,
            WorkingCapitalLoan loan) {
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

    private void notifyStatusChanged(final WorkingCapitalLoan loan, final LoanStatus oldStatus) {
        if (oldStatus != loan.getLoanStatus()) {
            businessEventNotifierService.notifyPostBusinessEvent(new WorkingCapitalLoanStatusChangedBusinessEvent(loan));
        }
    }

    private void notifyBalanceChanged(final WorkingCapitalLoan loan) {
        businessEventNotifierService.notifyPostBusinessEvent(new WorkingCapitalLoanBalanceChangedBusinessEvent(loan));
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

    private void handleNote(WorkingCapitalLoan loan, JsonCommand command, Map<String, Object> changes) {
        final String noteText = command.stringValueOfParameterNamed(WorkingCapitalLoanConstants.noteParamName);
        if (StringUtils.isNotBlank(noteText)) {
            changes.put(WorkingCapitalLoanConstants.noteParamName, noteText);
        }
        createNote(noteText, loan);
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

        // The overpayment pays the chargeback back as far as it reaches; the rest is owed again, as principal or on the
        // charges that the repayment paid. The paid columns are left alone: the charged-back repayment still counts as
        // paid on its own date.
        final WorkingCapitalLoanBalance balance = this.balanceRepository.findByWcLoan_Id(loan.getId())
                .orElseThrow(() -> new GeneralPlatformDomainRuleException("error.msg.wc.loan.balance.not.found",
                        "No balance found for Working Capital Loan " + loan.getId(), loan.getId()));
        final List<WorkingCapitalLoanCharge> charges = chargeRepository.findByLoanIdAndActiveTrueOrderByDueDateAscIdAsc(loanId);
        final WorkingCapitalLoanTransactionAllocation allocation = chargebackAllocator
                .allocate(loan, balance, charges, chargeback, originalTransaction,
                        chargePaidByRepository.findByTransactionIdIn(List.of(originalTransaction.getId())), alreadyChargedBack)
                .allocation();
        this.allocationRepository.saveAndFlush(allocation);
        this.chargeRepository.saveAllAndFlush(charges);
        this.transactionRepository.saveAndFlush(chargeback);
        this.balanceRepository.saveAndFlush(balance);

        // The principal owed again is a negative payment on the chargeback date in the amortization schedule: the money
        // collected goes down, the discount fee earned is read again at the lower total, and the expected payment of
        // the day goes up. The charged-back repayment and everything before today stay as they are. The fees and
        // penalties owed again are not in the schedule, as the payments of charges are not.
        amortizationScheduleWriteService.applyChargeback(loan, transactionDate, allocation.getPrincipalPortion());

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

    @Override
    @Transactional
    public CommandProcessingResult updatePeriodPaymentRate(final Long loanId, final JsonCommand command) {
        final WorkingCapitalLoan loan = this.loanRepository.findById(loanId)
                .orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        this.validator.validateUpdatePeriodPaymentRate(command.json(), loan);

        final BigDecimal newRate = this.fromApiJsonHelper
                .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.periodPaymentRateParamName, command.parsedJson());

        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        // Mandatory, so the validator has already rejected a request without it.
        final LocalDate effectiveDate = command.localDateValueOfParameterNamed(WorkingCapitalLoanConstants.effectiveDateParamName);

        // The loan's own rate is the one it was created with and stays that way - a rate change is recorded in the
        // history, never written back onto the loan - so it is the right fallback for a loan whose changes have all
        // been reversed.
        final BigDecimal loanOriginalRate = loan.getLoanProductRelatedDetails().getPeriodPaymentRate();
        final List<WorkingCapitalLoanPeriodPaymentRateChange> rateChanges = this.rateChangeRepository
                .findByWorkingCapitalLoanIdAndReversedFalse(loanId);

        // Only same-date changes are overwritten. Changes on other dates stay active
        // and keep their own segment of the schedule. The reversal is stamped with the business date because it records
        // when the correction was made, not what the reversed change was effective for.
        final List<WorkingCapitalLoanPeriodPaymentRateChange> supersededChanges = rateChanges.stream()
                .filter(change -> !change.isReversed() && change.getEffectiveDate().equals(effectiveDate)).toList();
        for (final WorkingCapitalLoanPeriodPaymentRateChange superseded : supersededChanges) {
            superseded.reverse(businessDate);
        }
        if (!supersededChanges.isEmpty()) {
            this.rateChangeRepository.saveAll(supersededChanges);
        }

        // Resolved after the reversal above, so the predecessor of a same-date overwrite is the rate that was in force
        // before the mistaken change, not the mistaken change itself.
        final BigDecimal previousRate = WorkingCapitalLoanPeriodPaymentRateHistoryHelper.rateInEffectAt(rateChanges, loanOriginalRate,
                effectiveDate);

        final WorkingCapitalLoanPeriodPaymentRateChange rateChange = WorkingCapitalLoanPeriodPaymentRateChange.create(loan, effectiveDate,
                previousRate, newRate);
        this.rateChangeRepository.save(rateChange);

        final List<WorkingCapitalLoanPeriodPaymentRateChange> changesIncludingNew = Stream
                .concat(rateChanges.stream(), Stream.of(rateChange)).toList();

        // A backdated change slots in behind changes that were booked earlier, so the predecessor those recorded at the
        // time is no longer the one in force before them. Restating the chain keeps the history reading the same way
        // regardless of the order the changes were entered.
        final List<WorkingCapitalLoanPeriodPaymentRateChange> restated = WorkingCapitalLoanPeriodPaymentRateHistoryHelper
                .restatePreviousRates(changesIncludingNew, loanOriginalRate);
        if (!restated.isEmpty()) {
            this.rateChangeRepository.saveAll(restated);
        }

        // The rate on the loan's product-related details is deliberately left alone. It records the rate the loan was
        // created with - the base every schedule rebuild starts from - and is a loan-product-level value, not a
        // running "current rate". What is in force on any given date is derived from the history above.
        final ProjectedAmortizationScheduleModel model = this.amortizationScheduleWriteService
                .regenerateAmortizationScheduleOnRateChange(loan);
        recordCalculatedValues(rateChange, model);

        final String noteText = command.stringValueOfParameterNamed(WorkingCapitalLoanConstants.noteParamName);
        createNote(noteText, loan);
        this.loanRepository.saveAndFlush(loan);

        businessEventNotifierService.notifyPostBusinessEvent(new WorkingCapitalLoanPeriodPaymentRateChangedBusinessEvent(loan));

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put(WorkingCapitalLoanConstants.periodPaymentRateParamName, newRate);
        // Read back off the entity rather than reusing the value computed above, so the audit record can never disagree
        // with the row the restate left behind.
        changes.put(WorkingCapitalLoanConstants.previousPeriodPaymentRateParamName, rateChange.getPreviousRate());
        changes.put(WorkingCapitalLoanConstants.effectiveDateParamName, effectiveDate);
        if (StringUtils.isNotBlank(noteText)) {
            changes.put(WorkingCapitalLoanConstants.noteParamName, noteText);
        }

        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(rateChange.getId())
                .withOfficeId(loan.getOfficeId()).withClientId(loan.getClientId()).withLoanId(loanId).with(changes).build();
    }

    void recordCalculatedValues(final WorkingCapitalLoanPeriodPaymentRateChange rateChange,
            final ProjectedAmortizationScheduleModel model) {
        final RateChangeSolve solve = model.rateChangeSolveOn(rateChange.getEffectiveDate());
        if (solve == null) {
            log.warn("Rebuilt schedule solved no rate change on the effective date of rate change {} ({}); calculated values left unset",
                    rateChange.getId(), rateChange.getEffectiveDate());
            return;
        }
        rateChange.applyCalculatedValues(solve.calculatedAnnualEir(), solve.periodPayment().getAmount(), solve.term());
        this.rateChangeRepository.save(rateChange);
    }

    public CommandProcessingResult undoTransaction(final WorkingCapitalLoan loan, final WorkingCapitalLoanTransaction transaction,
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

    @Override
    public CommandProcessingResult makeGoodwillCredit(Long loanId, JsonCommand command) {
        return makeRepaymentLikeTransaction(loanId, command, LoanTransactionType.GOODWILL_CREDIT);
    }

    @Override
    public CommandProcessingResult makePayoutRefund(Long loanId, JsonCommand command) {
        return makeRepaymentLikeTransaction(loanId, command, LoanTransactionType.PAYOUT_REFUND);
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

        if (isAdjustment) {
            balance.setTotalDiscountFeeAdjustment(balance.getTotalDiscountFeeAdjustment().add(discountAmount));
            balance.setPrincipal(balance.getPrincipal().subtract(discountAmount));

            // Clamp against the total principal due (principal + any over-refund principal adjustment), not the bare
            // principal: an adjustment still owed must not be treated as overpaid just because the discount reduced the
            // principal below what was paid. Identical to the previous principal-only clamp when there is no
            // adjustment.
            final BigDecimal totalPrincipalDue = balance.getTotalPrincipalDue();
            final BigDecimal diff = totalPrincipalDue.subtract(balance.getPrincipalPaid());
            if (MathUtil.isLessThanOrEqualZero(diff)) {
                balance.setPrincipalPaid(totalPrincipalDue);
                if (MathUtil.isLessThanZero(diff)) {
                    balance.setOverpaymentAmount(balance.getOverpaymentAmount().add(diff.negate()));
                } else {
                    balance.setOverpaymentAmount(BigDecimal.ZERO);
                }
            }
        } else {
            balance.setTotalDiscountFee(balance.getTotalDiscountFee().add(discountAmount));
            balance.setPrincipal(balance.getPrincipal().add(discountAmount));
        }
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

    private void updateBalanceOnCreditBalanceRefund(final WorkingCapitalLoan loan, final BigDecimal refundAmount) {
        final WorkingCapitalLoanBalance balance = this.balanceRepository.findByWcLoan_Id(loan.getId())
                .orElseGet(() -> WorkingCapitalLoanBalance.createFor(loan));
        final BigDecimal currentOverpayment = balance.getOverpaymentAmount() != null ? balance.getOverpaymentAmount() : BigDecimal.ZERO;
        balance.setOverpaymentAmount(currentOverpayment.subtract(refundAmount).max(BigDecimal.ZERO));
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

    /**
     * Drops everything the disbursement brought into being, so the loan is back where approval left it and the next
     * disbursement builds it all again from the loan's current configuration: the delinquency and breach schedules with
     * every action recorded against them, the period payment rate changes (reversed, like the transactions undone with
     * them: they were user-entered commands whose history stays readable, while a later rate change would otherwise
     * read them as still in force), the charges (deactivated, as transactions still reference them) and the balance.
     * The amortization model is regenerated last, from that clean approved state.
     */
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

    /**
     * Swaps the balance for a fresh one, as loan creation sets it up. The old row is deleted and flushed first: the
     * balance is unique per loan, and Hibernate would otherwise insert the new row before deleting the old one.
     */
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

    /**
     * Reverses every rate change still in force, stamped with the business date like a same-date overwrite: it records
     * when the undo happened, not what the change was effective for. Readers that matter (schedule rebuild, validator,
     * rate in effect) already skip reversed changes, and the history endpoint keeps showing them as reversed.
     */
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

}
