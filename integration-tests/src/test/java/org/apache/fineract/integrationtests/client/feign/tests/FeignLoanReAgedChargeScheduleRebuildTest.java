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
package org.apache.fineract.integrationtests.client.feign.tests;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.assertj.core.data.Offset.offset;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdStatus;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansLoanIdChargesChargeIdRequest;
import org.apache.fineract.client.models.PostLoansRequestChargeData;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.loans.CobHelper;
import org.junit.jupiter.api.Test;

/**
 * Covers the operations that rebuild the repayment schedule of a loan whose outstanding charge was taken over by an
 * equal amortization re-age.
 *
 * <p>
 * Such a re-age spreads the charge over the re-aged installments as installment charges. When the schedule is rebuilt
 * later, by regenerating it or by replaying the transactions, the re-aged installments are dropped and created again.
 * The installment charges of the dropped installments must go with them: the schedule must end up with exactly the
 * re-aged installments the re-age asked for, each installment number once, and the loan must stay usable.
 * </p>
 */
public class FeignLoanReAgedChargeScheduleRebuildTest extends FeignLoanTestBase {

    private static final String DISBURSEMENT_DATE = "14 April 2026";
    private static final String REPAYMENT_DATE = "20 April 2026";
    private static final String CHARGE_DUE_DATE = "20 October 2026";
    private static final String RE_AGE_DATE = "22 October 2026";
    private static final String RE_AGE_START_DATE = "22 November 2026";
    private static final LocalDate RE_AGE_LOCAL_DATE = LocalDate.of(2026, 10, 22);
    private static final String SECOND_RE_AGE_DATE = "25 November 2026";
    private static final String SECOND_RE_AGE_START_DATE = "25 December 2026";
    private static final LocalDate SECOND_RE_AGE_LOCAL_DATE = LocalDate.of(2026, 11, 25);
    private static final double PRINCIPAL = 600.0;
    private static final double EARLY_REPAYMENT = 200.0;
    private static final double INTEREST_RATE = 9.99;
    private static final double CHARGE_AMOUNT = 10.0;
    private static final int NUMBER_OF_REPAYMENTS = 6;
    private static final int RE_AGE_INSTALLMENTS = 3;
    private static final String PAYABLE_INTEREST = "EQUAL_AMORTIZATION_PAYABLE_INTEREST";
    private static final String FULL_INTEREST = "EQUAL_AMORTIZATION_FULL_INTEREST";

    private final Map<Double, Long> productIdsByInterestRate = new HashMap<>();
    private Long clientId;

    /**
     * PS-3557: the early repayment is reversed after the re-age took over a penalty that was due after maturity, on an
     * additional (N+1) installment.
     */
    @Test
    void reverseRepaymentAfterReAgeWithPenaltyDueAfterMaturity() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long loanWithoutRepaymentId = createDisbursedLoan();
            Long repaymentId = repayEarly(loanId, EARLY_REPAYMENT);
            reAgeWithChargeDueAfterMaturity(loanId, true, PAYABLE_INTEREST);
            reAgeWithChargeDueAfterMaturity(loanWithoutRepaymentId, true, PAYABLE_INTEREST);
            assertReAgedSchedule(loanId, PRINCIPAL - EARLY_REPAYMENT);

            reverseRepayment(loanId, repaymentId, RE_AGE_DATE);

            assertReAgedSchedule(loanId, PRINCIPAL);
            assertSameScheduleAs(loanId, loanWithoutRepaymentId);
            assertLoanStaysUsable(loanId, RE_AGE_DATE);
        });
    }

    /**
     * Same as {@link #reverseRepaymentAfterReAgeWithPenaltyDueAfterMaturity()}, with a fee instead of a penalty.
     */
    @Test
    void reverseRepaymentAfterReAgeWithFeeDueAfterMaturity() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long repaymentId = repayEarly(loanId, EARLY_REPAYMENT);
            reAgeWithChargeDueAfterMaturity(loanId, false, PAYABLE_INTEREST);

            reverseRepayment(loanId, repaymentId, RE_AGE_DATE);

            assertReAgedSchedule(loanId, PRINCIPAL);
            assertLoanStaysUsable(loanId, RE_AGE_DATE);
        });
    }

    /**
     * Same as {@link #reverseRepaymentAfterReAgeWithPenaltyDueAfterMaturity()}, with the full interest equal
     * amortization handling.
     */
    @Test
    void reverseRepaymentAfterFullInterestReAge() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long loanWithoutRepaymentId = createDisbursedLoan();
            Long repaymentId = repayEarly(loanId, EARLY_REPAYMENT);
            reAgeWithChargeDueAfterMaturity(loanId, true, FULL_INTEREST);
            reAgeWithChargeDueAfterMaturity(loanWithoutRepaymentId, true, FULL_INTEREST);

            reverseRepayment(loanId, repaymentId, RE_AGE_DATE);

            assertReAgedSchedule(loanId, PRINCIPAL);
            assertSameScheduleAs(loanId, loanWithoutRepaymentId);
            assertLoanStaysUsable(loanId, RE_AGE_DATE);
        });
    }

    /**
     * PS-3557: a second repayment reversal on the same loan, the case the ticket saw the duplicates come back with.
     */
    @Test
    void reverseTwoRepaymentsOneAfterTheOtherAfterReAge() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long firstRepaymentId = repayEarly(loanId, 100.0);
            Long secondRepaymentId = addRepaymentForLoan(loanId, 100.0, REPAYMENT_DATE);
            reAgeWithChargeDueAfterMaturity(loanId, true, PAYABLE_INTEREST);
            assertReAgedSchedule(loanId, PRINCIPAL - EARLY_REPAYMENT);

            reverseRepayment(loanId, firstRepaymentId, RE_AGE_DATE);
            assertReAgedSchedule(loanId, PRINCIPAL - 100.0);

            reverseRepayment(loanId, secondRepaymentId, RE_AGE_DATE);
            assertReAgedSchedule(loanId, PRINCIPAL);
            assertLoanStaysUsable(loanId, RE_AGE_DATE);
        });
    }

    /**
     * PS-3557: the loan is reprocessed after the re-age, which regenerates the schedule with interest recalculation,
     * and the repayment is reversed afterwards.
     */
    @Test
    void reprocessThenReverseRepaymentAfterReAge() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long repaymentId = repayEarly(loanId, EARLY_REPAYMENT);
            reAgeWithChargeDueAfterMaturity(loanId, true, PAYABLE_INTEREST);

            CobHelper.reprocessLoan(loanId);
            assertReAgedSchedule(loanId, PRINCIPAL - EARLY_REPAYMENT);

            reverseRepayment(loanId, repaymentId, RE_AGE_DATE);
            assertReAgedSchedule(loanId, PRINCIPAL);

            CobHelper.reprocessLoan(loanId);
            assertReAgedSchedule(loanId, PRINCIPAL);
            assertLoanStaysUsable(loanId, RE_AGE_DATE);
        });
    }

    /**
     * A repayment backdated before the re-age regenerates the schedule and replays the re-age.
     */
    @Test
    void backdatedRepaymentAfterReAge() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            repayEarly(loanId, EARLY_REPAYMENT);
            reAgeWithChargeDueAfterMaturity(loanId, true, PAYABLE_INTEREST);

            addRepaymentForLoan(loanId, 50.0, "01 October 2026");

            assertReAgedSchedule(loanId, PRINCIPAL - EARLY_REPAYMENT - 50.0);
            assertLoanStaysUsable(loanId, RE_AGE_DATE);
        });
    }

    /**
     * A repayment made after the re-age is reversed. The reversal regenerates the schedule and replays the re-age.
     */
    @Test
    void reverseRepaymentMadeAfterReAge() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            repayEarly(loanId, EARLY_REPAYMENT);
            reAgeWithChargeDueAfterMaturity(loanId, true, PAYABLE_INTEREST);

            updateBusinessDate("25 October 2026");
            Long repaymentId = addRepaymentForLoan(loanId, 50.0, "25 October 2026");

            reverseRepayment(loanId, repaymentId, "25 October 2026");

            assertReAgedSchedule(loanId, PRINCIPAL - EARLY_REPAYMENT);
            assertLoanStaysUsable(loanId, "25 October 2026");
        });
    }

    /**
     * Undoing the re-age regenerates the schedule: the charge is back on the additional (N+1) installment.
     */
    @Test
    void undoReAge() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            repayEarly(loanId, EARLY_REPAYMENT);
            reAgeWithChargeDueAfterMaturity(loanId, true, PAYABLE_INTEREST);

            undoReAgeLoan(loanId);

            GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            List<GetLoansLoanIdRepaymentPeriod> periods = assertValidSchedule(loan);
            assertThat(periods).as("Regular installments and the additional (N+1) installment").hasSize(NUMBER_OF_REPAYMENTS + 1);
            assertThat(periods.getLast().getDueDate()).isEqualTo(LocalDate.of(2026, 10, 20));
            assertThat(periods.getLast().getPenaltyChargesOutstanding()).isEqualByComparingTo(BigDecimal.valueOf(CHARGE_AMOUNT));
            assertThat(sum(periods, GetLoansLoanIdRepaymentPeriod::getPrincipalDue)).isEqualByComparingTo(BigDecimal.valueOf(PRINCIPAL));
            assertLoanStaysUsable(loanId, RE_AGE_DATE);
        });
    }

    /**
     * Waiving the charge after the re-age took it over.
     */
    @Test
    void waiveChargeAfterReAge() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long repaymentId = repayEarly(loanId, EARLY_REPAYMENT);
            Long loanChargeId = reAgeWithChargeDueAfterMaturity(loanId, true, PAYABLE_INTEREST);

            waiveLoanCharge(loanId, loanChargeId,
                    new PostLoansLoanIdChargesChargeIdRequest().locale(LoanTestData.LOCALE).dateFormat(LoanTestData.DATETIME_PATTERN));
            assertReAgedSchedule(loanId, PRINCIPAL - EARLY_REPAYMENT, 0.0);

            reverseRepayment(loanId, repaymentId, RE_AGE_DATE);
            assertReAgedSchedule(loanId, PRINCIPAL, 0.0);
            assertLoanStaysUsable(loanId, RE_AGE_DATE);
        });
    }

    /**
     * A second equal amortization re-age drops the installments of the first one.
     */
    @Test
    void secondReAgeAfterReAge() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long repaymentId = repayEarly(loanId, EARLY_REPAYMENT);
            reAgeWithChargeDueAfterMaturity(loanId, true, PAYABLE_INTEREST);

            reAgeLoanAgain(loanId);
            // The second re-age moves the interest of the first one to its first installment and shifts principal to
            // keep that installment's total, so its principal is not equal
            assertReAgedSchedule(loanId, PRINCIPAL - EARLY_REPAYMENT, CHARGE_AMOUNT, SECOND_RE_AGE_LOCAL_DATE, false);

            reverseRepayment(loanId, repaymentId, SECOND_RE_AGE_DATE);
            assertReAgedSchedule(loanId, PRINCIPAL, CHARGE_AMOUNT, SECOND_RE_AGE_LOCAL_DATE, false);
            assertLoanStaysUsable(loanId, SECOND_RE_AGE_DATE);
        });
    }

    /**
     * The loan is re-aged before maturity, so the re-aged installments take the numbers of regular installments, which
     * the regenerated schedule has again.
     */
    @Test
    void reverseRepaymentAfterReAgeBeforeMaturity() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long loanWithoutRepaymentId = createDisbursedLoan();
            Long repaymentId = repayEarly(loanId, 100.0);

            updateBusinessDate("20 August 2026");
            for (Long id : List.of(loanId, loanWithoutRepaymentId)) {
                addCharge(id, true, CHARGE_AMOUNT, "01 July 2026");
                reAgeLoan(id, LoanTestData.RepaymentFrequencyType.MONTHS_STRING, 1, "20 September 2026", RE_AGE_INSTALLMENTS,
                        PAYABLE_INTEREST);
            }
            LocalDate reAgeDate = LocalDate.of(2026, 8, 20);
            assertReAgedSchedule(loanId, PRINCIPAL - 100.0, CHARGE_AMOUNT, reAgeDate);

            reverseRepayment(loanId, repaymentId, "20 August 2026");

            assertReAgedSchedule(loanId, PRINCIPAL, CHARGE_AMOUNT, reAgeDate);
            assertSameScheduleAs(loanId, loanWithoutRepaymentId);
            assertLoanStaysUsable(loanId, "20 August 2026");
        });
    }

    /**
     * The re-age takes over an installment fee, which has installment charges on the regular installments too.
     */
    @Test
    void reverseRepaymentAfterReAgeWithInstallmentFee() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            addLoanCharge(loanId, createInstallmentFeeCharge(2.0), null, 2.0);
            Long repaymentId = repayEarly(loanId, EARLY_REPAYMENT);

            updateBusinessDate(RE_AGE_DATE);
            reAgeLoan(loanId, PAYABLE_INTEREST);
            BigDecimal feesBefore = sum(getLoanDetails(loanId).getRepaymentSchedule().getPeriods(),
                    GetLoansLoanIdRepaymentPeriod::getFeeChargesOutstanding);
            assertThat(feesBefore).isGreaterThan(BigDecimal.ZERO);

            reverseRepayment(loanId, repaymentId, RE_AGE_DATE);

            GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            List<GetLoansLoanIdRepaymentPeriod> periods = assertValidSchedule(loan);
            assertThat(reAgedPeriods(periods, RE_AGE_LOCAL_DATE)).hasSize(RE_AGE_INSTALLMENTS);
            assertThat(sum(reAgedPeriods(periods, RE_AGE_LOCAL_DATE), GetLoansLoanIdRepaymentPeriod::getPrincipalDue))
                    .isEqualByComparingTo(BigDecimal.valueOf(PRINCIPAL));
            assertThat(sum(periods, GetLoansLoanIdRepaymentPeriod::getFeeChargesOutstanding))
                    .as("Fees outstanding on the schedule match the fees outstanding on the loan")
                    .isEqualByComparingTo(loan.getSummary().getFeeChargesOutstanding());
            assertLoanStaysUsable(loanId, RE_AGE_DATE);
        });
    }

    /**
     * The installment fee that the re-age took over is waived on a re-aged installment. The waiver must stay on that
     * installment, and the schedule must agree with the loan.
     */
    @Test
    void waiveInstallmentFeeOfReAgedInstallment() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long loanChargeId = addLoanCharge(loanId, createInstallmentFeeCharge(2.0), null, 2.0).getResourceId();

            updateBusinessDate(RE_AGE_DATE);
            reAgeLoan(loanId, PAYABLE_INTEREST);
            GetLoansLoanIdRepaymentPeriod reAgedInstallment = firstReAgedInstallment(loanId);
            assertThat(reAgedInstallment.getFeeChargesOutstanding()).as("Installment fee taken over by the re-age")
                    .isEqualByComparingTo(BigDecimal.valueOf(4));

            waiveLoanCharge(loanId, loanChargeId, reAgedInstallment.getPeriod());

            assertInstallmentFeeWaived(loanId, reAgedInstallment.getPeriod(), BigDecimal.valueOf(4));
            assertLoanStaysUsable(loanId, RE_AGE_DATE);
        });
    }

    /**
     * The installment fee that the re-age took over is waived on a re-aged installment, then the early repayment is
     * reversed. The replay creates the re-aged installments again, and the waiver must stay on the same installment
     * with the amount it waived.
     */
    @Test
    void reverseRepaymentAfterWaivingInstallmentFeeOfReAgedInstallment() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long loanChargeId = addLoanCharge(loanId, createInstallmentFeeCharge(2.0), null, 2.0).getResourceId();
            Long repaymentId = repayEarly(loanId, EARLY_REPAYMENT);

            updateBusinessDate(RE_AGE_DATE);
            reAgeLoan(loanId, PAYABLE_INTEREST);
            GetLoansLoanIdRepaymentPeriod reAgedInstallment = firstReAgedInstallment(loanId);
            BigDecimal feeWaived = reAgedInstallment.getFeeChargesOutstanding();
            assertThat(feeWaived).as("Installment fee taken over by the re-age").isGreaterThan(BigDecimal.ZERO);
            waiveLoanCharge(loanId, loanChargeId, reAgedInstallment.getPeriod());
            assertInstallmentFeeWaived(loanId, reAgedInstallment.getPeriod(), feeWaived);

            reverseRepayment(loanId, repaymentId, RE_AGE_DATE);

            assertInstallmentFeeWaived(loanId, reAgedInstallment.getPeriod(), feeWaived);
            List<GetLoansLoanIdRepaymentPeriod> reAgedPeriods = reAgedPeriods(assertValidSchedule(getLoanDetails(loanId)),
                    RE_AGE_LOCAL_DATE);
            assertThat(sum(reAgedPeriods, GetLoansLoanIdRepaymentPeriod::getFeeChargesDue)).as("Installment fee after the reversal")
                    .isEqualByComparingTo(BigDecimal.valueOf(12));
            assertLoanStaysUsable(loanId, RE_AGE_DATE);
        });
    }

    /**
     * The loan is re-aged twice, the installment fee is waived on an installment of the second re-age, then the early
     * repayment is reversed. The replay of the first re-age must not take the waiver, which was made on an installment
     * of the second re-age, even though one of its own installments has the same number.
     */
    @Test
    void reverseRepaymentAfterWaivingInstallmentFeeOfSecondReAge() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long loanChargeId = addLoanCharge(loanId, createInstallmentFeeCharge(2.0), null, 2.0).getResourceId();
            Long repaymentId = repayEarly(loanId, EARLY_REPAYMENT);
            updateBusinessDate(RE_AGE_DATE);
            reAgeLoan(loanId, PAYABLE_INTEREST);
            reAgeLoanAgain(loanId);

            GetLoansLoanIdRepaymentPeriod reAgedInstallment = reAgedPeriods(assertValidSchedule(getLoanDetails(loanId)),
                    SECOND_RE_AGE_LOCAL_DATE).getFirst();
            BigDecimal feeDue = reAgedInstallment.getFeeChargesDue();
            BigDecimal feeWaived = reAgedInstallment.getFeeChargesOutstanding();
            assertThat(feeWaived).as("Installment fee taken over by the second re-age").isGreaterThan(BigDecimal.ZERO);
            waiveLoanCharge(loanId, loanChargeId, reAgedInstallment.getPeriod());
            assertInstallmentFeeWaived(loanId, reAgedInstallment.getPeriod(), feeDue, feeWaived);

            reverseRepayment(loanId, repaymentId, SECOND_RE_AGE_DATE);

            // the reversal puts the installment fee that the early repayment paid back onto the re-aged installments
            assertInstallmentFeeWaived(loanId, reAgedInstallment.getPeriod(), feeWaived);
            assertThat(sum(assertValidSchedule(getLoanDetails(loanId)), GetLoansLoanIdRepaymentPeriod::getFeeChargesDue))
                    .as("Installment fee after the reversal").isEqualByComparingTo(BigDecimal.valueOf(12));
            assertLoanStaysUsable(loanId, SECOND_RE_AGE_DATE);
        });
    }

    /**
     * The installment fee is waived on an installment of the first re-age that the second re-age keeps, then the early
     * repayment is reversed. The replay of the first re-age must waive it again, the second re-age must not.
     */
    @Test
    void reverseRepaymentAfterWaivingInstallmentFeeOfFirstReAge() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long loanChargeId = addLoanCharge(loanId, createInstallmentFeeCharge(2.0), null, 2.0).getResourceId();
            Long repaymentId = repayEarly(loanId, EARLY_REPAYMENT);
            updateBusinessDate(RE_AGE_DATE);
            reAgeLoan(loanId, PAYABLE_INTEREST);

            GetLoansLoanIdRepaymentPeriod reAgedInstallment = firstReAgedInstallment(loanId);
            BigDecimal feeDue = reAgedInstallment.getFeeChargesDue();
            BigDecimal feeWaived = reAgedInstallment.getFeeChargesOutstanding();
            assertThat(feeWaived).as("Installment fee taken over by the first re-age").isGreaterThan(BigDecimal.ZERO);
            waiveLoanCharge(loanId, loanChargeId, reAgedInstallment.getPeriod());
            reAgeLoanAgain(loanId);
            assertInstallmentFeeWaived(loanId, reAgedInstallment.getPeriod(), feeDue, feeWaived);

            reverseRepayment(loanId, repaymentId, SECOND_RE_AGE_DATE);

            assertInstallmentFeeWaived(loanId, reAgedInstallment.getPeriod(), feeDue, feeWaived);
            assertThat(sum(assertValidSchedule(getLoanDetails(loanId)), GetLoansLoanIdRepaymentPeriod::getFeeChargesDue))
                    .as("Installment fee after the reversal").isEqualByComparingTo(BigDecimal.valueOf(12));
            assertLoanStaysUsable(loanId, SECOND_RE_AGE_DATE);
        });
    }

    /**
     * The installment fee of a regular installment is waived while the installment fee is partly paid. The waiver is
     * not reprocessed, so it must stay on the installment when the schedule is regenerated, by the waiver itself and by
     * a repayment reversal.
     */
    @Test
    void waiveInstallmentFeeOfRegularInstallment() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long loanChargeId = addLoanCharge(loanId, createInstallmentFeeCharge(2.0), null, 2.0).getResourceId();
            // pays the installment fee of the last installment
            Long repaymentId = repayEarly(loanId, 100.0);

            updateBusinessDate("20 August 2026");
            waiveLoanCharge(loanId, loanChargeId, NUMBER_OF_REPAYMENTS - 1);
            assertInstallmentFeeWaived(loanId, NUMBER_OF_REPAYMENTS - 1, BigDecimal.valueOf(2));

            reverseRepayment(loanId, repaymentId, "20 August 2026");

            assertInstallmentFeeWaived(loanId, NUMBER_OF_REPAYMENTS - 1, BigDecimal.valueOf(2));
            assertLoanStaysUsable(loanId, "20 August 2026");
        });
    }

    /**
     * The installment fee of a regular installment is waived, then an equal amortization re-age before maturity drops
     * that installment. The waiver must stay on the schedule, also when the early repayment is reversed and the re-age
     * is replayed.
     */
    @Test
    void reAgeDropsInstallmentWithWaivedInstallmentFee() {
        assertReAgeKeepsWaiverOfDroppedInstallment(INTEREST_RATE, PAYABLE_INTEREST);
    }

    /**
     * The same on a loan without interest, which the equal amortization re-age handles without the interest schedule
     * model.
     */
    @Test
    void reAgeWithoutInterestDropsInstallmentWithWaivedInstallmentFee() {
        assertReAgeKeepsWaiverOfDroppedInstallment(0.0, PAYABLE_INTEREST);
    }

    private void assertReAgeKeepsWaiverOfDroppedInstallment(double interestRate, String interestHandling) {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan(interestRate);
            Long loanChargeId = addLoanCharge(loanId, createInstallmentFeeCharge(2.0), null, 2.0).getResourceId();
            Long repaymentId = repayEarly(loanId, 100.0);

            updateBusinessDate("20 August 2026");
            // the early repayment paid the last installment, the re-age drops the one before it too
            waiveLoanCharge(loanId, loanChargeId, NUMBER_OF_REPAYMENTS - 1);
            BigDecimal feeWaived = BigDecimal.valueOf(2);
            assertScheduleAgreesOnInstallmentFee(loanId, feeWaived);
            reAgeLoan(loanId, LoanTestData.RepaymentFrequencyType.MONTHS_STRING, 1, "20 September 2026", RE_AGE_INSTALLMENTS,
                    interestHandling);
            assertScheduleAgreesOnInstallmentFee(loanId, feeWaived);

            reverseRepayment(loanId, repaymentId, "20 August 2026");

            assertScheduleAgreesOnInstallmentFee(loanId, feeWaived);
            assertLoanStaysUsable(loanId, "20 August 2026");
        });
    }

    /**
     * The same, with a re-age into fewer installments than are left: the installment with the waived fee is not
     * replaced by a re-aged one but removed.
     */
    @Test
    void reAgeWithoutInterestRemovesInstallmentWithWaivedInstallmentFee() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan(0.0);
            Long loanChargeId = addLoanCharge(loanId, createInstallmentFeeCharge(2.0), null, 2.0).getResourceId();

            updateBusinessDate("20 August 2026");
            waiveLoanCharge(loanId, loanChargeId, NUMBER_OF_REPAYMENTS);
            BigDecimal feeWaived = BigDecimal.valueOf(2);
            assertScheduleAgreesOnInstallmentFee(loanId, feeWaived);
            reAgeLoan(loanId, LoanTestData.RepaymentFrequencyType.MONTHS_STRING, 1, "20 September 2026", 1, PAYABLE_INTEREST);
            assertScheduleAgreesOnInstallmentFee(loanId, feeWaived);

            // leaves part of the installment fee outstanding
            Long repaymentId = addRepaymentForLoan(loanId, 5.0, "20 August 2026");
            reverseRepayment(loanId, repaymentId, "20 August 2026");

            assertScheduleAgreesOnInstallmentFee(loanId, feeWaived);
            assertLoanStaysUsable(loanId, "20 August 2026");
        });
    }

    /**
     * An installment fee added on the loan application, before the disbursement date, is recalculated when the
     * disbursement is replayed on a loan without interest recalculation. Its waived installment charge must stay
     * waived, so that the same fee cannot be waived again.
     */
    @Test
    void reverseRepaymentAfterWaivingInstallmentFeeAddedOnApplication() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long chargeId = createInstallmentFeeCharge(2.0);
            Long loanId = applyAndApproveProgressiveLoan(sharedClient(), payMonthlyProductId(0.0), DISBURSEMENT_DATE, PRINCIPAL, 0.0,
                    NUMBER_OF_REPAYMENTS,
                    request -> request.charges(List.of(new PostLoansRequestChargeData().chargeId(chargeId).amount(BigDecimal.valueOf(2)))));
            updateBusinessDate("15 April 2026");
            disburseLoan(loanId, BigDecimal.valueOf(PRINCIPAL), "15 April 2026");
            Long loanChargeId = getLoanCharges(loanId).getFirst().getId();
            Long repaymentId = repayEarly(loanId, 100.0);
            waiveLoanCharge(loanId, loanChargeId, 2);
            BigDecimal feeWaived = BigDecimal.valueOf(2);
            assertInstallmentFeeWaived(loanId, 2, feeWaived);

            reverseRepayment(loanId, repaymentId, REPAYMENT_DATE);

            assertInstallmentFeeWaived(loanId, 2, feeWaived);
            CallFailedRuntimeException failure = fail(() -> fineractClient().loanCharges().executeLoanChargeOnExistingCharge(loanId,
                    loanChargeId, new PostLoansLoanIdChargesChargeIdRequest().locale(LoanTestData.LOCALE).installmentNumber(2L), "waive"));
            assertThat(failure.getStatus()).as("Waiving the waived installment fee again").isEqualTo(403);
            assertThat(failure.getResponseBody()).contains("error.msg.loan.charge.already.waived");
            assertInstallmentFeeWaived(loanId, 2, feeWaived);
            assertLoanStaysUsable(loanId, REPAYMENT_DATE);
        });
    }

    /**
     * The installment fee is waived on an installment of the first re-age that the second re-age drops. The waiver must
     * stay on the schedule, also when the early repayment is reversed and both re-ages are replayed.
     */
    @Test
    void secondReAgeDropsInstallmentWithWaivedInstallmentFee() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long loanChargeId = addLoanCharge(loanId, createInstallmentFeeCharge(2.0), null, 2.0).getResourceId();
            Long repaymentId = repayEarly(loanId, EARLY_REPAYMENT);
            updateBusinessDate(RE_AGE_DATE);
            reAgeLoan(loanId, PAYABLE_INTEREST);

            GetLoansLoanIdRepaymentPeriod droppedInstallment = reAgedPeriods(assertValidSchedule(getLoanDetails(loanId)),
                    SECOND_RE_AGE_LOCAL_DATE).getFirst();
            BigDecimal feeWaived = droppedInstallment.getFeeChargesOutstanding();
            assertThat(feeWaived).as("Installment fee taken over by the first re-age").isGreaterThan(BigDecimal.ZERO);
            waiveLoanCharge(loanId, loanChargeId, droppedInstallment.getPeriod());
            assertScheduleAgreesOnInstallmentFee(loanId, feeWaived);
            reAgeLoanAgain(loanId);
            assertScheduleAgreesOnInstallmentFee(loanId, feeWaived);

            reverseRepayment(loanId, repaymentId, SECOND_RE_AGE_DATE);

            assertScheduleAgreesOnInstallmentFee(loanId, feeWaived);
            assertLoanStaysUsable(loanId, SECOND_RE_AGE_DATE);
        });
    }

    /**
     * The loan is re-aged twice, the second time into 1 installment, and the installment fee is waived on that
     * installment. Undoing the second re-age brings back the installments of the first re-age whose installment fee the
     * second one took over: the waiver must stay on the schedule, on them.
     */
    @Test
    void undoSecondReAgeAfterWaivingInstallmentFeeOfItsInstallment() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long loanChargeId = addLoanCharge(loanId, createInstallmentFeeCharge(2.0), null, 2.0).getResourceId();
            updateBusinessDate(RE_AGE_DATE);
            reAgeLoan(loanId, PAYABLE_INTEREST);
            updateBusinessDate(SECOND_RE_AGE_DATE);
            reAgeLoan(loanId, LoanTestData.RepaymentFrequencyType.MONTHS_STRING, 1, SECOND_RE_AGE_START_DATE, 1, PAYABLE_INTEREST);

            GetLoansLoanIdRepaymentPeriod reAgedInstallment = reAgedPeriods(assertValidSchedule(getLoanDetails(loanId)),
                    SECOND_RE_AGE_LOCAL_DATE).getFirst();
            BigDecimal feeWaived = reAgedInstallment.getFeeChargesOutstanding();
            assertThat(feeWaived).as("Installment fee taken over by the second re-age").isEqualByComparingTo(BigDecimal.valueOf(12));
            waiveLoanCharge(loanId, loanChargeId, reAgedInstallment.getPeriod());
            assertScheduleAgreesOnInstallmentFee(loanId, feeWaived);

            undoReAgeLoan(loanId);

            assertScheduleAgreesOnInstallmentFee(loanId, feeWaived);
            // the second re-age took over the installment fee of all the installments of the first one, none was paid
            List<GetLoansLoanIdRepaymentPeriod> replacedPeriods = reAgedPeriods(assertValidSchedule(getLoanDetails(loanId)),
                    RE_AGE_LOCAL_DATE);
            assertThat(replacedPeriods).as("Installments of the first re-age").hasSize(RE_AGE_INSTALLMENTS);
            replacedPeriods.forEach(p -> assertThat(p.getFeeChargesOutstanding()).as("Fee outstanding on installment %s", p.getPeriod())
                    .isEqualByComparingTo(BigDecimal.ZERO));
            assertLoanStaysUsable(loanId, SECOND_RE_AGE_DATE);
        });
    }

    /**
     * The loan is re-aged once and the installment fee is waived on the first re-aged installment. Undoing the re-age
     * brings back the regular installments: the waiver must stay on the schedule, on them, although the installment it
     * was made on is gone.
     */
    @Test
    void undoReAgeAfterWaivingInstallmentFeeOfItsInstallment() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long loanChargeId = addLoanCharge(loanId, createInstallmentFeeCharge(2.0), null, 2.0).getResourceId();
            updateBusinessDate(RE_AGE_DATE);
            reAgeLoan(loanId, PAYABLE_INTEREST);

            GetLoansLoanIdRepaymentPeriod reAgedInstallment = firstReAgedInstallment(loanId);
            BigDecimal feeWaived = reAgedInstallment.getFeeChargesOutstanding();
            assertThat(feeWaived).as("Installment fee on the first re-aged installment").isEqualByComparingTo(BigDecimal.valueOf(4));
            waiveLoanCharge(loanId, loanChargeId, reAgedInstallment.getPeriod());
            assertScheduleAgreesOnInstallmentFee(loanId, feeWaived);

            undoReAgeLoan(loanId);

            assertScheduleAgreesOnInstallmentFee(loanId, feeWaived);
            assertLoanStaysUsable(loanId, RE_AGE_DATE);
        });
    }

    /**
     * The default interest handling does not spread the charge over the re-aged installments, the reversal must work
     * the same.
     */
    @Test
    void reverseRepaymentAfterDefaultReAge() {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            Long loanWithoutRepaymentId = createDisbursedLoan();
            Long repaymentId = repayEarly(loanId, EARLY_REPAYMENT);
            reAgeWithChargeDueAfterMaturity(loanId, true, null);
            reAgeWithChargeDueAfterMaturity(loanWithoutRepaymentId, true, null);

            reverseRepayment(loanId, repaymentId, RE_AGE_DATE);
            assertSameScheduleAs(loanId, loanWithoutRepaymentId);

            GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            List<GetLoansLoanIdRepaymentPeriod> periods = assertValidSchedule(loan);
            assertThat(sum(periods, GetLoansLoanIdRepaymentPeriod::getPrincipalDue)).isEqualByComparingTo(BigDecimal.valueOf(PRINCIPAL));
            assertThat(sum(periods, GetLoansLoanIdRepaymentPeriod::getPenaltyChargesOutstanding))
                    .isEqualByComparingTo(BigDecimal.valueOf(CHARGE_AMOUNT));
            assertLoanStaysUsable(loanId, RE_AGE_DATE);
        });
    }

    private Long createDisbursedLoan() {
        return createDisbursedLoan(INTEREST_RATE);
    }

    private Long createDisbursedLoan(double interestRate) {
        Long loanId = applyAndApproveProgressiveLoan(sharedClient(), payMonthlyProductId(interestRate), DISBURSEMENT_DATE, PRINCIPAL,
                interestRate, NUMBER_OF_REPAYMENTS, null);
        disburseLoan(loanId, BigDecimal.valueOf(PRINCIPAL), DISBURSEMENT_DATE);
        verifyLoanStatus(getLoanDetails(loanId), GetLoansLoanIdStatus::getActive);
        return loanId;
    }

    private Long sharedClient() {
        if (clientId == null) {
            clientId = createClient(DISBURSEMENT_DATE);
        }
        return clientId;
    }

    private Long payMonthlyProductId(double interestRate) {
        return productIdsByInterestRate.computeIfAbsent(interestRate, rate -> createLoanProduct(payMonthlyProduct(rate)));
    }

    /**
     * Progressive product with daily interest recalculation and no down payment, interest bearing unless the rate is
     * zero. Repayments are allocated to the LAST installment, so an early repayment pays off the final installments
     * first.
     */
    private PostLoanProductsRequest payMonthlyProduct(double interestRate) {
        return customizeProduct(create4IProgressive(), p -> p//
                .numberOfRepayments(NUMBER_OF_REPAYMENTS)//
                .interestRatePerPeriod(interestRate)//
                .currencyCode("USD")//
                .enableDownPayment(false)//
                .paymentAllocation(List.of(LoanRequestBuilders.paymentAllocation("DEFAULT", "LAST_INSTALLMENT"))));
    }

    private Long repayEarly(Long loanId, double amount) {
        updateBusinessDate(REPAYMENT_DATE);
        return addRepaymentForLoan(loanId, amount, REPAYMENT_DATE);
    }

    /**
     * Adds a charge due after maturity, on an additional (N+1) installment, and re-ages the loan.
     *
     * @return the id of the loan charge
     */
    private Long reAgeWithChargeDueAfterMaturity(Long loanId, boolean penalty, String interestHandling) {
        updateBusinessDate(RE_AGE_DATE);
        Long loanChargeId = addCharge(loanId, penalty, CHARGE_AMOUNT, CHARGE_DUE_DATE);
        reAgeLoan(loanId, interestHandling);
        return loanChargeId;
    }

    private void reAgeLoan(Long loanId, String interestHandling) {
        reAgeLoan(loanId, LoanTestData.RepaymentFrequencyType.MONTHS_STRING, 1, RE_AGE_START_DATE, RE_AGE_INSTALLMENTS, interestHandling);
    }

    /**
     * Re-ages the loan a second time, on {@link #SECOND_RE_AGE_DATE}.
     */
    private void reAgeLoanAgain(Long loanId) {
        updateBusinessDate(SECOND_RE_AGE_DATE);
        reAgeLoan(loanId, LoanTestData.RepaymentFrequencyType.MONTHS_STRING, 1, SECOND_RE_AGE_START_DATE, RE_AGE_INSTALLMENTS,
                PAYABLE_INTEREST);
    }

    private void assertReAgedSchedule(Long loanId, double principalOutstanding) {
        assertReAgedSchedule(loanId, principalOutstanding, CHARGE_AMOUNT);
    }

    private void assertReAgedSchedule(Long loanId, double principalOutstanding, double chargeOutstanding) {
        assertReAgedSchedule(loanId, principalOutstanding, chargeOutstanding, RE_AGE_LOCAL_DATE);
    }

    /**
     * Checks that the schedule has each installment number once, nothing outstanding before the re-age date and exactly
     * the requested number of re-aged installments, which amortize the principal and the charge outstanding equally.
     */
    private void assertReAgedSchedule(Long loanId, double principalOutstanding, double chargeOutstanding, LocalDate reAgeDate) {
        assertReAgedSchedule(loanId, principalOutstanding, chargeOutstanding, reAgeDate, true);
    }

    private void assertReAgedSchedule(Long loanId, double principalOutstanding, double chargeOutstanding, LocalDate reAgeDate,
            boolean equalPrincipal) {
        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        verifyLoanStatus(loan, GetLoansLoanIdStatus::getActive);
        List<GetLoansLoanIdRepaymentPeriod> periods = assertValidSchedule(loan);

        periods.stream().filter(p -> !p.getDueDate().isAfter(reAgeDate)).forEach(p -> assertThat(p.getTotalOutstandingForPeriod())
                .as("Installment %s due before the re-age has nothing outstanding", p.getPeriod()).isEqualByComparingTo(BigDecimal.ZERO));

        List<GetLoansLoanIdRepaymentPeriod> reAgedPeriods = reAgedPeriods(periods, reAgeDate);
        assertThat(reAgedPeriods).as("Re-aged installments").hasSize(RE_AGE_INSTALLMENTS);
        if (equalPrincipal) {
            // The re-age rounds each installment, so the last ones may differ by a few cents
            BigDecimal firstPrincipal = reAgedPeriods.getFirst().getPrincipalOutstanding();
            reAgedPeriods.forEach(p -> assertThat(p.getPrincipalOutstanding())
                    .as("Principal is equally amortized over re-aged installment %s", p.getPeriod())
                    .isCloseTo(firstPrincipal, offset(new BigDecimal("0.05"))));
        }

        assertThat(sum(reAgedPeriods, GetLoansLoanIdRepaymentPeriod::getPrincipalOutstanding)).as("Principal outstanding")
                .isEqualByComparingTo(BigDecimal.valueOf(principalOutstanding))
                .isEqualByComparingTo(loan.getSummary().getPrincipalOutstanding());
        assertThat(sum(periods, GetLoansLoanIdRepaymentPeriod::getPrincipalDue)).as("Principal due on the schedule")
                .isEqualByComparingTo(BigDecimal.valueOf(PRINCIPAL));

        BigDecimal chargesOutstanding = sum(reAgedPeriods, GetLoansLoanIdRepaymentPeriod::getFeeChargesOutstanding)
                .add(sum(reAgedPeriods, GetLoansLoanIdRepaymentPeriod::getPenaltyChargesOutstanding));
        assertThat(chargesOutstanding).as("Charges outstanding on the re-aged installments")
                .isEqualByComparingTo(BigDecimal.valueOf(chargeOutstanding));
        assertThat(chargesOutstanding).as("Charges outstanding on the schedule match the loan")
                .isEqualByComparingTo(loan.getSummary().getFeeChargesOutstanding().add(loan.getSummary().getPenaltyChargesOutstanding()));
    }

    /**
     * Reversing a repayment must leave the loan as if the repayment had never been made: the schedule must equal the
     * one of a loan that went through the same steps without it.
     */
    private void assertSameScheduleAs(Long loanId, Long expectedLoanId) {
        assertThat(scheduleOf(loanId)).as("Schedule after the reversal").isEqualTo(scheduleOf(expectedLoanId));
    }

    private List<String> scheduleOf(Long loanId) {
        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        List<String> rows = new ArrayList<>(assertValidSchedule(loan).stream()
                .map(p -> String.format("#%s %s principal %s interest %s fee %s penalty %s outstanding %s", p.getPeriod(), p.getDueDate(),
                        amount(p.getPrincipalDue()), amount(p.getInterestDue()), amount(p.getFeeChargesDue()),
                        amount(p.getPenaltyChargesDue()), amount(p.getTotalOutstandingForPeriod())))
                .toList());
        rows.add("total outstanding " + amount(loan.getSummary().getTotalOutstanding()));
        return rows;
    }

    private static String amount(BigDecimal value) {
        return Objects.requireNonNullElse(value, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_EVEN).toPlainString();
    }

    /**
     * A later write request, and the close of business, must still work on the loan.
     */
    private void assertLoanStaysUsable(Long loanId, String businessDate) {
        executeInlineCOB(loanId);
        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        assertValidSchedule(loan);
        Double payoffAmount = Objects.requireNonNull(getPrepayAmount(loanId, businessDate).getAmount());
        addRepaymentForLoan(loanId, payoffAmount, businessDate);
        assertValidSchedule(getLoanDetails(loanId));
        verifyLoanStatus(getLoanDetails(loanId), GetLoansLoanIdStatus::getClosedObligationsMet);
    }

    /**
     * Checks that each installment number is in the schedule once and that the balance of the loan never goes below
     * zero and ends at zero. Installments left over from an earlier schedule show up as duplicate numbers, and their
     * principal on top of the loan's drives the balance negative.
     */
    private static List<GetLoansLoanIdRepaymentPeriod> assertValidSchedule(GetLoansLoanIdResponse loan) {
        List<GetLoansLoanIdRepaymentPeriod> periods = Objects.requireNonNull(loan.getRepaymentSchedule().getPeriods()).stream()
                .filter(p -> p.getPeriod() != null).toList();
        assertThat(periods.stream().map(GetLoansLoanIdRepaymentPeriod::getPeriod).toList()).as("Installment numbers")
                .doesNotHaveDuplicates();
        periods.forEach(p -> assertThat(p.getPrincipalLoanBalanceOutstanding())
                .as("Balance of the loan after installment %s", p.getPeriod()).isGreaterThanOrEqualTo(BigDecimal.ZERO));
        assertThat(periods.getLast().getPrincipalLoanBalanceOutstanding()).as("Balance of the loan after the last installment")
                .isEqualByComparingTo(BigDecimal.ZERO);
        return periods;
    }

    private GetLoansLoanIdRepaymentPeriod firstReAgedInstallment(Long loanId) {
        return reAgedPeriods(assertValidSchedule(getLoanDetails(loanId)), RE_AGE_LOCAL_DATE).getFirst();
    }

    /**
     * Checks that the installment fee waived is on the installment it was waived on, and that the schedule agrees with
     * the loan on the fees waived and outstanding.
     */
    private void assertInstallmentFeeWaived(Long loanId, Integer installmentNumber, BigDecimal feeDue, BigDecimal feeWaived) {
        assertThat(assertInstallmentFeeWaived(loanId, installmentNumber, feeWaived).getFeeChargesDue())
                .as("Fee due on installment %s", installmentNumber).isEqualByComparingTo(feeDue);
    }

    private GetLoansLoanIdRepaymentPeriod assertInstallmentFeeWaived(Long loanId, Integer installmentNumber, BigDecimal feeWaived) {
        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        List<GetLoansLoanIdRepaymentPeriod> periods = assertValidSchedule(loan);
        GetLoansLoanIdRepaymentPeriod installment = periods.stream().filter(p -> installmentNumber.equals(p.getPeriod())).findFirst()
                .orElseThrow();
        assertThat(installment.getFeeChargesWaived()).as("Fee waived on installment %s", installmentNumber).isEqualByComparingTo(feeWaived);
        assertThat(installment.getFeeChargesOutstanding()).as("Fee outstanding on installment %s", installmentNumber)
                .isEqualByComparingTo(installment.getFeeChargesDue().subtract(feeWaived)).isGreaterThanOrEqualTo(BigDecimal.ZERO);
        assertThat(loan.getSummary().getFeeChargesWaived()).as("Fees waived on the loan").isEqualByComparingTo(feeWaived);
        assertThat(sum(periods, GetLoansLoanIdRepaymentPeriod::getFeeChargesWaived)).as("Fees waived on the schedule")
                .isEqualByComparingTo(feeWaived);
        assertThat(sum(periods, GetLoansLoanIdRepaymentPeriod::getFeeChargesOutstanding)).as("Fees outstanding on the schedule")
                .isEqualByComparingTo(loan.getSummary().getFeeChargesOutstanding());
        return installment;
    }

    /**
     * Checks that the schedule agrees with the loan on the installment fee charged, waived and outstanding, and that
     * the whole installment fee of the loan is on the schedule.
     */
    private void assertScheduleAgreesOnInstallmentFee(Long loanId, BigDecimal feeWaived) {
        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        List<GetLoansLoanIdRepaymentPeriod> periods = assertValidSchedule(loan);
        assertThat(loan.getSummary().getFeeChargesWaived()).as("Fees waived on the loan").isEqualByComparingTo(feeWaived);
        assertThat(sum(periods, GetLoansLoanIdRepaymentPeriod::getFeeChargesWaived)).as("Fees waived on the schedule")
                .isEqualByComparingTo(feeWaived);
        assertThat(sum(periods, GetLoansLoanIdRepaymentPeriod::getFeeChargesDue)).as("Fees due on the schedule")
                .isEqualByComparingTo(loan.getSummary().getFeeChargesCharged()).isEqualByComparingTo(BigDecimal.valueOf(12));
        assertThat(sum(periods, GetLoansLoanIdRepaymentPeriod::getFeeChargesOutstanding)).as("Fees outstanding on the schedule")
                .isEqualByComparingTo(loan.getSummary().getFeeChargesOutstanding());
        periods.forEach(p -> assertThat(p.getFeeChargesOutstanding()).as("Fee outstanding on installment %s", p.getPeriod())
                .isGreaterThanOrEqualTo(BigDecimal.ZERO));
    }

    private static List<GetLoansLoanIdRepaymentPeriod> reAgedPeriods(List<GetLoansLoanIdRepaymentPeriod> periods, LocalDate reAgeDate) {
        return periods.stream().filter(p -> p.getDueDate().isAfter(reAgeDate)).toList();
    }

    private static BigDecimal sum(List<GetLoansLoanIdRepaymentPeriod> periods, Function<GetLoansLoanIdRepaymentPeriod, BigDecimal> amount) {
        return Objects.requireNonNull(periods).stream().filter(p -> p.getPeriod() != null)
                .map(p -> Objects.requireNonNullElse(amount.apply(p), BigDecimal.ZERO)).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
