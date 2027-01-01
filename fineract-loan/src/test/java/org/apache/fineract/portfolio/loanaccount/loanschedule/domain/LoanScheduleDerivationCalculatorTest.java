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
package org.apache.fineract.portfolio.loanaccount.loanschedule.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTermVariationType;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTermVariations;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class LoanScheduleDerivationCalculatorTest {

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void shouldReturnFixedEmiAmountWhenNoVariationsExist() {
        BigDecimal result = LoanScheduleDerivationCalculator.retrieveLastEmiAmount(BigDecimal.valueOf(500), LocalDate.of(2026, 1, 1),
                List.of());

        assertEquals(BigDecimal.valueOf(500), result);
    }

    @Test
    void shouldReturnLatestApplicableEmiVariationAndIgnoreEarlierOrNonEmiVariations() {
        LocalDate disbursementDate = LocalDate.of(2026, 2, 1);

        LoanTermVariations beforeDisbursement = emiVariation(LocalDate.of(2026, 1, 15), BigDecimal.valueOf(400));
        LoanTermVariations onDisbursement = emiVariation(LocalDate.of(2026, 2, 1), BigDecimal.valueOf(550));
        LoanTermVariations laterVariation = emiVariation(LocalDate.of(2026, 3, 1), BigDecimal.valueOf(600));
        LoanTermVariations nonEmiVariation = mock(LoanTermVariations.class);
        when(nonEmiVariation.getTermType()).thenReturn(LoanTermVariationType.INTEREST_RATE_FROM_INSTALLMENT);

        BigDecimal result = LoanScheduleDerivationCalculator.retrieveLastEmiAmount(BigDecimal.valueOf(500), disbursementDate,
                List.of(beforeDisbursement, onDisbursement, laterVariation, nonEmiVariation));

        assertEquals(BigDecimal.valueOf(600), result);
    }

    @Test
    void shouldReturnFirstUnpaidInstallmentOnOrAfterFirstUndisbursedTranche() {
        LocalDate businessDate = LocalDate.of(2026, 1, 10);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, businessDate)));

        LoanDisbursementDetails disbursedTranche = mock(LoanDisbursementDetails.class);
        when(disbursedTranche.actualDisbursementDate()).thenReturn(LocalDate.of(2026, 1, 1));

        LoanDisbursementDetails pendingTranche = mock(LoanDisbursementDetails.class);
        when(pendingTranche.actualDisbursementDate()).thenReturn(null);
        when(pendingTranche.expectedDisbursementDateAsLocalDate()).thenReturn(LocalDate.of(2026, 2, 15));

        LoanRepaymentScheduleInstallment beforeTranche = installment(LocalDate.of(2026, 2, 1), true);
        LoanRepaymentScheduleInstallment paidOff = installment(LocalDate.of(2026, 3, 1), false);
        LoanRepaymentScheduleInstallment nextUnpaid = installment(LocalDate.of(2026, 4, 1), true);

        LocalDate result = LoanScheduleDerivationCalculator.calculateNextPossibleRepaymentDateForRescheduling(
                List.of(disbursedTranche, pendingTranche), List.of(beforeTranche, paidOff, nextUnpaid));

        assertEquals(LocalDate.of(2026, 4, 1), result);
    }

    @Test
    void shouldFallbackToBusinessDateWhenNoPendingTrancheOrMatchingUnpaidInstallmentExists() {
        LocalDate businessDate = LocalDate.of(2026, 1, 10);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, businessDate)));

        LoanDisbursementDetails disbursedTranche = mock(LoanDisbursementDetails.class);
        when(disbursedTranche.actualDisbursementDate()).thenReturn(LocalDate.of(2026, 1, 1));

        LocalDate result = LoanScheduleDerivationCalculator.calculateNextPossibleRepaymentDateForRescheduling(List.of(disbursedTranche),
                List.of(installment(LocalDate.of(2026, 2, 1), true)));

        assertEquals(businessDate, result);
    }

    private LoanTermVariations emiVariation(LocalDate applicableFrom, BigDecimal amount) {
        LoanTermVariations variation = mock(LoanTermVariations.class);
        when(variation.getTermType()).thenReturn(LoanTermVariationType.EMI_AMOUNT);
        when(variation.getTermApplicableFrom()).thenReturn(applicableFrom);
        when(variation.getTermValue()).thenReturn(amount);
        return variation;
    }

    private LoanRepaymentScheduleInstallment installment(LocalDate dueDate, boolean notFullyPaidOff) {
        LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getDueDate()).thenReturn(dueDate);
        when(installment.isNotFullyPaidOff()).thenReturn(notFullyPaidOff);
        return installment;
    }
}
