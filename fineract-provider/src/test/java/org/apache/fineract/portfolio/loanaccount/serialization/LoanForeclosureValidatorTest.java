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
package org.apache.fineract.portfolio.loanaccount.serialization;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.exception.LoanForeclosureException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanForeclosureValidatorTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 12, 24);

    @Mock
    private Loan loan;

    private final LoanForeclosureValidator validator = new LoanForeclosureValidator();

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void validateForForeclosureAcceptsValidTransactionDate() {
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(false);
        when(loan.getLastUserTransactionDate()).thenReturn(LocalDate.of(2026, 12, 10));

        assertDoesNotThrow(() -> validator.validateForForeclosure(loan, LocalDate.of(2026, 12, 20)));
    }

    @Test
    void validateForForeclosureAcceptsBoundaryDatesEqualToLastTransactionAndBusinessDate() {
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(false);
        when(loan.getLastUserTransactionDate()).thenReturn(BUSINESS_DATE);

        assertDoesNotThrow(() -> validator.validateForForeclosure(loan, BUSINESS_DATE));
    }

    @Test
    void validateForForeclosureRejectsLoanWithInterestRecalculationEnabled() {
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(true);
        when(loan.getId()).thenReturn(42L);

        LoanForeclosureException exception = assertThrows(LoanForeclosureException.class,
                () -> validator.validateForForeclosure(loan, LocalDate.of(2026, 12, 20)));

        assertEquals("loan.with.interest.recalculation.enabled.cannot.be.foreclosured", exception.getGlobalisationMessageCode());
    }

    @Test
    void validateForForeclosureRejectsFutureTransactionDate() {
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(false);

        LoanForeclosureException exception = assertThrows(LoanForeclosureException.class,
                () -> validator.validateForForeclosure(loan, BUSINESS_DATE.plusDays(1)));

        assertEquals("loan.foreclosure.transaction.date.is.in.future", exception.getGlobalisationMessageCode());
    }

    @Test
    void validateForForeclosureRejectsTransactionDateBeforeLastUserTransactionDate() {
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(false);
        when(loan.getLastUserTransactionDate()).thenReturn(LocalDate.of(2026, 12, 15));

        LoanForeclosureException exception = assertThrows(LoanForeclosureException.class,
                () -> validator.validateForForeclosure(loan, LocalDate.of(2026, 12, 14)));

        assertEquals("loan.foreclosure.transaction.date.cannot.before.the.last.transaction.date",
                exception.getGlobalisationMessageCode());
    }
}
