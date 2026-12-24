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
package org.apache.fineract.infrastructure.dataqueries.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.dataqueries.data.EntityTables;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.portfolio.search.service.SearchUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.support.KeyHolder;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DatatableEntryWriteServiceImplScoreTest {

    private static final String SURVEY = "ppi_survey";
    private static final Long CLIENT_ID = 3L;
    private static final String INSERT_SQL = "insert";
    private static final String EXPECTED_SCORE_SQL = """
            select sum(cv.code_score)
            from m_code_value cv
            where cv.id in (?, ?)
            limit ?""";

    private final List<String> executedScoreSql = new ArrayList<>();

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;
    @Mock
    private FromJsonHelper fromJsonHelper;
    @Mock
    private GenericDataService genericDataService;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private DatatableUtil datatableUtil;
    @Mock
    private Connection scoreConnection;
    @Mock
    private PreparedStatement scoreStatement;
    @Mock
    private ResultSet scoreResultSet;
    @Mock
    private PreparedStatement insertStatement;

    @BeforeEach
    void setUp() throws SQLException {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2024, 1, 16))));

        when(datatableUtil.queryForApplicationEntity(SURVEY)).thenReturn(EntityTables.CLIENT);
        when(datatableUtil.checkMainResourceExistsWithinScope(EntityTables.CLIENT, CLIENT_ID))
                .thenReturn(CommandProcessingResult.resourceResult(CLIENT_ID));
        when(genericDataService.fillResultsetColumnHeaders(SURVEY))
                .thenReturn(List.of(column("question_1", "INTEGER"), column("question_2", "INTEGER"), column("remarks", "VARCHAR")));

        when(scoreConnection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedScoreSql.add(invocation.getArgument(0));
            return scoreStatement;
        });
        when(scoreStatement.executeQuery()).thenReturn(scoreResultSet);
        when(scoreResultSet.next()).thenReturn(true, false);

        final Connection insertConnection = mock(Connection.class);
        when(sqlGenerator.getDialect()).thenReturn(DatabaseType.POSTGRESQL);
        when(sqlGenerator.buildInsert(eq(SURVEY), any(), any())).thenReturn(INSERT_SQL);
        when(insertConnection.prepareStatement(INSERT_SQL, PreparedStatement.RETURN_GENERATED_KEYS)).thenReturn(insertStatement);
        when(jdbcTemplate.update(any(PreparedStatementCreator.class), any(KeyHolder.class))).thenAnswer(invocation -> {
            invocation.<PreparedStatementCreator>getArgument(0).createPreparedStatement(insertConnection);
            return 1;
        });
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    static Stream<SQLTemplates> templates() {
        return Stream.of(PostgreSQLTemplates.builder().build(), MySQLTemplates.builder().build());
    }

    @ParameterizedTest
    @MethodSource("templates")
    void scoresOnlyTheSubmittedAnswers(final SQLTemplates templates) throws SQLException {
        when(scoreResultSet.getInt(1)).thenReturn(12);

        // The client id, the audit dates and the text must not be scored
        createSurveyEntry(templates, answers("question_1", "10", "question_2", "11", "remarks", "7"));

        assertEquals(List.of(EXPECTED_SCORE_SQL), executedScoreSql);
        verify(scoreStatement).setInt(1, 10);
        verify(scoreStatement).setInt(2, 11);
        assertInsertedScore(12);
    }

    @Test
    void scoreIsZeroWhenNoAnswerHasAScore() throws SQLException {
        when(scoreResultSet.getInt(1)).thenReturn(0);
        when(scoreResultSet.wasNull()).thenReturn(true);

        createSurveyEntry(PostgreSQLTemplates.builder().build(), answers("question_1", "10", "question_2", "11"));

        assertInsertedScore(0);
    }

    @Test
    void scoreIsZeroWithoutAQueryWhenThereAreNoAnswers() throws SQLException {
        createSurveyEntry(PostgreSQLTemplates.builder().build(), answers("question_1", "", "remarks", "none"));

        assertEquals(List.of(), executedScoreSql);
        assertInsertedScore(0);
    }

    private void createSurveyEntry(final SQLTemplates templates, final Map<String, String> answers) {
        when(fromJsonHelper.extractDataMap(any(), any())).thenReturn(answers);
        final SQLQueryFactory queryFactory = new SQLQueryFactory(new Configuration(templates), () -> scoreConnection);
        final DatatableEntryWriteServiceImpl underTest = new DatatableEntryWriteServiceImpl(jdbcTemplate, sqlGenerator, fromJsonHelper,
                genericDataService, new SearchUtil(mock(SqlValidator.class)), businessEventNotifierService, datatableUtil, queryFactory);

        underTest.createPPIEntry(SURVEY, CLIENT_ID, mock(JsonCommand.class));
    }

    private void assertInsertedScore(final int expectedScore) throws SQLException {
        final ArgumentCaptor<Object> values = ArgumentCaptor.forClass(Object.class);
        verify(insertStatement, atLeastOnce()).setObject(anyInt(), values.capture());
        // The score is the last inserted column
        assertEquals(expectedScore, values.getValue());
    }

    private static ResultsetColumnHeaderData column(final String name, final String type) {
        return ResultsetColumnHeaderData.detailed(name, type, 100L, true, false, List.of(), null, false, false, DatabaseType.POSTGRESQL);
    }

    private static Map<String, String> answers(final String... namesAndValues) {
        final Map<String, String> answers = new LinkedHashMap<>(Map.of("locale", "en"));
        for (int i = 0; i < namesAndValues.length; i += 2) {
            answers.put(namesAndValues[i], namesAndValues[i + 1]);
        }
        return answers;
    }
}
