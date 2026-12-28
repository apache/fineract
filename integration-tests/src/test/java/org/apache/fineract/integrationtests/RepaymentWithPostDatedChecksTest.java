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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentScheduleInstallment;
import org.apache.fineract.client.models.GetLoansLoanIdStatus;
import org.apache.fineract.client.models.GetPostDatedChecks;
import org.apache.fineract.client.models.PaymentTypeCreateRequest;
import org.apache.fineract.client.models.PaymentTypeData;
import org.apache.fineract.client.models.PostLoansLoanIdPostDatedCheckData;
import org.apache.fineract.client.models.PostLoansLoanIdRequest;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsRequest;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsTransactionIdRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.client.models.PostLoansRequestCollateralData;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignCollateralHelper;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.loans.LoanProductTestBuilder;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.junit.jupiter.api.Test;

public class RepaymentWithPostDatedChecksTest extends FeignLoanTestBase {

    private static final String DISBURSAL_DATE = "04 April 2012";
    private static final Double PROPOSED_AMOUNT = 8000.0;
    private static final int NUMBER_OF_INSTALLMENTS = 5;
    private static final Integer PENDING = 0;
    private static final Integer PAID = 2;

    private final DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.US);
    private final FeignCollateralHelper collateralHelper = new FeignCollateralHelper(FineractFeignClientHelper.getFineractFeignClient());

    @Test
    public void testRepaymentWithPostDatedChecks() {
        final Long clientId = createClient();
        assertNotNull(clientId);
        assertEquals(clientId, clientHelper.getClient(clientId).getId(), "ERROR IN CREATING THE CLIENT");

        final Long loanProductId = createLoanProduct(new LoanProductTestBuilder().buildRequest(null));
        assertNotNull(loanProductId, "Could not create Loan Product");

        final Long loanId = applyForLoanApplication(clientId, loanProductId);
        assertNotNull(loanId, "Could not create Loan Account");

        verifyLoanStatus(loanId, LoanStatus.SUBMITTED_AND_PENDING_APPROVAL);

        approveLoan(loanId, LoanRequestBuilders.approveLoan(PROPOSED_AMOUNT, DISBURSAL_DATE));
        verifyLoanStatus(loanId, LoanStatus.APPROVED);

        final List<GetLoansLoanIdRepaymentScheduleInstallment> installmentData = transactionHelper
                .retrieveTransactionTemplate(loanId, "disburse", null, null, null).getLoanRepaymentScheduleInstallments();
        assertNotNull(installmentData, "Empty Installment Data Template");

        final LocalDate firstInstallmentDate = installmentData.get(0).getDate();
        assertNotNull(firstInstallmentDate);
        final String loanRepaymentDate = dateFormatter.format(firstInstallmentDate);
        final BigDecimal firstInstallmentAmount = installmentData.get(0).getAmount();

        final List<PostLoansLoanIdPostDatedCheckData> postDatedChecks = new ArrayList<>();
        for (GetLoansLoanIdRepaymentScheduleInstallment installment : installmentData) {
            postDatedChecks.add(postDatedCheck(installment.getInstallmentId(), installment.getAmount()));
        }
        assertNotNull(postDatedChecks);

        disburseLoan(loanId, new PostLoansLoanIdRequest()//
                .actualDisbursementDate(DISBURSAL_DATE)//
                .transactionAmount(BigDecimal.valueOf(PROPOSED_AMOUNT))//
                .note("DISBURSE NOTE")//
                .postDatedChecks(postDatedChecks)//
                .locale(LoanTestData.LOCALE)//
                .dateFormat(LoanTestData.DATETIME_PATTERN));
        verifyLoanStatus(getLoanDetails(loanId), GetLoansLoanIdStatus::getActive);

        final String name = "PDC";
        final Long paymentTypeId = paymentTypeHelper.createPaymentType(new PaymentTypeCreateRequest().name(name)
                .description(Utils.randomStringGenerator("PDC", 15)).isCashPayment(false).position(1L)).getResourceId();
        assertNotNull(paymentTypeId);
        final PaymentTypeData paymentTypeResponse = paymentTypeHelper.retrievePaymentType(paymentTypeId);
        assertEquals(paymentTypeId, paymentTypeResponse.getId(), "ERROR IN CREATING THE PAYMENT TYPE");
        assertEquals(name, paymentTypeResponse.getName());

        final GetPostDatedChecks postDatedCheck = loanHelper.getPostDatedCheck(loanId, 1);
        assertNotNull(postDatedCheck);
        assertNotNull(postDatedCheck.getAmount());

        makeLoanRepayment(loanId, new PostLoansLoanIdTransactionsRequest()//
                .transactionDate(loanRepaymentDate)//
                .transactionAmount(firstInstallmentAmount.doubleValue())//
                .paymentTypeId(paymentTypeId)//
                .note("Repayment Made!!!")//
                .locale(LoanTestData.LOCALE)//
                .dateFormat(LoanTestData.DATETIME_PATTERN));
    }

    @Test
    public void testPostDatedCheckBecomesPaidWhenItsInstallmentIsRepaid() {
        final Long loanId = disburseLoanWithPostDatedChecks(1);
        verifyPostDatedCheckStatuses(loanId, PENDING, PENDING, PENDING, PENDING, PENDING);

        repay(loanId, 1, amountDue(loanId, 1) / 2);
        verifyPostDatedCheckStatuses(loanId, PENDING, PENDING, PENDING, PENDING, PENDING);

        repay(loanId, 1, amountDue(loanId, 1) / 2);
        verifyPostDatedCheckStatuses(loanId, PAID, PENDING, PENDING, PENDING, PENDING);

        repay(loanId, 3, amountDue(loanId, 2) + amountDue(loanId, 3));
        verifyPostDatedCheckStatuses(loanId, PAID, PAID, PAID, PENDING, PENDING);
    }

    @Test
    public void testPostDatedCheckBecomesPendingAgainWhenTheRepaymentIsUndone() {
        final Long loanId = disburseLoanWithPostDatedChecks(1);
        repay(loanId, 1, amountDue(loanId, 1));
        final Long secondRepaymentId = repay(loanId, 2, amountDue(loanId, 2));
        verifyPostDatedCheckStatuses(loanId, PAID, PAID, PENDING, PENDING, PENDING);

        undoRepayment(loanId, secondRepaymentId, dueDate(loanId, 2));
        verifyPostDatedCheckStatuses(loanId, PAID, PENDING, PENDING, PENDING, PENDING);

        repay(loanId, 2, amountDue(loanId, 2));
        verifyPostDatedCheckStatuses(loanId, PAID, PAID, PENDING, PENDING, PENDING);
    }

    @Test
    public void testPostDatedCheckFollowsTheAdjustedRepaymentAmount() {
        final Long loanId = disburseLoanWithPostDatedChecks(1);
        final double amountDue = amountDue(loanId, 1);
        final Long repaymentId = repay(loanId, 1, amountDue / 2);
        verifyPostDatedCheckStatuses(loanId, PENDING, PENDING, PENDING, PENDING, PENDING);

        final Long adjustedRepaymentId = adjustRepayment(loanId, repaymentId, amountDue);
        verifyPostDatedCheckStatuses(loanId, PAID, PENDING, PENDING, PENDING, PENDING);

        adjustRepayment(loanId, adjustedRepaymentId, amountDue / 2);
        verifyPostDatedCheckStatuses(loanId, PENDING, PENDING, PENDING, PENDING, PENDING);
    }

    @Test
    public void testAllPostDatedChecksOfAnInstallmentBecomePaid() {
        final Long loanId = disburseLoanWithPostDatedChecks(2);

        repay(loanId, 1, amountDue(loanId, 1));

        verifyPostDatedCheckStatuses(loanId, PAID, PAID, PENDING, PENDING, PENDING, PENDING, PENDING, PENDING, PENDING, PENDING);
    }

    /** The backdated repayment pays the first installment, so the earlier repayment now pays the second one. */
    @Test
    public void testPostDatedCheckBecomesPaidWhenABackdatedRepaymentMovesAnEarlierRepayment() {
        final Long loanId = disburseLoanWithPostDatedChecks(1);
        repay(loanId, 2, amountDue(loanId, 1));
        verifyPostDatedCheckStatuses(loanId, PAID, PENDING, PENDING, PENDING, PENDING);

        repay(loanId, 1, amountDue(loanId, 1));

        assertTrue(installment(loanId, 2).getComplete(), "The earlier repayment pays the second installment");
        verifyPostDatedCheckStatuses(loanId, PAID, PAID, PENDING, PENDING, PENDING);
    }

    /** The larger first repayment pays the first installment alone, so the second repayment pays the second one. */
    @Test
    public void testPostDatedCheckBecomesPaidWhenAnAdjustmentMovesALaterRepayment() {
        final Long loanId = disburseLoanWithPostDatedChecks(1);
        final double amountDue = amountDue(loanId, 1);
        final Long firstRepaymentId = repay(loanId, 1, amountDue / 2);
        repay(loanId, 2, amountDue(loanId, 2));
        verifyPostDatedCheckStatuses(loanId, PAID, PENDING, PENDING, PENDING, PENDING);

        adjustRepayment(loanId, firstRepaymentId, amountDue);

        assertTrue(installment(loanId, 2).getComplete(), "The second repayment pays the second installment");
        verifyPostDatedCheckStatuses(loanId, PAID, PAID, PENDING, PENDING, PENDING);
    }

    /** The write-off closes the installments, but nobody paid them. */
    @Test
    public void testRecoveryRepaymentKeepsThePostDatedChecksOfAWrittenOffLoanPending() {
        final Long loanId = disburseLoanWithPostDatedChecks(1);
        repay(loanId, 1, amountDue(loanId, 1));
        writeOffLoan(loanId, dueDate(loanId, 2));
        verifyLoanStatus(loanId, LoanStatus.CLOSED_WRITTEN_OFF);

        transactionHelper.makeRecoveryPayment(loanId, new PostLoansLoanIdTransactionsRequest()//
                .transactionDate(dueDate(loanId, 3))//
                .transactionAmount(100.0)//
                .locale(LoanTestData.LOCALE)//
                .dateFormat(LoanTestData.DATETIME_PATTERN));

        verifyPostDatedCheckStatuses(loanId, PAID, PENDING, PENDING, PENDING, PENDING);
    }

    private Long disburseLoanWithPostDatedChecks(final int checksPerInstallment) {
        final Long clientId = createClient();
        final Long loanProductId = createLoanProduct(new LoanProductTestBuilder().buildRequest(null));
        final Long loanId = applyForLoanApplication(clientId, loanProductId);
        approveLoan(loanId, LoanRequestBuilders.approveLoan(PROPOSED_AMOUNT, DISBURSAL_DATE));

        final List<PostLoansLoanIdPostDatedCheckData> postDatedChecks = new ArrayList<>();
        for (int installmentNumber = 1; installmentNumber <= NUMBER_OF_INSTALLMENTS; installmentNumber++) {
            for (int i = 0; i < checksPerInstallment; i++) {
                postDatedChecks.add(
                        postDatedCheck(installmentNumber, BigDecimal.valueOf(amountDue(loanId, installmentNumber) / checksPerInstallment)));
            }
        }
        disburseLoan(loanId, new PostLoansLoanIdRequest()//
                .actualDisbursementDate(DISBURSAL_DATE)//
                .transactionAmount(BigDecimal.valueOf(PROPOSED_AMOUNT))//
                .postDatedChecks(postDatedChecks)//
                .locale(LoanTestData.LOCALE)//
                .dateFormat(LoanTestData.DATETIME_PATTERN));
        return loanId;
    }

    private Long repay(final Long loanId, final int installmentNumber, final double amount) {
        return makeLoanRepayment(loanId, "repayment", dueDate(loanId, installmentNumber), amount).getResourceId();
    }

    private Long adjustRepayment(final Long loanId, final Long repaymentId, final double amount) {
        return transactionHelper.reverseLoanTransaction(loanId, repaymentId, new PostLoansLoanIdTransactionsTransactionIdRequest()//
                .transactionDate(dueDate(loanId, 1))//
                .transactionAmount(amount)//
                .locale(LoanTestData.LOCALE)//
                .dateFormat(LoanTestData.DATETIME_PATTERN)).getResourceId();
    }

    private double amountDue(final Long loanId, final int installmentNumber) {
        return installment(loanId, installmentNumber).getTotalDueForPeriod().doubleValue();
    }

    private String dueDate(final Long loanId, final int installmentNumber) {
        return dateFormatter.format(installment(loanId, installmentNumber).getDueDate());
    }

    private GetLoansLoanIdRepaymentPeriod installment(final Long loanId, final int installmentNumber) {
        return getLoanDetails(loanId).getRepaymentSchedule().getPeriods().stream()
                .filter(period -> Objects.equals(period.getPeriod(), installmentNumber)).findFirst().orElseThrow();
    }

    private void verifyPostDatedCheckStatuses(final Long loanId, final Integer... expectedStatuses) {
        final List<Integer> statuses = loanHelper.getPostDatedChecks(loanId).stream()
                .sorted(Comparator.comparing(GetPostDatedChecks::getInstallmentId)).map(GetPostDatedChecks::getStatus).toList();
        assertEquals(Arrays.asList(expectedStatuses), statuses, "Statuses of the post dated checks, in installment order");
    }

    private Long applyForLoanApplication(final Long clientId, final Long loanProductId) {
        final Long collateralId = collateralHelper.createCollateralProduct().getResourceId();
        assertNotNull(collateralId);
        final Long clientCollateralId = collateralHelper.createClientCollateral(clientId, collateralId).getResourceId();
        assertNotNull(clientCollateralId);

        final PostLoansRequest application = LoanRequestBuilders
                .applyLoan(clientId, loanProductId, "02 April 2012", PROPOSED_AMOUNT, NUMBER_OF_INSTALLMENTS)//
                .expectedDisbursementDate(DISBURSAL_DATE)//
                .interestRatePerPeriod(BigDecimal.valueOf(2))//
                .interestType(LoanTestData.InterestType.FLAT)//
                .amortizationType(LoanTestData.AmortizationType.EQUAL_PRINCIPAL)//
                .collateral(List.of(new PostLoansRequestCollateralData().clientCollateralId(clientCollateralId).quantity(BigDecimal.ONE)));

        return loanHelper.applyForLoan(application).getLoanId();
    }

    private PostLoansLoanIdPostDatedCheckData postDatedCheck(final Integer installmentId, final BigDecimal amount) {
        return new PostLoansLoanIdPostDatedCheckData()//
                .installmentId(installmentId)//
                .name("AMANA BANK")//
                .amount(amount)//
                .accountNo(900400500621L)//
                .checkNo(Utils.uniqueRandomNumberGenerator(9).longValue());
    }
}
