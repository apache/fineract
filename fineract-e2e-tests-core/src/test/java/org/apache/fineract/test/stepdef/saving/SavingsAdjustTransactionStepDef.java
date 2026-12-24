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

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.avro.savings.v1.SavingsAccountTransactionAdjustmentDataV1;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.PostSavingsAccountBulkReversalTransactionsRequest;
import org.apache.fineract.client.models.PostSavingsAccountTransactionsResponse;
import org.apache.fineract.test.factory.SavingsAccountRequestFactory;
import org.apache.fineract.test.messaging.EventAssertion;
import org.apache.fineract.test.messaging.event.savings.SavingsAdjustTransactionBusinessEvent;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;

@RequiredArgsConstructor
public class SavingsAdjustTransactionStepDef extends AbstractStepDef {

    private final FineractFeignClient fineractClient;
    private final EventAssertion eventAssertion;

    @When("Admin undoes the last EUR deposit of the savings account")
    public void undoLastDeposit() {
        adjustLastDeposit(new PostSavingsAccountBulkReversalTransactionsRequest(), "undo");
    }

    @When("Admin reverses the last EUR deposit of the savings account")
    public void reverseLastDeposit() {
        adjustLastDeposit(new PostSavingsAccountBulkReversalTransactionsRequest().isBulk("false"), "reverse");
    }

    @When("Admin modifies the last EUR deposit of the savings account to {double} EUR on {string} date")
    public void modifyLastDeposit(double amount, String transactionDate) {
        adjustLastDeposit(new PostSavingsAccountBulkReversalTransactionsRequest().locale(SavingsAccountRequestFactory.DEFAULT_LOCALE)
                .dateFormat(SavingsAccountRequestFactory.DATE_FORMAT).transactionDate(transactionDate)
                .transactionAmount(BigDecimal.valueOf(amount))
                .paymentTypeId(SavingsAccountRequestFactory.DEFAULT_PAYMENT_TYPE_ID.longValue()), "modify");
    }

    @Then("SavingsAdjustTransactionBusinessEvent is raised for the last EUR deposit without a new transaction")
    public void adjustEventIsRaisedWithoutNewTransaction() {
        eventAssertion.assertEvent(SavingsAdjustTransactionBusinessEvent.class, lastDepositId())
                .extractingData(data -> data.getTransactionToAdjust().getReversed()).isEqualTo(true)
                .extractingData(SavingsAccountTransactionAdjustmentDataV1::getNewTransactionDetail).isEqualTo(null);
    }

    @Then("SavingsAdjustTransactionBusinessEvent is raised for the last EUR deposit with a new transaction of {double} EUR")
    public void adjustEventIsRaisedWithNewTransaction(double amount) {
        eventAssertion.assertEvent(SavingsAdjustTransactionBusinessEvent.class, lastDepositId())
                .extractingData(data -> data.getTransactionToAdjust().getReversed()).isEqualTo(true)
                .extractingBigDecimal(data -> data.getNewTransactionDetail().getAmount()).isEqualTo(BigDecimal.valueOf(amount));
    }

    @Then("SavingsAdjustTransactionBusinessEvent is not raised for the last EUR deposit")
    public void adjustEventIsNotRaised() {
        eventAssertion.assertEventNotRaised(SavingsAdjustTransactionBusinessEvent.class, lastDepositId());
    }

    private void adjustLastDeposit(PostSavingsAccountBulkReversalTransactionsRequest request, String command) {
        Long savingsId = lastDeposit().getSavingsId();
        ok(() -> fineractClient.savingsAccountTransactions().adjustSavingsAccountTransaction(savingsId, lastDepositId(), request, command));
    }

    private Long lastDepositId() {
        return lastDeposit().getResourceId();
    }

    private PostSavingsAccountTransactionsResponse lastDeposit() {
        return testContext().get(TestContextKey.EUR_SAVINGS_ACCOUNT_DEPOSIT_RESPONSE);
    }
}
