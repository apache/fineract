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
package org.apache.fineract.portfolio.workingcapitalloan.calc;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalAmortizationType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalPaymentAmountCalculationStrategy;

/**
 * How much of the discount fee a given amount of money has earned.
 *
 * <p>
 * A working capital loan amortizes its deferred fee against money received: what matters is how much has come in, not
 * when. A loan of 900 plus a 100 fee that is repaid in full on its first day has earned the whole 100 that day, and its
 * schedule is one day long. A payment of double the instalment earns two days of fee and takes a day off the end. A day
 * that goes by unpaid earns nothing and pushes the end out by a day.
 *
 * <p>
 * So the fee earned is a function of one variable - the money collected so far - and that function is the schedule's
 * own declining-balance recursion, run on the instalments it plans to bill rather than on the payments that really
 * arrived. This class is that recursion, held as a cursor.
 *
 * <p>
 * It is a cursor rather than a precomputed table because it is almost always read at a total that has grown. So it
 * walks forward on demand, one plan instalment at a time, and over a whole schedule it takes no more steps than the
 * schedule has days. Reading it between two of its own steps interpolates within that step, which is what earns a
 * partly-covered day a proportional share of its fee.
 *
 * <p>
 * The money collected goes down only when a repayment is charged back. The cursor keeps the position and the fee of
 * every step it has taken, so it can read the fee at a lower total too, and step forward again from there when the
 * money comes back in. The fee earned stays a function of the money collected and nothing else.
 *
 * <p>
 * A rate change repositions it onto the day's reality rather than restarting it. Fee earned under the old rate stays
 * earned - the change rewrites what is still to come, not what already happened.
 *
 * <p>
 * Under FLAT the recursion has no accrual: every plan instalment earns the same share of itself, so the fee earned is
 * simply that share of the money collected, capped at the fee. The cursor walks it the same way so the two types differ
 * in one step and nowhere else.
 */
final class PlanCursor {

    private final MathContext mc;
    private final WorkingCapitalAmortizationType amortizationType;
    private final BigDecimal flatRatio;
    private final BigDecimal totalPaymentVolume;
    private final int npvDayCount;
    private final RepaymentFrequency frequency;
    private final int currencyScale;
    private final WorkingCapitalPaymentAmountCalculationStrategy strategy;

    /** Balance the plan has drawn down to at the cursor's position. */
    private BigDecimal balance;
    /** Fee the plan has earned up to the cursor's position, in full precision. */
    private BigDecimal earned;
    /** Money the plan has billed up to the cursor's position. */
    private BigDecimal billed;

    /**
     * The money billed and the fee earned at the end of every step taken, in ascending order of the money billed and
     * starting at nothing. A read between two of them interpolates within that step, whether it is the last step or an
     * earlier one: a chargeback reads the cursor back at a lower total.
     */
    private final List<BigDecimal> stepBilled = new ArrayList<>();
    private final List<BigDecimal> stepEarned = new ArrayList<>();

    private AmortizationParams.Solved solved;
    /** Steps taken since the last solve, so the closing remainder is billed on the right one. */
    private int stepsInSolve;
    private boolean exhausted;

    /**
     * TPV / period-payment-rate cursor: solves the plan instalment from TPV and rate.
     *
     * @param flatRatio
     *            the walk's own FLAT share, handed over rather than re-derived so the plan and the schedule can never
     *            earn at two ratios; {@code null} under EIR
     */
    PlanCursor(final WorkingCapitalAmortizationType amortizationType, final BigDecimal flatRatio, final BigDecimal netDisbursement,
            final BigDecimal discountFee, final BigDecimal totalPaymentVolume, final BigDecimal periodPaymentRate, final int npvDayCount,
            final RepaymentFrequency frequency, final int currencyScale, final MathContext mc) {
        this(amortizationType, flatRatio, WorkingCapitalPaymentAmountCalculationStrategy.TPV, netDisbursement, totalPaymentVolume,
                npvDayCount, frequency, currencyScale, mc, AmortizationParams.solve(amortizationType, netDisbursement, discountFee,
                        totalPaymentVolume, periodPaymentRate, npvDayCount, frequency, currencyScale, mc));
    }

    /**
     * Annual EIR cursor: solves the plan instalment from annual EIR (NPV search → IRR), same role as the TPV ctor
     * solving from TPV × period payment rate. Rate changes are not supported on this path.
     */
    PlanCursor(final WorkingCapitalAmortizationType amortizationType, final BigDecimal flatRatio, final BigDecimal netDisbursement,
            final BigDecimal discountFee, final BigDecimal annualEir, final int npvDayCount, final RepaymentFrequency frequency,
            final int currencyScale, final MathContext mc) {
        this(amortizationType, flatRatio, WorkingCapitalPaymentAmountCalculationStrategy.ANNUAL_EIR, netDisbursement, null, npvDayCount,
                frequency, currencyScale, mc, AmortizationParams.solveFromAnnualEir(amortizationType, netDisbursement, discountFee,
                        annualEir, npvDayCount, frequency, currencyScale, mc));
    }

    /**
     * Payment Amount cursor: the plan instalment is the product's fixed period payment, so nothing is solved for it -
     * only the term, closing payment and IRR that follow from it. Rate changes are not supported on this path.
     */
    static PlanCursor forPaymentAmount(final WorkingCapitalAmortizationType amortizationType, final BigDecimal flatRatio,
            final BigDecimal netDisbursement, final BigDecimal discountFee, final BigDecimal paymentAmount, final int npvDayCount,
            final RepaymentFrequency frequency, final int currencyScale, final MathContext mc) {
        return new PlanCursor(amortizationType, flatRatio, WorkingCapitalPaymentAmountCalculationStrategy.PAYMENT_AMOUNT, netDisbursement,
                null, npvDayCount, frequency, currencyScale, mc, AmortizationParams.solveFromKnownPayment(amortizationType, netDisbursement,
                        discountFee, paymentAmount, mc, npvDayCount, frequency, currencyScale));
    }

    /** Positions the cursor at disbursement on a plan each strategy has already solved from its own input. */
    private PlanCursor(final WorkingCapitalAmortizationType amortizationType, final BigDecimal flatRatio,
            final WorkingCapitalPaymentAmountCalculationStrategy strategy, final BigDecimal netDisbursement,
            final BigDecimal totalPaymentVolume, final int npvDayCount, final RepaymentFrequency frequency, final int currencyScale,
            final MathContext mc, final AmortizationParams.Solved solved) {
        this.mc = mc;
        this.amortizationType = amortizationType;
        this.flatRatio = flatRatio;
        this.totalPaymentVolume = totalPaymentVolume;
        this.npvDayCount = npvDayCount;
        this.frequency = frequency;
        this.currencyScale = currencyScale;
        this.strategy = strategy;
        this.balance = netDisbursement;
        this.earned = BigDecimal.ZERO;
        this.billed = BigDecimal.ZERO;
        this.stepBilled.add(BigDecimal.ZERO);
        this.stepEarned.add(BigDecimal.ZERO);
        this.solved = AmortizationParams.requireAnnualEirWithinCap(solved);
        this.stepsInSolve = 0;
        this.exhausted = false;
    }

    /** The rate currently driving the plan, which is also the rate the schedule bills at. */
    AmortizationParams.Solved solved() {
        return solved;
    }

    /**
     * Repositions the cursor onto the schedule's real position and re-solves the plan from there at a new rate.
     *
     * <p>
     * The fee already earned is carried across untouched, and the cursor is set level with the money already collected,
     * so the read that follows starts where the last one finished. Nothing the borrower has earned is un-earned and
     * nothing is earned twice.
     *
     * <p>
     * Only valid for the TPV / period-payment-rate strategy.
     */
    void changeRateTo(final BigDecimal periodPaymentRate, final BigDecimal balanceNow, final BigDecimal unearnedFee,
            final BigDecimal collectedSoFar) {
        if (!strategy.isTpv()) {
            throw new IllegalStateException(
                    "rate change is not supported for the " + strategy.name() + " payment amount calculation strategy");
        }
        if (balanceNow.signum() <= 0) {
            throw new IllegalArgumentException("balance at a rate change must be positive, got: " + balanceNow);
        }
        // Read the cursor before moving it. It sits at the end of whichever plan instalment the money collected
        // reached into, which is past the money itself, and the fee earned is the value interpolated back to the money
        // - not the whole instalment the cursor happens to be standing on. Carrying the cursor's own position across
        // as the new baseline would hand the borrower the rest of that instalment's fee for free, and a rate change
        // would appear to restate fee that was already earned.
        final BigDecimal earnedAtCollected = feeEarnedAt(collectedSoFar);
        // The steps up to the money collected stay, so a chargeback after the change can still read back across it.
        // The steps beyond it belong to the old plan and are dropped: the new plan continues from the money collected.
        int kept = stepBilled.size();
        while (kept > 1 && stepBilled.get(kept - 1).compareTo(collectedSoFar) >= 0) {
            kept--;
        }
        stepBilled.subList(kept, stepBilled.size()).clear();
        stepEarned.subList(kept, stepEarned.size()).clear();
        if (stepBilled.getLast().compareTo(collectedSoFar) < 0) {
            stepBilled.add(collectedSoFar);
            stepEarned.add(earnedAtCollected);
        }
        this.balance = balanceNow;
        this.earned = stepEarned.getLast();
        this.billed = stepBilled.getLast();
        this.stepsInSolve = 0;
        this.exhausted = false;
        this.solved = AmortizationParams.requireAnnualEirWithinCap(AmortizationParams.solve(amortizationType, this.balance,
                MathUtil.negativeToZero(unearnedFee), totalPaymentVolume, periodPaymentRate, npvDayCount, frequency, currencyScale, mc));
    }

    /**
     * The fee earned once {@code collected} has come in.
     *
     * <p>
     * Steps the plan forward until it has billed at least as much as has been collected, then reads back to
     * {@code collected} within the step it landed in. Once the plan has nothing left to bill the fee stops growing:
     * money handed over beyond the payable earns nothing, because there is nothing left to earn.
     *
     * <p>
     * A total lower than an earlier read - the money collected after a chargeback - is read the same way, within the
     * earlier step it falls in.
     */
    BigDecimal feeEarnedAt(final BigDecimal collected) {
        if (collected.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        while (!exhausted && billed.compareTo(collected) < 0) {
            step();
        }
        if (billed.compareTo(collected) <= 0) {
            return earned;
        }
        // The cursor is past the money, so read back into the step the money falls in. The fee that step earns is
        // spread across the money it bills, and the money collected covers part of it.
        final int stepIndex = firstStepBilledAtLeast(collected);
        final BigDecimal stepEndBilled = stepBilled.get(stepIndex);
        final BigDecimal stepEndEarned = stepEarned.get(stepIndex);
        if (stepEndBilled.compareTo(collected) == 0) {
            return stepEndEarned;
        }
        final BigDecimal stepStartBilled = stepBilled.get(stepIndex - 1);
        final BigDecimal stepStartEarned = stepEarned.get(stepIndex - 1);
        final BigDecimal span = stepEndBilled.subtract(stepStartBilled, mc);
        if (span.signum() <= 0) {
            return stepEndEarned;
        }
        final BigDecimal into = collected.subtract(stepStartBilled, mc);
        final BigDecimal fractionOfTheStepPaid = into.divide(span, mc);
        final BigDecimal feeTheStepEarns = stepEndEarned.subtract(stepStartEarned, mc);
        return stepStartEarned.add(feeTheStepEarns.multiply(fractionOfTheStepPaid, mc), mc);
    }

    /**
     * Index of the first recorded step whose money billed is at least {@code collected}. Only called when the last step
     * is past {@code collected} and {@code collected} is positive, so the answer is at least 1.
     */
    private int firstStepBilledAtLeast(final BigDecimal collected) {
        int low = 1;
        int high = stepBilled.size() - 1;
        while (low < high) {
            final int mid = (low + high) >>> 1;
            if (stepBilled.get(mid).compareTo(collected) >= 0) {
                high = mid;
            } else {
                low = mid + 1;
            }
        }
        return low;
    }

    /** One plan instalment: accrue on the balance, bill what the plan asks for, and draw the balance down. */
    private void step() {
        stepsInSolve++;
        // The instalment, capped at the balance there is to close - the same rule the schedule bills by, so a borrower
        // paying exactly to plan earns exactly what the plan projected rather than nearly it. The plan's last step
        // bills what is left on it, which the cap already gives; naming a separate closing amount here would have that
        // step bill the remainder the plan was solved for even once a repositioning had left it owing more.
        final AmortizationStep.DayStep step = AmortizationStep.project(balance, solved.periodPayment(), solved.eir(), flatRatio, mc);
        if (step.instalment().signum() <= 0) {
            // Nothing left to bill: the plan has run out and the fee it holds is all there is to earn.
            exhausted = true;
            return;
        }
        earned = earned.add(step.fee(), mc);
        billed = billed.add(step.instalment(), mc);
        balance = step.balanceAfter();
        stepBilled.add(billed);
        stepEarned.add(earned);
    }
}
