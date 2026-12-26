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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.function.Consumer;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.client.models.GetLoansLoanIdChargesChargeIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdStatus;
import org.apache.fineract.client.models.GetLoansLoanIdTransactions;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.ChargeRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Test;

/**
 * FINERACT-3006: the overpayment of a progressive loan pays a fee that is added to the loan after the overpaying
 * repayment, as it pays a fee that is due before that repayment. The repayment does not pay the added fee with the
 * amount that it paid for another fee of the same installment. A credit balance refund of the overpayment leaves the
 * fee accounting of the paid fees unchanged.
 */
@Slf4j
public class FeignLoanOverpaidAddFeeTest extends FeignLoanTestBase {

    private static final String DISBURSEMENT_DATE = "01 January 2026";
    private static final String REPAYMENT_DATE = "15 January 2026";
    private static final double PRINCIPAL = 1000.0;
    private static final int NUMBER_OF_REPAYMENTS = 6;
    private static final double INSTALLMENT_FEE = 10.0;
    private static final String[] FEE_DUE_DATES = { "01 February 2026", "01 March 2026", "01 April 2026", "01 May 2026" };
    private static final double REPAYMENT = 1200.0;
    private static final double ADDED_FEE = 1.0;
    // inside the third installment (due 01 April 2026), whose own fee the repayment paid
    private static final String FEE_DATE = "15 March 2026";

    // two different amounts in different installments, so that a wrong balance shows which fee was adjusted
    private static final double FIRST_FEE = 13.0;
    private static final double SECOND_FEE = 7.0;
    private static final double OVERPAYMENT = 80.0;
    private static final double PARTIAL_REFUND = 30.0;
    private static final String REPAYMENT_AND_REFUND_DATE = "05 March 2026";

    /** The repayment paid the fee of the installment that the added fee is due in. */
    @Test
    void feeDueAfterRepaymentInInstallmentWithPaidFee() {
        assertFeePaidFromOverpayment(false, false, FEE_DATE, FEE_DATE, false);
    }

    @Test
    void feeDueAfterRepaymentInInstallmentWithPaidFeeInterestRecalculation() {
        assertFeePaidFromOverpayment(true, false, FEE_DATE, FEE_DATE, false);
    }

    /** With periodic accrual accounting, the journal entries of the replaced repayment must balance. */
    @Test
    void feeDueAfterRepaymentInInstallmentWithPaidFeeAccrualAccounting() {
        assertFeePaidFromOverpayment(false, true, FEE_DATE, FEE_DATE, false);
    }

    @Test
    void feeDueBeforeRepayment() {
        assertFeePaidFromOverpayment(false, false, FEE_DATE, "10 January 2026", false);
    }

    /**
     * The accrual at the loan closure keeps one charge paid-by row for each charge. Thus, the accrual when the fee is
     * added does not adjust the accruals of the other fees.
     */
    @Test
    void feeDueBeforeRepaymentAccrualAccounting() {
        assertFeePaidFromOverpayment(false, true, FEE_DATE, "10 January 2026", false);
    }

    @Test
    void penaltyDueAfterRepayment() {
        assertFeePaidFromOverpayment(false, false, FEE_DATE, FEE_DATE, true);
    }

    @Test
    void feeDueAfterRepaymentInInstallmentWithoutFee() {
        assertFeePaidFromOverpayment(false, false, "15 May 2026", "15 May 2026", false);
    }

    /** A partial refund leaves the loan overpaid, the refund of the rest closes it. */
    @Test
    void feeAccountingAfterPartialAndRemainingCreditBalanceRefund() {
        runWithLoanOverpaidAfterTwoFees(loanId -> {
            makeCreditBalanceRefund(loanId, repayment(PARTIAL_REFUND, REPAYMENT_AND_REFUND_DATE));
            assertFeeAccounting(loanId, GetLoansLoanIdStatus::getOverpaid, OVERPAYMENT - PARTIAL_REFUND);

            makeCreditBalanceRefund(loanId, repayment(OVERPAYMENT - PARTIAL_REFUND, REPAYMENT_AND_REFUND_DATE));
            assertFeeAccounting(loanId, GetLoansLoanIdStatus::getClosedObligationsMet, null);
        });
    }

    @Test
    void feeAccountingAfterFullCreditBalanceRefund() {
        runWithLoanOverpaidAfterTwoFees(loanId -> {
            makeCreditBalanceRefund(loanId, repayment(OVERPAYMENT, REPAYMENT_AND_REFUND_DATE));
            assertFeeAccounting(loanId, GetLoansLoanIdStatus::getClosedObligationsMet, null);
        });
    }

    /**
     * Runs the steps on a loan with periodic accrual accounting that a repayment of both fees and more has overpaid.
     */
    private void runWithLoanOverpaidAfterTwoFees(Consumer<Long> steps) {
        final Long[] ids = new Long[1];
        runAt(DISBURSEMENT_DATE, () -> {
            ids[0] = createDisbursedLoan(false, true);
            addLoanCharge(ids[0], createFee(FIRST_FEE), FEE_DUE_DATES[0], FIRST_FEE);
            addLoanCharge(ids[0], createFee(SECOND_FEE), FEE_DUE_DATES[1], SECOND_FEE);
        });
        runAt(REPAYMENT_AND_REFUND_DATE, () -> {
            addRepayment(ids[0], repayment(PRINCIPAL + FIRST_FEE + SECOND_FEE + OVERPAYMENT, REPAYMENT_AND_REFUND_DATE));
            steps.accept(ids[0]);
        });
    }

    private void assertFeeAccounting(Long loanId, Function<GetLoansLoanIdStatus, Boolean> status, Double overpaid) {
        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        verifyLoanStatus(loan, status);
        assertEquals(overpaid, Utils.getDoubleValue(loan.getTotalOverpaid()), "overpaid amount");
        LocalDate cutoff = Utils.getDateAsLocalDate(REPAYMENT_AND_REFUND_DATE);
        assertEquals(0.0, interimJournalBalance(loanId, getAccounts().getFeeReceivableAccount().getAccountID().longValue(), cutoff, true),
                "Fee Receivable");
        assertEquals(FIRST_FEE + SECOND_FEE, interimJournalBalance(loanId, feeIncomeAccount().getAccountID().longValue(), cutoff, false),
                "fee income");
        assertNoAccrualAdjustment(loan);
    }

    private void assertFeePaidFromOverpayment(boolean interestBearing, boolean accounting, String addedOn, String dueDate,
            boolean penalty) {
        final Long[] ids = new Long[2];
        final BigDecimal[] overpaidBefore = new BigDecimal[1];
        runAt(DISBURSEMENT_DATE, () -> ids[0] = createOverpaidLoanSetup(interestBearing, accounting));
        Long loanId = ids[0];
        runAt(REPAYMENT_DATE, () -> {
            addRepayment(loanId, repayment(REPAYMENT, REPAYMENT_DATE));
            GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            verifyLoanStatus(loan, GetLoansLoanIdStatus::getOverpaid);
            overpaidBefore[0] = loan.getTotalOverpaid();
            log.info("loan {} overpaid by {} after the repayment", loanId, overpaidBefore[0]);
        });
        runAt(addedOn, () -> {
            Long chargeDefinitionId = chargesHelper
                    .createCharge(penalty ? ChargeRequestBuilders.loanSpecifiedDueDatePenalty(ADDED_FEE, "EUR")
                            : ChargeRequestBuilders.loanSpecifiedDueDateFee(ADDED_FEE, "EUR"))
                    .getResourceId();
            ids[1] = addLoanCharge(loanId, chargeDefinitionId, dueDate, ADDED_FEE).getResourceId();
        });

        GetLoansLoanIdResponse loan = getLoanDetails(loanId);
        GetLoansLoanIdChargesChargeIdResponse charge = getLoanCharge(loanId, ids[1]);
        log(loan, charge);
        assertEquals(0.0, charge.getAmountOutstanding(), "the added charge is paid");
        assertEquals(0.0, Utils.getDoubleValue(loan.getSummary().getTotalOutstanding()), "nothing is outstanding");
        assertEquals(overpaidBefore[0].subtract(BigDecimal.valueOf(ADDED_FEE)).doubleValue(), Utils.getDoubleValue(loan.getTotalOverpaid()),
                "the added charge is paid from the overpayment");
        verifyLoanStatus(loan, GetLoansLoanIdStatus::getOverpaid);
        assertNoAccrualAdjustment(loan);
    }

    private void assertNoAccrualAdjustment(GetLoansLoanIdResponse loan) {
        assertTrue(loan.getTransactions().stream().noneMatch(t -> !Boolean.TRUE.equals(t.getManuallyReversed())
                && "loanTransactionType.accrualAdjustment".equals(t.getType().getCode())), "no accrual is adjusted");
    }

    private Long createOverpaidLoanSetup(boolean interestBearing, boolean accounting) {
        Long loanId = createDisbursedLoan(interestBearing, accounting);
        Long feeId = createFee(INSTALLMENT_FEE);
        for (String feeDueDate : FEE_DUE_DATES) {
            addLoanCharge(loanId, feeId, feeDueDate, INSTALLMENT_FEE);
        }
        return loanId;
    }

    private Long createFee(double amount) {
        return chargesHelper.createCharge(ChargeRequestBuilders.loanSpecifiedDueDateFee(amount, "EUR")).getResourceId();
    }

    private Long createDisbursedLoan(boolean interestBearing, boolean accounting) {
        Long clientId = createClient(DISBURSEMENT_DATE);
        PostLoanProductsRequest product = interestBearing ? create4IProgressive() : fourInstallmentsProgressiveWithAdvancedAllocation();
        if (!accounting) {
            product.accountingRule(1).enableAccrualActivityPosting(null);
        }
        Long productId = createLoanProduct(product.numberOfRepayments(NUMBER_OF_REPAYMENTS));
        Long loanId = applyAndApproveProgressiveLoan(clientId, productId, DISBURSEMENT_DATE, PRINCIPAL, interestBearing ? 10.0 : 0.0,
                NUMBER_OF_REPAYMENTS, request -> {
                    if (!interestBearing) {
                        request.interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.SAME_AS_REPAYMENT_PERIOD);
                    }
                });
        disburseLoan(loanId, BigDecimal.valueOf(PRINCIPAL), DISBURSEMENT_DATE);
        return loanId;
    }

    private void log(GetLoansLoanIdResponse loan, GetLoansLoanIdChargesChargeIdResponse charge) {
        log.info("loan {} status={} totalOverpaid={} totalOutstanding={} feeOutstanding={}", loan.getId(), loan.getStatus().getCode(),
                loan.getTotalOverpaid(), loan.getSummary().getTotalOutstanding(), loan.getSummary().getFeeChargesOutstanding());
        log.info("charge {} due={} amount={} amountPaid={} amountOutstanding={}", charge.getId(), charge.getDueDate(), charge.getAmount(),
                charge.getAmountPaid(), charge.getAmountOutstanding());
        for (GetLoansLoanIdTransactions t : loan.getTransactions()) {
            log.info("txn {} {} {} amount={} fee={} penalty={} overpayment={} reversed={}", t.getId(), t.getType().getCode(), t.getDate(),
                    t.getAmount(), t.getFeeChargesPortion(), t.getPenaltyChargesPortion(), t.getOverpaymentPortion(),
                    t.getManuallyReversed());
        }
        for (GetLoansLoanIdRepaymentPeriod p : loan.getRepaymentSchedule().getPeriods()) {
            if (p.getPeriod() != null) {
                log.info("period {} due={} feeDue={} feePaid={} feeOutstanding={} penaltyOutstanding={}", p.getPeriod(), p.getDueDate(),
                        p.getFeeChargesDue(), p.getFeeChargesPaid(), p.getFeeChargesOutstanding(), p.getPenaltyChargesOutstanding());
            }
        }
    }
}
