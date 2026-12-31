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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.google.gson.JsonParser;
import java.util.Collections;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.AprCalculator;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProduct;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductConfigurableAttributes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanProductAssemblerConfigurableAttributesTest {

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();

    @Mock
    private LoanProductInterestRecalculationDetailsAssembler interestRecalculationDetailsAssembler;

    @Mock
    private LoanProductGuaranteeDetailsAssembler guaranteeDetailsAssembler;

    private LoanProductAssembler underTest;

    @BeforeEach
    void setUp() {
        underTest = new LoanProductAssembler(interestRecalculationDetailsAssembler, guaranteeDetailsAssembler);
    }

    @Test
    void assembleFromJsonParsesAllowAttributeOverridesIntoTypedConfigurableAttributes() {
        final String json = """
                {
                  "name": "Configurable Loan",
                  "shortName": "CFLN",
                  "currencyCode": "USD",
                  "digitsAfterDecimal": 2,
                  "inMultiplesOf": 0,
                  "principal": 1000,
                  "repaymentEvery": 1,
                  "repaymentFrequencyType": 2,
                  "numberOfRepayments": 12,
                  "interestRatePerPeriod": 5,
                  "interestRateFrequencyType": 2,
                  "amortizationType": 1,
                  "interestType": 1,
                  "interestCalculationPeriodType": 1,
                  "accountingRule": 1,
                  "daysInYearType": 1,
                  "daysInMonthType": 1,
                  "locale": "en",
                  "allowAttributeOverrides": {
                    "amortizationType": false,
                    "interestType": true,
                    "transactionProcessingStrategyCode": false,
                    "interestCalculationPeriodType": true,
                    "inArrearsTolerance": false,
                    "repaymentEvery": true,
                    "graceOnPrincipalAndInterestPayment": false,
                    "graceOnArrearsAgeing": true
                  }
                }
                """;
        final JsonCommand command = createCommand(json);

        final LoanProduct product = underTest.assembleFromJson(null, "mifos-standard-strategy", Collections.emptyList(), command,
                mock(AprCalculator.class), null, Collections.emptyList(), Collections.emptyList(), Collections.emptyList());

        final LoanProductConfigurableAttributes attributes = product.getLoanConfigurableAttributes();
        assertNotNull(attributes);
        assertFalse(attributes.getAmortizationBoolean());
        assertTrue(attributes.getInterestMethodBoolean());
        assertFalse(attributes.getTransactionProcessingStrategyBoolean());
        assertTrue(attributes.getInterestCalcPeriodBoolean());
        assertFalse(attributes.getArrearsToleranceBoolean());
        assertTrue(attributes.getRepaymentEveryBoolean());
        assertFalse(attributes.getGraceOnPrincipalAndInterestPaymentBoolean());
        assertTrue(attributes.getGraceOnArrearsAgingBoolean());
    }

    @Test
    void assembleFromJsonUsesDefaultConfigurableAttributesWhenOverridesOmitted() {
        final String json = """
                {
                  "name": "Default Loan",
                  "shortName": "DFLN",
                  "currencyCode": "USD",
                  "digitsAfterDecimal": 2,
                  "inMultiplesOf": 0,
                  "principal": 1000,
                  "repaymentEvery": 1,
                  "repaymentFrequencyType": 2,
                  "numberOfRepayments": 12,
                  "interestRatePerPeriod": 5,
                  "interestRateFrequencyType": 2,
                  "amortizationType": 1,
                  "interestType": 1,
                  "interestCalculationPeriodType": 1,
                  "accountingRule": 1,
                  "daysInYearType": 1,
                  "daysInMonthType": 1,
                  "locale": "en"
                }
                """;
        final JsonCommand command = createCommand(json);

        final LoanProduct product = underTest.assembleFromJson(null, "mifos-standard-strategy", Collections.emptyList(), command,
                mock(AprCalculator.class), null, Collections.emptyList(), Collections.emptyList(), Collections.emptyList());

        final LoanProductConfigurableAttributes attributes = product.getLoanConfigurableAttributes();
        assertNotNull(attributes);
        assertTrue(attributes.getAmortizationBoolean());
        assertTrue(attributes.getInterestMethodBoolean());
        assertTrue(attributes.getTransactionProcessingStrategyBoolean());
        assertTrue(attributes.getInterestCalcPeriodBoolean());
        assertTrue(attributes.getArrearsToleranceBoolean());
        assertTrue(attributes.getRepaymentEveryBoolean());
        assertTrue(attributes.getGraceOnPrincipalAndInterestPaymentBoolean());
        assertTrue(attributes.getGraceOnArrearsAgingBoolean());
    }

    private JsonCommand createCommand(final String json) {
        return JsonCommand.from(json, JsonParser.parseString(json), fromJsonHelper, "LOANPRODUCT", null, null, null, null, null, null, null,
                "/loanproducts", null, null, null, null, null);
    }
}
