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
package org.apache.fineract.accounting.journalentry.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.accounting.closure.domain.GLClosure;
import org.apache.fineract.accounting.common.AccountingConstants.AccrualAccountsForLoan;
import org.apache.fineract.accounting.common.AccountingConstants.CashAccountsForLoan;
import org.apache.fineract.accounting.journalentry.data.ChargePaymentDTO;
import org.apache.fineract.accounting.journalentry.data.LoanDTO;
import org.apache.fineract.accounting.journalentry.data.LoanTransactionDTO;
import org.apache.fineract.accounting.journalentry.data.LoanTransactionTypeDTO;
import org.apache.fineract.organisation.office.domain.Office;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LoanAccountingProcessorRefundChargeAmountTest {

    private static final Long PRODUCT_ID = 10L;
    private static final Long LOAN_ID = 100L;
    private static final Long OFFICE_ID = 1L;
    private static final String TXN_ID = "200";
    private static final String CURRENCY = "EUR";
    private static final LocalDate TXN_DATE = LocalDate.of(2026, 1, 1);

    // Negative values smaller than Float.MIN_NORMAL underflow to -0.0f, for which (-0.0f < 0) is false.
    private static final BigDecimal NEGATIVE_FEE = new BigDecimal("-5.25");
    private static final BigDecimal TINY_NEGATIVE_PENALTY = new BigDecimal("-1E-40");

    @Mock
    private AccountingProcessorHelper helper;
    @Mock
    private JournalEntryWritePlatformService journalEntryWritePlatformService;
    @Mock
    private LoanCommonAccountingHelper loanCommonAccountingHelper;
    @Mock
    private Office office;
    @Mock
    private GLClosure glClosure;

    @BeforeEach
    void setUp() {
        when(helper.getLatestClosureByBranch(OFFICE_ID)).thenReturn(glClosure);
        when(helper.getOfficeById(OFFICE_ID)).thenReturn(office);
    }

    @Test
    @SuppressWarnings("unchecked")
    void accrualProcessorUsesExactAbsForNegativeRefundChargeAmounts() {
        final AccrualBasedAccountingProcessorForLoan processor = new AccrualBasedAccountingProcessorForLoan(helper,
                journalEntryWritePlatformService, loanCommonAccountingHelper);

        processor.createJournalEntriesForLoan(refundLoanDto());

        final ArgumentCaptor<List<ChargePaymentDTO>> feeCaptor = ArgumentCaptor.forClass(List.class);
        final ArgumentCaptor<List<ChargePaymentDTO>> penaltyCaptor = ArgumentCaptor.forClass(List.class);

        verify(helper).createDebitJournalEntryForLoanCharges(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.FEES_RECEIVABLE.getValue()), eq(PRODUCT_ID), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("5.25")), feeCaptor.capture());
        verify(helper).createDebitJournalEntryForLoanCharges(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.PENALTIES_RECEIVABLE.getValue()), eq(PRODUCT_ID), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("1E-40")), penaltyCaptor.capture());

        assertEquals(new BigDecimal("5.25"), feeCaptor.getValue().get(0).getAmount());
        assertEquals(new BigDecimal("1E-40"), penaltyCaptor.getValue().get(0).getAmount());
    }

    @Test
    @SuppressWarnings("unchecked")
    void cashProcessorUsesExactAbsForNegativeRefundChargeAmounts() {
        final CashBasedAccountingProcessorForLoan processor = new CashBasedAccountingProcessorForLoan(helper,
                journalEntryWritePlatformService, loanCommonAccountingHelper);

        processor.createJournalEntriesForLoan(refundLoanDto());

        final ArgumentCaptor<List<ChargePaymentDTO>> feeCaptor = ArgumentCaptor.forClass(List.class);
        final ArgumentCaptor<List<ChargePaymentDTO>> penaltyCaptor = ArgumentCaptor.forClass(List.class);

        verify(helper).createDebitJournalEntryForLoanCharges(eq(office), eq(CURRENCY), eq(CashAccountsForLoan.INCOME_FROM_FEES.getValue()),
                eq(PRODUCT_ID), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE), eq(new BigDecimal("5.25")), feeCaptor.capture());
        verify(helper).createDebitJournalEntryForLoanCharges(eq(office), eq(CURRENCY),
                eq(CashAccountsForLoan.INCOME_FROM_PENALTIES.getValue()), eq(PRODUCT_ID), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("1E-40")), penaltyCaptor.capture());

        assertEquals(new BigDecimal("5.25"), feeCaptor.getValue().get(0).getAmount());
        assertEquals(new BigDecimal("1E-40"), penaltyCaptor.getValue().get(0).getAmount());
    }

    private static LoanDTO refundLoanDto() {
        final LoanTransactionTypeDTO type = mock(LoanTransactionTypeDTO.class);
        when(type.isRefundForActiveLoans()).thenReturn(true);

        final List<ChargePaymentDTO> feePayments = List.of(new ChargePaymentDTO(11L, NEGATIVE_FEE, 101L));
        final List<ChargePaymentDTO> penaltyPayments = List.of(new ChargePaymentDTO(22L, TINY_NEGATIVE_PENALTY, 202L));
        final BigDecimal fees = NEGATIVE_FEE.abs();
        final BigDecimal penalties = TINY_NEGATIVE_PENALTY.abs();
        final LoanTransactionDTO txn = new LoanTransactionDTO(OFFICE_ID, null, TXN_ID, TXN_DATE, type, fees.add(penalties), BigDecimal.ZERO,
                BigDecimal.ZERO, fees, penalties, BigDecimal.ZERO, false, penaltyPayments, feePayments, false, null, null, null, null, null,
                null);
        return new LoanDTO(LOAN_ID, PRODUCT_ID, OFFICE_ID, CURRENCY, false, false, true, List.of(txn), false, false, null, false, false,
                null, null, null);
    }
}
