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
package org.apache.fineract.organisation.teller.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.organisation.monetary.service.CurrencyReadPlatformService;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.apache.fineract.organisation.staff.service.StaffReadService;
import org.apache.fineract.organisation.teller.data.TellerData;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/**
 * {@code GET /v1/tellers} documents an {@code officeId} filter. See FINERACT-3390.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TellerManagementReadPlatformServiceImplTest {

    private static final String HIERARCHY = ".branch.";

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private PlatformSecurityContext context;
    @Mock
    private OfficeReadPlatformService officeReadPlatformService;
    @Mock
    private StaffReadService staffReadPlatformService;
    @Mock
    private CurrencyReadPlatformService currencyReadPlatformService;
    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;
    @Mock
    private PaginationHelper paginationHelper;
    @Mock
    private SqlValidator sqlValidator;

    private TellerManagementReadPlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TellerManagementReadPlatformServiceImpl(jdbcTemplate, context, officeReadPlatformService, staffReadPlatformService,
                currencyReadPlatformService, sqlGenerator, paginationHelper, sqlValidator);

        final Office office = mock(Office.class);
        when(office.getHierarchy()).thenReturn(HIERARCHY);
        final AppUser user = mock(AppUser.class);
        when(user.getOffice()).thenReturn(office);
        when(context.authenticatedUser()).thenReturn(user);
        when(jdbcTemplate.query(anyString(), ArgumentMatchers.<RowMapper<TellerData>>any(), any(Object[].class))).thenReturn(List.of());
    }

    /**
     * The office asked for has to reach the query. Without it every teller in the caller's hierarchy comes back,
     * whichever office was requested.
     */
    @Test
    void anOfficeIdIsAppliedToTheQuery() {
        service.getTellers(11L);

        assertThat(sqlOf(capturedQuery())).contains("t.office_id = ?");
        assertThat(capturedArguments()).containsExactly(HIERARCHY + "%", 11L);
    }

    /**
     * The caller's own hierarchy still bounds the result, so asking for an office in another branch cannot reach its
     * tellers.
     */
    @Test
    void theCallersHierarchyStillBoundsTheQuery() {
        service.getTellers(11L);

        assertThat(sqlOf(capturedQuery())).contains("o.hierarchy like ?");
        assertThat(capturedArguments()[0]).isEqualTo(HIERARCHY + "%");
    }

    /**
     * No office asked for keeps the previous behaviour: everything in the caller's own hierarchy.
     */
    @Test
    void noOfficeIdQueriesTheWholeHierarchy() {
        service.getTellers(null);

        assertThat(sqlOf(capturedQuery())).doesNotContain("t.office_id = ?");
        assertThat(capturedArguments()).containsExactly(HIERARCHY + "%");
    }

    /**
     * retrieveAllTellers(..) answers a different office scope for each value of its argument, so a caching proxy keyed
     * only on the caller's hierarchy would serve one scope in place of the other - and the "tellers" cache had no
     * eviction on any teller write either. The annotation never took effect in the first place, because the only caller
     * is getTellers(..) in this same class and a self-call does not pass through the proxy. FINERACT-3365 is the same
     * mistake on the office list.
     */
    @Test
    void theTellerListIsNotCached() throws NoSuchMethodException {
        final List<Method> cachedMethods = Arrays.stream(TellerManagementReadPlatformServiceImpl.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(Cacheable.class)).toList();
        assertThat(cachedMethods).isEmpty();

        final Method retrieveAllTellers = TellerManagementReadPlatformServiceImpl.class.getDeclaredMethod("retrieveAllTellers",
                boolean.class);
        assertThat(Modifier.isPrivate(retrieveAllTellers.getModifiers())).isTrue();
    }

    private ArgumentCaptor<String> capturedQuery() {
        final ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(jdbcTemplate).query(sql.capture(), ArgumentMatchers.<RowMapper<TellerData>>any(), any(Object[].class));
        return sql;
    }

    private String sqlOf(final ArgumentCaptor<String> captor) {
        return captor.getValue();
    }

    private Object[] capturedArguments() {
        final ArgumentCaptor<Object[]> arguments = ArgumentCaptor.forClass(Object[].class);
        org.mockito.Mockito.verify(jdbcTemplate).query(anyString(), ArgumentMatchers.<RowMapper<TellerData>>any(), arguments.capture());
        return arguments.getValue();
    }
}
