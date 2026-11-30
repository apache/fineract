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

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.portfolio.loanaccount.data.LoanRefundRequestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanAccountDomainServiceJpaTest {

    private static final LocalDate TRANSACTION_DATE = LocalDate.of(2026, 1, 15);

    @Mock
    private LoanLinkedRecordsDomainService loanLinkedRecordsDomainService;

    @Mock
    private LoanRepaymentDomainService loanRepaymentDomainService;

    @Mock
    private LoanRefundDomainService loanRefundDomainService;

    @Mock
    private LoanForeclosureDomainService loanForeclosureDomainService;

    @Mock
    private Loan loan;

    private LoanAccountDomainServiceJpa loanAccountDomainService;

    @BeforeEach
    void setUp() {
        loanAccountDomainService = new LoanAccountDomainServiceJpa(null, null, null, null, null, null, loanLinkedRecordsDomainService,
                loanRepaymentDomainService, loanRefundDomainService, loanForeclosureDomainService);
    }

    @Test
    void makeChargePayment_shouldDelegateToLoanRepaymentDomainService() {
        final LoanTransaction expected = mock(LoanTransaction.class);
        final ExternalId externalId = ExternalId.generate();
        when(loanRepaymentDomainService.makeChargePayment(loan, 3L, TRANSACTION_DATE, BigDecimal.TEN, null, "note", externalId, 1, 2))
                .thenReturn(expected);

        final LoanTransaction result = loanAccountDomainService.makeChargePayment(loan, 3L, TRANSACTION_DATE, BigDecimal.TEN, null, "note",
                externalId, 1, 2);

        assertSame(expected, result);
        verify(loanRepaymentDomainService).makeChargePayment(loan, 3L, TRANSACTION_DATE, BigDecimal.TEN, null, "note", externalId, 1, 2);
    }

    @Test
    void applyInterestRefund_shouldDelegateToLoanRefundDomainService() {
        final LoanTransaction expected = mock(LoanTransaction.class);
        final LoanRefundRequestData request = mock(LoanRefundRequestData.class);
        when(loanRefundDomainService.applyInterestRefund(loan, request)).thenReturn(expected);

        final LoanTransaction result = loanAccountDomainService.applyInterestRefund(loan, request);

        assertSame(expected, result);
        verify(loanRefundDomainService).applyInterestRefund(loan, request);
    }

    @Test
    void foreCloseLoan_shouldDelegateToLoanForeclosureDomainService() {
        final LoanTransaction expected = mock(LoanTransaction.class);
        final ExternalId externalId = ExternalId.generate();
        final Map<String, Object> changes = new HashMap<>();
        when(loanForeclosureDomainService.foreCloseLoan(loan, TRANSACTION_DATE, "note", externalId, changes)).thenReturn(expected);

        final LoanTransaction result = loanAccountDomainService.foreCloseLoan(loan, TRANSACTION_DATE, "note", externalId, changes);

        assertSame(expected, result);
        verify(loanForeclosureDomainService).foreCloseLoan(loan, TRANSACTION_DATE, "note", externalId, changes);
    }

    @Test
    void disableStandingInstructionsLinkedToClosedLoan_shouldDelegateToLoanLinkedRecordsDomainService() {
        loanAccountDomainService.disableStandingInstructionsLinkedToClosedLoan(loan);

        verify(loanLinkedRecordsDomainService).disableStandingInstructionsLinkedToClosedLoan(loan);
    }

    @Test
    void setLoanDelinquencyTag_shouldDelegateToLoanLinkedRecordsDomainService() {
        loanAccountDomainService.setLoanDelinquencyTag(loan, TRANSACTION_DATE);

        verify(loanLinkedRecordsDomainService).setLoanDelinquencyTag(loan, TRANSACTION_DATE);
    }
}
