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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import org.apache.fineract.client.models.GetLoansLoanIdChargesChargeIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdStatus;
import org.apache.fineract.client.models.GetLoansLoanIdSummary;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.junit.jupiter.api.Test;

/**
 * Covers a progressive loan with an installment fee that is re-aged with the default interest handling, which rebuilds
 * the re-aged installments from the interest schedule model.
 *
 * <p>
 * The installment fee is a single loan charge with one installment charge per regular installment. The re-age must
 * spread each installment fee loan charge once, keep the amounts of it that were paid or waived before the re-age, and
 * leave a schedule that agrees with the loan charge on the fee charged, paid, waived and outstanding.
 * </p>
 */
public class FeignLoanDefaultReAgeInstallmentFeeTest extends FeignLoanTestBase {

    private static final String DISBURSEMENT_DATE = "14 April 2026";
    private static final String REPAYMENT_DATE = "20 April 2026";
    private static final String RE_AGE_AFTER_MATURITY_DATE = "22 October 2026";
    private static final String RE_AGE_AFTER_MATURITY_START_DATE = "22 November 2026";
    private static final String RE_AGE_BEFORE_MATURITY_DATE = "20 August 2026";
    private static final String RE_AGE_BEFORE_MATURITY_START_DATE = "20 September 2026";
    private static final double PRINCIPAL = 600.0;
    private static final double EARLY_REPAYMENT = 200.0;
    private static final double INTEREST_RATE = 9.99;
    private static final double INSTALLMENT_FEE = 2.0;
    private static final int NUMBER_OF_REPAYMENTS = 6;
    private static final int RE_AGE_INSTALLMENTS = 3;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern(LoanTestData.DATETIME_PATTERN, Locale.ENGLISH);
    private static final BigDecimal FEE_CHARGED = BigDecimal.valueOf(INSTALLMENT_FEE * NUMBER_OF_REPAYMENTS);

    private Long clientId;
    private Long productId;

    /**
     * The loan is re-aged after maturity, the early repayment paid part of the installment fee.
     */
    @Test
    void defaultReAgeAfterMaturityKeepsInstallmentFee() {
        assertDefaultReAgeKeepsInstallmentFee(RE_AGE_AFTER_MATURITY_DATE, RE_AGE_AFTER_MATURITY_START_DATE);
    }

    /**
     * The loan is re-aged before maturity, so the re-age replaces regular installments that carry the installment fee.
     */
    @Test
    void defaultReAgeBeforeMaturityKeepsInstallmentFee() {
        assertDefaultReAgeKeepsInstallmentFee(RE_AGE_BEFORE_MATURITY_DATE, RE_AGE_BEFORE_MATURITY_START_DATE);
    }

    /**
     * The loan is re-aged before maturity after an early repayment that paid the installment fee of the last
     * installment only: of the installments that the re-age replaces, one has its installment fee paid, the other one
     * outstanding.
     */
    @Test
    void defaultReAgeBeforeMaturityKeepsPaidAndOutstandingInstallmentFee() {
        assertDefaultReAgeKeepsInstallmentFee(RE_AGE_BEFORE_MATURITY_DATE, RE_AGE_BEFORE_MATURITY_START_DATE, 100.0);
    }

    private void assertDefaultReAgeKeepsInstallmentFee(String reAgeDate, String reAgeStartDate) {
        assertDefaultReAgeKeepsInstallmentFee(reAgeDate, reAgeStartDate, EARLY_REPAYMENT);
    }

    private void assertDefaultReAgeKeepsInstallmentFee(String reAgeDate, String reAgeStartDate, double earlyRepayment) {
        runAt(DISBURSEMENT_DATE, () -> {
            Long loanId = createDisbursedLoan();
            addInstallmentFee(loanId);
            Long loanWithoutRepaymentId = createDisbursedLoan();
            addInstallmentFee(loanWithoutRepaymentId);
            Long repaymentId = repayEarly(loanId, earlyRepayment);

            updateBusinessDate(reAgeDate);
            BigDecimal feePaid = assertScheduleAgreesOnInstallmentFee(loanId).getFeeChargesPaid();
            assertThat(feePaid).as("Installment fee paid by the early repayment").isGreaterThan(BigDecimal.ZERO);

            reAgeLoan(loanId, reAgeStartDate);
            reAgeLoan(loanWithoutRepaymentId, reAgeStartDate);

            GetLoansLoanIdSummary summary = assertScheduleAgreesOnInstallmentFee(loanId);
            assertThat(summary.getFeeChargesPaid()).as("Installment fee paid before the re-age").isEqualByComparingTo(feePaid);
            assertThat(reAgedPeriods(loanId, LocalDate.parse(reAgeStartDate, DATE_FORMAT))).as("Re-aged installments")
                    .hasSize(RE_AGE_INSTALLMENTS);
            assertScheduleAgreesOnInstallmentFee(loanWithoutRepaymentId);

            reverseRepayment(loanId, repaymentId, reAgeDate);

            assertThat(assertScheduleAgreesOnInstallmentFee(loanId).getFeeChargesPaid()).as("Installment fee paid after the reversal")
                    .isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(scheduleOf(loanId)).as("Schedule after the reversal").isEqualTo(scheduleOf(loanWithoutRepaymentId));
            assertLoanClosesOnPayOff(loanId, reAgeDate);
            assertLoanClosesOnPayOff(loanWithoutRepaymentId, reAgeDate);
        });
    }

    private Long createDisbursedLoan() {
        if (clientId == null) {
            clientId = createClient(DISBURSEMENT_DATE);
            productId = createLoanProduct(payMonthlyProduct());
        }
        Long loanId = applyAndApproveProgressiveLoan(clientId, productId, DISBURSEMENT_DATE, PRINCIPAL, INTEREST_RATE, NUMBER_OF_REPAYMENTS,
                null);
        disburseLoan(loanId, BigDecimal.valueOf(PRINCIPAL), DISBURSEMENT_DATE);
        verifyLoanStatus(getLoanDetails(loanId), GetLoansLoanIdStatus::getActive);
        return loanId;
    }

    /**
     * Progressive product with daily interest recalculation and no down payment. Repayments are allocated to the LAST
     * installment, so an early repayment pays off the final installments, their installment fee included, first.
     */
    private PostLoanProductsRequest payMonthlyProduct() {
        return customizeProduct(create4IProgressive(), p -> p//
                .numberOfRepayments(NUMBER_OF_REPAYMENTS)//
                .interestRatePerPeriod(INTEREST_RATE)//
                .currencyCode("USD")//
                .enableDownPayment(false)//
                .paymentAllocation(List.of(LoanRequestBuilders.paymentAllocation("DEFAULT", "LAST_INSTALLMENT"))));
    }

    private Long addInstallmentFee(Long loanId) {
        return addLoanCharge(loanId, createInstallmentFeeCharge(INSTALLMENT_FEE), null, INSTALLMENT_FEE).getResourceId();
    }

    private Long repayEarly(Long loanId, double amount) {
        updateBusinessDate(REPAYMENT_DATE);
        return addRepaymentForLoan(loanId, amount, REPAYMENT_DATE);
    }

    private void reAgeLoan(Long loanId, String startDate) {
        reAgeLoan(loanId, LoanTestData.RepaymentFrequencyType.MONTHS_STRING, 1, startDate, RE_AGE_INSTALLMENTS, null);
    }

    /**
     * Checks that the schedule agrees with the installment fee loan charge on the fee charged, paid, waived and
     * outstanding, and that the installment fee is charged once for each regular installment of the loan.
     *
     * @return the summary of the loan
     */
    private GetLoansLoanIdSummary assertScheduleAgreesOnInstallmentFee(Long loanId) {
        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        GetLoansLoanIdSummary summary = Objects.requireNonNull(loan.getSummary());
        List<GetLoansLoanIdRepaymentPeriod> periods = assertValidSchedule(loan);
        List<GetLoansLoanIdChargesChargeIdResponse> loanCharges = getLoanCharges(loanId);
        assertThat(loanCharges).as("Loan charges").hasSize(1);
        GetLoansLoanIdChargesChargeIdResponse loanCharge = loanCharges.getFirst();

        assertThat(BigDecimal.valueOf(loanCharge.getAmount())).as("Installment fee charged").isEqualByComparingTo(FEE_CHARGED);
        assertThat(sum(periods, GetLoansLoanIdRepaymentPeriod::getFeeChargesDue)).as("Fees charged on the schedule")
                .isEqualByComparingTo(BigDecimal.valueOf(loanCharge.getAmount())).isEqualByComparingTo(summary.getFeeChargesCharged());
        assertThat(sum(periods, GetLoansLoanIdRepaymentPeriod::getFeeChargesPaid)).as("Fees paid on the schedule")
                .isEqualByComparingTo(BigDecimal.valueOf(loanCharge.getAmountPaid())).isEqualByComparingTo(summary.getFeeChargesPaid());
        assertThat(sum(periods, GetLoansLoanIdRepaymentPeriod::getFeeChargesWaived)).as("Fees waived on the schedule")
                .isEqualByComparingTo(BigDecimal.valueOf(loanCharge.getAmountWaived())).isEqualByComparingTo(summary.getFeeChargesWaived());
        assertThat(sum(periods, GetLoansLoanIdRepaymentPeriod::getFeeChargesOutstanding)).as("Fees outstanding on the schedule")
                .isEqualByComparingTo(BigDecimal.valueOf(loanCharge.getAmountOutstanding()))
                .isEqualByComparingTo(summary.getFeeChargesOutstanding());
        periods.forEach(p -> assertThat(p.getFeeChargesOutstanding()).as("Fee outstanding on installment %s", p.getPeriod())
                .isGreaterThanOrEqualTo(BigDecimal.ZERO));
        return summary;
    }

    private void assertLoanClosesOnPayOff(Long loanId, String businessDate) {
        executeInlineCOB(loanId);
        assertScheduleAgreesOnInstallmentFee(loanId);
        Double payOffAmount = Objects.requireNonNull(getPrepayAmount(loanId, businessDate).getAmount());
        addRepaymentForLoan(loanId, payOffAmount, businessDate);
        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        assertValidSchedule(loan);
        verifyLoanStatus(loan, GetLoansLoanIdStatus::getClosedObligationsMet);
    }

    /**
     * Checks that each installment number is in the schedule once, and that the balance of the loan never goes below
     * zero and ends at zero.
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
        assertThat(sum(periods, GetLoansLoanIdRepaymentPeriod::getPrincipalDue)).as("Principal due on the schedule")
                .isEqualByComparingTo(BigDecimal.valueOf(PRINCIPAL));
        return periods;
    }

    private List<GetLoansLoanIdRepaymentPeriod> reAgedPeriods(Long loanId, LocalDate firstReAgedDueDate) {
        return assertValidSchedule(getLoanDetails(loanId)).stream().filter(p -> !p.getDueDate().isBefore(firstReAgedDueDate)).toList();
    }

    private List<String> scheduleOf(Long loanId) {
        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        List<String> rows = new ArrayList<>(assertValidSchedule(loan).stream()
                .map(p -> String.format("#%s %s principal %s interest %s fee %s outstanding %s", p.getPeriod(), p.getDueDate(),
                        amount(p.getPrincipalDue()), amount(p.getInterestDue()), amount(p.getFeeChargesDue()),
                        amount(p.getTotalOutstandingForPeriod())))
                .toList());
        rows.add("total outstanding " + amount(loan.getSummary().getTotalOutstanding()));
        return rows;
    }

    private static String amount(BigDecimal value) {
        return Objects.requireNonNullElse(value, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_EVEN).toPlainString();
    }

    private static BigDecimal sum(List<GetLoansLoanIdRepaymentPeriod> periods, Function<GetLoansLoanIdRepaymentPeriod, BigDecimal> amount) {
        return periods.stream().map(p -> Objects.requireNonNullElse(amount.apply(p), BigDecimal.ZERO)).reduce(BigDecimal.ZERO,
                BigDecimal::add);
    }
}
