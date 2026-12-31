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
package org.apache.fineract.portfolio.loanaccount.domain;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.portfolio.loanaccount.data.HolidayDetailDTO;
import org.apache.fineract.portfolio.loanaccount.data.LoanRefundRequestData;
import org.apache.fineract.portfolio.loanaccount.data.ScheduleGeneratorDTO;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.loanaccount.service.LoanAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanJournalEntryPoster;
import org.apache.fineract.portfolio.loanaccount.service.LoanUtilService;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanAccountDomainServiceJpaTest {

    private static final LocalDate TRANSACTION_DATE = LocalDate.of(2026, 1, 15);

    @Mock
    private LoanAssembler loanAccountAssembler;

    @Mock
    private NoteRepository noteRepository;

    @Mock
    private LoanUtilService loanUtilService;

    @Mock
    private LoanChargeValidator loanChargeValidator;

    @Mock
    private LoanAccountService loanAccountService;

    @Mock
    private LoanJournalEntryPoster journalEntryPoster;

    @Mock
    private LoanLinkedRecordsDomainService loanLinkedRecordsDomainService;

    @Mock
    private LoanRepaymentDomainService loanRepaymentDomainService;

    @Mock
    private LoanRefundDomainService loanRefundDomainService;

    @Mock
    private LoanForeclosureDomainService loanForeclosureDomainService;

    @Mock
    private Loan loan;

    @InjectMocks
    private LoanAccountDomainServiceJpa loanAccountDomainService;

    @ParameterizedTest
    @CsvSource({ "true, false, true", "false, true, false" })
    void makeRepayment_shouldDelegateToLoanRepaymentDomainService(final boolean isRecoveryRepayment, final boolean isAccountTransfer,
            final Boolean isHolidayValidationDone) {
        final LoanTransaction expected = mock(LoanTransaction.class);
        final PaymentDetail paymentDetail = mock(PaymentDetail.class);
        final HolidayDetailDTO holidayDetailDto = mock(HolidayDetailDTO.class);
        final ExternalId externalId = ExternalId.generate();
        when(loanRepaymentDomainService.makeRepayment(LoanTransactionType.REPAYMENT, loan, TRANSACTION_DATE, BigDecimal.TEN, paymentDetail,
                "note", externalId, isRecoveryRepayment, "fee", isAccountTransfer, holidayDetailDto, isHolidayValidationDone))
                .thenReturn(expected);

        final LoanTransaction result = loanAccountDomainService.makeRepayment(LoanTransactionType.REPAYMENT, loan, TRANSACTION_DATE,
                BigDecimal.TEN, paymentDetail, "note", externalId, isRecoveryRepayment, "fee", isAccountTransfer, holidayDetailDto,
                isHolidayValidationDone);

        assertSame(expected, result);
        verify(loanRepaymentDomainService).makeRepayment(LoanTransactionType.REPAYMENT, loan, TRANSACTION_DATE, BigDecimal.TEN,
                paymentDetail, "note", externalId, isRecoveryRepayment, "fee", isAccountTransfer, holidayDetailDto,
                isHolidayValidationDone);
    }

    @ParameterizedTest
    @CsvSource({ "true, false, false", "false, true, false", "false, false, true" })
    void makeRepaymentWithLoanToLoanTransfer_shouldDelegateToLoanRepaymentDomainService(final boolean isRecoveryRepayment,
            final boolean isAccountTransfer, final boolean isLoanToLoanTransfer) {
        final LoanTransaction expected = mock(LoanTransaction.class);
        final PaymentDetail paymentDetail = mock(PaymentDetail.class);
        final HolidayDetailDTO holidayDetailDto = mock(HolidayDetailDTO.class);
        final ExternalId externalId = ExternalId.generate();
        when(loanRepaymentDomainService.makeRepayment(LoanTransactionType.REPAYMENT, loan, TRANSACTION_DATE, BigDecimal.TEN, paymentDetail,
                "note", externalId, isRecoveryRepayment, "fee", isAccountTransfer, holidayDetailDto, Boolean.TRUE, isLoanToLoanTransfer))
                .thenReturn(expected);

        final LoanTransaction result = loanAccountDomainService.makeRepayment(LoanTransactionType.REPAYMENT, loan, TRANSACTION_DATE,
                BigDecimal.TEN, paymentDetail, "note", externalId, isRecoveryRepayment, "fee", isAccountTransfer, holidayDetailDto,
                Boolean.TRUE, isLoanToLoanTransfer);

        assertSame(expected, result);
        verify(loanRepaymentDomainService).makeRepayment(LoanTransactionType.REPAYMENT, loan, TRANSACTION_DATE, BigDecimal.TEN,
                paymentDetail, "note", externalId, isRecoveryRepayment, "fee", isAccountTransfer, holidayDetailDto, Boolean.TRUE,
                isLoanToLoanTransfer);
    }

    @Test
    void makeChargePayment_shouldDelegateToLoanRepaymentDomainService() {
        final LoanTransaction expected = mock(LoanTransaction.class);
        final ExternalId externalId = ExternalId.generate();
        when(loanRepaymentDomainService.makeChargePayment(loan, 3L, TRANSACTION_DATE, BigDecimal.TEN, null, "note", externalId, 1, 2))
                .thenReturn(expected);

        final LoanTransaction result = loanAccountDomainService.makeChargePayment(loan, 3L, TRANSACTION_DATE, BigDecimal.TEN, null, "note",
                externalId, 1, 2);

        assertSame(expected, result);
        verify(loanRepaymentDomainService).makeChargePayment(loan, 3L, TRANSACTION_DATE, BigDecimal.TEN, null, "note", externalId, 1, 2);
    }

    @Test
    void makeRefund_shouldDelegateToLoanRefundDomainService() {
        final LoanTransaction expected = mock(LoanTransaction.class);
        final CommandProcessingResultBuilder builderResult = new CommandProcessingResultBuilder();
        final PaymentDetail paymentDetail = mock(PaymentDetail.class);
        final ExternalId externalId = ExternalId.generate();
        when(loanRefundDomainService.makeRefund(3L, builderResult, TRANSACTION_DATE, BigDecimal.TEN, paymentDetail, "note", externalId))
                .thenReturn(expected);

        final LoanTransaction result = loanAccountDomainService.makeRefund(3L, builderResult, TRANSACTION_DATE, BigDecimal.TEN,
                paymentDetail, "note", externalId);

        assertSame(expected, result);
        verify(loanRefundDomainService).makeRefund(3L, builderResult, TRANSACTION_DATE, BigDecimal.TEN, paymentDetail, "note", externalId);
    }

    @ParameterizedTest
    @CsvSource({ "true, false", "false, true" })
    void makeRefundWithOverrides_shouldDelegateToLoanRefundDomainService(final Boolean interestRefundCalculationOverride,
            final Boolean feeRefundCalculationOverride) {
        final RefundTransactionResult expected = mock(RefundTransactionResult.class);
        final ScheduleGeneratorDTO scheduleGeneratorDTO = mock(ScheduleGeneratorDTO.class);
        final PaymentDetail paymentDetail = mock(PaymentDetail.class);
        final ExternalId externalId = ExternalId.generate();
        when(loanRefundDomainService.makeRefund(loan, scheduleGeneratorDTO, LoanTransactionType.MERCHANT_ISSUED_REFUND, TRANSACTION_DATE,
                BigDecimal.TEN, paymentDetail, externalId, interestRefundCalculationOverride, feeRefundCalculationOverride))
                .thenReturn(expected);

        final RefundTransactionResult result = loanAccountDomainService.makeRefund(loan, scheduleGeneratorDTO,
                LoanTransactionType.MERCHANT_ISSUED_REFUND, TRANSACTION_DATE, BigDecimal.TEN, paymentDetail, externalId,
                interestRefundCalculationOverride, feeRefundCalculationOverride);

        assertSame(expected, result);
        verify(loanRefundDomainService).makeRefund(loan, scheduleGeneratorDTO, LoanTransactionType.MERCHANT_ISSUED_REFUND, TRANSACTION_DATE,
                BigDecimal.TEN, paymentDetail, externalId, interestRefundCalculationOverride, feeRefundCalculationOverride);
    }

    @Test
    void applyInterestRefund_shouldDelegateToLoanRefundDomainService() {
        final LoanTransaction expected = mock(LoanTransaction.class);
        final LoanRefundRequestData request = mock(LoanRefundRequestData.class);
        when(loanRefundDomainService.applyInterestRefund(loan, request)).thenReturn(expected);

        final LoanTransaction result = loanAccountDomainService.applyInterestRefund(loan, request);

        assertSame(expected, result);
        verify(loanRefundDomainService).applyInterestRefund(loan, request);
    }

    @Test
    void foreCloseLoan_shouldDelegateToLoanForeclosureDomainService() {
        final LoanTransaction expected = mock(LoanTransaction.class);
        final ExternalId externalId = ExternalId.generate();
        final Map<String, Object> changes = new HashMap<>();
        when(loanForeclosureDomainService.foreCloseLoan(loan, TRANSACTION_DATE, "note", externalId, changes)).thenReturn(expected);

        final LoanTransaction result = loanAccountDomainService.foreCloseLoan(loan, TRANSACTION_DATE, "note", externalId, changes);

        assertSame(expected, result);
        verify(loanForeclosureDomainService).foreCloseLoan(loan, TRANSACTION_DATE, "note", externalId, changes);
    }

    @Test
    void disableStandingInstructionsLinkedToClosedLoan_shouldDelegateToLoanLinkedRecordsDomainService() {
        loanAccountDomainService.disableStandingInstructionsLinkedToClosedLoan(loan);

        verify(loanLinkedRecordsDomainService).disableStandingInstructionsLinkedToClosedLoan(loan);
    }

    @Test
    void setLoanDelinquencyTag_shouldDelegateToLoanLinkedRecordsDomainService() {
        loanAccountDomainService.setLoanDelinquencyTag(loan, TRANSACTION_DATE);

        verify(loanLinkedRecordsDomainService).setLoanDelinquencyTag(loan, TRANSACTION_DATE);
    }
}
