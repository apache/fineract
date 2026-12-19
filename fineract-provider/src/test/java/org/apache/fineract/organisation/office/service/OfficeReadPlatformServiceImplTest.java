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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.Expression;
import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLBindings;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.InputValidator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.service.CurrencyReadPlatformService;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepository;
import org.apache.fineract.organisation.office.mapper.OfficeDataMapper;
import org.apache.fineract.query.QMOffice;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings("unchecked")
class OfficeReadPlatformServiceImplTest {

    private static final QMOffice OFFICE = new QMOffice("o");

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;

    @Mock
    private PlatformSecurityContext context;

    @Mock
    private CurrencyReadPlatformService currencyReadPlatformService;

    @Mock
    private InputValidator inputValidator;

    @Mock
    private OfficeRepository officeRepository;

    @Mock
    private OfficeDataMapper officeDataMapper;

    @Mock
    private SQLQueryFactory queryFactory;

    private OfficeReadPlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new OfficeReadPlatformServiceImpl(jdbcTemplate, sqlGenerator, context, currencyReadPlatformService, inputValidator,
                officeRepository, officeDataMapper, queryFactory);
    }

    @Test
    void retrieveAllOfficesForDropdownReturnsMappedOffices() {
        mockAuthenticatedUserWithHierarchy(".1.");

        final SQLQuery<Tuple> query = mock(SQLQuery.class, RETURNS_SELF);
        when(queryFactory.select(any(Expression.class), any(Expression.class), any(Expression.class))).thenReturn(query);

        final Tuple headOffice = mockTuple(1L, "Head Office", "Head Office");
        final Tuple branchOffice = mockTuple(2L, "....Branch A", "Branch A");
        when(query.fetch()).thenReturn(List.of(headOffice, branchOffice));

        final Collection<OfficeData> result = service.retrieveAllOfficesForDropdown();

        assertNotNull(result);
        assertEquals(2, result.size());

        final Iterator<OfficeData> iterator = result.iterator();
        final OfficeData first = iterator.next();
        assertEquals(1L, first.getId());
        assertEquals("Head Office", first.getName());
        assertEquals("Head Office", first.getNameDecorated());
        assertNull(first.getHierarchy());

        final OfficeData second = iterator.next();
        assertEquals(2L, second.getId());
        assertEquals("Branch A", second.getName());
        assertEquals("....Branch A", second.getNameDecorated());

        verify(query).from(OFFICE);
        verify(query).where(OFFICE.hierarchy.like(".1.%"));
        verify(query).orderBy(OFFICE.hierarchy.asc());
        verify(query).fetch();
    }

    @Test
    void retrieveAllOfficesForDropdownReturnsEmptyCollectionWhenNoOfficesFound() {
        mockAuthenticatedUserWithHierarchy(".1.2.");

        final SQLQuery<Tuple> query = mock(SQLQuery.class, RETURNS_SELF);
        when(queryFactory.select(any(Expression.class), any(Expression.class), any(Expression.class))).thenReturn(query);
        when(query.fetch()).thenReturn(List.of());

        final Collection<OfficeData> result = service.retrieveAllOfficesForDropdown();

        assertNotNull(result);
        assertTrue(result.isEmpty());
        verify(query).where(OFFICE.hierarchy.like(".1.2.%"));
        verify(query).orderBy(OFFICE.hierarchy.asc());
    }

    @Test
    void retrieveAllOfficesForDropdownGeneratesValidSqlForMySQLAndPostgreSQL() {
        assertDropdownSqlBindings(MySQLTemplates.DEFAULT);
        assertDropdownSqlBindings(PostgreSQLTemplates.DEFAULT);
    }

    private void assertDropdownSqlBindings(final SQLTemplates templates) {
        final SQLQueryFactory realQueryFactory = new SQLQueryFactory(new Configuration(templates), () -> null);

        final SQLBindings bindings = OfficeReadPlatformServiceImpl.buildDropdownQuery(realQueryFactory, OFFICE, ".1.%").getSQL();

        final String normalizedSql = bindings.getSQL().replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
        assertTrue(normalizedSql.contains("select o.id,"));
        assertTrue(normalizedSql.contains("o.name"));
        assertTrue(normalizedSql.contains("from m_office o"));
        assertTrue(normalizedSql.contains("where o.hierarchy like ?"));
        assertTrue(normalizedSql.endsWith("order by o.hierarchy asc"));
        assertEquals(List.of(".1.%"), bindings.getNullFriendlyBindings());
    }

    private void mockAuthenticatedUserWithHierarchy(final String hierarchy) {
        final AppUser user = mock(AppUser.class);
        final Office office = mock(Office.class);
        when(context.authenticatedUser()).thenReturn(user);
        when(user.getOffice()).thenReturn(office);
        when(office.getHierarchy()).thenReturn(hierarchy);
    }

    private static Tuple mockTuple(final Long id, final String nameDecorated, final String name) {
        final Tuple tuple = mock(Tuple.class);
        when(tuple.get(0, Long.class)).thenReturn(id);
        when(tuple.get(1, String.class)).thenReturn(nameDecorated);
        when(tuple.get(2, String.class)).thenReturn(name);
        return tuple;
    }
}
