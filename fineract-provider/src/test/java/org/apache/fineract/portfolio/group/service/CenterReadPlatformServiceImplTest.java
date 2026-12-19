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
package org.apache.fineract.portfolio.group.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.PaginationParameters;
import org.apache.fineract.infrastructure.core.data.PaginationParametersDataValidator;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.group.data.CenterData;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
class CenterReadPlatformServiceImplTest {

    private static final String USER_HIERARCHY = ".1.";

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private PlatformSecurityContext context;
    @Mock
    private PaginationHelper paginationHelper;
    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;
    @Mock
    private PaginationParametersDataValidator paginationParametersDataValidator;
    @Mock
    private AppUser appUser;
    @Mock
    private Office office;

    @InjectMocks
    private CenterReadPlatformServiceImpl centerReadPlatformService;

    @Test
    void testRetrieveAll_NameAndUnderHierarchy_MatchAsPatterns() {
        // Arrange
        SearchParameters searchParameters = SearchParameters.builder().name("Alpha").hierarchy(".").build();

        // Act
        List<Object> arguments = retrieveAllAndCaptureArguments(searchParameters);

        // Assert
        assertEquals(Arrays.asList(1L, "%Alpha%", ".%", USER_HIERARCHY + "%"), arguments);
    }

    @Test
    void testRetrievePagedAll_NameAndUnderHierarchy_MatchAsPatterns() {
        // Arrange
        SearchParameters searchParameters = SearchParameters.builder().name("Alpha").hierarchy(".").build();
        PaginationParameters parameters = PaginationParameters.builder().paged(true).build();

        // Act
        List<Object> arguments = retrievePagedAllAndCaptureArguments(searchParameters, parameters);

        // Assert
        assertEquals(Arrays.asList(1L, "%Alpha%", ".%", USER_HIERARCHY + "%"), arguments);
    }

    @Test
    void testRetrieveAll_NameAndUnderHierarchyNotGiven_OnlyScopesToTheUsersOffice() {
        // Arrange
        SearchParameters searchParameters = SearchParameters.builder().build();

        // Act
        List<Object> arguments = retrieveAllAndCaptureArguments(searchParameters);

        // Assert
        assertEquals(Arrays.asList(1L, USER_HIERARCHY + "%"), arguments);
    }

    @Test
    void testRetrievePagedAll_NameAndUnderHierarchyNotGiven_OnlyScopesToTheUsersOffice() {
        // Arrange
        SearchParameters searchParameters = SearchParameters.builder().build();
        PaginationParameters parameters = PaginationParameters.builder().paged(true).build();

        // Act
        List<Object> arguments = retrievePagedAllAndCaptureArguments(searchParameters, parameters);

        // Assert
        assertEquals(Arrays.asList(1L, USER_HIERARCHY + "%"), arguments);
    }

    private List<Object> retrieveAllAndCaptureArguments(SearchParameters searchParameters) {
        givenLoggedInUser();

        centerReadPlatformService.retrieveAll(searchParameters, null);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> argumentsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).query(sqlCaptor.capture(), ArgumentMatchers.<RowMapper<CenterData>>any(), argumentsCaptor.capture());
        assertSqlFiltersOnCriteriaAndUserScope(sqlCaptor.getValue(), searchParameters);
        return Arrays.asList(argumentsCaptor.getValue());
    }

    private List<Object> retrievePagedAllAndCaptureArguments(SearchParameters searchParameters, PaginationParameters parameters) {
        givenLoggedInUser();
        when(sqlGenerator.calcFoundRows()).thenReturn("");
        Page<CenterData> emptyPage = new Page<>(Collections.emptyList(), 0);
        when(paginationHelper.<CenterData>fetchPage(any(JdbcTemplate.class), anyString(), any(Object[].class), any()))
                .thenReturn(emptyPage);

        centerReadPlatformService.retrievePagedAll(searchParameters, parameters);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> argumentsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(paginationHelper).fetchPage(any(JdbcTemplate.class), sqlCaptor.capture(), argumentsCaptor.capture(), any());
        assertSqlFiltersOnCriteriaAndUserScope(sqlCaptor.getValue(), searchParameters);
        return Arrays.asList(argumentsCaptor.getValue());
    }

    private void givenLoggedInUser() {
        when(context.authenticatedUser()).thenReturn(appUser);
        when(appUser.getOffice()).thenReturn(office);
        when(office.getHierarchy()).thenReturn(USER_HIERARCHY);
    }

    private void assertSqlFiltersOnCriteriaAndUserScope(String sql, SearchParameters searchParameters) {
        assertEquals(searchParameters.getName() != null, sql.contains("g.display_name like"), "Unexpected name filter: " + sql);
        int hierarchyFilters = sql.split("o\\.hierarchy like", -1).length - 1;
        assertEquals(searchParameters.getHierarchy() != null ? 2 : 1, hierarchyFilters, "Unexpected hierarchy filters: " + sql);
        assertTrue(sql.contains("g.level_id ="), "SQL should only return centers: " + sql);
        assertFalse(sql.contains("%"), "Values must be bound, not inlined: " + sql);
    }
}
