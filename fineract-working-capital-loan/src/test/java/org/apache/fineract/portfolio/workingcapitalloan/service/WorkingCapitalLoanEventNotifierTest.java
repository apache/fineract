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
package org.apache.fineract.portfolio.workingcapitalloan.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanBalanceChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanStatusChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WorkingCapitalLoanEventNotifierTest {

    @Mock
    private BusinessEventNotifierService businessEventNotifierService;

    @InjectMocks
    private WorkingCapitalLoanEventNotifier eventNotifier;

    @Test
    void notifyStatusChanged_notifiesWhenStatusChanged() {
        final WorkingCapitalLoan loan = mock(WorkingCapitalLoan.class);
        when(loan.getLoanStatus()).thenReturn(LoanStatus.ACTIVE);

        eventNotifier.notifyStatusChanged(loan, LoanStatus.APPROVED);

        verify(businessEventNotifierService).notifyPostBusinessEvent(any(WorkingCapitalLoanStatusChangedBusinessEvent.class));
    }

    @Test
    void notifyStatusChanged_skipsWhenStatusUnchanged() {
        final WorkingCapitalLoan loan = mock(WorkingCapitalLoan.class);
        when(loan.getLoanStatus()).thenReturn(LoanStatus.ACTIVE);

        eventNotifier.notifyStatusChanged(loan, LoanStatus.ACTIVE);

        verifyNoInteractions(businessEventNotifierService);
    }

    @Test
    void notifyBalanceChanged_notifiesEvent() {
        final WorkingCapitalLoan loan = mock(WorkingCapitalLoan.class);

        eventNotifier.notifyBalanceChanged(loan);

        verify(businessEventNotifierService).notifyPostBusinessEvent(any(WorkingCapitalLoanBalanceChangedBusinessEvent.class));
    }
}
