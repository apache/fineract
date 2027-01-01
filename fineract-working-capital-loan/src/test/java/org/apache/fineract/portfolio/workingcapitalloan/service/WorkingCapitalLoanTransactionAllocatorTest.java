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
package org.apache.fineract.portfolio.workingcapitalloan.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanproduct.domain.AllocationType;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationStrategy;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationTransactionType;
import org.apache.fineract.portfolio.loanproduct.domain.PaymentAllocationTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBalance;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanCharge;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanChargePaidBy;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanCreditAllocationRule;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPaymentAllocationRule;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelation;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalPaymentAllocationType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The replay of a repayment of 160 on a loan with a principal of 1000 and a fee of 100. The fee was charged back and
 * waived after the repayment, and the replay starts with the waived amount on the fee.
 */
class WorkingCapitalLoanTransactionAllocatorTest {

    private static final LocalDate DATE = LocalDate.of(2026, 1, 2);
    private static final Long FEE = 1L;
    private static final Long PENALTY = 2L;

    private final WorkingCapitalLoanAllocationRequestFactory requestFactory = new WorkingCapitalLoanAllocationRequestFactory();
    private final WorkingCapitalLoanPaymentAllocationProcessor processor = new WorkingCapitalLoanPaymentAllocationProcessor();
    private final WorkingCapitalLoanTransactionAllocator underTest = new WorkingCapitalLoanTransactionAllocator(requestFactory, processor,
            new WorkingCapitalLoanAllocationApplier(new WorkingCapitalLoanChargePaymentHandler()), new WorkingCapitalLoanBalanceUpdater());
    private final WorkingCapitalLoanChargebackAllocator chargebackAllocator = new WorkingCapitalLoanChargebackAllocator(requestFactory,
            processor);
    private final List<WorkingCapitalLoanTransaction> transactions = new ArrayList<>();
    private final WorkingCapitalLoan loan = mock(WorkingCapitalLoan.class);
    private final List<WorkingCapitalLoanCharge> charges = new ArrayList<>();
    private WorkingCapitalLoanBalance balance;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        MoneyHelper.initializeTenantRoundingMode("default", 4);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, DATE)));
        rule(AllocationType.PENALTY, AllocationType.FEE, AllocationType.PRINCIPAL);
        when(loan.getPaymentAllocationRules()).thenReturn(List.of(new WorkingCapitalLoanPaymentAllocationRule(loan,
                PaymentAllocationTransactionType.DEFAULT, List.of(WorkingCapitalPaymentAllocationType.values()))));
        balance = WorkingCapitalLoanBalance.createFor(loan);
        balance.setPrincipal(new BigDecimal("1000"));
        charge(FEE, "100", false);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCacheForTenant("default");
    }

    @Test
    void aRepaymentWithoutALaterChargebackDoesNotPayAWaivedFee() {
        final WorkingCapitalLoanTransaction repayment = repayment("160");
        waiver(FEE, "100");
        replay();

        assertPortions(repayment, "160", "0", "0");
    }

    @Test
    void aRepaymentPaysTheFeeThatWasWaivedAfterItsChargeback() {
        final WorkingCapitalLoanTransaction repayment = repayment("160");
        chargeback(repayment, "100");
        waiver(FEE, "100");
        replay();

        assertPortions(repayment, "60", "100", "0");
    }

    @Test
    void aWaiverDoesNotCoverAChargebackThatComesAfterIt() {
        final WorkingCapitalLoanTransaction repayment = repayment("160");
        waiver(FEE, "100");
        chargeback(repayment, "100");
        replay();

        assertPortions(repayment, "160", "0", "0");
    }

    /** The chargeback takes back only 30, so 70 of the waived fee was never due again. */
    @Test
    void aRepaymentPaysNotMoreOfAWaivedFeeThanTheChargebackTakesBack() {
        final WorkingCapitalLoanTransaction repayment = repayment("160");
        chargeback(repayment, "30");
        waiver(FEE, "100");
        replay();

        assertPortions(repayment, "130", "30", "0");
    }

    /** The chargeback takes the penalty of 40 first, so only 60 of the fee is due again. */
    @Test
    void aPenaltyReducesTheWaivedFeeThatTheRepaymentPays() {
        charge(PENALTY, "40", true);
        final WorkingCapitalLoanTransaction repayment = repayment("160");
        chargeback(repayment, "100");
        waiver(FEE, "100");
        replay();

        assertPortions(repayment, "60", "60", "40");
    }

    @Test
    void aSecondChargedBackRepaymentPaysOnlyTheRestOfTheWaivedFee() {
        final WorkingCapitalLoanTransaction first = repayment("60");
        final WorkingCapitalLoanTransaction second = repayment("60");
        chargeback(first, "60");
        chargeback(second, "60");
        waiver(FEE, "100");
        replay();

        assertPortions(first, "0", "60", "0");
        assertPortions(second, "20", "40", "0");
    }

    /** The waiver takes the place of the 60 that the chargeback takes back, so 40 of the fee stays payable. */
    @ParameterizedTest(name = "chargeback of the first repayment: {0}")
    @ValueSource(booleans = { true, false })
    void aRepaymentWithoutAChargebackPaysTheFeeThatIsNotWaived(final boolean firstIsChargedBack) {
        final WorkingCapitalLoanTransaction first = repayment(firstIsChargedBack ? "60" : "40");
        final WorkingCapitalLoanTransaction second = repayment(firstIsChargedBack ? "40" : "60");
        chargeback(firstIsChargedBack ? first : second, "60");
        waiver(FEE, "60");
        replay();

        assertPortions(first, "0", firstIsChargedBack ? "60" : "40", "0");
        assertPortions(second, "0", firstIsChargedBack ? "40" : "60", "0");
    }

    /** The chargeback takes back 100, but only 60 is waived, because the last repayment paid 40 again. */
    @Test
    void aRepaymentBeforeTheChargebackDoesNotPayAFeeThatIsPaidInFull() {
        final WorkingCapitalLoanTransaction first = repayment("100");
        final WorkingCapitalLoanTransaction second = repayment("50");
        chargeback(first, "100");
        final WorkingCapitalLoanTransaction last = repayment("40");
        waiver(FEE, "60");
        replay();

        assertPortions(first, "0", "100", "0");
        assertPortions(second, "50", "0", "0");
        assertPortions(last, "0", "40", "0");
    }

    /**
     * The first chargeback is waived. The second repayment is charged back after the waiver, so it pays no waived fee.
     */
    @Test
    void aChargebackAfterTheWaiverDoesNotUseTheWaiverOfAnEarlierChargeback() {
        final WorkingCapitalLoanTransaction first = repayment("40");
        final WorkingCapitalLoanTransaction second = repayment("70");
        chargeback(first, "40");
        waiver(FEE, "100");
        chargeback(second, "35");
        replay();

        assertPortions(first, "0", "40", "0");
        assertPortions(second, "70", "0", "0");
    }

    /** The waiver covers only the first of the two chargebacks. The second one makes 70 of the fee due again. */
    @Test
    void aSecondChargebackOfTheSameRepaymentAfterTheWaiverKeepsTheSplits() {
        final WorkingCapitalLoanTransaction first = repayment("100");
        final WorkingCapitalLoanTransaction second = repayment("50");
        chargeback(first, "30");
        waiver(FEE, "30");
        final WorkingCapitalLoanTransaction lastChargeback = chargeback(first, "70");
        replay();

        assertPortions(first, "0", "100", "0");
        assertPortions(second, "50", "0", "0");
        assertPortions(lastChargeback, "0", "70", "0");
    }

    /**
     * The chargeback takes the principal first. Each decrease of the fee portion increases the principal portion, so
     * the chargeback takes back less of the fee, until the repayment pays only the 50 that is not waived.
     */
    @Test
    void aChargebackThatTakesThePrincipalFirstLeavesOnlyTheFeeThatIsNotWaived() {
        rule(AllocationType.PRINCIPAL, AllocationType.FEE, AllocationType.PENALTY);
        charges.getFirst().setAmount(new BigDecimal("90"));
        final WorkingCapitalLoanTransaction repayment = repayment("160");
        chargeback(repayment, "100");
        waiver(FEE, "40");
        replay();

        assertPortions(repayment, "110", "50", "0");
    }

    @Test
    void aChargebackThatTakesBackPrincipalOnlyLeavesTheFeeWaived() {
        when(loan.getCreditAllocationRules()).thenReturn(List.of());
        final WorkingCapitalLoanTransaction repayment = repayment("160");
        chargeback(repayment, "100");
        waiver(FEE, "100");
        replay();

        assertPortions(repayment, "160", "0", "0");
    }

    private WorkingCapitalLoanTransaction repayment(final String amount) {
        return add(WorkingCapitalLoanTransaction.repayment(loan, new BigDecimal(amount), null, DATE, null, null));
    }

    private WorkingCapitalLoanTransaction chargeback(final WorkingCapitalLoanTransaction repayment, final String amount) {
        final WorkingCapitalLoanTransaction chargeback = add(
                WorkingCapitalLoanTransaction.chargeback(loan, new BigDecimal(amount), null, DATE, null));
        chargeback.getLoanTransactionRelations()
                .add(new WorkingCapitalLoanTransactionRelation(chargeback, repayment, LoanTransactionRelationTypeEnum.CHARGEBACK));
        return chargeback;
    }

    private void waiver(final Long chargeId, final String amount) {
        final WorkingCapitalLoanTransaction waiver = add(
                WorkingCapitalLoanTransaction.chargeWaiver(loan, new BigDecimal(amount), DATE, null));
        final WorkingCapitalLoanCharge charge = chargesById().get(chargeId);
        charge.setAmountWaived(charge.getAmountWaived().add(waiver.getTransactionAmount()));
        waiver.getLoanTransactionRelations()
                .add(WorkingCapitalLoanTransactionRelation.linkToCharge(waiver, charge, LoanTransactionRelationTypeEnum.RELATED));
    }

    private WorkingCapitalLoanTransaction add(final WorkingCapitalLoanTransaction transaction) {
        transaction.setId((long) transactions.size() + 1);
        transactions.add(transaction);
        return transaction;
    }

    /**
     * Allocates the repayments and the chargebacks as a replay does. The charges have the waived amounts from the
     * start.
     */
    private void replay() {
        final WorkingCapitalLoanReplayedChargebacks replayed = new WorkingCapitalLoanReplayedChargebacks(loan, chargebackAllocator,
                transactions);
        final Map<Long, List<WorkingCapitalLoanChargePaidBy>> chargesPaidBy = new HashMap<>();
        final Map<Long, BigDecimal> chargedBack = new HashMap<>();
        for (final WorkingCapitalLoanTransaction transaction : transactions) {
            if (transaction.getTypeOf() == LoanTransactionType.REPAYMENT) {
                final WorkingCapitalLoanTransactionAllocator.Result result = underTest.allocate(loan, balance, charges, chargesById(),
                        transaction, replayed.after(transaction));
                replayed.repaymentReplayed(transaction, result.plan());
                chargesPaidBy.put(transaction.getId(), result.chargesPaidBy());
            } else if (transaction.getTypeOf() == LoanTransactionType.CHARGEBACK) {
                final WorkingCapitalLoanTransaction original = WorkingCapitalLoanReplayedChargebacks.chargedBackTransaction(transaction);
                chargebackAllocator.allocate(loan, balance, charges, transaction, original, chargesPaidBy.get(original.getId()),
                        chargedBack.get(original.getId()), replayed.payableWaivedAfter(transaction));
                chargedBack.merge(original.getId(), transaction.getTransactionAmount(), BigDecimal::add);
            }
        }
    }

    private Map<Long, WorkingCapitalLoanCharge> chargesById() {
        return charges.stream().collect(Collectors.toMap(WorkingCapitalLoanCharge::getId, Function.identity()));
    }

    private void rule(final AllocationType... order) {
        when(loan.getCreditAllocationRules()).thenReturn(List.of(new WorkingCapitalLoanCreditAllocationRule(loan,
                CreditAllocationTransactionType.CHARGEBACK, CreditAllocationStrategy.RULE_BASED, List.of(order))));
    }

    private void charge(final Long id, final String amount, final boolean penalty) {
        final WorkingCapitalLoanCharge charge = new WorkingCapitalLoanCharge();
        charge.setId(id);
        charge.setAmount(new BigDecimal(amount));
        charge.setAmountPaid(BigDecimal.ZERO);
        charge.setAmountWaived(BigDecimal.ZERO);
        charge.setPenaltyCharge(penalty);
        charge.setDueDate(DATE);
        charges.add(charge);
    }

    private static void assertPortions(final WorkingCapitalLoanTransaction transaction, final String principal, final String fee,
            final String penalty) {
        assertThat(transaction.getAllocation().getPrincipalPortion()).as("principal portion").isEqualByComparingTo(principal);
        assertThat(transaction.getAllocation().getFeeChargesPortion()).as("fee portion").isEqualByComparingTo(fee);
        assertThat(transaction.getAllocation().getPenaltyChargesPortion()).as("penalty portion").isEqualByComparingTo(penalty);
    }
}
