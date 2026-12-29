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

import static org.apache.fineract.integrationtests.client.feign.helpers.FeignWorkingCapitalLoanHelper.assertEqualBigDecimal;
import static org.apache.fineract.integrationtests.client.feign.helpers.FeignWorkingCapitalLoanHelper.findCharge;
import static org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductTestBuilder.principalOnlyChargebackRule;
import static org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductTestBuilder.ruleBasedChargebackRule;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.client.feign.util.FeignCalls;
import org.apache.fineract.client.models.GetBalance;
import org.apache.fineract.client.models.GetJournalEntriesTransactionIdResponse;
import org.apache.fineract.client.models.GetWorkingCapitalLoanTransactionIdResponse;
import org.apache.fineract.client.models.JournalEntryTransactionItem;
import org.apache.fineract.client.models.PostWorkingCapitalLoanProductsRequest.AccountingRuleEnum;
import org.apache.fineract.client.models.ProjectedAmortizationSchedulePaymentData;
import org.apache.fineract.client.models.WorkingCapitalLoanBreachScheduleData;
import org.apache.fineract.client.models.WorkingCapitalLoanChargeData;
import org.apache.fineract.client.models.WorkingCapitalLoanDelinquencyRangeScheduleData;
import org.apache.fineract.integrationtests.client.feign.FeignWorkingCapitalTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignJournalEntryHelper;
import org.apache.fineract.integrationtests.client.feign.modules.WorkingCapitalLoanRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.accounting.Account;
import org.apache.fineract.integrationtests.common.workingcapitalloan.WorkingCapitalLoanDelinquencyRangeScheduleHelper;
import org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductTestBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * A RULE_BASED chargeback takes back the penalties, fees and principal that the repayment paid. The fees and penalties
 * are due again on their original charges. The income of a charge is recognized one time only.
 */
public class FeignWorkingCapitalLoanRuleBasedChargebackTest extends FeignWorkingCapitalTestBase {

    private static final String START = "2026-01-01";
    private static final String START_DATE = "01 January 2026";
    private static final String RULE_BASED = "RULE_BASED";
    private static final int FLAT_MINIMUM_PAYMENT = 2;
    private static final String ACCRUAL = "loanTransactionType.accrual";
    private static final String AMORTIZATION = "loanTransactionType.discountFeeAmortization";
    private static final String AMORTIZATION_ADJUSTMENT = "loanTransactionType.discountFeeAmortizationAdjustment";

    private static FeignJournalEntryHelper journalHelper;
    private static Account fundSource;
    private static Account loanPortfolio;
    private static Account transfersSuspense;
    private static Account discountFeeIncome;
    private static Account feesReceivable;
    private static Account penaltiesReceivable;
    private static Account feeIncome;
    private static Account penaltyIncome;
    private static Account recoveryIncome;
    private static Account writeOffExpense;
    private static Account overpaymentLiability;
    private static Account deferredIncome;

    @BeforeAll
    static void createAccounts() {
        journalHelper = new FeignJournalEntryHelper(FineractFeignClientHelper.getFineractFeignClient());
        final FeignAccountHelper accountHelper = new FeignAccountHelper(FineractFeignClientHelper.getFineractFeignClient());
        fundSource = accountHelper.createLiabilityAccount("wcRuleCbFundSrc");
        loanPortfolio = accountHelper.createAssetAccount("wcRuleCbLoanPort");
        transfersSuspense = accountHelper.createAssetAccount("wcRuleCbXferSusp");
        discountFeeIncome = accountHelper.createIncomeAccount("wcRuleCbIncDisc");
        feesReceivable = accountHelper.createAssetAccount("wcRuleCbFeesRcv");
        penaltiesReceivable = accountHelper.createAssetAccount("wcRuleCbPenRcv");
        feeIncome = accountHelper.createIncomeAccount("wcRuleCbIncFee");
        penaltyIncome = accountHelper.createIncomeAccount("wcRuleCbIncPen");
        recoveryIncome = accountHelper.createIncomeAccount("wcRuleCbIncRec");
        writeOffExpense = accountHelper.createExpenseAccount("wcRuleCbWrtOff");
        overpaymentLiability = accountHelper.createLiabilityAccount("wcRuleCbOverpay");
        deferredIncome = accountHelper.createLiabilityAccount("wcRuleCbDefInc");
    }

    /**
     * The two strategies split the same chargeback differently. The total owed, the raised minimum payments, the
     * maturity date and the total income are the same.
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource({ "RULE_BASED, 50, 10, 9.57, 40, 10, 7.65", "PRINCIPAL_ONLY, 60, 0, 11.49, 50, 0, 9.57" })
    void chargebackOfARepaymentThatPaidAFee(final String strategy, final BigDecimal principal, final BigDecimal fee,
            final BigDecimal amortizationTakenBack, final BigDecimal nextPrincipal, final BigDecimal nextFee,
            final BigDecimal nextAmortization) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(strategy, 1000), 9000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 10, "02 January 2026");
            final Long firstRepaymentId = makeWcRepayment(loanId, amount(60), "02 January 2026");
            assertPortions(loanId, firstRepaymentId, 50, 10, 0);
            moveTo(loanId, "2026-01-03");
            makeWcRepayment(loanId, amount(50), "03 January 2026");
            moveTo(loanId, "2026-01-04");
            assertEquals(1, transactionsOf(loanId, ACCRUAL).size(), "accruals before the chargeback");

            final Long chargebackId = chargeback(loanId, firstRepaymentId, 60);

            assertPortions(loanId, chargebackId, principal, fee, BigDecimal.ZERO);
            assertCharge(loanId, feeId, fee, fee);
            assertPaid(loanId, feeId, fee.signum() == 0);
            final GetBalance balance = getWcLoanDetails(loanId).getBalance();
            assertEqualBigDecimal(principal, balance.getPrincipalChargedBack(), "principal charged back");
            assertEqualBigDecimal(fee, balance.getFeeChargedBack(), "fee charged back");
            assertEqualBigDecimal(BigDecimal.ZERO, balance.getPenaltyChargedBack(), "penalty charged back");
            assertEqualBigDecimal(amount(9900).add(principal), balance.getPrincipalOutstanding(), "principal outstanding");
            assertEqualBigDecimal(fee, balance.getFeeOutstanding(), "fee outstanding");
            assertEntries(chargebackId,
                    entries("DEBIT", loanPortfolio, principal, "DEBIT", feesReceivable, fee, "CREDIT", fundSource, amount(60)));
            assertMinimumPayments(loanId, 1, 1060);

            moveTo(loanId, "2026-01-05");
            assertEqualBigDecimal(amortizationTakenBack, amountOn(loanId, AMORTIZATION_ADJUSTMENT, LocalDate.of(2026, 1, 4)),
                    "amortization that the chargeback takes back");
            final Long nextRepaymentId = makeWcRepayment(loanId, amount(50), "05 January 2026");
            assertPortions(loanId, nextRepaymentId, nextPrincipal, nextFee, BigDecimal.ZERO);
            assertCharge(loanId, feeId, fee, BigDecimal.ZERO);
            assertPaid(loanId, feeId, true);
            assertEntries(nextRepaymentId,
                    entries("DEBIT", fundSource, amount(50), "CREDIT", loanPortfolio, nextPrincipal, "CREDIT", feesReceivable, nextFee));

            moveTo(loanId, "2026-01-06");
            assertEqualBigDecimal(nextAmortization, amountOn(loanId, AMORTIZATION, LocalDate.of(2026, 1, 5)), "amortization on 5 January");
            assertEqualBigDecimal(new BigDecimal("17.26"), netAmortization(loanId), "discount fee earned after 5 January");
            assertEquals(1, transactionsOf(loanId, ACCRUAL).size(), "accruals after the chargeback");
            assertEqualBigDecimal(amount(10), incomeOf(loanId, feeIncome), "fee income");
            final ProjectedAmortizationSchedulePaymentData last = wcLoanHelper.getAmortizationSchedule(loanId).getPayments().getLast();
            assertEquals(LocalDate.of(2026, 7, 23), last.getPaymentDate(), "maturity date");
            assertEqualBigDecimal(amount(10), last.getExpectedPaymentAmount(), "last payment");

            makeWcRepayment(loanId, amount(9910), "06 January 2026");
            assertEqualBigDecimal(amount(1000), netAmortization(loanId), "discount fee income after the loan is paid");
            assertEqualBigDecimal(amount(10), incomeOf(loanId, feeIncome), "fee income after the loan is paid");
        });
    }

    /** Each chargeback takes only the amounts that the chargebacks before it did not take. */
    @Test
    void partialChargebacksNeverTakeMoreThanTheRepaymentPaid() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 9000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 10, "02 January 2026");
            final Long penaltyId = addCharge(loanId, true, 5, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(100), "02 January 2026");
            assertPortions(loanId, repaymentId, 85, 10, 5);
            moveTo(loanId, "2026-01-03");

            final Long firstId = chargeback(loanId, repaymentId, 3);
            assertPortions(loanId, firstId, 0, 0, 3);
            assertCharge(loanId, penaltyId, amount(3), amount(3));
            final Long secondId = chargeback(loanId, repaymentId, 9);
            assertPortions(loanId, secondId, 0, 7, 2);
            final Long thirdId = chargeback(loanId, repaymentId, 88);
            assertPortions(loanId, thirdId, 85, 3, 0);
            assertCharge(loanId, feeId, amount(10), amount(10));
            assertCharge(loanId, penaltyId, amount(5), amount(5));
            assertBalance(loanId, 9000, 10, 5);

            // The undo of the second chargeback leaves more fee and penalty for the third.
            undoWcTransaction(loanId, secondId);

            assertPortions(loanId, thirdId, 76, 10, 2);
            assertCharge(loanId, feeId, amount(10), amount(10));
            assertCharge(loanId, penaltyId, amount(5), amount(5));
            assertBalance(loanId, 8991, 10, 5);
            assertEntries(thirdId, entries("DEBIT", loanPortfolio, amount(76), "DEBIT", feesReceivable, amount(10), "DEBIT",
                    penaltiesReceivable, amount(2), "CREDIT", fundSource, amount(88)));

            undoWcTransaction(loanId, thirdId);
            undoWcTransaction(loanId, firstId);

            assertCharge(loanId, feeId, BigDecimal.ZERO, BigDecimal.ZERO);
            assertCharge(loanId, penaltyId, BigDecimal.ZERO, BigDecimal.ZERO);
            assertBalance(loanId, 8915, 0, 0);
            assertEntries(firstId, Map.of());
        });
    }

    @Test
    void theNextRepaymentPaysTheFeeAndThePenaltyAgainWithoutANewAccrual() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 9000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 10, "02 January 2026");
            final Long penaltyId = addCharge(loanId, true, 5, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(100), "02 January 2026");
            moveTo(loanId, "2026-01-03");
            final int accruals = transactionsOf(loanId, ACCRUAL).size();
            chargeback(loanId, repaymentId, 100);
            moveTo(loanId, "2026-01-04");

            final Long nextRepaymentId = makeWcRepayment(loanId, amount(20), "04 January 2026");
            moveTo(loanId, "2026-01-05");

            assertPortions(loanId, nextRepaymentId, 5, 10, 5);
            assertCharge(loanId, feeId, amount(10), BigDecimal.ZERO);
            assertCharge(loanId, penaltyId, amount(5), BigDecimal.ZERO);
            assertEntries(nextRepaymentId, entries("DEBIT", fundSource, amount(20), "CREDIT", loanPortfolio, amount(5), "CREDIT",
                    feesReceivable, amount(10), "CREDIT", penaltiesReceivable, amount(5)));
            assertEquals(accruals, transactionsOf(loanId, ACCRUAL).size(), "accruals");
            assertEqualBigDecimal(amount(10), incomeOf(loanId, feeIncome), "fee income");
            assertEqualBigDecimal(amount(5), incomeOf(loanId, penaltyIncome), "penalty income");
        });
    }

    /** The waiver removes the amount that is due again. The income of the fee was already recognized and stays. */
    @Test
    void aWaiverOfAChargedBackFeeDoesNotChangeTheAccruedIncome() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 9000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 10, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(60), "02 January 2026");
            moveTo(loanId, "2026-01-03");
            final List<BigDecimal> accruals = transactionsOf(loanId, ACCRUAL).stream()
                    .map(GetWorkingCapitalLoanTransactionIdResponse::getTransactionAmount).toList();
            chargeback(loanId, repaymentId, 60);

            wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());
            moveTo(loanId, "2026-01-04");

            assertCharge(loanId, feeId, amount(10), BigDecimal.ZERO);
            assertEquals(accruals,
                    transactionsOf(loanId, ACCRUAL).stream().map(GetWorkingCapitalLoanTransactionIdResponse::getTransactionAmount).toList(),
                    "accruals");
        });
    }

    /** A backdated repayment pays the fee first, so the charged back repayment paid principal only. */
    @Test
    void aBackdatedRepaymentSplitsTheChargebackAgain() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 9000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 10, "02 January 2026");
            moveTo(loanId, "2026-01-05");
            final Long repaymentId = makeWcRepayment(loanId, amount(60), "05 January 2026");
            moveTo(loanId, "2026-01-06");
            final Long chargebackId = chargeback(loanId, repaymentId, 60);
            assertPortions(loanId, chargebackId, 50, 10, 0);

            final Long backdatedId = makeWcRepayment(loanId, amount(10), "03 January 2026");

            assertPortions(loanId, backdatedId, 0, 10, 0);
            assertPortions(loanId, repaymentId, 60, 0, 0);
            assertPortions(loanId, chargebackId, 60, 0, 0);
            assertCharge(loanId, feeId, BigDecimal.ZERO, BigDecimal.ZERO);
            assertBalance(loanId, 9000, 0, 0);
            assertEntries(chargebackId, entries("DEBIT", loanPortfolio, amount(60), "CREDIT", fundSource, amount(60)));

            undoWcTransaction(loanId, backdatedId);

            assertPortions(loanId, chargebackId, 50, 10, 0);
            assertCharge(loanId, feeId, amount(10), amount(10));
            assertBalance(loanId, 9000, 10, 0);
        });
    }

    /**
     * Near the end of the loan the minimum payment is not more than the amount owed, which includes the fee due again.
     */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = { RULE_BASED, "PRINCIPAL_ONLY" })
    void theCappedMinimumPaymentIncludesTheFeeDueAgain(final String strategy) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(strategy, 0), 2000);
            setBusinessDate("2026-01-02");
            addCharge(loanId, false, 100, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(1800), "02 January 2026");
            assertPortions(loanId, repaymentId, 1700, 100, 0);
            moveTo(loanId, "2026-01-03");
            chargeback(loanId, repaymentId, 200);

            advanceBusinessDateWithCob(loanId, "2026-01-03", "2026-02-01");

            assertMinimumPayments(loanId, 1, 1200);
            assertMinimumPayments(loanId, 2, 500);
        });
    }

    private Long createProduct(final String strategy, final long discount) {
        final Long rangeId = createDelinquencyRange(Utils.uniqueRandomStringGenerator("WCL_RCB_", 8), 1, 30);
        final Long bucketId = WorkingCapitalLoanDelinquencyRangeScheduleHelper
                .createWorkingCapitalLoanDelinquencyBucket(List.of(rangeId), 30, 0, amount(1000), FLAT_MINIMUM_PAYMENT).getResourceId();
        final Long breachId = breachHelper
                .create(breachHelper.createBreachRequest(Utils.randomStringGenerator("WC_BREACH_", 8), 30, "DAYS", "FLAT", amount(1000)));
        return productHelper.createWorkingCapitalLoanProduct(new WorkingCapitalLoanProductTestBuilder()
                .withName("WCL rule CB " + Utils.uniqueRandomStringGenerator("", 8)).withShortName(Utils.uniqueRandomStringGenerator("", 4))
                .withDiscount(amount(discount)).withDelinquencyBucketId(bucketId).withBreachId(breachId).withBreachGraceDays(0)
                .withCreditAllocation(List.of(RULE_BASED.equals(strategy) ? ruleBasedChargebackRule("PENALTY", "FEE", "PRINCIPAL")
                        : principalOnlyChargebackRule()))
                .withAccountingRule(AccountingRuleEnum.ACC_DEF_REV_AM).withFundSourceAccountId(id(fundSource))
                .withLoanPortfolioAccountId(id(loanPortfolio)).withTransfersInSuspenseAccountId(id(transfersSuspense))
                .withIncomeFromDiscountFeeAccountId(id(discountFeeIncome)).withReceivableFeeAccountId(id(feesReceivable))
                .withReceivablePenaltyAccountId(id(penaltiesReceivable)).withIncomeFromFeeAccountId(id(feeIncome))
                .withIncomeFromPenaltyAccountId(id(penaltyIncome)).withIncomeFromRecoveryAccountId(id(recoveryIncome))
                .withWriteOffAccountId(id(writeOffExpense)).withOverpaymentLiabilityAccountId(id(overpaymentLiability))
                .withDeferredIncomeLiabilityAccountId(id(deferredIncome)).build().chargebackRaisesDelinquencyMinimumPayment(true)
                .chargebackRaisesBreachMinimumPayment(true)).getResourceId();
    }

    private static Long id(final Account account) {
        return account.getAccountID().longValue();
    }

    private static BigDecimal amount(final long value) {
        return BigDecimal.valueOf(value);
    }

    private Long disburse(final Long productId, final long principal) {
        return createApproveAndDisburseWcLoan(createClient(START_DATE), productId, amount(principal), START_DATE);
    }

    private Long addCharge(final Long loanId, final boolean penalty, final double amount, final String dueDate) {
        final Long chargeId = wcLoanHelper.createGlobalCharge(WorkingCapitalLoanRequestBuilders.specifiedDueDateCharge(penalty, amount));
        return wcLoanHelper.addCharge(loanId, WorkingCapitalLoanRequestBuilders.addCharge(chargeId, amount, dueDate));
    }

    private void moveTo(final Long loanId, final String businessDate) {
        setBusinessDate(businessDate);
        runInlineWcCob(loanId);
    }

    private Long chargeback(final Long loanId, final Long repaymentId, final long amount) {
        return wcLoanHelper.chargeback(loanId, repaymentId, WorkingCapitalLoanRequestBuilders.chargeback(amount(amount)));
    }

    private void assertPortions(final Long loanId, final Long transactionId, final long principal, final long fee, final long penalty) {
        assertPortions(loanId, transactionId, amount(principal), amount(fee), amount(penalty));
    }

    private void assertPortions(final Long loanId, final Long transactionId, final BigDecimal principal, final BigDecimal fee,
            final BigDecimal penalty) {
        final GetWorkingCapitalLoanTransactionIdResponse transaction = wcLoanHelper.getTransaction(loanId, transactionId);
        assertEqualBigDecimal(principal, transaction.getPrincipalPortion(), "principal portion");
        assertEqualBigDecimal(fee, transaction.getFeeChargesPortion(), "fee portion");
        assertEqualBigDecimal(penalty, transaction.getPenaltyChargesPortion(), "penalty portion");
    }

    private void assertCharge(final Long loanId, final Long chargeId, final BigDecimal chargedBack, final BigDecimal outstanding) {
        final WorkingCapitalLoanChargeData charge = findCharge(wcLoanHelper.getCharges(loanId), chargeId);
        assertEqualBigDecimal(chargedBack, charge.getAmountChargedBack(), "amount charged back");
        assertEqualBigDecimal(outstanding, charge.getAmountOutstanding(), "charge outstanding");
    }

    private void assertPaid(final Long loanId, final Long chargeId, final boolean paid) {
        assertEquals(paid, findCharge(wcLoanHelper.getCharges(loanId), chargeId).getPaid(), "charge paid");
    }

    private void assertBalance(final Long loanId, final long principal, final long fee, final long penalty) {
        final GetBalance balance = getWcLoanDetails(loanId).getBalance();
        assertEqualBigDecimal(amount(principal), balance.getPrincipalOutstanding(), "principal outstanding");
        assertEqualBigDecimal(amount(fee), balance.getFeeOutstanding(), "fee outstanding");
        assertEqualBigDecimal(amount(fee), balance.getFeeChargedBack(), "fee charged back");
        assertEqualBigDecimal(amount(penalty), balance.getPenaltyOutstanding(), "penalty outstanding");
        assertEqualBigDecimal(amount(penalty), balance.getPenaltyChargedBack(), "penalty charged back");
    }

    private void assertMinimumPayments(final Long loanId, final int periodNumber, final long expected) {
        final WorkingCapitalLoanDelinquencyRangeScheduleData delinquency = wcLoanHelper.getDelinquencyRangeSchedule(loanId).stream()
                .filter(period -> periodNumber == period.getPeriodNumber()).findFirst()
                .orElseThrow(() -> new AssertionError("No delinquency period " + periodNumber + " on loan " + loanId));
        final WorkingCapitalLoanBreachScheduleData breach = getBreachSchedule(loanId).stream()
                .filter(period -> periodNumber == period.getPeriodNumber()).findFirst()
                .orElseThrow(() -> new AssertionError("No breach period " + periodNumber + " on loan " + loanId));
        assertEqualBigDecimal(amount(expected), delinquency.getExpectedAmount(), "minimum payment, delinquency " + periodNumber);
        assertEqualBigDecimal(amount(expected), breach.getMinPaymentAmount(), "minimum payment, breach " + periodNumber);
    }

    private List<GetWorkingCapitalLoanTransactionIdResponse> allTransactions(final Long loanId) {
        // The default page has 10 transactions, which is less than these loans have.
        return FeignCalls.ok(() -> FineractFeignClientHelper.getFineractFeignClient().workingCapitalLoanTransactions()
                .retrieveWorkingCapitalLoanTransactionsByIdUniversal(loanId, Map.of("page", 0, "size", 100))).getContent();
    }

    private List<GetWorkingCapitalLoanTransactionIdResponse> transactionsOf(final Long loanId, final String typeCode) {
        return allTransactions(loanId).stream().filter(transaction -> !Boolean.TRUE.equals(transaction.getReversed()))
                .filter(transaction -> transaction.getType() != null && typeCode.equals(transaction.getType().getCode())).toList();
    }

    private BigDecimal amountOn(final Long loanId, final String typeCode, final LocalDate date) {
        return transactionsOf(loanId, typeCode).stream().filter(transaction -> date.equals(transaction.getTransactionDate()))
                .map(GetWorkingCapitalLoanTransactionIdResponse::getTransactionAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal netAmortization(final Long loanId) {
        return total(loanId, AMORTIZATION).subtract(total(loanId, AMORTIZATION_ADJUSTMENT));
    }

    private BigDecimal total(final Long loanId, final String typeCode) {
        return transactionsOf(loanId, typeCode).stream().map(GetWorkingCapitalLoanTransactionIdResponse::getTransactionAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal incomeOf(final Long loanId, final Account account) {
        return allTransactions(loanId).stream()
                .map(transaction -> netEntries(transaction.getId()).getOrDefault(id(account), BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add).negate();
    }

    private void assertEntries(final Long transactionId, final Map<Long, BigDecimal> expected) {
        assertEquals(expected, netEntries(transactionId), "journal entries of transaction " + transactionId);
    }

    /** The net debit of each account. A reversal has opposite entries, so its net amounts are zero and are left out. */
    private static Map<Long, BigDecimal> netEntries(final Long transactionId) {
        final GetJournalEntriesTransactionIdResponse response = journalHelper.getJournalEntriesByTransactionId("WC" + transactionId);
        final Map<Long, BigDecimal> net = new HashMap<>();
        if (response != null && response.getPageItems() != null) {
            response.getPageItems().forEach(entry -> net.merge(entry.getGlAccountId(), signed(entry), BigDecimal::add));
        }
        net.values().removeIf(amount -> amount.signum() == 0);
        return net;
    }

    private static BigDecimal signed(final JournalEntryTransactionItem entry) {
        final BigDecimal amount = BigDecimal.valueOf(entry.getAmount()).setScale(2);
        return "DEBIT".equals(entry.getEntryType().getValue()) ? amount : amount.negate();
    }

    /** Takes triples of entry type, account and amount. An amount of zero has no entry. */
    private static Map<Long, BigDecimal> entries(final Object... triples) {
        final Map<Long, BigDecimal> entries = new HashMap<>();
        for (int i = 0; i < triples.length; i += 3) {
            final BigDecimal amount = ((BigDecimal) triples[i + 2]).setScale(2);
            if (amount.signum() != 0) {
                entries.put(id((Account) triples[i + 1]), "DEBIT".equals(triples[i]) ? amount : amount.negate());
            }
        }
        return entries;
    }
}
