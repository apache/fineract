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
package org.apache.fineract.infrastructure.reportmailingjob.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.Projections;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.util.Collection;
import java.util.List;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobConfigurationData;
import org.apache.fineract.infrastructure.reportmailingjob.exception.ReportMailingJobConfigurationNotFoundException;
import org.apache.fineract.query.QMReportMailingJobConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReportMailingJobConfigurationReadPlatformServiceImplTest {

    private static final QMReportMailingJobConfiguration RMJC = new QMReportMailingJobConfiguration("rmjc");

    @Mock
    private SQLQueryFactory queryFactory;

    private ReportMailingJobConfigurationReadPlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ReportMailingJobConfigurationReadPlatformServiceImpl(queryFactory);
    }

    @Test
    void retrieveAllReportMailingJobConfigurationsMapsMultipleRows() {
        givenRows(List.of(row(1, "GMAIL_SMTP_SERVER", "smtp.gmail.com"), row(2, "GMAIL_SMTP_PORT", "587")));

        Collection<ReportMailingJobConfigurationData> result = service.retrieveAllReportMailingJobConfigurations();

        assertThat(result)
                .extracting(ReportMailingJobConfigurationData::getId, ReportMailingJobConfigurationData::getName,
                        ReportMailingJobConfigurationData::getValue)
                .containsExactly(tuple(1, "GMAIL_SMTP_SERVER", "smtp.gmail.com"), tuple(2, "GMAIL_SMTP_PORT", "587"));
    }

    @Test
    void retrieveAllReportMailingJobConfigurationsReturnsEmptyWhenNoRows() {
        givenRows(List.of());

        Collection<ReportMailingJobConfigurationData> result = service.retrieveAllReportMailingJobConfigurations();

        assertThat(result).isEmpty();
    }

    @Test
    void retrieveAllReportMailingJobConfigurationsBuildsExpectedQuery() {
        SQLQuery<Tuple> query = givenRows(List.of(row(1, "GMAIL_SMTP_SERVER", "smtp.gmail.com")));

        service.retrieveAllReportMailingJobConfigurations();

        verify(queryFactory).select(RMJC.id, RMJC.name, RMJC.value);
        verify(query).from(RMJC);
        verify(query).fetch();
        verifyNoMoreInteractions(query);
    }

    @Test
    void retrieveReportMailingJobConfigurationMapsRow() {
        givenSingleRow(row(2, "GMAIL_SMTP_PORT", "587"));

        ReportMailingJobConfigurationData result = service.retrieveReportMailingJobConfiguration("GMAIL_SMTP_PORT");

        assertNotNull(result);
        assertEquals(2, result.getId());
        assertEquals("GMAIL_SMTP_PORT", result.getName());
        assertEquals("587", result.getValue());
    }

    @Test
    void retrieveReportMailingJobConfigurationBuildsExpectedQuery() {
        SQLQuery<Tuple> query = givenSingleRow(row(2, "GMAIL_SMTP_PORT", "587"));

        service.retrieveReportMailingJobConfiguration("GMAIL_SMTP_PORT");

        verify(queryFactory).select(RMJC.id, RMJC.name, RMJC.value);
        verify(query).from(RMJC);
        verify(query).where(RMJC.name.eq("GMAIL_SMTP_PORT"));
        verify(query).fetchOne();
        verifyNoMoreInteractions(query);
    }

    @Test
    void retrieveReportMailingJobConfigurationThrowsExceptionWhenNotFound() {
        givenSingleRow(null);

        ReportMailingJobConfigurationNotFoundException exception = assertThrows(ReportMailingJobConfigurationNotFoundException.class,
                () -> service.retrieveReportMailingJobConfiguration("NON_EXISTENT"));

        assertEquals("error.msg.report.mailing.job.configuration.name.invalid", exception.getGlobalisationMessageCode());
    }

    @SuppressWarnings("unchecked")
    private SQLQuery<Tuple> givenRows(List<Tuple> rows) {
        SQLQuery<Tuple> query = mock(SQLQuery.class, RETURNS_SELF);
        when(queryFactory.select(RMJC.id, RMJC.name, RMJC.value)).thenReturn(query);
        when(query.fetch()).thenReturn(rows);
        return query;
    }

    @SuppressWarnings("unchecked")
    private SQLQuery<Tuple> givenSingleRow(Tuple row) {
        SQLQuery<Tuple> query = mock(SQLQuery.class, RETURNS_SELF);
        when(queryFactory.select(RMJC.id, RMJC.name, RMJC.value)).thenReturn(query);
        when(query.fetchOne()).thenReturn(row);
        return query;
    }

    private static Tuple row(Integer id, String name, String value) {
        return Projections.tuple(RMJC.id, RMJC.name, RMJC.value).newInstance(id, name, value);
    }
}
