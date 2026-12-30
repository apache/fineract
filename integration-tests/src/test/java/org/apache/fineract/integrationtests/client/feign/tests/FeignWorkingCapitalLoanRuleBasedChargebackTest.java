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
import java.util.ArrayList;
import java.util.Arrays;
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
    private static final List<String> PENALTY_FIRST = List.of("PENALTY", "FEE", "PRINCIPAL");
    private static final int FLAT_MINIMUM_PAYMENT = 2;
    private static final String STATUS_ACTIVE = "loanStatusType.active";
    private static final String STATUS_CLOSED = "loanStatusType.closed.obligations.met";
    private static final String STATUS_OVERPAID = "loanStatusType.overpaid";
    private static final String ACCRUAL = "loanTransactionType.accrual";
    private static final String AMORTIZATION = "loanTransactionType.discountFeeAmortization";
    private static final String AMORTIZATION_ADJUSTMENT = "loanTransactionType.discountFeeAmortizationAdjustment";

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
    private static Account chargeOffExpense;
    private static Account chargeOffFraudExpense;
    private static Account chargeOffFeeIncome;
    private static Account chargeOffPenaltyIncome;

    @BeforeAll
    static void createAccounts() {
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
        chargeOffExpense = accountHelper.createExpenseAccount("wcRuleCbCoExp");
        chargeOffFraudExpense = accountHelper.createExpenseAccount("wcRuleCbCoFraud");
        chargeOffFeeIncome = accountHelper.createIncomeAccount("wcRuleCbCoFee");
        chargeOffPenaltyIncome = accountHelper.createIncomeAccount("wcRuleCbCoPen");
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

    /**
     * The repayment pays five fees with the same due date. The chargebacks take the fees in the order of payment, also
     * when a replay occurs between them. No fee is charged back for more than the repayment paid on it.
     */
    @Test
    void theFeesAreChargedBackInTheOrderOfPaymentAlsoAfterAReplay() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 9000);
            setBusinessDate("2026-01-04");
            final List<Long> feeIds = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                feeIds.add(addCharge(loanId, false, 5, "04 January 2026"));
            }
            final Long repaymentId = makeWcRepayment(loanId, amount(40), "04 January 2026");
            assertPortions(loanId, repaymentId, 15, 25, 0);

            chargeback(loanId, repaymentId, 7);
            assertChargedBack(loanId, feeIds, 5, 2, 0, 0, 0);

            // The backdated repayment and its undo replay the loan. The amounts are the same as before.
            undoWcTransaction(loanId, makeWcRepayment(loanId, amount(1), "02 January 2026"));
            assertChargedBack(loanId, feeIds, 5, 2, 0, 0, 0);

            chargeback(loanId, repaymentId, 7);
            assertChargedBack(loanId, feeIds, 5, 5, 4, 0, 0);
            chargeback(loanId, repaymentId, 26);
            assertChargedBack(loanId, feeIds, 5, 5, 5, 5, 5);
            assertBalance(loanId, 9000, 25, 0);
        });
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({ "PENALTY FEE PRINCIPAL, 55, 10, 5, 10, 0, 0", "FEE PENALTY PRINCIPAL, 55, 10, 5, 10, 0, 0",
            "FEE PRINCIPAL PENALTY, 60, 10, 0, 5, 0, 5", "PRINCIPAL FEE PENALTY, 65, 5, 0, 0, 5, 5" })
    void theOrderOfTheRuleDecidesWhatIsDueAgain(final String order, final long principal, final long fee, final long penalty,
            final long lastPrincipal, final long lastFee, final long lastPenalty) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(List.of(order.split(" ")), 0, true), 9000);
            setBusinessDate("2026-01-02");
            addCharge(loanId, false, 10, "02 January 2026");
            addCharge(loanId, true, 5, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(80), "02 January 2026");
            moveTo(loanId, "2026-01-03");

            assertPortions(loanId, chargeback(loanId, repaymentId, 70), principal, fee, penalty);
            assertPortions(loanId, chargeback(loanId, repaymentId, 10), lastPrincipal, lastFee, lastPenalty);

            assertBalance(loanId, 9000, 10, 5);
            assertMinimumPayments(loanId, 1, 1080);
        });
    }

    /** A fee that two repayments paid is due again two times. The undo of the first chargeback removes one of them. */
    @Test
    void aFeeThatIsPaidAgainCanBeChargedBackAgain() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 9000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 10, "02 January 2026");
            final Long firstRepaymentId = makeWcRepayment(loanId, amount(60), "02 January 2026");
            moveTo(loanId, "2026-01-03");
            final Long firstChargebackId = chargeback(loanId, firstRepaymentId, 60);
            final Long secondRepaymentId = makeWcRepayment(loanId, amount(60), "03 January 2026");
            assertPortions(loanId, secondRepaymentId, 50, 10, 0);

            moveTo(loanId, "2026-01-04");
            final Long secondChargebackId = chargeback(loanId, secondRepaymentId, 60);

            assertPortions(loanId, secondChargebackId, 50, 10, 0);
            assertCharge(loanId, feeId, amount(20), amount(10));
            assertOwed(loanId, 9000, 10, 0);

            // Without the first chargeback, the first repayment pays the fee and the second one pays principal only.
            undoWcTransaction(loanId, firstChargebackId);

            assertPortions(loanId, secondRepaymentId, 60, 0, 0);
            assertPortions(loanId, secondChargebackId, 60, 0, 0);
            assertCharge(loanId, feeId, BigDecimal.ZERO, BigDecimal.ZERO);
            assertOwed(loanId, 8950, 0, 0);
            moveTo(loanId, "2026-01-05");
            assertEqualBigDecimal(amount(10), incomeOf(loanId, feeIncome), "fee income");
        });
    }

    /** The undo of the repayment that paid the fee moves the fee to the next repayment and to its chargeback. */
    @Test
    void theUndoOfAnEarlierRepaymentSplitsTheChargebackAgain() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 9000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 10, "02 January 2026");
            final Long firstRepaymentId = makeWcRepayment(loanId, amount(60), "02 January 2026");
            final Long secondRepaymentId = makeWcRepayment(loanId, amount(40), "02 January 2026");
            moveTo(loanId, "2026-01-03");
            final Long chargebackId = chargeback(loanId, secondRepaymentId, 40);
            assertPortions(loanId, chargebackId, 40, 0, 0);

            undoWcTransaction(loanId, firstRepaymentId);

            assertPortions(loanId, secondRepaymentId, 30, 10, 0);
            assertPortions(loanId, chargebackId, 30, 10, 0);
            assertCharge(loanId, feeId, amount(10), amount(10));
            assertBalance(loanId, 9000, 10, 0);
            assertEntries(chargebackId,
                    entries("DEBIT", loanPortfolio, amount(30), "DEBIT", feesReceivable, amount(10), "CREDIT", fundSource, amount(40)));
        });
    }

    /** The chargeback of the fee part only opens a closed loan again, also after the maturity date. */
    @ParameterizedTest(name = "closed again by a {0}")
    @ValueSource(strings = { "repayment", "waiver", "charge adjustment" })
    void aChargebackOfTheFeeOnlyOpensAClosedLoanUntilTheFeeIsSettled(final String settlement) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 100), 900);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 10, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(60), "02 January 2026");
            moveTo(loanId, "2026-01-03");
            makeWcRepayment(loanId, amount(950), "03 January 2026");
            assertStatus(loanId, STATUS_CLOSED);
            setBusinessDate("2027-03-01");

            final Long chargebackId = chargeback(loanId, repaymentId, 10);

            assertPortions(loanId, chargebackId, 0, 10, 0);
            assertStatus(loanId, STATUS_ACTIVE);
            assertOwed(loanId, 0, 10, 0);
            assertEntries(chargebackId, entries("DEBIT", feesReceivable, amount(10), "CREDIT", fundSource, amount(10)));
            moveTo(loanId, "2027-03-02");

            switch (settlement) {
                case "repayment" -> makeWcRepayment(loanId, amount(10), "02 March 2027");
                case "waiver" -> wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());
                default -> wcLoanHelper.adjustCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeAdjustment(amount(10)));
            }

            assertStatus(loanId, STATUS_CLOSED);
            assertOwed(loanId, 0, 0, 0);
            assertCharge(loanId, feeId, amount(10), BigDecimal.ZERO);
            assertEqualBigDecimal(amount(100), netAmortization(loanId), "discount fee income after the loan is closed");
        });
    }

    /** The overpayment pays back the overpaid part. A refund of it before the chargeback makes that part principal. */
    @ParameterizedTest(name = "refund of {0}")
    @CsvSource({ "0, 40, 1000", "25, 15, 1025", "40, 0, 1040" })
    void theOverpaymentPaysBackTheOverpaidPartFirst(final long refund, final long overpayment, final long principal) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 1000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 10, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(1050), "02 January 2026");
            if (refund > 0) {
                wcLoanHelper.creditBalanceRefund(loanId,
                        WorkingCapitalLoanRequestBuilders.creditBalanceRefund(amount(refund), "02 January 2026"));
            }
            assertStatus(loanId, overpayment > 0 ? STATUS_OVERPAID : STATUS_CLOSED);

            final Long chargebackId = chargeback(loanId, repaymentId, 1050);

            assertPortions(loanId, chargebackId, principal, 10, 0);
            assertStatus(loanId, STATUS_ACTIVE);
            assertCharge(loanId, feeId, amount(10), amount(10));
            assertOwed(loanId, principal, 10, 0);
            assertEntries(chargebackId, entries("DEBIT", overpaymentLiability, amount(overpayment), "DEBIT", loanPortfolio,
                    amount(principal), "DEBIT", feesReceivable, amount(10), "CREDIT", fundSource, amount(1050)));

            undoWcTransaction(loanId, chargebackId);

            assertStatus(loanId, overpayment > 0 ? STATUS_OVERPAID : STATUS_CLOSED);
            assertCharge(loanId, feeId, BigDecimal.ZERO, BigDecimal.ZERO);
            assertOwed(loanId, 0, 0, 0);
            assertEntries(chargebackId, Map.of());
        });
    }

    /** The overpayment pays a fee that was added later. The chargeback makes the fee due again one time only. */
    @Test
    void aFeeThatTheOverpaymentPaidIsDueAgainAfterTheChargeback() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 1000);
            setBusinessDate("2026-01-02");
            final Long repaymentId = makeWcRepayment(loanId, amount(1050), "02 January 2026");
            setBusinessDate("2026-01-05");
            final Long feeId = addCharge(loanId, false, 10, "05 January 2026");
            assertPortions(loanId, repaymentId, 1000, 10, 0);
            assertEqualBigDecimal(amount(-40), ledgerOf(loanId, overpaymentLiability), "overpayment liability");
            assertEqualBigDecimal(BigDecimal.ZERO, ledgerOf(loanId, feesReceivable), "fees receivable");

            assertPortions(loanId, chargeback(loanId, repaymentId, 1050), 1000, 10, 0);

            assertCharge(loanId, feeId, amount(10), amount(10));
            assertEqualBigDecimal(BigDecimal.ZERO, ledgerOf(loanId, overpaymentLiability), "overpayment liability");
            assertEqualBigDecimal(amount(10), ledgerOf(loanId, feesReceivable), "fees receivable");
            assertEqualBigDecimal(amount(1000), ledgerOf(loanId, loanPortfolio), "loan portfolio");

            moveTo(loanId, "2026-01-06");
            makeWcRepayment(loanId, amount(1010), "06 January 2026");

            assertStatus(loanId, STATUS_CLOSED);
            assertEqualBigDecimal(BigDecimal.ZERO, ledgerOf(loanId, feesReceivable), "fees receivable");
            assertEqualBigDecimal(BigDecimal.ZERO, ledgerOf(loanId, loanPortfolio), "loan portfolio");
            assertEqualBigDecimal(amount(10), incomeOf(loanId, feeIncome), "fee income");
        });
    }

    /** An adjustment is limited to the part of the fee that is due again and not yet adjusted. */
    @Test
    void aChargeAdjustmentReducesTheFeeThatIsDueAgain() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 9000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 10, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(60), "02 January 2026");
            moveTo(loanId, "2026-01-03");
            final Long chargebackId = chargeback(loanId, repaymentId, 60);

            wcLoanHelper.adjustCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeAdjustment(amount(6)));

            assertCharge(loanId, feeId, amount(10), amount(4));
            assertOwed(loanId, 9000, 4, 0);
            moveTo(loanId, "2026-01-04");
            assertEquals(1, transactionsOf(loanId, ACCRUAL).size(), "accruals");

            // The adjustment pays principal when the fee is not due again.
            undoWcTransaction(loanId, chargebackId);

            assertCharge(loanId, feeId, BigDecimal.ZERO, BigDecimal.ZERO);
            assertOwed(loanId, 8944, 0, 0);
        });
    }

    @Test
    void theUndoOfAWaiverMakesTheChargedBackFeeDueAgain() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 9000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 10, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(60), "02 January 2026");
            moveTo(loanId, "2026-01-03");
            final Long chargebackId = chargeback(loanId, repaymentId, 60);
            final Long waiverId = wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());
            assertOwed(loanId, 9000, 0, 0);

            undoWcTransaction(loanId, waiverId);

            assertPortions(loanId, chargebackId, 50, 10, 0);
            assertCharge(loanId, feeId, amount(10), amount(10));
            assertBalance(loanId, 9000, 10, 0);

            undoWcTransaction(loanId, chargebackId);

            assertCharge(loanId, feeId, BigDecimal.ZERO, BigDecimal.ZERO);
            assertBalance(loanId, 8950, 0, 0);
            moveTo(loanId, "2026-01-04");
            assertEqualBigDecimal(amount(10), incomeOf(loanId, feeIncome), "fee income");
        });
    }

    /**
     * The fee is due again after the charge-off, so its waiver cannot change what the charge-off wrote off. A later
     * replay also keeps the split of the repayment.
     */
    @ParameterizedTest(name = "principal {0}, repayment {1}")
    @CsvSource({ "1000, 1060, 40", "9000, 160, 8940" })
    void aWaiverOfAFeeThatIsDueAgainAfterTheChargeOffKeepsTheChargeOff(final long principal, final long repayment, final long writtenOff) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), principal);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 100, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(repayment), "02 January 2026");
            moveTo(loanId, "2026-01-03");
            final Long chargeOffId = wcLoanHelper.chargeOff(loanId, WorkingCapitalLoanRequestBuilders.chargeOff("03 January 2026", null));
            moveTo(loanId, "2026-01-04");
            final Long chargebackId = chargeback(loanId, repaymentId, 100);

            final Long waiverId = wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());

            assertEquals(LocalDate.of(2026, 1, 4), wcLoanHelper.getTransaction(loanId, waiverId).getTransactionDate(), "waiver date");
            assertPortions(loanId, repaymentId, repayment - 100, 100, 0);
            assertPortions(loanId, chargebackId, 0, 100, 0);
            assertChargedOff(loanId, chargeOffId, writtenOff);
            assertCharge(loanId, feeId, amount(100), BigDecimal.ZERO);
            assertOwed(loanId, writtenOff, 0, 0);

            makeWcRepayment(loanId, amount(10), "02 January 2026");

            assertPortions(loanId, repaymentId, repayment - 100, 100, 0);
            assertPortions(loanId, chargebackId, 0, 100, 0);
            assertChargedOff(loanId, chargeOffId, writtenOff - 10);
            assertCharge(loanId, feeId, amount(100), BigDecimal.ZERO);
            assertOwed(loanId, writtenOff - 10, 0, 0);
        });
    }

    /** The waiver has the date of the chargeback. The charge-off is later, so it does not write off the waived fee. */
    @Test
    void aWaiverOfAFeeThatIsDueAgainBeforeTheChargeOffReducesTheChargeOff() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 9000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 100, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(160), "02 January 2026");
            moveTo(loanId, "2026-01-03");
            final Long chargebackId = chargeback(loanId, repaymentId, 100);
            moveTo(loanId, "2026-01-04");
            final Long chargeOffId = wcLoanHelper.chargeOff(loanId, WorkingCapitalLoanRequestBuilders.chargeOff("04 January 2026", null));
            assertChargedOff(loanId, chargeOffId, 9040, 8940);
            moveTo(loanId, "2026-01-05");

            final Long waiverId = wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());

            assertEquals(LocalDate.of(2026, 1, 3), wcLoanHelper.getTransaction(loanId, waiverId).getTransactionDate(), "waiver date");
            assertPortions(loanId, repaymentId, 60, 100, 0);
            assertPortions(loanId, chargebackId, 0, 100, 0);
            assertChargedOff(loanId, chargeOffId, 8940);
            assertOwed(loanId, 8940, 0, 0);
            assertEqualBigDecimal(BigDecimal.ZERO, ledgerOf(loanId, feesReceivable), "fees receivable");
        });
    }

    /** A replay does not move the waived fee into the time before the chargeback. */
    @ParameterizedTest(name = "backdated repayment on {0}")
    @ValueSource(strings = { "01 January 2026", "03 January 2026", "04 January 2026", "05 January 2026" })
    void aReplayAfterTheWaiverKeepsTheSplitOfTheRepayment(final String backdatedRepaymentDate) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 9000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 10, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(60), "02 January 2026");
            moveTo(loanId, "2026-01-04");
            final Long chargebackId = chargeback(loanId, repaymentId, 60);
            moveTo(loanId, "2026-01-06");
            wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());

            final Long backdatedRepaymentId = makeWcRepayment(loanId, amount(20), backdatedRepaymentDate);

            assertPortions(loanId, backdatedRepaymentId, 20, 0, 0);
            assertPortions(loanId, repaymentId, 50, 10, 0);
            assertPortions(loanId, chargebackId, 50, 10, 0);
            assertCharge(loanId, feeId, amount(10), BigDecimal.ZERO);
            assertOwed(loanId, 8980, 0, 0);
            assertEqualBigDecimal(BigDecimal.ZERO, ledgerOf(loanId, feesReceivable), "fees receivable");
            assertEqualBigDecimal(amount(8980), ledgerOf(loanId, loanPortfolio), "loan portfolio");

            undoWcTransaction(loanId, backdatedRepaymentId);

            assertPortions(loanId, repaymentId, 50, 10, 0);
            assertOwed(loanId, 9000, 0, 0);
        });
    }

    /**
     * Two repayments pay the fee, and only one of them is charged back. The waiver replays the loan, because its date
     * is before the charge-off. The other repayment keeps its part of the fee.
     */
    @ParameterizedTest(name = "chargeback of the first repayment: {0}")
    @ValueSource(booleans = { true, false })
    void aWaiverKeepsTheFeeOnTheRepaymentThatIsNotChargedBack(final boolean firstIsChargedBack) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 1000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 100, "02 January 2026");
            final long first = firstIsChargedBack ? 60 : 40;
            final Long firstId = makeWcRepayment(loanId, amount(first), "02 January 2026");
            final Long secondId = makeWcRepayment(loanId, amount(100 - first), "02 January 2026");
            moveTo(loanId, "2026-01-03");
            final Long chargebackId = chargeback(loanId, firstIsChargedBack ? firstId : secondId, 60);
            moveTo(loanId, "2026-01-04");
            final Long chargeOffId = wcLoanHelper.chargeOff(loanId, WorkingCapitalLoanRequestBuilders.chargeOff("04 January 2026", null));
            assertChargedOff(loanId, chargeOffId, 1060, 1000);
            moveTo(loanId, "2026-01-05");

            wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());

            assertPortions(loanId, firstId, 0, first, 0);
            assertPortions(loanId, secondId, 0, 100 - first, 0);
            assertPortions(loanId, chargebackId, 0, 60, 0);
            assertChargedOff(loanId, chargeOffId, 1000);
            assertCharge(loanId, feeId, amount(60), BigDecimal.ZERO);
            assertOwed(loanId, 1000, 0, 0);
            assertFeeLedger(loanId, 0, 100, 0, 60);
        });
    }

    /**
     * The backdated repayment pays the fee only if the fee is due on its date. The later repayment then pays less of
     * the fee. The waived part of the fee stays on the repayment that is charged back.
     */
    @ParameterizedTest(name = "fee due on the date of the backdated repayment: {0}")
    @ValueSource(booleans = { true, false })
    void aBackdatedRepaymentPaysOnlyTheFeeThatIsNotWaived(final boolean feeIsDue) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 1000);
            final Long feeId = addCharge(loanId, false, 100, feeIsDue ? "01 January 2026" : "02 January 2026");
            setBusinessDate("2026-01-02");
            final Long firstId = makeWcRepayment(loanId, amount(60), "02 January 2026");
            final Long secondId = makeWcRepayment(loanId, amount(1000), "02 January 2026");
            moveTo(loanId, "2026-01-03");
            final Long chargebackId = chargeback(loanId, firstId, 60);
            wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());
            assertOwed(loanId, 40, 0, 0);

            final Long backdatedId = makeWcRepayment(loanId, amount(10), "01 January 2026");

            final long feePaid = feeIsDue ? 10 : 0;
            assertPortions(loanId, backdatedId, 10 - feePaid, feePaid, 0);
            assertPortions(loanId, firstId, 0, 60, 0);
            assertPortions(loanId, secondId, 960 + feePaid, 40 - feePaid, 0);
            assertPortions(loanId, chargebackId, 0, 60, 0);
            assertOwed(loanId, 30, 0, 0);

            undoWcTransaction(loanId, backdatedId);

            assertPortions(loanId, secondId, 960, 40, 0);
            assertOwed(loanId, 40, 0, 0);
        });
    }

    /** The second repayment pays before the chargeback. At that time, the first repayment paid the fee in full. */
    @Test
    void aReplayDoesNotLetARepaymentBeforeTheChargebackPayAFeeThatWasPaid() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 1000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 100, "02 January 2026");
            final Long firstId = makeWcRepayment(loanId, amount(100), "02 January 2026");
            final Long secondId = makeWcRepayment(loanId, amount(50), "02 January 2026");
            moveTo(loanId, "2026-01-03");
            chargeback(loanId, firstId, 100);
            final Long thirdId = makeWcRepayment(loanId, amount(40), "03 January 2026");
            wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());

            undoWcTransaction(loanId, makeWcRepayment(loanId, amount(1), "02 January 2026"));

            assertPortions(loanId, firstId, 0, 100, 0);
            assertPortions(loanId, secondId, 50, 0, 0);
            assertPortions(loanId, thirdId, 0, 40, 0);
            assertOwed(loanId, 950, 0, 0);
            assertFeeLedger(loanId, 0, 100, 0, 60);
        });
    }

    /** The waiver is before the second chargeback, so it covers only the first one. */
    @Test
    void aReplayDoesNotUseAWaiverForAChargebackThatComesAfterIt() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 1000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 100, "02 January 2026");
            final Long firstId = makeWcRepayment(loanId, amount(100), "02 January 2026");
            final Long secondId = makeWcRepayment(loanId, amount(50), "02 January 2026");
            moveTo(loanId, "2026-01-03");
            chargeback(loanId, firstId, 30);
            wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());
            final Long lastId = chargeback(loanId, firstId, 70);
            assertOwed(loanId, 950, 70, 0);

            undoWcTransaction(loanId, makeWcRepayment(loanId, amount(1), "02 January 2026"));

            assertPortions(loanId, firstId, 0, 100, 0);
            assertPortions(loanId, secondId, 50, 0, 0);
            assertPortions(loanId, lastId, 0, 70, 0);
            assertOwed(loanId, 950, 70, 0);
        });
    }

    /** The overpayment does not pay a fee that is waived, so the customer does not lose the amount of the waiver. */
    @Test
    void anOverpaymentFromAReplayDoesNotPayTheWaivedFee() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 1000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 100, "02 January 2026");
            setBusinessDate("2026-01-03");
            final Long repaymentId = makeWcRepayment(loanId, amount(1060), "03 January 2026");
            moveTo(loanId, "2026-01-04");
            final Long chargebackId = chargeback(loanId, repaymentId, 100);
            wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());

            makeWcRepayment(loanId, amount(500), "02 January 2026");

            assertStatus(loanId, STATUS_OVERPAID);
            assertPortions(loanId, repaymentId, 500, 100, 0);
            assertPortions(loanId, chargebackId, 0, 100, 0);
            assertCharge(loanId, feeId, amount(100), BigDecimal.ZERO);
            assertOwed(loanId, 0, 0, 0);
            assertEqualBigDecimal(amount(460), getWcLoanDetails(loanId).getBalance().getOverpaymentAmount(), "overpayment");
            assertEqualBigDecimal(amount(-460), ledgerOf(loanId, overpaymentLiability), "overpayment liability");
            assertEqualBigDecimal(BigDecimal.ZERO, ledgerOf(loanId, feesReceivable), "fees receivable");
            assertEqualBigDecimal(BigDecimal.ZERO, ledgerOf(loanId, loanPortfolio), "loan portfolio");
        });
    }

    /**
     * After the undo, the charged-back repayment also pays the penalty. The chargeback takes the penalty first, so only
     * 50 of the fee is due again. The waiver stays at 100.
     */
    @Test
    void aReplayDoesNotPayMoreOfTheWaivedFeeThanTheChargebackTakesBack() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 9000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 100, "02 January 2026");
            final Long penaltyId = addCharge(loanId, true, 50, "02 January 2026");
            final Long penaltyRepaymentId = makeWcRepayment(loanId, amount(50), "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(160), "02 January 2026");
            assertPortions(loanId, repaymentId, 60, 100, 0);
            moveTo(loanId, "2026-01-04");
            final Long chargebackId = chargeback(loanId, repaymentId, 100);
            wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());

            undoWcTransaction(loanId, penaltyRepaymentId);

            assertPortions(loanId, repaymentId, 60, 50, 50);
            assertPortions(loanId, chargebackId, 0, 50, 50);
            assertCharge(loanId, feeId, amount(50), BigDecimal.ZERO);
            assertCharge(loanId, penaltyId, amount(50), amount(50));
            assertOwed(loanId, 8940, 0, 50);
            assertEqualBigDecimal(BigDecimal.ZERO, ledgerOf(loanId, feesReceivable), "fees receivable");
            assertEqualBigDecimal(amount(50), ledgerOf(loanId, penaltiesReceivable), "penalties receivable");
        });
    }

    /**
     * The fee has no accrual yet, and its waiver stops the later accrual. The waiver gives back what the charge-off and
     * the chargeback moved, so no fee stays on the receivable or on the charge-off income.
     */
    @Test
    void aWaiverAfterTheChargeOffOfAFeeWithoutAccrualLeavesNoFeeOnTheLedger() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 1000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 100, "20 January 2026");
            addCharge(loanId, true, 30, "25 January 2026");
            makeWcRepayment(loanId, amount(1000), "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(100), "02 January 2026");
            assertPortions(loanId, repaymentId, 0, 70, 30);
            setBusinessDate("2026-01-03");
            wcLoanHelper.chargeOff(loanId, WorkingCapitalLoanRequestBuilders.chargeOff("03 January 2026", null));
            setBusinessDate("2026-01-04");
            chargeback(loanId, repaymentId, 100);

            final Long waiverId = wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());

            assertEntries(waiverId, entries("DEBIT", feesReceivable, amount(100), "CREDIT", chargeOffFeeIncome, amount(100)));
            moveTo(loanId, "2026-01-28");
            assertFeeLedger(loanId, 0, 0, 0, 0);
            assertEqualBigDecimal(BigDecimal.ZERO, ledgerOf(loanId, penaltiesReceivable), "penalties receivable");
            assertEqualBigDecimal(amount(30), ledgerOf(loanId, chargeOffPenaltyIncome), "charge-off penalty income");

            undoWcTransaction(loanId, waiverId);
            moveTo(loanId, "2026-01-29");

            assertFeeLedger(loanId, 0, 100, 100, 0);
        });
    }

    /** The same as above without a chargeback, for a fee and for a penalty. */
    @ParameterizedTest(name = "penalty: {0}")
    @ValueSource(booleans = { false, true })
    void aWaiverAfterTheChargeOffOfAnUnpaidChargeWithoutAccrual(final boolean penalty) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 1000);
            setBusinessDate("2026-01-02");
            final Long chargeId = addCharge(loanId, penalty, 10, "20 January 2026");
            setBusinessDate("2026-01-03");
            wcLoanHelper.chargeOff(loanId, WorkingCapitalLoanRequestBuilders.chargeOff("03 January 2026", null));

            final Long waiverId = wcLoanHelper.waiveCharge(loanId, chargeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());

            assertEntries(waiverId, entries("DEBIT", penalty ? penaltiesReceivable : feesReceivable, amount(10), "CREDIT",
                    penalty ? chargeOffPenaltyIncome : chargeOffFeeIncome, amount(10)));
            moveTo(loanId, "2026-01-28");
            assertEqualBigDecimal(BigDecimal.ZERO, ledgerOf(loanId, penalty ? penaltiesReceivable : feesReceivable), "receivable");
            assertEqualBigDecimal(BigDecimal.ZERO, ledgerOf(loanId, penalty ? chargeOffPenaltyIncome : chargeOffFeeIncome),
                    "charge-off income");
            assertEqualBigDecimal(BigDecimal.ZERO, incomeOf(loanId, penalty ? penaltyIncome : feeIncome), "income");
        });
    }

    /** The paid part of the fee still accrues later. Only the unpaid part is waived without income. */
    @Test
    void aWaiverAfterTheChargeOffOfAPartlyPaidFeeWithoutAccrual() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 1000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 100, "20 January 2026");
            makeWcRepayment(loanId, amount(1030), "02 January 2026");
            setBusinessDate("2026-01-03");
            wcLoanHelper.chargeOff(loanId, WorkingCapitalLoanRequestBuilders.chargeOff("03 January 2026", null));

            wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());
            assertStatus(loanId, STATUS_CLOSED);

            assertFeeLedger(loanId, 0, 30, 0, 0);
        });
    }

    /** The income of the fee is recognized before the waiver, so the waiver is a loss. */
    @Test
    void aWaiverAfterTheChargeOffOfAnAccruedFeeIsALoss() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 9000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 100, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(100), "02 January 2026");
            moveTo(loanId, "2026-01-03");
            wcLoanHelper.chargeOff(loanId, WorkingCapitalLoanRequestBuilders.chargeOff("03 January 2026", null));
            chargeback(loanId, repaymentId, 100);

            final Long waiverId = wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());

            assertEntries(waiverId, entries("DEBIT", writeOffExpense, amount(100), "CREDIT", chargeOffFeeIncome, amount(100)));
            assertFeeLedger(loanId, 0, 100, 0, 100);
        });
    }

    /**
     * The backdated repayment pays all that the charge-off wrote off, so the replay removes the charge-off. The entries
     * of the later chargeback and of the waiver then go to the receivable.
     */
    @ParameterizedTest(name = "fee accrued before the waiver: {0}")
    @ValueSource(booleans = { false, true })
    void aReplayThatRemovesTheChargeOffMovesTheEntriesOfTheWaiver(final boolean accrued) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 1000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 100, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(1060), "02 January 2026");
            assertPortions(loanId, repaymentId, 960, 100, 0);
            setBusinessDate("2026-01-03");
            if (accrued) {
                runInlineWcCob(loanId);
            }
            wcLoanHelper.chargeOff(loanId, WorkingCapitalLoanRequestBuilders.chargeOff("03 January 2026", null));
            chargeback(loanId, repaymentId, 100);
            final Long waiverId = wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());

            makeWcRepayment(loanId, amount(500), "02 January 2026");

            assertEquals(Boolean.FALSE, getWcLoanDetails(loanId).getChargedOff(), "loan charged off");
            final BigDecimal recognized = amount(accrued ? 100 : 0);
            assertEntries(waiverId, entries("DEBIT", writeOffExpense, recognized, "CREDIT", feesReceivable, recognized));
            assertFeeLedger(loanId, 0, recognized.longValue(), 0, recognized.longValue());
            assertEqualBigDecimal(BigDecimal.ZERO, ledgerOf(loanId, loanPortfolio), "loan portfolio");
        });
    }

    /** COB does not process a settled loan, so the undo recognizes the income of the fee that is owed again. */
    @ParameterizedTest(name = "overpayment {0}, status {1}")
    @CsvSource({ "50, loanStatusType.overpaid", "10, loanStatusType.closed.obligations.met" })
    void theUndoOfAWaiverOnASettledLoanRecognizesTheIncome(final long overpayment, final String status) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 1000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 10, "20 January 2026");
            final Long waiverId = wcLoanHelper.waiveCharge(loanId, feeId, WorkingCapitalLoanRequestBuilders.chargeWaiver());
            makeWcRepayment(loanId, amount(1000 + overpayment), "02 January 2026");
            assertStatus(loanId, STATUS_OVERPAID);
            setBusinessDate("2026-01-03");

            undoWcTransaction(loanId, waiverId);

            assertStatus(loanId, status);
            assertFeeLedger(loanId, 0, 10, 0, 0);
            assertEqualBigDecimal(amount(10), amountOn(loanId, ACCRUAL, LocalDate.of(2026, 1, 2)), "accrual on the settlement date");
            assertEquals(LocalDate.of(2026, 1, 2), getWcLoanDetails(loanId).getTimeline().getActualMaturityDate(), "maturity date");
        });
    }

    /**
     * The charge-off writes off the fee and the penalty that are due again. A later chargeback goes to the charge-off
     * accounts.
     */
    @ParameterizedTest(name = "fraud: {0}")
    @ValueSource(booleans = { false, true })
    void chargebacksBeforeAndAfterAChargeOff(final boolean fraud) {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 9000);
            setBusinessDate("2026-01-02");
            addCharge(loanId, false, 10, "02 January 2026");
            addCharge(loanId, true, 5, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(80), "02 January 2026");
            if (fraud) {
                FeignCalls.ok(() -> FineractFeignClientHelper.getFineractFeignClient().workingCapitalLoans()
                        .markWorkingCapitalLoanAsFraudById(loanId, WorkingCapitalLoanRequestBuilders.markAsFraud(true)));
            }
            moveTo(loanId, "2026-01-03");
            chargeback(loanId, repaymentId, 8);
            assertOwed(loanId, 8935, 3, 5);

            final Long chargeOffId = wcLoanHelper.chargeOff(loanId, WorkingCapitalLoanRequestBuilders.chargeOff("03 January 2026", null));

            final Account expense = fraud ? chargeOffFraudExpense : chargeOffExpense;
            assertEntries(chargeOffId,
                    entries("DEBIT", expense, amount(8935), "DEBIT", chargeOffFeeIncome, amount(3), "DEBIT", chargeOffPenaltyIncome,
                            amount(5), "CREDIT", loanPortfolio, amount(8935), "CREDIT", feesReceivable, amount(3), "CREDIT",
                            penaltiesReceivable, amount(5)));

            final Long laterChargebackId = chargeback(loanId, repaymentId, 72);

            assertPortions(loanId, laterChargebackId, 65, 7, 0);
            assertBalance(loanId, 9000, 10, 5);
            assertEntries(laterChargebackId,
                    entries("DEBIT", expense, amount(65), "DEBIT", chargeOffFeeIncome, amount(7), "CREDIT", fundSource, amount(72)));

            undoWcTransaction(loanId, laterChargebackId);
            wcLoanHelper.undoChargeOff(loanId, WorkingCapitalLoanRequestBuilders.undoChargeOff(null));

            assertOwed(loanId, 8935, 3, 5);
            assertEntries(chargeOffId, Map.of());
        });
    }

    @Test
    void aWriteOffIncludesTheFeeAndThePenaltyThatAreDueAgain() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(RULE_BASED, 0), 9000);
            setBusinessDate("2026-01-02");
            final Long feeId = addCharge(loanId, false, 10, "02 January 2026");
            final Long penaltyId = addCharge(loanId, true, 5, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(80), "02 January 2026");
            moveTo(loanId, "2026-01-03");
            chargeback(loanId, repaymentId, 80);

            final Long writeOffId = wcLoanHelper.executeTransaction(loanId, "writeOff",
                    WorkingCapitalLoanRequestBuilders.chargeOff("03 January 2026", null));

            assertEntries(writeOffId, entries("DEBIT", writeOffExpense, amount(9015), "CREDIT", loanPortfolio, amount(9000), "CREDIT",
                    feesReceivable, amount(10), "CREDIT", penaltiesReceivable, amount(5)));

            wcLoanHelper.executeTransaction(loanId, "undoWriteOff", WorkingCapitalLoanRequestBuilders.undoWriteOff());

            assertStatus(loanId, STATUS_ACTIVE);
            assertCharge(loanId, feeId, amount(10), amount(10));
            assertCharge(loanId, penaltyId, amount(5), amount(5));
            assertBalance(loanId, 9000, 10, 5);
            assertEntries(writeOffId, Map.of());
        });
    }

    /**
     * With PRINCIPAL_ONLY, the principal charged back can be more than the principal that was paid. The loan then owes
     * more principal than at the start, and it closes when the customer pays that amount.
     */
    @Test
    void principalOnlyCanMakeMorePrincipalDueThanTheRepaymentPaid() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct("PRINCIPAL_ONLY", 100), 900);
            setBusinessDate("2026-01-02");
            addCharge(loanId, false, 10, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(60), "02 January 2026");
            assertPortions(loanId, repaymentId, 50, 10, 0);
            moveTo(loanId, "2026-01-03");

            chargeback(loanId, repaymentId, 60);

            assertOwed(loanId, 1010, 0, 0);
            moveTo(loanId, "2026-01-04");
            assertEqualBigDecimal(BigDecimal.ZERO, netAmortization(loanId), "discount fee income after the chargeback");

            makeWcRepayment(loanId, amount(1010), "04 January 2026");

            assertStatus(loanId, STATUS_CLOSED);
            assertEqualBigDecimal(amount(100), netAmortization(loanId), "discount fee income after the loan is paid");
        });
    }

    @Test
    void theMinimumPaymentsStayTheSameWhenTheSettingsAreOff() {
        runAt(START, () -> {
            final Long loanId = disburse(createProduct(PENALTY_FIRST, 0, false), 9000);
            setBusinessDate("2026-01-02");
            addCharge(loanId, false, 10, "02 January 2026");
            addCharge(loanId, true, 5, "02 January 2026");
            final Long repaymentId = makeWcRepayment(loanId, amount(80), "02 January 2026");
            moveTo(loanId, "2026-01-03");

            chargeback(loanId, repaymentId, 80);

            assertBalance(loanId, 9000, 10, 5);
            assertMinimumPayments(loanId, 1, 1000);
        });
    }

    private Long createProduct(final String strategy, final long discount) {
        return createProduct(RULE_BASED.equals(strategy) ? PENALTY_FIRST : List.of(), discount, true);
    }

    /** An empty order gives a PRINCIPAL_ONLY product. */
    private Long createProduct(final List<String> ruleOrder, final long discount, final boolean raisesMinimumPayments) {
        final Long rangeId = createDelinquencyRange(Utils.uniqueRandomStringGenerator("WCL_RCB_", 8), 1, 30);
        final Long bucketId = WorkingCapitalLoanDelinquencyRangeScheduleHelper
                .createWorkingCapitalLoanDelinquencyBucket(List.of(rangeId), 30, 0, amount(1000), FLAT_MINIMUM_PAYMENT).getResourceId();
        final Long breachId = breachHelper
                .create(breachHelper.createBreachRequest(Utils.randomStringGenerator("WC_BREACH_", 8), 30, "DAYS", "FLAT", amount(1000)));
        return productHelper.createWorkingCapitalLoanProduct(new WorkingCapitalLoanProductTestBuilder()
                .withName("WCL rule CB " + Utils.uniqueRandomStringGenerator("", 8)).withShortName(Utils.uniqueRandomStringGenerator("", 4))
                .withDiscount(amount(discount)).withDelinquencyBucketId(bucketId).withBreachId(breachId).withBreachGraceDays(0)
                .withCreditAllocation(List.of(
                        ruleOrder.isEmpty() ? principalOnlyChargebackRule() : ruleBasedChargebackRule(ruleOrder.toArray(String[]::new))))
                .withAccountingRule(AccountingRuleEnum.ACC_DEF_REV_AM).withFundSourceAccountId(id(fundSource))
                .withLoanPortfolioAccountId(id(loanPortfolio)).withTransfersInSuspenseAccountId(id(transfersSuspense))
                .withIncomeFromDiscountFeeAccountId(id(discountFeeIncome)).withReceivableFeeAccountId(id(feesReceivable))
                .withReceivablePenaltyAccountId(id(penaltiesReceivable)).withIncomeFromFeeAccountId(id(feeIncome))
                .withIncomeFromPenaltyAccountId(id(penaltyIncome)).withIncomeFromRecoveryAccountId(id(recoveryIncome))
                .withWriteOffAccountId(id(writeOffExpense)).withOverpaymentLiabilityAccountId(id(overpaymentLiability))
                .withDeferredIncomeLiabilityAccountId(id(deferredIncome)).withChargeOffExpenseAccountId(id(chargeOffExpense))
                .withIncomeFromChargeOffFeesAccountId(id(chargeOffFeeIncome))
                .withIncomeFromChargeOffPenaltyAccountId(id(chargeOffPenaltyIncome)).build()
                .chargeOffFraudExpenseAccountId(id(chargeOffFraudExpense)).chargebackRaisesDelinquencyMinimumPayment(raisesMinimumPayments)
                .chargebackRaisesBreachMinimumPayment(raisesMinimumPayments)).getResourceId();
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

    private void assertOwed(final Long loanId, final long principal, final long fee, final long penalty) {
        final GetBalance balance = getWcLoanDetails(loanId).getBalance();
        assertEqualBigDecimal(amount(principal), balance.getPrincipalOutstanding(), "principal outstanding");
        assertEqualBigDecimal(amount(fee), balance.getFeeOutstanding(), "fee outstanding");
        assertEqualBigDecimal(amount(penalty), balance.getPenaltyOutstanding(), "penalty outstanding");
    }

    private void assertChargedBack(final Long loanId, final List<Long> chargeIds, final int... expected) {
        final List<WorkingCapitalLoanChargeData> charges = wcLoanHelper.getCharges(loanId);
        assertEquals(Arrays.stream(expected).boxed().toList(),
                chargeIds.stream().map(chargeId -> findCharge(charges, chargeId).getAmountChargedBack().intValueExact()).toList(),
                "amount charged back on each fee");
    }

    private void assertChargedOff(final Long loanId, final Long chargeOffId, final long expected) {
        assertChargedOff(loanId, chargeOffId, expected, expected);
    }

    private void assertChargedOff(final Long loanId, final Long chargeOffId, final long expected, final long expectedPrincipal) {
        final GetWorkingCapitalLoanTransactionIdResponse chargeOff = wcLoanHelper.getTransaction(loanId, chargeOffId);
        assertEquals(Boolean.FALSE, chargeOff.getReversed(), "charge-off reversed");
        assertEqualBigDecimal(amount(expected), chargeOff.getTransactionAmount(), "charge-off amount");
        assertEquals(Boolean.TRUE, getWcLoanDetails(loanId).getChargedOff(), "loan charged off");
        assertEqualBigDecimal(BigDecimal.ZERO, ledgerOf(loanId, loanPortfolio), "loan portfolio");
        assertEqualBigDecimal(amount(expectedPrincipal), ledgerOf(loanId, chargeOffExpense), "charge-off expense");
    }

    private void assertFeeLedger(final Long loanId, final long receivable, final long income, final long chargeOffIncome,
            final long waived) {
        assertEqualBigDecimal(amount(receivable), ledgerOf(loanId, feesReceivable), "fees receivable");
        assertEqualBigDecimal(amount(income), incomeOf(loanId, feeIncome), "fee income");
        assertEqualBigDecimal(amount(chargeOffIncome), ledgerOf(loanId, chargeOffFeeIncome), "charge-off fee income");
        assertEqualBigDecimal(amount(waived), ledgerOf(loanId, writeOffExpense), "write-off expense");
    }

    private void assertStatus(final Long loanId, final String expected) {
        assertEquals(expected, getWcLoanDetails(loanId).getStatus().getCode(), "loan status");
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
        return ledgerOf(loanId, account).negate();
    }

    /** The net debit of the account from all the transactions of the loan. */
    private BigDecimal ledgerOf(final Long loanId, final Account account) {
        return allTransactions(loanId).stream()
                .map(transaction -> netEntries(transaction.getId()).getOrDefault(id(account), BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void assertEntries(final Long transactionId, final Map<Long, BigDecimal> expected) {
        assertEquals(expected, netEntries(transactionId), "journal entries of transaction " + transactionId);
    }

    /** The net debit of each account. A reversal has opposite entries, so its net amounts are zero and are left out. */
    private static Map<Long, BigDecimal> netEntries(final Long transactionId) {
        // The default page has 10 entries, which is less than a reversed charge-off has.
        final GetJournalEntriesTransactionIdResponse response = FeignCalls.ok(() -> FineractFeignClientHelper.getFineractFeignClient()
                .journalEntries().retrieveAllJournalEntries(Map.of("transactionId", "WC" + transactionId, "limit", 100)));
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
