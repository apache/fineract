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
package org.apache.fineract.portfolio.accountdetails.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockingDetails;

import java.util.List;
import org.apache.fineract.infrastructure.core.serialization.ToApiJsonSerializer;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.portfolio.accountdetails.data.AccountSummaryCollectionData;
import org.apache.fineract.portfolio.client.service.ClientReadPlatformService;
import org.apache.fineract.portfolio.group.service.GroupReadPlatformService;
import org.apache.fineract.portfolio.workingcapitalloan.service.WorkingCapitalLoanApplicationReadPlatformService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.invocation.Invocation;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class AccountDetailsReadPlatformServiceJpaRepositoryImplTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private ClientReadPlatformService clientReadPlatformService;
    @Mock
    private GroupReadPlatformService groupReadPlatformService;
    @Mock
    private ColumnValidator columnValidator;
    @Mock
    private WorkingCapitalLoanApplicationReadPlatformService workingCapitalLoanApplicationReadPlatformService;
    @Mock
    private ToApiJsonSerializer<AccountSummaryCollectionData> clientAccountSummaryToApiJsonSerializer;

    @InjectMocks
    private AccountDetailsReadPlatformServiceJpaRepositoryImpl service;

    @Test
    void savingsSummaryJoinsActivatingUserOnItsOwnId() {
        service.retrieveClientAccountDetails(1L);

        List<String> savingsQueries = mockingDetails(jdbcTemplate).getInvocations().stream()
                .filter(invocation -> "query".equals(invocation.getMethod().getName())).map(Invocation::getArguments)
                .map(arguments -> (String) arguments[0]).filter(sql -> sql.contains("from m_savings_account sa ")).toList();

        assertEquals(1, savingsQueries.size());
        String sql = savingsQueries.get(0);
        assertTrue(sql.contains("left join m_appuser avbu on avbu.id = sa.activatedon_userid "), sql);
        assertFalse(sql.contains("rbu.id = sa.activatedon_userid"), sql);
    }
}
