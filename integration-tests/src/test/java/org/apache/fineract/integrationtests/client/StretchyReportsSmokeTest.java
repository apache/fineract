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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.apache.fineract.client.models.ApiResponse;
import org.apache.fineract.client.models.GetReportsResponse;
import org.apache.fineract.client.models.ResultsetColumnHeaderData;
import org.apache.fineract.client.models.ResultsetRowData;
import org.apache.fineract.client.models.RunReportsResponse;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignClientHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignLoanHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Runs the stored SQL of every enabled table report. The integration tests run against PostgreSQL, MySQL and MariaDB,
 * and each database has its own copy of the report SQL, so this catches a report that only breaks on one of them.
 */
public class StretchyReportsSmokeTest extends FeignIntegrationTest {

    @BeforeAll
    public void setup() {
        FeignClientHelper clientHelper = new FeignClientHelper(fineractClient());
        FeignLoanHelper loanHelper = new FeignLoanHelper(fineractClient());
        Long clientId = clientHelper.createClient();
        Long loanProductId = loanHelper.createSimpleLoanProduct().getResourceId();
        String todayDate = Utils.dateFormatter.format(Utils.getLocalDateOfTenant());
        Long loanId = loanHelper.applyAndApproveLoan(clientId, loanProductId, todayDate, 1000.0, 1).getLoanId();
        loanHelper.disburseLoan(todayDate, loanId, "1000.0");
        Long pastLoanId = loanHelper.applyAndApproveLoan(clientId, loanProductId, "01 January 2020", 1000.0, 1).getLoanId();
        loanHelper.disburseLoan("01 January 2020", pastLoanId, "1000.0");
    }

    /** Seeded rows that have no SQL of their own (report_sql is the text "(NULL)"). */
    private static final Set<String> NOT_RUNNABLE = Set.of("ReportCategoryList", "FullReportList");

    /** A value for each report parameter, keyed by stretchy_parameter.parameter_name. */
    private static final Map<String, Map.Entry<String, String>> PARAMETER_VALUES = Map.ofEntries(
            Map.entry("OfficeIdSelectOne", Map.entry("R_officeId", "1")),
            Map.entry("loanOfficerIdSelectAll", Map.entry("R_loanOfficerId", "-1")),
            Map.entry("currencyIdSelectAll", Map.entry("R_currencyId", "-1")), Map.entry("fundIdSelectAll", Map.entry("R_fundId", "-1")),
            Map.entry("loanProductIdSelectAll", Map.entry("R_loanProductId", "-1")),
            Map.entry("loanPurposeIdSelectAll", Map.entry("R_loanPurposeId", "-1")),
            Map.entry("parTypeSelect", Map.entry("R_parType", "1")), Map.entry("startDateSelect", Map.entry("R_startDate", "2013-01-01")),
            Map.entry("endDateSelect", Map.entry("R_endDate", "2030-12-31")),
            Map.entry("obligDateTypeSelect", Map.entry("R_obligDateType", "1")),
            Map.entry("SavingsAccountSubStatus", Map.entry("R_subStatus", "100")),
            Map.entry("SelectGLAccountNO", Map.entry("R_GLAccountNO", "1")));

    private static final String PAR_COLUMN = "Portfolio at Risk %";

    /** The report list is large and does not change during the test, so it is read once. */
    private List<GetReportsResponse> reports;

    private List<GetReportsResponse> reports() {
        if (reports == null) {
            reports = ok(() -> fineractClient().reports().retrieveAllReports());
        }
        return reports;
    }

    Stream<String> tableReports() {
        return reports().stream().filter(report -> Boolean.TRUE.equals(report.getUseReport()) && "Table".equals(report.getReportType()))
                .map(GetReportsResponse::getReportName).filter(name -> !NOT_RUNNABLE.contains(name)).sorted();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("tableReports")
    void tableReportRuns(String reportName) {
        ApiResponse<RunReportsResponse> response = runReport(reportName, parametersOf(reportName));

        assertThat(response.getStatusCode()).isEqualTo(200);
        assertThat(response.getData().getColumnHeaders()).as("column headers of %s", reportName).isNotEmpty();
    }

    /**
     * The percentage is built with CAST(... AS CHAR), which on PostgreSQL meant CHAR(1) and kept only the first digit.
     */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = { "Portfolio at Risk", "Portfolio at Risk by Branch", "Active Loans - Summary",
            "Active Loans in last installment Summary", "Active Loans Passed Final Maturity Summary" })
    void portfolioAtRiskPercentageKeepsTwoDecimals(String reportName) {
        for (String parType : List.of("1", "2", "3", "4")) {
            Map<String, String> parameters = new HashMap<>(parametersOf(reportName));
            parameters.put("R_parType", parType);
            RunReportsResponse result = runReport(reportName, parameters).getData();
            assertThat(result.getData()).as("%s with R_parType=%s returned data", reportName, parType).isNotEmpty();

            int column = columnIndex(result, PAR_COLUMN);
            assertThat(column).as("%s has a %s column", reportName, PAR_COLUMN).isNotNegative();
            for (ResultsetRowData row : result.getData()) {
                Object value = row.getRow().get(column);
                if (value != null) {
                    assertThat(value.toString()).as("%s with R_parType=%s", reportName, parType).matches("-?\\d+\\.\\d{2}");
                }
            }
        }
    }

    @Test
    void happyBirthdayReportRuns() {
        ApiResponse<RunReportsResponse> response = runReport("Happy Birthday", Map.of("R_officeId", "1", "R_loanOfficerId", "-1"));

        assertThat(response.getStatusCode()).isEqualTo(200);
        // SMS campaigns read the recipient from the "mobileNo" column
        assertThat(columnIndex(response.getData(), "mobileNo")).isNotNegative();
    }

    /** PostgreSQL counted every active loan as in arrears; the loan disbursed today in setup() can't be in arrears. */
    @Test
    void activeLoansSummaryCountsOnlyLoansInArrears() {
        RunReportsResponse result = runReport("Active Loans - Summary", parametersOf("Active Loans - Summary")).getData();
        int active = columnIndex(result, "No. Active Loans");
        int inArrears = columnIndex(result, "No. of Loans in Arrears");
        assertThat(active).as("column No. Active Loans").isNotNegative();
        assertThat(inArrears).as("column No. of Loans in Arrears").isNotNegative();
        long activeCount = 0;
        long inArrearsCount = 0;
        for (ResultsetRowData row : result.getData()) {
            activeCount += new BigDecimal(String.valueOf(row.getRow().get(active))).longValueExact();
            inArrearsCount += new BigDecimal(String.valueOf(Objects.requireNonNullElse(row.getRow().get(inArrears), 0))).longValueExact();
        }
        assertThat(inArrearsCount).as("loans in arrears against active loans").isLessThan(activeCount);
    }

    @Test
    void generalLedgerReportHasAccountName() {
        RunReportsResponse result = runReport("GeneralLedgerReport Table", parametersOf("GeneralLedgerReport Table")).getData();
        assertThat(columnIndex(result, "account_name")).isNotNegative();
    }

    /** The PostgreSQL version had no Amount column. */
    @Test
    void txnRunningBalancesHasTheSameColumnsOnEveryDatabase() {
        RunReportsResponse result = runReport("TxnRunningBalances", parametersOf("TxnRunningBalances")).getData();
        List<String> columns = result.getColumnHeaders().stream().map(ResultsetColumnHeaderData::getColumnName).toList();
        Assertions.assertThat(columns).containsExactly("Transaction Date", "Transaction Type", "Office", "Loan Officer", "Loan Account No",
                "Loan Product", "Currency", "Client Account No", "Client", "Amount", "Principal", "Interest", "Outstanding Principal",
                "Interest Income", "Principal Write Off");
    }

    /** DATE_TRUNC('day', x) made these columns timestamps on PostgreSQL; they are dates on every database. */
    @Test
    void clientLoansListingReturnsDates() {
        RunReportsResponse result = runReport("Client Loans Listing", parametersOf("Client Loans Listing")).getData();
        int disbursed = columnIndex(result, "Disbursed");
        if (disbursed < 0) {
            disbursed = columnIndex(result, "disbursed");
        }
        assertThat(disbursed).as("column Disbursed").isNotNegative();
        assertThat(result.getData()).isNotEmpty();
        for (ResultsetRowData row : result.getData()) {
            Object value = row.getRow().get(disbursed);
            if (value != null) {
                assertThat(value.toString()).as("Disbursed is a date, not a timestamp").doesNotContain("T");
            }
        }
    }

    /**
     * Both databases count ISO weeks (MySQL WEEK(x) started weeks on Sunday) and return them in date order, so a window
     * that crosses New Year lists week 52 before week 1.
     */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = { "ClientTrendsByWeek", "LoanTrendsByWeek" })
    void weeklyTrendsUseIsoWeeksInDateOrder(String reportName) {
        RunReportsResponse result = runReport(reportName, Map.of("R_officeId", "1")).getData();
        int weeks = columnIndex(result, "Weeks");
        if (weeks < 0) {
            weeks = columnIndex(result, "weeks");
        }
        assertThat(weeks).as("column Weeks").isNotNegative();
        // ISO weeks of the report's 12-week window in date order, with two days of slack each side because the report
        // uses the database's CURRENT_DATE, which can be a day off the tenant's date.
        LocalDate today = Utils.getLocalDateOfTenant();
        List<Integer> weeksInDateOrder = new ArrayList<>();
        for (LocalDate day = today.minusWeeks(12).minusDays(2); !day.isAfter(today.plusDays(2)); day = day.plusDays(1)) {
            int week = day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
            if (!weeksInDateOrder.contains(week)) {
                weeksInDateOrder.add(week);
            }
        }
        int previous = -1;
        for (ResultsetRowData row : result.getData()) {
            int week = new BigDecimal(String.valueOf(row.getRow().get(weeks))).intValueExact();
            int position = weeksInDateOrder.indexOf(week);
            assertThat(position).as("week %d is in the last 12 weeks %s", week, weeksInDateOrder).isNotNegative();
            assertThat(position).as("week %d comes after the previous row's week in %s", week, weeksInDateOrder).isGreaterThan(previous);
            previous = position;
        }
    }

    private ApiResponse<RunReportsResponse> runReport(String reportName, Map<String, String> parameters) {
        return ok(() -> fineractClient().runReports().runReportGetDataWithHttpInfo(reportName, parameters));
    }

    private Map<String, String> parametersOf(String reportName) {
        GetReportsResponse report = reports().stream().filter(r -> reportName.equals(r.getReportName())).findFirst().orElseThrow();
        Map<String, String> parameters = new HashMap<>();
        List<Object> reportParameters = Objects.requireNonNullElse(report.getReportParameters(), List.of());
        for (Object reportParameter : reportParameters) {
            String parameterName = String.valueOf(((Map<?, ?>) reportParameter).get("parameterName"));
            Map.Entry<String, String> value = PARAMETER_VALUES.get(parameterName);
            assertThat(value).as("value for parameter %s of report %s, add it to PARAMETER_VALUES", parameterName, reportName).isNotNull();
            parameters.put(value.getKey(), value.getValue());
        }
        return parameters;
    }

    private static int columnIndex(RunReportsResponse result, String columnName) {
        List<ResultsetColumnHeaderData> headers = result.getColumnHeaders();
        for (int i = 0; i < headers.size(); i++) {
            if (columnName.equals(headers.get(i).getColumnName())) {
                return i;
            }
        }
        return -1;
    }
}
