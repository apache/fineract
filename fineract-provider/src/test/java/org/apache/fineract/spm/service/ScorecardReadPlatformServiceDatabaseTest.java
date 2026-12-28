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
package org.apache.fineract.spm.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import java.sql.Timestamp;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.spm.data.ScorecardData;
import org.apache.fineract.spm.data.ScorecardValue;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

/**
 * Runs the three scorecard reads of {@link ScorecardReadPlatformService} against a real database. On PostgreSQL they
 * all failed before FINERACT-3598: the query used {@code user}, a reserved word there, as a table alias, and grouped by
 * columns that do not cover the selected ones.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(ScorecardReadPlatformServiceDatabaseTest.TestConfig.class)
class ScorecardReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long HEAD_OFFICE_ID = 1L;
    private static final long APP_USER_ID = 1L;
    private static final long SURVEY_ID = 990_601L;
    private static final long OTHER_SURVEY_ID = 990_602L;
    private static final long FIRST_QUESTION_ID = 990_611L;
    private static final long SECOND_QUESTION_ID = 990_612L;
    private static final long OTHER_SURVEY_QUESTION_ID = 990_613L;
    private static final long FIRST_RESPONSE_ID = 990_621L;
    private static final long SECOND_RESPONSE_ID = 990_622L;
    private static final long OTHER_SURVEY_RESPONSE_ID = 990_623L;
    private static final long CLIENT_ID = 990_631L;
    private static final long OTHER_CLIENT_ID = 990_632L;
    private static final long CLIENT_FIRST_ANSWER_ID = 990_641L;
    private static final long CLIENT_SECOND_ANSWER_ID = 990_642L;
    private static final long OTHER_CLIENT_ANSWER_ID = 990_643L;
    private static final long CLIENT_OTHER_SURVEY_ANSWER_ID = 990_644L;
    private static final String SURVEY_NAME = "Scorecard test survey";

    private final JdbcTemplate jdbcTemplate;
    private final ScorecardReadPlatformService scorecardReadPlatformService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        ScorecardReadPlatformService scorecardReadPlatformService(final JdbcTemplate jdbcTemplate) {
            return new ScorecardReadPlatformServiceImpl(jdbcTemplate, mock(PlatformSecurityContext.class));
        }
    }

    @BeforeEach
    void setUp() {
        // the value mapper converts created_on with the time zone of the current tenant
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        insertSurvey(SURVEY_ID, "SCTEST1", SURVEY_NAME);
        insertSurvey(OTHER_SURVEY_ID, "SCTEST2", "Other scorecard test survey");
        insertQuestion(FIRST_QUESTION_ID, SURVEY_ID, 1);
        insertQuestion(SECOND_QUESTION_ID, SURVEY_ID, 2);
        insertQuestion(OTHER_SURVEY_QUESTION_ID, OTHER_SURVEY_ID, 1);
        insertResponse(FIRST_RESPONSE_ID, FIRST_QUESTION_ID, 10);
        insertResponse(SECOND_RESPONSE_ID, SECOND_QUESTION_ID, 20);
        insertResponse(OTHER_SURVEY_RESPONSE_ID, OTHER_SURVEY_QUESTION_ID, 30);
        insertClient(CLIENT_ID, "Scorecard test client");
        insertClient(OTHER_CLIENT_ID, "Other scorecard test client");
        insertAnswer(CLIENT_FIRST_ANSWER_ID, SURVEY_ID, FIRST_QUESTION_ID, FIRST_RESPONSE_ID, CLIENT_ID, 10);
        insertAnswer(CLIENT_SECOND_ANSWER_ID, SURVEY_ID, SECOND_QUESTION_ID, SECOND_RESPONSE_ID, CLIENT_ID, 20);
        insertAnswer(OTHER_CLIENT_ANSWER_ID, SURVEY_ID, FIRST_QUESTION_ID, FIRST_RESPONSE_ID, OTHER_CLIENT_ID, 10);
        insertAnswer(CLIENT_OTHER_SURVEY_ANSWER_ID, OTHER_SURVEY_ID, OTHER_SURVEY_QUESTION_ID, OTHER_SURVEY_RESPONSE_ID, CLIENT_ID, 30);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_survey_scorecards where id between ? and ?", CLIENT_FIRST_ANSWER_ID,
                CLIENT_OTHER_SURVEY_ANSWER_ID);
        jdbcTemplate.update("delete from m_survey_responses where id between ? and ?", FIRST_RESPONSE_ID, OTHER_SURVEY_RESPONSE_ID);
        jdbcTemplate.update("delete from m_survey_questions where id between ? and ?", FIRST_QUESTION_ID, OTHER_SURVEY_QUESTION_ID);
        jdbcTemplate.update("delete from m_surveys where id between ? and ?", SURVEY_ID, OTHER_SURVEY_ID);
        jdbcTemplate.update("delete from m_client where id between ? and ?", CLIENT_ID, OTHER_CLIENT_ID);
        ThreadLocalContextUtil.reset();
    }

    @Test
    void readsTheScorecardsOfASurvey() {
        assertEquals(List.of(CLIENT_FIRST_ANSWER_ID, CLIENT_SECOND_ANSWER_ID, OTHER_CLIENT_ANSWER_ID),
                ids(scorecardReadPlatformService.retrieveScorecardBySurvey(SURVEY_ID)));
    }

    @Test
    void readsTheScorecardsOfAClientInEverySurvey() {
        assertEquals(List.of(CLIENT_FIRST_ANSWER_ID, CLIENT_SECOND_ANSWER_ID, CLIENT_OTHER_SURVEY_ANSWER_ID),
                ids(scorecardReadPlatformService.retrieveScorecardByClient(CLIENT_ID)));
    }

    @Test
    void readsTheScorecardsOfAClientInOneSurvey() {
        assertEquals(List.of(CLIENT_FIRST_ANSWER_ID, CLIENT_SECOND_ANSWER_ID),
                ids(scorecardReadPlatformService.retrieveScorecardBySurveyAndClient(SURVEY_ID, CLIENT_ID)));
    }

    @Test
    void mapsTheSurveyTheUserAndTheValues() {
        final ScorecardData scorecard = scorecardReadPlatformService.retrieveScorecardBySurveyAndClient(SURVEY_ID, CLIENT_ID).stream()
                .filter(data -> data.getId() == CLIENT_SECOND_ANSWER_ID).findFirst().orElseThrow();

        assertEquals(SURVEY_ID, scorecard.getSurveyId());
        assertEquals(SURVEY_NAME, scorecard.getSurveyName());
        assertEquals(CLIENT_ID, scorecard.getClientId());
        assertEquals(APP_USER_ID, scorecard.getUserId());
        assertEquals(jdbcTemplate.queryForObject("select username from m_appuser where id = ?", String.class, APP_USER_ID),
                scorecard.getUsername());

        final List<ScorecardValue> values = scorecard.getScorecardValues().stream()
                .sorted(Comparator.comparing(ScorecardValue::getQuestionId)).toList();
        assertEquals(List.of(FIRST_QUESTION_ID, SECOND_QUESTION_ID), values.stream().map(ScorecardValue::getQuestionId).toList());
        assertEquals(List.of(FIRST_RESPONSE_ID, SECOND_RESPONSE_ID), values.stream().map(ScorecardValue::getResponseId).toList());
        assertEquals(List.of(10, 20), values.stream().map(ScorecardValue::getValue).toList());
    }

    private static List<Long> ids(final Collection<ScorecardData> scorecards) {
        return scorecards.stream().map(ScorecardData::getId).sorted().toList();
    }

    private void insertSurvey(final long id, final String key, final String name) {
        jdbcTemplate.update("insert into m_surveys (id, a_key, a_name, country_code) values (?, ?, ?, ?)", id, key, name, "KE");
    }

    private void insertQuestion(final long id, final long surveyId, final int sequenceNo) {
        jdbcTemplate.update("insert into m_survey_questions (id, survey_id, a_key, a_text, sequence_no) values (?, ?, ?, ?, ?)", id,
                surveyId, "Q" + sequenceNo, "Question " + sequenceNo, sequenceNo);
    }

    private void insertResponse(final long id, final long questionId, final int value) {
        jdbcTemplate.update("insert into m_survey_responses (id, question_id, a_text, a_value, sequence_no) values (?, ?, ?, ?, ?)", id,
                questionId, "Answer worth " + value, value, 1);
    }

    private void insertClient(final long id, final String displayName) {
        jdbcTemplate.update(
                "insert into m_client (id, account_no, office_id, display_name, created_by, created_on_utc, last_modified_by, "
                        + "last_modified_on_utc) values (?, ?, ?, ?, ?, current_timestamp, ?, current_timestamp)",
                id, "SC" + id, HEAD_OFFICE_ID, displayName, APP_USER_ID, APP_USER_ID);
    }

    private void insertAnswer(final long id, final long surveyId, final long questionId, final long responseId, final long clientId,
            final int value) {
        jdbcTemplate.update(
                "insert into m_survey_scorecards (id, survey_id, question_id, response_id, user_id, client_id, created_on, a_value) "
                        + "values (?, ?, ?, ?, ?, ?, ?, ?)",
                id, surveyId, questionId, responseId, APP_USER_ID, clientId, Timestamp.valueOf("2026-03-01 10:00:00"), value);
    }
}
