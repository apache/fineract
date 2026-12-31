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
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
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
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionAllocation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelation;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalPaymentAllocationType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The split of a chargeback. The repayment of 100 paid a penalty of 5, two fees of 10 and 15, and 70 of principal. The
 * rule takes back the penalties first, then the fees, then the principal.
 */
class WorkingCapitalLoanChargebackAllocatorTest {

    private static final LocalDate DATE = LocalDate.of(2026, 1, 4);
    private static final Long PENALTY = 1L;
    private static final Long FEE_1 = 2L;
    private static final Long FEE_2 = 3L;

    private final WorkingCapitalLoanChargebackAllocator underTest = new WorkingCapitalLoanChargebackAllocator(
            new WorkingCapitalLoanAllocationRequestFactory(), new WorkingCapitalLoanPaymentAllocationProcessor());
    private final WorkingCapitalLoan loan = mock(WorkingCapitalLoan.class);
    private final WorkingCapitalLoanTransaction repayment = mock(WorkingCapitalLoanTransaction.class);
    private final List<WorkingCapitalLoanCharge> charges = new ArrayList<>();
    private final List<WorkingCapitalLoanChargePaidBy> paidBy = new ArrayList<>();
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
        balance.setPrincipalPaid(new BigDecimal("70"));
        balance.setFee(new BigDecimal("25"));
        balance.setFeePaid(new BigDecimal("25"));
        balance.setPenalty(new BigDecimal("5"));
        balance.setPenaltyPaid(new BigDecimal("5"));
        paidCharge(PENALTY, "5", true);
        paidCharge(FEE_1, "10", false);
        paidCharge(FEE_2, "15", false);
        WorkingCapitalLoanTransactionAllocation.forPortions(repayment, new BigDecimal("70"), new BigDecimal("25"), new BigDecimal("5"),
                BigDecimal.ZERO);
        repaymentPortions("70");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCacheForTenant("default");
    }

    @Test
    void theFullChargebackTakesBackAllThatTheRepaymentPaid() {
        final WorkingCapitalLoanTransaction chargeback = chargeback("100", "0");

        assertPortions(chargeback, "70", "25", "5", "0");
        assertChargedBack(PENALTY, "5", "5");
        assertChargedBack(FEE_1, "10", "10");
        assertChargedBack(FEE_2, "15", "15");
        assertThat(linkedChargeIds(chargeback)).containsExactlyInAnyOrder(PENALTY, FEE_1, FEE_2);
        assertThat(balance.getFeeChargedBack()).isEqualByComparingTo("25");
        assertThat(balance.getFeeOutstanding()).isEqualByComparingTo("25");
        assertThat(balance.getPenaltyChargedBack()).isEqualByComparingTo("5");
        assertThat(balance.getPenaltyOutstanding()).isEqualByComparingTo("5");
        assertThat(balance.getPrincipalOutstanding()).isEqualByComparingTo("1000");
        assertThat(balance.getFeePaid()).as("the repayment still counts as paid").isEqualByComparingTo("25");
    }

    @Test
    void partialChargebacksTakeOnlyWhatTheEarlierOnesDidNotTake() {
        assertPortions(chargeback("8", "0"), "0", "3", "5", "0");
        assertPortions(chargeback("12", "8"), "0", "12", "0", "0");
        assertChargedBack(FEE_1, "10", "10");
        assertChargedBack(FEE_2, "5", "5");

        final WorkingCapitalLoanTransaction last = chargeback("80", "20");

        assertPortions(last, "70", "10", "0", "0");
        assertThat(linkedChargeIds(last)).containsExactly(FEE_2);
        assertChargedBack(PENALTY, "5", "5");
        assertChargedBack(FEE_1, "10", "10");
        assertChargedBack(FEE_2, "15", "15");
    }

    /**
     * The database does not keep the order of the payments of one repayment. The split must not depend on the order in
     * which the caller gives them. If it does, a replay between two chargebacks can take more than was paid on a fee.
     */
    @Test
    void theOrderOfThePaidByRowsDoesNotChangeTheSplit() {
        assertPortions(chargeback("8", "0"), "0", "3", "5", "0");
        assertChargedBack(FEE_1, "3", "3");
        assertChargedBack(FEE_2, "0", "0");

        Collections.reverse(paidBy);

        assertPortions(chargeback("15", "8"), "0", "15", "0", "0");
        assertChargedBack(FEE_1, "10", "10");
        assertChargedBack(FEE_2, "8", "8");
    }

    @Test
    void theOrderOfTheRuleDecidesWhatIsTakenFirst() {
        rule(AllocationType.PRINCIPAL, AllocationType.FEE, AllocationType.PENALTY);

        final WorkingCapitalLoanTransaction chargeback = chargeback("75", "0");

        assertPortions(chargeback, "70", "5", "0", "0");
        assertThat(linkedChargeIds(chargeback)).containsExactly(FEE_1);
        assertThat(charge(FEE_2).isPaid()).isTrue();
    }

    @Test
    void principalOnlyChangesNoCharge() {
        when(loan.getCreditAllocationRules()).thenReturn(List.of(new WorkingCapitalLoanCreditAllocationRule(loan,
                CreditAllocationTransactionType.CHARGEBACK, CreditAllocationStrategy.PRINCIPAL_ONLY, List.of())));

        assertAllPrincipal(chargeback("100", "0"));
    }

    @Test
    void aLoanWithoutARuleChangesNoCharge() {
        when(loan.getCreditAllocationRules()).thenReturn(List.of());

        assertAllPrincipal(chargeback("100", "0"));
    }

    @Test
    void theOverpaymentPaysTheChargesBackInTheOrderOfTheDefaultPaymentRule() {
        balance.setOverpaymentAmount(new BigDecimal("18"));

        final WorkingCapitalLoanTransaction chargeback = chargeback("100", "0");

        assertPortions(chargeback, "70", "12", "0", "18");
        assertChargedBack(PENALTY, "0", "0");
        assertChargedBack(FEE_1, "0", "0");
        assertChargedBack(FEE_2, "12", "12");
        assertThat(charge(FEE_1).isPaid()).as("paid back at once").isTrue();
        assertThat(linkedChargeIds(chargeback)).containsExactly(FEE_2);
        assertThat(balance.getOverpaymentAmount()).isEqualByComparingTo("0");
        assertThat(balance.getFeeOutstanding()).isEqualByComparingTo("12");
    }

    @Test
    void anOverpaymentThatCoversTheChargebackLeavesNothingDueAgain() {
        balance.setOverpaymentAmount(new BigDecimal("150"));

        final WorkingCapitalLoanTransaction chargeback = chargeback("100", "0");

        assertPortions(chargeback, "0", "0", "0", "100");
        assertThat(chargeback.getLoanTransactionRelations()).isEmpty();
        assertThat(balance.getOverpaymentAmount()).isEqualByComparingTo("50");
        assertThat(balance.hasChargedBackCharges()).isFalse();
    }

    /** The repayment of 100 was an overpayment of 40. A chargeback above the other 60 takes the overpayment back. */
    @Test
    void theOverpaidPartOfTheRepaymentIsTakenBackLast() {
        repaymentPortions("30");
        balance.setOverpaymentAmount(new BigDecimal("40"));

        assertPortions(chargeback("100", "0"), "30", "25", "5", "40");
        assertThat(balance.getOverpaymentAmount()).isEqualByComparingTo("0");
    }

    @Test
    void theOverpaidPartIsPrincipalWhenTheOverpaymentWasRefunded() {
        repaymentPortions("30");

        assertPortions(chargeback("100", "0"), "70", "25", "5", "0");
    }

    @Test
    void aReplayWritesTheNewSplitAndRemovesTheObsoleteLinks() {
        final WorkingCapitalLoanTransaction chargeback = chargeback("20", "0");
        assertPortions(chargeback, "0", "15", "5", "0");
        final WorkingCapitalLoanTransactionAllocation stored = chargeback.getAllocation();

        // The replay found that an earlier payment paid the penalty and the first fee.
        resetForReplay();
        paidBy.removeIf(payment -> !FEE_2.equals(payment.getWcLoanCharge().getId()));
        repaymentPortions("85");
        final WorkingCapitalLoanChargebackAllocator.Result result = allocate(chargeback, "0");

        assertThat(result.hadStoredAllocation()).isTrue();
        assertThat(result.allocationChanged()).isTrue();
        assertThat(result.allocation()).isSameAs(stored);
        assertPortions(chargeback, "5", "15", "0", "0");
        assertThat(linkedChargeIds(chargeback)).containsExactly(FEE_2);

        resetForReplay();
        assertThat(allocate(chargeback, "0").allocationChanged()).isFalse();
        assertThat(linkedChargeIds(chargeback)).containsExactly(FEE_2);
    }

    private void assertAllPrincipal(final WorkingCapitalLoanTransaction chargeback) {
        assertPortions(chargeback, "100", "0", "0", "0");
        charges.forEach(charge -> assertChargedBack(charge.getId(), "0", "0"));
        assertThat(chargeback.getLoanTransactionRelations()).isEmpty();
        assertThat(balance.hasChargedBackCharges()).isFalse();
    }

    private void resetForReplay() {
        balance.resetChargebacks();
        charges.forEach(charge -> charge.setAmountChargedBack(BigDecimal.ZERO));
    }

    private void rule(final AllocationType... order) {
        when(loan.getCreditAllocationRules()).thenReturn(List.of(new WorkingCapitalLoanCreditAllocationRule(loan,
                CreditAllocationTransactionType.CHARGEBACK, CreditAllocationStrategy.RULE_BASED, List.of(order))));
    }

    private void repaymentPortions(final String principal) {
        final WorkingCapitalLoanTransactionAllocation allocation = mock(WorkingCapitalLoanTransactionAllocation.class);
        when(allocation.getPrincipalPortion()).thenReturn(new BigDecimal(principal));
        when(repayment.getAllocation()).thenReturn(allocation);
    }

    private void paidCharge(final Long id, final String amount, final boolean penalty) {
        final WorkingCapitalLoanCharge charge = new WorkingCapitalLoanCharge();
        charge.setId(id);
        charge.setAmount(new BigDecimal(amount));
        charge.setAmountPaid(new BigDecimal(amount));
        charge.setPaid(true);
        charge.setPenaltyCharge(penalty);
        charge.setDueDate(DATE.minusDays(2));
        charges.add(charge);
        paidBy.add(new WorkingCapitalLoanChargePaidBy(repayment, charge, new BigDecimal(amount)));
    }

    private WorkingCapitalLoanTransaction chargeback(final String amount, final String alreadyChargedBack) {
        final WorkingCapitalLoanTransaction chargeback = WorkingCapitalLoanTransaction.chargeback(loan, new BigDecimal(amount), null, DATE,
                null);
        assertThat(allocate(chargeback, alreadyChargedBack).hadStoredAllocation()).isFalse();
        return chargeback;
    }

    private WorkingCapitalLoanChargebackAllocator.Result allocate(final WorkingCapitalLoanTransaction chargeback,
            final String alreadyChargedBack) {
        return underTest.allocate(loan, balance, charges, chargeback, repayment, paidBy, new BigDecimal(alreadyChargedBack));
    }

    private WorkingCapitalLoanCharge charge(final Long id) {
        return charges.stream().filter(charge -> id.equals(charge.getId())).findFirst().orElseThrow();
    }

    private void assertChargedBack(final Long chargeId, final String chargedBack, final String outstanding) {
        final WorkingCapitalLoanCharge charge = charge(chargeId);
        assertThat(charge.getAmountChargedBack()).as("charged back on charge " + chargeId).isEqualByComparingTo(chargedBack);
        assertThat(charge.getAmountOutstanding()).as("outstanding of charge " + chargeId).isEqualByComparingTo(outstanding);
        assertThat(charge.isPaid()).as("charge " + chargeId + " is paid").isEqualTo(new BigDecimal(outstanding).signum() == 0);
    }

    private static List<Long> linkedChargeIds(final WorkingCapitalLoanTransaction chargeback) {
        return chargeback.getLoanTransactionRelations().stream()
                .filter(relation -> relation.getRelationType() == LoanTransactionRelationTypeEnum.CHARGEBACK)
                .map(WorkingCapitalLoanTransactionRelation::getToCharge).map(WorkingCapitalLoanCharge::getId).toList();
    }

    private static void assertPortions(final WorkingCapitalLoanTransaction chargeback, final String principal, final String fee,
            final String penalty, final String overpayment) {
        final WorkingCapitalLoanTransactionAllocation allocation = chargeback.getAllocation();
        assertThat(allocation.getPrincipalPortion()).as("principal portion").isEqualByComparingTo(principal);
        assertThat(allocation.getFeeChargesPortion()).as("fee portion").isEqualByComparingTo(fee);
        assertThat(allocation.getPenaltyChargesPortion()).as("penalty portion").isEqualByComparingTo(penalty);
        assertThat(allocation.getOverpaymentPortion()).as("overpayment portion").isEqualByComparingTo(overpayment);
    }
}
