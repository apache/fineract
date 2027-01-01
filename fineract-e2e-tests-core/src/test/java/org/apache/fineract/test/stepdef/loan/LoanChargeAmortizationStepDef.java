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

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetLoansLoanIdLoanChargeData;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdTransactions;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostLoansDisbursementData;
import org.apache.fineract.client.models.PostLoansLoanIdChargesChargeIdRequest;
import org.apache.fineract.client.models.PostLoansLoanIdChargesRequest;
import org.apache.fineract.client.models.PostLoansLoanIdChargesResponse;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.client.models.PostLoansRequestChargeData;
import org.apache.fineract.client.models.PostLoansResponse;
import org.apache.fineract.client.models.PutChargeTransactionChangesRequest;
import org.apache.fineract.client.models.StringEnumOptionData;
import org.apache.fineract.test.data.LoanTermFrequencyType;
import org.apache.fineract.test.data.RepaymentFrequencyType;
import org.apache.fineract.test.factory.LoanChargeRequestFactory;
import org.apache.fineract.test.factory.LoanRequestFactory;
import org.apache.fineract.test.messaging.EventAssertion;
import org.apache.fineract.test.messaging.event.loan.transaction.AbstractLoanTransactionEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanDeferredChargeTransactionCreatedBusinessEvent;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;

/**
 * Steps for amortization configuration frozen onto a loan charge and deferred charge creation.
 */
@RequiredArgsConstructor
public class LoanChargeAmortizationStepDef extends AbstractStepDef {

    private static final String PRODUCT_ID = "chargeAmortizationLoanProductId";
    private static final String LOAN_CHARGE_ID = "chargeAmortizationLoanChargeId";
    private static final String PERIOD_TYPE = "amortizationPeriodType";
    private static final String DAYS = "amortizationDays";
    private static final String CALCULATION_TYPE = "amortizationCalculationType";
    private static final String INCOME_TYPE = "amortizationIncomeType";

    private final FineractFeignClient fineractClient;
    private final LoanRequestFactory loanRequestFactory;
    private final EventAssertion eventAssertion;
    private final LoanStepDef loanStepDef;
    private final LoanRepaymentStepDef loanRepaymentStepDef;

    @When("Admin creates a new Loan with charge amortization product and adds the amortized charge")
    public void createLoanWithAmortizedCharge() {
        createLoan(LoanRequestFactory.DATE_SUBMIT_STRING, LoanRequestFactory.DEFAULT_PRINCIPAL, false, null, null, null);
        addCharge(LoanRequestFactory.DATE_SUBMIT_STRING);
    }

    @When("Admin creates a new Loan with charge amortization product on {string}")
    public void createLoanWithChargeAmortizationProductOn(final String submittedOnDate) {
        createLoan(submittedOnDate, LoanRequestFactory.DEFAULT_PRINCIPAL, false, null, null, null, false, false);
    }

    @When("Admin creates a new Loan with charge amortization product on {string} with principal {string}")
    public void createLoanOnDate(final String submittedOnDate, final String principal) {
        createLoan(submittedOnDate, new BigDecimal(principal), false, null, null, null, false, false);
    }

    @When("Admin creates a new Loan with charge amortization product and the amortized charge on {string} with principal {string}")
    public void createLoanWithChargeOnDate(final String submittedOnDate, final String principal) {
        createLoan(submittedOnDate, new BigDecimal(principal), true, null, null, null);
    }

    @When("Admin creates a new Loan with charge amortization product, the amortized charge and a generated external id on {string} with principal {string}")
    public void createLoanWithChargeAndExternalId(final String submittedOnDate, final String principal) {
        createLoan(submittedOnDate, new BigDecimal(principal), true, null, null, null, true, false);
    }

    @When("Admin creates a new Loan with charge amortization product and both amortized charges on {string} with principal {string}")
    public void createLoanWithTwoCharges(final String submittedOnDate, final String principal) {
        createLoan(submittedOnDate, new BigDecimal(principal), true, null, null, null, false, true);
    }

    @When("Admin creates a new Loan with charge amortization product and both amortized charges on {string} with principal {string} with {int} repayments every {int} days")
    public void createLoanWithTwoChargesAndRepayments(final String submittedOnDate, final String principal,
            final Integer numberOfRepayments, final Integer repaymentEvery) {
        createLoan(submittedOnDate, new BigDecimal(principal), true, null, null, repaymentEvery, false, true, numberOfRepayments);
    }

    @When("Admin creates a new Loan with charge amortization product and the amortized charge on {string} with principal {string} and repayment every {int} days")
    public void createLoanWithChargeOnDateAndRepaymentEvery(final String submittedOnDate, final String principal,
            final Integer repaymentEvery) {
        createLoan(submittedOnDate, new BigDecimal(principal), true, null, null, repaymentEvery, false, false);
    }

    @When("Admin creates a new Loan with charge amortization product on {string} with principal {string} with {int} repayments every {int} days")
    public void createLoanOnDateWithRepayments(final String submittedOnDate, final String principal, final Integer numberOfRepayments,
            final Integer repaymentEvery) {
        createLoan(submittedOnDate, new BigDecimal(principal), false, null, null, repaymentEvery, false, false, numberOfRepayments);
    }

    @When("Admin creates a new Loan with charge amortization product and the amortized charge on {string} with principal {string} with {int} repayments every {int} days")
    public void createLoanWithChargeOnDateAndRepayments(final String submittedOnDate, final String principal,
            final Integer numberOfRepayments, final Integer repaymentEvery) {
        createLoan(submittedOnDate, new BigDecimal(principal), true, null, null, repaymentEvery, false, false, numberOfRepayments);
    }

    @When("Admin creates a new Loan with charge amortization product and the amortized charge on {string} with principal {string}, annual interest {string} and {int} repayments every {int} days")
    public void createLoanWithChargeInterestAndRepayments(final String submittedOnDate, final String principal, final String annualInterest,
            final Integer numberOfRepayments, final Integer repaymentEvery) {
        createLoan(submittedOnDate, new BigDecimal(principal), true, null, null, repaymentEvery, false, false, numberOfRepayments,
                BigDecimal.TEN, new BigDecimal(annualInterest), false);
    }

    @When("Admin creates a new Loan with charge amortization product and the amortized charge of {string} on {string} with principal {string}, annual interest {string} and {int} monthly repayments")
    public void createLoanWithChargeAmountInterestAndMonthlyRepayments(final String chargeAmount, final String submittedOnDate,
            final String principal, final String annualInterest, final Integer numberOfRepayments) {
        createLoan(submittedOnDate, new BigDecimal(principal), true, null, null, 1, false, false, numberOfRepayments,
                new BigDecimal(chargeAmount), new BigDecimal(annualInterest), true);
    }

    @When("Admin creates a new Loan with charge amortization product and the amortized charge in the loan application")
    public void createLoanWithAmortizedChargeInApplication() {
        createLoan(LoanRequestFactory.DATE_SUBMIT_STRING, LoanRequestFactory.DEFAULT_PRINCIPAL, true, null,
                LoanRequestFactory.DATE_SUBMIT_STRING, null, false, false);
    }

    @Then("Creating a new Loan with charge amortization product and the amortized charge in the loan application results an error:")
    public void createLoanWithAmortizedChargeInApplicationFails(final DataTable table) {
        final Map<String, String> data = table.asMaps().getFirst();
        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final PostLoansRequestChargeData charge = new PostLoansRequestChargeData().chargeId(createdChargeId()).amount(BigDecimal.TEN)
                .dueDate(LoanRequestFactory.DATE_SUBMIT_STRING);
        final PostLoansRequest loansRequest = loanRequestFactory.defaultProgressiveLoansRequest(clientResponse.getClientId())
                .productId(createdProductId()).charges(List.of(charge));
        final CallFailedRuntimeException failure = fail(
                () -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        assertThat(failure.getStatus()).as("HTTP status code, response: " + failure.getMessage())
                .isEqualTo(Integer.parseInt(data.get("httpCode")));
        assertThat(failure.getMessage()).as("Error message should contain: " + data.get("errorMessage").trim())
                .contains(data.get("errorMessage").trim());
    }

    @When("Admin creates a new Loan with charge amortization product and the amortized specified due date charge due on {string} submitted on {string} with principal {string}")
    public void createLoanWithSpecifiedDueDateCharge(final String dueDate, final String submittedOnDate, final String principal) {
        createLoan(submittedOnDate, new BigDecimal(principal), true, null, dueDate, null, false, false);
    }

    @When("Admin creates a new Loan with charge amortization product, the amortized charge and two expected tranches on {string} and {string} with principal {string}")
    public void createLoanWithChargeAndTwoTranches(final String firstTrancheDate, final String secondTrancheDate, final String principal) {
        final BigDecimal total = new BigDecimal(principal);
        final BigDecimal firstTranche = total.divide(BigDecimal.valueOf(2));
        final BigDecimal secondTranche = total.subtract(firstTranche);
        final List<PostLoansDisbursementData> tranches = List.of(
                new PostLoansDisbursementData().expectedDisbursementDate(firstTrancheDate).principal(firstTranche),
                new PostLoansDisbursementData().expectedDisbursementDate(secondTrancheDate).principal(secondTranche));
        createLoan(firstTrancheDate, total, true, tranches, null, null, false, false);
    }

    @When("Admin adds the amortized charge to the loan on {string}")
    public void addAmortizedChargeToLoanOn(final String dueDate) {
        addCharge(dueDate);
    }

    @When("Admin adds the amortized charge to the loan with due date {string}")
    public void addAmortizedChargeWithDueDate(final String dueDate) {
        addCharge(dueDate);
    }

    @When("Admin adds the last created charge to the loan with due date {string} and amount {double}")
    public void addLastCreatedChargeWithDueDateAndAmount(final String dueDate, final double amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final PostLoansLoanIdChargesRequest request = LoanChargeRequestFactory.defaultLoanChargeRequest().chargeId(createdChargeId())
                .dueDate(dueDate).amount(amount);
        ok(() -> fineractClient.loanCharges().createOrPayLoanCharge(loanResponse.getLoanId(), request, Map.of()));
    }

    @When("Customer pays the outstanding amount of installment {int} on {string}")
    public void payInstallmentOutstanding(final int installmentNumber, final String date) throws java.io.IOException {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final GetLoansLoanIdResponse loan = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanResponse.getLoanId(), Map.of("associations", "repaymentSchedule")));
        final BigDecimal outstanding = loan.getRepaymentSchedule().getPeriods().stream()
                .filter(period -> period.getPeriod() != null && period.getPeriod() == installmentNumber).findFirst()
                .map(period -> period.getTotalOutstandingForPeriod() == null ? BigDecimal.ZERO : period.getTotalOutstandingForPeriod())
                .orElseThrow(() -> new AssertionError("installment " + installmentNumber + " not found"));
        loanRepaymentStepDef.makeLoanRepayment("AUTOPAY", date, outstanding.doubleValue());
    }

    @When("Admin waives the added amortized charge")
    public void waiveAddedAmortizedCharge() {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanChargeId = resolvedLoanChargeId(loanResponse.getLoanId());
        ok(() -> fineractClient.loanCharges().executeLoanChargeOnExistingCharge(loanResponse.getLoanId(), loanChargeId,
                new PostLoansLoanIdChargesChargeIdRequest(), Map.<String, Object>of("command", "waive")));
    }

    @When("Admin waives the amortized charge due on {string}")
    public void waiveAmortizedChargeDueOn(final String dueDate) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getLoanId();
        final Long loanChargeId = amortizedLoanChargeIdDueOn(loanId, dueDate);
        ok(() -> fineractClient.loanCharges().executeLoanChargeOnExistingCharge(loanId, loanChargeId,
                new PostLoansLoanIdChargesChargeIdRequest(), Map.<String, Object>of("command", "waive")));
    }

    @When("Admin deletes the added amortized charge")
    public void deleteAddedAmortizedCharge() {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanChargeId = resolvedLoanChargeId(loanResponse.getLoanId());
        ok(() -> fineractClient.loanCharges().deleteLoanCharge(loanResponse.getLoanId(), loanChargeId));
    }

    @When("Admin undoes the charge waive dated {string}")
    public void undoChargeWaiveDated(final String transactionDate) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getLoanId();
        final GetLoansLoanIdResponse loan = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("associations", "transactions")));
        final Long transactionId = loan.getTransactions().stream()
                .filter(t -> "loanTransactionType.waiveCharges".equals(t.getType().getCode()))
                .filter(t -> transactionDate.equals(LoanRequestFactory.FORMATTER.format(t.getDate())))
                .map(GetLoansLoanIdTransactions::getId).findFirst()
                .orElseThrow(() -> new AssertionError("charge waive dated " + transactionDate + " not found"));
        ok(() -> fineractClient.loanTransactions().undoWaiveChargeLoanTransaction(loanId, transactionId,
                new PutChargeTransactionChangesRequest()));
    }

    @When("Admin refunds {double} EUR of the added amortized charge")
    public void refundAddedAmortizedCharge(final Double amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanChargeId = resolvedLoanChargeId(loanResponse.getLoanId());
        final PostLoansLoanIdTransactionsRequest request = new PostLoansLoanIdTransactionsRequest()
                .locale(LoanRequestFactory.DEFAULT_LOCALE).dateFormat(LoanRequestFactory.DATE_FORMAT).loanChargeId(loanChargeId)
                .transactionAmount(amount);
        ok(() -> fineractClient.loanTransactions().handleCommandsLoanTransaction(loanResponse.getLoanId(), request,
                Map.<String, Object>of("command", "chargeRefund")));
    }

    @When("Admin makes a charge adjustment for the added amortized charge with {double} EUR transaction amount")
    public void adjustAddedAmortizedCharge(final Double amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanChargeId = resolvedLoanChargeId(loanResponse.getLoanId());
        final PostLoansLoanIdChargesChargeIdRequest request = loanRequestFactory.defaultChargeAdjustmentRequest().amount(amount)
                .externalId("");
        ok(() -> fineractClient.loanCharges().executeLoanChargeOnExistingCharge(loanResponse.getLoanId(), loanChargeId, request,
                Map.<String, Object>of("command", "adjustment")));
    }

    @When("Admin makes a charge adjustment for the amortized charge due on {string} with {double} EUR transaction amount")
    public void adjustAmortizedChargeDueOn(final String dueDate, final Double amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getLoanId();
        final Long loanChargeId = amortizedLoanChargeIdDueOn(loanId, dueDate);
        final PostLoansLoanIdChargesChargeIdRequest request = loanRequestFactory.defaultChargeAdjustmentRequest().amount(amount)
                .externalId("");
        ok(() -> fineractClient.loanCharges().executeLoanChargeOnExistingCharge(loanId, loanChargeId, request,
                Map.<String, Object>of("command", "adjustment")));
    }

    @Then("Adding the amortized charge to a new Loan with the charge amortization product results an error:")
    public void addAmortizedChargeFails(final DataTable table) {
        createLoan(LoanRequestFactory.DATE_SUBMIT_STRING, LoanRequestFactory.DEFAULT_PRINCIPAL, false, null, null, null);
        final Map<String, String> data = table.asMaps().getFirst();
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final PostLoansLoanIdChargesRequest request = chargeRequest(LoanRequestFactory.DATE_SUBMIT_STRING);
        final CallFailedRuntimeException failure = fail(
                () -> fineractClient.loanCharges().createOrPayLoanCharge(loanResponse.getLoanId(), request, Map.of()));
        assertThat(failure.getStatus()).as("HTTP status code, response: " + failure.getMessage())
                .isEqualTo(Integer.parseInt(data.get("httpCode")));
        assertThat(failure.getMessage()).as("Error message should contain: " + data.get("errorMessage").trim())
                .contains(data.get("errorMessage").trim());
    }

    @Then("The loan charge has the following amortization configuration:")
    public void verifyLoanChargeAmortization(final DataTable table) {
        final Map<String, String> expected = table.asMaps().getFirst();
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final GetLoansLoanIdResponse loan = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanResponse.getLoanId(), Map.of("associations", "charges")));
        assertThat(loan.getCharges()).as("loan charges").isNotEmpty();
        final GetLoansLoanIdLoanChargeData loanCharge = loan.getCharges().stream()
                .filter(charge -> createdChargeId().equals(charge.getChargeId())).findFirst()
                .orElseThrow(() -> new AssertionError("loan charge for charge id " + createdChargeId() + " not found"));

        assertThat(idOf(loanCharge.getAmortizationPeriodType())).as(PERIOD_TYPE).isEqualTo(cell(expected, PERIOD_TYPE));
        assertThat(loanCharge.getAmortizationDays() == null ? null : String.valueOf(loanCharge.getAmortizationDays())).as(DAYS)
                .isEqualTo(cell(expected, DAYS));
        assertThat(idOf(loanCharge.getAmortizationCalculationType())).as(CALCULATION_TYPE).isEqualTo(cell(expected, CALCULATION_TYPE));
        assertThat(idOf(loanCharge.getAmortizationIncomeType())).as(INCOME_TYPE).isEqualTo(cell(expected, INCOME_TYPE));
    }

    @Then("Loan Charges tab has the amortized charge with the following data:")
    public void verifyAmortizedChargeInChargesTab(final DataTable table) {
        final String chargeName = testContext().get(ChargeAmortizationStepDef.CHARGE_NAME);
        assertThat(chargeName).as("a charge must be created first in this scenario").isNotNull();
        final List<String> chargeNames = testContext().get(ChargeAmortizationStepDef.CHARGE_NAMES);
        final List<List<String>> rows = new ArrayList<>();
        rows.add(table.row(0));
        int nameIndex = 0;
        for (int i = 1; i < table.height(); i++) {
            final List<String> row = new ArrayList<>(table.row(i));
            if (StringUtils.isBlank(row.get(0))) {
                final String resolvedName = chargeNames != null && nameIndex < chargeNames.size() ? chargeNames.get(nameIndex) : chargeName;
                row.set(0, resolvedName);
                nameIndex++;
            }
            rows.add(row);
        }
        // Keep the original table's converter — DataTable.create(rows) alone has none and asLists() fails.
        loanStepDef.loanChargesTabCheck(DataTable.create(rows, table.getTableConverter()));
    }

    @Then("LoanDeferredChargeTransactionCreatedBusinessEvent is created on {string}")
    public void verifyDeferredChargeBusinessEvent(final String date) {
        assertTransactionEventRaised(date, "Deferred Charge", LoanDeferredChargeTransactionCreatedBusinessEvent.class);
    }

    @Then("LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent is created on {string}")
    public void verifyDeferredChargeAmortizationBusinessEvent(final String date) {
        assertTransactionEventRaised(date, "Deferred Charge Amortization",
                LoanDeferredChargeAmortizationTransactionCreatedBusinessEvent.class);
    }

    @Then("LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on {string}")
    public void verifyDeferredChargeAmortizationAdjustmentBusinessEvent(final String date) {
        assertTransactionEventRaised(date, "Deferred Charge Amortization Adjustment",
                LoanDeferredChargeAmortizationAdjustmentTransactionCreatedBusinessEvent.class);
    }

    private <T extends AbstractLoanTransactionEvent> void assertTransactionEventRaised(final String date, final String transactionTypeValue,
            final Class<T> eventClass) {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanCreateResponse.getLoanId();
        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final GetLoansLoanIdTransactions transaction = loanDetailsResponse.getTransactions().stream()
                .filter(t -> date.equals(LoanRequestFactory.FORMATTER.format(t.getDate()))
                        && transactionTypeValue.equals(t.getType().getValue()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(String.format("No %s transaction found on %s", transactionTypeValue, date)));
        eventAssertion.assertEventRaised(eventClass, transaction.getId());
    }

    private void createLoan(final String submittedOnDate, final BigDecimal principal, final boolean includeAmortizedCharge,
            final List<PostLoansDisbursementData> disbursementData, final String specifiedDueDate, final Integer repaymentEvery) {
        createLoan(submittedOnDate, principal, includeAmortizedCharge, disbursementData, specifiedDueDate, repaymentEvery, false, false);
    }

    private void createLoan(final String submittedOnDate, final BigDecimal principal, final boolean includeAmortizedCharge,
            final List<PostLoansDisbursementData> disbursementData, final String specifiedDueDate, final Integer repaymentEvery,
            final boolean withExternalId, final boolean includeBothAmortizedCharges) {
        createLoan(submittedOnDate, principal, includeAmortizedCharge, disbursementData, specifiedDueDate, repaymentEvery, withExternalId,
                includeBothAmortizedCharges, null, BigDecimal.TEN, null, false);
    }

    private void createLoan(final String submittedOnDate, final BigDecimal principal, final boolean includeAmortizedCharge,
            final List<PostLoansDisbursementData> disbursementData, final String specifiedDueDate, final Integer repaymentEvery,
            final boolean withExternalId, final boolean includeBothAmortizedCharges, final Integer numberOfRepayments) {
        createLoan(submittedOnDate, principal, includeAmortizedCharge, disbursementData, specifiedDueDate, repaymentEvery, withExternalId,
                includeBothAmortizedCharges, numberOfRepayments, BigDecimal.TEN, null, false);
    }

    private void createLoan(final String submittedOnDate, final BigDecimal principal, final boolean includeAmortizedCharge,
            final List<PostLoansDisbursementData> disbursementData, final String specifiedDueDate, final Integer repaymentEvery,
            final boolean withExternalId, final boolean includeBothAmortizedCharges, final Integer numberOfRepayments,
            final BigDecimal chargeAmount, final BigDecimal annualInterest, final boolean monthlyRepayments) {
        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final boolean cumulative = Boolean.TRUE.equals(testContext().get(LoanProductChargeAmortizationStepDef.CUMULATIVE_PRODUCT));
        final PostLoansRequest loansRequest = (cumulative ? loanRequestFactory.defaultLoansRequest(clientResponse.getClientId())
                : loanRequestFactory.defaultProgressiveLoansRequest(clientResponse.getClientId())).productId(createdProductId())
                .submittedOnDate(submittedOnDate).expectedDisbursementDate(submittedOnDate).principal(principal);
        if (annualInterest != null) {
            loansRequest.interestRatePerPeriod(annualInterest);
        }
        if (monthlyRepayments && numberOfRepayments != null) {
            loansRequest.numberOfRepayments(numberOfRepayments).repaymentEvery(1)
                    .repaymentFrequencyType(RepaymentFrequencyType.MONTHS.value).loanTermFrequency(numberOfRepayments)
                    .loanTermFrequencyType(LoanTermFrequencyType.MONTHS.value);
        } else if (numberOfRepayments != null && repaymentEvery != null) {
            loansRequest.numberOfRepayments(numberOfRepayments).repaymentEvery(repaymentEvery)
                    .loanTermFrequency(numberOfRepayments * repaymentEvery);
        } else if (repaymentEvery != null) {
            loansRequest.repaymentEvery(repaymentEvery).loanTermFrequency(repaymentEvery);
        }
        if (withExternalId) {
            loansRequest.externalId(UUID.randomUUID().toString());
        }
        if (includeBothAmortizedCharges) {
            final List<Long> chargeIds = testContext().get(ChargeAmortizationStepDef.CHARGE_IDS);
            assertThat(chargeIds).as("two amortized charges must be created first in this scenario").isNotNull()
                    .hasSizeGreaterThanOrEqualTo(2);
            loansRequest.charges(chargeIds.stream()
                    .map(chargeId -> new PostLoansRequestChargeData().chargeId(chargeId).amount(BigDecimal.TEN)).toList());
        } else if (includeAmortizedCharge) {
            final PostLoansRequestChargeData charge = new PostLoansRequestChargeData().chargeId(createdChargeId()).amount(chargeAmount);
            if (specifiedDueDate != null) {
                charge.dueDate(specifiedDueDate);
            }
            loansRequest.charges(List.of(charge));
        }
        if (disbursementData != null) {
            loansRequest.disbursementData(disbursementData);
        }
        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
    }

    private void addCharge(final String dueDate) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final PostLoansLoanIdChargesResponse response = ok(
                () -> fineractClient.loanCharges().createOrPayLoanCharge(loanResponse.getLoanId(), chargeRequest(dueDate), Map.of()));
        testContext().set(LOAN_CHARGE_ID, Long.valueOf(response.getResourceId()));
    }

    /**
     * Prefer the id from an explicit add-charge step; otherwise resolve the loan charge created from the amortized
     * charge definition (e.g. DOWN_PAYMENT attached on loan submit).
     */
    private Long amortizedLoanChargeIdDueOn(final Long loanId, final String dueDate) {
        final Long chargeDefinitionId = createdChargeId();
        final GetLoansLoanIdResponse loan = ok(() -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("associations", "charges")));
        return loan.getCharges().stream().filter(c -> chargeDefinitionId.equals(c.getChargeId()))
                .filter(c -> dueDate.equals(LoanRequestFactory.FORMATTER.format(c.getDueDate()))).map(GetLoansLoanIdLoanChargeData::getId)
                .findFirst().orElseThrow(() -> new AssertionError(
                        "loan charge for charge definition id " + chargeDefinitionId + " due on " + dueDate + " not found"));
    }

    private Long resolvedLoanChargeId(final Long loanId) {
        final Long loanChargeId = testContext().get(LOAN_CHARGE_ID);
        if (loanChargeId != null) {
            return loanChargeId;
        }
        final Long chargeDefinitionId = createdChargeId();
        final GetLoansLoanIdResponse loan = ok(() -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("associations", "charges")));
        assertThat(loan.getCharges()).as("loan charges").isNotEmpty();
        final Long resolved = loan.getCharges().stream().filter(c -> chargeDefinitionId.equals(c.getChargeId())).findFirst()
                .map(GetLoansLoanIdLoanChargeData::getId)
                .orElseThrow(() -> new AssertionError("loan charge for charge definition id " + chargeDefinitionId + " not found"));
        testContext().set(LOAN_CHARGE_ID, resolved);
        return resolved;
    }

    private PostLoansLoanIdChargesRequest chargeRequest(final String dueDate) {
        return LoanChargeRequestFactory.defaultLoanChargeRequest().chargeId(createdChargeId()).dueDate(dueDate).amount(10.0);
    }

    private Long createdProductId() {
        final Long productId = testContext().get(PRODUCT_ID);
        assertThat(productId).as("a loan product must be created first in this scenario").isNotNull();
        return productId;
    }

    private Long createdChargeId() {
        final Long chargeId = testContext().get(ChargeAmortizationStepDef.CHARGE_ID);
        assertThat(chargeId).as("a charge must be created first in this scenario").isNotNull();
        return chargeId;
    }

    private static String idOf(final StringEnumOptionData option) {
        return option == null ? null : option.getId();
    }

    private static String cell(final Map<String, String> data, final String column) {
        final String value = data.get(column);
        return StringUtils.isBlank(value) ? null : value.trim();
    }
}
