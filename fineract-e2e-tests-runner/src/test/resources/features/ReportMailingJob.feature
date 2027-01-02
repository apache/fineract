@ReportMailingJobFeature
Feature: ReportMailingJob

  Scenario: Verify that a report mailing job is created without runs and does not run before it is due
    When Admin creates a report mailing job that starts in one hour with recurrence "FREQ=DAILY;INTERVAL=1"
    Then The report mailing job is active with 0 runs and its next run is at its start time
    When Admin successfully runs the "EXECUTE_REPORT_MAILING_JOBS" job
    Then The report mailing job is active with 0 runs and its next run is at its start time
    And The report mailing job has no run history

  Scenario: Verify that a daily report mailing job runs once and is next due one day later at the same time
    When Admin creates a report mailing job that started one hour ago with recurrence "FREQ=DAILY;INTERVAL=1"
    And Admin successfully runs the "EXECUTE_REPORT_MAILING_JOBS" job
    Then The report mailing job is active with 1 run and its next run is 1 day after its start time
    And The report mailing job has one run history entry with status "Error"
#    --- the job is not due again yet, so another run of the scheduler must not execute it ---
    When Admin successfully runs the "EXECUTE_REPORT_MAILING_JOBS" job
    Then The report mailing job is active with 1 run and its next run is 1 day after its start time
    And The report mailing job has one run history entry with status "Error"

  Scenario: Verify that a weekly report mailing job is next due one week later at the same time
    When Admin creates a report mailing job that started one hour ago with recurrence "FREQ=WEEKLY;INTERVAL=1"
    And Admin successfully runs the "EXECUTE_REPORT_MAILING_JOBS" job
    Then The report mailing job is active with 1 run and its next run is 7 days after its start time
    And The report mailing job has one run history entry with status "Error"

  Scenario: Verify that an overdue report mailing job runs once and skips the dates that it missed
    When Admin creates a report mailing job that started 10 days and one hour ago with recurrence "FREQ=DAILY;INTERVAL=1"
    And Admin successfully runs the "EXECUTE_REPORT_MAILING_JOBS" job
    Then The report mailing job is active with 1 run and its next run is 11 days after its start time
    When Admin successfully runs the "EXECUTE_REPORT_MAILING_JOBS" job
    Then The report mailing job is active with 1 run and its next run is 11 days after its start time
    And The report mailing job has one run history entry with status "Error"

  Scenario: Verify that a report mailing job has no next run once the number of occurrences is reached
    When Admin creates a report mailing job that started 2 days and one hour ago with recurrence "FREQ=DAILY;INTERVAL=1;COUNT=3"
    And Admin successfully runs the "EXECUTE_REPORT_MAILING_JOBS" job
    Then The report mailing job is active with 1 run and has no next run
    And The report mailing job has one run history entry with status "Error"

  Scenario: Verify that a report mailing job without recurrence runs once and is then deactivated
    When Admin creates a report mailing job that started one hour ago without recurrence
    And Admin successfully runs the "EXECUTE_REPORT_MAILING_JOBS" job
    Then The report mailing job is not active with 1 run and has no next run
    And The report mailing job has one run history entry with status "Error"
