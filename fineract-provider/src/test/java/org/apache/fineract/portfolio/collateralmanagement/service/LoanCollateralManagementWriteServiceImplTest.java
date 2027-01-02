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
package org.apache.fineract.portfolio.collateralmanagement.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.collateralmanagement.data.LoanCollateralDeleteRequest;
import org.apache.fineract.portfolio.collateralmanagement.domain.ClientCollateralManagement;
import org.apache.fineract.portfolio.collateralmanagement.domain.ClientCollateralManagementRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCollateralManagement;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCollateralManagementRepository;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanCollateralManagementWriteServiceImplTest {

    private static final Long LOAN_COLLATERAL_ID = 1L;

    @Mock
    private LoanCollateralManagementRepository loanCollateralManagementRepository;

    @Mock
    private ClientCollateralManagementRepositoryWrapper clientCollateralManagementRepositoryWrapper;

    @InjectMocks
    private LoanCollateralManagementWriteServiceImpl underTest;

    @ParameterizedTest
    @CsvSource({ "false, 14", "true, 4" })
    void deletingLoanCollateralReturnsItUnlessAlreadyReleased(final boolean released, final BigDecimal expectedClientQuantity) {
        final ClientCollateralManagement clientCollateral = new ClientCollateralManagement(new BigDecimal("4"), mock(Client.class));
        final LoanCollateralManagement loanCollateral = LoanCollateralManagement.from(clientCollateral, BigDecimal.TEN);
        loanCollateral.setIsReleased(released);
        when(loanCollateralManagementRepository.findById(LOAN_COLLATERAL_ID)).thenReturn(Optional.of(loanCollateral));

        underTest.deleteLoanCollateral(LoanCollateralDeleteRequest.builder().id(LOAN_COLLATERAL_ID).build());

        assertThat(clientCollateral.getQuantity()).isEqualByComparingTo(expectedClientQuantity);
        verify(loanCollateralManagementRepository).deleteById(LOAN_COLLATERAL_ID);
    }
}
