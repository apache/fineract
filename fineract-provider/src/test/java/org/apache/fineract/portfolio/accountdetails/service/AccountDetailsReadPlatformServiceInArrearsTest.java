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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.serialization.ToApiJsonSerializer;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.portfolio.accountdetails.data.AccountSummaryCollectionData;
import org.apache.fineract.portfolio.client.service.ClientReadPlatformService;
import org.apache.fineract.portfolio.group.service.GroupReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.workingcapitalloan.service.WorkingCapitalLoanApplicationReadPlatformService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.util.ReflectionTestUtils;

class AccountDetailsReadPlatformServiceInArrearsTest {

    private static final Long CLIENT_ID = 9L;
    private static final LocalDate OVERDUE_SINCE = LocalDate.of(2026, 10, 1);

    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final AccountDetailsReadPlatformServiceJpaRepositoryImpl service = new AccountDetailsReadPlatformServiceJpaRepositoryImpl(
            jdbcTemplate, mock(ClientReadPlatformService.class), mock(GroupReadPlatformService.class), mock(ColumnValidator.class),
            mock(WorkingCapitalLoanApplicationReadPlatformService.class), mock(ToApiJsonSerializer.class));

    @ParameterizedTest
    @EnumSource(value = LoanStatus.class, names = { "ACTIVE", "INVALID" }, mode = EnumSource.Mode.EXCLUDE)
    void aStaleAgeingRowOfALoanThatIsNotActiveIsNotArrears(final LoanStatus status) {
        assertInArrears(false, status, OVERDUE_SINCE);
    }

    @Test
    void anActiveOverdueLoanIsInArrears() {
        assertInArrears(true, LoanStatus.ACTIVE, OVERDUE_SINCE);
    }

    @Test
    void anActiveLoanWithoutAnAgeingRowIsNotInArrears() {
        assertInArrears(false, LoanStatus.ACTIVE, null);
    }

    @SuppressWarnings("unchecked")
    private void assertInArrears(final boolean expected, final LoanStatus status, final LocalDate overdueSince) {
        when(jdbcTemplate.query(contains("from m_loan l"), any(RowMapper.class), any(Object[].class))).thenAnswer(invocation -> {
            final RowMapper<?> mapper = invocation.getArgument(1);
            return List.of(mapper.mapRow(row(status, overdueSince), 0));
        });

        final AccountSummaryCollectionData accounts = service.retrieveClientAccountDetails(CLIENT_ID);

        assertEquals(List.of(expected), accounts.getLoanAccounts().stream().map(loan -> loan.getInArrears()).toList());
        assertEquals(List.of(expected),
                accounts.getGuarantorAccounts().stream().map(loan -> ReflectionTestUtils.getField(loan, "inArrears")).toList());
    }

    private static ResultSet row(final LoanStatus status, final LocalDate overdueSince) throws SQLException {
        final ResultSet row = mock(ResultSet.class);
        when(row.findColumn(anyString())).thenReturn(1);
        when(row.findColumn("statusId")).thenReturn(2);
        when(row.getInt(1)).thenReturn(1);
        when(row.getInt(2)).thenReturn(status.getValue());
        when(row.getDate("overdueSinceDate")).thenReturn(overdueSince == null ? null : Date.valueOf(overdueSince));
        return row;
    }
}
