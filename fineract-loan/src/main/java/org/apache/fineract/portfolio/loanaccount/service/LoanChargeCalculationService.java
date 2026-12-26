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
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.tax.domain.TaxComponent;
import org.apache.fineract.portfolio.tax.domain.TaxGroup;
import org.apache.fineract.portfolio.tax.service.ChargeTaxApplicationService;
import org.apache.fineract.portfolio.tax.service.TaxUtils;

@RequiredArgsConstructor
public class LoanChargeCalculationService {

    protected final LoanChargeValidator loanChargeValidator;
    protected final LoanScheduleGeneratorService loanScheduleGeneratorService;
    protected final ChargeTaxApplicationService chargeTaxApplicationService;
    protected final LoanInstallmentChargeService loanInstallmentChargeService;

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
            loanInstallmentChargeService.clearLoanInstallmentChargesBeforeRegeneration(loanCharge);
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
            loanInstallmentChargeService.clearLoanInstallmentChargesBeforeRegeneration(loanCharge);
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

    public void applyTaxIfConfigured(final LoanCharge loanCharge) {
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

    public void update(final LoanCharge loanCharge, final BigDecimal amount, final LocalDate dueDate, final BigDecimal loanPrincipal,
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
                loanInstallmentChargeService.updateInstallmentCharges(loanCharge);
            }
        }
    }

    public BigDecimal calculatePerInstallmentChargeAmount(final Loan loan, final LoanCharge loanCharge) {
        return calculatePerInstallmentChargeAmount(loan, loanCharge.getChargeCalculation(), loanCharge.getPercentage());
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
                loanInstallmentChargeService.updateInstallmentCharges(loanCharge, transactionDate);
            }
        }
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

    private Money calculateInstallmentChargeAmount(final Loan loan, final ChargeCalculationType calculationType,
            final BigDecimal percentage, final LoanRepaymentScheduleInstallment installment) {
        return LoanChargeService.calculateInstallmentChargeAmount(loan.getCurrency(), calculationType, percentage,
                installment.getPrincipal(loan.getCurrency()), installment.getInterestCharged(loan.getCurrency()));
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
}
