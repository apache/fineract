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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanDeferredChargeTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationPeriodType;
import org.apache.fineract.portfolio.loanaccount.data.AmortizationAllocationMappingDTO;
import org.apache.fineract.portfolio.loanaccount.domain.AmortizationType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@RequiredArgsConstructor
public class LoanDeferredChargeWritePlatformServiceImpl implements LoanDeferredChargeWritePlatformService {

    private final LoanTransactionRepository loanTransactionRepository;
    private final LoanDeferredChargeBalanceRepository deferredChargeBalanceRepository;
    private final BusinessEventNotifierService businessEventNotifierService;
    private final ExternalIdFactory externalIdFactory;
    private final LoanJournalEntryPoster journalEntryPoster;
    private final LoanAmortizationAllocationService loanAmortizationAllocationService;
    private final LoanAmortizationAllocationMappingRepository loanAmortizationAllocationMappingRepository;

    @Override
    @Transactional
    public void createForEffectiveCharge(final Loan loan, final LoanCharge loanCharge, final LocalDate transactionDate) {
        // A charge waived before it became effective never defers any income.
        if (loanCharge == null || !loanCharge.isAmortized() || loanCharge.isWaived()) {
            return;
        }
        // Remaining deferred income was released on charge-off; do not open a new deferral while charged off.
        if (loan != null && loan.isChargedOff()) {
            return;
        }
        // Future-dated specified-due-date charges wait until due (e.g. a later COB run); never post a future
        // DEFERRED_CHARGE.
        if (loanCharge.isSpecifiedDueDate() && DateUtils.isAfter(loanCharge.getDueLocalDate(), DateUtils.getBusinessLocalDate())) {
            return;
        }
        // Open or closed: a closed (fully amortized) balance still means this charge was already deferred.
        if (loanCharge.getId() != null
                && deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalse(loanCharge.getId()).isPresent()) {
            log.debug("Skipping DEFERRED_CHARGE for loan charge {}: non-deleted balance already exists", loanCharge.getId());
            return;
        }

        final Money amount = Money.of(loan.getCurrency(), loanCharge.amount());
        final LoanTransaction deferredChargeTransaction = LoanTransaction.deferredCharge(loan, amount, transactionDate,
                externalIdFactory.create());
        loan.addLoanTransaction(deferredChargeTransaction);
        loanTransactionRepository.saveAndFlush(deferredChargeTransaction);

        final LoanDeferredChargeBalance balance = new LoanDeferredChargeBalance();
        balance.setLoan(loan);
        balance.setLoanCharge(loanCharge);
        balance.setLoanTransaction(deferredChargeTransaction);
        balance.setDate(transactionDate);
        balance.setAmount(deferredChargeTransaction.getAmount());
        balance.setUnrecognizedAmount(deferredChargeTransaction.getAmount());
        balance.setPeriodType(loanCharge.getAmortizationPeriodType());
        balance.setCalculationType(loanCharge.getAmortizationCalculationType());
        balance.setIncomeType(loanCharge.getAmortizationIncomeType());
        balance.setWindowEndDate(resolveWindowEndDate(loanCharge, transactionDate));
        deferredChargeBalanceRepository.saveAndFlush(balance);

        journalEntryPoster.postJournalEntriesForLoanTransaction(deferredChargeTransaction, false, false);

        businessEventNotifierService
                .notifyPostBusinessEvent(new LoanDeferredChargeTransactionCreatedBusinessEvent(deferredChargeTransaction));

        applyEarlierChargeAdjustments(loan, balance);
    }

    /**
     * Charge adjustments made before the deferral debited fee income. Move them to the deferred income of the new
     * balance.
     */
    private void applyEarlierChargeAdjustments(final Loan loan, final LoanDeferredChargeBalance balance) {
        final List<LoanTransaction> earlierAdjustments = loan.getLoanTransactions().stream().filter(LoanTransaction::isChargeAdjustment)
                .filter(adjustment -> adjustment.getLoanTransactionRelations().stream()
                        .anyMatch(relation -> LoanTransactionRelationTypeEnum.CHARGE_ADJUSTMENT.equals(relation.getRelationType())
                                && balance.getLoanCharge().equals(relation.getToCharge())))
                .filter(adjustment -> adjustment.getLoanTransactionRelations().stream()
                        .noneMatch(relation -> LoanTransactionRelationTypeEnum.ADJUSTMENT.equals(relation.getRelationType())))
                .toList();
        for (final LoanTransaction adjustment : earlierAdjustments) {
            if (journalEntryPoster.isAccountingClosedFor(adjustment)) {
                log.debug("Charge adjustment {} stays on fee income: the accounting is closed for its date", adjustment.getId());
                continue;
            }
            applyChargeLifecycleAdjustment(balance.getLoanCharge(), adjustment, adjustment.getAmount());
            loanTransactionRepository.saveAndFlush(adjustment);
            journalEntryPoster.repostJournalEntriesForLoanTransaction(adjustment);
        }
    }

    @Override
    @Transactional
    public void createDueSpecifiedDueDateDeferrals(final Loan loan, final LocalDate asOfDate) {
        if (loan == null || asOfDate == null) {
            return;
        }
        for (final LoanCharge charge : loan.getCharges()) {
            if (charge.isActive() && charge.isAmortized() && charge.isSpecifiedDueDate() && !charge.isWaived()
                    && !DateUtils.isAfter(charge.getDueLocalDate(), asOfDate)) {
                createForEffectiveCharge(loan, charge, charge.getDueLocalDate());
            }
        }
    }

    @Override
    @Transactional
    public void resetBalance(final Long loanId) {
        deferredChargeBalanceRepository.delete((root, _, criteriaBuilder) -> criteriaBuilder.equal(root.get("loan").get("id"), loanId));
    }

    @Override
    @Transactional
    public Optional<LoanTransaction> reverseForLoanCharge(final Long loanChargeId) {
        // Include closed balances: undo must still reverse the DEFERRED_CHARGE after the balance was closed.
        return deferredChargeBalanceRepository.findByLoanChargeIdAndDeletedFalse(loanChargeId).map(balance -> {
            final LoanTransaction deferredChargeTransaction = balance.getLoanTransaction();
            deferredChargeTransaction.reverse();
            balance.setDeleted(true);
            deferredChargeBalanceRepository.saveAndFlush(balance);
            return deferredChargeTransaction;
        });
    }

    @Override
    @Transactional
    public void applyChargeLifecycleAdjustment(final LoanCharge loanCharge, final LoanTransaction lifecycleTransaction,
            final BigDecimal adjustmentAmount) {
        if (loanCharge == null || !loanCharge.isAmortized() || loanCharge.getId() == null || lifecycleTransaction == null
                || MathUtil.isEmpty(adjustmentAmount) || !MathUtil.isGreaterThanZero(adjustmentAmount)) {
            return;
        }
        final Optional<LoanDeferredChargeBalance> balanceOpt = deferredChargeBalanceRepository
                .findByLoanChargeIdAndDeletedFalseAndClosedFalse(loanCharge.getId());
        if (balanceOpt.isEmpty()) {
            return;
        }
        final LoanDeferredChargeBalance balance = balanceOpt.get();
        final Loan loan = balance.getLoan();
        // A waive dated on or before the charge-off date (existing due-date rule) replays the charge-off without the
        // fee, so the waive itself clears the fee: open-loan balance path and normal waive journals.
        if (loan != null && loan.isChargedOff() && !isClearedByLifecycleTransaction(loan, lifecycleTransaction)) {
            // Charge-off already released unrecognized into charged_off. Waive does not touch the balance; charge
            // adjustment reduces charged_off so recognized + charged_off + adjusted still equals the deferred amount.
            if (lifecycleTransaction.isChargesWaiver()) {
                return;
            }
            if (!lifecycleTransaction.isChargeAdjustment()) {
                return;
            }
            balance.setAmountAdjustment(MathUtil.nullToZero(balance.getAmountAdjustment()).add(adjustmentAmount));
            recalculateChargedOffAmount(balance);
            LoanTransactionRelation.linkToTransaction(lifecycleTransaction, balance.getLoanTransaction(),
                    LoanTransactionRelationTypeEnum.ADJUSTMENT);
            deferredChargeBalanceRepository.saveAndFlush(balance);
            return;
        }
        balance.setAmountAdjustment(MathUtil.nullToZero(balance.getAmountAdjustment()).add(adjustmentAmount));
        if (loan != null && loan.isChargedOff()) {
            // The lifecycle transaction clears the fee, not the charge-off: drop charged_off so unrecognized is
            // recomputed from amount − adjustment − already amortized (charge-off reverse-replay reverses RELATED
            // release separately).
            balance.setChargedOffAmount(BigDecimal.ZERO);
        }
        recalculateUnrecognizedAmount(balance);
        LoanTransactionRelation.linkToTransaction(lifecycleTransaction, balance.getLoanTransaction(),
                LoanTransactionRelationTypeEnum.ADJUSTMENT);
        deferredChargeBalanceRepository.saveAndFlush(balance);
    }

    private static boolean isClearedByLifecycleTransaction(final Loan loan, final LoanTransaction lifecycleTransaction) {
        final LocalDate transactionDate = lifecycleTransaction.getTransactionDate();
        final LocalDate chargedOffOn = loan.getChargedOffOnDate();
        return DateUtils.isBefore(transactionDate, chargedOffOn)
                || (lifecycleTransaction.isChargesWaiver() && DateUtils.isEqual(transactionDate, chargedOffOn));
    }

    @Override
    @Transactional
    public void restoreChargeLifecycleAdjustment(final LoanTransaction lifecycleTransaction) {
        if (lifecycleTransaction == null || lifecycleTransaction.getId() == null) {
            return;
        }
        final LoanDeferredChargeBalance balance = deferredChargeBalanceRepository.findBalanceForAdjustment(lifecycleTransaction.getId());
        if (balance == null) {
            return;
        }
        final BigDecimal adjustmentAmount = MathUtil.nullToZero(lifecycleTransaction.getAmount());
        balance.setAmountAdjustment(MathUtil.negativeToZero(MathUtil.nullToZero(balance.getAmountAdjustment()).subtract(adjustmentAmount)));
        final Loan loan = balance.getLoan();
        if (loan != null && loan.isChargedOff()) {
            recalculateChargedOffAmount(balance);
        } else {
            recalculateUnrecognizedAmount(balance);
        }
        deferredChargeBalanceRepository.saveAndFlush(balance);
    }

    /**
     * Sets unrecognized = amount − amount_adjustment − already amortized, clipped at zero. When already amortized is
     * above the new net amount, unrecognized stays zero until the next amortization run reverses the excess.
     */
    private void recalculateUnrecognizedAmount(final LoanDeferredChargeBalance balance) {
        final BigDecimal alreadyAmortized = loanAmortizationAllocationService
                .calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(), balance.getLoan().getId());
        balance.setUnrecognizedAmount(MathUtil.negativeToZero(
                MathUtil.subtract(balance.getAmount(), MathUtil.nullToZero(balance.getAmountAdjustment()), alreadyAmortized)));
    }

    /**
     * While charged off, charged_off = amount − amount_adjustment − fee income recognized before the charge-off
     * release. It is negative when a charge adjustment is above the charged-off amount: the charge adjustment then also
     * takes back income recognized before the charge-off, and recognized + charged_off + adjusted stays the deferred
     * amount. Fee income is alreadyAmortized minus AM mappings whose amortization transaction is RELATED to charge-off.
     * Same formula on apply and restore so reverse after an oversize adjustment restores the pre-adjust charged_off.
     */
    private void recalculateChargedOffAmount(final LoanDeferredChargeBalance balance) {
        final Long baseTransactionId = balance.getLoanTransaction().getId();
        final Long loanId = balance.getLoan().getId();
        final BigDecimal alreadyAmortized = loanAmortizationAllocationService.calculateAlreadyAmortizedAmount(baseTransactionId, loanId);
        final BigDecimal chargeOffRelease = chargeOffReleaseAmortizedAmount(baseTransactionId, loanId);
        final BigDecimal recognizedBeforeChargeOff = MathUtil.negativeToZero(alreadyAmortized.subtract(chargeOffRelease));
        balance.setChargedOffAmount(
                MathUtil.subtract(balance.getAmount(), MathUtil.nullToZero(balance.getAmountAdjustment()), recognizedBeforeChargeOff));
    }

    private BigDecimal chargeOffReleaseAmortizedAmount(final Long baseTransactionId, final Long loanId) {
        final List<AmortizationAllocationMappingDTO> amMappings = loanAmortizationAllocationMappingRepository
                .findAmortizationMappingsByBaseTransactionAndLoan(baseTransactionId, loanId).stream()
                .filter(mapping -> mapping.getAmortizationType() == AmortizationType.AM).toList();
        if (amMappings.isEmpty()) {
            return BigDecimal.ZERO;
        }
        final Map<Long, LoanTransaction> amortizationById = loanTransactionRepository
                .findAllById(
                        amMappings.stream().map(AmortizationAllocationMappingDTO::getAmortizationLoanTransactionId).distinct().toList())
                .stream().collect(Collectors.toMap(LoanTransaction::getId, txn -> txn));
        BigDecimal total = BigDecimal.ZERO;
        for (final AmortizationAllocationMappingDTO mapping : amMappings) {
            final LoanTransaction amortizationTxn = amortizationById.get(mapping.getAmortizationLoanTransactionId());
            if (amortizationTxn == null || amortizationTxn.isReversed()) {
                continue;
            }
            final boolean relatedToChargeOff = amortizationTxn.getLoanTransactionRelations().stream()
                    .anyMatch(relation -> LoanTransactionRelationTypeEnum.RELATED.equals(relation.getRelationType())
                            && relation.getToTransaction() != null && relation.getToTransaction().isChargeOff());
            if (relatedToChargeOff) {
                total = total.add(MathUtil.nullToZero(mapping.getAmount()));
            }
        }
        return total;
    }

    private static LocalDate resolveWindowEndDate(final LoanCharge loanCharge, final LocalDate windowStart) {
        if (loanCharge.getAmortizationPeriodType() != ChargeAmortizationPeriodType.NUMBER_OF_DAYS
                || loanCharge.getAmortizationDays() == null) {
            return null;
        }
        return windowStart.plusDays(loanCharge.getAmortizationDays());
    }
}
