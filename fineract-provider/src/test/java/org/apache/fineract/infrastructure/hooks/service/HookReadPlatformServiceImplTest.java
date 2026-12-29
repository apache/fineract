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
package org.apache.fineract.infrastructure.hooks.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.Expression;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.Predicate;
import com.querydsl.sql.RelationalPath;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.util.List;
import org.apache.fineract.infrastructure.hooks.data.HookDetailsData;
import org.apache.fineract.infrastructure.hooks.data.HookEntityData;
import org.apache.fineract.infrastructure.hooks.data.HookGroupingData;
import org.apache.fineract.infrastructure.hooks.domain.HookRepository;
import org.apache.fineract.query.QMHookTemplates;
import org.apache.fineract.query.QMPermission;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class HookReadPlatformServiceImplTest {

    private static final QMHookTemplates TEMPLATE = new QMHookTemplates("s");
    private static final QMPermission PERMISSION = new QMPermission("p");

    @SuppressWarnings("unchecked")
    @Test
    void retrieveNewHookDetailsGroupsAndSortsEventsFromQuerydsl() {
        final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        final HookRepository hookRepository = mock(HookRepository.class);
        final SQLQueryFactory queryFactory = mock(SQLQueryFactory.class);
        final SQLQuery<Tuple> query = mock(SQLQuery.class);
        final SQLQuery<Tuple> templateQuery = mock(SQLQuery.class);

        when(jdbcTemplate.query(anyString(), any(RowMapper.class))).thenReturn(List.of());
        when(queryFactory.select(PERMISSION.grouping, PERMISSION.entityName, PERMISSION.actionName)).thenReturn(query);
        when(query.from(any(RelationalPath.class))).thenReturn(query);
        when(query.where(any(Predicate[].class))).thenReturn(query);
        when(query.orderBy(any(OrderSpecifier[].class))).thenReturn(query);
        when(queryFactory.select(TEMPLATE.id, TEMPLATE.name)).thenReturn(templateQuery);
        when(templateQuery.from(any(RelationalPath.class))).thenReturn(templateQuery);
        when(templateQuery.orderBy(any(OrderSpecifier[].class))).thenReturn(templateQuery);
        when(templateQuery.orderBy(any(OrderSpecifier.class))).thenReturn(templateQuery);
        when(templateQuery.fetch()).thenReturn(List.of());

        final Tuple row1 = mockTuple("portfolio", "LOAN", "UPDATE");
        final Tuple row2 = mockTuple("portfolio", "CLIENT", "CREATE");
        final Tuple row3 = mockTuple("portfolio", "LOAN", "CREATE");
        final Tuple row4 = mockTuple("accounting", "GLACCOUNT", "DELETE");
        final Tuple row5 = mockTuple("accounting", "CLIENT", "ACTIVATE");
        when(query.fetch()).thenReturn(List.of(row1, row2, row3, row4, row5));

        final HookReadPlatformServiceImpl service = new HookReadPlatformServiceImpl(jdbcTemplate, hookRepository, queryFactory);
        final HookDetailsData details = service.retrieveNewHookDetails(null);

        verify(query).where(PERMISSION.actionName.notLike("%CHECKER%"), PERMISSION.actionName.notLike("%READ%"));
        verify(query).orderBy(PERMISSION.grouping.asc(), PERMISSION.entityName.asc());

        final List<HookGroupingData> groupings = details.getGroupings();
        assertThat(groupings).extracting(HookGroupingData::getName).containsExactly("accounting", "portfolio");

        assertThat(groupings.get(0).getEntities()).usingRecursiveFieldByFieldElementComparator().containsExactly(
                HookEntityData.builder().name("CLIENT").actions(List.of("ACTIVATE")).build(),
                HookEntityData.builder().name("GLACCOUNT").actions(List.of("DELETE")).build());

        assertThat(groupings.get(1).getEntities()).usingRecursiveFieldByFieldElementComparator().containsExactly(
                HookEntityData.builder().name("CLIENT").actions(List.of("CREATE")).build(),
                HookEntityData.builder().name("LOAN").actions(List.of("CREATE", "UPDATE")).build());
    }

    private static Tuple mockTuple(final String grouping, final String entityName, final String actionName) {
        final Tuple tuple = mock(Tuple.class);
        when(tuple.get(any(Expression.class))).thenAnswer(invocation -> {
            final Expression<?> expr = invocation.getArgument(0);
            if (PERMISSION.grouping.equals(expr)) {
                return grouping;
            }
            if (PERMISSION.entityName.equals(expr)) {
                return entityName;
            }
            if (PERMISSION.actionName.equals(expr)) {
                return actionName;
            }
            return null;
        });
        return tuple;
    }
}
