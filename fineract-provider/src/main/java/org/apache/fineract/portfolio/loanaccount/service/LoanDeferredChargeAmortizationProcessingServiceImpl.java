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
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.event.business.domain.BusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationIncomeType;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationPeriodType;
import org.apache.fineract.portfolio.loanaccount.domain.AmortizationType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMapping;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.util.EqualAmortizationUtil;
import org.jspecify.annotations.NonNull;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
public class LoanDeferredChargeAmortizationProcessingServiceImpl implements LoanDeferredChargeAmortizationProcessingService {

    private final LoanTransactionRepository loanTransactionRepository;
    private final LoanDeferredChargeBalanceRepository loanDeferredChargeBalanceRepository;
    private final BusinessEventNotifierService businessEventNotifierService;
    private final LoanJournalEntryPoster journalEntryPoster;
    private final ExternalIdFactory externalIdFactory;
    private final LoanAmortizationAllocationService loanAmortizationAllocationService;

    @Override
    @Transactional
    public void processDeferredChargeAmortizationTillDate(@NonNull final Loan loan, @NonNull final LocalDate tillDate,
            final boolean addJournal) {
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId());
        if (balances.isEmpty()) {
            return;
        }

        final LocalDate maturityDate = loan.getMaturityDate() != null ? loan.getMaturityDate() : tillDate;
        LocalDate tillDatePlusOne = tillDate.plusDays(1);
        if (tillDatePlusOne.isAfter(maturityDate)) {
            tillDatePlusOne = maturityDate;
        }

        final List<LoanAmortizationAllocationMapping> amMappings = new ArrayList<>();
        final List<LoanAmortizationAllocationMapping> amAdjMappings = new ArrayList<>();
        BigDecimal amFee = BigDecimal.ZERO;
        BigDecimal amInterest = BigDecimal.ZERO;
        BigDecimal adjFee = BigDecimal.ZERO;
        BigDecimal adjInterest = BigDecimal.ZERO;

        for (final LoanDeferredChargeBalance balance : balances) {
            BigDecimal amortizationAmount;
            AmortizationType amortizationType;
            if (!balance.isDeleted()) {
                if (balance.getCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE) {
                    // EFFECTIVE_RATE recognition is out of scope for this COB step; leave unrecognized untouched.
                    continue;
                }
                final List<LoanTransaction> adjustments = loanTransactionRepository.findAdjustments(balance.getLoanTransaction());
                final BigDecimal alreadyAmortizedAmount = loanAmortizationAllocationService
                        .calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(), loan.getId());
                if (MathUtil.isZero(balance.getUnrecognizedAmount()) && adjustments.isEmpty()) {
                    continue;
                }
                final LocalDate windowEnd = resolveWindowEnd(balance, maturityDate);
                final BigDecimal amortizationTillDate = EqualAmortizationUtil
                        .calculateTotalAmortizationTillDate(balance.getAmount(), balance.getDate(),
                                EqualAmortizationUtil.toAdjustments(adjustments), windowEnd, tillDatePlusOne, loan.getCurrency())
                        .getAmount();
                if (alreadyAmortizedAmount.compareTo(amortizationTillDate) > 0) {
                    amortizationAmount = alreadyAmortizedAmount.subtract(amortizationTillDate);
                    amortizationType = AmortizationType.AM_ADJ;
                } else {
                    amortizationAmount = amortizationTillDate.subtract(alreadyAmortizedAmount);
                    amortizationType = AmortizationType.AM;
                }
                balance.setUnrecognizedAmount(MathUtil.subtract(balance.getAmount(), balance.getAmountAdjustment(), amortizationTillDate));
            } else {
                amortizationAmount = balance.getAmount().subtract(balance.getUnrecognizedAmount());
                amortizationType = AmortizationType.AM_ADJ;
                balance.setClosed(true);
            }
            if (!MathUtil.isGreaterThanZero(amortizationAmount)) {
                continue;
            }
            final LoanAmortizationAllocationMapping mapping = loanAmortizationAllocationService
                    .createAmortizationAllocationMappingWithBaseLoanTransaction(balance.getLoanTransaction(), amortizationAmount,
                            amortizationType);
            final boolean interestIncome = balance.getIncomeType() == ChargeAmortizationIncomeType.INTEREST;
            if (amortizationType == AmortizationType.AM) {
                amMappings.add(mapping);
                if (interestIncome) {
                    amInterest = MathUtil.add(amInterest, amortizationAmount);
                } else {
                    amFee = MathUtil.add(amFee, amortizationAmount);
                }
            } else {
                amAdjMappings.add(mapping);
                if (interestIncome) {
                    adjInterest = MathUtil.add(adjInterest, amortizationAmount);
                } else {
                    adjFee = MathUtil.add(adjFee, amortizationAmount);
                }
            }
        }

        loanDeferredChargeBalanceRepository.saveAll(balances);
        saveAmortizationTransactions(loan, tillDate, addJournal, amFee, amInterest, adjFee, adjInterest, amMappings, amAdjMappings);
    }

    @Override
    @Transactional
    public void processDeferredChargeAmortizationForDeletedBalances(@NonNull final Loan loan, @NonNull final LocalDate transactionDate,
            final boolean addJournal) {
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId())
                .stream().filter(LoanDeferredChargeBalance::isDeleted).toList();
        if (balances.isEmpty()) {
            return;
        }

        final List<LoanAmortizationAllocationMapping> amAdjMappings = new ArrayList<>();
        BigDecimal adjFee = BigDecimal.ZERO;
        BigDecimal adjInterest = BigDecimal.ZERO;
        for (final LoanDeferredChargeBalance balance : balances) {
            final BigDecimal amortizationAmount = balance.getAmount().subtract(balance.getUnrecognizedAmount());
            balance.setClosed(true);
            if (!MathUtil.isGreaterThanZero(amortizationAmount)) {
                continue;
            }
            amAdjMappings.add(loanAmortizationAllocationService.createAmortizationAllocationMappingWithBaseLoanTransaction(
                    balance.getLoanTransaction(), amortizationAmount, AmortizationType.AM_ADJ));
            if (balance.getIncomeType() == ChargeAmortizationIncomeType.INTEREST) {
                adjInterest = MathUtil.add(adjInterest, amortizationAmount);
            } else {
                adjFee = MathUtil.add(adjFee, amortizationAmount);
            }
        }
        loanDeferredChargeBalanceRepository.saveAll(balances);
        saveAmortizationTransactions(loan, transactionDate, addJournal, BigDecimal.ZERO, BigDecimal.ZERO, adjFee, adjInterest, List.of(),
                amAdjMappings);
    }

    /**
     * Builds AM / AM_ADJ transactions from the gross mapping totals of this run (not income-type nets). Each mapping is
     * attached to the matching transaction type so allocation rows are never dropped when AM and AM_ADJ cancel in a
     * net. Up to two transactions per run when both directions exist (tech-lead: two is fine when types differ).
     */
    private void saveAmortizationTransactions(final Loan loan, final LocalDate transactionDate, final boolean addJournal,
            final BigDecimal amFee, final BigDecimal amInterest, final BigDecimal adjFee, final BigDecimal adjInterest,
            final List<LoanAmortizationAllocationMapping> amMappings, final List<LoanAmortizationAllocationMapping> amAdjMappings) {
        if (MathUtil.isGreaterThanZero(amFee) || MathUtil.isGreaterThanZero(amInterest)) {
            saveAmortizationTransaction(loan, transactionDate, addJournal, true, amFee, amInterest, amMappings);
        }
        if (MathUtil.isGreaterThanZero(adjFee) || MathUtil.isGreaterThanZero(adjInterest)) {
            saveAmortizationTransaction(loan, transactionDate, addJournal, false, adjFee, adjInterest, amAdjMappings);
        }
    }

    private void saveAmortizationTransaction(final Loan loan, final LocalDate transactionDate, final boolean addJournal,
            final boolean isAmortization, final BigDecimal feeAbs, final BigDecimal interestAbs,
            final List<LoanAmortizationAllocationMapping> loanAmortizationAllocationMappings) {
        LoanTransaction transaction = isAmortization
                ? LoanTransaction.deferredChargeAmortization(loan, transactionDate, feeAbs, interestAbs, externalIdFactory.create())
                : LoanTransaction.deferredChargeAmortizationAdjustment(loan, transactionDate, feeAbs, interestAbs,
                        externalIdFactory.create());
        loan.addLoanTransaction(transaction);

        transaction = loanTransactionRepository.saveAndFlush(transaction);
        final LoanTransaction finalTransaction = transaction;
        loanAmortizationAllocationMappings.forEach(loanAmortizationAllocationMapping -> loanAmortizationAllocationService
                .setAmortizationTransactionDataAndSaveAmortizationAllocationMapping(loanAmortizationAllocationMapping, finalTransaction));

        if (addJournal) {
            journalEntryPoster.postJournalEntriesForLoanTransaction(transaction, false, false);
        }

        final BusinessEvent<?> event = isAmortization ? new LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent(transaction)
                : new LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent(transaction);
        businessEventNotifierService.notifyPostBusinessEvent(event);
    }

    /**
     * FULL_LOAN_TERM → current maturity. NUMBER_OF_DAYS → min(stored window end, maturity) at calculation time. Missing
     * stored window end falls back to maturity.
     */
    static LocalDate resolveWindowEnd(final LoanDeferredChargeBalance balance, final LocalDate maturityDate) {
        if (balance.getPeriodType() == ChargeAmortizationPeriodType.NUMBER_OF_DAYS && balance.getWindowEndDate() != null) {
            return DateUtils.isAfter(balance.getWindowEndDate(), maturityDate) ? maturityDate : balance.getWindowEndDate();
        }
        return maturityDate;
    }
}
