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
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargeTaxDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanInstallmentCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.tax.domain.TaxComponent;
import org.apache.fineract.portfolio.tax.domain.TaxGroup;
import org.apache.fineract.portfolio.tax.service.ChargeTaxApplicationService;
import org.apache.fineract.portfolio.tax.service.TaxUtils;

@RequiredArgsConstructor
public class LoanChargeCalculationService {

    private final LoanChargeValidator loanChargeValidator;
    private final LoanScheduleGeneratorService loanScheduleGeneratorService;
    private final ChargeTaxApplicationService chargeTaxApplicationService;

    public void recalculateAllCharges(final Loan loan) {
        Set<LoanCharge> charges = loan.getActiveCharges();
        int penaltyWaitPeriod = 0;
        for (final LoanCharge loanCharge : charges) {
            recalculateLoanCharge(loan, loanCharge, penaltyWaitPeriod);
        }
    }

    public void recalculateLoanCharge(final Loan loan, final LoanCharge loanCharge, final int penaltyWaitPeriod) {
        BigDecimal amount = BigDecimal.ZERO;
        BigDecimal chargeAmt;
        BigDecimal totalChargeAmt = BigDecimal.ZERO;
        if (loanCharge.getChargeCalculation().isPercentageBased()) {
            if (loanCharge.isOverdueInstallmentCharge()) {
                amount = calculateOverdueAmountPercentageAppliedTo(loan, loanCharge, penaltyWaitPeriod);
            } else {
                amount = calculateAmountPercentageAppliedTo(loan, loanCharge);
            }
            chargeAmt = loanCharge.getPercentage();
            if (loanCharge.isInstalmentFee()) {
                totalChargeAmt = calculatePerInstallmentChargeAmount(loan, loanCharge);
            }
        } else {
            chargeAmt = loanCharge.amountOrPercentage();
        }
        if (loanCharge.isActive()) {
            clearLoanInstallmentChargesBeforeRegeneration(loanCharge);
            update(loanCharge, chargeAmt, loanCharge.getDueLocalDate(), amount, loan.fetchNumberOfInstallmentsAfterExceptions(),
                    totalChargeAmt);
            loanChargeValidator.validateChargeHasValidSpecifiedDateIfApplicable(loan, loanCharge, loan.getDisbursementDate());
        }
    }

    public void recalculateLoanCharge(final Loan loan, final LoanCharge loanCharge, final int penaltyWaitPeriod,
            final LocalDate transactionDate) {
        BigDecimal amount = BigDecimal.ZERO;
        BigDecimal chargeAmt;
        BigDecimal totalChargeAmt = BigDecimal.ZERO;
        if (loanCharge.getChargeCalculation().isPercentageBased()) {
            if (loanCharge.isOverdueInstallmentCharge()) {
                amount = calculateOverdueAmountPercentageAppliedTo(loan, loanCharge, penaltyWaitPeriod);
            } else {
                amount = calculateAmountPercentageAppliedTo(loan, loanCharge);
            }
            chargeAmt = loanCharge.getPercentage();
            if (loanCharge.isInstalmentFee()) {
                totalChargeAmt = calculatePerInstallmentChargeAmount(loan, loanCharge);
            }
        } else {
            chargeAmt = loanCharge.amountOrPercentage();
        }
        if (loanCharge.isActive()) {
            clearLoanInstallmentChargesBeforeRegeneration(loanCharge);
            update(loanCharge, chargeAmt, loanCharge.getDueLocalDate(), amount, loan.fetchNumberOfInstallmentsAfterExceptions(),
                    totalChargeAmt, transactionDate);
            loanChargeValidator.validateChargeHasValidSpecifiedDateIfApplicable(loan, loanCharge, loan.getDisbursementDate());
        }
    }

    public BigDecimal calculatePerInstallmentChargeAmount(final Loan loan, final ChargeCalculationType calculationType,
            final BigDecimal percentage) {
        Money amount = Money.zero(loan.getCurrency());
        List<LoanRepaymentScheduleInstallment> installments = loan.getRepaymentScheduleInstallments();
        for (final LoanRepaymentScheduleInstallment installment : installments) {
            amount = amount.plus(calculateInstallmentChargeAmount(loan, calculationType, percentage, installment));
        }
        return amount.getAmount();
    }

    public BigDecimal calculateAmountPercentageAppliedTo(final Loan loan, final LoanCharge loanCharge) {
        if (loanCharge.isOverdueInstallmentCharge()) {
            return loanCharge.getAmountPercentageAppliedTo();
        }

        return switch (loanCharge.getChargeCalculation()) {
            case PERCENT_OF_AMOUNT -> loanCharge.isDueAtDownPayment() ? calculateDownPaymentAmountBase(loan, loanCharge)
                    : getDerivedAmountForCharge(loan, loanCharge);
            case PERCENT_OF_AMOUNT_AND_INTEREST -> {
                final BigDecimal totalInterestCharged = loan.isMultiDisburmentLoan()
                        ? loanScheduleGeneratorService.calculateInteresOnlyWithFirtDisbursement(loan)
                        : loan.getTotalInterest();
                if (loan.isMultiDisburmentLoan() && loanCharge.isDisbursementCharge()) {
                    yield sumMultiDisbursementAmounts(loan, false).getAmount().add(totalInterestCharged);
                } else if (loan.isMultiDisburmentLoan() && loanCharge.isTrancheDisbursementCharge()) {
                    yield sumMultiDisbursementAmounts(loan, true).getAmount().add(totalInterestCharged);
                } else {
                    yield loan.getPrincipal().getAmount().add(totalInterestCharged);
                }
            }
            case PERCENT_OF_INTEREST -> {
                if (loan.isMultiDisburmentLoan() && loanCharge.isDisbursementCharge()) {
                    yield loanScheduleGeneratorService.calculateInteresOnlyWithFirtDisbursement(loan);
                } else {
                    yield loan.getTotalInterest();
                }
            }
            case PERCENT_OF_DISBURSEMENT_AMOUNT -> {
                if (loanCharge.getTrancheDisbursementCharge() != null) {
                    yield loanCharge.getTrancheDisbursementCharge().getloanDisbursementDetails().getPrincipal();
                } else {
                    yield loan.getPrincipal().getAmount();
                }
            }
            case INVALID, FLAT -> BigDecimal.ZERO;
        };
    }

    /**
     * Base amount for a percentage Down payment fee, the only place that decides it: the down payment principal of its
     * tranche; for the application fee (no tranche) of the first disbursed tranche, or of the loan principal before
     * disbursement and for a single disbursement loan.
     */
    public BigDecimal calculateDownPaymentAmountBase(final Loan loan, final LoanCharge downPaymentFee) {
        if (downPaymentFee.getDisbursementDetail() != null) {
            return calculateDownPaymentAmountBase(loan, downPaymentFee.getDisbursementDetail());
        }
        final LoanDisbursementDetails firstDisbursedTranche = loan.getDisbursementDetails().stream()
                .filter(tranche -> tranche.actualDisbursementDate() != null).findFirst().orElse(null);
        return calculateDownPaymentAmountBase(loan, firstDisbursedTranche);
    }

    public BigDecimal calculateDownPaymentAmountBase(final Loan loan, final LoanDisbursementDetails tranche) {
        final BigDecimal disbursementPrincipal = tranche != null ? tranche.getPrincipal() : loan.getPrincipal().getAmount();
        return calculateDownPaymentAmount(disbursementPrincipal,
                loan.getLoanRepaymentScheduleDetail().getDisbursedAmountPercentageForDownPayment(),
                loan.getLoanProductRelatedDetail().getInstallmentAmountInMultiplesOf(), loan.getCurrency());
    }

    /**
     * Calculates the down payment principal for a disbursement amount using the configured percentage and optional
     * installment multiples rounding.
     */
    public BigDecimal calculateDownPaymentAmount(final BigDecimal disbursementPrincipal, final BigDecimal downPaymentPercentage,
            final Integer installmentAmountInMultiplesOf, final MonetaryCurrency currency) {
        if (downPaymentPercentage == null || disbursementPrincipal == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal downPaymentAmount = MathUtil.percentageOf(disbursementPrincipal, downPaymentPercentage, 19);
        if (installmentAmountInMultiplesOf != null) {
            downPaymentAmount = Money.roundToMultiplesOf(Money.of(currency, downPaymentAmount), installmentAmountInMultiplesOf).getAmount();
        }
        return downPaymentAmount;
    }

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

    private BigDecimal calculateOverdueAmountPercentageAppliedTo(final Loan loan, final LoanCharge loanCharge,
            final int penaltyWaitPeriod) {
        LoanRepaymentScheduleInstallment installment = loanCharge.getOverdueInstallmentCharge().getInstallment();
        LocalDate graceDate = DateUtils.getBusinessLocalDate().minusDays(penaltyWaitPeriod);
        Money amount = Money.zero(loan.getCurrency());

        if (DateUtils.isAfter(graceDate, installment.getDueDate())) {
            amount = calculateOverdueAmountPercentageAppliedTo(loan, installment, loanCharge.getChargeCalculation());
            if (!amount.isGreaterThanZero()) {
                loanCharge.setActive(false);
            }
        } else {
            loanCharge.setActive(false);
        }
        return amount.getAmount();
    }

    private Money calculateOverdueAmountPercentageAppliedTo(final Loan loan, final LoanRepaymentScheduleInstallment installment,
            final ChargeCalculationType calculationType) {
        return switch (calculationType) {
            case PERCENT_OF_AMOUNT -> installment.getPrincipalOutstanding(loan.getCurrency());
            case PERCENT_OF_AMOUNT_AND_INTEREST ->
                installment.getPrincipalOutstanding(loan.getCurrency()).plus(installment.getInterestOutstanding(loan.getCurrency()));
            case PERCENT_OF_INTEREST -> installment.getInterestOutstanding(loan.getCurrency());
            default -> Money.zero(loan.getCurrency());
        };
    }

    private BigDecimal calculatePerInstallmentChargeAmount(final Loan loan, final LoanCharge loanCharge) {
        return calculatePerInstallmentChargeAmount(loan, loanCharge.getChargeCalculation(), loanCharge.getPercentage());
    }

    private Money calculateInstallmentChargeAmount(final Loan loan, final ChargeCalculationType calculationType,
            final BigDecimal percentage, final LoanRepaymentScheduleInstallment installment) {
        return LoanChargeService.calculateInstallmentChargeAmount(loan.getCurrency(), calculationType, percentage,
                installment.getPrincipal(loan.getCurrency()), installment.getInterestCharged(loan.getCurrency()));
    }

    private void clearLoanInstallmentChargesBeforeRegeneration(final LoanCharge loanCharge) {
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

    private void update(final LoanCharge loanCharge, final BigDecimal amount, final LocalDate dueDate, final BigDecimal loanPrincipal,
            Integer numberOfRepayments, BigDecimal loanChargeAmount) {
        if (dueDate != null) {
            loanCharge.setDueDate(dueDate);
        }

        if (amount != null) {
            switch (loanCharge.getChargeCalculation()) {
                case INVALID -> {
                }
                case FLAT -> {
                    BigDecimal roundedAmount;
                    if (loanCharge.isInstalmentFee()) {
                        if (numberOfRepayments == null) {
                            numberOfRepayments = loanCharge.getLoan().fetchNumberOfInstallmentsAfterExceptions();
                        }
                        roundedAmount = Money
                                .of(loanCharge.getLoan().getCurrency(), amount.multiply(BigDecimal.valueOf(numberOfRepayments)))
                                .getAmount();
                        loanCharge.setAmount(roundedAmount);
                    } else {
                        roundedAmount = Money.of(loanCharge.getLoan().getCurrency(), amount).getAmount();
                        loanCharge.setAmount(roundedAmount);
                    }
                }
                case PERCENT_OF_AMOUNT, PERCENT_OF_AMOUNT_AND_INTEREST, PERCENT_OF_INTEREST, PERCENT_OF_DISBURSEMENT_AMOUNT -> {
                    loanCharge.setPercentage(amount);
                    loanCharge.setAmountPercentageAppliedTo(loanPrincipal);
                    if (loanChargeAmount.compareTo(BigDecimal.ZERO) == 0) {
                        loanChargeAmount = loanCharge.percentageOf(loanCharge.getAmountPercentageAppliedTo());
                    }
                    loanCharge.setAmount(loanCharge.minimumAndMaximumCap(loanChargeAmount));
                }
            }
            loanCharge.setAmountOrPercentage(amount);
            applyTaxIfConfigured(loanCharge);
            loanCharge.setAmountOutstanding(loanCharge.calculateOutstanding());
            if (loanCharge.getLoan() != null && loanCharge.isInstalmentFee()) {
                updateInstallmentCharges(loanCharge);
            }
        }
    }

    private void update(final LoanCharge loanCharge, final BigDecimal amount, final LocalDate dueDate, final BigDecimal loanPrincipal,
            Integer numberOfRepayments, BigDecimal loanChargeAmount, final LocalDate transactionDate) {
        if (dueDate != null) {
            loanCharge.setDueDate(dueDate);
        }

        if (amount != null) {
            switch (loanCharge.getChargeCalculation()) {
                case INVALID -> {
                }
                case FLAT -> {
                    if (loanCharge.isInstalmentFee()) {
                        if (numberOfRepayments == null) {
                            numberOfRepayments = loanCharge.getLoan().fetchNumberOfInstallmentsAfterExceptions();
                        }
                        loanCharge.setAmount(amount.multiply(BigDecimal.valueOf(numberOfRepayments)));
                    } else {
                        loanCharge.setAmount(amount);
                    }
                }
                case PERCENT_OF_AMOUNT, PERCENT_OF_AMOUNT_AND_INTEREST, PERCENT_OF_INTEREST, PERCENT_OF_DISBURSEMENT_AMOUNT -> {
                    loanCharge.setPercentage(amount);
                    loanCharge.setAmountPercentageAppliedTo(loanPrincipal);
                    if (loanChargeAmount.compareTo(BigDecimal.ZERO) == 0) {
                        loanChargeAmount = loanCharge.percentageOf(loanCharge.getAmountPercentageAppliedTo());
                    }
                    loanCharge.setAmount(loanCharge.minimumAndMaximumCap(loanChargeAmount));
                }
            }
            loanCharge.setAmountOrPercentage(amount);
            applyTaxIfConfigured(loanCharge);
            loanCharge.setAmountOutstanding(loanCharge.calculateOutstanding());
            if (loanCharge.getLoan() != null && loanCharge.isInstalmentFee()) {
                updateInstallmentCharges(loanCharge, transactionDate);
            }
        }
    }

    private BigDecimal getDerivedAmountForCharge(final Loan loan, final LoanCharge loanCharge) {
        BigDecimal amount = BigDecimal.ZERO;
        final ChargeTimeType chargeTimeType = ChargeTimeType.fromInt(loanCharge.getCharge().getChargeTimeType());
        if (loan.isMultiDisburmentLoan() && chargeTimeType.isDisbursementOrTrancheDisbursementCharge()) {
            return sumMultiDisbursementAmounts(loan, chargeTimeType.isTrancheDisbursement()).getAmount();
        } else {
            // If charge type is specified due date and loan is multi disburment loan.
            // Then we need to get as of this loan charge due date how much amount disbursed.
            if (loanCharge.isSpecifiedDueDate() && loan.isMultiDisburmentLoan()) {
                for (final LoanDisbursementDetails loanDisbursementDetails : loan.getDisbursementDetails()) {
                    if (!DateUtils.isAfter(loanDisbursementDetails.expectedDisbursementDate(), loanCharge.getDueDate())) {
                        amount = amount.add(loanDisbursementDetails.getPrincipal());
                    }
                }
            } else {
                amount = loan.getPrincipal().getAmount();
            }
        }
        return amount;
    }

    private Money sumMultiDisbursementAmounts(final Loan loan, final boolean isTrancheDisbursement) {
        if (loan.isMultiDisburmentLoan()) {
            final List<LoanDisbursementDetails> loanDisbursementDetails = loan.getDisbursementDetails();
            if (loan.isOpen() || !loanDisbursementDetails.isEmpty()) {
                if (isTrancheDisbursement) {
                    return Money.of(loan.getCurrency(), loanDisbursementDetails.stream() //
                            .map(LoanDisbursementDetails::getPrincipal) //
                            .reduce(BigDecimal.ZERO, BigDecimal::add));
                }
                return Money.of(loan.getCurrency(), loanDisbursementDetails.get(0).getPrincipal());
            } else if (loan.isSubmittedAndPendingApproval()) {
                return Money.of(loan.getCurrency(), loan.getProposedPrincipal());
            } else if (loan.isApproved()) {
                return Money.of(loan.getCurrency(), loan.getApprovedPrincipal());
            }
        }
        return Money.zero(loan.getCurrency());
    }

    private void applyTaxIfConfigured(final LoanCharge loanCharge) {
        TaxGroup taxGroup = loanCharge.getCharge().getTaxGroup();
        if (taxGroup == null || loanCharge.getAmount() == null) {
            return;
        }
        LocalDate effectiveDate = loanCharge.getSubmittedOnDate() != null ? loanCharge.getSubmittedOnDate()
                : DateUtils.getBusinessLocalDate();
        Map<TaxComponent, BigDecimal> taxSplit = chargeTaxApplicationService.computeTax(taxGroup, loanCharge.getAmount(), effectiveDate, 6);
        BigDecimal totalTax = TaxUtils.totalTaxAmount(taxSplit);
        if (totalTax.compareTo(BigDecimal.ZERO) == 0) {
            return;
        }
        loanCharge.setTaxAmount(totalTax);
        loanCharge.setAmountOutstanding(loanCharge.calculateOutstanding());
        loanCharge.getTaxDetails().clear();
        taxSplit.forEach((component, taxAmt) -> loanCharge.getTaxDetails().add(new LoanChargeTaxDetails(loanCharge, component, taxAmt)));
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

    private static boolean hasInstallmentCharge(final LoanCharge loanCharge, final Integer installmentNumber) {
        return loanCharge.getLoanInstallmentCharge().stream().anyMatch(installmentCharge -> installmentCharge.getInstallment() != null
                && installmentNumber.equals(installmentCharge.getInstallment().getInstallmentNumber()));
    }
}
