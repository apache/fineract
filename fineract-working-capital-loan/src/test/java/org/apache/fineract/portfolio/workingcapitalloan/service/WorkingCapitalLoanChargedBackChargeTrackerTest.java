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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.data.TransactionDateAndAmountHolder;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanCharge;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanChargePaidBy;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelationRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanChargePaidByRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanChargeRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A fee of 10 that was paid on 2 January and charged back on 4 January. */
class WorkingCapitalLoanChargedBackChargeTrackerTest {

    private static final Long LOAN_ID = 1L;

    private final WorkingCapitalLoanChargeRepository chargeRepository = mock(WorkingCapitalLoanChargeRepository.class);
    private final WorkingCapitalLoanChargePaidByRepository paidByRepository = mock(WorkingCapitalLoanChargePaidByRepository.class);
    private final WorkingCapitalLoanTransactionRelationRepository relationRepository = mock(
            WorkingCapitalLoanTransactionRelationRepository.class);
    private final WorkingCapitalLoanChargedBackChargeTracker underTest = new WorkingCapitalLoanChargedBackChargeTracker(chargeRepository,
            paidByRepository, relationRepository);

    private final WorkingCapitalLoan loan = new WorkingCapitalLoan();
    private final WorkingCapitalLoanCharge charge = new WorkingCapitalLoanCharge();
    private final List<WorkingCapitalLoanChargePaidBy> payments = new ArrayList<>();
    private final List<WorkingCapitalLoanTransactionRelation> relations = new ArrayList<>();

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        MoneyHelper.initializeTenantRoundingMode("default", 4);
        loan.setId(LOAN_ID);
        charge.setId(5L);
        charge.setAmount(BigDecimal.TEN);
        charge.setAmountPaid(BigDecimal.ZERO);
        when(chargeRepository.findChargedBackCharges(LOAN_ID)).thenReturn(List.of(charge));
        when(paidByRepository.findActiveByChargeIdInLatestFirst(any())).thenAnswer(invocation -> payments.stream().sorted(Comparator
                .comparing((WorkingCapitalLoanChargePaidBy payment) -> payment.getWcLoanTransaction().getTransactionDate()).reversed())
                .toList());
        when(relationRepository.findActiveLinkedToCharges(any(), any())).thenReturn(relations);
        pay(2, "10");
        charge.chargeBack(BigDecimal.TEN);
        link(LoanTransactionType.CHARGEBACK, 4, 4, "60");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCacheForTenant("default");
    }

    @Test
    void theFullAmountIsOutstandingUntilItIsPaidAgain() {
        assertThat(underTest.outstanding(LOAN_ID)).isEqualByComparingTo("10");
        assertThat(underTest.reductions(loan)).isEmpty();
        verifyNoInteractions(paidByRepository, relationRepository);
    }

    @Test
    void onlyThePaymentsAfterTheChargebackReduceIt() {
        pay(5, "4");
        pay(8, "3");

        assertThat(underTest.outstanding(LOAN_ID)).isEqualByComparingTo("3");
        assertReductions(reduction(8, "3"), reduction(5, "4"));
    }

    /**
     * The due date of the charge is the transaction date of the waiver, but the customer owed the fee until 6 January.
     */
    @Test
    void aBackdatedWaiverReducesItOnTheDateOnWhichItWasBooked() {
        pay(5, "4");
        charge.setAmountWaived(new BigDecimal("6"));
        link(LoanTransactionType.WAIVE_CHARGES, 2, 6, "6");

        assertThat(underTest.outstanding(LOAN_ID)).isEqualByComparingTo("0");
        assertReductions(reduction(6, "6"), reduction(5, "4"));
    }

    @Test
    void theWriteOffReducesItOnItsDate() {
        charge.setAmountWrittenOff(BigDecimal.TEN);
        loan.setWrittenOffOnDate(date(9));

        assertThat(underTest.outstanding(LOAN_ID)).isEqualByComparingTo("0");
        assertReductions(reduction(9, "10"));
    }

    private void pay(final int day, final String amount) {
        charge.setAmountPaid(charge.getAmountPaid().add(new BigDecimal(amount)));
        payments.add(new WorkingCapitalLoanChargePaidBy(transaction(LoanTransactionType.REPAYMENT, day, day, amount), charge,
                new BigDecimal(amount)));
    }

    private void link(final LoanTransactionType type, final int day, final int submittedOnDay, final String amount) {
        relations.add(WorkingCapitalLoanTransactionRelation.linkToCharge(transaction(type, day, submittedOnDay, amount), charge,
                LoanTransactionRelationTypeEnum.RELATED));
    }

    private static WorkingCapitalLoanTransaction transaction(final LoanTransactionType type, final int day, final int submittedOnDay,
            final String amount) {
        final WorkingCapitalLoanTransaction transaction = mock(WorkingCapitalLoanTransaction.class);
        when(transaction.getTypeOf()).thenReturn(type);
        when(transaction.getTransactionDate()).thenReturn(date(day));
        when(transaction.getSubmittedOnDate()).thenReturn(date(submittedOnDay));
        when(transaction.getTransactionAmount()).thenReturn(new BigDecimal(amount));
        return transaction;
    }

    private void assertReductions(final TransactionDateAndAmountHolder... expected) {
        assertThat(underTest.reductions(loan)).usingRecursiveFieldByFieldElementComparator().containsExactly(expected);
    }

    private static TransactionDateAndAmountHolder reduction(final int day, final String amount) {
        return new TransactionDateAndAmountHolder(date(day), new BigDecimal(amount));
    }

    private static LocalDate date(final int day) {
        return LocalDate.of(2026, 1, day);
    }
}
