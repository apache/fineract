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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionAccrualActivityPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionAccrualActivityPreBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.loanaccount.data.TransactionChangeData;
import org.apache.fineract.portfolio.loanaccount.domain.ChangedTransactionDetail;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAccountService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizedChargeAccrualHelper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.jspecify.annotations.NonNull;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@RequiredArgsConstructor
public class LoanAccrualActivityProcessingServiceImpl implements LoanAccrualActivityProcessingService {

    private final LoanRepositoryWrapper loanRepositoryWrapper;
    private final ExternalIdFactory externalIdFactory;
    private final BusinessEventNotifierService businessEventNotifierService;
    private final LoanTransactionAssembler loanTransactionAssembler;
    private final LoanAccountService loanAccountService;
    private final LoanBalanceService loanBalanceService;
    private final LoanTransactionRepository loanTransactionRepository;
    private final LoanJournalEntryPoster journalEntryPoster;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void makeAccrualActivityTransaction(final @NonNull Long loanId, final @NonNull LocalDate currentDate) {
        Loan loan = loanRepositoryWrapper.findOneWithNotFoundDetection(loanId, true);
        makeAccrualActivityTransaction(loan, currentDate);
    }

    @Override
    public void makeAccrualActivityTransaction(final @NonNull Loan loan, final @NonNull LocalDate currentDate) {
        if (!loan.getLoanProductRelatedDetail().isEnableAccrualActivityPosting() || !loan.isOpen()) {
            return;
        }
        // check if loan has installment in the past or due on current date
        final List<LoanRepaymentScheduleInstallment> installments = loan
                .getRepaymentScheduleInstallments(i -> !i.isDownPayment() && !DateUtils.isBefore(currentDate, i.getDueDate()));

        if (installments.isEmpty()) {
            return;
        }

        final Map<LocalDate, List<LoanTransaction>> existingActivitiesByDate = loadExistingAccrualActivitiesByDate(loan, installments);

        installments.forEach(installment -> {
            final LocalDate dueDate = installment.getDueDate();
            final List<LoanTransaction> existingActivities = existingActivitiesByDate.getOrDefault(dueDate, Collections.emptyList());

            final boolean hasExisting = !existingActivities.isEmpty();
            final LoanTransaction existingActivity = hasExisting ? existingActivities.getFirst() : null;
            makeOrReplayActivity(loan, installment, existingActivity);
            if (hasExisting) {
                existingActivities.remove(existingActivity);
                existingActivities.forEach(this::reverseAccrualActivityTransaction);
            }
        });
    }

    @Override
    public void recalculateAccrualActivityTransaction(final Loan loan, final ChangedTransactionDetail changedTransactionDetail) {
        if (!loan.getLoanProductRelatedDetail().isEnableAccrualActivityPosting()) {
            return;
        }

        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        final List<LoanTransaction> accrualActivities = loan.getLoanTransactions().stream()
                .filter(lt -> lt.isNotReversed() && lt.isAccrualActivity()).toList();

        if (!accrualActivities.isEmpty()) {
            final Map<LoanRepaymentScheduleInstallment, LoanTransaction> installmentsToAccrualActivities = new HashMap<>();

            accrualActivities.forEach(accrualActivity -> {
                final LoanTransaction newLoanTransaction = LoanTransaction.copyTransactionProperties(accrualActivity);
                final List<LoanRepaymentScheduleInstallment> installments = loan.getRepaymentScheduleInstallments().stream()
                        .filter(i -> !i.isDownPayment()).toList();
                final LocalDate transactionDate = newLoanTransaction.getTransactionDate();

                List<LoanRepaymentScheduleInstallment> targetInstallments = new ArrayList<>(installments.stream().filter(i -> i.getDueDate()
                        .isEqual(transactionDate)
                        || (DateUtils.isEqual(i.getObligationsMetOnDate(), transactionDate) && i.getDueDate().isAfter(transactionDate)))
                        .toList());

                AtomicBoolean transactionShouldBeReplayed = new AtomicBoolean(false);
                if (targetInstallments.isEmpty()) {
                    final Set<LocalDate> existingAccrualDates = accrualActivities.stream().map(LoanTransaction::getDateOf)
                            .collect(Collectors.toSet());

                    final Optional<LocalDate> nearestDueDate = installments.stream().map(LoanRepaymentScheduleInstallment::getDueDate)
                            .filter(dueDate -> !existingAccrualDates.contains(dueDate))
                            .filter(dueDate -> !DateUtils.isAfter(dueDate, businessDate)).min(Comparator.naturalOrder());

                    if (nearestDueDate.isPresent()) {
                        targetInstallments = installments.stream().filter(i -> i.getDueDate().equals(nearestDueDate.get()))
                                .collect(Collectors.toList());
                        transactionShouldBeReplayed.set(true);
                    }
                }

                calculateAccrualActivity(newLoanTransaction, loan.getCurrency(), targetInstallments, transactionShouldBeReplayed);
                targetInstallments.forEach(installment -> installmentsToAccrualActivities.put(installment, newLoanTransaction));

                if (!LoanTransaction.transactionAmountsMatch(loan.getCurrency(), accrualActivity, newLoanTransaction)
                        || transactionShouldBeReplayed.get()) {
                    createNewTransaction(accrualActivity, newLoanTransaction, changedTransactionDetail);
                }

            });

            final List<LoanRepaymentScheduleInstallment> installmentsToCreateNewAccrualActivities = loan.getRepaymentScheduleInstallments(
                    i -> !i.isDownPayment() && DateUtils.isAfter(DateUtils.getBusinessLocalDate(), i.getDueDate())
                            && !(installmentsToAccrualActivities.containsKey(i) && installmentsToAccrualActivities.get(i).isNotReversed()));

            installmentsToCreateNewAccrualActivities
                    .forEach(installment -> makeAccrualActivityTransaction(loan, installment, installment.getDueDate()));
        }
    }

    protected void createNewTransaction(LoanTransaction loanTransaction, LoanTransaction newLoanTransaction,
            ChangedTransactionDetail changedTransactionDetail) {
        loanTransaction.reverse();

        if (newLoanTransaction.isNotReversed()) {
            loanTransaction.updateExternalId(null);
            newLoanTransaction.copyLoanTransactionRelations(loanTransaction.getLoanTransactionRelations());
            // Adding Replayed relation from newly created transaction to reversed transaction
            newLoanTransaction.getLoanTransactionRelations().add(LoanTransactionRelation.linkToTransaction(newLoanTransaction,
                    loanTransaction, LoanTransactionRelationTypeEnum.REPLAYED));
        }
        changedTransactionDetail.addTransactionChange(new TransactionChangeData(loanTransaction, newLoanTransaction));
    }

    @Override
    @Transactional
    public void processAccrualActivityForLoanClosure(final @NonNull Loan loan) {
        if (!loan.getLoanProductRelatedDetail().isEnableAccrualActivityPosting()) {
            return;
        }

        final LocalDate closureDate = resolveClosureDateForAccrualActivity(loan);
        if (closureDate == null) {
            return;
        }

        // Reverse accrual activities posted after the closure date
        loanTransactionRepository.findNonReversedByLoanAndTypeAndAfterDate(loan, LoanTransactionType.ACCRUAL_ACTIVITY, closureDate)
                .forEach(this::reverseAccrualActivityTransaction);

        final Set<LocalDate> installmentDueDates = loan.getRepaymentScheduleInstallments().stream().filter(i -> !i.isDownPayment())
                .map(LoanRepaymentScheduleInstallment::getDueDate).collect(Collectors.toSet());

        final Optional<LoanTransaction> previousClosureTxnOpt = loan.getLoanTransactions().stream()
                .filter(lt -> lt.isNotReversed() && lt.isAccrualActivity()).filter(lt -> lt.getDateOf() != null)
                .filter(lt -> !DateUtils.isAfter(lt.getDateOf(), closureDate)).filter(lt -> !installmentDueDates.contains(lt.getDateOf()))
                .max(Comparator.comparing(LoanTransaction::getDateOf));

        BigDecimal feeChargesPortion = BigDecimal.ZERO;
        BigDecimal penaltyChargesPortion = BigDecimal.ZERO;
        BigDecimal interestPortion = BigDecimal.ZERO;

        // Calculate total portions from all installments
        for (LoanRepaymentScheduleInstallment installment : loan.getRepaymentScheduleInstallments()) {
            if (!installment.isDownPayment()) { // Exclude downpayment installments
                feeChargesPortion = MathUtil.add(feeChargesPortion,
                        LoanAmortizedChargeAccrualHelper.feeChargesForAccrualActivity(loan, installment));
                penaltyChargesPortion = MathUtil.add(penaltyChargesPortion, installment.getPenaltyCharges());
                interestPortion = MathUtil.add(interestPortion,
                        MathUtil.subtractToZero(installment.getInterestCharged(), installment.getCreditedInterest()));
            }
        }

        List<LoanTransaction> accrualActivities = loanTransactionRepository.findNonReversedByLoanAndType(loan,
                LoanTransactionType.ACCRUAL_ACTIVITY);

        // Check each past installment for accrual activity
        for (LoanRepaymentScheduleInstallment installment : loan.getRepaymentScheduleInstallments()) {
            if (!installment.isDownPayment() && !installment.isAdditional() && DateUtils.isBefore(installment.getDueDate(), closureDate)) {
                List<LoanTransaction> installmentAccruals = accrualActivities.stream()
                        .filter(t -> t.getDateOf().isEqual(installment.getDueDate()) && t.isNotReversed()).toList();

                if (installmentAccruals.isEmpty()) {
                    // No AAT for this installment; create one
                    makeAccrualActivityTransaction(loan, installment, installment.getDueDate());

                    // Subtract processed portions
                } else if (installmentAccruals.size() > 1) {
                    // Reverse and recreate if inconsistent or duplicate
                    installmentAccruals.forEach(this::reverseAccrualActivityTransaction);
                    makeAccrualActivityTransaction(loan, installment, installment.getDueDate());
                } else if (!validateActivityTransaction(loan, installment, installmentAccruals.getFirst())) {
                    reverseReplayAccrualActivityTransaction(loan, installmentAccruals.getFirst(), installment, installment.getDueDate());
                }
            }
        }

        // Subtract already posted accrual activities
        accrualActivities = loanTransactionRepository.findNonReversedByLoanAndType(loan, LoanTransactionType.ACCRUAL_ACTIVITY);
        for (LoanTransaction accrualActivity : accrualActivities) {
            feeChargesPortion = MathUtil.subtract(feeChargesPortion, accrualActivity.getFeeChargesPortion());
            penaltyChargesPortion = MathUtil.subtract(penaltyChargesPortion, accrualActivity.getPenaltyChargesPortion());
            interestPortion = MathUtil.subtract(interestPortion, accrualActivity.getInterestPortion());
        }

        // Skip final accrual activity creation if no portions remain
        if (MathUtil.isGreaterThanZero(feeChargesPortion) || MathUtil.isGreaterThanZero(penaltyChargesPortion)
                || MathUtil.isGreaterThanZero(interestPortion)) {
            final BigDecimal transactionAmount = MathUtil.add(feeChargesPortion, penaltyChargesPortion, interestPortion);
            if (previousClosureTxnOpt.isPresent()) {
                final ExternalId externalId = externalIdFactory.create();
                final LoanTransaction previousClosureTxn = previousClosureTxnOpt.get();
                final LoanTransaction newLoanTransaction = new LoanTransaction(loan, loan.getOffice(), LoanTransactionType.ACCRUAL_ACTIVITY,
                        closureDate, MathUtil.add(transactionAmount, previousClosureTxn.getAmount()), null,
                        MathUtil.add(interestPortion, previousClosureTxn.getInterestPortion()),
                        MathUtil.add(feeChargesPortion, previousClosureTxn.getFeeChargesPortion()),
                        MathUtil.add(penaltyChargesPortion, previousClosureTxn.getPenaltyChargesPortion()), null, false, null, externalId);
                replayAccrualActivityTransaction(loan, previousClosureTxn, newLoanTransaction);
            } else {
                final LoanTransaction newActivity = new LoanTransaction(loan, loan.getOffice(), LoanTransactionType.ACCRUAL_ACTIVITY,
                        closureDate, transactionAmount, null, interestPortion, feeChargesPortion, penaltyChargesPortion, null, false, null,
                        externalIdFactory.create());
                makeAccrualActivityTransaction(loan, newActivity);
            }
        }
    }

    @Override
    @Transactional
    public void processAccrualActivityForLoanReopen(final @NonNull Loan loan) {
        if (!loan.getLoanProductRelatedDetail().isEnableAccrualActivityPosting()) {
            return;
        }
        // grab the latest AccrualActivityTransaction
        // it does not matter if it is on an installment due date or not because it was posted due to loan close
        Optional<LoanTransaction> lastAccrualActivityMarkedToReverse = loanTransactionRepository
                .findNonReversedByLoanAndType(loan, LoanTransactionType.ACCRUAL_ACTIVITY, PageRequest.of(0, 1)) //
                .stream().findFirst();

        final Optional<LocalDate> lastAccrualActivityTransactionDate = lastAccrualActivityMarkedToReverse.map(LoanTransaction::getDateOf);
        final LocalDate today = DateUtils.getBusinessLocalDate();

        final List<LoanRepaymentScheduleInstallment> installments = loan.getRepaymentScheduleInstallments().stream().filter(installment -> {
            boolean isDueBefore = installment.getDueDate().isBefore(today);
            boolean isAfterOrEqualToLastAccrualDate = lastAccrualActivityTransactionDate
                    .map(date -> DateUtils.isAfter(installment.getDueDate(), date)
                            // if close event happened on installment due date
                            // we should reverse replay it to calculate installment related accrual parts only
                            || installment.getDueDate().isEqual(date))
                    .orElse(true);
            return isDueBefore && isAfterOrEqualToLastAccrualDate;
        }).sorted(Comparator.comparing(LoanRepaymentScheduleInstallment::getDueDate)).toList();

        for (LoanRepaymentScheduleInstallment installment : installments) {
            makeOrReplayActivity(loan, installment, lastAccrualActivityMarkedToReverse.orElse(null));
            lastAccrualActivityMarkedToReverse = Optional.empty();
        }

        if (installments.isEmpty()) {
            lastAccrualActivityMarkedToReverse.ifPresent(this::reverseAccrualActivityTransaction);
        }
    }

    private void calculateAccrualActivity(LoanTransaction loanTransaction, MonetaryCurrency currency,
            List<LoanRepaymentScheduleInstallment> targetInstallments, AtomicBoolean transactionShouldBeReplayed) {
        if (targetInstallments.isEmpty()) {
            return;
        }
        AtomicBoolean isReset = new AtomicBoolean(false);
        targetInstallments.forEach(currentInstallment -> {
            if (currentInstallment.isNotFullyPaidOff() && ((currentInstallment.getDueDate().isAfter(loanTransaction.getTransactionDate())
                    && !currentInstallment.getDueDate().isBefore(DateUtils.getBusinessLocalDate()))
                    || (currentInstallment.getDueDate().isEqual(loanTransaction.getTransactionDate())
                            && loanTransaction.getTransactionDate().equals(DateUtils.getBusinessLocalDate())))) {
                loanTransaction.reverse();
                transactionShouldBeReplayed.set(false);
            } else {
                if (!isReset.get()) {
                    loanTransaction.resetDerivedComponents();
                    isReset.set(true);
                }
                final Money principalPortion = Money.zero(currency);
                Money interestPortion = currentInstallment.getInterestCharged(currency).minus(currentInstallment.getCreditedInterest());
                final Loan loan = loanTransaction.getLoan();
                Money feeChargesPortion = LoanAmortizedChargeAccrualHelper.feeChargesForAccrualActivity(loan, currentInstallment, currency);
                Money penaltyChargesPortion = currentInstallment.getPenaltyChargesCharged(currency);

                loanTransaction.updateComponentsAndTotal(principalPortion, interestPortion, feeChargesPortion, penaltyChargesPortion);
                if ((loan.isClosedObligationsMet() || loanBalanceService.isOverPaid(loan)) && currentInstallment.isObligationsMet()
                        && currentInstallment.isTransactionDateWithinPeriod(currentInstallment.getObligationsMetOnDate())) {
                    loanTransaction.updateTransactionDate(currentInstallment.getObligationsMetOnDate());
                    transactionShouldBeReplayed.set(false);
                } else {
                    if (transactionShouldBeReplayed.get()) {
                        loanTransaction.updateTransactionDate(currentInstallment.getDueDate());
                    }
                }
            }
        });
        if (MathUtil.isZero(MathUtil.nullToZero(MathUtil.add(loanTransaction.getInterestPortion(), loanTransaction.getFeeChargesPortion(),
                loanTransaction.getPenaltyChargesPortion())))) {
            loanTransaction.reverse();
            transactionShouldBeReplayed.set(false);
        }
    }

    private Map<LocalDate, List<LoanTransaction>> loadExistingAccrualActivitiesByDate(final @NonNull Loan loan,
            final List<LoanRepaymentScheduleInstallment> installments) {
        final Set<LocalDate> dueDates = installments.stream().map(LoanRepaymentScheduleInstallment::getDueDate).collect(Collectors.toSet());

        final List<LoanTransaction> allActivities = loanTransactionRepository.findNonReversedLoanAndTypeAndDates(loan,
                LoanTransactionType.ACCRUAL_ACTIVITY, dueDates);

        return allActivities.stream().collect(Collectors.groupingBy(LoanTransaction::getDateOf));
    }

    private void makeOrReplayActivity(final @NonNull Loan loan, final @NonNull LoanRepaymentScheduleInstallment installment,
            LoanTransaction existingActivity) {
        LocalDate dueDate = installment.getDueDate();
        if (existingActivity == null) {
            makeAccrualActivityTransaction(loan, installment, dueDate);
        } else {
            reverseReplayAccrualActivityTransaction(loan, existingActivity, installment, dueDate);
        }
    }

    private void reverseReplayAccrualActivityTransaction(final @NonNull Loan loan, final @NonNull LoanTransaction loanTransaction,
            final @NonNull LoanRepaymentScheduleInstallment installment, final @NonNull LocalDate transactionDate) {
        if (validateActivityTransaction(loan, installment, loanTransaction)) {
            return;
        }

        LoanTransaction newLoanTransaction = loanTransactionAssembler.assembleAccrualActivityTransaction(loan, installment,
                transactionDate);
        if (newLoanTransaction != null) {
            replayAccrualActivityTransaction(loan, loanTransaction, newLoanTransaction);
        } else {
            reverseAccrualActivityTransaction(loanTransaction);
        }
    }

    private void replayAccrualActivityTransaction(final @NonNull Loan loan, final @NonNull LoanTransaction previousTransaction,
            final @NonNull LoanTransaction replayedTransaction) {
        replayedTransaction.copyLoanTransactionRelations(previousTransaction.getLoanTransactionRelations());
        replayedTransaction.getLoanTransactionRelations().add(LoanTransactionRelation.linkToTransaction(replayedTransaction,
                previousTransaction, LoanTransactionRelationTypeEnum.REPLAYED));

        replayedTransaction.updateExternalId(previousTransaction.getExternalId());
        previousTransaction.reverse();
        previousTransaction.updateExternalId(null);
        loanAccountService.saveLoanTransactionWithDataIntegrityViolationChecks(previousTransaction);

        loanAccountService.saveLoanTransactionWithDataIntegrityViolationChecks(replayedTransaction);
        loan.addLoanTransaction(replayedTransaction);
        journalEntryPoster.postJournalEntriesForLoanTransaction(replayedTransaction, false, false);

        LoanAdjustTransactionBusinessEvent.Data data = new LoanAdjustTransactionBusinessEvent.Data(previousTransaction);
        data.setNewTransactionDetail(replayedTransaction);
        businessEventNotifierService.notifyPostBusinessEvent(new LoanAdjustTransactionBusinessEvent(data));
    }

    private boolean validateActivityTransaction(final @NonNull Loan loan, final @NonNull LoanRepaymentScheduleInstallment installment,
            final @NonNull LoanTransaction transaction) {
        return DateUtils.isEqual(installment.getDueDate(), transaction.getDateOf())
                && MathUtil.isEqualTo(transaction.getInterestPortion(),
                        MathUtil.subtractToZero(installment.getInterestCharged(), installment.getCreditedInterest()))
                && MathUtil.isEqualTo(transaction.getFeeChargesPortion(),
                        LoanAmortizedChargeAccrualHelper.feeChargesForAccrualActivity(loan, installment))
                && MathUtil.isEqualTo(transaction.getPenaltyChargesPortion(), installment.getPenaltyCharges());
    }

    private void reverseAccrualActivityTransaction(final @NonNull LoanTransaction loanTransaction) {
        loanTransaction.reverse();

        LoanAdjustTransactionBusinessEvent.Data data = new LoanAdjustTransactionBusinessEvent.Data(loanTransaction);
        businessEventNotifierService.notifyPostBusinessEvent(new LoanAdjustTransactionBusinessEvent(data));
    }

    private void makeAccrualActivityTransaction(final @NonNull Loan loan, final @NonNull LoanRepaymentScheduleInstallment installment,
            final @NonNull LocalDate transactionDate) {
        LoanTransaction newAccrualActivityTransaction = loanTransactionAssembler.assembleAccrualActivityTransaction(loan, installment,
                transactionDate);

        if (newAccrualActivityTransaction != null) {
            LoanTransaction savedNewTransaction = makeAccrualActivityTransaction(loan, newAccrualActivityTransaction);
            loan.addLoanTransaction(savedNewTransaction);
            journalEntryPoster.postJournalEntriesForLoanTransaction(savedNewTransaction, false, false);
        }
    }

    private LoanTransaction makeAccrualActivityTransaction(final @NonNull Loan loan,
            @NonNull LoanTransaction newAccrualActivityTransaction) {
        businessEventNotifierService.notifyPreBusinessEvent(new LoanTransactionAccrualActivityPreBusinessEvent(loan));
        LoanTransaction savedNewAccrualActivityTransaction = loanAccountService
                .saveLoanTransactionWithDataIntegrityViolationChecks(newAccrualActivityTransaction);
        businessEventNotifierService
                .notifyPostBusinessEvent(new LoanTransactionAccrualActivityPostBusinessEvent(savedNewAccrualActivityTransaction));
        return savedNewAccrualActivityTransaction;
    }

    private LocalDate resolveClosureDateForAccrualActivity(final @NonNull Loan loan) {
        return loanBalanceService.isOverPaid(loan) ? loan.getOverpaidOnDate() : loan.getClosedOnDate();
    }

}
