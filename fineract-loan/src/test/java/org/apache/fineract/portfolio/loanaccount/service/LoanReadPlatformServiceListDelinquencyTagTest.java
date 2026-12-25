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
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.delinquency.data.DelinquencyRangeData;
import org.apache.fineract.portfolio.delinquency.service.DelinquencyReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.data.LoanAccountData;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
class LoanReadPlatformServiceListDelinquencyTagTest {

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private PaginationHelper paginationHelper;
    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;
    @Mock
    private DelinquencyReadPlatformService delinquencyReadPlatformService;

    @InjectMocks
    private LoanReadPlatformServiceImpl underTest;

    @BeforeEach
    void setUp() {
        final AppUser user = mock(AppUser.class);
        final Office office = mock(Office.class);
        when(office.getHierarchy()).thenReturn(".");
        when(user.getOffice()).thenReturn(office);
        when(context.authenticatedUser()).thenReturn(user);
    }

    private static LoanAccountData loan(final Long id) {
        final LoanAccountData loan = new LoanAccountData();
        loan.setId(id);
        return loan;
    }

    @SuppressWarnings("unchecked")
    private void stubPage(final List<LoanAccountData> loans) {
        when(paginationHelper.fetchPage(any(JdbcTemplate.class), anyString(), anyString(), any(Object[].class), any(RowMapper.class),
                any(), any())).thenReturn(new Page<>(loans, loans.size()));
    }

    @Test
    void pageOfLoans_readsTheDelinquencyTagsOnceForThePage() {
        final List<LoanAccountData> loans = new ArrayList<>();
        for (long id = 1; id <= 50; id++) {
            loans.add(loan(id));
        }
        stubPage(loans);
        final DelinquencyRangeData overdue = mock(DelinquencyRangeData.class);
        when(delinquencyReadPlatformService.retrieveCurrentDelinquencyTags(anyCollection())).thenReturn(Map.of(7L, overdue, 30L, overdue));

        final Page<LoanAccountData> page = underTest.retrieveAll(null);

        final ArgumentCaptor<Collection<Long>> ids = ArgumentCaptor.captor();
        verify(delinquencyReadPlatformService, times(1)).retrieveCurrentDelinquencyTags(ids.capture());
        verify(delinquencyReadPlatformService, never()).retrieveCurrentDelinquencyTag(anyLong());
        assertThat(ids.getValue()).hasSize(50);
        assertThat(page.getPageItems()).hasSize(50);
        assertThat(page.getPageItems().get(6).getDelinquencyRange()).isSameAs(overdue);
        assertThat(page.getPageItems().get(29).getDelinquencyRange()).isSameAs(overdue);
    }

    @Test
    void loanWithoutDelinquencyTag_keepsAnEmptyRange() {
        stubPage(List.of(loan(1L), loan(2L)));
        final DelinquencyRangeData overdue = mock(DelinquencyRangeData.class);
        when(delinquencyReadPlatformService.retrieveCurrentDelinquencyTags(anyCollection())).thenReturn(Map.of(1L, overdue));

        final Page<LoanAccountData> page = underTest.retrieveAll(null);

        assertThat(page.getPageItems().get(0).getDelinquencyRange()).isSameAs(overdue);
        assertThat(page.getPageItems().get(1).getDelinquencyRange()).isNull();
    }

    @Test
    void emptyPage_runsNoDelinquencyTagQuery() {
        stubPage(List.of());

        final Page<LoanAccountData> page = underTest.retrieveAll(null);

        assertThat(page.getPageItems()).isEmpty();
        verify(delinquencyReadPlatformService, never()).retrieveCurrentDelinquencyTags(anyCollection());
        verify(delinquencyReadPlatformService, never()).retrieveCurrentDelinquencyTag(anyLong());
    }
}
