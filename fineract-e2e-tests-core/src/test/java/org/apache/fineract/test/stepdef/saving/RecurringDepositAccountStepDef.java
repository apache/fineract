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
package org.apache.fineract.test.stepdef.saving;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.GetClientsSavingsAccounts;
import org.apache.fineract.client.models.GetRecurringDepositAccountsAccountIdResponse;
import org.apache.fineract.client.models.JournalEntryTransactionItem;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostGLAccountsRequest;
import org.apache.fineract.client.models.PostRecurringDepositAccountsAccountIdRequest;
import org.apache.fineract.client.models.PostRecurringDepositAccountsRecurringDepositAccountIdTransactionsRequest;
import org.apache.fineract.client.models.PostRecurringDepositAccountsRequest;
import org.apache.fineract.client.models.PostRecurringDepositProductsRequest;
import org.apache.fineract.test.data.AccountingRule;
import org.apache.fineract.test.data.GLAType;
import org.apache.fineract.test.data.GLAUsage;
import org.apache.fineract.test.factory.RecurringDepositAccountRequestFactory;
import org.apache.fineract.test.factory.RecurringDepositProductRequestFactory;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;
import org.assertj.core.groups.Tuple;

@RequiredArgsConstructor
public class RecurringDepositAccountStepDef extends AbstractStepDef {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern(SavingsAccountStepDef.DATE_FORMAT, Locale.ENGLISH);
    private static final Map<String, Integer> CLOSURE_TYPES = Map.of("withdraw deposit", 100, //
            "reinvest principal and interest", 300, //
            "reinvest principal only", 400);

    private final FineractFeignClient fineractClient;

    private Map<String, Long> glAccounts;

    @And("Admin creates a EUR recurring deposit product with cash based accounting")
    public void createCashBasedRecurringDepositProduct() {
        glAccounts = Map.of("Savings reference", createGLAccount(GLAType.ASSET), //
                "Savings control", createGLAccount(GLAType.LIABILITY), //
                "Transfers in suspense", createGLAccount(GLAType.LIABILITY), //
                "Interest on savings", createGLAccount(GLAType.EXPENSE), //
                "Income from fees and penalties", createGLAccount(GLAType.INCOME));
        PostRecurringDepositProductsRequest request = RecurringDepositProductRequestFactory.defaultRecurringDepositProductRequest()//
                .accountingRule(AccountingRule.CASH_BASED.value)//
                .savingsReferenceAccountId(glAccounts.get("Savings reference"))//
                .savingsControlAccountId(glAccounts.get("Savings control"))//
                .transfersInSuspenseAccountId(glAccounts.get("Transfers in suspense"))//
                .interestOnSavingsAccountId(glAccounts.get("Interest on savings"))//
                .incomeFromFeeAccountId(glAccounts.get("Income from fees and penalties"))//
                .incomeFromPenaltyAccountId(glAccounts.get("Income from fees and penalties"));
        Long productId = ok(() -> fineractClient.recurringDepositProduct().createRecurringDepositProduct(request)).getResourceId();
        testContext().set(TestContextKey.RECURRING_DEPOSIT_PRODUCT_ID, productId);
    }

    @And("Client creates a new EUR recurring deposit account with {int} month term and {string} submitted on date")
    public void createRecurringDepositAccount(int months, String submittedOnDate) {
        Long productId = testContext().get(TestContextKey.RECURRING_DEPOSIT_PRODUCT_ID);
        PostRecurringDepositAccountsRequest request = RecurringDepositAccountRequestFactory.defaultRecurringDepositAccountRequest()//
                .clientId(clientId())//
                .productId(productId)//
                .depositPeriod(months)//
                .submittedOnDate(submittedOnDate)//
                .expectedFirstDepositOnDate(submittedOnDate);
        Long accountId = ok(() -> fineractClient.recurringDepositAccount().submitApplicationRecurringDepositAccount(request))
                .getSavingsId();
        testContext().set(TestContextKey.RECURRING_DEPOSIT_ACCOUNT_ID, accountId);
    }

    @And("Approve EUR recurring deposit account on {string} date")
    public void approveRecurringDepositAccount(String approvedOnDate) {
        runCommand(RecurringDepositAccountRequestFactory.defaultCommandRequest().approvedOnDate(approvedOnDate), "approve");
    }

    @And("Activate EUR recurring deposit account on {string} date")
    public void activateRecurringDepositAccount(String activatedOnDate) {
        runCommand(RecurringDepositAccountRequestFactory.defaultCommandRequest().activatedOnDate(activatedOnDate), "activate");
    }

    @And("Client deposits {double} EUR to the recurring deposit account on {string} date")
    public void deposit(double amount, String transactionDate) {
        PostRecurringDepositAccountsRecurringDepositAccountIdTransactionsRequest request = new PostRecurringDepositAccountsRecurringDepositAccountIdTransactionsRequest()//
                .transactionDate(transactionDate)//
                .transactionAmount(amount)//
                .dateFormat(RecurringDepositAccountRequestFactory.DATE_FORMAT)//
                .locale(RecurringDepositAccountRequestFactory.DEFAULT_LOCALE);
        ok(() -> fineractClient.recurringDepositAccountTransactions().transactionRecurringDepositAccountTransaction(accountId(), request,
                "deposit"));
    }

    @When("Admin closes the matured recurring deposit account on {string} date with {string}")
    public void closeRecurringDepositAccount(String closedOnDate, String closureType) {
        assertThat(CLOSURE_TYPES).containsKey(closureType);
        runCommand(RecurringDepositAccountRequestFactory.defaultCommandRequest().closedOnDate(closedOnDate)
                .onAccountClosureId(CLOSURE_TYPES.get(closureType)), "close");
    }

    @Then("The recurring deposit account is closed with a balance of {double} EUR")
    public void verifyClosedAccount(double balance) {
        GetRecurringDepositAccountsAccountIdResponse account = retrieveAccount(accountId());
        assertThat(account.getStatus().getClosed()).as("closed").isTrue();
        assertThat(account.getSummary().getAccountBalance()).as("account balance").isEqualByComparingTo(BigDecimal.valueOf(balance));
    }

    @Then("The reinvested recurring deposit account is active with a balance of {double} EUR")
    public void verifyReinvestedAccount(double balance) {
        GetRecurringDepositAccountsAccountIdResponse account = retrieveAccount(reinvestedAccountId());
        assertThat(account.getStatus().getActive()).as("active").isTrue();
        assertThat(account.getSummary().getAccountBalance()).as("account balance").isEqualByComparingTo(BigDecimal.valueOf(balance));
        // the API leaves the total out when there are no deposits
        assertThat(Objects.requireNonNullElse(account.getSummary().getTotalDeposits(), BigDecimal.ZERO)).as("total deposits")
                .isEqualByComparingTo(BigDecimal.valueOf(balance));
    }

    @Then("The reinvested recurring deposit account has an external id of its own")
    public void verifyReinvestedAccountExternalId() {
        String closedAccountExternalId = retrieveAccount(accountId()).getExternalId();
        assertThat(closedAccountExternalId).as("external id of the closed account").isNotBlank();
        assertThat(retrieveAccount(reinvestedAccountId()).getExternalId()).as("external id of the reinvested account").isNotBlank()
                .isNotEqualTo(closedAccountExternalId);
    }

    @Then("The client has no other recurring deposit account")
    public void verifyNoReinvestedAccount() {
        assertThat(otherAccountIds()).isEmpty();
    }

    /** The accounts belong to the product of the scenario, so every journal entry on them is compared. */
    @Then("The recurring deposit product has only the following journal entries:")
    public void verifyJournalEntries(DataTable table) {
        List<JournalEntryTransactionItem> entries = glAccounts.values().stream()
                .flatMap(glAccountId -> ok(
                        () -> fineractClient.journalEntries().retrieveAllJournalEntries(Map.of("glAccountId", glAccountId, "limit", 100)))
                        .getPageItems().stream())
                .toList();
        List<Tuple> expected = table.asMaps().stream()
                .map(row -> tuple(row.get("Date"), glAccounts.get(row.get("Account")), row.get("Type"), Double.valueOf(row.get("Amount"))))
                .toList();
        assertThat(entries)
                .extracting(entry -> DATE_FORMATTER.format(entry.getTransactionDate()), JournalEntryTransactionItem::getGlAccountId,
                        entry -> entry.getEntryType().getValue(), JournalEntryTransactionItem::getAmount)
                .containsExactlyInAnyOrderElementsOf(expected);
    }

    private void runCommand(PostRecurringDepositAccountsAccountIdRequest request, String command) {
        ok(() -> fineractClient.recurringDepositAccount().handleCommandsRecurringDepositAccount(accountId(), request, command));
    }

    private GetRecurringDepositAccountsAccountIdResponse retrieveAccount(Long accountId) {
        return ok(() -> fineractClient.recurringDepositAccount().retrieveOneRecurringDepositAccount(accountId, Map.of()));
    }

    private Long reinvestedAccountId() {
        List<Long> otherAccountIds = otherAccountIds();
        assertThat(otherAccountIds).as("accounts opened by the reinvestment").hasSize(1);
        return otherAccountIds.get(0);
    }

    private List<Long> otherAccountIds() {
        return ok(() -> fineractClient.clients().retrieveAllClientAccounts(clientId())).getSavingsAccounts().stream()
                .map(GetClientsSavingsAccounts::getId).filter(id -> !id.equals(accountId())).toList();
    }

    private Long accountId() {
        return testContext().get(TestContextKey.RECURRING_DEPOSIT_ACCOUNT_ID);
    }

    private Long clientId() {
        PostClientsResponse clientResponse = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        return clientResponse.getClientId();
    }

    private Long createGLAccount(GLAType type) {
        String code = UUID.randomUUID().toString();
        PostGLAccountsRequest request = new PostGLAccountsRequest().name(code).glCode(code).type(type.value).usage(GLAUsage.DETAIL.value)
                .manualEntriesAllowed(true);
        return ok(() -> fineractClient.generalLedgerAccount().createGLAccount(request, Map.of())).getResourceId();
    }
}
