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
package org.apache.fineract.portfolio.shareaccounts.serialization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccount;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountCharge;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountTransaction;
import org.apache.fineract.portfolio.shareproducts.domain.ShareProduct;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** An update of a share application charges the fees again only when it replaces the purchase. */
class ShareAccountUpdateChargesTest {

    private static final String TENANT = "share-account-update-charges";
    private static final LocalDate DATE = LocalDate.of(2025, 1, 1);
    private static final MonetaryCurrency CURRENCY = new MonetaryCurrency("EUR", 2, null);

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();
    private final ShareAccountDataSerializer serializer = new ShareAccountDataSerializer(null, fromJsonHelper, null, null, null, null,
            null);

    private ShareProduct product;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, TENANT, "Test", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, DATE)));
        MoneyHelper.initializeTenantRoundingMode(TENANT, RoundingMode.HALF_EVEN.ordinal());
        product = mock(ShareProduct.class);
        // Mockito would return 0L for these Long getters, which would fail the maximum check for every request.
        when(product.getMaximumClientShares()).thenReturn(null);
        when(product.getMinimumClientShares()).thenReturn(null);
        when(product.deriveMarketPrice(any())).thenReturn(BigDecimal.TWO);
    }

    @AfterEach
    void tearDown() {
        MoneyHelper.clearCacheForTenant(TENANT);
        ThreadLocalContextUtil.reset();
    }

    @Test
    void updateOfAnotherFieldDoesNotChargeTheFlatFeesAgain() {
        ShareAccount account = applicationWithFees(ChargeCalculationType.FLAT, "5");

        serializer.validateAndUpdate(command("{\"externalId\":\"ext-1\"}"), account);

        assertPurchase(account, "205", "5");
        assertActivationFees(account, "10");
    }

    @Test
    void updateOfAnotherFieldDoesNotChargeAPercentageFeeAgain() {
        ShareAccount account = applicationWithFees(ChargeCalculationType.PERCENT_OF_AMOUNT, "10");

        serializer.validateAndUpdate(command("{\"externalId\":\"ext-1\"}"), account);

        assertPurchase(account, "220", "20");
        assertActivationFees(account, "10");
    }

    @Test
    void updateOfTheSharesChargesTheFeesOnTheNewPurchase() {
        ShareAccount account = applicationWithFees(ChargeCalculationType.PERCENT_OF_AMOUNT, "10");

        serializer.validateAndUpdate(command("{\"requestedShares\":200}"), account);

        assertPurchase(account, "440", "40");
        assertActivationFees(account, "10");
    }

    /** An application for 100 shares at a price of 2, as it is stored after it was submitted. */
    private ShareAccount applicationWithFees(ChargeCalculationType purchaseFeeType, String purchaseFee) {
        ShareAccountCharge purchaseCharge = charge(ChargeTimeType.SHARE_PURCHASE, purchaseFeeType, purchaseFee);
        ShareAccountCharge activationCharge = charge(ChargeTimeType.SHAREACCOUNT_ACTIVATION, ChargeCalculationType.FLAT, "10");
        ShareAccountTransaction purchase = new ShareAccountTransaction(DATE, 100L, BigDecimal.TWO);
        purchase.setId(1L);
        purchase.updateChargeAmount(purchaseCharge.deriveChargeAmount(purchase.amount(), CURRENCY));
        activationCharge.deriveChargeAmount(BigDecimal.ZERO, CURRENCY);
        ShareAccountTransaction activation = ShareAccountTransaction.createChargeTransaction(DATE, activationCharge);
        activation.setId(2L);
        return new ShareAccount(null, product, null, CURRENCY, null, "000000001", null, 100L, new HashSet<>(Set.of(purchase, activation)),
                true, null, null, null, null, new HashSet<>(Set.of(purchaseCharge, activationCharge)), null, DATE, null, null, null, null,
                null, null, null, null, null, null);
    }

    private static ShareAccountCharge charge(ChargeTimeType time, ChargeCalculationType calculation, String amount) {
        Charge charge = mock(Charge.class);
        when(charge.getChargeTimeType()).thenReturn(time.getValue());
        when(charge.getChargeCalculation()).thenReturn(calculation.getValue());
        return ShareAccountCharge.createNewWithoutShareAccount(charge, new BigDecimal(amount), null, null, true);
    }

    private JsonCommand command(String json) {
        return JsonCommand.from(json, fromJsonHelper.parse(json), fromJsonHelper, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null);
    }

    private static void assertPurchase(ShareAccount account, String amount, String fee) {
        assertThat(account.getPendingForApprovalSharePurchaseTransactions()).singleElement().satisfies(purchase -> {
            assertThat(purchase.amount()).isEqualByComparingTo(amount);
            assertThat(purchase.chargeAmount()).isEqualByComparingTo(fee);
        });
    }

    private static void assertActivationFees(ShareAccount account, String... amounts) {
        assertThat(account.getChargeTransactions()).extracting(ShareAccountTransaction::amount)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactlyElementsOf(List.of(amounts).stream().map(BigDecimal::new).toList());
    }
}
