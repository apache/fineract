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
package org.apache.fineract.portfolio.loanaccount.rescheduleloan.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.data.LoanTermVariationsData;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.data.LoanRescheduleRequestData;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.data.LoanRescheduleRequestTimelineData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.stubbing.Answer;
import org.springframework.jdbc.core.JdbcTemplate;

/** Verifies SQL generation, parameter binding and result mapping through a real QueryDSL factory. */
@ExtendWith(MockitoExtension.class)
class LoanRescheduleRequestReadPlatformServiceImplTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private LoanRepositoryWrapper loanRepositoryWrapper;
    @Mock
    private CodeValueReadPlatformService codeValueReadPlatformService;
    @Mock
    private Connection connection;
    @Mock
    private PreparedStatement statement;

    private String executedSql;

    @BeforeEach
    void setUp() throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql = invocation.getArgument(0);
            return statement;
        });
    }

    @ParameterizedTest
    @MethodSource("templates")
    void retrievesAndMapsAllRequests(SQLTemplates templates) throws SQLException {
        LoanRescheduleRequestReadPlatformService service = service(templates,
                new Object[] { 7L, 100, Date.valueOf("2026-01-10"), 3, "Financial difficulty", 42L, "LN42", 9L, "Jane Doe" },
                new Object[] { 8L, 200, Date.valueOf("2026-02-10"), 4, "Seasonal income", 43L, "LN43", 10L, "John Doe" });

        List<LoanRescheduleRequestData> requests = service.retrieveAllRescheduleRequests(null, null);

        assertThat(requests).extracting(LoanRescheduleRequestData::getId).containsExactly(7L, 8L);
        LoanRescheduleRequestData request = requests.getFirst();
        assertThat(request.getLoanId()).isEqualTo(42L);
        assertThat(request.getLoanAccountNumber()).isEqualTo("LN42");
        assertThat(request.getClientId()).isEqualTo(9L);
        assertThat(request.getClientName()).isEqualTo("Jane Doe");
        assertThat(request.getRescheduleFromDate()).isEqualTo(LocalDate.of(2026, 1, 10));
        assertThat(request.getStatusEnum().id()).isEqualTo(100L);
        assertThat(request.getStatusEnum().value()).isEqualTo("Submitted and pending approval");
        assertThat(request.getRescheduleReasonCodeValue().getId()).isEqualTo(3L);
        assertThat(request.getRescheduleReasonCodeValue().getName()).isEqualTo("Financial difficulty");
        assertThat(requests.get(1).getStatusEnum().id()).isEqualTo(200L);
        assertThat(requests.get(1).getRescheduleReasonCodeValue().getId()).isEqualTo(4L);
        assertThat(executedSql).contains("left join m_loan ", "left join m_client ", "left join m_code_value ").doesNotContain("where");
        verifyNoInteractions(jdbcTemplate, loanRepositoryWrapper, codeValueReadPlatformService);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "all", "ALL" })
    void omitsStatusFilterWhenAllStatusesAreRequested(String command) throws SQLException {
        LoanRescheduleRequestReadPlatformService service = service(PostgreSQLTemplates.builder().build());

        assertThat(service.retrieveAllRescheduleRequests(command, null)).isEmpty();

        assertThat(executedSql).doesNotContain("where");
    }

    @ParameterizedTest
    @MethodSource("statusFilters")
    void bindsExistingStatusFilter(SQLTemplates templates, String command, int status) throws SQLException {
        LoanRescheduleRequestReadPlatformService service = service(templates);

        assertThat(service.retrieveAllRescheduleRequests(command, null)).isEmpty();

        assertThat(executedSql).contains("where m_loan_reschedule_request.status_enum = ?");
        verify(statement).setInt(1, status);
    }

    @ParameterizedTest
    @MethodSource("templates")
    void combinesStatusAndLoanFilters(SQLTemplates templates) throws SQLException {
        LoanRescheduleRequestReadPlatformService service = service(templates);

        service.retrieveAllRescheduleRequests("pending", 42L);

        assertThat(executedSql).contains("where m_loan_reschedule_request.status_enum = ? and m_loan.id = ?");
        verify(statement).setInt(1, 100);
        verify(statement).setLong(2, 42L);
    }

    @ParameterizedTest
    @MethodSource("templates")
    void filtersByLoanWithoutAddingAStatusFilter(SQLTemplates templates) throws SQLException {
        LoanRescheduleRequestReadPlatformService service = service(templates);

        service.retrieveAllRescheduleRequests("all", 42L);

        assertThat(executedSql).contains("where m_loan.id = ?").doesNotContain("status_enum = ?");
        verify(statement).setLong(1, 42L);
    }

    @ParameterizedTest
    @MethodSource("templates")
    void preservesMissingClientAndReasonValues(SQLTemplates templates) throws SQLException {
        LoanRescheduleRequestReadPlatformService service = service(templates,
                new Object[] { 7L, 100, Date.valueOf("2026-01-10"), null, null, 42L, "LN42", null, null });

        LoanRescheduleRequestData request = service.retrieveAllRescheduleRequests(null, null).getFirst();

        assertThat(request.getLoanId()).isEqualTo(42L);
        assertThat(request.getClientId()).isZero();
        assertThat(request.getClientName()).isNull();
        assertThat(request.getRescheduleReasonCodeValue().getId()).isNull();
        assertThat(request.getRescheduleReasonCodeValue().getName()).isNull();
    }

    @ParameterizedTest
    @MethodSource("templates")
    void readsRequestsOfLoanAndGroupsTermVariations(SQLTemplates templates) throws SQLException {
        LoanRescheduleRequestReadPlatformService service = service(templates,
                requestRow(7L, 31L, 4, null, Date.valueOf("2026-03-15"), true), requestRow(7L, 32L, 2, new BigDecimal("12.5"), null, false),
                requestRow(8L, 40L, 9, new BigDecimal("2"), null, false));

        List<LoanRescheduleRequestData> requests = service.readLoanRescheduleRequests(42L);

        assertThat(requests).extracting(LoanRescheduleRequestData::getId).containsExactly(7L, 8L);
        LoanRescheduleRequestData request = requests.getFirst();
        assertThat(request.getLoanId()).isEqualTo(42L);
        assertThat(request.getClientId()).isEqualTo(9L);
        assertThat(request.getClientName()).isEqualTo("Jane Doe");
        assertThat(request.getLoanAccountNumber()).isEqualTo("LN42");
        assertThat(request.getStatusEnum().id()).isEqualTo(200L);
        assertThat(request.getRescheduleFromInstallment()).isEqualTo(2);
        assertThat(request.getRescheduleFromDate()).isEqualTo(LocalDate.of(2026, 3, 1));
        assertThat(request.getRecalculateInterest()).isTrue();
        assertThat(request.getRescheduleReasonCodeValue().getId()).isEqualTo(3L);
        assertThat(request.getRescheduleReasonCodeValue().getName()).isEqualTo("Financial difficulty");
        assertThat(request.getRescheduleReasonComment()).isEqualTo("Lost job");

        LoanRescheduleRequestTimelineData timeline = request.getTimeline();
        assertThat(timeline.getSubmittedOnDate()).isEqualTo(LocalDate.of(2026, 2, 20));
        assertThat(timeline.getSubmittedByUsername()).isEqualTo("maker");
        assertThat(timeline.getApprovedOnDate()).isEqualTo(LocalDate.of(2026, 2, 21));
        assertThat(timeline.getApprovedByUsername()).isEqualTo("checker");
        assertThat(timeline.getRejectedOnDate()).isNull();
        assertThat(timeline.getRejectedByUsername()).isNull();

        List<LoanTermVariationsData> variations = List.copyOf(request.getLoanTermVariationsData());
        assertThat(variations).extracting(LoanTermVariationsData::getId).containsExactly(31L, 32L);
        assertThat(variations.get(0).getTermType().getId()).isEqualTo(4L);
        assertThat(variations.get(0).getDateValue()).isEqualTo(LocalDate.of(2026, 3, 15));
        assertThat(variations.get(0).getTermVariationApplicableFrom()).isEqualTo(LocalDate.of(2026, 3, 1));
        assertThat(variations.get(0).isSpecificToInstallment()).isTrue();
        assertThat(variations.get(1).getTermType().getId()).isEqualTo(2L);
        assertThat(variations.get(1).getDecimalValue()).isEqualByComparingTo("12.5");
        assertThat(requests.get(1).getLoanTermVariationsData()).extracting(LoanTermVariationsData::getId).containsExactly(40L);

        assertThat(executedSql).contains("left join m_appuser sbu", "left join m_appuser abu", "left join m_appuser rbu",
                "inner join m_loan_reschedule_request_term_variations_mapping ", "inner join m_loan_term_variations ",
                "m_loan_term_variations.parent_id is null", "where m_loan_reschedule_request.loan_id = ?",
                "order by m_loan_reschedule_request.id asc, m_loan_term_variations.id asc");
        verify(statement).setLong(1, 42L);
        verify(loanRepositoryWrapper).findOneWithNotFoundDetection(42L);
        verifyNoInteractions(jdbcTemplate);
    }

    @ParameterizedTest
    @MethodSource("templates")
    void readRequestsOfLoanKeepsJdbcDefaultsForNullColumns(SQLTemplates templates) throws SQLException {
        Object[] row = requestRow(7L, 31L, 4, null, null, null);
        row[4] = null; // client id
        row[3] = null; // client name
        row[8] = null; // recalculate interest
        row[9] = null; // reason id
        row[10] = null; // reason value
        row[16] = null; // approved on date
        row[17] = null; // approved by username
        LoanRescheduleRequestReadPlatformService service = service(templates, row);

        LoanRescheduleRequestData request = service.readLoanRescheduleRequests(42L).getFirst();

        assertThat(request.getClientId()).isZero();
        assertThat(request.getClientName()).isNull();
        assertThat(request.getRecalculateInterest()).isFalse();
        assertThat(request.getRescheduleReasonCodeValue().getId()).isNull();
        assertThat(request.getRescheduleReasonCodeValue().getName()).isNull();
        assertThat(request.getTimeline().getApprovedOnDate()).isNull();
        assertThat(request.getTimeline().getApprovedByUsername()).isNull();
        assertThat(request.getLoanTermVariationsData()).singleElement()
                .satisfies(variation -> assertThat(variation.isSpecificToInstallment()).isFalse());
    }

    @ParameterizedTest
    @MethodSource("templates")
    void readsOneRequestByIdWithAllItsTermVariations(SQLTemplates templates) throws SQLException {
        LoanRescheduleRequestReadPlatformService service = service(templates,
                requestRow(7L, 31L, 4, null, Date.valueOf("2026-03-15"), true),
                requestRow(7L, 32L, 2, new BigDecimal("12.5"), null, false));

        LoanRescheduleRequestData request = service.readLoanRescheduleRequest(7L);

        assertThat(request.getId()).isEqualTo(7L);
        assertThat(request.getLoanId()).isEqualTo(42L);
        assertThat(request.getTimeline().getApprovedByUsername()).isEqualTo("checker");
        assertThat(request.getLoanTermVariationsData()).extracting(LoanTermVariationsData::getId).containsExactly(31L, 32L);
        assertThat(executedSql).contains("where m_loan_reschedule_request.id = ?").doesNotContain("loan_id = ?");
        verify(statement).setLong(1, 7L);
        verifyNoInteractions(jdbcTemplate, loanRepositoryWrapper);
    }

    @ParameterizedTest
    @MethodSource("templates")
    void returnsNullWhenRequestDoesNotExist(SQLTemplates templates) throws SQLException {
        LoanRescheduleRequestReadPlatformService service = service(templates);

        LoanRescheduleRequestData request = service.readLoanRescheduleRequest(99L);

        assertThat(request).isNull();
        verify(statement).setLong(1, 99L);
    }

    /** One joined row, in the column order of the readRescheduleRequests select. */
    private static Object[] requestRow(Long requestId, Long termId, Integer termType, BigDecimal decimalValue, Date dateValue,
            Boolean specificToInstallment) {
        return new Object[] { requestId, 42L, 200, "Jane Doe", 9L, "LN42", 2, Date.valueOf("2026-03-01"), true, 3, "Financial difficulty",
                "Lost job", Date.valueOf("2026-02-20"), "maker", "Mary", "Maker", Date.valueOf("2026-02-21"), "checker", "Chuck", "Checker",
                null, null, null, null, termId, termType, Date.valueOf("2026-03-01"), decimalValue, dateValue, specificToInstallment };
    }

    private static Stream<SQLTemplates> templates() {
        // The application also uses MySQLTemplates for MariaDB.
        return Stream.of(PostgreSQLTemplates.builder().build(), MySQLTemplates.builder().build());
    }

    private static Stream<Arguments> statusFilters() {
        return templates().flatMap(templates -> Stream.of(Arguments.of(templates, "pending", 100), Arguments.of(templates, "APPROVE", 200),
                Arguments.of(templates, "reject", 300)));
    }

    private LoanRescheduleRequestReadPlatformService service(SQLTemplates templates, Object[]... rows) throws SQLException {
        when(statement.executeQuery()).thenReturn(resultSet(rows));
        return new LoanRescheduleRequestReadPlatformServiceImpl(jdbcTemplate, loanRepositoryWrapper, codeValueReadPlatformService,
                new SQLQueryFactory(new Configuration(templates), () -> connection));
    }

    private static ResultSet resultSet(Object[]... rows) {
        AtomicInteger current = new AtomicInteger(-1);
        AtomicInteger lastColumn = new AtomicInteger();
        Answer<Object> answer = invocation -> {
            String method = invocation.getMethod().getName();
            if ("next".equals(method)) {
                return current.incrementAndGet() < rows.length;
            }
            if ("wasNull".equals(method)) {
                return rows[current.get()][lastColumn.get() - 1] == null;
            }
            if (method.startsWith("get") && invocation.getArguments().length > 0 && invocation.getArgument(0) instanceof Integer column) {
                lastColumn.set(column);
                Object value = rows[current.get()][column - 1];
                return value == null ? Mockito.RETURNS_DEFAULTS.answer(invocation) : value;
            }
            return Mockito.RETURNS_DEFAULTS.answer(invocation);
        };
        return mock(ResultSet.class, answer);
    }
}
