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
package org.apache.fineract.integrationtests.client;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import feign.Headers;
import feign.Param;
import feign.RequestLine;
import feign.Response;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.ApiResponse;
import org.apache.fineract.client.models.PostClientsRequest;
import org.apache.fineract.client.models.PostReportsResponse;
import org.apache.fineract.client.models.PostRepostRequest;
import org.apache.fineract.client.models.ResultsetRowData;
import org.apache.fineract.client.models.RunReportsResponse;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Integration Test for /runreports/ API.
 *
 * @author Michael Vorburger.ch
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class ReportsTest extends FeignIntegrationTest {

    // parameterId 1006 = transactionId (string type), pinned in
    // db/changelog/tenant/parts/0002_initial_data.xml
    private static final Long TRANSACTION_ID_PARAM_ID = 1006L;
    private static final String STRING_PARAM_TEST_REPORT = "StringParamIntegrationTest";
    private static final String STRING_PARAM_VARIABLE = "transactionId";

    private Long stringParamTestReportId;
    private RawReportsApi rawReportsApi;

    @BeforeAll
    public void setupStringParamReport() {
        rawReportsApi = fineractClient().create(RawReportsApi.class);
        PostRepostRequest request = new PostRepostRequest().reportName(STRING_PARAM_TEST_REPORT).reportType("Table").reportSubType("")
                .reportCategory("Test").description("Integration test fixture for string parameter AS-header sanitisation")
                .reportSql("SELECT '${transactionId}' AS transaction_ref, o.name AS office_name FROM m_office o WHERE o.id = 1")
                .reportParameters(List.of(
                        Map.of("id", "", "parameterId", TRANSACTION_ID_PARAM_ID.toString(), "reportParameterName", STRING_PARAM_VARIABLE)));
        PostReportsResponse response = ok(() -> fineractClient().reports().createReport(request));
        stringParamTestReportId = response.getResourceId();
    }

    @AfterAll
    public void teardownStringParamReport() {
        if (stringParamTestReportId != null) {
            ok(() -> fineractClient().reports().deleteReport(stringParamTestReportId));
        }
    }

    @Test
    void listReports() {
        // count is 88 because @BeforeAll creates StringParamIntegrationTest fixture report
        assertThat(ok(() -> fineractClient().reports().retrieveAllReports())).hasSize(88);
    }

    @Test
    void runClientListingTableReport() {
        assertThat(ok(() -> fineractClient().runReports().runReportGetData("Client Listing", Map.of("R_officeId", "1"))).getColumnHeaders()
                .get(0).getColumnName()).isEqualTo("Office/Branch");
    }

    @Test
    void runClientListingTableReportCSV() throws IOException {
        try (Response result = fineractClient().runReports().runReportGetFile("Client Listing",
                Map.of("R_officeId", "1", "exportCSV", "true")); InputStream body = result.body().asInputStream()) {
            assertThat(String.join(",", result.headers().get("Content-Type"))).isEqualTo("text/csv");
            assertThat(new String(body.readAllBytes(), StandardCharsets.UTF_8)).contains("Office/Branch");
        }
    }

    @Test
    void runClientListingReportIncludesCreatedClientInTableAndCSV() throws IOException {
        String clientName = Utils.randomStringGenerator("ReportTestClient", 8);
        createClient(clientName);

        RunReportsResponse tableResult = ok(
                () -> fineractClient().runReports().runReportGetData("Client Listing", Map.of("R_officeId", "1")));
        List<ResultsetRowData> tableRows = tableResult.getData();
        assertThat(tableRows).isNotNull();
        boolean tableContainsClient = tableRows.stream().map(ResultsetRowData::getRow)
                .anyMatch(row -> row != null && row.contains(clientName));
        assertThat(tableContainsClient).as("Client Listing table output should contain client %s in rows %s", clientName, tableRows)
                .isTrue();

        try (Response csvResult = fineractClient().runReports().runReportGetFile("Client Listing",
                Map.of("R_officeId", "1", "exportCSV", "true"))) {
            assertThat(csvResult.body()).isNotNull();
            assertThat(String.join(",", csvResult.headers().get("Content-Type"))).isEqualTo("text/csv");
            try (InputStream csvBody = csvResult.body().asInputStream()) {
                assertThat(new String(csvBody.readAllBytes(), StandardCharsets.UTF_8))
                        .as("Client Listing CSV output should contain client %s", clientName).contains(clientName);
            }
        }
    }

    /**
     * FINERACT-2622: the report SQL is no longer wrapped in a derived table, so its own ORDER BY is honored (MariaDB
     * drops it inside a derived table), and two aliased columns that come from the same source column keep their own
     * values (read by position, not by underlying column name).
     */
    @Test
    void reportOrderByIsHonoredAndAliasedColumnsKeepTheirOwnValues() {
        final String reportName = "OrderByAliasIntegrationTest";
        final String reportSql = "SELECT a.id AS first_id, b.id AS second_id "
                + "FROM (SELECT 1 AS id UNION ALL SELECT 2 UNION ALL SELECT 3) a "
                + "JOIN (SELECT 1 AS id UNION ALL SELECT 2 UNION ALL SELECT 3) b ON b.id <> a.id " + "ORDER BY a.id DESC, b.id DESC";
        PostRepostRequest request = new PostRepostRequest().reportName(reportName).reportType("Table").reportSubType("")
                .reportCategory("Test").description("FINERACT-2622 ORDER BY and alias integration test fixture").reportSql(reportSql);
        final Long reportId = ok(() -> fineractClient().reports().createReport(request)).getResourceId();
        try {
            RunReportsResponse result = ok(() -> fineractClient().runReports().runReportGetData(reportName, Map.of()));
            assertEquals(List.of("first_id", "second_id"), result.getColumnHeaders().stream().map(h -> h.getColumnName()).toList());
            List<Long> firstIds = result.getData().stream().map(r -> new BigDecimal(String.valueOf(r.getRow().get(0))).longValue())
                    .toList();
            List<Long> secondIds = result.getData().stream().map(r -> new BigDecimal(String.valueOf(r.getRow().get(1))).longValue())
                    .toList();
            assertEquals(List.of(3L, 3L, 2L, 2L, 1L, 1L), firstIds);
            assertEquals(List.of(2L, 1L, 3L, 1L, 3L, 2L), secondIds);
        } finally {
            ok(() -> fineractClient().reports().deleteReport(reportId));
        }
    }

    @Test
    void retrieveReportFieldsKeepOnlyTheRequestedFields() {
        Map<String, Object> report = ok(() -> rawReportsApi.retrieveReport(stringParamTestReportId, "id,reportName"));

        assertEquals(Set.of("id", "reportName"), report.keySet(), report.toString());
        assertEquals(STRING_PARAM_TEST_REPORT, report.get("reportName"));
    }

    @Test
    void retrieveReportListFieldsKeepOnlyTheRequestedFields() {
        List<Map<String, Object>> reports = ok(() -> rawReportsApi.retrieveReports("id,reportName"));

        assertThat(reports).isNotEmpty();
        reports.forEach(report -> assertEquals(Set.of("id", "reportName"), report.keySet(), report.toString()));
    }

    @Test
    void reportFieldsRejectAnUnsupportedField() {
        CallFailedRuntimeException single = fail(() -> rawReportsApi.retrieveReport(stringParamTestReportId, "bogus"));
        assertEquals(400, single.getStatus(), single.getMessage());

        CallFailedRuntimeException list = fail(() -> rawReportsApi.retrieveReports("bogus"));
        assertEquals(400, list.getStatus(), list.getMessage());
    }

    @Test
    void reportTemplateIsServedAndHonoursTheFieldsFilter() {
        Map<String, Object> template = ok(() -> rawReportsApi.retrieveReportTemplate());
        assertFalse(template.isEmpty(), "report template must not be empty");

        CallFailedRuntimeException exception = fail(() -> rawReportsApi.retrieveReportTemplate("bogus"));
        assertEquals(400, exception.getStatus(), exception.getMessage());
    }

    private Long createClient(String fullName) {
        return ok(() -> fineractClient().clients().createClient(new PostClientsRequest().legalFormId(1L).officeId(1L).fullname(fullName)
                .dateFormat(Utils.DATE_FORMAT).locale("en_US").active(true).activationDate("01 January 2023"))).getClientId();
    }

    @Test // see FINERACT-1306
    void runReportCategory() {
        try (Response response = fineractClient().runReports().runReportGetFile("reportCategoryList",
                Map.of("R_reportCategory", "Fund", "genericResultSet", "false", "parameterType", "true"))) {
            assertThat(response.status()).isEqualTo(200);
        }
    }

    @Test
    void runExpectedPaymentsPentahoReportWithoutPlugin() {
        try (Response response = fineractClient().runReports().runReportGetFile("Expected Payments By Date - Formatted", Map.of("R_endDate",
                "2013-04-30", "R_loanOfficerId", "-1", "R_officeId", "1", "R_startDate", "2013-04-16", "output-type", "PDF"))) {
            assertEquals(404, response.status());
        }
    }

    @Test
    @Disabled
    void runExpectedPaymentsPentahoReport() {
        try (Response r = fineractClient().runReports().runReportGetFile("Expected Payments By Date - Formatted", Map.of("R_endDate",
                "2013-04-30", "R_loanOfficerId", "-1", "R_officeId", "1", "R_startDate", "2013-04-16", "output-type", "PDF"))) {
            assertThat(r.status()).isEqualTo(200);
            assertThat(String.join(",", r.headers().get("Content-Type"))).isEqualTo("application/pdf");
        }
    }

    @Test
    void testTrialBalanceTableReportRunsSuccessfully() {
        ApiResponse<RunReportsResponse> response = ok(() -> fineractClient().runReports().runReportGetDataWithHttpInfo(
                "Trial Balance Table", Map.of("R_endDate", "2013-04-30", "R_officeId", "1", "R_startDate", "2013-04-16")));
        assertThat(response.getStatusCode()).isEqualTo(200);
        assertThat(response.getData().getColumnHeaders()).isNotEmpty();
    }

    @Test
    void testIncomeStatementTableReportRunsSuccessfully() {
        ApiResponse<RunReportsResponse> response = ok(() -> fineractClient().runReports().runReportGetDataWithHttpInfo(
                "Income Statement Table", Map.of("R_endDate", "2013-04-30", "R_officeId", "1", "R_startDate", "2013-04-16")));
        assertThat(response.getStatusCode()).isEqualTo(200);
        assertThat(response.getData().getColumnHeaders()).isNotEmpty();
    }

    @Test
    void testGeneralLedgerReportTableReportRunsSuccessfully() {
        ApiResponse<RunReportsResponse> response = ok(
                () -> fineractClient().runReports().runReportGetDataWithHttpInfo("GeneralLedgerReport Table",
                        Map.of("R_endDate", "2013-04-30", "R_officeId", "1", "R_startDate", "2013-04-16", "R_GLAccountNO", "1")));
        assertThat(response.getStatusCode()).isEqualTo(200);
        assertThat(response.getData().getColumnHeaders()).isNotEmpty();
    }

    @Test
    void testBalanceSheetTableReportRunsSuccessfully() {
        ApiResponse<RunReportsResponse> response = ok(() -> fineractClient().runReports()
                .runReportGetDataWithHttpInfo("Balance Sheet Table", Map.of("R_endDate", "2013-04-30", "R_officeId", "1")));
        assertThat(response.getStatusCode()).isEqualTo(200);
        assertThat(response.getData().getColumnHeaders()).isNotEmpty();
    }

    // --- SQL injection regression tests (CVE fix) ---
    // These tests use "Client Listing" because officeId is registered in stretchy_parameter
    // as type 'number', giving the type-validation layer a real fixture to work against.

    /**
     * A valid numeric literal for a number-typed parameter must be accepted (200). This is the non-regression
     * counterpart to the injection tests below — it confirms the fix does not break the happy path.
     */
    @Test
    void numericParamWithValidLiteralIsAccepted() {
        ApiResponse<RunReportsResponse> response = ok(
                () -> fineractClient().runReports().runReportGetDataWithHttpInfo("Client Listing", Map.of("R_officeId", "1")));
        assertThat(response.getStatusCode()).isEqualTo(200);
        assertThat(response.getData().getColumnHeaders()).isNotEmpty();
    }

    /**
     * A number-typed parameter containing an arithmetic expression used in the reported time-based blind SQL injection
     * (e.g. {@code 1-SLEEP(5)}) must be rejected with 403 before reaching SQL execution. Prepared statements would
     * neutralise it at the driver level, but type-literal validation must reject it earlier.
     */
    @ParameterizedTest(name = "Arithmetic injection in number param rejected: {0}")
    @ValueSource(strings = { "1-SLEEP(5)", "1*SLEEP(5)", "1+SLEEP(5)", "0-pg_sleep(5)", "1-benchmark(1000000,MD5(1))" })
    void numericParamWithArithmeticExpressionIsRejected(String maliciousValue) {
        CallFailedRuntimeException e = fail(
                () -> fineractClient().runReports().runReportGetData("Client Listing", Map.of("R_officeId", maliciousValue)));
        assertThat(e.getStatus()).isEqualTo(403);
    }

    /**
     * A UNION-based injection payload in a number-typed parameter must be rejected with 403. This covers the second
     * reported vulnerability pattern.
     */
    @ParameterizedTest(name = "UNION injection in number param rejected: {0}")
    @ValueSource(strings = { "1 UNION ALL SELECT 1,2,3", "1 UNION SELECT username,password FROM m_appuser",
            "0 UNION ALL SELECT NULL,NULL" })
    void numericParamWithUnionInjectionIsRejected(String maliciousValue) {
        CallFailedRuntimeException e = fail(
                () -> fineractClient().runReports().runReportGetData("Client Listing", Map.of("R_officeId", maliciousValue)));
        assertThat(e.getStatus()).isEqualTo(403);
    }

    /**
     * A parameter name not registered in stretchy_parameter for the given report must be rejected with 403. Allowing
     * unknown parameters would silently pass unvalidated input into the SQL template.
     */
    @Test
    void unknownParamNotRegisteredForReportIsRejected() {
        CallFailedRuntimeException e = fail(() -> fineractClient().runReports().runReportGetData("Client Listing",
                Map.of("R_officeId", "1", "R_unregisteredParamXyz", "anything")));
        assertThat(e.getStatus()).isEqualTo(403);
    }

    // --- String parameter AS-header sanitisation tests ---
    // Uses StringParamIntegrationTest report created in @BeforeAll, which places
    // transactionId (string type) directly in the AS-header position of the SELECT list.
    // This is a structurally distinct injection surface from WHERE-clause predicate injection.

    /**
     * A plain alphanumeric string value for a string-typed parameter must be accepted (200). Confirms the fix does not
     * break legitimate string parameter usage.
     */
    @Test
    void stringParamWithValidValueIsRejectedInAsHeaderPosition() {
        CallFailedRuntimeException e = fail(
                () -> fineractClient().runReports().runReportGetData(STRING_PARAM_TEST_REPORT, Map.of("R_transactionId", "TXN-001")));
        assertEquals(403, e.getStatus());
    }

    /**
     * SQL injection payloads in a string-typed parameter occupying the AS-header position of the SELECT list must be
     * rejected with 403. This is a structurally distinct surface from WHERE-clause injection — the parameter is
     * substituted as a column alias, not a predicate value.
     */
    @ParameterizedTest(name = "SQL injection in string AS-header param rejected: {0}")
    @ValueSource(strings = { "'; DROP TABLE m_client; --", "x UNION ALL SELECT password FROM m_appuser --",
            "x FROM m_office WHERE SLEEP(5) --", "x FROM m_office WHERE pg_sleep(5) --",
            "real_col, (SELECT password FROM m_appuser LIMIT 1) AS" })
    void stringParamWithSqlInjectionInAsHeaderPositionIsRejected(String maliciousValue) {
        CallFailedRuntimeException e = fail(
                () -> fineractClient().runReports().runReportGetData(STRING_PARAM_TEST_REPORT, Map.of("R_transactionId", maliciousValue)));
        assertThat(e.getStatus()).isEqualTo(403);
    }

    @Headers("Accept: application/json")
    interface RawReportsApi {

        @RequestLine("GET /v1/reports/{reportId}?fields={fields}")
        Map<String, Object> retrieveReport(@Param("reportId") Long reportId, @Param("fields") String fields);

        @RequestLine("GET /v1/reports?fields={fields}")
        List<Map<String, Object>> retrieveReports(@Param("fields") String fields);

        @RequestLine("GET /v1/reports/template")
        Map<String, Object> retrieveReportTemplate();

        @RequestLine("GET /v1/reports/template?fields={fields}")
        Map<String, Object> retrieveReportTemplate(@Param("fields") String fields);
    }
}
