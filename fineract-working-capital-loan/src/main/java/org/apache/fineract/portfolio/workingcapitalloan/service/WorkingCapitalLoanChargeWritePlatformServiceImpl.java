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
import java.math.MathContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.charge.WorkingCapitalLoanAddChargeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanBalanceChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanStatusChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanChargeAdjustmentTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanChargeWaiverTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeRepositoryWrapper;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.client.exception.ClientNotActiveException;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.workingcapitalloan.WorkingCapitalLoanConstants;
import org.apache.fineract.portfolio.workingcapitalloan.accounting.WorkingCapitalLoanAccountingProcessor;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel;
import org.apache.fineract.portfolio.workingcapitalloan.data.WorkingCapitalLoanAllocationPlan;
import org.apache.fineract.portfolio.workingcapitalloan.data.WorkingCapitalLoanAllocationRequest;
import org.apache.fineract.portfolio.workingcapitalloan.data.WorkingCapitalLoanTransactionData;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBalance;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanCharge;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanChargePaidBy;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanChargeWaiverDomainService;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanEvent;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanLifecycleStateMachine;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanNote;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionAllocation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionFinder;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelationRepository;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanChargeAdjustmentException;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanChargeNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanChargeWaiverException;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBalanceRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanChargePaidByRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanChargeRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanNoteRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionAllocationRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.apache.fineract.portfolio.workingcapitalloan.serialization.WorkingCapitalLoanChargeConstants;
import org.apache.fineract.portfolio.workingcapitalloan.serialization.WorkingCapitalLoanChargeDataValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WorkingCapitalLoanChargeWritePlatformServiceImpl implements WorkingCapitalLoanChargeWritePlatformService {

    private final PlatformSecurityContext context;
    private final WorkingCapitalLoanChargeDataValidator loanChargeDataValidator;
    private final WorkingCapitalLoanRepository workingCapitalLoanRepository;
    private final ChargeRepositoryWrapper chargeRepository;
    private final WorkingCapitalLoanChargeRepository loanChargeRepository;
    private final ExternalIdFactory externalIdFactory;
    private final WorkingCapitalLoanBalanceRepository balanceRepository;
    private final WorkingCapitalLoanTransactionRepository transactionRepository;
    private final WorkingCapitalLoanTransactionRelationRepository relationRepository;
    private final PaymentDetailWritePlatformService paymentDetailService;
    private final WorkingCapitalLoanNoteRepository noteRepository;
    private final BusinessEventNotifierService businessEventNotifierService;
    private final WorkingCapitalLoanTransactionProcessor transactionProcessor;
    private final WorkingCapitalLoanChargePaymentHandler chargePaymentHandler;
    private final WorkingCapitalLoanTransactionAllocationRepository allocationRepository;
    private final WorkingCapitalLoanChargePaidByRepository chargePaidByRepository;
    private final WorkingCapitalLoanBalanceUpdater balanceUpdater;
    private final WorkingCapitalLoanLifecycleStateMachine stateMachine;
    private final WorkingCapitalLoanAllocationRequestFactory allocationRequestFactory;
    private final WorkingCapitalLoanPaymentAllocationProcessor allocationProcessor;
    private final WorkingCapitalLoanDelinquencyRangeScheduleService delinquencyRangeScheduleService;
    private final WorkingCapitalLoanDelinquencyClassificationService delinquencyClassificationService;
    private final WorkingCapitalLoanBreachScheduleService breachScheduleService;
    private final ProjectedAmortizationScheduleRepositoryWrapper scheduleRepositoryWrapper;
    private final WorkingCapitalLoanChargeAccrualService chargeAccrualService;
    private final WorkingCapitalLoanChargeWaiverDomainService chargeWaiverDomainService;
    // Needed directly because a waiver, unlike a charge adjustment, is not repayment-like: it never reaches
    // processRepaymentLikeTransaction, which would otherwise post its journal entries and, when the waiver lands
    // before an active charge-off, hand the loan to reprocessing.
    private final WorkingCapitalLoanAccountingProcessor accountingProcessor;
    private final WorkingCapitalLoanTransactionFinder transactionFinder;
    private final WorkingCapitalLoanTransactionReprocessingService transactionReprocessingService;
    private final WorkingCapitalLoanAdjustTransactionEventPublisher adjustTransactionEventPublisher;

    @Transactional
    @Override
    public CommandProcessingResult createLoanCharge(Long loanId, JsonCommand command) {
        loanChargeDataValidator.validateCreateLoanCharge(command.json());
        WorkingCapitalLoan loan = workingCapitalLoanRepository.findById(loanId)
                .orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        context.validateAccessRights(loan.getOffice().getHierarchy());

        final LoanStatus statusBeforeCharge = loan.getLoanStatus();
        // New charges cannot be added once the loan is charged off (modify/waive/pay of existing charges stay allowed).
        if (loan.isChargedOff()) {
            throw new GeneralPlatformDomainRuleException("error.msg.wc.loan.is.charged.off",
                    "Adding a charge to Working Capital Loan " + loanId + " is not allowed. The loan is charged off.", loanId);
        }

        WorkingCapitalLoanCharge loanCharge = assemblyChargeFromCommand(loan, command);

        loanCharge = loanChargeRepository.saveAndFlush(loanCharge);

        final WorkingCapitalLoanBalance balance = balanceRepository.findByWcLoan_Id(loan.getId())
                .orElseGet(() -> WorkingCapitalLoanBalance.createFor(loan));
        addChargeToBalance(balance, loanCharge);

        // A specified-due-date charge added after the loan matured (closed / overpaid / active-past-maturity) creates a
        // new outstanding obligation: consume any overpayment against it, then let the resulting balance drive the
        // status (reopen / stay overpaid / close), the new maturity date and the delinquency / breach schedules.
        final LocalDate chargeDueDate = loanCharge.getDueDate();
        if (requiresChargeDrivenLifecycle(loan, statusBeforeCharge, chargeDueDate)) {
            if (statusBeforeCharge.isOverpaid()) {
                consumeOverpaymentAgainstCharges(loan, balance);
            }
            applyChargeDrivenLifecycle(loan, balance, statusBeforeCharge, chargeDueDate);
        }

        balanceRepository.saveAndFlush(balance);
        workingCapitalLoanRepository.saveAndFlush(loan);

        final Map<String, Object> changes = new LinkedHashMap<>();
        if (loan.getLoanStatus() != statusBeforeCharge) {
            changes.put("status", loan.getLoanStatus());
        }

        chargeAccrualService.processOnChargeAdded(loan, loanCharge);
        // EOD mode does not accrue on add. A charge added to an already overpaid/closed loan may leave the account
        // overpaid or closed again after overpayment settlement, so COB will never see it — accelerate any pending
        // accrual here (no-op while the loan is still active; idempotent if real-time already posted).
        chargeAccrualService.accrueOnClosure(loan, ThreadLocalContextUtil.getBusinessDate());
        // A charge that reopens or closes a matured loan changes its status, so the delinquency is classified on the
        // new status. A charge that leaves the status alone is classified by the COB, as before.
        if (loan.getLoanStatus() != statusBeforeCharge) {
            delinquencyClassificationService.classifyDelinquencyOnFinalState(loan, WorkingCapitalLoanDelinquencyClassificationMode.ALWAYS);
        }

        businessEventNotifierService.notifyPostBusinessEvent(new WorkingCapitalLoanAddChargeBusinessEvent(loanCharge));
        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, statusBeforeCharge);

        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withEntityId(loanCharge.getId()) //
                .withEntityExternalId(loanCharge.getExternalId()) //
                .withOfficeId(loan.getOfficeId()) //
                .withClientId(loan.getClientId()) //
                .withLoanId(loanId) //
                .with(changes) //
                .build();
    }

    private boolean requiresChargeDrivenLifecycle(final WorkingCapitalLoan loan, final LoanStatus statusBeforeCharge,
            final LocalDate chargeDueDate) {
        if (chargeDueDate == null) {
            return false;
        }
        if (statusBeforeCharge.isClosedObligationsMet() || statusBeforeCharge.isOverpaid()) {
            return true;
        }
        if (statusBeforeCharge.isActive()) {
            final LocalDate scheduledMaturityDate = resolveScheduledMaturityDate(loan);
            return scheduledMaturityDate != null && chargeDueDate.isAfter(scheduledMaturityDate);
        }
        return false;
    }

    private LocalDate resolveScheduledMaturityDate(final WorkingCapitalLoan loan) {
        final MathContext mc = MoneyHelper.getMathContext();
        return scheduleRepositoryWrapper.readModel(loan.getId(), mc, WorkingCapitalLoanCurrencyResolver.resolveCurrency(loan))
                .map(ProjectedAmortizationScheduleModel::scheduledMaturityDate).orElse(null);
    }

    /**
     * Settles newly-outstanding charges on an overpaid loan out of its overpayment.
     *
     * <p>
     * Relies on the invariant that the overpayment balance equals the sum of the unallocated remainders of the loan's
     * non-reversed repayments - the overpayment is not money of its own, only the part of those repayments that has not
     * been attributed yet. The plan is capped at the overpayment, so the funders always cover it; the guard below
     * enforces that rather than trusting it, because a shortfall would settle the charges only partially while the
     * balance booked the whole plan.
     */
    private void consumeOverpaymentAgainstCharges(final WorkingCapitalLoan loan, final WorkingCapitalLoanBalance balance) {
        final BigDecimal availableOverpayment = MathUtil.nullToZero(balance.getOverpaymentAmount());
        if (!MathUtil.isGreaterThanZero(availableOverpayment)) {
            return;
        }
        final List<WorkingCapitalLoanCharge> charges = loanChargeRepository.findByLoanIdAndActiveTrueOrderByDueDateAscIdAsc(loan.getId());
        final LocalDate businessDate = ThreadLocalContextUtil.getBusinessDate();
        final WorkingCapitalLoanAllocationRequest request = allocationRequestFactory.build(loan, balance, charges, businessDate,
                availableOverpayment, LoanTransactionType.REPAYMENT);
        final WorkingCapitalLoanAllocationPlan plan = allocationProcessor.plan(request);

        final Map<Long, WorkingCapitalLoanCharge> chargesById = charges.stream()
                .collect(Collectors.toMap(WorkingCapitalLoanCharge::getId, Function.identity()));

        // An overpayment is not money in its own right - it is the still-unallocated remainder of earlier repayments.
        // So the charge is settled out of those repayments, taken in chronological order, which gives every settlement
        // a real transaction to attribute it to: the paid-by row points at the repayment that funded it, and that
        // repayment's allocation grows by the same amount, keeping the two consistent with each other.
        final List<OverpaymentFunder> funders = loadOverpaymentFunders(loan);
        final Map<Long, WorkingCapitalLoanTransactionData> preSnapshots = adjustTransactionEventPublisher
                .snapshots(funders.stream().map(OverpaymentFunder::getTransaction).toList());
        final BigDecimal fundableTotal = funders.stream().map(OverpaymentFunder::getAvailable).reduce(BigDecimal.ZERO, BigDecimal::add);
        final List<WorkingCapitalLoanChargePaidBy> paidByRows = new ArrayList<>();
        final Set<WorkingCapitalLoanTransactionAllocation> touchedAllocations = new LinkedHashSet<>();
        int funderIndex = 0;

        BigDecimal totalUnfunded = BigDecimal.ZERO;
        for (final WorkingCapitalLoanAllocationPlan.ChargeAllocation chargeAllocation : plan.chargeAllocations()) {
            final WorkingCapitalLoanCharge charge = chargesById.get(chargeAllocation.chargeId());
            BigDecimal unfunded = chargeAllocation.amount();
            while (MathUtil.isGreaterThanZero(unfunded) && funderIndex < funders.size()) {
                final OverpaymentFunder funder = funders.get(funderIndex);
                final BigDecimal take = unfunded.min(funder.getAvailable());
                if (MathUtil.isGreaterThanZero(take)) {
                    final WorkingCapitalLoanChargePaidBy paidBy = chargePaymentHandler.applyChargePayment(funder.getTransaction(), charge,
                            take);
                    if (paidBy != null) {
                        paidByRows.add(paidBy);
                    }
                    funder.fund(take, chargeAllocation.penalty());
                    touchedAllocations.add(funder.getAllocation());
                    unfunded = unfunded.subtract(take);
                }
                if (!MathUtil.isGreaterThanZero(funder.getAvailable())) {
                    funderIndex++;
                }
            }
            totalUnfunded = totalUnfunded.add(unfunded);
        }

        // The plan is capped at the overpayment, and the overpayment is by construction the sum of the funders'
        // unallocated remainders, so the funders always cover it. Should that ever stop holding, the charges and
        // paid-by rows would record only what was funded while the balance below booked the whole plan - a silent
        // split between the two. Fail the transaction instead of committing that inconsistency.
        if (MathUtil.isGreaterThanZero(totalUnfunded)) {
            throw new IllegalStateException("Overpayment settlement for WC loan " + loan.getId() + " is short by " + totalUnfunded
                    + ": the overpayment balance of " + availableOverpayment
                    + " exceeds the unallocated repayment remainders funding it, which total " + fundableTotal);
        }

        loanChargeRepository.saveAll(charges);
        allocationRepository.saveAll(touchedAllocations);
        chargePaidByRepository.saveAll(paidByRows);
        funders.stream().filter(funder -> touchedAllocations.contains(funder.getAllocation()))
                .forEach(funder -> accountingProcessor.postJournalEntriesForChargesPaidByOverpayment(loan, funder.getTransaction(),
                        funder.getFundedFees(), funder.getFundedPenalties()));
        adjustTransactionEventPublisher.publishReprocessed(loan.getId(), preSnapshots, funders.stream()
                .filter(funder -> touchedAllocations.contains(funder.getAllocation())).map(OverpaymentFunder::getTransaction).toList());

        balance.setOverpaymentAmount(BigDecimal.ZERO);
        balanceUpdater.apply(balance, plan);
    }

    private List<OverpaymentFunder> loadOverpaymentFunders(final WorkingCapitalLoan loan) {
        final List<WorkingCapitalLoanTransaction> transactions = transactionRepository
                .findByWcLoan_IdOrderByTransactionDateAscIdAsc(loan.getId()).stream()
                .filter(txn -> !txn.isReversed() && txn.getTypeOf().isRepaymentType()).toList();
        if (transactions.isEmpty()) {
            return List.of();
        }
        final List<OverpaymentFunder> funders = new ArrayList<>();
        for (final WorkingCapitalLoanTransaction txn : transactions) {
            final WorkingCapitalLoanTransactionAllocation allocation = txn.getAllocation();
            if (allocation == null) {
                // A repayment with no allocation row never reached the balance, so it contributed nothing to the
                // overpayment and cannot fund anything back out of it.
                continue;
            }
            if (MathUtil.isGreaterThanZero(allocation.getOverpaymentPortion())) {
                funders.add(new OverpaymentFunder(txn, allocation));
            }
        }
        return funders;
    }

    private void applyChargeDrivenLifecycle(final WorkingCapitalLoan loan, final WorkingCapitalLoanBalance balance,
            final LoanStatus statusBeforeCharge, final LocalDate chargeDueDate) {
        final BigDecimal overpayment = MathUtil.nullToZero(balance.getOverpaymentAmount());
        if (MathUtil.isGreaterThanZero(overpayment)) {
            // The overpayment still exceeds the charges: the loan stays overpaid, nothing becomes outstanding.
            return;
        }

        if (MathUtil.isGreaterThanZero(balance.getTotalOutstanding())) {
            // An outstanding obligation appeared: a closed / overpaid loan reopens; an active loan stays active.
            if (statusBeforeCharge.isClosedObligationsMet() || statusBeforeCharge.isOverpaid()) {
                stateMachine.transition(WorkingCapitalLoanEvent.LOAN_REOPENED, loan, chargeDueDate);
            }
            loan.setMaturedOnDate(chargeDueDate);
            generateDelinquencyAndBreachPeriods(loan, chargeDueDate);
            breachScheduleService.rederiveNearBreachIfReopened(loan, statusBeforeCharge);
        } else if (statusBeforeCharge.isOverpaid()) {
            // The overpayment exactly settled the charge: the loan closes with obligations met.
            stateMachine.transition(WorkingCapitalLoanEvent.LOAN_CREDIT_BALANCE_REFUND_IN_FULL, loan, chargeDueDate);
            loan.setMaturedOnDate(chargeDueDate);
        }
    }

    private void generateDelinquencyAndBreachPeriods(final WorkingCapitalLoan loan, final LocalDate chargeDueDate) {
        if (delinquencyRangeScheduleService.hasSchedule(loan.getId())) {
            delinquencyRangeScheduleService.generateNextPeriodIfNeeded(loan, chargeDueDate);
        } else {
            delinquencyRangeScheduleService.generateInitialPeriod(loan);
        }
        if (breachScheduleService.hasSchedule(loan.getId())) {
            breachScheduleService.generateNextPeriodIfNeeded(loan, chargeDueDate);
        } else {
            breachScheduleService.generateInitialPeriod(loan);
        }
    }

    @Transactional
    @Override
    public CommandProcessingResult adjustmentForLoanCharge(final Long loanId, final Long wcLoanChargeId, final JsonCommand command) {
        loanChargeDataValidator.validateChargeAdjustmentRequest(command.json());

        final WorkingCapitalLoan loan = workingCapitalLoanRepository.findById(loanId)
                .orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        context.validateAccessRights(loan.getOffice().getHierarchy());
        final WorkingCapitalLoanCharge wcCharge = loanChargeRepository.findById(wcLoanChargeId)
                .orElseThrow(() -> new WorkingCapitalLoanChargeNotFoundException(wcLoanChargeId));

        if (wcCharge.getLoan() == null || !loanId.equals(wcCharge.getLoan().getId())) {
            throw new WorkingCapitalLoanChargeAdjustmentException("wc.loan.charge.adjustment.charge.not.belongs.to.loan",
                    "Working capital loan charge " + wcLoanChargeId + " does not belong to loan " + loanId);
        }

        final BigDecimal amount = command.bigDecimalValueOfParameterNamed(WorkingCapitalLoanChargeConstants.amountParamName);
        final LocalDate transactionDate = ThreadLocalContextUtil.getBusinessDate();
        final ExternalId externalId = externalIdFactory.createFromCommand(command, WorkingCapitalLoanChargeConstants.externalIdParamName);

        chargeAdjustmentEntranceValidation(loan, wcCharge, amount, null);

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put(WorkingCapitalLoanChargeConstants.amountParamName, amount);
        changes.put(WorkingCapitalLoanChargeConstants.transactionDateParamName, transactionDate);
        changes.put(WorkingCapitalLoanChargeConstants.externalIdParamName, externalId);

        final PaymentDetail paymentDetail = createAndPersistPaymentDetailFromCommand(command, changes);

        final WorkingCapitalLoanTransaction adjustmentTx = WorkingCapitalLoanTransaction.chargeAdjustment(loan, externalId, amount,
                transactionDate, paymentDetail);

        final WorkingCapitalLoanTransactionRelation relation = WorkingCapitalLoanTransactionRelation.linkToCharge(adjustmentTx, wcCharge,
                LoanTransactionRelationTypeEnum.CHARGE_ADJUSTMENT);
        adjustmentTx.getLoanTransactionRelations().add(relation);
        transactionRepository.saveAndFlush(adjustmentTx);

        final LoanStatus oldStatus = loan.getLoanStatus();
        // The processor owns the whole tail of a repayment-like transaction, journal entries included, so there is no
        // posting to do here.
        final WorkingCapitalLoanDelinquencyClassificationMode delinquencyClassification = transactionProcessor
                .processRepaymentLikeTransaction(loan, adjustmentTx, transactionDate, amount);

        final String noteText = command.stringValueOfParameterNamed(WorkingCapitalLoanChargeConstants.noteParamName);
        if (StringUtils.isNotBlank(noteText)) {
            noteRepository.save(WorkingCapitalLoanNote.create(loan, noteText));
            changes.put(WorkingCapitalLoanChargeConstants.noteParamName, noteText);
        }

        workingCapitalLoanRepository.saveAndFlush(loan);
        delinquencyClassificationService.classifyDelinquencyOnFinalState(loan, delinquencyClassification);

        businessEventNotifierService
                .notifyPostBusinessEvent(new WorkingCapitalLoanChargeAdjustmentTransactionBusinessEvent(adjustmentTx, loan.getId()));
        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, oldStatus);

        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withEntityId(wcLoanChargeId) //
                .withEntityExternalId(wcCharge.getExternalId()) //
                .withSubEntityId(adjustmentTx.getId()) //
                .withSubEntityExternalId(adjustmentTx.getExternalId()) //
                .withOfficeId(loan.getOfficeId()) //
                .withClientId(loan.getClientId()) //
                .withLoanId(loanId) //
                .with(changes) //
                .build();
    }

    /**
     * Waives the whole unpaid remainder of a single charge.
     *
     * <p>
     * The relief lands in a waived bucket instead of going through the payment allocation order, so it is not mistaken
     * for a payment and survives reprocessing, which resets only the paid distribution.
     * </p>
     *
     * <p>
     * The allocation carries the whole relief as the transaction's split, as a write-off does. Only the recognized part
     * of it reaches the ledger, which can fall short of the full amount: income that was never accrued has no
     * receivable to credit. Same split the term-loan waiver makes in its postings.
     * </p>
     */
    @Transactional
    @Override
    public CommandProcessingResult waiveLoanCharge(final Long loanId, final Long wcLoanChargeId, final JsonCommand command) {
        loanChargeDataValidator.validateChargeWaiverRequest(command.json());

        final WorkingCapitalLoan loan = workingCapitalLoanRepository.findById(loanId)
                .orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        context.validateAccessRights(loan.getOffice().getHierarchy());
        final WorkingCapitalLoanCharge wcCharge = loanChargeRepository.findById(wcLoanChargeId)
                .orElseThrow(() -> new WorkingCapitalLoanChargeNotFoundException(wcLoanChargeId));

        if (wcCharge.getLoan() == null || !loanId.equals(wcCharge.getLoan().getId())) {
            throw new WorkingCapitalLoanChargeWaiverException("wc.loan.charge.waiver.charge.not.belongs.to.loan",
                    "Working capital loan charge " + wcLoanChargeId + " does not belong to loan " + loanId);
        }

        chargeWaiverEntranceValidation(loan, wcCharge);

        // The balance row exists on every status the waiver is allowed on, so there is nothing to create here. Read
        // after the status check, so an undisbursed loan is rejected for its status rather than for the missing row.
        final WorkingCapitalLoanBalance balance = balanceRepository.findByWcLoan_Id(loanId)
                .orElseThrow(() -> new GeneralPlatformDomainRuleException("error.msg.wc.loan.balance.not.found",
                        "No balance found for Working Capital Loan " + loanId, loanId));

        final LocalDate businessDate = ThreadLocalContextUtil.getBusinessDate();
        final LocalDate transactionDate = resolveWaiverTransactionDate(wcCharge, businessDate);
        final BigDecimal waivedAmount = wcCharge.getAmountOutstanding();
        final ExternalId externalId = externalIdFactory.createFromCommand(command, WorkingCapitalLoanChargeConstants.externalIdParamName);

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put(WorkingCapitalLoanChargeConstants.transactionDateParamName, transactionDate);
        changes.put(WorkingCapitalLoanChargeConstants.externalIdParamName, externalId);

        final WorkingCapitalLoanTransaction waiverTx = WorkingCapitalLoanTransaction.chargeWaiver(loan, waivedAmount, transactionDate,
                externalId);
        final WorkingCapitalLoanTransactionRelation relation = WorkingCapitalLoanTransactionRelation.linkToCharge(waiverTx, wcCharge,
                LoanTransactionRelationTypeEnum.RELATED);
        waiverTx.getLoanTransactionRelations().add(relation);
        transactionRepository.saveAndFlush(waiverTx);

        final BigDecimal unaccruedAmount = chargeAccrualService.calculateUnaccruedWaivedAmount(wcCharge, wcCharge.getAmountWaived(),
                waivedAmount);
        final boolean isPenalty = wcCharge.isPenaltyCharge();
        final WorkingCapitalLoanTransactionAllocation allocation = WorkingCapitalLoanTransactionAllocation.forPortions(waiverTx,
                BigDecimal.ZERO, isPenalty ? BigDecimal.ZERO : waivedAmount, isPenalty ? waivedAmount : BigDecimal.ZERO, BigDecimal.ZERO);
        allocationRepository.saveAndFlush(allocation);

        chargeWaiverDomainService.applyWaived(wcCharge, balance, waivedAmount);
        loanChargeRepository.saveAndFlush(wcCharge);
        balanceRepository.saveAndFlush(balance);

        accountingProcessor.postJournalEntriesForChargeWaiver(loan, waiverTx, allocation, unaccruedAmount,
                transactionFinder.isAfterActiveChargeOffForAccountingRouting(loan, waiverTx));

        // A waiver dated to a past due date can land before an active charge-off, which then wrote off a fee the
        // borrower no longer owed as of that date. Replaying restates the charge-off's snapshot and everything routed
        // off it - the same gate a backdated repayment passes in processRepaymentLikeTransaction. The delinquency
        // periods are re-derived from the replayed history with it, the pairing that gate and the generic undo make.
        WorkingCapitalLoanDelinquencyClassificationMode delinquencyClassification = WorkingCapitalLoanDelinquencyClassificationMode.NONE;
        if (transactionFinder.isBeforeActiveChargeOff(loan, waiverTx)) {
            transactionReprocessingService.reprocessTransactions(loan);
            delinquencyClassification = delinquencyRangeScheduleService.reprocessSchedulePeriods(loan);
            breachScheduleService.syncPeriodsWithChargebacksAfterMaturity(loan);
        }

        final LoanStatus oldStatus = loan.getLoanStatus();
        // Stamped with the business date rather than the transaction's: the relief is granted today, and a loan the
        // waiver closes cannot be recorded as closed before the transactions that followed the charge's due date. The
        // closure amortization and accrual below take the same day, the one createLoanCharge accrues a closure on.
        stateMachine.determineAndTransition(loan, businessDate);
        transactionProcessor.recalculateOverpaidOnDate(loan, waiverTx);
        workingCapitalLoanRepository.saveAndFlush(loan);

        // No-ops while the loan is still active. A waiver that cleared the last outstanding amount closes it, and a
        // closed loan leaves the COB scope, so both would otherwise never run.
        transactionProcessor.triggerInlineAmortizationIfLoanClosed(loan, businessDate);
        chargeAccrualService.accrueOnClosure(loan, businessDate);

        final String noteText = command.stringValueOfParameterNamed(WorkingCapitalLoanChargeConstants.noteParamName);
        if (StringUtils.isNotBlank(noteText)) {
            noteRepository.save(WorkingCapitalLoanNote.create(loan, noteText));
            changes.put(WorkingCapitalLoanChargeConstants.noteParamName, noteText);
        }
        if (loan.getLoanStatus() != oldStatus) {
            // A waiver that closes the loan takes it out of the COB scope, so it is classified on the new status now.
            delinquencyClassification = delinquencyClassification.combine(WorkingCapitalLoanDelinquencyClassificationMode.ALWAYS);
        }
        delinquencyClassificationService.classifyDelinquencyOnFinalState(loan, delinquencyClassification);

        businessEventNotifierService
                .notifyPostBusinessEvent(new WorkingCapitalLoanChargeWaiverTransactionBusinessEvent(waiverTx, loan.getId()));
        notifyBalanceChanged(loan);
        notifyStatusChanged(loan, oldStatus);

        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withEntityId(wcLoanChargeId) //
                .withEntityExternalId(wcCharge.getExternalId()) //
                .withSubEntityId(waiverTx.getId()) //
                .withSubEntityExternalId(waiverTx.getExternalId()) //
                .withOfficeId(loan.getOfficeId()) //
                .withClientId(loan.getClientId()) //
                .withLoanId(loanId) //
                .with(changes) //
                .build();
    }

    /**
     * A past due date wins over the business date, mirroring the term-loan waiver: the relief is dated to the period
     * the obligation fell due in. With no due date, or one still ahead, the business date is all that is left. Only the
     * transaction is dated back this way - the loan's own lifecycle keeps the business date.
     *
     * <p>
     * A charge that a chargeback made due again was not owed before that chargeback, so its waiver is not dated before
     * the latest one. An earlier date can put the waiver before a charge-off that did not write off this amount.
     */
    private LocalDate resolveWaiverTransactionDate(final WorkingCapitalLoanCharge wcCharge, final LocalDate businessDate) {
        final LocalDate transactionDate = Optional.ofNullable(wcCharge.getDueDate()).filter(dueDate -> dueDate.isBefore(businessDate))
                .orElse(businessDate);
        if (!MathUtil.isGreaterThanZero(wcCharge.getAmountChargedBack())) {
            return transactionDate;
        }
        return relationRepository.findActiveLinkedToCharges(List.of(wcCharge.getId()), List.of(LoanTransactionType.CHARGEBACK)).stream()
                .map(relation -> relation.getFromTransaction().getTransactionDate()).filter(date -> date.isAfter(transactionDate))
                .max(Comparator.naturalOrder()).orElse(transactionDate);
    }

    private void chargeWaiverEntranceValidation(final WorkingCapitalLoan loan, final WorkingCapitalLoanCharge wcCharge) {
        // A charged-off loan passes deliberately: charge-off is a flag, not a status, and waiving an existing charge
        // on one stays allowed (see createLoanCharge). CLOSED_WRITTEN_OFF is out - its charges already moved into the
        // written-off bucket.
        if (!loan.isOpen() && !loan.isClosedObligationsMet() && !loan.isOverpaid()) {
            throw new WorkingCapitalLoanChargeWaiverException("wc.loan.charge.waiver.invalid.status",
                    "Charge waiver is not supported for the status of " + loan.getLoanStatus());
        }

        if (!wcCharge.isActive()) {
            throw new WorkingCapitalLoanChargeWaiverException("wc.loan.charge.waiver.inactive.charge",
                    "Charge waiver is not supported for inactive charges");
        }

        if (!MathUtil.isGreaterThanZero(wcCharge.getAmountOutstanding())) {
            throw new WorkingCapitalLoanChargeWaiverException("wc.loan.charge.waiver.no.outstanding.amount",
                    "Charge " + wcCharge.getId() + " has no outstanding amount to waive");
        }

        checkClientActive(loan);
    }

    @Override
    public void validateChargeAdjustmentEntrance(final WorkingCapitalLoan loan, final WorkingCapitalLoanCharge wcCharge,
            final BigDecimal amount, final Long excludeTransactionId) {
        chargeAdjustmentEntranceValidation(loan, wcCharge, amount, excludeTransactionId);
    }

    private void chargeAdjustmentEntranceValidation(final WorkingCapitalLoan loan, final WorkingCapitalLoanCharge wcCharge,
            final BigDecimal amount, final Long excludeTransactionId) {
        if (!loan.isOpen() && !loan.isClosedObligationsMet() && !loan.isOverpaid()) {
            throw new WorkingCapitalLoanChargeAdjustmentException("wc.loan.charge.adjustment.invalid.status",
                    "Adjustment is not supported for the status of " + loan.getLoanStatus());
        }

        if (!wcCharge.isActive()) {
            throw new WorkingCapitalLoanChargeAdjustmentException("wc.loan.charge.adjustment.inactive.charge",
                    "Adjustment is not supported for inactive charges");
        }

        if (amount.compareTo(wcCharge.getAmount()) > 0) {
            throw new WorkingCapitalLoanChargeAdjustmentException("wc.loan.charge.adjustment.invalid.amount",
                    "Transaction amount cannot be higher than the charge amount: " + wcCharge.getAmount());
        }

        final BigDecimal available = calculateAvailableAmountForChargeAdjustment(wcCharge, excludeTransactionId);
        if (amount.compareTo(available) > 0) {
            throw new WorkingCapitalLoanChargeAdjustmentException("wc.loan.charge.adjustment.invalid.amount",
                    "Transaction amount cannot be higher than the available charge amount for adjustment: " + available);
        }

        checkClientActive(loan);
    }

    private BigDecimal calculateAvailableAmountForChargeAdjustment(final WorkingCapitalLoanCharge wcCharge,
            final Long excludeTransactionId) {
        final BigDecimal previouslyAdjusted = relationRepository
                .findAllByToChargeAndFromTransactionReversedAndFromTransactionTransactionType(wcCharge, false,
                        LoanTransactionType.CHARGE_ADJUSTMENT)
                .stream().filter(rel -> excludeTransactionId == null || !excludeTransactionId.equals(rel.getFromTransaction().getId()))
                .map(rel -> rel.getFromTransaction().getTransactionAmount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        // Waived and adjusted relief together cannot exceed the charge: without the waived part here, an adjustment on
        // a fully waived charge would credit the borrower for a fee they never paid and no longer owe. The paid part
        // stays adjustable on purpose - relief beyond the outstanding lands on principal or overpayment, as on any
        // settled charge. The written-off part needs no such guard - a write-off is terminal, so no adjustment can
        // follow it.
        return MathUtil.subtract(wcCharge.getAmount(), previouslyAdjusted, wcCharge.getAmountWaived());
    }

    private void checkClientActive(final WorkingCapitalLoan loan) {
        if (loan.getClient() != null && loan.getClient().isNotActive()) {
            throw new ClientNotActiveException(loan.getClient().getId());
        }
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

    private WorkingCapitalLoanCharge assemblyChargeFromCommand(WorkingCapitalLoan loan, JsonCommand command) {
        final BigDecimal amount = command.bigDecimalValueOfParameterNamed("amount");
        final LocalDate dueDate = command.dateValueOfParameterNamed("dueDate");
        final Long chargeId = command.longValueOfParameterNamed("chargeId");
        final ExternalId externalId = externalIdFactory.createFromCommand(command, WorkingCapitalLoanConstants.externalIdParameterName);

        final Charge chargeDefinition = chargeRepository.findOneWithNotFoundDetection(chargeId);
        loanChargeDataValidator.validateCreateLoanChargeAgainstLoan(loan.getLoanStatus(),
                ChargeTimeType.fromInt(chargeDefinition.getChargeTimeType()), dueDate, ThreadLocalContextUtil.getBusinessDate());
        return WorkingCapitalLoanCharge.build(loan, externalId, chargeDefinition, amount, dueDate,
                ThreadLocalContextUtil.getBusinessDate());
    }

    private void addChargeToBalance(final WorkingCapitalLoanBalance balance, final WorkingCapitalLoanCharge loanCharge) {
        if (loanCharge.isPenaltyCharge()) {
            balance.setPenalty(balance.getPenalty().add(loanCharge.getAmount()));
        } else {
            balance.setFee(balance.getFee().add(loanCharge.getAmount()));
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
