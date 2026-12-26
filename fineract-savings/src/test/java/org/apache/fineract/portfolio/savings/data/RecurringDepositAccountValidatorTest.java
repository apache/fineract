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
package org.apache.fineract.portfolio.savings.data;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.portfolio.savings.SavingsPeriodFrequencyType;
import org.apache.fineract.portfolio.savings.domain.DepositAccountInterestRateChart;
import org.apache.fineract.portfolio.savings.domain.DepositAccountTermAndPreClosure;
import org.apache.fineract.portfolio.savings.domain.DepositTermDetail;
import org.apache.fineract.portfolio.savings.domain.RecurringDepositAccount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class RecurringDepositAccountValidatorTest {

    private static final LocalDate SUBMITTED_ON = LocalDate.of(2026, 3, 1);
    private static final LocalDate MATURES_ON = LocalDate.of(2027, 3, 1);

    private RecurringDepositAccount account;
    private DepositAccountTermAndPreClosure termAndPreClosure;
    private DepositTermDetail termDetail;

    @BeforeEach
    void setUp() {
        termDetail = mock(DepositTermDetail.class);
        when(termDetail.isMinDepositTermGreaterThanMaxDepositTerm()).thenReturn(false);
        when(termDetail.isDepositBetweenMinAndMax(SUBMITTED_ON, MATURES_ON)).thenReturn(true);
        when(termDetail.maxDepositTerm()).thenReturn(24);
        when(termDetail.inMultiplesOfDepositTerm()).thenReturn(null);

        termAndPreClosure = mock(DepositAccountTermAndPreClosure.class);
        when(termAndPreClosure.depositTermDetail()).thenReturn(termDetail);
        when(termAndPreClosure.depositPeriod()).thenReturn(12);
        when(termAndPreClosure.depositPeriodFrequencyType()).thenReturn(SavingsPeriodFrequencyType.MONTHS);
        when(termAndPreClosure.depositAmount()).thenReturn(new BigDecimal("1000"));

        account = mock(RecurringDepositAccount.class);
        when(account.accountTermAndPreClosure()).thenReturn(termAndPreClosure);
        when(account.depositStartDate()).thenReturn(SUBMITTED_ON);
        when(account.accountSubmittedOrActivationDate()).thenReturn(SUBMITTED_ON);
        when(account.calculateMaturityDate()).thenReturn(MATURES_ON);
        when(account.isLockedOnMaturityDate()).thenReturn(false);
        when(account.firstDepositDateBeforeAccountSubmittedOrActivationDate()).thenReturn(false);
        when(account.getNominalAnnualInterestRate()).thenReturn(new BigDecimal("8"));
    }

    @Test
    void accountWithValidTermPasses() {
        assertDoesNotThrow(() -> RecurringDepositAccountValidator.validateRecurringDepositAccount(account));
    }

    @Test
    void minTermGreaterThanMaxTermIsRejected() {
        when(termDetail.isMinDepositTermGreaterThanMaxDepositTerm()).thenReturn(true);

        List<ApiParameterError> errors = errors(() -> RecurringDepositAccountValidator.validateRecurringDepositAccount(account));

        assertEquals(1, errors.size());
        assertEquals("validation.msg.recurringdepositaccount.max.term.lessthan.min.term", errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void missingDepositPeriodIsRejectedWhenProductHasMaxTerm() {
        when(termAndPreClosure.depositPeriod()).thenReturn(null);

        List<ApiParameterError> errors = errors(() -> RecurringDepositAccountValidator.validateRecurringDepositAccount(account));

        assertEquals(1, errors.size());
        assertEquals("validation.msg.recurringdepositaccount.depositPeriod.cannot.be.blank", errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void depositPeriodOutsideTermIsRejected() {
        when(termDetail.isDepositBetweenMinAndMax(SUBMITTED_ON, MATURES_ON)).thenReturn(false);

        List<ApiParameterError> errors = errors(() -> RecurringDepositAccountValidator.validateRecurringDepositAccount(account));

        assertEquals(1, errors.size());
        assertEquals("validation.msg.recurringdepositaccount.deposit.period.not.between.min.and.max.deposit.term",
                errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void depositPeriodNotInMultiplesIsRejected() {
        when(termDetail.inMultiplesOfDepositTerm()).thenReturn(5);
        when(termDetail.isValidInMultiplesOfPeriod(12, SavingsPeriodFrequencyType.MONTHS)).thenReturn(false);

        List<ApiParameterError> errors = errors(() -> RecurringDepositAccountValidator.validateRecurringDepositAccount(account));

        assertEquals(1, errors.size());
        assertEquals("validation.msg.recurringdepositaccount.deposit.period.not.multiple.of.term",
                errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void depositPeriodWithinLockInIsRejected() {
        when(account.isLockedOnMaturityDate()).thenReturn(true);

        List<ApiParameterError> errors = errors(() -> RecurringDepositAccountValidator.validateRecurringDepositAccount(account));

        assertEquals(1, errors.size());
        assertEquals("validation.msg.recurringdepositaccount.depositPeriod.deposit.period.must.be.greater.than.lock.in.period",
                errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void firstDepositBeforeSubmittedDateIsRejected() {
        when(account.firstDepositDateBeforeAccountSubmittedOrActivationDate()).thenReturn(true);

        List<ApiParameterError> errors = errors(() -> RecurringDepositAccountValidator.validateRecurringDepositAccount(account));

        assertEquals(1, errors.size());
        assertEquals(
                "validation.msg.recurringdepositaccount.expected.first.deposit.date.must.be.after.account.submitted.or.activation.date",
                errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void nominalRateIsEnoughWithoutChart() {
        assertDoesNotThrow(() -> RecurringDepositAccountValidator.validateApplicableInterestRate(account));
    }

    @Test
    void chartNotCoveringSubmittedDateIsRejected() {
        DepositAccountInterestRateChart chart = chart(LocalDate.of(2026, 6, 1), new BigDecimal("6"));
        when(account.chart()).thenReturn(chart);

        List<ApiParameterError> errors = errors(() -> RecurringDepositAccountValidator.validateApplicableInterestRate(account));

        assertEquals(1, errors.size());
        assertEquals("validation.msg.recurringdepositaccount.no.valid.interest.rate.slab.available.for.date.range",
                errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void chartWithoutApplicableRateIsRejected() {
        DepositAccountInterestRateChart chart = chart(LocalDate.of(2026, 1, 1), BigDecimal.ZERO);
        when(account.chart()).thenReturn(chart);

        List<ApiParameterError> errors = errors(() -> RecurringDepositAccountValidator.validateApplicableInterestRate(account));

        assertEquals(1, errors.size());
        assertEquals("validation.msg.recurringdepositaccount.no.applicable.interest.rate.is.found.based.on.amount.and.deposit.period",
                errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void zeroNominalRateWithoutChartIsRejected() {
        when(account.getNominalAnnualInterestRate()).thenReturn(BigDecimal.ZERO);

        List<ApiParameterError> errors = errors(() -> RecurringDepositAccountValidator.validateApplicableInterestRate(account));

        assertEquals(1, errors.size());
        assertEquals("nominalAnnualInterestRate", errors.get(0).getParameterName());
        assertEquals("validation.msg.recurringdepositaccount.interest.chart.or.nominal.interest.rate.required",
                errors.get(0).getUserMessageGlobalisationCode());
    }

    private static DepositAccountInterestRateChart chart(LocalDate fromDate, BigDecimal applicableInterestRate) {
        DepositAccountInterestRateChart chart = mock(DepositAccountInterestRateChart.class);
        when(chart.getFromDate()).thenReturn(fromDate);
        when(chart.getEndDate()).thenReturn(LocalDate.of(2027, 12, 31));
        when(chart.getApplicableInterestRate(any(), any(), any(), any())).thenReturn(applicableInterestRate);
        return chart;
    }

    private static List<ApiParameterError> errors(Executable validation) {
        return assertThrows(PlatformApiDataValidationException.class, validation).getErrors();
    }
}
