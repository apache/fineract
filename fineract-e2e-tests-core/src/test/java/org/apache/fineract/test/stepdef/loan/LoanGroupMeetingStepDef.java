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
package org.apache.fineract.test.stepdef.loan;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.CalendarCreateRequest;
import org.apache.fineract.client.models.CalendarUpdateRequest;
import org.apache.fineract.client.models.GroupCreateRequest;
import org.apache.fineract.client.models.JournalEntryTransactionItem;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostGroupsGroupIdRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.client.models.PostLoansResponse;
import org.apache.fineract.test.data.InterestCalculationPeriodTime;
import org.apache.fineract.test.data.LoanTermFrequencyType;
import org.apache.fineract.test.data.RepaymentFrequencyType;
import org.apache.fineract.test.data.loanproduct.DefaultLoanProduct;
import org.apache.fineract.test.data.loanproduct.LoanProductResolver;
import org.apache.fineract.test.factory.LoanRequestFactory;
import org.apache.fineract.test.helper.PageReader;
import org.apache.fineract.test.helper.Utils;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;

@RequiredArgsConstructor
public class LoanGroupMeetingStepDef extends AbstractStepDef {

    private static final String DATE_FORMAT = "dd MMMM yyyy";
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern(DATE_FORMAT, Locale.ENGLISH);
    private static final String LOCALE = "en";
    private static final String GROUPS = "groups";
    private static final String GROUP_ID = "groupMeetingGroupId";
    private static final String CALENDAR_ID = "groupMeetingCalendarId";
    private static final Long HEAD_OFFICE_ID = 1L;
    private static final Integer COLLECTION_MEETING = 1;
    private static final Integer WEEKLY = 2;

    private final FineractFeignClient fineractClient;
    private final LoanRequestFactory loanRequestFactory;
    private final LoanProductResolver loanProductResolver;

    @When("Admin creates a group for the client with a weekly meeting that starts on {string}")
    public void createGroupWithWeeklyMeeting(final String startDate) {
        final PostClientsResponse client = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final Long groupId = ok(() -> fineractClient.groups()
                .createGroup(new GroupCreateRequest().officeId(HEAD_OFFICE_ID).name(Utils.randomStringGenerator("GROUP_", 10)).active(true)
                        .activationDate(startDate).dateFormat(DATE_FORMAT).locale(LOCALE)))
                .getResourceId();
        ok(() -> fineractClient.groups().handleCommandsGroup(groupId,
                new PostGroupsGroupIdRequest().clientMembers(List.of(client.getClientId())), Map.of("command", "associateClients")));
        final Long calendarId = ok(() -> fineractClient.calendar().createCalendar(GROUPS, groupId,
                new CalendarCreateRequest().title(Utils.randomStringGenerator("MEETING_", 10)).typeId(COLLECTION_MEETING).repeating(true)
                        .frequency(WEEKLY).interval(1).repeatsOnDay(LocalDate.parse(startDate, FORMATTER).getDayOfWeek().getValue())
                        .startDate(startDate).dateFormat(DATE_FORMAT).locale(LOCALE)))
                .getResourceId();
        testContext().set(GROUP_ID, groupId);
        testContext().set(CALENDAR_ID, calendarId);
    }

    @When("Admin creates a new JLG Loan on {string} with principal {string}, {int}% annual interest and {int} weekly repayments on the group meetings")
    public void createJlgLoan(final String submittedOnDate, final String principal, final Integer interestRate, final Integer repayments) {
        final PostClientsResponse client = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final Long groupId = testContext().get(GROUP_ID);
        final Long calendarId = testContext().get(CALENDAR_ID);
        final PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(client.getClientId())
                .productId(loanProductResolver.resolve(DefaultLoanProduct.LP1_INTEREST_DECLINING_BALANCE_PERIOD_DAILY)).loanType("jlg")
                .groupId(groupId).calendarId(calendarId).syncDisbursementWithMeeting(true).submittedOnDate(submittedOnDate)
                .expectedDisbursementDate(submittedOnDate).principal(new BigDecimal(principal))
                .interestRatePerPeriod(BigDecimal.valueOf(interestRate))
                .interestCalculationPeriodType(InterestCalculationPeriodTime.DAILY.value).loanTermFrequency(repayments)
                .loanTermFrequencyType(LoanTermFrequencyType.WEEKS.value).numberOfRepayments(repayments).repaymentEvery(1)
                .repaymentFrequencyType(RepaymentFrequencyType.WEEKS.value);
        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
    }

    @When("Admin moves the group meeting from {string} to {string}")
    public void moveGroupMeeting(final String presentMeetingDate, final String newMeetingDate) {
        final Long groupId = testContext().get(GROUP_ID);
        final Long calendarId = testContext().get(CALENDAR_ID);
        ok(() -> fineractClient.calendar().updateCalendar(GROUPS, groupId, calendarId,
                new CalendarUpdateRequest().presentMeetingDate(presentMeetingDate).newMeetingDate(newMeetingDate)
                        .reschedulebasedOnMeetingDates(true).dateFormat(DATE_FORMAT).locale(LOCALE)));
    }

    /** Also counts the entries of reversed transactions, which the loan no longer lists. */
    @Then("Loan has {int} journal entries on {string} with a net receivable of {double}")
    public void checkJournalEntries(final int expectedCount, final String transactionDate, final double expectedNet) {
        final PostLoansResponse loan = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final LocalDate date = LocalDate.parse(transactionDate, FORMATTER);
        final List<JournalEntryTransactionItem> entries = PageReader
                .readAllJournalEntries(fineractClient.journalEntries(), Map.of("loanId", loan.getLoanId())).getPageItems().stream()
                .filter(entry -> date.equals(entry.getTransactionDate())).toList();
        final double net = entries.stream().filter(entry -> "ASSET".equals(entry.getGlAccountType().getValue()))
                .mapToDouble(entry -> "DEBIT".equals(entry.getEntryType().getValue()) ? entry.getAmount() : -entry.getAmount()).sum();

        assertThat(entries).as("Journal entries on " + transactionDate).hasSize(expectedCount);
        assertThat(net).as("Net receivable on " + transactionDate).isEqualTo(expectedNet);
    }
}
