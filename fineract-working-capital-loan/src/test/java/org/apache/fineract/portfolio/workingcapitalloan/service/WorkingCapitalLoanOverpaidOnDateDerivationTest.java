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
import java.util.List;
import java.util.Optional;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionAllocation;
import org.junit.jupiter.api.Test;

/**
 * The overpaid-on date is the first day of the overpaid period that is open at the end of the history. A refund or a
 * chargeback that uses all of the overpayment stops a period, and the next overpaying repayment starts a new one. A
 * repayment is allocated against the final discount fee, so a later discount fee adjustment is not yet an overpayment
 * on the day of the repayment.
 */
class WorkingCapitalLoanOverpaidOnDateDerivationTest {

    private final List<WorkingCapitalLoanTransaction> transactions = new ArrayList<>();
    private long nextId = 1;

    @Test
    void firstOverpayingRepaymentStartsThePeriod() {
        add(LoanTransactionType.REPAYMENT, "2026-01-05", "0", false);
        add(LoanTransactionType.REPAYMENT, "2026-01-10", "50", false);
        add(LoanTransactionType.REPAYMENT, "2026-01-15", "20", false);

        assertThat(start()).contains(LocalDate.of(2026, 1, 10));
    }

    @Test
    void fullRefundStopsThePeriodAndTheNextOverpaymentStartsANewOne() {
        add(LoanTransactionType.REPAYMENT, "2026-01-10", "50", false);
        add(LoanTransactionType.CREDIT_BALANCE_REFUND, "2026-01-12", "50", false);
        add(LoanTransactionType.REPAYMENT, "2026-01-20", "30", false);
        add(LoanTransactionType.CHARGEBACK, "2026-01-22", "10", true);

        assertThat(start()).contains(LocalDate.of(2026, 1, 20));
    }

    @Test
    void partialRefundKeepsThePeriodOpen() {
        add(LoanTransactionType.REPAYMENT, "2026-01-10", "50", false);
        add(LoanTransactionType.CREDIT_BALANCE_REFUND, "2026-01-12", "20", false);
        add(LoanTransactionType.REPAYMENT, "2026-01-20", "30", false);

        assertThat(start()).contains(LocalDate.of(2026, 1, 10));
    }

    @Test
    void chargebackThatUsesAllOfTheOverpaymentStopsThePeriod() {
        add(LoanTransactionType.REPAYMENT, "2026-01-10", "50", false);
        add(LoanTransactionType.CHARGEBACK, "2026-01-15", "50", false);
        add(LoanTransactionType.REPAYMENT, "2026-01-20", "10", false);

        assertThat(start()).contains(LocalDate.of(2026, 1, 20));
    }

    @Test
    void reversedChargebackDoesNotStopThePeriod() {
        add(LoanTransactionType.REPAYMENT, "2026-01-10", "50", false);
        add(LoanTransactionType.CHARGEBACK, "2026-01-15", "50", true);
        add(LoanTransactionType.REPAYMENT, "2026-01-20", "10", false);

        assertThat(start()).contains(LocalDate.of(2026, 1, 10));
    }

    @Test
    void transactionsAreReadInReplayOrder() {
        add(LoanTransactionType.REPAYMENT, "2026-01-20", "30", false);
        add(LoanTransactionType.CREDIT_BALANCE_REFUND, "2026-01-12", "50", false);
        add(LoanTransactionType.REPAYMENT, "2026-01-10", "50", false);

        assertThat(start()).contains(LocalDate.of(2026, 1, 20));
    }

    @Test
    void noOpenPeriodGivesNoDate() {
        add(LoanTransactionType.REPAYMENT, "2026-01-10", "50", false);
        add(LoanTransactionType.CREDIT_BALANCE_REFUND, "2026-01-12", "50", false);

        assertThat(start()).isEmpty();
    }

    @Test
    void transactionWithoutAllocationIsIgnored() {
        add(LoanTransactionType.REPAYMENT, "2026-01-10", "50", false);
        final WorkingCapitalLoanTransaction unallocated = transaction(LoanTransactionType.CREDIT_BALANCE_REFUND, "2026-01-12", false);
        when(unallocated.getAllocation()).thenReturn(null);
        transactions.add(unallocated);

        assertThat(start()).contains(LocalDate.of(2026, 1, 10));
    }

    @Test
    void adjustmentThatMakesTheLoanOverpaidStartsThePeriodAndSettlesTheLoan() {
        addRepayment("2026-01-05", "1080", "30");
        addAdjustment("2026-01-08", "50");

        assertThat(start()).contains(LocalDate.of(2026, 1, 8));
        assertThat(settledOn()).contains(LocalDate.of(2026, 1, 8));
    }

    @Test
    void adjustmentOfAnOverpaidLoanKeepsThePeriodOpen() {
        addRepayment("2026-01-05", "1120", "70");
        addAdjustment("2026-01-08", "50");

        assertThat(start()).contains(LocalDate.of(2026, 1, 5));
        assertThat(settledOn()).contains(LocalDate.of(2026, 1, 5));
    }

    @Test
    void adjustmentOfAClosedLoanStartsThePeriodButDoesNotMoveTheSettlement() {
        addRepayment("2026-01-05", "1100", "50");
        addAdjustment("2026-01-08", "50");

        assertThat(start()).contains(LocalDate.of(2026, 1, 8));
        assertThat(settledOn()).contains(LocalDate.of(2026, 1, 5));
    }

    @Test
    void repaymentBetweenTheLastDuePaymentAndTheAdjustmentSettlesTheLoan() {
        addRepayment("2026-01-05", "1080", "30");
        addRepayment("2026-01-07", "40", "40");
        addAdjustment("2026-01-08", "50");

        assertThat(start()).contains(LocalDate.of(2026, 1, 7));
        assertThat(settledOn()).contains(LocalDate.of(2026, 1, 7));
    }

    @Test
    void refundOfAllTheOverpaymentBeforeTheAdjustmentStopsThePeriod() {
        addRepayment("2026-01-05", "1200", "150");
        add(LoanTransactionType.CREDIT_BALANCE_REFUND, "2026-01-06", "100", false);
        addAdjustment("2026-01-08", "50");

        assertThat(start()).contains(LocalDate.of(2026, 1, 8));
        assertThat(settledOn()).contains(LocalDate.of(2026, 1, 5));
    }

    @Test
    void backdatedRepaymentBookedAfterTheAdjustmentSettlesTheLoanOnItsOwnDate() {
        addAdjustment("2026-01-04", "50");
        addRepayment("2026-01-02", "1060", "10");

        assertThat(start()).contains(LocalDate.of(2026, 1, 2));
        assertThat(settledOn()).contains(LocalDate.of(2026, 1, 2));
    }

    @Test
    void backdatedSurplusRepaymentDoesNotSettleTheLoanBeforeTheAdjustment() {
        addRepayment("2026-01-05", "1080", "30");
        addAdjustment("2026-01-08", "50");
        addRepayment("2026-01-06", "10", "10");

        assertThat(start()).contains(LocalDate.of(2026, 1, 8));
        assertThat(settledOn()).contains(LocalDate.of(2026, 1, 8));
    }

    private Optional<LocalDate> settledOn() {
        return WorkingCapitalLoanTransactionProcessor.findSettlementDate(transactions);
    }

    private void addRepayment(final String date, final String amount, final String overpaymentPortion) {
        add(LoanTransactionType.REPAYMENT, date, overpaymentPortion, false);
        when(transactions.getLast().getTransactionAmount()).thenReturn(new BigDecimal(amount));
    }

    private void addAdjustment(final String date, final String amount) {
        add(LoanTransactionType.DISCOUNT_FEE_ADJUSTMENT, date, "0", false);
        when(transactions.getLast().getTransactionAmount()).thenReturn(new BigDecimal(amount));
    }

    private Optional<LocalDate> start() {
        return WorkingCapitalLoanTransactionProcessor.findStartOfCurrentOverpayment(transactions);
    }

    private void add(final LoanTransactionType type, final String date, final String overpaymentPortion, final boolean reversed) {
        final WorkingCapitalLoanTransaction txn = transaction(type, date, reversed);
        final WorkingCapitalLoanTransactionAllocation allocation = mock(WorkingCapitalLoanTransactionAllocation.class);
        when(allocation.getOverpaymentPortion()).thenReturn(new BigDecimal(overpaymentPortion));
        when(txn.getAllocation()).thenReturn(allocation);
        transactions.add(txn);
    }

    private WorkingCapitalLoanTransaction transaction(final LoanTransactionType type, final String date, final boolean reversed) {
        final WorkingCapitalLoanTransaction txn = mock(WorkingCapitalLoanTransaction.class);
        final LocalDate transactionDate = LocalDate.parse(date);
        when(txn.getId()).thenReturn(nextId++);
        when(txn.getTypeOf()).thenReturn(type);
        when(txn.getTransactionAmount()).thenReturn(new BigDecimal("100"));
        when(txn.isReversed()).thenReturn(reversed);
        when(txn.getTransactionDate()).thenReturn(transactionDate);
        when(txn.getSubmittedOnDate()).thenReturn(transactionDate);
        when(txn.getCreatedDate()).thenReturn(Optional.empty());
        return txn;
    }
}
