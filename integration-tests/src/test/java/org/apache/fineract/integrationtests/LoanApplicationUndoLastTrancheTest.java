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
package org.apache.fineract.integrationtests;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.ChargeCreateRequest;
import org.apache.fineract.client.models.GetLoansLoanIdDisbursementDetails;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdStatus;
import org.apache.fineract.client.models.LoanProductChargeData;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansDisbursementData;
import org.apache.fineract.client.models.PostLoansLoanIdChargesChargeIdRequest;
import org.apache.fineract.client.models.PostLoansLoanIdRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.client.models.PostLoansRequestChargeData;
import org.apache.fineract.client.models.PostLoansRequestCollateralData;
import org.apache.fineract.client.models.SavingsAccountData;
import org.apache.fineract.client.models.SavingsAccountTransactionData;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignCollateralHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsTransactionHelper;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.loans.LoanProductTestBuilder;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.junit.jupiter.api.Test;

public class LoanApplicationUndoLastTrancheTest extends FeignLoanTestBase {

    private final FeignCollateralHelper collateralHelper = new FeignCollateralHelper(FineractFeignClientHelper.getFineractFeignClient());
    private final FeignSavingsHelper savingsHelper = new FeignSavingsHelper(FineractFeignClientHelper.getFineractFeignClient());
    private final FeignSavingsTransactionHelper savingsTransactionHelper = new FeignSavingsTransactionHelper(
            FineractFeignClientHelper.getFineractFeignClient());

    @Test
    public void loanApplicationUndoLastTranche() {
        final Double proposedAmount = 5000.0;
        final Double approvalAmount = 2000.0;
        final String approveDate = "01 March 2014";
        final String expectedDisbursementDate = "01 March 2014";
        final String disbursalDate = "01 March 2014";

        final Long clientId = createClient("01 January 2014");

        final Long loanProductId = createLoanProduct(new LoanProductTestBuilder().withInterestTypeAsDecliningBalance().withTranches(true)
                .withInterestCalculationPeriodTypeAsRepaymentPeriod(true).buildRequest(null));

        final List<PostLoansDisbursementData> createTranches = List.of(LoanRequestBuilders.applyTrancheDetail("01 March 2014", 1000.0),
                LoanRequestBuilders.applyTrancheDetail("23 June 2014", 4000.0));

        final Long loanId = applyForLoanApplicationWithTranches(clientId, loanProductId, proposedAmount, 2.0, createTranches);
        verifyLoanStatus(loanId, LoanStatus.SUBMITTED_AND_PENDING_APPROVAL);

        approveLoan(loanId,
                LoanRequestBuilders.approveLoanWithTranches(approvalAmount, approveDate, expectedDisbursementDate,
                        List.of(LoanRequestBuilders.approveTrancheDetail("01 March 2014", 1000.0),
                                LoanRequestBuilders.approveTrancheDetail("23 June 2014", 1000.0)))
                        .note("Approval NOTE"));
        verifyLoanStatus(loanId, LoanStatus.APPROVED);
        verifyLoanStatus(getLoanDetails(loanId), GetLoansLoanIdStatus::getWaitingForDisbursal);

        disburseWithNetDisbursalAmount(loanId, disbursalDate);
        verifyLoanStatus(getLoanDetails(loanId), GetLoansLoanIdStatus::getActive);

        makeRepayment("01 April 2014", 420.0f, loanId);
        makeRepayment("01 May 2014", 412.0f, loanId);
        makeRepayment("01 June 2014", 204.0f, loanId);

        disburseWithNetDisbursalAmount(loanId, "23 June 2014");

        assertEquals(0, BigDecimal.valueOf(1000.0).compareTo(undoLastDisbursal(loanId)));
    }

    @Test
    public void loanApplicationUndoLastTrancheToClose() {
        LocalDate transactionDate = LocalDate.of(2014, 3, 1);
        String operationDate = Utils.dateFormatter.format(transactionDate);

        final Double proposedAmount = 1000.0;

        final Long clientId = createClient("01 January 2014");

        final Long loanProductId = createLoanProduct(new LoanProductTestBuilder().withInterestTypeAsDecliningBalance().withTranches(true)
                .withDisallowExpectedDisbursements(true).withInterestCalculationPeriodTypeAsRepaymentPeriod(true).buildRequest(null));

        final Long loanId = applyForLoanApplicationWithTranches(clientId, loanProductId, proposedAmount, 0.0, List.of());

        approveLoan(loanId, LoanRequestBuilders.approveLoan(proposedAmount, operationDate));
        validateLoanStatus(getLoanDetails(loanId), "loanStatusType.approved");

        loanHelper.disburseLoan(operationDate, loanId, "500");
        GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
        validateLoanStatus(loanDetails, "loanStatusType.active");
        evaluateLoanDisbursementDetails(loanDetails, 1, 500.00);

        transactionDate = transactionDate.plusDays(2);
        operationDate = Utils.dateFormatter.format(transactionDate);
        loanHelper.disburseLoan(operationDate, loanId, "500");
        loanDetails = getLoanDetails(loanId);
        validateLoanStatus(loanDetails, "loanStatusType.active");
        evaluateLoanDisbursementDetails(loanDetails, 2, 1000.00);

        // backdated repayment
        transactionDate = transactionDate.minusDays(1);
        operationDate = Utils.dateFormatter.format(transactionDate);
        assertNotNull(makeLoanRepayment(loanId, LoanRequestBuilders.repayLoan(500.00, operationDate)));

        loanDetails = getLoanDetails(loanId);
        validateLoanStatus(loanDetails, "loanStatusType.active");
        evaluateLoanDisbursementDetails(loanDetails, 2, 1000.00);
        validateLoanTotalOutstandingBalance(loanDetails, 500.00);

        undoLastDisbursal(loanId);

        loanDetails = getLoanDetails(loanId);
        validateLoanStatus(loanDetails, "loanStatusType.closed.obligations.met");
        validateLoanTotalOutstandingBalance(loanDetails, 0.00);
    }

    @Test
    public void loanApplicationUndoLastTrancheWithSameDate() {
        final Double proposedAmount = 5000.0;
        final String approveDate = "01 March 2014";
        final String disbursalDate = "01 March 2014";

        final Long clientId = createClient("01 January 2014");

        final Long loanProductId = createLoanProduct(new LoanProductTestBuilder().withInterestTypeAsDecliningBalance().withTranches(true)
                .withDisallowExpectedDisbursements(true).withInterestCalculationPeriodTypeAsRepaymentPeriod(true).buildRequest(null));

        final Long loanId = applyForLoanApplicationWithTranches(clientId, loanProductId, proposedAmount, 0.0, List.of());

        approveLoan(loanId, LoanRequestBuilders.approveLoan(proposedAmount, approveDate));
        validateLoanStatus(getLoanDetails(loanId), "loanStatusType.approved");

        loanHelper.disburseLoan(disbursalDate, loanId, "1000");
        GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
        validateLoanStatus(loanDetails, "loanStatusType.active");
        evaluateLoanDisbursementDetails(loanDetails, 1, 1000.00);

        loanHelper.disburseLoan(disbursalDate, loanId, "2000");
        loanDetails = getLoanDetails(loanId);
        validateLoanStatus(loanDetails, "loanStatusType.active");
        evaluateLoanDisbursementDetails(loanDetails, 2, 3000.00);

        undoLastDisbursal(loanId);

        loanDetails = getLoanDetails(loanId);
        validateLoanStatus(loanDetails, "loanStatusType.active");
        evaluateLoanDisbursementDetails(loanDetails, 1, 1000.00);
        validateLoanTotalOutstandingBalance(loanDetails, 1000.00);
    }

    @Test
    public void loanApplicationUndoLastTrancheToSavings() {
        final String approveDate = "01 March 2014";
        final String firstDisbursalDate = "01 March 2014";
        final String secondDisbursalDate = "05 March 2014";

        final Long clientId = createClient("01 January 2014");
        final Long savingsId = openSavingsAccount(clientId, null, approveDate).longValue();

        final Long loanProductId = createLoanProduct(new LoanProductTestBuilder().withInterestTypeAsDecliningBalance().withTranches(true)
                .withDisallowExpectedDisbursements(true).withInterestCalculationPeriodTypeAsRepaymentPeriod(true).buildRequest(null));

        final Long loanId = applyForLoanApplicationWithTranches(clientId, loanProductId, 1000.0, 0.0, List.of(), savingsId);
        approveLoan(loanId, LoanRequestBuilders.approveLoan(1000.0, approveDate));

        disburseToSavings(loanId, LoanRequestBuilders.disburseLoan(600.0, firstDisbursalDate));
        assertSavingsBalance(savingsId, 600.0);

        disburseToSavings(loanId, LoanRequestBuilders.disburseLoan(400.0, secondDisbursalDate));
        assertSavingsBalance(savingsId, 1000.0);

        assertEquals(0, BigDecimal.valueOf(600.0).compareTo(undoLastDisbursal(loanId)));

        final GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
        validateLoanStatus(loanDetails, "loanStatusType.active");
        evaluateLoanDisbursementDetails(loanDetails, 1, 600.00);
        validateLoanTotalOutstandingBalance(loanDetails, 600.00);

        final SavingsAccountData savingsDetails = savingsHelper.getSavingsDetails(savingsId);
        assertEquals(0, BigDecimal.valueOf(600.0).compareTo(savingsDetails.getSummary().getAccountBalance()));
        final List<SavingsAccountTransactionData> transactions = savingsDetails.getTransactions();
        assertNotNull(transactions);
        assertEquals(2, transactions.size());
        final SavingsAccountTransactionData secondTrancheDeposit = transactions.stream()
                .filter(tx -> tx.getAmount() != null && BigDecimal.valueOf(400.0).compareTo(tx.getAmount()) == 0).findFirst().orElseThrow();
        final SavingsAccountTransactionData firstTrancheDeposit = transactions.stream()
                .filter(tx -> tx.getAmount() != null && BigDecimal.valueOf(600.0).compareTo(tx.getAmount()) == 0).findFirst().orElseThrow();
        assertTrue(Boolean.TRUE.equals(secondTrancheDeposit.getReversed()));
        assertFalse(Boolean.TRUE.equals(firstTrancheDeposit.getReversed()));
    }

    @Test
    public void loanApplicationUndoLastTrancheToSavingsFailsWhenSavingsBalanceInsufficient() {
        final String approveDate = "01 March 2014";
        final String firstDisbursalDate = "01 March 2014";
        final String secondDisbursalDate = "05 March 2014";
        final String withdrawalDate = "06 March 2014";

        final Long clientId = createClient("01 January 2014");
        final Long savingsId = openSavingsAccount(clientId, null, approveDate).longValue();

        final Long loanProductId = createLoanProduct(new LoanProductTestBuilder().withInterestTypeAsDecliningBalance().withTranches(true)
                .withDisallowExpectedDisbursements(true).withInterestCalculationPeriodTypeAsRepaymentPeriod(true).buildRequest(null));

        final Long loanId = applyForLoanApplicationWithTranches(clientId, loanProductId, 1000.0, 0.0, List.of(), savingsId);
        approveLoan(loanId, LoanRequestBuilders.approveLoan(1000.0, approveDate));

        disburseToSavings(loanId, LoanRequestBuilders.disburseLoan(600.0, firstDisbursalDate));
        disburseToSavings(loanId, LoanRequestBuilders.disburseLoan(400.0, secondDisbursalDate));
        assertSavingsBalance(savingsId, 1000.0);

        savingsTransactionHelper.withdraw(savingsId, "800", withdrawalDate);
        assertSavingsBalance(savingsId, 200.0);

        final CallFailedRuntimeException exception = fail(
                () -> FineractFeignClientHelper.getFineractFeignClient().loans().handleCommandsLoan(loanId,
                        new PostLoansLoanIdRequest().note("UNDO LAST DISBURSAL"), Map.of("command", "undolastdisbursal")));
        assertEquals(400, exception.getStatus());
        assertErrorGlobalisationCode(exception, "validation.msg.savingsaccount.undotransaction.results.in.balance.going.negative");

        final GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
        validateLoanStatus(loanDetails, "loanStatusType.active");
        evaluateLoanDisbursementDetails(loanDetails, 2, 1000.00);
        validateLoanTotalOutstandingBalance(loanDetails, 1000.00);

        final SavingsAccountData savingsDetails = savingsHelper.getSavingsDetails(savingsId);
        assertEquals(0, BigDecimal.valueOf(200.0).compareTo(savingsDetails.getSummary().getAccountBalance()));
        final List<SavingsAccountTransactionData> transactions = savingsDetails.getTransactions();
        assertNotNull(transactions);
        final SavingsAccountTransactionData secondTrancheDeposit = transactions.stream()
                .filter(tx -> tx.getAmount() != null && BigDecimal.valueOf(400.0).compareTo(tx.getAmount()) == 0).findFirst().orElseThrow();
        assertFalse(Boolean.TRUE.equals(secondTrancheDeposit.getReversed()));
    }

    private void assertSavingsBalance(final Long savingsId, final Double expectedBalance) {
        final BigDecimal actualBalance = savingsHelper.getSavingsDetails(savingsId).getSummary().getAccountBalance();
        assertEquals(0, BigDecimal.valueOf(expectedBalance).compareTo(actualBalance));
    }

    @Test
    public void loanApplicationUndoLastTrancheKeepsRepaymentOnTheSameDate() {
        final Long loanId = createLoanWithTwoTranchesAndRepayment("03 March 2014", 100.00);

        undoLastDisbursal(loanId);

        final GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
        validateLoanStatus(loanDetails, "loanStatusType.active");
        evaluateLoanDisbursementDetails(loanDetails, 1, 500.00);
        assertThat(loanDetails.getSummary().getPrincipalPaid()).isEqualByComparingTo("100");
        validateLoanTotalOutstandingBalance(loanDetails, 400.00);
    }

    @Test
    public void loanApplicationUndoLastTrancheKeepsRepaymentAfterTheLastTranche() {
        final Long loanId = createLoanWithTwoTranchesAndRepayment("05 March 2014", 100.00);

        undoLastDisbursal(loanId);

        final GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
        validateLoanStatus(loanDetails, "loanStatusType.active");
        evaluateLoanDisbursementDetails(loanDetails, 1, 500.00);
        assertThat(loanDetails.getSummary().getPrincipalPaid()).isEqualByComparingTo("100");
        validateLoanTotalOutstandingBalance(loanDetails, 400.00);
    }

    @Test
    public void loanApplicationUndoLastTrancheWithRepaymentAboveRemainingPrincipalOverpaysTheLoan() {
        final Long loanId = createLoanWithTwoTranchesAndRepayment("05 March 2014", 700.00);

        undoLastDisbursal(loanId);

        final GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
        validateLoanStatus(loanDetails, "loanStatusType.overpaid");
        evaluateLoanDisbursementDetails(loanDetails, 1, 500.00);
        assertThat(loanDetails.getTotalOverpaid()).isEqualByComparingTo("200");
        validateLoanTotalOutstandingBalance(loanDetails, 0.00);
    }

    @Test
    public void loanApplicationUndoLastTrancheWithInterestRecalculationMatchesLoanWithoutThatTranche() {
        runAt("20 January 2026", () -> {
            final Long clientId = createClient("01 January 2026");
            final Long loanProductId = createLoanProduct(fourInstallmentsCumulativeWithInterestRecalculation()
                    .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY).multiDisburseLoan(true)
                    .maxTrancheCount(3).outstandingLoanBalance(10000.0).disallowExpectedDisbursements(true));
            final Long controlLoanId = createCumulativeLoanWithFirstTranche(clientId, loanProductId);
            final Long loanId = createCumulativeLoanWithFirstTranche(clientId, loanProductId);
            disburseLoan(loanId, LoanRequestBuilders.disburseLoan(1000.0, "15 January 2026"));
            makeLoanRepayment(controlLoanId, LoanRequestBuilders.repayLoan(200.00, "20 January 2026"));
            makeLoanRepayment(loanId, LoanRequestBuilders.repayLoan(200.00, "20 January 2026"));

            undoLastDisbursal(loanId);

            assertSameBalancesAndSchedule(getLoanDetails(controlLoanId), getLoanDetails(loanId));
        });
    }

    @Test
    public void loanApplicationUndoLastTrancheWithRepaymentAfterTheFirstDueDateMatchesLoanWithoutThatTranche() {
        final Long[] loanIds = new Long[2];
        runAt("01 January 2026", () -> {
            final Long clientId = createClient("01 January 2026");
            final Long loanProductId = createLoanProduct(fourInstallmentsCumulativeWithInterestRecalculation()
                    .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY).multiDisburseLoan(true)
                    .maxTrancheCount(3).outstandingLoanBalance(10000.0).disallowExpectedDisbursements(true));
            loanIds[0] = createCumulativeLoanWithFirstTranche(clientId, loanProductId);
            loanIds[1] = createCumulativeLoanWithFirstTranche(clientId, loanProductId);
        });
        runAt("15 January 2026", () -> disburseLoan(loanIds[1], LoanRequestBuilders.disburseLoan(1000.0, "15 January 2026")));
        runAt("10 February 2026", () -> {
            makeLoanRepayment(loanIds[0], LoanRequestBuilders.repayLoan(300.00, "10 February 2026"));
            makeLoanRepayment(loanIds[1], LoanRequestBuilders.repayLoan(300.00, "10 February 2026"));

            undoLastDisbursal(loanIds[1]);

            assertSameBalancesAndSchedule(getLoanDetails(loanIds[0]), getLoanDetails(loanIds[1]));
        });
    }

    @Test
    public void loanApplicationUndoLastTrancheDisbursedAfterADueDateMatchesLoanWithoutThatTranche() {
        final Long[] loanIds = new Long[2];
        runAt("01 January 2026", () -> {
            final Long clientId = createClient("01 January 2026");
            final Long loanProductId = createLoanProduct(fourInstallmentsCumulativeWithInterestRecalculation()
                    .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY).multiDisburseLoan(true)
                    .maxTrancheCount(3).outstandingLoanBalance(10000.0).disallowExpectedDisbursements(true));
            loanIds[0] = createCumulativeLoanWithFirstTranche(clientId, loanProductId);
            loanIds[1] = createCumulativeLoanWithFirstTranche(clientId, loanProductId);
        });
        runAt("10 February 2026", () -> {
            makeLoanRepayment(loanIds[0], LoanRequestBuilders.repayLoan(300.00, "10 February 2026"));
            makeLoanRepayment(loanIds[1], LoanRequestBuilders.repayLoan(300.00, "10 February 2026"));
        });
        runAt("15 February 2026", () -> disburseLoan(loanIds[1], LoanRequestBuilders.disburseLoan(1000.0, "15 February 2026")));
        runAt("20 February 2026", () -> {
            undoLastDisbursal(loanIds[1]);

            assertSameBalancesAndSchedule(getLoanDetails(loanIds[0]), getLoanDetails(loanIds[1]));
        });
    }

    @Test
    public void loanApplicationUndoLastTrancheReversesTheWaiverOfItsDownPaymentFee() {
        runAt("10 March 2023", () -> {
            final Long loanId = createLoanWithTwoTranchesAndDownPaymentFees();
            final Long lastTrancheFeeId = getLoanDetails(loanId).getCharges().stream()
                    .filter(charge -> LocalDate.of(2023, 3, 10).equals(charge.getDueDate())).findFirst().orElseThrow().getId();
            waiveLoanCharge(loanId, lastTrancheFeeId, new PostLoansLoanIdChargesChargeIdRequest());
            assertThat(getLoanDetails(loanId).getSummary().getFeeChargesWaived()).isEqualByComparingTo("10");

            undoLastDisbursal(loanId);

            final GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            evaluateLoanDisbursementDetails(loanDetails, 1, 600.00);
            assertThat(loanDetails.getSummary().getFeeChargesWaived()).isEqualByComparingTo("0");
            assertThat(loanDetails.getSummary().getFeeChargesOutstanding()).isEqualByComparingTo("10");
            validateLoanTotalOutstandingBalance(loanDetails, 610.00);
            verifyTransactions(loanId, transaction(600.0, "Disbursement", "01 March 2023"));
        });
    }

    @Test
    public void loanApplicationUndoLastTrancheKeepsThePaidFeeOfAnotherTrancheDisbursedOnTheSameDate() {
        final Long clientId = createClient("01 January 2014");
        final Long loanProductId = createLoanProduct(new LoanProductTestBuilder().withInterestTypeAsDecliningBalance().withTranches(true)
                .withInterestCalculationPeriodTypeAsRepaymentPeriod(true).buildRequest(null));
        final Long loanId = applyForLoanApplicationWithTranches(clientId, loanProductId, 1000.0, 0.0,
                List.of(LoanRequestBuilders.applyTrancheDetail("01 March 2014", 600.0),
                        LoanRequestBuilders.applyTrancheDetail("05 March 2014", 400.0)));
        final Long trancheFeeId = chargesHelper.createCharge(loanCharge("Tranche fee", 12, 5, 1.0)).getResourceId();
        addLoanCharge(loanId, trancheFeeId, "01 March 2014", 1.0);
        approveLoan(loanId,
                LoanRequestBuilders.approveLoanWithTranches(1000.0, "01 March 2014", "01 March 2014",
                        List.of(LoanRequestBuilders.approveTrancheDetail("01 March 2014", 600.0),
                                LoanRequestBuilders.approveTrancheDetail("05 March 2014", 400.0))));
        disburseWithNetDisbursalAmount(loanId, "05 March 2014");
        disburseWithNetDisbursalAmount(loanId, "05 March 2014");
        assertThat(paidFeeOfAmount(loanId, "6")).isEqualByComparingTo("6");
        assertThat(paidFeeOfAmount(loanId, "4")).isEqualByComparingTo("4");

        undoLastDisbursal(loanId);

        final GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
        assertThat(loanDetails.getSummary().getPrincipalDisbursed()).isEqualByComparingTo("600");
        assertEquals(1, loanDetails.getCharges().size());
        assertThat(paidFeeOfAmount(loanId, "6")).isEqualByComparingTo("6");
        assertThat(loanDetails.getSummary().getFeeChargesPaid()).isEqualByComparingTo("6");
        assertThat(loanDetails.getSummary().getFeeChargesOutstanding()).isEqualByComparingTo("0");
    }

    private BigDecimal paidFeeOfAmount(final Long loanId, final String amount) {
        return getLoanDetails(loanId).getCharges().stream().filter(charge -> charge.getAmount().compareTo(new BigDecimal(amount)) == 0)
                .findFirst().orElseThrow().getAmountPaid();
    }

    private Long createLoanWithTwoTranchesAndDownPaymentFees() {
        final Long clientId = createClient("01 January 2023");
        final Long feeId = chargesHelper.createCharge(loanCharge("Down payment fee", 17, 1, 10.0)).getResourceId();
        final PostLoanProductsRequest product = createOnePeriod30DaysLongNoInterestPeriodicAccrualProduct()//
                .loanScheduleType("PROGRESSIVE")//
                .loanScheduleProcessingType("HORIZONTAL")//
                .transactionProcessingStrategyCode(LoanTestData.TransactionProcessingStrategyCode.ADVANCED_PAYMENT_ALLOCATION_STRATEGY)//
                .paymentAllocation(List.of(LoanRequestBuilders.defaultPaymentAllocation()))//
                .multiDisburseLoan(true)//
                .numberOfRepayments(3)//
                .repaymentEvery(15)//
                .enableDownPayment(true)//
                .disbursedAmountPercentageForDownPayment(BigDecimal.valueOf(25))//
                .enableAutoRepaymentForDownPayment(false)//
                .charges(List.of(new LoanProductChargeData().id(feeId)));
        final Long loanId = applyForLoan(applyLoanRequest(clientId, createLoanProduct(product), "01 March 2023", 1000.0, 3,
                request -> request.repaymentEvery(15).loanTermFrequency(45)
                        .charges(List.of(new PostLoansRequestChargeData().chargeId(feeId).amount(BigDecimal.TEN)))
                        .transactionProcessingStrategyCode(
                                LoanTestData.TransactionProcessingStrategyCode.ADVANCED_PAYMENT_ALLOCATION_STRATEGY)));
        approveLoan(loanId, LoanRequestBuilders.approveLoan(1000.0, "01 March 2023"));
        disburseLoan(loanId, LoanRequestBuilders.disburseLoan(600.0, "01 March 2023"));
        disburseLoan(loanId, LoanRequestBuilders.disburseLoan(400.0, "10 March 2023"));
        return loanId;
    }

    private static ChargeCreateRequest loanCharge(final String name, final int timeType, final int calculationType, final double amount) {
        return new ChargeCreateRequest().name(name + " " + UUID.randomUUID()).chargeAppliesTo(1).chargeTimeType(timeType)
                .chargeCalculationType(calculationType).chargePaymentMode(0).amount(amount).currencyCode("USD").locale("en").active(true)
                .penalty(false);
    }

    private Long createLoanWithTwoTranchesAndRepayment(final String repaymentDate, final Double repaymentAmount) {
        final String firstDisbursalDate = "01 March 2014";
        final Long clientId = createClient("01 January 2014");
        final Long loanProductId = createLoanProduct(new LoanProductTestBuilder().withInterestTypeAsDecliningBalance().withTranches(true)
                .withDisallowExpectedDisbursements(true).withInterestCalculationPeriodTypeAsRepaymentPeriod(true).buildRequest(null));
        final Long loanId = applyForLoanApplicationWithTranches(clientId, loanProductId, 1000.0, 0.0, List.of());

        approveLoan(loanId, LoanRequestBuilders.approveLoan(1000.0, firstDisbursalDate));
        loanHelper.disburseLoan(firstDisbursalDate, loanId, "500");
        loanHelper.disburseLoan("03 March 2014", loanId, "500");
        assertNotNull(makeLoanRepayment(loanId, LoanRequestBuilders.repayLoan(repaymentAmount, repaymentDate)));
        return loanId;
    }

    private Long createCumulativeLoanWithFirstTranche(final Long clientId, final Long loanProductId) {
        final Long loanId = applyForLoan(
                LoanRequestBuilders.applyCumulativeLoan(clientId, loanProductId, "01 January 2026", 2000.0, 4, 12.0)
                        .maxOutstandingLoanBalance(BigDecimal.valueOf(10000)));
        approveLoan(loanId, LoanRequestBuilders.approveLoan(2000.0, "01 January 2026"));
        disburseLoan(loanId, LoanRequestBuilders.disburseLoan(1000.0, "01 January 2026"));
        return loanId;
    }

    private void assertSameBalancesAndSchedule(final GetLoansLoanIdResponse expected, final GetLoansLoanIdResponse actual) {
        assertThat(actual.getSummary().getPrincipalDisbursed()).isEqualByComparingTo(expected.getSummary().getPrincipalDisbursed());
        assertThat(actual.getSummary().getPrincipalPaid()).isEqualByComparingTo(expected.getSummary().getPrincipalPaid());
        assertThat(actual.getSummary().getInterestPaid()).isEqualByComparingTo(expected.getSummary().getInterestPaid());
        assertThat(actual.getSummary().getInterestCharged()).isEqualByComparingTo(expected.getSummary().getInterestCharged());
        assertThat(actual.getSummary().getTotalOutstanding()).isEqualByComparingTo(expected.getSummary().getTotalOutstanding());

        final List<GetLoansLoanIdRepaymentPeriod> expectedPeriods = installments(expected);
        final List<GetLoansLoanIdRepaymentPeriod> actualPeriods = installments(actual);
        assertEquals(expectedPeriods.size(), actualPeriods.size());
        for (int i = 0; i < expectedPeriods.size(); i++) {
            assertEquals(expectedPeriods.get(i).getDueDate(), actualPeriods.get(i).getDueDate());
            assertThat(actualPeriods.get(i).getPrincipalDue()).isEqualByComparingTo(expectedPeriods.get(i).getPrincipalDue());
            assertThat(actualPeriods.get(i).getInterestDue()).isEqualByComparingTo(expectedPeriods.get(i).getInterestDue());
        }
    }

    private static List<GetLoansLoanIdRepaymentPeriod> installments(final GetLoansLoanIdResponse loanDetails) {
        return loanDetails.getRepaymentSchedule().getPeriods().stream().filter(period -> period.getPeriod() != null).toList();
    }

    private BigDecimal undoLastDisbursal(final Long loanId) {
        return loanHelper.undoLastDisbursement(loanId, new PostLoansLoanIdRequest().note("UNDO LAST DISBURSAL")).getChanges()
                .getDisbursedAmount();
    }

    private void disburseWithNetDisbursalAmount(final Long loanId, final String disbursalDate) {
        disburseLoan(loanId, new PostLoansLoanIdRequest()//
                .actualDisbursementDate(disbursalDate)//
                .netDisbursalAmount(getLoanDetails(loanId).getNetDisbursalAmount())//
                .note("DISBURSE NOTE")//
                .locale(LoanTestData.LOCALE)//
                .dateFormat(LoanTestData.DATETIME_PATTERN));
    }

    private void evaluateLoanDisbursementDetails(final GetLoansLoanIdResponse loanDetails, final int numItems,
            final Double amountExpected) {
        assertEquals(numItems, loanDetails.getDisbursementDetails().size());
        BigDecimal total = BigDecimal.ZERO;
        for (GetLoansLoanIdDisbursementDetails disbursementDetails : loanDetails.getDisbursementDetails()) {
            total = total.add(disbursementDetails.getPrincipal());
        }
        assertEquals(0, BigDecimal.valueOf(amountExpected).compareTo(total));
    }

    private void validateLoanTotalOutstandingBalance(final GetLoansLoanIdResponse loanDetails, final Double amountExpected) {
        assertEquals(0, BigDecimal.valueOf(amountExpected).compareTo(loanDetails.getSummary().getTotalOutstanding()));
    }

    private Long applyForLoanApplicationWithTranches(final Long clientId, final Long loanProductId, final Double principal,
            final Double interestRate, final List<PostLoansDisbursementData> tranches) {
        return applyForLoanApplicationWithTranches(clientId, loanProductId, principal, interestRate, tranches, null);
    }

    private Long applyForLoanApplicationWithTranches(final Long clientId, final Long loanProductId, final Double principal,
            final Double interestRate, final List<PostLoansDisbursementData> tranches, final Long linkAccountId) {
        final Long collateralId = collateralHelper.createCollateralProduct().getResourceId();
        assertNotNull(collateralId);
        final Long clientCollateralId = collateralHelper.createClientCollateral(clientId, collateralId).getResourceId();
        assertNotNull(clientCollateralId);

        final PostLoansRequest application = LoanRequestBuilders.applyLoan(clientId, loanProductId, "01 March 2014", principal, 5)//
                .interestRatePerPeriod(BigDecimal.valueOf(interestRate))//
                .amortizationType(LoanTestData.AmortizationType.EQUAL_PRINCIPAL)//
                .maxOutstandingLoanBalance(BigDecimal.valueOf(36000))//
                .collateral(List.of(new PostLoansRequestCollateralData().clientCollateralId(clientCollateralId).quantity(BigDecimal.ONE)));

        if (linkAccountId != null) {
            application.linkAccountId(linkAccountId);
        }
        if (!tranches.isEmpty()) {
            application.disbursementData(tranches).fixedEmiAmount(BigDecimal.valueOf(10000));
        }

        return loanHelper.applyForLoan(application).getLoanId();
    }
}
