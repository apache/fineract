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
package org.apache.fineract.integrationtests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import feign.Headers;
import feign.Param;
import feign.RequestLine;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.StreamSupport;
import org.apache.fineract.client.models.CollectionSheetRequest;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.client.models.PostLoansRequestChargeData;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignGroupHelper;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.CalendarHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.accounting.Account;
import org.apache.fineract.integrationtests.common.loans.LoanProductTestBuilder;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.junit.jupiter.api.Test;

public class CollectionSheetIntegrationTest extends FeignLoanTestBase {

    private static final String NONE = "1";

    interface IndividualCollectionSheetApi {

        @RequestLine("POST /v1/collectionsheet?command=generateCollectionSheet")
        @Headers({ "Content-Type: application/json", "Accept: application/json" })
        JsonNode generate(CollectionSheetRequest request);

        // Raw body: the request as documented, independent of the generated client model.
        @RequestLine("POST /v1/collectionsheet?command=saveCollectionSheet")
        @Headers({ "Content-Type: application/json", "Accept: application/json" })
        JsonNode save(Map<String, Object> request);
    }

    // The generated groups client has no model for the collection sheet response.
    interface GroupCollectionSheetApi {

        @RequestLine("POST /v1/groups/{groupId}?command=generateCollectionSheet")
        @Headers({ "Content-Type: application/json", "Accept: application/json" })
        JsonNode generate(@Param("groupId") Long groupId, Map<String, Object> request);
    }

    @Test
    public void generateIndividualCollectionSheetWithDueInstallmentAndCharge() {
        final Long clientId = createClient("20 September 2011");
        final PostLoanProductsRequest loanProductRequest = new LoanProductTestBuilder() //
                .withPrincipal("12,000.00") //
                .withNumberOfRepayments("4") //
                .withRepaymentAfterEvery("1") //
                .withRepaymentTypeAsMonth() //
                .withinterestRatePerPeriod("1") //
                .withInterestRateFrequencyTypeAsMonths() //
                .withAmortizationTypeAsEqualInstallments() //
                .withInterestTypeAsDecliningBalance() //
                .withAccounting(NONE, new Account[0]) //
                .buildRequest(null);
        final Long loanProductId = createLoanProduct(loanProductRequest);

        final Long loanId = applyForLoan(LoanRequestBuilders.legacyIndividualApplication(clientId, loanProductId, "12,000.00", 4,
                new BigDecimal("2"), "20 September 2011"));
        approveLoan(loanId, approveLoanRequest(12000.0, "20 September 2011"));
        disburseLoanWithNetDisbursalAmount(loanId, "20 September 2011", "12000.00");
        addLoanCharge(loanId, createLoanSpecifiedDueDateCharge(10.0), "25 September 2011", 10.0);

        final JsonNode collectionSheet = ok(() -> fineractClient().create(IndividualCollectionSheetApi.class).generate(
                new CollectionSheetRequest().officeId(1L).transactionDate("20 October 2011").dateFormat("dd MMMM yyyy").locale("en")));

        final JsonNode client = StreamSupport.stream(collectionSheet.path("clients").spliterator(), false)
                .filter(c -> c.path("clientId").asLong() == clientId).findFirst().orElse(null);
        assertNotNull(client, "Client with a due installment is missing from the collection sheet");
        final JsonNode loan = StreamSupport.stream(client.path("loans").spliterator(), false)
                .filter(l -> l.path("loanId").asLong() == loanId).findFirst().orElse(null);
        assertNotNull(loan, "Loan with a due installment is missing from the collection sheet");
        assertTrue(loan.path("principalDue").decimalValue().signum() > 0);
        assertEquals(0, new BigDecimal("10").compareTo(loan.path("chargesDue").decimalValue()));
    }

    @Test
    public void saveIndividualCollectionSheetCreatesTheLoanRepayments() {
        final Long clientId = createClient("20 September 2011");
        final PostLoanProductsRequest loanProductRequest = new LoanProductTestBuilder() //
                .withPrincipal("12,000.00") //
                .withNumberOfRepayments("4") //
                .withRepaymentAfterEvery("1") //
                .withRepaymentTypeAsMonth() //
                .withinterestRatePerPeriod("1") //
                .withInterestRateFrequencyTypeAsMonths() //
                .withAmortizationTypeAsEqualInstallments() //
                .withInterestTypeAsDecliningBalance() //
                .withAccounting(NONE, new Account[0]) //
                .buildRequest(null);
        final Long loanProductId = createLoanProduct(loanProductRequest);
        final Long loanId = applyForLoan(LoanRequestBuilders.legacyIndividualApplication(clientId, loanProductId, "12,000.00", 4,
                new BigDecimal("2"), "20 September 2011"));
        approveLoan(loanId, approveLoanRequest(12000.0, "20 September 2011"));
        disburseLoanWithNetDisbursalAmount(loanId, "20 September 2011", "12000.00");

        final JsonNode result = ok(() -> fineractClient().create(IndividualCollectionSheetApi.class)
                .save(Map.of("dateFormat", "dd MMMM yyyy", "locale", "en", "transactionDate", "20 October 2011", "actualDisbursementDate",
                        "20 October 2011", "bulkRepaymentTransactions",
                        List.of(Map.of("loanId", loanId, "transactionAmount", 1000), Map.of("loanId", loanId, "transactionAmount", 0.5)),
                        "bulkSavingsDueTransactions", List.of())));

        assertEquals(2, result.path("changes").path("loanTransactions").size(), "Both repayments must be created");
        assertEquals(1000.5, Utils.getDoubleValue(getLoanDetails(loanId).getSummary().getTotalRepayment()));

        // The lists nested inside bulkDisbursementTransactions, as in the CollectionSheetRequest schema, are processed
        // too.
        final JsonNode nestedResult = ok(() -> fineractClient().create(IndividualCollectionSheetApi.class)
                .save(Map.of("dateFormat", "dd MMMM yyyy", "locale", "en", "transactionDate", "20 October 2011", "actualDisbursementDate",
                        "20 October 2011", "bulkDisbursementTransactions", Map.of("bulkRepaymentTransactions",
                                List.of(Map.of("loanId", loanId, "transactionAmount", 200)), "bulkSavingsDueTransactions", List.of()))));

        assertEquals(1, nestedResult.path("changes").path("loanTransactions").size(), "The nested repayment must be created");
        assertEquals(1200.5, Utils.getDoubleValue(getLoanDetails(loanId).getSummary().getTotalRepayment()));
    }

    @Test
    public void individualFeeDueExcludesTheWaivedInstallmentFee() {
        final Long loanId = disburseIndividualLoanWithCharges(List.of(installmentFeeOf50()));
        waiveLoanCharge(loanId, getLoanCharges(loanId).get(0).getId(), 1);

        final LocalDate secondDueDate = installmentDueDate(loanId, 2);
        final List<GetLoansLoanIdRepaymentPeriod> dueInstallments = installmentsDueBy(loanId, secondDueDate);
        assertEquals(2, dueInstallments.size());
        assertThat(sum(dueInstallments, GetLoansLoanIdRepaymentPeriod::getFeeChargesDue)).isEqualByComparingTo("100");
        assertThat(sum(dueInstallments, GetLoansLoanIdRepaymentPeriod::getFeeChargesWaived)).isEqualByComparingTo("50");
        final BigDecimal expectedFeeDue = feeOutstanding(dueInstallments);
        assertThat(expectedFeeDue).isEqualByComparingTo("50");

        final JsonNode loan = loanOnIndividualSheet(loanId, secondDueDate);
        assertThat(loan.path("feeDue").decimalValue()).as("feeDue = charged - paid - waived").isEqualByComparingTo(expectedFeeDue);
    }

    @Test
    public void individualInterestDueExcludesTheWaivedInterest() {
        final Long loanId = disburseIndividualLoanWithCharges(List.of());
        final LocalDate firstDueDate = installmentDueDate(loanId, 1);
        addRepayment(loanId, LoanRequestBuilders.repayLoan(100.0, dateTimeFormatter.format(firstDueDate)));
        addInterestWaiver(loanId, LoanRequestBuilders.waiveInterest(40.0, dateTimeFormatter.format(firstDueDate)));

        final List<GetLoansLoanIdRepaymentPeriod> dueInstallments = installmentsDueBy(loanId, firstDueDate);
        assertEquals(1, dueInstallments.size());
        final BigDecimal charged = sum(dueInstallments, GetLoansLoanIdRepaymentPeriod::getInterestDue);
        final BigDecimal paid = sum(dueInstallments, GetLoansLoanIdRepaymentPeriod::getInterestPaid);
        final BigDecimal waived = sum(dueInstallments, GetLoansLoanIdRepaymentPeriod::getInterestWaived);
        assertThat(paid).isEqualByComparingTo("100");
        assertThat(waived).isEqualByComparingTo("40");
        final BigDecimal expectedInterestDue = charged.subtract(paid).subtract(waived);
        assertThat(expectedInterestDue).isPositive();

        final JsonNode loan = loanOnIndividualSheet(loanId, firstDueDate);
        assertThat(loan.path("interestDue").decimalValue()).as("interestDue = charged - paid - waived")
                .isEqualByComparingTo(expectedInterestDue);
    }

    @Test
    public void groupFeeDueExcludesTheWaivedInstallmentFee() {
        final GroupLoan groupLoan = disburseGroupLoanWithCharges(List.of(installmentFeeOf50()));
        final Long loanId = groupLoan.loanId();
        waiveLoanCharge(loanId, getLoanCharges(loanId).get(0).getId(), 1);

        final LocalDate secondDueDate = installmentDueDate(loanId, 2);
        final List<GetLoansLoanIdRepaymentPeriod> dueInstallments = installmentsDueBy(loanId, secondDueDate);
        assertEquals(2, dueInstallments.size());
        assertThat(sum(dueInstallments, GetLoansLoanIdRepaymentPeriod::getFeeChargesDue)).isEqualByComparingTo("100");
        assertThat(sum(dueInstallments, GetLoansLoanIdRepaymentPeriod::getFeeChargesWaived)).isEqualByComparingTo("50");
        final BigDecimal expectedFeeDue = feeOutstanding(dueInstallments);
        assertThat(expectedFeeDue).isEqualByComparingTo("50");

        final JsonNode loan = loanOnGroupSheet(groupLoan, secondDueDate);
        assertThat(loan.path("feeDue").decimalValue()).as("feeDue = charged - paid - waived").isEqualByComparingTo(expectedFeeDue);
    }

    private record GroupLoan(Long groupId, Long calendarId, Long loanId) {
    }

    private PostLoansRequestChargeData installmentFeeOf50() {
        final Long chargeId = chargesHelper.createLoanInstallmentCharge(ChargeCalculationType.FLAT, 50.0, false).getResourceId();
        return new PostLoansRequestChargeData().chargeId(chargeId).amount(new BigDecimal("50"));
    }

    private Long createCollectionSheetLoanProduct() {
        return createLoanProduct(new LoanProductTestBuilder() //
                .withPrincipal("12,000.00") //
                .withNumberOfRepayments("4") //
                .withRepaymentAfterEvery("1") //
                .withRepaymentTypeAsMonth() //
                .withinterestRatePerPeriod("1") //
                .withInterestRateFrequencyTypeAsMonths() //
                .withAmortizationTypeAsEqualInstallments() //
                .withInterestTypeAsDecliningBalance() //
                .withAccounting(NONE, new Account[0]) //
                .buildRequest(null));
    }

    private Long disburseIndividualLoanWithCharges(final List<PostLoansRequestChargeData> charges) {
        final String disbursementDate = "20 September 2011";
        final Long clientId = createClient(disbursementDate);
        return applyApproveAndDisburse(LoanRequestBuilders.legacyIndividualApplication(clientId, createCollectionSheetLoanProduct(),
                "12,000.00", 4, new BigDecimal("2"), disbursementDate).charges(charges), disbursementDate);
    }

    /** A loan of a group member with weekly repayments that follow the group's Monday meetings. */
    private GroupLoan disburseGroupLoanWithCharges(final List<PostLoansRequestChargeData> charges) {
        final String firstMeetingDate = "07 March 2011";
        final FeignGroupHelper groupHelper = new FeignGroupHelper(fineractClient());
        final Long groupId = groupHelper.createActiveGroup().getResourceId();
        final Long clientId = createClient("04 March 2011");
        groupHelper.associateClient(groupId, clientId);
        final Long calendarId = CalendarHelper.createMeetingCalendarForGroup(groupId, firstMeetingDate, "2", "1", "1").getResourceId();

        final Long loanId = applyApproveAndDisburse(LoanRequestBuilders
                .legacyIndividualApplication(clientId, createCollectionSheetLoanProduct(), "12,000.00", 4, new BigDecimal("2"),
                        firstMeetingDate) //
                .loanType("jlg") //
                .groupId(groupId) //
                .calendarId(calendarId) //
                .syncDisbursementWithMeeting(true) //
                .loanTermFrequencyType(LoanTestData.RepaymentFrequencyType.WEEKS) //
                .repaymentFrequencyType(LoanTestData.RepaymentFrequencyType.WEEKS) //
                .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.DAILY) //
                .charges(charges), firstMeetingDate);
        return new GroupLoan(groupId, calendarId, loanId);
    }

    private Long applyApproveAndDisburse(final PostLoansRequest application, final String disbursementDate) {
        final Long loanId = applyForLoan(application);
        approveLoan(loanId, approveLoanRequest(12000.0, disbursementDate));
        disburseLoanWithNetDisbursalAmount(loanId, disbursementDate, "12000.00");
        return loanId;
    }

    private LocalDate installmentDueDate(final Long loanId, final int installmentNumber) {
        return getLoanDetails(loanId).getRepaymentSchedule().getPeriods().stream()
                .filter(period -> period.getPeriod() != null && period.getPeriod() == installmentNumber).findFirst().orElseThrow()
                .getDueDate();
    }

    private List<GetLoansLoanIdRepaymentPeriod> installmentsDueBy(final Long loanId, final LocalDate date) {
        return getLoanDetails(loanId).getRepaymentSchedule().getPeriods().stream()
                .filter(period -> period.getPeriod() != null && !period.getDueDate().isAfter(date)).toList();
    }

    private static BigDecimal feeOutstanding(final List<GetLoansLoanIdRepaymentPeriod> installments) {
        return sum(installments, GetLoansLoanIdRepaymentPeriod::getFeeChargesDue)
                .subtract(sum(installments, GetLoansLoanIdRepaymentPeriod::getFeeChargesPaid))
                .subtract(sum(installments, GetLoansLoanIdRepaymentPeriod::getFeeChargesWaived));
    }

    private static BigDecimal sum(final List<GetLoansLoanIdRepaymentPeriod> installments,
            final Function<GetLoansLoanIdRepaymentPeriod, BigDecimal> amount) {
        return installments.stream().map(amount).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private JsonNode loanOnIndividualSheet(final Long loanId, final LocalDate date) {
        final JsonNode collectionSheet = ok(
                () -> fineractClient().create(IndividualCollectionSheetApi.class).generate(new CollectionSheetRequest().officeId(1L)
                        .transactionDate(dateTimeFormatter.format(date)).dateFormat(DATETIME_PATTERN).locale("en")));
        return findLoan(collectionSheet.path("clients"), loanId);
    }

    private JsonNode loanOnGroupSheet(final GroupLoan groupLoan, final LocalDate date) {
        final JsonNode collectionSheet = ok(() -> fineractClient().create(GroupCollectionSheetApi.class).generate(groupLoan.groupId(),
                Map.of("calendarId", groupLoan.calendarId(), "transactionDate", dateTimeFormatter.format(date), "dateFormat",
                        DATETIME_PATTERN, "locale", "en")));
        final JsonNode group = StreamSupport.stream(collectionSheet.path("groups").spliterator(), false)
                .filter(g -> g.path("groupId").asLong() == groupLoan.groupId()).findFirst().orElse(null);
        assertNotNull(group, "The group is missing from its collection sheet");
        return findLoan(group.path("clients"), groupLoan.loanId());
    }

    private static JsonNode findLoan(final JsonNode clients, final Long loanId) {
        final JsonNode loan = StreamSupport.stream(clients.spliterator(), false)
                .flatMap(client -> StreamSupport.stream(client.path("loans").spliterator(), false))
                .filter(l -> l.path("loanId").asLong() == loanId).findFirst().orElse(null);
        assertNotNull(loan, "Loan with a due installment is missing from the collection sheet");
        return loan;
    }
}
