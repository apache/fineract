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
package org.apache.fineract.portfolio.rate.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import org.apache.fineract.portfolio.charge.exception.ChargeParameterUpdateNotSupportedException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.Test;

class RateTest {

    @Test
    void createsAndUpdatesRateWithTypedValues() {
        final AppUser approveUser = mock(AppUser.class);
        when(approveUser.getId()).thenReturn(7L);

        final Rate rate = Rate.createNew("Standard", BigDecimal.valueOf(12.5), RateAppliesTo.LOAN, true, approveUser);

        assertEquals("Standard", rate.getName());
        assertEquals(0, BigDecimal.valueOf(12.5).compareTo(rate.getPercentage()));
        assertEquals(RateAppliesTo.LOAN.getValue(), rate.getProductApply());
        assertTrue(rate.isActive());
        assertEquals(7L, rate.getApproveUserId());

        rate.updateName("Updated");
        assertEquals("Updated", rate.getName());

        rate.updateName("");
        assertNull(rate.getName());

        rate.updatePercentage(BigDecimal.valueOf(15));
        assertEquals(0, BigDecimal.valueOf(15).compareTo(rate.getPercentage()));

        rate.updateActive(false);
        assertFalse(rate.isActive());

        rate.updateProductApply(RateAppliesTo.LOAN.getValue());
    }

    @Test
    void rejectsUpdatingProductApply() {
        final Rate rate = Rate.createNew("Standard", BigDecimal.TEN, RateAppliesTo.LOAN, true, null);

        assertThrows(ChargeParameterUpdateNotSupportedException.class, () -> rate.updateProductApply(RateAppliesTo.INVALID.getValue()));
        assertThrows(ChargeParameterUpdateNotSupportedException.class, () -> rate.updateProductApply(null));
    }
}
