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

import jakarta.persistence.FlushModeType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.persistence.FlushModeHandler;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCreditAllocationRule;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanInstallmentCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleProcessingWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanSummary;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionComparator;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationStrategy;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LoanBalanceService {

    private final CapitalizedIncomeBalanceService capitalizedIncomeBalanceService;
    private final FlushModeHandler flushModeHandler;

    public Money calculateTotalOverpayment(final Loan loan) {
        Money totalPaidInRepayments = getTotalPaidInRepayments(loan);

        final MonetaryCurrency currency = loan.getCurrency();
        Money cumulativeTotalPaidOnInstallments = Money.zero(currency);
        Money cumulativeTotalWaivedOnInstallments = Money.zero(currency);
        List<LoanRepaymentScheduleInstallment> installments = loan.getRepaymentScheduleInstallments();
        for (final LoanRepaymentScheduleInstallment scheduledRepayment : installments) {
            cumulativeTotalPaidOnInstallments = cumulativeTotalPaidOnInstallments
                    .plus(scheduledRepayment.getPrincipalCompleted(currency).plus(scheduledRepayment.getInterestPaid(currency)))
                    .plus(scheduledRepayment.getFeeChargesPaid(currency)).plus(scheduledRepayment.getPenaltyChargesPaid(currency));

            cumulativeTotalWaivedOnInstallments = cumulativeTotalWaivedOnInstallments.plus(scheduledRepayment.getInterestWaived(currency));
        }

        for (final LoanTransaction loanTransaction : loan.getLoanTransactions()) {
            if (loanTransaction.isReversed()) {
                continue;
            }
            if (loanTransaction.isRefund() || loanTransaction.isRefundForActiveLoan()) {
                totalPaidInRepayments = totalPaidInRepayments.minus(loanTransaction.getAmount(currency));
            } else if (loanTransaction.isCreditBalanceRefund()) {
                if (loanTransaction.getPrincipalPortion(currency).isZero()) {
                    totalPaidInRepayments = totalPaidInRepayments.minus(loanTransaction.getOverPaymentPortion(currency));
                }
            } else if (loanTransaction.isChargeback()) {
                final CreditAllocationStrategy creditAllocationStrategy = LoanCreditAllocationRule
                        .resolveAllocationStrategy(loan.getCreditAllocationRules(), loanTransaction.getTypeOf());
                final boolean overpaymentCoversPrincipalOnly = switch (creditAllocationStrategy) {
                    case PRINCIPAL_ONLY -> true;
                    case RULE_BASED -> false;
                };
                if (loanTransaction.getPrincipalPortion(currency).isZero() && overpaymentCoversPrincipalOnly) {
                    totalPaidInRepayments = totalPaidInRepayments.minus(loanTransaction.getOverPaymentPortion(currency));
                }
            }
        }

        // if total paid in transactions doesn't match repayment schedule then there's an overpayment.
        return totalPaidInRepayments.minus(cumulativeTotalPaidOnInstallments);
    }

    public boolean isOverPaid(final Loan loan) {
        return calculateTotalOverpayment(loan).isGreaterThanZero();
    }

    public void updateLoanSummaryDerivedFields(final Loan loan) {
        flushModeHandler.withFlushMode(FlushModeType.COMMIT, () -> {
            loan.updateLoanScheduleDependentDerivedFields();
            if (loan.isNotDisbursed()) {
                if (loan.getSummary() != null) {
                    loan.getSummary().zeroFields();
                }
                loan.setTotalOverpaid(null);
            } else {
                refreshSummaryAndBalancesForDisbursedLoan(loan);
            }
        });
    }

    public void refreshSummaryAndBalancesForDisbursedLoan(final Loan loan) {
        final Money overpaidBy = calculateTotalOverpayment(loan);
        loan.setTotalOverpaid(null);
        if (!overpaidBy.isLessThanZero()) {
            loan.setTotalOverpaid(overpaidBy.getAmountDefaultedToNullIfZero());
        }

        final Money recoveredAmount = calculateTotalRecoveredPayments(loan);
        loan.setTotalRecovered(recoveredAmount.getAmountDefaultedToNullIfZero());

        final Money principal = loan.getLoanRepaymentScheduleDetail().getPrincipal();
        final Money capitalizedIncome = capitalizedIncomeBalanceService.calculateCapitalizedIncome(loan);
        final Money capitalizedIncomeAdjustment = capitalizedIncomeBalanceService.calculateCapitalizedIncomeAdjustment(loan);
        loan.getSummary().updateSummary(loan.getCurrency(), principal, loan.getRepaymentScheduleInstallments(), loan.getLoanCharges(),
                capitalizedIncome, capitalizedIncomeAdjustment);
        reconcileChargeStatusWithSummary(loan);
        updateLoanOutstandingBalances(loan);
    }

    private void reconcileChargeStatusWithSummary(final Loan loan) {
        final LoanSummary summary = loan.getSummary();
        final Set<LoanCharge> charges = loan.getLoanCharges();
        if (summary == null || charges == null) {
            return;
        }
        if (MathUtil.isZero(summary.getTotalFeeChargesOutstanding())) {
            for (final LoanCharge charge : charges) {
                // the fee of a tranche that is not disbursed yet is in no installment, so the summary does not cover it
                if (charge.isActive() && charge.isFeeCharge() && !charge.isPaid() && !charge.isWaived()
                        && !charge.isDownPaymentFeeAwaitingDisbursement() && MathUtil.isGreaterThanZero(charge.getAmount())) {
                    charge.reconcileFullyPaid();
                }
            }
        }
        if (MathUtil.isZero(summary.getTotalPenaltyChargesOutstanding())) {
            for (final LoanCharge charge : charges) {
                if (charge.isActive() && charge.isPenaltyCharge() && !charge.isPaid() && !charge.isWaived()
                        && MathUtil.isGreaterThanZero(charge.getAmount())) {
                    charge.reconcileFullyPaid();
                }
            }
        }
    }

    Money calculateTotalRecoveredPayments(final Loan loan) {
        // Summed from the loan's transactions rather than queried: the summary is refreshed with FlushModeType.COMMIT
        // before a new recovery payment is saved, so a query would not see it yet.
        final MonetaryCurrency currency = loan.getCurrency();
        Money totalRecovered = Money.zero(currency);
        for (final LoanTransaction transaction : loan.getLoanTransactions()) {
            if (transaction.isRecoveryRepayment()) {
                totalRecovered = totalRecovered.plus(transaction.getAmount(currency));
            }
        }
        return totalRecovered;
    }

    public void updateLoanOutstandingBalances(Loan loan) {
        Money outstanding = Money.zero(loan.getCurrency());
        final List<LoanTransaction> loanTransactions = new ArrayList<>();
        for (final LoanTransaction transaction : loan.getLoanTransactions()) {
            if (transaction.isNotReversed() && !transaction.isNonMonetaryTransaction()) {
                loanTransactions.add(transaction);
            }
        }
        loanTransactions.sort(LoanTransactionComparator.INSTANCE);

        for (LoanTransaction loanTransaction : loanTransactions) {
            if (loanTransaction.isDisbursement() || loanTransaction.isIncomePosting() || loanTransaction.isCapitalizedIncome()) {
                outstanding = outstanding.plus(loanTransaction.getAmount(loan.getCurrency()))
                        .minus(loanTransaction.getOverPaymentPortion(loan.getCurrency()));
                loanTransaction.updateOutstandingLoanBalance(MathUtil.negativeToZero(outstanding.getAmount()));
            } else if (loanTransaction.isChargeback() || loanTransaction.isCreditBalanceRefund()) {
                Money transactionOutstanding = loanTransaction.getPrincipalPortion(loan.getCurrency());
                if (loanTransaction.isOverPaid()) {
                    // in case of advanced payment strategy and rule based creditAllocations the full amount is
                    // recognized first
                    if (loan.getCreditAllocationRules() != null && loan.getCreditAllocationRules().stream()
                            .anyMatch(rule -> rule.getAllocationStrategy() == CreditAllocationStrategy.RULE_BASED)) {
                        Money payedPrincipal = loanTransaction.getLoanTransactionToRepaymentScheduleMappings().stream() //
                                .map(mapping -> mapping.getPrincipalPortion(loan.getCurrency())) //
                                .reduce(Money.zero(loan.getCurrency()), Money::plus);
                        transactionOutstanding = loanTransaction.getPrincipalPortion(loan.getCurrency()).minus(payedPrincipal);
                    } else {
                        // in case legacy payment strategy
                        transactionOutstanding = loanTransaction.getAmount(loan.getCurrency())
                                .minus(loanTransaction.getOverPaymentPortion(loan.getCurrency()));
                    }
                    if (transactionOutstanding.isLessThanZero()) {
                        transactionOutstanding = Money.zero(loan.getCurrency());
                    }
                }
                outstanding = outstanding.plus(transactionOutstanding);
                loanTransaction.updateOutstandingLoanBalance(MathUtil.negativeToZero(outstanding.getAmount()));
            } else if (!loanTransaction.isAccrualActivity()) {
                if (loan.getLoanInterestRecalculationDetails() != null
                        && loan.getLoanInterestRecalculationDetails().isCompoundingToBePostedAsTransaction()
                        && !loanTransaction.isRepaymentAtDisbursement()) {
                    outstanding = outstanding.minus(loanTransaction.getAmount(loan.getCurrency()));
                } else {
                    outstanding = outstanding.minus(loanTransaction.getPrincipalPortion(loan.getCurrency()));
                }
                loanTransaction.updateOutstandingLoanBalance(MathUtil.negativeToZero(outstanding.getAmount()));
            }
        }
    }

    public void updateLoanToLastDisbursalState(final Loan loan, final LoanDisbursementDetails disbursementDetail) {
        for (final LoanCharge charge : loan.getActiveCharges()) {
            if (charge.isOverdueInstallmentCharge()) {
                charge.setActive(false);
            } else if (charge.isTrancheDisbursementChargeOf(disbursementDetail)) {
                charge.resetToOriginal(loan.getCurrency());
            }
        }
        loan.getLoanRepaymentScheduleDetail().setPrincipal(getDisbursedAmount(loan).subtract(disbursementDetail.getPrincipal()));
        disbursementDetail.updateActualDisbursementDate(null);
        disbursementDetail.reverse();
        updateLoanSummaryDerivedFields(loan);
    }

    public Money getReceivableInterest(final Loan loan, final LocalDate tillDate) {
        return getReceivableInterest(loan, tillDate, null);
    }

    /**
     * Interest accrued but not yet received or waived up to {@code tillDate}, leaving out {@code excludedTransaction}.
     * An adjustment builds the replacement of a transaction before it reverses the original, so the original has to be
     * left out explicitly for the replacement to see the balance it will actually apply to.
     */
    public Money getReceivableInterest(final Loan loan, final LocalDate tillDate, final LoanTransaction excludedTransaction) {
        Money receivableInterest = Money.zero(loan.getCurrency());
        for (final LoanTransaction transaction : loan.getLoanTransactions()) {
            if (!Objects.equals(transaction, excludedTransaction) && transaction.isNotReversed() && !transaction.isRepaymentAtDisbursement()
                    && !transaction.isDisbursement() && !DateUtils.isAfter(transaction.getTransactionDate(), tillDate)) {
                if (transaction.isAccrual()) {
                    receivableInterest = receivableInterest.plus(transaction.getInterestPortion(loan.getCurrency()));
                } else if (transaction.isRepaymentLikeType() || transaction.isInterestWaiver() || transaction.isAccrualAdjustment()) {
                    receivableInterest = receivableInterest.minus(transaction.getInterestPortion(loan.getCurrency()));
                }
            }
        }
        // Floor only the net balance: interest received before it is accrued (a repayment made before the accrual job
        // posts that interest) offsets that later accrual instead of leaving it receivable.
        return receivableInterest.isLessThanZero() ? receivableInterest.zero() : receivableInterest;
    }

    public LoanRepaymentScheduleInstallment fetchLoanForeclosureDetail(final Loan loan, final LocalDate closureDate) {
        Money[] receivables = retrieveIncomeOutstandingTillDate(loan, closureDate);
        Money totalPrincipal = Money.of(loan.getCurrency(), loan.getSummary().getTotalPrincipalOutstanding());
        totalPrincipal = totalPrincipal.minus(receivables[3]);
        final LocalDate currentDate = DateUtils.getBusinessLocalDate();
        return new LoanRepaymentScheduleInstallment(null, 0, currentDate, currentDate, totalPrincipal.getAmount(),
                receivables[0].getAmount(), receivables[1].getAmount(), receivables[2].getAmount(), false, null);
    }

    public Money[] retrieveIncomeForOverlappingPeriod(final Loan loan, final LocalDate paymentDate) {
        Money[] balances = new Money[3];
        final MonetaryCurrency currency = loan.getCurrency();
        balances[0] = balances[1] = balances[2] = Money.zero(currency);
        int firstNormalInstallmentNumber = LoanRepaymentScheduleProcessingWrapper
                .fetchFirstNormalInstallmentNumber(loan.getRepaymentScheduleInstallments());
        for (final LoanRepaymentScheduleInstallment installment : loan.getRepaymentScheduleInstallments()) {
            boolean isFirstNormalInstallment = installment.getInstallmentNumber().equals(firstNormalInstallmentNumber);
            if (DateUtils.isEqual(paymentDate, installment.getDueDate())) {
                Money interest = installment.getInterestCharged(currency);
                Money fee = installment.getFeeChargesCharged(currency);
                Money penalty = installment.getPenaltyChargesCharged(currency);
                balances[0] = interest;
                balances[1] = fee;
                balances[2] = penalty;
                break;
            } else if (DateUtils.isDateInRangeExclusive(paymentDate, installment.getFromDate(), installment.getDueDate())) {
                balances = fetchInterestFeeAndPenaltyTillDate(loan, paymentDate, currency, installment, isFirstNormalInstallment);
                break;
            }
        }

        return balances;
    }

    private Money[] retrieveIncomeOutstandingTillDate(final Loan loan, final LocalDate paymentDate) {
        Money[] balances = new Money[4];
        final MonetaryCurrency currency = loan.getCurrency();
        Money interest = Money.zero(currency);
        Money paidFromFutureInstallments = Money.zero(currency);
        Money fee = Money.zero(currency);
        Money penalty = Money.zero(currency);
        int firstNormalInstallmentNumber = LoanRepaymentScheduleProcessingWrapper
                .fetchFirstNormalInstallmentNumber(loan.getRepaymentScheduleInstallments());

        for (final LoanRepaymentScheduleInstallment installment : loan.getRepaymentScheduleInstallments()) {
            boolean isFirstNormalInstallment = installment.getInstallmentNumber().equals(firstNormalInstallmentNumber);
            if (!DateUtils.isBefore(paymentDate, installment.getDueDate())) {
                interest = interest.plus(installment.getInterestOutstanding(currency));
                penalty = penalty.plus(installment.getPenaltyChargesOutstanding(currency));
                fee = fee.plus(installment.getFeeChargesOutstanding(currency));
            } else if (DateUtils.isAfter(paymentDate, installment.getFromDate())) {
                Money[] balancesForCurrentPeriod = fetchInterestFeeAndPenaltyTillDate(loan, paymentDate, currency, installment,
                        isFirstNormalInstallment);
                if (balancesForCurrentPeriod[0].isGreaterThan(balancesForCurrentPeriod[5])) {
                    interest = interest.plus(balancesForCurrentPeriod[0]).minus(balancesForCurrentPeriod[5]);
                } else {
                    paidFromFutureInstallments = paidFromFutureInstallments.plus(balancesForCurrentPeriod[5])
                            .minus(balancesForCurrentPeriod[0]);
                }
                if (balancesForCurrentPeriod[1].isGreaterThan(balancesForCurrentPeriod[3])) {
                    fee = fee.plus(balancesForCurrentPeriod[1].minus(balancesForCurrentPeriod[3]));
                } else {
                    paidFromFutureInstallments = paidFromFutureInstallments
                            .plus(balancesForCurrentPeriod[3].minus(balancesForCurrentPeriod[1]));
                }
                if (balancesForCurrentPeriod[2].isGreaterThan(balancesForCurrentPeriod[4])) {
                    penalty = penalty.plus(balancesForCurrentPeriod[2].minus(balancesForCurrentPeriod[4]));
                } else {
                    paidFromFutureInstallments = paidFromFutureInstallments.plus(balancesForCurrentPeriod[4])
                            .minus(balancesForCurrentPeriod[2]);
                }
            } else {
                paidFromFutureInstallments = paidFromFutureInstallments.plus(installment.getInterestPaid(currency))
                        .plus(installment.getPenaltyChargesPaid(currency)).plus(installment.getFeeChargesPaid(currency));
            }

        }
        balances[0] = interest;
        balances[1] = fee;
        balances[2] = penalty;
        balances[3] = paidFromFutureInstallments;
        return balances;
    }

    private Money[] fetchInterestFeeAndPenaltyTillDate(final Loan loan, final LocalDate paymentDate, final MonetaryCurrency currency,
            final LoanRepaymentScheduleInstallment installment, final boolean isFirstNormalInstallment) {
        Money penaltyForCurrentPeriod = Money.zero(loan.getCurrency());
        Money penaltyAccoutedForCurrentPeriod = Money.zero(loan.getCurrency());
        Money feeForCurrentPeriod = Money.zero(loan.getCurrency());
        Money feeAccountedForCurrentPeriod = Money.zero(loan.getCurrency());
        int totalPeriodDays = DateUtils.getExactDifferenceInDays(installment.getFromDate(), installment.getDueDate());
        int tillDays = DateUtils.getExactDifferenceInDays(installment.getFromDate(), paymentDate);
        Money interestForCurrentPeriod = Money.of(loan.getCurrency(),
                calculateInterestForDays(totalPeriodDays, installment.getInterestCharged(loan.getCurrency()).getAmount(), tillDays));
        Money interestAccountedForCurrentPeriod = installment.getInterestWaived(loan.getCurrency())
                .plus(installment.getInterestPaid(loan.getCurrency()));
        for (LoanCharge loanCharge : loan.getLoanCharges()) {
            if (loanCharge.isActive() && !loanCharge.isDueAtDisbursement()) {
                boolean isDue = loanCharge.isDueInPeriod(installment.getFromDate(), paymentDate, isFirstNormalInstallment);
                if (isDue) {
                    if (loanCharge.isPenaltyCharge()) {
                        penaltyForCurrentPeriod = penaltyForCurrentPeriod.plus(loanCharge.getAmount(loan.getCurrency()));
                        penaltyAccoutedForCurrentPeriod = penaltyAccoutedForCurrentPeriod
                                .plus(loanCharge.getAmountWaived(loan.getCurrency()).plus(loanCharge.getAmountPaid(loan.getCurrency())));
                    } else {
                        feeForCurrentPeriod = feeForCurrentPeriod.plus(loanCharge.getAmount(currency));
                        feeAccountedForCurrentPeriod = feeAccountedForCurrentPeriod
                                .plus(loanCharge.getAmountWaived(loan.getCurrency()).plus(

                                        loanCharge.getAmountPaid(loan.getCurrency())));
                    }
                } else if (loanCharge.isInstalmentFee()) {
                    LoanInstallmentCharge loanInstallmentCharge = loanCharge.getInstallmentLoanCharge(installment.getInstallmentNumber());
                    if (loanCharge.isPenaltyCharge()) {
                        penaltyAccoutedForCurrentPeriod = penaltyAccoutedForCurrentPeriod
                                .plus(loanInstallmentCharge.getAmountPaid(currency));
                    } else {
                        feeAccountedForCurrentPeriod = feeAccountedForCurrentPeriod.plus(loanInstallmentCharge.getAmountPaid(currency));
                    }
                }
            }
        }

        Money[] balances = new Money[6];
        balances[0] = interestForCurrentPeriod;
        balances[1] = feeForCurrentPeriod;
        balances[2] = penaltyForCurrentPeriod;
        balances[3] = feeAccountedForCurrentPeriod;
        balances[4] = penaltyAccoutedForCurrentPeriod;
        balances[5] = interestAccountedForCurrentPeriod;
        return balances;
    }

    private BigDecimal calculateInterestForDays(final int daysInPeriod, final BigDecimal interest, final int days) {
        if (interest.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return interest.multiply(BigDecimal.valueOf(days)).divide(BigDecimal.valueOf(daysInPeriod), MoneyHelper.getMathContext());
    }

    public Money getTotalPaidInRepayments(final Loan loan) {
        Money cumulativePaid = Money.zero(loan.getCurrency());

        for (final LoanTransaction repayment : loan.getLoanTransactions()) {
            if (repayment.isRepaymentLikeType() && !repayment.isReversed()) {
                cumulativePaid = cumulativePaid.plus(repayment.getAmount(loan.getCurrency()));
            }
        }
        return cumulativePaid;
    }

    public Money getTotalPrincipalOutstandingUntil(final Loan loan, LocalDate date) {
        return loan.getRepaymentScheduleInstallments().stream()
                .filter(installment -> installment.getDueDate().isBefore(date) || installment.getDueDate().isEqual(date))
                .map(installment -> installment.getPrincipalOutstanding(loan.getCurrency()))
                .reduce(Money.zero(loan.getCurrency()), Money::add);

    }

    public Money getTotalInterestOutstandingOnLoan(final Loan loan) {
        Money cumulativeInterest = Money.zero(loan.getCurrency());

        List<LoanRepaymentScheduleInstallment> installments = loan.getRepaymentScheduleInstallments();
        for (final LoanRepaymentScheduleInstallment scheduledRepayment : installments) {
            cumulativeInterest = cumulativeInterest.plus(scheduledRepayment.getInterestOutstanding(loan.getCurrency()));
        }

        return cumulativeInterest;
    }

    public BigDecimal getDisbursedAmount(Loan loan) {
        BigDecimal principal = BigDecimal.ZERO;
        if (loan.isMultiDisburmentLoan()) {
            for (LoanDisbursementDetails disbursementDetail : loan.getDisbursementDetails()) {
                if (disbursementDetail.actualDisbursementDate() != null) {
                    principal = principal.add(disbursementDetail.getPrincipal());
                }
            }
            return principal;
        } else {
            if (loan.getActualDisbursementDate() == null) {
                return BigDecimal.ZERO;
            } else {
                return loan.getNetDisbursalAmount();
            }
        }
    }

}
