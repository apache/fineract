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
package org.apache.fineract.portfolio.loanaccount.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.accountdetails.data.LoanAccountSummaryData;
import org.apache.fineract.portfolio.accountdetails.service.LoanAccountDetailsReadService;
import org.apache.fineract.portfolio.loanaccount.data.StaffAccountSummaryCollectionData;
import org.apache.fineract.portfolio.loanaccount.data.StaffAccountSummaryCollectionData.LoanAccountSummary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
class BulkLoansReadPlatformServiceImplTest {

    private static final Long LOAN_OFFICER_ID = 7L;
    private static final Integer ACTIVE = 300;

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private PlatformSecurityContext context;
    @Mock
    private LoanAccountDetailsReadService loanAccountDetailsReadService;

    @InjectMocks
    private BulkLoansReadPlatformServiceImpl underTest;

    @Test
    void retrieveLoanOfficerAccountSummaryAttachesLoansOfActiveClientsAndGroups() {
        LoanAccountSummary client = new LoanAccountSummary(1L, "Client One");
        LoanAccountSummary group = new LoanAccountSummary(2L, "Group Two");
        when(jdbcTemplate.query(contains("c.status_enum=?"), any(RowMapper.class), eq(LOAN_OFFICER_ID), eq(ACTIVE)))
                .thenReturn(List.of(client));
        when(jdbcTemplate.query(contains("g.status_enum=?"), any(RowMapper.class), eq(LOAN_OFFICER_ID), eq(ACTIVE)))
                .thenReturn(List.of(group));
        List<LoanAccountSummaryData> clientLoans = List.of(mock(LoanAccountSummaryData.class));
        List<LoanAccountSummaryData> groupLoans = List.of(mock(LoanAccountSummaryData.class));
        when(loanAccountDetailsReadService.retrieveClientLoanAccountsByLoanOfficerId(1L, LOAN_OFFICER_ID)).thenReturn(clientLoans);
        when(loanAccountDetailsReadService.retrieveGroupLoanAccountsByLoanOfficerId(2L, LOAN_OFFICER_ID)).thenReturn(groupLoans);

        StaffAccountSummaryCollectionData result = underTest.retrieveLoanOfficerAccountSummary(LOAN_OFFICER_ID);

        verify(context).authenticatedUser();
        assertThat(result.getClients()).containsExactly(client);
        assertThat(result.getGroups()).containsExactly(group);
        assertThat(client.getLoans()).isSameAs(clientLoans);
        assertThat(group.getLoans()).isSameAs(groupLoans);
    }
}
