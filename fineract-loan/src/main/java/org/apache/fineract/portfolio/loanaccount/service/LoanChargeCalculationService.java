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
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;

@RequiredArgsConstructor
public class LoanChargeCalculationService {

    protected final LoanScheduleGeneratorService loanScheduleGeneratorService;

    public BigDecimal calculatePerInstallmentChargeAmount(final Loan loan, final ChargeCalculationType calculationType,
            final BigDecimal percentage) {
        Money amount = Money.zero(loan.getCurrency());
        List<LoanRepaymentScheduleInstallment> installments = loan.getRepaymentScheduleInstallments();
        for (final LoanRepaymentScheduleInstallment installment : installments) {
            amount = amount.plus(calculateInstallmentChargeAmount(loan, calculationType, percentage, installment));
        }
        return amount.getAmount();
    }

    public BigDecimal calculatePerInstallmentChargeAmount(final Loan loan, final LoanCharge loanCharge) {
        return calculatePerInstallmentChargeAmount(loan, loanCharge.getChargeCalculation(), loanCharge.getPercentage());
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

    /**
     * The amount of a percentage-based installment fee on an installment with the given principal and interest.
     */
    public static Money calculateInstallmentChargeAmount(final MonetaryCurrency currency, final ChargeCalculationType calculationType,
            final BigDecimal percentage, final Money principal, final Money interest) {
        Money percentOf = switch (calculationType) {
            case PERCENT_OF_AMOUNT -> principal;
            case PERCENT_OF_AMOUNT_AND_INTEREST -> principal.plus(interest);
            case PERCENT_OF_INTEREST -> interest;
            case PERCENT_OF_DISBURSEMENT_AMOUNT, INVALID, FLAT -> Money.zero(currency);
        };
        return Money.zero(currency) //
                .plus(LoanCharge.percentageOf(percentOf.getAmount(), percentage));
    }

    private Money calculateInstallmentChargeAmount(final Loan loan, final ChargeCalculationType calculationType,
            final BigDecimal percentage, final LoanRepaymentScheduleInstallment installment) {
        return calculateInstallmentChargeAmount(loan.getCurrency(), calculationType, percentage,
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
