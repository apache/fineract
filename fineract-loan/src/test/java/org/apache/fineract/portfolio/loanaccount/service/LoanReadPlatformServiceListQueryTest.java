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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.delinquency.service.DelinquencyReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.data.LoanAccountData;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/**
 * The loan list counts the loans with a query of its own, which has only the filters of the page query.
 */
@ExtendWith(MockitoExtension.class)
class LoanReadPlatformServiceListQueryTest {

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
    @Mock
    private ColumnValidator columnValidator;

    @InjectMocks
    private LoanReadPlatformServiceImpl underTest;

    private final ArgumentCaptor<String> pageSql = ArgumentCaptor.forClass(String.class);
    private final ArgumentCaptor<String> countSql = ArgumentCaptor.forClass(String.class);
    private final ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
    private final ArgumentCaptor<Integer> offset = ArgumentCaptor.forClass(Integer.class);
    private final ArgumentCaptor<Integer> limit = ArgumentCaptor.forClass(Integer.class);

    @Test
    void headOfficeUser_countsTheLoansWithoutAJoin() {
        loggedInWithHierarchy(Office.ROOT_HIERARCHY);
        when(sqlGenerator.limit(20, 40)).thenReturn("LIMIT 20 OFFSET 40");
        when(sqlGenerator.limit(20)).thenReturn("LIMIT 20");

        underTest.retrieveAll(SearchParameters.builder().offset(40).limit(20).orderBy("id").sortOrder("ASC").build());

        captureFetchPage();
        assertThat(countSql.getValue())
                .isEqualTo("select count(*) from m_loan l where (l.client_id is not null or l.group_id is not null)");
        // The page query selects the 20 loan IDs first and joins the details of these loans only.
        // The outer query also has the limit, which keeps the cost estimate of PostgreSQL low.
        assertThat(pageSql.getValue())
                .contains(" from (select l.id from m_loan l where (l.client_id is not null or l.group_id is not null)"
                        + " order by l.id ASC LIMIT 20 OFFSET 40) page_ids join m_loan l on l.id = page_ids.id join m_product_loan lp")
                .endsWith(" order by l.id ASC LIMIT 20").doesNotContain("join m_office");
        assertThat(args.getValue()).isEmpty();
        assertThat(offset.getValue()).isEqualTo(40);
        assertThat(limit.getValue()).isEqualTo(20);
    }

    @Test
    void headOfficeUser_countAppliesTheFiltersOfThePage() {
        loggedInWithHierarchy(Office.ROOT_HIERARCHY);

        underTest.retrieveAll(SearchParameters.builder().status("300").externalId("ext").accountNo("000000001").clientId(7L).build());

        captureFetchPage();
        final String where = " where (l.client_id is not null or l.group_id is not null) and l.loan_status_id = ?"
                + " and l.external_id = ? and l.account_no = ? and l.client_id = ?";
        assertThat(countSql.getValue()).isEqualTo("select count(*) from m_loan l" + where);
        // Without an order in the request, the page query orders the loans by ID.
        assertThat(pageSql.getValue()).endsWith(where + " order by l.id");
        assertThat(args.getValue()).containsExactly(300, "ext", "000000001", 7L);
        assertThat(offset.getValue()).isNull();
        assertThat(limit.getValue()).isNull();
    }

    @Test
    void branchOfficeUser_countsOnlyTheLoansOfTheOfficeHierarchy_andOrdersThePageByLoanId() {
        loggedInWithHierarchy(".2.");
        when(sqlGenerator.limit(10, 0)).thenReturn("LIMIT 10 OFFSET 0");
        when(sqlGenerator.limit(10)).thenReturn("LIMIT 10");

        underTest.retrieveAll(SearchParameters.builder().limit(10).status("300").build());

        captureFetchPage();
        final String where = " where (c.office_id in (select o.id from m_office o where o.hierarchy like ?)"
                + " or g.office_id in (select o.id from m_office o where o.hierarchy like ?)"
                + " or c.transfer_to_office_id in (select o.id from m_office o where o.hierarchy like ?))" + " and l.loan_status_id = ?";
        assertThat(countSql.getValue()).isEqualTo(
                "select count(*) from m_loan l left join m_client c on c.id = l.client_id left join m_group g on g.id = l.group_id"
                        + where);
        assertThat(pageSql.getValue())
                .contains(" from (select l.id from m_loan l left join m_client c on c.id = l.client_id"
                        + " left join m_group g on g.id = l.group_id" + where
                        + " order by l.id LIMIT 10 OFFSET 0) page_ids join m_loan l on l.id = page_ids.id")
                .endsWith(" order by l.id LIMIT 10").doesNotContain("join m_office");
        assertThat(args.getValue()).containsExactly(".2.%", ".2.%", ".2.%", 300);
        assertThat(offset.getValue()).isZero();
        assertThat(limit.getValue()).isEqualTo(10);
    }

    @Test
    void officeFilter_joinsTheClientInTheCount() {
        loggedInWithHierarchy(Office.ROOT_HIERARCHY);

        underTest.retrieveAll(SearchParameters.builder().officeId(3L).build());

        captureFetchPage();
        assertThat(countSql.getValue()).isEqualTo(
                "select count(*) from m_loan l left join m_client c on c.id = l.client_id left join m_group g on g.id = l.group_id"
                        + " where (l.client_id is not null or l.group_id is not null) and c.office_id = ?");
        assertThat(args.getValue()).containsExactly(3L);
    }

    @Test
    void orderByAccountNo_selectsThePageIdsFirst() {
        loggedInWithHierarchy(Office.ROOT_HIERARCHY);
        when(sqlGenerator.limit(10, 30)).thenReturn("LIMIT 10 OFFSET 30");
        when(sqlGenerator.limit(10)).thenReturn("LIMIT 10");

        underTest.retrieveAll(SearchParameters.builder().offset(30).limit(10).orderBy("accountNo").sortOrder("DESC").build());

        captureFetchPage();
        // The account number is unique in m_loan, thus the subquery and the outer query use the same order.
        assertThat(pageSql.getValue())
                .contains(" from (select l.id from m_loan l where (l.client_id is not null or l.group_id is not null)"
                        + " order by l.account_no DESC LIMIT 10 OFFSET 30) page_ids join m_loan l on l.id = page_ids.id")
                .endsWith(" order by l.account_no DESC LIMIT 10");
    }

    @Test
    void orderByAnotherColumn_keepsTheFiltersInThePageQuery() {
        loggedInWithHierarchy(Office.ROOT_HIERARCHY);
        when(sqlGenerator.limit(10, 0)).thenReturn("LIMIT 10 OFFSET 0");

        underTest.retrieveAll(SearchParameters.builder().limit(10).orderBy("principal").sortOrder("DESC").build());

        captureFetchPage();
        assertThat(pageSql.getValue()).contains(" from m_loan l join m_product_loan lp")
                .endsWith(" where (l.client_id is not null or l.group_id is not null) order by principal DESC LIMIT 10 OFFSET 0")
                .doesNotContain("page_ids");
    }

    private void loggedInWithHierarchy(final String hierarchy) {
        final AppUser user = mock(AppUser.class);
        final Office office = mock(Office.class);
        when(office.getHierarchy()).thenReturn(hierarchy);
        when(user.getOffice()).thenReturn(office);
        when(context.authenticatedUser()).thenReturn(user);
        when(paginationHelper.fetchPage(any(JdbcTemplate.class), anyString(), anyString(), any(Object[].class), any(RowMapper.class), any(),
                any())).thenReturn(new Page<LoanAccountData>(List.of(), 0));
    }

    @SuppressWarnings("unchecked")
    private void captureFetchPage() {
        verify(paginationHelper).fetchPage(eq(jdbcTemplate), pageSql.capture(), countSql.capture(), args.capture(), any(RowMapper.class),
                offset.capture(), limit.capture());
    }
}
