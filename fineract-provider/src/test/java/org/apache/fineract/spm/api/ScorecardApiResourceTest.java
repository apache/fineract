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
package org.apache.fineract.spm.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.spm.data.ScorecardData;
import org.apache.fineract.spm.data.ScorecardValue;
import org.apache.fineract.spm.domain.Question;
import org.apache.fineract.spm.domain.Response;
import org.apache.fineract.spm.domain.Scorecard;
import org.apache.fineract.spm.domain.Survey;
import org.apache.fineract.spm.service.ScorecardReadPlatformService;
import org.apache.fineract.spm.service.ScorecardService;
import org.apache.fineract.spm.service.SpmService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ScorecardApiResourceTest {

    private static final Long SURVEY_ID = 11L;
    private static final Long CLIENT_ID = 22L;
    private static final Long QUESTION_ID = 33L;
    private static final Long RESPONSE_ID = 44L;

    @Mock
    private PlatformSecurityContext securityContext;
    @Mock
    private SpmService spmService;
    @Mock
    private ScorecardService scorecardService;
    @Mock
    private ClientRepositoryWrapper clientRepositoryWrapper;
    @Mock
    private ScorecardReadPlatformService scorecardReadPlatformService;
    @Mock
    private AppUser appUser;
    @Mock
    private Survey survey;
    @Mock
    private Client client;
    @Mock
    private Question question;
    @Mock
    private Response response;
    @Captor
    private ArgumentCaptor<List<Scorecard>> scorecardsCaptor;
    @InjectMocks
    private ScorecardApiResource underTest;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "scorecard-test", "Scorecard Test", "UTC", null));
        when(securityContext.authenticatedUser()).thenReturn(appUser);
        when(spmService.findById(SURVEY_ID)).thenReturn(survey);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void createScorecardUsesClientInUserScope() {
        when(clientRepositoryWrapper.findOneInUserScope(CLIENT_ID, false)).thenReturn(client);
        when(survey.getQuestions()).thenReturn(List.of(question));
        when(question.getId()).thenReturn(QUESTION_ID);
        when(question.getResponses()).thenReturn(List.of(response));
        when(response.getId()).thenReturn(RESPONSE_ID);
        ScorecardData request = scorecardRequest();

        underTest.createScorecard(SURVEY_ID, request);

        verify(clientRepositoryWrapper).findOneInUserScope(CLIENT_ID, false);
        verify(clientRepositoryWrapper, never()).findOneWithNotFoundDetection(anyLong());
        verify(scorecardService).createScorecard(scorecardsCaptor.capture());
        assertThat(scorecardsCaptor.getValue()).singleElement().satisfies(scorecard -> {
            assertThat(scorecard.getSurvey()).isSameAs(survey);
            assertThat(scorecard.getQuestion()).isSameAs(question);
            assertThat(scorecard.getResponse()).isSameAs(response);
            assertThat(scorecard.getAppUser()).isSameAs(appUser);
            assertThat(scorecard.getClient()).isSameAs(client);
            assertThat(scorecard.getValue()).isEqualTo(42);
            assertThat(scorecard.getCreatedOn()).isNotNull();
        });
    }

    @Test
    void createScorecardStopsWhenScopedClientLookupFails() {
        ScorecardData request = scorecardRequest();
        when(clientRepositoryWrapper.findOneInUserScope(CLIENT_ID, false))
                .thenThrow(new NoAuthorizationException("Client is not available in the current scope."));

        NoAuthorizationException exception = assertThrows(NoAuthorizationException.class,
                () -> underTest.createScorecard(SURVEY_ID, request));

        assertThat(exception).hasMessage("Client is not available in the current scope.");
        verify(clientRepositoryWrapper).findOneInUserScope(CLIENT_ID, false);
        verifyNoInteractions(scorecardService);
    }

    private ScorecardData scorecardRequest() {
        ScorecardData request = ScorecardData.instance(null, null, null, SURVEY_ID, null, CLIENT_ID);
        request.setScorecardValues(List.of(ScorecardValue.instance(QUESTION_ID, RESPONSE_ID, 42, null)));
        return request;
    }
}
