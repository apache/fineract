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
package org.apache.fineract.portfolio.shareaccounts.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonElement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.accounting.common.AccountingRuleType;
import org.apache.fineract.accounting.journalentry.service.JournalEntryWritePlatformService;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccount;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountRepositoryWrapper;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountTransaction;
import org.apache.fineract.portfolio.shareaccounts.serialization.ShareAccountDataSerializer;
import org.apache.fineract.portfolio.shareproducts.domain.ShareProduct;
import org.apache.fineract.portfolio.shareproducts.domain.ShareProductRepositoryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Regression test for FINERACT-3645: closing a share account and undoing its approval take the shares of the account
 * off the total subscribed shares of the product, so that they can be issued again.
 */
class ShareAccountSubscribedSharesTest {

    private static final Long ACCOUNT_ID = 1L;
    private static final long SHARES_OF_OTHER_ACCOUNTS = 40L;
    private static final LocalDate PURCHASE_DATE = LocalDate.of(2025, 1, 1);

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();
    private final ShareAccountRepositoryWrapper shareAccountRepository = mock(ShareAccountRepositoryWrapper.class);
    private final ShareProductRepositoryWrapper shareProductRepository = mock(ShareProductRepositoryWrapper.class);
    private final JournalEntryWritePlatformService journalEntryService = mock(JournalEntryWritePlatformService.class);
    private final ShareAccountWritePlatformServiceJpaRepositoryImpl service = new ShareAccountWritePlatformServiceJpaRepositoryImpl(
            new ShareAccountDataSerializer(mock(PlatformSecurityContext.class), fromJsonHelper, null, null, null, null, null),
            shareAccountRepository, shareProductRepository, null, null, journalEntryService, null, null,
            mock(PaymentDetailWritePlatformService.class));

    private ShareProduct product;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2025, 3, 1))));
        product = new ShareProduct("Shares", "SH", "Shares", null, new MonetaryCurrency("USD", 2, 0), 1000L, 1000L, BigDecimal.TEN,
                BigDecimal.valueOf(10000), 1L, 1L, 1000L, new HashSet<>(), new HashSet<>(), true, null, null, null, null,
                AccountingRuleType.NONE);
        product.addSubscribedShares(SHARES_OF_OTHER_ACCOUNTS);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void closeReleasesTheSharesOfTheAccount() {
        ShareAccount account = approvedAccount(60L, purchase(60L));
        account.activate(PURCHASE_DATE, null);

        service.closeShareAccount(ACCOUNT_ID,
                command("{\"closedDate\":\"01 March 2025\",\"dateFormat\":\"dd MMMM yyyy\",\"locale\":\"en\"}"));

        assertEquals(SHARES_OF_OTHER_ACCOUNTS, product.getSubscribedShares());
        assertEquals(0L, account.getShareAccountTransactions().stream().mapToLong(ShareAccountSubscribedSharesTest::heldShares).sum());
        verify(shareProductRepository).saveAndFlush(product);
    }

    @Test
    void undoApprovalReleasesTheSharesOfTheAccount() {
        ShareAccount account = approvedAccount(60L, purchase(60L));

        service.undoApproveShareAccount(ACCOUNT_ID, command("{}"));

        assertEquals(SHARES_OF_OTHER_ACCOUNTS, product.getSubscribedShares());
        account.approve(PURCHASE_DATE, null);
        assertEquals(60L, account.getTotalApprovedShares());
        verify(shareProductRepository).saveAndFlush(product);
    }

    @Test
    void undoApprovalIgnoresThePurchaseReplacedByAnEdit() {
        ShareAccountTransaction replaced = purchase(25L);
        replaced.setActive(false);
        ShareAccount account = approvedAccount(60L, replaced, purchase(60L));

        service.undoApproveShareAccount(ACCOUNT_ID, command("{}"));

        assertEquals(SHARES_OF_OTHER_ACCOUNTS, product.getSubscribedShares());
        account.approve(PURCHASE_DATE, null);
        assertEquals(60L, account.getTotalApprovedShares());
    }

    @Test
    void undoApprovalAfterARedemptionReleasesOnlyTheRemainingShares() {
        ShareAccount account = approvedAccount(60L, purchase(60L));
        ShareAccountTransaction redemption = ShareAccountTransaction.createRedeemTransaction(PURCHASE_DATE, 10L, BigDecimal.TEN);
        redemption.setId(7L);
        account.addAdditionalPurchasedShares(redemption);
        product.removeSubscribedShares(10L);

        service.undoApproveShareAccount(ACCOUNT_ID, command("{}"));

        assertEquals(SHARES_OF_OTHER_ACCOUNTS, product.getSubscribedShares());
        assertFalse(redemption.isActive());
        verify(journalEntryService).revertShareAccountJournalEntries(argThat(ids -> ids.contains(7L)), any());
        account.approve(PURCHASE_DATE, null);
        assertEquals(60L, account.getTotalApprovedShares());
    }

    private static long heldShares(ShareAccountTransaction transaction) {
        return transaction.isRedeemTransaction() ? -transaction.getTotalShares() : transaction.getTotalShares();
    }

    private static ShareAccountTransaction purchase(long shares) {
        ShareAccountTransaction purchase = new ShareAccountTransaction(PURCHASE_DATE, shares, BigDecimal.TEN);
        purchase.updateChargeAmount(BigDecimal.ZERO);
        return purchase;
    }

    private ShareAccount approvedAccount(long shares, ShareAccountTransaction... purchases) {
        ShareAccount account = new ShareAccount(mock(Client.class, RETURNS_DEEP_STUBS), product, null, product.getCurrency(), null,
                "000000001", null, shares, new HashSet<>(Set.of(purchases)), true, null, null, null, null, new HashSet<>(), null,
                PURCHASE_DATE, null, null, null, null, null, null, null, null, null, null);
        account.approve(PURCHASE_DATE, null);
        product.addSubscribedShares(shares);
        when(shareAccountRepository.findOneInUserScope(ACCOUNT_ID)).thenReturn(account);
        return account;
    }

    private JsonCommand command(String json) {
        JsonElement parsed = fromJsonHelper.parse(json);
        return JsonCommand.from(json, parsed, fromJsonHelper, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null);
    }
}
