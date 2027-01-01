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
import static org.apache.fineract.test.data.LoanStatus.ACTIVE;
import static org.apache.fineract.test.data.LoanStatus.APPROVED;
import static org.apache.fineract.test.data.LoanStatus.SUBMITTED_AND_PENDING_APPROVAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.base.CaseFormat;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.JournalEntriesApi;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.CommandProcessingResult;
import org.apache.fineract.client.models.DeleteWorkingCapitalLoansLoanIdResponse;
import org.apache.fineract.client.models.ExecuteWorkingCapitalLoanTransactionCommandRequest;
import org.apache.fineract.client.models.ExecuteWorkingCapitalLoanTransactionCommandResponse;
import org.apache.fineract.client.models.GetBalance;
import org.apache.fineract.client.models.GetCodeValuesDataResponse;
import org.apache.fineract.client.models.GetDisbursementDetail;
import org.apache.fineract.client.models.GetJournalEntriesTransactionIdResponse;
import org.apache.fineract.client.models.GetOfficesResponse;
import org.apache.fineract.client.models.GetWorkingCapitalCreditAllocation;
import org.apache.fineract.client.models.GetWorkingCapitalLoanChargePaidByData;
import org.apache.fineract.client.models.GetWorkingCapitalLoanProductsProductIdResponse;
import org.apache.fineract.client.models.GetWorkingCapitalLoanTransactionIdResponse;
import org.apache.fineract.client.models.GetWorkingCapitalLoanTransactionsResponse;
import org.apache.fineract.client.models.GetWorkingCapitalLoansLoanIdResponse;
import org.apache.fineract.client.models.GetWorkingCapitalLoansPagedResponse;
import org.apache.fineract.client.models.GetWorkingCapitalLoansTemplateResponse;
import org.apache.fineract.client.models.JournalEntryTransactionItem;
import org.apache.fineract.client.models.LoanTransactionEnumData;
import org.apache.fineract.client.models.MarkWorkingCapitalLoanAsFraudRequest;
import org.apache.fineract.client.models.PostAllowAttributeOverrides;
import org.apache.fineract.client.models.PostClientsRequest;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostCodeValueDataResponse;
import org.apache.fineract.client.models.PostCodeValuesDataRequest;
import org.apache.fineract.client.models.PostOfficesResponse;
import org.apache.fineract.client.models.PostWorkingCapitalCreditAllocation;
import org.apache.fineract.client.models.PostWorkingCapitalLoanProductsRequest;
import org.apache.fineract.client.models.PostWorkingCapitalLoanProductsResponse;
import org.apache.fineract.client.models.PostWorkingCapitalLoanTransactionsPaymentDetailRequest;
import org.apache.fineract.client.models.PostWorkingCapitalLoanTransactionsRequest;
import org.apache.fineract.client.models.PostWorkingCapitalLoanTransactionsResponse;
import org.apache.fineract.client.models.PostWorkingCapitalLoansDataTable;
import org.apache.fineract.client.models.PostWorkingCapitalLoansLoanIdDisbursementPaymentDetails;
import org.apache.fineract.client.models.PostWorkingCapitalLoansLoanIdRequest;
import org.apache.fineract.client.models.PostWorkingCapitalLoansLoanIdResponse;
import org.apache.fineract.client.models.PostWorkingCapitalLoansRequest;
import org.apache.fineract.client.models.PostWorkingCapitalLoansResponse;
import org.apache.fineract.client.models.ProjectedAmortizationScheduleData;
import org.apache.fineract.client.models.ProjectedAmortizationSchedulePaymentData;
import org.apache.fineract.client.models.PutWorkingCapitalLoanProductsProductIdRequest;
import org.apache.fineract.client.models.PutWorkingCapitalLoansLoanIdRateRequest;
import org.apache.fineract.client.models.PutWorkingCapitalLoansLoanIdRequest;
import org.apache.fineract.client.models.PutWorkingCapitalLoansLoanIdResponse;
import org.apache.fineract.client.models.WorkingCapitalCreditAllocationOrder;
import org.apache.fineract.client.models.WorkingCapitalLoanPeriodPaymentRateChangeData;
import org.apache.fineract.client.models.WorkingCapitalLoanTransactionTemplateResponse;
import org.apache.fineract.test.api.FineractClientConfiguration;
import org.apache.fineract.test.data.FundId;
import org.apache.fineract.test.data.LoanStatus;
import org.apache.fineract.test.data.TransactionType;
import org.apache.fineract.test.data.accounttype.AccountTypeResolver;
import org.apache.fineract.test.data.accounttype.DefaultAccountType;
import org.apache.fineract.test.data.codevalue.CodeNames;
import org.apache.fineract.test.data.codevalue.CodeValue;
import org.apache.fineract.test.data.codevalue.CodeValueResolver;
import org.apache.fineract.test.data.codevalue.DefaultCodeValue;
import org.apache.fineract.test.data.delinquency.DelinquencyBucketResolver;
import org.apache.fineract.test.data.paymenttype.DefaultPaymentType;
import org.apache.fineract.test.data.paymenttype.PaymentTypeResolver;
import org.apache.fineract.test.data.workingcapitalproduct.DefaultWorkingCapitalLoanProduct;
import org.apache.fineract.test.data.workingcapitalproduct.WorkingCapitalLoanProductResolver;
import org.apache.fineract.test.factory.ClientRequestFactory;
import org.apache.fineract.test.factory.WorkingCapitalLoanRequestFactory;
import org.apache.fineract.test.factory.WorkingCapitalRequestFactory;
import org.apache.fineract.test.helper.BusinessDateHelper;
import org.apache.fineract.test.helper.CodeHelper;
import org.apache.fineract.test.helper.ErrorMessageHelper;
import org.apache.fineract.test.helper.PageReader;
import org.apache.fineract.test.helper.Utils;
import org.apache.fineract.test.helper.WorkingCapitalScheduleMatcher;
import org.apache.fineract.test.helper.WorkingCapitalTenantDateHelper;
import org.apache.fineract.test.messaging.event.EventCheckHelper;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.stepdef.common.JournalEntriesStepDef;
import org.apache.fineract.test.stepdef.datatable.DatatablesStepDef;
import org.apache.fineract.test.support.TestContextKey;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Assertions;

@Slf4j
@RequiredArgsConstructor
public class WorkingCapitalLoanAccountStepDef extends AbstractStepDef {

    private static final String PREPARED_DATATABLE_ENTRIES = "PreparedWorkingCapitalDatatableEntries";

    private static final String DATE_FORMAT = "dd MMMM yyyy";
    private static final String WC_LAST_EXTERNAL_ID_ADJUST_RESPONSE = "wcLastExternalIdAdjustResponse";
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern(DATE_FORMAT);
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern(DATE_FORMAT);
    private static final Long NON_EXISTENT_LOAN_ID = 999_999_999L;
    private static final String WC_DISBURSE_CLASSIFICATION_ID = "wcDisburseClassificationId";
    private static final String WC_DISBURSE_CLASSIFICATION_CODE_NAME = "working_capital_loan_disbursement_classification";
    private static final String WC_CBR_CLASSIFICATION_CODE_NAME = "working_capital_loan_credit_balance_refund_classification";
    private static final String WC_CBR_TEMPLATE_RESPONSE = "wcCbrTemplateResponse";
    private static final String WC_CBR_JOURNAL_ENTRIES_BEFORE = "wcCbrJournalEntriesBefore";
    private static final String WC_CBR_JOURNAL_ENTRIES_AFTER = "wcCbrJournalEntriesAfter";
    private static final String WC_LAST_TRANSACTION_TYPE = "wcLastTransactionType";
    private static final String WC_LAST_TRANSACTION_DATE = "wcLastTransactionDate";
    private static final String WC_LAST_TRANSACTION_AMOUNT = "wcLastTransactionAmount";
    private static final String WC_STORED_DISBURSEMENT_TRANSACTION_ID = "wcStoredDisbursementTransactionId";
    private static final String WC_STORED_DISBURSEMENT_TRANSACTION_EXTERNAL_ID = "wcStoredDisbursementTransactionExternalId";
    private static final long NON_EXISTENT_TRANSACTION_ID = 999_999_999L;
    private static final String NON_EXISTENT_TRANSACTION_EXTERNAL_ID = "NonExistentTransactionExtId";
    private static final int ACCOUNT_NUMBER_COLLISION_ATTEMPTS = 3;
    // The loan steps use this name for the product that the chargeback credit allocation step of the scenario creates
    private static final String WCLP_CHARGEBACK = "WCLP_CHARGEBACK";
    private static final String CHARGEBACK = "CHARGEBACK";

    private final FineractFeignClient fineractClient;
    private final WorkingCapitalLoanProductResolver workingCapitalLoanProductResolver;
    private final WorkingCapitalLoanRequestFactory workingCapitalLoanRequestFactory;
    private final WorkingCapitalRequestFactory workingCapitalProductRequestFactory;
    private final CodeHelper codeHelper;
    private final EventCheckHelper eventCheckHelper;
    private final PaymentTypeResolver paymentTypeResolver;
    private final BusinessDateHelper businessDateHelper;
    private final WorkingCapitalTenantDateHelper workingCapitalTenantDateHelper;
    private final JournalEntriesStepDef journalEntriesStepDef;
    private final ClientRequestFactory clientRequestFactory;
    private final CodeValueResolver codeValueResolver;
    private final FineractClientConfiguration fineractClientConfiguration;
    private final DelinquencyBucketResolver delinquencyBucketResolver;
    private final AccountTypeResolver accountTypeResolver;

    @Given("Admin creates a client with random data and creates-approves-disburses a working capital loan with the following data:")
    public void createClientAndDisburseWorkingCapitalLoanWithData(final DataTable table) {
        final List<List<String>> data = table.asLists();
        final List<String> loanData = data.get(1);

        // Extract data needed for approval/disbursement
        final String submittedOnDate = loanData.get(1);
        final String expectedDisbursementDate = loanData.get(2);
        final String principalAmount = loanData.get(3);
        final String discountAmount = loanData.get(6);

        // Create client with random data
        final PostClientsRequest clientsRequest = clientRequestFactory.defaultClientCreationRequest();
        final PostClientsResponse clientResponse = ok(() -> fineractClient.clients().createClient(clientsRequest));
        Assertions.assertNotNull(clientResponse);
        Assertions.assertNotNull(clientResponse.getClientId());
        testContext().set(TestContextKey.CLIENT_CREATE_RESPONSE, clientResponse);

        // Create working capital loan using existing helper
        createWorkingCapitalLoanAccount(loanData);

        // Approve loan using existing helper method
        final PostWorkingCapitalLoansLoanIdRequest approveRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanApproveRequest()//
                .approvedOnDate(submittedOnDate)//
                .approvedLoanAmount(new BigDecimal(principalAmount))//
                .expectedDisbursementDate(expectedDisbursementDate);
        executeStateTransition("approve", approveRequest, TestContextKey.LOAN_APPROVAL_RESPONSE, false);

        // Disburse loan using existing helper method
        final PostWorkingCapitalLoansLoanIdRequest disburseRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanDisburseRequest()//
                .actualDisbursementDate(submittedOnDate)//
                .transactionAmount(new BigDecimal(principalAmount));
        if (new BigDecimal(discountAmount).compareTo(new BigDecimal(0)) > 0) {
            disburseRequest.discountAmount(new BigDecimal(discountAmount));
        }
        executeStateTransition("disburse", disburseRequest, TestContextKey.LOAN_DISBURSE_RESPONSE, false);

        // Verify loan is ACTIVE
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoansLoanIdResponse loanDetails = ok(
                () -> fineractClient.workingCapitalLoans().retrieveWorkingCapitalLoanById(loanId));
        Assertions.assertNotNull(loanDetails);
        Assertions.assertEquals(300, loanDetails.getStatus().getId(), "Loan should be ACTIVE");
    }

    @When("Admin creates a working capital loan with the following data:")
    public void createWorkingCapitalLoan(final DataTable table) {
        final List<List<String>> data = table.asLists();
        createWorkingCapitalLoanAccount(data.get(1));
    }

    @When("Admin creates a working capital loan with datatable entry value {string} in column {string} and the following data:")
    public void createWorkingCapitalLoanWithDatatableEntry(final String value, final String columnName, final DataTable table) {
        final List<String> loanData = table.asLists().get(1);
        final Long clientId = extractClientId();
        final Long loanProductId = resolveLoanProductId(loanData.getFirst());
        final PostWorkingCapitalLoansRequest loansRequest = buildCreateLoanRequest(clientId, loanProductId, loanData);

        final String datatableName = testContext().get(DatatablesStepDef.DATATABLE_NAME);
        final Object parsedValue;
        try {
            parsedValue = Integer.parseInt(value);
        } catch (final NumberFormatException ex) {
            throw new IllegalArgumentException("Datatable entry value must be numeric for this step, got: " + value, ex);
        }
        loansRequest.datatables(List.of(new PostWorkingCapitalLoansDataTable().registeredTableName(datatableName)
                .data(Map.of("locale", "en", columnName, parsedValue))));
        testContext().set(TestContextKey.LOAN_CREATE_REQUEST, loansRequest);

        final PostWorkingCapitalLoansResponse response = ok(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_CREATE_RESPONSE, response);
        trackLoanIdIfEnabled(response.getLoanId());
        log.info("Working Capital Loan created with inline datatable entry, Loan ID: {}", response.getLoanId());
    }

    @Then("Creating a working capital loan without datatables is rejected because the CREATE datatable entry is required with the following data:")
    public void createWorkingCapitalLoanWithoutDatatablesRejectedForMandatoryCheck(final DataTable table) {
        submitLoanExpectingMandatoryDatatableEntryError(buildCreateLoanRequest(table));
    }

    @Given("The following datatable entries are prepared for the working capital loan creation request:")
    public void prepareDatatableEntriesForLoanCreation(final DataTable table) {
        final String datatableName = testContext().get(DatatablesStepDef.DATATABLE_NAME);
        final List<Map<String, Object>> rows = table.asMaps().stream().map(WorkingCapitalLoanAccountStepDef::datatableEntryData).toList();
        testContext().set(PREPARED_DATATABLE_ENTRIES, new PreparedDatatableEntries(datatableName, rows));
    }

    @Given("The prepared datatable entries are addressed to datatable {string}")
    public void prepareDatatableEntriesTargetTable(final String registeredTableName) {
        testContext().set(PREPARED_DATATABLE_ENTRIES, preparedDatatableEntries().addressedTo(registeredTableName));
    }

    @When("Admin creates a working capital loan with the prepared datatable entries and the following data:")
    public void createWorkingCapitalLoanWithPreparedDatatableEntries(final DataTable table) {
        final PostWorkingCapitalLoansRequest loansRequest = buildCreateLoanRequestWithPreparedDatatables(table);
        final PostWorkingCapitalLoansResponse response = ok(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_CREATE_RESPONSE, response);
        trackLoanIdIfEnabled(response.getLoanId());
        log.info("Working Capital Loan created with {} prepared datatable entries, Loan ID: {}", loansRequest.getDatatables().size(),
                response.getLoanId());
    }

    @Then("Creating a working capital loan with the prepared datatable entries is rejected with HTTP {int} and error {string} with the following data:")
    public void createWorkingCapitalLoanWithPreparedDatatableEntriesRejected(final int expectedStatus, final String expectedError,
            final DataTable table) {
        submitLoanExpectingFailure(buildCreateLoanRequestWithPreparedDatatables(table), expectedStatus, expectedError);
    }

    @Then("Creating a working capital loan with the prepared datatable entries is rejected because the CREATE datatable entry is required with the following data:")
    public void createWorkingCapitalLoanWithPreparedDatatableEntriesRejectedForMandatoryCheck(final DataTable table) {
        submitLoanExpectingMandatoryDatatableEntryError(buildCreateLoanRequestWithPreparedDatatables(table));
    }

    @Then("Creating a working capital loan whose generated account number is already used is rejected with the following data:")
    public void createWorkingCapitalLoanWithUsedGeneratedAccountNumberRejected(final DataTable table) {
        final int accountNumberLength = retrieveLoanDetails(getCreatedLoanId()).getAccountNo().length();
        assertNextGeneratedAccountNumberCollision(table, accountNumberLength, getCreatedLoanId(), ACCOUNT_NUMBER_COLLISION_ATTEMPTS);
    }

    private void assertNextGeneratedAccountNumberCollision(final DataTable table, final int accountNumberLength, final long lastLoanId,
            final int attemptsLeft) {
        final String nextGeneratedAccountNumber = StringUtils.leftPad(String.valueOf(lastLoanId + 2), accountNumberLength, '0');
        createWorkingCapitalLoanAccount(buildCreateLoanRequest(table).accountNo(nextGeneratedAccountNumber));
        final PostWorkingCapitalLoansRequest loansRequest = buildCreateLoanRequest(table);
        final Long createdLoanId;
        try {
            createdLoanId = ok(() -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest)).getLoanId();
        } catch (final CallFailedRuntimeException exception) {
            assertHttpStatus(exception, 403);
            assertThat(exception.getUserMessageGlobalisationCode()).isEqualTo(ErrorMessageHelper.WC_LOAN_DUPLICATE_ACCOUNT_NO_CODE);
            assertThat(exception.getResponseBody()).as("Duplicate account number error names the generated account number")
                    .contains(nextGeneratedAccountNumber);
            return;
        }
        trackLoanIdIfEnabled(createdLoanId);
        if (attemptsLeft > 1) {
            assertNextGeneratedAccountNumberCollision(table, accountNumberLength, createdLoanId, attemptsLeft - 1);
        } else {
            Assertions.fail(
                    "Loan %d did not get account number %s and no attempts are left".formatted(createdLoanId, nextGeneratedAccountNumber));
        }
    }

    @When("Admin creates a working capital loan with a unique explicit account number and the following data:")
    public void createWorkingCapitalLoanWithUniqueExplicitAccountNumber(final DataTable table) {
        final String accountNo = uniqueExplicitAccountNumber();
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_EXPLICIT_ACCOUNT_NUMBER, accountNo);
        createWorkingCapitalLoanAccount(buildCreateLoanRequest(table).accountNo(accountNo));
    }

    @When("Admin creates a working capital loan with {string} account number and the following data:")
    public void createWorkingCapitalLoanWithAccountNumber(final String accountNo, final DataTable table) {
        createWorkingCapitalLoanAccount(buildCreateLoanRequest(table).accountNo(accountNo));
    }

    @Then("Working capital loan account has the stored explicit account number")
    public void verifyWorkingCapitalLoanHasStoredExplicitAccountNumber() {
        final String expectedAccountNo = testContext().get(TestContextKey.WORKING_CAPITAL_LOAN_EXPLICIT_ACCOUNT_NUMBER);
        assertThat(retrieveLoanDetails(getCreatedLoanId()).getAccountNo()).as("accountNo").isEqualTo(expectedAccountNo);
    }

    @Then("Working capital loan account number is the loan id left-padded to {int} digits")
    public void verifyWorkingCapitalLoanHasGeneratedAccountNumber(final int length) {
        final Long loanId = getCreatedLoanId();
        assertThat(retrieveLoanDetails(loanId).getAccountNo()).as("accountNo")
                .isEqualTo(StringUtils.leftPad(String.valueOf(loanId), length, '0'));
    }

    @Then("Creating a working capital loan with the stored explicit account number is rejected because the account number is already used with the following data:")
    public void createWorkingCapitalLoanWithStoredExplicitAccountNumberRejected(final DataTable table) {
        final String accountNo = testContext().get(TestContextKey.WORKING_CAPITAL_LOAN_EXPLICIT_ACCOUNT_NUMBER);
        final PostWorkingCapitalLoansRequest loansRequest = buildCreateLoanRequest(table).accountNo(accountNo);
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        assertAccountNumberAlreadyUsed(exception);
    }

    @When("Admin updates the working capital loan account number to a new unique value")
    public void modifyWorkingCapitalLoanAccountNumberToUniqueValue() {
        final String accountNo = uniqueExplicitAccountNumber();
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .accountNo(accountNo);
        ok(() -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_EXPLICIT_ACCOUNT_NUMBER, accountNo);
    }

    @Then("Updating the working capital loan account number to the stored explicit account number is rejected because the account number is already used")
    public void modifyWorkingCapitalLoanAccountNumberToStoredExplicitRejected() {
        final String accountNo = testContext().get(TestContextKey.WORKING_CAPITAL_LOAN_EXPLICIT_ACCOUNT_NUMBER);
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .accountNo(accountNo);
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        assertAccountNumberAlreadyUsed(exception);
    }

    /**
     * Validator pre-check (GeneralPlatformDomainRuleException): the specific code sits in errors[0], the top level is
     * generic.
     */
    private void assertAccountNumberAlreadyUsed(final CallFailedRuntimeException exception) {
        assertHttpStatus(exception, 403);
        assertThat(exception.getDeveloperMessage()).as("developerMessage")
                .contains(ErrorMessageHelper.WC_LOAN_ACCOUNT_NO_ALREADY_USED_MESSAGE);
    }

    private static String uniqueExplicitAccountNumber() {
        return "WCL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    /** Datatable entries collected from a Gherkin table; one row per entry, header = datatable column names. */
    private record PreparedDatatableEntries(String registeredTableName, List<Map<String, Object>> rows) {

        PreparedDatatableEntries addressedTo(final String otherRegisteredTableName) {
            return new PreparedDatatableEntries(otherRegisteredTableName, rows);
        }
    }

    private static Map<String, Object> datatableEntryData(final Map<String, String> cells) {
        final Map<String, Object> data = new HashMap<>(cells);
        data.put("locale", WorkingCapitalLoanRequestFactory.DEFAULT_LOCALE);
        data.put("dateFormat", DATE_FORMAT);
        return data;
    }

    private PreparedDatatableEntries preparedDatatableEntries() {
        final PreparedDatatableEntries prepared = testContext().get(PREPARED_DATATABLE_ENTRIES);
        assertThat(prepared).as("Prepared datatable entries in test context").isNotNull();
        return prepared;
    }

    private PostWorkingCapitalLoansRequest buildCreateLoanRequest(final DataTable table) {
        final List<String> loanData = table.asLists().get(1);
        final Long clientId = extractClientId();
        final Long loanProductId = resolveLoanProductId(loanData.getFirst());
        return buildCreateLoanRequest(clientId, loanProductId, loanData);
    }

    private PostWorkingCapitalLoansRequest buildCreateLoanRequestWithPreparedDatatables(final DataTable table) {
        final PreparedDatatableEntries prepared = preparedDatatableEntries();
        final PostWorkingCapitalLoansRequest loansRequest = buildCreateLoanRequest(table);
        loansRequest.datatables(prepared.rows().stream()
                .map(data -> new PostWorkingCapitalLoansDataTable().registeredTableName(prepared.registeredTableName()).data(data))
                .toList());
        testContext().set(TestContextKey.LOAN_CREATE_REQUEST, loansRequest);
        return loansRequest;
    }

    private void submitLoanExpectingMandatoryDatatableEntryError(final PostWorkingCapitalLoansRequest loansRequest) {
        final String requiredDatatable = testContext().get(DatatablesStepDef.ENTITY_DATATABLE_CHECK_DATATABLE_NAME);
        assertThat(requiredDatatable).as("Datatable name of the registered entity datatable check").isNotNull();
        submitLoanExpectingFailure(loansRequest, 403, "error.msg.entry.required.in.datatable.[%s]".formatted(requiredDatatable));
    }

    private void submitLoanExpectingFailure(final PostWorkingCapitalLoansRequest loansRequest, final int expectedStatus,
            final String expectedError) {
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, exception);
        assertHttpStatus(exception, expectedStatus);
        assertValidationError(exception, expectedError);
    }

    @When("Admin creates a working capital loan with fund and the following data:")
    public void createWorkingCapitalLoanWithFund(final DataTable table) {
        final List<String> loanData = table.asLists().get(1);
        final Long clientId = extractClientId();
        final Long loanProductId = resolveLoanProductId(loanData.getFirst());
        final PostWorkingCapitalLoansRequest loansRequest = buildCreateLoanRequest(clientId, loanProductId, loanData)
                .fundId(FundId.LENDER_A.value);
        testContext().set(TestContextKey.LOAN_CREATE_REQUEST, loansRequest);

        final PostWorkingCapitalLoansResponse response = ok(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_CREATE_RESPONSE, response);
        trackLoanIdIfEnabled(response.getLoanId());
        log.info("Working Capital Loan created with fund {}, Loan ID: {}", FundId.LENDER_A.value, response.getLoanId());
    }

    @When("Admin creates a working capital loan using created product with the following data:")
    public void createWorkingCapitalLoanUsingCreatedProduct(final DataTable table) {
        submitLoanUsingCreatedProduct(table, null, null);
    }

    @When("Admin creates a working capital loan with annual EIR and the following data:")
    public void createWorkingCapitalLoanWithAnnualEir(final DataTable table) {
        final List<List<String>> data = table.asLists();
        createWorkingCapitalLoanAccountAnnualEIR(data.get(1));
    }

    @When("Admin failed to create a working capital loan due to disallow delinquency bucket override with annual EIR and the following data:")
    public void createWorkingCapitalLoanWithAnnualEirFailsDueToDisallowOverride(final DataTable table) {
        final List<List<String>> data = table.asLists();
        final PostWorkingCapitalLoansRequest loansRequest = createWorkingCapitalLoanAccountAnnualEIRRequest(data.get(1));
        final Long overrideDelinquencyBucketId = testContext().get(TestContextKey.DELINQUENCY_BUCKET_ID);
        loansRequest.delinquencyBucketId(overrideDelinquencyBucketId);

        String message = ErrorMessageHelper.overrideDisallowedByProductFailure("delinquencyBucketId");
        verifyCreateWorkingCapitalLoanAccountFailure(loansRequest, 400, message);
    }

    @When("Admin creates a working capital loan with annual EIR using created product with the following data:")
    public void createWorkingCapitalLoanWithAnnualEirUsingCreatedProduct(final DataTable table) {
        final Map<String, String> rawData = table.asMaps().getFirst();
        final Long clientId = extractClientId();
        final PostWorkingCapitalLoanProductsResponse productResponse = testContext()
                .get(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_CREATE_RESPONSE);
        final Long loanProductId = productResponse.getResourceId();

        final PostWorkingCapitalLoansRequest loansRequest = workingCapitalLoanRequestFactory
                .defaultAnnualEirWorkingCapitalLoansRequest(clientId)//
                .productId(loanProductId)//
                .submittedOnDate(rawData.get("submittedOnDate"))//
                .expectedDisbursementDate(rawData.get("expectedDisbursementDate"))//
                .principalAmount(new BigDecimal(rawData.get("principalAmount")))//
                .discount(blankToNull(rawData.get("discount")) != null ? new BigDecimal(rawData.get("discount").trim()) : null);
        if (blankToNull(rawData.get("annualEir")) != null) {
            loansRequest.annualEir(new BigDecimal(rawData.get("annualEir").trim()));
        }
        testContext().set(TestContextKey.LOAN_CREATE_REQUEST, loansRequest);

        final PostWorkingCapitalLoansResponse response = ok(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_CREATE_RESPONSE, response);
        trackLoanIdIfEnabled(response.getLoanId());
        log.info("Working Capital Loan with annual EIR created, Loan ID: {}", response.getLoanId());
    }

    @Then("Admin creates a working capital loan with annual EIR using created product with the following data expecting error:")
    public void createWorkingCapitalLoanWithAnnualEirUsingCreatedProductExpectingError(final DataTable table) {
        final Map<String, String> rawData = table.asMaps().getFirst();
        final Long clientId = extractClientId();
        final PostWorkingCapitalLoanProductsResponse productResponse = testContext()
                .get(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_CREATE_RESPONSE);
        final Long loanProductId = productResponse.getResourceId();

        // Start from the Annual EIR application shell (no TPV fields). Callers that need TPV fields for a
        // mixed-strategy
        // negative case pass them explicitly in the table.
        final PostWorkingCapitalLoansRequest loansRequest = workingCapitalLoanRequestFactory
                .defaultAnnualEirWorkingCapitalLoansRequest(clientId).productId(loanProductId)
                .submittedOnDate(rawData.get("submittedOnDate")).expectedDisbursementDate(rawData.get("expectedDisbursementDate"))
                .principalAmount(new BigDecimal(rawData.get("principalAmount")))
                .discount(blankToNull(rawData.get("discount")) != null ? new BigDecimal(rawData.get("discount").trim()) : null);
        if (blankToNull(rawData.get("annualEir")) != null) {
            loansRequest.annualEir(new BigDecimal(rawData.get("annualEir").trim()));
        }
        if (blankToNull(rawData.get("totalPaymentVolume")) != null) {
            loansRequest.totalPaymentVolume(new BigDecimal(rawData.get("totalPaymentVolume").trim()));
        }
        if (blankToNull(rawData.get("periodPaymentRate")) != null) {
            loansRequest.periodPaymentRate(new BigDecimal(rawData.get("periodPaymentRate").trim()));
        }

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, exception);

        final int expectedHttpCode = Integer.parseInt(rawData.get("httpCode"));
        final String expectedErrorMessage = rawData.get("errorMessage").trim();
        assertHttpStatus(exception, expectedHttpCode);
        assertValidationError(exception, expectedErrorMessage);
        log.info("Verified Working Capital Loan create with annual EIR failed with status {} and message: {}", expectedHttpCode,
                expectedErrorMessage);
    }

    private static String blankToNull(final String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    @When("Admin creates a working capital loan with payment amount using created product with the following data:")
    public void createWorkingCapitalLoanWithPaymentAmountUsingCreatedProduct(final DataTable table) {
        final Map<String, String> rawData = table.asMaps().getFirst();
        final PostWorkingCapitalLoansRequest loansRequest = paymentAmountLoanRequest(rawData);
        testContext().set(TestContextKey.LOAN_CREATE_REQUEST, loansRequest);

        final PostWorkingCapitalLoansResponse response = ok(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_CREATE_RESPONSE, response);
        trackLoanIdIfEnabled(response.getLoanId());
        log.info("Working Capital Loan with payment amount created, Loan ID: {}", response.getLoanId());
    }

    @Then("Admin creates a working capital loan with payment amount using created product with the following data expecting error:")
    public void createWorkingCapitalLoanWithPaymentAmountUsingCreatedProductExpectingError(final DataTable table) {
        final Map<String, String> rawData = table.asMaps().getFirst();
        // Callers that need TPV / annual EIR fields for a mixed-strategy negative case pass them explicitly in the
        // table.
        final PostWorkingCapitalLoansRequest loansRequest = paymentAmountLoanRequest(rawData);
        if (blankToNull(rawData.get("annualEir")) != null) {
            loansRequest.annualEir(new BigDecimal(rawData.get("annualEir").trim()));
        }
        if (blankToNull(rawData.get("totalPaymentVolume")) != null) {
            loansRequest.totalPaymentVolume(new BigDecimal(rawData.get("totalPaymentVolume").trim()));
        }
        if (blankToNull(rawData.get("periodPaymentRate")) != null) {
            loansRequest.periodPaymentRate(new BigDecimal(rawData.get("periodPaymentRate").trim()));
        }

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, exception);

        final int expectedHttpCode = Integer.parseInt(rawData.get("httpCode"));
        final String expectedErrorMessage = rawData.get("errorMessage").trim();
        assertHttpStatus(exception, expectedHttpCode);
        assertValidationError(exception, expectedErrorMessage);
        log.info("Verified Working Capital Loan create with payment amount failed with status {} and message: {}", expectedHttpCode,
                expectedErrorMessage);
    }

    /**
     * Payment Amount application shell (no TPV / annual EIR fields) for the product created earlier in the scenario,
     * filled from the table's dates, principal and optional discount / paymentAmount.
     */
    private PostWorkingCapitalLoansRequest paymentAmountLoanRequest(final Map<String, String> rawData) {
        final PostWorkingCapitalLoanProductsResponse productResponse = testContext()
                .get(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_CREATE_RESPONSE);
        final PostWorkingCapitalLoansRequest loansRequest = workingCapitalLoanRequestFactory
                .defaultPaymentAmountWorkingCapitalLoansRequest(extractClientId())//
                .productId(productResponse.getResourceId())//
                .submittedOnDate(rawData.get("submittedOnDate"))//
                .expectedDisbursementDate(rawData.get("expectedDisbursementDate"))//
                .principalAmount(new BigDecimal(rawData.get("principalAmount")))//
                .discount(blankToNull(rawData.get("discount")) != null ? new BigDecimal(rawData.get("discount").trim()) : null);
        if (blankToNull(rawData.get("paymentAmount")) != null) {
            loansRequest.paymentAmount(new BigDecimal(rawData.get("paymentAmount").trim()));
        }
        return loansRequest;
    }

    @When("Admin creates a working capital loan using created product with breachGraceDays {int} and the following data:")
    public void createWorkingCapitalLoanUsingCreatedProductWithBreachGraceDays(final int breachGraceDays, final DataTable table) {
        submitLoanUsingCreatedProduct(table, breachGraceDays, null);
    }

    @When("Admin creates a working capital loan using created product with breachStartType {string} and the following data:")
    public void createWorkingCapitalLoanUsingCreatedProductWithBreachStartType(final String breachStartType, final DataTable table) {
        submitLoanUsingCreatedProduct(table, null, breachStartType);
    }

    @When("Admin failed create a working capital loan with disallowed WCLP overrides using created product with breachGraceDays {int} and the following data:")
    public void createWorkingCapitalLoanUsingCreatedProductWithBreachGraceDaysFailure(final int breachGraceDays, final DataTable table) {
        final PostWorkingCapitalLoansRequest loansRequest = buildCreateLoanRequestWithBreachData(table, breachGraceDays, null);
        String errorMessage = ErrorMessageHelper.overrideDisallowedByProductFailure("breachGraceDays");
        verifyCreateWorkingCapitalLoanAccountFailure(loansRequest, 400, errorMessage);
    }

    @When("Admin failed create a working capital loan with disallowed WCLP overrides using created product with breachStartType {string} and the following data:")
    public void createWorkingCapitalLoanUsingCreatedProductWithBreachStartTypeFailure(final String breachStartType, final DataTable table) {
        final PostWorkingCapitalLoansRequest loansRequest = buildCreateLoanRequestWithBreachData(table, null, breachStartType);
        String errorMessage = ErrorMessageHelper.overrideDisallowedByProductFailure("breachStartType");
        verifyCreateWorkingCapitalLoanAccountFailure(loansRequest, 400, errorMessage);
    }

    private void submitLoanUsingCreatedProduct(final DataTable table, final Integer breachGraceDays, final String breachStartType) {
        final PostWorkingCapitalLoansRequest loansRequest = buildCreateLoanRequestWithBreachData(table, breachGraceDays, breachStartType);

        final PostWorkingCapitalLoansResponse response = ok(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_CREATE_RESPONSE, response);
        log.info("Working Capital Loan account created with dynamic product and Loan ID: {}", response.getLoanId());
    }

    public PostWorkingCapitalLoansRequest buildCreateLoanRequestWithBreachData(final DataTable table, final Integer breachGraceDays,
            final String breachStartType) {
        final Map<String, String> rawData = table.asMaps().getFirst();
        final Long clientId = extractClientId();
        final PostWorkingCapitalLoanProductsResponse productResponse = testContext()
                .get(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_CREATE_RESPONSE);
        final Long loanProductId = productResponse.getResourceId();

        final String submittedOnDate = rawData.get("submittedOnDate");
        final String expectedDisbursementDate = rawData.get("expectedDisbursementDate");
        final String principal = rawData.get("principalAmount");
        final String totalPaymentVolume = rawData.get("totalPaymentVolume");
        final String periodPaymentRate = rawData.get("periodPaymentRate");
        final String discount = rawData.get("discount");
        final String breachId = rawData.get("breachId");
        final String delinquencyBucketId = rawData.get("delinquencyBucketId");
        final String nearBreachId = rawData.get("nearBreachId");
        Long breachIdLong = null;

        final PostWorkingCapitalLoansRequest loansRequest = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId)
                .productId(loanProductId).submittedOnDate(submittedOnDate).expectedDisbursementDate(expectedDisbursementDate)
                .principalAmount(new BigDecimal(principal)).totalPaymentVolume(new BigDecimal(totalPaymentVolume))
                .periodPaymentRate(new BigDecimal(periodPaymentRate))
                .discount(discount != null && !discount.isEmpty() ? new BigDecimal(discount) : null);
        if (breachGraceDays != null) {
            loansRequest.breachGraceDays(breachGraceDays);
        }
        if (breachId != null) {
            breachIdLong = "LAST_CREATED".equals(breachId) ? testContext().get(TestContextKey.WORKING_CAPITAL_BREACH_ID)
                    : Long.parseLong(breachId);
            loansRequest.breachId(breachIdLong);
        }
        if (nearBreachId != null) {
            Long nearBreachIdLong = "LAST_CREATED".equals(nearBreachId) ? testContext().get(TestContextKey.WORKING_CAPITAL_NEAR_BREACH_ID)
                    : Long.parseLong(nearBreachId);
            loansRequest.nearBreachId(nearBreachIdLong);
            if (breachId != null) {
                loansRequest.breachId(breachIdLong);
            } else {
                loansRequest.breachId(testContext().get(TestContextKey.WORKING_CAPITAL_BREACH_ID));
            }
        }
        if (delinquencyBucketId != null) {
            Long delinquencyIdLong = "LAST_CREATED".equals(delinquencyBucketId) ? testContext().get(TestContextKey.DELINQUENCY_BUCKET_ID)
                    : Long.parseLong(delinquencyBucketId);
            loansRequest.delinquencyBucketId(delinquencyIdLong);
        }
        if (rawData.get("delinquencyGraceDays") != null) {
            loansRequest.delinquencyGraceDays(Integer.parseInt(rawData.get("delinquencyGraceDays")));
        }
        if (rawData.get("delinquencyStartType") != null) {
            loansRequest.delinquencyStartType(rawData.get("delinquencyStartType"));
        }
        if (breachStartType != null) {
            loansRequest.breachStartType(breachStartType);
        }
        if (rawData.get("repaymentEvery") != null) {
            loansRequest.repaymentEvery(Integer.parseInt(rawData.get("repaymentEvery")));
        }
        if (rawData.get("repaymentFrequencyType") != null) {
            loansRequest.repaymentFrequencyType(
                    PostWorkingCapitalLoansRequest.RepaymentFrequencyTypeEnum.valueOf(rawData.get("repaymentFrequencyType")));
        }
        testContext().set(TestContextKey.LOAN_CREATE_REQUEST, loansRequest);
        log.info("Working Capital Loan product ID pre create loan account request: {}", loanProductId);
        return loansRequest;
    }

    @Then("Working capital loan account has breachGraceDays {int}")
    public void verifyLoanBreachGraceDays(final int expectedBreachGraceDays) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().retrieveWorkingCapitalLoanById(loanId));
        assertThat(response.getBreachGraceDays()).as("breachGraceDays").isEqualTo(expectedBreachGraceDays);
    }

    @Then("Working capital loan creation was successful")
    public void verifyWorkingCapitalLoanCreationSuccess() {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);

        assertNotNull(loanResponse, "Loan creation response should not be null");
        assertNotNull(loanResponse.getLoanId(), "Loan ID should not be null");
        assertNotNull(loanResponse.getResourceId(), "Resource ID should not be null");
        assertTrue(loanResponse.getLoanId() > 0, "Loan ID should be greater than 0");

        log.info("Verified working capital loan creation was successful. Loan ID: {}", loanResponse.getLoanId());
    }

    @Then("Working capital loan account has the correct data:")
    public void verifyWorkingCapitalLoanAccountData(final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoansLoanIdResponse response = retrieveLoanDetails(loanId);

        final List<List<String>> data = table.asLists();
        final List<String> header = table.row(0);
        final List<String> expectedValues = data.get(1);

        final List<String> actualValues = fetchValuesOfWorkingCapitalLoan(header, response);

        assertThat(actualValues).as("Working capital loan data should match expected values").isEqualTo(expectedValues);

        log.info("Verified working capital loan account data for loan ID: {}", loanId);
    }

    @And("Working capital loan account has the correct period payment rate history data:")
    public void verifyWorkingCapitalLoanAccountPeriodPaymentRateHistoryData(final DataTable table)
            throws InvocationTargetException, IllegalAccessException {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoansLoanIdResponse rateChangesHistoryResponse = retrieveLoanDetails(loanId);
        List<WorkingCapitalLoanPeriodPaymentRateChangeData> actualRateChanges = rateChangesHistoryResponse.getPeriodPaymentRateHistory();
        assertTable(WorkingCapitalLoanPeriodPaymentRateChangeData.class, table, actualRateChanges);
    }

    @Then("Working capital loan details has the auto-generated fields present")
    public void verifyAutoGeneratedFieldsPresent() {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoansLoanIdResponse response = retrieveLoanDetails(loanId);

        assertThat(response.getId()).as("id").isNotNull();
        assertThat(response.getAccountNo()).as("accountNo").isNotNull();
        assertThat(response.getExternalId()).as("externalId").isNotNull();
        assertThat(response.getClientId()).as("clientId").isNotNull();
    }

    @Then("Working capital loan details has the client office of the last created office")
    public void verifyClientOfficeOfLastCreatedOffice() {
        verifyClientOfficeOfLastCreatedOffice(retrieveLoanDetails(getCreatedLoanId()));
    }

    @Then("Working capital loan details retrieved by external id has the client office of the last created office")
    public void verifyClientOfficeOfLastCreatedOfficeByExternalId() {
        final String loanExternalId = retrieveLoanExternalId(getCreatedLoanId());
        final GetWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().retrieveWorkingCapitalLoanByExternalId(loanExternalId));
        verifyClientOfficeOfLastCreatedOffice(response);
    }

    @Then("Working capital loan list filtered by client has the client office of the last created office")
    public void verifyClientOfficeOfLastCreatedOfficeInLoanList() {
        final GetWorkingCapitalLoansPagedResponse page = ok(
                () -> fineractClient.workingCapitalLoans().retrieveAllWorkingCapitalLoans(null, null, extractClientId(), null));
        assertThat(page.getContent()).as("WC loans of the client").hasSize(1);
        verifyClientOfficeOfLastCreatedOffice(page.getContent().getFirst());
    }

    @Then("Working capital loan template for the client has no client office fields")
    public void verifyLoanTemplateHasNoClientOfficeFields() {
        final Long clientId = extractClientId();
        final GetWorkingCapitalLoansTemplateResponse template = ok(
                () -> fineractClient.workingCapitalLoans().retrieveWorkingCapitalLoanTemplate(null, clientId));
        final GetWorkingCapitalLoansLoanIdResponse loanData = template.getLoanData();

        // the template exposes the client object instead of the flat client fields of loan details
        assertThat(loanData.getClient().getId()).as("template client.id").isEqualTo(clientId);
        assertThat(loanData.getClientOfficeId()).as("template clientOfficeId").isNull();
        assertThat(loanData.getClientOfficeName()).as("template clientOfficeName").isNull();
    }

    public void verifyClientOfficeOfLastCreatedOffice(final GetWorkingCapitalLoansLoanIdResponse response) {
        final PostOfficesResponse officeResponse = testContext().get(TestContextKey.OFFICE_CREATE_RESPONSE);
        assertThat(officeResponse).as("No office was created. Use 'Admin creates a new office' step first.").isNotNull();
        final GetOfficesResponse office = ok(() -> fineractClient.offices().retrieveOneOffice(officeResponse.getOfficeId()));

        assertThat(response.getClientOfficeId()).as("clientOfficeId").isEqualTo(office.getId());
        assertThat(response.getClientOfficeName()).as("clientOfficeName").isEqualTo(office.getName());
    }

    @Then("Working capital loan details has annual EIR {string}")
    public void verifyWorkingCapitalLoanDetailsAnnualEir(final String expectedAnnualEir) {
        final GetWorkingCapitalLoansLoanIdResponse response = retrieveLoanDetails(getCreatedLoanId());
        assertThat(response.getCalculatedAnnualEir()).as("calculatedAnnualEir").isEqualByComparingTo(new BigDecimal(expectedAnnualEir));
    }

    @Then("Working capital loan details has the following field values:")
    public void verifyWorkingCapitalLoanDetailFieldValues(final DataTable table) {
        final GetWorkingCapitalLoansLoanIdResponse response = retrieveLoanDetails(getCreatedLoanId());

        validateWorkingCapitalLoanDetailFieldValuesResponse(table, response);
    }

    public void validateWorkingCapitalLoanDetailFieldValuesResponse(final DataTable table,
            final GetWorkingCapitalLoansLoanIdResponse response) {
        table.asMap().forEach((field, expected) -> {
            final String actual = resolveFieldValue(response, field);
            if ("present".equals(expected)) {
                assertThat(actual).as("WC loan details field %s", field).isNotEqualTo("null");
            } else {
                assertThat(actual).as("WC loan details field %s", field).isEqualTo(expected);
            }
        });
    }

    @Then("Working capital loan details has the following exact decimal field values:")
    public void verifyWorkingCapitalLoanDetailExactDecimalFieldValues(final DataTable table) {
        final GetWorkingCapitalLoansLoanIdResponse response = retrieveLoanDetails(getCreatedLoanId());

        table.asMap().forEach((field, expected) -> {
            final Object actual = invokeGetter(response, field);
            assertThat(actual).as("WC loan details field %s is not a decimal", field).isInstanceOf(BigDecimal.class);
            assertThat(WorkingCapitalScheduleMatcher.matchesDecimal((BigDecimal) actual, expected))
                    .as("WC loan details field %s: expected=%s actual=%s", field, expected, actual).isTrue();
        });
    }

    private String resolveFieldValue(final Object root, final String path) {
        Object current = root;
        for (final String segment : path.split("\\.", -1)) {
            if (current == null) {
                return "null";
            }
            if (current instanceof List<?> list) {
                if ("size".equals(segment)) {
                    return String.valueOf(list.size());
                }
                current = list.get(Integer.parseInt(segment));
                continue;
            }
            current = invokeGetter(current, segment);
        }
        return current instanceof BigDecimal amount ? new Utils.DoubleFormatter(amount.doubleValue()).format() : asString(current);
    }

    private static Object invokeGetter(final Object owner, final String property) {
        final Method getter = Arrays.stream(owner.getClass().getMethods())
                .filter(method -> method.getParameterCount() == 0 && method.getName().equalsIgnoreCase("get" + property)).findFirst()
                .orElseThrow(
                        () -> new IllegalStateException(String.format("No getter '%s' on %s", property, owner.getClass().getSimpleName())));
        try {
            return getter.invoke(owner);
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String asString(final Object value) {
        return value == null ? "null" : value.toString();
    }

    @Then("Creating a working capital loan with LP overridable disabled and with the following data will result an error:")
    public void creatingWorkingCapitalLoanWithLpOverridableDisabledWillResultAnError(final DataTable table) {
        final List<List<String>> data = table.asLists();
        final List<String> loanData = data.get(1);

        final String loanProduct = loanData.getFirst();
        final String submittedOnDate = loanData.get(1);
        final String expectedDisbursementDate = loanData.get(2);
        final String principal = loanData.get(3);
        final String totalPaymentVolume = loanData.get(4);
        final String periodPaymentRate = loanData.get(5);
        final String discount = loanData.get(6);
        final String delinquencyBucketId = loanData.get(7);
        final String repaymentEvery = loanData.get(8);
        final String repaymentFrequencyType = loanData.get(9);

        final Long clientId = extractClientId();
        final Long loanProductId = resolveLoanProductId(loanProduct);

        final PostWorkingCapitalLoansRequest loansRequest = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId)
                .productId(loanProductId).submittedOnDate(submittedOnDate).expectedDisbursementDate(expectedDisbursementDate)
                .principalAmount(new BigDecimal(principal)).totalPaymentVolume(new BigDecimal(totalPaymentVolume))
                .periodPaymentRate(new BigDecimal(periodPaymentRate))
                .discount(discount != null && !discount.isEmpty() ? new BigDecimal(discount) : null)
                .delinquencyBucketId(delinquencyBucketResolver.resolveBucketId(delinquencyBucketId))
                .repaymentEvery(repaymentEvery != null && !repaymentEvery.isEmpty() ? Integer.valueOf(repaymentEvery) : null)
                .repaymentFrequencyType(repaymentFrequencyType != null && !repaymentFrequencyType.isEmpty()
                        ? PostWorkingCapitalLoansRequest.RepaymentFrequencyTypeEnum.valueOf(repaymentFrequencyType)
                        : null);

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, exception);

        assertHttpStatus(exception, 400);
        assertValidationError(exception, "validation.msg.WORKINGCAPITALLOAN.delinquencyBucketId.override.not.allowed.by.product");
        assertValidationError(exception, "validation.msg.WORKINGCAPITALLOAN.repaymentEvery.override.not.allowed.by.product");
        assertValidationError(exception, "validation.msg.WORKINGCAPITALLOAN.repaymentFrequencyType.override.not.allowed.by.product");
        assertValidationError(exception, "validation.msg.WORKINGCAPITALLOAN.discount.override.not.allowed.by.product");

        log.info("Verified working capital loan creation failed with expected validation errors for LP overridables disabled");
    }

    @Then("Creating a working capital loan with the following data will result an error {string}:")
    public void creatingWorkingCapitalLoanWithDataWillResultAnError(final String errorMessage, final DataTable table) {
        creatingWorkingCapitalLoanWithDataIsRejectedWithHttpAndError(400, errorMessage, table);
    }

    @Then("Creating a working capital loan with the following data is rejected with HTTP {int} and error {string}:")
    public void creatingWorkingCapitalLoanWithDataIsRejectedWithHttpAndError(final int expectedStatus, final String errorMessage,
            final DataTable table) {
        final Map<String, String> rawData = table.asMaps().getFirst();
        final Long clientId = extractClientId();
        final Long loanProductId = resolveLoanProductId(rawData.get("LoanProduct"));

        final PostWorkingCapitalLoansRequest loansRequest = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId)
                .productId(loanProductId).submittedOnDate(rawData.get("submittedOnDate"))
                .expectedDisbursementDate(rawData.get("expectedDisbursementDate"))
                .principalAmount(new BigDecimal(rawData.get("principalAmount")))
                .totalPaymentVolume(new BigDecimal(rawData.get("totalPaymentVolume")))
                .periodPaymentRate(new BigDecimal(rawData.get("periodPaymentRate")))
                .discount(rawData.get("discount") != null && !rawData.get("discount").isEmpty() ? new BigDecimal(rawData.get("discount"))
                        : null);
        if (rawData.get("delinquencyBucketId") != null && !rawData.get("delinquencyBucketId").isEmpty()) {
            loansRequest.delinquencyBucketId(delinquencyBucketResolver.resolveBucketId(rawData.get("delinquencyBucketId")));
        }

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, exception);
        assertHttpStatus(exception, expectedStatus);
        assertValidationError(exception, errorMessage);
    }

    @Then("Creating a working capital loan with principal amount greater than Working Capital Loan Product max will result an error:")
    public void creatingAWorkingCapitalLoanWithPrincipalAmountGreaterThanWorkingCapitalLoanProductMaxWillResultAnError(
            final DataTable table) {
        String errorMessage = "validation.msg.WORKINGCAPITALLOAN.principalAmount.must.be.less.than.or.equal.to.max";
        creatingAWorkingCapitalLoanWithInvalidDataResultAnError(table, errorMessage);
    }

    @Then("Creating a working capital loan with principal amount smaller than Working Capital Loan Product min will result an error:")
    public void creatingAWorkingCapitalLoanWithPrincipalAmountSmallerThanWorkingCapitalLoanProductMinWillResultAnError(
            final DataTable table) {
        String errorMessage = "validation.msg.WORKINGCAPITALLOAN.principalAmount.must.be.greater.than.or.equal.to.min";
        creatingAWorkingCapitalLoanWithInvalidDataResultAnError(table, errorMessage);
    }

    @Then("Creating a working capital loan with input values that cause unable to calculate a valid EIR will result into an error:")
    public void creatingAWorkingCapitalLoanWithInvalidInputValuesCauseUnableToCalculateEIrResultAnError(final DataTable table) {
        String errorMessage = ErrorMessageHelper.workingCapitalInputValuesCauseUnableCalculateEIrFailure();
        creatingAWorkingCapitalLoanWithInvalidDataResultAnError(table, errorMessage);
    }

    @Then("Creating a working capital loan using created product with input values that cause unable to calculate a valid EIR will result into an error:")
    public void creatingAWorkingCapitalLoanUsingLpWithInvalidInputValuesCauseUnableToCalculateEIrResultAnError(final DataTable table) {
        creatingAWorkingCapitalLoanUsingLpWillResultAnError(
                ErrorMessageHelper.workingCapitalInputValuesCauseUnableCalculateEIrErrorCodeFailure(), table);
    }

    @Then("Creating a working capital loan using created product with discount that exceeds principal amount will result into an error:")
    public void creatingAWorkingCapitalLoanWithDiscountExceedsPrincipalAmountResultAnError(final DataTable table) {
        creatingAWorkingCapitalLoanUsingLpWillResultAnError(ErrorMessageHelper.workingCapitalInputDiscountExceedsPrincipalFailure(), table);
    }

    @Then("Creating a working capital loan using created product will result an error {string}:")
    public void creatingAWorkingCapitalLoanUsingLpWillResultAnError(final String errorMessage, final DataTable table) {
        final List<List<String>> data = table.asLists();
        final List<String> loanData = data.get(1);
        final Long clientId = extractClientId();
        final PostWorkingCapitalLoanProductsResponse productResponse = testContext()
                .get(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_CREATE_RESPONSE);
        final Long loanProductId = productResponse.getResourceId();

        final String submittedOnDate = loanData.get(0);
        final String expectedDisbursementDate = loanData.get(1);
        final String principal = loanData.get(2);
        final String totalPaymentVolume = loanData.get(3);
        final String periodPaymentRate = loanData.get(4);
        final String discount = loanData.get(5);

        assert loanProductId != null;
        final PostWorkingCapitalLoansRequest loansRequest = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId)//
                .productId(loanProductId)//
                .submittedOnDate(submittedOnDate)//
                .expectedDisbursementDate(expectedDisbursementDate)//
                .principalAmount(new BigDecimal(principal))//
                .totalPaymentVolume(new BigDecimal(totalPaymentVolume))//
                .periodPaymentRate(new BigDecimal(periodPaymentRate))//
                .discount(discount != null && !discount.isEmpty() ? new BigDecimal(discount) : null);//

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, exception);

        assertHttpStatus(exception, 400);
        assertValidationError(exception, errorMessage);

        log.info("Verified working capital loan creation failed with error message '{}'", errorMessage);
    }

    @Then("Creating a working capital loan with discount that exceeds principal and the following data will result into an error:")
    public void creatingAWorkingCapitalLoanWithDiscountExceedsPrincipalResultAnError(final DataTable table) {
        final List<List<String>> data = table.asLists();
        List<String> loanData = data.get(1);

        final String loanProduct = loanData.getFirst();
        final Long clientId = extractClientId();
        final Long loanProductId = resolveLoanProductId(loanProduct);
        final PostWorkingCapitalLoansRequest loansRequest = buildCreateLoanRequest(clientId, loanProductId, loanData);
        testContext().set(TestContextKey.LOAN_CREATE_REQUEST, loansRequest);

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, exception);

        assertHttpStatus(exception, 400);
        assertValidationError(exception, ErrorMessageHelper.workingCapitalInputDiscountExceedsPrincipalFailure());
    }

    @Then("Creating a working capital loan with missing mandatory fields will result an error:")
    public void creatingAWorkingCapitalLoanWithMissingMandatoryFieldsWillResultAnError(final DataTable table) {
        final List<List<String>> data = table.asLists();
        final List<String> loanData = data.get(1);

        final String loanProduct = loanData.getFirst();
        final String submittedOnDate = loanData.get(1);
        final String expectedDisbursementDate = loanData.get(2);
        final String principal = loanData.get(3);
        final String totalPaymentVolume = loanData.get(4);
        final String periodPaymentRate = loanData.get(5);
        final String discount = loanData.get(6);

        final Long clientId = extractClientId();
        final Long loanProductId = resolveLoanProductId(loanProduct);

        final PostWorkingCapitalLoansRequest loansRequest = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId)
                .productId(loanProductId).submittedOnDate(submittedOnDate != null && !submittedOnDate.isEmpty() ? submittedOnDate : null)
                .expectedDisbursementDate(
                        expectedDisbursementDate != null && !expectedDisbursementDate.isEmpty() ? expectedDisbursementDate : null)
                .principalAmount(principal != null && !principal.isEmpty() ? new BigDecimal(principal) : null)
                .totalPaymentVolume(totalPaymentVolume != null && !totalPaymentVolume.isEmpty() ? new BigDecimal(totalPaymentVolume) : null)
                .periodPaymentRate(periodPaymentRate != null && !periodPaymentRate.isEmpty() ? new BigDecimal(periodPaymentRate) : null)
                .discount(discount != null && !discount.isEmpty() ? new BigDecimal(discount) : null);

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, exception);

        assertHttpStatus(exception, 400);

        // Check for missing mandatory field errors
        if (principal == null || principal.isEmpty()) {
            log.info("Checking for principalAmount error: The parameter `principalAmount` is mandatory.");
            assertThat(exception.getMessage()).as("Should contain principalAmount mandatory error")
                    .contains("The parameter `principalAmount` is mandatory.");
        }

        if (totalPaymentVolume == null || totalPaymentVolume.isEmpty()) {
            log.info("Checking for totalPaymentVolume error: The parameter `totalPaymentVolume` is mandatory.");
            assertThat(exception.getMessage()).as("Should contain totalPaymentVolume mandatory error")
                    .contains("The parameter `totalPaymentVolume` is mandatory.");
        }

        if (periodPaymentRate == null || periodPaymentRate.isEmpty()) {
            log.info("Checking for periodPaymentRate error: The parameter `periodPaymentRate` is mandatory.");
            assertThat(exception.getMessage()).as("Should contain periodPaymentRate mandatory error")
                    .contains("The parameter `periodPaymentRate` is mandatory.");
        }

        if (expectedDisbursementDate == null || expectedDisbursementDate.isEmpty()) {
            log.info("Checking for expectedDisbursementDate error: The parameter `expectedDisbursementDate` is mandatory.");
            assertThat(exception.getMessage()).as("Should contain expectedDisbursementDate mandatory error")
                    .contains("The parameter `expectedDisbursementDate` is mandatory.");
        }

        log.info("Verified working capital loan creation failed with missing mandatory fields");
    }

    @Then("Creating a working capital loan with near breachId {long} on {string} will result with error")
    public void createLoanWithInvalidNearBreachId(final long nearBreachId, final String submittedOnDate) {
        final Long breachId = createBreachAndGetId();
        final PostWorkingCapitalLoansRequest request = createWorkingCapitalLoanAccountDefaultRequest(submittedOnDate).breachId(breachId)
                .nearBreachId(nearBreachId);

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(request));
        assertThat(exception.getDeveloperMessage())
                .contains(String.format("Working Capital Near Breach with id %s was not found.", nearBreachId));
        assertThat(exception.getStatus()).as("HTTP status").isEqualTo(404);
    }

    @Then("Admin creates working capital loan with {int} {string} breach override and the following data:")
    public void createLoanWithBreachOverrideAllowedWithBreachOverrideData(int breachFrequency, String breachFrequencyType,
            final DataTable table) {
        final List<List<String>> data = table.asLists();
        final List<String> loanData = data.get(1);
        final Long overrideBreachId = createBreachOverrideAndGetId(breachFrequency, breachFrequencyType);
        createWorkingCapitalLoanAccountWithBreachNearBreachData(loanData, overrideBreachId, null);
    }

    @Then("Admin creates working capital loan with {int} {string} breach and {int} {string} near breach override and the following data:")
    public void createLoanWithBreachOverrideAllowedWithBreachAndNearBreachOverrideData(int breachFrequency, String breachFrequencyType,
            int nearBreachFrequency, String nearBreachFrequencyType, final DataTable table) {
        final List<List<String>> data = table.asLists();
        final Long overrideBreachId = createBreachOverrideAndGetId(breachFrequency, breachFrequencyType);
        final Long overrideNearBreachId = createNearBreachOverrideAndGetId(nearBreachFrequency, nearBreachFrequencyType);
        createWorkingCapitalLoanAccountWithBreachNearBreachData(data.get(1), overrideBreachId, overrideNearBreachId);
    }

    @Then("Admin creates working capital loan with breach override allowed with {int} {string} breach and {int} {string} near breach and the following data:")
    public void createLoanWithBreachOverrideAllowedWithBreachAndNearBreachData(int breachFrequency, String breachFrequencyType,
            int nearBreachFrequency, String nearBreachFrequencyType, final DataTable table) {
        final List<List<String>> data = table.asLists();
        final Long overrideBreachId = createBreachAndGetId(breachFrequency, breachFrequencyType);
        final Long overrideNearBreachId = createNearBreachAndGetId(nearBreachFrequency, nearBreachFrequencyType);
        createWorkingCapitalLoanAccountWithBreachNearBreachData(data.get(1), overrideBreachId, overrideNearBreachId);
    }

    @Then("Admin creates working capital loan with breach from WCLP while override is allowed and the following data:")
    public void createLoanWithBreachFromWCLPOverrideAllowedData(DataTable table) {
        final List<List<String>> data = table.asLists();
        final List<String> loanData = data.get(1);

        final String loanProduct = loanData.getFirst();
        final Long loanProductId = resolveLoanProductId(loanProduct);
        final Long breachIdFromWCLP = getBreachIdFromWCLP(loanProductId);
        testContext().set(TestContextKey.WORKING_CAPITAL_BREACH_ID, breachIdFromWCLP);

        createWorkingCapitalLoanAccountWithBreachNearBreachData(loanData, breachIdFromWCLP, null);
    }

    @Then("Admin creates working capital loan with breach and near breach from WCLP while override is allowed and the following data:")
    public void createLoanWithBreachNearBreachFromWCLPOverrideAllowedData(DataTable table) {
        final List<List<String>> data = table.asLists();
        final List<String> loanData = data.get(1);
        final String loanProduct = loanData.getFirst();
        final Long loanProductId = resolveLoanProductId(loanProduct);

        final Long breachIdFromWCLP = getBreachIdFromWCLP(loanProductId);
        final Long nearBreachIdFromWCLP = getNearBreachIdFromWCLP(loanProductId);
        testContext().set(TestContextKey.WORKING_CAPITAL_BREACH_ID, breachIdFromWCLP);
        testContext().set(TestContextKey.WORKING_CAPITAL_NEAR_BREACH_ID, nearBreachIdFromWCLP);

        createWorkingCapitalLoanAccountWithBreachNearBreachData(loanData, breachIdFromWCLP, nearBreachIdFromWCLP);
    }

    @Then("Admin creates working capital loan with with breach and near breach on {string} date")
    public void createLoanWithBreachOverrideAllowedWithBreachAndNearBreachData(String submittedOnDate) {
        final Long breachId = createBreachAndGetId();
        final Long nearBreachId = createNearBreachAndGetId();

        final PostWorkingCapitalLoansRequest loansRequest = createWorkingCapitalLoanAccountDefaultRequest(submittedOnDate)
                .breachId(breachId).nearBreachId(nearBreachId);
        createWorkingCapitalLoanAccount(loansRequest);
    }

    @Then("Verify working capital loan account has been created with correct breach data")
    public void checkCreateWCLoanAccountBreachData() {
        final Long breachId = testContext().get(TestContextKey.WORKING_CAPITAL_BREACH_ID);
        checkCreateWCLoanAccountBreachData(breachId);
    }

    @Then("Verify working capital loan account has been created with correct breach data inherited from WCLP level")
    public void checkCreateWCLoanAccountBreachDataFromWCLP() {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getLoanId();

        GetWorkingCapitalLoansLoanIdResponse loanProductResponse = fineractClient.workingCapitalLoans()
                .retrieveWorkingCapitalLoanById(loanId);

        Assertions.assertNotNull(loanProductResponse.getLoanProductId());
        final Long loanProductId = loanProductResponse.getLoanProductId();
        final Long breachIdFromWCLP = getBreachIdFromWCLP(loanProductId);

        checkCreateWCLoanAccountBreachData(breachIdFromWCLP);
    }

    @Then("Verify working capital loan account has been created with correct breach override data")
    public void checkCreateWCLoanAccountBreachOverrideData() {
        final Long breachIdFromWCLP = testContext().get(TestContextKey.WORKING_CAPITAL_BREACH_ID_OVERRIDE);
        checkCreateWCLoanAccountBreachData(breachIdFromWCLP);
    }

    @Then("Verify working capital loan account has been created with correct breach and near breach data")
    public void checkCreateWCLoanAccountBreachAndNearBreachData() {
        final Long breachIdFromWCLP = testContext().get(TestContextKey.WORKING_CAPITAL_BREACH_ID);
        final Long nearBreachIdFromWCLP = testContext().get(TestContextKey.WORKING_CAPITAL_NEAR_BREACH_ID);
        checkCreateWCLoanAccountBreachNearBreachData(breachIdFromWCLP, nearBreachIdFromWCLP);
    }

    @Then("Verify working capital loan account has been created with correct breach and near breach override data")
    public void checkCreateWCLoanAccountBreachAndNearBreachOverrideData() {
        final Long breachIdFromWCLP = testContext().get(TestContextKey.WORKING_CAPITAL_BREACH_ID_OVERRIDE);
        final Long nearBreachIdFromWCLP = testContext().get(TestContextKey.WORKING_CAPITAL_NEAR_BREACH_ID_OVERRIDE);
        checkCreateWCLoanAccountBreachNearBreachData(breachIdFromWCLP, nearBreachIdFromWCLP);
    }

    @Then("Verify working capital loan account has been created with correct breach and near breach data inherited from WCLP level")
    public void checkCreateWCLoanAccountBreachNearBreachDataFromWCLP() {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getLoanId();

        GetWorkingCapitalLoansLoanIdResponse loanProductResponse = fineractClient.workingCapitalLoans()
                .retrieveWorkingCapitalLoanById(loanId);

        final Long loanProductId = loanProductResponse.getLoanProductId();
        final Long breachIdFromWCLP = getBreachIdFromWCLP(loanProductId);
        final Long nearBreachIdFromWCLP = getNearBreachIdFromWCLP(loanProductId);

        checkCreateWCLoanAccountBreachNearBreachData(breachIdFromWCLP, nearBreachIdFromWCLP);
    }

    @Then("Verify working capital loan account has been created with none breach nor near breach data")
    public void checkCreateWCLoanAccountNoneBreachNearBreachData() {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        Long loanId = loanResponse.getLoanId();

        final GetWorkingCapitalLoansLoanIdResponse loanAccountResponse = retrieveLoanDetails(loanId);
        assertThat(loanAccountResponse.getBreach()).isNull();
        assertThat(loanAccountResponse.getNearBreach()).isNull();
    }

    @Then("Admin failed to create working capital loan while breach override disallowed with breach override and default following data:")
    public void createLoanWithBreachOverrideDisallowedWithBreachDefaultFailure(final DataTable table) {
        final List<String> loanData = table.asLists().get(1);
        final String loanProduct = loanData.getFirst();
        final String submittedOnDate = loanData.get(1);

        final Long overrideBreachId = createBreachOverrideAndGetId();
        final PostWorkingCapitalLoansRequest loansRequest = createWorkingCapitalLoanAccountDefaultRequest(loanProduct, submittedOnDate)
                .breachId(overrideBreachId);
        String message = ErrorMessageHelper.overrideDisallowedByProductFailure();
        verifyCreateWorkingCapitalLoanAccountFailure(loansRequest, 400, message);
    }

    @Then("Admin failed to create working capital loan while breach override disallowed with breach and near breach override and default following data:")
    public void createLoanWithBreachOverrideDisallowedWithBreachAndNearBreachDefaultFailure(final DataTable table) {
        final List<List<String>> data = table.asLists();
        final List<String> loanData = data.get(1);
        final String loanProduct = loanData.getFirst();
        final String submittedOnDate = loanData.get(1);

        final Long overrideBreachId = createBreachOverrideAndGetId();
        final Long overrideNearBreachId = createNearBreachOverrideAndGetId();

        final PostWorkingCapitalLoansRequest loansRequest = createWorkingCapitalLoanAccountDefaultRequest(loanProduct, submittedOnDate)
                .breachId(overrideBreachId).nearBreachId(overrideNearBreachId);

        String message = ErrorMessageHelper.overrideDisallowedByProductFailure();
        verifyCreateWorkingCapitalLoanAccountFailure(loansRequest, 400, message);
    }

    @Then("Admin failed to create working capital loan while delinquency override disallowed with delinquency bucket override and default following data:")
    public void createLoanWithDelinquencyOverrideDisallowedWithDelinquencyDefaultFailure(final DataTable table) {
        final List<List<String>> data = table.asLists();
        final List<String> loanData = data.get(1);
        final String loanProduct = loanData.getFirst();
        final String submittedOnDate = loanData.get(1);
        final Long overrideDelinquencyBucketId = testContext().get(TestContextKey.DELINQUENCY_BUCKET_ID);

        final PostWorkingCapitalLoansRequest loansRequest = createWorkingCapitalLoanAccountDefaultRequest(loanProduct, submittedOnDate)
                .delinquencyBucketId(overrideDelinquencyBucketId);

        String message = ErrorMessageHelper.overrideDisallowedByProductFailure("delinquencyBucketId");
        verifyCreateWorkingCapitalLoanAccountFailure(loansRequest, 400, message);
    }

    @Then("Admin failed to create WC loan account on {string} with breach {int} {string} frequency lower then near breach {int} {string} frequency")
    public void createLoanWithBreachLowerThenNearBreachFailure(String submittedOnDate, int breachFrequency, String breachFrequencyType,
            int nearBreachFrequency, String nearBreachFrequencyType) {
        final Long breachId = createBreachAndGetId(breachFrequency, breachFrequencyType);
        final Long nearBreachId = createNearBreachAndGetId(nearBreachFrequency, nearBreachFrequencyType);

        final PostWorkingCapitalLoansRequest loansRequest = createWorkingCapitalLoanAccountDefaultRequest(submittedOnDate)
                .breachId(breachId).nearBreachId(nearBreachId);
        String message = ErrorMessageHelper.nearBreachMustBeLowerThenBreachFailure();
        verifyCreateWorkingCapitalLoanAccountFailure(loansRequest, 400, message);
    }

    @Then("Admin failed to create WC loan account on {string} without breach, but with near breach")
    public void createLoanWithoutBreachButWithNearBreachFailure(String submittedOnDate) {
        final Long nearBreachId = createNearBreachAndGetId();

        final PostWorkingCapitalLoansRequest loansRequest = createWorkingCapitalLoanAccountDefaultRequest(submittedOnDate)
                .nearBreachId(nearBreachId);
        String message = ErrorMessageHelper.nearBreachCannotEnableWithoutBreachFailure();
        verifyCreateWorkingCapitalLoanAccountFailure(loansRequest, 400, message);
    }

    @When("Admin failed to create Working Capital on {string} with period payment rate {string} value and outcomes with {} error message")
    public void adminAddWorkingCapitalPeriodPaymentRateInvalidDataFailure(String submittedOnDate, final String periodPaymentRate,
            final String errorMessage) {
        final PostWorkingCapitalLoansRequest loansRequest = createWorkingCapitalLoanAccountDefaultRequest(submittedOnDate)
                .periodPaymentRate(new BigDecimal(periodPaymentRate));
        verifyCreateWorkingCapitalLoanAccountFailure(loansRequest, 400, errorMessage);
    }

    @When("Admin failed to create Working Capital with period payment rate {string} value and outcomes with {} error message with default following data:")
    public void createWorkingCapitalWithPeriodPaymentRateInvalidDataFailure(final String periodPaymentRate, final String errorMessage,
            final DataTable table) {
        final List<List<String>> data = table.asLists();
        final List<String> loanData = data.get(1);
        final String loanProduct = loanData.getFirst();
        final String submittedOnDate = loanData.get(1);

        final PostWorkingCapitalLoansRequest loansRequest = createWorkingCapitalLoanAccountDefaultRequest(loanProduct, submittedOnDate)
                .periodPaymentRate(new BigDecimal(periodPaymentRate));
        verifyCreateWorkingCapitalLoanAccountFailure(loansRequest, 400, errorMessage);
    }

    @When("Admin modifies the working capital loan with the following data:")
    public void modifyWorkingCapitalLoan(final DataTable table) {
        final List<List<String>> data = table.asLists();
        modifyWorkingCapitalLoanAccount(data.get(1));
    }

    @When("Admin modifies the working capital loan with delinquency override data")
    public void modifyWorkingCapitalLoanWithDelinquencyData() {
        final Long delinquencyBucketId = testContext().get(TestContextKey.DELINQUENCY_BUCKET_ID);
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .delinquencyBucketId(delinquencyBucketId);

        final PutWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, response);
        log.info("Working Capital Loan modified with delinquency bucket with ID: {}", response.getResourceId());
    }

    @When("Admin modifies the working capital loan with delinquency {int} grace days and {string} start type override data")
    public void modifyWorkingCapitalLoanWithDelinquencyData(final int delinquencyGraceDays, final String delinquencyStartType) {
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .delinquencyGraceDays(delinquencyGraceDays).delinquencyStartType(delinquencyStartType);

        final PutWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, response);
        log.info("Working Capital Loan modified with delinquency grace days and start type: {}", response.getResourceId());
    }

    @Then("Admin failed to modify working capital loan with delinquencyBucketId {string} and got an error {string}")
    public void adminFailedToModifyWorkingCapitalLoanWithDelinquencyBucketId(final String delinquencyBucketId, final String expectedError) {
        adminFailedToModifyWorkingCapitalLoanWithDelinquencyBucketIdAndStatus(delinquencyBucketId, 400, expectedError);
    }

    @Then("Admin failed to modify working capital loan with delinquencyBucketId {string} and got HTTP {int} error {string}")
    public void adminFailedToModifyWorkingCapitalLoanWithDelinquencyBucketIdAndStatus(final String delinquencyBucketId,
            final int expectedStatus, final String expectedError) {
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .delinquencyBucketId(delinquencyBucketResolver.resolveBucketId(delinquencyBucketId));
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, exception);
        assertHttpStatus(exception, expectedStatus);
        assertValidationError(exception, expectedError);
    }

    @When("Admin failed to modify working capital loan with disallowed WCLP overrides using created product with delinquencyGraceDays {int}")
    public void modifyWorkingCapitalLoanUsingCreatedProductWithDelinquencyGraceDaysFailure(final int delinquencyGraceDays) {
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest() //
                .delinquencyGraceDays(delinquencyGraceDays);//

        String message = ErrorMessageHelper.overrideDisallowedByProductFailure("delinquencyGraceDays");
        verifyModifyWorkingCapitalLoanAccountFailure(modifyRequest, 400, message);
    }

    @When("Admin failed to modify working capital loan with disallowed WCLP overrides using created product with delinquencyStartType {string}")
    public void modifyWorkingCapitalLoanUsingCreatedProductWithDelinquencyStartTypeFailure(final String delinquencyStartType) {
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest() //
                .delinquencyStartType(delinquencyStartType);//
        String errorMessage = ErrorMessageHelper.overrideDisallowedByProductFailure("delinquencyStartType");
        verifyModifyWorkingCapitalLoanAccountFailure(modifyRequest, 400, errorMessage);
    }

    @When("Admin modifies the working capital loan resenting its current delinquencyBucketId")
    public void adminModifiesWorkingCapitalLoanResentingCurrentDelinquencyBucketId() {
        final GetWorkingCapitalLoansLoanIdResponse loanDetails = retrieveLoanDetails(getCreatedLoanId());
        assertThat(loanDetails.getDelinquencyBucket()).as("Loan must have a delinquency bucket to resent").isNotNull();
        assertThat(loanDetails.getDelinquencyBucket().getId()).as("Loan delinquency bucket id").isNotNull();
        final Long currentBucketId = loanDetails.getDelinquencyBucket().getId();
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .delinquencyBucketId(currentBucketId);
        final PutWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, response);
        log.info("Working Capital Loan modified resenting delinquencyBucketId {}, resource ID: {}", currentBucketId,
                response.getResourceId());
    }

    @When("Admin modifies the working capital loan with breach {int} grace days and {string} start type override data")
    public void modifyWorkingCapitalLoanWithBreachData(final int breachGraceDays, final String breachStartType) {
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .breachGraceDays(breachGraceDays).breachStartType(breachStartType);

        final PutWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, response);
        log.info("Working Capital Loan modified with breach grace days and start type: {}", response.getResourceId());
    }

    @When("Admin modifies the working capital loan with {int} {string} breach override data")
    public void modifyWorkingCapitalLoanWithBreachFrequencyData(int breachFrequency, String breachFrequencyType) {
        final Long breachId = createBreachAndGetId(breachFrequency, breachFrequencyType);
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .breachId(breachId);
        testContext().set(TestContextKey.WORKING_CAPITAL_BREACH_ID_OVERRIDE, breachId);

        final PutWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, response);
        log.info("Working Capital Loan modified with breach frequency data with breach ID: {}", response.getResourceId());
    }

    @When("Admin modifies the working capital loan with breach override data")
    public void modifyWorkingCapitalLoanWithBreachData() {
        final Long breachId = testContext().get(TestContextKey.WORKING_CAPITAL_BREACH_ID);
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .breachId(breachId);

        final PutWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, response);
        log.info("Working Capital Loan modified with breach: {}", response.getResourceId());
    }

    @When("Admin modifies the working capital loan with near breach override data")
    public void modifyWorkingCapitalLoanWithNearBreachData() {
        final Long nearBreachId = testContext().get(TestContextKey.WORKING_CAPITAL_NEAR_BREACH_ID);
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .nearBreachId(nearBreachId);

        final PutWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, response);
        log.info("Working Capital Loan modified with near breach: {}", response.getResourceId());
    }

    @When("Admin modifies the working capital loan with breach and near breach override data")
    public void modifyWorkingCapitalLoanWithBreachAndNearBreachData() {
        final Long breachId = testContext().get(TestContextKey.WORKING_CAPITAL_BREACH_ID);
        final Long nearBreachId = testContext().get(TestContextKey.WORKING_CAPITAL_NEAR_BREACH_ID);
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .breachId(breachId).nearBreachId(nearBreachId);

        final PutWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, response);
        log.info("Working Capital Loan modified with breach and near breach: {}", response.getResourceId());
    }

    @When("Admin modifies the working capital loan with {int} {string} breach and {int} {string} near breach override data")
    public void modifyWorkingCapitalLoanWithBreachNearBreachFrequencyData(int breachFrequency, String breachFrequencyType,
            int nearBreachFrequency, String nearBreachFrequencyType) {
        final Long breachId = createBreachAndGetId(breachFrequency, breachFrequencyType);
        final Long nearBreachId = createNearBreachAndGetId(nearBreachFrequency, nearBreachFrequencyType);
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .breachId(breachId).nearBreachId(nearBreachId);
        testContext().set(TestContextKey.WORKING_CAPITAL_BREACH_ID_OVERRIDE, breachId);
        testContext().set(TestContextKey.WORKING_CAPITAL_NEAR_BREACH_ID_OVERRIDE, nearBreachId);

        final PutWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, response);
        log.info("Working Capital Loan modified with breach and near breach with ID: {}", response.getResourceId());
    }

    @When("Admin modifies the working capital loan by externalId with the following data:")
    public void modifyWorkingCapitalLoanByExternalId(final DataTable table) {
        final List<List<String>> data = table.asLists();
        modifyWorkingCapitalLoanAccountByExternalId(data.get(1));
    }

    @Then("Changing submittedOnDate after expectedDisbursementDate results an error:")
    public void changingSubmittedOnDateAfterExpectedDisbursementDateResultsAnError(final DataTable table) {
        final List<List<String>> data = table.asLists();
        final String submittedOnDate = data.get(1).getFirst();

        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .submittedOnDate(submittedOnDate);

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, exception);

        assertHttpStatus(exception, 403);
        assertValidationError(exception, "The date on which a loan is submitted cannot be after its expected disbursement date");

        log.info("Verified working capital loan modification failed with submittedOnDate after expectedDisbursementDate");
    }

    @Then("Changing submittedOnDate after business date results an error:")
    public void changingSubmittedOnDateAfterBusinessDateResultsAnError(final DataTable table) {
        final List<List<String>> data = table.asLists();
        final String submittedOnDate = data.get(1).getFirst();
        final String expectedDisbursementDate = data.get(1).get(1);

        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .submittedOnDate(submittedOnDate);
        if (expectedDisbursementDate != null && !expectedDisbursementDate.isBlank()) {
            modifyRequest.expectedDisbursementDate(expectedDisbursementDate);
        }

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, exception);

        assertHttpStatus(exception, 403);
        assertValidationError(exception, "The date on which a loan is submitted cannot be in the future.");
    }

    @Then("Admin failed to modify working capital loan while breach override disallowed with breach override")
    public void modifyLoanWithBreachOverrideDisallowedWithBreachDefaultFailure() {
        final Long overrideBreachId = createBreachOverrideAndGetId();

        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest() //
                .breachId(overrideBreachId); //

        String message = ErrorMessageHelper.overrideDisallowedByProductFailure();
        verifyModifyWorkingCapitalLoanAccountFailure(modifyRequest, 400, message);
    }

    @Then("Admin failed to modify working capital loan while breach override disallowed with breach and near breach override")
    public void modifyLoanWithBreachOverrideDisallowedWithBreachAndNearBreachDefaultFailure() {
        final Long overrideBreachId = createBreachOverrideAndGetId();
        final Long overrideNearBreachId = createNearBreachOverrideAndGetId();

        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest() //
                .breachId(overrideBreachId)//
                .nearBreachId(overrideNearBreachId);//

        String message = ErrorMessageHelper.overrideDisallowedByProductFailure();
        verifyModifyWorkingCapitalLoanAccountFailure(modifyRequest, 400, message);
    }

    @When("Admin failed to modify working capital loan with disallowed WCLP overrides using created product with breachGraceDays {int}")
    public void modifyWorkingCapitalLoanUsingCreatedProductWithBreachGraceDaysFailure(final int breachGraceDays) {
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest() //
                .breachGraceDays(breachGraceDays);//

        String message = ErrorMessageHelper.overrideDisallowedByProductFailure("breachGraceDays");
        verifyModifyWorkingCapitalLoanAccountFailure(modifyRequest, 400, message);
    }

    @When("Admin failed to modify working capital loan with disallowed WCLP overrides using created product with breachStartType {string}")
    public void modifyWorkingCapitalLoanUsingCreatedProductWithBreachStartTypeFailure(final String breachStartType) {
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest() //
                .breachStartType(breachStartType);//
        String errorMessage = ErrorMessageHelper.overrideDisallowedByProductFailure("breachStartType");
        verifyModifyWorkingCapitalLoanAccountFailure(modifyRequest, 400, errorMessage);
    }

    @Then("Admin failed to modify working capital loan while delinquency override disallowed with delinquency override")
    public void modifyLoanWithDelinquencyOverrideDisallowedWithDelinquencyDefaultFailure() {
        final Long overrideDelinquencyBuckethId = testContext().get(TestContextKey.DELINQUENCY_BUCKET_ID);

        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest() //
                .delinquencyBucketId(overrideDelinquencyBuckethId);//

        String message = ErrorMessageHelper.overrideDisallowedByProductFailure("delinquencyBucketId");
        verifyModifyWorkingCapitalLoanAccountFailure(modifyRequest, 400, message);
    }

    @Then("Admin failed to modify WC loan account with breach {int} {string} frequency lower then near breach {int} {string} frequency")
    public void modifyLoanWithBreachLowerThenNearBreachFailure(int breachFrequency, String breachFrequencyType, int nearBreachFrequency,
            String nearBreachFrequencyType) {
        final Long breachId = createBreachAndGetId(breachFrequency, breachFrequencyType);
        final Long nearBreachId = createNearBreachAndGetId(nearBreachFrequency, nearBreachFrequencyType);

        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest() //
                .breachId(breachId)//
                .nearBreachId(nearBreachId);//
        String message = ErrorMessageHelper.nearBreachMustBeLowerThenBreachFailure();
        verifyModifyWorkingCapitalLoanAccountFailure(modifyRequest, 400, message);
    }

    @Then("Admin failed to modify WC loan account without breach, but with near breach")
    public void modifyLoanWithoutBreachButWithNearBreachFailure() {
        final Long nearBreachId = createNearBreachAndGetId();

        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest() //
                .nearBreachId(nearBreachId);//
        String message = ErrorMessageHelper.nearBreachCannotEnableWithoutBreachFailure();
        verifyModifyWorkingCapitalLoanAccountFailure(modifyRequest, 400, message);
    }

    @Then("Modify a working capital loan with breachId {long} will result with {int} and {} error message")
    public void modifyLoanWithInvalidBreachId(final long breachId, int statusCode, String errorMessage) {
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest() //
                .breachId(breachId); //
        verifyModifyWorkingCapitalLoanAccountFailure(modifyRequest, statusCode, errorMessage);
    }

    @Then("Modify a working capital loan with near breachId {long} will result with an error")
    public void modifyLoanWithInvalidNearBreachId(final long nearBreachId) {
        final Long breachId = createBreachAndGetId();

        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest() //
                .breachId(breachId) //
                .nearBreachId(nearBreachId); //
        String errorMessage = ErrorMessageHelper.nearBreachIdNotFoundFailure(nearBreachId);
        verifyModifyWorkingCapitalLoanAccountFailure(modifyRequest, 404, errorMessage);
    }

    @Then("Admin failed to modify WC loan account with period payment rate {string} value and outcomes with {} error message")
    public void modifyLoanWithInvalidPeriodPaymentRateFailure(String periodPaymentRate, String errorMessage) {
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest() //
                .periodPaymentRate(new BigDecimal(periodPaymentRate));//
        verifyModifyWorkingCapitalLoanAccountFailure(modifyRequest, 400, errorMessage);
    }

    @Then("Admin failed to modify working capital loan with total payment value {string} that cause unable to calculate EIR")
    public void modifyLoanWithTotalPaymentValueCauseUnableCalculateEIrFailure(String totalPaymentValue) {
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest() //
                .totalPaymentVolume(new BigDecimal(totalPaymentValue)); //

        String errorMessage = ErrorMessageHelper.workingCapitalInputValuesCauseUnableCalculateEIrErrorCodeFailure();
        verifyModifyWorkingCapitalLoanAccountFailure(modifyRequest, 400, errorMessage);
    }

    @When("Admin deletes the working capital loan account")
    public void deleteWorkingCapitalLoanAccount() {
        deleteLoan(false);
    }

    @When("Admin deletes the working capital loan account by externalId")
    public void deleteWorkingCapitalLoanAccountByExternalId() {
        deleteLoan(true);
    }

    @Then("Working capital loan account deletion was successful")
    public void workingCapitalLoanAccountDeletionWasSuccessful() {
        final DeleteWorkingCapitalLoansLoanIdResponse deleteResponse = testContext().get(TestContextKey.LOAN_DELETE_RESPONSE);
        assertNotNull(deleteResponse);
        assertNotNull(deleteResponse.getResourceId());
        log.info("Verified working capital loan deletion was successful for loan ID: {}", deleteResponse.getResourceId());
    }

    @Then("Modifying the working capital loan with principal exceeding product max results in an error:")
    public void modifyingWithPrincipalExceedingProductMaxResultsInAnError(final DataTable table) {
        final BigDecimal principal = extractPrincipalFromModifyTable(table);

        final CallFailedRuntimeException exception = failModifyWithPrincipal(getCreatedLoanId(), principal);

        assertThat(exception.getStatus()).as("HTTP status code should be 400").isEqualTo(400);
        assertThat(exception.getMessage()).as("Should contain principal max validation error")
                .contains("validation.msg.WORKINGCAPITALLOAN.principalAmount.must.be.less.than.or.equal.to.max");
        log.info("Verified modification failed: principal exceeds product max");
    }

    @Then("Modifying the working capital loan with principal below product min results in an error:")
    public void modifyingWithPrincipalBelowProductMinResultsInAnError(final DataTable table) {
        final BigDecimal principal = extractPrincipalFromModifyTable(table);

        final CallFailedRuntimeException exception = failModifyWithPrincipal(getCreatedLoanId(), principal);

        assertThat(exception.getStatus()).as("HTTP status code should be 400").isEqualTo(400);
        assertThat(exception.getMessage()).as("Should contain principal min validation error")
                .contains("validation.msg.WORKINGCAPITALLOAN.principalAmount.must.be.greater.than.or.equal.to.min");
        log.info("Verified modification failed: principal below product min");
    }

    @Then("Modifying the working capital loan with empty request results in an error")
    public void modifyingWithEmptyRequestResultsInAnError() {
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory
                .defaultModifyWorkingCapitalLoansRequest();

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));

        assertThat(exception.getStatus()).as("HTTP status code should be 400").isEqualTo(400);
        assertThat(exception.getMessage()).as("Should contain no parameters error")
                .contains("validation.msg.WORKINGCAPITALLOAN.no.parameters.for.update");
        log.info("Verified modification failed with empty request");
    }

    @Then("Modifying the working capital loan with future submittedOnDate results in an error:")
    public void modifyingWithFutureSubmittedOnDateResultsInAnError(final DataTable table) {
        final List<List<String>> data = table.asLists();
        final String submittedOnDate = data.get(1).getFirst();
        final String expectedDisbursementDate = data.get(1).get(1);

        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .submittedOnDate(submittedOnDate).expectedDisbursementDate(expectedDisbursementDate);

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));

        assertThat(exception.getStatus()).as("HTTP status code should be 403").isEqualTo(403);
        assertThat(exception.getMessage()).as("Should contain future date error").contains("cannot.be.a.future.date");
        log.info("Verified modification failed: future submittedOnDate");
    }

    @When("Admin attempts to modify a non-existent working capital loan")
    public void adminAttemptsToModifyNonExistentWorkingCapitalLoan() {
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .principalAmount(new BigDecimal("100"));

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoans()
                .modifyWorkingCapitalLoanApplicationById(NON_EXISTENT_LOAN_ID, modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, exception);
        log.info("Attempted to modify non-existent working capital loan ID {}", NON_EXISTENT_LOAN_ID);
    }

    @Then("Modifying the working capital loan that is Disbursed in Active state results in an error")
    public void modifyingDisbursedWithActiveStateLoanResultsInAnError() {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getLoanId();

        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory
                .defaultModifyWorkingCapitalLoansRequest();

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));

        assertThat(exception.getStatus()).as("HTTP status code should be 403").isEqualTo(403);
        assertThat(exception.getMessage()).as("Should contain no parameters error")
                .contains(String.format("Working Capital Loan with identifier %d cannot be modified in its current state.", loanId));
        log.info("Verified modification failed with disbursed Active status empty request");
    }

    @Then("Working capital loan modification fails with a 404 not found error")
    public void workingCapitalLoanModificationFailsWith404() {
        final CallFailedRuntimeException exception = testContext().get(TestContextKey.LOAN_MODIFY_RESPONSE);
        assertThat(exception.getStatus()).as("HTTP status code should be 404").isEqualTo(404);
        assertThat(exception.getMessage()).as("Should contain not found error").contains("does not exist");
        log.info("Verified modification failed: non-existent loan ID");
    }

    @Then("Working capital loan modification response contains changes for {string}")
    public void verifyModificationResponseContainsChanges(final String expectedField) {
        final PutWorkingCapitalLoansLoanIdResponse modifyResponse = testContext().get(TestContextKey.LOAN_MODIFY_RESPONSE);
        assertThat(modifyResponse).as("Modification response").isNotNull();
        assertThat(modifyResponse.getResourceId()).as("Resource ID").isNotNull();

        final GetWorkingCapitalLoansLoanIdResponse loanDetails = retrieveLoanDetails(modifyResponse.getResourceId());
        assertThat(loanDetails).as("Modified working capital loan").isNotNull();
        switch (expectedField) {
            case "principalAmount" -> assertThat(loanDetails.getProposedPrincipal()).as("Proposed principal").isNotNull();
            default -> throw new IllegalArgumentException(
                    "Unsupported expected field for working capital loan modification check: " + expectedField);
        }
        log.info("Verified modified working capital loan contains field '{}'", expectedField);
    }

    @When("Admin successfully approves the working capital loan on {string} with {string} amount and expected disbursement date on {string}")
    public void approveWorkingCapitalLoan(final String approveDate, final String approvedAmount, final String expectedDisbursementDate) {
        final PostWorkingCapitalLoansLoanIdRequest approveRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanApproveRequest().approvedOnDate(approveDate).approvedLoanAmount(new BigDecimal(approvedAmount))
                .expectedDisbursementDate(expectedDisbursementDate);
        testContext().set(TestContextKey.LOAN_APPROVAL_REQUEST, approveRequest);

        executeStateTransition("approve", approveRequest, TestContextKey.LOAN_APPROVAL_RESPONSE, false);
    }

    @When("Admin successfully approves the working capital loan by externalId on {string} with {string} amount and expected disbursement date on {string}")
    public void approveWorkingCapitalLoanByExternalId(final String approveDate, final String approvedAmount,
            final String expectedDisbursementDate) {
        final PostWorkingCapitalLoansLoanIdRequest approveRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanApproveRequest().approvedOnDate(approveDate).approvedLoanAmount(new BigDecimal(approvedAmount))
                .expectedDisbursementDate(expectedDisbursementDate);
        testContext().set(TestContextKey.LOAN_APPROVAL_REQUEST, approveRequest);

        executeStateTransition("approve", approveRequest, TestContextKey.LOAN_APPROVAL_RESPONSE, true);
    }

    @When("Admin successfully approves the working capital loan on {string} with {string} amount and {string} discount amount and expected disbursement date on {string}")
    public void approveWorkingCapitalLoanWithDiscount(final String approveDate, final String approvedAmount, final String discountAmount,
            final String expectedDisbursementDate) {
        final PostWorkingCapitalLoansLoanIdRequest approveRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanApproveRequest()//
                .approvedOnDate(approveDate)//
                .approvedLoanAmount(new BigDecimal(approvedAmount))//
                .discountAmount(new BigDecimal(discountAmount))//
                .expectedDisbursementDate(expectedDisbursementDate);
        testContext().set(TestContextKey.LOAN_APPROVAL_REQUEST, approveRequest);

        executeStateTransition("approve", approveRequest, TestContextKey.LOAN_APPROVAL_RESPONSE, false);
    }

    @Then("Working capital loan approval was successful")
    public void verifyWorkingCapitalLoanApprovalSuccess() {
        verifyStateTransitionSuccess(TestContextKey.LOAN_APPROVAL_RESPONSE, "approval");
    }

    @Then("Approval of working capital loan on {string} with {string} amount and expected disbursement date on {string} results an error with the following data:")
    public void approvalOfWorkingCapitalLoanResultsAnError(final String approveDate, final String approvedAmount,
            final String expectedDisbursementDate, final DataTable table) {
        final PostWorkingCapitalLoansLoanIdRequest approveRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanApproveRequest()//
                .approvedOnDate(approveDate)//
                .approvedLoanAmount(new BigDecimal(approvedAmount))//
                .expectedDisbursementDate(expectedDisbursementDate);//

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoans()
                .stateTransitionWorkingCapitalLoanById(getCreatedLoanId(), "approve", approveRequest));

        verifyErrorResponse(exception, table);
        log.info("Verified working capital loan approval failed with expected error");
    }

    @Then("Approving the working capital loan on {string} with {string} amount and expected disbursement date on {string} with {string} discount amount results an error with the following data:")
    public void approveWorkingCapitalLoanWithDiscountResultsAnError(final String approveDate, final String approvedAmount,
            final String expectedDisbursementDate, final String discountAmount, final DataTable table) {
        final PostWorkingCapitalLoansLoanIdRequest approveRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanApproveRequest()//
                .approvedOnDate(approveDate)//
                .approvedLoanAmount(new BigDecimal(approvedAmount))//
                .discountAmount(new BigDecimal(discountAmount))//
                .expectedDisbursementDate(expectedDisbursementDate);

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoans()
                .stateTransitionWorkingCapitalLoanById(getCreatedLoanId(), "approve", approveRequest));

        verifyErrorResponse(exception, table);
    }

    @When("Admin rejects the working capital loan on {string}")
    public void rejectWorkingCapitalLoan(final String rejectDate) {
        final PostWorkingCapitalLoansLoanIdRequest rejectRequest = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoanRejectRequest()
                .rejectedOnDate(rejectDate);

        executeStateTransition("reject", rejectRequest, TestContextKey.LOAN_REJECT_RESPONSE, false);
    }

    @Then("Working capital loan rejection was successful")
    public void verifyWorkingCapitalLoanRejectionSuccess() {
        verifyStateTransitionSuccess(TestContextKey.LOAN_REJECT_RESPONSE, "rejection");
    }

    @When("Admin makes undo approval on the working capital loan")
    public void undoApprovalWorkingCapitalLoan() {
        final PostWorkingCapitalLoansLoanIdRequest undoApprovalRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanUndoApprovalRequest();

        executeStateTransition("undoApproval", undoApprovalRequest, TestContextKey.LOAN_UNDO_APPROVAL_RESPONSE, false);
    }

    @Then("Working capital loan undo approval was successful")
    public void verifyWorkingCapitalLoanUndoApprovalSuccess() {
        verifyStateTransitionSuccess(TestContextKey.LOAN_UNDO_APPROVAL_RESPONSE, "undo approval");
    }

    @When("Undo approval on the working capital loan results an error with the following data:")
    public void undoApprovalWorkingCapitalLoan(final DataTable table) {
        final PostWorkingCapitalLoansLoanIdRequest undoApprovalRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanUndoApprovalRequest();

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoans()
                .stateTransitionWorkingCapitalLoanById(getCreatedLoanId(), "undoApproval", undoApprovalRequest));

        verifyErrorResponse(exception, table);
        log.info("Verified working capital loan undo approval failed with expected error");
    }

    @Then("Working Capital loan status will be {string}")
    public void loanWCStatus(String statusExpected) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        GetWorkingCapitalLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.workingCapitalLoans().retrieveWorkingCapitalLoanById(loanId));

        testContext().set(TestContextKey.LOAN_RESPONSE, loanDetailsResponse);
        Assertions.assertNotNull(loanDetailsResponse.getStatus());
        Long loanStatusActualValue = loanDetailsResponse.getStatus().getId();

        LoanStatus loanStatusExpected = LoanStatus.valueOf(statusExpected);
        Long loanStatusExpectedValue = loanStatusExpected.getValue().longValue();

        assertThat(loanStatusActualValue)
                .as(ErrorMessageHelper.wrongLoanStatus(resourceId, loanStatusActualValue.intValue(), loanStatusExpectedValue.intValue()))
                .isEqualTo(loanStatusExpectedValue);
    }

    @When("Admin writes off the Working Capital loan on {string}")
    public void writeOffWorkingCapitalLoan(final String transactionDate) {
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionDate(transactionDate);
        ok(() -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "writeOff",
                request));
    }

    @And("Admin does write-off the Working Capital loan on {string} with write off reason: {string}")
    public void writeOffWorkingCapitalLoanWithReason(String transactionDate, String writeOffReason) {
        final Long writeOffReasonCodeId = codeHelper.retrieveCodeByName("WriteOffReasons").getId();
        final CodeValue writeOffReasonCodeValueBadDebt = DefaultCodeValue.valueOf(writeOffReason);
        long writeOffReasonId = codeValueResolver.resolve(writeOffReasonCodeId, writeOffReasonCodeValueBadDebt);

        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionDate(transactionDate).writeoffReasonId(writeOffReasonId);
        ok(() -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "writeOff",
                request));
    }

    @When("Admin writes off the Working Capital loan on {string} with external-id")
    public void writeOffWorkingCapitalLoanExternalId(final String transactionDate) {
        final Long loanId = getCreatedLoanId();
        final String loanExternalId = retrieveLoanExternalId(loanId);

        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionDate(transactionDate).externalId(UUID.randomUUID().toString());
        ok(() -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionByExternalId(loanExternalId,
                "writeOff", request));
    }

    @Then("Initiating a write-off the Working Capital loan on {string} results an error with the following data:")
    public void initiateWriteOffWorkingCapitalError(final String transactionDate, final DataTable table) {
        final Long loanId = getCreatedLoanId();

        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionDate(transactionDate);
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "writeOff", request));
        if (table != null) {
            verifyErrorResponse(exception, table);
        }
    }

    @When("Admin undoes the write-off on the Working Capital loan")
    public void undoWriteOffWorkingCapitalLoan() {
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest();
        ok(() -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionById(getCreatedLoanId(),
                "undoWriteOff", request));
    }

    @When("Admin undoes the write-off on the Working Capital loan with external-id")
    public void undoWriteOffWorkingCapitalLoanExternalId() {
        final Long loanId = getCreatedLoanId();
        final String externalId = Utils.randomStringGenerator("TestUndoWriteOffExtId_", 10);

        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().reversalExternalId(externalId);
        ok(() -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionById(loanId, "undoWriteOff", request));
    }

    @When("Admin makes a recovery payment of {string} on the Working Capital loan on {string}")
    public void recoveryPaymentWorkingCapitalLoan(final String transactionAmount, final String transactionDate) {
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionDate(transactionDate)
                .transactionAmount(new BigDecimal(transactionAmount));
        ok(() -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionById(getCreatedLoanId(),
                "recoveryPayment", request));
    }

    @Then("Initiating a recovery payment of {string} on the Working Capital loan on {string} results an error with the following data:")
    public void recoveryPaymentWorkingCapitalError(final String transactionAmount, final String transactionDate, final DataTable table) {
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionDate(transactionDate)
                .transactionAmount(new BigDecimal(transactionAmount));
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "recoveryPayment", request));
        if (table != null) {
            verifyErrorResponse(exception, table);
        }
    }

    @When("Admin undoes the last recovery payment on the Working Capital loan")
    public void undoLastRecoveryPaymentWorkingCapitalLoan() {
        final Long loanId = getCreatedLoanId();
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest();
        ok(() -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId,
                latestActiveRecoveryPaymentTransaction().getId(), "undo", request));
    }

    private GetWorkingCapitalLoanTransactionIdResponse latestActiveRecoveryPaymentTransaction() {
        final GetWorkingCapitalLoanTransactionsResponse body = retrieveLoanTransactions(getCreatedLoanId());
        if (body.getContent() == null || body.getContent().isEmpty()) {
            throw new IllegalStateException("No Working Capital Loan transactions found");
        }
        return body.getContent().stream()
                .filter(t -> t.getType() != null && "loanTransactionType.recoveryRepayment".equals(t.getType().getCode()))
                .filter(t -> !Boolean.TRUE.equals(t.getReversed()))
                .max(Comparator.comparing(GetWorkingCapitalLoanTransactionIdResponse::getId))
                .orElseThrow(() -> new IllegalStateException("Active recovery payment transaction not found on loan"));
    }

    @Then("Initiating write-off undo of the Working Capital loan results an error with the following data:")
    public void initiateWriteOffUndoWorkingCapitalError(final DataTable table) {
        final Long loanId = getCreatedLoanId();

        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest();
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "undoWriteOff", request));
        if (table != null) {
            verifyErrorResponse(exception, table);
        }
    }

    @And("Admin successfully disburse the Working Capital loan on {string} with {string} EUR transaction amount")
    public void disburseWCLoan(String actualDisbursementDate, String transactionAmount) {
        PostWorkingCapitalLoansLoanIdRequest disburseRequest = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate)//
                .transactionAmount(new BigDecimal(transactionAmount));
        testContext().set(TestContextKey.LOAN_DISBURSE_REQUEST, disburseRequest);

        executeStateTransition("disburse", disburseRequest, TestContextKey.LOAN_DISBURSE_RESPONSE, false);
        verifyStateTransitionSuccess(TestContextKey.LOAN_DISBURSE_RESPONSE, "disbursement");
        checkChangesExpectedStatus(TestContextKey.LOAN_DISBURSE_RESPONSE, ACTIVE);
    }

    @And("Admin successfully disburse the Working Capital loan on {string} with {string} EUR transaction amount and {string} payment type")
    public void disburseWCLoanWithPaymentType(final String actualDisbursementDate, final String transactionAmount,
            final String paymentTypeName) {
        final long paymentTypeId = paymentTypeResolver.resolve(DefaultPaymentType.valueOf(paymentTypeName));
        final PostWorkingCapitalLoansLoanIdRequest disburseRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanDisburseRequest() //
                .actualDisbursementDate(actualDisbursementDate) //
                .transactionAmount(new BigDecimal(transactionAmount)) //
                .paymentDetails(
                        new PostWorkingCapitalLoansLoanIdDisbursementPaymentDetails().paymentTypeId(Math.toIntExact(paymentTypeId)));
        testContext().set(TestContextKey.LOAN_DISBURSE_REQUEST, disburseRequest);

        executeStateTransition("disburse", disburseRequest, TestContextKey.LOAN_DISBURSE_RESPONSE, false);
        verifyStateTransitionSuccess(TestContextKey.LOAN_DISBURSE_RESPONSE, "disbursement");
        checkChangesExpectedStatus(TestContextKey.LOAN_DISBURSE_RESPONSE, ACTIVE);
    }

    @And("Admin successfully disburse the Working Capital loan by externalId on {string} with {string} EUR transaction amount")
    public void disburseWCLoanByExternalId(String actualDisbursementDate, String transactionAmount) {
        PostWorkingCapitalLoansLoanIdRequest disburseRequest = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate)//
                .transactionAmount(new BigDecimal(transactionAmount));
        testContext().set(TestContextKey.LOAN_DISBURSE_REQUEST, disburseRequest);

        executeStateTransition("disburse", disburseRequest, TestContextKey.LOAN_DISBURSE_RESPONSE, true);
        verifyStateTransitionSuccess(TestContextKey.LOAN_DISBURSE_RESPONSE, "disbursement");
        checkChangesExpectedStatus(TestContextKey.LOAN_DISBURSE_RESPONSE, ACTIVE);
    }

    @And("Admin successfully disburse the Working Capital loan on {string} with {string} EUR transaction amount and valid classification")
    public void disburseWCLoanWithClassification(final String actualDisbursementDate, final String transactionAmount) {
        final Long classificationCodeId = codeHelper.retrieveCodeByName(WC_DISBURSE_CLASSIFICATION_CODE_NAME).getId();
        final PostCodeValueDataResponse codeValue = codeHelper.createCodeValue(classificationCodeId,
                new PostCodeValuesDataRequest().name(Utils.randomStringGenerator("WCL_CLS_", 8)).isActive(true).position(0));
        final Long classificationId = codeValue.getSubResourceId();
        testContext().set(WC_DISBURSE_CLASSIFICATION_ID, classificationId);

        final PostWorkingCapitalLoansLoanIdRequest disburseRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanDisburseRequest().actualDisbursementDate(actualDisbursementDate)//
                .transactionAmount(new BigDecimal(transactionAmount))//
                .classificationId(classificationId);
        testContext().set(TestContextKey.LOAN_DISBURSE_REQUEST, disburseRequest);

        executeStateTransition("disburse", disburseRequest, TestContextKey.LOAN_DISBURSE_RESPONSE, false);
        verifyStateTransitionSuccess(TestContextKey.LOAN_DISBURSE_RESPONSE, "disbursement");
        checkChangesExpectedStatus(TestContextKey.LOAN_DISBURSE_RESPONSE, ACTIVE);
    }

    @Then("Verify Working Capital loan disbursement was successful on {string} with {string} EUR transaction amount")
    public void checkDisbursementData(String actualDisbursementDate, String transactionAmount) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getLoanId();

        GetWorkingCapitalLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.workingCapitalLoans().retrieveWorkingCapitalLoanById(loanId));
        String getLoanStatus = loanDetailsResponse.getStatus().getValue();
        assertThat(getLoanStatus.toUpperCase(Locale.ROOT)).isEqualTo(ACTIVE.name());

        GetDisbursementDetail disbursementDetails = loanDetailsResponse.getDisbursementDetails().stream().findFirst()
                .orElseThrow(() -> new RuntimeException(""));
        String formattedDate = disbursementDetails.getActualDisbursementDate().format(FORMATTER);
        assertThat(formattedDate).isEqualTo(actualDisbursementDate);
        assertThat(disbursementDetails.getActualAmount().compareTo(new BigDecimal(transactionAmount))).isEqualTo(0);
    }

    @And("Admin successfully disburse the Working Capital loan on {string} with {string} EUR transaction amount and {string} discount amount")
    public void disburseWCLoanWithDiscount(String actualDisbursementDate, String transactionAmount, String discountAmount) {
        PostWorkingCapitalLoansLoanIdRequest disburseRequest = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate)//
                .discountAmount(new BigDecimal(discountAmount)).transactionAmount(new BigDecimal(transactionAmount));
        testContext().set(TestContextKey.LOAN_DISBURSE_REQUEST, disburseRequest);

        executeStateTransition("disburse", disburseRequest, TestContextKey.LOAN_DISBURSE_RESPONSE, false);
        verifyStateTransitionSuccess(TestContextKey.LOAN_DISBURSE_RESPONSE, "disbursement");
        checkChangesExpectedStatus(TestContextKey.LOAN_DISBURSE_RESPONSE, ACTIVE);
    }

    @When("Admin successfully disburse the Working Capital loan on {string} with {string} EUR transaction amount and {string} discount amount and a random discountExternalId")
    public void disburseWCLoanWithDiscountAndRandomDiscountExternalId(final String actualDisbursementDate, final String transactionAmount,
            final String discountAmount) {
        final String randomDiscountExternalId = Utils.randomStringGenerator("TestDiscountExtId_", 10);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_DISBURSE_DISCOUNT_EXTERNAL_ID_USER_GENERATED, randomDiscountExternalId);

        final PostWorkingCapitalLoansLoanIdRequest disburseRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanDisburseRequest() //
                .actualDisbursementDate(actualDisbursementDate) //
                .transactionAmount(new BigDecimal(transactionAmount)) //
                .discountAmount(new BigDecimal(discountAmount)) //
                .discountExternalId(randomDiscountExternalId);
        testContext().set(TestContextKey.LOAN_DISBURSE_REQUEST, disburseRequest);

        executeStateTransition("disburse", disburseRequest, TestContextKey.LOAN_DISBURSE_RESPONSE, false);
        verifyStateTransitionSuccess(TestContextKey.LOAN_DISBURSE_RESPONSE, "disbursement");
        checkChangesExpectedStatus(TestContextKey.LOAN_DISBURSE_RESPONSE, ACTIVE);
    }

    @Then("Initiating disbursement on {string} with {string} EUR transaction amount and {string} discount amount reusing the previously shared discountExternalId on Working Capital loan results an error with the following data:")
    public void initiateDisbursementReusingSharedDiscountExternalIdResultsAnError(final String actualDisbursementDate,
            final String transactionAmount, final String discountAmount, final DataTable table) {
        final String sharedDiscountExternalId = testContext()
                .get(TestContextKey.WORKING_CAPITAL_LOAN_DISBURSE_DISCOUNT_EXTERNAL_ID_USER_GENERATED);
        final PostWorkingCapitalLoansLoanIdRequest disburseRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanDisburseRequest() //
                .actualDisbursementDate(actualDisbursementDate) //
                .transactionAmount(new BigDecimal(transactionAmount)) //
                .discountAmount(new BigDecimal(discountAmount)) //
                .discountExternalId(sharedDiscountExternalId);
        executeDisburseAndExpectError(disburseRequest, table);
    }

    @Then("Initiating disbursement on {string} with {string} EUR transaction amount and {string} discount amount and discountExternalId {string} on Working Capital loan results an error with the following data:")
    public void initiateDisbursementWithExplicitDiscountExternalIdResultsAnError(final String actualDisbursementDate,
            final String transactionAmount, final String discountAmount, final String discountExternalId, final DataTable table) {
        final PostWorkingCapitalLoansLoanIdRequest disburseRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanDisburseRequest() //
                .actualDisbursementDate(actualDisbursementDate) //
                .transactionAmount(new BigDecimal(transactionAmount)) //
                .discountAmount(new BigDecimal(discountAmount)) //
                .discountExternalId(discountExternalId);
        executeDisburseAndExpectError(disburseRequest, table);
    }

    @Then("Initiating disbursement on {string} with {string} EUR transaction amount and discountExternalId {string} without discountAmount on Working Capital loan results an error with the following data:")
    public void initiateDisbursementWithDiscountExternalIdAndNoDiscountAmountResultsAnError(final String actualDisbursementDate,
            final String transactionAmount, final String discountExternalId, final DataTable table) {
        final PostWorkingCapitalLoansLoanIdRequest disburseRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanDisburseRequest() //
                .actualDisbursementDate(actualDisbursementDate) //
                .transactionAmount(new BigDecimal(transactionAmount)) //
                .discountExternalId(discountExternalId);
        executeDisburseAndExpectError(disburseRequest, table);
    }

    @Then("Initiating disbursement on {string} with {string} EUR transaction amount and {string} discount amount using {string} for both externalId and discountExternalId on Working Capital loan results an error with the following data:")
    public void initiateDisbursementWithSameExternalIdForBothResultsAnError(final String actualDisbursementDate,
            final String transactionAmount, final String discountAmount, final String sharedExternalId, final DataTable table) {
        final PostWorkingCapitalLoansLoanIdRequest disburseRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanDisburseRequest() //
                .actualDisbursementDate(actualDisbursementDate) //
                .transactionAmount(new BigDecimal(transactionAmount)) //
                .discountAmount(new BigDecimal(discountAmount)) //
                .externalId(sharedExternalId) //
                .discountExternalId(sharedExternalId);
        executeDisburseAndExpectError(disburseRequest, table);
    }

    @Then("Disbursing the working capital loan on {string} with {string} amount and {string} discount amount results an error with the following data:")
    public void disburseWorkingCapitalLoanWithDiscountResultsAnError(final String actualDisbursementDate, final String transactionAmount,
            final String discountAmount, final DataTable table) {
        final PostWorkingCapitalLoansLoanIdRequest disburseRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanDisburseRequest() //
                .actualDisbursementDate(actualDisbursementDate) //
                .discountAmount(new BigDecimal(discountAmount)) //
                .transactionAmount(new BigDecimal(transactionAmount));
        executeDisburseAndExpectError(disburseRequest, table);
    }

    private void executeDisburseAndExpectError(final PostWorkingCapitalLoansLoanIdRequest disburseRequest, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoans()
                .stateTransitionWorkingCapitalLoanById(loanId, disburseRequest, Map.of("command", "disburse")));
        verifyErrorResponse(exception, table);
    }

    @Then("Verify Working Capital loan disbursement was successful")
    public void checkDisbursementData() {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getLoanId();

        GetWorkingCapitalLoansLoanIdResponse loanDetailsResponse = ok(
                () -> fineractClient.workingCapitalLoans().retrieveWorkingCapitalLoanById(loanId));
        String getLoanStatus = loanDetailsResponse.getStatus().getValue();
        assertThat(getLoanStatus.toUpperCase(Locale.ROOT)).isEqualTo(ACTIVE.name());

        PostWorkingCapitalLoansLoanIdRequest disburseLoanRequest = testContext().get(TestContextKey.LOAN_DISBURSE_REQUEST);

        GetDisbursementDetail disbursementDetails = loanDetailsResponse.getDisbursementDetails().stream().findFirst()
                .orElseThrow(() -> new RuntimeException(""));
        String formattedDate = disbursementDetails.getActualDisbursementDate().format(FORMATTER);
        assertThat(formattedDate).isEqualTo(disburseLoanRequest.getActualDisbursementDate());
        assertThat(disbursementDetails.getActualAmount().compareTo(disburseLoanRequest.getTransactionAmount())).isEqualTo(0);
    }

    @Then("Verify Working Capital loan disbursement transaction has classification")
    public void verifyDisbursementTransactionHasClassification() {
        final Long expectedClassificationId = testContext().get(WC_DISBURSE_CLASSIFICATION_ID);
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getLoanId();

        final GetWorkingCapitalLoanTransactionsResponse loanTransactionsResponse = ok(
                () -> PageReader.readAllWorkingCapitalLoanTransactions(fineractClient, loanId));
        final GetWorkingCapitalLoanTransactionIdResponse disbursementTransaction = loanTransactionsResponse.getContent().stream()
                .filter(t -> t.getType() != null && "loanTransactionType.disbursement".equals(t.getType().getCode())
                        && !Boolean.TRUE.equals(t.getReversed()))
                .reduce((first, second) -> second).orElseThrow(() -> new IllegalStateException("Disbursement transaction not found"));

        assertThat(disbursementTransaction.getClassification()).as("Disbursement classification").isNotNull();
        assertThat(disbursementTransaction.getClassification().getId()).as("Disbursement classification id")
                .isEqualTo(expectedClassificationId);
    }

    @Then("Admin successfully undo Working Capital disbursal")
    public void undoDisbursalWCLoan() {
        PostWorkingCapitalLoansLoanIdRequest undoDisbursalRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanUndoDisburseRequest();

        executeStateTransition("undodisbursal", undoDisbursalRequest, TestContextKey.LOAN_UNDO_DISBURSE_RESPONSE, false);
        verifyStateTransitionSuccess(TestContextKey.LOAN_UNDO_DISBURSE_RESPONSE, "undoDisbursement");
        checkChangesExpectedStatus(TestContextKey.LOAN_UNDO_DISBURSE_RESPONSE, APPROVED);
    }

    @Then("Admin successfully undo Working Capital disbursal by externalId")
    public void undoDisbursalWCLoanByexternalId() {
        PostWorkingCapitalLoansLoanIdRequest undoDisbursalRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanUndoDisburseRequest();

        executeStateTransition("undodisbursal", undoDisbursalRequest, TestContextKey.LOAN_UNDO_DISBURSE_RESPONSE, true);
        verifyStateTransitionSuccess(TestContextKey.LOAN_UNDO_DISBURSE_RESPONSE, "undoDisbursement");
        checkChangesExpectedStatus(TestContextKey.LOAN_UNDO_DISBURSE_RESPONSE, APPROVED);
    }

    @Then("Undo Working Capital disbursal results an error with the following data:")
    public void undoDisbursalWCLoanResultsAnError(final DataTable table) {
        final PostWorkingCapitalLoansLoanIdRequest undoDisbursalRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanUndoDisburseRequest();

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoans()
                .stateTransitionWorkingCapitalLoanById(getCreatedLoanId(), "undodisbursal", undoDisbursalRequest));

        verifyErrorResponse(exception, table);
        log.info("Verified working capital loan undo disbursal failed with expected error");
    }

    @Then("Working Capital disbursal transaction business event is raised with {string} amount and reversed {string}")
    public void workingCapitalDisbursalTransactionBusinessEventIsRaisedWithAmountAndReversed(final String amount, final String reversed) {
        eventCheckHelper.workingCapitalLoanDisbursalTransactionEventCheck(getCreatedLoanId(), new BigDecimal(amount));
        assertThat(Boolean.parseBoolean(reversed)).isFalse();
    }

    @Then("Working Capital undo disbursal transaction business event is raised with {string} amount and reversed {string}")
    public void workingCapitalUndoDisbursalTransactionBusinessEventIsRaisedWithAmountAndReversed(final String amount,
            final String reversed) {
        eventCheckHelper.workingCapitalLoanUndoDisbursalTransactionEventCheck(getCreatedLoanId(), new BigDecimal(amount));
        assertThat(Boolean.parseBoolean(reversed)).isTrue();
    }

    @Then("WorkingCapitalLoanDiscountFeeTransactionBusinessEvent is raised with amount {string} on {string} date")
    public void checkWorkingCapitalDiscountFeeBusinessEventIsRaised(final String amount, String transactionDate) {
        String resolvedTransactionType = TransactionType.DISCOUNT_FEE.getValue();
        eventCheckHelper.workingCapitalLoanDiscountFeeTransactionEventCheck(getCreatedLoanId(), resolvedTransactionType,
                new BigDecimal(amount), transactionDate);
    }

    @Then("WorkingCapitalLoanDiscountFeeAdjustmentTransactionBusinessEvent is raised with amount {string} on {string} date")
    public void checkWorkingCapitalDiscountFeeAdjustmentBusinessEventIsRaised(final String amount, String transactionDate) {
        String resolvedTransactionType = TransactionType.DISCOUNT_FEE_ADJUSTMENT.getValue();
        eventCheckHelper.workingCapitalLoanDiscountFeeAdjustmentTransactionEventCheck(getCreatedLoanId(), resolvedTransactionType,
                new BigDecimal(amount), transactionDate);
    }

    @Then("a Working Capital Loan Created business event is raised")
    public void aWorkingCapitalLoanCreatedBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanCreatedEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Application Modified business event is raised")
    public void aWorkingCapitalLoanApplicationModifiedBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanApplicationModifiedEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Approved business event is raised")
    public void aWorkingCapitalLoanApprovedBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanApprovedEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Undo Approval business event is raised")
    public void aWorkingCapitalLoanUndoApprovalBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanUndoApprovalEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Rejected business event is raised")
    public void aWorkingCapitalLoanRejectedBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanRejectedEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Undo Disbursal business event is raised")
    public void aWorkingCapitalLoanUndoDisbursalBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanUndoDisbursalEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Status Changed business event is raised")
    public void aWorkingCapitalLoanStatusChangedBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanStatusChangedEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Balance Changed business event is raised")
    public void aWorkingCapitalLoanBalanceChangedBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanBalanceChangedEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Balance Changed business event is raised with charges:")
    public void aWorkingCapitalLoanBalanceChangedBusinessEventIsRaisedWithCharges(final DataTable table) {
        eventCheckHelper.workingCapitalLoanBalanceChangedEventChargesCheck(getCreatedLoanId(), table.asMaps());
    }

    @Then("a Working Capital Loan Balance Changed business event is raised with annual effective interest rate {string}")
    public void aWorkingCapitalLoanBalanceChangedBusinessEventIsRaisedWithAnnualEir(final String expectedAnnualEir) {
        eventCheckHelper.workingCapitalLoanBalanceChangedEventAnnualEirCheck(getCreatedLoanId(), expectedAnnualEir);
    }

    @Then("a Working Capital Loan Balance Changed business event is raised on approval")
    public void aWorkingCapitalLoanBalanceChangedBusinessEventIsRaisedOnApproval() {
        eventCheckHelper.workingCapitalLoanBalanceChangedOnApprovalEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Balance Changed business event is raised on undo approval")
    public void aWorkingCapitalLoanBalanceChangedBusinessEventIsRaisedOnUndoApproval() {
        eventCheckHelper.workingCapitalLoanBalanceChangedOnUndoApprovalEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Period Payment Rate Changed business event is raised")
    public void aWorkingCapitalLoanPeriodPaymentRateChangedBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanPeriodPaymentRateChangedEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Delinquency Schedule Changed business event is raised")
    public void aWorkingCapitalLoanDelinquencyScheduleChangedBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanDelinquencyScheduleChangedEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Breach Schedule Changed business event is raised")
    public void aWorkingCapitalLoanBreachScheduleChangedBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanBreachScheduleChangedEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Breach Past Due Change business event is raised with {string} past due amount")
    public void aWorkingCapitalLoanBreachPastDueChangeBusinessEventIsRaised(final String pastDueAmount) {
        eventCheckHelper.workingCapitalLoanBreachPastDueChangeEventCheck(getCreatedLoanId(), new BigDecimal(pastDueAmount));
    }

    @Then("a Working Capital Loan Breach Change business event is raised with breach flag {string}")
    public void aWorkingCapitalLoanBreachChangeBusinessEventIsRaised(final String breachFlag) {
        eventCheckHelper.workingCapitalLoanBreachChangeEventCheck(getCreatedLoanId(), Boolean.valueOf(breachFlag));
    }

    @Then("a Working Capital Loan Breach Change business event is raised with breach data:")
    public void aWorkingCapitalLoanBreachChangeBusinessEventIsRaisedWithBreachData(final DataTable table) {
        eventCheckHelper.workingCapitalLoanBreachChangeEventWithBreachDataCheck(getCreatedLoanId(), table.asMaps().get(0));
    }

    @Then("a Working Capital Loan Near Breach Change business event is raised with near breach flag {string}")
    public void aWorkingCapitalLoanNearBreachChangeBusinessEventIsRaised(final String nearBreachFlag) {
        eventCheckHelper.workingCapitalLoanNearBreachChangeEventCheck(getCreatedLoanId(), Boolean.valueOf(nearBreachFlag));
    }

    @Then("a Working Capital Loan Delinquency Disable business event is raised")
    public void aWorkingCapitalLoanDelinquencyDisableBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanDelinquencyDisableEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Delinquency Enable business event is raised")
    public void aWorkingCapitalLoanDelinquencyEnableBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanDelinquencyEnableEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Breach Disable business event is raised")
    public void aWorkingCapitalLoanBreachDisableBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanBreachDisableEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Breach Enable business event is raised")
    public void aWorkingCapitalLoanBreachEnableBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanBreachEnableEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Breach Pause business event is raised")
    public void aWorkingCapitalLoanBreachPauseBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanBreachPauseEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Breach Resume business event is raised")
    public void aWorkingCapitalLoanBreachResumeBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanBreachResumeEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Breach Reschedule business event is raised")
    public void aWorkingCapitalLoanBreachRescheduleBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanBreachRescheduleEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Breach Reset business event is raised")
    public void aWorkingCapitalLoanBreachResetBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanBreachResetEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Breach Undo Reset business event is raised")
    public void aWorkingCapitalLoanBreachUndoResetBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanBreachUndoResetEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Delinquency Pause business event is raised")
    public void aWorkingCapitalLoanDelinquencyPauseBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanDelinquencyPauseEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Delinquency Resume business event is raised")
    public void aWorkingCapitalLoanDelinquencyResumeBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanDelinquencyResumeEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Delinquency Reschedule business event is raised")
    public void aWorkingCapitalLoanDelinquencyRescheduleBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanDelinquencyRescheduleEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Delinquency Reset business event is raised")
    public void aWorkingCapitalLoanDelinquencyResetBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanDelinquencyResetEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Delinquency Undo Reset business event is raised")
    public void aWorkingCapitalLoanDelinquencyUndoResetBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanDelinquencyUndoResetEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Charge Off business event is raised with {string} charge off date")
    public void aWorkingCapitalLoanChargeOffBusinessEventIsRaised(final String chargedOffOnDate) {
        eventCheckHelper.workingCapitalLoanChargeOffEventCheck(getCreatedLoanId(), chargedOffOnDate);
    }

    @Then("a Working Capital Loan Undo Charge Off business event is raised")
    public void aWorkingCapitalLoanUndoChargeOffBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanUndoChargeOffEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Fraud Changed business event is raised")
    public void aWorkingCapitalLoanFraudChangedBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanFraudChangedEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Payout Refund transaction business event is raised with {string} EUR amount")
    public void aWorkingCapitalLoanPayoutRefundTransactionBusinessEventIsRaised(final String amount) {
        eventCheckHelper.workingCapitalLoanPayoutRefundTransactionEventCheck(getCreatedLoanId(), new BigDecimal(amount));
    }

    @Then("a Working Capital Loan Repayment transaction business event is raised with {string} EUR amount")
    public void aWorkingCapitalLoanRepaymentTransactionBusinessEventIsRaised(final String amount) {
        eventCheckHelper.workingCapitalLoanRepaymentTransactionEventCheck(getCreatedLoanId(), new BigDecimal(amount));
    }

    @Then("a Working Capital Loan Goodwill Credit transaction business event is raised with {string} EUR amount")
    public void aWorkingCapitalLoanGoodwillCreditTransactionBusinessEventIsRaised(final String amount) {
        eventCheckHelper.workingCapitalLoanGoodwillCreditTransactionEventCheck(getCreatedLoanId(), new BigDecimal(amount));
    }

    @Then("a Working Capital Loan Adjust Transaction business event is raised for the reversed {string} transaction")
    public void aWorkingCapitalLoanAdjustTransactionBusinessEventIsRaisedForReversal(final String transactionType) {
        eventCheckHelper.workingCapitalLoanAdjustTransactionReversalEventCheck(getCreatedLoanId(), transactionType);
    }

    @Then("a Working Capital Loan Adjust Transaction business event for the reversed {string} transaction on {string} has the following charge paid-by data:")
    public void aWorkingCapitalLoanAdjustTransactionBusinessEventForReversalHasChargePaidByData(final String transactionType,
            final String transactionDate, final DataTable table) {
        final GetWorkingCapitalLoanTransactionIdResponse transaction = findSingleTransaction(transactionType, transactionDate, true);
        final List<List<String>> data = table.asLists();
        final List<String> headers = data.get(0);
        eventCheckHelper.workingCapitalLoanAdjustTransactionChargePaidByCheck(transaction.getId(),
                paidBy -> fetchChargePaidByValues(headers, paidBy.getName(), paidBy.getAmount()), data.subList(1, data.size()));
    }

    @Then("a Working Capital Loan Adjust Transaction business event is raised for the {string} transaction on {string} with principal portion changed from {string} to {string} and fee portion changed from {string} to {string}")
    public void aWorkingCapitalLoanAdjustTransactionBusinessEventIsRaisedForReprocess(final String transactionType,
            final String transactionDate, final String previousPrincipalPortion, final String newPrincipalPortion,
            final String previousFeeChargesPortion, final String newFeeChargesPortion) {
        eventCheckHelper.workingCapitalLoanAdjustTransactionReprocessEventCheck(getCreatedLoanId(), transactionType, transactionDate,
                new BigDecimal(previousPrincipalPortion), new BigDecimal(newPrincipalPortion), new BigDecimal(previousFeeChargesPortion),
                new BigDecimal(newFeeChargesPortion));
    }

    @Then("BulkBusinessEvent is raised on {string} with {int} WorkingCapitalLoanAdjustTransactionBusinessEvent")
    public void bulkBusinessEventIsRaisedWithWorkingCapitalLoanAdjustTransactionBusinessEvents(final String businessDate,
            final int expectedCount) {
        eventCheckHelper.workingCapitalLoanAdjustTransactionBulkEventCheck(getCreatedLoanId(), LocalDate.parse(businessDate, FORMATTER),
                expectedCount);
    }

    @Then("a Working Capital Loan Adjust Transaction business event is not raised for the {string} transaction on {string}")
    public void aWorkingCapitalLoanAdjustTransactionBusinessEventIsNotRaisedForTransaction(final String transactionType,
            final String transactionDate) {
        eventCheckHelper.workingCapitalLoanAdjustTransactionNotRaisedCheck(getCreatedLoanId(), transactionType, transactionDate);
    }

    @Then("a Working Capital Loan Accrual transaction business event is raised with {string} EUR amount")
    public void aWorkingCapitalLoanAccrualTransactionBusinessEventIsRaised(final String amount) {
        eventCheckHelper.workingCapitalLoanAccrualTransactionEventCheck(getCreatedLoanId(), new BigDecimal(amount));
    }

    @Then("a Working Capital Loan Accrual Adjustment transaction business event is raised with {string} EUR amount")
    public void aWorkingCapitalLoanAccrualAdjustmentTransactionBusinessEventIsRaised(final String amount) {
        eventCheckHelper.workingCapitalLoanAccrualAdjustmentTransactionEventCheck(getCreatedLoanId(), new BigDecimal(amount));
    }

    @Then("a Working Capital Loan Write Off transaction business event is raised with {string} EUR amount")
    public void aWorkingCapitalLoanWriteOffTransactionBusinessEventIsRaised(final String amount) {
        eventCheckHelper.workingCapitalLoanWriteOffTransactionEventCheck(getCreatedLoanId(), new BigDecimal(amount));
    }

    @Then("a Working Capital Loan Undo Write Off transaction business event is raised with {string} EUR amount")
    public void aWorkingCapitalLoanUndoWriteOffTransactionBusinessEventIsRaised(final String amount) {
        eventCheckHelper.workingCapitalLoanUndoWriteOffTransactionEventCheck(getCreatedLoanId(), new BigDecimal(amount));
    }

    @Then("a Working Capital Loan Charge Adjustment transaction business event is raised with {string} EUR amount")
    public void aWorkingCapitalLoanChargeAdjustmentTransactionBusinessEventIsRaised(final String amount) {
        eventCheckHelper.workingCapitalLoanChargeAdjustmentTransactionEventCheck(getCreatedLoanId(), new BigDecimal(amount));
    }

    @Then("a Working Capital Loan Charge Waiver transaction business event is raised with {string} EUR amount")
    public void aWorkingCapitalLoanChargeWaiverTransactionBusinessEventIsRaised(final String amount) {
        eventCheckHelper.workingCapitalLoanChargeWaiverTransactionEventCheck(getCreatedLoanId(), new BigDecimal(amount));
    }

    @Then("a Working Capital Loan Charge Off transaction business event is raised with {string} EUR amount")
    public void aWorkingCapitalLoanChargeOffTransactionBusinessEventIsRaised(final String amount) {
        eventCheckHelper.workingCapitalLoanChargeOffTransactionEventCheck(getCreatedLoanId(), new BigDecimal(amount));
    }

    @Then("a Working Capital Loan Undo Write-Off transaction business event is raised")
    public void aWorkingCapitalLoanUndoWriteOffTransactionBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanUndoWriteOffTransactionEventCheck(getCreatedLoanId(), null);
    }

    @Then("a Working Capital Loan Recovery Payment transaction business event is raised with {string} EUR amount")
    public void aWorkingCapitalLoanRecoveryPaymentTransactionBusinessEventIsRaised(final String amount) {
        eventCheckHelper.workingCapitalLoanRecoveryPaymentTransactionEventCheck(getCreatedLoanId(), new BigDecimal(amount));
    }

    @Then("a Working Capital Loan Discount Fee Amortization transaction business event is raised on {string}")
    public void aWorkingCapitalLoanDiscountFeeAmortizationTransactionBusinessEventIsRaised(final String transactionDate) {
        eventCheckHelper.workingCapitalLoanDiscountFeeAmortizationTransactionEventCheck(getCreatedLoanId(), transactionDate);
    }

    @Then("a Working Capital Loan Discount Fee Amortization Adjustment transaction business event is raised on {string}")
    public void aWorkingCapitalLoanDiscountFeeAmortizationAdjustmentTransactionBusinessEventIsRaised(final String transactionDate) {
        eventCheckHelper.workingCapitalLoanDiscountFeeAmortizationAdjustmentTransactionEventCheck(getCreatedLoanId(), transactionDate);
    }

    @Then("a Working Capital Loan Add Charge business event is raised for charge {string} with {string} EUR amount")
    public void aWorkingCapitalLoanAddChargeBusinessEventIsRaised(final String chargeName, final String amount) {
        eventCheckHelper.workingCapitalLoanAddChargeEventCheck(getCreatedLoanId(), chargeName, new BigDecimal(amount));
    }

    @Then("a Working Capital Loan Add Charge business event is raised for {string} charge {string} with {string} EUR amount")
    public void aWorkingCapitalLoanAddChargeBusinessEventIsRaised(final String isPenalty, final String chargeName, final String amount) {
        eventCheckHelper.workingCapitalLoanAddChargeEventCheck(getCreatedLoanId(), isPenalty, chargeName, new BigDecimal(amount));
    }

    @Then("Working Capital Loan Journal Entry Created business events are raised with balanced debits and credits")
    public void workingCapitalLoanJournalEntryCreatedBusinessEventsAreRaised() {
        eventCheckHelper.workingCapitalLoanJournalEntriesEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Delinquency Range Change business event is raised")
    public void aWorkingCapitalLoanDelinquencyRangeChangeBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanDelinquencyRangeChangeEventCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Delinquency Range Change business event is raised naming the delinquency range")
    public void aWorkingCapitalLoanDelinquencyRangeChangeBusinessEventIsRaisedNamingTheDelinquencyRange() {
        eventCheckHelper.workingCapitalLoanDelinquencyRangeChangeEventNamesRangeCheck(getCreatedLoanId());
    }

    @Then("Working Capital Loan Delinquency Range Change business event is raised with delinquency data:")
    public void aWorkingCapitalLoanDelinquencyRangeChangeBusinessEventIsRaisedWithDelinquencyData(final DataTable table) {
        eventCheckHelper.workingCapitalLoanDelinquencyRangeChangeEventWithDelinquencyDataCheck(getCreatedLoanId(), table.asMaps().get(0));
    }

    @Then("a Working Capital Loan Balance Changed business event is raised with transaction type totals:")
    public void aWorkingCapitalLoanBalanceChangedBusinessEventIsRaisedWithTransactionTypeTotals(final DataTable table) {
        eventCheckHelper.workingCapitalLoanBalanceChangedEventSummaryTotalsCheck(getCreatedLoanId(), table.asMaps().get(0));
    }

    @Then("a Working Capital Loan Balance Changed business event is raised where charge accrual fields are not populated")
    public void aWorkingCapitalLoanBalanceChangedBusinessEventIsRaisedWithoutChargeAccrualFields() {
        eventCheckHelper.workingCapitalLoanBalanceChangedEventChargesWithoutAccrualCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Disbursal business event is raised with loan details matching the API")
    public void aWorkingCapitalLoanDisbursalBusinessEventIsRaisedWithLoanDetailsMatchingTheApi() {
        eventCheckHelper.workingCapitalLoanDisbursalEventDeepPayloadCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Status Changed business event is raised with timeline matching the API")
    public void aWorkingCapitalLoanStatusChangedBusinessEventIsRaisedWithTimelineMatchingTheApi() {
        eventCheckHelper.workingCapitalLoanStatusChangedEventTimelineCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Status Changed business event is raised with overpaidOnDate matching the API")
    public void aWorkingCapitalLoanStatusChangedBusinessEventIsRaisedWithOverpaidOnDateMatchingTheApi() {
        eventCheckHelper.workingCapitalLoanStatusChangedEventOverpaidOnDateCheck(getCreatedLoanId());
    }

    @Then("a Working Capital Loan Balance Changed business event is raised with the delinquency pause periods")
    public void aWorkingCapitalLoanBalanceChangedBusinessEventIsRaisedWithDelinquencyPausePeriods() {
        eventCheckHelper.workingCapitalLoanBalanceChangedEventPausePeriodsCheck(getCreatedLoanId());
    }

    @Then("no Working Capital Loan Status Changed business event is raised")
    public void noWorkingCapitalLoanStatusChangedBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanStatusChangedEventNotRaisedCheck(getCreatedLoanId());
    }

    @Then("no Working Capital Loan Breach Past Due Change business event is raised")
    public void noWorkingCapitalLoanBreachPastDueChangeBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanBreachPastDueChangeEventNotRaisedCheck(getCreatedLoanId());
    }

    @Then("no Working Capital Loan Breach Change business event is raised")
    public void noWorkingCapitalLoanBreachChangeBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanBreachChangeEventNotRaisedCheck(getCreatedLoanId());
    }

    @Then("no Working Capital Loan Near Breach Change business event is raised")
    public void noWorkingCapitalLoanNearBreachChangeBusinessEventIsRaised() {
        eventCheckHelper.workingCapitalLoanNearBreachChangeEventNotRaisedCheck(getCreatedLoanId());
    }

    @Then("Admin fails to disburse the Working Capital loan on {string} with {string} EUR transaction amount because of not approved")
    public void disburseWCLoanFailureWithNotApproved(String actualDisbursementDate, String transactionAmount) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PostWorkingCapitalLoansLoanIdRequest disburseRequest = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount));

        CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoans().stateTransitionWorkingCapitalLoanById(loanId,
                disburseRequest, Map.of("command", "disburse")));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.dateFailureErrorCodeMsg()).isEqualTo(400);
        assertThat(exception.getDeveloperMessage())
                .contains(ErrorMessageHelper.disburseNotApprovedFailure(SUBMITTED_AND_PENDING_APPROVAL.name()));
    }

    @Then("Admin fails to disburse the Working Capital loan on {string} with {string} EUR transaction amount because of loan status {string} with status code {int}")
    public void disburseWCLoanFailureDueToStatus(String actualDisbursementDate, String transactionAmount, String loanStatus,
            int statusCode) {
        disburseWCLoanFailure(actualDisbursementDate, transactionAmount, statusCode,
                ErrorMessageHelper.disburseNotApprovedFailure(loanStatus));
    }

    @Then("Admin fails to disburse the Working Capital loan on {string} with {string} EUR transaction amount with invalid data outcomes with error message {string}")
    public void disburseWCLoanFailureWithInvalidData(String actualDisbursementDate, String transactionAmount,
            String errorMessageDescription) {
        String errorMessage = ErrorMessageHelper.disburseDateFailure(errorMessageDescription);
        disburseWCLoanFailure(actualDisbursementDate, transactionAmount, 400, errorMessage);
    }

    @Then("Admin fails to disburse the Working Capital loan on {string} with {string} EUR transaction amount without mandatory data outcomes with error message {string}")
    public void disburseWCLoanFailureWithoutMandatoryData(String actualDisbursementDate, String transactionAmount, String errorMessage) {
        disburseWCLoanFailure(actualDisbursementDate, transactionAmount, 400, errorMessage);
    }

    @Then("Admin fails to undo disbursal the Working Capital loan due to loan status {string}")
    public void undoDisbursalWCLoanFailure(String actualLoanStatus) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        PostWorkingCapitalLoansLoanIdRequest undoDisbursalRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanUndoDisburseRequest();

        CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoans().stateTransitionWorkingCapitalLoanById(loanId,
                undoDisbursalRequest, Map.of("command", "undodisbursal")));
        assertThat(exception.getStatus()).as(ErrorMessageHelper.undoDisbursalDisallowedFailure(actualLoanStatus)).isEqualTo(400);
        assertThat(exception.getDeveloperMessage()).contains(ErrorMessageHelper.undoDisbursalDisallowedFailure(actualLoanStatus));
    }

    @And("Admin adds Discount fee with {string} amount on Working Capital loan account for last disbursement")
    public void addDiscountFeeWCLoanDisbursement(String discountAmount) {
        PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);

        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedResourceId(lastDisbursementResponse.getResourceId())
                .transactionAmount(new BigDecimal(discountAmount));

        final PostWorkingCapitalLoanTransactionsResponse response = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "discountFee", request));
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_DISCOUNT_FEE_RESPONSE, response);
    }

    @When("Admin adds Discount fee with {string} amount and a random externalId on Working Capital loan account for last disbursement")
    public void addDiscountFeeWCLoanDisbursementWithRandomExternalId(final String discountAmount) {
        final PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        final String randomExternalId = Utils.randomStringGenerator("TestDiscountFeeExtId_", 10);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_DISCOUNT_FEE_EXTERNAL_ID_USER_GENERATED, randomExternalId);

        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedResourceId(lastDisbursementResponse.getResourceId())
                .transactionAmount(new BigDecimal(discountAmount)).externalId(randomExternalId);

        final PostWorkingCapitalLoanTransactionsResponse response = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "discountFee", request));
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_DISCOUNT_FEE_RESPONSE, response);
    }

    @When("Admin adds Discount fee with {string} amount, a random externalId, {string} classification and {string} payment type by loan and disbursement external-ids on Working Capital loan account")
    public void addDiscountFeeByLoanAndDisbursementExternalIds(final String discountAmount, final String classificationCodeValueName,
            final String paymentTypeName) {
        final PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        Assertions.assertNotNull(lastDisbursementResponse);
        final PostWorkingCapitalLoansLoanIdRequest lastDisbursementRequest = testContext().get(TestContextKey.LOAN_DISBURSE_REQUEST);
        final String randomExternalId = Utils.randomStringGenerator("TestDiscountFeeExtId_", 10);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_DISCOUNT_FEE_EXTERNAL_ID_USER_GENERATED, randomExternalId);

        final String loanExternalId = retrieveLoanExternalId(getCreatedLoanId());
        final Long classificationId = getClassificationCodeValueId(CodeNames.WORKING_CAPITAL_DISCOUNT_FEE_CLASSIFICATION.getValue(),
                classificationCodeValueName);
        final long paymentTypeId = paymentTypeResolver.resolve(DefaultPaymentType.valueOf(paymentTypeName));
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanTransactionCommandRequest().transactionDate(lastDisbursementRequest.getActualDisbursementDate())
                .transactionAmount(new BigDecimal(discountAmount)).note("Discount applied").externalId(randomExternalId)
                .classificationId(classificationId)
                .paymentDetails(new PostWorkingCapitalLoanTransactionsPaymentDetailRequest().paymentTypeId(paymentTypeId));

        final ExecuteWorkingCapitalLoanTransactionCommandResponse response = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanExternalIdTransactionExternalId(loanExternalId,
                        lastDisbursementResponse.getResourceExternalId(), "discountFee", request));
        assertThat(response.getResourceId()).as("the created Discount Fee must come back with a transaction id").isNotNull();
        rememberLastWorkingCapitalTransaction(TransactionType.DISCOUNT_FEE.getValue(), lastDisbursementRequest.getActualDisbursementDate(),
                request.getTransactionAmount());
    }

    @When("Admin adds Discount fee with {string} amount by loan external-id and the disbursement external resource id on Working Capital loan account")
    public void addDiscountFeeByLoanExternalIdAndDisbursementExternalResourceId(final String discountAmount) {
        final PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        Assertions.assertNotNull(lastDisbursementResponse);
        final String loanExternalId = retrieveLoanExternalId(getCreatedLoanId());

        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedExternalResourceId(lastDisbursementResponse.getResourceExternalId())
                .transactionAmount(new BigDecimal(discountAmount));

        final PostWorkingCapitalLoanTransactionsResponse response = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionByExternalId(loanExternalId, "discountFee", request));
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_DISCOUNT_FEE_RESPONSE, response);
    }

    @When("Admin adds Discount fee adjustment with {string} amount by loan external-id and the discount fee external resource id on Working Capital loan account")
    public void addDiscountFeeAdjustmentByLoanExternalIdAndDiscountFeeExternalResourceId(final String adjustmentAmount) {
        final String loanExternalId = retrieveLoanExternalId(getCreatedLoanId());
        final String discountFeeExternalId = latestActiveTransactionOfType(TransactionType.DISCOUNT_FEE).getExternalId();

        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedExternalResourceId(discountFeeExternalId)
                .transactionAmount(new BigDecimal(adjustmentAmount));

        ok(() -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionByExternalId(loanExternalId,
                "discountFeeAdjustment", request));
    }

    @Then("Adding Discount fee with {string} amount by both the disbursement id and its external resource id on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeByBothRelatedResourceReferencesResultsAnError(final String discountAmount, final DataTable table) {
        final PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        Assertions.assertNotNull(lastDisbursementResponse);

        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedResourceId(lastDisbursementResponse.getResourceId())
                .relatedExternalResourceId(lastDisbursementResponse.getResourceExternalId())
                .transactionAmount(new BigDecimal(discountAmount));

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "discountFee", request));
        verifyErrorResponse(exception, table);
    }

    @Then("Adding Discount fee with {string} amount by an unknown external resource id on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeByUnknownExternalResourceIdResultsAnError(final String discountAmount, final DataTable table) {
        addingDiscountFeeByExternalResourceIdResultsAnError(discountAmount, NON_EXISTENT_TRANSACTION_EXTERNAL_ID, table);
    }

    @Then("Adding Discount fee with {string} amount by the stored disbursement external resource id on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeByStoredDisbursementExternalResourceIdResultsAnError(final String discountAmount, final DataTable table) {
        final String storedDisbursementExternalId = testContext().get(WC_STORED_DISBURSEMENT_TRANSACTION_EXTERNAL_ID);
        Assertions.assertNotNull(storedDisbursementExternalId, "A disbursement transaction external-id must be stored by a prior step");
        addingDiscountFeeByExternalResourceIdResultsAnError(discountAmount, storedDisbursementExternalId, table);
    }

    private void addingDiscountFeeByExternalResourceIdResultsAnError(final String discountAmount, final String relatedExternalResourceId,
            final DataTable table) {
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedExternalResourceId(relatedExternalResourceId)
                .transactionAmount(new BigDecimal(discountAmount));

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "discountFee", request));
        verifyErrorResponse(exception, table);
    }

    @Then("Adding Discount fee with {string} amount by the last repayment external resource id on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeByLastRepaymentExternalResourceIdResultsAnError(final String discountAmount, final DataTable table) {
        final String repaymentExternalId = latestActiveTransactionOfType(TransactionType.REPAYMENT).getExternalId();
        addingDiscountFeeByExternalResourceIdResultsAnError(discountAmount, repaymentExternalId, table);
    }

    @Then("Adding Discount fee adjustment with {string} amount by the disbursement external resource id on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeAdjustmentByDisbursementExternalResourceIdResultsAnError(final String adjustmentAmount,
            final DataTable table) {
        final PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        Assertions.assertNotNull(lastDisbursementResponse);

        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedExternalResourceId(lastDisbursementResponse.getResourceExternalId())
                .transactionAmount(new BigDecimal(adjustmentAmount));

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "discountFeeAdjustment", request));
        verifyErrorResponse(exception, table);
    }

    @Then("Adding Discount fee with {string} amount without a related resource on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeWithoutRelatedResourceResultsAnError(final String discountAmount, final DataTable table) {
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionAmount(new BigDecimal(discountAmount));

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "discountFee", request));
        verifyErrorResponse(exception, table);
    }

    @Then("Adding Discount fee adjustment with {string} amount without a related resource on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeAdjustmentWithoutRelatedResourceResultsAnError(final String adjustmentAmount, final DataTable table) {
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionAmount(new BigDecimal(adjustmentAmount));

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "discountFeeAdjustment", request));
        verifyErrorResponse(exception, table);
    }

    @Then("Adding Discount fee with {string} amount reusing the previously shared externalId on Working Capital loan account for last disbursement results an error with the following data:")
    public void addDiscountFeeReusingSharedExternalIdResultsAnError(final String discountAmount, final DataTable table) {
        final PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        final String sharedExternalId = testContext().get(TestContextKey.WORKING_CAPITAL_LOAN_DISCOUNT_FEE_EXTERNAL_ID_USER_GENERATED);

        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedResourceId(lastDisbursementResponse.getResourceId())
                .transactionAmount(new BigDecimal(discountAmount)).externalId(sharedExternalId);

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "discountFee", request));
        verifyErrorResponse(exception, table);
    }

    @Then("Active Discount Fee transactions contain the user-generated externalId from DISCOUNTFEE")
    public void activeDiscountFeeTransactionsContainUserGeneratedExternalIdFromDiscountFee() {
        assertDiscountFeeContainsExpectedExternalId(TestContextKey.WORKING_CAPITAL_LOAN_DISCOUNT_FEE_EXTERNAL_ID_USER_GENERATED);
    }

    @Then("Active Discount Fee transactions contain the user-generated discountExternalId from disburse")
    public void activeDiscountFeeTransactionsContainUserGeneratedDiscountExternalIdFromDisburse() {
        assertDiscountFeeContainsExpectedExternalId(TestContextKey.WORKING_CAPITAL_LOAN_DISBURSE_DISCOUNT_EXTERNAL_ID_USER_GENERATED);
    }

    private void assertDiscountFeeContainsExpectedExternalId(final String testContextKey) {
        final String expectedExternalId = testContext().get(testContextKey);
        assertThat(expectedExternalId) //
                .as("Expected externalId must be set in test context under key `%s` by a prior setup step", testContextKey) //
                .isNotBlank();
        final List<GetWorkingCapitalLoanTransactionIdResponse> activeDiscounts = fetchActiveDiscountFeeTransactions();
        assertActiveDiscountFeeTransactionsNotEmpty(activeDiscounts);
        assertThat(activeDiscounts) //
                .as("Active Discount Fee transactions must contain one with the expected externalId %s", expectedExternalId) //
                .extracting(GetWorkingCapitalLoanTransactionIdResponse::getExternalId) //
                .contains(expectedExternalId);
    }

    @Then("All active Discount Fee transactions have an auto-generated externalId")
    public void allActiveDiscountFeeTransactionsHaveAutoGeneratedExternalId() {
        final List<GetWorkingCapitalLoanTransactionIdResponse> activeDiscounts = fetchActiveDiscountFeeTransactions();
        assertActiveDiscountFeeTransactionsNotEmpty(activeDiscounts);
        assertThat(activeDiscounts) //
                .as("Every active Discount Fee transaction must have a non-blank (auto-generated) externalId") //
                .allSatisfy(txn -> assertThat(txn.getExternalId()).isNotBlank());
    }

    private List<GetWorkingCapitalLoanTransactionIdResponse> fetchActiveDiscountFeeTransactions() {
        return fetchActiveTransactionsOfType(TransactionType.DISCOUNT_FEE);
    }

    private void assertActiveDiscountFeeTransactionsNotEmpty(final List<GetWorkingCapitalLoanTransactionIdResponse> activeDiscounts) {
        assertThat(activeDiscounts).as("At least one active Discount Fee transaction must exist").isNotEmpty();
    }

    @Then("Adding Discount fee with {string} amount on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeWCLoanResultsAnError(final String discountAmount, final DataTable table) {
        final PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        Assertions.assertNotNull(lastDisbursementResponse);

        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedResourceId(lastDisbursementResponse.getResourceId())
                .transactionAmount(new BigDecimal(discountAmount));

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "discountFee", request));
        verifyErrorResponse(exception, table);
    }

    @Then("Adding Discount fee with {string} amount by loan external-id on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeWCLoanByExternalIdResultsAnError(final String discountAmount, final DataTable table) {
        final PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        Assertions.assertNotNull(lastDisbursementResponse);

        final String loanExternalId = retrieveLoanExternalId(getCreatedLoanId());
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedResourceId(lastDisbursementResponse.getResourceId())
                .transactionAmount(new BigDecimal(discountAmount));

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionByExternalId(loanExternalId, "discountFee", request));
        verifyErrorResponse(exception, table);
    }

    @When("Admin adds Discount fee with {string} amount on transaction date {string} on Working Capital loan account")
    public void addDiscountFeeWCLoanOnTransactionDate(final String discountAmount, final String transactionDate) {
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionAmount(new BigDecimal(discountAmount))
                .transactionDate(transactionDate);

        final PostWorkingCapitalLoanTransactionsResponse response = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "discountFee", request));
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_DISCOUNT_FEE_RESPONSE, response);
    }

    @Then("Adding Discount fee with {string} amount on transaction date {string} on Working Capital loan account for last disbursement results an error with the following data:")
    public void addingDiscountFeeWCLoanDisbursementOnTransactionDateResultsAnError(final String discountAmount,
            final String transactionDate, final DataTable table) {
        final PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        Assertions.assertNotNull(lastDisbursementResponse);

        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedResourceId(lastDisbursementResponse.getResourceId())
                .transactionAmount(new BigDecimal(discountAmount)).transactionDate(transactionDate);

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "discountFee", request));
        verifyErrorResponse(exception, table);
    }

    @Then("Adding Discount fee with {string} amount on transaction date {string} on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeWCLoanOnTransactionDateResultsAnError(final String discountAmount, final String transactionDate,
            final DataTable table) {
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionAmount(new BigDecimal(discountAmount))
                .transactionDate(transactionDate);

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "discountFee", request));
        verifyErrorResponse(exception, table);
    }

    @And("Admin stores the last Working Capital loan disbursement transaction id for later reference")
    public void storeLastDisbursementTransactionId() {
        final PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        Assertions.assertNotNull(lastDisbursementResponse, "A disbursement must precede storing its transaction id");
        testContext().set(WC_STORED_DISBURSEMENT_TRANSACTION_ID, lastDisbursementResponse.getResourceId());
        testContext().set(WC_STORED_DISBURSEMENT_TRANSACTION_EXTERNAL_ID, lastDisbursementResponse.getResourceExternalId());
    }

    @Then("Adding Discount fee with {string} amount referencing the stored disbursement transaction id on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeReferencingStoredDisbursementResultsAnError(final String discountAmount, final DataTable table) {
        final Long storedDisbursementId = testContext().get(WC_STORED_DISBURSEMENT_TRANSACTION_ID);
        Assertions.assertNotNull(storedDisbursementId, "A disbursement transaction id must be stored by a prior step");
        addingDiscountFeeReferencingResultsAnError(discountAmount, storedDisbursementId, table);
    }

    @Then("Adding Discount fee with {string} amount referencing the last repayment transaction on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeReferencingLastRepaymentResultsAnError(final String discountAmount, final DataTable table) {
        addingDiscountFeeReferencingResultsAnError(discountAmount, latestActiveTransactionOfType(TransactionType.REPAYMENT).getId(), table);
    }

    @Then("Adding Discount fee with {string} amount referencing a non-existent transaction id on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeReferencingNonExistentTransactionResultsAnError(final String discountAmount, final DataTable table) {
        addingDiscountFeeReferencingResultsAnError(discountAmount, NON_EXISTENT_TRANSACTION_ID, table);
    }

    private void addingDiscountFeeReferencingResultsAnError(final String discountAmount, final Long relatedResourceId,
            final DataTable table) {
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedResourceId(relatedResourceId)
                .transactionAmount(new BigDecimal(discountAmount));

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "discountFee", request));
        verifyErrorResponse(exception, table);
    }

    private GetWorkingCapitalLoanTransactionIdResponse latestActiveTransactionOfType(final TransactionType transactionType) {
        return fetchActiveTransactionsOfType(transactionType).stream() //
                .max(Comparator.comparing(GetWorkingCapitalLoanTransactionIdResponse::getId)) //
                .orElseThrow(() -> new IllegalStateException(
                        "No active " + transactionType.getValue() + " transaction on the Working Capital loan"));
    }

    private List<GetWorkingCapitalLoanTransactionIdResponse> fetchActiveTransactionsOfType(final TransactionType transactionType) {
        final String expectedCode = "loanTransactionType." + transactionType.getValue();
        final List<GetWorkingCapitalLoanTransactionIdResponse> transactions = retrieveLoanTransactions(getCreatedLoanId()).getContent();
        if (transactions == null) {
            return List.of();
        }
        return transactions.stream() //
                .filter(t -> t.getType() != null && expectedCode.equals(t.getType().getCode())) //
                .filter(t -> !Boolean.TRUE.equals(t.getReversed())) //
                .toList();
    }

    @And("Admin adds Discount fee adjustment with {string} amount on Working Capital loan account for last discount")
    public void addDiscountFeeAdjustmentWCLoan(final String adjustmentAmount) {
        final PostWorkingCapitalLoanTransactionsResponse lastDiscountResponse = testContext()
                .get(TestContextKey.WORKING_CAPITAL_LOAN_DISCOUNT_FEE_RESPONSE);
        Assertions.assertNotNull(lastDiscountResponse);
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedResourceId(lastDiscountResponse.getResourceId())
                .transactionAmount(new BigDecimal(adjustmentAmount));
        executeDiscountFeeAdjustmentById(getCreatedLoanId(), request);
    }

    @When("Admin adds Discount fee adjustment with {string} amount by loan and discount fee external-ids on Working Capital loan account")
    public void addDiscountFeeAdjustmentByLoanAndDiscountFeeExternalIds(final String adjustmentAmount) {
        final String loanExternalId = retrieveLoanExternalId(getCreatedLoanId());
        final String discountFeeExternalId = latestActiveTransactionOfType(TransactionType.DISCOUNT_FEE).getExternalId();

        assertDiscountFeeAdjustmentCreated(ok(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanExternalIdTransactionExternalId(loanExternalId, discountFeeExternalId,
                        "discountFeeAdjustment", discountFeeAdjustmentRequest(adjustmentAmount))));
    }

    @When("Admin adds Discount fee adjustment with {string} amount by loan and discount fee ids on Working Capital loan account")
    public void addDiscountFeeAdjustmentByLoanAndDiscountFeeIds(final String adjustmentAmount) {
        final Long loanId = getCreatedLoanId();
        final Long discountFeeId = latestActiveTransactionOfType(TransactionType.DISCOUNT_FEE).getId();

        assertDiscountFeeAdjustmentCreated(
                ok(() -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(
                        loanId, discountFeeId, "discountFeeAdjustment", discountFeeAdjustmentRequest(adjustmentAmount))));
    }

    @When("Admin adds Discount fee adjustment with {string} amount by loan id and discount fee external-id on Working Capital loan account")
    public void addDiscountFeeAdjustmentByLoanIdAndDiscountFeeExternalId(final String adjustmentAmount) {
        final Long loanId = getCreatedLoanId();
        final String discountFeeExternalId = latestActiveTransactionOfType(TransactionType.DISCOUNT_FEE).getExternalId();

        assertDiscountFeeAdjustmentCreated(ok(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionExternalId(loanId, discountFeeExternalId,
                        "discountFeeAdjustment", discountFeeAdjustmentRequest(adjustmentAmount))));
    }

    @When("Admin adds Discount fee adjustment with {string} amount by loan external-id and discount fee id on Working Capital loan account")
    public void addDiscountFeeAdjustmentByLoanExternalIdAndDiscountFeeId(final String adjustmentAmount) {
        final String loanExternalId = retrieveLoanExternalId(getCreatedLoanId());
        final Long discountFeeId = latestActiveTransactionOfType(TransactionType.DISCOUNT_FEE).getId();

        assertDiscountFeeAdjustmentCreated(ok(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanExternalIdTransactionId(loanExternalId, discountFeeId,
                        "discountFeeAdjustment", discountFeeAdjustmentRequest(adjustmentAmount))));
    }

    @Then("Adding Discount fee adjustment by an unknown transaction external-id on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeAdjustmentByUnknownTransactionExternalIdResultsAnError(final DataTable table) {
        final Long loanId = getCreatedLoanId();

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionExternalId(loanId, NON_EXISTENT_TRANSACTION_EXTERNAL_ID,
                        "discountFeeAdjustment", discountFeeAdjustmentRequest("1")));
        verifyErrorResponse(exception, table);
    }

    @Then("Adding Discount fee adjustment by a non-existent transaction id on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeAdjustmentByNonExistentTransactionIdResultsAnError(final DataTable table) {
        final Long loanId = getCreatedLoanId();

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(
                        loanId, NON_EXISTENT_TRANSACTION_ID, "discountFeeAdjustment", discountFeeAdjustmentRequest("1")));
        verifyErrorResponse(exception, table);
    }

    @When("Admin adds Discount fee with {string} amount by loan id and disbursement id on Working Capital loan account")
    public void addDiscountFeeByLoanIdAndDisbursementId(final String discountAmount) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        assertDiscountFeeCreated(
                ok(() -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(
                        loanId, lastDisbursementResponse.getResourceId(), "discountFee", discountFeeRequest(discountAmount))),
                discountAmount);
    }

    @When("Admin adds Discount fee with {string} amount by loan id and disbursement external-id on Working Capital loan account")
    public void addDiscountFeeByLoanIdAndDisbursementExternalId(final String discountAmount) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        assertDiscountFeeCreated(
                ok(() -> fineractClient.workingCapitalLoanTransactions()
                        .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionExternalId(loanId,
                                lastDisbursementResponse.getResourceExternalId(), "discountFee", discountFeeRequest(discountAmount))),
                discountAmount);
    }

    @When("Admin adds Discount fee with {string} amount by loan external-id and disbursement id on Working Capital loan account")
    public void addDiscountFeeByLoanExternalIdAndDisbursementId(final String discountAmount) {
        final String loanExternalId = retrieveLoanExternalId(getCreatedLoanId());
        final PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        assertDiscountFeeCreated(
                ok(() -> fineractClient.workingCapitalLoanTransactions()
                        .executeWorkingCapitalLoanTransactionCommandByLoanExternalIdTransactionId(loanExternalId,
                                lastDisbursementResponse.getResourceId(), "discountFee", discountFeeRequest(discountAmount))),
                discountAmount);
    }

    @Then("Adding Discount fee with {string} amount naming the last repayment transaction in the path on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeNamingRepaymentInPathResultsAnError(final String discountAmount, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final Long repaymentId = latestActiveTransactionOfType(TransactionType.REPAYMENT).getId();
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(
                        loanId, repaymentId, "discountFee", discountFeeRequest(discountAmount)));
        verifyErrorResponse(exception, table);
    }

    @Then("Adding Discount fee with {string} amount naming the disbursement in the path again on Working Capital loan account results an error with the following data:")
    public void addingSecondDiscountFeeNamingDisbursementInPathResultsAnError(final String discountAmount, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(
                        loanId, lastDisbursementResponse.getResourceId(), "discountFee", discountFeeRequest(discountAmount)));
        verifyErrorResponse(exception, table);
    }

    @Then("Adding Discount fee adjustment with {string} amount naming the disbursement transaction in the path on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeAdjustmentNamingDisbursementInPathResultsAnError(final String adjustmentAmount, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, lastDisbursementResponse.getResourceId(),
                        "discountFeeAdjustment", discountFeeAdjustmentRequest(adjustmentAmount)));
        verifyErrorResponse(exception, table);
    }

    @Then("Adding Discount fee with {string} amount naming the stored disbursement transaction external-id of another loan in the path on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeNamingOtherLoanDisbursementExternalIdResultsAnError(final String discountAmount, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final String otherLoanDisbursementExternalId = testContext().get(WC_STORED_DISBURSEMENT_TRANSACTION_EXTERNAL_ID);
        Assertions.assertNotNull(otherLoanDisbursementExternalId, "A disbursement transaction external-id must be stored by a prior step");
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionExternalId(loanId, otherLoanDisbursementExternalId,
                        "discountFee", discountFeeRequest(discountAmount)));
        verifyErrorResponse(exception, table);
    }

    @Then("Adding Discount fee with {string} amount naming the stored disbursement transaction id of another loan in the path on Working Capital loan account results an error with the following data:")
    public void addingDiscountFeeNamingOtherLoanDisbursementIdResultsAnError(final String discountAmount, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final Long otherLoanDisbursementId = testContext().get(WC_STORED_DISBURSEMENT_TRANSACTION_ID);
        Assertions.assertNotNull(otherLoanDisbursementId, "A disbursement transaction id must be stored by a prior step");
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(
                        loanId, otherLoanDisbursementId, "discountFee", discountFeeRequest(discountAmount)));
        verifyErrorResponse(exception, table);
    }

    private ExecuteWorkingCapitalLoanTransactionCommandRequest discountFeeRequest(final String discountAmount) {
        final PostWorkingCapitalLoansLoanIdRequest lastDisbursementRequest = testContext().get(TestContextKey.LOAN_DISBURSE_REQUEST);
        return workingCapitalProductRequestFactory.defaultWorkingCapitalLoanTransactionCommandRequest()
                .transactionDate(lastDisbursementRequest.getActualDisbursementDate()).transactionAmount(new BigDecimal(discountAmount));
    }

    private void assertDiscountFeeCreated(final ExecuteWorkingCapitalLoanTransactionCommandResponse response, final String discountAmount) {
        assertThat(response.getResourceId()).as("the created Discount Fee must come back with a transaction id").isNotNull();
        final PostWorkingCapitalLoansLoanIdRequest lastDisbursementRequest = testContext().get(TestContextKey.LOAN_DISBURSE_REQUEST);
        rememberLastWorkingCapitalTransaction(TransactionType.DISCOUNT_FEE.getValue(), lastDisbursementRequest.getActualDisbursementDate(),
                new BigDecimal(discountAmount));
    }

    private ExecuteWorkingCapitalLoanTransactionCommandRequest discountFeeAdjustmentRequest(final String adjustmentAmount) {
        return workingCapitalProductRequestFactory.defaultWorkingCapitalLoanTransactionCommandRequest()
                .transactionAmount(new BigDecimal(adjustmentAmount));
    }

    private void assertDiscountFeeAdjustmentCreated(final ExecuteWorkingCapitalLoanTransactionCommandResponse response) {
        assertThat(response.getResourceId()).as("the created Discount Fee Adjustment must come back with a transaction id").isNotNull();
    }

    @And("Admin adds Discount fee adjustment with {string} amount on transaction date {string} on Working Capital loan account for last discount")
    public void addDiscountFeeAdjustmentWCLoanWithTransactionDate(final String adjustmentAmount, final String transactionDate) {
        final PostWorkingCapitalLoanTransactionsResponse lastDiscountResponse = testContext()
                .get(TestContextKey.WORKING_CAPITAL_LOAN_DISCOUNT_FEE_RESPONSE);
        Assertions.assertNotNull(lastDiscountResponse);
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedResourceId(lastDiscountResponse.getResourceId())
                .transactionAmount(new BigDecimal(adjustmentAmount)).transactionDate(transactionDate);
        executeDiscountFeeAdjustmentById(getCreatedLoanId(), request);
    }

    @And("Admin adds Discount fee adjustment with {string} amount on transaction date {string} on Working Capital loan account for last discount added on disbursement")
    public void addDiscountFeeAdjustmentWCLoanDisbWithTransactionDate(final String adjustmentAmount, final String transactionDate) {
        PostWorkingCapitalLoansLoanIdResponse lastDiscountOnDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        Assertions.assertNotNull(lastDiscountOnDisbursementResponse);
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedResourceId(lastDiscountOnDisbursementResponse.getSubResourceId())
                .transactionAmount(new BigDecimal(adjustmentAmount)).transactionDate(transactionDate);
        executeDiscountFeeAdjustmentById(getCreatedLoanId(), request);
    }

    @And("Admin adds Discount fee adjustment with {string} amount on transaction date {string} on Working Capital loan account for last discount and {string} classification")
    public void addDiscountFeeAdjustmentWCLoanWithTransactionDate(final String adjustmentAmount, final String transactionDate,
            String classificationCodeValueName) {
        final PostWorkingCapitalLoanTransactionsResponse lastDiscountResponse = testContext()
                .get(TestContextKey.WORKING_CAPITAL_LOAN_DISCOUNT_FEE_RESPONSE);
        Assertions.assertNotNull(lastDiscountResponse);

        final Long classificationId = getClassificationCodeValueId(CodeNames.WORKING_CAPITAL_DISCOUNT_FEE_CLASSIFICATION.getValue(),
                classificationCodeValueName);

        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedResourceId(lastDiscountResponse.getResourceId())
                .transactionAmount(new BigDecimal(adjustmentAmount)).transactionDate(transactionDate).classificationId(classificationId);
        executeDiscountFeeAdjustmentById(getCreatedLoanId(), request);
    }

    @Then("Adding Discount fee adjustment with {string} amount on transaction date {string} on Working Capital loan account for last discount results an error with the following data:")
    public void addingDiscountFeeAdjustmentWCLoanResultsAnError(final String adjustmentAmount, final String transactionDate,
            final DataTable table) {
        final PostWorkingCapitalLoanTransactionsResponse lastDiscountResponse = testContext()
                .get(TestContextKey.WORKING_CAPITAL_LOAN_DISCOUNT_FEE_RESPONSE);
        Assertions.assertNotNull(lastDiscountResponse);
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedResourceId(lastDiscountResponse.getResourceId())
                .transactionAmount(new BigDecimal(adjustmentAmount)).transactionDate(transactionDate);

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(getCreatedLoanId(), "discountFeeAdjustment", request));
        verifyErrorResponse(exception, table);
    }

    @And("Admin loads discount fee transaction from Working Capital loan for adjustment")
    public void loadDiscountFeeTransactionFromLoanForAdjustment() {
        final GetWorkingCapitalLoanTransactionsResponse body = ok(
                () -> PageReader.readAllWorkingCapitalLoanTransactions(fineractClient, getCreatedLoanId()));
        if (body.getContent() == null || body.getContent().isEmpty()) {
            throw new IllegalStateException("No Working Capital Loan transactions found");
        }
        final GetWorkingCapitalLoanTransactionIdResponse discountTxn = body.getContent().stream()
                .filter(t -> t.getType() != null && "loanTransactionType.discountFee".equals(t.getType().getCode()))
                .filter(t -> !Boolean.TRUE.equals(t.getReversed())).reduce((first, second) -> second)
                .orElseThrow(() -> new IllegalStateException("Active discount fee transaction not found on loan"));
        final PostWorkingCapitalLoanTransactionsResponse synthetic = new PostWorkingCapitalLoanTransactionsResponse()
                .resourceId(discountTxn.getId());
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_DISCOUNT_FEE_RESPONSE, synthetic);
    }

    @When("Admin undo the last Discount fee adjustment on Working Capital loan account")
    public void undoLastDiscountFeeAdjustmentWCLoan() {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionsResponse body = ok(
                () -> PageReader.readAllWorkingCapitalLoanTransactions(fineractClient, loanId));
        if (body.getContent() == null || body.getContent().isEmpty()) {
            throw new IllegalStateException("No Working Capital Loan transactions found");
        }
        final GetWorkingCapitalLoanTransactionIdResponse adjustmentTxn = body.getContent().stream()
                .filter(t -> t.getType() != null && "loanTransactionType.discountFeeAdjustment".equals(t.getType().getCode()))
                .filter(t -> !Boolean.TRUE.equals(t.getReversed()))
                .max(Comparator.comparing(GetWorkingCapitalLoanTransactionIdResponse::getId))
                .orElseThrow(() -> new IllegalStateException("Active discount fee adjustment transaction not found on loan"));
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest();
        ok(() -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId,
                adjustmentTxn.getId(), "undo", request));
    }

    @When("Admin undo the Discount fee adjustment with {string} amount on Working Capital loan account")
    public void undoDiscountFeeAdjustmentByAmountWCLoan(final String adjustmentAmount) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionsResponse body = ok(
                () -> PageReader.readAllWorkingCapitalLoanTransactions(fineractClient, loanId));
        if (body.getContent() == null || body.getContent().isEmpty()) {
            throw new IllegalStateException("No Working Capital Loan transactions found");
        }

        final BigDecimal amount = new BigDecimal(adjustmentAmount);
        final GetWorkingCapitalLoanTransactionIdResponse adjustmentTxn = body.getContent().stream().filter(t -> t.getType() != null)
                .filter(t -> "loanTransactionType.discountFeeAdjustment".equals(t.getType().getCode()))
                .filter(t -> !Boolean.TRUE.equals(t.getReversed())).filter(t -> t.getTransactionAmount() != null)
                .filter(t -> t.getTransactionAmount().compareTo(amount) == 0)
                .max(Comparator.comparing(GetWorkingCapitalLoanTransactionIdResponse::getId)).orElseThrow(() -> new IllegalStateException(
                        "Active discount fee adjustment transaction with amount " + adjustmentAmount + " not found on loan"));

        ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest();
        ok(() -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId,
                adjustmentTxn.getId(), "undo", request));
    }

    @Then("Undo the last Discount fee adjustment on Working Capital loan account failed due to already reversed transaction with status code {int}")
    public void undoLastDiscountFeeAdjustmentAlreadyReversedFailure(final int expectedStatus) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionsResponse body = ok(
                () -> PageReader.readAllWorkingCapitalLoanTransactions(fineractClient, loanId));
        if (body.getContent() == null || body.getContent().isEmpty()) {
            throw new IllegalStateException("No Working Capital Loan transactions found");
        }

        final GetWorkingCapitalLoanTransactionIdResponse adjustmentTxn = body.getContent().stream().filter(t -> t.getType() != null)
                .filter(t -> "loanTransactionType.discountFeeAdjustment".equals(t.getType().getCode()))
                .max(Comparator.comparing(GetWorkingCapitalLoanTransactionIdResponse::getId))
                .orElseThrow(() -> new IllegalStateException("Discount fee adjustment transaction not found on loan"));

        final String errorMessage = ErrorMessageHelper.discountAdjustmentUndoAlreadyReversedFailure();

        ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest();
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, adjustmentTxn.getId(), "undo", request));

        assertThat(exception.getStatus()).as(errorMessage).isEqualTo(expectedStatus);

        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    @Then("Undo discount fee adjustment referencing the discount fee transaction on Working Capital loan account failed due to invalid transaction type with status code {int}")
    public void undoDiscountFeeAdjustmentInvalidTypeFailure(final int expectedStatus) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsResponse lastDiscountResponse = testContext()
                .get(TestContextKey.WORKING_CAPITAL_LOAN_DISCOUNT_FEE_RESPONSE);

        Assertions.assertNotNull(lastDiscountResponse);

        ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest();

        final String errorMessage = ErrorMessageHelper.discountAdjustmentUndoInvalidTypeFailure();

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(
                        loanId, lastDiscountResponse.getResourceId(), "undo", request));

        assertThat(exception.getStatus()).as(errorMessage).isEqualTo(expectedStatus);

        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    @Then("Undo discount fee adjustment with a non-existent transaction id on Working Capital loan account failed as not found with status code {int}")
    public void undoDiscountFeeAdjustmentNotFoundFailure(final int expectedStatus) {
        final Long loanId = getCreatedLoanId();
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest();

        final String errorMessage = ErrorMessageHelper.workingCapitalLoanTransactionNotFoundFailure(NON_EXISTENT_TRANSACTION_ID, loanId);

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, NON_EXISTENT_TRANSACTION_ID, "undo", request));

        assertThat(exception.getStatus()).as(errorMessage).isEqualTo(expectedStatus);

        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    @Then("Undo the last Discount fee adjustment on Working Capital loan account failed due to non active loan with status code {int}")
    public void undoLastDiscountFeeAdjustmentNotActiveLoanFailure(final int expectedStatus) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionsResponse body = ok(
                () -> PageReader.readAllWorkingCapitalLoanTransactions(fineractClient, loanId));
        if (body.getContent() == null || body.getContent().isEmpty()) {
            throw new IllegalStateException("No Working Capital Loan transactions found");
        }

        final GetWorkingCapitalLoanTransactionIdResponse adjustmentTxn = body.getContent().stream().filter(t -> t.getType() != null)
                .filter(t -> "loanTransactionType.discountFeeAdjustment".equals(t.getType().getCode()))
                .filter(t -> !Boolean.TRUE.equals(t.getReversed()))
                .max(Comparator.comparing(GetWorkingCapitalLoanTransactionIdResponse::getId))
                .orElseThrow(() -> new IllegalStateException("Active discount fee adjustment transaction not found on loan"));

        ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest();

        final String errorMessage = ErrorMessageHelper.discountAdjustmentUndoNotActiveLoanFailure();

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, adjustmentTxn.getId(), "undo", request));

        assertThat(exception.getStatus()).as(errorMessage).isEqualTo(expectedStatus);

        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    @And("Add Discount fee adjustment with {string} amount on Working Capital loan account failed due to exceeding discount amount")
    public void addDiscountFeeAdjustmentExceededFailure(final String adjustmentAmount) {
        addDiscountFeeAdjustmentFailedCheck(adjustmentAmount, null, ErrorMessageHelper.discountAdjustmentExceedFailure());
    }

    @Then("Add Discount fee adjustment with {string} amount and transaction date {string} on Working Capital loan account failed due to transaction date before discount fee date")
    public void addDiscountFeeAdjustmentBeforeDiscountDateFailure(final String adjustmentAmount, final String transactionDate) {
        addDiscountFeeAdjustmentFailedCheck(adjustmentAmount, transactionDate,
                ErrorMessageHelper.discountAdjustmentBeforeDiscountDateFailure());
    }

    @Then("Add Discount fee adjustment with {string} amount and transaction date {string} on Working Capital loan account failed due to future date")
    public void addDiscountFeeAdjustmentFutureDateFailure(final String adjustmentAmount, final String transactionDate) {
        addDiscountFeeAdjustmentFailedCheck(adjustmentAmount, transactionDate, ErrorMessageHelper.discountAdjustmentFutureDateFailure());
    }

    @Then("Add Discount fee adjustment with {string} amount and transaction date {string} on Working Capital loan account failed as amount must be greater then zero")
    public void addDiscountFeeAdjustmentZeroAmountFailure(final String adjustmentAmount, final String transactionDate) {
        addDiscountFeeAdjustmentFailedCheck(adjustmentAmount, transactionDate, ErrorMessageHelper.discountAdjustmentZeroAmountFailure());
    }

    @Then("Add Discount fee adjustment with {string} amount and transaction date {string} on Working Capital loan account failed due to not active loan")
    public void addDiscountFeeAdjustmentNotActiveLoanFailure(final String adjustmentAmount, final String transactionDate) {
        addDiscountFeeAdjustmentFailedCheck(adjustmentAmount, transactionDate, ErrorMessageHelper.discountAdjustmentNotActiveLoanFailure());
    }

    @And("Working Capital Loan has transactions:")
    public void workingCapitalLoanHasTransactions(final DataTable dataTable) throws InvocationTargetException, IllegalAccessException {
        final GetWorkingCapitalLoanTransactionsResponse getWorkingCapitalLoansLoanIdResponse = retrieveLoanTransactions(getCreatedLoanId());
        final List<GetWorkingCapitalLoanTransactionIdResponse> actualTransactions = getWorkingCapitalLoansLoanIdResponse.getContent();
        assertTable(GetWorkingCapitalLoanTransactionIdResponse.class, dataTable, actualTransactions);
    }

    @And("Working Capital Loan {string} transaction on {string} has the following charge paid-by data:")
    public void workingCapitalLoanTransactionHasChargePaidByData(final String transactionType, final String transactionDate,
            final DataTable table) {
        verifyTransactionChargePaidByData(transactionType, transactionDate, false, table);
    }

    @And("Working Capital Loan reversed {string} transaction on {string} has the following charge paid-by data:")
    public void workingCapitalLoanReversedTransactionHasChargePaidByData(final String transactionType, final String transactionDate,
            final DataTable table) {
        verifyTransactionChargePaidByData(transactionType, transactionDate, true, table);
    }

    private void verifyTransactionChargePaidByData(final String transactionType, final String transactionDate, final boolean reversed,
            final DataTable table) {
        final GetWorkingCapitalLoanTransactionIdResponse transaction = findSingleTransaction(transactionType, transactionDate, reversed);
        final String transactionLabel = describeTransaction(transactionType, transactionDate, reversed);

        final List<GetWorkingCapitalLoanChargePaidByData> actualPaidBy = transaction.getChargePaidByList() == null ? List.of()
                : transaction.getChargePaidByList();

        final List<List<String>> data = table.asLists();
        final List<String> headers = data.get(0);
        final List<List<String>> actualRows = actualPaidBy.stream()
                .map(paidBy -> fetchChargePaidByValues(headers, paidBy.getName(), paidBy.getAmount())).toList();

        for (int i = 1; i < data.size(); i++) {
            final List<String> expectedValues = data.get(i);
            assertThat(actualRows.contains(expectedValues))
                    .as("%nNo matching charge paid-by row for %s line %s.%nActual rows: %s%nExpected row: %s", transactionLabel, i,
                            actualRows, expectedValues)
                    .isTrue();
        }
        Assertions.assertEquals(data.size() - 1, actualPaidBy.size(),
                String.format("Charge paid-by row count mismatch for %s. Actual: %s", transactionLabel, actualPaidBy));
    }

    private GetWorkingCapitalLoanTransactionIdResponse findSingleTransaction(final String transactionType, final String transactionDate,
            final boolean reversed) {
        final List<GetWorkingCapitalLoanTransactionIdResponse> matches = findMatchingTransactions(getCreatedLoanId(),
                resolveTransactionType(transactionType), transactionDate, reversed);
        Assertions.assertEquals(1, matches.size(), () -> String.format("Expected exactly one %s, found %s",
                describeTransaction(transactionType, transactionDate, reversed), matches.size()));
        return matches.getFirst();
    }

    private String describeTransaction(final String transactionType, final String transactionDate, final boolean reversed) {
        return String.format("%s %s transaction on %s of loan %s", reversed ? "reversed" : "non-reversed", transactionType, transactionDate,
                getCreatedLoanId());
    }

    private List<String> fetchChargePaidByValues(final List<String> headers, final String name, final BigDecimal amount) {
        final List<String> values = new ArrayList<>();
        for (final String headerName : headers) {
            switch (headerName) {
                case "Charge Name" -> values.add(name);
                case "Amount" -> values.add(
                        Optional.ofNullable(amount).map(value -> new Utils.DoubleFormatter(value.doubleValue()).format()).orElse(null));
                default -> throw new IllegalStateException(String.format("Header name %s cannot be found", headerName));
            }
        }
        return values;
    }

    @Then("Admin successfully add discount with {string} amount on Working Capital loan account")
    public void adminSuccessfullyUpdateDiscountWithAmountOnWorkingCapitalLoanAccount(final String discountAmount) {
        addDiscountFeeWCLoanDisbursement(discountAmount);
    }

    @Then("In Working Capital Loan Transactions all transactions have non-blank external-id")
    public void workingCapitalLoanTransactionsHaveNonBlankExternalId() {
        final GetWorkingCapitalLoanTransactionsResponse loanResponse = retrieveLoanTransactions(getCreatedLoanId());
        final List<GetWorkingCapitalLoanTransactionIdResponse> transactions = loanResponse.getContent();
        Assertions.assertNotNull(transactions, "WC loan transactions list must not be null");
        for (final GetWorkingCapitalLoanTransactionIdResponse txn : transactions) {
            assertThat(txn.getExternalId()).as("WC transaction id=%s type=%s date=%s must have a non-blank externalId", txn.getId(),
                    txn.getType() == null ? null : txn.getType().getValue(), txn.getTransactionDate()).isNotBlank();
        }
    }

    @Then("The Working Capital Loan {string} transaction is retrievable by its own external id")
    public void workingCapitalLoanTransactionIsRetrievableByExternalId(final String transactionType) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionIdResponse transaction = latestActiveTransactionOfType(
                TransactionType.valueOf(transactionType));
        assertThat(transaction.getExternalId()).as("WC %s transaction must have a non-blank externalId to be addressable", transactionType)
                .isNotBlank();
        final GetWorkingCapitalLoanTransactionIdResponse byExternalId = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .retrieveWorkingCapitalLoanTransactionByExternalTransactionId(loanId, transaction.getExternalId()));
        assertThat(byExternalId.getId())
                .as("WC transaction fetched by external id %s must be the same transaction", transaction.getExternalId())
                .isEqualTo(transaction.getId());
    }

    @Then("In Working Capital Loan Transactions all transactions carry the loan external-id")
    public void workingCapitalLoanTransactionsCarryLoanExternalId() {
        final Long loanId = getCreatedLoanId();
        final String loanExternalId = retrieveLoanExternalId(loanId);
        final List<GetWorkingCapitalLoanTransactionIdResponse> transactions = retrieveLoanTransactions(loanId).getContent();
        Assertions.assertNotNull(transactions, "WC loan transactions list must not be null");
        for (final GetWorkingCapitalLoanTransactionIdResponse txn : transactions) {
            assertThat(txn.getExternalLoanId()).as("WC transaction id=%s type=%s must carry the loan externalId", txn.getId(),
                    txn.getType() == null ? null : txn.getType().getValue()).isEqualTo(loanExternalId);
        }
    }

    @When("Admin update Working Capital period payment rate with {string} value")
    public void adminAddWorkingCapitalPeriodPaymentRate(String periodPaymentRate) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        PutWorkingCapitalLoansLoanIdRateRequest rateChangeRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanUpdateRateRequest().periodPaymentRate(new BigDecimal(periodPaymentRate));

        final CommandProcessingResult rateChangeResponse = ok(
                () -> fineractClient.workingCapitalLoans().updateWorkingCapitalLoanRateById(loanId, rateChangeRequest));
        final Long rateChangeId = rateChangeResponse.getResourceId();

        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_RATE_CHANGE_ID, rateChangeId);
        // The request defaults the effective date to the business date, so the new rate is in force straight away. It
        // is asserted through the rate-change history rather than off the loan, whose own rate stays as created.
        checkWorkingCapitalPeriodPaymentRateInEffect(loanId, businessDateHelper.getBusinessLocalDate(), periodPaymentRate);
    }

    @When("Admin update Working Capital period payment rate with {string} value effective from {string}")
    public void adminAddWorkingCapitalPeriodPaymentRateEffectiveFrom(final String periodPaymentRate, final String effectiveDate) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        PutWorkingCapitalLoansLoanIdRateRequest rateChangeRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanUpdateRateRequest().periodPaymentRate(new BigDecimal(periodPaymentRate))
                .effectiveDate(effectiveDate);

        final CommandProcessingResult rateChangeResponse = ok(
                () -> fineractClient.workingCapitalLoans().updateWorkingCapitalLoanRateById(loanId, rateChangeRequest));
        final Long rateChangeId = rateChangeResponse.getResourceId();

        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_RATE_CHANGE_ID, rateChangeId);

        final List<WorkingCapitalLoanPeriodPaymentRateChangeData> rateChanges = ok(
                () -> fineractClient.workingCapitalLoans().getWorkingCapitalLoanRateChangeHistoryById(loanId));
        final WorkingCapitalLoanPeriodPaymentRateChangeData persistedRateChange = rateChanges.stream()//
                .filter(rateChange -> rateChangeId.equals(rateChange.getId()))//
                .findFirst()//
                .orElseThrow(() -> new IllegalStateException(
                        String.format("Rate change [%s] cannot be found in the rate change history of loan [%s]", rateChangeId, loanId)));

        assertThat(persistedRateChange.getNewRate()).isEqualByComparingTo(new BigDecimal(periodPaymentRate));
        assertThat(persistedRateChange.getEffectiveDate()).isNotNull();
        assertThat(FORMATTER.format(persistedRateChange.getEffectiveDate())).isEqualTo(effectiveDate);
    }

    @Then("Working Capital Loan period payment rate in effect is {string}")
    public void workingCapitalLoanPeriodPaymentRateInEffectIs(final String expectedRate) {
        checkWorkingCapitalPeriodPaymentRateInEffect(getCreatedLoanId(), businessDateHelper.getBusinessLocalDate(), expectedRate);
    }

    @Then("Working Capital Loan period payment rate in effect on {string} is {string}")
    public void workingCapitalLoanPeriodPaymentRateInEffectOnIs(final String asOfDate, final String expectedRate) {
        checkWorkingCapitalPeriodPaymentRateInEffect(getCreatedLoanId(), LocalDate.parse(asOfDate, FORMATTER), expectedRate);
    }

    /**
     * Asserts the rate the loan is actually being billed at on {@code asOf}, derived from the rate-change history.
     *
     * <p>
     * {@code paymentRate} on the loan resource is the rate the loan was created with and does not move when a rate
     * change is booked; {@code effectivePaymentRate} does move and should match this answer on the business date. The
     * rate in force is the newest non-reversed change effective on or before the date, and the loan's own
     * {@code paymentRate} when none has taken effect yet.
     *
     * <p>
     * Ranked by effective date, not by id: a backdated change is created after the changes it precedes, so insertion
     * order does not reflect the timeline. Id only breaks ties between changes sharing an effective date, where the
     * later-created one is the correction.
     */
    public void checkWorkingCapitalPeriodPaymentRateInEffect(final Long loanId, final LocalDate asOf, final String expectedRate) {
        final List<WorkingCapitalLoanPeriodPaymentRateChangeData> rateChanges = ok(
                () -> fineractClient.workingCapitalLoans().getWorkingCapitalLoanRateChangeHistoryById(loanId));

        final BigDecimal rateInEffect = rateChanges.stream()//
                .filter(change -> !Boolean.TRUE.equals(change.getReversed()))//
                .filter(change -> change.getEffectiveDate() != null && !change.getEffectiveDate().isAfter(asOf))//
                .max(Comparator.comparing(WorkingCapitalLoanPeriodPaymentRateChangeData::getEffectiveDate)
                        .thenComparing(WorkingCapitalLoanPeriodPaymentRateChangeData::getId))//
                .map(WorkingCapitalLoanPeriodPaymentRateChangeData::getNewRate)//
                .orElseGet(() -> retrieveLoanDetails(loanId).getPaymentRate());

        assertThat(rateInEffect).as("period payment rate in effect on %s for loan %s", asOf, loanId).isNotNull();
        assertThat(rateInEffect).as("period payment rate in effect on %s for loan %s", asOf, loanId)
                .isEqualByComparingTo(new BigDecimal(expectedRate));
    }

    @When("Admin update Working Capital period payment rate with {string} value by externalId")
    public void adminAddWorkingCapitalPeriodPaymentRateByExternalId(String periodPaymentRate) {
        final Long loanId = getCreatedLoanId();
        final String externalId = retrieveLoanExternalId(loanId);

        PutWorkingCapitalLoansLoanIdRateRequest rateChangeRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanUpdateRateRequest().periodPaymentRate(new BigDecimal(periodPaymentRate));

        final CommandProcessingResult rateChangeResponse = ok(
                () -> fineractClient.workingCapitalLoans().updateWorkingCapitalLoanRateByExternalId(externalId, rateChangeRequest));
        final Long rateChangeId = rateChangeResponse.getResourceId();

        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_RATE_CHANGE_ID, rateChangeId);
        // The request defaults the effective date to the business date, so the new rate is in force straight away. It
        // is asserted through the rate-change history rather than off the loan, whose own rate stays as created.
        checkWorkingCapitalPeriodPaymentRateInEffect(loanId, businessDateHelper.getBusinessLocalDate(), periodPaymentRate);
    }

    @When("Admin update Working Capital period payment rate failed with {string} value on non active loan")
    public void adminAddWorkingCapitalPeriodPaymentRateNonActiveLoanFailure(final String periodPaymentRate) {
        String errorMessage = ErrorMessageHelper.periodPaymentRateOnNonActiveLoanFailure();
        updatePeriodPaymentRateFailed(periodPaymentRate, errorMessage);
    }

    @When("Admin update Working Capital period payment rate failed with {string} value with {} error message")
    public void adminAddWorkingCapitalPeriodPaymentRateInvalidDataFailure(final String periodPaymentRate, final String errorMessage) {
        updatePeriodPaymentRateFailed(periodPaymentRate, errorMessage);
    }

    @Then("Admin update Working Capital period payment rate with {string} value expecting error:")
    public void adminUpdateWorkingCapitalPeriodPaymentRateExpectingError(final String periodPaymentRate, final DataTable table) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final long loanId = loanResponse.getLoanId();
        final Map<String, String> expectedData = table.asMaps().getFirst();
        final int expectedHttpCode = Integer.parseInt(expectedData.get("httpCode"));
        final String expectedErrorMessage = expectedData.get("errorMessage").trim();

        final PutWorkingCapitalLoansLoanIdRateRequest rateChangeRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanUpdateRateRequest().periodPaymentRate(new BigDecimal(periodPaymentRate));
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().updateWorkingCapitalLoanRateById(loanId, rateChangeRequest));

        assertHttpStatus(exception, expectedHttpCode);
        assertValidationError(exception, expectedErrorMessage);
        log.info("Verified period payment rate update on loan {} failed with status {} and message: {}", loanId, expectedHttpCode,
                expectedErrorMessage);
    }

    @When("Admin update Working Capital period payment rate failed with {string} value cause unable to calculate EIR")
    public void adminAddWorkingCapitalPeriodPaymentRateCauseUnableCalculateEIrFailure(final String periodPaymentRate) {
        String errorMessage = ErrorMessageHelper.workingCapitalInputValuesCauseUnableCalculateEIrFailure();
        updatePeriodPaymentRateFailed(periodPaymentRate, errorMessage, 403);
    }

    @When("Admin update Working Capital period payment rate failed with {string} value on {string} date cause after maturity date")
    public void adminAddWorkingCapitalPeriodPaymentRateAfterMaturityDateFailure(final String periodPaymentRate,
            final String effectiveDate) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PutWorkingCapitalLoansLoanIdRateRequest rateChangeRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanUpdateRateRequest().periodPaymentRate(new BigDecimal(periodPaymentRate))
                .effectiveDate(effectiveDate);

        CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().updateWorkingCapitalLoanRateById(loanId, rateChangeRequest));
        String errorMessage = ErrorMessageHelper.workingCapitalPeriodPaymentRateAfterMaturityDateFailure();
        assertThat(exception.getStatus()).as(errorMessage).isEqualTo(400);
        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    @When("Working Capital Loan Period Payment Rate changes history contains the following data:")
    public void adminChecksWorkingCapitalPeriodPaymentRateChangesHistory(DataTable table) {
        PostWorkingCapitalLoansResponse loanCreateResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanCreateResponse.getLoanId();
        String resourceId = String.valueOf(loanId);

        List<WorkingCapitalLoanPeriodPaymentRateChangeData> rateChangesResponse = ok(
                () -> fineractClient.workingCapitalLoans().getWorkingCapitalLoanRateChangeHistoryById(loanId));

        List<List<String>> data = table.asLists();
        List<String> header = table.row(0);
        checkPeriodPaymentRateChangeHistory(data, rateChangesResponse, header, resourceId);
    }

    @When("Working Capital Loan Period Payment Rate changes history by externalId contains the following data:")
    public void adminChecksWorkingCapitalPeriodPaymentRateChangesHistoryByExternalId(DataTable table) {
        final Long loanId = getCreatedLoanId();
        String resourceId = String.valueOf(loanId);
        final String externalId = retrieveLoanExternalId(loanId);

        List<WorkingCapitalLoanPeriodPaymentRateChangeData> rateChangesResponse = ok(
                () -> fineractClient.workingCapitalLoans().getWorkingCapitalLoanRateChangeHistoryByExternalId(externalId));

        List<List<String>> data = table.asLists();
        List<String> header = table.row(0);
        checkPeriodPaymentRateChangeHistory(data, rateChangesResponse, header, resourceId);
    }

    @Given("Admin captures the current tenant date for the Working Capital loan")
    public void captureCurrentTenantDateForWorkingCapitalLoan() {
        workingCapitalTenantDateHelper.captureCurrentTenantDateBeforeAction(getCreatedLoanId());
    }

    @Then("Working Capital Loan latest period payment rate change was submitted on the current tenant date")
    public void latestPeriodPaymentRateChangeSubmittedOnTenantDate() {
        final Long loanId = getCreatedLoanId();
        final List<WorkingCapitalLoanPeriodPaymentRateChangeData> rateChanges = ok(
                () -> fineractClient.workingCapitalLoans().getWorkingCapitalLoanRateChangeHistoryById(loanId));
        final WorkingCapitalLoanPeriodPaymentRateChangeData latest = rateChanges.stream()//
                .max(Comparator.comparing(WorkingCapitalLoanPeriodPaymentRateChangeData::getId))//
                .orElseThrow(() -> new IllegalStateException(String.format("No rate change found on loan [%s]", loanId)));
        workingCapitalTenantDateHelper.assertStampedOnCurrentTenantDate(latest.getSubmittedOnDate(), loanId,
                String.format("submittedOnDate of latest rate change on loan %s", loanId));
    }

    // ====================================
    // Private Helper Methods
    // ====================================

    // Loan Lifecycle Helpers
    private void createWorkingCapitalLoanAccount(final List<String> loanData) {
        final String loanProduct = loanData.getFirst();
        final Long clientId = extractClientId();
        final Long loanProductId = resolveLoanProductId(loanProduct);
        submitWorkingCapitalLoanAccount(buildCreateLoanRequest(clientId, loanProductId, loanData));
    }

    private void submitWorkingCapitalLoanAccount(final PostWorkingCapitalLoansRequest loansRequest) {
        testContext().set(TestContextKey.LOAN_CREATE_REQUEST, loansRequest);

        final PostWorkingCapitalLoansResponse response = ok(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_CREATE_RESPONSE, response);
        trackLoanIdIfEnabled(response.getLoanId());
        log.info("Working Capital Loan created with ID: {}", response.getLoanId());
    }

    private void createWorkingCapitalLoanAccountAnnualEIR(final List<String> loanData) {
        final PostWorkingCapitalLoansRequest loansRequest = createWorkingCapitalLoanAccountAnnualEIRRequest(loanData);

        final PostWorkingCapitalLoansResponse response = ok(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_CREATE_RESPONSE, response);
        trackLoanIdIfEnabled(response.getLoanId());
        log.info("Working Capital Loan created with ID: {}", response.getLoanId());
    }

    private PostWorkingCapitalLoansRequest createWorkingCapitalLoanAccountAnnualEIRRequest(final List<String> loanData) {
        final String loanProduct = loanData.getFirst();
        final Long clientId = extractClientId();
        final Long loanProductId = resolveLoanProductId(loanProduct);
        final PostWorkingCapitalLoansRequest loansRequest = buildCreateLoanRequestAnnualEir(clientId, loanProductId, loanData);
        testContext().set(TestContextKey.LOAN_CREATE_REQUEST, loansRequest);
        return loansRequest;
    }

    @SuppressWarnings("unchecked")
    private void trackLoanIdIfEnabled(final Long loanId) {
        if (testContext().get(TestContextKey.WC_LOAN_IDS) == null) {
            testContext().set(TestContextKey.WC_LOAN_IDS, new ArrayList<>());
        }
        ((List<Long>) testContext().get(TestContextKey.WC_LOAN_IDS)).add(loanId);
    }

    public void creatingAWorkingCapitalLoanWithInvalidDataResultAnError(final DataTable table, final String errorMessage) {
        final List<List<String>> data = table.asLists();
        final List<String> loanData = data.get(1);

        final String loanProduct = loanData.getFirst();
        final Long clientId = extractClientId();
        final Long loanProductId = resolveLoanProductId(loanProduct);
        final PostWorkingCapitalLoansRequest loansRequest = buildCreateLoanRequest(clientId, loanProductId, loanData);

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, exception);

        assertHttpStatus(exception, 400);
        assertValidationError(exception, errorMessage);

        log.info("Verified working capital loan creation with invalid data failed with error message '{}'", errorMessage);
    }

    private void modifyWorkingCapitalLoanAccount(final List<String> loanData) {
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = buildModifyLoanRequest(loanData);

        final PutWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, response);
        log.info("Working Capital Loan modified with ID: {}", response.getResourceId());
    }

    private void modifyWorkingCapitalLoanAccountByExternalId(final List<String> loanData) {
        final Long loanId = getCreatedLoanId();
        final String externalId = retrieveLoanExternalId(loanId);
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = buildModifyLoanRequest(loanData);

        final PutWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationByExternalId(externalId, modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, response);
        log.info("Working Capital Loan modified by externalId: {} with resource ID: {}", externalId, response.getResourceId());
    }

    private void deleteLoan(final boolean useExternalId) {
        final Long loanId = getCreatedLoanId();

        final DeleteWorkingCapitalLoansLoanIdResponse response;
        if (useExternalId) {
            final String externalId = retrieveLoanExternalId(loanId);
            response = ok(() -> fineractClient.workingCapitalLoans().deleteWorkingCapitalLoanApplicationByExternalId(externalId));
            log.info("Working Capital Loan deleted by externalId: {} with resource ID: {}", externalId, response.getResourceId());
        } else {
            response = ok(() -> fineractClient.workingCapitalLoans().deleteWorkingCapitalLoanApplication(loanId));
            log.info("Working Capital Loan deleted with ID: {}", response.getResourceId());
        }

        testContext().set(TestContextKey.LOAN_DELETE_RESPONSE, response);
    }

    private void executeStateTransition(final String command, final PostWorkingCapitalLoansLoanIdRequest request, final String responseKey,
            final boolean useExternalId) {
        final long loanId = getCreatedLoanId();

        final PostWorkingCapitalLoansLoanIdResponse response;
        if (useExternalId) {
            final String loanExternalId = retrieveLoanExternalId(loanId);
            response = ok(() -> fineractClient.workingCapitalLoans().stateTransitionWorkingCapitalLoanByExternalId(loanExternalId, command,
                    request));
            log.info("Working Capital Loan with externalId {} {} successful", loanExternalId, command);
        } else {
            response = ok(() -> fineractClient.workingCapitalLoans().stateTransitionWorkingCapitalLoanById(loanId, command, request));
            log.info("Working Capital Loan {} {} successful", loanId, command);
        }

        testContext().set(responseKey, response);
    }

    public void addDiscountFeeFailedCheck(String discountAmount, String errorMessage) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        Assertions.assertNotNull(loanResponse);
        Assertions.assertNotNull(loanResponse.getLoanId());
        long loanId = loanResponse.getLoanId();
        PostWorkingCapitalLoansLoanIdResponse lastDisbursementResponse = testContext().get(TestContextKey.LOAN_DISBURSE_RESPONSE);
        Assertions.assertNotNull(lastDisbursementResponse);

        final PostWorkingCapitalLoanTransactionsRequest updateDiscountRequest = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedResourceId(lastDisbursementResponse.getResourceId())
                .transactionAmount(new BigDecimal(discountAmount));

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "discountFee", updateDiscountRequest));
        assertThat(exception.getStatus()).as(errorMessage).isEqualTo(400);
        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    private void addDiscountFeeAdjustmentFailedCheck(final String adjustmentAmount, final String transactionDateOrNull,
            final String errorMessage) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        Assertions.assertNotNull(loanResponse);
        Assertions.assertNotNull(loanResponse.getLoanId());
        final long loanId = loanResponse.getLoanId();
        final PostWorkingCapitalLoanTransactionsResponse lastDiscountResponse = testContext()
                .get(TestContextKey.WORKING_CAPITAL_LOAN_DISCOUNT_FEE_RESPONSE);
        Assertions.assertNotNull(lastDiscountResponse);
        final PostWorkingCapitalLoanTransactionsRequest adjustmentRequest = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().relatedResourceId(lastDiscountResponse.getResourceId())
                .transactionAmount(new BigDecimal(adjustmentAmount));
        if (transactionDateOrNull != null) {
            adjustmentRequest.transactionDate(transactionDateOrNull);
        }
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "discountFeeAdjustment", adjustmentRequest));
        assertThat(exception.getStatus()).as(errorMessage).isEqualTo(400);
        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    private void executeDiscountFeeAdjustmentById(final Long loanId, final PostWorkingCapitalLoanTransactionsRequest request) {
        ok(() -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionById(loanId, "discountFeeAdjustment",
                request));
    }

    // Data Extraction Helpers
    private Long getCreatedLoanId() {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        return loanResponse.getLoanId();
    }

    private Long extractClientId() {
        final PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        return clientResponse.getClientId();
    }

    public Long resolveLoanProductId(final String loanProductName) {
        if ("WCLP_DELINQUENCY".equals(loanProductName) || "WCLP_BREACH".equals(loanProductName)
                || WCLP_CHARGEBACK.equals(loanProductName)) {
            final PostWorkingCapitalLoanProductsResponse response = testContext()
                    .get(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_CREATE_RESPONSE);
            if (response != null) {
                return response.getResourceId();
            }
        }
        final DefaultWorkingCapitalLoanProduct product = DefaultWorkingCapitalLoanProduct.valueOf(loanProductName);
        return workingCapitalLoanProductResolver.resolve(product);
    }

    private BigDecimal extractPrincipalFromModifyTable(final DataTable table) {
        final Map<String, String> data = table.asMaps().getFirst();
        return new BigDecimal(data.get("principalAmount"));
    }

    private List<String> fetchValuesOfWorkingCapitalLoan(final List<String> header, final GetWorkingCapitalLoansLoanIdResponse response) {
        final List<String> actualValues = new ArrayList<>();
        for (final String headerName : header) {
            switch (headerName) {
                case "product.name" -> actualValues.add(response.getLoanProductName());
                case "submittedOnDate" ->
                    actualValues.add(response.getTimeline() == null || response.getTimeline().getSubmittedOnDate() == null ? null
                            : response.getTimeline().getSubmittedOnDate().toString());
                case "expectedDisbursementDate" ->
                    actualValues.add(response.getDisbursementDetails() == null || response.getDisbursementDetails().isEmpty() ? null
                            : response.getDisbursementDetails().getFirst().getExpectedDisbursementDate().toString());
                case "status" -> actualValues.add(response.getStatus() == null ? null : response.getStatus().getValue());
                case "proposedPrincipal" -> actualValues.add(response.getProposedPrincipal() == null ? null
                        : new Utils.DoubleFormatter(response.getProposedPrincipal().doubleValue()).format());
                case "principal" -> actualValues.add(response.getBalance() == null || response.getBalance().getPrincipal() == null ? null
                        : new Utils.DoubleFormatter(response.getBalance().getPrincipal().doubleValue()).format());
                case "approvedPrincipal" -> actualValues.add(response.getApprovedPrincipal() == null ? "0"
                        : new Utils.DoubleFormatter(response.getApprovedPrincipal().doubleValue()).format());
                case "totalPaymentVolume" -> actualValues.add(response.getTotalPaymentVolume() == null ? null
                        : new Utils.DoubleFormatter(response.getTotalPaymentVolume().doubleValue()).format());
                case "periodPaymentRate" -> actualValues.add(response.getPaymentRate() == null ? null
                        : new Utils.DoubleFormatter(response.getPaymentRate().doubleValue()).format());
                case "discount" -> actualValues.add(response.getDiscountFee() == null ? "null"
                        : new Utils.DoubleFormatter(response.getDiscountFee().doubleValue()).format());
                case "discountProposed" -> actualValues.add(response.getProposedDiscountFee() == null ? "null"
                        : new Utils.DoubleFormatter(response.getProposedDiscountFee().doubleValue()).format());
                case "discountApproved" -> actualValues.add(response.getApprovedDiscountFee() == null ? "null"
                        : new Utils.DoubleFormatter(response.getApprovedDiscountFee().doubleValue()).format());
                case "totalPaidPrincipal" ->
                    actualValues.add(response.getBalance() == null || response.getBalance().getPrincipalPaid() == null ? null
                            : new Utils.DoubleFormatter(response.getBalance().getPrincipalPaid().doubleValue()).format());
                case "overpaymentAmount" ->
                    actualValues.add(response.getBalance() == null || response.getBalance().getOverpaymentAmount() == null ? null
                            : new Utils.DoubleFormatter(response.getBalance().getOverpaymentAmount().doubleValue()).format());
                case "realizedIncome" ->
                    actualValues.add(response.getBalance() == null || response.getBalance().getRealizedIncomeFromDiscountFee() == null
                            ? null
                            : new Utils.DoubleFormatter(response.getBalance().getRealizedIncomeFromDiscountFee().doubleValue()).format());
                case "unrealizedIncome" ->
                    actualValues.add(response.getBalance() == null || response.getBalance().getUnrealizedIncomeFromDiscountFee() == null
                            ? null
                            : new Utils.DoubleFormatter(response.getBalance().getUnrealizedIncomeFromDiscountFee().doubleValue()).format());
                case "totalDiscountFee" ->
                    actualValues.add(response.getBalance() == null || response.getBalance().getTotalDiscountFee() == null ? null
                            : new Utils.DoubleFormatter(response.getBalance().getTotalDiscountFee().doubleValue()).format());
                case "breachStartDate" ->
                    actualValues.add(response.getBreachStartDate() == null ? "null" : response.getBreachStartDate().toString());
                case "breachEffectiveStartDate" -> actualValues
                        .add(response.getBreachEffectiveStartDate() == null ? "null" : response.getBreachEffectiveStartDate().toString());
                case "delinquencyStartDate" ->
                    actualValues.add(response.getDelinquencyStartDate() == null ? "null" : response.getDelinquencyStartDate().toString());
                case "delinquencyEffectiveStartDate" -> actualValues.add(response.getDelinquencyEffectiveStartDate() == null ? "null"
                        : response.getDelinquencyEffectiveStartDate().toString());
                case "totalDiscountFeeAdjustment" ->
                    actualValues.add(response.getBalance() == null || response.getBalance().getTotalDiscountFeeAdjustment() == null ? null
                            : new Utils.DoubleFormatter(response.getBalance().getTotalDiscountFeeAdjustment().doubleValue()).format());
                case "breachPastDueAmount" ->
                    actualValues.add(response.getBalance() == null || response.getBalance().getBreachPastDueAmount() == null ? null
                            : new Utils.DoubleFormatter(response.getBalance().getBreachPastDueAmount().doubleValue()).format());
                case "chargedOff" -> actualValues.add(String.valueOf(response.getChargedOff()));
                case "chargedOffOnDate" ->
                    actualValues.add(response.getChargedOffOnDate() == null ? "null" : response.getChargedOffOnDate().toString());
                case "chargeOffReason.name" ->
                    actualValues.add(response.getChargeOffReason() == null ? "null" : response.getChargeOffReason().getName());
                case "annualEir" -> actualValues.add(response.getAnnualEir() == null ? "null"
                        : new Utils.DoubleFormatterCustomPrecision(response.getAnnualEir().doubleValue(), "%.6f").format());
                case "calculatedAnnualEir" -> actualValues.add(response.getCalculatedAnnualEir() == null ? "null"
                        : new Utils.DoubleFormatterCustomPrecision(response.getCalculatedAnnualEir().doubleValue(), "%.6f").format());
                default -> throw new IllegalStateException(String.format("Header name %s cannot be found", headerName));
            }
        }
        return actualValues;
    }

    // Request Builders
    private PostWorkingCapitalLoansRequest buildCreateLoanRequest(final Long clientId, final Long productId, final List<String> loanData) {
        final String submittedOnDate = loanData.get(1);
        final String expectedDisbursementDate = loanData.get(2);
        final String principal = loanData.get(3);
        final String totalPaymentVolume = loanData.get(4);
        final String periodPaymentRate = loanData.get(5);
        final String discount = loanData.get(6);

        return workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId)//
                .productId(productId)//
                .submittedOnDate(submittedOnDate)//
                .expectedDisbursementDate(expectedDisbursementDate)//
                .principalAmount(new BigDecimal(principal))//
                .totalPaymentVolume(new BigDecimal(totalPaymentVolume))//
                .periodPaymentRate(new BigDecimal(periodPaymentRate))//
                .discount(discount != null && !discount.isEmpty() ? new BigDecimal(discount) : null);//
    }

    private PostWorkingCapitalLoansRequest buildCreateLoanBaseRequest(final Long clientId, final Long productId,
            final List<String> loanData) {
        final String submittedOnDate = loanData.get(1);
        final String expectedDisbursementDate = loanData.get(2);
        final String principal = loanData.get(3);
        final String totalPaymentVolume = loanData.get(4);
        final String periodPaymentRate = loanData.get(5);

        return workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId)//
                .productId(productId)//
                .submittedOnDate(submittedOnDate)//
                .expectedDisbursementDate(expectedDisbursementDate)//
                .principalAmount(new BigDecimal(principal))//
                .totalPaymentVolume(new BigDecimal(totalPaymentVolume))//
                .periodPaymentRate(new BigDecimal(periodPaymentRate));//
    }

    private PostWorkingCapitalLoansRequest buildCreateLoanRequestAnnualEir(final Long clientId, final Long productId,
            final List<String> loanData) {
        final String submittedOnDate = loanData.get(1);
        final String expectedDisbursementDate = loanData.get(2);
        final String principal = loanData.get(3);
        final String annualEir = loanData.get(4);
        final String discount = loanData.get(5);

        return workingCapitalLoanRequestFactory.defaultAnnualEirWorkingCapitalLoansRequest(clientId)//
                .productId(productId)//
                .submittedOnDate(submittedOnDate)//
                .expectedDisbursementDate(expectedDisbursementDate)//
                .principalAmount(new BigDecimal(principal))//
                .annualEir(annualEir != null && !annualEir.isEmpty() ? new BigDecimal(annualEir) : null)//
                .discount(discount != null && !discount.isEmpty() ? new BigDecimal(discount) : null);//
    }

    private PutWorkingCapitalLoansLoanIdRequest buildModifyLoanRequest(final List<String> loanData) {
        final String submittedOnDate = loanData.getFirst();
        final String expectedDisbursementDate = loanData.get(1);
        final String principal = loanData.get(2);
        final String totalPaymentVolume = loanData.get(3);
        final String periodPaymentRate = loanData.get(4);
        final String discount = loanData.get(5);

        return workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .submittedOnDate(submittedOnDate != null && !submittedOnDate.isEmpty() ? submittedOnDate : null)
                .expectedDisbursementDate(
                        expectedDisbursementDate != null && !expectedDisbursementDate.isEmpty() ? expectedDisbursementDate : null)
                .principalAmount(principal != null && !principal.isEmpty() ? new BigDecimal(principal) : null)
                .totalPaymentVolume(totalPaymentVolume != null && !totalPaymentVolume.isEmpty() ? new BigDecimal(totalPaymentVolume) : null)
                .periodPaymentRate(periodPaymentRate != null && !periodPaymentRate.isEmpty() ? new BigDecimal(periodPaymentRate) : null)
                .discount(discount != null && !discount.isEmpty() ? new BigDecimal(discount) : null);
    }

    // API Call Helpers
    private GetWorkingCapitalLoansLoanIdResponse retrieveLoanDetails(final Long loanId) {
        return ok(() -> fineractClient.workingCapitalLoans().retrieveWorkingCapitalLoanById(loanId));
    }

    private String retrieveLoanExternalId(final Long loanId) {
        final GetWorkingCapitalLoansLoanIdResponse loanDetails = ok(
                () -> fineractClient.workingCapitalLoans().retrieveWorkingCapitalLoanById(loanId));
        return loanDetails.getExternalId();
    }

    private CallFailedRuntimeException failModifyWithPrincipal(final Long loanId, final BigDecimal principal) {
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .principalAmount(principal);
        return fail(() -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(loanId, modifyRequest, ""));
    }

    // Assertion Helpers
    private void assertHttpStatus(final CallFailedRuntimeException exception, final int expectedStatus) {
        log.info("HTTP status code: {}", exception.getStatus());
        assertThat(exception.getStatus()).as("HTTP status code should be " + expectedStatus).isEqualTo(expectedStatus);
    }

    private void assertValidationError(final CallFailedRuntimeException exception, final String expectedMessage) {
        log.info("Validation error: {}", expectedMessage);
        assertThat(exception.getMessage()).as("Should contain validation error").contains(expectedMessage);
    }

    private void verifyStateTransitionSuccess(final String responseKey, final String operationName) {
        final PostWorkingCapitalLoansLoanIdResponse response = testContext().get(responseKey);

        assertNotNull(response, "Loan " + operationName + " response should not be null");
        assertNotNull(response.getLoanId(), "Loan ID should not be null");
        assertNotNull(response.getResourceId(), "Resource ID should not be null");
        assertTrue(response.getLoanId() > 0, "Loan ID should be greater than 0");

        log.info("Verified working capital loan {} was successful. Loan ID: {}", operationName, response.getLoanId());
    }

    private void verifyErrorResponse(final CallFailedRuntimeException exception, final DataTable table) {
        final List<List<String>> data = table.asLists();
        // Each row names one expected error, so a single failure can be checked for several codes or messages at once.
        for (int i = 1; i < data.size(); i++) {
            final String expectedHttpCode = data.get(i).getFirst();
            final String expectedErrorMessage = data.get(i).get(1);

            log.debug("Checking for Http code: {} and error message: \"{}\"", expectedHttpCode, expectedErrorMessage);

            assertThat(exception.getStatus()).as("HTTP status code should be " + expectedHttpCode)
                    .isEqualTo(Integer.parseInt(expectedHttpCode));
            assertThat(exception.getMessage()).as("Should contain error message").contains(expectedErrorMessage);
        }
    }

    public void checkChangesExpectedStatus(String responseKey, LoanStatus expectedStatus) {
        final PostWorkingCapitalLoansLoanIdResponse response = testContext().get(responseKey);
        assertThat(response).as("Loan state transition response").isNotNull();
        assertThat(response.getLoanId()).as("Loan ID").isNotNull();
        final GetWorkingCapitalLoansLoanIdResponse loanDetails = retrieveLoanDetails(response.getLoanId());
        assertThat(loanDetails.getStatus()).as("Loan status").isNotNull();
        assertThat(loanDetails.getStatus().getId()).as("Loan status should be %s", expectedStatus)
                .isEqualTo(expectedStatus.getValue().longValue());
    }

    public void disburseWCLoanFailure(String actualDisbursementDate, String transactionAmount, int errorCode, String errorMessage) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();
        PostWorkingCapitalLoansLoanIdRequest disburseRequest = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoanDisburseRequest()
                .actualDisbursementDate(actualDisbursementDate).transactionAmount(new BigDecimal(transactionAmount));

        CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoans().stateTransitionWorkingCapitalLoanById(loanId,
                disburseRequest, Map.of("command", "disburse")));
        assertThat(exception.getStatus()).as(errorMessage).isEqualTo(errorCode);
        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    @When("Admin creates a Working Capital Loan Product with delinquencyGraceDays {int} and delinquencyStartType {string} for loan test")
    public void createProductWithGraceDaysForLoanTest(int graceDays, String startType) {
        createGraceDaysProductForLoanTest(graceDays, startType, null);
    }

    @When("Admin creates a Working Capital Loan Product with delinquencyGraceDays {int} and delinquencyStartType {string} and overrides disallowed for loan test")
    public void createProductWithGraceDaysOverridesDisallowedForLoanTest(int graceDays, String startType) {
        createGraceDaysProductForLoanTest(graceDays, startType, null, false);
    }

    @When("Admin creates a Working Capital Loan Product with delinquencyGraceDays {int} and delinquencyStartType {string} and the created delinquency bucket for loan test")
    public void createProductWithGraceDaysAndBucketForLoanTest(int graceDays, String startType) {
        final Long bucketId = testContext().get(TestContextKey.DELINQUENCY_BUCKET_ID);
        assertThat(bucketId).as("delinquency bucket must be created in this scenario before the product").isNotNull();
        createGraceDaysProductForLoanTest(graceDays, startType, bucketId);
    }

    /**
     * Creates the grace days product used by the loan tests. A null bucketId leaves the factory default bucket in
     * place, which is what the callers that do not build their own bucket rely on.
     */
    private void createGraceDaysProductForLoanTest(final int graceDays, final String startType, final Long bucketId) {
        createGraceDaysProductForLoanTest(graceDays, startType, bucketId, true);
    }

    private void createGraceDaysProductForLoanTest(final int graceDays, final String startType, final Long bucketId,
            final boolean overridesAllowed) {
        final String name = "WCLP-GD-" + Utils.randomStringGenerator("", 8);
        final PostWorkingCapitalLoanProductsRequest request = workingCapitalProductRequestFactory.defaultWorkingCapitalLoanProductRequest() //
                .name(name) //
                .delinquencyGraceDays(graceDays) //
                .delinquencyStartType(startType) //
                .allowAttributeOverrides(new PostAllowAttributeOverrides().delinquencyBucketClassification(true));
        if (bucketId != null) {
            request.delinquencyBucketId(bucketId);
        }
        if (!overridesAllowed) {
            PostAllowAttributeOverrides disallowAttributeOverrides = new PostAllowAttributeOverrides()
                    .delinquencyBucketClassification(false).breach(false).discountDefault(false).periodPaymentFrequencyType(false)
                    .periodPaymentFrequency(false);
            request.allowAttributeOverrides(disallowAttributeOverrides);
        }
        final PostWorkingCapitalLoanProductsResponse response = ok(
                () -> fineractClient.workingCapitalLoanProducts().createWorkingCapitalLoanProduct(request, Map.of()));
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_CREATE_RESPONSE, response);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_FOR_LOAN_TEST, response.getResourceId());
        log.info("Created WC Loan Product with grace days for loan test, ID: {}, delinquency bucket: {}", response.getResourceId(),
                bucketId);
    }

    @When("Admin creates a Working Capital Loan Product without delinquency bucket for loan test")
    public void createProductWithoutDelinquencyBucketForLoanTest() {
        final PostWorkingCapitalLoanProductsResponse response = ok(() -> fineractClient.workingCapitalLoanProducts()
                .createWorkingCapitalLoanProduct(workingCapitalProductRequestFactory.defaultWorkingCapitalLoanProductRequest() //
                        .name("WCLP-NO-BUCKET-" + Utils.randomStringGenerator("", 8)) //
                        .delinquencyBucketId(null) //
                        .allowAttributeOverrides(new PostAllowAttributeOverrides().delinquencyBucketClassification(true).breach(true)),
                        Map.of()));
        assertThat(response.getResourceId()).as("product resource id").isNotNull();
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_CREATE_RESPONSE, response);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_FOR_LOAN_TEST, response.getResourceId());
    }

    @When("Admin creates a Working Capital Loan Product without breach for loan test")
    public void createProductWithoutBreachForLoanTest() {
        final PostWorkingCapitalLoanProductsResponse response = ok(
                () -> fineractClient.workingCapitalLoanProducts().createWorkingCapitalLoanProduct(
                        workingCapitalProductRequestFactory.defaultWorkingCapitalLoanProductAllowAttributesOverrideRequest() //
                                .name("WCLP-NO-BREACH-" + Utils.randomStringGenerator("", 8)),
                        Map.of()));
        assertThat(response.getResourceId()).as("product resource id").isNotNull();
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_CREATE_RESPONSE, response);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_FOR_LOAN_TEST, response.getResourceId());
    }

    @Then("Modifying the working capital loan with {string} {string} will result with error {string}")
    public void modifyLoanWithFieldFailure(final String fieldName, final String fieldValue, final String errorMessage) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getLoanId();
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory
                .defaultModifyWorkingCapitalLoansRequest();
        if ("delinquencyGraceDays".equals(fieldName) || "breachGraceDays".equals(fieldName)) {
            final Integer graceDays = Integer.valueOf(fieldValue);
            if ("delinquencyGraceDays".equals(fieldName)) {
                modifyRequest.delinquencyGraceDays(graceDays);
            } else {
                modifyRequest.breachGraceDays(graceDays);
            }
        } else if ("delinquencyStartType".equals(fieldName)) {
            modifyRequest.delinquencyStartType(fieldValue);
        } else if ("breachStartType".equals(fieldName)) {
            modifyRequest.breachStartType(fieldValue);
        } else {
            throw new IllegalArgumentException("Unsupported modify field: " + fieldName);
        }
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(loanId, modifyRequest, ""));
        assertThat(exception.getStatus()).as("HTTP status").isEqualTo(400);
        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    @When("Admin creates a working capital loan with the grace days product and the following data:")
    public void createLoanWithGraceDaysProduct(final DataTable table) {
        final Map<String, String> row = table.asMaps().getFirst();
        submitLoanAndStore(buildGraceDaysLoanRequest(row));
    }

    @When("Admin creates a working capital loan with grace days override and the following data:")
    public void createLoanWithGraceDaysOverride(final DataTable table) {
        final PostWorkingCapitalLoansRequest request = buildDelinquencyGraceDaysAndStartTypeLoanRequest(table);
        submitLoanAndStore(request);
    }

    @When("Admin failed to create working capital loan with delinquency grace days override while override is disallowed and the following data:")
    public void createLoanWithDelinquencyGraceDaysOverrideFailure(final DataTable table) {
        final PostWorkingCapitalLoansRequest loansRequest = buildDelinquencyGraceDaysAndStartTypeLoanRequest(table);
        String errorMessage = ErrorMessageHelper.overrideDisallowedByProductFailure("delinquencyGraceDays");
        verifyCreateWorkingCapitalLoanAccountFailure(loansRequest, 400, errorMessage);
    }

    @When("Admin failed to create working capital loan with delinquency start type override while override is disallowed and the following data:")
    public void createLoanWithDelinquencyStartTypeOverrideFailure(final DataTable table) {
        final PostWorkingCapitalLoansRequest loansRequest = buildDelinquencyGraceDaysAndStartTypeLoanRequest(table);
        String errorMessage = ErrorMessageHelper.overrideDisallowedByProductFailure("delinquencyStartType");
        verifyCreateWorkingCapitalLoanAccountFailure(loansRequest, 400, errorMessage);
    }

    public PostWorkingCapitalLoansRequest buildDelinquencyGraceDaysAndStartTypeLoanRequest(final DataTable table) {
        final Map<String, String> row = table.asMaps().getFirst();
        return buildGraceDaysLoanRequest(row) //
                .delinquencyGraceDays(
                        Optional.ofNullable(row.get("delinquencyGraceDays")).filter(s -> !s.isEmpty()).map(Integer::valueOf).orElse(null)) //
                .delinquencyStartType(row.get("delinquencyStartType"));
    }

    private PostWorkingCapitalLoansRequest buildGraceDaysLoanRequest(final Map<String, String> row) {
        final Long clientId = extractClientId();
        final Long productId = testContext().get(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_FOR_LOAN_TEST);
        return workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId) //
                .productId(productId) //
                .submittedOnDate(row.get("submittedOnDate")) //
                .expectedDisbursementDate(row.get("expectedDisbursementDate")) //
                .principalAmount(new BigDecimal(row.get("principalAmount"))) //
                .totalPaymentVolume(new BigDecimal(row.get("totalPaymentVolume"))) //
                .periodPaymentRate(new BigDecimal(row.get("periodPaymentRate"))) //
                .discount(Optional.ofNullable(row.get("discount")).filter(s -> !s.isEmpty()).map(BigDecimal::new).orElse(null));
    }

    private void submitLoanAndStore(final PostWorkingCapitalLoansRequest request) {
        final PostWorkingCapitalLoansResponse response = ok(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(request));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_CREATE_RESPONSE, response);
        log.info("Working Capital Loan created, loan ID: {}", response.getLoanId());
    }

    @Then("Working capital loan account has delinquencyGraceDays {int} and delinquencyStartType {string}")
    public void verifyLoanGraceDays(int expectedGraceDays, String expectedStartType) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getLoanId();

        final GetWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().retrieveWorkingCapitalLoanById(loanId));

        assertThat(response.getDelinquencyGraceDays()).as("delinquencyGraceDays").isEqualTo(expectedGraceDays);
        assertThat(response.getDelinquencyStartType()).as("delinquencyStartType").isNotNull();
        assertThat(response.getDelinquencyStartType().getCode()).as("delinquencyStartType code").isEqualTo(expectedStartType);
    }

    @When("Admin modifies the working capital loan with grace days:")
    public void modifyLoanWithGraceDays(final DataTable table) {
        final Map<String, String> row = table.asMaps().getFirst();
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getLoanId();

        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest() //
                .delinquencyGraceDays(
                        Optional.ofNullable(row.get("delinquencyGraceDays")).filter(s -> !s.isEmpty()).map(Integer::valueOf).orElse(null)) //
                .delinquencyStartType(row.get("delinquencyStartType"));

        final PutWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(loanId, modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, response);
    }

    @When("Admin approves the working capital loan on {string}")
    public void approveWorkingCapitalLoan(final String approvedOnDate) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final Long loanId = loanResponse.getLoanId();

        final PostWorkingCapitalLoansLoanIdRequest approveRequest = new PostWorkingCapitalLoansLoanIdRequest() //
                .approvedOnDate(approvedOnDate) //
                .expectedDisbursementDate(approvedOnDate) //
                .dateFormat(DATE_FORMAT) //
                .locale(WorkingCapitalLoanRequestFactory.DEFAULT_LOCALE);

        ok(() -> fineractClient.workingCapitalLoans().stateTransitionWorkingCapitalLoanById(loanId, "approve", approveRequest));
        log.info("Approved working capital loan {}", loanId);
    }

    @Then("Creating a working capital loan with invalid delinquencyGraceDays {int} will result with status code {int}")
    public void createLoanWithInvalidGraceDays(int graceDays, int expectedStatus) {
        final Long clientId = extractClientId();
        final Long productId = testContext().get(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_FOR_LOAN_TEST);

        final PostWorkingCapitalLoansRequest request = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId)
                .productId(productId) //
                .delinquencyGraceDays(graceDays);

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(request));
        assertThat(exception.getStatus()).as("HTTP status").isEqualTo(expectedStatus);
    }

    @Then("Creating a working capital loan with {string} {string} without delinquency bucket on {string} will result with error {string}")
    public void createLoanWithDelinquencyFieldWithoutBucketFailure(final String fieldName, final String fieldValue,
            final String submittedOnDate, final String errorMessage) {
        final Long clientId = extractClientId();
        final PostWorkingCapitalLoanProductsResponse productResponse = ok(() -> fineractClient.workingCapitalLoanProducts()
                .createWorkingCapitalLoanProduct(workingCapitalProductRequestFactory.defaultWorkingCapitalLoanProductRequest() //
                        .name("WCLP-NO-BUCKET-" + Utils.randomStringGenerator("", 8)) //
                        .delinquencyBucketId(null), Map.of()));
        assertThat(productResponse.getResourceId()).as("product resource id").isNotNull();
        final PostWorkingCapitalLoansRequest request = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId)
                .productId(productResponse.getResourceId()) //
                .submittedOnDate(submittedOnDate) //
                .expectedDisbursementDate(submittedOnDate);
        if ("delinquencyGraceDays".equals(fieldName)) {
            request.delinquencyGraceDays(Integer.valueOf(fieldValue));
        } else if ("delinquencyStartType".equals(fieldName)) {
            request.delinquencyStartType(fieldValue);
        } else {
            throw new IllegalArgumentException("Unsupported delinquency field: " + fieldName);
        }
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(request));
        assertThat(exception.getStatus()).as("HTTP status").isEqualTo(400);
        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    @Then("Creating a working capital loan with {string} {string} without breach on {string} will result with error {string}")
    public void createLoanWithBreachFieldWithoutBreachFailure(final String fieldName, final String fieldValue, final String submittedOnDate,
            final String errorMessage) {
        final Long clientId = extractClientId();
        final PostWorkingCapitalLoanProductsResponse productResponse = ok(
                () -> fineractClient.workingCapitalLoanProducts().createWorkingCapitalLoanProduct(
                        workingCapitalProductRequestFactory.defaultWorkingCapitalLoanProductAllowAttributesOverrideRequest() //
                                .name("WCLP-NO-BREACH-" + Utils.randomStringGenerator("", 8)),
                        Map.of()));
        assertThat(productResponse.getResourceId()).as("product resource id").isNotNull();
        final PostWorkingCapitalLoansRequest request = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId)
                .productId(productResponse.getResourceId()) //
                .submittedOnDate(submittedOnDate) //
                .expectedDisbursementDate(submittedOnDate);
        if ("breachGraceDays".equals(fieldName)) {
            request.breachGraceDays(Integer.valueOf(fieldValue));
        } else if ("breachStartType".equals(fieldName)) {
            request.breachStartType(fieldValue);
        } else {
            throw new IllegalArgumentException("Unsupported breach field: " + fieldName);
        }
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(request));
        assertThat(exception.getStatus()).as("HTTP status").isEqualTo(400);
        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    @Then("Creating a working capital loan with invalid delinquencyStartType {string} will result with status code {int}")
    public void createLoanWithInvalidStartType(String startType, int expectedStatus) {
        final Long clientId = extractClientId();
        final Long productId = testContext().get(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_FOR_LOAN_TEST);

        final PostWorkingCapitalLoansRequest request = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId)
                .productId(productId) //
                .delinquencyStartType(startType);

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(request));
        assertThat(exception.getStatus()).as("HTTP status").isEqualTo(expectedStatus);
    }

    @Then("Creating a working capital loan with breachId {long} on {string} will result with status code {int}")
    public void createLoanWithInvalidBreachId(final long breachId, final String submittedOnDate, final int expectedStatus) {
        final Long clientId = extractClientId();
        final Long loanProductId = resolveLoanProductId(DefaultWorkingCapitalLoanProduct.WCLP.name());

        final PostWorkingCapitalLoansRequest request = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId)
                .productId(loanProductId) //
                .submittedOnDate(submittedOnDate) //
                .expectedDisbursementDate(submittedOnDate) //
                .principalAmount(new BigDecimal("100")) //
                .totalPaymentVolume(new BigDecimal("100")) //
                .periodPaymentRate(new BigDecimal("1")) //
                .discount(BigDecimal.ZERO) //
                .breachId(breachId);

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(request));
        assertThat(exception.getStatus()).as("HTTP status").isEqualTo(expectedStatus);
    }

    @Then("Creating a working capital loan with breach override allowed {string} on {string} will result with status code {int}")
    public void createLoanWithBreachOverrideAllowed(final String breachOverrideAllowed, final String submittedOnDate,
            final int expectedStatus) {
        final Long clientId = extractClientId();
        final boolean overrideAllowed = Boolean.parseBoolean(breachOverrideAllowed);

        final Long productBreachId = createBreachAndGetId();
        final Long overrideBreachId = createBreachAndGetId();
        final Long productId = createWorkingCapitalProductForBreachOverride(overrideAllowed, productBreachId);

        final PostWorkingCapitalLoansRequest request = workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId)
                .productId(productId) //
                .submittedOnDate(submittedOnDate) //
                .expectedDisbursementDate(submittedOnDate) //
                .principalAmount(new BigDecimal("100")) //
                .totalPaymentVolume(new BigDecimal("100")) //
                .periodPaymentRate(new BigDecimal("1")) //
                .discount(null) //
                .breachId(overrideBreachId);

        if (expectedStatus == 200) {
            final PostWorkingCapitalLoansResponse response = ok(
                    () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(request));
            assertThat(response).isNotNull();
            assertThat(response.getLoanId()).isNotNull();
            return;
        }

        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(request));
        assertThat(exception.getStatus()).as("HTTP status").isEqualTo(expectedStatus);
    }

    @Then("Admin creates working capital loan with with breach on {string} date")
    public void createLoanWithBreachOverrideAllowedWithBreachData(String submittedOnDate) {
        final Long breachId = createBreachAndGetId();

        final PostWorkingCapitalLoansRequest loansRequest = createWorkingCapitalLoanAccountDefaultRequest(submittedOnDate)
                .breachId(breachId);
        createWorkingCapitalLoanAccount(loansRequest);
    }

    public void checkCreateWCLoanAccountBreachData(Long breachId) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        Long loanId = loanResponse.getLoanId();

        final GetWorkingCapitalLoansLoanIdResponse loanAccountResponse = retrieveLoanDetails(loanId);
        assert loanAccountResponse.getBreach() != null;
        assertThat(loanAccountResponse.getBreach().getId()).isEqualTo(breachId);
        assertThat(loanAccountResponse.getNearBreach()).isNull();
    }

    public void checkCreateWCLoanAccountBreachNearBreachData(Long breachId, Long nearBreachId) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        Long loanId = loanResponse.getLoanId();

        final GetWorkingCapitalLoansLoanIdResponse loanAccountResponse = retrieveLoanDetails(loanId);
        assert loanAccountResponse.getBreach() != null;
        assert loanAccountResponse.getNearBreach() != null;
        assertThat(loanAccountResponse.getBreach().getId()).isEqualTo(breachId);
        assertThat(loanAccountResponse.getNearBreach().getId()).isEqualTo(nearBreachId);
    }

    public PostWorkingCapitalLoansRequest createWorkingCapitalLoanAccountDefaultRequest(String submittedOnDate) {
        final Long clientId = extractClientId();
        final Long loanProductId = resolveLoanProductId(DefaultWorkingCapitalLoanProduct.WCLP.name());

        return workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId).productId(loanProductId) //
                .submittedOnDate(submittedOnDate) //
                .expectedDisbursementDate(submittedOnDate) //
                .principalAmount(new BigDecimal("100")) //
                .totalPaymentVolume(new BigDecimal("100")) //
                .periodPaymentRate(new BigDecimal("1")) //
                .discount(BigDecimal.ZERO);
    }

    public PostWorkingCapitalLoansRequest createWorkingCapitalLoanAccountDefaultRequest(String loanProduct, String submittedOnDate) {
        final Long clientId = extractClientId();
        final Long loanProductId = resolveLoanProductId(loanProduct);

        return workingCapitalLoanRequestFactory.defaultWorkingCapitalLoansRequest(clientId).productId(loanProductId) //
                .submittedOnDate(submittedOnDate) //
                .expectedDisbursementDate(submittedOnDate) //
                .principalAmount(new BigDecimal("100")) //
                .totalPaymentVolume(new BigDecimal("100")) //
                .periodPaymentRate(new BigDecimal("1")) //
                .discount(BigDecimal.ZERO);
    }

    public PostWorkingCapitalLoansRequest createWorkingCapitalLoanAccountWithBreachNearBreachRequest(final List<String> loanData,
            Long breachId, Long nearBreachId) {
        final String loanProduct = loanData.getFirst();
        final Long clientId = extractClientId();
        final Long loanProductId = resolveLoanProductId(loanProduct);
        final PostWorkingCapitalLoansRequest loansBaseRequest = buildCreateLoanBaseRequest(clientId, loanProductId, loanData);
        final PostWorkingCapitalLoansRequest loansRequest = loansBaseRequest.breachId(breachId).nearBreachId(nearBreachId);
        testContext().set(TestContextKey.LOAN_CREATE_REQUEST, loansRequest);
        return loansRequest;
    }

    public PostWorkingCapitalLoansRequest createWorkingCapitalLoanAccountWithBaseRequest(final List<String> loanData) {
        final String loanProduct = loanData.getFirst();
        final Long clientId = extractClientId();
        final Long loanProductId = resolveLoanProductId(loanProduct);
        return buildCreateLoanBaseRequest(clientId, loanProductId, loanData);
    }

    public void createWorkingCapitalLoanAccountWithBreachNearBreachData(final List<String> loanData, Long breachId, Long nearBreachId) {
        final PostWorkingCapitalLoansRequest loansBaseRequest = createWorkingCapitalLoanAccountWithBaseRequest(loanData);
        final PostWorkingCapitalLoansRequest loansRequest = loansBaseRequest.breachId(breachId).nearBreachId(nearBreachId);
        testContext().set(TestContextKey.LOAN_CREATE_REQUEST, loansRequest);
        createWorkingCapitalLoanAccount(loansRequest);
    }

    public void createWorkingCapitalLoanAccount(PostWorkingCapitalLoansRequest loansRequest) {
        final PostWorkingCapitalLoansResponse response = ok(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        assertThat(response).isNotNull();
        assertThat(response.getLoanId()).isNotNull();
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, response);
        trackLoanIdIfEnabled(response.getLoanId());
        log.info("Working Capital Loan created with breach and bear breach with ID: {}", response.getLoanId());
    }

    public void verifyCreateWorkingCapitalLoanAccountFailure(PostWorkingCapitalLoansRequest loansRequest, int statusCode, String message) {
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().submitWorkingCapitalLoanApplication(loansRequest));
        testContext().set(TestContextKey.LOAN_CREATE_RESPONSE, exception);

        assertHttpStatus(exception, statusCode);
        assertValidationError(exception, message);
    }

    private Long createBreachAndGetId() {
        final CommandProcessingResult breachResponse = ok(() -> fineractClient.workingCapitalBreaches()
                .createWorkingCapitalBreach(workingCapitalProductRequestFactory.defaultWorkingCapitalBreachRequest()));
        testContext().set(TestContextKey.WORKING_CAPITAL_BREACH_ID, breachResponse.getResourceId());
        return breachResponse.getResourceId();
    }

    private Long createBreachOverrideAndGetId() {
        final CommandProcessingResult breachResponse = ok(() -> fineractClient.workingCapitalBreaches()
                .createWorkingCapitalBreach(workingCapitalProductRequestFactory.defaultWorkingCapitalBreachRequest()));
        testContext().set(TestContextKey.WORKING_CAPITAL_BREACH_ID_OVERRIDE, breachResponse.getResourceId());
        return breachResponse.getResourceId();
    }

    private Long createBreachAndGetId(int breachFrequency, String breachFrequencyType) {
        return createBreachOverrideAndGetId(TestContextKey.WORKING_CAPITAL_BREACH_ID, breachFrequency, breachFrequencyType);
    }

    private Long createBreachOverrideAndGetId(int breachFrequency, String breachFrequencyType) {
        return createBreachOverrideAndGetId(TestContextKey.WORKING_CAPITAL_BREACH_ID_OVERRIDE, breachFrequency, breachFrequencyType);
    }

    private Long createBreachOverrideAndGetId(String breachIdLink, int breachFrequency, String breachFrequencyType) {
        final CommandProcessingResult breachResponse = ok(
                () -> fineractClient.workingCapitalBreaches().createWorkingCapitalBreach(workingCapitalProductRequestFactory
                        .defaultWorkingCapitalBreachRequest().breachFrequency(breachFrequency).breachFrequencyType(breachFrequencyType)));
        testContext().set(breachIdLink, breachResponse.getResourceId());
        return breachResponse.getResourceId();
    }

    private Long createNearBreachAndGetId() {
        final CommandProcessingResult nearBreachResponse = ok(() -> fineractClient.workingCapitalNearBreaches()
                .createWorkingCapitalNearBreach(workingCapitalProductRequestFactory.defaultWorkingCapitalNearBreachRequest()));
        testContext().set(TestContextKey.WORKING_CAPITAL_NEAR_BREACH_ID, nearBreachResponse.getResourceId());
        return nearBreachResponse.getResourceId();
    }

    private Long createNearBreachOverrideAndGetId() {
        final CommandProcessingResult nearBreachResponse = ok(() -> fineractClient.workingCapitalNearBreaches()
                .createWorkingCapitalNearBreach(workingCapitalProductRequestFactory.defaultWorkingCapitalNearBreachRequest()));
        testContext().set(TestContextKey.WORKING_CAPITAL_NEAR_BREACH_ID_OVERRIDE, nearBreachResponse.getResourceId());
        return nearBreachResponse.getResourceId();
    }

    private Long createNearBreachAndGetId(int nearBreachFrequency, String nearBreachFrequencyType) {
        return createNearBreachAndGetId(TestContextKey.WORKING_CAPITAL_NEAR_BREACH_ID, nearBreachFrequency, nearBreachFrequencyType);
    }

    private Long createNearBreachOverrideAndGetId(int nearBreachFrequency, String nearBreachFrequencyType) {
        return createNearBreachAndGetId(TestContextKey.WORKING_CAPITAL_NEAR_BREACH_ID_OVERRIDE, nearBreachFrequency,
                nearBreachFrequencyType);
    }

    private Long createNearBreachAndGetId(String nearBreachIdLink, int nearBreachFrequency, String nearBreachFrequencyType) {
        final CommandProcessingResult nearBreachResponse = ok(() -> fineractClient.workingCapitalNearBreaches()
                .createWorkingCapitalNearBreach(workingCapitalProductRequestFactory.defaultWorkingCapitalNearBreachRequest()
                        .nearBreachFrequency(nearBreachFrequency).nearBreachFrequencyType(nearBreachFrequencyType)));
        testContext().set(nearBreachIdLink, nearBreachResponse.getResourceId());
        return nearBreachResponse.getResourceId();
    }

    private Long getBreachIdFromWCLP(Long loanProductId) {
        GetWorkingCapitalLoanProductsProductIdResponse loanProductResponse = fineractClient.workingCapitalLoanProducts()
                .retrieveOneWorkingCapitalLoanProduct(loanProductId, Map.of());
        Long breachId = loanProductResponse.getBreach().getId();
        testContext().set(TestContextKey.WORKING_CAPITAL_BREACH_ID, breachId);
        return breachId;
    }

    private Long getNearBreachIdFromWCLP(Long loanProductId) {
        GetWorkingCapitalLoanProductsProductIdResponse loanProductResponse = fineractClient.workingCapitalLoanProducts()
                .retrieveOneWorkingCapitalLoanProduct(loanProductId, Map.of());
        Long nearBreachId = loanProductResponse.getNearBreach().getId();
        testContext().set(TestContextKey.WORKING_CAPITAL_NEAR_BREACH_ID, nearBreachId);
        return nearBreachId;
    }

    private Long createWorkingCapitalProductForBreachOverride(final boolean breachOverrideAllowed, final Long breachId) {
        final String name = DefaultWorkingCapitalLoanProduct.WCLP.getName() + Utils.randomStringGenerator("_", 10);
        final PostAllowAttributeOverrides allowOverrides = new PostAllowAttributeOverrides().breach(breachOverrideAllowed);

        final PostWorkingCapitalLoanProductsRequest productRequest = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanProductAllowAttributesOverrideRequest() //
                .name(name) //
                .breachId(breachId) //
                .allowAttributeOverrides(allowOverrides);

        final PostWorkingCapitalLoanProductsResponse productResponse = ok(
                () -> fineractClient.workingCapitalLoanProducts().createWorkingCapitalLoanProduct(productRequest, Map.of()));
        return productResponse.getResourceId();
    }

    public void verifyModifyWorkingCapitalLoanAccountFailure(PutWorkingCapitalLoansLoanIdRequest modifyRequest, int statusCode,
            String message) {
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, exception);

        assertHttpStatus(exception, statusCode);
        assertValidationError(exception, message);
    }

    @Then("Customer makes repayment on {string} with {double} transaction amount on Working Capital loan")
    public void makeWorkingCapitalLoanRepayment(final String transactionDate, final double transactionAmount) {
        makeWorkingCapitalLoanRepaymentLike("REPAYMENT", transactionDate, transactionAmount);
    }

    @Then("Customer makes repayment on {string} with {double} transaction amount and external-id {string} on Working Capital loan")
    public void makeWorkingCapitalLoanRepaymentWithExternalId(final String transactionDate, final double transactionAmount,
            final String externalId) {
        final Long loanId = getCreatedLoanId();
        final String resolvedExternalId = resolveExternalIdSlot(externalId);
        final PostWorkingCapitalLoanTransactionsRequest repaymentRequest = buildRepaymentRequestWithExternalId(transactionDate,
                transactionAmount, resolvedExternalId);
        final PostWorkingCapitalLoanTransactionsResponse response = executeRepaymentLikeById(loanId, TransactionType.REPAYMENT.getValue(),
                repaymentRequest);
        validateRepaymentResponse(response, transactionAmount, transactionDate, loanId);
    }

    @Then("Customer makes {string} transaction on {string} with {double} transaction amount on Working Capital loan")
    public void makeWorkingCapitalLoanRepaymentLike(final String transactionTypeInput, final String transactionDate,
            final double transactionAmount) {
        final Long loanId = getCreatedLoanId();
        final TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);
        final String transactionTypeValue = transactionType.getValue();
        final PostWorkingCapitalLoanTransactionsRequest repaymentRequest = buildRepaymentRequest(transactionDate, transactionAmount, null);
        final PostWorkingCapitalLoanTransactionsResponse response = executeRepaymentLikeById(loanId, transactionTypeValue,
                repaymentRequest);
        validateRepaymentResponse(response, transactionAmount, transactionDate, loanId);
    }

    @Then("Customer makes repayment by loan external ID on {string} with {double} transaction amount on Working Capital loan")
    public void makeWorkingCapitalLoanRepaymentByExternalId(final String transactionDate, final double transactionAmount) {
        final Long loanId = getCreatedLoanId();
        final String loanExternalId = retrieveLoanExternalId(loanId);
        final PostWorkingCapitalLoanTransactionsRequest repaymentRequest = buildRepaymentRequest(transactionDate, transactionAmount, null);
        final PostWorkingCapitalLoanTransactionsResponse response = executeRepaymentByExternalId(loanExternalId, repaymentRequest);
        validateRepaymentResponse(response, transactionAmount, transactionDate, loanExternalId);
    }

    @Then("Created user makes repayment on {string} with {double} transaction amount on Working Capital loan")
    public void makeWorkingCapitalLoanRepaymentWithCreatedUser(final String transactionDate, final double transactionAmount) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsRequest repaymentRequest = buildRepaymentRequest(transactionDate, transactionAmount, null);
        final PostWorkingCapitalLoanTransactionsResponse response = executeRepaymentLikeById(userClient(), loanId,
                TransactionType.REPAYMENT.getValue(), repaymentRequest);
        validateRepaymentResponse(response, transactionAmount, transactionDate, loanId);
    }

    @Then("Created user makes repayment by loan external ID on {string} with {double} transaction amount on Working Capital loan")
    public void makeWorkingCapitalLoanRepaymentByExternalIdWithCreatedUser(final String transactionDate, final double transactionAmount) {
        final Long loanId = getCreatedLoanId();
        final String loanExternalId = retrieveLoanExternalId(loanId);
        final PostWorkingCapitalLoanTransactionsRequest repaymentRequest = buildRepaymentRequest(transactionDate, transactionAmount, null);
        final PostWorkingCapitalLoanTransactionsResponse response = executeRepaymentByExternalId(userClient(), loanExternalId,
                repaymentRequest);
        validateRepaymentResponse(response, transactionAmount, transactionDate, loanExternalId);
    }

    @Then("Customer makes repayment on {string} with {double} transaction amount on Working Capital loan with the following payment details:")
    public void makeWorkingCapitalLoanRepaymentWithPaymentDetails(final String transactionDate, final double transactionAmount,
            final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsPaymentDetailRequest paymentDetails = buildPaymentDetailsFromTable(table);
        final PostWorkingCapitalLoanTransactionsRequest repaymentRequest = buildRepaymentRequest(transactionDate, transactionAmount,
                paymentDetails);
        final PostWorkingCapitalLoanTransactionsResponse response = executeRepaymentLikeById(loanId, "repayment", repaymentRequest);
        validateRepaymentResponse(response, transactionAmount, transactionDate, loanId);
    }

    @Then("Admin closes the Working Capital loan with a full repayment on {string}")
    public void closeWorkingCapitalLoanWithFullRepayment(final String transactionDate) {
        final Long loanId = getCreatedLoanId();
        WorkingCapitalLoanTransactionTemplateResponse templateResponse = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .getWorkingCapitalLoanTransactionTemplateById(loanId, "prepayLoan", DATE_FORMAT, transactionDate, "en"));
        Assertions.assertNotNull(templateResponse);
        final BigDecimal transactionAmount = templateResponse.getExpectedAmount();
        final PostWorkingCapitalLoanTransactionsRequest repaymentRequest = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionDate(transactionDate).transactionAmount(transactionAmount);
        final PostWorkingCapitalLoanTransactionsResponse response = executeRepaymentLikeById(loanId, "repayment", repaymentRequest);
        validateRepaymentResponse(response, transactionAmount.doubleValue(), transactionDate, loanId);
    }

    @Then("Admin closes the Working Capital loan with all obligations met with a full repayment on {string}")
    public void closeObligationsMetWorkingCapitalLoanWithFullRepayment(final String transactionDate) {
        closeWorkingCapitalLoanWithFullRepayment(transactionDate);
        loanWCStatus("CLOSED_OBLIGATIONS_MET");
    }

    private void closeWorkingCapitalLoanWithFullRepaymentByExternalId(final String transactionDate) {
        final Long loanId = getCreatedLoanId();
        final String loanExternalId = retrieveLoanExternalId(loanId);
        final WorkingCapitalLoanTransactionTemplateResponse templateResponse = fetchPrepaymentTemplateByExternalId(loanExternalId,
                transactionDate);
        final BigDecimal transactionAmount = templateResponse.getExpectedAmount();
        final PostWorkingCapitalLoanTransactionsRequest repaymentRequest = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionDate(transactionDate).transactionAmount(transactionAmount);
        final PostWorkingCapitalLoanTransactionsResponse response = executeRepaymentByExternalId(loanExternalId, repaymentRequest);
        validateRepaymentResponse(response, transactionAmount.doubleValue(), transactionDate, loanId);
    }

    @Then("Admin closes the Working Capital loan with all obligations met with a full repayment by loan external ID on {string}")
    public void closeObligationsMetWorkingCapitalLoanWithFullRepaymentByExternalId(final String transactionDate) {
        closeWorkingCapitalLoanWithFullRepaymentByExternalId(transactionDate);
        loanWCStatus("CLOSED_OBLIGATIONS_MET");
    }

    @Then("Working Capital loan prepayment template on {string} has the following data:")
    public void verifyPrepaymentTemplate(final String transactionDate, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        verifyPrepaymentTemplate(loanId, fetchPrepaymentTemplateById(loanId, transactionDate), transactionDate, table);
    }

    @Then("Working Capital loan prepayment template by loan external ID on {string} has the following data:")
    public void verifyPrepaymentTemplateByExternalId(final String transactionDate, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final String loanExternalId = retrieveLoanExternalId(loanId);
        verifyPrepaymentTemplate(loanId, fetchPrepaymentTemplateByExternalId(loanExternalId, transactionDate), transactionDate, table);
    }

    @Then("Working Capital loan prepayment template without an explicit transaction date has the following data:")
    public void verifyPrepaymentTemplateWithoutTransactionDate(final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final WorkingCapitalLoanTransactionTemplateResponse templateResponse = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .getWorkingCapitalLoanTransactionTemplateById(loanId, "prepayLoan", null, null, null));
        Assertions.assertNotNull(templateResponse, "Prepayment template should not be null");
        verifyPrepaymentTemplateAmounts(templateResponse, table);
    }

    @Then("Fetching the Working Capital loan transaction template with command {string} results an error with the following data:")
    public void fetchTransactionTemplateWithUnsupportedCommand(final String commandParam, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .getWorkingCapitalLoanTransactionTemplateById(loanId, commandParam, DATE_FORMAT, null, "en"));
        verifyErrorResponse(exception, table);
    }

    @Then("Fetching the Working Capital loan prepayment template for a non-existent loan results an error with the following data:")
    public void fetchPrepaymentTemplateForMissingLoan(final DataTable table) {
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .getWorkingCapitalLoanTransactionTemplateById(NON_EXISTENT_LOAN_ID, "prepayLoan", DATE_FORMAT, null, "en"));
        verifyErrorResponse(exception, table);
    }

    private WorkingCapitalLoanTransactionTemplateResponse fetchPrepaymentTemplateById(final Long loanId, final String transactionDate) {
        final WorkingCapitalLoanTransactionTemplateResponse templateResponse = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .getWorkingCapitalLoanTransactionTemplateById(loanId, "prepayLoan", DATE_FORMAT, transactionDate, "en"));
        Assertions.assertNotNull(templateResponse, "Prepayment template should not be null");
        return templateResponse;
    }

    private WorkingCapitalLoanTransactionTemplateResponse fetchPrepaymentTemplateByExternalId(final String loanExternalId,
            final String transactionDate) {
        final WorkingCapitalLoanTransactionTemplateResponse templateResponse = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .getWorkingCapitalLoanTransactionTemplateByExternalId(loanExternalId, "prepayLoan", DATE_FORMAT, transactionDate, "en"));
        Assertions.assertNotNull(templateResponse, "Prepayment template should not be null");
        return templateResponse;
    }

    private void verifyPrepaymentTemplate(final Long loanId, final WorkingCapitalLoanTransactionTemplateResponse templateResponse,
            final String transactionDate, final DataTable table) {
        verifyPrepaymentTemplateAmounts(templateResponse, table);
        // The payoff is quoted as a plain Repayment: that is what makes the existing repayment endpoint the one the
        // caller posts it back to, with the repayment allocation and accounting treatment that comes with it.
        Assertions.assertNotNull(templateResponse.getType(), "Prepayment template transaction type should not be null");
        assertThat(templateResponse.getType().getCode()).as("prepayment template transaction type")
                .isEqualTo("loanTransactionType." + TransactionType.REPAYMENT.getValue());
        assertThat(templateResponse.getWcLoanId()).as("prepayment template loan id").isEqualTo(loanId);
        assertThat(FORMATTER.format(templateResponse.getTransactionDate())).as("prepayment template transaction date")
                .isEqualTo(transactionDate);
        Assertions.assertNotNull(templateResponse.getCurrency(), "Prepayment template currency should not be null");
    }

    private void verifyPrepaymentTemplateAmounts(final WorkingCapitalLoanTransactionTemplateResponse templateResponse,
            final DataTable table) {
        final Map<String, String> expected = table.asMaps().getFirst();
        assertThat(templateResponse.getPrincipalPortion()).as("prepayment template principalPortion")
                .isEqualByComparingTo(expected.get("principalPortion"));
        assertThat(templateResponse.getFeeChargesPortion()).as("prepayment template feeChargesPortion")
                .isEqualByComparingTo(expected.get("feeChargesPortion"));
        assertThat(templateResponse.getPenaltyChargesPortion()).as("prepayment template penaltyChargesPortion")
                .isEqualByComparingTo(expected.get("penaltyChargesPortion"));
        assertThat(templateResponse.getExpectedAmount()).as("prepayment template expectedAmount")
                .isEqualByComparingTo(expected.get("expectedAmount"));
    }

    @Then("Customer fails to make repayment on {string} with {double} EUR transaction amount outcomes with error message")
    public void repaymentWCLoanFailure(final String transactionDate, final double transactionAmount) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsRequest repaymentRequest = buildRepaymentRequest(transactionDate, transactionAmount, null);

        String errorMessage = "Repayment is allowed only for active/closed obligations met/overpaid loans";
        CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "repayment", repaymentRequest));
        assertThat(exception.getStatus()).as(errorMessage).isEqualTo(400);
        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    @Then("Customer fails to make repayment on {string} with {double} transaction amount on Working Capital loan due to future date")
    public void repaymentWCLoanFailureFutureDate(final String transactionDate, final double transactionAmount) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsRequest repaymentRequest = buildRepaymentRequest(transactionDate, transactionAmount, null);

        String errorMessage = "cannot.be.a.future.date";
        CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "repayment", repaymentRequest));
        assertThat(exception.getStatus()).as("HTTP status code").isEqualTo(400);
        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    @Then("Customer makes credit balance refund on {string} with {double} transaction amount on Working Capital loan")
    public void makeWorkingCapitalLoanCreditBalanceRefund(final String transactionDate, final double transactionAmount) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsRequest cbrRequest = buildCreditBalanceRefundRequest(transactionDate, transactionAmount,
                null);
        final PostWorkingCapitalLoanTransactionsResponse response = executeCreditBalanceRefundById(loanId, cbrRequest);
        validateRepaymentResponse(response, transactionAmount, transactionDate, loanId);
    }

    @Then("Customer makes credit balance refund on {string} with {double} transaction amount on Working Capital loan with the following payment details:")
    public void makeWorkingCapitalLoanCreditBalanceRefundWithPaymentDetails(final String transactionDate, final double transactionAmount,
            final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsPaymentDetailRequest paymentDetails = buildPaymentDetailsFromTable(table);
        final PostWorkingCapitalLoanTransactionsRequest cbrRequest = buildCreditBalanceRefundRequest(transactionDate, transactionAmount,
                paymentDetails);
        final PostWorkingCapitalLoanTransactionsResponse response = executeCreditBalanceRefundById(loanId, cbrRequest);
        validateRepaymentResponse(response, transactionAmount, transactionDate, loanId);
    }

    @When("Customer makes chargeback with {double} transaction amount on the {string}th {string} transaction made on {string} on Working Capital loan")
    public void makeWorkingCapitalLoanChargeback(final double transactionAmount, final String nthItemStr, final String transactionType,
            final String transactionDate) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionIdResponse original = findNthActiveTransaction(loanId, nthItemStr, transactionType,
                transactionDate);
        final ExecuteWorkingCapitalLoanTransactionCommandResponse response = ok(
                () -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(
                        loanId, original.getId(), "chargeback", buildChargebackRequest(transactionAmount)));
        assertNotNull(response.getResourceId(), "Chargeback response should carry the id of the chargeback transaction");
        assertThat(response.getSubResourceId()).as("chargeback response subResourceId").isEqualTo(original.getId());
    }

    @Then("Initiating a chargeback with {double} transaction amount on the {string}th {string} transaction made on {string} on Working Capital loan results an error with the following data:")
    public void initiateWorkingCapitalLoanChargebackResultsAnError(final double transactionAmount, final String nthItemStr,
            final String transactionType, final String transactionDate, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionIdResponse original = findNthActiveTransaction(loanId, nthItemStr, transactionType,
                transactionDate);
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = buildChargebackRequest(transactionAmount);
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, original.getId(), "chargeback", request));
        verifyErrorResponse(exception, table);
    }

    @Then("Working Capital loan {string}th chargeback made on {string} is linked to the {string}th {string} transaction made on {string} with {string} amount")
    public void workingCapitalLoanChargebackIsLinkedToOriginal(final String nthChargeback, final String chargebackDate,
            final String nthOriginal, final String originalType, final String originalDate, final String amount) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionIdResponse chargeback = findNthActiveTransaction(loanId, nthChargeback, "CHARGEBACK",
                chargebackDate);
        final GetWorkingCapitalLoanTransactionIdResponse original = findNthActiveTransaction(loanId, nthOriginal, originalType,
                originalDate);
        final GetWorkingCapitalLoanTransactionIdResponse details = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .retrieveWorkingCapitalLoanTransactionById(loanId, chargeback.getId()));
        assertThat(details.getTransactionRelations()).as("chargeback transaction relations").singleElement().satisfies(relation -> {
            assertThat(relation.getRelationType()).as("relation type").isEqualTo("CHARGEBACK");
            assertThat(relation.getFromLoanTransaction()).as("relation from transaction").isEqualTo(chargeback.getId());
            assertThat(relation.getToLoanTransaction()).as("relation to transaction").isEqualTo(original.getId());
            assertThat(relation.getAmount()).as("relation amount").isEqualByComparingTo(amount);
        });
    }

    @Then("a Working Capital Loan Chargeback transaction business event is raised with {string} amount")
    public void workingCapitalLoanChargebackTransactionEventRaised(final String amount) {
        eventCheckHelper.workingCapitalLoanChargebackTransactionEventCheck(getCreatedLoanId(), new BigDecimal(amount));
    }

    /**
     * Creates the product in the scenario and not in the global initializer. The regression job runs these tests on a
     * backend that does not support credit allocation rules, and that backend rejects the product request. Use the
     * product name WCLP_CHARGEBACK for the loans of this product.
     */
    @When("Admin creates a Working Capital Loan Product with chargeback credit allocation strategy {string}")
    public void createProductWithChargebackCreditAllocationStrategy(final String strategy) {
        createProductWithChargebackCreditAllocation(strategy, "");
    }

    @When("Admin creates a Working Capital Loan Product with chargeback credit allocation strategy {string} and order {string}")
    public void createProductWithChargebackCreditAllocation(final String strategy, final String order) {
        final PostWorkingCapitalLoanProductsRequest request = buildChargebackProductRequest()
                .creditAllocation(List.of(buildCreditAllocation(CHARGEBACK, strategy, order)));
        createChargebackProduct(request);
        log.info("Created WC Loan Product with chargeback credit allocation strategy {}", strategy);
    }

    @When("Admin creates a Working Capital Loan Product without chargeback credit allocation")
    public void createProductWithoutChargebackCreditAllocation() {
        createChargebackProduct(buildChargebackProductRequest());
        log.info("Created WC Loan Product without chargeback credit allocation");
    }

    @Then("Admin fails to create a Working Capital Loan Product with chargeback credit allocation transaction type {string} strategy {string} and order {string} with error {string}")
    public void createProductWithChargebackCreditAllocationFails(final String transactionType, final String strategy, final String order,
            final String errorMessage) {
        final PostWorkingCapitalLoanProductsRequest request = buildChargebackProductRequest()
                .creditAllocation(List.of(buildCreditAllocation(transactionType, strategy, order)));
        verifyCreateChargebackProductFailure(request, errorMessage);
    }

    @Then("Admin fails to create a Working Capital Loan Product with two {string} chargeback credit allocation rules with error {string}")
    public void createProductWithDuplicateChargebackCreditAllocationFails(final String strategy, final String errorMessage) {
        final PostWorkingCapitalLoanProductsRequest request = buildChargebackProductRequest().creditAllocation(
                List.of(buildCreditAllocation(CHARGEBACK, strategy, ""), buildCreditAllocation(CHARGEBACK, strategy, "")));
        verifyCreateChargebackProductFailure(request, errorMessage);
    }

    @When("Admin updates the created Working Capital Loan Product with chargeback credit allocation strategy {string}")
    public void updateProductWithChargebackCreditAllocationStrategy(final String strategy) {
        updateProductWithChargebackCreditAllocation(strategy, "");
    }

    @When("Admin updates the created Working Capital Loan Product with chargeback credit allocation strategy {string} and order {string}")
    public void updateProductWithChargebackCreditAllocation(final String strategy, final String order) {
        updateChargebackProduct(new PutWorkingCapitalLoanProductsProductIdRequest().locale(WorkingCapitalLoanRequestFactory.DEFAULT_LOCALE)
                .creditAllocation(List.of(buildCreditAllocation(CHARGEBACK, strategy, order))));
    }

    @When("Admin updates the created Working Capital Loan Product without changing the chargeback credit allocation")
    public void updateProductWithoutChangingChargebackCreditAllocation() {
        updateChargebackProduct(new PutWorkingCapitalLoanProductsProductIdRequest().locale(WorkingCapitalLoanRequestFactory.DEFAULT_LOCALE)
                .description(Utils.randomStringGenerator("Updated description ", 8)));
    }

    @When("Admin removes the chargeback credit allocation of the created Working Capital Loan Product")
    public void removeProductChargebackCreditAllocation() {
        updateChargebackProduct(new PutWorkingCapitalLoanProductsProductIdRequest().locale(WorkingCapitalLoanRequestFactory.DEFAULT_LOCALE)
                .creditAllocation(List.of()));
    }

    @When("Admin creates a working capital loan with chargeback credit allocation strategy {string} and the following data:")
    public void createWorkingCapitalLoanWithChargebackCreditAllocationStrategy(final String strategy, final DataTable table) {
        createWorkingCapitalLoanWithChargebackCreditAllocation(strategy, "", table);
    }

    @When("Admin creates a working capital loan with chargeback credit allocation strategy {string} and order {string} and the following data:")
    public void createWorkingCapitalLoanWithChargebackCreditAllocation(final String strategy, final String order, final DataTable table) {
        final PostWorkingCapitalLoansRequest loansRequest = buildCreateLoanRequest(table)
                .creditAllocation(List.of(buildCreditAllocation(CHARGEBACK, strategy, order)));
        submitWorkingCapitalLoanAccount(loansRequest);
    }

    @Then("Admin fails to create a working capital loan with chargeback credit allocation strategy {string} and order {string} with error {string} and the following data:")
    public void createWorkingCapitalLoanWithChargebackCreditAllocationFails(final String strategy, final String order,
            final String errorMessage, final DataTable table) {
        final PostWorkingCapitalLoansRequest loansRequest = buildCreateLoanRequest(table)
                .creditAllocation(List.of(buildCreditAllocation(CHARGEBACK, strategy, order)));
        verifyCreateWorkingCapitalLoanAccountFailure(loansRequest, 400, errorMessage);
    }

    @When("Admin modifies the working capital loan with chargeback credit allocation strategy {string}")
    public void modifyWorkingCapitalLoanWithChargebackCreditAllocationStrategy(final String strategy) {
        modifyWorkingCapitalLoanWithChargebackCreditAllocation(strategy, "");
    }

    @When("Admin modifies the working capital loan with chargeback credit allocation strategy {string} and order {string}")
    public void modifyWorkingCapitalLoanWithChargebackCreditAllocation(final String strategy, final String order) {
        modifyWorkingCapitalLoan(workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .creditAllocation(List.of(buildCreditAllocation(CHARGEBACK, strategy, order))));
    }

    @When("Admin modifies the working capital loan without changing the chargeback credit allocation")
    public void modifyWorkingCapitalLoanWithoutChangingChargebackCreditAllocation() {
        modifyWorkingCapitalLoan(workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .submittedOnNote(Utils.randomStringGenerator("Modified note ", 8)));
    }

    @When("Admin removes the chargeback credit allocation of the working capital loan")
    public void removeWorkingCapitalLoanChargebackCreditAllocation() {
        modifyWorkingCapitalLoan(workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest().creditAllocation(List.of()));
    }

    @Then("Admin fails to modify the working capital loan with chargeback credit allocation strategy {string} and order {string} with error {string}")
    public void modifyWorkingCapitalLoanWithChargebackCreditAllocationFails(final String strategy, final String order,
            final String errorMessage) {
        final PutWorkingCapitalLoansLoanIdRequest modifyRequest = workingCapitalLoanRequestFactory.defaultModifyWorkingCapitalLoansRequest()
                .creditAllocation(List.of(buildCreditAllocation(CHARGEBACK, strategy, order)));
        verifyModifyWorkingCapitalLoanAccountFailure(modifyRequest, 400, errorMessage);
    }

    @Then("The created Working Capital loan product has no chargeback credit allocation")
    public void createdWorkingCapitalLoanProductHasNoChargebackCreditAllocation() {
        final Long loanProductId = resolveLoanProductId(WCLP_CHARGEBACK);
        final GetWorkingCapitalLoanProductsProductIdResponse product = ok(
                () -> fineractClient.workingCapitalLoanProducts().retrieveOneWorkingCapitalLoanProduct(loanProductId, Map.of()));
        assertThat(product.getCreditAllocation()).as("product credit allocation rules").isNullOrEmpty();
    }

    @Then("Working Capital loan has no chargeback credit allocation")
    public void workingCapitalLoanHasNoChargebackCreditAllocation() {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoansLoanIdResponse loan = ok(
                () -> fineractClient.workingCapitalLoans().retrieveWorkingCapitalLoanById(loanId));
        assertThat(loan.getCreditAllocation()).as("loan credit allocation rules").isNullOrEmpty();
    }

    /**
     * Uses the delinquency bucket and the breach configuration that the scenario created. An empty cell leaves the
     * setting out of the request. Use the product name WCLP_CHARGEBACK for the loans of this product.
     */
    @When("Admin creates a Working Capital Loan Product with the created delinquency bucket and breach and the following chargeback minimum payment settings:")
    public void createProductWithChargebackMinimumPaymentSettings(final DataTable table) {
        final Map<String, String> data = table.asMaps().getFirst();
        createChargebackProduct(buildChargebackProductRequest() //
                .delinquencyBucketId(testContext().get(TestContextKey.DELINQUENCY_BUCKET_ID)) //
                .breachId(testContext().get(TestContextKey.WORKING_CAPITAL_BREACH_ID)) //
                .chargebackRaisesDelinquencyMinimumPayment(parseNullableBoolean(data.get("delinquency"))) //
                .chargebackRaisesBreachMinimumPayment(parseNullableBoolean(data.get("breach"))));
    }

    @When("Admin creates a Working Capital Loan Product with the created delinquency bucket and breach and chargeback credit allocation strategy {string} and order {string}")
    public void createProductWithBucketBreachAndChargebackCreditAllocation(final String strategy, final String order) {
        createChargebackProduct(buildChargebackProductRequest() //
                .delinquencyBucketId(testContext().get(TestContextKey.DELINQUENCY_BUCKET_ID)) //
                .breachId(testContext().get(TestContextKey.WORKING_CAPITAL_BREACH_ID)) //
                .creditAllocation(List.of(buildCreditAllocation(CHARGEBACK, strategy, order))));
    }

    @When("Admin updates the created Working Capital Loan Product with the following chargeback minimum payment settings:")
    public void updateProductWithChargebackMinimumPaymentSettings(final DataTable table) {
        final Map<String, String> data = table.asMaps().getFirst();
        updateChargebackProduct(new PutWorkingCapitalLoanProductsProductIdRequest().locale(WorkingCapitalLoanRequestFactory.DEFAULT_LOCALE)
                .chargebackRaisesDelinquencyMinimumPayment(parseNullableBoolean(data.get("delinquency")))
                .chargebackRaisesBreachMinimumPayment(parseNullableBoolean(data.get("breach"))));
    }

    @Then("The created Working Capital loan product has the following chargeback minimum payment settings:")
    public void verifyProductChargebackMinimumPaymentSettings(final DataTable table) {
        final Long loanProductId = resolveLoanProductId(WCLP_CHARGEBACK);
        final GetWorkingCapitalLoanProductsProductIdResponse product = ok(
                () -> fineractClient.workingCapitalLoanProducts().retrieveOneWorkingCapitalLoanProduct(loanProductId, Map.of()));
        assertChargebackMinimumPaymentSettings(table, product.getChargebackRaisesDelinquencyMinimumPayment(),
                product.getChargebackRaisesBreachMinimumPayment());
    }

    @Then("Working Capital loan has the following chargeback minimum payment settings:")
    public void verifyLoanChargebackMinimumPaymentSettings(final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoansLoanIdResponse loan = ok(
                () -> fineractClient.workingCapitalLoans().retrieveWorkingCapitalLoanById(loanId));
        assertChargebackMinimumPaymentSettings(table, loan.getChargebackRaisesDelinquencyMinimumPayment(),
                loan.getChargebackRaisesBreachMinimumPayment());
    }

    private static void assertChargebackMinimumPaymentSettings(final DataTable table, final Boolean actualDelinquency,
            final Boolean actualBreach) {
        final Map<String, String> data = table.asMaps().getFirst();
        assertThat(actualDelinquency).as("chargeback raises the delinquency minimum payment")
                .isEqualTo(parseNullableBoolean(data.get("delinquency")));
        assertThat(actualBreach).as("chargeback raises the breach minimum payment").isEqualTo(parseNullableBoolean(data.get("breach")));
    }

    private static Boolean parseNullableBoolean(final String value) {
        return (value == null || value.isEmpty()) ? null : Boolean.valueOf(value);
    }

    private PostWorkingCapitalLoanProductsRequest buildChargebackProductRequest() {
        return workingCapitalProductRequestFactory.defaultWorkingCapitalLoanProductRequestWithAccrualAccounting() //
                .name("WCLP-CB-" + Utils.randomStringGenerator("", 8)) //
                .allowAttributeOverrides(new PostAllowAttributeOverrides().delinquencyBucketClassification(true).breach(true)
                        .discountDefault(true).periodPaymentFrequencyType(true).periodPaymentFrequency(true)) //
                .overpaymentLiabilityAccountId(accountTypeResolver.resolve(DefaultAccountType.OTHER_CREDIT_LIABILITY));
    }

    private void createChargebackProduct(final PostWorkingCapitalLoanProductsRequest request) {
        final PostWorkingCapitalLoanProductsResponse response = ok(
                () -> fineractClient.workingCapitalLoanProducts().createWorkingCapitalLoanProduct(request, Map.of()));
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_PRODUCT_CREATE_RESPONSE, response);
        log.info("Created WC Loan Product {} with ID: {}", request.getName(), response.getResourceId());
    }

    private void verifyCreateChargebackProductFailure(final PostWorkingCapitalLoanProductsRequest request, final String errorMessage) {
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoanProducts().createWorkingCapitalLoanProduct(request, Map.of()));
        assertHttpStatus(exception, 400);
        assertValidationError(exception, errorMessage);
    }

    private void updateChargebackProduct(final PutWorkingCapitalLoanProductsProductIdRequest request) {
        final Long loanProductId = resolveLoanProductId(WCLP_CHARGEBACK);
        ok(() -> fineractClient.workingCapitalLoanProducts().updateWorkingCapitalLoanProduct(loanProductId, request, Map.of()));
        log.info("Updated WC Loan Product with ID: {}", loanProductId);
    }

    private void modifyWorkingCapitalLoan(final PutWorkingCapitalLoansLoanIdRequest modifyRequest) {
        final PutWorkingCapitalLoansLoanIdResponse response = ok(
                () -> fineractClient.workingCapitalLoans().modifyWorkingCapitalLoanApplicationById(getCreatedLoanId(), modifyRequest, ""));
        testContext().set(TestContextKey.LOAN_MODIFY_RESPONSE, response);
        log.info("Working Capital Loan modified with ID: {}", response.getResourceId());
    }

    private static PostWorkingCapitalCreditAllocation buildCreditAllocation(final String transactionType, final String strategy,
            final String order) {
        final List<String> allocationTypes = parseCreditAllocationOrder(order);
        final List<WorkingCapitalCreditAllocationOrder> creditAllocationOrder = new ArrayList<>();
        for (int i = 0; i < allocationTypes.size(); i++) {
            creditAllocationOrder.add(new WorkingCapitalCreditAllocationOrder().creditAllocationRule(allocationTypes.get(i)).order(i + 1));
        }
        return new PostWorkingCapitalCreditAllocation().transactionType(transactionType)
                .creditAllocationStrategy(StringUtils.isBlank(strategy) ? null : strategy)
                .creditAllocationOrder(creditAllocationOrder.isEmpty() ? null : creditAllocationOrder);
    }

    @Then("The created Working Capital loan product has chargeback credit allocation strategy {string}")
    public void createdWorkingCapitalLoanProductHasChargebackCreditAllocationStrategy(final String strategy) {
        createdWorkingCapitalLoanProductHasChargebackCreditAllocation(strategy, "");
    }

    @Then("The created Working Capital loan product has chargeback credit allocation strategy {string} with order {string}")
    public void createdWorkingCapitalLoanProductHasChargebackCreditAllocation(final String strategy, final String order) {
        final Long loanProductId = resolveLoanProductId(WCLP_CHARGEBACK);
        final GetWorkingCapitalLoanProductsProductIdResponse product = ok(
                () -> fineractClient.workingCapitalLoanProducts().retrieveOneWorkingCapitalLoanProduct(loanProductId, Map.of()));
        assertChargebackCreditAllocation(product.getCreditAllocation(), strategy, order);
    }

    @Then("Working Capital loan has chargeback credit allocation strategy {string}")
    public void workingCapitalLoanHasChargebackCreditAllocationStrategy(final String strategy) {
        workingCapitalLoanHasChargebackCreditAllocation(strategy, "");
    }

    @Then("Working Capital loan has chargeback credit allocation strategy {string} with order {string}")
    public void workingCapitalLoanHasChargebackCreditAllocation(final String strategy, final String order) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoansLoanIdResponse loan = ok(
                () -> fineractClient.workingCapitalLoans().retrieveWorkingCapitalLoanById(loanId));
        assertChargebackCreditAllocation(loan.getCreditAllocation(), strategy, order);
    }

    private void assertChargebackCreditAllocation(final List<GetWorkingCapitalCreditAllocation> creditAllocation, final String strategy,
            final String order) {
        final List<String> expectedOrder = parseCreditAllocationOrder(order);
        assertThat(creditAllocation).as("credit allocation rules").singleElement().satisfies(rule -> {
            assertThat(rule.getTransactionType()).as("credit allocation transaction type").isEqualTo("CHARGEBACK");
            assertThat(rule.getCreditAllocationStrategy()).as("credit allocation strategy").isEqualTo(strategy);
            final List<WorkingCapitalCreditAllocationOrder> actualOrder = rule.getCreditAllocationOrder() == null ? List.of()
                    : rule.getCreditAllocationOrder();
            assertThat(actualOrder.stream().sorted(Comparator.comparing(WorkingCapitalCreditAllocationOrder::getOrder))
                    .map(WorkingCapitalCreditAllocationOrder::getCreditAllocationRule).toList()).as("credit allocation order")
                    .isEqualTo(expectedOrder);
        });
    }

    private static List<String> parseCreditAllocationOrder(final String order) {
        return StringUtils.isBlank(order) ? List.of() : Arrays.stream(order.split(",")).map(String::trim).toList();
    }

    private ExecuteWorkingCapitalLoanTransactionCommandRequest buildChargebackRequest(final double transactionAmount) {
        return new ExecuteWorkingCapitalLoanTransactionCommandRequest().transactionAmount(BigDecimal.valueOf(transactionAmount))
                .locale(WorkingCapitalLoanRequestFactory.DEFAULT_LOCALE);
    }

    @Then("Customer makes {string} transaction on {string} with {double} transaction amount on Working Capital loan with the following payment details:")
    public void makeWorkingCapitalLoanTransactionLikeWithPaymentDetails(final String transactionTypeInput, final String transactionDate,
            final double transactionAmount, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final String command = TransactionType.valueOf(transactionTypeInput).getValue();
        final PostWorkingCapitalLoanTransactionsPaymentDetailRequest paymentDetails = buildPaymentDetailsFromTable(table);
        final PostWorkingCapitalLoanTransactionsRequest request = buildRepaymentRequest(transactionDate, transactionAmount, paymentDetails);
        final PostWorkingCapitalLoanTransactionsResponse response = executeRepaymentLikeById(loanId, command, request);
        validateRepaymentResponse(response, transactionAmount, transactionDate, loanId);
    }

    @Then("Working Capital loan transaction with type {string} has payment type {string}")
    public void workingCapitalLoanTransactionHasPaymentType(final String transactionTypeInput, final String expectedPaymentTypeName) {
        final String expectedTransactionType = TransactionType.valueOf(transactionTypeInput).getValue();
        final String expectedTypeCode = "loanTransactionType." + expectedTransactionType;
        final String lastTransactionDate = testContext().get(WC_LAST_TRANSACTION_DATE);
        final BigDecimal lastTransactionAmount = testContext().get(WC_LAST_TRANSACTION_AMOUNT);

        final GetWorkingCapitalLoanTransactionIdResponse txn = getLastStoredTransactionDetailsByTrnType(transactionTypeInput,
                lastTransactionDate, lastTransactionAmount);
        checkTransactionPaymentDataPresent(txn, transactionTypeInput, expectedTypeCode);

        assert txn.getPaymentDetailData() != null;
        assert txn.getPaymentDetailData().getPaymentType() != null;
        assertThat(txn.getPaymentDetailData().getPaymentType().getName()).as("payment type name on %s transaction", transactionTypeInput)
                .isEqualTo(expectedPaymentTypeName);
    }

    @Then("Working Capital loan transaction with type {string} has payment details:")
    public void workingCapitalLoanTransactionHasPaymentDetails(final String transactionType, final DataTable dataTable) {
        final String expectedTransactionType = TransactionType.valueOf(transactionType).getValue();
        final String expectedTypeCode = "loanTransactionType." + expectedTransactionType;
        final String lastTransactionDate = testContext().get(WC_LAST_TRANSACTION_DATE);
        final BigDecimal lastTransactionAmount = testContext().get(WC_LAST_TRANSACTION_AMOUNT);
        final GetWorkingCapitalLoanTransactionIdResponse txn = getLastStoredTransactionDetailsByTrnType(transactionType,
                lastTransactionDate, lastTransactionAmount);
        checkTransactionPaymentDataPresent(txn, transactionType, expectedTypeCode);

        checkPaymentDetailData(txn, dataTable);
    }

    @Then("Working Capital loan transaction with type {string} with date {string} and amount {string} has payment details:")
    public void workingCapitalLoanTransactionHasPaymentDetails(final String transactionType, final String transactionDate,
            final String amount, final DataTable dataTable) {
        final String expectedTransactionType = TransactionType.valueOf(transactionType).getValue();
        final String expectedTypeCode = "loanTransactionType." + expectedTransactionType;
        final BigDecimal transactionAmount = new BigDecimal(amount);
        final GetWorkingCapitalLoanTransactionIdResponse txn = getLastStoredTransactionDetailsByTrnType(transactionType, transactionDate,
                transactionAmount);
        checkTransactionPaymentDataPresent(txn, transactionType, expectedTypeCode);

        checkPaymentDetailData(txn, dataTable);
    }

    private GetWorkingCapitalLoanTransactionIdResponse getLastStoredTransactionDetailsByTrnType(final String transactionTypeInput,
            String lastTransactionDate, BigDecimal lastTransactionAmount) {
        final String expectedTransactionType = TransactionType.valueOf(transactionTypeInput).getValue();
        final String expectedTypeCode = "loanTransactionType." + expectedTransactionType;
        final Long loanId = getCreatedLoanId();
        final String lastTransactionType = testContext().get(WC_LAST_TRANSACTION_TYPE);
        Assertions.assertNotNull(lastTransactionType,
                String.format("WC transaction type must be present before asserting payment type for %s", transactionTypeInput));
        Assertions.assertNotNull(lastTransactionDate,
                String.format("WC transaction date must be present before asserting payment type for %s", transactionTypeInput));
        Assertions.assertNotNull(lastTransactionAmount,
                String.format("WC transaction amount must be present before asserting payment type for %s", transactionTypeInput));
        assertThat(lastTransactionType).as("last WC transaction type").isEqualTo(expectedTransactionType);

        final List<GetWorkingCapitalLoanTransactionIdResponse> transactions = retrieveLoanTransactions(loanId).getContent();
        Assertions.assertNotNull(transactions, "WC loan transactions list must not be null");
        final List<GetWorkingCapitalLoanTransactionIdResponse> matchingTransactions = transactions.stream()
                .filter(t -> !Boolean.TRUE.equals(t.getReversed()) && t.getType() != null && expectedTypeCode.equals(t.getType().getCode()))
                .filter(t -> t.getTransactionDate() != null && lastTransactionDate.equals(DATE_FORMATTER.format(t.getTransactionDate())))
                .filter(t -> t.getTransactionAmount() != null && t.getTransactionAmount().compareTo(lastTransactionAmount) == 0).toList();
        assertThat(matchingTransactions)
                .as("active %s WC transaction on %s with amount %s", transactionTypeInput, lastTransactionDate, lastTransactionAmount)
                .hasSize(1);
        final Long transactionId = matchingTransactions.getFirst().getId();
        Assertions.assertNotNull(transactionId, String.format("transaction id must be present on %s transaction", transactionTypeInput));

        final GetWorkingCapitalLoanTransactionIdResponse txn = ok(
                () -> fineractClient.workingCapitalLoanTransactions().retrieveWorkingCapitalLoanTransactionById(loanId, transactionId));
        return txn;
    }

    private void checkTransactionPaymentDataPresent(GetWorkingCapitalLoanTransactionIdResponse txn, String transactionTypeInput,
            String expectedTypeCode) {
        Assertions.assertNotNull(txn.getType(), String.format("transaction type must be present on %s transaction", transactionTypeInput));
        assertThat(txn.getType().getCode()).as("transaction type code").isEqualTo(expectedTypeCode);
        Assertions.assertNotNull(txn.getPaymentDetailData(),
                String.format("paymentDetailData must be present on %s transaction", transactionTypeInput));
        Assertions.assertNotNull(txn.getPaymentDetailData().getPaymentType(),
                String.format("paymentType must be present on %s transaction", transactionTypeInput));

    }

    private void checkPaymentDetailData(GetWorkingCapitalLoanTransactionIdResponse txn, DataTable dataTable) {
        final List<List<String>> data = dataTable.asLists();
        final List<String> paymentDetailsExpected = data.get(1);

        final String paymentType = paymentDetailsExpected.get(0);
        final String accountNumber = paymentDetailsExpected.get(1);
        final String checkNumber = paymentDetailsExpected.get(2);
        final String routingCode = paymentDetailsExpected.get(3);
        final String receiptNumber = paymentDetailsExpected.get(4);
        final String bankNumber = paymentDetailsExpected.get(5);

        final SoftAssertions assertions = new SoftAssertions();
        assert txn.getPaymentDetailData() != null;
        assert txn.getPaymentDetailData().getPaymentType() != null;
        assertions.assertThat(txn.getPaymentDetailData().getPaymentType().getName()).isEqualTo(paymentType);
        assertions.assertThat(txn.getPaymentDetailData().getAccountNumber()).isEqualTo(accountNumber);
        assertions.assertThat(txn.getPaymentDetailData().getCheckNumber()).isEqualTo(checkNumber);
        assertions.assertThat(txn.getPaymentDetailData().getRoutingCode()).isEqualTo(routingCode);
        assertions.assertThat(txn.getPaymentDetailData().getReceiptNumber()).isEqualTo(receiptNumber);
        assertions.assertThat(txn.getPaymentDetailData().getBankNumber()).isEqualTo(bankNumber);
        assertions.assertAll();
    }

    private PostWorkingCapitalLoanTransactionsRequest buildCreditBalanceRefundRequest(final String transactionDate,
            final double transactionAmount, final PostWorkingCapitalLoanTransactionsPaymentDetailRequest paymentDetails) {
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionDate(transactionDate)
                .transactionAmount(BigDecimal.valueOf(transactionAmount));

        if (paymentDetails != null) {
            request.paymentDetails(paymentDetails);
        }
        return request;
    }

    private PostWorkingCapitalLoanTransactionsResponse executeCreditBalanceRefundById(final Long loanId,
            final PostWorkingCapitalLoanTransactionsRequest cbrRequest) {
        log.debug("Making creditBalanceRefund for loan ID: {}, transactionDate: {}, transactionAmount: {}", loanId,
                cbrRequest.getTransactionDate(), cbrRequest.getTransactionAmount());
        final int before = countJournalEntriesForLoan(loanId);
        final PostWorkingCapitalLoanTransactionsResponse response = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "creditBalanceRefund", cbrRequest));
        rememberLastWorkingCapitalTransaction("creditBalanceRefund", cbrRequest.getTransactionDate(), cbrRequest.getTransactionAmount());
        final int after = countJournalEntriesForLoan(loanId);
        testContext().set(WC_CBR_JOURNAL_ENTRIES_BEFORE, before);
        testContext().set(WC_CBR_JOURNAL_ENTRIES_AFTER, after);
        return response;
    }

    public void creditBalanceRefundWCLoanFailure(final String transactionDate, final double transactionAmount, int errorCode,
            String errorMessage) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsRequest cbrRequest = buildCreditBalanceRefundRequest(transactionDate, transactionAmount,
                null);
        CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "creditBalanceRefund", cbrRequest));
        assertThat(exception.getStatus()).as(errorMessage).isEqualTo(errorCode);
        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    private PostWorkingCapitalLoanTransactionsRequest buildRepaymentRequest(final String transactionDate, final double transactionAmount,
            final PostWorkingCapitalLoanTransactionsPaymentDetailRequest paymentDetails) {
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionDate(transactionDate)
                .transactionAmount(BigDecimal.valueOf(transactionAmount));

        if (paymentDetails != null) {
            request.paymentDetails(paymentDetails);
        }

        return request;
    }

    private PostWorkingCapitalLoanTransactionsRequest buildRepaymentRequestWithExternalId(final String transactionDate,
            final double transactionAmount, final String externalId) {
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionDate(transactionDate)
                .transactionAmount(BigDecimal.valueOf(transactionAmount)).externalId(externalId);
        return request;
    }

    private PostWorkingCapitalLoanTransactionsResponse executeRepaymentLikeById(final Long loanId, final String transactionType,
            final PostWorkingCapitalLoanTransactionsRequest repaymentRequest) {
        return executeRepaymentLikeById(fineractClient, loanId, transactionType, repaymentRequest);
    }

    private PostWorkingCapitalLoanTransactionsResponse executeRepaymentLikeById(final FineractFeignClient client, final Long loanId,
            final String transactionType, final PostWorkingCapitalLoanTransactionsRequest repaymentRequest) {
        log.debug("Making {} for loan ID: {}, transactionDate: {}, transactionAmount: {}", transactionType, loanId,
                repaymentRequest.getTransactionDate(), repaymentRequest.getTransactionAmount());

        final PostWorkingCapitalLoanTransactionsResponse response = ok(() -> client.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, transactionType, repaymentRequest));
        rememberLastWorkingCapitalTransaction(transactionType, repaymentRequest.getTransactionDate(),
                repaymentRequest.getTransactionAmount());
        return response;
    }

    private PostWorkingCapitalLoanTransactionsResponse executeRepaymentByExternalId(final String loanExternalId,
            final PostWorkingCapitalLoanTransactionsRequest repaymentRequest) {
        return executeRepaymentByExternalId(fineractClient, loanExternalId, repaymentRequest);
    }

    private PostWorkingCapitalLoanTransactionsResponse executeRepaymentByExternalId(final FineractFeignClient client,
            final String loanExternalId, final PostWorkingCapitalLoanTransactionsRequest repaymentRequest) {
        log.debug("Making repayment for loan externalId: {}, transactionDate: {}, transactionAmount: {}", loanExternalId,
                repaymentRequest.getTransactionDate(), repaymentRequest.getTransactionAmount());

        final String transactionType = TransactionType.REPAYMENT.getValue();
        final PostWorkingCapitalLoanTransactionsResponse response = ok(() -> client.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionByExternalId(loanExternalId, transactionType, repaymentRequest));
        rememberLastWorkingCapitalTransaction(transactionType, repaymentRequest.getTransactionDate(),
                repaymentRequest.getTransactionAmount());
        return response;
    }

    private void rememberLastWorkingCapitalTransaction(final String transactionType, final String transactionDate,
            final BigDecimal transactionAmount) {
        testContext().set(WC_LAST_TRANSACTION_TYPE, transactionType);
        testContext().set(WC_LAST_TRANSACTION_DATE, transactionDate);
        testContext().set(WC_LAST_TRANSACTION_AMOUNT, transactionAmount);
    }

    @Then("Working Capital loan amortization schedule has {int} periods, with the following data for periods:")
    public void verifyAmortizationSchedulePeriods(final int linesExpected, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final ProjectedAmortizationScheduleData schedule = ok(
                () -> fineractClient.workingCapitalLoans().retrieveAmortizationSchedule(loanId));
        assertNotNull(schedule, "Amortization schedule should not be null");
        assertNotNull(schedule.getPayments(), "Amortization schedule payments should not be null");

        final List<ProjectedAmortizationSchedulePaymentData> periods = schedule.getPayments();
        final int linesActual = (int) periods.stream().filter(p -> p.getPaymentNo() != null).count();

        final List<List<String>> data = table.asLists();
        final List<String> headers = data.getFirst();
        final int dateColumn = headers.indexOf("paymentDate");
        assertThat(dateColumn).as("Table must contain 'paymentDate' column").isGreaterThanOrEqualTo(0);

        final SoftAssertions assertions = new SoftAssertions();
        for (int i = 1; i < data.size(); i++) {
            final List<String> expectedValues = data.get(i);
            final String paymentDateExpected = expectedValues.get(dateColumn);

            final List<ProjectedAmortizationSchedulePaymentData> matchingPeriods = periods.stream()
                    .filter(p -> p.getPaymentDate() != null && paymentDateExpected.equals(FORMATTER.format(p.getPaymentDate()))).toList();

            final boolean containsExpectedValues = matchingPeriods.stream()
                    .anyMatch(period -> matchesExpectedWcAmortizationRow(headers, expectedValues, period));
            assertions.assertThat(containsExpectedValues)
                    .as("Wrong value in line %s of amortization schedule: \n actual=%s,\n expected=%s", i, matchingPeriods.stream()
                            .map(period -> fetchValuesOfWcAmortizationSchedule(headers, period)).collect(Collectors.toList()),
                            expectedValues)
                    .isTrue();
        }

        assertions.assertThat(linesActual)
                .as("Wrong number of lines in WC amortization schedule: \n actual=%s,\n expected=%s", linesActual, linesExpected)
                .isEqualTo(linesExpected);
        assertions.assertAll();
    }

    private String asText(final BigDecimal value) {
        return value == null ? null : value.toString();
    }

    private boolean matchesExpectedWcAmortizationRow(final List<String> headers, final List<String> expectedValues,
            final ProjectedAmortizationSchedulePaymentData period) {
        for (int idx = 0; idx < headers.size(); idx++) {
            final String header = headers.get(idx);
            final String expected = expectedValues.get(idx);
            final String actual = extractWcScheduleCellValue(header, period);
            final boolean matches = "paymentDate".equals(header) ? WorkingCapitalScheduleMatcher.matchesFormattedDate(actual, expected)
                    : WorkingCapitalScheduleMatcher.matchesDecimal(parseDecimal(actual), expected);
            if (!matches) {
                return false;
            }
        }
        return true;
    }

    private List<String> fetchValuesOfWcAmortizationSchedule(final List<String> header,
            final ProjectedAmortizationSchedulePaymentData period) {
        final List<String> actualValues = new ArrayList<>();
        for (final String headerName : header) {
            actualValues.add(extractWcScheduleCellValue(headerName, period));
        }
        return actualValues;
    }

    private String extractWcScheduleCellValue(final String headerName, final ProjectedAmortizationSchedulePaymentData period) {
        return switch (headerName) {
            case "paymentNo" -> period.getPaymentNo() == null ? null : period.getPaymentNo().toString();
            case "paymentDate" -> period.getPaymentDate() == null ? null : FORMATTER.format(period.getPaymentDate());
            case "expectedPaymentAmount" -> asText(period.getExpectedPaymentAmount());
            case "expectedBalance" -> asText(period.getExpectedBalance());
            case "actualBalance" -> asText(period.getActualBalance());
            case "expectedAmortizationAmount" -> asText(period.getExpectedAmortizationAmount());
            case "actualPaymentAmount" -> asText(period.getActualPaymentAmount());
            case "actualAmortizationAmount" -> asText(period.getActualAmortizationAmount());
            case "chargebackAmount" -> asText(period.getChargebackAmount());
            case "chargebackAmortizationAmount" -> asText(period.getChargebackAmortizationAmount());
            case "expectedDiscountFeeBalance" -> asText(period.getExpectedDiscountFeeBalance());
            case "actualDiscountFeeBalance" -> asText(period.getActualDiscountFeeBalance());
            default -> throw new IllegalStateException(String.format("Header name %s cannot be found", headerName));
        };
    }

    private BigDecimal parseDecimal(final String value) {
        return WorkingCapitalScheduleMatcher.isBlank(value) ? null : new BigDecimal(value);
    }

    private void validateRepaymentResponse(final PostWorkingCapitalLoanTransactionsResponse response, final double transactionAmount,
            final String transactionDate, final Object loanIdentifier) {
        assertNotNull(response, "Repayment response should not be null");
        assertNotNull(response.getResourceId(), "Repayment transaction ID should not be null");
        log.debug("Working Capital loan repayment of {} made on {} for loan {}, transaction ID: {}", transactionAmount, transactionDate,
                loanIdentifier, response.getResourceId());
    }

    private PostWorkingCapitalLoanTransactionsPaymentDetailRequest buildPaymentDetailsFromTable(final DataTable table) {
        final Map<String, String> paymentDetailsMap = convertDataTableToMap(table);
        return buildPaymentDetailsObject(paymentDetailsMap);
    }

    private Map<String, String> convertDataTableToMap(final DataTable table) {
        final List<List<String>> rows = table.asLists(String.class);
        final List<String> headers = rows.getFirst();
        final List<String> values = rows.get(1);

        final Map<String, String> map = new HashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            map.put(headers.get(i), values.get(i));
        }
        return map;
    }

    private PostWorkingCapitalLoanTransactionsPaymentDetailRequest buildPaymentDetailsObject(final Map<String, String> paymentDetailsMap) {
        final PostWorkingCapitalLoanTransactionsPaymentDetailRequest paymentDetails = new PostWorkingCapitalLoanTransactionsPaymentDetailRequest();

        if (paymentDetailsMap.containsKey("paymentType")) {
            final DefaultPaymentType paymentType = DefaultPaymentType.valueOf(paymentDetailsMap.get("paymentType"));
            final long paymentTypeId = paymentTypeResolver.resolve(paymentType);
            paymentDetails.paymentTypeId(paymentTypeId);
        }
        if (paymentDetailsMap.containsKey("accountNumber")) {
            paymentDetails.accountNumber(paymentDetailsMap.get("accountNumber"));
        }
        if (paymentDetailsMap.containsKey("checkNumber")) {
            paymentDetails.checkNumber(paymentDetailsMap.get("checkNumber"));
        }
        if (paymentDetailsMap.containsKey("routingCode")) {
            paymentDetails.routingCode(paymentDetailsMap.get("routingCode"));
        }
        if (paymentDetailsMap.containsKey("receiptNumber")) {
            paymentDetails.receiptNumber(paymentDetailsMap.get("receiptNumber"));
        }
        if (paymentDetailsMap.containsKey("bankNumber")) {
            paymentDetails.bankNumber(paymentDetailsMap.get("bankNumber"));
        }

        return paymentDetails;
    }

    @Then("Initiating a {string} transaction on {string} with {double} transaction amount on Working Capital loan results an error with the following data:")
    public void initiateTransactionResultsAnErrorWithDetails(final String transactionTypeInput, final String transactionDate,
            final double transactionAmount, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final TransactionType transactionType = TransactionType.valueOf(transactionTypeInput);
        final String transactionTypeValue = transactionType.getValue();
        final PostWorkingCapitalLoanTransactionsRequest transactionRequest = buildRepaymentRequest(transactionDate, transactionAmount,
                null);

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, transactionTypeValue, transactionRequest));

        if (table != null) {
            verifyErrorResponse(exception, table);
        }

        log.debug("Verified working capital loan {} transaction failed with expected error for loan {}", transactionTypeValue, loanId);
    }

    @Then("Initiating a repayment on {string} with {double} transaction amount on Working Capital loan results an error with the following data:")
    public void initiateRepaymentResultsAnErrorWithDetails(final String transactionDate, final double transactionAmount,
            final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsRequest repaymentRequest = buildRepaymentRequest(transactionDate, transactionAmount, null);

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "repayment", repaymentRequest));

        if (table != null) {
            verifyErrorResponse(exception, table);
        }

        log.debug("Verified working capital loan repayment failed with expected error for loan {}", loanId);
    }

    @Then("Initiating a credit balance refund on {string} with {double} transaction amount on Working Capital loan results an error with the following data:")
    public void initiateCreditBalanceRefundResultsAnErrorWithDetails(final String transactionDate, final double transactionAmount,
            final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsRequest cbrRequest = buildCreditBalanceRefundRequest(transactionDate, transactionAmount,
                null);

        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "creditBalanceRefund", cbrRequest));

        if (table != null) {
            verifyErrorResponse(exception, table);
        }
        log.debug("Verified working capital loan credit balance refund failed with expected error for loan {}", loanId);
    }

    @Given("A code value {string} exists for code name {string}")
    public void ensureCodeValueExistsForCodeName(final String valueName, final String codeName) {
        final Long codeId = codeHelper.retrieveCodeByName(codeName).getId();
        final List<GetCodeValuesDataResponse> existing = ok(() -> fineractClient.codeValues().retrieveAllCodeValues(codeId));
        final Long codeValueId = existing.stream().filter(v -> valueName.equals(v.getName())).map(GetCodeValuesDataResponse::getId)
                .findFirst().orElseGet(
                        () -> codeHelper.createCodeValue(codeId, new PostCodeValuesDataRequest().name(valueName).isActive(true).position(0))
                                .getSubResourceId());
        testContext().set(cbrClassificationContextKey(codeName, valueName), codeValueId);
    }

    @When("Admin brings the working capital loan to {string}")
    public void bringWorkingCapitalLoanToStatus(final String status) {
        final LoanStatus target = LoanStatus.valueOf(status);
        final PostWorkingCapitalLoansRequest createReq = testContext().get(TestContextKey.LOAN_CREATE_REQUEST);
        final String submissionDate = createReq.getSubmittedOnDate();
        switch (target) {
            case SUBMITTED_AND_PENDING_APPROVAL -> {
            }
            case APPROVED -> approveWCLoanOnDate(submissionDate, "9000");
            case ACTIVE -> {
                approveWCLoanOnDate(submissionDate, "9000");
                disburseWCLoanOnDate(submissionDate, "9000");
            }
            case CLOSED_OBLIGATIONS_MET -> {
                approveWCLoanOnDate(submissionDate, "9000");
                disburseWCLoanOnDate(submissionDate, "9000");
                final String nextDay = nextDay(submissionDate);
                businessDateHelper.setBusinessDate(nextDay);
                makeWorkingCapitalLoanRepayment(nextDay, 9000.0);
            }
            default -> throw new IllegalArgumentException("Unsupported target status for bringWorkingCapitalLoanToStatus: " + status);
        }
    }

    private static String nextDay(final String date) {
        return FORMATTER.format(java.time.LocalDate.parse(date, FORMATTER).plusDays(1));
    }

    private void approveWCLoanOnDate(final String approvalDate, final String amount) {
        final PostWorkingCapitalLoansLoanIdRequest approveRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanApproveRequest().approvedOnDate(approvalDate).expectedDisbursementDate(approvalDate)
                .approvedLoanAmount(new BigDecimal(amount));
        testContext().set(TestContextKey.LOAN_APPROVAL_REQUEST, approveRequest);
        executeStateTransition("approve", approveRequest, TestContextKey.LOAN_APPROVAL_RESPONSE, false);
    }

    private void disburseWCLoanOnDate(final String actualDisbursementDate, final String amount) {
        final PostWorkingCapitalLoansLoanIdRequest disburseRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanDisburseRequest().actualDisbursementDate(actualDisbursementDate)
                .transactionAmount(new BigDecimal(amount));
        testContext().set(TestContextKey.LOAN_DISBURSE_REQUEST, disburseRequest);
        executeStateTransition("disburse", disburseRequest, TestContextKey.LOAN_DISBURSE_RESPONSE, false);
    }

    @When("Admin requests the Working Capital loan transaction template for command {string}")
    public void requestWorkingCapitalLoanTransactionTemplate(final String command) {
        final Long loanId = getCreatedLoanId();
        final WorkingCapitalLoanTransactionTemplateResponse template = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .getWorkingCapitalLoanTransactionTemplateById(loanId, command, null, null, null));
        testContext().set(WC_CBR_TEMPLATE_RESPONSE, template);
    }

    @Then("The Working Capital loan transaction template expectedAmount is {string}")
    public void assertWorkingCapitalLoanTransactionTemplateExpectedAmount(final String expected) {
        final WorkingCapitalLoanTransactionTemplateResponse template = testContext().get(WC_CBR_TEMPLATE_RESPONSE);
        assertNotNull(template, "Template response should not be null");
        assertThat(template.getExpectedAmount()).as("Template expectedAmount").isNotNull();
        assertThat(template.getExpectedAmount().compareTo(new BigDecimal(expected)))
                .as("Template expectedAmount %s should equal %s", template.getExpectedAmount(), expected).isEqualTo(0);
    }

    @Then("Working Capital loan balance overpaymentAmount is {string}")
    public void assertWorkingCapitalLoanBalanceOverpaymentAmount(final String expected) {
        assertBalanceFieldEquals("overpaymentAmount", expected);
    }

    @Then("Working Capital loan balance principalOutstanding is {string}")
    public void assertWorkingCapitalLoanBalancePrincipalOutstanding(final String expected) {
        assertBalanceFieldEquals("principalOutstanding", expected);
    }

    @Then("Working Capital loan balance payload contains the following fields:")
    public void assertWorkingCapitalLoanBalancePayloadFields(final DataTable table) {
        final List<List<String>> rows = table.asLists();
        for (int i = 1; i < rows.size(); i++) {
            assertBalanceFieldEquals(rows.get(i).getFirst(), rows.get(i).get(1));
        }
    }

    private void assertBalanceFieldEquals(final String field, final String expected) {
        final GetBalance balance = retrieveLoanDetails(getCreatedLoanId()).getBalance();
        assertNotNull(balance, "Balance payload should not be null");
        final BigDecimal actual = switch (field) {
            case "totalDiscountFee" -> balance.getTotalDiscountFee();
            case "totalDiscountFeeAdjustment" -> balance.getTotalDiscountFeeAdjustment();
            case "overpaymentAmount" -> balance.getOverpaymentAmount();
            case "principalOutstanding" -> balance.getPrincipalOutstanding();
            case "totalPaidPrincipal" -> balance.getPrincipalPaid();
            case "realizedIncome" -> balance.getRealizedIncomeFromDiscountFee();
            case "unrealizedIncome" -> balance.getUnrealizedIncomeFromDiscountFee();
            case "totalWrittenOff" -> balance.getTotalWrittenOff();
            case "totalRecovered" -> balance.getTotalRecovered();
            case "writtenOffOutstanding" -> balance.getWrittenOffOutstanding();
            case "feeWaived" -> balance.getFeeWaived();
            case "penaltyWaived" -> balance.getPenaltyWaived();
            case "principalChargedBack" -> balance.getPrincipalChargedBack();
            case "feeChargedBack" -> balance.getFeeChargedBack();
            case "penaltyChargedBack" -> balance.getPenaltyChargedBack();
            case "feeOutstanding" -> balance.getFeeOutstanding();
            case "penaltyOutstanding" -> balance.getPenaltyOutstanding();
            default -> throw new IllegalArgumentException("Unknown balance field: " + field);
        };
        assertNotNull(actual, "Balance field " + field + " should not be null");
        assertThat(actual.compareTo(new BigDecimal(expected))).as("Balance field %s actual=%s, expected=%s", field, actual, expected)
                .isEqualTo(0);
    }

    @Then("Verify Working Capital loan credit balance refund transaction has classification {string}")
    public void verifyCreditBalanceRefundTransactionHasClassification(final String classificationName) {
        final GetWorkingCapitalLoanTransactionIdResponse cbr = latestCreditBalanceRefundTransaction();
        assertThat(cbr.getClassification()).as("CBR classification").isNotNull();
        assertThat(cbr.getClassification().getName()).as("CBR classification name").isEqualTo(classificationName);
    }

    @Then("Verify Working Capital loan credit balance refund transaction has type {string} and externalId {string}")
    public void verifyCreditBalanceRefundTransactionHasTypeAndExternalId(final String expectedType, final String expectedExternalId) {
        final String resolvedExternalId = resolveExternalIdSlot(expectedExternalId);
        final GetWorkingCapitalLoanTransactionsResponse loan = retrieveLoanTransactions(getCreatedLoanId());
        final GetWorkingCapitalLoanTransactionIdResponse cbr = loan.getContent().stream()
                .filter(t -> resolvedExternalId.equals(t.getExternalId())).findFirst()
                .orElseThrow(() -> new IllegalStateException("No WC loan transaction with externalId " + resolvedExternalId));
        final String typeCode = cbr.getType() == null ? null : cbr.getType().getCode();
        assertThat(typeCode).as("CBR transaction type code")
                .isEqualTo("loanTransactionType." + CaseFormat.UPPER_UNDERSCORE.to(CaseFormat.LOWER_CAMEL, expectedType));
        assertThat(cbr.getExternalId()).as("CBR externalId").isEqualTo(resolvedExternalId);
    }

    @Then("Working Capital credit balance refund transaction business event is raised with {string} amount and reversed {string}")
    public void workingCapitalCreditBalanceRefundTransactionEventRaised(final String amount, final String reversed) {
        eventCheckHelper.workingCapitalLoanCreditBalanceRefundTransactionEventCheck(getCreatedLoanId(), new BigDecimal(amount));
        assertThat(Boolean.parseBoolean(reversed)).isFalse();
    }

    @Then("No accounting journal entries are created for the Working Capital loan credit balance refund transaction")
    public void noJournalEntriesForCreditBalanceRefund() {
        final Integer before = testContext().get(WC_CBR_JOURNAL_ENTRIES_BEFORE);
        final Integer after = testContext().get(WC_CBR_JOURNAL_ENTRIES_AFTER);
        assertThat(before).as("Journal entries amount before CBR").isNotNull();
        assertThat(after).as("Journal entries amount after CBR").isNotNull();
        assertThat(after).as("CBR should not create accounting journal entries; before=%s, after=%s", before, after).isEqualTo(before);
    }

    private int countJournalEntriesForLoan(final Long loanId) {
        final JournalEntriesApi.RetrieveAllJournalEntriesQueryParams params = new JournalEntriesApi.RetrieveAllJournalEntriesQueryParams()
                .loanId(loanId).limit(1);
        final GetJournalEntriesTransactionIdResponse response = ok(() -> fineractClient.journalEntries().retrieveAllJournalEntries(params));
        assertThat(response).as("Journal entries response").isNotNull();
        // A page has at most 100 journal entries, thus the total of the response gives the count.
        return response.getTotalFilteredRecords() == null ? 0 : response.getTotalFilteredRecords().intValue();
    }

    @Then("Customer makes credit balance refund on {string} with {double} transaction amount on Working Capital loan with valid classification {string}")
    public void makeCreditBalanceRefundWithValidClassification(final String transactionDate, final double transactionAmount,
            final String classificationName) {
        final Long classificationId = resolveCbrClassificationId(classificationName);
        final PostWorkingCapitalLoanTransactionsRequest cbrRequest = buildCreditBalanceRefundRequest(transactionDate, transactionAmount,
                null).classificationId(classificationId);
        final PostWorkingCapitalLoanTransactionsResponse response = executeCreditBalanceRefundById(getCreatedLoanId(), cbrRequest);
        validateRepaymentResponse(response, transactionAmount, transactionDate, getCreatedLoanId());
    }

    @Then("Customer makes credit balance refund on {string} with {double} transaction amount on Working Capital loan with note {string}")
    public void makeCreditBalanceRefundWithNote(final String transactionDate, final double transactionAmount, final String note) {
        final PostWorkingCapitalLoanTransactionsRequest cbrRequest = buildCreditBalanceRefundRequest(transactionDate, transactionAmount,
                null).note(note);
        final PostWorkingCapitalLoanTransactionsResponse response = executeCreditBalanceRefundById(getCreatedLoanId(), cbrRequest);
        validateRepaymentResponse(response, transactionAmount, transactionDate, getCreatedLoanId());
    }

    @Then("Customer makes credit balance refund on {string} with {double} transaction amount and externalId {string} on Working Capital loan")
    public void makeCreditBalanceRefundWithExternalId(final String transactionDate, final double transactionAmount,
            final String externalId) {
        final PostWorkingCapitalLoanTransactionsRequest cbrRequest = buildCreditBalanceRefundRequest(transactionDate, transactionAmount,
                null).externalId(resolveExternalIdSlot(externalId));
        final PostWorkingCapitalLoanTransactionsResponse response = executeCreditBalanceRefundById(getCreatedLoanId(), cbrRequest);
        validateRepaymentResponse(response, transactionAmount, transactionDate, getCreatedLoanId());
    }

    @Then("Initiating a credit balance refund on {string} with {double} transaction amount on Working Capital loan with classificationId {long} results an error with the following data:")
    public void initiateCreditBalanceRefundWithClassificationIdError(final String transactionDate, final double transactionAmount,
            final long classificationId, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsRequest cbrRequest = buildCreditBalanceRefundRequest(transactionDate, transactionAmount,
                null).classificationId(classificationId);
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "creditBalanceRefund", cbrRequest));
        if (table != null) {
            verifyErrorResponse(exception, table);
        }
    }

    @Then("Initiating a credit balance refund on {string} with {double} transaction amount and note of length {int} on Working Capital loan results an error with the following data:")
    public void initiateCreditBalanceRefundWithOverlongNoteError(final String transactionDate, final double transactionAmount,
            final int noteLength, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final String note = "a".repeat(noteLength);
        final PostWorkingCapitalLoanTransactionsRequest cbrRequest = buildCreditBalanceRefundRequest(transactionDate, transactionAmount,
                null).note(note);
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "creditBalanceRefund", cbrRequest));
        if (table != null) {
            verifyErrorResponse(exception, table);
        }
    }

    @Then("Initiating a credit balance refund on {string} with {double} transaction amount and externalId {string} on Working Capital loan results an error with the following data:")
    public void initiateCreditBalanceRefundWithExternalIdError(final String transactionDate, final double transactionAmount,
            final String externalId, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsRequest cbrRequest = buildCreditBalanceRefundRequest(transactionDate, transactionAmount,
                null).externalId(resolveExternalIdSlot(externalId));
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "creditBalanceRefund", cbrRequest));
        if (table != null) {
            verifyErrorResponse(exception, table);
        }
    }

    private GetWorkingCapitalLoanTransactionIdResponse latestCreditBalanceRefundTransaction() {
        final GetWorkingCapitalLoanTransactionsResponse loanTransactionsResponse = retrieveLoanTransactions(getCreatedLoanId());
        return loanTransactionsResponse.getContent().stream()
                .filter(t -> t.getType() != null && "loanTransactionType.creditBalanceRefund".equals(t.getType().getCode())
                        && !Boolean.TRUE.equals(t.getReversed()))
                .reduce((first, second) -> second).orElseThrow(() -> new IllegalStateException("No CBR transaction on loan"));
    }

    private Long resolveCbrClassificationId(final String classificationName) {
        final Object cached = testContext().get(cbrClassificationContextKey(WC_CBR_CLASSIFICATION_CODE_NAME, classificationName));
        if (cached instanceof Long id) {
            return id;
        }
        final Long codeId = codeHelper.retrieveCodeByName(WC_CBR_CLASSIFICATION_CODE_NAME).getId();
        return ok(() -> fineractClient.codeValues().retrieveAllCodeValues(codeId)).stream()
                .filter(v -> classificationName.equals(v.getName())).map(GetCodeValuesDataResponse::getId).findFirst()
                .orElseThrow(() -> new IllegalStateException("Classification value not seeded: " + classificationName));
    }

    private static String cbrClassificationContextKey(final String codeName, final String valueName) {
        return "codeValueId." + codeName + "." + valueName;
    }

    private String resolveExternalIdSlot(final String slotName) {
        final String key = "externalIdSlot." + slotName;
        final Object cached = testContext().get(key);
        if (cached instanceof String s) {
            return s;
        }
        final String resolved = slotName + "-" + java.util.UUID.randomUUID().toString().substring(0, 8);
        testContext().set(key, resolved);
        return resolved;
    }

    private <T> void assertTable(Class<T> tClass, DataTable dataTable, List<T> actualTransactions)
            throws InvocationTargetException, IllegalAccessException {
        List<List<String>> table = dataTable.asLists();
        List<String> header = table.getFirst();
        List<List<String>> expectedTransactions = table.subList(1, table.size());
        assertTable(tClass, header, expectedTransactions, actualTransactions);
    }

    private <T> void assertTable(Class<T> tClass, List<String> header, List<List<String>> expectedRows, List<T> actualRows)
            throws InvocationTargetException, IllegalAccessException {
        // expected and actual list of transactions are empty
        if (expectedRows.isEmpty() && (actualRows == null || actualRows.isEmpty())) {
            return;
        }
        Assertions.assertNotNull(actualRows);
        Assertions.assertEquals(expectedRows.size(), actualRows.size());
        List<Method> methods = header.stream()
                .map(fieldName -> Arrays.stream(tClass.getDeclaredMethods()).filter(m -> m.getName().equalsIgnoreCase("get" + fieldName))
                        .findAny().orElseThrow(() -> new RuntimeException(new NoSuchMethodException("No such Method: "))))
                .toList();
        for (int i = 0; i < expectedRows.size(); i++) {
            T actualValues = actualRows.get(i);
            List<String> expectedValues = expectedRows.get(i);
            for (int iM = 0; iM < methods.size(); iM++) {
                Object actual = methods.get(iM).invoke(actualValues);
                String expected = expectedValues.get(iM);
                String message = "Line " + (i + 1) + " has miss match on field: " + header.get(iM);
                if (actual instanceof BigDecimal) {
                    Assertions.assertEquals(Double.parseDouble(expected), ((BigDecimal) actual).doubleValue(), message);
                } else if (actual instanceof LoanTransactionEnumData) {
                    Assertions.assertEquals(expected, ((LoanTransactionEnumData) actual).getValue(), message);
                } else if (actual instanceof LocalDate) {
                    Assertions.assertEquals(expected, FORMATTER.format((LocalDate) actual), message);
                } else {
                    Assertions.assertEquals(expectedValues.get(iM), actual == null ? null : actual.toString(), message);
                }
            }
        }
    }

    @And("Working Capital Loan has a {string} transaction with date {string} which has classification code value {string}")
    public void workingCapitalLoanTransactionHasClassification(String transactionType, String transactionDate,
            String expectedClassification) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        TransactionType resolvedTransactionType = resolveTransactionType(transactionType);
        List<GetWorkingCapitalLoanTransactionIdResponse> transactionsMatch = findMatchingTransactions(loanId, resolvedTransactionType,
                transactionDate, false);
        GetWorkingCapitalLoanTransactionIdResponse transaction = transactionsMatch.stream().findFirst().orElseThrow(
                () -> new IllegalStateException(String.format("No %s transaction found on %s", transactionType, transactionDate)));

        // Get detailed transaction information including classification
        GetWorkingCapitalLoanTransactionIdResponse transactionDetails = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .retrieveWorkingCapitalLoanTransactionById(loanId, transaction.getId()));

        assertThat(transactionDetails.getClassification()).as(String.format("%s transaction should have classification", transactionType))
                .isNotNull();
        assertThat(transactionDetails.getClassification().getName()).as("Classification name should match expected value")
                .isEqualTo(expectedClassification);
    }

    @Then("Working Capital Loan Transactions tab has a {string} transaction with date {string} which has the following Journal entries:")
    public void verifyWorkingCapitalLoanTransactionJournalEntries(final String transactionType, final String transactionDate,
            final DataTable table) {
        verifyTransactionsJournalEntries(transactionType, transactionDate, false, null, table);
    }

    @Then("Working Capital Loan Transactions tab has {int} {string} transactions with date {string} which have the following Journal entries:")
    public void verifyMultipleWorkingCapitalLoanTransactionsJournalEntries(final int expectedCount, final String transactionType,
            final String transactionDate, final DataTable table) {
        verifyTransactionsJournalEntries(transactionType, transactionDate, false, expectedCount, table);
    }

    @Then("Working Capital Loan Transactions tab has a reversed {string} transaction with date {string} which has the following Journal entries:")
    public void verifyReversedWorkingCapitalLoanTransactionJournalEntries(final String transactionType, final String transactionDate,
            final DataTable table) {
        verifyTransactionsJournalEntries(transactionType, transactionDate, true, null, table);
    }

    @Then("Working Capital Loan Transactions tab has a {string} transaction with date {string} which has no Journal entries")
    public void verifyWorkingCapitalLoanTransactionHasNoJournalEntries(final String transactionType, final String transactionDate) {
        verifyTransactionHasNoJournalEntries(transactionType, transactionDate, false);
    }

    @Then("Working Capital Loan Transactions tab has a reversed {string} transaction with date {string} which has no Journal entries")
    public void verifyReversedWorkingCapitalLoanTransactionHasNoJournalEntries(final String transactionType, final String transactionDate) {
        verifyTransactionHasNoJournalEntries(transactionType, transactionDate, true);
    }

    @When("Customer undo {string}th working capital transaction made on {string}")
    public void undoNthTransaction(String nthItemStr, String transactionDate) throws IOException {
        final GetWorkingCapitalLoanTransactionsResponse getWorkingCapitalLoansLoanIdResponse = retrieveLoanTransactions(getCreatedLoanId());
        final List<GetWorkingCapitalLoanTransactionIdResponse> actualTransactions = getWorkingCapitalLoansLoanIdResponse.getContent();

        int nthItem = Integer.parseInt(nthItemStr) - 1;

        GetWorkingCapitalLoanTransactionIdResponse transactionIdResponse = actualTransactions.stream()
                .filter(t -> transactionDate.equals(FORMATTER.format(t.getTransactionDate()))).toList().get(nthItem);

        String reversalExternalId = Utils.randomStringGenerator("wcl-reversal-ext-id", 8);
        ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest()
                .reversalExternalId(reversalExternalId);

        ExecuteWorkingCapitalLoanTransactionCommandResponse undo = ok(
                () -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(
                        getCreatedLoanId(), transactionIdResponse.getId(), "undo", request));
        Assertions.assertNotNull(undo);
    }

    @When("Customer adjust {string}th {string} transaction made on {string} on Working Capital loan with amount {string}")
    public void adjustNthWorkingCapitalLoanTransaction(final String nthItemStr, final String transactionType, final String transactionDate,
            final String amount) {
        adjustNthWorkingCapitalLoanTransactionByType(nthItemStr, transactionType, transactionDate, transactionDate, amount, null);
    }

    @When("Customer adjust {string}th {string} transaction made on {string} on Working Capital loan with amount {string} and date {string}")
    public void adjustNthWorkingCapitalLoanTransactionWithDate(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount, final String adjustTransactionDate) {
        adjustNthWorkingCapitalLoanTransactionByType(nthItemStr, transactionType, transactionDate, adjustTransactionDate, amount, null);
    }

    @When("Customer adjust {string}th {string} transaction made on {string} on Working Capital loan with amount {string} and payment details:")
    public void adjustNthWorkingCapitalLoanTransactionWithPaymentDetails(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount, final DataTable table) {
        adjustNthWorkingCapitalLoanTransactionByType(nthItemStr, transactionType, transactionDate, transactionDate, amount,
                buildPaymentDetailsFromTable(table));
    }

    @When("Customer adjust {string}th {string} transaction made on {string} on Working Capital loan with amount {string} and date {string} and payment details:")
    public void adjustNthWorkingCapitalLoanTransactionWithPaymentDetails(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount, final String adjustTransactionDate, final DataTable table) {
        adjustNthWorkingCapitalLoanTransactionByType(nthItemStr, transactionType, transactionDate, adjustTransactionDate, amount,
                buildPaymentDetailsFromTable(table));
    }

    @When("Customer adjust already undone {string}th {string} transaction made on {string} on Working Capital loan with amount {string} and date {string} is failed")
    public void adjustAlreadyUndoneNthWorkingCapitalLoanTransactionFailed(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount, final String adjustTransactionDate) {
        CallFailedRuntimeException exception = adjustAlreadyUndoneNthWorkingCapitalLoanTransactionByTypeFailure(nthItemStr, transactionType,
                transactionDate, adjustTransactionDate, amount);
        assertHttpStatus(exception, 403);
        assertValidationError(exception, "error.msg.wc.loan.transaction.already.undone");
    }

    @When("Customer adjust {string}th {string} transaction made on {string} on Working Capital loan with amount {string} and date {string} is failed:")
    public void adjustNthWorkingCapitalLoanTransactionFailed(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount, final String adjustTransactionDate, final DataTable table) {
        adjustNthWorkingCapitalLoanTransactionByTypeFailure(nthItemStr, transactionType, transactionDate, adjustTransactionDate, amount,
                table);
    }

    @When("Customer adjust {string}th {string} transaction type made on {string} on Working Capital loan with amount {string} and date {string} is failed")
    public void adjustNthWorkingCapitalLoanTransactionTypeFailed(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount, final String adjustTransactionDate) {
        CallFailedRuntimeException exception = adjustNthWorkingCapitalLoanTransactionByTypeFailure(nthItemStr, transactionType,
                transactionDate, adjustTransactionDate, amount);
        assertHttpStatus(exception, 400);
        String transactionTypeExpected = transactionType;
        if (transactionType.equals(TransactionType.WRITE_OFF.name())) {
            transactionTypeExpected = "WRITEOFF";
        }
        assertValidationError(exception, String.format("Adjust is not supported for transaction type %s", transactionTypeExpected));
    }

    private GetWorkingCapitalLoanTransactionIdResponse getTargetTransactionByType(final String nthItemStr, final Long loanId,
            final String transactionDate, final TransactionType resolvedType, final Boolean isReversed) {
        final GetWorkingCapitalLoanTransactionsResponse response = retrieveLoanTransactions(loanId);
        final String expectedCode = "loanTransactionType." + resolvedType.getValue();
        final int nthItem = Integer.parseInt(nthItemStr) - 1;

        assert response.getContent() != null;
        return response.getContent().stream().filter(t -> {
            if (t.getType() == null || !expectedCode.equals(t.getType().getCode())) {
                return false;
            }
            assert t.getTransactionDate() != null;
            return transactionDate.equals(FORMATTER.format(t.getTransactionDate())) && isReversed.equals(t.getReversed());
        }).toList().get(nthItem);
    }

    private GetWorkingCapitalLoanTransactionIdResponse getTargetTransactionByType(final String nthItemStr, final Long loanId,
            final String transactionDate, final TransactionType resolvedType) {
        return getTargetTransactionByType(nthItemStr, loanId, transactionDate, resolvedType, Boolean.FALSE);
    }

    private GetWorkingCapitalLoanTransactionIdResponse getTargetTransactionByTypeReversed(final String nthItemStr, final Long loanId,
            final String transactionDate, final TransactionType resolvedType) {
        return getTargetTransactionByType(nthItemStr, loanId, transactionDate, resolvedType, Boolean.TRUE);
    }

    private ExecuteWorkingCapitalLoanTransactionCommandRequest buildAdjustWorkingCapitalTransactionRequest(
            final String adjustTransactionDate, final BigDecimal amountValue,
            final PostWorkingCapitalLoanTransactionsPaymentDetailRequest paymentDetails) {
        final String reversalExternalId = Utils.randomStringGenerator("wcl-adjust-reversal-ext-id", 8);
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest()
                .locale(WorkingCapitalLoanRequestFactory.DEFAULT_LOCALE).dateFormat(DATE_FORMAT).transactionDate(adjustTransactionDate)
                .transactionAmount(amountValue).note("working capital transaction adjustment").reversalExternalId(reversalExternalId);
        if (paymentDetails != null) {
            request.paymentDetails(paymentDetails);
        }
        return request;
    }

    private ExecuteWorkingCapitalLoanTransactionCommandRequest buildAdjustWorkingCapitalTransactionRequest(
            final String adjustTransactionDate, final BigDecimal amountValue) {
        return buildAdjustWorkingCapitalTransactionRequest(adjustTransactionDate, amountValue, null);
    }

    private void adjustNthWorkingCapitalLoanTransactionByType(final String nthItemStr, final String transactionType,
            final String transactionDate, String adjustTransactionDate, final String amount,
            final PostWorkingCapitalLoanTransactionsPaymentDetailRequest paymentDetails) {
        final Long loanId = getCreatedLoanId();
        final TransactionType resolvedType = resolveTransactionType(transactionType);
        final GetWorkingCapitalLoanTransactionIdResponse target = getTargetTransactionByType(nthItemStr, loanId, transactionDate,
                resolvedType);

        final BigDecimal amountValue = new BigDecimal(amount);
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = buildAdjustWorkingCapitalTransactionRequest(
                adjustTransactionDate, amountValue, paymentDetails);

        final ExecuteWorkingCapitalLoanTransactionCommandResponse adjustResponse = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, target.getId(), "adjust", request));
        Assertions.assertNotNull(adjustResponse);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_ADJUST_TRANSACTION_RESPONSE, adjustResponse);
        if (amountValue.compareTo(BigDecimal.ZERO) > 0) {
            rememberLastWorkingCapitalTransaction(resolvedType.getValue(), transactionDate, amountValue);
        }
    }

    private CallFailedRuntimeException adjustAlreadyUndoneNthWorkingCapitalLoanTransactionByTypeFailure(final String nthItemStr,
            final String transactionType, final String transactionDate, String adjustTransactionDate, final String amount) {
        final Long loanId = getCreatedLoanId();
        final TransactionType resolvedType = resolveTransactionType(transactionType);
        final GetWorkingCapitalLoanTransactionIdResponse target = getTargetTransactionByTypeReversed(nthItemStr, loanId, transactionDate,
                resolvedType);

        final BigDecimal amountValue = new BigDecimal(amount);
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = buildAdjustWorkingCapitalTransactionRequest(
                adjustTransactionDate, amountValue);

        CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, target.getId(), "adjust", request));
        return exception;
    }

    private CallFailedRuntimeException adjustNthWorkingCapitalLoanTransactionByTypeFailure(final String nthItemStr,
            final String transactionType, final String transactionDate, String adjustTransactionDate, final String amount) {
        final Long loanId = getCreatedLoanId();
        final TransactionType resolvedType = resolveTransactionType(transactionType);
        final GetWorkingCapitalLoanTransactionIdResponse target = getTargetTransactionByType(nthItemStr, loanId, transactionDate,
                resolvedType);

        final BigDecimal amountValue = new BigDecimal(amount);
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = buildAdjustWorkingCapitalTransactionRequest(
                adjustTransactionDate, amountValue);

        CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, target.getId(), "adjust", request));
        return exception;
    }

    private void adjustNthWorkingCapitalLoanTransactionByTypeFailure(final String nthItemStr, final String transactionType,
            final String transactionDate, final String adjustTransactionDate, final String amount, final DataTable table) {
        CallFailedRuntimeException exception = adjustNthWorkingCapitalLoanTransactionByTypeFailure(nthItemStr, transactionType,
                transactionDate, adjustTransactionDate, amount);

        if (table != null) {
            verifyErrorResponse(exception, table);
        }
    }

    @When("Customer adjust by delta {string}th working capital transaction made on {string} by {string}")
    public void adjustByDeltaNthTransaction(String nthItemStr, String transactionDate, String delta) throws IOException {
        final GetWorkingCapitalLoanTransactionsResponse getWorkingCapitalLoansLoanIdResponse = retrieveLoanTransactions(getCreatedLoanId());
        final List<GetWorkingCapitalLoanTransactionIdResponse> actualTransactions = getWorkingCapitalLoansLoanIdResponse.getContent();
        int nthItem = Integer.parseInt(nthItemStr) - 1;
        GetWorkingCapitalLoanTransactionIdResponse transactionIdResponse = actualTransactions.stream()
                .filter(t -> transactionDate.equals(FORMATTER.format(t.getTransactionDate()))).toList().get(nthItem);
        String reversalExternalId = Utils.randomStringGenerator("wcl-reversal-ext-id", 8);
        ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest()
                .transactionAmount(BigDecimal.valueOf(Double.parseDouble(delta))).reversalExternalId(reversalExternalId);
        ExecuteWorkingCapitalLoanTransactionCommandResponse undo = ok(
                () -> fineractClient.workingCapitalLoanTransactions().executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(
                        getCreatedLoanId(), transactionIdResponse.getId(), "adjust-by-delta", request));
        Assertions.assertNotNull(undo);
    }

    @When("Customer adjust by delta {string}th {string} transaction made on {string} on Working Capital loan with amount {string}")
    public void adjustByDeltaNthWorkingCapitalLoanTransaction(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount) {
        adjustByDeltaNthWorkingCapitalLoanTransactionByType(nthItemStr, transactionType, transactionDate, transactionDate, amount, null);
    }

    @When("Customer adjust by delta {string}th {string} transaction made on {string} on Working Capital loan with amount {string} and date {string}")
    public void adjustByDeltaNthWorkingCapitalLoanTransactionWithDate(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount, final String adjustTransactionDate) {
        adjustByDeltaNthWorkingCapitalLoanTransactionByType(nthItemStr, transactionType, transactionDate, adjustTransactionDate, amount,
                null);
    }

    @When("Customer adjust by delta {string}th {string} transaction made on {string} on Working Capital loan with amount {string} and payment details:")
    public void adjustByDeltaNthWorkingCapitalLoanTransactionWithPaymentDetails(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount, final DataTable table) {
        adjustByDeltaNthWorkingCapitalLoanTransactionByType(nthItemStr, transactionType, transactionDate, transactionDate, amount,
                buildPaymentDetailsFromTable(table));
    }

    @When("Customer adjust by delta {string}th {string} transaction made on {string} on Working Capital loan with amount {string} and date {string} and payment details:")
    public void adjustByDeltaNthWorkingCapitalLoanTransactionWithPaymentDetails(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount, final String adjustTransactionDate, final DataTable table) {
        adjustByDeltaNthWorkingCapitalLoanTransactionByType(nthItemStr, transactionType, transactionDate, adjustTransactionDate, amount,
                buildPaymentDetailsFromTable(table));
    }

    @When("Customer adjust by delta {string}th {string} transaction made on {string} on Working Capital loan with amount {string} and external-id {string} and date {string}")
    public void adjustByDeltaNthWorkingCapitalLoanTransactionWithExternalIdAndDate(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount, final String transactionExternalId, final String adjustTransactionDate) {
        final String resolvedTransactionExternalId = resolveExternalIdSlot(transactionExternalId);
        adjustByDeltaNthWorkingCapitalLoanTransactionByTypeWithExternalIds(nthItemStr, transactionType, transactionDate,
                adjustTransactionDate, amount, null, resolvedTransactionExternalId, null);
    }

    @When("Customer adjust by delta {string}th {string} transaction made on {string} on Working Capital loan with amount {string} and reversal-external-id {string}")
    public void adjustByDeltaNthWorkingCapitalLoanTransactionWithReversalExternalId(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount, final String reversalExternalId) {
        final String resolvedReversalExternalId = resolveExternalIdSlot(reversalExternalId);
        adjustByDeltaNthWorkingCapitalLoanTransactionByTypeWithExternalIds(nthItemStr, transactionType, transactionDate, transactionDate,
                amount, null, null, resolvedReversalExternalId);
    }

    @When("Created user adjusts by delta {string}th {string} transaction made on {string} on Working Capital loan with amount {string}")
    public void adjustByDeltaNthWorkingCapitalLoanTransactionWithCreatedUser(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount) {
        final Long loanId = getCreatedLoanId();
        final TransactionType resolvedType = resolveTransactionType(transactionType);
        final GetWorkingCapitalLoanTransactionIdResponse target = getTargetTransactionByType(nthItemStr, loanId, transactionDate,
                resolvedType);

        final BigDecimal amountValue = new BigDecimal(amount);
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = buildAdjustByDeltaWorkingCapitalTransactionRequest(
                transactionDate, amountValue);

        final ExecuteWorkingCapitalLoanTransactionCommandResponse adjustResponse = ok(() -> userClient().workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, target.getId(), "adjust-by-delta", request));
        Assertions.assertNotNull(adjustResponse);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_ADJUST_BY_DELTA_TRANSACTION_RESPONSE, adjustResponse);
    }

    @Then("Created user without ADJUSTBYDELTA_WORKINGCAPITALLOANTRANSACTION permission fails to adjust by delta {string}th {string} transaction made on {string} on Working Capital loan with amount {string}")
    public void adjustByDeltaNthWorkingCapitalLoanTransactionWithoutPermissionResultsAnError(final String nthItemStr,
            final String transactionType, final String transactionDate, final String amount) {
        final Long loanId = getCreatedLoanId();
        final TransactionType resolvedType = resolveTransactionType(transactionType);
        final GetWorkingCapitalLoanTransactionIdResponse target = getTargetTransactionByType(nthItemStr, loanId, transactionDate,
                resolvedType);

        final BigDecimal amountValue = new BigDecimal(amount);
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = buildAdjustByDeltaWorkingCapitalTransactionRequest(
                transactionDate, amountValue);

        final CallFailedRuntimeException exception = fail(() -> userClient().workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, target.getId(), "adjust-by-delta", request));
        assertHttpStatus(exception, 403);
        assertThat(exception.getDeveloperMessage()).contains("User has no authority to: ADJUSTBYDELTA_WORKINGCAPITALLOANTRANSACTION");
    }

    @When("Customer adjust by delta already undone {string}th {string} transaction made on {string} on Working Capital loan with amount {string} and date {string} is failed")
    public void adjustByDeltaAlreadyUndoneNthWorkingCapitalLoanTransactionFailed(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount, final String adjustTransactionDate) {
        CallFailedRuntimeException exception = adjustByDeltaAlreadyUndoneNthWorkingCapitalLoanTransactionByTypeFailure(nthItemStr,
                transactionType, transactionDate, adjustTransactionDate, amount);
        assertHttpStatus(exception, 403);
        assertValidationError(exception, "error.msg.wc.loan.transaction.already.undone");
    }

    @When("Customer adjust by delta {string}th {string} transaction made on {string} on Working Capital loan with amount {string} and date {string} is failed:")
    public void adjustByDeltaNthWorkingCapitalLoanTransactionFailed(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount, final String adjustTransactionDate, final DataTable table) {
        adjustByDeltaNthWorkingCapitalLoanTransactionByTypeFailure(nthItemStr, transactionType, transactionDate, adjustTransactionDate,
                amount, table);
    }

    @When("Customer adjust by delta {string}th {string} transaction type made on {string} on Working Capital loan with amount {string} and date {string} is failed")
    public void adjustByDeltaNthWorkingCapitalLoanTransactionTypeFailed(final String nthItemStr, final String transactionType,
            final String transactionDate, final String amount, final String adjustTransactionDate) {
        CallFailedRuntimeException exception = adjustByDeltaNthWorkingCapitalLoanTransactionByTypeFailure(nthItemStr, transactionType,
                transactionDate, adjustTransactionDate, amount);
        assertHttpStatus(exception, 400);
        String transactionTypeExpected = transactionType;
        if (transactionType.equals(TransactionType.WRITE_OFF.name())) {
            transactionTypeExpected = "WRITEOFF";
        }
        assertValidationError(exception, String.format("Adjust is not supported for transaction type %s", transactionTypeExpected));
    }

    private ExecuteWorkingCapitalLoanTransactionCommandRequest buildAdjustByDeltaWorkingCapitalTransactionRequest(
            final String adjustTransactionDate, final BigDecimal amountValue,
            final PostWorkingCapitalLoanTransactionsPaymentDetailRequest paymentDetails) {
        final String reversalExternalId = Utils.randomStringGenerator("wcl-adjust-reversal-ext-id", 8);
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest() //
                .locale(WorkingCapitalLoanRequestFactory.DEFAULT_LOCALE) //
                .dateFormat(DATE_FORMAT).transactionDate(adjustTransactionDate) //
                .transactionAmount(amountValue) //
                .note("working capital transaction adjustment") //
                .reversalExternalId(reversalExternalId);
        if (paymentDetails != null) {
            request.paymentDetails(paymentDetails);
        }
        return request;
    }

    private ExecuteWorkingCapitalLoanTransactionCommandRequest buildAdjustByDeltaWorkingCapitalTransactionRequest(
            final String adjustTransactionDate, final BigDecimal amountValue) {
        return buildAdjustByDeltaWorkingCapitalTransactionRequest(adjustTransactionDate, amountValue, null);
    }

    private ExecuteWorkingCapitalLoanTransactionCommandRequest buildAdjustByDeltaWorkingCapitalTransactionRequestWithExternalIds(
            final String adjustTransactionDate, final BigDecimal amountValue,
            final PostWorkingCapitalLoanTransactionsPaymentDetailRequest paymentDetails, final String transactionExternalId,
            final String reversalExternalId) {
        final String adjustReversalExternalId = reversalExternalId != null ? reversalExternalId
                : Utils.randomStringGenerator("wcl-adjust-reversal-ext-id", 8);
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest() //
                .locale(WorkingCapitalLoanRequestFactory.DEFAULT_LOCALE) //
                .dateFormat(DATE_FORMAT).transactionDate(adjustTransactionDate) //
                .transactionAmount(amountValue) //
                .note("working capital transaction adjustment") //
                .reversalExternalId(adjustReversalExternalId);
        if (paymentDetails != null) {
            request.paymentDetails(paymentDetails);
        }
        if (transactionExternalId != null) {
            request.externalId(transactionExternalId);
        }
        return request;
    }

    private void adjustByDeltaNthWorkingCapitalLoanTransactionByType(final String nthItemStr, final String transactionType,
            final String transactionDate, String adjustTransactionDate, final String amount,
            final PostWorkingCapitalLoanTransactionsPaymentDetailRequest paymentDetails) {
        final Long loanId = getCreatedLoanId();
        final TransactionType resolvedType = resolveTransactionType(transactionType);
        final GetWorkingCapitalLoanTransactionIdResponse target = getTargetTransactionByType(nthItemStr, loanId, transactionDate,
                resolvedType);

        final BigDecimal amountValue = new BigDecimal(amount);
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = buildAdjustByDeltaWorkingCapitalTransactionRequest(
                adjustTransactionDate, amountValue, paymentDetails);

        final ExecuteWorkingCapitalLoanTransactionCommandResponse adjustResponse = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, target.getId(), "adjust-by-delta", request));
        Assertions.assertNotNull(adjustResponse);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_ADJUST_BY_DELTA_TRANSACTION_RESPONSE, adjustResponse);
        if (!adjustResponse.getResourceId().equals(target.getId())) {
            final GetWorkingCapitalLoanTransactionIdResponse adjustedTransaction = ok(() -> fineractClient.workingCapitalLoanTransactions()
                    .retrieveWorkingCapitalLoanTransactionById(loanId, adjustResponse.getResourceId()));
            rememberLastWorkingCapitalTransaction(resolvedType.getValue(), transactionDate, adjustedTransaction.getTransactionAmount());
        }
    }

    private void adjustByDeltaNthWorkingCapitalLoanTransactionByTypeWithExternalIds(final String nthItemStr, final String transactionType,
            final String transactionDate, String adjustTransactionDate, final String amount,
            final PostWorkingCapitalLoanTransactionsPaymentDetailRequest paymentDetails, final String transactionExternalId,
            final String reversalExternalId) {
        final Long loanId = getCreatedLoanId();
        final TransactionType resolvedType = resolveTransactionType(transactionType);
        final GetWorkingCapitalLoanTransactionIdResponse target = getTargetTransactionByType(nthItemStr, loanId, transactionDate,
                resolvedType);

        final BigDecimal amountValue = new BigDecimal(amount);
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = buildAdjustByDeltaWorkingCapitalTransactionRequestWithExternalIds(
                adjustTransactionDate, amountValue, paymentDetails, transactionExternalId, reversalExternalId);

        final ExecuteWorkingCapitalLoanTransactionCommandResponse adjustResponse = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, target.getId(), "adjust-by-delta", request));
        Assertions.assertNotNull(adjustResponse);
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_ADJUST_BY_DELTA_TRANSACTION_RESPONSE, adjustResponse);
        if (!adjustResponse.getResourceId().equals(target.getId())) {
            final GetWorkingCapitalLoanTransactionIdResponse adjustedTransaction = ok(() -> fineractClient.workingCapitalLoanTransactions()
                    .retrieveWorkingCapitalLoanTransactionById(loanId, adjustResponse.getResourceId()));
            rememberLastWorkingCapitalTransaction(resolvedType.getValue(), transactionDate, adjustedTransaction.getTransactionAmount());
        }
    }

    private CallFailedRuntimeException adjustByDeltaAlreadyUndoneNthWorkingCapitalLoanTransactionByTypeFailure(final String nthItemStr,
            final String transactionType, final String transactionDate, String adjustTransactionDate, final String amount) {
        final Long loanId = getCreatedLoanId();
        final TransactionType resolvedType = resolveTransactionType(transactionType);
        final GetWorkingCapitalLoanTransactionIdResponse target = getTargetTransactionByTypeReversed(nthItemStr, loanId, transactionDate,
                resolvedType);

        final BigDecimal amountValue = new BigDecimal(amount);
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = buildAdjustByDeltaWorkingCapitalTransactionRequest(
                adjustTransactionDate, amountValue);

        CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, target.getId(), "adjust-by-delta", request));
        return exception;
    }

    private CallFailedRuntimeException adjustByDeltaNthWorkingCapitalLoanTransactionByTypeFailure(final String nthItemStr,
            final String transactionType, final String transactionDate, String adjustTransactionDate, final String amount) {
        final Long loanId = getCreatedLoanId();
        final TransactionType resolvedType = resolveTransactionType(transactionType);
        final GetWorkingCapitalLoanTransactionIdResponse target = getTargetTransactionByType(nthItemStr, loanId, transactionDate,
                resolvedType);

        final BigDecimal amountValue = new BigDecimal(amount);
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = buildAdjustByDeltaWorkingCapitalTransactionRequest(
                adjustTransactionDate, amountValue);

        CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, target.getId(), "adjust-by-delta", request));
        return exception;
    }

    private void adjustByDeltaNthWorkingCapitalLoanTransactionByTypeFailure(final String nthItemStr, final String transactionType,
            final String transactionDate, final String adjustTransactionDate, final String amount, final DataTable table) {
        CallFailedRuntimeException exception = adjustByDeltaNthWorkingCapitalLoanTransactionByTypeFailure(nthItemStr, transactionType,
                transactionDate, adjustTransactionDate, amount);

        if (table != null) {
            verifyErrorResponse(exception, table);
        }
    }

    @Then("a Working Capital Loan Adjust Transaction business event is raised for the adjusted {string} with new amount {string}")
    public void aWorkingCapitalLoanAdjustTransactionBusinessEventIsRaisedForPartialAdjust(final String transactionType,
            final String newAmount) {
        final ExecuteWorkingCapitalLoanTransactionCommandResponse adjustResponse = testContext()
                .get(TestContextKey.WORKING_CAPITAL_LOAN_ADJUST_TRANSACTION_RESPONSE);
        eventCheckHelper.workingCapitalLoanAdjustTransactionPartialEventCheck(getCreatedLoanId(), transactionType,
                new BigDecimal(newAmount), adjustResponse.getResourceId());
    }

    @Then("a Working Capital Loan Adjust Transaction business event is raised for the adjusted-by-delta {string} with new amount {string}")
    public void aWorkingCapitalLoanAdjustByDeltaTransactionBusinessEventIsRaisedForPartialAdjust(final String transactionType,
            final String newAmount) {
        final ExecuteWorkingCapitalLoanTransactionCommandResponse adjustResponse = testContext()
                .get(TestContextKey.WORKING_CAPITAL_LOAN_ADJUST_BY_DELTA_TRANSACTION_RESPONSE);
        eventCheckHelper.workingCapitalLoanAdjustTransactionPartialEventCheck(getCreatedLoanId(), transactionType,
                new BigDecimal(newAmount), adjustResponse.getResourceId());
    }

    @Then("no Working Capital Loan Adjust Transaction business event is raised for the {string}th {string} transaction made on {string}")
    public void noWorkingCapitalLoanAdjustTransactionBusinessEventIsRaised(final String nthItemStr, final String transactionType,
            final String transactionDate) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionIdResponse target = getTargetTransactionByType(nthItemStr, loanId, transactionDate,
                resolveTransactionType(transactionType));
        eventCheckHelper.workingCapitalLoanAdjustTransactionEventNotRaisedCheck(target.getId());
    }

    @Then("exactly one Working Capital Loan Adjust Transaction business event is raised for the {string}th {string} transaction made on {string}")
    public void exactlyOneWorkingCapitalLoanAdjustTransactionBusinessEventIsRaised(final String nthItemStr, final String transactionType,
            final String transactionDate) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionIdResponse target = getTargetTransactionByType(nthItemStr, loanId, transactionDate,
                resolveTransactionType(transactionType));
        eventCheckHelper.workingCapitalLoanAdjustTransactionEventRaisedOnceCheck(target.getId());
    }

    @Then("no Working Capital Loan Status Changed business event is raised on {string}")
    public void noWorkingCapitalLoanStatusChangedBusinessEventIsRaisedOn(final String businessDate) {
        eventCheckHelper.workingCapitalLoanStatusChangedEventNotRaisedOnCheck(getCreatedLoanId(), LocalDate.parse(businessDate, FORMATTER));
    }

    @Then("Admin remembers the Working Capital loan outcome as {string}")
    public void rememberWorkingCapitalLoanOutcome(final String outcomeName) {
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_OUTCOME_PREFIX + outcomeName,
                captureWorkingCapitalLoanOutcome(getCreatedLoanId()));
    }

    @Then("the Working Capital loan outcome matches the remembered {string} outcome")
    public void workingCapitalLoanOutcomeMatchesRememberedOutcome(final String outcomeName) {
        final WorkingCapitalLoanOutcome remembered = testContext().get(TestContextKey.WORKING_CAPITAL_LOAN_OUTCOME_PREFIX + outcomeName);
        assertNotNull(remembered, "No Working Capital loan outcome remembered as " + outcomeName);
        assertThat(captureWorkingCapitalLoanOutcome(getCreatedLoanId())).as("Working Capital loan outcome compared with " + outcomeName)
                .usingRecursiveComparison().isEqualTo(remembered);
    }

    @Then("the Working Capital loan balance and schedules match the remembered {string} outcome")
    public void workingCapitalLoanBalanceAndSchedulesMatchRememberedOutcome(final String outcomeName) {
        final WorkingCapitalLoanOutcome remembered = testContext().get(TestContextKey.WORKING_CAPITAL_LOAN_OUTCOME_PREFIX + outcomeName);
        assertNotNull(remembered, "No Working Capital loan outcome remembered as " + outcomeName);
        // The transaction history is left out on purpose: the two loans reached the same position by different routes.
        assertThat(captureWorkingCapitalLoanOutcome(getCreatedLoanId()))
                .as("Working Capital loan balance and schedules compared with " + outcomeName).usingRecursiveComparison()
                .comparingOnlyFields("status", "balance", "overpaidOnDate", "amortizationSchedule", "delinquencyRangeSchedule",
                        "breachSchedule")
                .isEqualTo(remembered);
    }

    /**
     * What a loan's history amounts to, without the identifiers that differ between two loans built the same way:
     * status, balance, overpaid-on date, the projected amortization schedule, the delinquency range and breach
     * schedules, every transaction's dates, amount, reversal and allocation, and the journal entries posted for each
     * transaction.
     */
    private record WorkingCapitalLoanOutcome(String status, GetBalance balance, LocalDate overpaidOnDate,
            ProjectedAmortizationScheduleData amortizationSchedule, List<String> delinquencyRangeSchedule, List<String> breachSchedule,
            List<String> transactions, List<List<String>> journalEntries) {
    }

    private WorkingCapitalLoanOutcome captureWorkingCapitalLoanOutcome(final Long loanId) {
        final GetWorkingCapitalLoansLoanIdResponse loanDetails = retrieveLoanDetails(loanId);
        final GetBalance balance = loanDetails.getBalance();
        if (balance != null) {
            balance.setId(null);
        }
        final ProjectedAmortizationScheduleData amortizationSchedule = retrieveIfExists(
                () -> fineractClient.workingCapitalLoans().retrieveAmortizationSchedule(loanId));
        final List<String> delinquencyRangeSchedule = Optional
                .ofNullable(retrieveIfExists(
                        () -> fineractClient.workingCapitalLoanDelinquencyRangeSchedule().retrieveDelinquencyRangeSchedule(loanId)))
                .orElse(List.of()).stream()
                .map(period -> String.join("|", String.valueOf(period.getPeriodNumber()), String.valueOf(period.getFromDate()),
                        String.valueOf(period.getToDate()), plain(period.getExpectedAmount()), plain(period.getPaidAmount()),
                        plain(period.getOutstandingAmount()), String.valueOf(period.getMinPaymentCriteriaMet()),
                        plain(period.getDelinquentAmount()), String.valueOf(period.getDelinquentDays())))
                .toList();
        final List<String> breachSchedule = Optional
                .ofNullable(retrieveIfExists(() -> fineractClient.workingCapitalLoanBreachSchedule().retrieveBreachSchedule(loanId)))
                .orElse(List.of()).stream()
                .map(period -> String.join("|", String.valueOf(period.getPeriodNumber()), String.valueOf(period.getFromDate()),
                        String.valueOf(period.getToDate()), String.valueOf(period.getNumberOfDays()), plain(period.getMinPaymentAmount()),
                        plain(period.getPaidAmount()), plain(period.getOutstandingAmount()), String.valueOf(period.getBreach()),
                        String.valueOf(period.getNearBreach()), String.valueOf(period.getReset())))
                .toList();
        final List<GetWorkingCapitalLoanTransactionIdResponse> loanTransactions = retrieveLoanTransactions(loanId).getContent();
        final List<String> transactions = loanTransactions.stream()
                .map(txn -> String.join("|", txn.getType() == null ? null : txn.getType().getCode(),
                        String.valueOf(txn.getTransactionDate()), plain(txn.getTransactionAmount()), String.valueOf(txn.getReversed()),
                        String.valueOf(txn.getReversedOnDate()), plain(txn.getPrincipalPortion()), plain(txn.getFeeChargesPortion()),
                        plain(txn.getPenaltyChargesPortion()), plain(txn.getOverpaymentPortion())))
                .toList();
        // Running balances depend on everything else posted to the ledger, so only what this loan posted is compared.
        final List<List<String>> journalEntries = loanTransactions.stream()
                .map(txn -> retrieveJournalEntriesForTransaction(txn).stream()
                        .map(entry -> String.join("|", entry.getGlAccountCode(),
                                entry.getEntryType() == null ? null : entry.getEntryType().getValue(), String.valueOf(entry.getAmount()),
                                String.valueOf(entry.getTransactionDate()), String.valueOf(entry.getReversed())))
                        .sorted().toList())
                .toList();
        return new WorkingCapitalLoanOutcome(loanDetails.getStatus() == null ? null : loanDetails.getStatus().getCode(), balance,
                loanDetails.getOverpaidOnDate(), amortizationSchedule, delinquencyRangeSchedule, breachSchedule, transactions,
                journalEntries);
    }

    private static <T> T retrieveIfExists(final Supplier<T> call) {
        try {
            return ok(call);
        } catch (final CallFailedRuntimeException e) {
            // A loan outside a schedule's scope (written off, for instance) has none; that absence is part of the
            // outcome.
            if (e.getStatus() == 404) {
                return null;
            }
            throw e;
        }
    }

    private static String plain(final BigDecimal amount) {
        return amount == null ? null : amount.stripTrailingZeros().toPlainString();
    }

    private void verifyTransactionsJournalEntries(final String transactionType, final String transactionDate, final boolean reversed,
            final Integer expectedCount, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final TransactionType resolvedTransactionType = resolveTransactionType(transactionType);
        final List<GetWorkingCapitalLoanTransactionIdResponse> transactionsMatch = findMatchingTransactions(loanId, resolvedTransactionType,
                transactionDate, reversed);
        if (expectedCount != null) {
            assertThat(transactionsMatch.size()).as("The number of transactions does not match the expected count! Expected: "
                    + expectedCount + ", Actual: " + transactionsMatch.size()).isEqualTo(expectedCount);
        }
        verifyJournalEntries(transactionsMatch, table);
    }

    private void verifyTransactionHasNoJournalEntries(final String transactionType, final String transactionDate, final boolean reversed) {
        final List<GetWorkingCapitalLoanTransactionIdResponse> transactionsMatch = findMatchingTransactions(getCreatedLoanId(),
                resolveTransactionType(transactionType), transactionDate, reversed);
        assertThat(transactionsMatch).as("No %s transaction found on %s", transactionType, transactionDate).isNotEmpty();
        assertThat(getWorkingCapitalJournalLinesActualList(transactionsMatch))
                .as("Journal entries of the %s transaction on %s", transactionType, transactionDate)
                .allSatisfy(journalLines -> assertThat(journalLines).isEmpty());
    }

    private TransactionType resolveTransactionType(String transactionType) {
        return TransactionType.valueOf(transactionType.toUpperCase(Locale.ROOT).replace(' ', '_'));
    }

    private List<GetWorkingCapitalLoanTransactionIdResponse> findMatchingTransactions(Long loanId, TransactionType transactionType,
            String transactionDate, boolean reversed) {
        GetWorkingCapitalLoanTransactionsResponse loanTransactionsResponse = retrieveLoanTransactions(loanId);

        String expectedCode = "loanTransactionType." + transactionType.getValue();
        return loanTransactionsResponse.getContent().stream()
                .filter(t -> t.getType() != null && transactionDate.equals(DATE_FORMATTER.format(t.getTransactionDate()))
                        && expectedCode.equals(t.getType().getCode())
                        && (reversed ? Boolean.TRUE.equals(t.getReversed()) : !Boolean.TRUE.equals(t.getReversed())))
                .collect(Collectors.toList());
    }

    private void verifyJournalEntries(List<GetWorkingCapitalLoanTransactionIdResponse> transactions, DataTable table) {
        List<List<JournalEntryTransactionItem>> journalLinesActualList = getWorkingCapitalJournalLinesActualList(transactions);
        log.debug("journalLinesActualList: {}", journalLinesActualList);
        journalEntriesStepDef.checkJournalEntriesData(journalLinesActualList, table);
    }

    private List<List<JournalEntryTransactionItem>> getWorkingCapitalJournalLinesActualList(
            List<GetWorkingCapitalLoanTransactionIdResponse> transactions) {
        log.debug("Processing {} working capital loan transactions for journal entries", transactions.size());
        return transactions.stream().map(this::retrieveJournalEntriesForTransaction).collect(Collectors.toList());
    }

    private List<JournalEntryTransactionItem> retrieveJournalEntriesForTransaction(GetWorkingCapitalLoanTransactionIdResponse transaction) {
        String transactionId = "WC" + transaction.getId();
        log.debug("Retrieving journal entries for working capital transaction: {}", transactionId);

        final Map<String, Object> filters = Map.of("transactionId", transactionId, "runningBalance", true);

        GetJournalEntriesTransactionIdResponse journalEntryDataResponse = ok(
                () -> PageReader.readAllJournalEntries(fineractClient.journalEntries(), filters));

        return journalEntryDataResponse != null && journalEntryDataResponse.getPageItems() != null ? journalEntryDataResponse.getPageItems()
                : List.of();
    }

    @When("Customer undo {string}th {string} transaction made on {string} on Working Capital loan")
    public void undoWorkingCapitalLoanTransaction(String nthItemStr, String transactionType, String transactionDate) throws IOException {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionIdResponse target = findNthActiveTransaction(loanId, nthItemStr, transactionType,
                transactionDate);

        String reversalExternalId = Utils.randomStringGenerator("wcl-reversal-ext-id", 8);
        ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest()
                .reversalExternalId(reversalExternalId);

        ExecuteWorkingCapitalLoanTransactionCommandResponse undo = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, target.getId(), "undo", request));
        Assertions.assertNotNull(undo);
    }

    @When("Customer tries to undo {string}th {string} transaction made on {string} on Working Capital loan and gets error:")
    public void undoWorkingCapitalLoanTransactionExpectError(String nthItemStr, String transactionType, String transactionDate,
            DataTable table) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionsResponse response = retrieveLoanTransactions(loanId);
        final List<GetWorkingCapitalLoanTransactionIdResponse> actualTransactions = response.getContent();

        final TransactionType resolvedType = resolveTransactionType(transactionType);
        final String expectedCode = "loanTransactionType." + resolvedType.getValue();
        int nthItem = Integer.parseInt(nthItemStr) - 1;

        GetWorkingCapitalLoanTransactionIdResponse target = actualTransactions.stream().filter(t -> t.getType() != null
                && expectedCode.equals(t.getType().getCode()) && transactionDate.equals(FORMATTER.format(t.getTransactionDate()))).toList()
                .get(nthItem);

        final Map<String, String> expectedData = table.asMaps().get(0);
        final int expectedHttpCode = Integer.parseInt(expectedData.get("httpCode"));
        final String expectedErrorMessage = expectedData.get("errorMessage").trim();

        ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest();

        CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, target.getId(), "undo", request));
        assertHttpStatus(exception, expectedHttpCode);
        assertValidationError(exception, expectedErrorMessage);
    }

    @When("Created user undoes {string}th {string} transaction made on {string} on Working Capital loan")
    public void undoWorkingCapitalLoanTransactionWithCreatedUser(final String nthItemStr, final String transactionType,
            final String transactionDate) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionIdResponse target = findNthActiveTransaction(loanId, nthItemStr, transactionType,
                transactionDate);
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest()
                .reversalExternalId(Utils.randomStringGenerator("wcl-reversal-ext-id", 8));
        final FineractFeignClient userClient = userClient();
        final ExecuteWorkingCapitalLoanTransactionCommandResponse undo = ok(() -> userClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, target.getId(), "undo", request));
        Assertions.assertNotNull(undo);
    }

    @Then("Created user without UNDO_WORKINGCAPITALLOANTRANSACTION permission fails to undo {string}th {string} transaction made on {string} on Working Capital loan")
    public void undoWorkingCapitalLoanTransactionWithoutPermissionResultsAnError(final String nthItemStr, final String transactionType,
            final String transactionDate) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionIdResponse target = findNthActiveTransaction(loanId, nthItemStr, transactionType,
                transactionDate);
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest();
        final FineractFeignClient userClient = userClient();
        final CallFailedRuntimeException exception = fail(() -> userClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, target.getId(), "undo", request));
        assertHttpStatus(exception, 403);
        assertThat(exception.getDeveloperMessage()).contains("User has no authority to: UNDO_WORKINGCAPITALLOANTRANSACTION");
    }

    private GetWorkingCapitalLoanTransactionIdResponse findNthActiveTransaction(final Long loanId, final String nthItemStr,
            final String transactionType, final String transactionDate) {
        return findMatchingTransactions(loanId, resolveTransactionType(transactionType), transactionDate, false)
                .get(Integer.parseInt(nthItemStr) - 1);
    }

    public void updatePeriodPaymentRateFailed(String periodPaymentRate, String errorMessage) {
        updatePeriodPaymentRateFailed(periodPaymentRate, errorMessage, 400);
    }

    public void updatePeriodPaymentRateFailed(String periodPaymentRate, String errorMessage, int responseCode) {
        final PostWorkingCapitalLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        long loanId = loanResponse.getLoanId();

        PutWorkingCapitalLoansLoanIdRateRequest rateChangeRequest = workingCapitalLoanRequestFactory
                .defaultWorkingCapitalLoanUpdateRateRequest().periodPaymentRate(new BigDecimal(periodPaymentRate));

        CallFailedRuntimeException exception = fail(
                () -> fineractClient.workingCapitalLoans().updateWorkingCapitalLoanRateById(loanId, rateChangeRequest));

        assertThat(exception.getStatus()).as(errorMessage).isEqualTo(responseCode);
        assertThat(exception.getDeveloperMessage()).contains(errorMessage);
    }

    public void checkPeriodPaymentRateChangeHistory(List<List<String>> data,
            List<WorkingCapitalLoanPeriodPaymentRateChangeData> rateChanges, List<String> header, String resourceId) {
        checkPeriodPaymentRatesTabRows(data, rateChanges, header, resourceId);
        assertThat(rateChanges.size())
                .as(ErrorMessageHelper.nrOfLinesWrongInTransactionsTab(resourceId, rateChanges.size(), data.size() - 1))
                .isEqualTo(data.size() - 1);
    }

    public void checkPeriodPaymentRatesTabRows(List<List<String>> data, List<WorkingCapitalLoanPeriodPaymentRateChangeData> rateChanges,
            List<String> header, String resourceId) {
        for (int i = 1; i < data.size(); i++) {
            List<String> expectedValues = data.get(i);
            String transactionDateExpected = expectedValues.getFirst();
            List<List<String>> actualValuesList = rateChanges.stream()//
                    .filter(rate -> transactionDateExpected.equals(FORMATTER.format(rate.getEffectiveDate())))//
                    .map(rate -> fetchValuesOfRateChangesHistory(header, rate))//
                    .collect(Collectors.toList());//
            boolean containsExpectedValues = actualValuesList.stream()//
                    .anyMatch(actualValues -> actualValues.equals(expectedValues));//
            assertThat(containsExpectedValues)
                    .as(ErrorMessageHelper.wrongValueInLineInTransactionsTab(resourceId, i, actualValuesList, expectedValues)).isTrue();
        }
    }

    private List<String> fetchValuesOfRateChangesHistory(List<String> header,
            WorkingCapitalLoanPeriodPaymentRateChangeData rateChangeData) {
        List<String> actualValues = new ArrayList<>();
        for (String headerName : header) {
            switch (headerName) {
                case "Effective Date" -> actualValues
                        .add(rateChangeData.getEffectiveDate() == null ? null : FORMATTER.format(rateChangeData.getEffectiveDate()));
                case "Previous Rate" -> actualValues.add(rateChangeData.getPreviousRate() == null ? null
                        : new Utils.DoubleFormatter(rateChangeData.getPreviousRate().doubleValue()).format());
                case "New Rate" -> actualValues.add(rateChangeData.getNewRate() == null ? null
                        : new Utils.DoubleFormatter(rateChangeData.getNewRate().doubleValue()).format());
                case "Reversed" ->
                    actualValues.add(rateChangeData.getReversed() == null ? null : String.valueOf(rateChangeData.getReversed()));
                case "Submitted On Date" -> actualValues
                        .add(rateChangeData.getSubmittedOnDate() == null ? null : FORMATTER.format(rateChangeData.getSubmittedOnDate()));
                default -> throw new IllegalStateException(String.format("Header name %s cannot be found", headerName));
            }
        }
        return actualValues;
    }

    private GetWorkingCapitalLoanTransactionsResponse retrieveLoanTransactions(Long loanId) {
        return PageReader.readAllWorkingCapitalLoanTransactions(fineractClient, loanId);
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

    @When("Admin charges off the Working Capital loan on {string}")
    public void chargeOffWCLoan(final String transactionDate) {
        chargeOffWCLoan(transactionDate, null, null, null);
    }

    @Then("Charging off the Working Capital loan on {string} results an error with the following data:")
    public void chargeOffWCLoanResultsAnError(final String transactionDate, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsRequest request = buildChargeOffRequest(transactionDate, null, null, null);
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "chargeOff", request));
        if (table != null) {
            verifyErrorResponse(exception, table);
        }
        log.debug("Verified charge-off on {} fails with expected error for loan {}", transactionDate, loanId);
    }

    @When("Admin sets the fraud flag of the Working Capital loan to {word}")
    public void setWorkingCapitalLoanFraudFlag(final String fraudFlag) {
        final Long loanId = getCreatedLoanId();
        final MarkWorkingCapitalLoanAsFraudRequest request = new MarkWorkingCapitalLoanAsFraudRequest()
                .fraud(Boolean.parseBoolean(fraudFlag));
        ok(() -> fineractClient.workingCapitalLoans().markWorkingCapitalLoanAsFraudById(loanId, request));
        log.info("Set fraud flag={} on Working Capital loan {}", fraudFlag, loanId);
    }

    @When("Admin charges off the Working Capital loan on {string} with charge-off reason {string}")
    public void chargeOffWCLoanWithReason(final String transactionDate, final String chargeOffReasonName) {
        chargeOffWCLoan(transactionDate, chargeOffReasonName, null, null);
    }

    @When("Admin charges off the Working Capital loan on {string} with charge-off reason {string} and note {string}")
    public void chargeOffWCLoanWithReasonAndNote(final String transactionDate, final String chargeOffReasonName, final String note) {
        chargeOffWCLoan(transactionDate, chargeOffReasonName, note, null);
    }

    @When("Admin charges off the Working Capital loan on {string} with a random externalId")
    public void chargeOffWCLoanWithRandomExternalId(final String transactionDate) {
        final String randomExternalId = Utils.randomStringGenerator("chargeOffExt_", 10);
        chargeOffWCLoan(transactionDate, null, null, randomExternalId);
    }

    private void chargeOffWCLoan(final String transactionDate, final String chargeOffReasonName, final String note,
            final String externalId) {
        final Long loanId = getCreatedLoanId();
        final Long chargeOffReasonId = chargeOffReasonName != null ? resolveChargeOffReasonId(chargeOffReasonName) : null;
        final PostWorkingCapitalLoanTransactionsRequest request = buildChargeOffRequest(transactionDate, chargeOffReasonId, note,
                externalId);
        final PostWorkingCapitalLoanTransactionsResponse response = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "chargeOff", request));
        assertNotNull(response.getResourceId(), "Charge-off transaction ID should not be null");
        log.info("Charged off working capital loan {} on {}", loanId, transactionDate);
        testContext().set(WC_LAST_TRANSACTION_TYPE, TransactionType.CHARGE_OFF.getValue());
        testContext().set(WC_LAST_TRANSACTION_DATE, transactionDate);
        testContext().set(WC_LAST_TRANSACTION_AMOUNT, null);
    }

    @Then("Initiating a charge-off on the Working Capital loan on {string} results an error with the following data:")
    public void chargeOffWCLoanFailureWithTable(final String transactionDate, final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsRequest request = buildChargeOffRequest(transactionDate, null, null, null);
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "chargeOff", request));
        verifyErrorResponse(exception, table);
        log.info("Verified charge-off failed with expected error for loan {}", loanId);
    }

    @When("Admin undoes the charge-off on the Working Capital loan")
    public void undoChargeOffWCLoan() {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsRequest request = buildUndoChargeOffRequest();
        final PostWorkingCapitalLoanTransactionsResponse response = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "undoChargeOff", request));
        assertNotNull(response.getResourceId(), "Undo charge-off transaction ID should not be null");
        log.info("Undid charge-off on working capital loan {}", loanId);
    }

    @Then("Initiating an undo of the charge-off on the Working Capital loan results an error with the following data:")
    public void undoChargeOffWCLoanFailureWithTable(final DataTable table) {
        final Long loanId = getCreatedLoanId();
        final PostWorkingCapitalLoanTransactionsRequest request = buildUndoChargeOffRequest();
        final CallFailedRuntimeException exception = fail(() -> fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionById(loanId, "undoChargeOff", request));
        verifyErrorResponse(exception, table);
        log.info("Verified undo charge-off failed with expected error for loan {}", loanId);
    }

    private PostWorkingCapitalLoanTransactionsRequest buildUndoChargeOffRequest() {
        return new PostWorkingCapitalLoanTransactionsRequest();
    }

    private PostWorkingCapitalLoanTransactionsRequest buildChargeOffRequest(final String transactionDate, final Long chargeOffReasonId,
            final String note, final String externalId) {
        final PostWorkingCapitalLoanTransactionsRequest request = workingCapitalProductRequestFactory
                .defaultWorkingCapitalLoanRepaymentRequest().transactionDate(transactionDate).note(note);
        if (chargeOffReasonId != null) {
            request.chargeOffReasonId(chargeOffReasonId);
        }
        if (externalId != null) {
            request.externalId(externalId);
        }
        return request;
    }

    @Then("Working Capital Loan transaction of type {string} on {string} has a non-blank externalId")
    public void verifyWorkingCapitalLoanTransactionExternalIdNonBlank(final String transactionType, final String transactionDate) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionsResponse response = retrieveLoanTransactions(loanId);
        final LocalDate expectedLocalDate = LocalDate.parse(transactionDate, FORMATTER);
        final GetWorkingCapitalLoanTransactionIdResponse transaction = response.getContent().stream() //
                .filter(t -> t.getType() != null && transactionType.equals(t.getType().getValue())) //
                .filter(t -> expectedLocalDate.equals(t.getTransactionDate())) //
                .findFirst() //
                .orElseThrow(() -> new IllegalStateException(
                        String.format("Transaction of type %s on %s not found", transactionType, transactionDate)));
        assertThat(transaction.getExternalId()).as("Transaction externalId should not be blank").isNotBlank();
        log.info("Verified transaction of type {} on {} has a non-blank externalId", transactionType, transactionDate);
    }

    @Then("Working Capital Loan transaction of type {string} on {string} with amount {string} has a non-blank externalId")
    public void verifyWorkingCapitalLoanTransactionExternalIdNonBlankByAmount(final String transactionType, final String transactionDate,
            final String expectedAmount) {
        final Long loanId = getCreatedLoanId();
        final GetWorkingCapitalLoanTransactionsResponse response = retrieveLoanTransactions(loanId);
        final LocalDate expectedLocalDate = LocalDate.parse(transactionDate, FORMATTER);
        final BigDecimal expectedAmountValue = new BigDecimal(expectedAmount);
        final GetWorkingCapitalLoanTransactionIdResponse transaction = response.getContent().stream() //
                .filter(t -> t.getType() != null && transactionType.equals(t.getType().getValue())) //
                .filter(t -> expectedLocalDate.equals(t.getTransactionDate())) //
                .filter(t -> expectedAmountValue
                        .compareTo(t.getTransactionAmount() == null ? BigDecimal.ZERO : t.getTransactionAmount()) == 0) //
                .findFirst() //
                .orElseThrow(() -> new IllegalStateException(String.format("Transaction of type %s on %s with amount %s not found",
                        transactionType, transactionDate, expectedAmount)));
        assertThat(transaction.getExternalId()).as("Transaction externalId should not be blank").isNotBlank();
        log.info("Verified transaction of type {} on {} with amount {} has a non-blank externalId", transactionType, transactionDate,
                expectedAmount);
    }

    @Then("Working Capital Loan transaction with external-id {string} has amount {string} and reversed {string}")
    public void verifyWorkingCapitalLoanTransactionByExternalId(final String externalId, final String expectedAmount,
            final String expectedReversed) {
        final Long loanId = getCreatedLoanId();
        final String resolvedExternalId = resolveExternalIdSlot(externalId);
        final GetWorkingCapitalLoanTransactionIdResponse transaction = findTransactionByExternalId(loanId, resolvedExternalId);
        final BigDecimal actualAmount = transaction.getTransactionAmount() != null ? transaction.getTransactionAmount() : BigDecimal.ZERO;
        assertThat(actualAmount).as("Transaction amount for externalId %s", resolvedExternalId)
                .isEqualByComparingTo(new BigDecimal(expectedAmount));
        assertThat(transaction.getReversed()).as("Reversed flag for externalId %s", resolvedExternalId)
                .isEqualTo(Boolean.parseBoolean(expectedReversed));
    }

    @Then("Working Capital Loan reversed transaction with external-id {string} has reversal external-id {string}")
    public void verifyWorkingCapitalLoanReversedTransactionReversalExternalId(final String transactionExternalId,
            final String expectedReversalExternalId) {
        final Long loanId = getCreatedLoanId();
        final String resolvedTransactionExternalId = resolveExternalIdSlot(transactionExternalId);
        final String resolvedReversalExternalId = resolveExternalIdSlot(expectedReversalExternalId);
        final GetWorkingCapitalLoanTransactionIdResponse transaction = findTransactionByExternalId(loanId, resolvedTransactionExternalId);
        assertThat(transaction.getReversed()).as("Transaction with externalId %s should be reversed", resolvedTransactionExternalId)
                .isTrue();
        assertThat(transaction.getReversalExternalId()).as("Reversal externalId for transaction %s", resolvedTransactionExternalId)
                .isEqualTo(resolvedReversalExternalId);
    }

    private GetWorkingCapitalLoanTransactionIdResponse findTransactionByExternalId(final Long loanId, final String externalId) {
        final GetWorkingCapitalLoanTransactionsResponse response = retrieveLoanTransactions(loanId);
        return response.getContent().stream() //
                .filter(t -> externalId.equals(t.getExternalId())) //
                .findFirst() //
                .orElseThrow(() -> new IllegalStateException(String.format("Transaction with externalId %s not found", externalId)));
    }

    private Long resolveChargeOffReasonId(final String chargeOffReasonName) {
        final List<GetCodeValuesDataResponse> codeValues = fineractClient.codeValues()
                .retrieveAllCodeValuesByCodeName(CodeNames.CHARGE_OFF.getValue());
        return codeValues.stream().filter(v -> chargeOffReasonName.equals(v.getName())).map(GetCodeValuesDataResponse::getId).findFirst()
                .orElseThrow(() -> new IllegalStateException("Charge-off reason not found: " + chargeOffReasonName));
    }

    @When("Customer adjusts by delta the Working Capital loan transaction with external-id {string} by {string} inheriting its external-id")
    public void adjustByDeltaByTransactionExternalIdInheritingIt(final String externalIdSlot, final String delta) {
        final String externalId = resolveExternalIdSlot(externalIdSlot);
        final ExecuteWorkingCapitalLoanTransactionCommandResponse response = ok(() -> adjustByTransactionExternalId(getCreatedLoanId(),
                externalId, "adjust-by-delta", externalIdAdjustRequest(new BigDecimal(delta), null, externalId)));
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_ADJUST_BY_DELTA_TRANSACTION_RESPONSE, response);
        testContext().set(WC_LAST_EXTERNAL_ID_ADJUST_RESPONSE, response);
    }

    @When("Customer adjusts the Working Capital loan transaction with external-id {string} to amount {string} on {string} inheriting its external-id")
    public void adjustByTransactionExternalIdInheritingIt(final String externalIdSlot, final String amount, final String transactionDate) {
        final String externalId = resolveExternalIdSlot(externalIdSlot);
        final ExecuteWorkingCapitalLoanTransactionCommandResponse response = ok(() -> adjustByTransactionExternalId(getCreatedLoanId(),
                externalId, "adjust", externalIdAdjustRequest(new BigDecimal(amount), transactionDate, externalId)));
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_ADJUST_TRANSACTION_RESPONSE, response);
        testContext().set(WC_LAST_EXTERNAL_ID_ADJUST_RESPONSE, response);
    }

    @When("Customer adjusts by delta the Working Capital loan transaction with external-id {string} by {string} with new external-id {string}")
    public void adjustByDeltaByTransactionExternalIdWithNewExternalId(final String externalIdSlot, final String delta,
            final String requestedExternalIdSlot) {
        final String externalId = resolveExternalIdSlot(externalIdSlot);
        final String requestedExternalId = resolveExternalIdSlot(requestedExternalIdSlot);
        final ExecuteWorkingCapitalLoanTransactionCommandResponse response = ok(() -> adjustByTransactionExternalId(getCreatedLoanId(),
                externalId, "adjust-by-delta", externalIdAdjustRequest(new BigDecimal(delta), null, requestedExternalId)));
        testContext().set(TestContextKey.WORKING_CAPITAL_LOAN_ADJUST_BY_DELTA_TRANSACTION_RESPONSE, response);
        testContext().set(WC_LAST_EXTERNAL_ID_ADJUST_RESPONSE, response);
    }

    @When("Customer adjusts by delta the Working Capital loan transaction with external-id {string} by {string} with external-id {string} and gets error:")
    public void adjustByDeltaByTransactionExternalIdFails(final String externalIdSlot, final String delta,
            final String requestedExternalIdSlot, final DataTable table) {
        final String externalId = resolveExternalIdSlot(externalIdSlot);
        final String requestedExternalId = resolveExternalIdSlot(requestedExternalIdSlot);
        final CallFailedRuntimeException exception = fail(() -> adjustByTransactionExternalId(getCreatedLoanId(), externalId,
                "adjust-by-delta", externalIdAdjustRequest(new BigDecimal(delta), null, requestedExternalId)));
        final Map<String, String> expected = table.asMaps().get(0);
        assertHttpStatus(exception, Integer.parseInt(expected.get("httpCode")));
        assertValidationError(exception, expected.get("errorMessage").trim());
    }

    @When("Customer sends these adjust by delta calls at the same time against the Working Capital loan transaction with external-id {string}, each inheriting its external-id:")
    public void adjustByDeltaConcurrentlyByTransactionExternalId(final String externalIdSlot, final DataTable deltas) {
        final Long loanId = getCreatedLoanId();
        final String externalId = resolveExternalIdSlot(externalIdSlot);
        final List<Supplier<Object>> calls = deltas.asMaps().stream()
                .<Supplier<Object>>map(row -> () -> adjustByTransactionExternalId(loanId, externalId, "adjust-by-delta",
                        externalIdAdjustRequest(new BigDecimal(row.get("delta")), null, externalId)))
                .toList();

        final List<Object> outcomes = runAtTheSameTime(calls);

        assertThat(outcomes).as("every concurrent adjustment against the external id succeeds")
                .allMatch(ExecuteWorkingCapitalLoanTransactionCommandResponse.class::isInstance);
        assertThat(outcomes.stream().map(ExecuteWorkingCapitalLoanTransactionCommandResponse.class::cast)
                .map(ExecuteWorkingCapitalLoanTransactionCommandResponse::getSubResourceId).distinct().count())
                .as("each concurrent adjustment reversed a different transaction").isEqualTo(outcomes.size());
    }

    @When("Customer sends these adjust by delta calls at the same time against the numeric id of the Working Capital loan transaction with external-id {string}, only one succeeds:")
    public void adjustByDeltaConcurrentlyByNumericId(final String externalIdSlot, final DataTable deltas) {
        final Long loanId = getCreatedLoanId();
        final Long transactionId = findTransactionByExternalId(loanId, resolveExternalIdSlot(externalIdSlot)).getId();
        final List<Supplier<Object>> calls = deltas.asMaps().stream()
                .<Supplier<Object>>map(row -> () -> fineractClient.workingCapitalLoanTransactions()
                        .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionId(loanId, transactionId, "adjust-by-delta",
                                externalIdAdjustRequest(new BigDecimal(row.get("delta")), null, null)))
                .toList();

        final List<Object> outcomes = runAtTheSameTime(calls);

        assertThat(outcomes.stream().filter(ExecuteWorkingCapitalLoanTransactionCommandResponse.class::isInstance).count())
                .as("a numeric id is not followed to the replacement, so only one adjustment wins").isEqualTo(1);
        outcomes.stream().filter(CallFailedRuntimeException.class::isInstance).map(CallFailedRuntimeException.class::cast)
                .forEach(exception -> {
                    assertHttpStatus(exception, 403);
                    assertValidationError(exception, "error.msg.wc.loan.transaction.already.undone");
                });
    }

    @Then("the Working Capital loan transaction with external-id {string} is the replacement created by the last adjustment")
    public void verifyExternalIdPointsToTheLastReplacement(final String externalIdSlot) {
        final Long loanId = getCreatedLoanId();
        final String externalId = resolveExternalIdSlot(externalIdSlot);
        final ExecuteWorkingCapitalLoanTransactionCommandResponse response = testContext().get(WC_LAST_EXTERNAL_ID_ADJUST_RESPONSE);
        assertNotNull(response, "No adjustment by external id was made");

        final GetWorkingCapitalLoanTransactionIdResponse live = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .retrieveWorkingCapitalLoanTransactionByExternalTransactionId(loanId, externalId));
        assertThat(live.getId()).as("external id %s points to the replacement", externalId).isEqualTo(response.getResourceId());
        assertThat(live.getReversed()).as("replacement reversed flag").isFalse();

        final GetWorkingCapitalLoanTransactionIdResponse reversed = ok(() -> fineractClient.workingCapitalLoanTransactions()
                .retrieveWorkingCapitalLoanTransactionById(loanId, response.getSubResourceId()));
        assertThat(reversed.getReversed()).as("adjusted transaction reversed flag").isTrue();
        assertThat(reversed.getExternalId()).as("adjusted transaction gave its external id up").isNull();
    }

    @Then("a Working Capital Loan Adjust Transaction business event shows the external-id {string} moved to the replacement")
    public void verifyAdjustEventShowsTheExternalIdMove(final String externalIdSlot) {
        final ExecuteWorkingCapitalLoanTransactionCommandResponse response = testContext().get(WC_LAST_EXTERNAL_ID_ADJUST_RESPONSE);
        eventCheckHelper.workingCapitalLoanAdjustTransactionExternalIdMoveEventCheck(getCreatedLoanId(), response.getSubResourceId(),
                response.getResourceId(), resolveExternalIdSlot(externalIdSlot));
    }

    private ExecuteWorkingCapitalLoanTransactionCommandResponse adjustByTransactionExternalId(final Long loanId,
            final String transactionExternalId, final String command, final ExecuteWorkingCapitalLoanTransactionCommandRequest request) {
        return fineractClient.workingCapitalLoanTransactions()
                .executeWorkingCapitalLoanTransactionCommandByLoanIdTransactionExternalId(loanId, transactionExternalId, command, request);
    }

    private ExecuteWorkingCapitalLoanTransactionCommandRequest externalIdAdjustRequest(final BigDecimal amount,
            final String transactionDate, final String externalId) {
        final ExecuteWorkingCapitalLoanTransactionCommandRequest request = new ExecuteWorkingCapitalLoanTransactionCommandRequest() //
                .locale(WorkingCapitalLoanRequestFactory.DEFAULT_LOCALE) //
                .dateFormat(DATE_FORMAT) //
                .transactionAmount(amount);
        if (transactionDate != null) {
            request.transactionDate(transactionDate);
        }
        if (externalId != null) {
            request.externalId(externalId);
        }
        return request;
    }

    /**
     * Fires the calls at the same moment and returns each one's response, or the {@link CallFailedRuntimeException} it
     * failed with.
     */
    private static List<Object> runAtTheSameTime(final List<Supplier<Object>> calls) {
        final ExecutorService executor = Executors.newFixedThreadPool(calls.size());
        try {
            final CountDownLatch start = new CountDownLatch(1);
            final List<Future<Object>> futures = calls.stream().map(call -> executor.submit(() -> {
                start.await();
                try {
                    return ok(call);
                } catch (final CallFailedRuntimeException e) {
                    return (Object) e;
                }
            })).toList();
            start.countDown();
            final List<Object> outcomes = new ArrayList<>();
            for (final Future<Object> future : futures) {
                outcomes.add(future.get(2, TimeUnit.MINUTES));
            }
            return outcomes;
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (final ExecutionException | TimeoutException e) {
            throw new IllegalStateException(e);
        } finally {
            executor.shutdownNow();
        }
    }

    private FineractFeignClient userClient() {
        final String username = testContext().get(TestContextKey.CREATED_SIMPLE_USER_USERNAME);
        final String password = testContext().get(TestContextKey.CREATED_SIMPLE_USER_PASSWORD);
        Assertions.assertNotNull(username, "User must be created");
        return fineractClientConfiguration.fineractFeignClientForUser(username, password);
    }
}
