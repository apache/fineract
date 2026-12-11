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
package org.apache.fineract.portfolio.collateralmanagement.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import org.apache.fineract.portfolio.client.domain.Client;
import org.junit.jupiter.api.Test;

class ClientCollateralManagementTest {

    @Test
    void createsAndUpdatesClientCollateralManagementWithTypedValues() {
        final Client client = mock(Client.class);
        final CollateralManagementDomain collateral = CollateralManagementDomain.builder().name("Gold").quality("24K")
                .basePrice(BigDecimal.valueOf(100)).unitType("GRAM").pctToBase(BigDecimal.valueOf(80)).build();

        final ClientCollateralManagement entity = ClientCollateralManagement.createNew(BigDecimal.valueOf(5), client, collateral);

        assertSame(client, entity.getClient());
        assertSame(collateral, entity.getCollaterals());
        assertEquals(0, BigDecimal.valueOf(5).compareTo(entity.getQuantity()));
        assertEquals(0, BigDecimal.valueOf(500).compareTo(entity.getTotal()));
        assertEquals(0, BigDecimal.valueOf(400).compareTo(entity.getTotalCollateral(entity.getTotal())));

        entity.updateQuantity(BigDecimal.valueOf(8));
        assertEquals(0, BigDecimal.valueOf(8).compareTo(entity.getQuantity()));

        entity.updateQuantityAfterLoanClosed(BigDecimal.valueOf(2));
        assertEquals(0, BigDecimal.valueOf(10).compareTo(entity.getQuantity()));
    }

    @Test
    void returnsZeroTotalWhenQuantityIsZero() {
        final Client client = mock(Client.class);
        final CollateralManagementDomain collateral = CollateralManagementDomain.builder().name("Gold").quality("24K")
                .basePrice(BigDecimal.valueOf(100)).unitType("GRAM").pctToBase(BigDecimal.valueOf(80)).build();

        final ClientCollateralManagement entity = ClientCollateralManagement.createNew(BigDecimal.ZERO, client, collateral);

        assertEquals(0, BigDecimal.ZERO.compareTo(entity.getTotal()));
        assertEquals(0, BigDecimal.ZERO.compareTo(entity.getTotalCollateral(BigDecimal.ZERO)));
    }
}
