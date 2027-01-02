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
package org.apache.fineract.infrastructure.codes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.Projections;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLBindings;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepository;
import org.apache.fineract.infrastructure.codes.exception.CodeValueNotFoundException;
import org.apache.fineract.infrastructure.codes.mapper.CodeValueMapper;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.query.QMCode;
import org.apache.fineract.query.QMCodeValue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

@ExtendWith(MockitoExtension.class)
public class CodeValueReadPlatformServiceTest {

    // Equal to the service's own "cv" and "c" alias: QueryDSL paths compare by alias and column name.
    private static final QMCode code = new QMCode("c");
    private static final QMCodeValue cv = new QMCodeValue("cv");

    @Mock
    private SQLQueryFactory queryFactory;

    @Mock
    private PlatformSecurityContext context;

    @Mock
    private CodeValueRepository codeValueRepository;

    @Mock
    private CodeValueMapper codeValueMapper;

    private CodeValueReadPlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CodeValueReadPlatformServiceImpl(queryFactory, context, codeValueRepository, codeValueMapper);
    }

    @Test
    void retrieveCodeValueMapsEveryProperty() {
        givenRows(row(1, "Passport", null, 1, true, false));

        CodeValueData result = service.retrieveCodeValue(1L);

        assertEquals(1L, result.getId());
        assertEquals("Passport", result.getName());
        assertNull(result.getDescription());
        assertEquals(1, result.getPosition());
        assertTrue(result.getActive());
        assertFalse(result.getMandatory());
    }

    @Test
    void retrieveCodeValueThrowsValueNotFound() {
        givenRows();
        assertThrows(CodeValueNotFoundException.class, () -> service.retrieveCodeValue(1L));
    }

    @Test
    void retrieveCodeValueRejectsNullAndOutOfIntRangeWithoutQuerying() {
        assertThrows(CodeValueNotFoundException.class, () -> service.retrieveCodeValue(null));
        assertThrows(CodeValueNotFoundException.class, () -> service.retrieveCodeValue(4294967297L));
        verifyNoInteractions(queryFactory);
    }

    @Test
    void retrieveAllCodeValuesReturnsEmptyListForNullAndOutOfIntRangeWithoutQuerying() {
        assertTrue(service.retrieveAllCodeValues((Long) null).isEmpty());
        assertTrue(service.retrieveAllCodeValues(4294967297L).isEmpty());
        verifyNoInteractions(queryFactory);
    }

    @Test
    void retrieveCodeValueReadsCorrectCodeValue() {
        SQLQuery<Tuple> query = givenRows(row(1, "Passport", null, 1, true, false));

        service.retrieveCodeValue(1L);
        InOrder order = inOrder(context, queryFactory);

        order.verify(context).authenticatedUser();
        order.verify(queryFactory).select(cv.id, cv.codeValue, cv.codeDescription, cv.orderPosition, cv.isActive, cv.isMandatory);
        verify(query).from(cv);
        verify(query).innerJoin(code);
        verify(query).on(cv.codeId.eq(code.id));
        verify(query).where(cv.id.eq(1));
    }

    @Test
    void retrieveAllCodeValuesMapsEveryRowIncludingInactive() {
        givenRows(row(1, "Passport", "Travel document", 1, false, false), row(2, "Drivers License", "Photo Identification", 2, true, true));

        Collection<CodeValueData> result = service.retrieveAllCodeValues(1L);

        assertThat(result)
                .extracting(CodeValueData::getId, CodeValueData::getName, CodeValueData::getDescription, CodeValueData::getPosition,
                        CodeValueData::getActive, CodeValueData::getMandatory)
                .containsExactly(tuple(1L, "Passport", "Travel document", 1, false, false),
                        tuple(2L, "Drivers License", "Photo Identification", 2, true, true));
    }

    @Test
    void retrieveAllCodeValuesFiltersByCodeId() {
        SQLQuery<Tuple> query = givenRows();

        service.retrieveAllCodeValues(10L);
        InOrder order = inOrder(context, queryFactory);

        order.verify(context).authenticatedUser();
        order.verify(queryFactory).select(cv.id, cv.codeValue, cv.codeDescription, cv.orderPosition, cv.isActive, cv.isMandatory);
        verify(query).from(cv);
        verify(query).innerJoin(code);
        verify(query).on(cv.codeId.eq(code.id));
        verify(query).where(code.id.eq(10));
        verify(query).orderBy(cv.orderPosition.asc());
    }

    @Test
    void retrieveAllCodeValuesGeneratesExpectedSql() {
        final SQLQuery<Tuple> query = stubQueryWithTemplates(PostgreSQLTemplates.builder().build());

        service.retrieveAllCodeValues(10L);

        SQLBindings bindings = query.getSQL();
        assertEquals(
                "select cv.id, cv.code_value, cv.code_description, cv.order_position, cv.is_active, cv.is_mandatory from m_code_value cv inner join m_code c on cv.code_id = c.id where c.id = ? order by cv.order_position asc",
                bindings.getSQL().replaceAll("\\s+", " "));
        assertEquals(List.of(10), bindings.getNullFriendlyBindings());
    }

    @Test
    void retrieveCodeValuesByCodeMapsEveryRowIntoMutableList() {
        givenRows(row(1, "Passport", "Travel document", 1, true, false), row(2, "Driving License", null, 2, true, true));

        List<CodeValueData> result = service.retrieveCodeValuesByCode("Customer Identifier");

        assertEquals(2, result.size());
        CodeValueData first = result.get(0);
        assertEquals(1L, first.getId());
        assertEquals("Passport", first.getName());
        assertEquals("Travel document", first.getDescription());
        assertEquals(1, first.getPosition());
        assertTrue(first.getActive());
        assertFalse(first.getMandatory());
        assertEquals("Driving License", result.get(1).getName());
        assertTrue(result.get(1).getMandatory());
        // AccountingRuleApiResource appends to the returned list, so it must stay mutable.
        result.add(new CodeValueData());
    }

    @Test
    void retrieveCodeValuesByCodeFiltersByCodeNameAndActive() {
        SQLQuery<Tuple> query = givenRows();

        service.retrieveCodeValuesByCode("Customer Identifier");
        InOrder order = inOrder(context, queryFactory);

        order.verify(context).authenticatedUser();
        order.verify(queryFactory).select(cv.id, cv.codeValue, cv.codeDescription, cv.orderPosition, cv.isActive, cv.isMandatory);
        verify(query).from(cv);
        verify(query).innerJoin(code);
        verify(query).on(cv.codeId.eq(code.id));
        verify(query).where(code.codeName.like("Customer Identifier"), cv.isActive.isTrue());
        verify(query).orderBy(cv.orderPosition.asc());
    }

    private SQLQuery<Tuple> stubQueryWithTemplates(final SQLTemplates templates) {
        final SQLQuery<Tuple> query = new SQLQuery<Tuple>(templates) {

            @Override
            public List<Tuple> fetch() {
                return List.of();
            }
        };
        when(queryFactory.select(cv.id, cv.codeValue, cv.codeDescription, cv.orderPosition, cv.isActive, cv.isMandatory))
                .thenReturn(query.select(cv.id, cv.codeValue, cv.codeDescription, cv.orderPosition, cv.isActive, cv.isMandatory));
        return query;
    }

    /**
     * The three cached reads share the code_values cache, so each needs a key of its own. retrieveCodeValuesByCode(..)
     * keys on the code's *name* and retrieveAllCodeValues(..) on the code's *id*; with the same 'cv' suffix on both, a
     * code named "7" and the code with id 7 answered each other's values, because a code name is free text.
     */
    @Test
    void theThreeCachedReadsDoNotShareACacheKey() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        try {
            final List<String> keys = List.of(cacheKeyOf("retrieveCodeValuesByCode", Map.of("code", "7")),
                    cacheKeyOf("retrieveAllCodeValues", Map.of("codeId", 7L)), cacheKeyOf("retrieveCodeValue", Map.of("codeValueId", 7L)));
            final Set<String> distinct = keys.stream().collect(Collectors.toSet());

            assertEquals(keys.size(), distinct.size(), "the cached reads of code_values must not share a key: " + keys);
        } finally {
            ThreadLocalContextUtil.reset();
        }
    }

    private static String cacheKeyOf(final String methodName, final Map<String, Object> arguments) {
        final Method method = Arrays.stream(CodeValueReadPlatformServiceImpl.class.getDeclaredMethods())
                .filter(candidate -> candidate.getName().equals(methodName) && candidate.isAnnotationPresent(Cacheable.class)).findFirst()
                .orElseThrow(() -> new AssertionError(methodName + " is no longer annotated with @Cacheable"));
        final Cacheable cacheable = method.getAnnotation(Cacheable.class);
        final Set<String> caches = Stream.concat(Arrays.stream(cacheable.value()), Arrays.stream(cacheable.cacheNames()))
                .collect(Collectors.toSet());
        assertEquals(Set.of("code_values"), caches, methodName + " is expected to read from the code_values cache");

        final StandardEvaluationContext evaluationContext = new StandardEvaluationContext();
        arguments.forEach(evaluationContext::setVariable);
        return new SpelExpressionParser().parseExpression(cacheable.key()).getValue(evaluationContext, String.class);
    }

    @SuppressWarnings("unchecked")
    private SQLQuery<Tuple> givenRows(Tuple... rows) {
        // RETURNS_SELF makes from/innerJoin/on/where return the same mock, so only fetchOne() and fetch() need
        // stubbing.
        SQLQuery<Tuple> query = mock(SQLQuery.class, RETURNS_SELF);
        when(queryFactory.select(cv.id, cv.codeValue, cv.codeDescription, cv.orderPosition, cv.isActive, cv.isMandatory)).thenReturn(query);
        lenient().when(query.fetchOne()).thenReturn(rows.length == 0 ? null : rows[0]);
        lenient().when(query.fetch()).thenReturn(List.of(rows));
        return query;
    }

    private static Tuple row(Integer id, String codeValue, String codeDescription, Integer orderPosition, Boolean isActive,
            Boolean isMandatory) {
        return Projections.tuple(cv.id, cv.codeValue, cv.codeDescription, cv.orderPosition, cv.isActive, cv.isMandatory).newInstance(id,
                codeValue, codeDescription, orderPosition, isActive, isMandatory);
    }
}
