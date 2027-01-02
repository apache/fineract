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

import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.AccountChargesRequest;
import org.apache.fineract.client.models.AccountRequest;
import org.apache.fineract.client.models.ChargeCreateRequest;
import org.apache.fineract.client.models.GetAccountsPurchasedShares;
import org.apache.fineract.client.models.PostSavingsAccountsResponse;
import org.apache.fineract.test.data.ChargeCalculationType;
import org.apache.fineract.test.data.ChargeProductAppliesTo;
import org.apache.fineract.test.data.ChargeTimeType;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.stepdef.saving.SavingsAccountStepDef;
import org.apache.fineract.test.support.TestContextKey;
import org.assertj.core.groups.Tuple;

/** Steps for a share application with fees and for the changes that are made to it before it is approved. */
@RequiredArgsConstructor
public class ShareAccountModifyStepDef extends AbstractStepDef {

    private static final String SHARE = "share";
    private static final String EUR = "EUR";
    private static final String LOCALE = "en";

    private final FineractFeignClient fineractClient;

    @When("Admin submits a share application for {long} shares with a purchase fee of {bigdecimal} and an activation fee of {bigdecimal} linked to the {string} EUR savings account on {string} date")
    public void submitShareApplicationWithFees(long shares, BigDecimal purchaseFee, BigDecimal activationFee, String savingsAccountAlias,
            String date) {
        PostSavingsAccountsResponse savingsAccount = testContext()
                .get(SavingsAccountStepDef.namedSavingsAccountCreateKey(EUR, savingsAccountAlias));
        AccountRequest request = new AccountRequest()//
                .clientId(savingsAccount.getClientId())//
                .productId(testContext().get(TestContextKey.SHARE_PRODUCT_ID))//
                .savingsAccountId(savingsAccount.getSavingsId())//
                .submittedDate(date)//
                .applicationDate(date)//
                .requestedShares(shares)//
                .charges(fees(purchaseFee, activationFee))//
                .dateFormat(SavingsAccountStepDef.DATE_FORMAT)//
                .locale(LOCALE);
        Long shareAccountId = ok(() -> fineractClient.shareAccount().createShareAccount(SHARE, request)).getResourceId();
        testContext().set(ShareAccountStepDef.shareAccountKey(savingsAccountAlias), shareAccountId);
    }

    @When("Admin changes only the external id of the share application linked to the {string} EUR savings account")
    public void changeExternalId(String savingsAccountAlias) {
        String externalId = UUID.randomUUID().toString();
        Map<String, Object> response = updateShareApplication(savingsAccountAlias, new AccountRequest().externalId(externalId));
        assertThat(response).containsEntry("changes", Map.of("externalId", externalId));
    }

    @When("Admin changes the share application linked to the {string} EUR savings account to {long} shares")
    public void changeShares(String savingsAccountAlias, long shares) {
        updateShareApplication(savingsAccountAlias, new AccountRequest().requestedShares(shares));
    }

    @When("Admin changes the fees of the share application linked to the {string} EUR savings account to a purchase fee of {bigdecimal} and an activation fee of {bigdecimal}")
    public void changeFees(String savingsAccountAlias, BigDecimal purchaseFee, BigDecimal activationFee) {
        updateShareApplication(savingsAccountAlias, new AccountRequest().charges(fees(purchaseFee, activationFee)));
    }

    @Then("Share account linked to the {string} EUR savings account has the following transaction amounts:")
    public void verifyTransactionAmounts(String savingsAccountAlias, DataTable table) {
        List<Tuple> expected = table.asMaps().stream().map(row -> tuple(row.get("Type"), numberOfShares(row.get("Shares")),
                Double.valueOf(row.get("Amount")), Double.valueOf(row.get("Fee")), Double.valueOf(row.get("Paid")))).toList();
        Long shareAccountId = shareAccountId(savingsAccountAlias);
        assertThat(ok(() -> fineractClient.shareAccount().retrieveOneShareAccount(shareAccountId, SHARE)).getPurchasedShares())
                .extracting(transaction -> transaction.getType().getCode(), GetAccountsPurchasedShares::getNumberOfShares,
                        GetAccountsPurchasedShares::getAmount, GetAccountsPurchasedShares::getChargeAmount,
                        GetAccountsPurchasedShares::getAmountPaid)
                .containsExactlyInAnyOrderElementsOf(expected);
    }

    private Map<String, Object> updateShareApplication(String savingsAccountAlias, AccountRequest request) {
        Long shareAccountId = shareAccountId(savingsAccountAlias);
        return ok(() -> fineractClient.create(ShareAccountCommandsApi.class).updateShareAccount(shareAccountId,
                request.dateFormat(SavingsAccountStepDef.DATE_FORMAT).locale(LOCALE)));
    }

    private List<AccountChargesRequest> fees(BigDecimal purchaseFee, BigDecimal activationFee) {
        return List.of(createFlatFee(ChargeTimeType.SHARE_PURCHASE, purchaseFee),
                createFlatFee(ChargeTimeType.SHARE_ACCOUNT_ACTIVATE, activationFee));
    }

    private AccountChargesRequest createFlatFee(ChargeTimeType chargeTimeType, BigDecimal amount) {
        ChargeCreateRequest request = new ChargeCreateRequest()//
                .name("Share fee " + UUID.randomUUID())//
                .chargeAppliesTo(ChargeProductAppliesTo.SHARES.value)//
                .chargeTimeType(chargeTimeType.value)//
                .chargeCalculationType(ChargeCalculationType.FLAT.value)//
                .amount(amount.doubleValue())//
                .currencyCode(EUR)//
                .active(true)//
                .penalty(false)//
                .locale(LOCALE);
        Long chargeId = ok(() -> fineractClient.charges().createCharge(request)).getResourceId();
        return new AccountChargesRequest().chargeId(chargeId).amount(amount);
    }

    private Long shareAccountId(String savingsAccountAlias) {
        return testContext().get(ShareAccountStepDef.shareAccountKey(savingsAccountAlias));
    }

    /** The payment of an activation fee is not a purchase, so it has no number of shares. */
    private static Integer numberOfShares(String value) {
        return value == null ? null : Integer.valueOf(value);
    }
}
