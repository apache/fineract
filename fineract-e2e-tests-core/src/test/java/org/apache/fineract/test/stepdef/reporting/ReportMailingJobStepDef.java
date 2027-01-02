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
package org.apache.fineract.test.stepdef.reporting;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.After;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.test.helper.Utils;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.stepdef.reporting.ReportMailingJobApi.CreateRequest;
import org.apache.fineract.test.stepdef.reporting.ReportMailingJobApi.ReportMailingJob;
import org.apache.fineract.test.stepdef.reporting.ReportMailingJobApi.RunHistoryEntry;

/**
 * Report mailing jobs are due by the clock of the tenant, not by the business date. The jobs here are due one hour
 * before or after the current time of day, so that a run of the scheduler between two steps does not change the result.
 */
@RequiredArgsConstructor
public class ReportMailingJobStepDef extends AbstractStepDef {

    private static final String DATE_TIME_FORMAT = "dd MMMM yyyy HH:mm";
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern(DATE_TIME_FORMAT, Locale.ENGLISH);
    private static final ZoneId TENANT_ZONE = ZoneId.of(Utils.TENANT_TIME_ZONE);
    /** A report of type Table: the job records an error for it and never gets as far as sending an email. */
    private static final String TABLE_REPORT = "Client Listing";
    private static final Integer CSV_FORMAT_ID = 3;

    private final FineractFeignClient fineractClient;

    private Long reportMailingJobId;
    private LocalDateTime startDateTime;

    @When("Admin creates a report mailing job that started one hour ago with recurrence {string}")
    public void createStartedRecurringJob(String recurrence) {
        createReportMailingJob(tenantDateTime().minusHours(1), recurrence);
    }

    @When("Admin creates a report mailing job that started {int} days and one hour ago with recurrence {string}")
    public void createOverdueRecurringJob(int days, String recurrence) {
        createReportMailingJob(tenantDateTime().minusDays(days).minusHours(1), recurrence);
    }

    @When("Admin creates a report mailing job that started one hour ago without recurrence")
    public void createStartedJobWithoutRecurrence() {
        createReportMailingJob(tenantDateTime().minusHours(1), null);
    }

    @When("Admin creates a report mailing job that starts in one hour with recurrence {string}")
    public void createFutureRecurringJob(String recurrence) {
        createReportMailingJob(tenantDateTime().plusHours(1), recurrence);
    }

    @Then("The report mailing job is active with {int} run(s) and its next run is at its start time")
    public void verifyNextRunIsAtStartTime(int numberOfRuns) {
        verifyActiveJob(numberOfRuns, startDateTime);
    }

    @Then("The report mailing job is active with {int} run(s) and its next run is {int} day(s) after its start time")
    public void verifyNextRunIsDaysAfterStartTime(int numberOfRuns, int days) {
        verifyActiveJob(numberOfRuns, startDateTime.plusDays(days));
    }

    @Then("The report mailing job is active with {int} run(s) and has no next run")
    public void verifyRecurrenceHasEnded(int numberOfRuns) {
        ReportMailingJob job = retrieveReportMailingJob();
        assertThat(job.isActive()).as("active").isTrue();
        assertThat(job.numberOfRuns()).as("number of runs").isEqualTo(numberOfRuns);
        assertThat(job.nextRunDateTime()).as("next run").isNull();
    }

    @Then("The report mailing job is not active with {int} run(s) and has no next run")
    public void verifyJobHasEnded(int numberOfRuns) {
        ReportMailingJob job = retrieveReportMailingJob();
        assertThat(job.isActive()).as("active").isFalse();
        assertThat(job.numberOfRuns()).as("number of runs").isEqualTo(numberOfRuns);
        assertThat(job.nextRunDateTime()).as("next run").isNull();
    }

    @Then("The report mailing job has no run history")
    public void verifyNoRunHistory() {
        assertThat(retrieveRunHistory()).isEmpty();
    }

    @Then("The report mailing job has one run history entry with status {string}")
    public void verifyOneRunHistoryEntry(String status) {
        List<RunHistoryEntry> history = retrieveRunHistory();
        assertThat(history).hasSize(1);
        assertThat(history.getFirst().reportMailingJobId()).isEqualTo(reportMailingJobId);
        assertThat(history.getFirst().status()).isEqualTo(status);
    }

    @After("@ReportMailingJobFeature")
    public void deleteCreatedReportMailingJob() {
        if (reportMailingJobId != null) {
            ok(() -> fineractClient.reportMailingJobs().deleteReportMailingJob(reportMailingJobId));
        }
    }

    private void createReportMailingJob(LocalDateTime start, String recurrence) {
        startDateTime = start;
        CreateRequest request = new CreateRequest(Utils.randomStringGenerator("Report mailing job ", 10), FORMATTER.format(start),
                recurrence, tableReportId(), "{\"R_officeId\":\"1\"}", "report-mailing-job@example.com", "Client listing",
                "The client listing is attached", CSV_FORMAT_ID, true, DATE_TIME_FORMAT, "en");
        reportMailingJobId = ok(() -> reportMailingJobApi().createReportMailingJob(request)).getResourceId();
        assertThat(reportMailingJobId).isNotNull();
    }

    private void verifyActiveJob(int numberOfRuns, LocalDateTime nextRun) {
        ReportMailingJob job = retrieveReportMailingJob();
        assertThat(job.isActive()).as("active").isTrue();
        assertThat(job.numberOfRuns()).as("number of runs").isEqualTo(numberOfRuns);
        assertThat(job.nextRunDateTime()).as("next run").isEqualTo(nextRun.atZone(TENANT_ZONE).toInstant().toEpochMilli());
    }

    private ReportMailingJob retrieveReportMailingJob() {
        return ok(() -> reportMailingJobApi().retrieveReportMailingJob(reportMailingJobId));
    }

    private List<RunHistoryEntry> retrieveRunHistory() {
        return ok(() -> reportMailingJobApi().retrieveRunHistory(reportMailingJobId)).pageItems();
    }

    private Long tableReportId() {
        return ok(() -> fineractClient.reports().retrieveAllReports()).stream()
                .filter(report -> TABLE_REPORT.equals(report.getReportName())).findFirst().orElseThrow().getId();
    }

    private ReportMailingJobApi reportMailingJobApi() {
        return fineractClient.create(ReportMailingJobApi.class);
    }

    private static LocalDateTime tenantDateTime() {
        return LocalDateTime.now(TENANT_ZONE).truncatedTo(ChronoUnit.MINUTES);
    }
}
