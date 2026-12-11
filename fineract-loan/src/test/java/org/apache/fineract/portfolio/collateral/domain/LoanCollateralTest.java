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
package org.apache.fineract.portfolio.collateral.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.junit.jupiter.api.Test;

class LoanCollateralTest {

    @Test
    void createsAndUpdatesLoanCollateralWithTypedValues() {
        final Loan loan = mock(Loan.class);
        final CodeValue collateralType = mock(CodeValue.class);
        when(collateralType.getId()).thenReturn(10L);

        final LoanCollateral collateral = LoanCollateral.createNew(loan, collateralType, BigDecimal.valueOf(1000), "Gold watch");

        assertEquals(10L, collateral.getCollateralTypeId());
        assertEquals(0, BigDecimal.valueOf(1000).compareTo(collateral.getValue()));
        assertEquals("Gold watch", collateral.getDescription());

        collateral.updateDescription("Updated watch");
        assertEquals("Updated watch", collateral.getDescription());

        collateral.updateDescription("");
        assertNull(collateral.getDescription());

        collateral.updateValue(BigDecimal.valueOf(2500));
        assertEquals(0, BigDecimal.valueOf(2500).compareTo(collateral.getValue()));

        final CodeValue newType = mock(CodeValue.class);
        when(newType.getId()).thenReturn(20L);
        collateral.setCollateralType(newType);
        assertEquals(20L, collateral.getCollateralTypeId());
    }
}
