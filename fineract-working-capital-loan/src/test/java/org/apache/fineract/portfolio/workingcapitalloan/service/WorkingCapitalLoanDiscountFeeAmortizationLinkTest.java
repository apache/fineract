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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.accounting.WorkingCapitalLoanAccountingProcessor;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodFrequencyType;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionFinder;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelationRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalAmortizationType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Which amortization adjustments are linked to a discount fee adjustment. The undo of the discount fee adjustment
 * reverses the linked ones, so the link must exist only when the discount fee adjustment caused the decrease.
 */
@ExtendWith(MockitoExtension.class)
class WorkingCapitalLoanDiscountFeeAmortizationLinkTest {

    private static final Long LOAN_ID = 1L;
    private static final Long DISCOUNT_ADJUSTMENT_ID = 20L;
    private static final LocalDate DISBURSEMENT = LocalDate.of(2026, 1, 1);
    private static final LocalDate REPAYMENT_DATE = LocalDate.of(2026, 1, 2);
    private static final LocalDate ADJUSTMENT_DATE = LocalDate.of(2026, 1, 3);
    private static final LocalDate NEXT_DAY = LocalDate.of(2026, 1, 4);
    private static final BigDecimal NET_DISBURSEMENT = new BigDecimal("9000");
    private static final BigDecimal REPAYMENT = new BigDecimal("500");
    private static final BigDecimal DISCOUNT = new BigDecimal("1000");
    private static final BigDecimal ADJUSTMENT = new BigDecimal("100");
    private static final BigDecimal REDUCED_DISCOUNT = new BigDecimal("900");
    /** What 500 earns at the full discount, and what it earns at the reduced one. */
    private static final BigDecimal EARNED_AT_FULL_DISCOUNT = new BigDecimal("94.16");
    private static final BigDecimal EARNED_AT_REDUCED_DISCOUNT = new BigDecimal("85.84");

    @Mock
    private WorkingCapitalLoanTransactionRepository transactionRepository;
    @Mock
    private WorkingCapitalLoanTransactionRelationRepository transactionRelationRepository;
    @Mock
    private WorkingCapitalLoanAccountingProcessor accountingProcessor;
    @Mock
    private ExternalIdFactory externalIdFactory;
    @Mock
    private ProjectedAmortizationScheduleRepositoryWrapper scheduleRepositoryWrapper;
    @Mock
    private WorkingCapitalLoanTransactionFinder transactionFinder;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private WorkingCapitalLoanTransactionDataFactory transactionDataFactory;
    @Mock
    private WorkingCapitalLoan loan;
    @Mock
    private WorkingCapitalLoanTransaction discountAdjustment;

    @InjectMocks
    private WorkingCapitalLoanDiscountFeeAmortizationServiceImpl service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, NEXT_DAY)));
        MoneyHelper.updateTenantRoundingMode("default", 6);

        final WorkingCapitalLoanProductRelatedDetails details = mock(WorkingCapitalLoanProductRelatedDetails.class);
        lenient().when(details.getDiscount()).thenReturn(REDUCED_DISCOUNT);
        lenient().when(loan.getId()).thenReturn(LOAN_ID);
        lenient().when(loan.getCurrency()).thenReturn(new MonetaryCurrency("EUR", 2, null));
        lenient().when(loan.getLoanProductRelatedDetails()).thenReturn(details);
        lenient().when(discountAdjustment.getId()).thenReturn(DISCOUNT_ADJUSTMENT_ID);
        lenient().when(discountAdjustment.getTransactionDate()).thenReturn(ADJUSTMENT_DATE);
        lenient().when(discountAdjustment.getTransactionAmount()).thenReturn(ADJUSTMENT);
        lenient().when(transactionRepository.findActiveByTypeOrderByIdDesc(LOAN_ID, LoanTransactionType.DISCOUNT_FEE_ADJUSTMENT))
                .thenReturn(List.of(discountAdjustment));
        lenient().when(transactionRepository.sumDiscountFeeAdjustmentsAfter(eq(LOAN_ID), any(), any())).thenReturn(BigDecimal.ZERO);
    }

    @AfterEach
    void resetContext() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void discountFeeAdjustment_LinksTheDecreaseItCaused() {
        givenSchedule(BigDecimal.ZERO);
        givenPosted(EARNED_AT_FULL_DISCOUNT);

        final WorkingCapitalLoanTransaction adjustment = process(ADJUSTMENT_DATE);

        assertEquals(0, EARNED_AT_FULL_DISCOUNT.subtract(EARNED_AT_REDUCED_DISCOUNT).compareTo(adjustment.getTransactionAmount()));
        assertLinked(adjustment);
    }

    /** The partial chargeback takes back less than the discount fee adjustment did, so the amount alone is no proof. */
    @Test
    void chargebackAfterTheDiscountFeeAdjustmentWasAmortized_IsNotLinked() {
        for (final String chargeback : List.of("5", "500")) {
            givenSchedule(new BigDecimal(chargeback));
            givenPosted(EARNED_AT_REDUCED_DISCOUNT);
            lenient().when(transactionRepository.existsActiveTransactionPostedAfter(eq(LOAN_ID), any(), eq(DISCOUNT_ADJUSTMENT_ID),
                    eq(ADJUSTMENT_DATE))).thenReturn(true);

            assertTrue(process(NEXT_DAY).getLoanTransactionRelations().isEmpty(), "chargeback of " + chargeback);
        }
    }

    @Test
    void chargebackNotExplainedByAPendingDiscountFeeAdjustment_IsNotLinked() {
        givenSchedule(REPAYMENT);
        givenPosted(EARNED_AT_FULL_DISCOUNT);

        assertTrue(process(NEXT_DAY).getLoanTransactionRelations().isEmpty());
    }

    @Test
    void discountFeeAdjustmentDatedAfterTheProcessedDay_IsNotLinked() {
        givenSchedule(BigDecimal.ZERO);
        givenPosted(new BigDecimal("100"));

        assertTrue(process(REPAYMENT_DATE).getLoanTransactionRelations().isEmpty());
    }

    @Test
    void discountFeeAdjustmentOnASettledLoan_LinksTheDecreaseItCaused() {
        givenSchedule(BigDecimal.ZERO);
        lenient().when(loan.isClosedObligationsMet()).thenReturn(true);
        lenient().when(transactionRepository.sumNetAmortization(eq(LOAN_ID), any(), any())).thenReturn(DISCOUNT);

        final WorkingCapitalLoanTransaction adjustment = process(ADJUSTMENT_DATE);

        assertEquals(0, ADJUSTMENT.compareTo(adjustment.getTransactionAmount()));
        assertLinked(adjustment);
    }

    private void givenSchedule(final BigDecimal chargeback) {
        final ProjectedAmortizationScheduleModel model = ProjectedAmortizationScheduleModel.generate(WorkingCapitalAmortizationType.EIR,
                REDUCED_DISCOUNT, NET_DISBURSEMENT, new BigDecimal("100000"), new BigDecimal("18"), 360,
                WorkingCapitalLoanPeriodFrequencyType.DAYS, 1, DISBURSEMENT, MathContext.DECIMAL128, new CurrencyData("EUR", 2, null),
                DISBURSEMENT);
        model.applyPayment(REPAYMENT_DATE, REPAYMENT);
        model.applyChargeback(NEXT_DAY, chargeback);
        lenient().when(scheduleRepositoryWrapper.readModel(eq(LOAN_ID), any(), any())).thenReturn(Optional.of(model));
    }

    private void givenPosted(final BigDecimal amount) {
        lenient().when(transactionRepository.sumNetAmortizationAsOf(eq(LOAN_ID), any(), any(), any())).thenReturn(amount);
    }

    private WorkingCapitalLoanTransaction process(final LocalDate date) {
        clearInvocations(transactionRepository);
        service.processDiscountFeeAmortization(loan, date);
        final ArgumentCaptor<WorkingCapitalLoanTransaction> posted = ArgumentCaptor.forClass(WorkingCapitalLoanTransaction.class);
        verify(transactionRepository).saveAndFlush(posted.capture());
        assertEquals(LoanTransactionType.DISCOUNT_FEE_AMORTIZATION_ADJUSTMENT, posted.getValue().getTypeOf());
        return posted.getValue();
    }

    private void assertLinked(final WorkingCapitalLoanTransaction adjustment) {
        final List<WorkingCapitalLoanTransactionRelation> relations = List.copyOf(adjustment.getLoanTransactionRelations());
        assertEquals(1, relations.size());
        assertSame(discountAdjustment, relations.getFirst().getToTransaction());
    }
}
