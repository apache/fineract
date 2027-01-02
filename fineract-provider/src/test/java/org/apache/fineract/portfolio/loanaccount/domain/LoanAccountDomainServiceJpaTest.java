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
package org.apache.fineract.portfolio.loanaccount.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Set;
import org.apache.fineract.portfolio.accountdetails.domain.AccountType;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.collateralmanagement.domain.ClientCollateralManagement;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanAccountDomainServiceJpaTest {

    @Mock
    private LoanCollateralManagementRepository loanCollateralManagementRepository;

    @Mock
    private Loan loan;

    @InjectMocks
    private LoanAccountDomainServiceJpa underTest;

    private ClientCollateralManagement clientCollateral;
    private LoanCollateralManagement loanCollateral;

    @BeforeEach
    void setUp() {
        clientCollateral = new ClientCollateralManagement(BigDecimal.ZERO, mock(Client.class));
        loanCollateral = LoanCollateralManagement.from(clientCollateral, BigDecimal.TEN);
        when(loan.getLoanType()).thenReturn(AccountType.INDIVIDUAL);
        when(loan.getLoanCollateralManagements()).thenReturn(Set.of(loanCollateral));
    }

    @Test
    void activeLoanKeepsItsCollateral() {
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);

        underTest.updateAndSaveLoanCollateralTransactionsForIndividualAccounts(loan, null);

        assertThat(loanCollateral.isReleased()).isFalse();
        assertThat(clientCollateral.getQuantity()).isEqualByComparingTo("0");
    }

    @Test
    void closedLoanReturnsItsCollateralOnlyOnce() {
        when(loan.getStatus()).thenReturn(LoanStatus.CLOSED_OBLIGATIONS_MET);
        final LoanTransaction secondTransaction = mock(LoanTransaction.class);

        underTest.updateAndSaveLoanCollateralTransactionsForIndividualAccounts(loan, mock(LoanTransaction.class));
        underTest.updateAndSaveLoanCollateralTransactionsForIndividualAccounts(loan, secondTransaction);

        assertThat(loanCollateral.isReleased()).isTrue();
        assertThat(loanCollateral.getLoanTransaction()).isSameAs(secondTransaction);
        assertThat(clientCollateral.getQuantity()).isEqualByComparingTo("10");
    }
}
