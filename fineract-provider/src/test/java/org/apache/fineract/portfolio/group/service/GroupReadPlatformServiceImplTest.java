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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Collections;
import org.apache.fineract.infrastructure.core.data.PaginationParameters;
import org.apache.fineract.infrastructure.core.data.PaginationParametersDataValidator;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.group.data.GroupGeneralData;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
class GroupReadPlatformServiceImplTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private PlatformSecurityContext context;
    @Mock
    private PaginationHelper paginationHelper;
    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;
    @Spy
    private PaginationParametersDataValidator paginationParametersDataValidator;
    @Mock
    private ColumnValidator columnValidator;
    @Mock
    private AppUser appUser;
    @Mock
    private Office office;

    @InjectMocks
    private GroupReadPlatformServiceImpl groupReadPlatformService;

    @Test
    void testRetrievePagedAll_OrderByWithoutSortOrder_DoesNotAppendNullToSql() {
        // Arrange
        SearchParameters searchParameters = SearchParameters.builder().orderBy("name").build();
        PaginationParameters parameters = PaginationParameters.builder().paged(true).orderBy("name").build();

        // Act
        String sql = retrievePagedAllAndCaptureSql(searchParameters, parameters);

        // Assert
        assertTrue(sql.endsWith(" order by name"), "SQL should end with the order by column and no sort order: " + sql);
    }

    @Test
    void testRetrievePagedAll_OrderByWithSortOrder_AppendsSortOrderToSql() {
        // Arrange
        SearchParameters searchParameters = SearchParameters.builder().orderBy("name").sortOrder("DESC").build();
        PaginationParameters parameters = PaginationParameters.builder().paged(true).orderBy("name").sortOrder("DESC").build();

        // Act
        String sql = retrievePagedAllAndCaptureSql(searchParameters, parameters);

        // Assert
        assertTrue(sql.endsWith(" order by name DESC"), "SQL should end with the order by column and the sort order: " + sql);
    }

    @Test
    void testRetrievePagedAll_WithoutOrderBy_DoesNotAppendOrderByToSql() {
        // Arrange
        SearchParameters searchParameters = SearchParameters.builder().build();
        PaginationParameters parameters = PaginationParameters.builder().paged(true).build();

        // Act
        String sql = retrievePagedAllAndCaptureSql(searchParameters, parameters);

        // Assert
        assertFalse(sql.contains(" order by "), "SQL should not contain an order by clause");
    }

    private String retrievePagedAllAndCaptureSql(SearchParameters searchParameters, PaginationParameters parameters) {
        when(context.authenticatedUser()).thenReturn(appUser);
        when(appUser.getOffice()).thenReturn(office);
        when(office.getHierarchy()).thenReturn(".");
        when(sqlGenerator.calcFoundRows()).thenReturn("");
        Page<GroupGeneralData> emptyPage = new Page<>(Collections.emptyList(), 0);
        when(paginationHelper.<GroupGeneralData>fetchPage(any(JdbcTemplate.class), anyString(), any(Object[].class), any()))
                .thenReturn(emptyPage);

        groupReadPlatformService.retrievePagedAll(searchParameters, parameters);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(paginationHelper).fetchPage(any(JdbcTemplate.class), sqlCaptor.capture(), any(Object[].class), any());
        return sqlCaptor.getValue();
    }

    @Test
    void testRetrieveAll_UnsupportedOrderBy_ThrowsValidationErrorBeforeQuerying() {
        // Arrange
        SearchParameters searchParameters = SearchParameters.builder().build();
        PaginationParameters parameters = PaginationParameters.builder().orderBy("nonexistent").build();

        // Act
        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> groupReadPlatformService.retrieveAll(searchParameters, parameters));

        // Assert
        String errorCode = exception.getErrors().get(0).getUserMessageGlobalisationCode();
        assertTrue(errorCode.endsWith(".orderBy.value.is.not.supported"), "Unexpected validation error: " + errorCode);
        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void testRetrieveAll_SupportedOrderBy_QueriesWithOrderBy() {
        // Arrange
        SearchParameters searchParameters = SearchParameters.builder().build();
        PaginationParameters parameters = PaginationParameters.builder().orderBy("name").build();
        when(context.authenticatedUser()).thenReturn(appUser);
        when(appUser.getOffice()).thenReturn(office);
        when(office.getHierarchy()).thenReturn(".");

        // Act
        groupReadPlatformService.retrieveAll(searchParameters, parameters);

        // Assert
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(sqlCaptor.capture(), ArgumentMatchers.<RowMapper<GroupGeneralData>>any(), any(Object[].class));
        String sql = sqlCaptor.getValue();
        assertTrue(sql.endsWith(" order by name"), "SQL should end with the order by column: " + sql);
    }
}
