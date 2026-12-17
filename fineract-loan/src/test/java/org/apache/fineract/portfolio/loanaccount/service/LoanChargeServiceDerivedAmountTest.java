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
package org.apache.fineract.portfolio.loanaccount.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanLifecycleStateMachine;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.tax.service.ChargeTaxApplicationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class LoanChargeServiceDerivedAmountTest {

    private final LoanChargeService service = new LoanChargeService(mock(LoanChargeValidator.class),
            mock(LoanTransactionProcessingService.class), mock(LoanLifecycleStateMachine.class), mock(LoanBalanceService.class),
            mock(LoanScheduleGeneratorService.class), mock(ChargeTaxApplicationService.class));

    private MockedStatic<MoneyHelper> moneyHelper;

    @BeforeEach
    void setUp() {
        moneyHelper = mockStatic(MoneyHelper.class);
        moneyHelper.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        moneyHelper.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));
    }

    @AfterEach
    void tearDown() {
        moneyHelper.close();
    }

    @Test
    void percentOfAmount_trancheDisbursementCharge_sumsAllTrancheAmounts_evenWhenTheChargeDefinitionHasSinceChanged() {
        final Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(new MonetaryCurrency("USD", 2, null));
        when(loan.isMultiDisburmentLoan()).thenReturn(true);
        when(loan.isOpen()).thenReturn(true);

        final LoanDisbursementDetails firstTranche = mock(LoanDisbursementDetails.class);
        when(firstTranche.getPrincipal()).thenReturn(BigDecimal.valueOf(600));
        final LoanDisbursementDetails secondTranche = mock(LoanDisbursementDetails.class);
        when(secondTranche.getPrincipal()).thenReturn(BigDecimal.valueOf(400));
        when(loan.getDisbursementDetails()).thenReturn(List.of(firstTranche, secondTranche));

        // the product-level Charge has since been edited to a different charge time; the LoanCharge itself still
        // carries the tranche-disbursement time it was created with
        final Charge editedDefinition = mock(Charge.class);
        when(editedDefinition.getChargeTimeType()).thenReturn(ChargeTimeType.SPECIFIED_DUE_DATE.getValue());

        final LoanCharge loanCharge = mock(LoanCharge.class);
        when(loanCharge.getCharge()).thenReturn(editedDefinition);
        when(loanCharge.getChargeTimeType()).thenReturn(ChargeTimeType.TRANCHE_DISBURSEMENT);
        when(loanCharge.getChargeCalculation()).thenReturn(ChargeCalculationType.PERCENT_OF_AMOUNT);

        final BigDecimal result = service.calculateAmountPercentageAppliedTo(loan, loanCharge);

        assertThat(result).isEqualByComparingTo(BigDecimal.valueOf(1000));
    }
}
