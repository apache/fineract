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
package org.apache.fineract.test.stepdef.share;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.apache.fineract.client.feign.util.FeignCalls.ok;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.util.Comparator;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.GetAccountsPurchasedShares;
import org.apache.fineract.client.models.PostAccountsRequestedShares;
import org.apache.fineract.client.models.PostAccountsTypeAccountIdRequest;
import org.apache.fineract.test.stepdef.AbstractStepDef;

/**
 * Steps for the approval and rejection of additional shares. Before an additional purchase is made, the last purchase
 * is the one the account was opened with.
 */
@RequiredArgsConstructor
public class ShareAdditionalSharesApprovalStepDef extends AbstractStepDef {

    private static final String SHARE = "share";
    private static final String PURCHASED = "purchasedSharesType.purchased";
    private static final String APPROVE = "approveadditionalshares";
    private static final String REJECT = "rejectadditionalshares";

    private final FineractFeignClient fineractClient;

    @When("Admin approves the last purchase of the share account linked to the {string} EUR savings account as additional shares")
    public void approveLastPurchase(String savingsAccountAlias) {
        handleLastPurchase(savingsAccountAlias, APPROVE);
    }

    @When("Admin rejects the last purchase of the share account linked to the {string} EUR savings account as additional shares")
    public void rejectLastPurchase(String savingsAccountAlias) {
        handleLastPurchase(savingsAccountAlias, REJECT);
    }

    @Then("Approving the last purchase of the share account linked to the {string} EUR savings account as additional shares is refused with {string}")
    public void approveLastPurchaseIsRefused(String savingsAccountAlias, String errorCode) {
        verifyLastPurchaseIsRefused(savingsAccountAlias, APPROVE, errorCode);
    }

    @Then("Rejecting the last purchase of the share account linked to the {string} EUR savings account as additional shares is refused with {string}")
    public void rejectLastPurchaseIsRefused(String savingsAccountAlias, String errorCode) {
        verifyLastPurchaseIsRefused(savingsAccountAlias, REJECT, errorCode);
    }

    private void handleLastPurchase(String savingsAccountAlias, String command) {
        Long shareAccountId = shareAccountId(savingsAccountAlias);
        PostAccountsTypeAccountIdRequest request = lastPurchase(shareAccountId);
        ok(() -> fineractClient.shareAccount().handleCommandsShareAccount(SHARE, shareAccountId, request, command));
    }

    private void verifyLastPurchaseIsRefused(String savingsAccountAlias, String command, String errorCode) {
        Long shareAccountId = shareAccountId(savingsAccountAlias);
        PostAccountsTypeAccountIdRequest request = lastPurchase(shareAccountId);
        ShareAccountTransactionStepDef.assertRefused(
                fail(() -> fineractClient.shareAccount().handleCommandsShareAccount(SHARE, shareAccountId, request, command)), errorCode);
    }

    private PostAccountsTypeAccountIdRequest lastPurchase(Long shareAccountId) {
        Long purchaseId = ok(() -> fineractClient.shareAccount().retrieveOneShareAccount(shareAccountId, SHARE)).getPurchasedShares()
                .stream().filter(transaction -> PURCHASED.equals(transaction.getType().getCode())).map(GetAccountsPurchasedShares::getId)
                .max(Comparator.naturalOrder()).orElseThrow();
        return new PostAccountsTypeAccountIdRequest().requestedShares(Set.of(new PostAccountsRequestedShares().id(purchaseId)));
    }

    private Long shareAccountId(String savingsAccountAlias) {
        return testContext().get(ShareAccountStepDef.shareAccountKey(savingsAccountAlias));
    }
}
