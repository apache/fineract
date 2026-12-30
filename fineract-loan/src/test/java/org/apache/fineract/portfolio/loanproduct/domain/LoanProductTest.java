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
package org.apache.fineract.portfolio.loanproduct.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.common.domain.DaysInYearCustomStrategyType;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleType;
import org.apache.fineract.portfolio.loanproduct.exception.LoanProductGeneralRuleException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

class LoanProductTest {

    @Test
    void testCanCreateLoanProductWithDaysInYearCustomStrategy() {
        LoanProduct loanProduct = new LoanProduct();
        loanProduct.setLoanProductRelatedDetail(new LoanProductRelatedDetail());
        loanProduct.getLoanProductRelatedDetail().setLoanScheduleType(LoanScheduleType.PROGRESSIVE);
        loanProduct.getLoanProductRelatedDetail().setDaysInYearType(1);
        loanProduct.getLoanProductRelatedDetail().setDaysInYearCustomStrategy(DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY);
        loanProduct.validateLoanProductPreSave();
    }

    @Test
    void testValidationExceptionForCreateCumulativeLoanProductWithDaysInYearCustomStrategy() {
        LoanProduct loanProduct = new LoanProduct();
        loanProduct.setLoanProductRelatedDetail(new LoanProductRelatedDetail());
        loanProduct.getLoanProductRelatedDetail().setLoanScheduleType(LoanScheduleType.CUMULATIVE);
        loanProduct.getLoanProductRelatedDetail().setDaysInYearType(1);
        loanProduct.getLoanProductRelatedDetail().setDaysInYearCustomStrategy(DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY);
        Assertions.assertThrowsExactly(LoanProductGeneralRuleException.class, loanProduct::validateLoanProductPreSave);
    }

    @Test
    void testValidationExceptionForCreate360LoanProductWithDaysInYearCustomStrategy() {
        LoanProduct loanProduct = new LoanProduct();
        loanProduct.setLoanProductRelatedDetail(new LoanProductRelatedDetail());
        loanProduct.getLoanProductRelatedDetail().setLoanScheduleType(LoanScheduleType.PROGRESSIVE);
        loanProduct.getLoanProductRelatedDetail().setDaysInYearType(360);
        loanProduct.getLoanProductRelatedDetail().setDaysInYearCustomStrategy(DaysInYearCustomStrategyType.FEB_29_PERIOD_ONLY);
        Assertions.assertThrowsExactly(LoanProductGeneralRuleException.class, loanProduct::validateLoanProductPreSave);
    }

    @Test
    void testCanCreate360LoanProductWithoutDaysInYearCustomStrategy() {
        LoanProduct loanProduct = new LoanProduct();
        loanProduct.setLoanProductRelatedDetail(new LoanProductRelatedDetail());
        loanProduct.getLoanProductRelatedDetail().setLoanScheduleType(LoanScheduleType.PROGRESSIVE);
        loanProduct.getLoanProductRelatedDetail().setDaysInYearType(360);
        loanProduct.validateLoanProductPreSave();
    }

    @Test
    void testSupportsDownPaymentChargesOnlyWhenProgressiveWithDownPaymentEnabled() {
        Assertions.assertTrue(loanProductWith(LoanScheduleType.PROGRESSIVE, true).supportsDownPaymentCharges());
        Assertions.assertFalse(loanProductWith(LoanScheduleType.PROGRESSIVE, false).supportsDownPaymentCharges());
        Assertions.assertFalse(loanProductWith(LoanScheduleType.CUMULATIVE, true).supportsDownPaymentCharges());
    }

    @Test
    void testReadOnlyMinMaxConstraintGettersDoNotInitializeNullField() {
        LoanProduct loanProduct = new LoanProduct();
        LoanProductRelatedDetail detail = new LoanProductRelatedDetail();
        detail.setCurrency(new MonetaryCurrency("USD", 2, 0));
        loanProduct.setLoanProductRelatedDetail(detail);

        try (MockedStatic<MoneyHelper> moneyHelper = Mockito.mockStatic(MoneyHelper.class)) {
            moneyHelper.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
            moneyHelper.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));

            Assertions.assertTrue(loanProduct.getMinPrincipalAmount().isZero());
            Assertions.assertTrue(loanProduct.getMaxPrincipalAmount().isZero());
            Assertions.assertNull(loanProduct.getMinNominalInterestRatePerPeriod());
            Assertions.assertNull(loanProduct.getMaxNominalInterestRatePerPeriod());
            Assertions.assertNull(loanProduct.getMinNumberOfRepayments());
            Assertions.assertNull(loanProduct.getMaxNumberOfRepayments());
            Assertions.assertNull(loanProduct.getLoanProductMinMaxConstraints());
        }
    }

    @Test
    void testReadOnlyMinMaxConstraintGettersReturnConfiguredValues() {
        LoanProduct loanProduct = new LoanProduct();
        LoanProductRelatedDetail detail = new LoanProductRelatedDetail();
        detail.setCurrency(new MonetaryCurrency("USD", 2, 0));
        loanProduct.setLoanProductRelatedDetail(detail);
        loanProduct.setLoanProductMinMaxConstraints(new LoanProductMinMaxConstraints(BigDecimal.valueOf(100), BigDecimal.valueOf(1000),
                BigDecimal.valueOf(1.5), BigDecimal.valueOf(15.0), 3, 24));

        try (MockedStatic<MoneyHelper> moneyHelper = Mockito.mockStatic(MoneyHelper.class)) {
            moneyHelper.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
            moneyHelper.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));

            Assertions.assertEquals(0, BigDecimal.valueOf(100).compareTo(loanProduct.getMinPrincipalAmount().getAmount()));
            Assertions.assertEquals(0, BigDecimal.valueOf(1000).compareTo(loanProduct.getMaxPrincipalAmount().getAmount()));
            Assertions.assertEquals(0, BigDecimal.valueOf(1.5).compareTo(loanProduct.getMinNominalInterestRatePerPeriod()));
            Assertions.assertEquals(0, BigDecimal.valueOf(15.0).compareTo(loanProduct.getMaxNominalInterestRatePerPeriod()));
            Assertions.assertEquals(3, loanProduct.getMinNumberOfRepayments());
            Assertions.assertEquals(24, loanProduct.getMaxNumberOfRepayments());
        }
    }

    private LoanProduct loanProductWith(final LoanScheduleType scheduleType, final boolean enableDownPayment) {
        LoanProduct loanProduct = new LoanProduct();
        loanProduct.setLoanProductRelatedDetail(new LoanProductRelatedDetail());
        loanProduct.getLoanProductRelatedDetail().setLoanScheduleType(scheduleType);
        loanProduct.getLoanProductRelatedDetail().setEnableDownPayment(enableDownPayment);
        return loanProduct;
    }
}
