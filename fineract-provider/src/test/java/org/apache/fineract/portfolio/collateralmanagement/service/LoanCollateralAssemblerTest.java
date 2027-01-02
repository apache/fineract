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
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.util.Optional;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.collateralmanagement.domain.ClientCollateralManagement;
import org.apache.fineract.portfolio.collateralmanagement.domain.ClientCollateralManagementRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCollateralManagement;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCollateralManagementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanCollateralAssemblerTest {

    private static final Long LOAN_ID = 1L;
    private static final Long LOAN_COLLATERAL_ID = 2L;
    private static final Long CLIENT_COLLATERAL_ID = 3L;
    private static final Long OTHER_CLIENT_COLLATERAL_ID = 4L;

    @Mock
    private CodeValueRepositoryWrapper codeValueRepository;

    @Mock
    private LoanCollateralManagementRepository loanCollateralRepository;

    @Mock
    private ClientCollateralManagementRepositoryWrapper clientCollateralManagementRepositoryWrapper;

    private LoanCollateralAssembler underTest;
    private ClientCollateralManagement clientCollateral;
    private ClientCollateralManagement otherClientCollateral;
    private LoanCollateralManagement loanCollateral;

    @BeforeEach
    void setUp() {
        underTest = new LoanCollateralAssembler(new FromJsonHelper(), codeValueRepository, loanCollateralRepository,
                clientCollateralManagementRepositoryWrapper);
        clientCollateral = clientCollateral(CLIENT_COLLATERAL_ID);
        otherClientCollateral = clientCollateral(OTHER_CLIENT_COLLATERAL_ID);
        final Loan loan = mock(Loan.class);
        when(loan.getId()).thenReturn(LOAN_ID);
        loanCollateral = LoanCollateralManagement.from(clientCollateral, new BigDecimal("4"));
        loanCollateral.setLoan(loan);
        when(loanCollateralRepository.findById(LOAN_COLLATERAL_ID)).thenReturn(Optional.of(loanCollateral));
    }

    @ParameterizedTest
    @CsvSource({ "false, 8", "true, 4" })
    void changingTheQuantityPledgesOnlyWhatIsNotPledgedYet(final boolean released, final BigDecimal expectedClientQuantity) {
        loanCollateral.setIsReleased(released);

        modifyLoanCollateral(CLIENT_COLLATERAL_ID, 6);

        assertThat(clientCollateral.getQuantity()).isEqualByComparingTo(expectedClientQuantity);
        assertThat(loanCollateral.isReleased()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({ "false, 14", "true, 10" })
    void replacingTheClientCollateralReturnsOnlyWhatIsStillPledged(final boolean released, final BigDecimal expectedClientQuantity) {
        loanCollateral.setIsReleased(released);

        modifyLoanCollateral(OTHER_CLIENT_COLLATERAL_ID, 6);

        assertThat(clientCollateral.getQuantity()).isEqualByComparingTo(expectedClientQuantity);
        assertThat(otherClientCollateral.getQuantity()).isEqualByComparingTo("4");
        assertThat(loanCollateral.isReleased()).isFalse();
    }

    @Test
    void resendingReleasedCollateralUnchangedDoesNotPledgeItAgain() {
        loanCollateral.setIsReleased(true);

        modifyLoanCollateral(CLIENT_COLLATERAL_ID, 4);

        assertThat(clientCollateral.getQuantity()).isEqualByComparingTo("10");
        assertThat(loanCollateral.isReleased()).isTrue();
    }

    private ClientCollateralManagement clientCollateral(final Long id) {
        final ClientCollateralManagement collateral = new ClientCollateralManagement(BigDecimal.TEN, mock(Client.class));
        collateral.setId(id);
        lenient().when(clientCollateralManagementRepositoryWrapper.getCollateral(id)).thenReturn(collateral);
        return collateral;
    }

    private void modifyLoanCollateral(final Long clientCollateralId, final int quantity) {
        final String json = """
                {"locale": "en", "collateral": [{"id": %d, "clientCollateralId": %d, "quantity": %d}]}
                """.formatted(LOAN_COLLATERAL_ID, clientCollateralId, quantity);
        underTest.fromParsedJsonForLoan(JsonParser.parseString(json), LOAN_ID);
    }
}
