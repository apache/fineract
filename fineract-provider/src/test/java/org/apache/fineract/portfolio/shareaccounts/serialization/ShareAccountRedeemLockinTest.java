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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonElement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccount;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountStatusType;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountTransaction;
import org.apache.fineract.portfolio.shareproducts.domain.ShareProduct;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Lock-in period of 1 month. 100 shares bought on 1 Jan (unlocked from 1 Feb) and 100 bought on 1 Mar (locked until 1
 * Apr). After 100 shares are redeemed on 15 Mar, every unlocked share is gone, so any further redemption before 1 Apr
 * must be refused.
 */
class ShareAccountRedeemLockinTest {

    private static final String LOCKIN_ERROR = "validation.msg.sharesaccount.cannot.be.redeemed.due.to.lockinperiod";

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();
    private final ShareAccountDataSerializer serializer = new ShareAccountDataSerializer(null, fromJsonHelper, null, null, null, null,
            null);

    private ShareAccount account;
    private final Set<ShareAccountTransaction> transactions = new HashSet<>();

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2025, 3, 20))));
        ShareProduct product = mock(ShareProduct.class);
        when(product.deriveMarketPrice(any())).thenReturn(BigDecimal.TEN);
        account = mock(ShareAccount.class);
        when(account.status()).thenReturn(ShareAccountStatusType.ACTIVE.getValue());
        when(account.getShareProduct()).thenReturn(product);
        when(account.getShareAccountTransactions()).thenReturn(transactions);
        when(account.getCharges()).thenReturn(new HashSet<>());
        when(account.getLockinPeriodFrequency()).thenReturn(1);
        when(account.getLockinPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);

        transactions.clear();
        transactions.add(approvedPurchase(LocalDate.of(2025, 1, 1), 100L));
        transactions.add(approvedPurchase(LocalDate.of(2025, 3, 1), 100L));
        transactions.add(ShareAccountTransaction.createRedeemTransaction(LocalDate.of(2025, 3, 15), 100L, BigDecimal.TEN));
        // 200 bought - 100 redeemed
        when(account.getTotalApprovedShares()).thenReturn(100L);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private static ShareAccountTransaction approvedPurchase(LocalDate date, long shares) {
        ShareAccountTransaction purchase = new ShareAccountTransaction(date, shares, BigDecimal.TEN);
        purchase.approve();
        return purchase;
    }

    private JsonCommand redeem(String date, long shares) {
        String json = "{\"requestedDate\":\"" + date + "\",\"requestedShares\":" + shares
                + ",\"dateFormat\":\"dd MMMM yyyy\",\"locale\":\"en\"}";
        JsonElement parsed = fromJsonHelper.parse(json);
        return JsonCommand.from(json, parsed, fromJsonHelper, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null);
    }

    @Test
    void secondRedemptionCannotDipIntoSharesStillInLockin() {
        PlatformApiDataValidationException e = assertThrows(PlatformApiDataValidationException.class,
                () -> serializer.validateAndRedeemShares(redeem("20 March 2025", 50L), account));

        assertEquals(LOCKIN_ERROR, e.getErrors().get(0).getUserMessageGlobalisationCode());
        verify(account, never()).addAdditionalPurchasedShares(any());
    }

    @Test
    void firstRedemptionOfUnlockedSharesIsStillAllowed() {
        transactions.removeIf(ShareAccountTransaction::isRedeemTransaction);
        when(account.getTotalApprovedShares()).thenReturn(200L);

        serializer.validateAndRedeemShares(redeem("20 March 2025", 100L), account);

        verify(account).addAdditionalPurchasedShares(any());
    }

    @Test
    void oldRedemptionIsStillSubtractedFromSharesThatCanBeRedeemed() {
        // 1 Feb redemption is more than one lock-in period before 20 Mar, so the old
        // lock-in-offset path would already subtract it. This guards a fix that only
        // subtracts recent redemptions, or forgets to subtract redemptions at all.
        transactions.clear();
        transactions.add(approvedPurchase(LocalDate.of(2025, 1, 1), 100L));
        transactions.add(approvedPurchase(LocalDate.of(2025, 3, 1), 100L));
        transactions.add(ShareAccountTransaction.createRedeemTransaction(LocalDate.of(2025, 2, 1), 50L, BigDecimal.TEN));
        when(account.getTotalApprovedShares()).thenReturn(150L);

        PlatformApiDataValidationException e = assertThrows(PlatformApiDataValidationException.class,
                () -> serializer.validateAndRedeemShares(redeem("20 March 2025", 100L), account));

        assertEquals(LOCKIN_ERROR, e.getErrors().get(0).getUserMessageGlobalisationCode());
        verify(account, never()).addAdditionalPurchasedShares(any());
    }

    @Test
    void remainingUnlockedSharesAfterOldRedemptionCanStillBeRedeemed() {
        transactions.clear();
        transactions.add(approvedPurchase(LocalDate.of(2025, 1, 1), 100L));
        transactions.add(approvedPurchase(LocalDate.of(2025, 3, 1), 100L));
        transactions.add(ShareAccountTransaction.createRedeemTransaction(LocalDate.of(2025, 2, 1), 50L, BigDecimal.TEN));
        when(account.getTotalApprovedShares()).thenReturn(150L);

        serializer.validateAndRedeemShares(redeem("20 March 2025", 50L), account);

        verify(account).addAdditionalPurchasedShares(any());
    }
}
