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
package org.apache.fineract.organisation.office.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLBindings;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.security.exception.InputValidationException;
import org.apache.fineract.infrastructure.security.service.InputValidator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.mockito.stubbing.Answer;

/**
 * Runs the office listing and dropdown queries through a real QueryDSL factory, so the generated SQL is checked on both
 * dialects.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OfficeReadPlatformServiceImplTest {

    @Mock
    private Connection connection;
    @Mock
    private PreparedStatement statement;
    @Mock
    private PlatformSecurityContext context;
    @Mock
    private InputValidator inputValidator;
    @Mock
    private AppUser currentUser;
    @Mock
    private Office userOffice;

    private String executedSql;

    @BeforeEach
    void setUp() throws SQLException {
        when(context.authenticatedUser()).thenReturn(currentUser);
        when(currentUser.getOffice()).thenReturn(userOffice);
        when(userOffice.getHierarchy()).thenReturn(".2.");
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql = invocation.getArgument(0);
            return statement;
        });
    }

    @ParameterizedTest
    @MethodSource("templates")
    void retrievesOfficesScopedToUserHierarchyWithDefaultOrdering(final SQLTemplates templates) throws SQLException {
        when(statement.executeQuery()).thenReturn(resultSet(
                new Object[] { 1L, "Head Office", "Head Office", "1", Date.valueOf("2009-01-01"), ".", null, null },
                new Object[] { 2L, "North", "....North", null, null, ".2.", 1L, "Head Office" }));

        final Collection<OfficeData> offices = service(templates).retrieveAllOffices(false, SearchParameters.builder().build());

        assertThat(offices)
                .extracting(OfficeData::getId, OfficeData::getName, OfficeData::getNameDecorated,
                        office -> office.getExternalId() == null ? null : office.getExternalId().getValue(), OfficeData::getOpeningDate,
                        OfficeData::getHierarchy, OfficeData::getParentId, OfficeData::getParentName, OfficeData::getAllowedParents)
                .containsExactly(tuple(1L, "Head Office", "Head Office", "1", LocalDate.of(2009, 1, 1), ".", null, null, null),
                        tuple(2L, "North", "....North", null, null, ".2.", 1L, "Head Office", null));
        verify(statement).setString(1, ".2.%");
        assertThat(executedSql).contains("left join m_office parent", "on parent.id = o.parent_id", "where o.hierarchy like ?",
                "SUBSTRING('........................................', 1, ((LENGTH(o.hierarchy) - LENGTH(REPLACE(o.hierarchy, '.', '')) - 1) * 4))",
                "order by o.hierarchy asc");
    }

    @ParameterizedTest
    @MethodSource("templates")
    void retrievesAllOfficesWithoutOrderByWhenSearchParametersAreNull(final SQLTemplates templates) throws SQLException {
        when(statement.executeQuery()).thenReturn(resultSet());

        assertThat(service(templates).retrieveAllOffices(true, null)).isEmpty();

        verify(statement).setString(1, ".%");
        assertThat(executedSql).doesNotContain("order by");
    }

    @ParameterizedTest
    @MethodSource("orderByCases")
    void appliesValidatedTypedOrderByClause(final SQLTemplates templates, final String orderBy, final String sortOrder,
            final String expectedOrderByFragment) throws SQLException {
        when(statement.executeQuery()).thenReturn(resultSet());

        final SearchParameters params = SearchParameters.builder().orderBy(orderBy).sortOrder(sortOrder).build();
        service(templates).retrieveAllOffices(false, params);

        verify(inputValidator).validate("office-order-by", orderBy);
        assertThat(executedSql).contains("order by " + expectedOrderByFragment);
    }

    @Test
    void rejectsInvalidSortOrder() {
        final SearchParameters params = SearchParameters.builder().orderBy("name").sortOrder("INVALID").build();
        assertThatThrownBy(() -> service(PostgreSQLTemplates.builder().build()).retrieveAllOffices(false, params))
                .isInstanceOf(InputValidationException.class).hasMessage("Input validation error: sortOrder must be ASC or DESC");
    }

    @Test
    void rejectsUnmappedOrderByColumn() {
        final SearchParameters params = SearchParameters.builder().orderBy("parent_id").build();
        assertThatThrownBy(() -> service(PostgreSQLTemplates.builder().build()).retrieveAllOffices(false, params))
                .isInstanceOf(InputValidationException.class).hasMessage("Input validation error: invalid orderBy value 'parent_id'");
    }

    @ParameterizedTest
    @MethodSource("templates")
    void retrievesDropdownOfficesScopedToUserHierarchy(final SQLTemplates templates) throws SQLException {
        when(statement.executeQuery())
                .thenReturn(resultSet(new Object[] { 2L, "....North", "North" }, new Object[] { 3L, "........Alpha", "Alpha" }));

        final Collection<OfficeData> offices = service(templates).retrieveAllOfficesForDropdown();

        assertThat(offices).extracting(OfficeData::getId, OfficeData::getName, OfficeData::getNameDecorated, OfficeData::getHierarchy)
                .containsExactly(tuple(2L, "North", "....North", null), tuple(3L, "Alpha", "........Alpha", null));
        verify(statement).setString(1, ".2.%");
    }

    @ParameterizedTest
    @MethodSource("templates")
    void returnsEmptyDropdownWhenNoOfficeMatches(final SQLTemplates templates) throws SQLException {
        when(statement.executeQuery()).thenReturn(resultSet());

        assertThat(service(templates).retrieveAllOfficesForDropdown()).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("templates")
    void buildsDropdownQueryForBothDialects(final SQLTemplates templates) {
        final SQLQueryFactory factory = new SQLQueryFactory(new Configuration(templates), () -> connection);

        final SQLBindings bindings = OfficeReadPlatformServiceImpl.buildDropdownQuery(factory, ".2.%").getSQL();

        assertThat(bindings.getSQL().replaceAll("\\s+", " ")).startsWith("select o.id, ").contains(
                "SUBSTRING('........................................', 1, ((LENGTH(o.hierarchy) - LENGTH(REPLACE(o.hierarchy, '.', '')) - 1) * 4))",
                "o.name from m_office o where o.hierarchy like ?").endsWith("order by o.hierarchy asc");
        assertThat(bindings.getNullFriendlyBindings()).containsExactly(".2.%");
    }

    private OfficeReadPlatformService service(final SQLTemplates templates) {
        return new OfficeReadPlatformServiceImpl(null, null, context, null, inputValidator, null, null,
                new SQLQueryFactory(new Configuration(templates), () -> connection));
    }

    private static Stream<SQLTemplates> templates() {
        // The application also uses MySQLTemplates for MariaDB.
        return Stream.of(PostgreSQLTemplates.builder().build(), MySQLTemplates.builder().build());
    }

    private static Stream<Arguments> orderByCases() {
        final SQLTemplates postgres = PostgreSQLTemplates.builder().build();
        final SQLTemplates mysql = MySQLTemplates.builder().build();
        return Stream.of(Arguments.of(postgres, "id", "DESC", "o.id desc"), Arguments.of(mysql, "id", "asc", "o.id asc"),
                Arguments.of(postgres, "name", null, "o.name asc"), Arguments.of(mysql, "name", "desc", "o.name desc"),
                Arguments.of(postgres, "externalId", "ASC", "o.external_id asc"),
                Arguments.of(mysql, "externalId", "DESC", "o.external_id desc"),
                Arguments.of(postgres, "hierarchy", "DESC", "o.hierarchy desc"), Arguments.of(mysql, "hierarchy", null, "o.hierarchy asc"),
                Arguments.of(postgres, "openingDate", "ASC", "o.opening_date asc"),
                Arguments.of(mysql, "openingDate", "DESC", "o.opening_date desc"),
                Arguments.of(postgres, "nameDecorated", "DESC", "SUBSTRING('........................................', 1,"),
                Arguments.of(mysql, "nameDecorated", "ASC", "concat(SUBSTRING('........................................', 1,"));
    }

    private static ResultSet resultSet(final Object[]... rows) {
        final AtomicInteger current = new AtomicInteger(-1);
        final AtomicInteger lastColumn = new AtomicInteger();
        final Answer<Object> answer = invocation -> {
            final String method = invocation.getMethod().getName();
            if ("next".equals(method)) {
                return current.incrementAndGet() < rows.length;
            }
            if ("wasNull".equals(method)) {
                return rows[current.get()][lastColumn.get() - 1] == null;
            }
            if (method.startsWith("get") && invocation.getArguments().length > 0 && invocation.getArgument(0) instanceof Integer column) {
                lastColumn.set(column);
                final Object value = rows[current.get()][column - 1];
                return value == null ? Mockito.RETURNS_DEFAULTS.answer(invocation) : value;
            }
            return Mockito.RETURNS_DEFAULTS.answer(invocation);
        };
        return mock(ResultSet.class, answer);
    }
}
