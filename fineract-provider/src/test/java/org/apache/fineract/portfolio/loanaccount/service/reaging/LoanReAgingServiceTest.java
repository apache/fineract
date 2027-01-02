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
package org.apache.fineract.portfolio.loanaccount.service.reaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepository;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.loanaccount.api.request.ReAgePreviewRequest;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.loanschedule.data.LoanScheduleData;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleType;
import org.apache.fineract.portfolio.loanaccount.repository.LoanCapitalizedIncomeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.loanaccount.service.LoanAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanBalanceService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementDataReadService;
import org.apache.fineract.portfolio.loanaccount.service.LoanRepaymentScheduleService;
import org.apache.fineract.portfolio.loanaccount.service.LoanScheduleService;
import org.apache.fineract.portfolio.loanaccount.service.LoanUtilService;
import org.apache.fineract.portfolio.loanaccount.service.ReprocessLoanTransactionsService;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanReAgingServiceTest {

    private static final String DATE_FORMAT = "dd MMMM yyyy";
    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 3, 10);
    private static final LocalDate EXPECTED_START_DATE = LocalDate.of(2026, 3, 15);

    @Mock
    private LoanAssembler loanAssembler;
    @Mock
    private LoanReAgingValidator reAgingValidator;
    @Mock
    private ExternalIdFactory externalIdFactory;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private LoanTransactionRepository loanTransactionRepository;
    @Mock
    private NoteRepository noteRepository;
    @Mock
    private LoanChargeValidator loanChargeValidator;
    @Mock
    private LoanUtilService loanUtilService;
    @Mock
    private LoanScheduleService loanScheduleService;
    @Mock
    private ReprocessLoanTransactionsService reprocessLoanTransactionsService;
    @Mock
    private CodeValueRepository codeValueRepository;
    @Mock
    private LoanRepaymentScheduleService loanRepaymentScheduleService;
    @Mock
    private LoanDisbursementDataReadService loanDisbursementDataReadService;
    @Mock
    private LoanCapitalizedIncomeBalanceRepository loanCapitalizedIncomeBalanceRepository;
    @Mock
    private LoanBalanceService loanBalanceService;

    @InjectMocks
    private LoanReAgingService underTest;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @ParameterizedTest
    @CsvSource({ "fr_FR, 15 mars 2026", "fr-FR, 15 mars 2026", "de_DE, 15 März 2026", "de-DE, 15 März 2026", "es_ES, 15 marzo 2026",
            "es-ES, 15 marzo 2026" })
    void previewReAgeParsesUnderscoreAndHyphenRegionalLocales(final String localeTag, final String startDate) {
        Loan loan = mockLoan();
        given(loanAssembler.assembleFrom(1L)).willReturn(loan);
        LoanScheduleData expectedSchedule = mock(LoanScheduleData.class);
        given(loanRepaymentScheduleService.extractLoanScheduleData(any(), any(), any(), any(), anyBoolean(), any()))
                .willReturn(expectedSchedule);

        ReAgePreviewRequest request = ReAgePreviewRequest.builder().frequencyType("MONTHS").frequencyNumber(1).numberOfInstallments(3)
                .dateFormat(DATE_FORMAT).locale(localeTag).startDate(startDate).build();

        LoanScheduleData result = underTest.previewReAge(1L, null, request);

        assertThat(result).isSameAs(expectedSchedule);
        ArgumentCaptor<LoanTransaction> txCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(reprocessLoanTransactionsService).processLatestTransaction(txCaptor.capture(), eq(loan));
        assertThat(txCaptor.getValue().getLoanReAgeParameter().getStartDate()).isEqualTo(EXPECTED_START_DATE);
    }

    @Test
    void previewReAgeFallsBackToDefaultLocaleWhenLocaleIsNull() {
        Loan loan = mockLoan();
        given(loanAssembler.assembleFrom(1L)).willReturn(loan);
        LoanScheduleData expectedSchedule = mock(LoanScheduleData.class);
        given(loanRepaymentScheduleService.extractLoanScheduleData(any(), any(), any(), any(), anyBoolean(), any()))
                .willReturn(expectedSchedule);

        String formattedStartDate = DateTimeFormatter.ofPattern(DATE_FORMAT, Locale.getDefault()).format(EXPECTED_START_DATE);
        ReAgePreviewRequest request = ReAgePreviewRequest.builder().frequencyType("MONTHS").frequencyNumber(1).numberOfInstallments(3)
                .dateFormat(DATE_FORMAT).locale(null).startDate(formattedStartDate).build();

        LoanScheduleData result = underTest.previewReAge(1L, null, request);

        assertThat(result).isSameAs(expectedSchedule);
        ArgumentCaptor<LoanTransaction> txCaptor = ArgumentCaptor.forClass(LoanTransaction.class);
        verify(reprocessLoanTransactionsService).processLatestTransaction(txCaptor.capture(), eq(loan));
        assertThat(txCaptor.getValue().getLoanReAgeParameter().getStartDate()).isEqualTo(EXPECTED_START_DATE);
    }

    private Loan mockLoan() {
        Loan loan = mock(Loan.class);
        MonetaryCurrency currency = new MonetaryCurrency("USD", 2, 1);
        Money amount = mock(Money.class);
        Money zero = mock(Money.class);
        given(amount.getAmount()).willReturn(BigDecimal.valueOf(1000));
        given(zero.getAmount()).willReturn(BigDecimal.ZERO);
        LoanProductRelatedDetail detail = mock(LoanProductRelatedDetail.class);
        given(loan.getId()).willReturn(1L);
        given(loan.getOffice()).willReturn(mock(Office.class));
        given(loan.getCurrency()).willReturn(currency);
        given(loan.getCurrencyCode()).willReturn("USD");
        given(loan.getPrincipal()).willReturn(amount);
        given(loan.getInArrearsTolerance()).willReturn(zero);
        given(loan.getDisbursementDate()).willReturn(LocalDate.of(2026, 1, 1));
        given(loanBalanceService.getTotalPrincipalOutstandingUntil(any(), any())).willReturn(amount);
        given(loan.getActiveLoanTermVariations()).willReturn(List.of());
        given(loan.getRepaymentScheduleInstallments()).willReturn(List.of());
        given(loan.isInterestRecalculationEnabled()).willReturn(false);
        given(loan.getLoanProductRelatedDetail()).willReturn(detail);
        given(detail.getLoanScheduleType()).willReturn(LoanScheduleType.PROGRESSIVE);
        given(loanDisbursementDataReadService.retrieveLoanDisbursementDetails(1L)).willReturn(List.of());
        given(loanCapitalizedIncomeBalanceRepository.findRepaymentPeriodDataByLoanId(1L)).willReturn(List.of());
        return loan;
    }
}
