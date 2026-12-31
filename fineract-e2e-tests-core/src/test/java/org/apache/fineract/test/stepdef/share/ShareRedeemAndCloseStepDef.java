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

import io.cucumber.java.en.Then;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.PostAccountsTypeAccountIdRequest;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.stepdef.share.ShareAccountCommandsApi.ShareCountRequest;

/** Steps for a share account that is not active, on which shares cannot be redeemed and which cannot be closed. */
@RequiredArgsConstructor
public class ShareRedeemAndCloseStepDef extends AbstractStepDef {

    private final FineractFeignClient fineractClient;

    @Then("Redeeming {long} shares of the share account linked to the {string} EUR savings account on {string} date is refused with {string}")
    public void redeemIsRefused(long shares, String savingsAccountAlias, String date, String errorCode) {
        Long shareAccountId = testContext().get(ShareAccountStepDef.shareAccountKey(savingsAccountAlias));
        ShareCountRequest request = ShareAccountTransactionStepDef.shareCount(shares, date);
        ShareAccountTransactionStepDef.assertRefused(
                fail(() -> fineractClient.create(ShareAccountCommandsApi.class).redeemShares(shareAccountId, request)), errorCode);
    }

    @Then("Closing the share account linked to the {string} EUR savings account on {string} date is refused with {string}")
    public void closeIsRefused(String savingsAccountAlias, String date, String errorCode) {
        Long shareAccountId = testContext().get(ShareAccountStepDef.shareAccountKey(savingsAccountAlias));
        PostAccountsTypeAccountIdRequest request = ShareAccountTransactionStepDef.closeRequest(date);
        ShareAccountTransactionStepDef.assertRefused(
                fail(() -> fineractClient.shareAccount().handleCommandsShareAccount("share", shareAccountId, request, "close")), errorCode);
    }
}
