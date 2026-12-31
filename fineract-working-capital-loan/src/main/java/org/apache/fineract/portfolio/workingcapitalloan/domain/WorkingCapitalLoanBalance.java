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
package org.apache.fineract.portfolio.workingcapitalloan.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.util.Optional;
import lombok.Getter;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.portfolio.workingcapitalloan.data.WorkingCapitalLoanAllocationPlan;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetails;

/**
 * Stores all balances of a working capital loan (one row per loan). Updated from allocations; accounting depends on
 * this.
 */
@Entity
@Table(name = "m_wc_loan_balance", uniqueConstraints = {
        @UniqueConstraint(columnNames = { "wc_loan_id" }, name = "uq_m_wc_loan_balance_loan_id") })
@Getter
public class WorkingCapitalLoanBalance extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "wc_loan_id", nullable = false, unique = true)
    private WorkingCapitalLoan wcLoan;

    /**
     * Total repayable principal: the disbursed amount plus the discount fee, adjusted by later discount changes. Zero
     * until disbursement, and zero again once a disbursal is undone - a loan whose disbursal was undone is
     * indistinguishable from one that was only ever approved, because in both cases nothing has been paid out.
     */
    @Column(name = "principal", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal principal = BigDecimal.ZERO;

    @Column(name = "principal_paid", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal principalPaid = BigDecimal.ZERO;

    @Column(name = "principal_adjustment", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal principalAdjustment = BigDecimal.ZERO;

    /**
     * Principal owed again because a repayment was charged back: the principal portions of the non-reversed chargeback
     * transactions, i.e. what the overpayment did not pay back at once. Principal, disbursement, discount fee and the
     * paid columns are left as they were, so the charged-back repayment keeps counting as paid on its own date.
     */
    @Column(name = "principal_charged_back", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal principalChargedBack = BigDecimal.ZERO;

    /** All fees that are due: the fee charges plus {@link #feeChargedBack}. */
    @Column(name = "fee", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal fee = BigDecimal.ZERO;

    /**
     * The part of {@link #fee} that comes from chargebacks: the fees that are due again on the original charges, less
     * what the overpayment paid back at once.
     */
    @Column(name = "fee_charged_back", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal feeChargedBack = BigDecimal.ZERO;

    @Column(name = "fee_paid", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal feePaid = BigDecimal.ZERO;

    /** All penalties that are due: the penalty charges plus {@link #penaltyChargedBack}. */
    @Column(name = "penalty", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal penalty = BigDecimal.ZERO;

    /** The part of {@link #penalty} that comes from chargebacks, as {@link #feeChargedBack}. */
    @Column(name = "penalty_charged_back", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal penaltyChargedBack = BigDecimal.ZERO;

    @Column(name = "penalty_paid", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal penaltyPaid = BigDecimal.ZERO;

    /**
     * Portions moved out of the outstanding balance by a write-off. They lower the computed outstanding to zero without
     * touching the paid columns, so an undo simply resets them back to zero and the original outstanding reappears.
     */
    @Column(name = "principal_written_off", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal principalWrittenOff = BigDecimal.ZERO;

    @Column(name = "fee_written_off", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal feeWrittenOff = BigDecimal.ZERO;

    @Column(name = "penalty_written_off", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal penaltyWrittenOff = BigDecimal.ZERO;

    /**
     * Money collected on the loan after it was written off. It is recovery income, not a repayment: it never lowers the
     * outstanding balance (already zero) and never touches the paid columns. Its only balance-side role is to cap how
     * much more can still be recovered - see {@link #getWrittenOffOutstanding()}.
     */
    @Column(name = "total_recovered", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal totalRecovered = BigDecimal.ZERO;

    /**
     * Waived portions sit beside the written-off buckets rather than in the paid columns: reprocessing rebuilds the
     * paid distribution from the payments, so a relief recorded as paid would vanish on the first backdated repayment.
     */
    @Column(name = "fee_waived", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal feeWaived = BigDecimal.ZERO;

    @Column(name = "penalty_waived", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal penaltyWaived = BigDecimal.ZERO;

    @Column(name = "realized_income_from_discount_fee", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal realizedIncomeFromDiscountFee = BigDecimal.ZERO;

    @Column(name = "overpayment_amount", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal overpaymentAmount = BigDecimal.ZERO;

    /** Total amount disbursed on the loan, excluding the discount fee. Reset to zero when the disbursal is undone. */
    @Column(name = "total_disbursement", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal totalDisbursement = BigDecimal.ZERO;

    @Column(name = "total_discount_fee", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal totalDiscountFee = BigDecimal.ZERO;

    @Column(name = "total_discount_fee_adjustment", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal totalDiscountFeeAdjustment = BigDecimal.ZERO;

    @Column(name = "breach_pastdue_amount", scale = 6, precision = 19, nullable = false)
    @Setter
    private BigDecimal breachPastDueAmount = BigDecimal.ZERO;

    @Version
    @Column(name = "version")
    private Integer version;

    protected WorkingCapitalLoanBalance() {}

    public static WorkingCapitalLoanBalance createFor(final WorkingCapitalLoan loan) {
        final WorkingCapitalLoanBalance balance = new WorkingCapitalLoanBalance();
        balance.wcLoan = loan;
        return balance;
    }

    public void applyDisbursement(final BigDecimal disbursedAmount) {
        final BigDecimal discount = Optional.ofNullable(wcLoan.getLoanProductRelatedDetails())
                .map(WorkingCapitalLoanProductRelatedDetails::getDiscount).orElse(BigDecimal.ZERO);
        this.totalDiscountFee = discount;
        this.principal = disbursedAmount.add(discount);
        this.totalDisbursement = disbursedAmount;
        this.overpaymentAmount = BigDecimal.ZERO;
    }

    /**
     * Books the split of a chargeback on the balance. The principal, fee and penalty portions are owed again, and the
     * overpayment portion is the part that the overpayment paid back at once. The paid columns do not change, so the
     * charged-back repayment counts as paid on its own date.
     */
    public void applyChargeback(final WorkingCapitalLoanAllocationPlan split) {
        this.overpaymentAmount = MathUtil.nullToZero(getOverpaymentAmount()).subtract(split.overpaymentPortion());
        this.principalChargedBack = MathUtil.nullToZero(getPrincipalChargedBack()).add(split.principalPortion());
        this.fee = MathUtil.nullToZero(getFee()).add(split.feeChargesPortion());
        this.feeChargedBack = MathUtil.nullToZero(getFeeChargedBack()).add(split.feeChargesPortion());
        this.penalty = MathUtil.nullToZero(getPenalty()).add(split.penaltyChargesPortion());
        this.penaltyChargedBack = MathUtil.nullToZero(getPenaltyChargedBack()).add(split.penaltyChargesPortion());
    }

    /**
     * Removes what a chargeback without a fee or penalty portion booked: the principal charged back and the overpayment
     * it used. A chargeback with these portions is undone by a replay, because it also changes the charges.
     */
    public void undoChargeback(final BigDecimal principalPortion, final BigDecimal overpaymentPortion) {
        this.principalChargedBack = MathUtil.nullToZero(getPrincipalChargedBack()).subtract(MathUtil.nullToZero(principalPortion));
        this.overpaymentAmount = MathUtil.nullToZero(getOverpaymentAmount()).add(MathUtil.nullToZero(overpaymentPortion));
    }

    /** Removes the effect of all chargebacks before a replay books them again. */
    public void resetChargebacks() {
        this.principalChargedBack = BigDecimal.ZERO;
        this.fee = MathUtil.nullToZero(getFee()).subtract(MathUtil.nullToZero(getFeeChargedBack()));
        this.feeChargedBack = BigDecimal.ZERO;
        this.penalty = MathUtil.nullToZero(getPenalty()).subtract(MathUtil.nullToZero(getPenaltyChargedBack()));
        this.penaltyChargedBack = BigDecimal.ZERO;
    }

    /** Whether a chargeback made a fee or a penalty due again. */
    public boolean hasChargedBackCharges() {
        return MathUtil.isGreaterThanZero(getFeeChargedBack()) || MathUtil.isGreaterThanZero(getPenaltyChargedBack());
    }

    public BigDecimal getTotalPrincipalDue() {
        return MathUtil.add(getPrincipal(), getPrincipalAdjustment(), getPrincipalChargedBack());
    }

    public BigDecimal getPrincipalOutstanding() {
        return WorkingCapitalLoanOutstandingMath.bucketOutstanding(getTotalPrincipalDue(), getPrincipalPaid(), getPrincipalWrittenOff());
    }

    public BigDecimal getFeeOutstanding() {
        return WorkingCapitalLoanOutstandingMath.bucketOutstanding(getFee(), getFeePaid(), getFeeWrittenOff(), getFeeWaived());
    }

    public BigDecimal getPenaltyOutstanding() {
        return WorkingCapitalLoanOutstandingMath.bucketOutstanding(getPenalty(), getPenaltyPaid(), getPenaltyWrittenOff(),
                getPenaltyWaived());
    }

    public BigDecimal getTotalOutstanding() {
        return MathUtil.add(getPrincipalOutstanding()).add(getFeeOutstanding()).add(getPenaltyOutstanding());
    }

    /**
     * Everything the write-off moved out of the outstanding balance. This is the gross amount that was written off; it
     * is not reduced by recoveries.
     */
    public BigDecimal getTotalWrittenOff() {
        return MathUtil.add(getPrincipalWrittenOff(), getFeeWrittenOff(), getPenaltyWrittenOff());
    }

    /**
     * How much of the written-off amount is still recoverable: the gross written off less what has already been
     * collected. A recovery payment may not exceed this, so successive recoveries cannot add up past what was written
     * off.
     */
    public BigDecimal getWrittenOffOutstanding() {
        return WorkingCapitalLoanOutstandingMath.writtenOffOutstanding(getTotalWrittenOff(), getTotalRecovered());
    }

    public BigDecimal getTotalExpectedRepayment() {
        return MathUtil.add(getTotalPrincipalDue()).add(getPenalty()).add(getFee());
    }

    public BigDecimal getTotalRepayment() {
        return MathUtil.add(getPrincipalPaid()).add(getFeePaid()).add(getPenaltyPaid());
    }

    public BigDecimal getUnrealizedIncomeFromDiscountFee() {
        return MathUtil
                .subtract(MathUtil.subtract(getTotalDiscountFee(), getTotalDiscountFeeAdjustment()), getRealizedIncomeFromDiscountFee())
                .max(BigDecimal.ZERO);
    }
}
