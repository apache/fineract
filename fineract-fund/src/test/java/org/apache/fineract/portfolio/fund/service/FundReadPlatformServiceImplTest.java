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
package org.apache.fineract.portfolio.fund.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.Projections;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.util.List;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.fund.data.FundData;
import org.apache.fineract.query.QMFund;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class FundReadPlatformServiceImplTest {

    private static final QMFund FUND = new QMFund("f");

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private PlatformSecurityContext context;

    @Mock
    private SQLQueryFactory queryFactory;

    private FundReadPlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new FundReadPlatformServiceImpl(jdbcTemplate, context, queryFactory);
    }

    @Test
    void retrieveAllFundsMapsRows() {
        givenRows(List.of(row(1L, "Alpha Fund", "EXT-1"), row(2L, "Beta Fund", null)));

        List<FundData> result = service.retrieveAllFunds();

        verify(context).authenticatedUser();
        assertEquals(2, result.size());
        assertEquals(1L, result.get(0).getId());
        assertEquals("Alpha Fund", result.get(0).getName());
        assertEquals("EXT-1", result.get(0).getExternalId());
        assertEquals(2L, result.get(1).getId());
        assertEquals("Beta Fund", result.get(1).getName());
        assertNull(result.get(1).getExternalId());
    }

    @Test
    void retrieveAllFundsReturnsEmptyListWhenNoFundsExist() {
        givenRows(List.of());

        List<FundData> result = service.retrieveAllFunds();

        verify(context).authenticatedUser();
        assertTrue(result.isEmpty());
    }

    @Test
    void retrieveAllFundsBuildsExpectedQuery() {
        SQLQuery<Tuple> query = givenRows(List.of(row(1L, "Alpha Fund", "EXT-1")));

        service.retrieveAllFunds();

        verify(context).authenticatedUser();
        verify(queryFactory).select(FUND.id, FUND.name, FUND.externalId);
        verify(query).from(FUND);
        verify(query).orderBy(FUND.name.asc());
        verify(query).fetch();
        verifyNoMoreInteractions(query);
    }

    @SuppressWarnings("unchecked")
    private SQLQuery<Tuple> givenRows(List<Tuple> rows) {
        SQLQuery<Tuple> query = mock(SQLQuery.class, RETURNS_SELF);
        when(queryFactory.select(FUND.id, FUND.name, FUND.externalId)).thenReturn(query);
        when(query.fetch()).thenReturn(rows);
        return query;
    }

    private static Tuple row(Long id, String name, String externalId) {
        return Projections.tuple(FUND.id, FUND.name, FUND.externalId).newInstance(id, name, externalId);
    }
}
