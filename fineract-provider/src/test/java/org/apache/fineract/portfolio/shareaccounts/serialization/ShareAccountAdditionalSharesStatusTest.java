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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.gson.JsonElement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.accounts.constants.ShareAccountApiConstants;
import org.apache.fineract.portfolio.shareaccounts.domain.PurchasedSharesStatusType;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccount;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountStatusType;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountTransaction;
import org.apache.fineract.portfolio.shareproducts.domain.ShareProduct;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * Only a share purchase that is still pending may be approved or rejected, and only while the account is active.
 * Anything else is refused, so that the shares of a purchase are never counted twice.
 */
class ShareAccountAdditionalSharesStatusTest {

    private static final String NOT_PENDING = "validation.msg.sharesaccount.requestedShares.is.not.pending.for.approval";
    private static final String NOT_ACTIVE = "validation.msg.sharesaccount.is.not.in.active.state";
    private static final String PENDING_PURCHASES = "validation.msg.sharesaccount.share.account.cannot.be.closed.with.pending.purchases";
    private static final LocalDate DATE = LocalDate.of(2025, 1, 1);

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();
    private final ShareAccountDataSerializer serializer = new ShareAccountDataSerializer(mock(PlatformSecurityContext.class),
            fromJsonHelper, null, null, null, null, null);

    private ShareAccountTransaction submitted;
    private ShareAccountTransaction pending;
    private ShareAccount account;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, DATE)));
        ShareProduct product = mock(ShareProduct.class);
        when(product.getSharesIssued()).thenReturn(10_000L);
        when(product.deriveMarketPrice(any())).thenReturn(BigDecimal.TEN);
        account = new ShareAccount(null, product, null, null, null, "000000001", null, 20L, new HashSet<>(Set.of(purchase(1L, 20L))), true,
                null, null, null, null, new HashSet<>(), null, DATE, null, null, null, null, null, null, null, null, null, null);
        submitted = account.retrievePurchasedShares(1L);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void approvesAPendingPurchaseOnce() {
        activateWithPendingPurchase();

        Map<String, Object> changes = serializer.validateAndApproveAddtionalShares(command(2L), account);

        assertEquals(List.of(2L), changes.get(ShareAccountApiConstants.requestedshares_paramname));
        assertEquals(25L, account.getTotalApprovedShares());

        assertNotPending(assertThrows(PlatformApiDataValidationException.class,
                () -> serializer.validateAndApproveAddtionalShares(command(2L), account)));
        assertEquals(25L, account.getTotalApprovedShares());
    }

    @Test
    void refusesTheSamePurchaseTwiceInOneApproval() {
        activateWithPendingPurchase();

        assertNotPending(assertThrows(PlatformApiDataValidationException.class,
                () -> serializer.validateAndApproveAddtionalShares(command(2L, 2L), account)));
        assertEquals(20L, account.getTotalApprovedShares());
    }

    @Test
    void refusesToApproveAnUnknownPurchase() {
        activateWithPendingPurchase();

        assertNotPending(assertThrows(PlatformApiDataValidationException.class,
                () -> serializer.validateAndApproveAddtionalShares(command(99L), account)));
    }

    @Test
    void rejectsAPendingPurchase() {
        activateWithPendingPurchase();

        serializer.validateAndRejectAddtionalShares(command(2L), account);

        assertEquals(PurchasedSharesStatusType.REJECTED.getValue(), pending.getTransactionStatus());
        assertEquals(20L, account.getTotalApprovedShares());
    }

    @Test
    void refusesToRejectAnApprovedPurchase() {
        activateWithPendingPurchase();

        serializer.validateAndApproveAddtionalShares(command(2L), account);

        assertNotPending(assertThrows(PlatformApiDataValidationException.class,
                () -> serializer.validateAndRejectAddtionalShares(command(2L), account)));
        assertEquals(PurchasedSharesStatusType.APPROVED.getValue(), pending.getTransactionStatus());
    }

    @Test
    void refusesToRejectAnUnknownPurchase() {
        activateWithPendingPurchase();

        assertNotPending(assertThrows(PlatformApiDataValidationException.class,
                () -> serializer.validateAndRejectAddtionalShares(command(99L), account)));
    }

    @Test
    void refusesTheInitialPurchaseBeforeTheAccountIsApproved() {
        assertNotActive(() -> serializer.validateAndApproveAddtionalShares(command(1L), account));
        assertNotActive(() -> serializer.validateAndRejectAddtionalShares(command(1L), account));

        assertEquals(PurchasedSharesStatusType.APPLIED.getValue(), submitted.getTransactionStatus());
    }

    @Test
    void refusesTheInitialPurchaseBeforeTheAccountIsActivated() {
        account.approve(DATE, null);

        assertNotActive(() -> serializer.validateAndApproveAddtionalShares(command(1L), account));
        assertNotActive(() -> serializer.validateAndRejectAddtionalShares(command(1L), account));

        assertEquals(20L, account.getTotalApprovedShares());
    }

    @Test
    void refusesAPendingPurchaseAfterTheAccountIsClosed() {
        activateWithPendingPurchase();
        account.close(DATE, null);

        assertNotActive(() -> serializer.validateAndApproveAddtionalShares(command(2L), account));
        assertNotActive(() -> serializer.validateAndRejectAddtionalShares(command(2L), account));

        assertEquals(PurchasedSharesStatusType.APPLIED.getValue(), pending.getTransactionStatus());
        assertNull(account.getTotalApprovedShares());
    }

    @Test
    void refusesToCloseTheAccountWhileAPurchaseIsPending() {
        activateWithPendingPurchase();

        PlatformApiDataValidationException e = assertThrows(PlatformApiDataValidationException.class,
                () -> serializer.validateAndClose(closeCommand(), account));

        assertEquals(1, e.getErrors().size());
        assertEquals(PENDING_PURCHASES, e.getErrors().get(0).getUserMessageGlobalisationCode());
        assertEquals(ShareAccountStatusType.ACTIVE.getValue(), account.status());
        assertEquals(20L, account.getTotalApprovedShares());
        assertEquals(PurchasedSharesStatusType.APPLIED.getValue(), pending.getTransactionStatus());
    }

    @Test
    void closesTheAccountAfterThePendingPurchaseIsRejected() {
        activateWithPendingPurchase();
        serializer.validateAndRejectAddtionalShares(command(2L), account);

        assertEquals(20L, redeemedByClosing());
        assertEquals(ShareAccountStatusType.CLOSED.getValue(), account.status());
    }

    @Test
    void closesTheAccountAfterThePendingPurchaseIsApproved() {
        activateWithPendingPurchase();
        serializer.validateAndApproveAddtionalShares(command(2L), account);

        assertEquals(25L, redeemedByClosing());
        assertEquals(ShareAccountStatusType.CLOSED.getValue(), account.status());
    }

    private Long redeemedByClosing() {
        Map<String, Object> changes = serializer.validateAndClose(closeCommand(), account);
        return ((ShareAccountTransaction) changes.get(ShareAccountApiConstants.requestedshares_paramname)).getTotalShares();
    }

    private void activateWithPendingPurchase() {
        account.approve(DATE, null);
        account.activate(DATE, null);
        pending = purchase(2L, 5L);
        account.addAdditionalPurchasedShares(pending);
    }

    private static void assertNotActive(Executable call) {
        PlatformApiDataValidationException e = assertThrows(PlatformApiDataValidationException.class, call);
        assertEquals(1, e.getErrors().size());
        assertEquals(NOT_ACTIVE, e.getErrors().get(0).getUserMessageGlobalisationCode());
    }

    private static void assertNotPending(PlatformApiDataValidationException e) {
        assertEquals(1, e.getErrors().size());
        assertEquals(NOT_PENDING, e.getErrors().get(0).getUserMessageGlobalisationCode());
        assertEquals("requestedShares", e.getErrors().get(0).getParameterName());
    }

    private static ShareAccountTransaction purchase(Long id, Long shares) {
        ShareAccountTransaction transaction = new ShareAccountTransaction(DATE, shares, BigDecimal.TEN);
        transaction.setId(id);
        return transaction;
    }

    private JsonCommand closeCommand() {
        return command("""
                {"closedDate": "01 January 2025", "dateFormat": "dd MMMM yyyy", "locale": "en"}""");
    }

    private JsonCommand command(Long... purchaseIds) {
        return command(
                fromJsonHelper.toJson(Map.of("requestedShares", List.of(purchaseIds).stream().map(id -> Map.of("id", id)).toList())));
    }

    private JsonCommand command(String json) {
        JsonElement parsed = fromJsonHelper.parse(json);
        return JsonCommand.from(json, parsed, fromJsonHelper, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null);
    }
}
