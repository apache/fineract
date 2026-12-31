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
package org.apache.fineract.portfolio.rate.service;

import static org.apache.fineract.portfolio.rate.api.RateApiConstants.approveUserIdParamName;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.charge.exception.ChargeParameterUpdateNotSupportedException;
import org.apache.fineract.portfolio.rate.domain.Rate;
import org.apache.fineract.portfolio.rate.domain.RateAppliesTo;
import org.apache.fineract.portfolio.rate.domain.RateRepository;
import org.apache.fineract.portfolio.rate.serialization.RateDefinitionCommandFromApiJsonDeserializer;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RateWriteServiceImplTest {

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();

    @Mock
    private RateRepository rateRepository;

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private PlatformSecurityContext context;

    private RateDefinitionCommandFromApiJsonDeserializer deserializer;

    private RateWriteServiceImpl underTest;

    @BeforeEach
    void setUp() {
        deserializer = spy(new RateDefinitionCommandFromApiJsonDeserializer(fromJsonHelper));
        underTest = new RateWriteServiceImpl(rateRepository, appUserRepository, context, deserializer);
    }

    @Test
    void createRateParsesTypedFieldsAndPersistsEntity() {
        final String json = """
                {
                  "name": "Service Fee",
                  "percentage": 5.5,
                  "productApply": 1,
                  "active": true,
                  "locale": "en"
                }
                """;
        final JsonCommand command = createCommand(json);

        underTest.createRate(command);

        final ArgumentCaptor<Rate> rateCaptor = ArgumentCaptor.forClass(Rate.class);
        verify(rateRepository).saveAndFlush(rateCaptor.capture());
        final Rate saved = rateCaptor.getValue();
        assertEquals("Service Fee", saved.getName());
        assertEquals(0, BigDecimal.valueOf(5.5).compareTo(saved.getPercentage()));
        assertEquals(RateAppliesTo.LOAN.getValue(), saved.getProductApply());
        assertTrue(saved.isActive());
        assertNull(saved.getApproveUser());
    }

    @Test
    void updateRateDetectsChangesUpdatesEntityAndClearsEmptyName() {
        final AppUser newApproveUser = mock(AppUser.class);
        final Rate existing = Rate.createNew("Initial Rate", BigDecimal.valueOf(10), RateAppliesTo.LOAN, true, null);
        when(rateRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(appUserRepository.findById(9L)).thenReturn(Optional.of(newApproveUser));
        doNothing().when(deserializer).validateForUpdate(any());

        final String json = """
                {
                  "name": "",
                  "percentage": 12.25,
                  "productApply": 1,
                  "active": false,
                  "approveUserId": 9,
                  "locale": "en"
                }
                """;
        final JsonCommand command = createCommand(json);

        final CommandProcessingResult result = underTest.updateRate(1L, command);

        assertEquals("", result.getChanges().get("name"));
        assertNull(existing.getName());
        assertEquals(0, BigDecimal.valueOf(12.25).compareTo((BigDecimal) result.getChanges().get("percentage")));
        assertEquals(0, BigDecimal.valueOf(12.25).compareTo(existing.getPercentage()));
        assertEquals(Boolean.FALSE, result.getChanges().get("active"));
        assertFalse(existing.isActive());
        assertEquals(9L, result.getChanges().get(approveUserIdParamName));
        assertSame(newApproveUser, existing.getApproveUser());
        verify(rateRepository).saveAndFlush(existing);
    }

    @Test
    void updateRateThrowsBeforeValidatorWhenProductApplyChanges() {
        final Rate existing = Rate.createNew("Initial Rate", BigDecimal.valueOf(10), RateAppliesTo.LOAN, true, null);
        when(rateRepository.findById(1L)).thenReturn(Optional.of(existing));

        final String json = """
                {
                  "name": "Initial Rate",
                  "productApply": 0,
                  "locale": "en"
                }
                """;
        final JsonCommand command = createCommand(json);

        assertThrows(ChargeParameterUpdateNotSupportedException.class, () -> underTest.updateRate(1L, command));
        verify(deserializer, never()).validateForUpdate(any());
        verify(rateRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateRateSkipsSaveWhenNoFieldsChanged() {
        final Rate existing = Rate.createNew("Same", BigDecimal.TEN, RateAppliesTo.LOAN, true, null);
        when(rateRepository.findById(1L)).thenReturn(Optional.of(existing));

        final String json = """
                {
                  "name": "Same",
                  "percentage": 10,
                  "active": true,
                  "locale": "en"
                }
                """;
        final JsonCommand command = createCommand(json);

        final CommandProcessingResult result = underTest.updateRate(1L, command);

        assertNull(result.getChanges());
        verify(rateRepository, never()).saveAndFlush(any());
    }

    private JsonCommand createCommand(final String json) {
        return JsonCommand.from(json, JsonParser.parseString(json), fromJsonHelper, "RATE", 1L, null, null, null, null, null, null,
                "/rates", null, null, null, null, null);
    }
}
