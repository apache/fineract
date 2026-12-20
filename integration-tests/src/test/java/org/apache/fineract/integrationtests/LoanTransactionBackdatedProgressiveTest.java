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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdTransactions;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsRequest;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsResponse;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@Slf4j
public class LoanTransactionBackdatedProgressiveTest extends FeignLoanTestBase {

    private static final String DATETIME_PATTERN = LoanTestData.DATETIME_PATTERN;
    private static final LocalDate REPAYMENT_DATE = LocalDate.of(2024, 6, 10);
    private static final LocalDate BACKDATED_DATE = LocalDate.of(2024, 6, 5);

    private Long clientId;
    private Long loanProductId;
    private Long loanId;

    @BeforeAll
    public void setupBackdatedProgressiveTest() {
        clientId = createClient();
        loanProductId = createLoanProduct(create4IProgressive());
    }

    @BeforeEach
    public void beforeEach() {
        runAt("01 July 2024", () -> {
            loanId = applyForLoan(applyLP2ProgressiveLoanRequest(clientId, loanProductId, "01 June 2024", 1000.0, 10.0, 4, null));
            approveLoan(loanId, LoanRequestBuilders.approveLoan(1000.0, "01 June 2024"));
            disburseLoan(loanId, BigDecimal.valueOf(250.0), "01 June 2024");
            addRepaymentForLoan(loanId, 100.0, "10 June 2024");
        });
    }

    @Test
    public void testProgressiveBackdatedDisbursement() {
        runAt("01 July 2024", () -> {
            disburseLoan(loanId, BigDecimal.valueOf(250.0), "5 June 2024");

            GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            Assertions.assertEquals(loanDetails.getDisbursementDetails().size(), 2);
        });
    }

    @Test
    public void testProgressiveBackdatedRepayment() {
        runAt("01 July 2024", () -> {
            addRepaymentForLoan(loanId, 100.0, "5 June 2024");

            GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            Assertions.assertTrue(loanDetails.getTransactions().size() >= 2);
        });
    }

    private Stream<Arguments> backdatedCreditTransactions() {
        return Stream.of(Arguments.of("Merchant Issued Refund", (CreditPoster) this::makeMerchantIssuedRefund),
                Arguments.of("Payout Refund", (CreditPoster) this::makePayoutRefund),
                Arguments.of("Goodwill Credit", (CreditPoster) this::makeGoodwillCredit),
                Arguments.of("Interest Payment Waiver", (CreditPoster) this::makeInterestPaymentWaiver));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("backdatedCreditTransactions")
    public void testProgressiveBackdatedCreditTransaction(String transactionType, CreditPoster poster) {
        runAt("01 July 2024", () -> {
            GetLoansLoanIdTransactions repaymentBefore = findActiveRepayment(getLoanDetails(loanId));

            Long creditTransactionId = poster.post(loanId, new PostLoansLoanIdTransactionsRequest().dateFormat(DATETIME_PATTERN)
                    .transactionDate("5 June 2024").locale("en").transactionAmount(100.0)).getResourceId();

            GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            GetLoansLoanIdTransactions creditTransaction = loanDetails.getTransactions().stream()
                    .filter(transaction -> creditTransactionId.equals(transaction.getId())).findFirst().orElseThrow();
            assertEquals(transactionType, creditTransaction.getType().getValue());
            assertEquals(BACKDATED_DATE, creditTransaction.getDate());
            assertEquals(100.0, Utils.getDoubleValue(creditTransaction.getAmount()));
            assertNotEquals(Boolean.TRUE, creditTransaction.getManuallyReversed());

            // The backdated credit lowers the principal before 10 June, so the repayment balance after reprocessing is
            // lower.
            GetLoansLoanIdTransactions repaymentAfter = findActiveRepayment(loanDetails);
            assertEquals(100.0, Utils.getDoubleValue(repaymentAfter.getAmount()));
            assertTrue(Utils.getDoubleValue(repaymentAfter.getOutstandingLoanBalance()) < Utils
                    .getDoubleValue(repaymentBefore.getOutstandingLoanBalance()), "Repayment on 10 June is not reprocessed");
        });
    }

    @FunctionalInterface
    private interface CreditPoster {

        PostLoansLoanIdTransactionsResponse post(Long loanId, PostLoansLoanIdTransactionsRequest request);
    }

    private GetLoansLoanIdTransactions findActiveRepayment(GetLoansLoanIdResponse loanDetails) {
        List<GetLoansLoanIdTransactions> repayments = loanDetails.getTransactions().stream()
                .filter(transaction -> "Repayment".equals(transaction.getType().getValue()))
                .filter(transaction -> REPAYMENT_DATE.equals(transaction.getDate()))
                .filter(transaction -> !Boolean.TRUE.equals(transaction.getManuallyReversed())).toList();
        assertEquals(1, repayments.size(), "Expected one active repayment on 10 June 2024");
        return repayments.get(0);
    }
}
