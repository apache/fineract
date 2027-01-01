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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.apache.fineract.client.models.ApiResponse;
import org.apache.fineract.client.models.GetReportsResponse;
import org.apache.fineract.client.models.GuarantorsRequest;
import org.apache.fineract.client.models.PostClientsRequest;
import org.apache.fineract.client.models.ResultsetColumnHeaderData;
import org.apache.fineract.client.models.ResultsetRowData;
import org.apache.fineract.client.models.RunReportsResponse;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignClientHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignGroupHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignGuarantorHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignLoanHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignTransactionHelper;
import org.apache.fineract.integrationtests.common.Utils;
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
            Map.entry("SelectGLAccountNO", Map.entry("R_GLAccountNO", "1")), Map.entry("DefaultLoan", Map.entry("R_loanId", "-1")),
            Map.entry("DefaultClient", Map.entry("R_clientId", "-1")), Map.entry("DefaultGroup", Map.entry("R_groupId", "-1")),
            Map.entry("SelectLoanType", Map.entry("R_loanType", "-1")), Map.entry("DefaultSavings", Map.entry("R_savingsId", "-1")),
            Map.entry("DefaultSavingsTransactionId", Map.entry("R_savingsTransactionId", "-1")),
            Map.entry("cycleXSelect", Map.entry("R_cycleX", "0")), Map.entry("cycleYSelect", Map.entry("R_cycleY", "100")),
            Map.entry("fromXSelect", Map.entry("R_fromX", "0")), Map.entry("toYSelect", Map.entry("R_toY", "100")),
            Map.entry("overdueXSelect", Map.entry("R_overdueX", "0")), Map.entry("overdueYSelect", Map.entry("R_overdueY", "100")));

    private static final String PAR_COLUMN = "Portfolio at Risk %";

    private static final String LOAN_DATE = "01 January 2020";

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

    Stream<String> smsReports() {
        return reports().stream().filter(report -> "SMS".equals(report.getReportType())).map(GetReportsResponse::getReportName).sorted();
    }

    /**
     * SMS campaigns skip a client, without an error, when the report has no "mobileNo" column with exactly this name.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("smsReports")
    void smsReportHasMobileNoColumn(String reportName) {
        RunReportsResponse result = runReport(reportName, parametersOf(reportName)).getData();
        assertThat(columnIndex(result, "mobileNo")).as("mobileNo column of %s", reportName).isNotNegative();
    }

    /**
     * A campaign saves one message for each row of the report, so a loan with several installments, guarantors and
     * repayments, whose client is in several groups, must be a single row.
     */
    @Test
    void loanSmsReportsReturnOneRowPerLoan() {
        FeignLoanHelper loanHelper = new FeignLoanHelper(fineractClient());
        FeignGroupHelper groupHelper = new FeignGroupHelper(fineractClient());
        FeignGuarantorHelper guarantorHelper = new FeignGuarantorHelper(fineractClient());
        FeignTransactionHelper transactionHelper = new FeignTransactionHelper(fineractClient());

        Long clientId = new FeignClientHelper(fineractClient())
                .createClient(new PostClientsRequest().officeId(1L).legalFormId(1L).firstname("Asha").lastname("Test")
                        .externalId(Utils.randomStringGenerator("EXT_", 7)).mobileNo(String.valueOf(System.currentTimeMillis()))
                        .active(true).activationDate(LOAN_DATE).dateFormat("dd MMMM yyyy").locale("en"))
                .getClientId();
        groupHelper.associateClient(groupHelper.createActiveGroup(1L, LOAN_DATE).getGroupId(), clientId);
        groupHelper.associateClient(groupHelper.createActiveGroup(1L, LOAN_DATE).getGroupId(), clientId);

        Long productId = loanHelper.createSimpleLoanProduct().getResourceId();
        Long loanId = loanHelper.applyAndApproveLoan(clientId, productId, LOAN_DATE, 900.0, 3).getLoanId();
        loanHelper.disburseLoan(LOAN_DATE, loanId, "900.0");
        for (String lastName : List.of("Bose", "Chawla")) {
            guarantorHelper.createGuarantor(loanId, new GuarantorsRequest().guarantorTypeId(3).firstname("Guarantor").lastname(lastName)
                    .addressLine1("addressLine1").city("city").state("state").zip("123456").locale("en"));
        }

        BigDecimal outstanding = loanHelper.getLoanDetails(loanId).getSummary().getTotalOutstanding();
        for (String reportName : List.of("Active Loan Clients", "Loan in arrears", "Loan payments due", "Loan payments due (Overdue Loans)",
                "Loan outstanding after final instalment date")) {
            Map<String, Object> row = onlyRowOfClient(reportName, clientId);
            assertThat(row.get("numberOfGuarantors")).as("numberOfGuarantors of %s", reportName).hasToString("2");
            if (!"Active Loan Clients".equals(reportName)) {
                assertThat(new BigDecimal(row.get("totalDue").toString())).as("totalDue of %s", reportName)
                        .isEqualByComparingTo(outstanding);
            }
        }

        transactionHelper.makeLoanRepayment(loanId, "repayment", "01 June 2020", 100.0);
        transactionHelper.makeLoanRepayment(loanId, "repayment", "01 June 2020", 50.0);
        assertThat(new BigDecimal(onlyRowOfClient("Loan Repayment", clientId).get("repaymentAmount").toString()))
                .isEqualByComparingTo("50");

        transactionHelper.makeLoanRepayment(loanId, "repayment", "01 July 2020", outstanding.doubleValue() - 150.0);
        Map<String, Object> repaid = onlyRowOfClient("Loan fully repaid", clientId);
        assertThat(repaid.get("numberOfGuarantors")).hasToString("2");
        assertThat(repaid.get("dueDate")).as("due date of the last installment").hasToString("[2020, 4, 1]");
    }

    private Map<String, Object> onlyRowOfClient(String reportName, Long clientId) {
        Map<String, String> parameters = parametersOf(reportName);
        parameters.replaceAll((name, value) -> Set.of("R_toY", "R_cycleY", "R_overdueY").contains(name) ? "100000" : value);
        RunReportsResponse result = runReport(reportName, parameters).getData();
        int idColumn = columnIndex(result, "id");
        List<ResultsetRowData> rows = result.getData().stream()
                .filter(row -> String.valueOf(clientId).equals(String.valueOf(row.getRow().get(idColumn)))).toList();
        assertThat(rows).as("rows of client %s in %s", clientId, reportName).hasSize(1);

        Map<String, Object> values = new HashMap<>();
        for (int i = 0; i < result.getColumnHeaders().size(); i++) {
            values.put(result.getColumnHeaders().get(i).getColumnName(), rows.get(0).getRow().get(i));
        }
        return values;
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
