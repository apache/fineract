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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.accounting.closure.domain.GLClosure;
import org.apache.fineract.accounting.common.AccountingConstants.AccrualAccountsForLoan;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.journalentry.data.ChargePaymentDTO;
import org.apache.fineract.accounting.journalentry.data.ChargeTaxPaymentDTO;
import org.apache.fineract.accounting.journalentry.data.LoanChargeDTO;
import org.apache.fineract.accounting.journalentry.data.LoanDTO;
import org.apache.fineract.accounting.journalentry.data.LoanTransactionDTO;
import org.apache.fineract.accounting.journalentry.data.LoanTransactionTypeDTO;
import org.apache.fineract.organisation.office.domain.Office;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AccrualBasedAccountingProcessorForLoanDeferredChargeTest {

    private static final Long PRODUCT_ID = 10L;
    private static final Long LOAN_ID = 100L;
    private static final Long OFFICE_ID = 1L;
    private static final String TXN_ID = "200";
    private static final String CURRENCY = "EUR";
    private static final LocalDate TXN_DATE = LocalDate.of(2026, 1, 1);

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
    @Mock
    private GLAccount deferredLiability;
    @Mock
    private GLAccount feeIncome;
    @Mock
    private GLAccount interestIncome;
    @Mock
    private GLAccount feesReceivable;
    @Mock
    private GLAccount chargeOffExpense;
    @Mock
    private GLAccount lossesWrittenOff;
    @Mock
    private GLAccount fundSource;
    @Mock
    private GLAccount loanPortfolio;
    @Mock
    private GLAccount incomeFromChargeOffFees;

    private AccrualBasedAccountingProcessorForLoan underTest;

    @BeforeEach
    void setUp() {
        underTest = new AccrualBasedAccountingProcessorForLoan(helper, journalEntryWritePlatformService, loanCommonAccountingHelper);
        when(helper.getLatestClosureByBranch(OFFICE_ID)).thenReturn(glClosure);
        when(helper.getOfficeById(OFFICE_ID)).thenReturn(office);
        when(helper.getLinkedGLAccountForLoanProduct(eq(PRODUCT_ID), eq(AccrualAccountsForLoan.DEFERRED_INCOME_LIABILITY.getValue()),
                isNull())).thenReturn(deferredLiability);
        when(helper.getLinkedGLAccountForLoanProduct(eq(PRODUCT_ID), eq(AccrualAccountsForLoan.INCOME_FROM_FEES.getValue()), isNull()))
                .thenReturn(feeIncome);
        when(helper.getLinkedGLAccountForLoanProduct(eq(PRODUCT_ID), eq(AccrualAccountsForLoan.INTEREST_ON_LOANS.getValue()), isNull()))
                .thenReturn(interestIncome);
        when(helper.getLinkedGLAccountForLoanProduct(eq(PRODUCT_ID), eq(AccrualAccountsForLoan.FEES_RECEIVABLE.getValue()), isNull()))
                .thenReturn(feesReceivable);
        when(helper.getLinkedGLAccountForLoanProduct(eq(PRODUCT_ID), eq(AccrualAccountsForLoan.CHARGE_OFF_EXPENSE.getValue()), isNull()))
                .thenReturn(chargeOffExpense);
        when(helper.getLinkedGLAccountForLoanProduct(eq(PRODUCT_ID), eq(AccrualAccountsForLoan.LOSSES_WRITTEN_OFF.getValue()), isNull()))
                .thenReturn(lossesWrittenOff);
        when(helper.getLinkedGLAccountForLoanProduct(eq(PRODUCT_ID), eq(AccrualAccountsForLoan.FUND_SOURCE.getValue()), isNull()))
                .thenReturn(fundSource);
        when(helper.getLinkedGLAccountForLoanProduct(eq(PRODUCT_ID), eq(AccrualAccountsForLoan.LOAN_PORTFOLIO.getValue()), isNull()))
                .thenReturn(loanPortfolio);
        when(helper.getLinkedGLAccountForLoanProduct(eq(PRODUCT_ID), eq(AccrualAccountsForLoan.INCOME_FROM_CHARGE_OFF_FEES.getValue()),
                isNull())).thenReturn(incomeFromChargeOffFees);
        when(deferredLiability.getId()).thenReturn(1L);
        when(feeIncome.getId()).thenReturn(2L);
        when(interestIncome.getId()).thenReturn(3L);
        when(feesReceivable.getId()).thenReturn(4L);
        when(chargeOffExpense.getId()).thenReturn(5L);
        when(lossesWrittenOff.getId()).thenReturn(6L);
        when(fundSource.getId()).thenReturn(7L);
        when(loanPortfolio.getId()).thenReturn(8L);
        when(incomeFromChargeOffFees.getId()).thenReturn(9L);
        when(loanCommonAccountingHelper.filterTaxPayments(any(), eq(false))).thenReturn(List.of());
        when(loanCommonAccountingHelper.sumTaxAmounts(any())).thenReturn(BigDecimal.ZERO);
    }

    @Test
    void deferredChargePostsFeesReceivableAgainstDeferredIncome() {
        final LoanTransactionTypeDTO type = mockType(true, false, false, false, false, false);
        final LoanTransactionDTO txn = transaction(type, new BigDecimal("10.00"), BigDecimal.ZERO, new BigDecimal("10.00"), List.of(),
                null);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createJournalEntriesForLoan(eq(office), eq(CURRENCY), eq(AccrualAccountsForLoan.FEES_RECEIVABLE.getValue()),
                eq(AccrualAccountsForLoan.DEFERRED_INCOME_LIABILITY.getValue()), eq(PRODUCT_ID), isNull(), eq(LOAN_ID), eq(TXN_ID),
                eq(TXN_DATE), eq(new BigDecimal("10.00")));
    }

    @Test
    void deferredChargeAmortizationPostsFeeAndInterestIncome() {
        final LoanTransactionTypeDTO type = mockType(false, true, false, false, false, false);
        final LoanTransactionDTO txn = transaction(type, new BigDecimal("3.00"), new BigDecimal("1.00"), new BigDecimal("2.00"), List.of(),
                null);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("2.00")), eq(feeIncome));
        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("1.00")), eq(interestIncome));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("3.00")), eq(deferredLiability));
    }

    @Test
    void deferredChargeAmortizationSplitsFeeIncomePerChargeMapping() {
        final LoanTransactionTypeDTO type = mockType(false, true, false, false, false, false);
        final List<ChargePaymentDTO> feePayments = List.of(new ChargePaymentDTO(55L, new BigDecimal("2.00"), 500L, true));
        final LoanTransactionDTO txn = transaction(type, new BigDecimal("2.00"), BigDecimal.ZERO, new BigDecimal("2.00"), feePayments,
                null);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createCreditJournalEntryForLoanCharges(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.INCOME_FROM_FEES.getValue()), eq(PRODUCT_ID), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("2.00")), eq(feePayments));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("2.00")), eq(deferredLiability));
    }

    @Test
    void deferredChargeAmortizationOnChargedOffLoanUsesChargeOffExpense() {
        final LoanTransactionTypeDTO type = mockType(false, true, false, false, false, false);
        final LoanTransactionDTO txn = transaction(type, new BigDecimal("5.00"), BigDecimal.ZERO, new BigDecimal("5.00"), List.of(), null);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), true, false));

        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("5.00")), eq(chargeOffExpense));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("5.00")), eq(deferredLiability));
    }

    @Test
    void deferredChargeAmortizationOnWrittenOffLoanCreditsLossesWrittenOff() {
        final LoanTransactionTypeDTO type = mockType(false, true, false, false, false, false);
        final LoanTransactionDTO txn = transaction(type, new BigDecimal("5.00"), new BigDecimal("2.00"), new BigDecimal("3.00"), List.of(),
                null);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, true));

        // Fee + interest portions share LOSSES_WRITTEN_OFF and are merged in the balance holder.
        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("5.00")), eq(lossesWrittenOff));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("5.00")), eq(deferredLiability));
        verify(helper, never()).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE), any(),
                eq(feeIncome));
        verify(helper, never()).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE), any(),
                eq(interestIncome));
    }

    @Test
    void deferredChargeAmortizationAdjustmentDebitsFeeAndInterestIncome() {
        final LoanTransactionTypeDTO type = mockType(false, false, true, false, false, false);
        final LoanTransactionDTO txn = transaction(type, new BigDecimal("3.00"), new BigDecimal("1.00"), new BigDecimal("2.00"), List.of(),
                null);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("2.00")), eq(feeIncome));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("1.00")), eq(interestIncome));
        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("3.00")), eq(deferredLiability));
    }

    @Test
    void deferredChargeAmortizationAdjustmentSplitsFeeIncomePerChargeMapping() {
        final LoanTransactionTypeDTO type = mockType(false, false, true, false, false, false);
        final List<ChargePaymentDTO> feePayments = List.of(new ChargePaymentDTO(55L, new BigDecimal("2.00"), 500L, true));
        final LoanTransactionDTO txn = transaction(type, new BigDecimal("2.00"), BigDecimal.ZERO, new BigDecimal("2.00"), feePayments,
                null);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createDebitJournalEntryForLoanCharges(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.INCOME_FROM_FEES.getValue()), eq(PRODUCT_ID), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("2.00")), eq(feePayments));
        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("2.00")), eq(deferredLiability));
    }

    @Test
    void amortizedChargeAdjustmentDebitsDeferredIncomeNotFeeIncome() {
        final LoanTransactionTypeDTO type = mockType(false, false, false, true, false, false);
        final LoanChargeDTO chargeDTO = new LoanChargeDTO(55L, false, true, true);
        final LoanTransactionDTO txn = transaction(type, new BigDecimal("10.00"), BigDecimal.ZERO, new BigDecimal("10.00"), List.of(),
                chargeDTO);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("10.00")), eq(feesReceivable));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.DEFERRED_INCOME_LIABILITY.getValue()), eq(PRODUCT_ID), isNull(), eq(LOAN_ID), eq(TXN_ID),
                eq(TXN_DATE), eq(new BigDecimal("10.00")));
        verify(helper, never()).createDebitJournalEntryForLoanCharges(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.INCOME_FROM_FEES.getValue()), eq(PRODUCT_ID), eq(55L), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("10.00")));
    }

    @Test
    void amortizedChargeAdjustmentAllocatedToPrincipalCreditsPortfolioAndDebitsDeferred() {
        final LoanTransactionTypeDTO type = mockType(false, false, false, true, false, false);
        final LoanChargeDTO chargeDTO = new LoanChargeDTO(55L, false, true, true);
        final LoanTransactionDTO txn = new LoanTransactionDTO(OFFICE_ID, null, TXN_ID, TXN_DATE, type, new BigDecimal("10.00"),
                new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, List.of(), List.of(),
                false, null, chargeDTO, null, null, null, null);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("10.00")), eq(loanPortfolio));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.DEFERRED_INCOME_LIABILITY.getValue()), eq(PRODUCT_ID), isNull(), eq(LOAN_ID), eq(TXN_ID),
                eq(TXN_DATE), eq(new BigDecimal("10.00")));
    }

    @Test
    void amortizedChargeAdjustmentOnChargedOffLoanDebitsFeeIncomeLikeNonAmortizedNotDeferredLiability() {
        final LoanTransactionTypeDTO type = mockType(false, false, false, true, false, false);
        final LoanChargeDTO chargeDTO = new LoanChargeDTO(55L, false, true, true);
        final LoanTransactionDTO txn = transaction(type, new BigDecimal("7.00"), BigDecimal.ZERO, new BigDecimal("7.00"), List.of(),
                chargeDTO);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), true, false));

        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("7.00")), eq(incomeFromChargeOffFees));
        verify(helper).createDebitJournalEntryForLoanCharges(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.INCOME_FROM_FEES.getValue()), eq(PRODUCT_ID), eq(55L), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("7.00")));
        verify(helper, never()).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.DEFERRED_INCOME_LIABILITY.getValue()), eq(PRODUCT_ID), isNull(), eq(LOAN_ID), eq(TXN_ID),
                eq(TXN_DATE), eq(new BigDecimal("7.00")));
        verify(helper, never()).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.CHARGE_OFF_EXPENSE.getValue()), eq(PRODUCT_ID), isNull(), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("7.00")));
    }

    @Test
    void amortizedWaiveWithSplitExpensesRecognizedIncomeAndCancelsDeferredIncome() {
        final LoanTransactionTypeDTO type = mockType(false, false, false, false, true, false);
        final LoanChargeDTO chargeDTO = new LoanChargeDTO(55L, false, true, true);
        final LoanTransactionDTO txn = transaction(type, new BigDecimal("10.00"), BigDecimal.ZERO, new BigDecimal("3.00"), List.of(),
                chargeDTO);
        txn.setUnrecognizedIncomePortion(new BigDecimal("7.00"));
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(AccrualAccountsForLoan.LOSSES_WRITTEN_OFF.getValue()),
                eq(PRODUCT_ID), isNull(), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE), eq(new BigDecimal("3.00")));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.DEFERRED_INCOME_LIABILITY.getValue()), eq(PRODUCT_ID), isNull(), eq(LOAN_ID), eq(TXN_ID),
                eq(TXN_DATE), eq(new BigDecimal("7.00")));
        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("10.00")), eq(feesReceivable));
    }

    @Test
    void amortizedFeeRefundSplitsRecognizedIncomeAndDeferredIncome() {
        final LoanTransactionTypeDTO type = mock(LoanTransactionTypeDTO.class);
        when(type.isFeeRefund()).thenReturn(true);
        final LoanTransactionDTO txn = new LoanTransactionDTO(OFFICE_ID, null, TXN_ID, TXN_DATE, type, new BigDecimal("4.00"),
                new BigDecimal("4.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, List.of(), List.of(),
                false, null, null, null, null, null, null);
        txn.setUnrecognizedIncomePortion(new BigDecimal("1.00"));
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("4.00")), eq(loanPortfolio));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("3.00")), eq(feeIncome));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("1.00")), eq(deferredLiability));
    }

    @Test
    void overpaidFeeRefundDebitsTheFullDeferredPart() {
        final GLAccount overpayment = mock(GLAccount.class);
        when(overpayment.getId()).thenReturn(10L);
        when(helper.getLinkedGLAccountForLoanProduct(eq(PRODUCT_ID), eq(AccrualAccountsForLoan.OVERPAYMENT.getValue()), isNull()))
                .thenReturn(overpayment);
        final LoanTransactionTypeDTO type = mock(LoanTransactionTypeDTO.class);
        when(type.isFeeRefund()).thenReturn(true);
        final LoanTransactionDTO txn = new LoanTransactionDTO(OFFICE_ID, null, TXN_ID, TXN_DATE, type, new BigDecimal("7.50"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("7.50"), false, List.of(), List.of(),
                false, null, null, null, null, null, null);
        txn.setUnrecognizedIncomePortion(new BigDecimal("7.17"));
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("7.50")), eq(overpayment));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("0.33")), eq(feeIncome));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("7.17")), eq(deferredLiability));
    }

    @Test
    void feeRefundDebitsInterestIncomeForTheIncomeThatTheAmortizationCreditedThere() {
        final LoanTransactionTypeDTO type = mock(LoanTransactionTypeDTO.class);
        when(type.isFeeRefund()).thenReturn(true);
        final LoanTransactionDTO txn = new LoanTransactionDTO(OFFICE_ID, null, TXN_ID, TXN_DATE, type, new BigDecimal("4.00"),
                new BigDecimal("4.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, List.of(), List.of(),
                false, null, null, null, null, null, null);
        txn.setUnrecognizedIncomePortion(new BigDecimal("1.00"));
        txn.setRecognizedInterestIncomePortion(new BigDecimal("3.00"));
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("3.00")), eq(interestIncome));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("1.00")), eq(deferredLiability));
        verify(helper, never()).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE), any(),
                eq(feeIncome));
    }

    @Test
    void feeRefundOnAChargedOffLoanDebitsInterestIncomeForAnInterestIncomeCharge() {
        final LoanTransactionTypeDTO type = mock(LoanTransactionTypeDTO.class);
        when(type.isFeeRefund()).thenReturn(true);
        final LoanTransactionDTO txn = new LoanTransactionDTO(OFFICE_ID, null, TXN_ID, TXN_DATE, type, new BigDecimal("4.00"),
                new BigDecimal("3.00"), BigDecimal.ZERO, new BigDecimal("1.00"), BigDecimal.ZERO, BigDecimal.ZERO, false, List.of(),
                List.of(), false, null, null, null, null, null, null);
        txn.setUnrecognizedIncomePortion(BigDecimal.ZERO);
        txn.setRecognizedInterestIncomePortion(new BigDecimal("4.00"));
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), true, false));

        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("4.00")), eq(incomeFromChargeOffFees));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("4.00")), eq(interestIncome));
    }

    @Test
    void amortizedWaiveDebitsDeferredIncomeNotLossesWrittenOff() {
        final LoanTransactionTypeDTO type = mockType(false, false, false, false, true, false);
        final LoanChargeDTO chargeDTO = new LoanChargeDTO(55L, false, true, true);
        final LoanTransactionDTO txn = transaction(type, new BigDecimal("10.00"), BigDecimal.ZERO, new BigDecimal("10.00"), List.of(),
                chargeDTO);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createJournalEntriesForLoan(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.DEFERRED_INCOME_LIABILITY.getValue()), eq(AccrualAccountsForLoan.FEES_RECEIVABLE.getValue()),
                eq(PRODUCT_ID), isNull(), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE), eq(new BigDecimal("10.00")));
    }

    @Test
    void amortizedWaiveOnChargedOffLoanPostsNoJournalEntries() {
        final LoanTransactionTypeDTO type = mockType(false, false, false, false, true, false);
        final LoanChargeDTO chargeDTO = new LoanChargeDTO(55L, false, true, true);
        final LoanTransactionDTO txn = transaction(type, new BigDecimal("10.00"), BigDecimal.ZERO, new BigDecimal("10.00"), List.of(),
                chargeDTO);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), true, false));

        verify(helper, never()).createJournalEntriesForLoan(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.DEFERRED_INCOME_LIABILITY.getValue()), eq(AccrualAccountsForLoan.FEES_RECEIVABLE.getValue()),
                eq(PRODUCT_ID), isNull(), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE), eq(new BigDecimal("10.00")));
        verify(helper, never()).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.LOSSES_WRITTEN_OFF.getValue()), eq(PRODUCT_ID), isNull(), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("10.00")));
        verify(helper, never()).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("10.00")), eq(feesReceivable));
    }

    @Test
    void amortizedWaiveWithoutDeferredBalanceKeepsLossesWrittenOffPath() {
        final LoanTransactionTypeDTO type = mockType(false, false, false, false, true, false);
        final LoanChargeDTO chargeDTO = new LoanChargeDTO(55L, false, true, false);
        final LoanTransactionDTO txn = transaction(type, new BigDecimal("10.00"), BigDecimal.ZERO, new BigDecimal("10.00"), List.of(),
                chargeDTO);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("10.00")), eq(feesReceivable));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(AccrualAccountsForLoan.LOSSES_WRITTEN_OFF.getValue()),
                eq(PRODUCT_ID), isNull(), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE), eq(new BigDecimal("10.00")));
        verify(helper, never()).createJournalEntriesForLoan(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.DEFERRED_INCOME_LIABILITY.getValue()), eq(AccrualAccountsForLoan.FEES_RECEIVABLE.getValue()),
                eq(PRODUCT_ID), isNull(), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE), eq(new BigDecimal("10.00")));
    }

    @Test
    void nonAmortizedWaiveKeepsLossesWrittenOffPath() {
        final LoanTransactionTypeDTO type = mockType(false, false, false, false, true, false);
        final LoanChargeDTO chargeDTO = new LoanChargeDTO(55L, false, false);
        final LoanTransactionDTO txn = transaction(type, new BigDecimal("10.00"), BigDecimal.ZERO, new BigDecimal("10.00"), List.of(),
                chargeDTO);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("10.00")), eq(feesReceivable));
        verify(helper).createDebitJournalEntryForLoan(eq(office), eq(CURRENCY), eq(AccrualAccountsForLoan.LOSSES_WRITTEN_OFF.getValue()),
                eq(PRODUCT_ID), isNull(), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE), eq(new BigDecimal("10.00")));
        verify(helper, never()).createJournalEntriesForLoan(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.DEFERRED_INCOME_LIABILITY.getValue()), eq(AccrualAccountsForLoan.FEES_RECEIVABLE.getValue()),
                eq(PRODUCT_ID), isNull(), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE), eq(new BigDecimal("10.00")));
    }

    @Test
    void repaymentAtDisbursementKeepsTaxLiabilityForNonAmortizedFee() {
        final LoanTransactionTypeDTO type = mockType(false, false, false, false, false, true);
        final List<ChargePaymentDTO> feePayments = List.of(new ChargePaymentDTO(55L, new BigDecimal("10.00"), 500L, false));
        final List<ChargeTaxPaymentDTO> feeTaxPayments = List.of(new ChargeTaxPaymentDTO(500L, 900L, new BigDecimal("2.00"), false));
        when(loanCommonAccountingHelper.filterTaxPayments(any(), eq(false))).thenReturn(feeTaxPayments);
        when(loanCommonAccountingHelper.sumTaxAmounts(feeTaxPayments)).thenReturn(new BigDecimal("2.00"));
        when(loanCommonAccountingHelper.computeNetChargePayments(eq(feePayments), eq(feeTaxPayments)))
                .thenReturn(List.of(new ChargePaymentDTO(55L, new BigDecimal("8.00"), 500L, false)));
        final LoanTransactionDTO txn = new LoanTransactionDTO(OFFICE_ID, null, TXN_ID, TXN_DATE, type, new BigDecimal("10.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO, false, List.of(), feePayments,
                false, null, null, null, null, null, null);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createCreditJournalEntryForLoanCharges(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.INCOME_FROM_FEES.getValue()), eq(PRODUCT_ID), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("8.00")), any());
        verify(loanCommonAccountingHelper).createTaxLiabilityCreditEntries(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(feeTaxPayments));
    }

    @Test
    void repaymentAtDisbursementKeepsTaxOnNonAmortizedPortionWhenMixedWithAmortized() {
        final LoanTransactionTypeDTO type = mockType(false, false, false, false, false, true);
        final ChargePaymentDTO amortizedFee = new ChargePaymentDTO(55L, new BigDecimal("10.00"), 500L, true);
        final ChargePaymentDTO nonAmortizedFee = new ChargePaymentDTO(66L, new BigDecimal("5.00"), 600L, false);
        final List<ChargePaymentDTO> feePayments = List.of(amortizedFee, nonAmortizedFee);
        final List<ChargeTaxPaymentDTO> feeTaxPayments = List.of(new ChargeTaxPaymentDTO(600L, 900L, new BigDecimal("1.00"), false));
        when(loanCommonAccountingHelper.filterTaxPayments(any(), eq(false))).thenReturn(feeTaxPayments);
        when(loanCommonAccountingHelper.sumTaxAmounts(feeTaxPayments)).thenReturn(new BigDecimal("1.00"));
        when(loanCommonAccountingHelper.computeNetChargePayments(any(), eq(feeTaxPayments)))
                .thenReturn(List.of(new ChargePaymentDTO(66L, new BigDecimal("4.00"), 600L, false)));
        final LoanTransactionDTO txn = new LoanTransactionDTO(OFFICE_ID, null, TXN_ID, TXN_DATE, type, new BigDecimal("15.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("15.00"), BigDecimal.ZERO, BigDecimal.ZERO, false, List.of(), feePayments,
                false, null, null, null, null, null, null);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("10.00")), eq(feesReceivable));
        verify(helper).createCreditJournalEntryForLoanCharges(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.INCOME_FROM_FEES.getValue()), eq(PRODUCT_ID), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("4.00")), any());
        verify(loanCommonAccountingHelper).createTaxLiabilityCreditEntries(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(feeTaxPayments));
    }

    @Test
    void repaymentAtDisbursementCreditsFeesReceivableForAmortizedFeePortion() {
        final LoanTransactionTypeDTO type = mockType(false, false, false, false, false, true);
        final List<ChargePaymentDTO> feePayments = List.of(new ChargePaymentDTO(55L, new BigDecimal("10.00"), 500L, true));
        final LoanTransactionDTO txn = new LoanTransactionDTO(OFFICE_ID, null, TXN_ID, TXN_DATE, type, new BigDecimal("10.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO, false, List.of(), feePayments,
                false, null, null, null, null, null, null);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("10.00")), eq(feesReceivable));
    }

    @Test
    void repaymentAtDisbursementSplitsAmortizedAndNonAmortizedFeePortions() {
        final LoanTransactionTypeDTO type = mockType(false, false, false, false, false, true);
        final ChargePaymentDTO amortizedFee = new ChargePaymentDTO(55L, new BigDecimal("10.00"), 500L, true);
        final ChargePaymentDTO nonAmortizedFee = new ChargePaymentDTO(66L, new BigDecimal("5.00"), 600L, false);
        final List<ChargePaymentDTO> feePayments = List.of(amortizedFee, nonAmortizedFee);
        final LoanTransactionDTO txn = new LoanTransactionDTO(OFFICE_ID, null, TXN_ID, TXN_DATE, type, new BigDecimal("15.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("15.00"), BigDecimal.ZERO, BigDecimal.ZERO, false, List.of(), feePayments,
                false, null, null, null, null, null, null);
        underTest.createJournalEntriesForLoan(loanDto(List.of(txn), false, false));

        verify(helper).createCreditJournalEntryForLoan(eq(office), eq(CURRENCY), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("10.00")), eq(feesReceivable));
        verify(helper).createCreditJournalEntryForLoanCharges(eq(office), eq(CURRENCY),
                eq(AccrualAccountsForLoan.INCOME_FROM_FEES.getValue()), eq(PRODUCT_ID), eq(LOAN_ID), eq(TXN_ID), eq(TXN_DATE),
                eq(new BigDecimal("5.00")), eq(List.of(nonAmortizedFee)));
    }

    private LoanDTO loanDto(final List<LoanTransactionDTO> txns, final boolean chargedOff, final boolean writtenOff) {
        return new LoanDTO(LOAN_ID, PRODUCT_ID, OFFICE_ID, CURRENCY, false, false, true, txns, chargedOff, false, null, writtenOff, false,
                null, null, null);
    }

    private static LoanTransactionDTO transaction(final LoanTransactionTypeDTO type, final BigDecimal amount, final BigDecimal interest,
            final BigDecimal fees, final List<ChargePaymentDTO> feePayments, final LoanChargeDTO loanChargeDTO) {
        return new LoanTransactionDTO(OFFICE_ID, null, TXN_ID, TXN_DATE, type, amount, BigDecimal.ZERO, interest, fees, BigDecimal.ZERO,
                BigDecimal.ZERO, false, List.of(), feePayments, false, null, loanChargeDTO, null, null, null, null);
    }

    private static LoanTransactionTypeDTO mockType(final boolean deferredCharge, final boolean amortization, final boolean amortizationAdj,
            final boolean chargeAdjustment, final boolean waiveCharges, final boolean repaymentAtDisbursement) {
        final LoanTransactionTypeDTO type = mock(LoanTransactionTypeDTO.class);
        when(type.isDeferredCharge()).thenReturn(deferredCharge);
        when(type.isDeferredChargeAmortization()).thenReturn(amortization);
        when(type.isDeferredChargeAmortizationAdjustment()).thenReturn(amortizationAdj);
        when(type.isChargeAdjustment()).thenReturn(chargeAdjustment);
        when(type.isWaiveCharges()).thenReturn(waiveCharges);
        when(type.isRepaymentAtDisbursement()).thenReturn(repaymentAtDisbursement);
        when(type.isRepaymentType()).thenReturn(repaymentAtDisbursement);
        return type;
    }
}
