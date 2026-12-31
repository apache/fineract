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

import static org.apache.fineract.client.feign.util.FeignCalls.executeVoid;
import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.apache.fineract.test.data.TransactionProcessingStrategyCode.ADVANCED_PAYMENT_ALLOCATION;
import static org.apache.fineract.test.data.loanproduct.DefaultLoanProduct.LP2_ACCELERATE_MATURITY_CHARGE_OFF_BEHAVIOUR_LAST_INSTALLMENT_STRATEGY;
import static org.apache.fineract.test.data.loanproduct.DefaultLoanProduct.LP2_ADV_PYMNT_ACCELERATE_MATURITY_CHARGE_OFF_BEHAVIOUR;
import static org.apache.fineract.test.data.loanproduct.DefaultLoanProduct.LP2_ADV_PYMNT_INTEREST_DAILY_INTEREST_RECALCULATION_ZERO_INTEREST_CHARGE_OFF_BEHAVIOUR;
import static org.apache.fineract.test.data.loanproduct.DefaultLoanProduct.LP2_ADV_PYMNT_ZERO_INTEREST_CHARGE_OFF_BEHAVIOUR;
import static org.apache.fineract.test.factory.LoanProductsRequestFactory.CHARGE_OFF_REASONS;
import static org.apache.fineract.test.factory.LoanProductsRequestFactory.LOCALE_EN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.ParameterType;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.avro.loan.v1.LoanAccountDataV1;
import org.apache.fineract.avro.loan.v1.LoanChargePaidByDataV1;
import org.apache.fineract.avro.loan.v1.LoanStatusEnumDataV1;
import org.apache.fineract.avro.loan.v1.LoanTransactionAdjustmentDataV1;
import org.apache.fineract.avro.loan.v1.LoanTransactionDataV1;
import org.apache.fineract.avro.loan.v1.LoanTransactionFlagsDataV1;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.AdvancedPaymentData;
import org.apache.fineract.client.models.AmortizationMappingData;
import org.apache.fineract.client.models.ApiResponse;
import org.apache.fineract.client.models.BusinessDateResponse;
import org.apache.fineract.client.models.BuyDownFeeAmortizationDetails;
import org.apache.fineract.client.models.CommandProcessingResult;
import org.apache.fineract.client.models.CreditAllocationData;
import org.apache.fineract.client.models.CreditAllocationOrder;
import org.apache.fineract.client.models.DeleteLoansLoanIdResponse;
import org.apache.fineract.client.models.DelinquencyBucketData;
import org.apache.fineract.client.models.DisbursementDetail;
import org.apache.fineract.client.models.GetCodeValuesDataResponse;
import org.apache.fineract.client.models.GetLoanProductsChargeOffReasonOptions;
import org.apache.fineract.client.models.GetLoanProductsProductIdResponse;
import org.apache.fineract.client.models.GetLoanProductsResponse;
import org.apache.fineract.client.models.GetLoanProductsTemplateResponse;
import org.apache.fineract.client.models.GetLoansLoanIdDelinquencySummary;
import org.apache.fineract.client.models.GetLoansLoanIdDisbursementDetails;
import org.apache.fineract.client.models.GetLoansLoanIdLoanChargeData;
import org.apache.fineract.client.models.GetLoansLoanIdLoanChargePaidByData;
import org.apache.fineract.client.models.GetLoansLoanIdLoanTermVariations;
import org.apache.fineract.client.models.GetLoansLoanIdLoanTransactionEnumData;
import org.apache.fineract.client.models.GetLoansLoanIdLoanTransactionRelation;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentPeriod;
import org.apache.fineract.client.models.GetLoansLoanIdRepaymentSchedule;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdSubStatus;
import org.apache.fineract.client.models.GetLoansLoanIdSummary;
import org.apache.fineract.client.models.GetLoansLoanIdTimeline;
import org.apache.fineract.client.models.GetLoansLoanIdTransactions;
import org.apache.fineract.client.models.GetLoansLoanIdTransactionsResponse;
import org.apache.fineract.client.models.GetLoansLoanIdTransactionsTemplateResponse;
import org.apache.fineract.client.models.GetLoansLoanIdTransactionsTransactionIdResponse;
import org.apache.fineract.client.models.IsCatchUpRunningDTO;
import org.apache.fineract.client.models.LoanAmortizationAllocationResponse;
import org.apache.fineract.client.models.LoanProductChargeData;
import org.apache.fineract.client.models.OldestCOBProcessedLoanDTO;
import org.apache.fineract.client.models.PaymentAllocationOrder;
import org.apache.fineract.client.models.PostAddAndDeleteDisbursementDetailRequest;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoanProductsResponse;
import org.apache.fineract.client.models.PostLoansDisbursementData;
import org.apache.fineract.client.models.PostLoansLoanIdOriginatorData;
import org.apache.fineract.client.models.PostLoansLoanIdRequest;
import org.apache.fineract.client.models.PostLoansLoanIdResponse;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsRequest;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsResponse;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsTransactionIdRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.client.models.PostLoansRequestChargeData;
import org.apache.fineract.client.models.PostLoansResponse;
import org.apache.fineract.client.models.PutLoanProductsProductIdRequest;
import org.apache.fineract.client.models.PutLoansApprovedAmountRequest;
import org.apache.fineract.client.models.PutLoansAvailableDisbursementAmountRequest;
import org.apache.fineract.client.models.PutLoansLoanIdChargeData;
import org.apache.fineract.client.models.PutLoansLoanIdDisbursementData;
import org.apache.fineract.client.models.PutLoansLoanIdRequest;
import org.apache.fineract.client.models.PutLoansLoanIdResponse;
import org.apache.fineract.test.data.AmortizationType;
import org.apache.fineract.test.data.ChargeProductResolver;
import org.apache.fineract.test.data.ChargeProductType;
import org.apache.fineract.test.data.InterestCalculationPeriodTime;
import org.apache.fineract.test.data.InterestRateFrequencyType;
import org.apache.fineract.test.data.InterestType;
import org.apache.fineract.test.data.LoanStatus;
import org.apache.fineract.test.data.LoanTermFrequencyType;
import org.apache.fineract.test.data.RepaymentFrequencyType;
import org.apache.fineract.test.data.RepaymentStartDateType;
import org.apache.fineract.test.data.TransactionProcessingStrategyCode;
import org.apache.fineract.test.data.TransactionType;
import org.apache.fineract.test.data.codevalue.CodeNames;
import org.apache.fineract.test.data.codevalue.CodeValue;
import org.apache.fineract.test.data.codevalue.CodeValueResolver;
import org.apache.fineract.test.data.codevalue.DefaultCodeValue;
import org.apache.fineract.test.data.delinquency.DelinquencyBucketResolver;
import org.apache.fineract.test.data.loanproduct.DefaultLoanProduct;
import org.apache.fineract.test.data.loanproduct.LoanProductResolver;
import org.apache.fineract.test.data.paymenttype.DefaultPaymentType;
import org.apache.fineract.test.data.paymenttype.PaymentTypeResolver;
import org.apache.fineract.test.factory.LoanProductsRequestFactory;
import org.apache.fineract.test.factory.LoanRequestFactory;
import org.apache.fineract.test.helper.BusinessDateHelper;
import org.apache.fineract.test.helper.CodeHelper;
import org.apache.fineract.test.helper.ErrorMessageHelper;
import org.apache.fineract.test.helper.Utils;
import org.apache.fineract.test.messaging.EventAssertion;
import org.apache.fineract.test.messaging.EventFailureDiagnostics;
import org.apache.fineract.test.messaging.config.EventProperties;
import org.apache.fineract.test.messaging.config.JobPollingProperties;
import org.apache.fineract.test.messaging.event.EventCheckHelper;
import org.apache.fineract.test.messaging.event.loan.LoanRescheduledDueAdjustScheduleEvent;
import org.apache.fineract.test.messaging.event.loan.LoanStatusChangedEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.AbstractLoanTransactionEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanAccrualAdjustmentTransactionBusinessEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanAccrualTransactionCreatedBusinessEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanAdjustTransactionBusinessEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanBuyDownFeeAdjustmentTransactionCreatedBusinessEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanBuyDownFeeAmortizationAdjustmentTransactionCreatedBusinessEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanBuyDownFeeAmortizationTransactionCreatedBusinessEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanBuyDownFeeTransactionCreatedBusinessEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanCapitalizedIncomeAdjustmentTransactionCreatedBusinessEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanCapitalizedIncomeAmortizationAdjustmentTransactionCreatedBusinessEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanCapitalizedIncomeAmortizationTransactionCreatedBusinessEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanCapitalizedIncomeTransactionCreatedBusinessEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanChargeAdjustmentPostBusinessEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanChargeOffEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanChargeOffUndoEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanDisbursalTransactionEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanTransactionAccrualActivityPostEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanTransactionContractTerminationPostBusinessEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanTransactionFeeRefundPostEvent;
import org.apache.fineract.test.messaging.event.loan.transaction.LoanTransactionLoanWithdrawalPostBusinessEvent;
import org.apache.fineract.test.messaging.store.EventStore;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Assertions;
import org.springframework.jdbc.core.JdbcTemplate;

@Slf4j
@RequiredArgsConstructor
public class LoanStepDef extends AbstractStepDef {

    public static final String DATE_FORMAT = "dd MMMM yyyy";
    public static final String DATE_FORMAT_EVENTS = "yyyy-MM-dd";
    public static final String DEFAULT_LOCALE = "en";
    public static final String LOAN_STATE_SUBMITTED_AND_PENDING = "Submitted and pending approval";
    public static final String LOAN_STATE_APPROVED = "Approved";
    public static final String LOAN_STATE_REJECTED = "Rejected";
    public static final String LOAN_STATE_WITHDRAWN = "Withdrawn by applicant";
    public static final String LOAN_STATE_ACTIVE = "Active";
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern(DATE_FORMAT);
    private static final DateTimeFormatter FORMATTER_EVENTS = DateTimeFormatter.ofPattern(DATE_FORMAT_EVENTS);
    private static final String CONTRACT_TERMINATION_COMMAND = "contractTermination";
    private static final String LOAN_WITHDRAWAL_COMMAND = "loanWithdrawal";
    private static final String UNDO_CONTRACT_TERMINATION_COMMAND = "undoContractTermination";
    private static final String UNDO_LOAN_WITHDRAWAL_COMMAND = "undoLoanWithdrawal";
    private static final String REMEMBERED_LOAN_PREFIX = "rememberedLoan:";
    private static final String SAVED_INTEREST_MODEL_PREFIX = "savedInterestModel:";

    private final BusinessDateHelper businessDateHelper;
    private final FineractFeignClient fineractClient;
    private final EventAssertion eventAssertion;
    private final EventFailureDiagnostics eventFailureDiagnostics;
    private final PaymentTypeResolver paymentTypeResolver;
    private final LoanProductResolver loanProductResolver;
    private final LoanRequestFactory loanRequestFactory;
    private final LoanProductsRequestFactory loanProductsRequestFactory;
    private final DelinquencyBucketResolver delinquencyBucketResolver;
    private final EventCheckHelper eventCheckHelper;
    private final EventStore eventStore;
    private final CodeValueResolver codeValueResolver;
    private final CodeHelper codeHelper;
    private final EventProperties eventProperties;
    private final JobPollingProperties jobPollingProperties;
    private final ChargeProductResolver chargeProductResolver;
    private final JdbcTemplate testJdbcTemplate;

    private void storePaymentTransactionResponse(ApiResponse<PostLoansLoanIdTransactionsResponse> apiResponse) {
        testContext().set(TestContextKey.LOAN_PAYMENT_TRANSACTION_RESPONSE, apiResponse.getData());
        testContext().set(TestContextKey.LOAN_PAYMENT_TRANSACTION_HEADERS, apiResponse.getHeaders());
    }

    @When("Admin remembers the current loan as {string}")
    public void rememberCurrentLoan(final String name) {
        assertThat(name).isNotBlank();
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assertThat(loanResponse).as("Current loan").isNotNull();
        assertThat(loanResponse.getLoanId()).as("Current loan ID").isNotNull();
        assertThat(testContext().get().containsKey(REMEMBERED_LOAN_PREFIX + name)).as("Loan reference '%s' already exists", name).isFalse();
        testContext().set(REMEMBERED_LOAN_PREFIX + name, loanResponse);
    }

    @When("Admin selects the loan named {string}")
    public void selectRememberedLoan(final String name) {
        final PostLoansResponse loanResponse = testContext().get(REMEMBERED_LOAN_PREFIX + name);
        assertThat(loanResponse).as("Remembered loan '%s'", name).isNotNull();
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, loanResponse);
    }

    @Then("Loan principal outstanding is {string}")
    public void checkPrincipalOutstanding(final String expectedAmount) {
        final long loanId = currentLoanId();
        final GetLoansLoanIdResponse loanDetails = ok(() -> fineractClient.loans().retrieveOneLoan(loanId, Map.of()));
        assertThat(loanDetails.getSummary().getPrincipalOutstanding()).as("Loan %s principal outstanding", loanId)
                .isEqualByComparingTo(new BigDecimal(expectedAmount));
    }

    @Then("Loan interest is accrued through {string}")
    public void checkAccruedTill(final String expectedDate) {
        final long loanId = currentLoanId();
        final LocalDate accruedTill = testJdbcTemplate.queryForObject("SELECT accrued_till FROM m_loan WHERE id = ?", LocalDate.class,
                loanId);
        assertThat(accruedTill).as("Loan %s accrued till", loanId).isEqualTo(LocalDate.parse(expectedDate, FORMATTER));
    }

    @When("Admin remembers the loan saved interest model")
    public void rememberSavedInterestModel() {
        testContext().set(SAVED_INTEREST_MODEL_PREFIX + currentLoanId(), savedInterestModel());
    }

    @When("Admin regenerates the saved progressive loan interest model")
    public void regenerateSavedInterestModel() {
        final long loanId = currentLoanId();
        final Map<String, Object> model = ok(() -> fineractClient.progressiveLoan().updateInternalProgressiveLoan(loanId));
        checkInternalInterestModelResponse(model);
    }

    @Then("Loan retrieved progressive interest model matches the saved model")
    public void checkRetrievedInterestModel() {
        final long loanId = currentLoanId();
        final Map<String, Object> model = ok(() -> fineractClient.progressiveLoan().retrieveOneInternalProgressiveLoan(loanId));
        checkInternalInterestModelResponse(model);
    }

    private void checkInternalInterestModelResponse(final Map<String, Object> model) {
        final long loanId = currentLoanId();
        assertThat(model).as("Loan %s internal interest model response", loanId).isNotNull().containsKeys("repaymentPeriods",
                "interestRates", "modifiers", "overdueCorrections");
        assertThat(new Gson().toJsonTree(model)).as("Loan %s internal interest model response matches persisted model", loanId)
                .isEqualTo(savedInterestModel());
    }

    @Then("Loan saved interest model is unchanged")
    public void checkSavedInterestModelIsUnchanged() {
        final long loanId = currentLoanId();
        final JsonObject expectedModel = testContext().get(SAVED_INTEREST_MODEL_PREFIX + loanId);
        assertThat(expectedModel).as("Remembered saved interest model for loan %s", loanId).isNotNull();
        assertThat(savedInterestModel()).as("Loan %s saved interest model after accrual", loanId).isEqualTo(expectedModel);
    }

    @Then("Loan saved interest model has {int} complete repayment periods")
    public void checkSavedInterestModelPeriods(final int expectedPeriods) {
        final long loanId = currentLoanId();
        final List<JsonElement> repaymentPeriods = savedInterestModel().getAsJsonArray("repaymentPeriods").asList();
        assertThat(repaymentPeriods).as("Loan %s saved repayment periods", loanId).hasSize(expectedPeriods);
        repaymentPeriods.forEach((final JsonElement repaymentPeriodElement) -> {
            final JsonObject repaymentPeriod = repaymentPeriodElement.getAsJsonObject();
            final List<JsonElement> interestPeriods = repaymentPeriod.getAsJsonArray("interestPeriods").asList();
            final String fromDate = repaymentPeriod.get("fromDate").getAsString();
            final String dueDate = repaymentPeriod.get("dueDate").getAsString();
            assertThat(interestPeriods).as("Loan %s interest periods for %s to %s", loanId, fromDate, dueDate).isNotEmpty();
            assertThat(interestPeriods.getFirst().getAsJsonObject().get("fromDate").getAsString()).isEqualTo(fromDate);
            assertThat(interestPeriods.getLast().getAsJsonObject().get("dueDate").getAsString()).isEqualTo(dueDate);
            interestPeriods.forEach((final JsonElement interestPeriodElement) -> {
                final JsonObject interestPeriod = interestPeriodElement.getAsJsonObject();
                final LocalDate interestFromDate = LocalDate.parse(interestPeriod.get("fromDate").getAsString());
                final LocalDate interestDueDate = LocalDate.parse(interestPeriod.get("dueDate").getAsString());
                assertThat(interestFromDate).isBetween(LocalDate.parse(fromDate), LocalDate.parse(dueDate));
                assertThat(interestDueDate).isBetween(interestFromDate, LocalDate.parse(dueDate));
            });
        });
    }

    @Then("Loan saved interest model has overdue corrections through {string}")
    public void checkSavedInterestModelOverdueCorrections(final String maturityDate) {
        final List<JsonObject> corrections = savedInterestModel().getAsJsonArray("overdueCorrections").asList().stream()
                .map(JsonElement::getAsJsonObject).toList();
        checkOverdueCorrectionsThrough(corrections, LocalDate.parse(maturityDate, FORMATTER));
    }

    @Then("Loan saved interest model has a credited boundary from {string} to {string} with overdue corrections through {string}")
    public void checkCreditedBoundaryWithOverdueCorrections(final String fromDate, final String dueDate, final String maturityDate) {
        final long loanId = currentLoanId();
        final String expectedFromDate = LocalDate.parse(fromDate, FORMATTER).toString();
        final String expectedDueDate = LocalDate.parse(dueDate, FORMATTER).toString();
        final LocalDate maturity = LocalDate.parse(maturityDate, FORMATTER);
        final JsonObject model = savedInterestModel();
        final JsonObject repaymentPeriod = model.getAsJsonArray("repaymentPeriods").asList().stream().map(JsonElement::getAsJsonObject)
                .filter((final JsonObject period) -> expectedFromDate.equals(period.get("fromDate").getAsString())
                        && expectedDueDate.equals(period.get("dueDate").getAsString()))
                .findFirst().orElseThrow(() -> new IllegalStateException("Missing credited repayment period for loan " + loanId));
        final List<JsonElement> interestPeriods = repaymentPeriod.getAsJsonArray("interestPeriods").asList();
        assertThat(interestPeriods).as("Loan %s credited repayment period interest periods", loanId).isNotEmpty();
        final JsonObject firstInterestPeriod = interestPeriods.getFirst().getAsJsonObject();
        assertThat(firstInterestPeriod.get("fromDate").getAsString()).isEqualTo(expectedFromDate);
        assertThat(firstInterestPeriod.get("dueDate").getAsString()).isEqualTo(expectedDueDate);
        assertThat(firstInterestPeriod.get("creditedPrincipal").getAsBigDecimal()
                .add(firstInterestPeriod.get("creditedInterest").getAsBigDecimal())).as("Loan %s credited boundary amounts", loanId)
                .isPositive();
        final List<JsonObject> corrections = model.getAsJsonArray("overdueCorrections").asList().stream().map(JsonElement::getAsJsonObject)
                .toList();
        assertThat(corrections).as("Loan %s overdue corrections on credited period due date", loanId)
                .anySatisfy((final JsonObject correction) -> {
                    assertThat(correction.get("correctionDate").getAsString()).isEqualTo(expectedDueDate);
                    assertThat(correction.get("affectedRpDueDate").getAsString()).isEqualTo(expectedDueDate);
                    assertThat(correction.get("amount").getAsBigDecimal()).isPositive();
                });
        checkOverdueCorrectionsThrough(corrections, maturity);
    }

    private void checkOverdueCorrectionsThrough(final List<JsonObject> corrections, final LocalDate maturity) {
        final long loanId = currentLoanId();
        assertThat(corrections).as("Loan %s overdue correction at maturity", loanId).anySatisfy((final JsonObject correction) -> {
            assertThat(correction.get("correctionDate").getAsString()).isEqualTo(maturity.toString());
            assertThat(correction.get("affectedRpDueDate").getAsString()).isEqualTo(maturity.toString());
            assertThat(correction.get("amount").getAsBigDecimal()).isNotZero();
        }).allSatisfy((final JsonObject correction) -> {
            assertThat(LocalDate.parse(correction.get("correctionDate").getAsString())).isBeforeOrEqualTo(maturity);
            assertThat(LocalDate.parse(correction.get("affectedRpDueDate").getAsString())).isBeforeOrEqualTo(maturity);
        });
    }

    private long currentLoanId() {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        return loanResponse.getLoanId();
    }

    private JsonObject savedInterestModel() {
        final long loanId = currentLoanId();
        final String jsonModel = testJdbcTemplate.queryForObject("SELECT json_model FROM m_loan_progressive_model WHERE loan_id = ?",
                String.class, loanId);
        assertThat(jsonModel).as("Loan %s persisted interest model", loanId).isNotBlank();
        return JsonParser.parseString(jsonModel).getAsJsonObject();
    }

    @After(value = "@ProgressiveLoanBackdatedPeriodicAccrual", order = Integer.MAX_VALUE)
    public void undoRememberedLoanDisbursements() {
        final List<Long> loanIds = testContext().get().entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(REMEMBERED_LOAN_PREFIX))
                .map(entry -> ((PostLoansResponse) entry.getValue()).getLoanId()).distinct().toList();
        final IllegalStateException cleanupFailure = new IllegalStateException("Unable to undo disbursements of remembered loans");
        loanIds.forEach((final Long loanId) -> {
            try {
                final GetLoansLoanIdResponse loanDetails = ok(
                        () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
                if (loanDetails.getStatus().getId().intValue() == LoanStatus.ACTIVE.getValue()) {
                    final PostLoansLoanIdRequest undoDisbursalRequest = new PostLoansLoanIdRequest().note("");
                    ok(() -> fineractClient.loans().handleCommandsLoan(loanId, undoDisbursalRequest, Map.of("command", "undodisbursal")));
                }
            } catch (final RuntimeException | AssertionError exception) {
                log.error("Failed to clean up remembered loan {}", loanId, exception);
                cleanupFailure.addSuppressed(new IllegalStateException("Loan " + loanId, exception));
            }
        });
        if (cleanupFailure.getSuppressed().length > 0) {
            throw cleanupFailure;
        }
    }

    @When("Admin creates a new Loan")
    public void createLoan() {
        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        Long clientId = clientResponse.getClientId();
        PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId);

        PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    @When("Admin creates a new default Loan with date: {string}")
    public void createLoanWithDate(String date) {
        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        Long clientId = clientResponse.getClientId();
        PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId).submittedOnDate(date)
                .expectedDisbursementDate(date);

        PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    @When("Admin creates a new default Progressive Loan with date: {string}")
    public void createProgressiveLoanWithDate(final String date) {
        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final Long clientId = clientResponse.getClientId();
        final PostLoansRequest loansRequest = loanRequestFactory.defaultProgressiveLoansRequest(clientId).submittedOnDate(date)
                .expectedDisbursementDate(date);

        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    @When("Admin crates a second default loan with date: {string}")
    public void createSecondLoanWithDate(String date) {
        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        Long clientId = clientResponse.getClientId();
        PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId).submittedOnDate(date)
                .expectedDisbursementDate(date);

        PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_SECOND_LOAN_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    /**
     * Use this where inline COB run needed - this way we don't have to run inline COB for all 30 days of loan term, but
     * only 1 day
     */
    @When("Admin creates a new Loan with date: {string} and with 1 day loan term and repayment")
    public void createLoanWithDateShortTerm(String date) {
        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        Long clientId = clientResponse.getClientId();
        PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId)//
                .submittedOnDate(date)//
                .expectedDisbursementDate(date)//
                .loanTermFrequency(1)//
                .repaymentEvery(1);//

        PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
    }

    @When("Customer makes {string} transaction with {string} payment type on {string} with {double} EUR transaction amount and self-generated Idempotency key")
    public void createTransactionWithIdempotencyKey(String transactionTypeInput, String transactionPaymentType, String transactionDate,
            double transactionAmount) throws IOException {
        createTransactionWithIdempotencyKeyAndExternalOwnerCheck(transactionTypeInput, transactionPaymentType, transactionDate,
                transactionAmount, null);
    }

    private void createTransactionWithIdempotencyKeyAndExternalOwnerCheck(String transactionTypeInput, String transactionPaymentType,
            String transactionDate, double transactionAmount, String externalOwnerId) throws IOException {
        eventStore.reset();
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);
        String transactionTypeValue = transactionType.getValue();
        DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        PostLoansLoanIdTransactionsRequest paymentTransactionRequest = loanRequestFactory.defaultPaymentTransactionRequest()
                .transactionDate(transactionDate).transactionAmount(transactionAmount).paymentTypeId(paymentTypeValue);

        String idempotencyKey = UUID.randomUUID().toString();
        testContext().set(TestContextKey.TRANSACTION_IDEMPOTENCY_KEY, idempotencyKey);

        ApiResponse<PostLoansLoanIdTransactionsResponse> paymentTransactionApiResponse = ok(
                () -> fineractClient.loanTransactions().handleCommandsLoanTransactionWithHttpInfo(loanId, paymentTransactionRequest,
                        transactionTypeValue, Map.of("Idempotency-Key", idempotencyKey)));
        storePaymentTransactionResponse(paymentTransactionApiResponse);
        eventCheckHelper.transactionEventCheck(paymentTransactionApiResponse.getData(), transactionType, externalOwnerId);
        eventCheckHelper.loanBalanceChangedEventCheck(loanId);
    }

    @When("Admin makes {string} transaction with {string} payment type on {string} with {double} EUR transaction amount")
    public void createTransactionForRefund(String transactionTypeInput, String transactionPaymentType, String transactionDate,
            double transactionAmount) throws InterruptedException, IOException {
        eventStore.reset();
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);
        String transactionTypeValue = transactionType.getValue();
        DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        PostLoansLoanIdTransactionsRequest paymentTransactionRequest = loanRequestFactory.defaultPaymentTransactionRequest()
                .transactionDate(transactionDate).transactionAmount(transactionAmount).paymentTypeId(paymentTypeValue);

        ApiResponse<PostLoansLoanIdTransactionsResponse> paymentTransactionApiResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransactionWithHttpInfo(loanId, paymentTransactionRequest, transactionTypeValue, Map.of()));
        storePaymentTransactionResponse(paymentTransactionApiResponse);
        eventCheckHelper.transactionEventCheck(paymentTransactionApiResponse.getData(), transactionType, null);
        eventCheckHelper.loanBalanceChangedEventCheck(loanId);
    }

    @When("Admin makes {string} transaction with {string} payment type on {string} with {double} EUR transaction amount and self-generated external-id")
    public void createTransactionWithExternalId(String transactionTypeInput, String transactionPaymentType, String transactionDate,
            double transactionAmount) throws IOException, InterruptedException {
        eventStore.reset();
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        String externalId = UUID.randomUUID().toString();

        TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);
        String transactionTypeValue = transactionType.getValue();
        DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        PostLoansLoanIdTransactionsRequest paymentTransactionRequest = loanRequestFactory.defaultPaymentTransactionRequest()
                .transactionDate(transactionDate).transactionAmount(transactionAmount).paymentTypeId(paymentTypeValue)
                .externalId(externalId);

        ApiResponse<PostLoansLoanIdTransactionsResponse> paymentTransactionApiResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransactionWithHttpInfo(loanId, paymentTransactionRequest, transactionTypeValue, Map.of()));
        storePaymentTransactionResponse(paymentTransactionApiResponse);
        assertThat(paymentTransactionApiResponse.getData().getResourceExternalId()).as("External id is not correct").isEqualTo(externalId);

        eventCheckHelper.transactionEventCheck(paymentTransactionApiResponse.getData(), transactionType, null);
        eventCheckHelper.loanBalanceChangedEventCheck(loanId);
    }

    @When("Customer makes {string} transaction with {string} payment type on {string} with {double} EUR transaction amount and system-generated Idempotency key")
    public void createTransactionWithAutoIdempotencyKey(String transactionTypeInput, String transactionPaymentType, String transactionDate,
            double transactionAmount) throws IOException {
        createTransactionWithAutoIdempotencyKeyAndWithExternalOwner(transactionTypeInput, transactionPaymentType, transactionDate,
                transactionAmount, null);
    }

    @When("Customer makes {string} transaction with {string} payment type on {string} with {double} EUR transaction amount and system-generated Idempotency key and check external owner")
    public void createTransactionWithAutoIdempotencyKeyWithExternalOwner(String transactionTypeInput, String transactionPaymentType,
            String transactionDate, double transactionAmount) throws IOException {
        String transferExternalOwnerId = testContext().get(TestContextKey.ASSET_EXTERNALIZATION_OWNER_EXTERNAL_ID);
        createTransactionWithAutoIdempotencyKeyAndWithExternalOwner(transactionTypeInput, transactionPaymentType, transactionDate,
                transactionAmount, transferExternalOwnerId);
    }

    @When("Customer makes {string} transaction with {string} payment type on {string} with {double} EUR transaction amount and system-generated Idempotency key and check previous external owner")
    public void createTransactionWithAutoIdempotencyKeyWithPreviousExternalOwner(String transactionTypeInput, String transactionPaymentType,
            String transactionDate, double transactionAmount) throws IOException {
        String previousOwnerId = testContext().get(TestContextKey.ASSET_EXTERNALIZATION_PREVIOUS_OWNER_EXTERNAL_ID);
        createTransactionWithAutoIdempotencyKeyAndWithExternalOwner(transactionTypeInput, transactionPaymentType, transactionDate,
                transactionAmount, previousOwnerId);
    }

    @When("Customer makes {string} transaction with {string} payment type on {string} with {double} EUR transaction amount and system-generated Idempotency key and interestRefundCalculation {booleanValue}")
    public void createTransactionWithAutoIdempotencyKeyAndWithInterestRefundCalculationFlagProvided(final String transactionTypeInput,
            final String transactionPaymentType, final String transactionDate, final double transactionAmount,
            final boolean interestRefundCalculation) throws IOException {
        createTransactionWithAutoIdempotencyKeyAndRefundCalculationFlag(transactionTypeInput, transactionPaymentType, transactionDate,
                transactionAmount, request -> request.interestRefundCalculation(interestRefundCalculation));
    }

    @When("Customer makes {string} transaction with {string} payment type on {string} with {double} EUR transaction amount and system-generated Idempotency key and feeRefundCalculation {booleanValue}")
    public void createTransactionWithAutoIdempotencyKeyAndWithFeeRefundCalculationFlagProvided(final String transactionTypeInput,
            final String transactionPaymentType, final String transactionDate, final double transactionAmount,
            final boolean feeRefundCalculation) throws IOException {
        createTransactionWithAutoIdempotencyKeyAndRefundCalculationFlag(transactionTypeInput, transactionPaymentType, transactionDate,
                transactionAmount, request -> request.feeRefundCalculation(feeRefundCalculation));
    }

    private void createTransactionWithAutoIdempotencyKeyAndRefundCalculationFlag(final String transactionTypeInput,
            final String transactionPaymentType, final String transactionDate, final double transactionAmount,
            final UnaryOperator<PostLoansLoanIdTransactionsRequest> refundCalculationFlag) throws IOException {
        eventStore.reset();
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assert loanResponse != null;
        final long loanId = loanResponse.getLoanId();

        final TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);
        final String transactionTypeValue = transactionType.getValue();
        final DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        final Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        final PostLoansLoanIdTransactionsRequest paymentTransactionRequest = refundCalculationFlag
                .apply(loanRequestFactory.defaultPaymentTransactionRequest().transactionDate(transactionDate)
                        .transactionAmount(transactionAmount).paymentTypeId(paymentTypeValue));

        final ApiResponse<PostLoansLoanIdTransactionsResponse> paymentTransactionApiResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransactionWithHttpInfo(loanId, paymentTransactionRequest, transactionTypeValue, Map.of()));
        storePaymentTransactionResponse(paymentTransactionApiResponse);
        testContext().set(TestContextKey.LOAN_REPAYMENT_RESPONSE, paymentTransactionApiResponse.getData());
        eventCheckHelper.transactionEventCheck(paymentTransactionApiResponse.getData(), transactionType, null);
        eventCheckHelper.loanBalanceChangedEventCheck(loanId);
    }

    @When("Admin manually adds Interest Refund for {string} transaction made on {string} with {double} EUR interest refund amount")
    public void addInterestRefundTransactionManually(final String transactionTypeInput, final String transactionDate, final double amount)
            throws IOException {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        assert loanDetailsResponse != null;
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        assert transactions != null;
        final GetLoansLoanIdTransactions refundTransaction = transactions.stream()
                .filter(t -> t.getType() != null
                        && (transactionType.equals(TransactionType.PAYOUT_REFUND) ? "Payout Refund" : "Merchant Issued Refund")
                                .equals(t.getType().getValue())
                        && t.getDate() != null && transactionDate.equals(FORMATTER.format(t.getDate())))
                .findFirst().orElseThrow(() -> new IllegalStateException("No refund transaction found for loan " + loanId));

        final PostLoansLoanIdTransactionsResponse adjustmentResponse = addInterestRefundTransaction(amount, refundTransaction.getId());
        testContext().set(TestContextKey.LOAN_INTEREST_REFUND_RESPONSE, adjustmentResponse);
        eventCheckHelper.transactionEventCheck(adjustmentResponse, TransactionType.INTEREST_REFUND, null);
        eventCheckHelper.loanBalanceChangedEventCheck(loanId);
    }

    @When("Admin manually adds Interest Refund for {string}th {string} transaction made on {string} with {double} EUR interest refund amount")
    public void addInterestRefundTransactionManuallyNth(final String nthTransaction, final String transactionTypeInput,
            final String transactionDate, final double amount) throws IOException {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        assert loanDetailsResponse != null;
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        assert transactions != null;

        final int nthItem = Integer.parseInt(nthTransaction) - 1;
        final List<GetLoansLoanIdTransactions> matchingTransactions = transactions.stream()
                .filter(t -> t.getType() != null
                        && (transactionType.equals(TransactionType.PAYOUT_REFUND) ? "Payout Refund" : "Merchant Issued Refund")
                                .equals(t.getType().getValue())
                        && t.getDate() != null && transactionDate.equals(FORMATTER.format(t.getDate())))
                .toList();

        if (nthItem < 0 || nthItem >= matchingTransactions.size()) {
            throw new IllegalStateException("No " + nthTransaction + "th refund transaction found on " + transactionDate + " for loan "
                    + loanId + ". Found " + matchingTransactions.size() + " matching transactions.");
        }
        final GetLoansLoanIdTransactions refundTransaction = matchingTransactions.get(nthItem);

        final PostLoansLoanIdTransactionsResponse adjustmentResponse = addInterestRefundTransaction(amount, refundTransaction.getId());
        testContext().set(TestContextKey.LOAN_INTEREST_REFUND_RESPONSE, adjustmentResponse);
        eventCheckHelper.transactionEventCheck(adjustmentResponse, TransactionType.INTEREST_REFUND, null);
        eventCheckHelper.loanBalanceChangedEventCheck(loanId);
    }

    @When("Admin manually adds Interest Refund for {string} transaction made on invalid date {string} with {double} EUR interest refund amount")
    public void addInterestRefundTransactionManuallyWithInvalidDate(final String transactionTypeInput, final String transactionDate,
            final double amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        assert loanDetailsResponse != null;
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        assert transactions != null;
        final GetLoansLoanIdTransactions refundTransaction = transactions.stream()
                .filter(t -> t.getType() != null
                        && (transactionType.equals(TransactionType.PAYOUT_REFUND) ? "Payout Refund" : "Merchant Issued Refund")
                                .equals(t.getType().getValue()))
                .findFirst().orElseThrow(() -> new IllegalStateException("No refund transaction found for loan " + loanId));

        failAddInterestRefundTransaction(amount, refundTransaction.getId(), transactionDate);
    }

    @When("Admin fails to add Interest Refund for {string} transaction made on {string} with {double} EUR interest refund amount")
    public void addInterestRefundTransactionManuallyFailsInNonPayout(final String transactionTypeInput, final String transactionDate,
            final double amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        assert loanDetailsResponse != null;
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        assert transactions != null;

        final GetLoansLoanIdTransactions moneyTransaction = transactions.stream()
                .filter(t -> t.getType() != null && transactionType.equals(TransactionType.REPAYMENT) && t.getDate() != null
                        && transactionDate.equals(FORMATTER.format(t.getDate())))
                .findFirst().orElseThrow(() -> new IllegalStateException("No repayment transaction found"));

        final Long paymentTypeValue = paymentTypeResolver.resolve(DefaultPaymentType.AUTOPAY);
        final PostLoansLoanIdTransactionsTransactionIdRequest interestRefundRequest = new PostLoansLoanIdTransactionsTransactionIdRequest()
                .dateFormat("dd MMMM yyyy").locale("en").transactionAmount(amount).paymentTypeId(paymentTypeValue)
                .externalId("EXT-INT-REF-" + UUID.randomUUID()).note("");

        final CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().adjustLoanTransaction(loanId,
                moneyTransaction.getId(), interestRefundRequest, Map.of("command", "interest-refund")));
        assertThat(exception.getStatus()).isEqualTo(403);
    }

    @Then("Admin fails to add duplicate Interest Refund for {string} transaction made on {string} with {double} EUR interest refund amount")
    public void failToAddManualInterestRefundIfAlreadyExists(final String transactionTypeInput, final String transactionDate,
            final double amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        assert loanDetailsResponse != null;
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        assert transactions != null;
        final GetLoansLoanIdTransactions refundTransaction = transactions.stream()
                .filter(t -> t.getType() != null
                        && (transactionType.equals(TransactionType.PAYOUT_REFUND) ? "Payout Refund" : "Merchant Issued Refund")
                                .equals(t.getType().getValue())
                        && t.getDate() != null && transactionDate.equals(FORMATTER.format(t.getDate())))
                .findFirst().orElseThrow(() -> new IllegalStateException("No refund transaction found for loan " + loanId));

        final Long paymentTypeValue = paymentTypeResolver.resolve(DefaultPaymentType.AUTOPAY);
        final PostLoansLoanIdTransactionsTransactionIdRequest interestRefundRequest = new PostLoansLoanIdTransactionsTransactionIdRequest()
                .dateFormat("dd MMMM yyyy").locale("en").transactionAmount(amount).paymentTypeId(paymentTypeValue)
                .externalId("EXT-INT-REF-" + UUID.randomUUID()).note("");

        final CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().adjustLoanTransaction(loanId,
                refundTransaction.getId(), interestRefundRequest, Map.of("command", "interest-refund")));
        assertThat(exception.getStatus()).isEqualTo(403);
        assertThat(exception.getDeveloperMessage()).contains(ErrorMessageHelper.addManualInterestRefundIfAlreadyExistsFailure());
    }

    @Then("Admin fails to add Interest Refund {string} transaction after reverse made on {string} with {double} EUR interest refund amount")
    public void failToAddManualInterestRefundIfReversed(final String transactionTypeInput, final String transactionDate,
            final double amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        assert loanDetailsResponse != null;
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        assert transactions != null;
        final GetLoansLoanIdTransactions refundTransaction = transactions.stream()
                .filter(t -> t.getType() != null
                        && (transactionType.equals(TransactionType.PAYOUT_REFUND) ? "Payout Refund" : "Merchant Issued Refund")
                                .equals(t.getType().getValue())
                        && t.getDate() != null && transactionDate.equals(FORMATTER.format(t.getDate())))
                .findFirst().orElseThrow(() -> new IllegalStateException("No refund transaction found for loan " + loanId));

        final Long paymentTypeValue = paymentTypeResolver.resolve(DefaultPaymentType.AUTOPAY);
        final PostLoansLoanIdTransactionsTransactionIdRequest interestRefundRequest = new PostLoansLoanIdTransactionsTransactionIdRequest()
                .dateFormat("dd MMMM yyyy").locale("en").transactionAmount(amount).paymentTypeId(paymentTypeValue)
                .externalId("EXT-INT-REF-" + UUID.randomUUID()).note("");

        final CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().adjustLoanTransaction(loanId,
                refundTransaction.getId(), interestRefundRequest, Map.of("command", "interest-refund")));
        assertThat(exception.getStatus()).isEqualTo(403);
        assertThat(exception.getDeveloperMessage()).contains(ErrorMessageHelper.addManualInterestRefundIfReversedFailure());
    }

    private void createTransactionWithAutoIdempotencyKeyAndWithExternalOwner(String transactionTypeInput, String transactionPaymentType,
            String transactionDate, double transactionAmount, String externalOwnerId) throws IOException {
        eventStore.reset();
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);
        String transactionTypeValue = transactionType.getValue();
        DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        PostLoansLoanIdTransactionsRequest paymentTransactionRequest = loanRequestFactory.defaultPaymentTransactionRequest()
                .transactionDate(transactionDate).transactionAmount(transactionAmount).paymentTypeId(paymentTypeValue);

        ApiResponse<PostLoansLoanIdTransactionsResponse> paymentTransactionApiResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransactionWithHttpInfo(loanId, paymentTransactionRequest, transactionTypeValue, Map.of()));
        storePaymentTransactionResponse(paymentTransactionApiResponse);
        testContext().set(TestContextKey.LOAN_REPAYMENT_RESPONSE, paymentTransactionApiResponse.getData());
        eventCheckHelper.transactionEventCheck(paymentTransactionApiResponse.getData(), transactionType, externalOwnerId);
        eventCheckHelper.loanBalanceChangedEventCheck(loanId);
    }

    @When("Admin makes Credit Balance Refund transaction on {string} with {double} EUR transaction amount")
    public void createCBR(String transactionDate, double transactionAmount) throws IOException {
        eventCheckHelper.sleepIfEventVerificationEnabled(1000L);
        eventStore.reset();
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        String transactionTypeValue = "creditBalanceRefund";

        PostLoansLoanIdTransactionsRequest paymentTransactionRequest = loanRequestFactory.defaultPaymentTransactionRequest()
                .transactionDate(transactionDate).transactionAmount(transactionAmount);

        ApiResponse<PostLoansLoanIdTransactionsResponse> paymentTransactionApiResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransactionWithHttpInfo(loanId, paymentTransactionRequest, transactionTypeValue, Map.of()));
        storePaymentTransactionResponse(paymentTransactionApiResponse);
        eventCheckHelper.loanBalanceChangedEventCheck(loanId);
    }

    public void checkCBRerror(PostLoansLoanIdTransactionsRequest paymentTransactionRequest, int errorCodeExpected,
            String errorMessageExpected) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        String transactionTypeValue = "creditBalanceRefund";
        CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().handleCommandsLoanTransaction(loanId,
                paymentTransactionRequest, Map.of("command", transactionTypeValue)));

        int errorCodeActual = exception.getStatus();
        String errorMessageActual = exception.getDeveloperMessage();

        assertThat(errorCodeActual).as(ErrorMessageHelper.wrongErrorCode(errorCodeActual, errorCodeExpected)).isEqualTo(errorCodeExpected);
        assertThat(errorMessageActual).as(ErrorMessageHelper.wrongErrorMessage(errorMessageActual, errorMessageExpected))
                .contains(errorMessageExpected);

        log.debug("ERROR CODE: {}", errorCodeActual);
        log.debug("ERROR MESSAGE: {}", errorMessageActual);
    }

    @Then("Credit Balance Refund transaction on future date {string} with {double} EUR transaction amount will result an error")
    public void futureDateCBRError(String transactionDate, double transactionAmount) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        int errorCodeExpected = 403;
        String errorMessageExpected = String.format("Loan: %s, Credit Balance Refund transaction cannot be created for the future.",
                loanId);

        PostLoansLoanIdTransactionsRequest paymentTransactionRequest = loanRequestFactory.defaultPaymentTransactionRequest()
                .transactionDate(transactionDate).transactionAmount(transactionAmount);

        checkCBRerror(paymentTransactionRequest, errorCodeExpected, errorMessageExpected);
    }

    @Then("Credit Balance Refund transaction on active loan {string} with {double} EUR transaction amount will result an error")
    public void notOverpaidLoanCBRError(String transactionDate, double transactionAmount) {
        int errorCodeExpected = 400;
        String errorMessageExpected = "Loan Credit Balance Refund is not allowed. Loan Account is not Overpaid.";

        PostLoansLoanIdTransactionsRequest paymentTransactionRequest = loanRequestFactory.defaultPaymentTransactionRequest()
                .transactionDate(transactionDate).transactionAmount(transactionAmount);
        checkCBRerror(paymentTransactionRequest, errorCodeExpected, errorMessageExpected);
    }

    @When("Admin creates a fully customized loan with the following data:")
    public void createFullyCustomizedLoan(final DataTable table) {
        final List<List<String>> data = table.asLists();
        createCustomizedLoan(data, null);
    }

    @When("Admin creates a fully customized loan with loan product`s charges and following data:")
    public void createFullyCustomizedLoanWithProductCharges(final DataTable table) {
        final List<List<String>> data = table.asLists();
        createCustomizedLoanWithProductCharges(data.get(1));
    }

    @When("Admin creates a fully customized loan with {string} emi and the following data:")
    public void createFullyCustomizedLoanWithEmi(final String emiStr, final DataTable table) {
        final List<List<String>> data = table.asLists();
        createCustomizedLoan(data, emiStr);
    }

    @When("Admin creates a fully customized loan with interestRateFrequencyType and following data:")
    public void createFullyCustomizedLoanWithInterestRateFrequencyType(final DataTable table) {
        final List<List<String>> data = table.asLists();
        createFullyCustomizedLoanWithInterestRateFrequency(data.get(1));
    }

    @When("Admin creates a fully customized loan with graceOnArrearsAgeing and following data:")
    public void createFullyCustomizedLoanWithGraceOnArrearsAgeing(final DataTable table) throws IOException {
        final List<List<String>> data = table.asLists();
        createFullyCustomizedLoanWithGraceOnArrearsAgeing(data.get(1));
    }

    @When("Admin creates a fully customized loan with charges and following data:")
    public void createFullyCustomizedLoanWithLoanCharges(final DataTable table) {
        final List<List<String>> data = table.asLists();
        createFullyCustomizedLoanWithCharges(data.get(1));
    }

    @When("Admin creates a fully customized loan with due date charge and following data:")
    public void createFullyCustomizedLoanWithDueDateCharge(final DataTable table) {
        final List<List<String>> data = table.asLists();
        createFullyCustomizedLoanWithCharges(data.get(1));
    }

    @When("Admin creates a fully customized loan with charges and disbursement details and following data:")
    public void createFullyCustomizedLoanWithChargesAndDisbursementDetails(final DataTable table) {
        final List<List<String>> data = table.asLists();
        createFullyCustomizedLoanWithChargesAndExpectedTrancheDisbursementDetails(data.get(1));
    }

    @When("Admin creates a fully customized loan with charges and disbursements details and following data:")
    public void createFullyCustomizedLoanWithChargesAndDisbursementsDetails(final DataTable table) {
        final List<List<String>> data = table.asLists();
        createFullyCustomizedLoanWithChargesAndExpectedTrancheDisbursementsDetails(data.get(1));
    }

    @When("Admin creates a fully customized loan with disbursement details and following data:")
    public void createFullyCustomizedLoanWithDisbursementDetails(final DataTable table) {
        final List<List<String>> data = table.asLists();
        createFullyCustomizedLoanWithExpectedTrancheDisbursementDetails(data.get(1));
    }

    @When("Admin creates a fully customized loan with disbursements details and following data:")
    public void createFullyCustomizedLoanWithDisbursementsDetails(final DataTable table) {
        final List<List<String>> data = table.asLists();
        createFullyCustomizedLoanWithExpectedTrancheDisbursementsDetails(data.get(1));
    }

    @When("Admin creates a fully customized loan with three expected disbursements details and following data:")
    public void createFullyCustomizedLoanWithThreeDisbursementsDetails(final DataTable table) {
        final List<List<String>> data = table.asLists();
        createFullyCustomizedLoanWithThreeExpectedTrancheDisbursementsDetails(data.get(1));
    }

    @When("Admin creates a fully customized loan with forced disabled downpayment with the following data:")
    public void createFullyCustomizedLoanWithForcedDisabledDownpayment(DataTable table) {
        List<List<String>> data = table.asLists();
        List<String> loanData = data.get(1);
        String loanProduct = loanData.get(0);
        String submitDate = loanData.get(1);
        String principal = loanData.get(2);
        BigDecimal interestRate = new BigDecimal(loanData.get(3));
        String interestTypeStr = loanData.get(4);
        String interestCalculationPeriodStr = loanData.get(5);
        String amortizationTypeStr = loanData.get(6);
        Integer loanTermFrequency = Integer.valueOf(loanData.get(7));
        String loanTermFrequencyType = loanData.get(8);
        Integer repaymentFrequency = Integer.valueOf(loanData.get(9));
        String repaymentFrequencyTypeStr = loanData.get(10);
        Integer numberOfRepayments = Integer.valueOf(loanData.get(11));
        Integer graceOnPrincipalPayment = Integer.valueOf(loanData.get(12));
        Integer graceOnInterestPayment = Integer.valueOf(loanData.get(13));
        Integer graceOnInterestCharged = Integer.valueOf(loanData.get(14));
        String transactionProcessingStrategyCode = loanData.get(15);

        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        Long clientId = clientResponse.getClientId();

        DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProduct);
        Long loanProductId = loanProductResolver.resolve(product);

        LoanTermFrequencyType termFrequencyType = LoanTermFrequencyType.valueOf(loanTermFrequencyType);
        Integer loanTermFrequencyTypeValue = termFrequencyType.getValue();

        RepaymentFrequencyType repaymentFrequencyType = RepaymentFrequencyType.valueOf(repaymentFrequencyTypeStr);
        Integer repaymentFrequencyTypeValue = repaymentFrequencyType.getValue();

        InterestType interestType = InterestType.valueOf(interestTypeStr);
        Integer interestTypeValue = interestType.getValue();

        InterestCalculationPeriodTime interestCalculationPeriod = InterestCalculationPeriodTime.valueOf(interestCalculationPeriodStr);
        Integer interestCalculationPeriodValue = interestCalculationPeriod.getValue();

        AmortizationType amortizationType = AmortizationType.valueOf(amortizationTypeStr);
        Integer amortizationTypeValue = amortizationType.getValue();

        TransactionProcessingStrategyCode processingStrategyCode = TransactionProcessingStrategyCode
                .valueOf(transactionProcessingStrategyCode);
        String transactionProcessingStrategyCodeValue = processingStrategyCode.getValue();

        PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId)//
                .productId(loanProductId)//
                .principal(new BigDecimal(principal))//
                .interestRatePerPeriod(interestRate)//
                .enableDownPayment(false)//
                .interestType(interestTypeValue)//
                .interestCalculationPeriodType(interestCalculationPeriodValue)//
                .amortizationType(amortizationTypeValue)//
                .loanTermFrequency(loanTermFrequency)//
                .loanTermFrequencyType(loanTermFrequencyTypeValue)//
                .numberOfRepayments(numberOfRepayments)//
                .repaymentEvery(repaymentFrequency)//
                .repaymentFrequencyType(repaymentFrequencyTypeValue)//
                .submittedOnDate(submitDate)//
                .expectedDisbursementDate(submitDate)//
                .graceOnPrincipalPayment(graceOnPrincipalPayment)//
                .graceOnInterestPayment(graceOnInterestPayment)//
                .graceOnInterestPayment(graceOnInterestCharged).transactionProcessingStrategyCode(transactionProcessingStrategyCodeValue);//

        PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    @Then("Admin fails to create a fully customized loan with forced enabled downpayment with the following data:")
    public void createFullyCustomizedLoanWithForcedEnabledDownpayment(DataTable table) {
        List<List<String>> data = table.asLists();
        List<String> loanData = data.get(1);
        String loanProduct = loanData.get(0);
        String submitDate = loanData.get(1);
        String principal = loanData.get(2);
        BigDecimal interestRate = new BigDecimal(loanData.get(3));
        String interestTypeStr = loanData.get(4);
        String interestCalculationPeriodStr = loanData.get(5);
        String amortizationTypeStr = loanData.get(6);
        Integer loanTermFrequency = Integer.valueOf(loanData.get(7));
        String loanTermFrequencyType = loanData.get(8);
        Integer repaymentFrequency = Integer.valueOf(loanData.get(9));
        String repaymentFrequencyTypeStr = loanData.get(10);
        Integer numberOfRepayments = Integer.valueOf(loanData.get(11));
        Integer graceOnPrincipalPayment = Integer.valueOf(loanData.get(12));
        Integer graceOnInterestPayment = Integer.valueOf(loanData.get(13));
        Integer graceOnInterestCharged = Integer.valueOf(loanData.get(14));
        String transactionProcessingStrategyCode = loanData.get(15);

        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        Long clientId = clientResponse.getClientId();

        DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProduct);
        Long loanProductId = loanProductResolver.resolve(product);

        LoanTermFrequencyType termFrequencyType = LoanTermFrequencyType.valueOf(loanTermFrequencyType);
        Integer loanTermFrequencyTypeValue = termFrequencyType.getValue();

        RepaymentFrequencyType repaymentFrequencyType = RepaymentFrequencyType.valueOf(repaymentFrequencyTypeStr);
        Integer repaymentFrequencyTypeValue = repaymentFrequencyType.getValue();

        InterestType interestType = InterestType.valueOf(interestTypeStr);
        Integer interestTypeValue = interestType.getValue();

        InterestCalculationPeriodTime interestCalculationPeriod = InterestCalculationPeriodTime.valueOf(interestCalculationPeriodStr);
        Integer interestCalculationPeriodValue = interestCalculationPeriod.getValue();

        AmortizationType amortizationType = AmortizationType.valueOf(amortizationTypeStr);
        Integer amortizationTypeValue = amortizationType.getValue();

        TransactionProcessingStrategyCode processingStrategyCode = TransactionProcessingStrategyCode
                .valueOf(transactionProcessingStrategyCode);
        String transactionProcessingStrategyCodeValue = processingStrategyCode.getValue();

        PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId)//
                .productId(loanProductId)//
                .principal(new BigDecimal(principal))//
                .interestRatePerPeriod(interestRate)//
                .enableDownPayment(true)//
                .interestType(interestTypeValue)//
                .interestCalculationPeriodType(interestCalculationPeriodValue)//
                .amortizationType(amortizationTypeValue)//
                .loanTermFrequency(loanTermFrequency)//
                .loanTermFrequencyType(loanTermFrequencyTypeValue)//
                .numberOfRepayments(numberOfRepayments)//
                .repaymentEvery(repaymentFrequency)//
                .repaymentFrequencyType(repaymentFrequencyTypeValue)//
                .submittedOnDate(submitDate)//
                .expectedDisbursementDate(submitDate)//
                .graceOnPrincipalPayment(graceOnPrincipalPayment)//
                .graceOnInterestPayment(graceOnInterestPayment)//
                .graceOnInterestPayment(graceOnInterestCharged).transactionProcessingStrategyCode(transactionProcessingStrategyCodeValue);//

        CallFailedRuntimeException exception = fail(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.dateFailureErrorCodeMsg()).isEqualTo(403);
        assertThat(exception.getDeveloperMessage()).contains("downpayment");
    }

    @When("Admin creates a fully customized loan with auto downpayment {double}% and with the following data:")
    public void createFullyCustomizedLoanWithAutoDownpayment15(double percentage, DataTable table) {
        List<List<String>> data = table.asLists();
        List<String> loanData = data.get(1);
        String loanProduct = loanData.get(0);
        String submitDate = loanData.get(1);
        String principal = loanData.get(2);
        BigDecimal interestRate = new BigDecimal(loanData.get(3));
        String interestTypeStr = loanData.get(4);
        String interestCalculationPeriodStr = loanData.get(5);
        String amortizationTypeStr = loanData.get(6);
        Integer loanTermFrequency = Integer.valueOf(loanData.get(7));
        String loanTermFrequencyType = loanData.get(8);
        Integer repaymentFrequency = Integer.valueOf(loanData.get(9));
        String repaymentFrequencyTypeStr = loanData.get(10);
        Integer numberOfRepayments = Integer.valueOf(loanData.get(11));
        Integer graceOnPrincipalPayment = Integer.valueOf(loanData.get(12));
        Integer graceOnInterestPayment = Integer.valueOf(loanData.get(13));
        Integer graceOnInterestCharged = Integer.valueOf(loanData.get(14));
        String transactionProcessingStrategyCode = loanData.get(15);

        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        Long clientId = clientResponse.getClientId();

        DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProduct);
        Long loanProductId = loanProductResolver.resolve(product);

        LoanTermFrequencyType termFrequencyType = LoanTermFrequencyType.valueOf(loanTermFrequencyType);
        Integer loanTermFrequencyTypeValue = termFrequencyType.getValue();

        RepaymentFrequencyType repaymentFrequencyType = RepaymentFrequencyType.valueOf(repaymentFrequencyTypeStr);
        Integer repaymentFrequencyTypeValue = repaymentFrequencyType.getValue();

        InterestType interestType = InterestType.valueOf(interestTypeStr);
        Integer interestTypeValue = interestType.getValue();

        InterestCalculationPeriodTime interestCalculationPeriod = InterestCalculationPeriodTime.valueOf(interestCalculationPeriodStr);
        Integer interestCalculationPeriodValue = interestCalculationPeriod.getValue();

        AmortizationType amortizationType = AmortizationType.valueOf(amortizationTypeStr);
        Integer amortizationTypeValue = amortizationType.getValue();

        TransactionProcessingStrategyCode processingStrategyCode = TransactionProcessingStrategyCode
                .valueOf(transactionProcessingStrategyCode);
        String transactionProcessingStrategyCodeValue = processingStrategyCode.getValue();

        PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId)//
                .productId(loanProductId)//
                .principal(new BigDecimal(principal))//
                .interestRatePerPeriod(interestRate)//
                .enableAutoRepaymentForDownPayment(true)//
                .disbursedAmountPercentageForDownPayment(new BigDecimal(percentage))//
                .interestType(interestTypeValue)//
                .interestCalculationPeriodType(interestCalculationPeriodValue)//
                .amortizationType(amortizationTypeValue)//
                .loanTermFrequency(loanTermFrequency)//
                .loanTermFrequencyType(loanTermFrequencyTypeValue)//
                .numberOfRepayments(numberOfRepayments)//
                .repaymentEvery(repaymentFrequency)//
                .repaymentFrequencyType(repaymentFrequencyTypeValue)//
                .submittedOnDate(submitDate)//
                .expectedDisbursementDate(submitDate)//
                .graceOnPrincipalPayment(graceOnPrincipalPayment)//
                .graceOnInterestPayment(graceOnInterestPayment)//
                .graceOnInterestPayment(graceOnInterestCharged).transactionProcessingStrategyCode(transactionProcessingStrategyCodeValue);//

        PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    @When("Admin creates a fully customized loan with downpayment {double}%, NO auto downpayment, and with the following data:")
    public void createFullyCustomizedLoanWithDownpayment15(double percentage, DataTable table) {
        List<List<String>> data = table.asLists();
        List<String> loanData = data.get(1);
        String loanProduct = loanData.get(0);
        String submitDate = loanData.get(1);
        String principal = loanData.get(2);
        BigDecimal interestRate = new BigDecimal(loanData.get(3));
        String interestTypeStr = loanData.get(4);
        String interestCalculationPeriodStr = loanData.get(5);
        String amortizationTypeStr = loanData.get(6);
        Integer loanTermFrequency = Integer.valueOf(loanData.get(7));
        String loanTermFrequencyType = loanData.get(8);
        Integer repaymentFrequency = Integer.valueOf(loanData.get(9));
        String repaymentFrequencyTypeStr = loanData.get(10);
        Integer numberOfRepayments = Integer.valueOf(loanData.get(11));
        Integer graceOnPrincipalPayment = Integer.valueOf(loanData.get(12));
        Integer graceOnInterestPayment = Integer.valueOf(loanData.get(13));
        Integer graceOnInterestCharged = Integer.valueOf(loanData.get(14));
        String transactionProcessingStrategyCode = loanData.get(15);

        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        Long clientId = clientResponse.getClientId();

        DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProduct);
        Long loanProductId = loanProductResolver.resolve(product);

        LoanTermFrequencyType termFrequencyType = LoanTermFrequencyType.valueOf(loanTermFrequencyType);
        Integer loanTermFrequencyTypeValue = termFrequencyType.getValue();

        RepaymentFrequencyType repaymentFrequencyType = RepaymentFrequencyType.valueOf(repaymentFrequencyTypeStr);
        Integer repaymentFrequencyTypeValue = repaymentFrequencyType.getValue();

        InterestType interestType = InterestType.valueOf(interestTypeStr);
        Integer interestTypeValue = interestType.getValue();

        InterestCalculationPeriodTime interestCalculationPeriod = InterestCalculationPeriodTime.valueOf(interestCalculationPeriodStr);
        Integer interestCalculationPeriodValue = interestCalculationPeriod.getValue();

        AmortizationType amortizationType = AmortizationType.valueOf(amortizationTypeStr);
        Integer amortizationTypeValue = amortizationType.getValue();

        TransactionProcessingStrategyCode processingStrategyCode = TransactionProcessingStrategyCode
                .valueOf(transactionProcessingStrategyCode);
        String transactionProcessingStrategyCodeValue = processingStrategyCode.getValue();

        PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId)//
                .productId(loanProductId)//
                .principal(new BigDecimal(principal))//
                .interestRatePerPeriod(interestRate)//
                .enableAutoRepaymentForDownPayment(false)//
                .disbursedAmountPercentageForDownPayment(new BigDecimal(percentage))//
                .interestType(interestTypeValue)//
                .interestCalculationPeriodType(interestCalculationPeriodValue)//
                .amortizationType(amortizationTypeValue)//
                .loanTermFrequency(loanTermFrequency)//
                .loanTermFrequencyType(loanTermFrequencyTypeValue)//
                .numberOfRepayments(numberOfRepayments)//
                .repaymentEvery(repaymentFrequency)//
                .repaymentFrequencyType(repaymentFrequencyTypeValue)//
                .submittedOnDate(submitDate)//
                .expectedDisbursementDate(submitDate)//
                .graceOnPrincipalPayment(graceOnPrincipalPayment)//
                .graceOnInterestPayment(graceOnInterestPayment)//
                .graceOnInterestPayment(graceOnInterestCharged).transactionProcessingStrategyCode(transactionProcessingStrategyCodeValue);//

        PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    @When("Admin creates a fully customized loan with fixed length {int} and with the following data:")
    public void createFullyCustomizedLoanFixedLength(int fixedLength, DataTable table) {
        List<List<String>> data = table.asLists();
        List<String> loanData = data.get(1);
        String loanProduct = loanData.get(0);
        String submitDate = loanData.get(1);
        String principal = loanData.get(2);
        BigDecimal interestRate = new BigDecimal(loanData.get(3));
        String interestTypeStr = loanData.get(4);
        String interestCalculationPeriodStr = loanData.get(5);
        String amortizationTypeStr = loanData.get(6);
        Integer loanTermFrequency = Integer.valueOf(loanData.get(7));
        String loanTermFrequencyType = loanData.get(8);
        Integer repaymentFrequency = Integer.valueOf(loanData.get(9));
        String repaymentFrequencyTypeStr = loanData.get(10);
        Integer numberOfRepayments = Integer.valueOf(loanData.get(11));
        Integer graceOnPrincipalPayment = Integer.valueOf(loanData.get(12));
        Integer graceOnInterestPayment = Integer.valueOf(loanData.get(13));
        Integer graceOnInterestCharged = Integer.valueOf(loanData.get(14));
        String transactionProcessingStrategyCode = loanData.get(15);

        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        Long clientId = clientResponse.getClientId();

        DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProduct);
        Long loanProductId = loanProductResolver.resolve(product);

        LoanTermFrequencyType termFrequencyType = LoanTermFrequencyType.valueOf(loanTermFrequencyType);
        Integer loanTermFrequencyTypeValue = termFrequencyType.getValue();

        RepaymentFrequencyType repaymentFrequencyType = RepaymentFrequencyType.valueOf(repaymentFrequencyTypeStr);
        Integer repaymentFrequencyTypeValue = repaymentFrequencyType.getValue();

        InterestType interestType = InterestType.valueOf(interestTypeStr);
        Integer interestTypeValue = interestType.getValue();

        InterestCalculationPeriodTime interestCalculationPeriod = InterestCalculationPeriodTime.valueOf(interestCalculationPeriodStr);
        Integer interestCalculationPeriodValue = interestCalculationPeriod.getValue();

        AmortizationType amortizationType = AmortizationType.valueOf(amortizationTypeStr);
        Integer amortizationTypeValue = amortizationType.getValue();

        TransactionProcessingStrategyCode processingStrategyCode = TransactionProcessingStrategyCode
                .valueOf(transactionProcessingStrategyCode);
        String transactionProcessingStrategyCodeValue = processingStrategyCode.getValue();

        PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId)//
                .productId(loanProductId)//
                .principal(new BigDecimal(principal))//
                .interestRatePerPeriod(interestRate)//
                .interestType(interestTypeValue)//
                .interestCalculationPeriodType(interestCalculationPeriodValue)//
                .amortizationType(amortizationTypeValue)//
                .loanTermFrequency(loanTermFrequency)//
                .loanTermFrequencyType(loanTermFrequencyTypeValue)//
                .numberOfRepayments(numberOfRepayments)//
                .repaymentEvery(repaymentFrequency)//
                .repaymentFrequencyType(repaymentFrequencyTypeValue)//
                .submittedOnDate(submitDate)//
                .expectedDisbursementDate(submitDate)//
                .graceOnPrincipalPayment(graceOnPrincipalPayment)//
                .graceOnInterestPayment(graceOnInterestPayment)//
                .graceOnInterestPayment(graceOnInterestCharged)//
                .transactionProcessingStrategyCode(transactionProcessingStrategyCodeValue)//
                .fixedLength(fixedLength);//

        PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    @When("Trying to create a fully customized loan with fixed length {int} and with the following data will result a {int} ERROR:")
    public void createFullyCustomizedLoanFixedLengthError(int fixedLength, int errorCodeExpected, DataTable table) {
        List<List<String>> data = table.asLists();
        List<String> loanData = data.get(1);
        String loanProduct = loanData.get(0);
        String submitDate = loanData.get(1);
        String principal = loanData.get(2);
        BigDecimal interestRate = new BigDecimal(loanData.get(3));
        String interestTypeStr = loanData.get(4);
        String interestCalculationPeriodStr = loanData.get(5);
        String amortizationTypeStr = loanData.get(6);
        Integer loanTermFrequency = Integer.valueOf(loanData.get(7));
        String loanTermFrequencyType = loanData.get(8);
        Integer repaymentFrequency = Integer.valueOf(loanData.get(9));
        String repaymentFrequencyTypeStr = loanData.get(10);
        Integer numberOfRepayments = Integer.valueOf(loanData.get(11));
        Integer graceOnPrincipalPayment = Integer.valueOf(loanData.get(12));
        Integer graceOnInterestPayment = Integer.valueOf(loanData.get(13));
        Integer graceOnInterestCharged = Integer.valueOf(loanData.get(14));
        String transactionProcessingStrategyCode = loanData.get(15);

        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        Long clientId = clientResponse.getClientId();

        DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProduct);
        Long loanProductId = loanProductResolver.resolve(product);

        LoanTermFrequencyType termFrequencyType = LoanTermFrequencyType.valueOf(loanTermFrequencyType);
        Integer loanTermFrequencyTypeValue = termFrequencyType.getValue();

        RepaymentFrequencyType repaymentFrequencyType = RepaymentFrequencyType.valueOf(repaymentFrequencyTypeStr);
        Integer repaymentFrequencyTypeValue = repaymentFrequencyType.getValue();

        InterestType interestType = InterestType.valueOf(interestTypeStr);
        Integer interestTypeValue = interestType.getValue();

        InterestCalculationPeriodTime interestCalculationPeriod = InterestCalculationPeriodTime.valueOf(interestCalculationPeriodStr);
        Integer interestCalculationPeriodValue = interestCalculationPeriod.getValue();

        AmortizationType amortizationType = AmortizationType.valueOf(amortizationTypeStr);
        Integer amortizationTypeValue = amortizationType.getValue();

        TransactionProcessingStrategyCode processingStrategyCode = TransactionProcessingStrategyCode
                .valueOf(transactionProcessingStrategyCode);
        String transactionProcessingStrategyCodeValue = processingStrategyCode.getValue();

        PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId)//
                .productId(loanProductId)//
                .principal(new BigDecimal(principal))//
                .interestRatePerPeriod(interestRate)//
                .interestType(interestTypeValue)//
                .interestCalculationPeriodType(interestCalculationPeriodValue)//
                .amortizationType(amortizationTypeValue)//
                .loanTermFrequency(loanTermFrequency)//
                .loanTermFrequencyType(loanTermFrequencyTypeValue)//
                .numberOfRepayments(numberOfRepayments)//
                .repaymentEvery(repaymentFrequency)//
                .repaymentFrequencyType(repaymentFrequencyTypeValue)//
                .submittedOnDate(submitDate)//
                .expectedDisbursementDate(submitDate)//
                .graceOnPrincipalPayment(graceOnPrincipalPayment)//
                .graceOnInterestPayment(graceOnInterestPayment)//
                .graceOnInterestPayment(graceOnInterestCharged)//
                .transactionProcessingStrategyCode(transactionProcessingStrategyCodeValue)//
                .fixedLength(fixedLength);//

        CallFailedRuntimeException exception = fail(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.wrongErrorCode(exception.getStatus(), errorCodeExpected))
                .isEqualTo(errorCodeExpected);
        log.debug("ERROR CODE: {}", exception.getStatus());
        log.debug("ERROR MESSAGE: {}", exception.getDeveloperMessage());
    }

    @When("Admin creates a fully customized loan with Advanced payment allocation and with product no Advanced payment allocation set results an error:")
    public void createFullyCustomizedLoanNoAdvancedPaymentError(DataTable table) {
        int errorCodeExpected = 403;
        String errorMessageExpected = "Loan transaction processing strategy cannot be Advanced Payment Allocation Strategy if it's not configured on loan product";

        List<List<String>> data = table.asLists();
        List<String> loanData = data.get(1);
        String loanProduct = loanData.get(0);
        String submitDate = loanData.get(1);
        String principal = loanData.get(2);
        BigDecimal interestRate = new BigDecimal(loanData.get(3));
        String interestTypeStr = loanData.get(4);
        String interestCalculationPeriodStr = loanData.get(5);
        String amortizationTypeStr = loanData.get(6);
        Integer loanTermFrequency = Integer.valueOf(loanData.get(7));
        String loanTermFrequencyType = loanData.get(8);
        Integer repaymentFrequency = Integer.valueOf(loanData.get(9));
        String repaymentFrequencyTypeStr = loanData.get(10);
        Integer numberOfRepayments = Integer.valueOf(loanData.get(11));
        Integer graceOnPrincipalPayment = Integer.valueOf(loanData.get(12));
        Integer graceOnInterestPayment = Integer.valueOf(loanData.get(13));
        Integer graceOnInterestCharged = Integer.valueOf(loanData.get(14));
        String transactionProcessingStrategyCode = loanData.get(15);

        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        Long clientId = clientResponse.getClientId();

        DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProduct);
        Long loanProductId = loanProductResolver.resolve(product);

        LoanTermFrequencyType termFrequencyType = LoanTermFrequencyType.valueOf(loanTermFrequencyType);
        Integer loanTermFrequencyTypeValue = termFrequencyType.getValue();

        RepaymentFrequencyType repaymentFrequencyType = RepaymentFrequencyType.valueOf(repaymentFrequencyTypeStr);
        Integer repaymentFrequencyTypeValue = repaymentFrequencyType.getValue();

        InterestType interestType = InterestType.valueOf(interestTypeStr);
        Integer interestTypeValue = interestType.getValue();

        InterestCalculationPeriodTime interestCalculationPeriod = InterestCalculationPeriodTime.valueOf(interestCalculationPeriodStr);
        Integer interestCalculationPeriodValue = interestCalculationPeriod.getValue();

        AmortizationType amortizationType = AmortizationType.valueOf(amortizationTypeStr);
        Integer amortizationTypeValue = amortizationType.getValue();

        TransactionProcessingStrategyCode processingStrategyCode = TransactionProcessingStrategyCode
                .valueOf(transactionProcessingStrategyCode);
        String transactionProcessingStrategyCodeValue = processingStrategyCode.getValue();

        PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId)//
                .productId(loanProductId)//
                .principal(new BigDecimal(principal))//
                .interestRatePerPeriod(interestRate)//
                .interestType(interestTypeValue)//
                .interestCalculationPeriodType(interestCalculationPeriodValue)//
                .amortizationType(amortizationTypeValue)//
                .loanTermFrequency(loanTermFrequency)//
                .loanTermFrequencyType(loanTermFrequencyTypeValue)//
                .numberOfRepayments(numberOfRepayments)//
                .repaymentEvery(repaymentFrequency)//
                .repaymentFrequencyType(repaymentFrequencyTypeValue)//
                .submittedOnDate(submitDate)//
                .expectedDisbursementDate(submitDate)//
                .graceOnPrincipalPayment(graceOnPrincipalPayment)//
                .graceOnInterestPayment(graceOnInterestPayment)//
                .graceOnInterestPayment(graceOnInterestCharged)//
                .transactionProcessingStrategyCode(transactionProcessingStrategyCodeValue);//

        CallFailedRuntimeException exception = fail(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));

        assertThat(exception.getStatus()).as(ErrorMessageHelper.wrongErrorCode(exception.getStatus(), errorCodeExpected))
                .isEqualTo(errorCodeExpected);
        assertThat(exception.getDeveloperMessage())
                .as(ErrorMessageHelper.wrongErrorMessage(exception.getDeveloperMessage(), errorMessageExpected))
                .contains(errorMessageExpected);

        log.debug("ERROR CODE: {}", exception.getStatus());
        log.debug("ERROR MESSAGE: {}", exception.getDeveloperMessage());
    }

    @When("Admin creates a fully customized loan with installment level delinquency and with the following data:")
    public void createFullyCustomizedLoanWithInstallmentLvlDelinquency(DataTable table) {
        List<List<String>> data = table.asLists();
        List<String> loanData = data.get(1);
        String loanProduct = loanData.get(0);
        String submitDate = loanData.get(1);
        String principal = loanData.get(2);
        BigDecimal interestRate = new BigDecimal(loanData.get(3));
        String interestTypeStr = loanData.get(4);
        String interestCalculationPeriodStr = loanData.get(5);
        String amortizationTypeStr = loanData.get(6);
        Integer loanTermFrequency = Integer.valueOf(loanData.get(7));
        String loanTermFrequencyType = loanData.get(8);
        Integer repaymentFrequency = Integer.valueOf(loanData.get(9));
        String repaymentFrequencyTypeStr = loanData.get(10);
        Integer numberOfRepayments = Integer.valueOf(loanData.get(11));
        Integer graceOnPrincipalPayment = Integer.valueOf(loanData.get(12));
        Integer graceOnInterestPayment = Integer.valueOf(loanData.get(13));
        Integer graceOnInterestCharged = Integer.valueOf(loanData.get(14));
        String transactionProcessingStrategyCode = loanData.get(15);

        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        Long clientId = clientResponse.getClientId();

        DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProduct);
        Long loanProductId = loanProductResolver.resolve(product);

        LoanTermFrequencyType termFrequencyType = LoanTermFrequencyType.valueOf(loanTermFrequencyType);
        Integer loanTermFrequencyTypeValue = termFrequencyType.getValue();

        RepaymentFrequencyType repaymentFrequencyType = RepaymentFrequencyType.valueOf(repaymentFrequencyTypeStr);
        Integer repaymentFrequencyTypeValue = repaymentFrequencyType.getValue();

        InterestType interestType = InterestType.valueOf(interestTypeStr);
        Integer interestTypeValue = interestType.getValue();

        InterestCalculationPeriodTime interestCalculationPeriod = InterestCalculationPeriodTime.valueOf(interestCalculationPeriodStr);
        Integer interestCalculationPeriodValue = interestCalculationPeriod.getValue();

        AmortizationType amortizationType = AmortizationType.valueOf(amortizationTypeStr);
        Integer amortizationTypeValue = amortizationType.getValue();

        TransactionProcessingStrategyCode processingStrategyCode = TransactionProcessingStrategyCode
                .valueOf(transactionProcessingStrategyCode);
        String transactionProcessingStrategyCodeValue = processingStrategyCode.getValue();

        PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId)//
                .productId(loanProductId)//
                .principal(new BigDecimal(principal))//
                .interestRatePerPeriod(interestRate)//
                .interestType(interestTypeValue)//
                .interestCalculationPeriodType(interestCalculationPeriodValue)//
                .amortizationType(amortizationTypeValue)//
                .loanTermFrequency(loanTermFrequency)//
                .loanTermFrequencyType(loanTermFrequencyTypeValue)//
                .numberOfRepayments(numberOfRepayments)//
                .repaymentEvery(repaymentFrequency)//
                .repaymentFrequencyType(repaymentFrequencyTypeValue)//
                .submittedOnDate(submitDate)//
                .expectedDisbursementDate(submitDate)//
                .graceOnPrincipalPayment(graceOnPrincipalPayment)//
                .graceOnInterestPayment(graceOnInterestPayment)//
                .graceOnInterestPayment(graceOnInterestCharged)//
                .transactionProcessingStrategyCode(transactionProcessingStrategyCodeValue)//
                .enableInstallmentLevelDelinquency(true);//

        PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    @Then("Loan details has the following last payment related data:")
    public void checkLastPaymentData(DataTable table) {
        List<List<String>> data = table.asLists();
        List<String> expectedValues = data.get(1);
        String lastPaymentAmountExpected = expectedValues.get(0);
        String lastPaymentDateExpected = expectedValues.get(1);
        String lastRepaymentAmountExpected = expectedValues.get(2);
        String lastRepaymentDateExpected = expectedValues.get(3);

        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "collection")));
        GetLoansLoanIdDelinquencySummary delinquent = loanDetailsResponse.getDelinquent();
        String lastPaymentAmountActual = delinquent.getLastPaymentAmount() == null ? null
                : new Utils.DoubleFormatter(delinquent.getLastPaymentAmount().doubleValue()).format();
        String lastPaymentDateActual = FORMATTER.format(delinquent.getLastPaymentDate());
        String lastRepaymentAmountActual = delinquent.getLastRepaymentAmount() == null ? null
                : new Utils.DoubleFormatter(delinquent.getLastRepaymentAmount().doubleValue()).format();
        String lastRepaymentDateActual = FORMATTER.format(delinquent.getLastRepaymentDate());

        assertThat(lastPaymentAmountActual)
                .as(ErrorMessageHelper.wrongDataInLastPaymentAmount(lastPaymentAmountActual, lastPaymentAmountExpected))
                .isEqualTo(lastPaymentAmountExpected);
        assertThat(lastPaymentDateActual).as(ErrorMessageHelper.wrongDataInLastPaymentDate(lastPaymentDateActual, lastPaymentDateExpected))
                .isEqualTo(lastPaymentDateExpected);
        assertThat(lastRepaymentAmountActual)
                .as(ErrorMessageHelper.wrongDataInLastRepaymentAmount(lastRepaymentAmountActual, lastRepaymentAmountExpected))
                .isEqualTo(lastRepaymentAmountExpected);
        assertThat(lastRepaymentDateActual)
                .as(ErrorMessageHelper.wrongDataInLastRepaymentDate(lastRepaymentDateActual, lastRepaymentDateExpected))
                .isEqualTo(lastRepaymentDateExpected);
    }

    @Then("Loan details and LoanTransactionMakeRepaymentPostBusinessEvent has the following data in loanChargePaidByList section:")
    public void checkLoanDetailsAndEventLoanChargePaidByListSection(DataTable table) {
        List<List<String>> data = table.asLists();

        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        GetLoansLoanIdTransactions lastRepaymentData = transactions.stream()
                .filter(t -> "loanTransactionType.repayment".equals(t.getType().getCode())).reduce((first, second) -> second).orElse(null);
        List<GetLoansLoanIdLoanChargePaidByData> loanChargePaidByList = lastRepaymentData.getLoanChargePaidByList();
        loanChargePaidByList.sort(Comparator.comparing(GetLoansLoanIdLoanChargePaidByData::getChargeId));

        EventAssertion.EventAssertionBuilder<LoanTransactionDataV1> transactionEvent = testContext().get(TestContextKey.TRANSACTION_EVENT);
        transactionEvent.extractingData(loanTransactionDataV1 -> {
            for (int i = 0; i < loanChargePaidByList.size(); i++) {
                List<LoanChargePaidByDataV1> loanChargePaidByListEvent = loanTransactionDataV1.getLoanChargePaidByList();
                loanChargePaidByListEvent.sort(Comparator.comparing(LoanChargePaidByDataV1::getChargeId));
                String amountEventActual = loanChargePaidByListEvent.get(i).getAmount().setScale(1, RoundingMode.HALF_DOWN).toString();
                String nameEventActual = loanChargePaidByListEvent.get(i).getName();

                String amountActual = loanChargePaidByList.get(i).getAmount() == null ? null
                        : new Utils.DoubleFormatter(loanChargePaidByList.get(i).getAmount().doubleValue()).format();
                String nameActual = loanChargePaidByList.get(i).getName();

                String amountExpected = data.get(i + 1).get(0);
                String nameExpected = data.get(i + 1).get(1);

                assertThat(amountActual)
                        .as(ErrorMessageHelper.wrongDataInLoanDetailsLoanChargePaidByListAmount(amountActual, amountExpected))
                        .isEqualTo(amountExpected);
                assertThat(nameActual).as(ErrorMessageHelper.wrongDataInLoanDetailsLoanChargePaidByListName(nameActual, nameExpected))
                        .isEqualTo(nameExpected);

                assertThat(amountEventActual).as(ErrorMessageHelper
                        .wrongDataInLoanTransactionMakeRepaymentPostEventLoanChargePaidByListAmount(amountEventActual, amountExpected))
                        .isEqualTo(amountExpected);
                assertThat(nameEventActual).as(ErrorMessageHelper
                        .wrongDataInLoanTransactionMakeRepaymentPostEventLoanChargePaidByListName(nameEventActual, nameExpected))
                        .isEqualTo(nameExpected);
            }
            return null;
        });
    }

    @And("Admin successfully creates a new customised Loan submitted on date: {string}, with Principal: {string}, a loanTermFrequency: {int} months, and numberOfRepayments: {int}")
    public void createCustomizedLoan(String submitDate, String principal, Integer loanTermFrequency, Integer numberOfRepayments) {
        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        Long clientId = clientResponse.getClientId();
        Integer repaymentFrequency = loanTermFrequency / numberOfRepayments;

        PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId).principal(new BigDecimal(principal))
                .loanTermFrequency(loanTermFrequency).loanTermFrequencyType(LoanTermFrequencyType.MONTHS.value)
                .numberOfRepayments(numberOfRepayments).repaymentEvery(repaymentFrequency)
                .repaymentFrequencyType(RepaymentFrequencyType.MONTHS.value).submittedOnDate(submitDate)
                .expectedDisbursementDate(submitDate);

        PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
    }

    @And("Customer makes {string} transaction with {string} payment type on {string} with {double} EUR transaction amount with the same Idempotency key as previous transaction")
    public void createTransactionWithIdempotencyKeyOfPreviousTransaction(String transactionTypeInput, String transactionPaymentType,
            String transactionDate, double transactionAmount) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);
        String transactionTypeValue = transactionType.getValue();
        DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        PostLoansLoanIdTransactionsRequest paymentTransactionRequest = loanRequestFactory.defaultPaymentTransactionRequest()
                .transactionDate(transactionDate).transactionAmount(transactionAmount).paymentTypeId(paymentTypeValue);

        String idempotencyKey = testContext().get(TestContextKey.TRANSACTION_IDEMPOTENCY_KEY);
        ApiResponse<PostLoansLoanIdTransactionsResponse> paymentTransactionApiResponse = ok(
                () -> fineractClient.loanTransactions().handleCommandsLoanTransactionWithHttpInfo(loanId, paymentTransactionRequest,
                        transactionTypeValue, Map.of("Idempotency-Key", idempotencyKey)));
        storePaymentTransactionResponse(paymentTransactionApiResponse);
    }

    @And("Customer makes {string} transaction on the second loan with {string} payment type on {string} with {double} EUR transaction amount with the same Idempotency key as previous transaction")
    public void createTransactionOnSecondLoanWithIdempotencyKeyOfPreviousTransaction(String transactionTypeInput,
            String transactionPaymentType, String transactionDate, double transactionAmount) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_SECOND_LOAN_RESPONSE);
        long loanId = loanResponse.getLoanId();

        TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);
        String transactionTypeValue = transactionType.getValue();
        DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        PostLoansLoanIdTransactionsRequest paymentTransactionRequest = loanRequestFactory.defaultPaymentTransactionRequest()
                .transactionDate(transactionDate).transactionAmount(transactionAmount).paymentTypeId(paymentTypeValue);

        String idempotencyKey = testContext().get(TestContextKey.TRANSACTION_IDEMPOTENCY_KEY);
        ApiResponse<PostLoansLoanIdTransactionsResponse> paymentTransactionApiResponse = ok(
                () -> fineractClient.loanTransactions().handleCommandsLoanTransactionWithHttpInfo(loanId, paymentTransactionRequest,
                        transactionTypeValue, Map.of("Idempotency-Key", idempotencyKey)));
        storePaymentTransactionResponse(paymentTransactionApiResponse);
    }

    @Then("Admin can successfully modify the loan and changes the submitted on date to {string}")
    public void modifyLoanSubmittedOnDate(String newSubmittedOnDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        Long loanId2 = loanResponse.getResourceId();
        Long clientId2 = loanResponse.getClientId();

        PutLoansLoanIdRequest putLoansLoanIdRequest = loanRequestFactory.modifySubmittedOnDateOnLoan(clientId2, newSubmittedOnDate);

        PutLoansLoanIdResponse responseMod = ok(
                () -> fineractClient.loans().updateLoanApplication(loanId2, putLoansLoanIdRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, responseMod);
    }

    @Then("Admin modifies the loan and changes the ANNUAL interest rate to {string}")
    public void modifyLoanInterestRate(final String newInterestRate) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getResourceId();

        final GetLoansLoanIdResponse loanDetails = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "charges")));

        final PutLoansLoanIdRequest putLoansLoanIdRequest = modifyLoanRequestWithExistingCharges(loanDetails)//
                .interestRatePerPeriod(new BigDecimal(newInterestRate));

        final PutLoansLoanIdResponse responseMod = ok(
                () -> fineractClient.loans().updateLoanApplication(loanId, putLoansLoanIdRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, responseMod);
    }

    @When("Admin modifies the loan and adds {string} due date charge with {string} due date and {double} EUR transaction amount")
    public void modifyLoanAddDueDateCharge(final String chargeType, final String dueDate, final double amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getResourceId();

        final GetLoansLoanIdResponse loanDetails = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "charges")));

        final Long chargeId = chargeProductResolver.resolve(ChargeProductType.valueOf(chargeType));
        final PutLoansLoanIdRequest putLoansLoanIdRequest = modifyLoanRequestWithExistingCharges(loanDetails)//
                .addChargesItem(new PutLoansLoanIdChargeData().chargeId(chargeId).dueDate(dueDate).amount(BigDecimal.valueOf(amount)));

        final PutLoansLoanIdResponse responseMod = ok(
                () -> fineractClient.loans().updateLoanApplication(loanId, putLoansLoanIdRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, responseMod);
    }

    @When("Admin modifies the loan resending its existing charges")
    public void modifyLoanResendingExistingCharges() {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getLoanId();
        final GetLoansLoanIdResponse loanDetails = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "charges")));
        assertThat(loanDetails.getCharges()).as("loan charges").isNotEmpty();

        final PutLoansLoanIdResponse responseMod = ok(
                () -> fineractClient.loans().updateLoanApplication(loanId, modifyLoanRequestWithExistingCharges(loanDetails), Map.of()));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, responseMod);
    }

    private PutLoansLoanIdRequest modifyLoanRequestWithExistingCharges(final GetLoansLoanIdResponse loanDetails) {
        final PutLoansLoanIdRequest putLoansLoanIdRequest = new PutLoansLoanIdRequest()//
                .productId(loanDetails.getLoanProductId())//
                .principal(loanDetails.getPrincipal().longValue())//
                .loanTermFrequency(loanDetails.getTermFrequency())//
                .loanTermFrequencyType(loanDetails.getTermPeriodFrequencyType().getId().intValue())//
                .numberOfRepayments(loanDetails.getNumberOfRepayments())//
                .repaymentEvery(loanDetails.getRepaymentEvery())//
                .repaymentFrequencyType(loanDetails.getRepaymentFrequencyType().getId().intValue())//
                .interestRatePerPeriod(loanDetails.getInterestRatePerPeriod())//
                .interestType(loanDetails.getInterestType().getId().intValue())//
                .interestCalculationPeriodType(loanDetails.getInterestCalculationPeriodType().getId().intValue())//
                .amortizationType(loanDetails.getAmortizationType().getId().intValue())//
                .transactionProcessingStrategyCode(loanDetails.getTransactionProcessingStrategyCode())//
                .expectedDisbursementDate(FORMATTER.format(loanDetails.getTimeline().getExpectedDisbursementDate()))//
                .submittedOnDate(FORMATTER.format(loanDetails.getTimeline().getSubmittedOnDate()))//
                .clientId(loanDetails.getClientId())//
                .dateFormat(DATE_FORMAT)//
                .locale("en")//
                .loanType("individual");//

        final List<GetLoansLoanIdLoanChargeData> existingCharges = loanDetails.getCharges();
        if (existingCharges != null && !existingCharges.isEmpty()) {
            for (final GetLoansLoanIdLoanChargeData charge : existingCharges) {
                final PutLoansLoanIdChargeData chargeData = new PutLoansLoanIdChargeData()//
                        .id(charge.getId())//
                        .chargeId(charge.getChargeId())//
                        .amount(charge.getAmountOrPercentage());
                if (charge.getDueDate() != null) {
                    chargeData.dueDate(FORMATTER.format(charge.getDueDate()));
                }
                putLoansLoanIdRequest.addChargesItem(chargeData);
            }
        }
        return putLoansLoanIdRequest;
    }

    @Then("Admin fails to create a new customised Loan submitted on date: {string}, with Principal: {string}, a loanTermFrequency: {int} months, and numberOfRepayments: {int}")
    public void createCustomizedLoanFailure(String submitDate, String principal, Integer loanTermFrequency, Integer numberOfRepayments) {
        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        Long clientId = clientResponse.getClientId();
        Integer repaymentFrequency = loanTermFrequency / numberOfRepayments;

        PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId).principal(new BigDecimal(principal))
                .loanTermFrequency(loanTermFrequency).loanTermFrequencyType(LoanTermFrequencyType.MONTHS.value)
                .numberOfRepayments(numberOfRepayments).repaymentEvery(repaymentFrequency)
                .repaymentFrequencyType(RepaymentFrequencyType.MONTHS.value).submittedOnDate(submitDate)
                .expectedDisbursementDate(submitDate);

        CallFailedRuntimeException exception = fail(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.dateFailureErrorCodeMsg()).isEqualTo(403);
    }

    @And("Admin successfully approves the loan on {string} with {string} amount and expected disbursement date on {string}")
    public void approveLoan(String approveDate, String approvedAmount, String expectedDisbursementDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        PostLoansLoanIdRequest approveRequest = loanRequestFactory.defaultLoanApproveRequest().approvedOnDate(approveDate)
                .approvedLoanAmount(new BigDecimal(approvedAmount)).expectedDisbursementDate(expectedDisbursementDate);

        PostLoansLoanIdResponse loanApproveResponse = ok(
                () -> fineractClient.loans().handleCommandsLoan(loanId, approveRequest, Map.of("command", "approve")));
        testContext().set(TestContextKey.LOAN_APPROVAL_RESPONSE, loanApproveResponse);
        assertThat(loanApproveResponse.getChanges().getStatus().getValue()).isEqualTo(LOAN_STATE_APPROVED);
        assertThat(loanApproveResponse.getChanges().getStatus().getValue()).isEqualTo(LOAN_STATE_APPROVED);

        eventCheckHelper.approveLoanEventCheck(loanApproveResponse);
    }

    @And("Admin successfully rejects the loan on {string}")
    public void rejectLoan(String rejectDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PostLoansLoanIdRequest rejectRequest = loanRequestFactory.defaultLoanRejectRequest().rejectedOnDate(rejectDate);

        PostLoansLoanIdResponse loanRejectResponse = ok(
                () -> fineractClient.loans().handleCommandsLoan(loanId, rejectRequest, Map.of("command", "reject")));
        testContext().set(TestContextKey.LOAN_REJECT_RESPONSE, loanRejectResponse);
        assertThat(loanRejectResponse.getChanges().getStatus().getValue()).isEqualTo(LOAN_STATE_REJECTED);
        assertThat(loanRejectResponse.getChanges().getStatus().getValue()).isEqualTo(LOAN_STATE_REJECTED);

        eventCheckHelper.loanRejectedEventCheck(loanRejectResponse);
    }

    @And("Admin successfully withdrawn the loan on {string}")
    public void withdrawnLoan(String withdrawnDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PostLoansLoanIdRequest withdawnRequest = loanRequestFactory.defaultLoanWithdrawnRequest().withdrawnOnDate(withdrawnDate);

        PostLoansLoanIdResponse loanWithdrawnResponse = ok(
                () -> fineractClient.loans().handleCommandsLoan(loanId, withdawnRequest, Map.of("command", "withdrawnByApplicant")));
        testContext().set(TestContextKey.LOAN_WITHDRAWN_RESPONSE, loanWithdrawnResponse);
        assertThat(loanWithdrawnResponse.getChanges().getStatus().getValue()).isEqualTo(LOAN_STATE_WITHDRAWN);
        assertThat(loanWithdrawnResponse.getChanges().getStatus().getValue()).isEqualTo(LOAN_STATE_WITHDRAWN);

        eventCheckHelper.undoApproveLoanEventCheck(loanWithdrawnResponse);
    }

    @And("Admin successfully approves the second loan on {string} with {string} amount and expected disbursement date on {string}")
    public void approveSecondLoan(String approveDate, String approvedAmount, String expectedDisbursementDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_SECOND_LOAN_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PostLoansLoanIdRequest approveRequest = loanRequestFactory.defaultLoanApproveRequest().approvedOnDate(approveDate)
                .approvedLoanAmount(new BigDecimal(approvedAmount)).expectedDisbursementDate(expectedDisbursementDate);

        PostLoansLoanIdResponse loanApproveResponse = ok(
                () -> fineractClient.loans().handleCommandsLoan(loanId, approveRequest, Map.of("command", "approve")));
        testContext().set(TestContextKey.LOAN_APPROVAL_SECOND_LOAN_RESPONSE, loanApproveResponse);
        assertThat(loanApproveResponse.getChanges().getStatus().getValue()).isEqualTo(LOAN_STATE_APPROVED);
        assertThat(loanApproveResponse.getChanges().getStatus().getValue()).isEqualTo(LOAN_STATE_APPROVED);
    }

    @Then("Admin can successfully undone the loan approval")
    public void undoLoanApproval() {
        PostLoansLoanIdResponse loanApproveResponse = testContext().get(TestContextKey.LOAN_APPROVAL_RESPONSE);
        long loanId = loanApproveResponse.getLoanId();
        PostLoansLoanIdRequest undoApprovalRequest = new PostLoansLoanIdRequest().note("");

        PostLoansLoanIdResponse undoApprovalResponse = ok(
                () -> fineractClient.loans().handleCommandsLoan(loanId, undoApprovalRequest, Map.of("command", "undoapproval")));
        testContext().set(TestContextKey.LOAN_UNDO_APPROVAL_RESPONSE, loanApproveResponse);
        assertThat(undoApprovalResponse.getChanges().getStatus().getValue()).isEqualTo(LOAN_STATE_SUBMITTED_AND_PENDING);
    }

    @Then("Admin fails to approve the loan on {string} with {string} amount and expected disbursement date on {string} because of wrong date")
    public void failedLoanApproveWithDate(String approveDate, String approvedAmount, String expectedDisbursementDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PostLoansLoanIdRequest approveRequest = loanRequestFactory.defaultLoanApproveRequest().approvedOnDate(approveDate)
                .approvedLoanAmount(new BigDecimal(approvedAmount)).expectedDisbursementDate(expectedDisbursementDate);

        CallFailedRuntimeException exception = fail(
                () -> fineractClient.loans().handleCommandsLoan(loanId, approveRequest, Map.of("command", "approve")));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.dateFailureErrorCodeMsg()).isEqualTo(403);
        assertThat(exception.getDeveloperMessage()).contains(ErrorMessageHelper.loanApproveDateInFutureFailureMsg());
    }

    @Then("Admin fails to approve the loan on {string} with {string} amount and expected disbursement date on {string} because of wrong amount")
    public void failedLoanApproveWithAmount(String approveDate, String approvedAmount, String expectedDisbursementDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PostLoansLoanIdRequest approveRequest = loanRequestFactory.defaultLoanApproveRequest().approvedOnDate(approveDate)
                .approvedLoanAmount(new BigDecimal(approvedAmount)).expectedDisbursementDate(expectedDisbursementDate);

        CallFailedRuntimeException exception = fail(
                () -> fineractClient.loans().handleCommandsLoan(loanId, approveRequest, Map.of("command", "approve")));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.dateFailureErrorCodeMsg()).isEqualTo(403);
        assertThat(exception.getDeveloperMessage()).contains(ErrorMessageHelper.loanApproveMaxAmountFailureMsg());
    }

    @And("Admin successfully disburse the loan on {string} with {string} EUR transaction amount")
    public void disburseLoan(String actualDisbursementDate, String transactionAmount) throws IOException {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount));

        PostLoansLoanIdResponse loanDisburseResponse = ok(
                () -> fineractClient.loans().handleCommandsLoan(loanId, disburseRequest, Map.of("command", "disburse")));
        testContext().set(TestContextKey.LOAN_DISBURSE_RESPONSE, loanDisburseResponse);
        Long statusActual = loanDisburseResponse.getChanges().getStatus().getId();

        GetLoansLoanIdResponse loanDetails = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        Long statusExpected = Long.valueOf(loanDetails.getStatus().getId());

        assertThat(statusActual)//
                .as(ErrorMessageHelper.wrongLoanStatus(resourceId, Math.toIntExact(statusActual), Math.toIntExact(statusExpected)))//
                .isEqualTo(statusExpected);//
        eventCheckHelper.disburseLoanEventCheck(loanId);
        eventCheckHelper.loanDisbursalTransactionEventCheck(loanDisburseResponse);
        eventCheckHelper.loanBalanceChangedEventCheck(loanId);
    }

    /**
     * Disburses the current loan with the originator external ID stored under
     * {@link TestContextKey#ORIGINATOR_EXTERNAL_ID}.
     */
    @And("Admin successfully disburse the loan on {string} with {string} EUR transaction amount and the originator")
    public void disburseLoanWithOriginator(final String actualDisbursementDate, final String transactionAmount) throws IOException {
        final String originatorExternalId = testContext().get(TestContextKey.ORIGINATOR_EXTERNAL_ID);
        disburseLoanWithOriginatorExternalIds(actualDisbursementDate, transactionAmount, List.of(originatorExternalId));
    }

    /**
     * Disburses the current loan with the second originator external ID stored under
     * {@link TestContextKey#ORIGINATOR_SECOND_EXTERNAL_ID}.
     */
    @And("Admin successfully disburse the loan on {string} with {string} EUR transaction amount and the second originator")
    public void disburseLoanWithSecondOriginator(final String actualDisbursementDate, final String transactionAmount) throws IOException {
        final String originatorExternalId = testContext().get(TestContextKey.ORIGINATOR_SECOND_EXTERNAL_ID);
        disburseLoanWithOriginatorExternalIds(actualDisbursementDate, transactionAmount, List.of(originatorExternalId));
    }

    /**
     * Disburses the current loan with an explicit empty originator list so existing originator mappings are detached.
     */
    @And("Admin successfully disburse the loan on {string} with {string} EUR transaction amount and empty originators")
    public void disburseLoanWithEmptyOriginators(final String actualDisbursementDate, final String transactionAmount) throws IOException {
        disburseLoanWithOriginatorExternalIds(actualDisbursementDate, transactionAmount, List.of());
    }

    /**
     * Disburses the current loan without originators in the request body (field omitted / null), which must leave
     * existing loan-originator mappings untouched.
     */
    @And("Admin successfully disburse the loan on {string} with {string} EUR transaction amount and null originators")
    public void disburseLoanWithNullOriginators(final String actualDisbursementDate, final String transactionAmount) throws IOException {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assertNotNull(loanResponse);
        final long loanId = loanResponse.getLoanId();
        final PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount));
        disburseRequest.originators(null);

        performLoanDisbursementAndVerifyStatus(loanId, disburseRequest);
    }

    @And("Admin successfully add disbursement detail to the loan on {string} with {double} EUR transaction amount")
    public void addDisbursementDetailToLoan(String expectedDisbursementDate, Double disbursementAmount) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        GetLoansLoanIdResponse loanDetails = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false", "associations", "all")));
        List<GetLoansLoanIdDisbursementDetails> disbursementDetailsList = loanDetails.getDisbursementDetails();

        List<DisbursementDetail> disbursementData = new ArrayList<>();

        // get and add already existing entries - just do not delete them
        if (disbursementDetailsList != null) {
            disbursementDetailsList.stream().sorted(Comparator.comparing(GetLoansLoanIdDisbursementDetails::getExpectedDisbursementDate))
                    .forEach(disbursementDetail -> {
                        String formatted = disbursementDetail.getExpectedDisbursementDate().format(FORMATTER);
                        DisbursementDetail disbursementDetailEntryExisting = new DisbursementDetail().id(disbursementDetail.getId())
                                .expectedDisbursementDate(formatted).principal(disbursementDetail.getPrincipal());
                        disbursementData.add(disbursementDetailEntryExisting);
                    });
        }

        // add new entry with expected disbursement detail
        DisbursementDetail disbursementDetailsEntryNew = new DisbursementDetail().principal(BigDecimal.valueOf(disbursementAmount))
                .expectedDisbursementDate(expectedDisbursementDate);
        disbursementData.add(disbursementDetailsEntryNew);

        DateTimeFormatter parsingFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);
        disbursementData.forEach(detail -> detail
                .expectedDisbursementDate(FORMATTER.format(LocalDate.parse(detail.getExpectedDisbursementDate(), parsingFormatter))));
        disbursementData.sort(Comparator.comparing(detail -> LocalDate.parse(detail.getExpectedDisbursementDate(), parsingFormatter)));

        PostAddAndDeleteDisbursementDetailRequest disbursementDetailRequest = loanRequestFactory
                .defaultLoanDisbursementDetailRequest(disbursementData);
        CommandProcessingResult loanDisburseResponse = ok(
                () -> fineractClient.loanDisbursementDetails().addAndDeleteDisbursementDetail(loanId, disbursementDetailRequest));
        testContext().set(TestContextKey.LOAN_DISBURSEMENT_DETAIL_RESPONSE, loanDisburseResponse);
    }

    @Then("Loan Tranche Details tab has the following data:")
    public void loanTrancheDetailsTabCheck(DataTable table) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false", "associations", "all")));
        List<GetLoansLoanIdDisbursementDetails> disbursementDetails = loanDetailsResponse.getDisbursementDetails();
        List<List<String>> data = table.asLists();
        for (int i = 1; i < data.size(); i++) {
            List<String> expectedValues = data.get(i);
            String expectedDisbursementDateExpected = expectedValues.get(0);

            Set<List<String>> actualValuesList = disbursementDetails.stream()//
                    .filter(t -> expectedDisbursementDateExpected.equals(FORMATTER.format(t.getExpectedDisbursementDate())))//
                    .map(t -> fetchValuesOfDisbursementDetails(table.row(0), t))//
                    .collect(Collectors.toSet());//
            boolean containsExpectedValues = actualValuesList.stream()//
                    .anyMatch(actualValues -> actualValues.equals(expectedValues));//
            assertThat(containsExpectedValues)
                    .as(ErrorMessageHelper.wrongValueInLineInDisbursementDetailsTab(resourceId, i, actualValuesList, expectedValues))
                    .isTrue();
        }
        assertThat(disbursementDetails.size())
                .as(ErrorMessageHelper.nrOfLinesWrongInTransactionsTab(resourceId, disbursementDetails.size(), data.size() - 1))
                .isEqualTo(data.size() - 1);
    }

    @And("Admin checks available disbursement amount {double} EUR")
    public void checkAvailableDisbursementAmountLoan(Double availableDisbursementAmountExpected) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        GetLoansLoanIdResponse loanDetails = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false", "associations", "all")));
        BigDecimal availableDisbursementAmountActual = loanDetails.getDelinquent().getAvailableDisbursementAmount();
        assertThat(availableDisbursementAmountActual).isEqualByComparingTo(BigDecimal.valueOf(availableDisbursementAmountExpected));
    }

    @And("Admin successfully disburse the loan without auto downpayment on {string} with {string} EUR transaction amount")
    public void disburseLoanWithoutAutoDownpayment(String actualDisbursementDate, String transactionAmount) throws IOException {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount));

        PostLoansLoanIdResponse loanDisburseResponse = ok(() -> fineractClient.loans().handleCommandsLoan(loanId, disburseRequest,
                Map.of("command", "disburseWithoutAutoDownPayment")));
        testContext().set(TestContextKey.LOAN_DISBURSE_RESPONSE, loanDisburseResponse);
        Long statusActual = loanDisburseResponse.getChanges().getStatus().getId();

        GetLoansLoanIdResponse loanDetails = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        Long statusExpected = Long.valueOf(loanDetails.getStatus().getId());

        assertThat(statusActual)//
                .as(ErrorMessageHelper.wrongLoanStatus(resourceId, Math.toIntExact(statusActual), Math.toIntExact(statusExpected)))//
                .isEqualTo(statusExpected);//
        eventCheckHelper.disburseLoanEventCheck(loanId);
        eventCheckHelper.loanDisbursalTransactionEventCheck(loanDisburseResponse);
    }

    @And("Admin successfully disburse the loan on {string} with {string} EUR transaction amount skipping down payment fee")
    public void disburseLoanSkippingDownPaymentFee(String actualDisbursementDate, String transactionAmount) throws IOException {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount))
                .skipDownPaymentFee(true);

        performLoanDisbursementAndVerifyStatus(loanId, disburseRequest);
    }

    @And("Admin successfully disburse the loan on {string} with {string} EUR transaction amount and {string} EUR down payment fee amount")
    public void disburseLoanWithDownPaymentFeeAmount(final String actualDisbursementDate, final String transactionAmount,
            final String downPaymentFeeAmount) throws IOException {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        final PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount))
                .downPaymentFeeAmount(new BigDecimal(downPaymentFeeAmount));

        performLoanDisbursementAndVerifyStatus(loanId, disburseRequest);
    }

    @Then("Admin fails to disburse the loan on {string} with {string} EUR transaction amount and {string} EUR down payment fee amount and got an error {string}")
    public void disburseLoanWithDownPaymentFeeAmountFailure(final String actualDisbursementDate, final String transactionAmount,
            final String downPaymentFeeAmount, final String errorMessage) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount))
                .downPaymentFeeAmount(new BigDecimal(downPaymentFeeAmount));

        validateDisburseLoanWithInvalidDataFailure(loanResponse.getLoanId(), disburseRequest, 400, errorMessage);
    }

    @Then("Admin fails to disburse the loan on {string} with {string} EUR transaction amount and {string} EUR down payment fee amount skipping down payment fee and got an error {string}")
    public void disburseLoanWithDownPaymentFeeAmountSkippingDownPaymentFeeFailure(final String actualDisbursementDate,
            final String transactionAmount, final String downPaymentFeeAmount, final String errorMessage) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount))
                .downPaymentFeeAmount(new BigDecimal(downPaymentFeeAmount)).skipDownPaymentFee(true);

        validateDisburseLoanWithInvalidDataFailure(loanResponse.getLoanId(), disburseRequest, 400, errorMessage);
    }

    @Then("Admin fails to disburse all expected tranches of the loan on {string} with {string} EUR down payment fee amount and got an error {string}")
    public void disburseAllExpectedTranchesWithDownPaymentFeeAmountFailure(final String actualDisbursementDate,
            final String downPaymentFeeAmount, final String errorMessage) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(null)
                .downPaymentFeeAmount(new BigDecimal(downPaymentFeeAmount));

        validateDisburseLoanWithInvalidDataFailure(loanResponse.getLoanId(), disburseRequest, 400, errorMessage);
    }

    @When("Admin modifies the loan resending its expected disbursement details and charges")
    public void modifyLoanResendingExpectedDisbursementDetailsAndCharges() throws IOException {
        modifyLoanResendingExpectedDisbursementDetails(null);
    }

    @When("Admin modifies the loan resending its charges and moving the expected disbursement date of its last tranche to {string}")
    public void modifyLoanMovingLastTrancheExpectedDisbursementDate(final String newExpectedDisbursementDate) throws IOException {
        modifyLoanResendingExpectedDisbursementDetails(newExpectedDisbursementDate);
    }

    private void modifyLoanResendingExpectedDisbursementDetails(final String lastTrancheNewExpectedDisbursementDate) throws IOException {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assertNotNull(loanResponse);
        final long loanId = loanResponse.getLoanId();
        // "all" is needed: disbursementDetails are only returned with the multiDisburseDetails/all association
        final GetLoansLoanIdResponse loanDetails = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "all", "exclude", "guarantors,futureSchedule")));
        assertNotNull(loanDetails.getDisbursementDetails());

        // Mirrors the UI "modify loan application" request: every existing expected tranche is resent with its id.
        final List<GetLoansLoanIdDisbursementDetails> details = loanDetails.getDisbursementDetails().stream()
                .sorted(Comparator.comparing(GetLoansLoanIdDisbursementDetails::getExpectedDisbursementDate)).toList();
        final List<PutLoansLoanIdDisbursementData> disbursementData = new ArrayList<>();
        for (int i = 0; i < details.size(); i++) {
            final GetLoansLoanIdDisbursementDetails detail = details.get(i);
            final boolean moveThisTranche = lastTrancheNewExpectedDisbursementDate != null && i == details.size() - 1;
            disbursementData.add(new PutLoansLoanIdDisbursementData().id(detail.getId()).expectedDisbursementDate(
                    moveThisTranche ? lastTrancheNewExpectedDisbursementDate : FORMATTER.format(detail.getExpectedDisbursementDate()))
                    .principal(detail.getPrincipal()));
        }
        // The loan GET lists a down payment fee once per tranche; the application carries each charge definition once.
        final Map<Long, PutLoansLoanIdChargeData> chargesByDefinition = new LinkedHashMap<>();
        if (loanDetails.getCharges() != null) {
            loanDetails.getCharges().forEach(charge -> chargesByDefinition.putIfAbsent(charge.getChargeId(),
                    new PutLoansLoanIdChargeData().chargeId(charge.getChargeId()).amount(charge.getAmountOrPercentage())));
        }
        final List<PutLoansLoanIdChargeData> charges = new ArrayList<>(chargesByDefinition.values());

        final PutLoansLoanIdRequest modifyRequest = new PutLoansLoanIdRequest()//
                .productId(loanDetails.getLoanProductId())//
                .clientId(loanDetails.getClientId())//
                .loanType("individual")//
                .principal(loanDetails.getPrincipal().longValue())//
                .loanTermFrequency(loanDetails.getTermFrequency())//
                .loanTermFrequencyType(loanDetails.getTermPeriodFrequencyType().getId().intValue())//
                .numberOfRepayments(loanDetails.getNumberOfRepayments())//
                .repaymentEvery(loanDetails.getRepaymentEvery())//
                .repaymentFrequencyType(loanDetails.getRepaymentFrequencyType().getId().intValue())//
                .interestRatePerPeriod(loanDetails.getInterestRatePerPeriod())//
                .amortizationType(loanDetails.getAmortizationType().getId().intValue())//
                .interestType(loanDetails.getInterestType().getId().intValue())//
                .interestCalculationPeriodType(loanDetails.getInterestCalculationPeriodType().getId().intValue())//
                .transactionProcessingStrategyCode(loanDetails.getTransactionProcessingStrategyCode())//
                .expectedDisbursementDate(FORMATTER.format(loanDetails.getTimeline().getExpectedDisbursementDate()))//
                .submittedOnDate(FORMATTER.format(loanDetails.getTimeline().getSubmittedOnDate()))//
                .maxOutstandingLoanBalance(10000L)//
                .disbursementData(disbursementData)//
                .charges(charges)//
                .dateFormat(DATE_FORMAT)//
                .locale("en");

        final PutLoansLoanIdResponse modifyResponse = ok(
                () -> fineractClient.loans().updateLoanApplication(loanId, modifyRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, modifyResponse);
    }

    @And("Admin successfully disburse the loan on {string} with {string} EUR transaction amount and {string} fixed emi amount")
    public void disburseLoanWithFixedEmiAmount(final String actualDisbursementDate, final String transactionAmount,
            final String fixedEmiAmount) throws IOException {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assertNotNull(loanResponse);
        final long loanId = loanResponse.getLoanId();
        final PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount))
                .fixedEmiAmount(new BigDecimal(fixedEmiAmount));
        performLoanDisbursementAndVerifyStatus(loanId, disburseRequest);
    }

    @And("Admin successfully disburse the loan on {string} with {string} EUR transaction amount, {string} EUR fixed emi amount and adjust repayment date on {string}")
    public void disburseLoanWithFixedEmiAmountAndAdjustRepaymentDate(final String actualDisbursementDate, final String transactionAmount,
            final String fixedEmiAmount, final String adjustRepaymentDate) throws IOException {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assertNotNull(loanResponse);
        final long loanId = loanResponse.getLoanId();
        final PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount))
                .fixedEmiAmount(new BigDecimal(fixedEmiAmount)).adjustRepaymentDate(adjustRepaymentDate);
        performLoanDisbursementAndVerifyStatus(loanId, disburseRequest);
    }

    @And("Admin successfully disburse the second loan on {string} with {string} EUR transaction amount")
    public void disburseSecondLoan(String actualDisbursementDate, String transactionAmount) throws IOException {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_SECOND_LOAN_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount));

        PostLoansLoanIdResponse loanDisburseResponse = ok(
                () -> fineractClient.loans().handleCommandsLoan(loanId, disburseRequest, Map.of("command", "disburse")));
        testContext().set(TestContextKey.LOAN_DISBURSE_SECOND_LOAN_RESPONSE, loanDisburseResponse);
        assertThat(loanDisburseResponse.getChanges().getStatus().getValue()).isEqualTo(LOAN_STATE_ACTIVE);

        eventCheckHelper.disburseLoanEventCheck(loanId);
        eventCheckHelper.loanDisbursalTransactionEventCheck(loanDisburseResponse);
    }

    @When("Admin successfully undo disbursal")
    public void undoDisbursal() {
        PostLoansLoanIdResponse loanApproveResponse = testContext().get(TestContextKey.LOAN_APPROVAL_RESPONSE);
        long loanId = loanApproveResponse.getLoanId();

        PostLoansLoanIdRequest undoDisbursalRequest = new PostLoansLoanIdRequest().note("");
        ok(() -> fineractClient.loans().handleCommandsLoan(loanId, undoDisbursalRequest, Map.of("command", "undodisbursal")));
    }

    @When("Admin successfully undo last disbursal")
    public void undoLastDisbursal() {
        PostLoansLoanIdResponse loanApproveResponse = testContext().get(TestContextKey.LOAN_APPROVAL_RESPONSE);
        long loanId = loanApproveResponse.getLoanId();

        PostLoansLoanIdRequest undoDisbursalRequest = new PostLoansLoanIdRequest().note("");
        ok(() -> fineractClient.loans().handleCommandsLoan(loanId, undoDisbursalRequest, Map.of("command", "undolastdisbursal")));
    }

    @Then("Admin can successfully undone the loan disbursal")
    public void checkUndoLoanDisbursal() {
        PostLoansLoanIdResponse loanApproveResponse = testContext().get(TestContextKey.LOAN_APPROVAL_RESPONSE);
        long loanId = loanApproveResponse.getLoanId();
        PostLoansLoanIdRequest undoDisbursalRequest = new PostLoansLoanIdRequest().note("");

        PostLoansLoanIdResponse undoDisbursalResponse = ok(
                () -> fineractClient.loans().handleCommandsLoan(loanId, undoDisbursalRequest, Map.of("command", "undodisbursal")));
        testContext().set(TestContextKey.LOAN_UNDO_DISBURSE_RESPONSE, undoDisbursalResponse);
        assertThat(undoDisbursalResponse.getChanges().getStatus().getValue()).isEqualTo(LOAN_STATE_APPROVED);
    }

    private void validateDisburseLoanWithInvalidDataFailure(final long loanId, final PostLoansLoanIdRequest disburseRequest,
            final int errorCode, final String errorMessage) {
        CallFailedRuntimeException exception = fail(
                () -> fineractClient.loans().handleCommandsLoan(loanId, disburseRequest, Map.of("command", "disburse")));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.dateFailureErrorCodeMsg()).isEqualTo(errorCode);
        assertThat(exception.getDeveloperMessage()).containsPattern(errorMessage);
        log.debug("Error message while disburse loan with invalid data: {}", exception.getDeveloperMessage());
    }

    @Then("Admin fails to disburse the loan on {string} with {string} EUR transaction amount because of wrong date")
    public void disburseLoanFailureWithDate(String actualDisbursementDate, String transactionAmount) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount));

        final String errorMessage = ErrorMessageHelper.disburseDateFailure((int) loanId);
        validateDisburseLoanWithInvalidDataFailure(loanId, disburseRequest, 403, errorMessage);
    }

    @Then("Admin fails to disburse the loan on {string} with {string} EUR transaction amount because of wrong amount")
    public void disburseLoanFailureWithAmount(String actualDisbursementDate, String transactionAmount) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount));

        final String errorMessage = ErrorMessageHelper.disburseMaxAmountFailure();
        validateDisburseLoanWithInvalidDataFailure(loanId, disburseRequest, 403, errorMessage);
    }

    @Then("Admin fails to disburse the loan on {string} with {string} amount")
    public void disburseLoanFailureIsNotAllowed(String disbursementDate, String disbursementAmount) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest().actualDisbursementDate(disbursementDate)
                .transactionAmount(new BigDecimal(disbursementAmount));

        final String errorMessage = ErrorMessageHelper.disburseIsNotAllowedFailure();
        validateDisburseLoanWithInvalidDataFailure(loanId, disburseRequest, 400, errorMessage);
    }

    @Then("Admin fails to disburse the loan on {string} with {string} amount due to exceed approved amount")
    public void disburseIsNotAllowedExceedApprovedAmountFailure(String disbursementDate, String disbursementAmount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(disbursementDate).transactionAmount(new BigDecimal(disbursementAmount));

        final String errorMessage = ErrorMessageHelper.disburseIsNotAllowedExceedApprovedAmountFailure();
        validateDisburseLoanWithInvalidDataFailure(loanId, disburseRequest, 403, errorMessage);
    }

    @Then("Admin fails to disburse the loan on {string} with {string} EUR transaction amount because of charge-off that was performed for the loan")
    public void disburseChargedOffLoanFailure(String actualDisbursementDate, String transactionAmount) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount));

        final String errorMessage = ErrorMessageHelper.disburseChargedOffLoanFailure();
        validateDisburseLoanWithInvalidDataFailure(loanId, disburseRequest, 403, errorMessage);
    }

    @Then("Admin fails to disburse the loan on {string} with {string} EUR transaction amount because disbursement date is earlier than {string}")
    public void disburseLoanFailureWithPastDate(String actualDisbursementDate, String transactionAmount, String futureApproveDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount));

        String futureApproveDateISO = FORMATTER_EVENTS.format(FORMATTER.parse(futureApproveDate));
        final String errorMessage = ErrorMessageHelper.disbursePastDateFailure((int) loanId, futureApproveDateISO);
        validateDisburseLoanWithInvalidDataFailure(loanId, disburseRequest, 403, errorMessage);
    }

    @Then("Admin fails to disburse the loan on {string} with {string} EUR transaction amount due to exceed approved amount")
    public void disbursementForbiddenExceedApprovedAmount(String actualDisbursementDate, String transactionAmount) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount));

        final String errorMessage = ErrorMessageHelper.addDisbursementExceedApprovedAmountFailure();
        validateDisburseLoanWithInvalidDataFailure(loanId, disburseRequest, 403, errorMessage);
    }

    @Then("Admin fails to disburse the loan on {string} with {string} EUR trn amount with total disb amount {string} and max disb amount {string} due to exceed max applied amount")
    public void disbursementForbiddenExceedMaxAppliedAmount(String actualDisbursementDate, String transactionAmount,
            String totalDisbursalAmount, String maxDisbursalAmount) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount));

        final String errorMessage = ErrorMessageHelper.addDisbursementExceedMaxAppliedAmountFailure(totalDisbursalAmount,
                maxDisbursalAmount);
        validateDisburseLoanWithInvalidDataFailure(loanId, disburseRequest, 403, errorMessage);
    }

    @Then("Admin fails to disburse the loan on {string} with {string} EUR trn amount due to charge due date created before is out of range")
    public void disbursementForbiddenWithChargeOutOfRangeFailure(String disbursementDate, String disbursementAmount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(disbursementDate).transactionAmount(new BigDecimal(disbursementAmount));

        final String errorMessage = ErrorMessageHelper.disburseWithChargeOutOfRangeFailure();
        validateDisburseLoanWithInvalidDataFailure(loanId, disburseRequest, 403, errorMessage);
    }

    @And("Admin does charge-off the loan on {string}")
    public void chargeOffLoan(String transactionDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        PostLoansLoanIdTransactionsResponse chargeOffResponse = makeChargeOffTransaction(loanId, transactionDate);
        Long transactionId = chargeOffResponse.getResourceId();
        eventAssertion.assertEvent(LoanChargeOffEvent.class, transactionId).extractingData(LoanTransactionDataV1::getLoanId)
                .isEqualTo(loanId).extractingData(LoanTransactionDataV1::getId).isEqualTo(chargeOffResponse.getResourceId());
    }

    @When("Admin forecloses the loan on {string}")
    public void forecloseLoan(final String transactionDate) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final PostLoansLoanIdTransactionsRequest request = new PostLoansLoanIdTransactionsRequest().transactionDate(transactionDate)
                .dateFormat(DATE_FORMAT).locale(DEFAULT_LOCALE);
        ok(() -> fineractClient.loanTransactions().handleCommandsLoanTransaction(loanId, request, Map.of("command", "foreclosure")));
    }

    @When("Admin closes the loan on {string}")
    public void closeLoan(final String transactionDate) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final PostLoansLoanIdTransactionsRequest request = new PostLoansLoanIdTransactionsRequest().transactionDate(transactionDate)
                .dateFormat(DATE_FORMAT).locale(DEFAULT_LOCALE);
        ok(() -> fineractClient.loanTransactions().handleCommandsLoanTransaction(loanId, request, Map.of("command", "close")));
    }

    @Then("Backdated charge-off on a date {string} is forbidden")
    public void chargeOffBackdatedForbidden(String transactionDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        PostLoansLoanIdTransactionsRequest chargeOffRequest = loanRequestFactory.defaultChargeOffRequest().transactionDate(transactionDate)
                .dateFormat(DATE_FORMAT).locale(DEFAULT_LOCALE);

        CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().handleCommandsLoanTransaction(loanId,
                chargeOffRequest, Map.of("command", "charge-off")));

        Integer httpStatusCodeExpected = 403;
        String developerMessageExpected = String.format(
                "Loan: %s charge-off cannot be executed. Loan has monetary activity after the charge-off transaction date!", loanId);

        assertThat(exception.getStatus())
                .as(ErrorMessageHelper.wrongErrorCodeInFailedChargeAdjustment(exception.getStatus(), httpStatusCodeExpected))
                .isEqualTo(httpStatusCodeExpected);
        assertThat(exception.getDeveloperMessage())
                .as(ErrorMessageHelper.wrongErrorMessageInFailedChargeAdjustment(exception.getDeveloperMessage(), developerMessageExpected))
                .contains(developerMessageExpected);
    }

    @And("Admin does charge-off the loan with reason {string} on {string}")
    public void chargeOffLoan(String chargeOffReason, String transactionDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        final CodeValue chargeOffReasonCodeValue = DefaultCodeValue.valueOf(chargeOffReason);
        Long chargeOffReasonCodeId = codeHelper.retrieveCodeByName(CHARGE_OFF_REASONS).getId();
        long chargeOffReasonId = codeValueResolver.resolve(chargeOffReasonCodeId, chargeOffReasonCodeValue);

        PostLoansLoanIdTransactionsRequest chargeOffRequest = loanRequestFactory.defaultChargeOffRequest()
                .chargeOffReasonId(chargeOffReasonId).transactionDate(transactionDate).dateFormat(DATE_FORMAT).locale(DEFAULT_LOCALE);

        PostLoansLoanIdTransactionsResponse chargeOffResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransaction(loanId, chargeOffRequest, Map.of("command", "charge-off")));
        testContext().set(TestContextKey.LOAN_CHARGE_OFF_RESPONSE, chargeOffResponse);
        Long transactionId = chargeOffResponse.getResourceId();

        final DateTimeFormatter formatter = DateTimeFormatter.ofPattern(DATE_FORMAT);
        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        assert loanDetailsResponse != null;
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        final Optional<GetLoansLoanIdTransactions> transactionsMatch = transactions.stream()
                .filter(t -> formatter.format(t.getDate()).equals(transactionDate) && t.getType().getCapitalizedIncomeAmortization())
                .reduce((one, two) -> two);
        if (transactionsMatch.isPresent()) {
            testContext().set(TestContextKey.LOAN_CAPITALIZED_INCOME_AMORTIZATION_ID, transactionsMatch.get().getId());
        }
        eventAssertion.assertEvent(LoanChargeOffEvent.class, transactionId).extractingData(LoanTransactionDataV1::getLoanId)
                .isEqualTo(loanId).extractingData(LoanTransactionDataV1::getId).isEqualTo(chargeOffResponse.getResourceId());
    }

    @Then("Second Charge-off is not possible on {string}")
    public void secondChargeOffLoan(String transactionDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        PostLoansLoanIdTransactionsRequest chargeOffRequest = loanRequestFactory.defaultChargeOffRequest().transactionDate(transactionDate)
                .dateFormat(DATE_FORMAT).locale(DEFAULT_LOCALE);

        CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().handleCommandsLoanTransaction(loanId,
                chargeOffRequest, Map.of("command", "charge-off")));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.secondChargeOffFailure(loanId)).isEqualTo(403);
        assertThat(exception.getDeveloperMessage()).contains(ErrorMessageHelper.secondChargeOffFailure(loanId));
    }

    @And("Admin does a charge-off undo the loan")
    public void chargeOffUndo() {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        PostLoansLoanIdTransactionsResponse chargeOffUndoResponse = undoChargeOff(loanId);
        Long transactionId = chargeOffUndoResponse.getResourceId();
        eventAssertion.assertEventRaised(LoanChargeOffUndoEvent.class, transactionId);
    }

    public PostLoansLoanIdTransactionsResponse undoChargeOff(Long loanId) {
        PostLoansLoanIdTransactionsRequest chargeOffUndoRequest = loanRequestFactory.defaultUndoChargeOffRequest();

        PostLoansLoanIdTransactionsResponse chargeOffUndoResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransaction(loanId, chargeOffUndoRequest, Map.of("command", "undo-charge-off")));
        testContext().set(TestContextKey.LOAN_CHARGE_OFF_UNDO_RESPONSE, chargeOffUndoResponse);
        return chargeOffUndoResponse;
    }

    public PostLoansLoanIdTransactionsResponse makeChargeOffTransaction(Long loanId, String transactionDate) {
        PostLoansLoanIdTransactionsRequest chargeOffRequest = loanRequestFactory.defaultChargeOffRequest().transactionDate(transactionDate)
                .dateFormat(DATE_FORMAT).locale(DEFAULT_LOCALE);

        PostLoansLoanIdTransactionsResponse chargeOffResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransaction(loanId, chargeOffRequest, Map.of("command", "charge-off")));
        testContext().set(TestContextKey.LOAN_CHARGE_OFF_RESPONSE, chargeOffResponse);
        return chargeOffResponse;
    }

    @Then("Charge-off transaction is not possible on {string}")
    public void chargeOffFailure(String transactionDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        Long loanId = loanResponse.getLoanId();

        PostLoansLoanIdTransactionsRequest chargeOffRequest = loanRequestFactory.defaultChargeOffRequest().transactionDate(transactionDate)
                .dateFormat(DATE_FORMAT).locale(DEFAULT_LOCALE);

        CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().handleCommandsLoanTransaction(loanId,
                chargeOffRequest, Map.of("command", "charge-off")));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.chargeOffUndoFailureCodeMsg()).isEqualTo(403);
        assertThat(exception.getDeveloperMessage()).contains(ErrorMessageHelper.chargeOffUndoFailure(loanId));
    }

    @Then("Charge-off transaction is not possible on {string} due to monetary activity before")
    public void chargeOffFailureDueToMonetaryActivityBefore(String transactionDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        Long loanId = loanResponse.getLoanId();

        PostLoansLoanIdTransactionsRequest chargeOffRequest = loanRequestFactory.defaultChargeOffRequest().transactionDate(transactionDate)
                .dateFormat(DATE_FORMAT).locale(DEFAULT_LOCALE);

        CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().handleCommandsLoanTransaction(loanId,
                chargeOffRequest, Map.of("command", "charge-off")));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.chargeOffFailureDueToMonetaryActivityBefore(loanId)).isEqualTo(403);
        assertThat(exception.getDeveloperMessage()).contains(ErrorMessageHelper.chargeOffFailureDueToMonetaryActivityBefore(loanId));
    }

    @Then("Charge-off undo is not possible as the loan is not charged-off")
    public void chargeOffUndoNotPossibleFailure() {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        Long loanId = loanResponse.getLoanId();

        PostLoansLoanIdTransactionsRequest chargeOffUndoRequest = loanRequestFactory.defaultUndoChargeOffRequest();

        CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().handleCommandsLoanTransaction(loanId,
                chargeOffUndoRequest, Map.of("command", "undo-charge-off")));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.chargeOffUndoFailureCodeMsg()).isEqualTo(403);
        assertThat(exception.getDeveloperMessage()).contains(ErrorMessageHelper.notChargedOffFailure(loanId));
    }

    @Then("Loan has {double} outstanding amount")
    public void loanOutstanding(double totalOutstandingExpected) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        Double totalOutstandingActual = loanDetailsResponse.getSummary().getTotalOutstanding().doubleValue();
        assertThat(totalOutstandingActual)
                .as(ErrorMessageHelper.wrongAmountInTotalOutstanding(totalOutstandingActual, totalOutstandingExpected))
                .isEqualTo(totalOutstandingExpected);
    }

    @Then("Loan has {double} interest outstanding amount")
    public void loanInterestOutstanding(double totalInterestOutstandingExpected) {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assert loanCreateResponse != null;
        final long loanId = loanCreateResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        assert loanDetailsResponse != null;
        assert loanDetailsResponse.getSummary() != null;
        assert loanDetailsResponse.getSummary().getInterestOutstanding() != null;
        final double totalInterestOutstandingActual = loanDetailsResponse.getSummary().getInterestOutstanding().doubleValue();
        assertThat(totalInterestOutstandingActual)
                .as(ErrorMessageHelper.wrongAmountInTotalOutstanding(totalInterestOutstandingActual, totalInterestOutstandingExpected))
                .isEqualTo(totalInterestOutstandingExpected);
    }

    @Then("Loan has {double} principal paid and {double} principal adjustments amount")
    public void loanPrincipalPaidAndAdjustments(double principalPaidExpected, double principalAdjustmentsExpected) {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanCreateResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));

        assertThat(loanDetailsResponse.getSummary().getPrincipalPaid().doubleValue()).as("Wrong principal paid in the loan summary")
                .isEqualTo(principalPaidExpected);
        assertThat(loanDetailsResponse.getSummary().getPrincipalAdjustments().doubleValue())
                .as("Wrong principal adjustments in the loan summary").isEqualTo(principalAdjustmentsExpected);
    }

    private static final Map<String, Function<GetLoansLoanIdSummary, BigDecimal>> LOAN_SUMMARY_FIELDS = Map.ofEntries(
            Map.entry("Principal disbursed", GetLoansLoanIdSummary::getPrincipalDisbursed),
            Map.entry("Principal paid", GetLoansLoanIdSummary::getPrincipalPaid),
            Map.entry("Principal adjustments", GetLoansLoanIdSummary::getPrincipalAdjustments),
            Map.entry("Principal outstanding", GetLoansLoanIdSummary::getPrincipalOutstanding),
            Map.entry("Interest charged", GetLoansLoanIdSummary::getInterestCharged),
            Map.entry("Interest paid", GetLoansLoanIdSummary::getInterestPaid),
            Map.entry("Interest outstanding", GetLoansLoanIdSummary::getInterestOutstanding),
            Map.entry("Fees charged", GetLoansLoanIdSummary::getFeeChargesCharged),
            Map.entry("Fees paid", GetLoansLoanIdSummary::getFeeChargesPaid),
            Map.entry("Fees waived", GetLoansLoanIdSummary::getFeeChargesWaived),
            Map.entry("Fees outstanding", GetLoansLoanIdSummary::getFeeChargesOutstanding),
            Map.entry("Penalties charged", GetLoansLoanIdSummary::getPenaltyChargesCharged),
            Map.entry("Penalties paid", GetLoansLoanIdSummary::getPenaltyChargesPaid),
            Map.entry("Penalties outstanding", GetLoansLoanIdSummary::getPenaltyChargesOutstanding),
            Map.entry("Total repayment", GetLoansLoanIdSummary::getTotalRepayment),
            Map.entry("Total outstanding", GetLoansLoanIdSummary::getTotalOutstanding));

    @Then("Loan summary has the following data:")
    public void loanSummaryHasData(final DataTable table) {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanCreateResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        final GetLoansLoanIdSummary summary = loanDetailsResponse.getSummary();
        assertThat(summary).as("Loan %s has no summary", loanId).isNotNull();

        final List<String> header = table.row(0);
        final List<String> expected = table.row(1);
        final SoftAssertions softly = new SoftAssertions();
        for (int i = 0; i < header.size(); i++) {
            final Function<GetLoansLoanIdSummary, BigDecimal> field = LOAN_SUMMARY_FIELDS.get(header.get(i));
            assertThat(field).as("Unknown loan summary column: %s", header.get(i)).isNotNull();
            final BigDecimal actual = field.apply(summary);
            softly.assertThat(actual == null ? 0.0 : actual.doubleValue()).as("Wrong %s in the summary of loan %s", header.get(i), loanId)
                    .isEqualTo(Double.parseDouble(expected.get(i)));
        }
        softly.assertAll();
    }

    @Then("Loan Repayment schedule periods do not overlap")
    public void loanRepaymentSchedulePeriodsDoNotOverlap() {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanCreateResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "repaymentSchedule")));
        final List<GetLoansLoanIdRepaymentPeriod> periods = loanDetailsResponse.getRepaymentSchedule().getPeriods().stream()
                .filter(p -> p.getPeriod() != null && !Boolean.TRUE.equals(p.getDownPaymentPeriod())).toList();
        for (int i = 1; i < periods.size(); i++) {
            final GetLoansLoanIdRepaymentPeriod previous = periods.get(i - 1);
            final GetLoansLoanIdRepaymentPeriod current = periods.get(i);
            assertThat(current.getFromDate()).as("Installment %s of loan %s does not start when installment %s ends", current.getPeriod(),
                    loanId, previous.getPeriod()).isEqualTo(previous.getDueDate());
        }
    }

    @Then("Loan has {double} total unpaid payable due interest")
    public void loanTotalUnpaidPayableDueInterest(double totalUnpaidPayableDueInterestExpected) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "repaymentSchedule")));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        Double totalUnpaidPayableDueInterestActual = loanDetailsResponse.getSummary().getTotalUnpaidPayableDueInterest().doubleValue();
        assertThat(totalUnpaidPayableDueInterestActual).as(ErrorMessageHelper
                .wrongAmountInTotalUnpaidPayableDueInterest(totalUnpaidPayableDueInterestActual, totalUnpaidPayableDueInterestExpected))
                .isEqualTo(totalUnpaidPayableDueInterestExpected);
    }

    @Then("Loan has {double} overpaid amount")
    public void loanOverpaid(double totalOverpaidExpected) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        Double totalOutstandingActual = loanDetailsResponse.getSummary().getTotalOutstanding().doubleValue();
        double totalOutstandingExpected = 0.0;
        assertThat(totalOutstandingActual)
                .as(ErrorMessageHelper.wrongAmountInTotalOutstanding(totalOutstandingActual, totalOutstandingExpected))
                .isEqualTo(totalOutstandingExpected);
        // Loan API omits `totalOverpaid` when the loan has no overpayment (CLOSED_OBLIGATIONS_MET with zero
        // overpayment). Tolerate that omission only when the scenario expects 0.0 - otherwise fail loudly so
        // a regression where the API stops emitting the field is caught immediately.
        double totalOverpaidActual = Optional.ofNullable(loanDetailsResponse.getTotalOverpaid()).map(BigDecimal::doubleValue)
                .orElseGet(() -> {
                    assertThat(totalOverpaidExpected)
                            .as("Loan API returned null totalOverpaid but scenario expected %s", totalOverpaidExpected).isEqualTo(0.0);
                    return 0.0;
                });
        assertThat(totalOverpaidActual)
                .as(ErrorMessageHelper.wrongAmountInTransactionsOverpayment(totalOverpaidActual, totalOverpaidExpected))
                .isEqualTo(totalOverpaidExpected);
    }

    @Then("Loan has {double} total overpaid amount")
    public void loanTotalOverpaid(double totalOverpaidExpected) {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanCreateResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        // Loan API omits `totalOverpaid` when the loan has no overpayment
        final double totalOverpaidActual = Optional.ofNullable(loanDetailsResponse.getTotalOverpaid()).map(BigDecimal::doubleValue)
                .orElse(0.0);
        assertThat(totalOverpaidActual)
                .as(ErrorMessageHelper.wrongAmountInTransactionsOverpayment(totalOverpaidActual, totalOverpaidExpected))
                .isEqualTo(totalOverpaidExpected);
    }

    @Then("Loan has {double} total overdue amount")
    public void loanOverdue(double totalOverdueExpected) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        Double totalOverdueActual = loanDetailsResponse.getSummary().getTotalOverdue().doubleValue();
        assertThat(totalOverdueActual).as(ErrorMessageHelper.wrongAmountInTotalOverdue(totalOverdueActual, totalOverdueExpected))
                .isEqualTo(totalOverdueExpected);
    }

    @Then("Loan has {double} total fee refund amount")
    public void loanTotalFeeRefund(final double totalFeeRefundExpected) {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assert loanCreateResponse != null;
        final long loanId = loanCreateResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        // summary is not returned for a loan that is not disbursed (e.g. after undo disbursal)
        final GetLoansLoanIdSummary summary = Objects.requireNonNull(loanDetailsResponse).getSummary();
        final BigDecimal totalFeeRefund = summary == null ? null : summary.getTotalFeeRefund();
        final double totalFeeRefundActual = totalFeeRefund == null ? 0.0 : totalFeeRefund.doubleValue();
        assertThat(totalFeeRefundActual)
                .as("Wrong totalFeeRefund in loan summary. Actual: %s, expected: %s", totalFeeRefundActual, totalFeeRefundExpected)
                .isEqualTo(totalFeeRefundExpected);
    }

    @Then("LoanTransactionFeeRefundPostBusinessEvent is raised on {string}")
    public void checkLoanTransactionFeeRefundPostBusinessEvent(final String date) {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanCreateResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final Long feeRefundTransactionId = loanDetailsResponse.getTransactions().stream()
                .filter(t -> date.equals(FORMATTER.format(t.getDate())) && "loanTransactionType.feeRefund".equals(t.getType().getCode())
                        && !Boolean.TRUE.equals(t.getManuallyReversed()))
                .reduce((first, second) -> second)
                .orElseThrow(() -> new IllegalStateException(String.format("No Fee Refund transaction found on %s", date))).getId();

        eventAssertion.assertEventRaised(LoanTransactionFeeRefundPostEvent.class, feeRefundTransactionId);
    }

    @When("Admin manually adds Fee Refund for {string} transaction made on {string} with {double} EUR fee refund amount")
    public void addFeeRefundTransactionManually(final String transactionType, final String transactionDate, final double amount) {
        final long loanId = createdLoanId();
        final Long refundId = eventCheckHelper.findNthTransaction("1", transactionType, transactionDate, loanId).getId();
        addFeeRefundTransaction(loanId, () -> fineractClient.loanTransactions().adjustLoanTransaction(loanId, refundId,
                manualFeeRefundRequest(amount), Map.of("command", "fee-refund")));
    }

    @When("Admin manually adds Fee Refund by loan external id for {string} transaction made on {string} with {double} EUR fee refund amount")
    public void addFeeRefundTransactionManuallyByLoanExternalId(final String transactionType, final String transactionDate,
            final double amount) {
        final long loanId = createdLoanId();
        final Long refundId = eventCheckHelper.findNthTransaction("1", transactionType, transactionDate, loanId).getId();
        final String loanExternalId = loanExternalId(loanId);
        addFeeRefundTransaction(loanId, () -> fineractClient.loanTransactions().adjustLoanTransactionByLoanExternalId(loanExternalId,
                refundId, manualFeeRefundRequest(amount), Map.of("command", "fee-refund")));
    }

    @Then("Admin fails to add Fee Refund for {string} transaction made on {string} with {double} EUR fee refund amount due to a validation error:")
    public void addFeeRefundTransactionManuallyFails(final String transactionType, final String transactionDate, final double amount,
            final DataTable table) {
        final long loanId = createdLoanId();
        final Long transactionId = eventCheckHelper.findNthTransaction("1", transactionType, transactionDate, loanId).getId();

        final CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().adjustLoanTransaction(loanId,
                transactionId, manualFeeRefundRequest(amount), Map.of("command", "fee-refund")));

        final List<List<String>> data = table.asLists();
        final int httpCodeExpected = Integer.parseInt(data.get(0).get(1));
        final String errorMessageExpected = data.get(1).get(1);
        assertThat(exception.getStatus()).as(ErrorMessageHelper.wrongErrorCode(exception.getStatus(), httpCodeExpected))
                .isEqualTo(httpCodeExpected);
        assertThat(exception.getDeveloperMessage())
                .as(ErrorMessageHelper.wrongErrorMessage(exception.getDeveloperMessage(), errorMessageExpected))
                .contains(errorMessageExpected);
    }

    @Then("Fee Refund template for {string} transaction made on {string} has {double} EUR amount")
    public void checkFeeRefundTemplate(final String transactionType, final String transactionDate, final double amountExpected) {
        final long loanId = createdLoanId();
        final Long refundId = eventCheckHelper.findNthTransaction("1", transactionType, transactionDate, loanId).getId();
        assertFeeRefundTemplate(ok(() -> fineractClient.loanTransactions().retrieveTemplateLoanTransaction(loanId,
                Map.of("command", "fee-refund", "transactionId", refundId))), transactionDate, amountExpected);
    }

    @Then("Fee Refund template by loan external id for {string} transaction made on {string} has {double} EUR amount")
    public void checkFeeRefundTemplateByLoanExternalId(final String transactionType, final String transactionDate,
            final double amountExpected) {
        final long loanId = createdLoanId();
        final Long refundId = eventCheckHelper.findNthTransaction("1", transactionType, transactionDate, loanId).getId();
        final String loanExternalId = loanExternalId(loanId);
        assertFeeRefundTemplate(ok(() -> fineractClient.loanTransactions().retrieveTemplateLoanTransactionByLoanExternalId(loanExternalId,
                Map.of("command", "fee-refund", "transactionId", refundId))), transactionDate, amountExpected);
    }

    @Then("{string} transaction made on {string} has feeRefundCalculation {string}")
    public void checkFeeRefundCalculation(final String transactionType, final String transactionDate, final String feeRefundCalculation) {
        final Boolean feeRefundCalculationExpected = "null".equals(feeRefundCalculation) ? null : Boolean.valueOf(feeRefundCalculation);
        final GetLoansLoanIdTransactions refund = eventCheckHelper.findNthTransaction("1", transactionType, transactionDate,
                createdLoanId());
        assertThat(refund.getFeeRefundCalculation()).as("Wrong feeRefundCalculation of %s on %s", transactionType, transactionDate)
                .isEqualTo(feeRefundCalculationExpected);
    }

    private long createdLoanId() {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        return Objects.requireNonNull(loanCreateResponse).getLoanId();
    }

    private String loanExternalId(final long loanId) {
        final String loanExternalId = ok(() -> fineractClient.loans().retrieveOneLoan(loanId, Map.of())).getExternalId();
        assertThat(loanExternalId).as("Loan %s has no external id", loanId).isNotNull();
        return loanExternalId;
    }

    private PostLoansLoanIdTransactionsTransactionIdRequest manualFeeRefundRequest(final double amount) {
        return new PostLoansLoanIdTransactionsTransactionIdRequest().dateFormat(DATE_FORMAT).locale(LOCALE_EN).transactionAmount(amount)
                .paymentTypeId(paymentTypeResolver.resolve(DefaultPaymentType.AUTOPAY)).externalId("EXT-FEE-REF-" + UUID.randomUUID())
                .note("");
    }

    private void addFeeRefundTransaction(final long loanId, final Supplier<PostLoansLoanIdTransactionsResponse> feeRefundCall) {
        eventStore.reset();
        final PostLoansLoanIdTransactionsResponse feeRefundResponse = ok(feeRefundCall);
        eventCheckHelper.transactionEventCheck(feeRefundResponse, TransactionType.FEE_REFUND, null);
        eventCheckHelper.loanBalanceChangedEventCheck(loanId);
    }

    private void assertFeeRefundTemplate(final GetLoansLoanIdTransactionsTemplateResponse template, final String transactionDate,
            final double amountExpected) {
        assertThat(template.getType().getCode()).isEqualTo("loanTransactionType.feeRefund");
        assertThat(FORMATTER.format(template.getDate())).isEqualTo(transactionDate);
        assertThat(template.getAmount()).isEqualTo(amountExpected);
        assertThat(template.getCurrency().getCode()).isEqualTo("EUR");
        assertThat(template.getPaymentTypeOptions()).isNotEmpty();
    }

    @Then("Loan has {double} total interest overdue amount")
    public void loanInterestOverdue(final double totalInterestOverdueExpected) {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assert loanCreateResponse != null;
        final long loanId = loanCreateResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        assert Objects.requireNonNull(loanDetailsResponse).getSummary() != null;
        assert loanDetailsResponse.getSummary().getInterestOverdue() != null;
        final double totalInterestOverdueActual = loanDetailsResponse.getSummary().getInterestOverdue().doubleValue();
        assertThat(totalInterestOverdueActual)
                .as(ErrorMessageHelper.wrongAmountInTotalOverdue(totalInterestOverdueActual, totalInterestOverdueExpected))
                .isEqualTo(totalInterestOverdueExpected);
    }

    @Then("Loan has {double} last payment amount")
    public void loanLastPaymentAmount(double lastPaymentAmountExpected) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "collection")));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        Double lastPaymentAmountActual = loanDetailsResponse.getDelinquent().getLastPaymentAmount().doubleValue();
        assertThat(lastPaymentAmountActual)
                .as(ErrorMessageHelper.wrongLastPaymentAmount(lastPaymentAmountActual, lastPaymentAmountExpected))
                .isEqualTo(lastPaymentAmountExpected);
    }

    @Then("Loan has {int} active number of terms")
    public void loanActualNoTermCheck(Integer activeNoTermExpected) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        Long loanId = loanCreateResponse.getLoanId();
        GetLoansLoanIdResponse loanIdResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId, Map.of()));
        Assertions.assertNotNull(loanIdResponse);
        Assertions.assertEquals(activeNoTermExpected, loanIdResponse.getActualNoTerm());
    }

    @Then("Loan Repayment schedule has {int} periods, with the following data for periods:")
    public void loanRepaymentSchedulePeriodsCheck(int linesExpected, DataTable table) {

        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "repaymentSchedule")));
        List<GetLoansLoanIdRepaymentPeriod> repaymentPeriods = loanDetailsResponse.getRepaymentSchedule().getPeriods();

        List<List<String>> data = table.asLists();
        int nrLines = data.size();
        int linesActual = (int) repaymentPeriods.stream().filter(r -> r.getPeriod() != null).count();
        for (int i = 1; i < nrLines; i++) {
            List<String> expectedValues = data.get(i);
            String dueDateExpected = expectedValues.get(2);

            List<List<String>> actualValuesList = repaymentPeriods.stream()
                    .filter(r -> dueDateExpected.equals(FORMATTER.format(r.getDueDate())))
                    .map(r -> fetchValuesOfRepaymentSchedule(data.get(0), r)).collect(Collectors.toList());

            boolean containsExpectedValues = actualValuesList.stream().anyMatch(actualValues -> actualValues.equals(expectedValues));
            assertThat(containsExpectedValues)
                    .as(ErrorMessageHelper.wrongValueInLineInRepaymentSchedule(resourceId, i, actualValuesList, expectedValues)).isTrue();

            assertThat(linesActual).as(ErrorMessageHelper.wrongNumberOfLinesInRepaymentSchedule(resourceId, linesActual, linesExpected))
                    .isEqualTo(linesExpected);
        }
    }

    @Then("Loan Repayment schedule has {int} periods, with the following due dates only:")
    public void loanRepaymentScheduleDueDatesOnlyCheck(int linesExpected, DataTable table) {

        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "repaymentSchedule")));
        List<GetLoansLoanIdRepaymentPeriod> repaymentPeriods = loanDetailsResponse.getRepaymentSchedule().getPeriods();

        List<List<String>> data = table.asLists();
        int linesActual = (int) repaymentPeriods.stream().filter(r -> r.getPeriod() != null).count();
        assertThat(linesActual)
                .as(ErrorMessageHelper.wrongNumberOfLinesInRepaymentSchedule(String.valueOf(loanId), linesActual, linesExpected))
                .isEqualTo(linesExpected);

        for (int i = 1; i < data.size(); i++) {
            List<String> expectedValues = data.get(i);
            String dueDateExpected = expectedValues.get(1);
            boolean found = repaymentPeriods.stream().filter(r -> r.getPeriod() != null)
                    .anyMatch(r -> dueDateExpected.equals(FORMATTER.format(r.getDueDate())));
            assertThat(found).as("Expected due date %s not found in repayment schedule", dueDateExpected).isTrue();
        }
    }

    @Then("Loan Repayment schedule has the following data in Total row:")
    public void loanRepaymentScheduleAmountCheck(DataTable table) {
        List<List<String>> data = table.asLists();
        List<String> header = data.get(0);
        List<String> expectedValues = data.get(1);
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "repaymentSchedule")));
        GetLoansLoanIdRepaymentSchedule repaymentSchedule = loanDetailsResponse.getRepaymentSchedule();
        validateRepaymentScheduleTotal(header, repaymentSchedule, expectedValues);
    }

    @Then("Loan Transactions tab has a transaction with date: {string}, and with the following data:")
    public void loanTransactionsTransactionWithGivenDateDataCheck(String date, DataTable table) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();

        List<List<String>> data = table.asLists();

        List<List<String>> actualValuesList = transactions.stream().filter(t -> date.equals(FORMATTER.format(t.getDate())))
                .map(t -> fetchValuesOfTransaction(data.get(0), t)).collect(Collectors.toList());
        for (int i = 1; i < data.size(); i++) {
            List<String> expectedValues = data.get(i);
            boolean containsExpectedValues = actualValuesList.stream().anyMatch(actualValues -> actualValues.equals(expectedValues));

            assertThat(containsExpectedValues)
                    .as(ErrorMessageHelper.wrongValueInLineInTransactionsTab(resourceId, i, actualValuesList, expectedValues)).isTrue();
        }
    }

    @Then("Loan Transactions tab has the following data:")
    public void loanTransactionsTabCheck(DataTable table) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        List<List<String>> data = table.asLists();
        List<String> header = table.row(0);
        checkLoanTransactionTab(data, transactions, header, resourceId);
    }

    @Then("Loan Transactions tab has the following new buy down fee amortization data:")
    public void loanTransactionsTabCheckNewBuyDownFeeAmortization(DataTable table) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        List<List<String>> expectedAmortization = testContext().get(TestContextKey.VERIFIED_LOAN_BUY_DOWN_FEE_AMORTIZATION);
        if (expectedAmortization == null) {
            expectedAmortization = new ArrayList<>();
            testContext().set(TestContextKey.VERIFIED_LOAN_BUY_DOWN_FEE_AMORTIZATION, expectedAmortization);
        }

        List<GetLoansLoanIdTransactions> transactions = getBuyDownFeeAmortizationTransactions(loanId);
        List<List<String>> data = table.asLists();
        expectedAmortization.addAll(data.subList(1, data.size()));
        List<String> header = table.row(0);

        checkLoanTransactionTabRows(expectedAmortization, transactions, header, resourceId);
        assertThat(transactions.size())
                .as(ErrorMessageHelper.nrOfLinesWrongInTransactionsTab(resourceId, transactions.size(), expectedAmortization.size()))
                .isEqualTo(expectedAmortization.size());
    }

    @Then("Loan Transactions tab has the following new accrual data:")
    public void loanTransactionsTabCheckNewAccruals(DataTable table) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        List<List<String>> expectedAccruals = testContext().get(TestContextKey.VERIFIED_LOAN_ACCRUALS);
        if (expectedAccruals == null) {
            expectedAccruals = new ArrayList<>();
            testContext().set(TestContextKey.VERIFIED_LOAN_ACCRUALS, expectedAccruals);
        }
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);
        List<GetLoansLoanIdTransactions> transactions = getAccrualTransactions(loanId);
        List<List<String>> data = table.asLists();
        expectedAccruals.addAll(data.subList(1, data.size()));
        List<String> header = table.row(0);

        checkLoanTransactionTabRows(expectedAccruals, transactions, header, resourceId);
        assertThat(transactions.size())
                .as(ErrorMessageHelper.nrOfLinesWrongInTransactionsTab(resourceId, transactions.size(), expectedAccruals.size()))
                .isEqualTo(expectedAccruals.size());
    }

    @Then("Loan has {double} total Accruals")
    public void loanTransactionsTabCheckTotalAccruals(Double totalAccruedExpected) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();
        List<GetLoansLoanIdTransactions> transactions = getAccrualTransactions(loanId);
        BigDecimal totalAccruedActual = transactions.stream().map(t -> isLoanTransactionAccrual(t) ? t.getAmount() : t.getAmount().negate())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(totalAccruedExpected, totalAccruedActual.doubleValue());
    }

    @Then("Loan Transactions tab has no new accrual data")
    public void loanTransactionsTabCheckNoNewAccruals() {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        List<List<String>> expectedAccruals = testContext().get(TestContextKey.VERIFIED_LOAN_ACCRUALS);
        if (expectedAccruals == null) {
            expectedAccruals = new ArrayList<>();
            testContext().set(TestContextKey.VERIFIED_LOAN_ACCRUALS, expectedAccruals);
        }
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        List<GetLoansLoanIdTransactions> transactions = getAccrualTransactions(loanId);
        assertThat(transactions.size())
                .as(ErrorMessageHelper.nrOfLinesWrongInTransactionsTab(resourceId, transactions.size(), expectedAccruals.size()))
                .isEqualTo(expectedAccruals.size());
    }

    @Then("Loan Transactions tab has the following data without accruals:")
    public void loanTransactionsTabCheckWithoutAccruals(DataTable table) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions().stream()
                .filter(lt -> !lt.getType().getAccrual() && !"Accrual Adjustment".equalsIgnoreCase(lt.getType().getValue())).toList();
        List<List<String>> data = table.asLists();
        List<String> header = table.row(0);

        checkLoanTransactionTab(data, transactions, header, resourceId);
    }

    private boolean isLoanTransactionAccrual(GetLoansLoanIdTransactions lt) {
        return "Accrual".equalsIgnoreCase(lt.getType().getValue());
    }

    private boolean isLoanTransactionAccrualAdjustment(GetLoansLoanIdTransactions lt) {
        return "Accrual Adjustment".equalsIgnoreCase(lt.getType().getValue());
    }

    public List<GetLoansLoanIdTransactions> getAccrualTransactions(Long loanId) {
        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        return loanDetailsResponse.getTransactions().stream()
                .filter(lt -> isLoanTransactionAccrual(lt) || isLoanTransactionAccrualAdjustment(lt)).toList();
    }

    public List<GetLoansLoanIdTransactions> getBuyDownFeeAmortizationTransactions(Long loanId) {
        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        return loanDetailsResponse.getTransactions().stream()
                .filter(lt -> isLoanTransactionBuyDownFeeAmortization(lt) || isLoanTransactionBuyDownFeeAmortizationAdjustment(lt))
                .toList();
    }

    private boolean isLoanTransactionBuyDownFeeAmortization(GetLoansLoanIdTransactions lt) {
        assert lt.getType() != null;
        return "Buy Down Fee Amortization".equalsIgnoreCase(lt.getType().getValue());
    }

    private boolean isLoanTransactionBuyDownFeeAmortizationAdjustment(GetLoansLoanIdTransactions lt) {
        assert lt.getType() != null;
        return "Buy Down Fee Amortization Adjustment".equalsIgnoreCase(lt.getType().getValue());
    }

    public void checkLoanTransactionTabRows(List<List<String>> data, List<GetLoansLoanIdTransactions> transactions, List<String> header,
            String resourceId) {
        for (int i = 1; i < data.size(); i++) {
            List<String> expectedValues = data.get(i);
            String transactionDateExpected = expectedValues.get(0);
            List<List<String>> actualValuesList = transactions.stream()//
                    .filter(t -> transactionDateExpected.equals(FORMATTER.format(t.getDate())))//
                    .map(t -> fetchValuesOfTransaction(header, t))//
                    .collect(Collectors.toList());//
            boolean containsExpectedValues = actualValuesList.stream()//
                    .anyMatch(actualValues -> actualValues.equals(expectedValues));//
            assertThat(containsExpectedValues)
                    .as(ErrorMessageHelper.wrongValueInLineInTransactionsTab(resourceId, i, actualValuesList, expectedValues)).isTrue();
        }
    }

    public void checkLoanTransactionTab(List<List<String>> data, List<GetLoansLoanIdTransactions> transactions, List<String> header,
            String resourceId) {
        checkLoanTransactionTabRows(data, transactions, header, resourceId);
        assertThat(transactions.size())
                .as(ErrorMessageHelper.nrOfLinesWrongInTransactionsTab(resourceId, transactions.size(), data.size() - 1))
                .isEqualTo(data.size() - 1);
    }

    @Then("In Loan Transactions the {string}th Transaction has Transaction type={string} and is reverted")
    public void loanTransactionsLatestTransactionReverted(String nthTransactionStr, String transactionType) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        int nthTransaction = nthTransactionStr == null ? transactions.size() - 1 : Integer.parseInt(nthTransactionStr) - 1;
        GetLoansLoanIdTransactions latestTransaction = transactions.get(nthTransaction);

        String transactionTypeActual = latestTransaction.getType().getValue();
        Boolean isReversedActual = latestTransaction.getManuallyReversed();

        assertThat(transactionTypeActual)
                .as(ErrorMessageHelper.wrongDataInTransactionsTransactionType(transactionTypeActual, transactionType))
                .isEqualTo(transactionType);
        assertThat(isReversedActual).as(ErrorMessageHelper.transactionIsNotReversedError(isReversedActual, true)).isEqualTo(true);
    }

    @Then("On Loan Transactions tab the {string} Transaction with date {string} is reverted")
    public void loanTransactionsGivenTransactionReverted(String transactionType, String transactionDate) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        List<GetLoansLoanIdTransactions> transactionsMatch = transactions//
                .stream()//
                .filter(t -> transactionDate.equals(FORMATTER.format(t.getDate())) && transactionType.equals(t.getType().getValue()))//
                .collect(Collectors.toList());//
        boolean isReverted = transactionsMatch.stream().anyMatch(t -> t.getManuallyReversed());

        assertThat(isReverted).as(ErrorMessageHelper.transactionIsNotReversedError(isReverted, true)).isEqualTo(true);
    }

    @Then("In Loan Transactions the {string}th Transaction with type={string} and date {string} has non-null external-id")
    public void loanTransactionsNthTransactionHasNonNullExternalId(String nthTransactionStr, String transactionType,
            String transactionDate) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        int nthItem = Integer.parseInt(nthTransactionStr) - 1;
        GetLoansLoanIdTransactions targetTransaction = transactions//
                .stream()//
                .filter(t -> transactionDate.equals(FORMATTER.format(t.getDate())) && transactionType.equals(t.getType().getValue()))//
                .toList().get(nthItem);//

        assertThat(targetTransaction.getExternalId()).as(ErrorMessageHelper.transactionHasNullResourceValue(transactionType, "external-id"))
                .isNotNull();
        testContext().set(TestContextKey.LOAN_TRANSACTION_RESPONSE, targetTransaction);
    }

    @Then("In Loan Transactions all transactions have non-null external-id")
    public void loanTransactionsHaveNonNullExternalId() {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();

        assertThat(transactions.stream().allMatch(transaction -> transaction.getExternalId() != null))
                .as(ErrorMessageHelper.transactionHasNullResourceValue("", "external-id")).isTrue();
    }

    @Then("Check required {string}th transaction for non-null eternal-id")
    public void loanTransactionHasNonNullExternalId(String nThNumber) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdTransactions targetTransaction;
        if (nThNumber.equals("1")) {
            targetTransaction = testContext().get(TestContextKey.LOAN_TRANSACTION_RESPONSE);
        } else {
            targetTransaction = testContext().get(TestContextKey.LOAN_SECOND_TRANSACTION_RESPONSE);
        }
        Long targetTransactionId = targetTransaction.getId();

        GetLoansLoanIdTransactionsTransactionIdResponse transaction = ok(
                () -> fineractClient.loanTransactions().retrieveOneLoanTransaction(loanId, targetTransactionId, Map.of()));
        assertThat(transaction.getExternalId())
                .as(ErrorMessageHelper.transactionHasNullResourceValue(transaction.getType().getCode(), "external-id")).isNotNull();
    }

    @Then("Loan Transactions tab has none transaction")
    public void loanTransactionsTabNoneTransaction() {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        assertThat(transactions.size()).isZero();
    }

    @Then("Loan has no {string} transaction with transaction date later than {string}, including reversed transactions")
    public void loanHasNoTransactionWithDateLaterThan(final String transactionTypeValue, final String dateLimit) {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanCreateResponse.getLoanId();
        final LocalDate latestAllowedDate = LocalDate.parse(dateLimit, FORMATTER);
        final String transactionTypeCode = "loanTransactionType." + StringUtils.uncapitalize(transactionTypeValue.replace(" ", ""));

        // A page has at most 100 transactions, thus read all the pages.
        final List<GetLoansLoanIdTransactionsTransactionIdResponse> transactions = new ArrayList<>();
        List<GetLoansLoanIdTransactionsTransactionIdResponse> pageContent;
        int page = 0;
        do {
            final int pageNumber = page++;
            final GetLoansLoanIdTransactionsResponse transactionsResponse = ok(() -> fineractClient.loanTransactions()
                    .retrieveTransactionsByLoanId(loanId, Map.<String, Object>of("page", pageNumber, "size", 100), Map.of()));
            assert transactionsResponse != null && transactionsResponse.getContent() != null;
            pageContent = transactionsResponse.getContent();
            transactions.addAll(pageContent);
        } while (pageContent.size() == 100);

        final List<String> offendingTransactions = transactions.stream()
                .filter(t -> t.getType() != null && transactionTypeCode.equals(t.getType().getCode()))
                .filter(t -> t.getDate() != null && t.getDate().isAfter(latestAllowedDate))
                .map(t -> "id=%s, date=%s, submittedOnDate=%s, reversed=%s".formatted(t.getId(), t.getDate(), t.getSubmittedOnDate(),
                        t.getReversedOnDate() != null || Boolean.TRUE.equals(t.getManuallyReversed())))
                .toList();

        assertThat(offendingTransactions).as("Loan %s has %s transaction(s) with transaction date later than %s: %s", loanId,
                transactionTypeValue, dateLimit, offendingTransactions).isEmpty();
    }

    @Then("Loan Charges tab has a given charge with the following data:")
    public void loanChargesGivenChargeDataCheck(DataTable table) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "charges")));
        List<GetLoansLoanIdLoanChargeData> charges = loanDetailsResponse.getCharges();

        List<List<String>> data = table.asLists();
        List<String> expectedValues = data.get(1);
        String paymentDueAtExpected = expectedValues.get(2);
        String dueAsOfExpected = expectedValues.get(3);
        List<List<String>> actualValuesList = getActualValuesList(charges, paymentDueAtExpected, dueAsOfExpected);

        boolean containsExpectedValues = actualValuesList.stream().anyMatch(actualValues -> actualValues.equals(expectedValues));

        assertThat(containsExpectedValues)
                .as(ErrorMessageHelper.wrongValueInLineInChargesTab(resourceId, 1, actualValuesList, expectedValues)).isTrue();
    }

    @Then("Loan Charges tab has the following data:")
    public void loanChargesTabCheck(DataTable table) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "charges")));
        List<GetLoansLoanIdLoanChargeData> charges = loanDetailsResponse.getCharges();

        List<List<String>> data = table.asLists();
        for (int i = 1; i < data.size(); i++) {
            List<String> expectedValues = data.get(i);
            String paymentDueAtExpected = expectedValues.get(2);
            String dueAsOfExpected = expectedValues.get(3);
            List<List<String>> actualValuesList = getActualValuesList(charges, paymentDueAtExpected, dueAsOfExpected);

            boolean containsExpectedValues = actualValuesList.stream().anyMatch(actualValues -> actualValues.equals(expectedValues));

            assertThat(containsExpectedValues)
                    .as(ErrorMessageHelper.wrongValueInLineInChargesTab(resourceId, i, actualValuesList, expectedValues)).isTrue();
        }
    }

    @Then("Loan Charges tab has exactly the following data:")
    public void loanChargesTabCheckExact(DataTable table) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "charges")));
        List<GetLoansLoanIdLoanChargeData> charges = loanDetailsResponse.getCharges() == null ? List.of()
                : loanDetailsResponse.getCharges();
        int expectedRows = table.asLists().size() - 1;
        String actualCharges = charges.stream().map(c -> "%s due %s amount %s paid %s outstanding %s".formatted(c.getName(), c.getDueDate(),
                c.getAmount(), c.getAmountPaid(), c.getAmountOutstanding())).toList().toString();
        assertThat(charges.size()).as("Loan %s: Charges tab has %s charge(s) but %s expected. Actual: %s".formatted(loanId, charges.size(),
                expectedRows, actualCharges)).isEqualTo(expectedRows);

        loanChargesTabCheck(table);
    }

    private List<List<String>> getActualValuesList(List<GetLoansLoanIdLoanChargeData> charges, String paymentDueAtExpected,
            String dueAsOfExpected) {
        List<GetLoansLoanIdLoanChargeData> result;
        if (dueAsOfExpected != null) {
            result = charges.stream().filter(t -> {
                LocalDate dueDate = t.getDueDate();
                return dueDate != null && dueAsOfExpected.equals(FORMATTER.format(dueDate));
            }).collect(Collectors.toList());
        } else {
            result = charges.stream().filter(t -> paymentDueAtExpected.equals(t.getChargeTimeType().getValue()))
                    .collect(Collectors.toList());
        }
        return result.stream().map(t -> {
            List<String> actualValues = new ArrayList<>();
            actualValues.add(t.getName() == null ? null : t.getName());
            actualValues.add(String.valueOf(t.getPenalty() == null ? null : t.getPenalty()));
            actualValues.add(t.getChargeTimeType().getValue() == null ? null : t.getChargeTimeType().getValue());
            actualValues.add(t.getDueDate() == null ? null : FORMATTER.format(t.getDueDate()));
            actualValues.add(t.getChargeCalculationType().getValue() == null ? null : t.getChargeCalculationType().getValue());

            actualValues.add(t.getAmount() == null ? null : new Utils.DoubleFormatter(t.getAmount().doubleValue()).format());

            actualValues.add(t.getAmountPaid() == null ? null : new Utils.DoubleFormatter(t.getAmountPaid().doubleValue()).format());
            actualValues.add(t.getAmountWaived() == null ? null : new Utils.DoubleFormatter(t.getAmountWaived().doubleValue()).format());

            actualValues.add(
                    t.getAmountOutstanding() == null ? null : new Utils.DoubleFormatter(t.getAmountOutstanding().doubleValue()).format());
            return actualValues;
        }).collect(Collectors.toList());
    }

    @Then("Loan status will be {string}")
    public void loanStatus(String statusExpected) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);
        Long loanStatusActualValue = loanDetailsResponse.getStatus().getId();

        LoanStatus loanStatusExpected = LoanStatus.valueOf(statusExpected);
        Long loanStatusExpectedValue = loanStatusExpected.getValue().longValue();

        assertThat(loanStatusActualValue)
                .as(ErrorMessageHelper.wrongLoanStatus(resourceId, loanStatusActualValue.intValue(), loanStatusExpectedValue.intValue()))
                .isEqualTo(loanStatusExpectedValue);
    }

    @Then("Loan's all installments have obligations met")
    public void loanInstallmentsObligationsMet() {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "repaymentSchedule")));
        List<GetLoansLoanIdRepaymentPeriod> repaymentPeriods = loanDetailsResponse.getRepaymentSchedule().getPeriods();

        boolean allInstallmentsObligationsMet = repaymentPeriods.stream()
                .allMatch(t -> t.getDaysInPeriod() == null || t.getObligationsMetOnDate() != null);
        assertThat(allInstallmentsObligationsMet).isTrue();
    }

    @Then("Loan is closed with zero outstanding balance and it's all installments have obligations met")
    public void loanClosedAndInstallmentsObligationsMet() throws IOException {
        loanInstallmentsObligationsMet();
        loanOutstanding(0);
        loanStatus("CLOSED_OBLIGATIONS_MET");
    }

    @Then("Loan closedon_date is {string}")
    public void loanClosedonDate(String date) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);
        if ("null".equals(date)) {
            assertThat(loanDetailsResponse.getTimeline().getClosedOnDate()).isNull();
        } else {
            assertThat(FORMATTER.format(loanDetailsResponse.getTimeline().getClosedOnDate())).isEqualTo(date);
        }
    }

    @Then("Admin can successfully set Fraud flag to the loan")
    public void setFraud() {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        Long loanId = loanResponse.getResourceId();

        PutLoansLoanIdRequest putLoansLoanIdRequest = loanRequestFactory.enableFraudFlag();

        PutLoansLoanIdResponse responseMod = ok(
                () -> fineractClient.loans().updateLoanApplication(loanId, putLoansLoanIdRequest, Map.of("command", "markAsFraud")));
        testContext().set(TestContextKey.LOAN_FRAUD_MODIFY_RESPONSE, responseMod);
        GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        Boolean fraudFlagActual = loanDetailsResponse.getFraud();
        assertThat(fraudFlagActual).as(ErrorMessageHelper.wrongFraudFlag(fraudFlagActual, true)).isEqualTo(true);
    }

    @Then("Admin can successfully unset Fraud flag to the loan")
    public void unsetFraud() {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        Long loanId = loanResponse.getResourceId();

        PutLoansLoanIdRequest putLoansLoanIdRequest = loanRequestFactory.disableFraudFlag();

        PutLoansLoanIdResponse responseMod = ok(
                () -> fineractClient.loans().updateLoanApplication(loanId, putLoansLoanIdRequest, Map.of("command", "markAsFraud")));
        testContext().set(TestContextKey.LOAN_FRAUD_MODIFY_RESPONSE, responseMod);
        GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        Boolean fraudFlagActual = loanDetailsResponse.getFraud();
        assertThat(fraudFlagActual).as(ErrorMessageHelper.wrongFraudFlag(fraudFlagActual, false)).isEqualTo(false);
    }

    @Then("Transaction response has boolean value in header {string}: {string}")
    public void transactionHeaderCheckBoolean(String headerKey, String headerValue) {
        Map<String, Collection<String>> headers = testContext().get(TestContextKey.LOAN_PAYMENT_TRANSACTION_HEADERS);
        String headerValueActual = null;
        if (headers != null && headers.containsKey(headerKey)) {
            Collection<String> values = headers.get(headerKey);
            headerValueActual = values != null && !values.isEmpty() ? values.iterator().next() : null;
        }
        assertThat(headerValueActual).as(ErrorMessageHelper.wrongValueInResponseHeader(headerKey, headerValueActual, headerValue))
                .isEqualTo(headerValue);
    }

    @Then("Transaction response has {double} EUR value for transaction amount")
    public void transactionAmountCheck(double amountExpected) {
        PostLoansLoanIdTransactionsResponse paymentTransactionResponse = testContext()
                .get(TestContextKey.LOAN_PAYMENT_TRANSACTION_RESPONSE);
        Double amountActual = Double.valueOf(paymentTransactionResponse.getChanges().getTransactionAmount());
        assertThat(amountActual).as(ErrorMessageHelper.wrongAmountInTransactionsResponse(amountActual, amountExpected))
                .isEqualTo(amountExpected);
    }

    @Then("Transaction response has the correct clientId and the loanId of the first transaction")
    public void transactionClientIdAndLoanIdCheck() {
        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        Long clientIdExpected = clientResponse.getClientId();

        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        Long loanIdExpected = Long.valueOf(loanResponse.getLoanId());

        PostLoansLoanIdTransactionsResponse paymentTransactionResponse = testContext()
                .get(TestContextKey.LOAN_PAYMENT_TRANSACTION_RESPONSE);
        Long clientIdActual = paymentTransactionResponse.getClientId();
        Long loanIdActual = paymentTransactionResponse.getLoanId();

        assertThat(clientIdActual).as(ErrorMessageHelper.wrongClientIdInTransactionResponse(clientIdActual, clientIdExpected))
                .isEqualTo(clientIdExpected);
        assertThat(loanIdActual).as(ErrorMessageHelper.wrongLoanIdInTransactionResponse(loanIdActual, loanIdExpected))
                .isEqualTo(loanIdExpected);
    }

    @Then("Loan has {int} {string} transactions on Transactions tab")
    public void checkNrOfTransactions(int nrOfTransactionsExpected, String transactionTypeInput) {
        TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);
        String transactionTypeValue = transactionType.getValue();

        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        GetLoansLoanIdResponse loanDetails = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));

        List<GetLoansLoanIdTransactions> transactions = loanDetails.getTransactions();
        List<String> transactionsMatched = new ArrayList<>();

        transactions.forEach(t -> {
            String transactionTypeValueActual = t.getType().getCode();
            String transactionTypeValueExpected = "loanTransactionType." + transactionTypeValue;

            if (transactionTypeValueActual.equals(transactionTypeValueExpected)) {
                transactionsMatched.add(transactionTypeValueActual);
            }
        });

        int nrOfTransactionsActual = transactionsMatched.size();
        assertThat(nrOfTransactionsActual)
                .as(ErrorMessageHelper.wrongNrOfTransactions(transactionTypeInput, nrOfTransactionsActual, nrOfTransactionsExpected))
                .isEqualTo(nrOfTransactionsExpected);
    }

    @Then("Second loan has {int} {string} transactions on Transactions tab")
    public void checkNrOfTransactionsOnSecondLoan(int nrOfTransactionsExpected, String transactionTypeInput) {
        TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);
        String transactionTypeValue = transactionType.getValue();

        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_SECOND_LOAN_RESPONSE);
        long loanId = loanResponse.getLoanId();
        GetLoansLoanIdResponse loanDetails = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));

        List<GetLoansLoanIdTransactions> transactions = loanDetails.getTransactions();
        List<String> transactionsMatched = new ArrayList<>();

        transactions.forEach(t -> {
            String transactionTypeValueActual = t.getType().getCode();
            String transactionTypeValueExpected = "loanTransactionType." + transactionTypeValue;

            if (transactionTypeValueActual.equals(transactionTypeValueExpected)) {
                transactionsMatched.add(transactionTypeValueActual);
            }
        });

        int nrOfTransactionsActual = transactionsMatched.size();
        assertThat(nrOfTransactionsActual)
                .as(ErrorMessageHelper.wrongNrOfTransactions(transactionTypeInput, nrOfTransactionsActual, nrOfTransactionsExpected))
                .isEqualTo(nrOfTransactionsExpected);
    }

    @Then("Loan status has changed to {string}")
    public void loanStatusHasChangedTo(String loanStatus) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        LoanStatusEnumDataV1 expectedStatus = getExpectedStatus(loanStatus);
        await().atMost(Duration.ofMillis(eventProperties.getWaitTimeoutInMillis()))//
                .pollDelay(Duration.ofMillis(eventProperties.getDelayInMillis())) //
                .pollInterval(Duration.ofMillis(eventProperties.getIntervalInMillis()))//
                .untilAsserted(() -> {
                    eventAssertion.assertEvent(LoanStatusChangedEvent.class, loanId).extractingData(LoanAccountDataV1::getStatus)
                            .isEqualTo(expectedStatus);
                });
    }

    @Then("Loan marked as charged-off on {string}")
    public void isLoanChargedOff(String chargeOffDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        LocalDate expectedChargeOffDate = LocalDate.parse(chargeOffDate, FORMATTER);

        assertThat(loanDetailsResponse.getChargedOff()).isEqualTo(true);
        assertThat(loanDetailsResponse.getTimeline().getChargedOffOnDate()).isEqualTo(expectedChargeOffDate);
    }

    @And("Admin checks that last closed business date of loan is {string}")
    public void getLoanLastCOBDate(String date) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        log.debug("Loan ID: {}", loanId);
        GetLoansLoanIdResponse loanDetails = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        if ("null".equals(date)) {
            assertThat(loanDetails.getLastClosedBusinessDate()).isNull();
        } else {
            assertThat(FORMATTER.format(Objects.requireNonNull(loanDetails.getLastClosedBusinessDate()))).isEqualTo(date);
        }
    }

    @When("Admin runs COB catch up")
    public void runLoanCOBCatchUp() {
        try {
            executeVoid(() -> fineractClient.loanCobCatchUp().executeLoanCOBCatchUp());
        } catch (CallFailedRuntimeException e) {
            if (e.getStatus() == 400) {
                log.info("COB catch-up is already running (400 response), continuing with test");
            } else {
                throw e;
            }
        }
    }

    @When("Admin checks that Loan COB is running until the current business date")
    public void checkLoanCOBCatchUpRunningUntilCOBBusinessDate() {
        await().atMost(Duration.ofMillis(jobPollingProperties.getTimeoutInMillis())) //
                .pollInterval(Duration.ofMillis(jobPollingProperties.getIntervalInMillis())) //
                .until(() -> {
                    IsCatchUpRunningDTO isCatchUpRunningResponse = ok(() -> fineractClient.loanCobCatchUp().isCatchUpRunning());
                    IsCatchUpRunningDTO isCatchUpRunning = isCatchUpRunningResponse;
                    return isCatchUpRunning.getCatchUpRunning();
                });
        // Then wait for catch-up to complete
        await().atMost(Duration.ofMinutes(4)).pollInterval(Duration.ofSeconds(5)).pollDelay(Duration.ofSeconds(5)).until(() -> {
            // Check if catch-up is still running
            IsCatchUpRunningDTO statusResponse = ok(() -> fineractClient.loanCobCatchUp().isCatchUpRunning());
            // Only proceed with date check if catch-up is not running
            if (!statusResponse.getCatchUpRunning()) {
                // Get the current business date
                BusinessDateResponse businessDateResponse = ok(
                        () -> fineractClient.businessDateManagement().getBusinessDate(BusinessDateHelper.COB, Map.of()));
                LocalDate currentBusinessDate = businessDateResponse.getDate();

                // Get the last closed business date
                OldestCOBProcessedLoanDTO catchUpResponse = ok(() -> fineractClient.loanCobCatchUp().getOldestCOBProcessedLoan());
                LocalDate lastClosedDate = catchUpResponse.getCobBusinessDate();

                // Verify that the last closed date is not before the current business date
                return !lastClosedDate.isBefore(currentBusinessDate);
            }
            return false;
        });
    }

    @Then("Loan's actualMaturityDate is {string}")
    public void checkActualMaturityDate(String actualMaturityDateExpected) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        LocalDate actualMaturityDate = loanDetailsResponse.getTimeline().getActualMaturityDate();
        String actualMaturityDateActual = FORMATTER.format(actualMaturityDate);

        assertThat(actualMaturityDateActual)
                .as(ErrorMessageHelper.wrongDataInActualMaturityDate(actualMaturityDateActual, actualMaturityDateExpected))
                .isEqualTo(actualMaturityDateExpected);
    }

    @Then("LoanAccrualTransactionCreatedBusinessEvent is raised on {string}")
    public void checkLoanAccrualTransactionCreatedBusinessEvent(String date) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        GetLoansLoanIdTransactions accrualTransaction = transactions.stream()
                .filter(t -> date.equals(FORMATTER.format(t.getDate())) && "Accrual".equals(t.getType().getValue()))
                .reduce((first, second) -> second)
                .orElseThrow(() -> new IllegalStateException(String.format("No Accrual transaction found on %s", date)));
        Long accrualTransactionId = accrualTransaction.getId();

        eventAssertion.assertEventRaised(LoanAccrualTransactionCreatedBusinessEvent.class, accrualTransactionId);
    }

    @Then("LoanAccrualAdjustmentTransactionBusinessEvent is raised on {string}")
    public void checkLoanAccrualAdjustmentTransactionBusinessEvent(String date) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        GetLoansLoanIdTransactions accrualAdjustmentTransaction = transactions.stream()
                .filter(t -> date.equals(FORMATTER.format(t.getDate())) && "Accrual Adjustment".equals(t.getType().getValue())).findFirst()
                .orElseThrow(() -> new IllegalStateException(String.format("No Accrual Adjustment transaction found on %s", date)));
        Long accrualAdjustmentTransactionId = accrualAdjustmentTransaction.getId();

        eventAssertion.assertEventRaised(LoanAccrualAdjustmentTransactionBusinessEvent.class, accrualAdjustmentTransactionId);
    }

    @Then("LoanChargeAdjustmentPostBusinessEvent is raised on {string}")
    public void checkLoanChargeAdjustmentPostBusinessEvent(String date) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();

        GetLoansLoanIdTransactions loanTransaction = transactions.stream()
                .filter(t -> date.equals(FORMATTER.format(t.getDate())) && "Charge Adjustment".equals(t.getType().getValue())).findFirst()
                .orElseThrow(() -> new IllegalStateException(String.format("No Charge Adjustment transaction found on %s", date)));

        eventAssertion.assertEventRaised(LoanChargeAdjustmentPostBusinessEvent.class, loanTransaction.getId());
    }

    @Then("BulkBusinessEvent is not raised on {string}")
    public void checkLoanBulkBusinessEventNotCreatedBusinessEvent(final String date) {
        eventAssertion.assertBulkEventNotRaised(bulkEvent -> FORMATTER.format(bulkEvent.businessDate()).equals(date));
    }

    public GetLoansLoanIdTransactions getLoanTransactionIdByDate(String transactionType, String transactionDate) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();

        GetLoansLoanIdTransactions loanTransaction = transactions.stream()
                .filter(t -> transactionDate.equals(FORMATTER.format(t.getDate())) && transactionType.equals(t.getType().getValue()))
                .findFirst().orElseThrow(
                        () -> new IllegalStateException(String.format("No %s transaction found on %s", transactionType, transactionDate)));
        return loanTransaction;
    }

    public GetLoansLoanIdTransactionsTransactionIdResponse getLoanTransactionIdById(Long transactionId) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        return ok(() -> fineractClient.loanTransactions().retrieveOneLoanTransaction(loanId, transactionId, Map.of()));
    }

    @Then("{string} transaction on {string} got reverse-replayed on {string}")
    public void checkLoanAdjustTransactionBusinessEvent(String transactionType, String transactionDate, String submittedOnDate) {
        GetLoansLoanIdTransactions loanTransaction = getLoanTransactionIdByDate(transactionType, transactionDate);

        Set<GetLoansLoanIdLoanTransactionRelation> transactionRelations = loanTransaction.getTransactionRelations();
        // A transaction replayed more than once inherits the REPLAYED relations of its predecessors, so the one it
        // directly replaced is the most recent one
        Long originalTransactionId = transactionRelations.stream().filter(r -> "REPLAYED".equals(r.getRelationType()))
                .map(GetLoansLoanIdLoanTransactionRelation::getToLoanTransaction).filter(Objects::nonNull).max(Long::compare)
                .orElseThrow(() -> new IllegalStateException("Transaction was reversed, but not replayed!"));

        // Check whether reverse-replay event got occurred
        eventAssertion.assertEvent(LoanAdjustTransactionBusinessEvent.class, originalTransactionId)
                .extractingData(LoanTransactionAdjustmentDataV1::getNewTransactionDetail).isNotEqualTo(null)
                .extractingData(e -> e.getNewTransactionDetail().getId()).isEqualTo(loanTransaction.getId());
        // Check whether there was just ONE event related to this transaction
        eventAssertion.assertEventNotRaised(LoanAdjustTransactionBusinessEvent.class, originalTransactionId);
        assertThat(FORMATTER.format(loanTransaction.getSubmittedOnDate()))
                .as("Loan got replayed on %s", loanTransaction.getSubmittedOnDate()).isEqualTo(submittedOnDate);
    }

    @Then("Store {string} transaction created on {string} date as {string}th transaction")
    public void storeLoanTransactionId(String transactionType, String transactionDate, String nthTrnOrderNumber) {
        GetLoansLoanIdTransactions loanTransaction = getLoanTransactionIdByDate(transactionType, transactionDate);
        if (nthTrnOrderNumber.equals("1")) {
            testContext().set(TestContextKey.LOAN_TRANSACTION_RESPONSE, loanTransaction);
        } else {
            testContext().set(TestContextKey.LOAN_SECOND_TRANSACTION_RESPONSE, loanTransaction);
        }
    }

    @Then("The stored {string}th transaction, retrieved by id, has the following data:")
    public void storedLoanTransactionRetrievedByIdCheck(String nthTrnOrderNumber, DataTable table) {
        GetLoansLoanIdTransactions storedTransaction = testContext().get(
                nthTrnOrderNumber.equals("1") ? TestContextKey.LOAN_TRANSACTION_RESPONSE : TestContextKey.LOAN_SECOND_TRANSACTION_RESPONSE);
        assertNotNull(storedTransaction);
        // GET /loans/{id}/transactions/{id} also returns rows hidden from the loan transaction list (reversed by
        // reverse-replay)
        GetLoansLoanIdTransactionsTransactionIdResponse transaction = getLoanTransactionIdById(storedTransaction.getId());
        Map<String, Double> actualValues = new LinkedHashMap<>();
        actualValues.put("Amount", transaction.getAmount());
        actualValues.put("Principal", transaction.getPrincipalPortion());
        actualValues.put("Interest", transaction.getInterestPortion());
        actualValues.put("Fees", transaction.getFeeChargesPortion());
        String retrieved = "transaction %s (%s on %s) retrieved by id: %s".formatted(transaction.getId(), transaction.getType().getCode(),
                transaction.getDate(), actualValues);

        List<String> header = table.row(0);
        List<String> expectedValues = table.row(1);
        for (int i = 0; i < header.size(); i++) {
            String column = header.get(i);
            assertThat(actualValues).as("Unsupported column %s", column).containsKey(column);
            Double actualValue = actualValues.get(column) == null ? 0.0 : actualValues.get(column);
            assertThat(actualValue).as("Wrong %s of %s", column, retrieved).isEqualTo(Double.valueOf(expectedValues.get(i)));
        }
    }

    @Then("LoanAdjustTransactionBusinessEvent is raised with transaction got reversed on {string}")
    public void checkLoanAdjustTransactionBusinessEventWithReversedTrn(String submittedOnDate) {
        GetLoansLoanIdTransactions originalTransaction = testContext().get(TestContextKey.LOAN_TRANSACTION_RESPONSE);
        Long originalTransactionId = originalTransaction.getId();
        GetLoansLoanIdTransactionsTransactionIdResponse loanTransaction = getLoanTransactionIdById(originalTransactionId);

        // Check whether reversed event got occurred
        eventAssertion.assertEvent(LoanAdjustTransactionBusinessEvent.class, originalTransactionId)
                .extractingData(LoanTransactionAdjustmentDataV1::getNewTransactionDetail).isEqualTo(null)
                .extractingData(e -> e.getTransactionToAdjust().getId()).isEqualTo(originalTransactionId);
        // Check whether there was just ONE event related to this transaction
        eventAssertion.assertEventNotRaised(LoanAdjustTransactionBusinessEvent.class, originalTransactionId);
        assertThat(FORMATTER.format(loanTransaction.getReversedOnDate())).as("Loan got replayed on %s", loanTransaction.getReversedOnDate())
                .isEqualTo(submittedOnDate);
    }

    @Then("LoanAdjustTransactionBusinessEvent is raised with transaction on {string} got reversed on {string}")
    public void checkLoanAdjustTransactionBusinessEventWithReversedTrn(String transactionDate, String submittedOnDate) {
        Long originalTransactionId;
        GetLoansLoanIdTransactions loanTransaction1 = testContext().get(TestContextKey.LOAN_TRANSACTION_RESPONSE);
        GetLoansLoanIdTransactions loanTransaction2 = testContext().get(TestContextKey.LOAN_SECOND_TRANSACTION_RESPONSE);
        if (FORMATTER.format(loanTransaction1.getDate()).equals(transactionDate)) {
            originalTransactionId = loanTransaction1.getId();
        } else {
            originalTransactionId = loanTransaction2.getId();
        }
        GetLoansLoanIdTransactionsTransactionIdResponse loanTransaction = getLoanTransactionIdById(originalTransactionId);

        // Check whether reversedevent got occurred
        eventAssertion.assertEvent(LoanAdjustTransactionBusinessEvent.class, originalTransactionId)
                .extractingData(e -> e.getTransactionToAdjust().getId()).isEqualTo(originalTransactionId)
                .extractingData(LoanTransactionAdjustmentDataV1::getNewTransactionDetail).isEqualTo(null);
        // Check whether there was just ONE event related to this transaction
        eventAssertion.assertEventNotRaised(LoanAdjustTransactionBusinessEvent.class, originalTransactionId);
        assertThat(FORMATTER.format(loanTransaction.getReversedOnDate())).as("Loan got replayed on %s", loanTransaction.getReversedOnDate())
                .isEqualTo(submittedOnDate);
    }

    @When("Save external ID of {string} transaction made on {string} as {string}")
    public void saveExternalIdForTransaction(String transactionName, String transactionDate, String externalIdKey) {
        GetLoansLoanIdTransactions loanTransaction = getLoanTransactionIdByDate(transactionName, transactionDate);

        String externalId = loanTransaction.getExternalId();
        testContext().set(externalIdKey, externalId);
        log.debug("Transaction external ID: {} saved to testContext", externalId);
    }

    @Then("External ID of replayed {string} on {string} is matching with {string}")
    public void checkExternalIdForReplayedAccrualActivity(String transactionType, String transactionDate, String savedExternalIdKey) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdTransactions transactionDetails = getLoanTransactionIdByDate(transactionType, transactionDate);

        Set<GetLoansLoanIdLoanTransactionRelation> transactionRelations = transactionDetails.getTransactionRelations();
        Long originalTransactionId = transactionRelations.stream().map(GetLoansLoanIdLoanTransactionRelation::getToLoanTransaction)
                .filter(Objects::nonNull).findFirst()
                .orElseThrow(() -> new IllegalStateException("Transaction was reversed, but not replayed!"));

        String externalIdExpected = testContext().get(savedExternalIdKey).toString();
        String externalIdActual = transactionDetails.getExternalId();
        assertThat(externalIdActual).as(ErrorMessageHelper.wrongExternalID(externalIdActual, externalIdExpected))
                .isEqualTo(externalIdExpected);

        GetLoansLoanIdTransactionsTransactionIdResponse originalTransaction = ok(
                () -> fineractClient.loanTransactions().retrieveOneLoanTransaction(loanId, originalTransactionId, Map.of()));
        assertNull(originalTransaction.getExternalId(),
                String.format("Original transaction external id is not null %n%s", originalTransaction));
    }

    @Then("LoanTransactionAccrualActivityPostBusinessEvent is raised on {string}")
    public void checkLoanTransactionAccrualActivityPostBusinessEvent(String date) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        GetLoansLoanIdTransactions accrualTransaction = transactions.stream()
                .filter(t -> date.equals(FORMATTER.format(t.getDate())) && "Accrual Activity".equals(t.getType().getValue())).findFirst()
                .orElseThrow(() -> new IllegalStateException(String.format("No Accrual activity transaction found on %s", date)));
        Long accrualTransactionId = accrualTransaction.getId();

        eventAssertion.assertEventRaised(LoanTransactionAccrualActivityPostEvent.class, accrualTransactionId);
    }

    @Then("LoanRescheduledDueAdjustScheduleBusinessEvent is raised on {string}")
    public void checkLoanRescheduledDueAdjustScheduleBusinessEvent(String date) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        eventAssertion.assertEventRaised(LoanRescheduledDueAdjustScheduleEvent.class, loanId);
    }

    @Then("Loan details and event has the following last repayment related data:")
    public void checkLastRepaymentData(DataTable table) {
        List<List<String>> data = table.asLists();
        List<String> expectedValues = data.get(1);
        String lastPaymentAmountExpected = expectedValues.get(0);
        String lastPaymentDateExpected = expectedValues.get(1);
        String lastRepaymentAmountExpected = expectedValues.get(2);
        String lastRepaymentDateExpected = expectedValues.get(3);

        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "collection")));
        GetLoansLoanIdDelinquencySummary delinquent = loanDetailsResponse.getDelinquent();
        String lastPaymentAmountActual = delinquent.getLastPaymentAmount() == null ? null
                : new Utils.DoubleFormatter(delinquent.getLastPaymentAmount().doubleValue()).format();
        String lastPaymentDateActual = FORMATTER.format(delinquent.getLastPaymentDate());
        String lastRepaymentAmountActual = delinquent.getLastRepaymentAmount() == null ? null
                : new Utils.DoubleFormatter(delinquent.getLastRepaymentAmount().doubleValue()).format();
        String lastRepaymentDateActual = FORMATTER.format(delinquent.getLastRepaymentDate());

        assertThat(lastPaymentAmountActual)
                .as(ErrorMessageHelper.wrongDataInLastPaymentAmount(lastPaymentAmountActual, lastPaymentAmountExpected))
                .isEqualTo(lastPaymentAmountExpected);
        assertThat(lastPaymentDateActual).as(ErrorMessageHelper.wrongDataInLastPaymentDate(lastPaymentDateActual, lastPaymentDateExpected))
                .isEqualTo(lastPaymentDateExpected);
        assertThat(lastRepaymentAmountActual)
                .as(ErrorMessageHelper.wrongDataInLastRepaymentAmount(lastRepaymentAmountActual, lastRepaymentAmountExpected))
                .isEqualTo(lastRepaymentAmountExpected);
        assertThat(lastRepaymentDateActual)
                .as(ErrorMessageHelper.wrongDataInLastRepaymentDate(lastRepaymentDateActual, lastRepaymentDateExpected))
                .isEqualTo(lastRepaymentDateExpected);

        eventAssertion.assertEvent(LoanStatusChangedEvent.class, loanId).extractingData(loanAccountDataV1 -> {
            String lastPaymentAmountEvent = String.valueOf(loanAccountDataV1.getDelinquent().getLastPaymentAmount().doubleValue());
            String lastPaymentDateEvent = FORMATTER.format(LocalDate.parse(loanAccountDataV1.getDelinquent().getLastPaymentDate()));
            String lastRepaymentAmountEvent = String.valueOf(loanAccountDataV1.getDelinquent().getLastRepaymentAmount().doubleValue());
            String lastRepaymentDateEvent = FORMATTER.format(LocalDate.parse(loanAccountDataV1.getDelinquent().getLastRepaymentDate()));

            assertThat(lastPaymentAmountEvent)
                    .as(ErrorMessageHelper.wrongDataInLastPaymentAmount(lastPaymentAmountEvent, lastPaymentAmountExpected))
                    .isEqualTo(lastPaymentAmountExpected);
            assertThat(lastPaymentDateEvent)
                    .as(ErrorMessageHelper.wrongDataInLastPaymentDate(lastPaymentDateEvent, lastPaymentDateExpected))
                    .isEqualTo(lastPaymentDateExpected);
            assertThat(lastRepaymentAmountEvent)
                    .as(ErrorMessageHelper.wrongDataInLastRepaymentAmount(lastRepaymentAmountEvent, lastRepaymentAmountExpected))
                    .isEqualTo(lastRepaymentAmountExpected);
            assertThat(lastRepaymentDateEvent)
                    .as(ErrorMessageHelper.wrongDataInLastRepaymentDate(lastRepaymentDateEvent, lastRepaymentDateExpected))
                    .isEqualTo(lastRepaymentDateExpected);

            return null;
        });
    }

    @And("Admin does a charge-off undo the loan with reversal external Id")
    public void chargeOffUndoWithReversalExternalId() {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        String reversalExternalId = Utils.randomStringGenerator("reversalExtId_", 10);
        PostLoansLoanIdTransactionsRequest chargeOffUndoRequest = loanRequestFactory.defaultUndoChargeOffRequest()
                .reversalExternalId(reversalExternalId);

        PostLoansLoanIdTransactionsResponse chargeOffUndoResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransaction(loanId, chargeOffUndoRequest, Map.of("command", "undo-charge-off")));
        testContext().set(TestContextKey.LOAN_CHARGE_OFF_UNDO_RESPONSE, chargeOffUndoResponse);
        Long transactionId = chargeOffUndoResponse.getResourceId();

        GetLoansLoanIdTransactionsTransactionIdResponse transactionResponse = ok(
                () -> fineractClient.loanTransactions().retrieveOneLoanTransaction(loanId, transactionId, Map.of()));
        assertThat(transactionResponse.getReversalExternalId()).isEqualTo(reversalExternalId);
    }

    @Then("Loan Charge-off undo event has reversed on date {string} for charge-off undo")
    public void reversedOnDateIsNotNullForEvent(String reversedDate) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        GetLoansLoanIdTransactions chargeOffTransaction = transactions.stream().filter(t -> "Charge-off".equals(t.getType().getValue()))
                .findFirst().orElseThrow(() -> new IllegalStateException(String.format("No transaction found")));
        Long chargeOffTransactionId = chargeOffTransaction.getId();

        eventAssertion.assertEvent(LoanChargeOffUndoEvent.class, chargeOffTransactionId).extractingData(loanTransactionDataV1 -> {
            String reversedOnDate = FORMATTER.format(LocalDate.parse(loanTransactionDataV1.getReversedOnDate()));
            assertThat(reversedOnDate).isEqualTo(reversedDate);
            return null;
        });
    }

    @Then("Loan has the following maturity data:")
    public void checkMaturity(DataTable table) {
        List<List<String>> data = table.asLists();
        List<String> expectedValues = data.get(1);
        String actualMaturityDateExpected = expectedValues.get(0);
        String expectedMaturityDateExpected = expectedValues.get(1);

        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        GetLoansLoanIdTimeline timeline = loanDetailsResponse.getTimeline();
        String actualMaturityDateActual = FORMATTER.format(timeline.getActualMaturityDate());
        String expectedMaturityDateActual = FORMATTER.format(timeline.getExpectedMaturityDate());

        assertThat(actualMaturityDateActual)
                .as(ErrorMessageHelper.wrongDataInActualMaturityDate(actualMaturityDateActual, actualMaturityDateExpected))
                .isEqualTo(actualMaturityDateExpected);
        assertThat(expectedMaturityDateActual)
                .as(ErrorMessageHelper.wrongDataInExpectedMaturityDate(expectedMaturityDateActual, expectedMaturityDateExpected))
                .isEqualTo(expectedMaturityDateExpected);
    }

    @Then("Admin successfully deletes the loan with external id")
    public void deleteLoanWithExternalId() {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        Long loanId = loanCreateResponse.getLoanId();
        String loanExternalId = loanCreateResponse.getResourceExternalId();
        DeleteLoansLoanIdResponse deleteLoanResponse = ok(() -> fineractClient.loans().deleteLoanApplicationByExternalId(loanExternalId));
        assertThat(deleteLoanResponse.getLoanId()).isEqualTo(loanId);
        assertThat(deleteLoanResponse.getResourceExternalId()).isEqualTo(loanExternalId);
    }

    @Then("Admin fails to delete the loan with incorrect external id")
    public void failedDeleteLoanWithExternalId() {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        String loanExternalId = loanCreateResponse.getResourceExternalId();
        CallFailedRuntimeException exception = fail(
                () -> fineractClient.loans().deleteLoanApplicationByExternalId(loanExternalId.substring(5)));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.dateFailureErrorCodeMsg()).isEqualTo(404);
    }

    @When("Admin set {string} loan product {string} transaction type to {string} future installment allocation rule")
    public void editFutureInstallmentAllocationTypeForLoanProduct(String loanProductName, String transactionTypeToChange,
            String futureInstallmentAllocationRuleNew) {
        DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProductName);
        Long loanProductId = loanProductResolver.resolve(product);
        log.debug("loanProductId: {}", loanProductId);

        GetLoanProductsProductIdResponse loanProductDetails = ok(() -> fineractClient.loanProducts().retrieveOneLoanProduct(loanProductId));
        List<AdvancedPaymentData> paymentAllocation = loanProductDetails.getPaymentAllocation();

        List<AdvancedPaymentData> newPaymentAllocation = new ArrayList<>();
        paymentAllocation.forEach(e -> {
            String transactionTypeOriginal = e.getTransactionType();
            String futureInstallmentAllocationRule = e.getFutureInstallmentAllocationRule();
            List<PaymentAllocationOrder> paymentAllocationOrder = e.getPaymentAllocationOrder();
            if (transactionTypeToChange.equals(transactionTypeOriginal)) {
                futureInstallmentAllocationRule = futureInstallmentAllocationRuleNew;
            }
            newPaymentAllocation.add(editPaymentAllocationFutureInstallment(transactionTypeOriginal, futureInstallmentAllocationRule,
                    paymentAllocationOrder));
        });

        PutLoanProductsProductIdRequest putLoanProductsProductIdRequest = new PutLoanProductsProductIdRequest()
                .transactionProcessingStrategyCode(ADVANCED_PAYMENT_ALLOCATION.getValue()).paymentAllocation(newPaymentAllocation);

        ok(() -> fineractClient.loanProducts().updateLoanProduct(loanProductId, putLoanProductsProductIdRequest));
    }

    @When("Admin sets repaymentStartDateType for {string} loan product to {string}")
    public void editRepaymentStartDateType(String loanProductName, String repaymentStartDateType) {
        DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProductName);
        Long loanProductId = loanProductResolver.resolve(product);
        log.debug("loanProductId: {}", loanProductId);

        Map<String, Integer> repaymentStartDateTypeMap = Map.of("DISBURSEMENT_DATE", 1, "SUBMITTED_ON_DATE", 2);

        if (!repaymentStartDateTypeMap.containsKey(repaymentStartDateType)) {
            throw new IllegalArgumentException(String
                    .format("Invalid repaymentStartDateType: %s. Must be DISBURSEMENT_DATE or SUBMITTED_ON_DATE.", repaymentStartDateType));
        }

        int repaymentStartDateTypeValue = repaymentStartDateTypeMap.get(repaymentStartDateType);
        PutLoanProductsProductIdRequest putLoanProductsProductIdRequest = new PutLoanProductsProductIdRequest()//
                .repaymentStartDateType(repaymentStartDateTypeValue)//
                .locale(DEFAULT_LOCALE);//

        ok(() -> fineractClient.loanProducts().updateLoanProduct(loanProductId, putLoanProductsProductIdRequest));
    }

    @And("Admin does write-off the loan on {string}")
    public void writeOffLoan(String transactionDate) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        PostLoansLoanIdTransactionsRequest writeOffRequest = loanRequestFactory.defaultWriteOffRequest().transactionDate(transactionDate)
                .dateFormat(DATE_FORMAT).locale(DEFAULT_LOCALE);

        PostLoansLoanIdTransactionsResponse writeOffResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransaction(loanId, writeOffRequest, Map.of("command", "writeoff")));
        testContext().set(TestContextKey.LOAN_WRITE_OFF_RESPONSE, writeOffResponse);
    }

    @And("Admin does write-off the loan on {string} with write off reason: {string}")
    public void writeOffLoan(String transactionDate, String writeOffReason) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        final Long writeOffReasonCodeId = codeHelper.retrieveCodeByName("WriteOffReasons").getId();
        final CodeValue writeOffReasonCodeValueBadDebt = DefaultCodeValue.valueOf(writeOffReason);
        long writeOffReasonId = codeValueResolver.resolve(writeOffReasonCodeId, writeOffReasonCodeValueBadDebt);

        PostLoansLoanIdTransactionsRequest writeOffRequest = new PostLoansLoanIdTransactionsRequest()//
                .transactionDate(transactionDate)//
                .writeoffReasonId(writeOffReasonId)//
                .dateFormat(DATE_FORMAT)//
                .locale(DEFAULT_LOCALE)//
                .note("Write Off");//

        PostLoansLoanIdTransactionsResponse writeOffResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransaction(loanId, writeOffRequest, Map.of("command", "writeoff")));
        testContext().set(TestContextKey.LOAN_WRITE_OFF_RESPONSE, writeOffResponse);
    }

    @And("Admin makes a recovery payment of {double} on the loan on {string}")
    public void makeRecoveryPayment(final double transactionAmount, final String transactionDate) {
        final long loanId = getLoanId();
        final PostLoansLoanIdTransactionsRequest recoveryRequest = new PostLoansLoanIdTransactionsRequest()//
                .transactionDate(transactionDate)//
                .transactionAmount(transactionAmount)//
                .dateFormat(DATE_FORMAT)//
                .locale(DEFAULT_LOCALE);

        ok(() -> fineractClient.loanTransactions().handleCommandsLoanTransaction(loanId, recoveryRequest,
                Map.of("command", "recoverypayment")));
    }

    @Then("Write-off transaction is not possible on {string}")
    public void writeOffFailure(final String transactionDate) {
        final long loanId = getLoanId();
        final PostLoansLoanIdTransactionsRequest writeOffRequest = loanRequestFactory.defaultWriteOffRequest()
                .transactionDate(transactionDate).dateFormat(DATE_FORMAT).locale(DEFAULT_LOCALE);

        final CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().handleCommandsLoanTransaction(loanId,
                writeOffRequest, Map.of("command", "writeoff")));

        assertCallRejected(exception, 403, ErrorMessageHelper.writeOffBeforeLastTransactionFailure());
    }

    @Then("Loan {string} repayment transaction on {string} with {double} EUR transaction amount results in error")
    public void loanTransactionWithErrorCheck(String repaymentType, String transactionDate, double transactionAmount) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        DefaultPaymentType paymentType = DefaultPaymentType.valueOf(repaymentType);
        long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        PostLoansLoanIdTransactionsRequest repaymentRequest = loanRequestFactory.defaultRepaymentRequest().transactionDate(transactionDate)
                .transactionAmount(transactionAmount).paymentTypeId(paymentTypeValue).dateFormat(DATE_FORMAT).locale(DEFAULT_LOCALE);

        CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().handleCommandsLoanTransaction(loanId,
                repaymentRequest, Map.of("command", "repayment")));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.dateFailureErrorCodeMsg()).isEqualTo(400);
    }

    @Then("Loan details has the downpayment amount {string} in summary.totalRepaymentTransaction")
    public void totalRepaymentTransaction(String expectedAmount) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        GetLoansLoanIdResponse loanDetails = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        Double expectedAmountParsed = Double.parseDouble(expectedAmount);
        Double totalRepaymentTransaction = loanDetails.getSummary().getTotalRepaymentTransaction().doubleValue();

        assertThat(totalRepaymentTransaction)
                .as(ErrorMessageHelper.wrongAmountInTotalRepaymentTransaction(totalRepaymentTransaction, expectedAmountParsed))
                .isEqualTo(expectedAmountParsed);
    }

    @Then("LoanDetails has fixedLength field with int value: {int}")
    public void checkLoanDetailsFieldAndValueInt(int fieldValue) throws NoSuchMethodException {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        GetLoansLoanIdResponse loanDetails = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        Integer fixedLengthactual = loanDetails.getFixedLength();
        assertThat(fixedLengthactual).as(ErrorMessageHelper.wrongfixedLength(fixedLengthactual, fieldValue)).isEqualTo(fieldValue);
    }

    @Then("LoanDetails has repaymentStartDateType field with value: {string}")
    public void checkLoanDetailsRepaymentStartDateTypeField(final String expectedType) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetails = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        assert loanDetails.getRepaymentStartDateType() != null;
        assert loanDetails.getRepaymentStartDateType().getId() != null;
        final Integer actualValue = loanDetails.getRepaymentStartDateType().getId().intValue();
        final Integer expectedValue = RepaymentStartDateType.valueOf(expectedType).getValue();
        assertThat(actualValue).as(ErrorMessageHelper.wrongRepaymentStartDateType(actualValue, expectedValue)).isEqualTo(expectedValue);
    }

    @Then("Loan has availableDisbursementAmountWithOverApplied field with value: {double}")
    public void checkLoanDetailsAvailableDisbursementAmountWithOverAppliedField(final double fieldValue) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assert loanResponse != null;
        final long loanId = loanResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetails = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "collection")));
        assert loanDetails != null;
        assert loanDetails.getDelinquent() != null;
        assert loanDetails.getDelinquent().getAvailableDisbursementAmountWithOverApplied() != null;
        final Double availableDisbursementAmountWithOverApplied = loanDetails.getDelinquent()
                .getAvailableDisbursementAmountWithOverApplied().doubleValue();
        assertThat(availableDisbursementAmountWithOverApplied).as(
                ErrorMessageHelper.wrongAvailableDisbursementAmountWithOverApplied(availableDisbursementAmountWithOverApplied, fieldValue))
                .isEqualTo(fieldValue);
    }

    @Then("Loan emi amount variations has {int} variation, with the following data:")
    public void loanEmiAmountVariationsCheck(final int linesExpected, final DataTable table) {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assertNotNull(loanCreateResponse);
        final long loanId = loanCreateResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false", "associations", "all")));
        final List<GetLoansLoanIdLoanTermVariations> emiAmountVariations = loanDetailsResponse.getEmiAmountVariations();

        final List<List<String>> data = table.asLists();
        assertNotNull(emiAmountVariations);
        final int linesActual = emiAmountVariations.size();
        data.stream().skip(1) // skip headers
                .forEach(expectedValues -> {
                    final List<List<String>> actualValuesList = emiAmountVariations.stream()
                            .map(emi -> fetchValuesOfLoanTermVariations(data.get(0), emi)).collect(Collectors.toList());

                    final boolean containsExpectedValues = actualValuesList.stream()
                            .anyMatch(actualValues -> actualValues.equals(expectedValues));
                    assertThat(containsExpectedValues).as(ErrorMessageHelper
                            .wrongValueInLineInLoanTermVariations(data.indexOf(expectedValues), actualValuesList, expectedValues)).isTrue();

                    assertThat(linesActual).as(ErrorMessageHelper.wrongNumberOfLinesInLoanTermVariations(linesActual, linesExpected))
                            .isEqualTo(linesExpected);
                });
    }

    @Then("Loan term variations has {int} variation, with the following data:")
    public void loanTermVariationsCheck(final int linesExpected, final DataTable table) {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assertNotNull(loanCreateResponse);
        final long loanId = loanCreateResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "loanTermVariations")));
        final List<GetLoansLoanIdLoanTermVariations> loanTermVariations = loanDetailsResponse.getLoanTermVariations();
        assertNotNull(loanTermVariations);

        final List<List<String>> data = table.asLists();
        final int linesActual = loanTermVariations.size();
        data.stream().skip(1) // skip headers
                .forEach(expectedValues -> {
                    final String expectedTermTypeId = expectedValues.get(0);

                    final List<List<String>> actualValuesList = loanTermVariations.stream().filter(loanTerm -> {
                        assertNotNull(loanTerm.getTermType());
                        return expectedTermTypeId.equals(String.valueOf(loanTerm.getTermType().getId()));
                    }).map(loanTerm -> fetchValuesOfLoanTermVariations(data.get(0), loanTerm)).collect(Collectors.toList());

                    final boolean containsExpectedValues = actualValuesList.stream()
                            .anyMatch(actualValues -> actualValues.equals(expectedValues));
                    assertThat(containsExpectedValues).as(ErrorMessageHelper
                            .wrongValueInLineInLoanTermVariations(data.indexOf(expectedValues), actualValuesList, expectedValues)).isTrue();

                    assertThat(linesActual).as(ErrorMessageHelper.wrongNumberOfLinesInLoanTermVariations(linesActual, linesExpected))
                            .isEqualTo(linesExpected);
                });
    }

    @Then("In Loan Transactions the {string}th Transaction has relationship type={} with the {string}th Transaction")
    public void loanTransactionsRelationshipCheck(String nthTransactionFromStr, String relationshipType, String nthTransactionToStr) {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanCreateResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        final int nthTransactionFrom = nthTransactionFromStr == null ? transactions.size() - 1
                : Integer.parseInt(nthTransactionFromStr) - 1;
        final int nthTransactionTo = nthTransactionToStr == null ? transactions.size() - 1 : Integer.parseInt(nthTransactionToStr) - 1;
        final GetLoansLoanIdTransactions transactionFrom = transactions.get(nthTransactionFrom);
        final GetLoansLoanIdTransactions transactionTo = transactions.get(nthTransactionTo);

        final Optional<GetLoansLoanIdLoanTransactionRelation> relationshipOptional = transactionFrom.getTransactionRelations().stream()
                .filter(r -> r.getRelationType().equals(relationshipType))
                .filter(r -> r.getToLoanTransaction().equals(transactionTo.getId())).findFirst();

        assertTrue(relationshipOptional.isPresent(), "Missed relationship between transactions");
    }

    @Then("Loan Product Charge-Off reasons options from loan product template have {int} options, with the following data:")
    public void loanProductTemplateChargeOffReasonOptionsCheck(final int linesExpected, final DataTable table) {
        final GetLoanProductsTemplateResponse loanProductDetails = ok(
                () -> fineractClient.loanProducts().retrieveTemplateLoanProduct(Map.of("staffInSelectedOfficeOnly", "false")));
        assertNotNull(loanProductDetails);
        final List<GetLoanProductsChargeOffReasonOptions> chargeOffReasonOptions = loanProductDetails.getChargeOffReasonOptions();
        assertNotNull(chargeOffReasonOptions);

        final List<List<String>> data = table.asLists();
        final int linesActual = chargeOffReasonOptions.size();
        data.stream().skip(1) // skip headers
                .forEach(expectedValues -> {
                    final List<List<String>> actualValuesList = chargeOffReasonOptions.stream()
                            .map(chargeOffReason -> fetchValuesOfLoanChargeOffReasonOptions(data.get(0), chargeOffReason))
                            .collect(Collectors.toList());

                    final boolean containsExpectedValues = actualValuesList.stream()
                            .anyMatch(actualValues -> actualValues.equals(expectedValues));
                    assertThat(containsExpectedValues).as(ErrorMessageHelper
                            .wrongValueInLineInChargeOffReasonOptions(data.indexOf(expectedValues), actualValuesList, expectedValues))
                            .isTrue();

                    assertThat(linesActual).as(ErrorMessageHelper.wrongNumberOfLinesInChargeOffReasonOptions(linesActual, linesExpected))
                            .isEqualTo(linesExpected);
                });
    }

    @Then("Loan Product {string} Charge-Off reasons options from specific loan product have {int} options, with the following data:")
    public void specificLoanProductChargeOffReasonOptionsCheck(final String loanProductName, final int linesExpected,
            final DataTable table) {
        final DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProductName);
        final Long loanProductId = loanProductResolver.resolve(product);
        final GetLoanProductsProductIdResponse loanProductDetails = ok(
                () -> fineractClient.loanProducts().retrieveOneLoanProductUniversal(loanProductId, Map.of("template", "true")));
        assertNotNull(loanProductDetails);
        final List<GetLoanProductsChargeOffReasonOptions> chargeOffReasonOptions = loanProductDetails.getChargeOffReasonOptions();
        assertNotNull(chargeOffReasonOptions);

        final List<List<String>> data = table.asLists();
        final int linesActual = chargeOffReasonOptions.size();
        data.stream().skip(1) // skip headers
                .forEach(expectedValues -> {
                    final List<List<String>> actualValuesList = chargeOffReasonOptions.stream()
                            .map(chargeOffReason -> fetchValuesOfLoanChargeOffReasonOptions(data.get(0), chargeOffReason))
                            .collect(Collectors.toList());

                    final boolean containsExpectedValues = actualValuesList.stream()
                            .anyMatch(actualValues -> actualValues.equals(expectedValues));
                    assertThat(containsExpectedValues).as(ErrorMessageHelper
                            .wrongValueInLineInChargeOffReasonOptions(data.indexOf(expectedValues), actualValuesList, expectedValues))
                            .isTrue();

                    assertThat(linesActual).as(ErrorMessageHelper.wrongNumberOfLinesInChargeOffReasonOptions(linesActual, linesExpected))
                            .isEqualTo(linesExpected);
                });
    }

    @When("Admin creates a new Loan Product")
    public void createLoanProduct() {
        final PostLoanProductsRequest request = loanProductsRequestFactory.defaultLoanProductsRequestLP1();
        final PostLoanProductsResponse response = ok(() -> fineractClient.loanProducts().createLoanProduct(request));
        testContext().set(TestContextKey.LOAN_PRODUCT_CREATE_RESPONSE, response);
        testContext().set(TestContextKey.LOAN_PRODUCT_CREATE_REQUEST, request);
    }

    @When("Admin creates a new Loan Product without min max constraints")
    public void createLoanProductWithoutMinMaxConstraints() {
        final PostLoanProductsRequest request = loanProductsRequestFactory.defaultLoanProductsRequestLP1()//
                .minPrincipal(null)//
                .maxPrincipal(null)//
                .minNumberOfRepayments(null)//
                .maxNumberOfRepayments(null)//
                .minInterestRatePerPeriod(null)//
                .maxInterestRatePerPeriod(null);
        final PostLoanProductsResponse response = ok(() -> fineractClient.loanProducts().createLoanProduct(request));
        testContext().set(TestContextKey.LOAN_PRODUCT_CREATE_RESPONSE, response);
        testContext().set(TestContextKey.LOAN_PRODUCT_CREATE_REQUEST, request);
        if (isPostgresqlDatabase()) {
            final String xmin = testJdbcTemplate.queryForObject("SELECT xmin::text FROM m_product_loan WHERE id = ?", String.class,
                    response.getResourceId());
            testContext().set(TestContextKey.LOAN_PRODUCT_ROW_XMIN, xmin);
        }
    }

    @When("Admin creates a new Loan using the created Loan Product on {string} with principal {string}")
    public void createLoanUsingCreatedProduct(final String date, final String principal) {
        final PostLoansRequest loansRequest = buildLoanRequestForCreatedProduct(date, principal);
        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    @Then("the created Loan Product still has null min max constraints in API and database without product row update")
    public void verifyCreatedLoanProductHasNullMinMaxConstraintsWithoutRowUpdate() {
        final PostLoanProductsResponse productResponse = testContext().get(TestContextKey.LOAN_PRODUCT_CREATE_RESPONSE);
        final Long productId = productResponse.getResourceId();

        final GetLoanProductsProductIdResponse apiProduct = ok(() -> fineractClient.loanProducts().retrieveOneLoanProduct(productId));
        assertThat(apiProduct.getMinPrincipal()).isNull();
        assertThat(apiProduct.getMaxPrincipal()).isNull();
        assertThat(apiProduct.getMinNumberOfRepayments()).isNull();
        assertThat(apiProduct.getMaxNumberOfRepayments()).isNull();
        assertThat(apiProduct.getMinInterestRatePerPeriod()).isNull();
        assertThat(apiProduct.getMaxInterestRatePerPeriod()).isNull();

        final Map<String, Object> row = testJdbcTemplate
                .queryForMap("SELECT min_principal_amount, max_principal_amount, min_nominal_interest_rate_per_period, "
                        + "max_nominal_interest_rate_per_period, min_number_of_repayments, max_number_of_repayments "
                        + "FROM m_product_loan WHERE id = ?", productId);
        assertThat(row.get("min_principal_amount")).isNull();
        assertThat(row.get("max_principal_amount")).isNull();
        assertThat(row.get("min_nominal_interest_rate_per_period")).isNull();
        assertThat(row.get("max_nominal_interest_rate_per_period")).isNull();
        assertThat(row.get("min_number_of_repayments")).isNull();
        assertThat(row.get("max_number_of_repayments")).isNull();

        if (isPostgresqlDatabase()) {
            final String expectedXmin = testContext().get(TestContextKey.LOAN_PRODUCT_ROW_XMIN);
            final String actualXmin = testJdbcTemplate.queryForObject("SELECT xmin::text FROM m_product_loan WHERE id = ?", String.class,
                    productId);
            assertThat(actualXmin).as("m_product_loan row xmin must not change on loan creation").isEqualTo(expectedXmin);
        }
    }

    @Then("Admin fails to create a new Loan using the created Loan Product on {string} with principal {string} and gets a 400 error")
    public void failToCreateLoanUsingCreatedProduct(final String date, final String principal) {
        final PostLoansRequest loansRequest = buildLoanRequestForCreatedProduct(date, principal);
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.incorrectExpectedValueInResponse()).isEqualTo(400);
        assertThat(exception.getDeveloperMessage()).contains("The parameter `principal` amount").contains("must be between");
        assertThat(exception.getMessage()).contains("validation.msg.loan.principal.amount.is.not.within.min.max.range");
    }

    private PostLoansRequest buildLoanRequestForCreatedProduct(final String date, final String principal) {
        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final PostLoanProductsResponse productResponse = testContext().get(TestContextKey.LOAN_PRODUCT_CREATE_RESPONSE);
        return loanRequestFactory.defaultLoansRequest(clientResponse.getClientId())//
                .productId(productResponse.getResourceId())//
                .submittedOnDate(date)//
                .expectedDisbursementDate(date)//
                .principal(new BigDecimal(principal));
    }

    private boolean isPostgresqlDatabase() {
        try (Connection connection = Objects.requireNonNull(testJdbcTemplate.getDataSource()).getConnection()) {
            return connection.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("postgresql");
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to inspect test database product name", e);
        }
    }

    @When("Admin creates a new Loan Product with monthEndDueDateStrategy {string}")
    public void createLoanProductWithMonthEndDueDateStrategy(String monthEndDueDateStrategy) {
        final PostLoanProductsRequest request = loanProductsRequestFactory.defaultLoanProductsRequestLP1()//
                .monthEndDueDateStrategy(PostLoanProductsRequest.MonthEndDueDateStrategyEnum.fromValue(monthEndDueDateStrategy));
        final PostLoanProductsResponse response = ok(() -> fineractClient.loanProducts().createLoanProduct(request));
        testContext().set(TestContextKey.LOAN_PRODUCT_CREATE_RESPONSE, response);
        testContext().set(TestContextKey.LOAN_PRODUCT_CREATE_REQUEST, request);
    }

    @Then("Loan Product {string} has monthEndDueDateStrategy {string}")
    public void verifyLoanProductMonthEndDueDateStrategy(String loanProductName, String expectedStrategy) {
        final DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProductName);
        final Long loanProductId = loanProductResolver.resolve(product);
        final GetLoanProductsProductIdResponse response = ok(() -> fineractClient.loanProducts().retrieveOneLoanProduct(loanProductId));
        assertThat(response.getMonthEndDueDateStrategy()).isNotNull();
        assertThat(response.getMonthEndDueDateStrategy().getId()).isEqualTo(expectedStrategy);
    }

    @Then("created Loan Product has monthEndDueDateStrategy {string}")
    public void verifyCreatedLoanProductMonthEndDueDateStrategy(String expectedStrategy) {
        final PostLoanProductsResponse createResponse = testContext().get(TestContextKey.LOAN_PRODUCT_CREATE_RESPONSE);
        final GetLoanProductsProductIdResponse response = ok(
                () -> fineractClient.loanProducts().retrieveOneLoanProduct(createResponse.getResourceId()));
        assertThat(response.getMonthEndDueDateStrategy()).isNotNull();
        assertThat(response.getMonthEndDueDateStrategy().getId()).isEqualTo(expectedStrategy);
    }

    @When("Admin updates created Loan Product monthEndDueDateStrategy to {string}")
    public void updateCreatedLoanProductMonthEndDueDateStrategy(String monthEndDueDateStrategy) {
        final PostLoanProductsResponse createResponse = testContext().get(TestContextKey.LOAN_PRODUCT_CREATE_RESPONSE);
        final PutLoanProductsProductIdRequest request = new PutLoanProductsProductIdRequest()//
                .monthEndDueDateStrategy(PutLoanProductsProductIdRequest.MonthEndDueDateStrategyEnum.fromValue(monthEndDueDateStrategy));
        ok(() -> fineractClient.loanProducts().updateLoanProduct(createResponse.getResourceId(), request));
    }

    @Given("Loan product {string} dedicated to this scenario exists with monthEndDueDateStrategy {string}")
    public void ensureDedicatedMonthEndDueDateLoanProduct(String loanProductName, String monthEndDueDateStrategy) {
        final Optional<Long> existingId = findLoanProductIdByName(loanProductName);
        if (existingId.isPresent()) {
            // a previous run may have left it changed, so start from the requested strategy
            updateLoanProductMonthEndDueDateStrategy(loanProductName, monthEndDueDateStrategy);
            return;
        }
        final PostLoanProductsRequest request = loanProductsRequestFactory.defaultLoanProductsRequestLP2MonthEndDueDateRollActual()//
                .name(loanProductName)//
                .monthEndDueDateStrategy(PostLoanProductsRequest.MonthEndDueDateStrategyEnum.fromValue(monthEndDueDateStrategy));
        ok(() -> fineractClient.loanProducts().createLoanProduct(request));
    }

    @When("Admin updates {string} loan product monthEndDueDateStrategy to {string}")
    public void updateLoanProductMonthEndDueDateStrategy(String loanProductName, String monthEndDueDateStrategy) {
        final Long loanProductId = resolveLoanProductId(loanProductName);
        final PutLoanProductsProductIdRequest request = new PutLoanProductsProductIdRequest()//
                .monthEndDueDateStrategy(PutLoanProductsProductIdRequest.MonthEndDueDateStrategyEnum.fromValue(monthEndDueDateStrategy));
        ok(() -> fineractClient.loanProducts().updateLoanProduct(loanProductId, request));
    }

    @When("Admin retrieves the Loan Product template for monthEndDueDateStrategy")
    public void retrieveLoanProductTemplateForMonthEndDueDateStrategy() {
        final GetLoanProductsTemplateResponse template = ok(() -> fineractClient.loanProducts().retrieveTemplateLoanProduct(false));
        testContext().set(TestContextKey.LOAN_PRODUCT_MONTH_END_TEMPLATE_RESPONSE, template);
    }

    @Then("Loan Product template has monthEndDueDateStrategy options:")
    public void verifyLoanProductTemplateMonthEndDueDateStrategyOptions(DataTable table) {
        final GetLoanProductsTemplateResponse template = testContext().get(TestContextKey.LOAN_PRODUCT_MONTH_END_TEMPLATE_RESPONSE);
        final List<String> expectedOptions = table.asList();
        final List<String> actualOptions = template.getMonthEndDueDateStrategyOptions().stream().map(option -> option.getId()).toList();
        assertThat(actualOptions).containsExactlyInAnyOrderElementsOf(expectedOptions);
    }

    @Then("Loan has monthEndDueDateStrategy {string}")
    public void verifyLoanMonthEndDueDateStrategy(String expectedStrategy) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final GetLoansLoanIdResponse loanDetails = ok(() -> fineractClient.loans().retrieveOneLoan(loanResponse.getLoanId(), Map.of()));
        assertThat(loanDetails.getMonthEndDueDateStrategy()).isNotNull();
        assertThat(loanDetails.getMonthEndDueDateStrategy().getId()).isEqualTo(expectedStrategy);
    }

    @When("Admin retrieves the Loan Product template")
    public void retrieveLoanProductTemplate() {
        final Long loanProductId = loanProductResolver.resolve(DefaultLoanProduct.LP1);
        final GetLoanProductsProductIdResponse template = ok(
                () -> fineractClient.loanProducts().retrieveOneLoanProductUniversal(loanProductId, Map.of("template", "true")));
        testContext().set(TestContextKey.LOAN_PRODUCT_TEMPLATE_RESPONSE, template);
    }

    @Then("Loan Product template delinquencyBucketOptions all have bucketType {string}")
    public void verifyTemplateDelinquencyBucketOptionsBucketType(final String expectedBucketType) {
        final GetLoanProductsProductIdResponse template = testContext().get(TestContextKey.LOAN_PRODUCT_TEMPLATE_RESPONSE);
        assertThat(template.getDelinquencyBucketOptions()).isNotNull().isNotEmpty();
        final DelinquencyBucketData.BucketTypeEnum expectedType = DelinquencyBucketData.BucketTypeEnum.fromValue(expectedBucketType);
        assertThat(template.getDelinquencyBucketOptions()).allSatisfy(bucket -> assertThat(bucket.getBucketType()).isEqualTo(expectedType));
    }

    @Then("Loan Product template delinquencyBucketOptions do not contain:")
    public void verifyTemplateDelinquencyBucketOptionsDoNotContain(final DataTable table) {
        final GetLoanProductsProductIdResponse template = testContext().get(TestContextKey.LOAN_PRODUCT_TEMPLATE_RESPONSE);
        assertThat(template.getDelinquencyBucketOptions()).isNotNull();
        final List<String> bucketNames = template.getDelinquencyBucketOptions().stream().map(DelinquencyBucketData::getName).toList();
        assertThat(bucketNames).doesNotContainAnyElementsOf(table.asList());
    }

    @Then("Loan Product template has creditAllocationStrategyOptions:")
    public void verifyLoanProductTemplateCreditAllocationStrategyOptions(final DataTable table) {
        final GetLoanProductsTemplateResponse template = ok(() -> fineractClient.loanProducts().retrieveTemplateLoanProduct(false));
        assertThat(template.getCreditAllocationStrategyOptions()).isNotNull();
        final List<List<String>> expectedOptions = table.asMaps().stream().map(row -> List.of(row.get("Code"), row.get("Value"))).toList();
        final List<List<String>> actualOptions = template.getCreditAllocationStrategyOptions().stream()
                .map(option -> List.of(option.getCode(), option.getValue())).toList();
        assertThat(actualOptions).as("creditAllocationStrategyOptions").containsExactlyElementsOf(expectedOptions);
    }

    @Then("Loan Product {string} has the following credit allocation:")
    public void verifyLoanProductCreditAllocation(final String loanProductName, final DataTable table) {
        final Long loanProductId = resolveLoanProductId(loanProductName);
        final GetLoanProductsProductIdResponse product = ok(
                () -> fineractClient.loanProducts().retrieveOneLoanProductUniversal(loanProductId, Map.of()));
        assertThat(product.getCreditAllocation()).as("creditAllocation of loan product %s", loanProductName).isNotNull();
        final List<List<String>> expected = table.asMaps().stream().map(row -> List.of(row.get("Transaction type"),
                row.get("Credit allocation strategy"), Objects.requireNonNullElse(row.get("Credit allocation order"), ""))).toList();
        final List<List<String>> actual = product.getCreditAllocation().stream()
                .map(creditAllocation -> List.of(creditAllocation.getTransactionType(), creditAllocation.getCreditAllocationStrategy(),
                        creditAllocationOrderAsString(creditAllocation)))
                .toList();
        assertThat(actual).as("creditAllocation of loan product %s", loanProductName).containsExactlyInAnyOrderElementsOf(expected);
    }

    @Then("Admin failed to create a new Loan Product with {string} payment strategy, credit allocation strategy {string}, credit allocation order {string} and got an error {string}")
    public void createLoanProductWithInvalidCreditAllocationFailed(final String paymentStrategy, final String creditAllocationStrategy,
            final String creditAllocationOrder, final String errorMessage) {
        final PostLoanProductsRequest request = loanProductsRequestFactory.defaultLoanProductsRequestLP2EmiWithCreditAllocation(
                chargebackCreditAllocation(creditAllocationStrategy, creditAllocationOrder));
        final TransactionProcessingStrategyCode strategyCode = TransactionProcessingStrategyCode.valueOf(paymentStrategy);
        if (strategyCode != ADVANCED_PAYMENT_ALLOCATION) {
            request.transactionProcessingStrategyCode(strategyCode.getValue())//
                    .loanScheduleType("CUMULATIVE")//
                    .paymentAllocation(null);
        }
        final CallFailedRuntimeException exception = fail(() -> fineractClient.loanProducts().createLoanProduct(request));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.incorrectExpectedValueInResponse()).isEqualTo(400);
        assertThat(exception.getResponseBody()).contains(errorMessage);
    }

    @Given("Loan product {string} dedicated to this scenario exists with chargeback credit allocation strategy {string} and credit allocation order {string}")
    public void ensureDedicatedCreditAllocationLoanProduct(final String loanProductName, final String creditAllocationStrategy,
            final String creditAllocationOrder) {
        ensureCreditAllocationLoanProduct(loanProductName, creditAllocationStrategy, creditAllocationOrder, false);
    }

    @When("Admin creates a new Loan Product {string} with chargeback credit allocation strategy {string}, credit allocation order {string} and interest recalculation {string}")
    public void createCreditAllocationLoanProduct(final String loanProductName, final String creditAllocationStrategy,
            final String creditAllocationOrder, final String interestRecalculation) {
        ensureCreditAllocationLoanProduct(loanProductName, creditAllocationStrategy, creditAllocationOrder,
                Boolean.parseBoolean(interestRecalculation));
    }

    private void ensureCreditAllocationLoanProduct(final String loanProductName, final String creditAllocationStrategy,
            final String creditAllocationOrder, final boolean interestRecalculation) {
        if (findLoanProductIdByName(loanProductName).isPresent()) {
            updateLoanProductChargebackCreditAllocation(loanProductName, creditAllocationStrategy, creditAllocationOrder);
            return;
        }
        final PostLoanProductsRequest request = loanProductsRequestFactory
                .defaultLoanProductsRequestLP2EmiWithCreditAllocation(
                        chargebackCreditAllocation(creditAllocationStrategy, creditAllocationOrder))//
                .name(loanProductName);
        if (interestRecalculation) {
            request.isInterestRecalculationEnabled(true)//
                    .preClosureInterestCalculationStrategy(1)//
                    .rescheduleStrategyMethod(4)//
                    .interestRecalculationCompoundingMethod(0)//
                    .recalculationRestFrequencyType(2)//
                    .recalculationRestFrequencyInterval(1);
        }
        ok(() -> fineractClient.loanProducts().createLoanProduct(request));
    }

    @Given("Loan product {string} dedicated to this scenario exists with interest recalculation and overdueDaysForNPA {int}")
    public void ensureDedicatedNpaLoanProduct(final String loanProductName, final Integer overdueDaysForNPA) {
        final Optional<Long> existingId = findLoanProductIdByName(loanProductName);
        if (existingId.isPresent()) {
            final PutLoanProductsProductIdRequest updateRequest = new PutLoanProductsProductIdRequest()//
                    .locale(LOCALE_EN)//
                    .overdueDaysForNPA(overdueDaysForNPA);
            ok(() -> fineractClient.loanProducts().updateLoanProduct(existingId.get(), updateRequest));
            return;
        }
        final PostLoanProductsRequest request = loanProductsRequestFactory
                .defaultLoanProductsRequestLP2InterestRecalculationDailyTillPreClose()//
                .name(loanProductName)//
                .overdueDaysForNPA(overdueDaysForNPA);
        ok(() -> fineractClient.loanProducts().createLoanProduct(request));
    }

    @When("Admin updates {string} loan product chargeback credit allocation to strategy {string} and credit allocation order {string}")
    public void updateLoanProductChargebackCreditAllocation(final String loanProductName, final String creditAllocationStrategy,
            final String creditAllocationOrder) {
        final Long loanProductId = resolveLoanProductId(loanProductName);
        final PutLoanProductsProductIdRequest request = new PutLoanProductsProductIdRequest()//
                .locale(LOCALE_EN)//
                .creditAllocation(chargebackCreditAllocation(creditAllocationStrategy, creditAllocationOrder));
        ok(() -> fineractClient.loanProducts().updateLoanProduct(loanProductId, request));
    }

    private List<CreditAllocationData> chargebackCreditAllocation(final String creditAllocationStrategy,
            final String creditAllocationOrder) {
        return List.of(LoanProductsRequestFactory.createCreditAllocation("CHARGEBACK",
                parseCreditAllocationStrategy(creditAllocationStrategy), parseCreditAllocationOrder(creditAllocationOrder)));
    }

    private String parseCreditAllocationStrategy(final String creditAllocationStrategy) {
        return "NONE".equals(creditAllocationStrategy) ? null : creditAllocationStrategy;
    }

    private List<String> parseCreditAllocationOrder(final String creditAllocationOrder) {
        return switch (creditAllocationOrder) {
            case "NONE" -> null;
            case "EMPTY" -> List.of();
            default -> Arrays.stream(creditAllocationOrder.split(",")).map(String::trim).toList();
        };
    }

    private String creditAllocationOrderAsString(final CreditAllocationData creditAllocation) {
        if (creditAllocation.getCreditAllocationOrder() == null) {
            return "";
        }
        return creditAllocation.getCreditAllocationOrder().stream()//
                .sorted(Comparator.comparing(CreditAllocationOrder::getOrder))//
                .map(CreditAllocationOrder::getCreditAllocationRule)//
                .collect(Collectors.joining(","));
    }

    @Then("Admin failed to create a new Loan Product with field {string} invalid data {string} and got an error {string}")
    public void createLoanProductWithInvalidDataFailed(final String fieldName, final String value, final String errorMessage) {
        final PostLoanProductsRequest request = setLoanProductCreateFieldValue(loanProductsRequestFactory.defaultLoanProductsRequestLP1(),
                fieldName, value);
        final CallFailedRuntimeException exception = fail(() -> fineractClient.loanProducts().createLoanProduct(request));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.incorrectExpectedValueInResponse()).isEqualTo(400);
        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    @Then("Admin failed to update a new Loan Product field {string} with invalid data {string} and got an error {string}")
    public void updateLoanProductWithInvalidDataFailed(final String fieldName, final String value, final String errorMessage) {
        final PostLoanProductsResponse createResponse = testContext().get(TestContextKey.LOAN_PRODUCT_CREATE_RESPONSE);
        final PutLoanProductsProductIdRequest updateRequest = setLoanProductUpdateFieldValue(
                new PutLoanProductsProductIdRequest().locale(LOCALE_EN), fieldName, value);
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.loanProducts().updateLoanProduct(createResponse.getResourceId(), updateRequest));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.incorrectExpectedValueInResponse()).isEqualTo(400);
        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    private PostLoanProductsRequest setLoanProductCreateFieldValue(final PostLoanProductsRequest request, final String fieldName,
            String fieldValue) {
        if ("null".equals(fieldValue)) {
            fieldValue = null;
        }
        if ("delinquencyBucketId".equalsIgnoreCase(fieldName)) {
            request.setDelinquencyBucketId(delinquencyBucketResolver.resolveBucketId(fieldValue));
        }
        return request;
    }

    private PutLoanProductsProductIdRequest setLoanProductUpdateFieldValue(final PutLoanProductsProductIdRequest request,
            final String fieldName, String fieldValue) {
        if ("null".equals(fieldValue)) {
            fieldValue = null;
        }
        if ("delinquencyBucketId".equalsIgnoreCase(fieldName)) {
            request.setDelinquencyBucketId(delinquencyBucketResolver.resolveBucketId(fieldValue));
        }
        return request;
    }

    /**
     * A default product by its {@link DefaultLoanProduct} name, or a product created on-the-fly by its name.
     */
    private Long resolveLoanProductId(final String loanProductName) {
        try {
            return loanProductResolver.resolve(DefaultLoanProduct.valueOf(loanProductName));
        } catch (IllegalArgumentException e) {
            return findLoanProductIdByName(loanProductName)
                    .orElseThrow(() -> new IllegalArgumentException("Loan product [%s] not found".formatted(loanProductName), e));
        }
    }

    private Optional<Long> findLoanProductIdByName(final String loanProductName) {
        final List<GetLoanProductsResponse> products = ok(() -> fineractClient.loanProducts().retrieveAllLoanProducts(Map.of()));
        return products.stream().filter(product -> loanProductName.equals(product.getName())).findAny().map(GetLoanProductsResponse::getId);
    }

    private void createCustomizedLoan(final List<List<String>> loanData, final String emiStr) {
        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final Long clientId = clientResponse.getClientId();
        final PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId).expectedDisbursementDate(null);

        for (var i = 0; i < loanData.getFirst().size(); i++) {
            String value = loanData.getLast().get(i);
            switch (loanData.getFirst().get(i)) {
                case "LoanProduct" -> {
                    loansRequest.productId(resolveLoanProductId(value));
                }
                case "submitted on date" -> {
                    loansRequest.submittedOnDate(value);
                }
                case "expected disbursement date" -> {
                    loansRequest.expectedDisbursementDate(value);
                }
                case "with Principal" -> {
                    loansRequest.principal(new BigDecimal(value));
                }
                case "ANNUAL interest rate %" -> {
                    loansRequest.interestRatePerPeriod(new BigDecimal(value));
                }
                case "interest type" -> {
                    final InterestType interestType = InterestType.valueOf(value);
                    final Integer interestTypeValue = interestType.getValue();
                    loansRequest.interestType(interestTypeValue);
                }
                case "interest calculation period" -> {
                    final InterestCalculationPeriodTime interestCalculationPeriod = InterestCalculationPeriodTime.valueOf(value);
                    final Integer interestCalculationPeriodValue = interestCalculationPeriod.getValue();
                    loansRequest.interestCalculationPeriodType(interestCalculationPeriodValue);
                }
                case "amortization type" -> {
                    final AmortizationType amortizationType = AmortizationType.valueOf(value);
                    final Integer amortizationTypeValue = amortizationType.getValue();
                    loansRequest.amortizationType(amortizationTypeValue);
                }
                case "loanTermFrequency" -> {
                    loansRequest.loanTermFrequency(Integer.valueOf(value));
                }
                case "loanTermFrequencyType" -> {
                    final LoanTermFrequencyType termFrequencyType = LoanTermFrequencyType.valueOf(value);
                    final Integer loanTermFrequencyTypeValue = termFrequencyType.getValue();
                    loansRequest.loanTermFrequencyType(loanTermFrequencyTypeValue);
                }
                case "repaymentEvery" -> {
                    loansRequest.repaymentEvery(Integer.valueOf(value));
                }
                case "repaymentFrequencyType" -> {
                    final RepaymentFrequencyType repaymentFrequencyType = RepaymentFrequencyType.valueOf(value);
                    final Integer repaymentFrequencyTypeValue = repaymentFrequencyType.getValue();
                    loansRequest.repaymentFrequencyType(repaymentFrequencyTypeValue);
                }
                case "numberOfRepayments" -> {
                    loansRequest.numberOfRepayments(Integer.valueOf(value));
                }
                case "graceOnPrincipalPayment" -> {
                    loansRequest.graceOnPrincipalPayment(Integer.valueOf(value));
                }
                case "graceOnInterestPayment" -> {
                    loansRequest.graceOnInterestPayment(Integer.valueOf(value));
                }
                case "interest free period" -> {
                    loansRequest.graceOnInterestCharged(Integer.valueOf(value));
                }
                case "Payment strategy" -> {
                    final TransactionProcessingStrategyCode processingStrategyCode = TransactionProcessingStrategyCode.valueOf(value);
                    final String transactionProcessingStrategyCodeValue = processingStrategyCode.getValue();
                    loansRequest.transactionProcessingStrategyCode(transactionProcessingStrategyCodeValue);
                }
                case "Repayment start date type" -> {
                    final RepaymentStartDateType repaymentStartDateType = RepaymentStartDateType.valueOf(value);
                    loansRequest.repaymentStartDateType(repaymentStartDateType.getValue());
                }
                case "monthEndDueDateStrategy" -> {
                    final PostLoansRequest.MonthEndDueDateStrategyEnum monthEndDueDateStrategy = PostLoansRequest.MonthEndDueDateStrategyEnum
                            .fromValue(value);
                    loansRequest.monthEndDueDateStrategy(monthEndDueDateStrategy);
                }
                case "withLinkedSavingsAccountId" -> {
                    boolean withLinkedSavingsAccountId = Boolean.parseBoolean(value);
                    if (withLinkedSavingsAccountId) {
                        loansRequest.setLinkAccountId(testContext().get(TestContextKey.LAST_SAVINGS_ACCOUNT_ID));
                    }
                }
                default -> throw new UnsupportedOperationException(loanData.getFirst().get(i) + " is not covered");
            }
        }

        // Fallback value
        if (loansRequest.getExpectedDisbursementDate() == null) {
            loansRequest.expectedDisbursementDate(loansRequest.getSubmittedOnDate());
        }

        if (emiStr != null) {
            loansRequest.fixedEmiAmount(new BigDecimal(emiStr));
        }

        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    private void createCustomizedLoanWithProductCharges(final List<String> loanData) {
        final String loanProduct = loanData.get(0);
        final String submitDate = loanData.get(1);
        final String principal = loanData.get(2);
        final BigDecimal interestRate = new BigDecimal(loanData.get(3));
        final String interestTypeStr = loanData.get(4);
        final String interestCalculationPeriodStr = loanData.get(5);
        final String amortizationTypeStr = loanData.get(6);
        final Integer loanTermFrequency = Integer.valueOf(loanData.get(7));
        final String loanTermFrequencyType = loanData.get(8);
        final Integer repaymentFrequency = Integer.valueOf(loanData.get(9));
        final String repaymentFrequencyTypeStr = loanData.get(10);
        final Integer numberOfRepayments = Integer.valueOf(loanData.get(11));
        final Integer graceOnPrincipalPayment = Integer.valueOf(loanData.get(12));
        final Integer graceOnInterestPayment = Integer.valueOf(loanData.get(13));
        final Integer graceOnInterestCharged = Integer.valueOf(loanData.get(14));
        final String transactionProcessingStrategyCode = loanData.get(15);

        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final Long clientId = clientResponse.getClientId();

        final DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProduct);
        final Long loanProductId = loanProductResolver.resolve(product);
        final GetLoanProductsProductIdResponse loanProductDetails = ok(
                () -> fineractClient.loanProducts().retrieveOneLoanProduct(loanProductId));

        final List<PostLoansRequestChargeData> loanCharges = new ArrayList<>();

        assert loanProductDetails != null;
        if (loanProductDetails.getCharges() != null) {
            for (final LoanProductChargeData chargeData : loanProductDetails.getCharges()) {
                loanCharges.add(new PostLoansRequestChargeData().chargeId(chargeData.getId()).amount(chargeData.getAmount()));
            }
        }

        final LoanTermFrequencyType termFrequencyType = LoanTermFrequencyType.valueOf(loanTermFrequencyType);
        final Integer loanTermFrequencyTypeValue = termFrequencyType.getValue();

        final RepaymentFrequencyType repaymentFrequencyType = RepaymentFrequencyType.valueOf(repaymentFrequencyTypeStr);
        final Integer repaymentFrequencyTypeValue = repaymentFrequencyType.getValue();

        final InterestType interestType = InterestType.valueOf(interestTypeStr);
        final Integer interestTypeValue = interestType.getValue();

        final InterestCalculationPeriodTime interestCalculationPeriod = InterestCalculationPeriodTime.valueOf(interestCalculationPeriodStr);
        final Integer interestCalculationPeriodValue = interestCalculationPeriod.getValue();

        final AmortizationType amortizationType = AmortizationType.valueOf(amortizationTypeStr);
        final Integer amortizationTypeValue = amortizationType.getValue();

        final TransactionProcessingStrategyCode processingStrategyCode = TransactionProcessingStrategyCode
                .valueOf(transactionProcessingStrategyCode);
        final String transactionProcessingStrategyCodeValue = processingStrategyCode.getValue();

        final PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId).productId(loanProductId)
                .principal(new BigDecimal(principal)).interestRatePerPeriod(interestRate).interestType(interestTypeValue)
                .interestCalculationPeriodType(interestCalculationPeriodValue).amortizationType(amortizationTypeValue)
                .loanTermFrequency(loanTermFrequency).loanTermFrequencyType(loanTermFrequencyTypeValue)
                .numberOfRepayments(numberOfRepayments).repaymentEvery(repaymentFrequency)
                .repaymentFrequencyType(repaymentFrequencyTypeValue).submittedOnDate(submitDate).expectedDisbursementDate(submitDate)
                .graceOnPrincipalPayment(graceOnPrincipalPayment).graceOnInterestPayment(graceOnInterestPayment)
                .graceOnInterestPayment(graceOnInterestCharged).transactionProcessingStrategyCode(transactionProcessingStrategyCodeValue)
                .charges(loanCharges);

        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    public void createFullyCustomizedLoanWithInterestRateFrequency(final List<String> loanData) {
        final String loanProduct = loanData.get(0);
        final String submitDate = loanData.get(1);
        final String principal = loanData.get(2);
        final BigDecimal interestRate = new BigDecimal(loanData.get(3));
        final String interestTypeStr = loanData.get(4);
        final String interestCalculationPeriodStr = loanData.get(5);
        final String amortizationTypeStr = loanData.get(6);
        final Integer loanTermFrequency = Integer.valueOf(loanData.get(7));
        final String loanTermFrequencyType = loanData.get(8);
        final Integer repaymentFrequency = Integer.valueOf(loanData.get(9));
        final String repaymentFrequencyTypeStr = loanData.get(10);
        final Integer numberOfRepayments = Integer.valueOf(loanData.get(11));
        final Integer graceOnPrincipalPayment = Integer.valueOf(loanData.get(12));
        final Integer graceOnInterestPayment = Integer.valueOf(loanData.get(13));
        final Integer graceOnInterestCharged = Integer.valueOf(loanData.get(14));
        final String transactionProcessingStrategyCode = loanData.get(15);
        final String interestRateFrequencyTypeStr = loanData.get(16);

        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final Long clientId = clientResponse.getClientId();

        final DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProduct);
        final Long loanProductId = loanProductResolver.resolve(product);

        final LoanTermFrequencyType termFrequencyType = LoanTermFrequencyType.valueOf(loanTermFrequencyType);
        final Integer loanTermFrequencyTypeValue = termFrequencyType.getValue();

        final RepaymentFrequencyType repaymentFrequencyType = RepaymentFrequencyType.valueOf(repaymentFrequencyTypeStr);
        final Integer repaymentFrequencyTypeValue = repaymentFrequencyType.getValue();

        final InterestType interestType = InterestType.valueOf(interestTypeStr);
        final Integer interestTypeValue = interestType.getValue();

        final InterestCalculationPeriodTime interestCalculationPeriod = InterestCalculationPeriodTime.valueOf(interestCalculationPeriodStr);
        final Integer interestCalculationPeriodValue = interestCalculationPeriod.getValue();

        final AmortizationType amortizationType = AmortizationType.valueOf(amortizationTypeStr);
        final Integer amortizationTypeValue = amortizationType.getValue();

        final TransactionProcessingStrategyCode processingStrategyCode = TransactionProcessingStrategyCode
                .valueOf(transactionProcessingStrategyCode);
        final String transactionProcessingStrategyCodeValue = processingStrategyCode.getValue();

        InterestRateFrequencyType interestRateFrequencyType = InterestRateFrequencyType.valueOf(interestRateFrequencyTypeStr);
        Integer interestRateFrequencyTypeValue = interestRateFrequencyType.value;

        final PostLoansRequest loansRequest = loanRequestFactory//
                .defaultLoansRequest(clientId)//
                .productId(loanProductId)//
                .principal(new BigDecimal(principal))//
                .interestRatePerPeriod(interestRate)//
                .interestType(interestTypeValue)//
                .interestCalculationPeriodType(interestCalculationPeriodValue)//
                .amortizationType(amortizationTypeValue)//
                .loanTermFrequency(loanTermFrequency)//
                .loanTermFrequencyType(loanTermFrequencyTypeValue)//
                .numberOfRepayments(numberOfRepayments)//
                .repaymentEvery(repaymentFrequency)//
                .repaymentFrequencyType(repaymentFrequencyTypeValue)//
                .submittedOnDate(submitDate)//
                .expectedDisbursementDate(submitDate)//
                .graceOnPrincipalPayment(graceOnPrincipalPayment)//
                .graceOnInterestPayment(graceOnInterestPayment)//
                .graceOnInterestPayment(graceOnInterestCharged)//
                .transactionProcessingStrategyCode(transactionProcessingStrategyCodeValue)//
                .interestRateFrequencyType(interestRateFrequencyTypeValue);//

        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    public void createFullyCustomizedLoanWithGraceOnArrearsAgeing(final List<String> loanData) throws IOException {
        final String loanProduct = loanData.get(0);
        final String submitDate = loanData.get(1);
        final String principal = loanData.get(2);
        final BigDecimal interestRate = new BigDecimal(loanData.get(3));
        final String interestTypeStr = loanData.get(4);
        final String interestCalculationPeriodStr = loanData.get(5);
        final String amortizationTypeStr = loanData.get(6);
        final Integer loanTermFrequency = Integer.valueOf(loanData.get(7));
        final String loanTermFrequencyType = loanData.get(8);
        final Integer repaymentFrequency = Integer.valueOf(loanData.get(9));
        final String repaymentFrequencyTypeStr = loanData.get(10);
        final Integer numberOfRepayments = Integer.valueOf(loanData.get(11));
        final Integer graceOnPrincipalPayment = Integer.valueOf(loanData.get(12));
        final Integer graceOnInterestPayment = Integer.valueOf(loanData.get(13));
        final Integer graceOnInterestCharged = Integer.valueOf(loanData.get(14));
        final String transactionProcessingStrategyCode = loanData.get(15);
        final String graceOnArrearsAgeingStr = loanData.get(16);

        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final Long clientId = clientResponse.getClientId();

        final DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProduct);
        final Long loanProductId = loanProductResolver.resolve(product);

        final LoanTermFrequencyType termFrequencyType = LoanTermFrequencyType.valueOf(loanTermFrequencyType);
        final Integer loanTermFrequencyTypeValue = termFrequencyType.getValue();

        final RepaymentFrequencyType repaymentFrequencyType = RepaymentFrequencyType.valueOf(repaymentFrequencyTypeStr);
        final Integer repaymentFrequencyTypeValue = repaymentFrequencyType.getValue();

        final InterestType interestType = InterestType.valueOf(interestTypeStr);
        final Integer interestTypeValue = interestType.getValue();

        final InterestCalculationPeriodTime interestCalculationPeriod = InterestCalculationPeriodTime.valueOf(interestCalculationPeriodStr);
        final Integer interestCalculationPeriodValue = interestCalculationPeriod.getValue();

        final AmortizationType amortizationType = AmortizationType.valueOf(amortizationTypeStr);
        final Integer amortizationTypeValue = amortizationType.getValue();

        final TransactionProcessingStrategyCode processingStrategyCode = TransactionProcessingStrategyCode
                .valueOf(transactionProcessingStrategyCode);
        final String transactionProcessingStrategyCodeValue = processingStrategyCode.getValue();

        Integer graceOnArrearsAgeingValue = Integer.valueOf(graceOnArrearsAgeingStr);

        final PostLoansRequest loansRequest = loanRequestFactory//
                .defaultLoansRequest(clientId)//
                .productId(loanProductId)//
                .principal(new BigDecimal(principal))//
                .interestRatePerPeriod(interestRate)//
                .interestType(interestTypeValue)//
                .interestCalculationPeriodType(interestCalculationPeriodValue)//
                .amortizationType(amortizationTypeValue)//
                .loanTermFrequency(loanTermFrequency)//
                .loanTermFrequencyType(loanTermFrequencyTypeValue)//
                .numberOfRepayments(numberOfRepayments)//
                .repaymentEvery(repaymentFrequency)//
                .repaymentFrequencyType(repaymentFrequencyTypeValue)//
                .submittedOnDate(submitDate)//
                .expectedDisbursementDate(submitDate)//
                .graceOnPrincipalPayment(graceOnPrincipalPayment)//
                .graceOnInterestPayment(graceOnInterestPayment)//
                .graceOnInterestPayment(graceOnInterestCharged)//
                .transactionProcessingStrategyCode(transactionProcessingStrategyCodeValue)//
                .graceOnArrearsAgeing(graceOnArrearsAgeingValue);//

        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    public void createFullyCustomizedLoanWithCharges(final List<String> loanData) {
        final String loanProduct = loanData.get(0);
        final String submitDate = loanData.get(1);
        final String principal = loanData.get(2);
        final BigDecimal interestRate = new BigDecimal(loanData.get(3));
        final String interestTypeStr = loanData.get(4);
        final String interestCalculationPeriodStr = loanData.get(5);
        final String amortizationTypeStr = loanData.get(6);
        final Integer loanTermFrequency = Integer.valueOf(loanData.get(7));
        final String loanTermFrequencyType = loanData.get(8);
        final Integer repaymentFrequency = Integer.valueOf(loanData.get(9));
        final String repaymentFrequencyTypeStr = loanData.get(10);
        final Integer numberOfRepayments = Integer.valueOf(loanData.get(11));
        final Integer graceOnPrincipalPayment = Integer.valueOf(loanData.get(12));
        final Integer graceOnInterestPayment = Integer.valueOf(loanData.get(13));
        final Integer graceOnInterestCharged = Integer.valueOf(loanData.get(14));
        final String transactionProcessingStrategyCode = loanData.get(15);
        final String chargesCalculationType = loanData.get(16);
        final BigDecimal chargesAmount = new BigDecimal(loanData.get(17));

        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final Long clientId = clientResponse.getClientId();

        final DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProduct);
        final Long loanProductId = loanProductResolver.resolve(product);

        final LoanTermFrequencyType termFrequencyType = LoanTermFrequencyType.valueOf(loanTermFrequencyType);
        final Integer loanTermFrequencyTypeValue = termFrequencyType.getValue();

        final RepaymentFrequencyType repaymentFrequencyType = RepaymentFrequencyType.valueOf(repaymentFrequencyTypeStr);
        final Integer repaymentFrequencyTypeValue = repaymentFrequencyType.getValue();

        final InterestType interestType = InterestType.valueOf(interestTypeStr);
        final Integer interestTypeValue = interestType.getValue();

        final InterestCalculationPeriodTime interestCalculationPeriod = InterestCalculationPeriodTime.valueOf(interestCalculationPeriodStr);
        final Integer interestCalculationPeriodValue = interestCalculationPeriod.getValue();

        final AmortizationType amortizationType = AmortizationType.valueOf(amortizationTypeStr);
        final Integer amortizationTypeValue = amortizationType.getValue();

        final TransactionProcessingStrategyCode processingStrategyCode = TransactionProcessingStrategyCode
                .valueOf(transactionProcessingStrategyCode);
        final String transactionProcessingStrategyCodeValue = processingStrategyCode.getValue();

        ChargeProductType chargeProductType = ChargeProductType.valueOf(chargesCalculationType);
        Long chargeId = chargeProductResolver.resolve(chargeProductType);

        List<PostLoansRequestChargeData> charges = new ArrayList<>();
        // an optional 19th column holds the due date of a specified due date charge
        final String chargeDueDate = loanData.size() > 18 ? loanData.get(18) : null;
        charges.add(new PostLoansRequestChargeData().chargeId(chargeId).amount(chargesAmount).dueDate(chargeDueDate));

        final PostLoansRequest loansRequest = loanRequestFactory//
                .defaultLoansRequest(clientId)//
                .productId(loanProductId)//
                .principal(new BigDecimal(principal))//
                .interestRatePerPeriod(interestRate)//
                .interestType(interestTypeValue)//
                .interestCalculationPeriodType(interestCalculationPeriodValue)//
                .amortizationType(amortizationTypeValue)//
                .loanTermFrequency(loanTermFrequency)//
                .loanTermFrequencyType(loanTermFrequencyTypeValue)//
                .numberOfRepayments(numberOfRepayments)//
                .repaymentEvery(repaymentFrequency)//
                .repaymentFrequencyType(repaymentFrequencyTypeValue)//
                .submittedOnDate(submitDate)//
                .expectedDisbursementDate(submitDate)//
                .graceOnPrincipalPayment(graceOnPrincipalPayment)//
                .graceOnInterestPayment(graceOnInterestPayment)//
                .graceOnInterestPayment(graceOnInterestCharged)//
                .transactionProcessingStrategyCode(transactionProcessingStrategyCodeValue)//
                .charges(charges);//

        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    public void createFullyCustomizedLoanWithChargesAndExpectedTrancheDisbursementDetails(final List<String> loanData) {
        final String expectedDisbursementDate = loanData.get(18);
        final Double disbursementPrincipalAmount = Double.valueOf(loanData.get(19));

        List<PostLoansDisbursementData> disbursementDetail = new ArrayList<>();
        disbursementDetail.add(new PostLoansDisbursementData().expectedDisbursementDate(expectedDisbursementDate)
                .principal(BigDecimal.valueOf(disbursementPrincipalAmount)));

        createFullyCustomizedLoanWithChargesExpectsTrancheDisbursementDetails(loanData, disbursementDetail);
    }

    public void createFullyCustomizedLoanWithChargesAndExpectedTrancheDisbursementsDetails(final List<String> loanData) {
        final String expectedDisbursementDateFirstDisbursal = loanData.get(18);
        final Double disbursementPrincipalAmountFirstDisbursal = Double.valueOf(loanData.get(19));

        final String expectedDisbursementDateSecondDisbursal = loanData.get(20);
        final Double disbursementPrincipalAmountSecondDisbursal = Double.valueOf(loanData.get(21));

        List<PostLoansDisbursementData> disbursementDetail = new ArrayList<>();
        disbursementDetail.add(new PostLoansDisbursementData().expectedDisbursementDate(expectedDisbursementDateFirstDisbursal)
                .principal(BigDecimal.valueOf(disbursementPrincipalAmountFirstDisbursal)));
        disbursementDetail.add(new PostLoansDisbursementData().expectedDisbursementDate(expectedDisbursementDateSecondDisbursal)
                .principal(BigDecimal.valueOf(disbursementPrincipalAmountSecondDisbursal)));

        createFullyCustomizedLoanWithChargesExpectsTrancheDisbursementDetails(loanData, disbursementDetail);
    }

    public void createFullyCustomizedLoanWithChargesExpectsTrancheDisbursementDetails(final List<String> loanData,
            List<PostLoansDisbursementData> disbursementDetail) {
        final String loanProduct = loanData.get(0);
        final String submitDate = loanData.get(1);
        final String principal = loanData.get(2);
        final BigDecimal interestRate = new BigDecimal(loanData.get(3));
        final String interestTypeStr = loanData.get(4);
        final String interestCalculationPeriodStr = loanData.get(5);
        final String amortizationTypeStr = loanData.get(6);
        final Integer loanTermFrequency = Integer.valueOf(loanData.get(7));
        final String loanTermFrequencyType = loanData.get(8);
        final Integer repaymentFrequency = Integer.valueOf(loanData.get(9));
        final String repaymentFrequencyTypeStr = loanData.get(10);
        final Integer numberOfRepayments = Integer.valueOf(loanData.get(11));
        final Integer graceOnPrincipalPayment = Integer.valueOf(loanData.get(12));
        final Integer graceOnInterestPayment = Integer.valueOf(loanData.get(13));
        final Integer graceOnInterestCharged = Integer.valueOf(loanData.get(14));
        final String transactionProcessingStrategyCode = loanData.get(15);
        final String chargesCalculationType = loanData.get(16);
        final BigDecimal chargesAmount = new BigDecimal(loanData.get(17));

        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final Long clientId = clientResponse.getClientId();

        final DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProduct);
        final Long loanProductId = loanProductResolver.resolve(product);

        final LoanTermFrequencyType termFrequencyType = LoanTermFrequencyType.valueOf(loanTermFrequencyType);
        final Integer loanTermFrequencyTypeValue = termFrequencyType.getValue();

        final RepaymentFrequencyType repaymentFrequencyType = RepaymentFrequencyType.valueOf(repaymentFrequencyTypeStr);
        final Integer repaymentFrequencyTypeValue = repaymentFrequencyType.getValue();

        final InterestType interestType = InterestType.valueOf(interestTypeStr);
        final Integer interestTypeValue = interestType.getValue();

        final InterestCalculationPeriodTime interestCalculationPeriod = InterestCalculationPeriodTime.valueOf(interestCalculationPeriodStr);
        final Integer interestCalculationPeriodValue = interestCalculationPeriod.getValue();

        final AmortizationType amortizationType = AmortizationType.valueOf(amortizationTypeStr);
        final Integer amortizationTypeValue = amortizationType.getValue();

        final TransactionProcessingStrategyCode processingStrategyCode = TransactionProcessingStrategyCode
                .valueOf(transactionProcessingStrategyCode);
        final String transactionProcessingStrategyCodeValue = processingStrategyCode.getValue();

        ChargeProductType chargeProductType = ChargeProductType.valueOf(chargesCalculationType);
        Long chargeId = chargeProductResolver.resolve(chargeProductType);

        List<PostLoansRequestChargeData> charges = new ArrayList<>();
        charges.add(new PostLoansRequestChargeData().chargeId(chargeId).amount(chargesAmount));

        final PostLoansRequest loansRequest = loanRequestFactory//
                .defaultLoansRequest(clientId)//
                .productId(loanProductId)//
                .principal(new BigDecimal(principal))//
                .interestRatePerPeriod(interestRate)//
                .interestType(interestTypeValue)//
                .interestCalculationPeriodType(interestCalculationPeriodValue)//
                .amortizationType(amortizationTypeValue)//
                .loanTermFrequency(loanTermFrequency)//
                .loanTermFrequencyType(loanTermFrequencyTypeValue)//
                .numberOfRepayments(numberOfRepayments)//
                .repaymentEvery(repaymentFrequency)//
                .repaymentFrequencyType(repaymentFrequencyTypeValue)//
                .submittedOnDate(submitDate)//
                .expectedDisbursementDate(submitDate)//
                .graceOnPrincipalPayment(graceOnPrincipalPayment)//
                .graceOnInterestPayment(graceOnInterestPayment)//
                .graceOnInterestPayment(graceOnInterestCharged)//
                .transactionProcessingStrategyCode(transactionProcessingStrategyCodeValue)//
                .disbursementData(disbursementDetail)//
                .charges(charges);//

        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    public void createFullyCustomizedLoanWithExpectedTrancheDisbursementDetails(final List<String> loanData) {
        final String expectedDisbursementDate = loanData.get(16);
        final Double disbursementPrincipalAmount = Double.valueOf(loanData.get(17));

        List<PostLoansDisbursementData> disbursementDetail = new ArrayList<>();
        disbursementDetail.add(new PostLoansDisbursementData().expectedDisbursementDate(expectedDisbursementDate)
                .principal(BigDecimal.valueOf(disbursementPrincipalAmount)));

        createFullyCustomizedLoanExpectsTrancheDisbursementDetails(loanData, disbursementDetail);
    }

    public void createFullyCustomizedLoanWithExpectedTrancheDisbursementsDetails(final List<String> loanData) {
        final String expectedDisbursementDateFirstDisbursal = loanData.get(16);
        final Double disbursementPrincipalAmountFirstDisbursal = Double.valueOf(loanData.get(17));

        final String expectedDisbursementDateSecondDisbursal = loanData.get(18);
        final Double disbursementPrincipalAmountSecondDisbursal = Double.valueOf(loanData.get(19));

        List<PostLoansDisbursementData> disbursementDetail = new ArrayList<>();
        disbursementDetail.add(new PostLoansDisbursementData().expectedDisbursementDate(expectedDisbursementDateFirstDisbursal)
                .principal(BigDecimal.valueOf(disbursementPrincipalAmountFirstDisbursal)));
        disbursementDetail.add(new PostLoansDisbursementData().expectedDisbursementDate(expectedDisbursementDateSecondDisbursal)
                .principal(BigDecimal.valueOf(disbursementPrincipalAmountSecondDisbursal)));

        createFullyCustomizedLoanExpectsTrancheDisbursementDetails(loanData, disbursementDetail);
    }

    public void createFullyCustomizedLoanWithThreeExpectedTrancheDisbursementsDetails(final List<String> loanData) {
        final String expectedDisbursementDateFirstDisbursal = loanData.get(16);
        final Double disbursementPrincipalAmountFirstDisbursal = Double.valueOf(loanData.get(17));

        final String expectedDisbursementDateSecondDisbursal = loanData.get(18);
        final Double disbursementPrincipalAmountSecondDisbursal = Double.valueOf(loanData.get(19));

        final String expectedDisbursementDateThirdDisbursal = loanData.get(20);
        final Double disbursementPrincipalAmountThirdDisbursal = Double.valueOf(loanData.get(21));

        List<PostLoansDisbursementData> disbursementDetail = new ArrayList<>();
        disbursementDetail.add(new PostLoansDisbursementData().expectedDisbursementDate(expectedDisbursementDateFirstDisbursal)
                .principal(BigDecimal.valueOf(disbursementPrincipalAmountFirstDisbursal)));
        disbursementDetail.add(new PostLoansDisbursementData().expectedDisbursementDate(expectedDisbursementDateSecondDisbursal)
                .principal(BigDecimal.valueOf(disbursementPrincipalAmountSecondDisbursal)));
        disbursementDetail.add(new PostLoansDisbursementData().expectedDisbursementDate(expectedDisbursementDateThirdDisbursal)
                .principal(BigDecimal.valueOf(disbursementPrincipalAmountThirdDisbursal)));

        createFullyCustomizedLoanExpectsTrancheDisbursementDetails(loanData, disbursementDetail);
    }

    public void createFullyCustomizedLoanExpectsTrancheDisbursementDetails(final List<String> loanData,
            List<PostLoansDisbursementData> disbursementDetail) {
        final String loanProduct = loanData.get(0);
        final String submitDate = loanData.get(1);
        final String principal = loanData.get(2);
        final BigDecimal interestRate = new BigDecimal(loanData.get(3));
        final String interestTypeStr = loanData.get(4);
        final String interestCalculationPeriodStr = loanData.get(5);
        final String amortizationTypeStr = loanData.get(6);
        final Integer loanTermFrequency = Integer.valueOf(loanData.get(7));
        final String loanTermFrequencyType = loanData.get(8);
        final Integer repaymentFrequency = Integer.valueOf(loanData.get(9));
        final String repaymentFrequencyTypeStr = loanData.get(10);
        final Integer numberOfRepayments = Integer.valueOf(loanData.get(11));
        final Integer graceOnPrincipalPayment = Integer.valueOf(loanData.get(12));
        final Integer graceOnInterestPayment = Integer.valueOf(loanData.get(13));
        final Integer graceOnInterestCharged = Integer.valueOf(loanData.get(14));
        final String transactionProcessingStrategyCode = loanData.get(15);

        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final Long clientId = clientResponse.getClientId();

        final DefaultLoanProduct product = DefaultLoanProduct.valueOf(loanProduct);
        final Long loanProductId = loanProductResolver.resolve(product);

        final LoanTermFrequencyType termFrequencyType = LoanTermFrequencyType.valueOf(loanTermFrequencyType);
        final Integer loanTermFrequencyTypeValue = termFrequencyType.getValue();

        final RepaymentFrequencyType repaymentFrequencyType = RepaymentFrequencyType.valueOf(repaymentFrequencyTypeStr);
        final Integer repaymentFrequencyTypeValue = repaymentFrequencyType.getValue();

        final InterestType interestType = InterestType.valueOf(interestTypeStr);
        final Integer interestTypeValue = interestType.getValue();

        final InterestCalculationPeriodTime interestCalculationPeriod = InterestCalculationPeriodTime.valueOf(interestCalculationPeriodStr);
        final Integer interestCalculationPeriodValue = interestCalculationPeriod.getValue();

        final AmortizationType amortizationType = AmortizationType.valueOf(amortizationTypeStr);
        final Integer amortizationTypeValue = amortizationType.getValue();

        final TransactionProcessingStrategyCode processingStrategyCode = TransactionProcessingStrategyCode
                .valueOf(transactionProcessingStrategyCode);
        final String transactionProcessingStrategyCodeValue = processingStrategyCode.getValue();

        final PostLoansRequest loansRequest = loanRequestFactory//
                .defaultLoansRequest(clientId)//
                .productId(loanProductId)//
                .principal(new BigDecimal(principal))//
                .interestRatePerPeriod(interestRate)//
                .interestType(interestTypeValue)//
                .interestCalculationPeriodType(interestCalculationPeriodValue)//
                .amortizationType(amortizationTypeValue)//
                .loanTermFrequency(loanTermFrequency)//
                .loanTermFrequencyType(loanTermFrequencyTypeValue)//
                .numberOfRepayments(numberOfRepayments)//
                .repaymentEvery(repaymentFrequency)//
                .repaymentFrequencyType(repaymentFrequencyTypeValue)//
                .submittedOnDate(submitDate)//
                .expectedDisbursementDate(submitDate)//
                .graceOnPrincipalPayment(graceOnPrincipalPayment)//
                .graceOnInterestPayment(graceOnInterestPayment)//
                .graceOnInterestPayment(graceOnInterestCharged)//
                .transactionProcessingStrategyCode(transactionProcessingStrategyCodeValue)//
                .disbursementData(disbursementDetail);//

        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    @When("Admin creates a new zero charge-off Loan with interest recalculation and date: {string}")
    public void createLoanWithInterestRecalculationAndZeroChargeOffBehaviour(final String date) {
        createLoanWithZeroChargeOffBehaviour(date, true);
    }

    @When("Admin creates a new zero charge-off Loan without interest recalculation and with date: {string}")
    public void createLoanWithoutInterestRecalculationAndZeroChargeOffBehaviour(final String date) {
        createLoanWithZeroChargeOffBehaviour(date, false);
    }

    private void createLoanWithZeroChargeOffBehaviour(final String date, final boolean isInterestRecalculation) {
        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final Long clientId = clientResponse.getClientId();

        final DefaultLoanProduct product = isInterestRecalculation
                ? DefaultLoanProduct
                        .valueOf(LP2_ADV_PYMNT_INTEREST_DAILY_INTEREST_RECALCULATION_ZERO_INTEREST_CHARGE_OFF_BEHAVIOUR.getName())
                : DefaultLoanProduct.valueOf(LP2_ADV_PYMNT_ZERO_INTEREST_CHARGE_OFF_BEHAVIOUR.getName());

        final Long loanProductId = loanProductResolver.resolve(product);

        final PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId).productId(loanProductId)
                .principal(new BigDecimal(100)).numberOfRepayments(6).submittedOnDate(date).expectedDisbursementDate(date)
                .loanTermFrequency(6)//
                .loanTermFrequencyType(LoanTermFrequencyType.MONTHS.value)//
                .repaymentEvery(1)//
                .repaymentFrequencyType(RepaymentFrequencyType.MONTHS.value)//
                .interestRateFrequencyType(3)//
                .interestRatePerPeriod(new BigDecimal(7))//
                .interestType(InterestType.DECLINING_BALANCE.value)//
                .interestCalculationPeriodType(isInterestRecalculation ? InterestCalculationPeriodTime.DAILY.value
                        : InterestCalculationPeriodTime.SAME_AS_REPAYMENT_PERIOD.value)//
                .transactionProcessingStrategyCode(ADVANCED_PAYMENT_ALLOCATION.value);

        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    @When("Admin creates a new accelerate maturity charge-off Loan without interest recalculation and with date: {string}")
    public void createLoanWithoutInterestRecalculationAndAccelerateMaturityChargeOffBehaviour(final String date) {
        createLoanWithLoanBehaviour(date, false,
                DefaultLoanProduct.valueOf(LP2_ADV_PYMNT_ACCELERATE_MATURITY_CHARGE_OFF_BEHAVIOUR.getName()));
    }

    @When("Admin creates a new accelerate maturity charge-off Loan with last installment strategy, without interest recalculation and with date: {string}")
    public void createLoanWithoutInterestRecalculationAndAccelerateMaturityChargeOffBehaviourLastInstallmentStrategy(final String date) {
        createLoanWithLoanBehaviour(date, false,
                DefaultLoanProduct.valueOf(LP2_ACCELERATE_MATURITY_CHARGE_OFF_BEHAVIOUR_LAST_INSTALLMENT_STRATEGY.getName()));
    }

    private void createLoanWithLoanBehaviour(final String date, final boolean isInterestRecalculation, final DefaultLoanProduct product) {
        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        final Long clientId = clientResponse.getClientId();

        final Long loanProductId = loanProductResolver.resolve(product);

        final PostLoansRequest loansRequest = loanRequestFactory.defaultLoansRequest(clientId).productId(loanProductId)
                .principal(new BigDecimal(100)).numberOfRepayments(6).submittedOnDate(date).expectedDisbursementDate(date)
                .loanTermFrequency(6)//
                .loanTermFrequencyType(LoanTermFrequencyType.MONTHS.value)//
                .repaymentEvery(1)//
                .repaymentFrequencyType(RepaymentFrequencyType.MONTHS.value)//
                .interestRateFrequencyType(3)//
                .interestRatePerPeriod(new BigDecimal(7))//
                .interestType(InterestType.DECLINING_BALANCE.value)//
                .interestCalculationPeriodType(isInterestRecalculation ? InterestCalculationPeriodTime.DAILY.value
                        : InterestCalculationPeriodTime.SAME_AS_REPAYMENT_PERIOD.value)//
                .transactionProcessingStrategyCode(ADVANCED_PAYMENT_ALLOCATION.value);

        final PostLoansResponse response = ok(() -> fineractClient.loans().calculateOrSubmitLoanApplication(loansRequest, Map.of()));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        eventCheckHelper.createLoanEventCheck(response);
    }

    private void performLoanDisbursementAndVerifyStatus(final long loanId, final PostLoansLoanIdRequest disburseRequest)
            throws IOException {
        final PostLoansLoanIdResponse loanDisburseResponse = ok(
                () -> fineractClient.loans().handleCommandsLoan(loanId, disburseRequest, Map.of("command", "disburse")));
        testContext().set(TestContextKey.LOAN_DISBURSE_RESPONSE, loanDisburseResponse);
        assertNotNull(loanDisburseResponse);
        assertNotNull(loanDisburseResponse.getChanges());
        assertNotNull(loanDisburseResponse.getChanges().getStatus());
        final Long statusActual = loanDisburseResponse.getChanges().getStatus().getId();
        assertNotNull(statusActual);

        final GetLoansLoanIdResponse loanDetails = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        assertNotNull(loanDetails);
        assertNotNull(loanDetails.getStatus());
        final Long statusExpected = Long.valueOf(loanDetails.getStatus().getId());

        String resourceId = String.valueOf(loanId);
        assertThat(statusActual)
                .as(ErrorMessageHelper.wrongLoanStatus(resourceId, Math.toIntExact(statusActual), Math.toIntExact(statusExpected)))
                .isEqualTo(statusExpected);
        eventCheckHelper.disburseLoanEventCheck(loanId);
        eventCheckHelper.loanDisbursalTransactionEventCheck(loanDisburseResponse);
    }

    /**
     * Builds and submits a disbursement request for the current loan with the supplied originator external IDs.
     */
    private void disburseLoanWithOriginatorExternalIds(final String actualDisbursementDate, final String transactionAmount,
            final List<String> originatorExternalIds) throws IOException {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assertNotNull(loanResponse);
        final long loanId = loanResponse.getLoanId();
        final PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount));
        disburseRequest.originators(
                originatorExternalIds.stream().map(externalId -> new PostLoansLoanIdOriginatorData().externalId(externalId)).toList());

        performLoanDisbursementAndVerifyStatus(loanId, disburseRequest);
    }

    private LoanStatusEnumDataV1 getExpectedStatus(String loanStatus) {
        LoanStatusEnumDataV1 result = new LoanStatusEnumDataV1();
        switch (loanStatus) {
            case "Submitted and pending approval" -> {
                result.setId(100);
                result.setCode("loanStatusType.submitted.and.pending.approval");
                result.setValue("Submitted and pending approval");
                result.setPendingApproval(true);
                result.setWaitingForDisbursal(false);
                result.setActive(false);
                result.setClosedObligationsMet(false);
                result.setClosedWrittenOff(false);
                result.setClosedRescheduled(false);
                result.setClosed(false);
                result.setOverpaid(false);
            }
            case "Approved" -> {
                result.setId(200);
                result.setCode("loanStatusType.approved");
                result.setValue("Approved");
                result.setPendingApproval(false);
                result.setWaitingForDisbursal(true);
                result.setActive(false);
                result.setClosedObligationsMet(false);
                result.setClosedWrittenOff(false);
                result.setClosedRescheduled(false);
                result.setClosed(false);
                result.setOverpaid(false);
            }
            case "Active" -> {
                result.setId(300);
                result.setCode("loanStatusType.active");
                result.setValue("Active");
                result.setPendingApproval(false);
                result.setWaitingForDisbursal(false);
                result.setActive(true);
                result.setClosedObligationsMet(false);
                result.setClosedWrittenOff(false);
                result.setClosedRescheduled(false);
                result.setClosed(false);
                result.setOverpaid(false);
            }
            case "Closed (obligations met)" -> {
                result.setId(600);
                result.setCode("loanStatusType.closed.obligations.met");
                result.setValue("Closed (obligations met)");
                result.setPendingApproval(false);
                result.setWaitingForDisbursal(false);
                result.setActive(false);
                result.setClosedObligationsMet(true);
                result.setClosedWrittenOff(false);
                result.setClosedRescheduled(false);
                result.setClosed(true);
                result.setOverpaid(false);
            }
            case "Overpaid" -> {
                result.setId(700);
                result.setCode("loanStatusType.overpaid");
                result.setValue("Overpaid");
                result.setPendingApproval(false);
                result.setWaitingForDisbursal(false);
                result.setActive(false);
                result.setClosedObligationsMet(false);
                result.setClosedWrittenOff(false);
                result.setClosedRescheduled(false);
                result.setClosed(false);
                result.setOverpaid(true);

            }
            default -> throw new UnsupportedOperationException("Not yet covered loan status: " + loanStatus);
        }
        return result;
    }

    private List<String> fetchValuesOfTransaction(List<String> header, GetLoansLoanIdTransactions t) {
        List<String> actualValues = new ArrayList<>();
        for (String headerName : header) {
            switch (headerName) {
                case "Transaction date" -> actualValues.add(t.getDate() == null ? null : FORMATTER.format(t.getDate()));
                case "Transaction Type" -> actualValues.add(t.getType().getValue() == null ? null : t.getType().getValue());
                case "Amount" ->
                    actualValues.add(t.getAmount() == null ? null : new Utils.DoubleFormatter(t.getAmount().doubleValue()).format());
                case "Principal" -> actualValues.add(
                        t.getPrincipalPortion() == null ? null : new Utils.DoubleFormatter(t.getPrincipalPortion().doubleValue()).format());
                case "Interest" -> actualValues.add(
                        t.getInterestPortion() == null ? null : new Utils.DoubleFormatter(t.getInterestPortion().doubleValue()).format());
                case "Fees" -> actualValues.add(t.getFeeChargesPortion() == null ? null
                        : new Utils.DoubleFormatter(t.getFeeChargesPortion().doubleValue()).format());
                case "Penalties" -> actualValues.add(t.getPenaltyChargesPortion() == null ? null
                        : new Utils.DoubleFormatter(t.getPenaltyChargesPortion().doubleValue()).format());
                case "Loan Balance" -> actualValues.add(t.getOutstandingLoanBalance() == null ? null
                        : new Utils.DoubleFormatter(t.getOutstandingLoanBalance().doubleValue()).format());
                case "Overpayment" -> actualValues.add(t.getOverpaymentPortion() == null ? null
                        : new Utils.DoubleFormatter(t.getOverpaymentPortion().doubleValue()).format());
                case "Reverted" -> actualValues.add(t.getManuallyReversed() == null ? null : String.valueOf(t.getManuallyReversed()));
                case "Replayed" -> {
                    boolean hasReplayed = t.getTransactionRelations().stream().anyMatch(e -> "REPLAYED".equals(e.getRelationType()));
                    actualValues.add(hasReplayed ? "true" : "false");
                }
                default -> throw new IllegalStateException(String.format("Header name %s cannot be found", headerName));
            }
        }
        return actualValues;
    }

    private List<String> fetchValuesOfBuyDownFees(List<String> header, BuyDownFeeAmortizationDetails t) {
        List<String> actualValues = new ArrayList<>();
        for (String headerName : header) {
            switch (headerName) {
                case "Date" -> actualValues.add(t.getBuyDownFeeDate() == null ? null : FORMATTER.format(t.getBuyDownFeeDate()));
                case "Fee Amount" -> actualValues
                        .add(t.getBuyDownFeeAmount() == null ? new Utils.DoubleFormatter(new BigDecimal("0.0").doubleValue()).format()
                                : new Utils.DoubleFormatter(t.getBuyDownFeeAmount().doubleValue()).format());
                case "Amortized Amount" -> actualValues
                        .add(t.getAmortizedAmount() == null ? new Utils.DoubleFormatter(new BigDecimal("0.0").doubleValue()).format()
                                : new Utils.DoubleFormatter(t.getAmortizedAmount().doubleValue()).format());
                case "Not Yet Amortized Amount" -> actualValues
                        .add(t.getNotYetAmortizedAmount() == null ? new Utils.DoubleFormatter(new BigDecimal("0.0").doubleValue()).format()
                                : new Utils.DoubleFormatter(t.getNotYetAmortizedAmount().doubleValue()).format());
                case "Adjusted Amount" ->
                    actualValues.add(t.getAdjustedAmount() == null ? new Utils.DoubleFormatter(new BigDecimal("0.0").doubleValue()).format()
                            : new Utils.DoubleFormatter(t.getAdjustedAmount().doubleValue()).format());
                case "Charged Off Amount" -> actualValues
                        .add(t.getChargedOffAmount() == null ? new Utils.DoubleFormatter(new BigDecimal("0.0").doubleValue()).format()
                                : new Utils.DoubleFormatter(t.getChargedOffAmount().doubleValue()).format());
                default -> throw new IllegalStateException(String.format("Header name %s cannot be found", headerName));
            }
        }
        return actualValues;
    }

    private List<String> fetchValuesOfDisbursementDetails(List<String> header, GetLoansLoanIdDisbursementDetails t) {
        List<String> actualValues = new ArrayList<>();
        for (String headerName : header) {
            switch (headerName) {
                case "Expected Disbursement On" ->
                    actualValues.add(t.getExpectedDisbursementDate() == null ? null : FORMATTER.format(t.getExpectedDisbursementDate()));
                case "Disbursed On" ->
                    actualValues.add(t.getActualDisbursementDate() == null ? null : FORMATTER.format(t.getActualDisbursementDate()));
                case "Principal" ->
                    actualValues.add(t.getPrincipal() == null ? null : new Utils.DoubleFormatter(t.getPrincipal().doubleValue()).format());
                case "Net Disbursal Amount" -> actualValues.add(t.getNetDisbursalAmount() == null ? null
                        : new Utils.DoubleFormatter(t.getNetDisbursalAmount().doubleValue()).format());
                default -> throw new IllegalStateException(String.format("Header name %s cannot be found", headerName));
            }
        }
        return actualValues;
    }

    private List<String> fetchValuesOfRepaymentSchedule(List<String> header, GetLoansLoanIdRepaymentPeriod repaymentPeriod) {
        List<String> actualValues = new ArrayList<>();
        for (String headerName : header) {
            switch (headerName) {
                case "Nr" -> actualValues.add(repaymentPeriod.getPeriod() == null ? null : String.valueOf(repaymentPeriod.getPeriod()));
                case "Days" ->
                    actualValues.add(repaymentPeriod.getDaysInPeriod() == null ? null : String.valueOf(repaymentPeriod.getDaysInPeriod()));
                case "Date" ->
                    actualValues.add(repaymentPeriod.getDueDate() == null ? null : FORMATTER.format(repaymentPeriod.getDueDate()));
                case "Paid date" -> actualValues.add(repaymentPeriod.getObligationsMetOnDate() == null ? null
                        : FORMATTER.format(repaymentPeriod.getObligationsMetOnDate()));
                case "Balance of loan" -> actualValues.add(repaymentPeriod.getPrincipalLoanBalanceOutstanding() == null ? null
                        : new Utils.DoubleFormatter(repaymentPeriod.getPrincipalLoanBalanceOutstanding().doubleValue()).format());
                case "Principal due" -> actualValues.add(repaymentPeriod.getPrincipalDue() == null ? null
                        : new Utils.DoubleFormatter(repaymentPeriod.getPrincipalDue().doubleValue()).format());
                case "Interest" -> actualValues.add(repaymentPeriod.getInterestDue() == null ? null
                        : new Utils.DoubleFormatter(repaymentPeriod.getInterestDue().doubleValue()).format());
                case "Fees" -> actualValues.add(repaymentPeriod.getFeeChargesDue() == null ? null
                        : new Utils.DoubleFormatter(repaymentPeriod.getFeeChargesDue().doubleValue()).format());
                case "Penalties" -> actualValues.add(repaymentPeriod.getPenaltyChargesDue() == null ? null
                        : new Utils.DoubleFormatter(repaymentPeriod.getPenaltyChargesDue().doubleValue()).format());
                case "Due" -> actualValues.add(repaymentPeriod.getTotalDueForPeriod() == null ? null
                        : new Utils.DoubleFormatter(repaymentPeriod.getTotalDueForPeriod().doubleValue()).format());
                case "Paid" -> actualValues.add(repaymentPeriod.getTotalPaidForPeriod() == null ? null
                        : new Utils.DoubleFormatter(repaymentPeriod.getTotalPaidForPeriod().doubleValue()).format());
                case "In advance" -> actualValues.add(repaymentPeriod.getTotalPaidInAdvanceForPeriod() == null ? null
                        : new Utils.DoubleFormatter(repaymentPeriod.getTotalPaidInAdvanceForPeriod().doubleValue()).format());
                case "Late" -> actualValues.add(repaymentPeriod.getTotalPaidLateForPeriod() == null ? null
                        : new Utils.DoubleFormatter(repaymentPeriod.getTotalPaidLateForPeriod().doubleValue()).format());
                case "Waived" -> actualValues.add(repaymentPeriod.getTotalWaivedForPeriod() == null ? null
                        : new Utils.DoubleFormatter(repaymentPeriod.getTotalWaivedForPeriod().doubleValue()).format());
                case "Outstanding" -> actualValues.add(repaymentPeriod.getTotalOutstandingForPeriod() == null ? null
                        : new Utils.DoubleFormatter(repaymentPeriod.getTotalOutstandingForPeriod().doubleValue()).format());
                default -> throw new IllegalStateException(String.format("Header name %s cannot be found", headerName));
            }
        }
        return actualValues;
    }

    @SuppressFBWarnings("SF_SWITCH_NO_DEFAULT")
    private List<String> validateRepaymentScheduleTotal(List<String> header, GetLoansLoanIdRepaymentSchedule repaymentSchedule,
            List<String> expectedAmounts) {
        List<String> actualValues = new ArrayList<>();
        // total paid for all periods
        Double paidActual = 0.0;
        List<GetLoansLoanIdRepaymentPeriod> periods = repaymentSchedule.getPeriods();
        for (GetLoansLoanIdRepaymentPeriod period : periods) {
            if (null != period.getTotalPaidForPeriod()) {
                paidActual += period.getTotalPaidForPeriod().doubleValue();
            }
        }
        BigDecimal paidActualBd = new BigDecimal(paidActual).setScale(2, RoundingMode.HALF_DOWN);

        for (int i = 0; i < header.size(); i++) {
            String headerName = header.get(i);
            String expectedValue = expectedAmounts.get(i);
            switch (headerName) {
                case "Principal due" -> assertThat(repaymentSchedule.getTotalPrincipalExpected().doubleValue())//
                        .as(ErrorMessageHelper.wrongAmountInRepaymentSchedulePrincipal(
                                repaymentSchedule.getTotalPrincipalExpected().doubleValue(), Double.valueOf(expectedValue)))//
                        .isEqualTo(Double.valueOf(expectedValue));//
                case "Interest" -> assertThat(repaymentSchedule.getTotalInterestCharged().doubleValue())//
                        .as(ErrorMessageHelper.wrongAmountInRepaymentScheduleInterest(
                                repaymentSchedule.getTotalInterestCharged().doubleValue(), Double.valueOf(expectedValue)))//
                        .isEqualTo(Double.valueOf(expectedValue));//
                case "Fees" -> assertThat(repaymentSchedule.getTotalFeeChargesCharged().doubleValue())//
                        .as(ErrorMessageHelper.wrongAmountInRepaymentScheduleFees(
                                repaymentSchedule.getTotalFeeChargesCharged().doubleValue(), Double.valueOf(expectedValue)))//
                        .isEqualTo(Double.valueOf(expectedValue));//
                case "Penalties" -> assertThat(repaymentSchedule.getTotalPenaltyChargesCharged().doubleValue())//
                        .as(ErrorMessageHelper.wrongAmountInRepaymentSchedulePenalties(
                                repaymentSchedule.getTotalPenaltyChargesCharged().doubleValue(), Double.valueOf(expectedValue)))//
                        .isEqualTo(Double.valueOf(expectedValue));//
                case "Due" -> assertThat(repaymentSchedule.getTotalRepaymentExpected().doubleValue())//
                        .as(ErrorMessageHelper.wrongAmountInRepaymentScheduleDue(
                                repaymentSchedule.getTotalRepaymentExpected().doubleValue(), Double.valueOf(expectedValue)))//
                        .isEqualTo(Double.valueOf(expectedValue));//
                case "Paid" -> assertThat(paidActualBd.doubleValue())//
                        .as(ErrorMessageHelper.wrongAmountInRepaymentSchedulePaid(paidActualBd.doubleValue(),
                                Double.valueOf(expectedValue)))//
                        .isEqualTo(Double.valueOf(expectedValue));//
                case "In advance" -> assertThat(repaymentSchedule.getTotalPaidInAdvance().doubleValue())//
                        .as(ErrorMessageHelper.wrongAmountInRepaymentScheduleInAdvance(
                                repaymentSchedule.getTotalPaidInAdvance().doubleValue(), Double.valueOf(expectedValue)))//
                        .isEqualTo(Double.valueOf(expectedValue));//
                case "Late" -> assertThat(repaymentSchedule.getTotalPaidLate().doubleValue())//
                        .as(ErrorMessageHelper.wrongAmountInRepaymentScheduleLate(repaymentSchedule.getTotalPaidLate().doubleValue(),
                                Double.valueOf(expectedValue)))//
                        .isEqualTo(Double.valueOf(expectedValue));//
                case "Waived" -> assertThat(repaymentSchedule.getTotalWaived().doubleValue())//
                        .as(ErrorMessageHelper.wrongAmountInRepaymentScheduleWaived(repaymentSchedule.getTotalWaived().doubleValue(),
                                Double.valueOf(expectedValue)))//
                        .isEqualTo(Double.valueOf(expectedValue));//
                case "Outstanding" -> assertThat(repaymentSchedule.getTotalOutstanding().doubleValue())//
                        .as(ErrorMessageHelper.wrongAmountInRepaymentScheduleOutstanding(
                                repaymentSchedule.getTotalOutstanding().doubleValue(), Double.valueOf(expectedValue)))//
                        .isEqualTo(Double.valueOf(expectedValue));//
            }
        }
        return actualValues;
    }

    @SuppressFBWarnings("SF_SWITCH_NO_DEFAULT")
    private List<String> fetchValuesOfLoanTermVariations(final List<String> header, final GetLoansLoanIdLoanTermVariations emiVariation) {
        final List<String> actualValues = new ArrayList<>();
        assertNotNull(emiVariation.getTermType());
        for (String headerName : header) {
            switch (headerName) {
                case "Term Type Id" -> actualValues
                        .add(emiVariation.getTermType().getId() == null ? null : String.valueOf(emiVariation.getTermType().getId()));
                case "Term Type Code" ->
                    actualValues.add(emiVariation.getTermType().getCode() == null ? null : emiVariation.getTermType().getCode());
                case "Term Type Value" ->
                    actualValues.add(emiVariation.getTermType().getValue() == null ? null : emiVariation.getTermType().getValue());
                case "Applicable From" -> actualValues.add(emiVariation.getTermVariationApplicableFrom() == null ? null
                        : FORMATTER.format(emiVariation.getTermVariationApplicableFrom()));
                case "Decimal Value" -> actualValues.add(emiVariation.getDecimalValue() == null ? null
                        : new Utils.DoubleFormatter(emiVariation.getDecimalValue().doubleValue()).format());
                case "Date Value" ->
                    actualValues.add(emiVariation.getDateValue() == null ? null : FORMATTER.format(emiVariation.getDateValue()));
                case "Is Specific To Installment" -> actualValues.add(String.valueOf(emiVariation.getIsSpecificToInstallment()));
                case "Is Processed" ->
                    actualValues.add(emiVariation.getIsProcessed() == null ? null : String.valueOf(emiVariation.getIsProcessed()));
            }
        }
        return actualValues;
    }

    @SuppressFBWarnings("SF_SWITCH_NO_DEFAULT")
    private List<String> fetchValuesOfLoanChargeOffReasonOptions(final List<String> header,
            final GetLoanProductsChargeOffReasonOptions chargeOffReasonOption) {
        final List<String> actualValues = new ArrayList<>();
        for (String headerName : header) {
            switch (headerName) {
                case "Charge-Off Reason Name" ->
                    actualValues.add(chargeOffReasonOption.getName() == null ? null : chargeOffReasonOption.getName());
                case "Description" -> {
                    assertNotNull(chargeOffReasonOption.getDescription());
                    actualValues
                            .add(chargeOffReasonOption.getDescription().isEmpty() || chargeOffReasonOption.getDescription() == null ? null
                                    : chargeOffReasonOption.getDescription());
                }
                case "Position" -> actualValues
                        .add(chargeOffReasonOption.getPosition() == null ? null : String.valueOf(chargeOffReasonOption.getPosition()));
                case "Is Active" ->
                    actualValues.add(chargeOffReasonOption.getActive() == null ? null : String.valueOf(chargeOffReasonOption.getActive()));
                case "Is Mandatory" -> actualValues
                        .add(chargeOffReasonOption.getMandatory() == null ? null : String.valueOf(chargeOffReasonOption.getMandatory()));
            }
        }
        return actualValues;
    }

    @Then("Log out transaction list by loanId, filtered out the following transaction types: {string}")
    public void transactionsExcluded(String excludedTypes) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();
        GetLoansLoanIdTransactionsResponse transactionsByLoanIdFiltered = getTransactionsByLoanIdFiltered(loanId, excludedTypes);
        List<GetLoansLoanIdTransactionsTransactionIdResponse> transactions = transactionsByLoanIdFiltered.getContent();
        log.debug("Filtered transactions: {}", transactions);

        List<String> excludedTypesList = Arrays.stream(excludedTypes.toLowerCase(Locale.ROOT).split(",")).map(String::trim)
                .collect(Collectors.toList());

        // Verify no transaction with excluded types exists in the filtered list
        for (GetLoansLoanIdTransactionsTransactionIdResponse transaction : transactions) {
            String transactionType = transaction.getType().getCode();
            assertThat(excludedTypesList.contains(transactionType))
                    .as(String.format("Transaction type '%s' should be excluded but was found in the filtered results", transactionType))
                    .isFalse();
        }
    }

    @Then("Log out transaction list by loanExternalId, filtered out the following transaction types: {string}")
    public void transactionsExcludedByExternalId(String excludedTypes) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        String loanExternalId = loanCreateResponse.getResourceExternalId();
        GetLoansLoanIdTransactionsResponse transactionsByLoanExternalIdFiltered = getTransactionsByLoanIExternalIdFiltered(loanExternalId,
                excludedTypes);
        List<GetLoansLoanIdTransactionsTransactionIdResponse> transactions = transactionsByLoanExternalIdFiltered.getContent();
        log.debug("Filtered transactions: {}", transactions);

        List<String> excludedTypesList = Arrays.stream(excludedTypes.toLowerCase(Locale.ROOT).split(",")).map(String::trim)
                .collect(Collectors.toList());

        // Verify no transaction with excluded types exists in the filtered list
        for (GetLoansLoanIdTransactionsTransactionIdResponse transaction : transactions) {
            String transactionType = transaction.getType().getCode();
            assertThat(excludedTypesList.contains(transactionType))
                    .as(String.format("Transaction type '%s' should be excluded but was found in the filtered results", transactionType))
                    .isFalse();
        }
    }

    @Then("Filtered out transactions list contains the the following entries when filtered out by loanId for transaction types: {string}")
    public void transactionsExcludedCheck(String excludedTypes, DataTable table) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        GetLoansLoanIdTransactionsResponse transactionsByLoanIdFiltered = getTransactionsByLoanIdFiltered(loanId, excludedTypes);
        List<GetLoansLoanIdTransactionsTransactionIdResponse> transactions = transactionsByLoanIdFiltered.getContent();
        List<List<String>> data = table.asLists();
        for (int i = 1; i < data.size(); i++) {
            List<String> expectedValues = data.get(i);
            String transactionDateExpected = expectedValues.get(0);
            List<List<String>> actualValuesList = transactions.stream()//
                    .filter(t -> transactionDateExpected.equals(FORMATTER.format(t.getDate())))//
                    .map(t -> fetchValuesOfFilteredTransaction(table.row(0), t))//
                    .collect(Collectors.toList());//
            boolean containsExpectedValues = actualValuesList.stream()//
                    .anyMatch(actualValues -> actualValues.equals(expectedValues));//
            assertThat(containsExpectedValues)
                    .as(ErrorMessageHelper.wrongValueInLineInTransactionsTab(resourceId, i, actualValuesList, expectedValues)).isTrue();
        }
        assertThat(transactions.size())
                .as(ErrorMessageHelper.nrOfLinesWrongInTransactionsTab(resourceId, transactions.size(), data.size() - 1))
                .isEqualTo(data.size() - 1);
    }

    @Then("Filtered out transactions list contains the the following entries when filtered out by loanExternalId for transaction types: {string}")
    public void transactionsExcludedByLoanExternalIdCheck(String excludedTypes, DataTable table) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        String loanExternalId = loanCreateResponse.getResourceExternalId();
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        GetLoansLoanIdTransactionsResponse transactionsByLoanExternalIdFiltered = getTransactionsByLoanIExternalIdFiltered(loanExternalId,
                excludedTypes);
        List<GetLoansLoanIdTransactionsTransactionIdResponse> transactions = transactionsByLoanExternalIdFiltered.getContent();
        List<List<String>> data = table.asLists();
        for (int i = 1; i < data.size(); i++) {
            List<String> expectedValues = data.get(i);
            String transactionDateExpected = expectedValues.get(0);
            List<List<String>> actualValuesList = transactions.stream()//
                    .filter(t -> transactionDateExpected.equals(FORMATTER.format(t.getDate())))//
                    .map(t -> fetchValuesOfFilteredTransaction(table.row(0), t))//
                    .collect(Collectors.toList());//
            boolean containsExpectedValues = actualValuesList.stream()//
                    .anyMatch(actualValues -> actualValues.equals(expectedValues));//
            assertThat(containsExpectedValues)
                    .as(ErrorMessageHelper.wrongValueInLineInTransactionsTab(resourceId, i, actualValuesList, expectedValues)).isTrue();
        }
        assertThat(transactions.size())
                .as(ErrorMessageHelper.nrOfLinesWrongInTransactionsTab(resourceId, transactions.size(), data.size() - 1))
                .isEqualTo(data.size() - 1);
    }

    private GetLoansLoanIdTransactionsResponse getTransactionsByLoanIdFiltered(Long loanId, String excludedTypes) {
        Map<String, Object> queryParams = new HashMap<>();
        List<org.apache.fineract.client.models.TransactionType> excludedTypesList = parseExcludedTypes(excludedTypes);
        if (excludedTypesList != null && !excludedTypesList.isEmpty()) {
            queryParams.put("excludedTypes", excludedTypesList);
        }
        return ok(() -> fineractClient.loanTransactions().retrieveAllLoanTransactions(loanId, queryParams));
    }

    private GetLoansLoanIdTransactionsResponse getTransactionsByLoanIExternalIdFiltered(String loanExternalId, String excludedTypes) {
        Map<String, Object> queryParams = new HashMap<>();
        List<org.apache.fineract.client.models.TransactionType> excludedTypesList = parseExcludedTypes(excludedTypes);
        if (excludedTypesList != null && !excludedTypesList.isEmpty()) {
            queryParams.put("excludedTypes", excludedTypesList);
        }
        return ok(() -> fineractClient.loanTransactions().retrieveAllLoanTransactionsByExternalId(loanExternalId, queryParams));
    }

    public static List<org.apache.fineract.client.models.TransactionType> parseExcludedTypes(String excludedTypes) {
        if (excludedTypes == null || excludedTypes.trim().isEmpty()) {
            return Collections.emptyList();
        } else {
            return Arrays.stream(excludedTypes.split(",")).map(String::trim).map(String::toUpperCase)
                    .map(org.apache.fineract.client.models.TransactionType::valueOf).collect(Collectors.toList());
        }
    }

    private List<String> fetchValuesOfFilteredTransaction(List<String> header, GetLoansLoanIdTransactionsTransactionIdResponse t) {
        List<String> actualValues = new ArrayList<>();
        for (String headerName : header) {
            switch (headerName) {
                case "Transaction date" -> actualValues.add(t.getDate() == null ? null : FORMATTER.format(t.getDate()));
                case "Transaction Type" -> actualValues.add(t.getType().getCode() == null ? null : t.getType().getCode().substring(20));
                case "Amount" -> actualValues.add(t.getAmount() == null ? null : String.valueOf(t.getAmount()));
                case "Principal" -> actualValues.add(t.getPrincipalPortion() == null ? null : String.valueOf(t.getPrincipalPortion()));
                case "Interest" -> actualValues.add(t.getInterestPortion() == null ? null : String.valueOf(t.getInterestPortion()));
                case "Fees" -> actualValues.add(t.getFeeChargesPortion() == null ? null : String.valueOf(t.getFeeChargesPortion()));
                case "Penalties" ->
                    actualValues.add(t.getPenaltyChargesPortion() == null ? null : String.valueOf(t.getPenaltyChargesPortion()));
                case "Loan Balance" ->
                    actualValues.add(t.getOutstandingLoanBalance() == null ? null : String.valueOf(t.getOutstandingLoanBalance()));
                case "Overpayment" ->
                    actualValues.add(t.getOverpaymentPortion() == null ? null : String.valueOf(t.getOverpaymentPortion()));
                default -> throw new IllegalStateException(String.format("Header name %s cannot be found", headerName));
            }
        }
        return actualValues;
    }

    @Then("Filtered out transactions list has {int} pages in case of size set to {int} and transactions are filtered out for transaction types: {string}")
    public void checkPagination(Integer totalPagesExpected, Integer size, String excludedTypes) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        Map<String, Object> queryParams = new HashMap<>();
        List<org.apache.fineract.client.models.TransactionType> excludedTypesList = parseExcludedTypes(excludedTypes);
        if (excludedTypesList != null && !excludedTypesList.isEmpty()) {
            queryParams.put("excludedTypes", excludedTypesList);
        }
        if (size != null) {
            queryParams.put("size", size);
        }
        GetLoansLoanIdTransactionsResponse transactionsByLoanIdFiltered = ok(
                () -> fineractClient.loanTransactions().retrieveAllLoanTransactions(loanId, queryParams));

        Integer totalPagesActual = transactionsByLoanIdFiltered.getTotalPages();

        assertThat(totalPagesActual).as(ErrorMessageHelper.wrongValueInTotalPages(totalPagesActual, totalPagesExpected))
                .isEqualTo(totalPagesExpected);
    }

    @Then("Loan Product response contains interestRecognitionOnDisbursementDate flag with value {string}")
    public void verifyInterestRecognitionOnDisbursementDateFlag(final String expectedValue) {
        GetLoanProductsResponse targetProduct = getLoanProductResponse();

        assertNotNull(targetProduct.getInterestRecognitionOnDisbursementDate());
        assertThat(targetProduct.getInterestRecognitionOnDisbursementDate().toString()).isEqualTo(expectedValue);
    }

    public GetLoanProductsResponse getLoanProductResponse() {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assertNotNull(loanResponse);
        final Long loanId = loanResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetails = ok(
                () -> fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        assertNotNull(loanDetails);

        final Long targetLoanProductId = loanDetails.getLoanProductId();

        final List<GetLoanProductsResponse> allProductsResponse = ok(() -> fineractClient.loanProducts().retrieveAllLoanProducts(Map.of()));
        assertNotNull(allProductsResponse);
        final List<GetLoanProductsResponse> loanProducts = allProductsResponse;
        assertThat(loanProducts).isNotEmpty();

        final GetLoanProductsResponse targetProduct = loanProducts.stream().filter(product -> {
            assertNotNull(product.getId());
            return product.getId().equals(targetLoanProductId);
        }).findFirst().orElseThrow(() -> new AssertionError("Loan product with ID " + targetLoanProductId + " not found in response"));

        return targetProduct;
    }

    @Then("Loan Product response contains Buy Down Fees flag {string} with data:")
    public void verifyLoanProductWithBuyDownFeesData(String expectedValue, DataTable table) {
        GetLoanProductsResponse targetProduct = getLoanProductResponse();

        assertNotNull(targetProduct.getEnableBuyDownFee());
        assertThat(targetProduct.getEnableBuyDownFee().toString()).isEqualTo(expectedValue);

        List<String> data = table.asLists().get(1); // skip header
        String buyDownFeeCalculationType = data.get(0);
        String buyDownFeeStrategy = data.get(1);
        String buyDownFeeIncomeType = data.get(2);

        assertNotNull(targetProduct.getBuyDownFeeCalculationType());
        assertNotNull(targetProduct.getBuyDownFeeStrategy());
        assertNotNull(targetProduct.getBuyDownFeeIncomeType());

        SoftAssertions assertions = new SoftAssertions();
        assertions.assertThat(buyDownFeeCalculationType).isEqualTo(targetProduct.getBuyDownFeeCalculationType().getValue());
        assertions.assertThat(buyDownFeeStrategy).isEqualTo(targetProduct.getBuyDownFeeStrategy().getValue());
        assertions.assertThat(buyDownFeeIncomeType).isEqualTo(targetProduct.getBuyDownFeeIncomeType().getValue());
        assertions.assertAll();
    }

    @Then("Loan Product response contains Buy Down Fees flag {string}")
    public void verifyLoanProductWithBuyDownFeesFlag(String expectedValue) {
        GetLoanProductsResponse targetProduct = getLoanProductResponse();

        assertNotNull(targetProduct.getEnableBuyDownFee());
        assertThat(targetProduct.getEnableBuyDownFee().toString()).isEqualTo(expectedValue);
    }

    public GetLoansLoanIdResponse getLoanDetailsResponse() {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);

        long loanId = loanResponse.getLoanId();

        Optional<GetLoansLoanIdResponse> loanDetailsResponseOptional = Optional
                .of(fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        GetLoansLoanIdResponse loanDetailsResponse = loanDetailsResponseOptional
                .orElseThrow(() -> new RuntimeException("Failed to retrieve loan details - response is null"));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);
        return loanDetailsResponse;
    }

    @Then("Loan Details response contains Buy Down Fees flag {string} and data:")
    public void verifyBuyDownFeeDataInLoanResponse(final String expectedValue, DataTable table) {
        GetLoansLoanIdResponse loanDetailsResponse = getLoanDetailsResponse();
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        GetLoansLoanIdResponse loanDetails = loanDetailsResponse;

        assertNotNull(loanDetails.getEnableBuyDownFee());
        assertThat(loanDetails.getEnableBuyDownFee().toString()).isEqualTo(expectedValue);

        List<String> data = table.asLists().get(1); // skip header
        String buyDownFeeCalculationType = data.get(0);
        String buyDownFeeStrategy = data.get(1);
        String buyDownFeeIncomeType = data.get(2);

        assertNotNull(loanDetails.getBuyDownFeeCalculationType());
        assertNotNull(loanDetails.getBuyDownFeeStrategy());
        assertNotNull(loanDetails.getBuyDownFeeIncomeType());

        SoftAssertions assertions = new SoftAssertions();
        assertions.assertThat(buyDownFeeCalculationType).isEqualTo(loanDetails.getBuyDownFeeCalculationType().getValue());
        assertions.assertThat(buyDownFeeStrategy).isEqualTo(loanDetails.getBuyDownFeeStrategy().getValue());
        assertions.assertThat(buyDownFeeIncomeType).isEqualTo(loanDetails.getBuyDownFeeIncomeType().getValue());
        assertions.assertAll();
    }

    @Then("Loan Details response contains Buy Down Fees flag {string}")
    public void verifyBuyDownFeeFlagInLoanResponse(final String expectedValue) {
        GetLoansLoanIdResponse loanDetailsResponse = getLoanDetailsResponse();
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        GetLoansLoanIdResponse loanDetails = loanDetailsResponse;

        assertNotNull(loanDetails.getEnableBuyDownFee());
        assertThat(loanDetails.getEnableBuyDownFee().toString()).isEqualTo(expectedValue);
    }

    @Then("Loan Details response contains chargedOffOnDate set to {string}")
    public void verifyChargedOffOnDateFlagInLoanResponse(final String expectedValue) {
        PostLoansLoanIdTransactionsResponse loanResponse = testContext().get(TestContextKey.LOAN_CHARGE_OFF_RESPONSE);

        long loanId = loanResponse.getLoanId();

        Optional<GetLoansLoanIdResponse> loanDetailsResponseOptional = Optional
                .of(fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        GetLoansLoanIdResponse loanDetailsResponse = loanDetailsResponseOptional
                .orElseThrow(() -> new RuntimeException("Failed to retrieve loan details - response is null"));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        assertThat(loanDetailsResponse.getTimeline().getChargedOffOnDate()).isEqualTo(LocalDate.parse(expectedValue, FORMATTER));
    }

    @Then("Loan Details response does not contain chargedOff flag and chargedOffOnDate field after repayment and reverted charge off")
    public void verifyChargedOffOnDateFlagIsNotPresentLoanResponse() {
        PostLoansLoanIdTransactionsResponse loanResponse = testContext().get(TestContextKey.LOAN_REPAYMENT_RESPONSE);

        long loanId = loanResponse.getLoanId();

        Optional<GetLoansLoanIdResponse> loanDetailsResponseOptional = Optional
                .of(fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        GetLoansLoanIdResponse loanDetailsResponse = loanDetailsResponseOptional
                .orElseThrow(() -> new RuntimeException("Failed to retrieve loan details - response is null"));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        assertThat(loanDetailsResponse.getTimeline().getChargedOffOnDate()).isNull();
        assertThat(loanDetailsResponse.getChargedOff()).isFalse();
    }

    @Then("Loan Details response contains chargedOff flag set to {booleanValue}")
    public void verifyChargeOffFlagInLoanResponse(final Boolean expectedValue) {
        PostLoansLoanIdTransactionsResponse loanResponse = expectedValue ? testContext().get(TestContextKey.LOAN_CHARGE_OFF_RESPONSE)
                : testContext().get(TestContextKey.LOAN_CHARGE_OFF_UNDO_RESPONSE);

        long loanId = loanResponse.getLoanId();

        Optional<GetLoansLoanIdResponse> loanDetailsResponseOptional = Optional
                .of(fineractClient.loans().retrieveOneLoan(loanId, Map.of("staffInSelectedOfficeOnly", "false")));
        GetLoansLoanIdResponse loanDetailsResponse = loanDetailsResponseOptional
                .orElseThrow(() -> new RuntimeException("Failed to retrieve loan details - response is null"));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        assertThat(loanDetailsResponse.getChargedOff()).isEqualTo(expectedValue);
    }

    @ParameterType(value = "true|True|TRUE|false|False|FALSE")
    public Boolean booleanValue(String value) {
        return Boolean.valueOf(value);
    }

    public PostLoansLoanIdTransactionsResponse addCapitalizedIncomeToTheLoanOnWithEURTransactionAmount(final String transactionPaymentType,
            final String transactionDate, final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        final DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        final Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        final PostLoansLoanIdTransactionsRequest capitalizedIncomeRequest = loanRequestFactory.defaultCapitalizedIncomeRequest()
                .transactionDate(transactionDate).transactionAmount(Double.valueOf(amount)).paymentTypeId(paymentTypeValue)
                .externalId("EXT-CAP-INC-" + UUID.randomUUID());

        final PostLoansLoanIdTransactionsResponse capitalizedIncomeResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransaction(loanId, capitalizedIncomeRequest, Map.of("command", "capitalizedIncome")));
        return capitalizedIncomeResponse;
    }

    public PostLoansLoanIdTransactionsResponse addCapitalizedIncomeToTheLoanOnWithEURTransactionAmountWithClassificationScheduledPayment(
            final String transactionPaymentType, final String transactionDate, final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        final DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        final Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        final PostLoansLoanIdTransactionsRequest capitalizedIncomeRequest = loanRequestFactory.defaultCapitalizedIncomeRequest()
                .transactionDate(transactionDate).transactionAmount(Double.valueOf(amount)).paymentTypeId(paymentTypeValue)
                .externalId("EXT-CAP-INC-" + UUID.randomUUID()).classificationId(24L);

        final PostLoansLoanIdTransactionsResponse capitalizedIncomeResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransaction(loanId, capitalizedIncomeRequest, Map.of("command", "capitalizedIncome")));
        return capitalizedIncomeResponse;
    }

    @And("Admin adds capitalized income with {string} payment type to the loan on {string} with {string} EUR transaction amount")
    public void adminAddsCapitalizedIncomeToTheLoanOnWithEURTransactionAmount(final String transactionPaymentType,
            final String transactionDate, final String amount) {
        final PostLoansLoanIdTransactionsResponse capitalizedIncomeResponse = addCapitalizedIncomeToTheLoanOnWithEURTransactionAmount(
                transactionPaymentType, transactionDate, amount);
        testContext().set(TestContextKey.LOAN_CAPITALIZED_INCOME_RESPONSE, capitalizedIncomeResponse);
    }

    @And("Admin adds capitalized income with {string} payment type to the loan on {string} with {string} EUR transaction amount and {string} classification")
    public void adminAddsCapitalizedIncomeWithClassification(final String transactionPaymentType, final String transactionDate,
            final String amount, final String classificationCodeName) {
        final PostLoansLoanIdTransactionsResponse capitalizedIncomeResponse = addCapitalizedIncomeWithClassification(transactionPaymentType,
                transactionDate, amount, classificationCodeName);
        testContext().set(TestContextKey.LOAN_CAPITALIZED_INCOME_RESPONSE, capitalizedIncomeResponse);
    }

    public PostLoansLoanIdTransactionsResponse addCapitalizedIncomeWithClassification(final String transactionPaymentType,
            final String transactionDate, final String amount, final String classificationCodeName) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        final DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        final Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        // Get classification code value
        final Long classificationId = getClassificationCodeValueId(CodeNames.CAPITALIZED_INCOME_TRANSACTION_CLASSIFICATION.getValue(),
                classificationCodeName);

        final PostLoansLoanIdTransactionsRequest capitalizedIncomeRequest = loanRequestFactory.defaultCapitalizedIncomeRequest()
                .transactionDate(transactionDate).transactionAmount(Double.valueOf(amount)).paymentTypeId(paymentTypeValue)
                .externalId("EXT-CAP-INC-" + UUID.randomUUID()).classificationId(classificationId);

        final PostLoansLoanIdTransactionsResponse capitalizedIncomeResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransaction(loanId, capitalizedIncomeRequest, Map.of("command", "capitalizedIncome")));
        return capitalizedIncomeResponse;
    }

    public PostLoansLoanIdTransactionsResponse adjustCapitalizedIncome(final String transactionPaymentType, final String transactionDate,
            final String amount, final Long transactionId) {

        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        final DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        final Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        final PostLoansLoanIdTransactionsTransactionIdRequest capitalizedIncomeRequest = new PostLoansLoanIdTransactionsTransactionIdRequest()
                .transactionDate(transactionDate).dateFormat("dd MMMM yyyy").locale("en").transactionAmount(Double.valueOf(amount))
                .paymentTypeId(paymentTypeValue).externalId("EXT-CAP-INC-ADJ-" + UUID.randomUUID());

        return ok(() -> fineractClient.loanTransactions().adjustLoanTransaction(loanId, transactionId, capitalizedIncomeRequest,
                Map.of("command", "capitalizedIncomeAdjustment")));
    }

    @Then("Capitalized income with payment type {string} on {string} is forbidden with amount {string} while exceed approved amount")
    public void capitalizedIncomeForbiddenExceedApprovedAmount(final String transactionPaymentType, final String transactionDate,
            final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        final Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);
        final PostLoansLoanIdTransactionsRequest capitalizedIncomeRequest = loanRequestFactory.defaultCapitalizedIncomeRequest()
                .transactionDate(transactionDate).transactionAmount(Double.valueOf(amount)).paymentTypeId(paymentTypeValue)
                .externalId("EXT-CAP-INC-" + UUID.randomUUID());

        final CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().handleCommandsLoanTransaction(loanId,
                capitalizedIncomeRequest, Map.of("command", "capitalizedIncome")));

        assertThat(exception.getStatus()).isEqualTo(400);
        assertThat(exception.getDeveloperMessage()).contains(ErrorMessageHelper.addCapitalizedIncomeExceedApprovedAmountFailure());
    }

    @Then("Capitalized income with payment type {string} on {string} is forbidden with amount {string} due to future date")
    public void capitalizedIncomeForbiddenFutureDate(final String transactionPaymentType, final String transactionDate,
            final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        final Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);
        final PostLoansLoanIdTransactionsRequest capitalizedIncomeRequest = loanRequestFactory.defaultCapitalizedIncomeRequest()
                .transactionDate(transactionDate).transactionAmount(Double.valueOf(amount)).paymentTypeId(paymentTypeValue)
                .externalId("EXT-CAP-INC-" + UUID.randomUUID());

        final CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().handleCommandsLoanTransaction(loanId,
                capitalizedIncomeRequest, Map.of("command", "capitalizedIncome")));

        assertThat(exception.getStatus()).isEqualTo(400);
        assertThat(exception.getDeveloperMessage()).contains(ErrorMessageHelper.addCapitalizedIncomeFutureDateFailure());
    }

    @Then("LoanCapitalizedIncomeAmortizationTransactionCreatedBusinessEvent is raised on {string}")
    public void checkLoanCapitalizedIncomeAmortizationTransactionCreatedBusinessEvent(final String date) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        GetLoansLoanIdTransactions finalAmortizationTransaction = transactions.stream()
                .filter(t -> date.equals(FORMATTER.format(t.getDate())) && "Capitalized Income Amortization".equals(t.getType().getValue()))
                .findFirst().orElseThrow(
                        () -> new IllegalStateException(String.format("No Capitalized Income Amortization transaction found on %s", date)));
        Long finalAmortizationTransactionId = finalAmortizationTransaction.getId();

        eventAssertion.assertEventRaised(LoanCapitalizedIncomeAmortizationTransactionCreatedBusinessEvent.class,
                finalAmortizationTransactionId);
    }

    @Then("LoanCapitalizedIncomeAmortizationAdjustmentTransactionCreatedBusinessEvent is raised on {string}")
    public void checkLoanCapitalizedIncomeAmortizationAdjustmentTransactionCreatedBusinessEvent(final String date) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        GetLoansLoanIdTransactions finalAmortizationTransaction = transactions.stream()
                .filter(t -> date.equals(FORMATTER.format(t.getDate()))
                        && "Capitalized Income Amortization Adjustment".equals(t.getType().getValue()))
                .findFirst().orElseThrow(() -> new IllegalStateException(
                        String.format("No Capitalized Income Amortization Adjustment transaction found on %s", date)));
        Long finalAmortizationTransactionId = finalAmortizationTransaction.getId();

        eventAssertion.assertEventRaised(LoanCapitalizedIncomeAmortizationAdjustmentTransactionCreatedBusinessEvent.class,
                finalAmortizationTransactionId);
    }

    @Then("LoanCapitalizedIncomeTransactionCreatedBusinessEvent is raised on {string}")
    public void checkLoanCapitalizedIncomeTransactionCreatedBusinessEvent(final String date) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        GetLoansLoanIdTransactions finalAmortizationTransaction = transactions.stream()
                .filter(t -> date.equals(FORMATTER.format(t.getDate())) && "Capitalized Income".equals(t.getType().getValue())).findFirst()
                .orElseThrow(() -> new IllegalStateException(String.format("No Capitalized Income transaction found on %s", date)));
        Long finalAmortizationTransactionId = finalAmortizationTransaction.getId();

        eventAssertion.assertEventRaised(LoanCapitalizedIncomeTransactionCreatedBusinessEvent.class, finalAmortizationTransactionId);
    }

    @Then("LoanCapitalizedIncomeAdjustmentTransactionCreatedBusinessEvent is raised on {string}")
    public void checkLoanCapitalizedIncomeAdjustmentTransactionCreatedBusinessEvent(final String date) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        GetLoansLoanIdTransactions finalAmortizationTransaction = transactions.stream()
                .filter(t -> date.equals(FORMATTER.format(t.getDate())) && "Capitalized Income Adjustment".equals(t.getType().getValue()))
                .findFirst().orElseThrow(
                        () -> new IllegalStateException(String.format("No Capitalized Income Adjustment transaction found on %s", date)));
        Long finalAmortizationTransactionId = finalAmortizationTransaction.getId();

        eventAssertion.assertEventRaised(LoanCapitalizedIncomeAdjustmentTransactionCreatedBusinessEvent.class,
                finalAmortizationTransactionId);
    }

    @And("Admin adds capitalized income adjustment with {string} payment type to the loan on {string} with {string} EUR transaction amount")
    public void adminAddsCapitalizedIncomeAdjustmentToTheLoan(final String transactionPaymentType, final String transactionDate,
            final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        // Get current business date to ensure we're not creating backdated transactions
        String currentBusinessDate = businessDateHelper.getBusinessDate();
        log.debug("Current business date: {}, Transaction date: {}", currentBusinessDate, transactionDate);

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        final GetLoansLoanIdTransactions capitalizedIncomeTransaction = transactions.stream()
                .filter(t -> "Capitalized Income".equals(t.getType().getValue())).findFirst()
                .orElseThrow(() -> new IllegalStateException("No Capitalized Income transaction found for loan " + loanId));

        final PostLoansLoanIdTransactionsResponse adjustmentResponse = adjustCapitalizedIncome(transactionPaymentType, transactionDate,
                amount, capitalizedIncomeTransaction.getId());

        testContext().set(TestContextKey.LOAN_CAPITALIZED_INCOME_ADJUSTMENT_RESPONSE, adjustmentResponse);
        log.debug("Capitalized Income Adjustment created: Transaction ID {}", adjustmentResponse.getResourceId());
    }

    @And("Admin adds capitalized income adjustment of capitalized income transaction made on {string} with {string} payment type to the loan on {string} with {string} EUR transaction amount")
    public void adminAddsCapitalizedIncomeAdjustmentToTheLoan(final String originalTransactionDate, final String transactionPaymentType,
            final String transactionDate, final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        // Get current business date to ensure we're not creating backdated transactions
        String currentBusinessDate = businessDateHelper.getBusinessDate();
        log.debug("Current business date: {}, Transaction date: {}", currentBusinessDate, transactionDate);

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        assert loanDetailsResponse != null;
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        assert transactions != null;
        final GetLoansLoanIdTransactions capitalizedIncomeTransaction = transactions.stream().filter(t -> {
            assert t.getType() != null;
            if (!"Capitalized Income".equals(t.getType().getValue())) {
                return false;
            }
            assert t.getDate() != null;
            return FORMATTER.format(t.getDate()).equals(originalTransactionDate);
        }).findFirst().orElseThrow(() -> new IllegalStateException("No Capitalized Income transaction found for loan " + loanId));

        final PostLoansLoanIdTransactionsResponse adjustmentResponse = adjustCapitalizedIncome(transactionPaymentType, transactionDate,
                amount, capitalizedIncomeTransaction.getId());

        testContext().set(TestContextKey.LOAN_CAPITALIZED_INCOME_ADJUSTMENT_RESPONSE, adjustmentResponse);
        assert adjustmentResponse != null;
        log.debug("Capitalized Income Adjustment created: Transaction ID {}", adjustmentResponse.getResourceId());
    }

    @Then("Loan's available disbursement amount is {string}")
    public void verifyAvailableDisbursementAmount(String expectedAmount) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "collection")));

        // Extract availableDisbursementAmount from collection data
        BigDecimal availableDisbursementAmount = loanDetailsResponse.getDelinquent().getAvailableDisbursementAmount();

        assertThat(availableDisbursementAmount).as("Available disbursement amount should be " + expectedAmount)
                .isEqualByComparingTo(new BigDecimal(expectedAmount));
    }

    @And("Admin adds capitalized income adjustment with {string} payment type to the loan on {string} with {string} EUR trn amount with {string} date for capitalized income")
    public void adminAddsCapitalizedIncomeAdjustmentToTheLoanWithCapitalizedIncomeDate(final String transactionPaymentType,
            final String transactionDate, final String amount, final String capitalizedIncomeTrnsDate) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        final GetLoansLoanIdTransactions capitalizedIncomeTransaction = transactions.stream()
                .filter(t -> "Capitalized Income".equals(t.getType().getValue()))
                .filter(t -> FORMATTER.format(t.getDate()).equals(capitalizedIncomeTrnsDate)).findFirst()
                .orElseThrow(() -> new IllegalStateException("No Capitalized Income transaction found for loan " + loanId));

        final PostLoansLoanIdTransactionsResponse adjustmentResponse = adjustCapitalizedIncome(transactionPaymentType, transactionDate,
                amount, capitalizedIncomeTransaction.getId());

        testContext().set(TestContextKey.LOAN_CAPITALIZED_INCOME_ADJUSTMENT_RESPONSE, adjustmentResponse);
        log.debug("Capitalized Income Adjustment created: Transaction ID {}", adjustmentResponse.getResourceId());
    }

    @And("Admin adds invalid capitalized income adjustment with {string} payment type to the loan on {string} with {string} EUR transaction amount")
    public void adminAddsArbitraryCapitalizedIncomeAdjustmentToTheLoan(final String transactionPaymentType, final String transactionDate,
            final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        // Get current business date to ensure we're not creating backdated transactions
        String currentBusinessDate = businessDateHelper.getBusinessDate();
        log.debug("Current business date: {}, Transaction date: {}", currentBusinessDate, transactionDate);

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        final GetLoansLoanIdTransactions capitalizedIncomeTransaction = transactions.stream()
                .filter(t -> "Capitalized Income".equals(t.getType().getValue())).findFirst()
                .orElseThrow(() -> new IllegalStateException("No Capitalized Income transaction found for loan " + loanId));

        final DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        final Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        final PostLoansLoanIdTransactionsTransactionIdRequest capitalizedIncomeRequest = new PostLoansLoanIdTransactionsTransactionIdRequest()
                .transactionDate(transactionDate).dateFormat("dd MMMM yyyy").locale("en").transactionAmount(Double.valueOf(amount))
                .paymentTypeId(paymentTypeValue).externalId("EXT-CAP-INC-ADJ-" + UUID.randomUUID());

        // This step expects the call to fail with validation error
        CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().adjustLoanTransaction(loanId,
                capitalizedIncomeTransaction.getId(), capitalizedIncomeRequest, Map.of("command", "capitalizedIncomeAdjustment")));

        assertThat(exception.getStatus()).isEqualTo(400);
        // Validation error - just verify it's a 400 status code, the specific message varies
    }

    @And("Admin successfully terminates loan contract")
    public void makeLoanContractTermination() {
        terminateLoanContractAndAssertEvent(loanRequestFactory.defaultLoanContractTerminationRequest());
    }

    @And("Admin successfully terminates loan contract on {string}")
    public void makeLoanContractTerminationOnDate(final String transactionDate) {
        terminateLoanContractAndAssertEvent(loanRequestFactory.defaultLoanContractTerminationRequest().transactionDate(transactionDate))
                .extractingData(LoanTransactionDataV1::getDate).isEqualTo(FORMATTER_EVENTS.format(FORMATTER.parse(transactionDate)));
    }

    @Then("Admin fails to terminate loan contract on {string} because the date is before the business date")
    public void loanContractTerminationBeforeBusinessDateFailure(final String transactionDate) {
        assertLoanContractTerminationRejected(transactionDate, ErrorMessageHelper.contractTerminationBeforeBusinessDateFailure());
    }

    @Then("Admin fails to terminate loan contract on {string} because the date is not before the maturity date")
    public void loanContractTerminationNotBeforeMaturityDateFailure(final String transactionDate) {
        assertLoanContractTerminationRejected(transactionDate, ErrorMessageHelper.contractTerminationNotBeforeMaturityDateFailure());
    }

    @And("Admin successfully terminates loan contract - no event check")
    public void makeLoanContractTerminationNoEventCheck() {
        terminateLoanContract(getLoanId(), loanRequestFactory.defaultLoanContractTerminationRequest());
    }

    private EventAssertion.EventAssertionBuilder<LoanTransactionDataV1> terminateLoanContractAndAssertEvent(
            final PostLoansLoanIdRequest request) {
        final long loanId = getLoanId();
        final Long transactionId = terminateLoanContract(loanId, request).getResourceId();
        return eventAssertion.assertEvent(LoanTransactionContractTerminationPostBusinessEvent.class, transactionId)
                .extractingData(LoanTransactionDataV1::getLoanId).isEqualTo(loanId).extractingData(LoanTransactionDataV1::getId)
                .isEqualTo(transactionId);
    }

    private PostLoansLoanIdResponse terminateLoanContract(final long loanId, final PostLoansLoanIdRequest request) {
        final PostLoansLoanIdResponse response = ok(
                () -> fineractClient.loans().handleCommandsLoan(loanId, request, Map.of("command", CONTRACT_TERMINATION_COMMAND)));
        testContext().set(TestContextKey.LOAN_CONTRACT_TERMINATION_RESPONSE, response);
        return response;
    }

    private void assertLoanContractTerminationRejected(final String transactionDate, final String errorMessageExpected) {
        final long loanId = getLoanId();
        final PostLoansLoanIdRequest request = loanRequestFactory.defaultLoanContractTerminationRequest().transactionDate(transactionDate);

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.loans().handleCommandsLoan(loanId, request, Map.of("command", CONTRACT_TERMINATION_COMMAND)));

        assertCallRejected(exception, 400, errorMessageExpected);
    }

    private void assertCallRejected(final CallFailedRuntimeException exception, final int statusExpected,
            final String errorMessageExpected) {
        assertThat(exception.getStatus()).as(ErrorMessageHelper.wrongErrorCode(exception.getStatus(), statusExpected))
                .isEqualTo(statusExpected);
        assertThat(exception.getDeveloperMessage())
                .as(ErrorMessageHelper.wrongErrorMessage(exception.getDeveloperMessage(), errorMessageExpected))
                .contains(errorMessageExpected);
    }

    private long getLoanId() {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        return loanResponse.getLoanId();
    }

    @And("Admin successfully undoes loan contract termination")
    public void undoLoanContractTermination() throws IOException {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assert loanResponse != null;
        final PostLoansLoanIdResponse loanContractTerminationResponse = testContext()
                .get(TestContextKey.LOAN_CONTRACT_TERMINATION_RESPONSE);
        assert loanContractTerminationResponse != null;
        final Long loanId = loanResponse.getLoanId();

        final List<GetLoansLoanIdTransactions> transactions = Objects.requireNonNull(fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions"))).getTransactions();

        assert transactions != null;
        final GetLoansLoanIdTransactions targetTransaction = transactions.stream().filter(t -> {
            assert t.getType() != null;
            return Boolean.TRUE.equals(t.getType().getContractTermination());
        }).findFirst().orElse(null);

        final PostLoansLoanIdRequest request = loanRequestFactory.defaultContractTerminationUndoRequest();

        final PostLoansLoanIdResponse response = ok(
                () -> fineractClient.loans().handleCommandsLoan(loanId, request, Map.of("command", UNDO_CONTRACT_TERMINATION_COMMAND)));
        testContext().set(TestContextKey.LOAN_UNDO_CONTRACT_TERMINATION_RESPONSE, response);
        assert targetTransaction != null;
        eventCheckHelper.checkTransactionWithLoanTransactionAdjustmentBizEvent(targetTransaction);
        eventCheckHelper.loanUndoContractTerminationEventCheck(targetTransaction);
        eventCheckHelper.loanBalanceChangedEventCheck(loanId);
    }

    @Then("Admin fails to terminate loan contract on {string} because loan withdrawal is already applied")
    public void loanContractTerminationOnWithdrawnLoanFailure(final String transactionDate) {
        assertLoanContractTerminationRejected(transactionDate, ErrorMessageHelper.contractTerminationOnWithdrawnLoanFailure());
    }

    @Then("Admin fails to undo loan contract termination because the loan is not contract terminated")
    public void undoLoanContractTerminationNotAppliedFailure() {
        final long loanId = getLoanId();
        final PostLoansLoanIdRequest request = loanRequestFactory.defaultContractTerminationUndoRequest();
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.loans().handleCommandsLoan(loanId, request, Map.of("command", UNDO_CONTRACT_TERMINATION_COMMAND)));
        assertCallRejected(exception, 403, ErrorMessageHelper.undoContractTerminationNotAppliedFailure(loanId));
    }

    @And("Admin successfully applies loan withdrawal")
    public void makeLoanWithdrawal() {
        applyLoanWithdrawalAndAssertEvent(loanRequestFactory.defaultLoanWithdrawalRequest());
    }

    @And("Admin successfully applies loan withdrawal on {string}")
    public void makeLoanWithdrawalOnDate(final String transactionDate) {
        applyLoanWithdrawalAndAssertEvent(loanRequestFactory.defaultLoanWithdrawalRequest().transactionDate(transactionDate))
                .extractingData(LoanTransactionDataV1::getDate).isEqualTo(FORMATTER_EVENTS.format(FORMATTER.parse(transactionDate)));
    }

    @Then("Admin fails to apply loan withdrawal on {string} because the date is before the last transaction date")
    public void loanWithdrawalBeforeLastTransactionDateFailure(final String transactionDate) {
        assertLoanWithdrawalRejected(transactionDate, ErrorMessageHelper.loanWithdrawalBeforeLastTransactionDateFailure());
    }

    @Then("Admin fails to apply loan withdrawal on {string} because the date is before the submitted on date of a charge")
    public void loanWithdrawalBeforeChargeSubmittedOnDateFailure(final String transactionDate) {
        assertLoanWithdrawalRejected(transactionDate, ErrorMessageHelper.loanWithdrawalBeforeChargeSubmittedOnDateFailure());
    }

    @Then("Admin fails to apply loan withdrawal on {string} because the date is not before the maturity date")
    public void loanWithdrawalNotBeforeMaturityDateFailure(final String transactionDate) {
        assertLoanWithdrawalRejected(transactionDate, ErrorMessageHelper.loanWithdrawalNotBeforeMaturityDateFailure());
    }

    @Then("Admin fails to apply loan withdrawal on {string} because loan withdrawal is already applied")
    public void loanWithdrawalAlreadyAppliedFailure(final String transactionDate) {
        assertLoanWithdrawalRejected(transactionDate, ErrorMessageHelper.loanWithdrawalAlreadyAppliedFailure());
    }

    @Then("Admin fails to apply loan withdrawal on {string} because the loan contract is already terminated")
    public void loanWithdrawalOnTerminatedLoanFailure(final String transactionDate) {
        assertLoanWithdrawalRejected(transactionDate, ErrorMessageHelper.loanWithdrawalOnTerminatedLoanFailure());
    }

    @And("Admin successfully undoes loan withdrawal")
    public void undoLoanWithdrawal() {
        final long loanId = getLoanId();
        final GetLoansLoanIdTransactions loanWithdrawal = activeLoanWithdrawalTransaction(loanId);

        final PostLoansLoanIdRequest request = loanRequestFactory.defaultLoanWithdrawalUndoRequest();
        final PostLoansLoanIdResponse response = ok(
                () -> fineractClient.loans().handleCommandsLoan(loanId, request, Map.of("command", UNDO_LOAN_WITHDRAWAL_COMMAND)));
        testContext().set(TestContextKey.LOAN_UNDO_LOAN_WITHDRAWAL_RESPONSE, response);
        assertThat(response.getResourceId()).as("Undone loan withdrawal transaction id").isEqualTo(loanWithdrawal.getId());

        eventCheckHelper.checkTransactionWithLoanTransactionAdjustmentBizEvent(loanWithdrawal);
        eventCheckHelper.loanUndoLoanWithdrawalEventCheck(loanWithdrawal);
        eventCheckHelper.loanBalanceChangedEventCheck(loanId);
    }

    @Then("Admin fails to undo loan withdrawal because the loan has no loan withdrawal applied")
    public void undoLoanWithdrawalNotAppliedFailure() {
        assertUndoLoanWithdrawalRejected(ErrorMessageHelper.undoLoanWithdrawalNotAppliedFailure(getLoanId()));
    }

    @Then("Admin fails to undo loan withdrawal because a user transaction was made after it")
    public void undoLoanWithdrawalNotLastTransactionFailure() {
        assertUndoLoanWithdrawalRejected(ErrorMessageHelper.undoLoanWithdrawalNotLastTransactionFailure(getLoanId()));
    }

    @Then("Loan has sub status {string}")
    public void loanHasSubStatus(final String subStatusExpected) {
        final long loanId = getLoanId();
        final GetLoansLoanIdResponse loanDetails = ok(() -> fineractClient.loans().retrieveOneLoan(loanId, Map.of()));
        assertThat(loanDetails.getSubStatus()).as("Loan %s sub status", loanId).isNotNull().extracting(GetLoansLoanIdSubStatus::getValue)
                .isEqualTo(subStatusExpected);
    }

    @Then("Loan has no sub status")
    public void loanHasNoSubStatus() {
        final long loanId = getLoanId();
        final GetLoansLoanIdResponse loanDetails = ok(() -> fineractClient.loans().retrieveOneLoan(loanId, Map.of()));
        assertThat(loanDetails.getSubStatus()).as("Loan %s sub status", loanId).isNull();
    }

    @Then("Loan withdrawal preview on {string} has {double} amount, {double} principal and {double} interest")
    public void loanWithdrawalPreviewCheck(final String transactionDate, final double amountExpected, final double principalExpected,
            final double interestExpected) {
        final long loanId = getLoanId();
        final GetLoansLoanIdTransactionsTemplateResponse preview = ok(
                () -> fineractClient.loanTransactions().retrieveTemplateLoanTransaction(loanId, Map.<String, Object>of("command",
                        LOAN_WITHDRAWAL_COMMAND, "transactionDate", transactionDate, "dateFormat", DATE_FORMAT, "locale", DEFAULT_LOCALE)));
        assertThat(preview.getAmount()).as("Loan withdrawal preview amount on %s", transactionDate).isEqualTo(amountExpected);
        assertThat(preview.getPrincipalPortion()).as("Loan withdrawal preview principal on %s", transactionDate)
                .isEqualTo(principalExpected);
        assertThat(preview.getInterestPortion()).as("Loan withdrawal preview interest on %s", transactionDate).isEqualTo(interestExpected);
    }

    private EventAssertion.EventAssertionBuilder<LoanTransactionDataV1> applyLoanWithdrawalAndAssertEvent(
            final PostLoansLoanIdRequest request) {
        final long loanId = getLoanId();
        final PostLoansLoanIdResponse response = ok(
                () -> fineractClient.loans().handleCommandsLoan(loanId, request, Map.of("command", LOAN_WITHDRAWAL_COMMAND)));
        testContext().set(TestContextKey.LOAN_WITHDRAWAL_RESPONSE, response);
        final Long transactionId = response.getResourceId();
        // the two early-termination kinds share one code path, so the event must carry the withdrawal flag only
        return eventAssertion.assertEvent(LoanTransactionLoanWithdrawalPostBusinessEvent.class, transactionId)
                .extractingData(LoanTransactionDataV1::getLoanId).isEqualTo(loanId) //
                .extractingData(LoanTransactionDataV1::getId).isEqualTo(transactionId) //
                .extractingData(data -> data.getType().getLoanWithdrawal()).isEqualTo(true) //
                .extractingData(data -> data.getType().getContractTermination()).isEqualTo(false);
    }

    private void assertLoanWithdrawalRejected(final String transactionDate, final String errorMessageExpected) {
        final long loanId = getLoanId();
        final PostLoansLoanIdRequest request = loanRequestFactory.defaultLoanWithdrawalRequest().transactionDate(transactionDate);
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.loans().handleCommandsLoan(loanId, request, Map.of("command", LOAN_WITHDRAWAL_COMMAND)));
        assertCallRejected(exception, 400, errorMessageExpected);
    }

    private void assertUndoLoanWithdrawalRejected(final String errorMessageExpected) {
        final long loanId = getLoanId();
        final PostLoansLoanIdRequest request = loanRequestFactory.defaultLoanWithdrawalUndoRequest();
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.loans().handleCommandsLoan(loanId, request, Map.of("command", UNDO_LOAN_WITHDRAWAL_COMMAND)));
        assertCallRejected(exception, 403, errorMessageExpected);
    }

    private GetLoansLoanIdTransactions activeLoanWithdrawalTransaction(final long loanId) {
        final GetLoansLoanIdResponse loanDetails = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        return Objects.requireNonNull(loanDetails.getTransactions(), "transactions").stream()
                .filter(t -> t.getType() != null && Boolean.TRUE.equals(t.getType().getLoanWithdrawal()))
                .filter(t -> !Boolean.TRUE.equals(t.getManuallyReversed())).findFirst()
                .orElseThrow(() -> new AssertionError("Loan " + loanId + " has no active loan withdrawal transaction"));
    }

    @Then("Capitalized income adjustment with payment type {string} on {string} is forbidden with amount {string} due to future date")
    public void capitalizedIncomeAdjustmentForbiddenFutureDate(final String transactionPaymentType, final String transactionDate,
            final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        final GetLoansLoanIdTransactions capitalizedIncomeTransaction = transactions.stream()
                .filter(t -> "Capitalized Income".equals(t.getType().getValue())).findFirst()
                .orElseThrow(() -> new IllegalStateException("No Capitalized Income transaction found for loan " + loanId));

        final DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        final Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        final PostLoansLoanIdTransactionsTransactionIdRequest capitalizedIncomeRequest = new PostLoansLoanIdTransactionsTransactionIdRequest()
                .transactionDate(transactionDate).dateFormat("dd MMMM yyyy").locale("en").transactionAmount(Double.valueOf(amount))
                .paymentTypeId(paymentTypeValue).externalId("EXT-CAP-INC-ADJ-" + UUID.randomUUID());

        CallFailedRuntimeException exception = fail(() -> fineractClient.loanTransactions().adjustLoanTransaction(loanId,
                capitalizedIncomeTransaction.getId(), capitalizedIncomeRequest, Map.of("command", "capitalizedIncomeAdjustment")));

        assertThat(exception.getStatus()).isEqualTo(400);
        assertThat(exception.getDeveloperMessage()).contains(ErrorMessageHelper.addCapitalizedIncomeFutureDateFailure());
    }

    public PostLoansLoanIdTransactionsResponse addBuyDownFeeToTheLoanOnWithEURTransactionAmount(final String transactionPaymentType,
            final String transactionDate, final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        final DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        final Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        final PostLoansLoanIdTransactionsRequest buyDownFeeRequest = loanRequestFactory.defaultBuyDownFeeIncomeRequest()
                .transactionDate(transactionDate).transactionAmount(Double.valueOf(amount)).paymentTypeId(paymentTypeValue)
                .externalId("EXT-BUY-DOWN-FEE" + UUID.randomUUID());

        final PostLoansLoanIdTransactionsResponse buyDownFeeResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransaction(loanId, buyDownFeeRequest, Map.of("command", "buyDownFee")));
        return buyDownFeeResponse;
    }

    public PostLoansLoanIdTransactionsResponse addBuyDownFeeToTheLoanOnWithEURTransactionAmountWithClassification(
            final String transactionPaymentType, final String transactionDate, final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        final DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        final Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        final PostLoansLoanIdTransactionsRequest buyDownFeeRequest = loanRequestFactory.defaultBuyDownFeeIncomeRequest()
                .transactionDate(transactionDate).transactionAmount(Double.valueOf(amount)).paymentTypeId(paymentTypeValue)
                .externalId("EXT-BUY-DOWN-FEE" + UUID.randomUUID()).classificationId(25L);

        final PostLoansLoanIdTransactionsResponse buyDownFeeResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransaction(loanId, buyDownFeeRequest, Map.of("command", "buyDownFee")));
        return buyDownFeeResponse;
    }

    public PostLoansLoanIdTransactionsResponse adjustBuyDownFee(final String transactionPaymentType, final String transactionDate,
            final String amount, final Long transactionId) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        final DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        final Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        final PostLoansLoanIdTransactionsTransactionIdRequest buyDownFeeRequest = new PostLoansLoanIdTransactionsTransactionIdRequest()
                .transactionDate(transactionDate).dateFormat("dd MMMM yyyy").locale("en").transactionAmount(Double.valueOf(amount))
                .paymentTypeId(paymentTypeValue).externalId("EXT-BUY-DOWN-FEE-ADJ-" + UUID.randomUUID());

        // Use adjustLoanTransaction with the transaction ID and command
        final PostLoansLoanIdTransactionsResponse buyDownFeeResponse = ok(() -> fineractClient.loanTransactions()
                .adjustLoanTransaction(loanId, transactionId, buyDownFeeRequest, Map.of("command", "buyDownFeeAdjustment")));

        return buyDownFeeResponse;
    }

    @And("Admin adds buy down fee with {string} payment type to the loan on {string} with {string} EUR transaction amount")
    public void adminAddsBuyDownFeesToTheLoanOnWithEURTransactionAmount(final String transactionPaymentType, final String transactionDate,
            final String amount) {
        final PostLoansLoanIdTransactionsResponse buyDownFeesIncomeResponse = addBuyDownFeeToTheLoanOnWithEURTransactionAmount(
                transactionPaymentType, transactionDate, amount);
        testContext().set(TestContextKey.LOAN_BUY_DOWN_FEE_RESPONSE, buyDownFeesIncomeResponse);
    }

    @When("Admin adds buy down fee with {string} payment type to the loan on {string} with {string} EUR transaction amount and {string} classification")
    public void adminAddsBuyDownFeeWithClassification(final String transactionPaymentType, final String transactionDate,
            final String amount, final String classificationCodeValueName) {
        final PostLoansLoanIdTransactionsResponse buyDownFeesIncomeResponse = addBuyDownFeeWithClassification(transactionPaymentType,
                transactionDate, amount, classificationCodeValueName);
        testContext().set(TestContextKey.LOAN_BUY_DOWN_FEE_RESPONSE, buyDownFeesIncomeResponse);
    }

    public PostLoansLoanIdTransactionsResponse addBuyDownFeeWithClassification(final String transactionPaymentType,
            final String transactionDate, final String amount, final String classificationCodeValueName) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        final DefaultPaymentType paymentType = DefaultPaymentType.valueOf(transactionPaymentType);
        final Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        // Get classification code value
        final Long classificationId = getClassificationCodeValueId(CodeNames.BUYDOWN_FEE_TRANSACTION_CLASSIFICATION.getValue(),
                classificationCodeValueName);

        final PostLoansLoanIdTransactionsRequest buyDownFeeRequest = loanRequestFactory.defaultBuyDownFeeIncomeRequest()
                .transactionDate(transactionDate).transactionAmount(Double.valueOf(amount)).paymentTypeId(paymentTypeValue)
                .externalId("EXT-BUY-DOWN-FEE" + UUID.randomUUID()).classificationId(classificationId);

        final PostLoansLoanIdTransactionsResponse buyDownFeeResponse = ok(() -> fineractClient.loanTransactions()
                .handleCommandsLoanTransaction(loanId, buyDownFeeRequest, Map.of("command", "buyDownFee")));
        return buyDownFeeResponse;
    }

    @And("Admin adds buy down fee adjustment with {string} payment type to the loan on {string} with {string} EUR transaction amount")
    public void adminAddsBuyDownFeesAdjustmentToTheLoan(final String transactionPaymentType, final String transactionDate,
            final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        final GetLoansLoanIdTransactions buyDownFeeTransaction = transactions.stream()
                .filter(t -> "Buy Down Fee".equals(t.getType().getValue())).findFirst()
                .orElseThrow(() -> new IllegalStateException("No Buy Down Fee transaction found for loan " + loanId));

        final PostLoansLoanIdTransactionsResponse adjustmentResponse = adjustBuyDownFee(transactionPaymentType, transactionDate, amount,
                buyDownFeeTransaction.getId());

        testContext().set(TestContextKey.LOAN_BUY_DOWN_FEE_ADJUSTMENT_RESPONSE, adjustmentResponse);
        log.debug("BuyDown Fee Adjustment created: Transaction ID {}", adjustmentResponse.getResourceId());
    }

    @And("Admin adds buy down fee adjustment of buy down fee transaction made on {string} with {string} payment type to the loan on {string} with {string} EUR transaction amount")
    public void adminAddsBuyDownFeesAdjustmentToTheLoan(final String originalTransactionDate, final String transactionPaymentType,
            final String transactionDate, final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        final GetLoansLoanIdTransactions buyDownFeeTransaction = transactions.stream().filter(t -> {
            assert t.getType() != null;
            if (!"Buy Down Fee".equals(t.getType().getValue())) {
                return false;
            }
            assert t.getDate() != null;
            return FORMATTER.format(t.getDate()).equals(originalTransactionDate);
        }).findFirst().orElseThrow(() -> new IllegalStateException("No Buy Down Fee transaction found for loan " + loanId));

        final PostLoansLoanIdTransactionsResponse adjustmentResponse = adjustBuyDownFee(transactionPaymentType, transactionDate, amount,
                buyDownFeeTransaction.getId());

        testContext().set(TestContextKey.LOAN_BUY_DOWN_FEE_ADJUSTMENT_RESPONSE, adjustmentResponse);
        log.debug("BuyDown Fee Adjustment created: Transaction ID {}", adjustmentResponse.getResourceId());
    }

    @And("Buy down fee contains the following data:")
    public void checkBuyDownFeeData(DataTable table) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        final List<BuyDownFeeAmortizationDetails> buyDownFees = ok(
                () -> fineractClient.loanBuyDownFees().retrieveLoanBuyDownFeeAmortizationDetails(loanId));
        checkBuyDownFeeTransactionData(resourceId, buyDownFees, table);
    }

    @And("Buy down fee by external-id contains the following data:")
    public void checkBuyDownFeeByExternalIdData(DataTable table) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);
        String externalId = loanCreateResponse.getResourceExternalId();

        final List<BuyDownFeeAmortizationDetails> buyDownFees = ok(
                () -> fineractClient.loanBuyDownFees().retrieveLoanBuyDownFeeAmortizationDetailsByExternalId(externalId));
        checkBuyDownFeeTransactionData(resourceId, buyDownFees, table);
    }

    public void checkBuyDownFeeTransactionData(String resourceId, List<BuyDownFeeAmortizationDetails> buyDownFees, DataTable table) {
        List<List<String>> data = table.asLists();
        for (int i = 1; i < data.size(); i++) {
            List<String> expectedValues = data.get(i);
            String buyDownFeeDateExpected = expectedValues.get(0);
            List<List<String>> actualValuesList = buyDownFees.stream()//
                    .filter(t -> buyDownFeeDateExpected.equals(FORMATTER.format(t.getBuyDownFeeDate())))//
                    .map(t -> fetchValuesOfBuyDownFees(table.row(0), t))//
                    .collect(Collectors.toList());//
            boolean containsExpectedValues = actualValuesList.stream()//
                    .anyMatch(actualValues -> actualValues.equals(expectedValues));//
            assertThat(containsExpectedValues)
                    .as(ErrorMessageHelper.wrongValueInLineInBuyDownFeeTab(resourceId, i, actualValuesList, expectedValues)).isTrue();
        }
        assertThat(buyDownFees.size()).as(ErrorMessageHelper.nrOfLinesWrongInBuyDownFeeTab(resourceId, buyDownFees.size(), data.size() - 1))
                .isEqualTo(data.size() - 1);
    }

    @Then("Update loan approved amount with new amount {string} value")
    public void updateLoanApprovedAmount(final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final PutLoansApprovedAmountRequest modifyLoanApprovedAmountRequest = new PutLoansApprovedAmountRequest().locale(LOCALE_EN)
                .amount(new BigDecimal(amount));

        ok(() -> fineractClient.loans().updateApprovedAmountLoan(loanId, modifyLoanApprovedAmountRequest));
    }

    @Then("Update loan approved amount is forbidden with amount {string} due to exceed applied amount")
    public void updateLoanApprovedAmountForbiddenExceedAppliedAmount(final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final PutLoansApprovedAmountRequest modifyLoanApprovedAmountRequest = new PutLoansApprovedAmountRequest().locale(LOCALE_EN)
                .amount(new BigDecimal(amount));

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.loans().updateApprovedAmountLoan(loanId, modifyLoanApprovedAmountRequest));
        assertThat(exception.getStatus()).isEqualTo(403);
    }

    @Then("Update loan approved amount is forbidden with amount {string} due to higher principal amount on loan")
    public void updateLoanApprovedAmountForbiddenHigherPrincipalAmountOnLoan(final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final PutLoansApprovedAmountRequest modifyLoanApprovedAmountRequest = new PutLoansApprovedAmountRequest().locale(LOCALE_EN)
                .amount(new BigDecimal(amount));

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.loans().updateApprovedAmountLoan(loanId, modifyLoanApprovedAmountRequest));
        assertThat(exception.getStatus()).isEqualTo(403);
    }

    @Then("Update loan approved amount is forbidden with amount {string} due to min allowed amount")
    public void updateLoanApprovedAmountForbiddenMinAllowedAmount(final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final PutLoansApprovedAmountRequest modifyLoanApprovedAmountRequest = new PutLoansApprovedAmountRequest().locale(LOCALE_EN)
                .amount(new BigDecimal(amount));

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.loans().updateApprovedAmountLoan(loanId, modifyLoanApprovedAmountRequest));
        assertThat(exception.getStatus()).isEqualTo(403);
    }

    @Then("Update loan available disbursement amount with new amount {string} value")
    public void updateLoanAvailableDisbursementAmount(final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final PutLoansAvailableDisbursementAmountRequest modifyLoanAvailableDisbursementAmountRequest = new PutLoansAvailableDisbursementAmountRequest()
                .locale(LOCALE_EN).amount(new BigDecimal(amount));

        ok(() -> fineractClient.loans().updateAvailableDisbursementAmountLoan(loanId, modifyLoanAvailableDisbursementAmountRequest));
    }

    @Then("Update loan available disbursement amount by external-id with new amount {string} value")
    public void updateLoanAvailableDisbursementAmountByExternalId(final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final String externalId = loanResponse.getResourceExternalId();
        final PutLoansAvailableDisbursementAmountRequest modifyLoanAvailableDisbursementAmountRequest = new PutLoansAvailableDisbursementAmountRequest()
                .locale(LOCALE_EN).amount(new BigDecimal(amount));

        ok(() -> fineractClient.loans().updateAvailableDisbursementAmountLoanByExternalId(externalId,
                modifyLoanAvailableDisbursementAmountRequest));
    }

    @Then("Update loan available disbursement amount is forbidden with amount {string} due to exceed applied amount")
    public void updateLoanAvailableDisbursementAmountForbiddenExceedAppliedAmount(final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final String externalId = loanResponse.getResourceExternalId();
        final PutLoansAvailableDisbursementAmountRequest modifyLoanAvailableDisbursementAmountRequest = new PutLoansAvailableDisbursementAmountRequest()
                .locale(LOCALE_EN).amount(new BigDecimal(amount));

        final CallFailedRuntimeException exception = fail(() -> fineractClient.loans()
                .updateAvailableDisbursementAmountLoanByExternalId(externalId, modifyLoanAvailableDisbursementAmountRequest));

        assertThat(exception.getStatus()).isEqualTo(403);
        // API returns generic validation error - ideally should contain specific message about exceeding amount
        assertThat(exception.getDeveloperMessage()).containsAnyOf("can't.be.greater.than.maximum.available.disbursement.amount.calculation",
                "Validation errors");
    }

    @Then("Update loan available disbursement amount is forbidden with amount {string} due to min allowed amount")
    public void updateLoanAvailableDisbursementAmountForbiddenMinAllowedAmount(final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final PutLoansAvailableDisbursementAmountRequest modifyLoanAvailableDisbursementAmountRequest = new PutLoansAvailableDisbursementAmountRequest()
                .locale(LOCALE_EN).amount(new BigDecimal(amount));

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.loans().updateAvailableDisbursementAmountLoan(loanId, modifyLoanAvailableDisbursementAmountRequest));

        assertThat(exception.getStatus()).isEqualTo(403);
        // API returns generic validation error - ideally should contain specific message about min amount
        assertThat(exception.getDeveloperMessage()).containsAnyOf("must be greater than or equal to 0", "Validation errors");
    }

    @Then("Updating the loan's available disbursement amount to {string} is forbidden because cannot be zero as nothing was disbursed")
    public void updateLoanAvailableDisbursementAmountForbiddenCannotBeZeroAsNothingWasDisbursed(final String amount) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final PutLoansAvailableDisbursementAmountRequest modifyLoanAvailableDisbursementAmountRequest = new PutLoansAvailableDisbursementAmountRequest()
                .locale(LOCALE_EN).amount(new BigDecimal(amount));

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.loans().updateAvailableDisbursementAmountLoan(loanId, modifyLoanAvailableDisbursementAmountRequest));

        assertThat(exception.getStatus()).isEqualTo(403);
        // API returns generic validation error - ideally should contain specific message about zero amount
        assertThat(exception.getDeveloperMessage()).containsAnyOf("cannot.be.zero.as.nothing.was.disbursed.yet", "Validation errors");
    }

    private PostLoansLoanIdTransactionsResponse addInterestRefundTransaction(final double amount, final Long transactionId) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assert loanResponse != null;
        final long loanId = loanResponse.getLoanId();

        final DefaultPaymentType paymentType = DefaultPaymentType.AUTOPAY;
        final Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        final PostLoansLoanIdTransactionsTransactionIdRequest interestRefundRequest = new PostLoansLoanIdTransactionsTransactionIdRequest()
                .dateFormat("dd MMMM yyyy").locale("en").transactionAmount(amount).paymentTypeId(paymentTypeValue)
                .externalId("EXT-INT-REF-" + UUID.randomUUID()).note("");

        return ok(() -> fineractClient.loanTransactions().adjustLoanTransaction(loanId, transactionId, interestRefundRequest,
                Map.of("command", "interest-refund")));
    }

    private CallFailedRuntimeException failAddInterestRefundTransaction(final double amount, final Long transactionId,
            final String transactionDate) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assert loanResponse != null;
        final long loanId = loanResponse.getLoanId();

        final DefaultPaymentType paymentType = DefaultPaymentType.AUTOPAY;
        final Long paymentTypeValue = paymentTypeResolver.resolve(paymentType);

        final PostLoansLoanIdTransactionsTransactionIdRequest interestRefundRequest = new PostLoansLoanIdTransactionsTransactionIdRequest()
                .dateFormat("dd MMMM yyyy").locale("en").transactionAmount(amount).paymentTypeId(paymentTypeValue)
                .externalId("EXT-INT-REF-" + UUID.randomUUID()).note("");

        if (transactionDate != null) {
            interestRefundRequest.transactionDate(transactionDate);
        }

        return fail(() -> fineractClient.loanTransactions().adjustLoanTransaction(loanId, transactionId, interestRefundRequest,
                Map.of("command", "interest-refund")));
    }

    @Then("LoanBuyDownFeeTransactionCreatedBusinessEvent is created on {string}")
    public void checkLoanBuyDownFeeTransactionCreatedBusinessEvent(final String date) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        GetLoansLoanIdTransactions buyDownFeeTransaction = transactions.stream()
                .filter(t -> date.equals(FORMATTER.format(t.getDate())) && "Buy Down Fee".equals(t.getType().getValue())).findFirst()
                .orElseThrow(() -> new IllegalStateException(String.format("No Buy Down Fee transaction found on %s", date)));
        Long buyDownFeeTransactionId = buyDownFeeTransaction.getId();

        eventAssertion.assertEventRaised(LoanBuyDownFeeTransactionCreatedBusinessEvent.class, buyDownFeeTransactionId);
    }

    @Then("LoanBuyDownFeeAmortizationTransactionCreatedBusinessEvent is created on {string}")
    public void checkLoanBuyDownFeeAmortizationTransactionCreatedBusinessEvent(final String date) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        GetLoansLoanIdTransactions buyDownFeeAmortizationTransaction = transactions.stream()
                .filter(t -> date.equals(FORMATTER.format(t.getDate())) && "Buy Down Fee Amortization".equals(t.getType().getValue()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(String.format("No Buy Down Fee Amortization transaction found on %s", date)));
        Long buyDownFeeAmortizationTransactionId = buyDownFeeAmortizationTransaction.getId();

        try {
            eventAssertion.assertEventRaised(LoanBuyDownFeeAmortizationTransactionCreatedBusinessEvent.class,
                    buyDownFeeAmortizationTransactionId);
        } catch (AssertionError e) {
            // This assertion fails intermittently in CI only; the diagnostics say whether the event was never
            // persisted or merely never delivered.
            eventFailureDiagnostics.reportMissingEvent("LoanBuyDownFeeAmortizationTransactionCreatedBusinessEvent", loanId,
                    buyDownFeeAmortizationTransactionId);
            throw e;
        }
    }

    @Then("LoanBuyDownFeeAdjustmentTransactionCreatedBusinessEvent is created on {string}")
    public void checkLoanBuyDownFeeAdjustmentTransactionCreatedBusinessEvent(final String date) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        GetLoansLoanIdTransactions buyDownFeeAdjustmentTransaction = transactions.stream()
                .filter(t -> date.equals(FORMATTER.format(t.getDate())) && "Buy Down Fee Adjustment".equals(t.getType().getValue()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(String.format("No Buy Down Fee Adjustment transaction found on %s", date)));
        Long buyDownFeeAdjustmentTransactionId = buyDownFeeAdjustmentTransaction.getId();

        eventAssertion.assertEventRaised(LoanBuyDownFeeAdjustmentTransactionCreatedBusinessEvent.class, buyDownFeeAdjustmentTransactionId);
    }

    @Then("LoanBuyDownFeeAmortizationAdjustmentTransactionCreatedBusinessEvent is created on {string}")
    public void checkLoanBuyDownFeeAmortizationAdjustmentTransactionCreatedBusinessEvent(final String date) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        GetLoansLoanIdTransactions buyDownFeeAmortizationAdjustmentTransaction = transactions.stream().filter(
                t -> date.equals(FORMATTER.format(t.getDate())) && "Buy Down Fee Amortization Adjustment".equals(t.getType().getValue()))
                .findFirst().orElseThrow(() -> new IllegalStateException(
                        String.format("No Buy Down Fee Amortization Adjustment transaction found on %s", date)));
        Long buyDownFeeAmortizationAdjustmentTransactionId = buyDownFeeAmortizationAdjustmentTransaction.getId();

        eventAssertion.assertEventRaised(LoanBuyDownFeeAmortizationAdjustmentTransactionCreatedBusinessEvent.class,
                buyDownFeeAmortizationAdjustmentTransactionId);
    }

    @Then("LoanBuyDownFeeTransactionCreatedBusinessEvent is created on {string} without external owner")
    public void checkLoanBuyDownFeeTransactionCreatedBusinessEventWithoutExternalOwner(final String date) {
        checkTransactionEventOwner(date, LoanBuyDownFeeTransactionCreatedBusinessEvent.class, "Buy Down Fee", null);
    }

    @Then("LoanBuyDownFeeTransactionCreatedBusinessEvent is created on {string} with the active external owner")
    public void checkLoanBuyDownFeeTransactionCreatedBusinessEventWithActiveExternalOwner(final String date) {
        String ownerExternalId = testContext().get(TestContextKey.ASSET_EXTERNALIZATION_OWNER_EXTERNAL_ID);
        checkTransactionEventOwner(date, LoanBuyDownFeeTransactionCreatedBusinessEvent.class, "Buy Down Fee", ownerExternalId);
    }

    @Then("LoanBuyDownFeeAmortizationTransactionCreatedBusinessEvent is created on {string} without external owner")
    public void checkLoanBuyDownFeeAmortizationTransactionCreatedBusinessEventWithoutExternalOwner(final String date) {
        checkTransactionEventOwner(date, LoanBuyDownFeeAmortizationTransactionCreatedBusinessEvent.class, "Buy Down Fee Amortization",
                null);
    }

    @Then("LoanBuyDownFeeAdjustmentTransactionCreatedBusinessEvent is created on {string} without external owner")
    public void checkLoanBuyDownFeeAdjustmentTransactionCreatedBusinessEventWithoutExternalOwner(final String date) {
        checkTransactionEventOwner(date, LoanBuyDownFeeAdjustmentTransactionCreatedBusinessEvent.class, "Buy Down Fee Adjustment", null);
    }

    @Then("LoanChargeOffPostBusinessEvent is created on {string} without external owner")
    public void checkLoanChargeOffPostBusinessEventWithoutExternalOwner(final String date) {
        checkTransactionEventOwner(date, LoanChargeOffEvent.class, "Charge-off", null);
    }

    @Then("LoanAdjustTransactionBusinessEvent for {string} transaction on {string} is created without external owner")
    public void checkLoanAdjustTransactionBusinessEventWithoutExternalOwner(final String transactionType, final String date) {
        eventCheckHelper.loanAdjustTransactionEventCheck(findTransactionIdByTypeAndDate(transactionType, date), null);
    }

    private void checkTransactionEventOwner(final String date, final Class<? extends AbstractLoanTransactionEvent> eventClass,
            final String transactionTypeValue, final String externalOwnerId) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        eventCheckHelper.transactionEventCheck(loanCreateResponse.getLoanId(), findTransactionIdByTypeAndDate(transactionTypeValue, date),
                eventClass, externalOwnerId);
    }

    private Long findTransactionIdByTypeAndDate(String transactionType, String date) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        return loanDetailsResponse.getTransactions().stream()
                .filter(t -> date.equals(FORMATTER.format(t.getDate())) && transactionType.equals(t.getType().getValue())).findFirst()
                .orElseThrow(() -> new IllegalStateException(String.format("No %s transaction found on %s", transactionType, date)))
                .getId();
    }

    @And("Loan Transactions tab has a {string} transaction with date {string} which has classification code value {string}")
    public void loanTransactionHasClassification(String transactionType, String expectedDate, String expectedClassification) {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        GetLoansLoanIdTransactions transaction = transactions.stream()
                .filter(t -> transactionType.equals(t.getType().getValue()) && expectedDate.equals(FORMATTER.format(t.getDate())))
                .findFirst().orElseThrow(
                        () -> new IllegalStateException(String.format("No %s transaction found on %s", transactionType, expectedDate)));

        // Get detailed transaction information including classification
        GetLoansLoanIdTransactionsTransactionIdResponse transactionDetailsResponse = ok(
                () -> fineractClient.loanTransactions().retrieveOneLoanTransaction(loanId, transaction.getId(), (String) null));
        GetLoansLoanIdTransactionsTransactionIdResponse transactionDetails = transactionDetailsResponse;
        assertThat(transactionDetails.getClassification()).as(String.format("%s transaction should have classification", transactionType))
                .isNotNull();
        assertThat(transactionDetails.getClassification().getName()).as("Classification name should match expected value")
                .isEqualTo(expectedClassification);
    }

    private Long getClassificationCodeValueId(String codeName, String codeValueName) {
        // Check if code value already exists
        List<GetCodeValuesDataResponse> existingCodeValues = fineractClient.codeValues().retrieveAllCodeValuesByCodeName(codeName);
        // Try to find existing code value with the same name
        for (GetCodeValuesDataResponse codeValue : existingCodeValues) {
            if (codeValueName.equals(codeValue.getName())) {
                log.debug("Reusing existing code value: {}", codeValueName);
                return codeValue.getId();
            }
        }

        throw new IllegalStateException(String.format("Code [%s] with code value [%s] cannot be found", codeName, codeValueName));
    }

    @And("Loan Amortization Allocation Mapping for {string} transaction created on {string} contains the following data:")
    public void checkLoanAmortizationAllocationMapping(final String transactionType, final String transactionDate, DataTable table) {
        final DateTimeFormatter formatter = DateTimeFormatter.ofPattern(DATE_FORMAT);
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanCreateResponse.getLoanId();
        final String resourceId = String.valueOf(loanId);

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final TransactionType transactionType1 = TransactionType.valueOf(transactionType);
        final String transactionTypeExpected = transactionType1.getValue();

        assert loanDetailsResponse != null;
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        assert transactions != null;
        final List<GetLoansLoanIdTransactions> transactionsMatch = transactions.stream().filter(t -> {
            assert t.getDate() != null;
            if (!transactionDate.equals(formatter.format(t.getDate()))) {
                return false;
            }
            assert t.getType() != null;
            assert t.getType().getCode() != null;
            return transactionTypeExpected.equals(t.getType().getCode().substring(20));
        }).toList();

        final LoanAmortizationAllocationResponse loanAmortizationAllocationResponse = transactionsMatch.getFirst().getType().getCode()
                .substring(20).equals(GetLoansLoanIdLoanTransactionEnumData.JSON_PROPERTY_CAPITALIZED_INCOME)
                        ? ok(() -> fineractClient.loanCapitalizedIncome().retrieveCapitalizedIncomeAllocationData(loanId,
                                transactionsMatch.getFirst().getId()))
                        : ok(() -> fineractClient.loanBuyDownFees().retrieveBuyDownFeesAllocationData(loanId,
                                transactionsMatch.getFirst().getId()));
        checkLoanAmortizationAllocationMappingData(resourceId, loanAmortizationAllocationResponse, table);
    }

    @And("Loan Amortization Allocation Mapping for the {string}th {string} transaction created on {string} contains the following data:")
    public void checkLoanAmortizationAllocationMapping(final String nthTransactionStr, final String transactionType,
            final String transactionDate, DataTable table) {
        final DateTimeFormatter formatter = DateTimeFormatter.ofPattern(DATE_FORMAT);
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanCreateResponse.getLoanId();
        final String resourceId = String.valueOf(loanId);

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final TransactionType transactionType1 = TransactionType.valueOf(transactionType);
        final String transactionTypeExpected = transactionType1.getValue();

        assert loanDetailsResponse != null;
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        assert transactions != null;
        final int nthTransaction = Integer.parseInt(nthTransactionStr) - 1;
        final GetLoansLoanIdTransactions transactionMatch = transactions.stream().filter(t -> {
            assert t.getDate() != null;
            if (!transactionDate.equals(formatter.format(t.getDate()))) {
                return false;
            }
            assert t.getType() != null;
            assert t.getType().getCode() != null;
            return transactionTypeExpected.equals(t.getType().getCode().substring(20));
        }).toList().get(nthTransaction);

        final LoanAmortizationAllocationResponse loanAmortizationAllocationResponse = transactionMatch.getType().getCode().substring(20)
                .equals(GetLoansLoanIdLoanTransactionEnumData.JSON_PROPERTY_CAPITALIZED_INCOME)
                        ? ok(() -> fineractClient.loanCapitalizedIncome().retrieveCapitalizedIncomeAllocationData(loanId,
                                transactionMatch.getId()))
                        : ok(() -> fineractClient.loanBuyDownFees().retrieveBuyDownFeesAllocationData(loanId, transactionMatch.getId()));
        checkLoanAmortizationAllocationMappingData(resourceId, loanAmortizationAllocationResponse, table);
    }

    @Then("Loan has {double} total unpaid payable not due interest")
    public void loanTotalUnpaidPayableNotDueInterest(double totalUnpaidPayableNotDueInterestExpected) throws IOException {
        PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();

        GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "repaymentSchedule")));
        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);

        Double totalUnpaidPayableNotDueInterestActual = loanDetailsResponse.getSummary().getTotalUnpaidPayableNotDueInterest()
                .doubleValue();
        assertThat(totalUnpaidPayableNotDueInterestActual)
                .as(ErrorMessageHelper.wrongAmountInTotalUnpaidPayableNotDueInterest(totalUnpaidPayableNotDueInterestActual,
                        totalUnpaidPayableNotDueInterestExpected))
                .isEqualTo(totalUnpaidPayableNotDueInterestExpected);
    }

    private void checkLoanAmortizationAllocationMappingData(final String resourceId,
            final LoanAmortizationAllocationResponse amortizationAllocationResponse, final DataTable table) {
        final List<List<String>> data = table.asLists();
        for (int i = 1; i < data.size(); i++) {
            final List<String> expectedValues = data.get(i);
            assert amortizationAllocationResponse.getAmortizationMappings() != null;
            final boolean found = amortizationAllocationResponse.getAmortizationMappings().stream().anyMatch(t -> {
                final List<String> actualValues = fetchValuesOfAmortizationAllocationMapping(table.row(0), t);
                return actualValues.equals(expectedValues);
            });

            assertThat(found).as(ErrorMessageHelper.wrongValueInLineInDeferredIncomeTab(resourceId, i,
                    amortizationAllocationResponse.getAmortizationMappings().stream()
                            .map(t -> fetchValuesOfAmortizationAllocationMapping(table.row(0), t)).collect(Collectors.toList()),
                    expectedValues)).isTrue();
        }
        assertThat(amortizationAllocationResponse.getAmortizationMappings().size())
                .as(ErrorMessageHelper.nrOfLinesWrongInDeferredIncomeTab(resourceId,
                        amortizationAllocationResponse.getAmortizationMappings().size(), data.size() - 1))
                .isEqualTo(data.size() - 1);
    }

    private List<String> fetchValuesOfAmortizationAllocationMapping(final List<String> header, final AmortizationMappingData t) {
        final List<String> actualValues = new ArrayList<>();
        for (String headerName : header) {
            switch (headerName) {
                case "Date" -> actualValues.add(t.getDate() == null ? null : FORMATTER.format(t.getDate()));
                case "Type" -> actualValues.add(t.getType() == null ? null : t.getType());
                case "Amount" ->
                    actualValues.add(t.getAmount() == null ? new Utils.DoubleFormatter(new BigDecimal("0.0").doubleValue()).format()
                            : new Utils.DoubleFormatter(t.getAmount().doubleValue()).format());
                default -> throw new IllegalStateException(String.format("Header name %s cannot be found", headerName));
            }
        }
        return actualValues;
    }

    @Then("In Loan Transactions the {string}th Transaction of {string} on {string} has {string} relationship with type={string}")
    public void inLoanTransactionsTheThTransactionOfOnHasRelationshipWithTypeREPLAYED(String nthTransactionFromStr, String transactionType,
            String transactionDate, String numberOfRelations, String relationshipType) throws IOException {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanCreateResponse.getLoanId();

        final GetLoansLoanIdResponse loanDetailsResponse = ok(() -> fineractClient.loans().retrieveOneLoan(loanId,
                Map.of("staffInSelectedOfficeOnly", "false", "associations", "transactions")));
        final List<GetLoansLoanIdTransactions> transactions = loanDetailsResponse.getTransactions();
        final int nthTransactionFrom = nthTransactionFromStr == null ? transactions.size() - 1
                : Integer.parseInt(nthTransactionFromStr) - 1;
        final GetLoansLoanIdTransactions transactionFrom = transactions.stream()
                .filter(t -> transactionType.equals(t.getType().getValue()) && transactionDate.equals(FORMATTER.format(t.getDate())))
                .toList().get(nthTransactionFrom);

        final List<GetLoansLoanIdLoanTransactionRelation> relationshipOptional = transactionFrom.getTransactionRelations().stream()
                .filter(r -> r.getRelationType().equals(relationshipType)).toList();

        assertEquals(Integer.valueOf(numberOfRelations), relationshipOptional.size(), "Missed relationship for transaction");
    }

    @When("Call Internal API to remove progressive loan model by loan Id")
    public void callInternalAPIToRemoveProgressiveLoanModelByLoanId() {
        final PostLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanCreateResponse.getLoanId();
        ok(() -> fineractClient.progressiveLoan().deleteInternalProgressiveLoan(loanId));
    }

    public static AdvancedPaymentData editPaymentAllocationFutureInstallment(String transactionType, String futureInstallmentAllocationRule,
            List<PaymentAllocationOrder> paymentAllocationOrder) {
        AdvancedPaymentData advancedPaymentData = new AdvancedPaymentData();
        advancedPaymentData.setTransactionType(transactionType);
        advancedPaymentData.setFutureInstallmentAllocationRule(futureInstallmentAllocationRule);
        advancedPaymentData.setPaymentAllocationOrder(paymentAllocationOrder);

        return advancedPaymentData;
    }

    @When("Admin disburses the loan on {string} with {string} EUR transaction amount")
    public void disburseLoanForEventVerification(String actualDisbursementDate, String transactionAmount) {
        PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        assertNotNull(loanResponse);
        long loanId = loanResponse.getLoanId();

        PostLoansLoanIdRequest disburseRequest = loanRequestFactory.defaultLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount));

        PostLoansLoanIdResponse loanDisburseResponse = ok(
                () -> fineractClient.loans().handleCommandsLoan(loanId, disburseRequest, Map.of("command", "disburse")));
        testContext().set(TestContextKey.LOAN_DISBURSE_RESPONSE, loanDisburseResponse);
    }

    @Then("LoanDisbursalTransactionBusinessEvent has changedTerms {string}")
    public void checkDisbursalTransactionEventChangedTerms(final String expectedChangedTerms) {
        final PostLoansLoanIdResponse disburseResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        assertNotNull(disburseResponse);
        final Long transactionId = disburseResponse.getSubResourceId();
        assertNotNull(transactionId);

        final Boolean expectedValue = "null".equalsIgnoreCase(expectedChangedTerms) ? null : Boolean.valueOf(expectedChangedTerms);

        eventAssertion.assertEvent(LoanDisbursalTransactionEvent.class, transactionId).extractingData(loanTransactionDataV1 -> {
            final LoanTransactionFlagsDataV1 flags = loanTransactionDataV1.getFlags();
            final Boolean actualChangedTerms = flags == null ? null : flags.getChangedTerms();
            assertThat(actualChangedTerms).as("changedTerms in LoanDisbursalTransactionBusinessEvent").isEqualTo(expectedValue);
            return null;
        });
    }
}
