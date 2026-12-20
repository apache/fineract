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
import java.util.stream.Stream;
import org.apache.fineract.client.models.GetLoansLoanIdStatus;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsRequest;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsResponse;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData.SupportedInterestRefundTypesItem;
import org.apache.fineract.integrationtests.common.accounting.Account;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Adjusting a Merchant Issued Refund, Payout Refund or Goodwill Credit replaces it with a new transaction of the same
 * type and replays the loan. A refund cannot be adjusted when the product calculates an Interest Refund for it.
 */
public class FeignLoanRefundAndGoodwillCreditAdjustmentTest extends FeignLoanTransactionAdjustmentTestBase {

    enum AdjustedTransaction {

        MERCHANT_ISSUED_REFUND("Merchant Issued Refund", SupportedInterestRefundTypesItem.MERCHANT_ISSUED_REFUND,
                SupportedInterestRefundTypesItem.PAYOUT_REFUND), //
        PAYOUT_REFUND("Payout Refund", SupportedInterestRefundTypesItem.PAYOUT_REFUND,
                SupportedInterestRefundTypesItem.MERCHANT_ISSUED_REFUND), //
        GOODWILL_CREDIT("Goodwill Credit", null, null);

        private final String type;
        private final String interestRefundType;
        private final String otherInterestRefundType;

        AdjustedTransaction(String type, String interestRefundType, String otherInterestRefundType) {
            this.type = type;
            this.interestRefundType = interestRefundType;
            this.otherInterestRefundType = otherInterestRefundType;
        }

        boolean isRefund() {
            return interestRefundType != null;
        }
    }

    private static Stream<Arguments> transactionsVariantsAndChanges() {
        return Stream.of(AdjustedTransaction.values()).flatMap(transaction -> loanVariantsAndChanges().map(arguments -> {
            Object[] values = arguments.get();
            return Arguments.of(transaction, values[0], values[1], values[2], values[3], values[4], values[5]);
        }));
    }

    private static Stream<Arguments> transactionsAndVariants() {
        return Stream.of(AdjustedTransaction.values())
                .flatMap(transaction -> Stream.of(LoanVariant.values()).map(variant -> Arguments.of(transaction, variant)));
    }

    @ParameterizedTest(name = "{0} {1}: {2}")
    @MethodSource("transactionsVariantsAndChanges")
    void adjustMatchesDirectPosting(AdjustedTransaction transaction, LoanVariant variant, String change, double originalAmount,
            String originalDate, double newAmount, String newDate) {
        runAt(BUSINESS_DATE, () -> verifyAdjustmentMatchesDirectPosting(variant, transaction.type, poster(transaction), noPreparation(),
                originalAmount, originalDate, newAmount, newDate, twinMode(transaction, variant)));
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("transactionsAndVariants")
    void adjustTransactionToOverpayLoan(AdjustedTransaction transaction, LoanVariant variant) {
        runAt(BUSINESS_DATE, () -> {
            Long loanId = verifyAdjustmentMatchesDirectPosting(variant, transaction.type, poster(transaction), repayDownTo(100.0), 30.0,
                    LATER_DATE, 200.0, LATER_DATE, twinMode(transaction, variant));
            verifyLoanStatus(getLoanDetails(loanId), GetLoansLoanIdStatus::getOverpaid);
        });
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("transactionsAndVariants")
    void adjustTransactionToReopenOverpaidLoan(AdjustedTransaction transaction, LoanVariant variant) {
        runAt(BUSINESS_DATE, () -> {
            Long loanId = verifyAdjustmentMatchesDirectPosting(variant, transaction.type, poster(transaction), repayDownTo(100.0), 200.0,
                    LATER_DATE, 30.0, LATER_DATE, twinMode(transaction, variant));
            verifyLoanStatus(getLoanDetails(loanId), GetLoansLoanIdStatus::getActive);
        });
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = AdjustedTransaction.class, names = { "MERCHANT_ISSUED_REFUND", "PAYOUT_REFUND" })
    void adjustRejectedWhenInterestRefundEnabled(AdjustedTransaction refund) {
        runAt(BUSINESS_DATE, () -> verifyAdjustRejectedWhenInterestRefundEnabled(refund.interestRefundType, refund.type, poster(refund)));
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = AdjustedTransaction.class, names = { "MERCHANT_ISSUED_REFUND", "PAYOUT_REFUND" })
    void adjustAllowedWhenInterestRefundRequestedOnTransactionButNotEnabled(AdjustedTransaction refund) {
        runAt(BUSINESS_DATE, () -> verifyAdjustAllowedWhenInterestRefundRequestedOnTransaction(refund.type,
                (loanId, date, amount) -> post(refund, loanId, request(date, amount).interestRefundCalculation(true))));
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = AdjustedTransaction.class, names = { "MERCHANT_ISSUED_REFUND", "PAYOUT_REFUND" })
    void adjustAllowedWhenInterestRefundEnabledOnlyForOtherType(AdjustedTransaction refund) {
        runAt(BUSINESS_DATE, () -> verifyAdjustAllowedWhenInterestRefundEnabledForOtherType(refund.otherInterestRefundType, refund.type,
                poster(refund)));
    }

    /**
     * A refund posts to the fund source account and a Goodwill Credit to the goodwill expense account.
     */
    @ParameterizedTest(name = "{0}")
    @EnumSource(AdjustedTransaction.class)
    void adjustedTransactionPostsToItsAccount(AdjustedTransaction transaction) {
        double newAmount = transaction.isRefund() ? 60.0 : 150.0;
        runAt(BUSINESS_DATE, () -> {
            Account account = transaction.isRefund() ? getAccounts().getFundSource() : getAccounts().getGoodwillExpenseAccount();
            Long loanId = applyAndApproveProgressiveLoan(client(), zeroInterestProduct(), DISBURSEMENT_DATE, PRINCIPAL, 0.0, 4, null);
            disburseLoan(loanId, BigDecimal.valueOf(PRINCIPAL), DISBURSEMENT_DATE);

            Long originalId = post(transaction, loanId, request(LATER_DATE, 100.0));
            Long newId = adjustTransaction(loanId, originalId, LATER_DATE, newAmount);

            assertReplacedWithSameType(loanId, originalId, newId, transaction.type, newAmount, LATER_DATE);
            verifyTRJournalEntries(originalId, //
                    journalEntry(100.0, account, "DEBIT"), //
                    journalEntry(100.0, getAccounts().getLoansReceivableAccount(), "CREDIT"), //
                    journalEntry(100.0, account, "CREDIT"), //
                    journalEntry(100.0, getAccounts().getLoansReceivableAccount(), "DEBIT"));
            verifyTRJournalEntries(newId, //
                    journalEntry(newAmount, account, "DEBIT"), //
                    journalEntry(newAmount, getAccounts().getLoansReceivableAccount(), "CREDIT"));
        });
    }

    /**
     * On cumulative loans with interest recalculation a refund can only be posted as the latest transaction, so the
     * twin takes a Repayment. A Goodwill Credit has no such limit.
     */
    private static TwinMode twinMode(AdjustedTransaction transaction, LoanVariant variant) {
        return transaction.isRefund() && variant.isCumulativeWithInterestRecalculation() ? TwinMode.REPAYMENT : TwinMode.DIRECT;
    }

    private TransactionPoster poster(AdjustedTransaction transaction) {
        return (loanId, date, amount) -> post(transaction, loanId, request(date, amount));
    }

    private Long post(AdjustedTransaction transaction, Long loanId, PostLoansLoanIdTransactionsRequest request) {
        PostLoansLoanIdTransactionsResponse response = switch (transaction) {
            case MERCHANT_ISSUED_REFUND -> makeMerchantIssuedRefund(loanId, request);
            case PAYOUT_REFUND -> makePayoutRefund(loanId, request);
            case GOODWILL_CREDIT -> makeGoodwillCredit(loanId, request);
        };
        return response.getResourceId();
    }

    private static PostLoansLoanIdTransactionsRequest request(String date, double amount) {
        return new PostLoansLoanIdTransactionsRequest().transactionAmount(amount).transactionDate(date).dateFormat(DATETIME_PATTERN)
                .locale("en");
    }
}
