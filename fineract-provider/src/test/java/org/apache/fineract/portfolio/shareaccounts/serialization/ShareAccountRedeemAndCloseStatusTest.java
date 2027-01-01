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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccount;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountStatusType;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountTransaction;
import org.apache.fineract.portfolio.shareproducts.domain.ShareProduct;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

/** Shares can be redeemed, and a share account closed, only while the account is ACTIVE. */
class ShareAccountRedeemAndCloseStatusTest {

    private static final String NOT_ACTIVE = "validation.msg.sharesaccount.is.not.in.active.state";
    private static final LocalDate DATE = LocalDate.of(2025, 1, 1);

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();
    private final ShareAccountDataSerializer serializer = new ShareAccountDataSerializer(mock(PlatformSecurityContext.class),
            fromJsonHelper, null, null, null, null, null);

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, DATE)));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @ParameterizedTest
    @EnumSource(value = ShareAccountStatusType.class, names = { "SUBMITTED_AND_PENDING_APPROVAL", "APPROVED", "REJECTED", "CLOSED" })
    void redeemIsRefusedUnlessAccountIsActive(ShareAccountStatusType status) {
        ShareAccount account = accountIn(status);

        assertNotActive(
                assertThrows(PlatformApiDataValidationException.class, () -> serializer.validateAndRedeemShares(redeemCommand(), account)));
        verify(account, never()).addAdditionalPurchasedShares(any());
    }

    @Test
    void redeemOnActiveAccountIsAllowed() {
        ShareAccount account = accountIn(ShareAccountStatusType.ACTIVE);

        serializer.validateAndRedeemShares(redeemCommand(), account);

        verify(account).addAdditionalPurchasedShares(any());
    }

    @ParameterizedTest
    @EnumSource(value = ShareAccountStatusType.class, names = { "SUBMITTED_AND_PENDING_APPROVAL", "APPROVED", "REJECTED", "CLOSED" })
    void closeIsRefusedUnlessAccountIsActive(ShareAccountStatusType status) {
        ShareAccount account = accountIn(status);

        assertNotActive(assertThrows(PlatformApiDataValidationException.class, () -> serializer.validateAndClose(closeCommand(), account)));
        verify(account, never()).close(any(), any());
    }

    @Test
    void closeOfActiveAccountIsAllowed() {
        ShareAccount account = accountIn(ShareAccountStatusType.ACTIVE);

        serializer.validateAndClose(closeCommand(), account);

        verify(account).close(any(), any());
    }

    @Test
    void closeRedeemsAtThePriceOfTheClosingDate() {
        LocalDate today = DATE.plusDays(14);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, today)));
        ShareAccount account = accountIn(ShareAccountStatusType.ACTIVE);
        when(account.getShareProduct().deriveMarketPrice(today)).thenReturn(BigDecimal.valueOf(50));

        serializer.validateAndClose(closeCommand(), account);

        ArgumentCaptor<ShareAccountTransaction> redemption = ArgumentCaptor.forClass(ShareAccountTransaction.class);
        verify(account).addAdditionalPurchasedShares(redemption.capture());
        assertEquals(DATE, redemption.getValue().getPurchasedDate());
        assertEquals(BigDecimal.TEN, redemption.getValue().getPurchasePrice());
    }

    private static ShareAccount accountIn(ShareAccountStatusType status) {
        ShareProduct product = mock(ShareProduct.class);
        when(product.deriveMarketPrice(any())).thenReturn(BigDecimal.TEN);
        ShareAccount account = mock(ShareAccount.class);
        when(account.status()).thenReturn(status.getValue());
        when(account.getShareProduct()).thenReturn(product);
        when(account.getTotalApprovedShares()).thenReturn(20L);
        when(account.getLockinPeriodFrequency()).thenReturn(null);
        when(account.getLockinPeriodFrequencyType()).thenReturn(null);
        when(account.getShareAccountTransactions()).thenReturn(new HashSet<>());
        when(account.getCharges()).thenReturn(new HashSet<>());
        return account;
    }

    private static void assertNotActive(PlatformApiDataValidationException e) {
        assertEquals(1, e.getErrors().size());
        assertEquals(NOT_ACTIVE, e.getErrors().get(0).getUserMessageGlobalisationCode());
    }

    private JsonCommand redeemCommand() {
        return command("""
                {"requestedDate": "01 January 2025", "requestedShares": 5, "dateFormat": "dd MMMM yyyy", "locale": "en"}""");
    }

    private JsonCommand closeCommand() {
        return command("""
                {"closedDate": "01 January 2025", "dateFormat": "dd MMMM yyyy", "locale": "en"}""");
    }

    private JsonCommand command(String json) {
        return JsonCommand.from(json, fromJsonHelper.parse(json), fromJsonHelper, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null);
    }
}
