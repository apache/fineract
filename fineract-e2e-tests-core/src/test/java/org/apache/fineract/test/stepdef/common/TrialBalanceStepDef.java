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
package org.apache.fineract.test.stepdef.common;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.JournalEntryCommand;
import org.apache.fineract.client.models.PostGLAccountsRequest;
import org.apache.fineract.client.models.SingleDebitOrCreditEntryCommand;
import org.apache.fineract.test.data.GLAType;
import org.apache.fineract.test.data.GLAUsage;
import org.springframework.jdbc.core.JdbcTemplate;

@RequiredArgsConstructor
public class TrialBalanceStepDef {

    private static final long HEAD_OFFICE_ID = 1L;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH);

    private final FineractFeignClient fineractFeignClient;
    private final JdbcTemplate testJdbcTemplate;

    private Long debitAccountId;
    private Long creditAccountId;

    @Given("the trial balance table is empty")
    public void emptyTrialBalanceTable() {
        // the job only adds dates after the newest one that the table already has
        testJdbcTemplate.update("DELETE FROM m_trial_balance");
    }

    @When("Admin posts a manual journal entry of {bigdecimal} dated {string} between two new GL accounts")
    public void postManualJournalEntry(final BigDecimal amount, final String transactionDate) {
        debitAccountId = createAssetAccount();
        creditAccountId = createAssetAccount();
        final JournalEntryCommand request = new JournalEntryCommand().officeId(HEAD_OFFICE_ID).currencyCode("USD")
                .transactionDate(LocalDate.parse(transactionDate, DATE_FORMAT)).dateFormat("yyyy-MM-dd").locale("en")
                .addDebitsItem(new SingleDebitOrCreditEntryCommand().glAccountId(debitAccountId).amount(amount))
                .addCreditsItem(new SingleDebitOrCreditEntryCommand().glAccountId(creditAccountId).amount(amount));
        ok(() -> fineractFeignClient.journalEntries().createGLJournalEntry("", request));
    }

    @Then("the trial balance rows of those GL accounts have the amounts {bigdecimal} and {bigdecimal} and their own ids")
    public void verifyTrialBalanceRows(final BigDecimal debitAmount, final BigDecimal creditAmount) {
        final List<Map<String, Object>> rows = testJdbcTemplate.queryForList(
                "SELECT id, account_id, amount FROM m_trial_balance WHERE account_id IN (?, ?)", debitAccountId, creditAccountId);

        assertThat(rows).hasSize(2);
        assertThat(rows).extracting(row -> row.get("id")).doesNotContainNull().doesNotHaveDuplicates();
        assertThat(amountOf(rows, debitAccountId)).isEqualByComparingTo(debitAmount);
        assertThat(amountOf(rows, creditAccountId)).isEqualByComparingTo(creditAmount);
    }

    private BigDecimal amountOf(final List<Map<String, Object>> rows, final Long accountId) {
        return rows.stream().filter(row -> ((Number) row.get("account_id")).longValue() == accountId)
                .map(row -> (BigDecimal) row.get("amount")).findFirst().orElseThrow();
    }

    private Long createAssetAccount() {
        final String accountCode = UUID.randomUUID().toString();
        final PostGLAccountsRequest request = new PostGLAccountsRequest().name(accountCode).glCode(accountCode).type(GLAType.ASSET.value)
                .usage(GLAUsage.DETAIL.value).manualEntriesAllowed(true);
        return ok(() -> fineractFeignClient.generalLedgerAccount().createGLAccount(request, Map.of())).getResourceId();
    }
}
