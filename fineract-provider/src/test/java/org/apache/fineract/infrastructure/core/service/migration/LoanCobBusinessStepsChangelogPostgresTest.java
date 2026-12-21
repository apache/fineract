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
package org.apache.fineract.infrastructure.core.service.migration;

import static org.assertj.core.api.Assertions.assertThat;

import com.zaxxer.hikari.HikariDataSource;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseProperties;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Runs the tenant changelog on PostgreSQL and checks the LOAN_CLOSE_OF_BUSINESS business steps that it configures.
 */
@Testcontainers(disabledWithoutDocker = true)
class LoanCobBusinessStepsChangelogPostgresTest {

    private static final String CHANGELOG = "classpath:/db/changelog/db.changelog-master.xml";
    private static final String SCHEDULER_GROUPS_CHANGELOG = "%/0303_set_job_scheduler_groups.xml";
    private static final String ADD_STEPS_CHANGELOG = "%/0302_add_missing_loan_cob_business_steps.xml";

    // The order that the E2E tests configure (WorkFlowJobHelper)
    private static final List<String> LOAN_COB_STEPS = List.of("APPLY_CHARGE_TO_OVERDUE_LOANS", "LOAN_DELINQUENCY_CLASSIFICATION",
            "CHECK_LOAN_REPAYMENT_DUE", "CHECK_LOAN_REPAYMENT_OVERDUE", "CHECK_DUE_INSTALLMENTS", "UPDATE_LOAN_ARREARS_AGING",
            "ADD_PERIODIC_ACCRUAL_ENTRIES", "ACCRUAL_ACTIVITY_POSTING", "CAPITALIZED_INCOME_AMORTIZATION", "BUY_DOWN_FEE_AMORTIZATION",
            "DEFERRED_CHARGE_AMORTIZATION", "LOAN_INTEREST_RECALCULATION", "EXTERNAL_ASSET_OWNER_TRANSFER");

    // The steps that 0302_add_missing_loan_cob_business_steps.xml adds
    private static final List<String> ADDED_STEPS = List.of("CHECK_DUE_INSTALLMENTS", "ACCRUAL_ACTIVITY_POSTING",
            "CAPITALIZED_INCOME_AMORTIZATION", "BUY_DOWN_FEE_AMORTIZATION", "LOAN_INTEREST_RECALCULATION", "EXTERNAL_ASSET_OWNER_TRANSFER");

    private static final String LOAN_COB_JOB = "Loan COB";
    private static final String SAVINGS_COB_JOB = "Savings COB";
    private static final String WORKING_CAPITAL_LOAN_COB_JOB = "Working Capital Loan COB";
    private static final String INTEREST_RECALCULATION_JOB = "Recalculate Interest For Loans";
    private static final String NON_PERFORMING_ASSETS_JOB = "Update Non Performing Assets";

    // The jobs of each scheduler group that has one thread. All other jobs are in group 0.
    private static final Map<Integer, Set<String>> GROUPS_BEFORE_UPGRADE = Map.of(//
            1,
            Set.of("Increase Business Date by 1 day", "Increase COB Date by 1 day", LOAN_COB_JOB, "Working Capital Loan COB",
                    "Post Interest For Savings", "Transfer Interest To Savings", "Update Savings Dormant Accounts"),
            3,
            Set.of("Update Loan Arrears Ageing", NON_PERFORMING_ASSETS_JOB, "Add Accrual Transactions", "Add Periodic Accrual Transactions",
                    INTEREST_RECALCULATION_JOB, "Add Accrual Transactions For Loans With Income Posted As Transactions"),
            4,
            Set.of("Update SMS Outbound with Campaign Message", "Send Messages to SMS Gateway", "Get Delivery Reports from SMS Gateway"));
    private static final Map<Integer, Set<String>> GROUPS_AFTER_UPGRADE = Map.of(//
            1, Set.of("Increase Business Date by 1 day", "Increase COB Date by 1 day", LOAN_COB_JOB, "Working Capital Loan COB"), //
            2, Set.of("Post Interest For Savings", "Transfer Interest To Savings", "Update Savings Dormant Accounts"), //
            3, GROUPS_BEFORE_UPGRADE.get(3), //
            4, GROUPS_BEFORE_UPGRADE.get(4));
    private static final Map<Integer, Set<String>> GROUPS_OF_NEW_TENANT = Map.of(//
            1, Set.of(LOAN_COB_JOB, NON_PERFORMING_ASSETS_JOB), //
            2,
            Set.of("Savings COB", "Post Interest For Savings", "Transfer Interest To Savings", "Update Savings Dormant Accounts",
                    "Apply Annual Fee For Savings", "Pay Due Savings Charges", "Generate Mandatory Savings Schedule",
                    "Update Deposit Accounts Maturity details", "Add Accrual Transactions For Savings"), //
            3, Set.of("Working Capital Loan COB"));

    // The other jobs that do the same work as a Loan COB business step
    private static final List<String> JOBS_COVERED_BY_LOAN_COB = List.of("Apply penalty to overdue loans",
            "Loan Delinquency Classification", "Update Loan Arrears Ageing", "Add Periodic Accrual Transactions",
            "Add Accrual Transactions");

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static HikariDataSource dataSource;
    private static JdbcTemplate jdbc;
    private static List<String> stepsAfterInstall;
    private static List<String> activeJobsAfterInstall;
    private static Map<Integer, Set<String>> schedulerGroupsAfterInstall;
    private static Set<String> midnightJobsAfterInstall;
    private static List<String> cobCronExpressionsAfterInstall;
    private static int loanCobPriorityAfterInstall;
    private static int nonPerformingAssetsPriorityAfterInstall;

    @BeforeAll
    static void install() throws Exception {
        dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        // The same two runs as TenantDatabaseUpgradeService does for a new tenant
        update(TenantDatabaseUpgradeService.TENANT_DB_CONTEXT, TenantDatabaseUpgradeService.INITIAL_SWITCH_CONTEXT);
        update(TenantDatabaseUpgradeService.TENANT_DB_CONTEXT);
        stepsAfterInstall = loanCobSteps();
        activeJobsAfterInstall = activeJobs();
        schedulerGroupsAfterInstall = schedulerGroups();
        midnightJobsAfterInstall = midnightJobs();
        cobCronExpressionsAfterInstall = List.of(cronExpression(LOAN_COB_JOB), cronExpression(SAVINGS_COB_JOB),
                cronExpression(WORKING_CAPITAL_LOAN_COB_JOB));
        loanCobPriorityAfterInstall = priority(LOAN_COB_JOB);
        nonPerformingAssetsPriorityAfterInstall = priority(NON_PERFORMING_ASSETS_JOB);
    }

    @AfterAll
    static void tearDown() {
        dataSource.close();
    }

    @Test
    void newTenantGetsAllLoanCobStepsInTheE2EOrder() {
        assertThat(stepsAfterInstall).containsExactlyElementsOf(LOAN_COB_STEPS);
    }

    @Test
    void newTenantHasAnInactiveInterestRecalculationJob() {
        assertThat(activeJobsAfterInstall).doesNotContain(INTEREST_RECALCULATION_JOB);
    }

    @Test
    void newTenantHasAnActiveLoanCobJob() {
        assertThat(activeJobsAfterInstall).contains(LOAN_COB_JOB);
    }

    @Test
    void newTenantHasNoActiveJobThatLoanCobCovers() {
        assertThat(activeJobsAfterInstall).doesNotContainAnyElementsOf(JOBS_COVERED_BY_LOAN_COB)
                // No Loan COB business step does the work of these jobs
                .contains("Add Accrual Transactions For Loans With Income Posted As Transactions", NON_PERFORMING_ASSETS_JOB);
    }

    @Test
    void newTenantHasSeparateSchedulerGroupsForTheCobJobs() {
        assertThat(schedulerGroupsAfterInstall).isEqualTo(GROUPS_OF_NEW_TENANT);
    }

    @Test
    void newTenantStartsTheCobAndSavingsJobsAfterTheBusinessDateJobs() {
        assertThat(midnightJobsAfterInstall).contains("Increase Business Date by 1 day", "Increase COB Date by 1 day");
        GROUPS_OF_NEW_TENANT.values().forEach(jobs -> assertThat(midnightJobsAfterInstall).doesNotContainAnyElementsOf(jobs));
        assertThat(cobCronExpressionsAfterInstall).containsOnly("0 1 0 1/1 * ? *");
    }

    @Test
    void newTenantUpdatesTheNonPerformingAssetsAfterLoanCob() {
        // The two jobs are in one group. If they are due at the same time, the job with the higher priority goes first.
        assertThat(nonPerformingAssetsPriorityAfterInstall).isLessThan(loanCobPriorityAfterInstall);
    }

    @Test
    void tenantThatDoesNotUseLoanCobKeepsItsJobsOnUpgrade() throws Exception {
        restoreStepsBeforeUpgrade();
        jdbc.update("UPDATE job SET cron_expression = '0 30 3 * * ?' WHERE name = 'Update Savings Dormant Accounts'");
        jdbc.update("UPDATE job SET previous_run_start_time = CURRENT_TIMESTAMP WHERE name = 'Send Asynchronous Events'");
        try {
            update(TenantDatabaseUpgradeService.TENANT_DB_CONTEXT);

            assertThat(activeJobs()).doesNotContain(LOAN_COB_JOB).containsAll(JOBS_COVERED_BY_LOAN_COB);
            assertThat(schedulerGroups()).isEqualTo(GROUPS_AFTER_UPGRADE);
            assertThat(priority(NON_PERFORMING_ASSETS_JOB)).isEqualTo(6);
            // The upgrade changes only the default time of the savings jobs that it moves to a different group
            assertThat(midnightJobs()).contains(LOAN_COB_JOB).doesNotContain("Post Interest For Savings");
            assertThat(cronExpression("Update Savings Dormant Accounts")).isEqualTo("0 30 3 * * ?");
            assertThat(cronExpression(SAVINGS_COB_JOB)).isEqualTo("0 0 1 * * ?");
        } finally {
            jdbc.update("UPDATE job SET previous_run_start_time = NULL WHERE name = 'Send Asynchronous Events'");
        }
    }

    @Test
    void tenantWithAnInterestRecalculationJobRunKeepsTheJobActiveOnUpgrade() throws Exception {
        restoreStepsBeforeUpgrade();
        jdbc.update("UPDATE job SET previous_run_start_time = CURRENT_TIMESTAMP WHERE name = 'Recalculate Interest For Loans'");
        try {
            update(TenantDatabaseUpgradeService.TENANT_DB_CONTEXT);

            assertThat(activeJobs()).contains(INTEREST_RECALCULATION_JOB);
            assertThat(activeJobs()).doesNotContain(LOAN_COB_JOB).containsAll(JOBS_COVERED_BY_LOAN_COB);
            // Loan COB did not run, thus the upgrade adds the steps
            assertThat(loanCobSteps()).containsExactlyElementsOf(LOAN_COB_STEPS);
        } finally {
            jdbc.update("UPDATE job SET previous_run_start_time = NULL WHERE name = 'Recalculate Interest For Loans'");
        }
    }

    @Test
    void tenantWithoutLoanCobRunGetsTheMissingStepsOnUpgrade() throws Exception {
        restoreStepsBeforeUpgrade();

        update(TenantDatabaseUpgradeService.TENANT_DB_CONTEXT);

        assertThat(loanCobSteps()).containsExactlyElementsOf(LOAN_COB_STEPS);
        assertThat(addStepsExecTypes()).hasSize(ADDED_STEPS.size()).containsOnly("EXECUTED");
    }

    @ParameterizedTest
    @ValueSource(strings = { "INSERT INTO BATCH_JOB_INSTANCE (JOB_INSTANCE_ID, VERSION, JOB_NAME, JOB_KEY) VALUES (1, 0, 'LOAN_COB', 'k')",
            "INSERT INTO BATCH_JOB_INSTANCE (JOB_INSTANCE_ID, VERSION, JOB_NAME, JOB_KEY) VALUES (1, 0, 'INLINE_LOAN_COB', 'k')",
            "UPDATE job SET previous_run_start_time = CURRENT_TIMESTAMP WHERE name = 'Loan COB'" })
    void tenantWithLoanCobRunKeepsItsStepsOnUpgrade(String loanCobRun) throws Exception {
        List<String> stepsBeforeUpgrade = restoreStepsBeforeUpgrade();
        jdbc.update(loanCobRun);
        try {
            update(TenantDatabaseUpgradeService.TENANT_DB_CONTEXT);

            assertThat(loanCobSteps()).containsExactlyElementsOf(stepsBeforeUpgrade);
            assertThat(addStepsExecTypes()).hasSize(ADDED_STEPS.size()).containsOnly("MARK_RAN");
            assertThat(activeJobs()).doesNotContain(LOAN_COB_JOB).containsAll(JOBS_COVERED_BY_LOAN_COB);
        } finally {
            jdbc.update("DELETE FROM BATCH_JOB_INSTANCE");
            jdbc.update("UPDATE job SET previous_run_start_time = NULL WHERE name = 'Loan COB'");
        }
    }

    /**
     * Removes the added steps and the changelog rows of 0302_add_missing_loan_cob_business_steps.xml and
     * 0303_set_job_scheduler_groups.xml. The Loan COB job is inactive, the jobs that it covers are active, the jobs are
     * in their initial scheduler groups and at their initial times, and the other steps get the orders 1 to n, as
     * before the upgrade.
     */
    private static List<String> restoreStepsBeforeUpgrade() {
        jdbc.update("DELETE FROM databasechangelog WHERE filename LIKE ? OR filename LIKE ?", ADD_STEPS_CHANGELOG,
                SCHEDULER_GROUPS_CHANGELOG);
        jdbc.update("UPDATE job SET is_active = TRUE WHERE name = ?", INTEREST_RECALCULATION_JOB);
        JOBS_COVERED_BY_LOAN_COB.forEach(job -> jdbc.update("UPDATE job SET is_active = TRUE WHERE name = ?", job));
        jdbc.update("UPDATE job SET is_active = FALSE WHERE name = ?", LOAN_COB_JOB);
        jdbc.update("UPDATE job SET task_priority = 6 WHERE name = ?", NON_PERFORMING_ASSETS_JOB);
        jdbc.update("UPDATE job SET cron_expression = '0 0 0 1/1 * ? *' WHERE name IN ('Loan COB', 'Working Capital Loan COB', "
                + "'Post Interest For Savings', 'Update Savings Dormant Accounts', 'Update Deposit Accounts Maturity details')");
        jdbc.update("UPDATE job SET cron_expression = '0 0 1 * * ?' WHERE name = ?", SAVINGS_COB_JOB);
        jdbc.update("UPDATE job SET scheduler_group = 0");
        GROUPS_BEFORE_UPGRADE.forEach(
                (group, jobs) -> jobs.forEach(job -> jdbc.update("UPDATE job SET scheduler_group = ? WHERE name = ?", group, job)));
        jdbc.update("DELETE FROM m_batch_business_steps WHERE job_name = 'LOAN_CLOSE_OF_BUSINESS' AND step_name IN ("
                + String.join(",", ADDED_STEPS.stream().map(step -> "'" + step + "'").toList()) + ")");
        List<String> steps = loanCobSteps();
        for (int i = 0; i < steps.size(); i++) {
            jdbc.update("UPDATE m_batch_business_steps SET step_order = ? WHERE job_name = 'LOAN_CLOSE_OF_BUSINESS' AND step_name = ?",
                    i + 1, steps.get(i));
        }
        assertThat(loanCobSteps()).isEqualTo(steps).doesNotContainAnyElementsOf(ADDED_STEPS);
        return steps;
    }

    private static void update(String... contexts) throws Exception {
        LiquibaseProperties properties = new LiquibaseProperties();
        // The default of fineract.tenant.config.rounding-mode in application.properties
        properties.setParameters(Map.of("fineract.tenant.rounding-mode", "6"));
        ExtendedSpringLiquibase liquibase = new ExtendedSpringLiquibaseBuilder(properties).withDataSource(dataSource)
                .withResourceLoader(new DefaultResourceLoader()).withContexts(contexts).withContext("postgresql").build();
        liquibase.setChangeLog(CHANGELOG);
        liquibase.afterPropertiesSet();
    }

    private static List<String> loanCobSteps() {
        List<Long> orders = jdbc.queryForList(
                "SELECT step_order FROM m_batch_business_steps WHERE job_name = 'LOAN_CLOSE_OF_BUSINESS' ORDER BY step_order", Long.class);
        // COB uses the order as a map key
        assertThat(orders).doesNotHaveDuplicates();
        return jdbc.queryForList(
                "SELECT step_name FROM m_batch_business_steps WHERE job_name = 'LOAN_CLOSE_OF_BUSINESS' ORDER BY step_order", String.class);
    }

    private static List<String> addStepsExecTypes() {
        return jdbc.queryForList("SELECT exectype FROM databasechangelog WHERE filename LIKE ? AND id NOT IN ('7', '8', '9')", String.class,
                ADD_STEPS_CHANGELOG);
    }

    private static int priority(String jobName) {
        return jdbc.queryForObject("SELECT task_priority FROM job WHERE name = ?", Integer.class, jobName);
    }

    private static String cronExpression(String jobName) {
        return jdbc.queryForObject("SELECT cron_expression FROM job WHERE name = ?", String.class, jobName);
    }

    private static Set<String> midnightJobs() {
        return Set.copyOf(jdbc.queryForList("SELECT name FROM job WHERE cron_expression LIKE '0 0 0 %'", String.class));
    }

    private static Map<Integer, Set<String>> schedulerGroups() {
        return jdbc.queryForList("SELECT name, scheduler_group FROM job WHERE scheduler_group > 0").stream()
                .collect(Collectors.groupingBy(row -> ((Number) row.get("scheduler_group")).intValue(),
                        Collectors.mapping(row -> (String) row.get("name"), Collectors.toSet())));
    }

    private static List<String> activeJobs() {
        return jdbc.queryForList("SELECT name FROM job WHERE is_active = TRUE", String.class);
    }
}
