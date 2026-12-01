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
package org.apache.fineract.portfolio.loanaccount.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.BusinessEventListener;
import org.apache.fineract.infrastructure.event.business.domain.BusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanBalanceChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanAccrualTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanChargePaymentPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionMakeRepaymentPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * The on-receipt income of an NPA loan follows what the loan receives: repayment-type transactions and their undo,
 * never other balance changes such as a recalculation, an overdue penalty or a disbursement.
 */
@ExtendWith(MockitoExtension.class)
class LoanAccrualEventServiceTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2024, 3, 20);
    private static final LocalDate REPAYMENT_DATE = LocalDate.of(2024, 3, 15);

    @Mock
    private LoanAccrualsProcessingService loanAccrualsProcessingService;
    @Mock
    private LoanAccrualActivityProcessingService loanAccrualActivityProcessingService;
    @Mock
    private Loan loan;

    private final List<Registration> registrations = new ArrayList<>();

    private record Registration(Class<?> eventType, BusinessEventListener<BusinessEvent<?>> listener) {
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
        final BusinessEventNotifierService notifier = mock(BusinessEventNotifierService.class);
        doAnswer(invocation -> {
            registrations.add(new Registration(invocation.getArgument(0), invocation.getArgument(1)));
            return null;
        }).when(notifier).addPostBusinessEventListener(any(), any());
        new LoanAccrualEventService(notifier, loanAccrualsProcessingService, loanAccrualActivityProcessingService).addListeners();

        lenient().when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);
        lenient().when(loan.isOpen()).thenReturn(true);
        lenient().when(loan.isNpa()).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void repaymentOnAnNpaLoanRecognisesIncomeOnTheRepaymentDate() {
        publish(new LoanTransactionMakeRepaymentPostBusinessEvent(transaction(LoanTransactionType.REPAYMENT)));

        verify(loanAccrualsProcessingService).processAccrualsOnNpaLoanRepayment(loan, REPAYMENT_DATE);
    }

    @Test
    void chargePaymentOnAnNpaLoanRecognisesIncome() {
        publish(new LoanChargePaymentPostBusinessEvent(transaction(LoanTransactionType.CHARGE_PAYMENT)));

        verify(loanAccrualsProcessingService).processAccrualsOnNpaLoanRepayment(loan, REPAYMENT_DATE);
    }

    /** E2E LoanRecalculation UC3: a recalculation on a re-aged NPA loan must post nothing. */
    @Test
    void balanceChangeWithoutAReceiptPostsNothing() {
        publish(new LoanBalanceChangedBusinessEvent(loan));

        verify(loanAccrualsProcessingService, never()).processAccrualsOnNpaLoanRepayment(any(), any());
    }

    @Test
    void anAccrualCreatedOnAnNpaLoanDoesNotTriggerAnotherPass() {
        publish(new LoanAccrualTransactionCreatedBusinessEvent(transaction(LoanTransactionType.ACCRUAL)));

        verify(loanAccrualsProcessingService, never()).processAccrualsOnNpaLoanRepayment(any(), any());
    }

    @Test
    void undoingARepaymentFollowsTheIncomeOnTheBusinessDate() {
        final LoanTransaction undone = transaction(LoanTransactionType.REPAYMENT);
        publish(new LoanAdjustTransactionBusinessEvent(new LoanAdjustTransactionBusinessEvent.Data(undone)));

        verify(loanAccrualsProcessingService).processAccrualsOnNpaLoanRepayment(loan, BUSINESS_DATE);
    }

    @Test
    void aReplayedRepaymentReceivesNothingNew() {
        final LoanTransaction replayed = transaction(LoanTransactionType.REPAYMENT, new BigDecimal("50.00"));
        final LoanTransaction replacement = transaction(LoanTransactionType.REPAYMENT, new BigDecimal("50.00"));
        final LoanAdjustTransactionBusinessEvent.Data data = new LoanAdjustTransactionBusinessEvent.Data(replayed);
        data.setNewTransactionDetail(replacement);

        publish(new LoanAdjustTransactionBusinessEvent(data));

        verify(loanAccrualsProcessingService, never()).processAccrualsOnNpaLoanRepayment(any(), any());
    }

    @Test
    void anAdjustedRepaymentAmountFollowsTheIncomeOnItsDate() {
        final LoanTransaction adjusted = transaction(LoanTransactionType.REPAYMENT, new BigDecimal("50.00"));
        final LoanTransaction replacement = transaction(LoanTransactionType.REPAYMENT, new BigDecimal("30.00"));
        final LoanAdjustTransactionBusinessEvent.Data data = new LoanAdjustTransactionBusinessEvent.Data(adjusted);
        data.setNewTransactionDetail(replacement);

        publish(new LoanAdjustTransactionBusinessEvent(data));

        verify(loanAccrualsProcessingService).processAccrualsOnNpaLoanRepayment(loan, REPAYMENT_DATE);
    }

    @Test
    void undoingADisbursementPostsNothing() {
        final LoanTransaction undone = transaction(LoanTransactionType.DISBURSEMENT);
        publish(new LoanAdjustTransactionBusinessEvent(new LoanAdjustTransactionBusinessEvent.Data(undone)));

        verify(loanAccrualsProcessingService, never()).processAccrualsOnNpaLoanRepayment(any(), any());
    }

    @Test
    void repaymentOnAPerformingLoanPostsNothing() {
        when(loan.isNpa()).thenReturn(false);

        publish(new LoanTransactionMakeRepaymentPostBusinessEvent(transaction(LoanTransactionType.REPAYMENT)));

        verify(loanAccrualsProcessingService, never()).processAccrualsOnNpaLoanRepayment(any(), any());
    }

    @Test
    void closingRepaymentIsLeftToTheClosureAccrual() {
        when(loan.isOpen()).thenReturn(false);

        publish(new LoanTransactionMakeRepaymentPostBusinessEvent(transaction(LoanTransactionType.REPAYMENT)));

        verify(loanAccrualsProcessingService, never()).processAccrualsOnNpaLoanRepayment(any(), eq(REPAYMENT_DATE));
    }

    private LoanTransaction transaction(final LoanTransactionType type, final BigDecimal amount) {
        final LoanTransaction transaction = transaction(type);
        lenient().when(transaction.getAmount()).thenReturn(amount);
        return transaction;
    }

    private LoanTransaction transaction(final LoanTransactionType type) {
        final LoanTransaction transaction = mock(LoanTransaction.class);
        lenient().when(transaction.getTypeOf()).thenReturn(type);
        lenient().when(transaction.getLoan()).thenReturn(loan);
        lenient().when(transaction.isNotReversed()).thenReturn(true);
        lenient().when(transaction.getTransactionDate()).thenReturn(REPAYMENT_DATE);
        return transaction;
    }

    private void publish(final BusinessEvent<?> event) {
        for (Registration registration : registrations) {
            if (registration.eventType().isAssignableFrom(event.getClass())) {
                registration.listener().onBusinessEvent(event);
            }
        }
    }
}
