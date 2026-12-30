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
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargePaidBy;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanChargeWaiverWritePlatformServiceTest {

    private static final MonetaryCurrency EUR = new MonetaryCurrency("EUR", 2, null);
    private static final LocalDate CHARGE_OFF_DATE = LocalDate.of(2026, 1, 8);
    private static final LocalDate WAIVE_DATE = LocalDate.of(2026, 1, 10);
    private static final LocalDate DUE_DATE = LocalDate.of(2026, 1, 15);

    @Mock
    private LoanAssembler loanAssembler;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private LoanTransactionRepository loanTransactionRepository;
    @Mock
    private LoanUtilService loanUtilService;
    @Mock
    private LoanChargeValidator loanChargeValidator;
    @Mock
    private ReprocessLoanTransactionsService reprocessLoanTransactionsService;
    @Mock
    private LoanJournalEntryPoster loanJournalEntryPoster;
    @Mock
    private LoanChargeWriteHelper loanChargeWriteHelper;
    @Mock
    private LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService;
    @InjectMocks
    private LoanChargeWaiverWritePlatformService underTest;

    @Mock
    private Loan loan;
    @Mock
    private LoanCharge loanCharge;
    @Mock
    private LoanTransaction waive;
    @Mock
    private JsonCommand command;

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCache();
    }

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        MoneyHelper.initializeTenantRoundingMode("default", 6);
        final LoanChargePaidBy paidBy = org.mockito.Mockito.mock(LoanChargePaidBy.class);
        final LoanRepaymentScheduleInstallment installment = org.mockito.Mockito.mock(LoanRepaymentScheduleInstallment.class);
        when(command.entityId()).thenReturn(30L);
        when(command.getLoanId()).thenReturn(1L);
        when(loanTransactionRepository.findByIdAndLoanId(30L, 1L)).thenReturn(Optional.of(waive));
        when(waive.getTypeOf()).thenReturn(LoanTransactionType.WAIVE_CHARGES);
        when(waive.isNotReversed()).thenReturn(true);
        when(waive.getLoanChargesPaid()).thenReturn(Set.of(paidBy));
        when(waive.getLoan()).thenReturn(loan);
        lenient().when(waive.getTransactionDate()).thenReturn(WAIVE_DATE);
        when(paidBy.getLoanCharge()).thenReturn(loanCharge);
        when(loan.getId()).thenReturn(1L);
        when(loanAssembler.assembleFromInUserScope(1L)).thenReturn(loan);
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);
        when(loan.getCurrency()).thenReturn(EUR);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));
        when(installment.getInstallmentNumber()).thenReturn(1);
        when(installment.getFromDate()).thenReturn(LocalDate.of(2026, 1, 1));
        when(installment.getDueDate()).thenReturn(LocalDate.of(2026, 1, 21));
        when(installment.getFeeChargesWaived(EUR)).thenReturn(Money.of(EUR, BigDecimal.TEN));
        when(loanCharge.getChargeTimeType()).thenReturn(ChargeTimeType.SPECIFIED_DUE_DATE);
        when(loanCharge.getAmountWaived(EUR)).thenReturn(Money.of(EUR, BigDecimal.TEN));
        when(loanCharge.isWaived()).thenReturn(true);
        when(loanCharge.amountOutstanding()).thenReturn(BigDecimal.ZERO);
        when(loanCharge.getDueLocalDate()).thenReturn(DUE_DATE);
        when(loanCharge.getLoan()).thenReturn(loan);
    }

    @Test
    void undoWaiveOnChargedOffLoanReplaysTransactionsAfterTheWaiveIsReversed() {
        when(loan.isChargedOff()).thenReturn(true);
        when(loan.getChargedOffOnDate()).thenReturn(CHARGE_OFF_DATE);

        underTest.undoWaiveLoanCharge(command);

        final InOrder inOrder = inOrder(loanDeferredChargeWritePlatformService, waive, loanCharge, reprocessLoanTransactionsService);
        inOrder.verify(loanDeferredChargeWritePlatformService).restoreChargeLifecycleAdjustment(waive);
        inOrder.verify(waive).reverse();
        inOrder.verify(loanCharge).undoWaived();
        inOrder.verify(reprocessLoanTransactionsService).reprocessTransactions(loan);
    }

    @Test
    void undoWaiveOnLoanThatIsNotChargedOffDoesNotReplayTransactions() {
        when(loan.isChargedOff()).thenReturn(false);

        underTest.undoWaiveLoanCharge(command);

        verify(waive).reverse();
        verify(reprocessLoanTransactionsService, never()).reprocessTransactions(any(Loan.class));
    }
}
