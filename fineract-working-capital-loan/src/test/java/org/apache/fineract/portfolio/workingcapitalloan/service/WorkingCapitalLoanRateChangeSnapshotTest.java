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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel.RateChangeSolve;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodPaymentRateChange;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanPeriodPaymentRateChangeRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WorkingCapitalLoanRateChangeSnapshotTest {

    private static final LocalDate EFFECTIVE_DATE = LocalDate.of(2019, 1, 25);
    private static final int HALF_EVEN_ROUNDING_MODE = 6;

    @Mock
    private WorkingCapitalLoanPeriodPaymentRateChangeRepository rateChangeRepository;

    @Mock
    private ProjectedAmortizationScheduleModel model;

    @Mock
    private WorkingCapitalLoanNoteHelper noteHelper;

    @InjectMocks
    private WorkingCapitalLoanPeriodPaymentRateWriteServiceImpl service;

    @BeforeEach
    void setBusinessDate() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, EFFECTIVE_DATE)));
        MoneyHelper.updateTenantRoundingMode("default", HALF_EVEN_ROUNDING_MODE);
    }

    @AfterEach
    void resetContext() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void recordCalculatedValues_nothingSolvedOnTheEffectiveDate_leavesSnapshotUnsetAndDoesNotThrow() {
        final WorkingCapitalLoanPeriodPaymentRateChange rateChange = WorkingCapitalLoanPeriodPaymentRateChange.create(null, EFFECTIVE_DATE,
                new BigDecimal("18"), new BigDecimal("17"));
        when(model.rateChangeSolveOn(any(LocalDate.class))).thenReturn(null);

        assertDoesNotThrow(() -> service.recordCalculatedValues(rateChange, model));

        assertNull(rateChange.getCalculatedAnnualEir());
        assertNull(rateChange.getDailyPaymentAmount());
        assertNull(rateChange.getSegmentTerm());
        verifyNoInteractions(rateChangeRepository);
    }

    @Test
    void recordCalculatedValues_solveOnTheEffectiveDate_storesAnnualEirAsPercentageAndSaves() {
        final WorkingCapitalLoanPeriodPaymentRateChange rateChange = WorkingCapitalLoanPeriodPaymentRateChange.create(null, EFFECTIVE_DATE,
                new BigDecimal("18"), new BigDecimal("17"));
        final MonetaryCurrency currency = new MonetaryCurrency("EUR", 2, null);
        final Money periodPayment = Money.of(currency, new BigDecimal("47.22"), MoneyHelper.getMathContext());
        final RateChangeSolve solve = new RateChangeSolve(EFFECTIVE_DATE, periodPayment, 212, new BigDecimal("0.001008699894"),
                new BigDecimal("43.756245"));
        when(model.rateChangeSolveOn(EFFECTIVE_DATE)).thenReturn(solve);

        service.recordCalculatedValues(rateChange, model);

        // Carried across from the segment the schedule solved, not annualised a second time off the daily rate beside
        // it
        assertEquals(new BigDecimal("43.756245"), rateChange.getCalculatedAnnualEir());
        assertEquals(0, new BigDecimal("47.22").compareTo(rateChange.getDailyPaymentAmount()));
        assertEquals(212, rateChange.getSegmentTerm());
        verify(rateChangeRepository).save(rateChange);
    }
}
