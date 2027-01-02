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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.collateralmanagement.domain.ClientCollateralManagement;
import org.apache.fineract.portfolio.collateralmanagement.domain.ClientCollateralManagementRepositoryWrapper;
import org.apache.fineract.portfolio.collateralmanagement.domain.CollateralManagementDomain;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.exception.InvalidAmountOfCollaterals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * Checks that modifying a loan application validates the collateral value the same way as creating one: quantity x
 * base price x percentage to base / 100.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LoanApplicationValidatorModifyCollateralTest {

    private static final long CLIENT_COLLATERAL_ID = 1L;

    @Spy
    private FromJsonHelper fromApiJsonHelper = new FromJsonHelper();

    @Mock
    private ClientCollateralManagementRepositoryWrapper clientCollateralManagementRepositoryWrapper;

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private Loan loan;

    @InjectMocks
    private LoanApplicationValidator validator;

    @BeforeEach
    void setUp() {
        // Collateral worth 1000 at 50% of its base price, so each unit covers 500.
        CollateralManagementDomain collateralProduct = org.mockito.Mockito.mock(CollateralManagementDomain.class);
        when(collateralProduct.getBasePrice()).thenReturn(BigDecimal.valueOf(1000));
        when(collateralProduct.getPctToBase()).thenReturn(BigDecimal.valueOf(50));
        ClientCollateralManagement clientCollateral = org.mockito.Mockito.mock(ClientCollateralManagement.class);
        when(clientCollateral.getCollaterals()).thenReturn(collateralProduct);
        when(clientCollateralManagementRepositoryWrapper.getCollateral(CLIENT_COLLATERAL_ID)).thenReturn(clientCollateral);

        when(loan.isSubmittedAndPendingApproval()).thenReturn(true);
    }

    @Test
    void modifyRejectsPrincipalAboveCollateralValue() {
        // 3 units x 1000 x 50% = 1500, which does not cover 20000.
        JsonCommand command = modifyCommand(20000, 3);

        assertThrows(InvalidAmountOfCollaterals.class, () -> validator.validateForModify(command, loan));
    }

    @Test
    void modifyAcceptsPrincipalCoveredByCollateralValue() {
        // 3 units x 1000 x 50% = 1500, which covers 1000.
        JsonCommand command = modifyCommand(1000, 3);

        Throwable thrown = null;
        try {
            validator.validateForModify(command, loan);
        } catch (RuntimeException e) {
            thrown = e;
        }
        assertFalse(thrown instanceof InvalidAmountOfCollaterals, "collateral worth 1500 should cover a principal of 1000");
    }

    private JsonCommand modifyCommand(int principal, int quantity) {
        String json = "{\"locale\":\"en\",\"loanType\":\"individual\",\"principal\":" + principal
                + ",\"collateral\":[{\"clientCollateralId\":" + CLIENT_COLLATERAL_ID + ",\"quantity\":" + quantity + "}]}";
        return JsonCommand.from(json, fromApiJsonHelper.parse(json), fromApiJsonHelper, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null);
    }
}
