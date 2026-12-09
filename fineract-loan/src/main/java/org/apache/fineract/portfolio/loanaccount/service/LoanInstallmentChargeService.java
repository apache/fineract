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
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanInstallmentCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanOverdueInstallmentCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;

@RequiredArgsConstructor
public class LoanInstallmentChargeService {

    public void updateInstallmentCharges(final LoanCharge loanCharge) {
        final List<LoanInstallmentCharge> newChargeInstallments = generateInstallmentLoanCharges(loanCharge.getLoan(), loanCharge);

        if (loanCharge.getLoanInstallmentCharge().isEmpty()) {
            loanCharge.getLoanInstallmentCharge().addAll(newChargeInstallments);
        } else {
            final Map<Integer, LoanInstallmentCharge> newChargeMap = new HashMap<>();
            for (final LoanInstallmentCharge newCharge : newChargeInstallments) {
                if (newCharge.getInstallment() != null && newCharge.getInstallment().getInstallmentNumber() != null) {
                    newChargeMap.put(newCharge.getInstallment().getInstallmentNumber(), newCharge);
                }
            }

            final Collection<LoanInstallmentCharge> chargesToRemoveFromLoanCharge = new HashSet<>();
            final Collection<LoanInstallmentCharge> chargesToAddIntoLoanCharge = new HashSet<>();

            for (final LoanInstallmentCharge oldCharge : loanCharge.getLoanInstallmentCharge()) {
                final Integer oldInstallmentNumber = oldCharge.getInstallment().getInstallmentNumber();

                if (newChargeMap.containsKey(oldInstallmentNumber)) {
                    chargesToRemoveFromLoanCharge.add(oldCharge);
                    oldCharge.getInstallment().getInstallmentCharges().remove(oldCharge);
                    chargesToAddIntoLoanCharge.add(newChargeMap.get(oldInstallmentNumber));
                    newChargeMap.remove(oldInstallmentNumber);
                } else {
                    chargesToRemoveFromLoanCharge.add(oldCharge);
                    oldCharge.getInstallment().getInstallmentCharges().remove(oldCharge);
                }
            }

            chargesToAddIntoLoanCharge.addAll(newChargeMap.values());

            loanCharge.getLoanInstallmentCharge().removeAll(chargesToRemoveFromLoanCharge);
            loanCharge.getLoanInstallmentCharge().addAll(chargesToAddIntoLoanCharge);
        }
        if (loanCharge.getLoan().isProgressiveSchedule()) {
            waiveInstallmentChargesAgain(loanCharge, newChargeInstallments);
        }

        Money totalAmount = Money.zero(loanCharge.getLoan().getCurrency());
        for (LoanInstallmentCharge charge : loanCharge.getLoanInstallmentCharge()) {
            totalAmount = totalAmount.plus(charge.getAmount());
        }
        loanCharge.setAmount(totalAmount.getAmount());
    }

    public void updateInstallmentCharges(final LoanCharge loanCharge, final LocalDate transactionDate) {
        final List<LoanInstallmentCharge> newChargeInstallments = generateInstallmentLoanCharges(loanCharge.getLoan(), loanCharge,
                transactionDate);

        if (loanCharge.getLoanInstallmentCharge().isEmpty()) {
            loanCharge.getLoanInstallmentCharge().addAll(newChargeInstallments);
        } else {
            final List<LoanInstallmentCharge> oldLoanInstallmentCharges = loanCharge
                    .getLoanInstallmentCharge().stream().filter(i -> i != null && !i.isPaid() && i.getInstallment() != null
                            && i.getInstallment().getDueDate() != null && !i.getInstallment().getDueDate().isBefore(transactionDate))
                    .toList();

            final Map<Integer, LoanInstallmentCharge> newChargeMap = new HashMap<>();
            for (final LoanInstallmentCharge newCharge : newChargeInstallments) {
                if (newCharge.getInstallment() != null && newCharge.getInstallment().getInstallmentNumber() != null) {
                    newChargeMap.put(newCharge.getInstallment().getInstallmentNumber(), newCharge);
                }
            }

            final Collection<LoanInstallmentCharge> chargesToRemoveFromLoanCharge = new HashSet<>();
            final Collection<LoanInstallmentCharge> chargesToAddIntoLoanCharge = new HashSet<>();

            for (final LoanInstallmentCharge oldCharge : oldLoanInstallmentCharges) {
                final Integer oldInstallmentNumber = oldCharge.getInstallment().getInstallmentNumber();

                if (newChargeMap.containsKey(oldInstallmentNumber)) {
                    chargesToRemoveFromLoanCharge.add(oldCharge);
                    oldCharge.getInstallment().getInstallmentCharges().remove(oldCharge);
                    chargesToAddIntoLoanCharge.add(newChargeMap.get(oldInstallmentNumber));
                    newChargeMap.remove(oldInstallmentNumber);
                } else {
                    chargesToRemoveFromLoanCharge.add(oldCharge);
                    oldCharge.getInstallment().getInstallmentCharges().remove(oldCharge);
                }
            }

            chargesToAddIntoLoanCharge.addAll(newChargeMap.values());

            loanCharge.getLoanInstallmentCharge().removeAll(chargesToRemoveFromLoanCharge);
            loanCharge.getLoanInstallmentCharge().addAll(chargesToAddIntoLoanCharge);
        }
        if (loanCharge.getLoan().isProgressiveSchedule()) {
            waiveInstallmentChargesAgain(loanCharge, newChargeInstallments);
        }

        Money totalAmount = Money.zero(loanCharge.getLoan().getCurrency());
        for (LoanInstallmentCharge charge : loanCharge.getLoanInstallmentCharge()) {
            totalAmount = totalAmount.plus(charge.getAmount());
        }
        loanCharge.setAmount(totalAmount.getAmount());
    }

    public void clearLoanInstallmentChargesBeforeRegeneration(final LoanCharge loanCharge) {
        /*
         * JW https://issues.apache.org/jira/browse/FINERACT-1557 For loan installment charges only : Clear down
         * installment charges from the loanCharge and from each of the repayment installments and allow them to be
         * recalculated fully anew. This patch is to avoid the 'merging' of existing and regenerated installment charges
         * which results in the installment charges being deleted on loan approval if the schedule is regenerated. Not
         * pretty. updateInstallmentCharges in LoanCharge.java: the merging looks like it will work but doesn't so this
         * patch simply hits the part which 'adds all' rather than merge. Possibly an ORM issue. The issue could be to
         * do with the fact that, on approval, the "recalculateLoanCharge" happens twice (probably 2 schedule
         * regenerations) whereas it only happens once on Submit and Disburse (and no problems with them)
         *
         * if (this.loanInstallmentCharge.isEmpty()) { this.loanInstallmentCharge.addAll(newChargeInstallments);
         */
        Loan loan = loanCharge.getLoan();
        if (!loan.isSubmittedAndPendingApproval() && !loan.isApproved()) {
            return;
        } // doing for both just in case status is not
          // updated at this points
        if (loanCharge.isInstalmentFee()) {
            loanCharge.clearLoanInstallmentCharges();
            for (final LoanRepaymentScheduleInstallment installment : loan.getRepaymentScheduleInstallments()) {
                if (installment.isRecalculatedInterestComponent()) {
                    continue; // JW: does this in generateInstallmentLoanCharges - but don't understand it
                }
                installment.getInstallmentCharges().clear();
            }
        }
    }

    public void updateOverdueScheduleInstallment(final Loan loan, final LoanCharge loanCharge) {
        if (loanCharge.isOverdueInstallmentCharge() && loanCharge.isActive()) {
            LoanOverdueInstallmentCharge overdueInstallmentCharge = loanCharge.getOverdueInstallmentCharge();
            if (overdueInstallmentCharge != null) {
                Integer installmentNumber = overdueInstallmentCharge.getInstallment().getInstallmentNumber();
                LoanRepaymentScheduleInstallment installment = loan.fetchRepaymentScheduleInstallment(installmentNumber);
                overdueInstallmentCharge.updateLoanRepaymentScheduleInstallment(installment);
            }
        }
    }

    private List<LoanInstallmentCharge> generateInstallmentLoanCharges(final Loan loan, final LoanCharge loanCharge) {
        final List<LoanInstallmentCharge> loanChargePerInstallments = new ArrayList<>();
        if (loanCharge.isInstalmentFee()) {
            final List<LoanRepaymentScheduleInstallment> installments = loan.getRepaymentScheduleInstallments().stream()
                    .filter(i -> !i.isDownPayment() && !i.isAdditional() && !i.isReAged()).toList();
            for (final LoanRepaymentScheduleInstallment installment : installments) {
                BigDecimal amount;
                if (loanCharge.getChargeCalculation().isFlat()) {
                    amount = loanCharge.amountOrPercentage();
                } else {
                    amount = calculateInstallmentChargeAmount(loan, loanCharge.getChargeCalculation(), loanCharge.getPercentage(),
                            installment).getAmount();
                }
                final LoanInstallmentCharge loanInstallmentCharge = new LoanInstallmentCharge(amount, loanCharge, installment);
                installment.getInstallmentCharges().add(loanInstallmentCharge);
                loanChargePerInstallments.add(loanInstallmentCharge);
            }
        }
        return loanChargePerInstallments;
    }

    private List<LoanInstallmentCharge> generateInstallmentLoanCharges(final Loan loan, final LoanCharge loanCharge,
            final LocalDate transactionDate) {
        final List<LoanInstallmentCharge> loanChargePerInstallments = new ArrayList<>();
        if (loanCharge.isInstalmentFee()) {
            final List<LoanRepaymentScheduleInstallment> installments = loan.getRepaymentScheduleInstallments().stream()
                    .filter(i -> i != null && i.isNotFullyPaidOff() && i.getDueDate() != null && !i.getDueDate().isBefore(transactionDate))
                    .toList();
            for (final LoanRepaymentScheduleInstallment installment : installments) {
                BigDecimal amount;
                if (loanCharge.getChargeCalculation().isFlat()) {
                    amount = loanCharge.amountOrPercentage();
                } else {
                    amount = calculateInstallmentChargeAmount(loan, loanCharge.getChargeCalculation(), loanCharge.getPercentage(),
                            installment).getAmount();
                }
                final LoanInstallmentCharge loanInstallmentCharge = new LoanInstallmentCharge(amount, loanCharge, installment);
                installment.getInstallmentCharges().add(loanInstallmentCharge);
                loanChargePerInstallments.add(loanInstallmentCharge);
            }
        }
        return loanChargePerInstallments;
    }

    /**
     * Waives the installment charges, which were made anew, again as the installment fee waivers on the regular
     * installments waived them: the waivers are not reprocessed. A waiver made after a re-age was made on an
     * installment of that re-age, which the transaction processor waives again when it replays the re-age.
     * <p>
     * A waiver is waived again on the installment it was made on. When that installment is gone, because the re-age
     * that made it was undone, or cannot take the whole waiver, the rest is waived on the other installment charges
     * made anew, from the first, so that the schedule keeps what the loan charge keeps waived.
     */
    private static void waiveInstallmentChargesAgain(final LoanCharge loanCharge, final List<LoanInstallmentCharge> newInstallmentCharges) {
        if (loanCharge.getId() == null) {
            return;
        }
        final List<LoanTransaction> transactions = loanCharge.getLoan().getLoanTransactions();
        final Optional<LoanTransaction> firstReAge = transactions.stream()
                .filter(transaction -> transaction.isReAge() && transaction.getId() != null)
                .min(Comparator.comparing(LoanTransaction::getTransactionDate).thenComparing(LoanTransaction::getId));
        final Map<Integer, BigDecimal> waivers = new HashMap<>();
        transactions.stream()
                .filter(transaction -> transaction.isWaiveCharge() && transaction.isNotReversed()
                        && firstReAge.map(reAge -> !transaction.isMadeAfter(reAge)).orElse(true))
                .flatMap(transaction -> transaction.getLoanChargesPaid().stream())
                .filter(paidBy -> paidBy.getInstallmentNumber() != null && paidBy.getLoanCharge() != null
                        && loanCharge.getId().equals(paidBy.getLoanCharge().getId()))
                .forEach(paidBy -> waivers.merge(paidBy.getInstallmentNumber(), paidBy.getAmount(), BigDecimal::add));
        final List<LoanInstallmentCharge> madeAnew = newInstallmentCharges.stream()
                .filter(installmentCharge -> installmentCharge.getInstallment() != null
                        && installmentCharge.getInstallment().getInstallmentNumber() != null)
                .sorted(Comparator.comparing(installmentCharge -> installmentCharge.getInstallment().getInstallmentNumber())).toList();
        BigDecimal notWaivedOnItsInstallment = BigDecimal.ZERO;
        for (final Map.Entry<Integer, BigDecimal> waiver : waivers.entrySet()) {
            final Optional<LoanInstallmentCharge> onItsInstallment = madeAnew.stream()
                    .filter(installmentCharge -> waiver.getKey().equals(installmentCharge.getInstallment().getInstallmentNumber()))
                    .findFirst();
            if (onItsInstallment.isPresent()) {
                notWaivedOnItsInstallment = notWaivedOnItsInstallment
                        .add(waiver.getValue().subtract(onItsInstallment.get().waive(waiver.getValue())));
            } else if (!hasInstallmentCharge(loanCharge, waiver.getKey())) {
                // an installment charge that was not made anew keeps its waiver
                notWaivedOnItsInstallment = notWaivedOnItsInstallment.add(waiver.getValue());
            }
        }
        for (final LoanInstallmentCharge installmentCharge : madeAnew) {
            if (notWaivedOnItsInstallment.signum() <= 0) {
                break;
            }
            notWaivedOnItsInstallment = notWaivedOnItsInstallment.subtract(installmentCharge.waive(notWaivedOnItsInstallment));
        }
    }

    private Money calculateInstallmentChargeAmount(final Loan loan, final ChargeCalculationType calculationType,
            final BigDecimal percentage, final LoanRepaymentScheduleInstallment installment) {
        return LoanChargeService.calculateInstallmentChargeAmount(loan.getCurrency(), calculationType, percentage,
                installment.getPrincipal(loan.getCurrency()), installment.getInterestCharged(loan.getCurrency()));
    }

    private static boolean hasInstallmentCharge(final LoanCharge loanCharge, final Integer installmentNumber) {
        return loanCharge.getLoanInstallmentCharge().stream().anyMatch(installmentCharge -> installmentCharge.getInstallment() != null
                && installmentNumber.equals(installmentCharge.getInstallment().getInstallmentNumber()));
    }
}
