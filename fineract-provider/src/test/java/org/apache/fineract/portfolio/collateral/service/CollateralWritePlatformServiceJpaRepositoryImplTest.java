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
package org.apache.fineract.portfolio.collateral.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.util.Optional;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.collateral.api.CollateralApiConstants;
import org.apache.fineract.portfolio.collateral.domain.LoanCollateral;
import org.apache.fineract.portfolio.collateral.domain.LoanCollateralRepository;
import org.apache.fineract.portfolio.collateral.serialization.CollateralCommandFromApiJsonDeserializer;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CollateralWritePlatformServiceJpaRepositoryImplTest {

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();

    @Mock
    private PlatformSecurityContext context;

    @Mock
    private LoanRepositoryWrapper loanRepositoryWrapper;

    @Mock
    private LoanCollateralRepository collateralRepository;

    @Mock
    private CodeValueRepositoryWrapper codeValueRepository;

    private CollateralWritePlatformServiceJpaRepositoryImpl underTest;

    @BeforeEach
    void setUp() {
        final CollateralCommandFromApiJsonDeserializer deserializer = new CollateralCommandFromApiJsonDeserializer(fromJsonHelper);
        underTest = new CollateralWritePlatformServiceJpaRepositoryImpl(context, loanRepositoryWrapper, collateralRepository,
                codeValueRepository, deserializer);
    }

    @Test
    void addCollateralCreatesTypedLoanCollateralEntity() {
        final Loan loan = mockPendingLoan();
        when(loan.getId()).thenReturn(1L);
        final CodeValue collateralType = mockCodeValue(10L);
        when(loanRepositoryWrapper.findOneWithNotFoundDetection(1L, true)).thenReturn(loan);
        when(codeValueRepository.findOneByCodeNameAndIdWithNotFoundDetection(CollateralApiConstants.COLLATERAL_CODE_NAME, 10L))
                .thenReturn(collateralType);

        final String json = """
                {
                  "collateralTypeId": 10,
                  "value": 5000,
                  "description": "Vehicle title",
                  "locale": "en"
                }
                """;
        final JsonCommand command = createCommand(json);

        underTest.addCollateral(1L, command);

        final ArgumentCaptor<LoanCollateral> captor = ArgumentCaptor.forClass(LoanCollateral.class);
        verify(collateralRepository).saveAndFlush(captor.capture());
        final LoanCollateral saved = captor.getValue();
        assertEquals(10L, saved.getCollateralTypeId());
        assertEquals(0, BigDecimal.valueOf(5000).compareTo(saved.getValue()));
        assertEquals("Vehicle title", saved.getDescription());
    }

    @Test
    void updateCollateralDetectsChangesResolvesNewTypeAndClearsEmptyDescription() {
        final Loan loan = mockPendingLoan();
        final CodeValue initialType = mockCodeValue(10L);
        final CodeValue newType = mockCodeValue(20L);
        final LoanCollateral existing = LoanCollateral.createNew(loan, initialType, BigDecimal.valueOf(5000), "Vehicle title");

        when(loanRepositoryWrapper.findOneWithNotFoundDetection(1L, true)).thenReturn(loan);
        when(collateralRepository.findById(2L)).thenReturn(Optional.of(existing));
        when(codeValueRepository.findOneByCodeNameAndIdWithNotFoundDetection(CollateralApiConstants.COLLATERAL_CODE_NAME, 20L))
                .thenReturn(newType);

        final String json = """
                {
                  "collateralTypeId": 20,
                  "value": 7500,
                  "description": "",
                  "locale": "en"
                }
                """;
        final JsonCommand command = createCommand(json);

        final CommandProcessingResult result = underTest.updateCollateral(1L, 2L, command);

        assertEquals(20L, result.getChanges().get("collateralTypeId"));
        assertEquals(20L, existing.getCollateralTypeId());
        assertEquals("", result.getChanges().get("description"));
        assertNull(existing.getDescription());
        assertEquals(0, BigDecimal.valueOf(7500).compareTo((BigDecimal) result.getChanges().get("value")));
        assertEquals(0, BigDecimal.valueOf(7500).compareTo(existing.getValue()));
        verify(collateralRepository).saveAndFlush(existing);
    }

    @Test
    void updateCollateralLeavesMissingParametersUnchangedOnPartialUpdate() {
        final Loan loan = mockPendingLoan();
        final CodeValue initialType = mockCodeValue(10L);
        final LoanCollateral existing = LoanCollateral.createNew(loan, initialType, BigDecimal.valueOf(5000), "Vehicle title");

        when(loanRepositoryWrapper.findOneWithNotFoundDetection(1L, true)).thenReturn(loan);
        when(collateralRepository.findById(2L)).thenReturn(Optional.of(existing));

        final String json = """
                {
                  "value": 6000,
                  "locale": "en"
                }
                """;
        final JsonCommand command = createCommand(json);

        final CommandProcessingResult result = underTest.updateCollateral(1L, 2L, command);

        assertEquals(1, result.getChanges().size());
        assertEquals(0, BigDecimal.valueOf(6000).compareTo((BigDecimal) result.getChanges().get("value")));
        assertEquals(10L, existing.getCollateralTypeId());
        assertEquals("Vehicle title", existing.getDescription());
        verify(codeValueRepository, never()).findOneByCodeNameAndIdWithNotFoundDetection(any(), any());
        verify(collateralRepository).saveAndFlush(existing);
    }

    @Test
    void updateCollateralSkipsSaveWhenValuesMatchExistingState() {
        final Loan loan = mockPendingLoan();
        final CodeValue initialType = mockCodeValue(10L);
        final LoanCollateral existing = LoanCollateral.createNew(loan, initialType, BigDecimal.valueOf(5000), "Vehicle title");

        when(loanRepositoryWrapper.findOneWithNotFoundDetection(1L, true)).thenReturn(loan);
        when(collateralRepository.findById(2L)).thenReturn(Optional.of(existing));

        final String json = """
                {
                  "collateralTypeId": 10,
                  "value": 5000,
                  "description": "Vehicle title",
                  "locale": "en"
                }
                """;
        final JsonCommand command = createCommand(json);

        final CommandProcessingResult result = underTest.updateCollateral(1L, 2L, command);

        assertNull(result.getChanges());
        verify(collateralRepository, never()).saveAndFlush(any());
    }

    private Loan mockPendingLoan() {
        final Loan loan = mock(Loan.class);
        final LoanStatus status = mock(LoanStatus.class);
        when(loan.getStatus()).thenReturn(status);
        when(status.isSubmittedAndPendingApproval()).thenReturn(true);
        return loan;
    }

    private CodeValue mockCodeValue(final Long id) {
        final CodeValue codeValue = mock(CodeValue.class);
        when(codeValue.getId()).thenReturn(id);
        return codeValue;
    }

    private JsonCommand createCommand(final String json) {
        return JsonCommand.from(json, JsonParser.parseString(json), fromJsonHelper, "COLLATERAL", 2L, null, null, null, 1L, null, null,
                "/loans/1/collaterals/2", null, null, null, null, null);
    }
}
