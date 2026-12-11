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
package org.apache.fineract.integrationtests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.accounting.journalentry.service.AccountingProcessorHelper;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.AccountRequest;
import org.apache.fineract.client.models.GetAccountsPurchasedShares;
import org.apache.fineract.client.models.GetAccountsPurchasedSharesPaymentDetailData;
import org.apache.fineract.client.models.JournalEntryTransactionItem;
import org.apache.fineract.client.models.PaymentTypeCreateRequest;
import org.apache.fineract.client.models.PostAccountsTypeAccountIdRequest;
import org.apache.fineract.client.models.PostProductsPaymentChannelToFundSourceMappings;
import org.apache.fineract.client.models.PostProductsTypeRequest;
import org.apache.fineract.client.models.PostSavingsProductsRequest;
import org.apache.fineract.client.models.PutAccountsTypeAccountIdRequest;
import org.apache.fineract.client.models.PutProductsTypeProductIdRequest;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignShareAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.ShareAccountCommandsApi.ShareCountRequest;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestData;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.accounting.Account;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Share applications, purchases and redemptions accept payment detail, and a share product's payment channel to fund
 * source mappings route the share reference entry to the payment type specific GL account.
 */
public class ShareAccountPaymentDetailTest extends FeignSavingsTestBase {

    private static final String DATE = "01 January 2026";
    private static final String PURCHASED = "purchasedSharesType.purchased";
    private static final String REDEEMED = "purchasedSharesType.redeemed";
    private static final String APPLIED = "purchasedSharesStatusType.applied";

    private FeignShareAccountHelper shareAccountHelper;

    // the client, GL accounts, payment types and products are shared; each test makes its own savings and share
    // accounts
    private Long clientId;
    private Account shareReference;
    private Account fundSource;
    private Long mappedPaymentTypeId;
    private Long unmappedPaymentTypeId;
    private Long savingsProductId;
    private Long mappedShareProductId;
    private Long unmappedShareProductId;

    @BeforeAll
    public void setupShareFixture() {
        shareAccountHelper = new FeignShareAccountHelper(FineractFeignClientHelper.getFineractFeignClient());
        clientId = createClient();
        shareReference = accountHelper.createAssetAccount("Share Reference " + Utils.uniqueRandomStringGenerator("", 8));
        fundSource = accountHelper.createAssetAccount("Bank " + Utils.uniqueRandomStringGenerator("", 8));
        mappedPaymentTypeId = createPaymentType(false);
        unmappedPaymentTypeId = createPaymentType(true);
    }

    @Test
    public void purchaseWithPaymentDetail_persistsAndReadsBackPaymentDetail() {
        runAt(DATE, () -> {
            Long shareAccountId = createActiveShareAccount(unmappedShareProduct());

            GetAccountsPurchasedShares purchase = purchase(shareAccountId,
                    sharesRequest(5L).paymentTypeId(mappedPaymentTypeId).accountNumber("ACC-2105").checkNumber("CHK-2105")
                            .routingCode("RT-2105").receiptNumber("RC-2105").bankNumber("BNK-2105"));

            GetAccountsPurchasedSharesPaymentDetailData paymentDetail = purchase.getPaymentDetailData();
            assertNotNull(paymentDetail);
            assertEquals(mappedPaymentTypeId, paymentDetail.getPaymentType().getId());
            assertEquals("ACC-2105", paymentDetail.getAccountNumber());
            assertEquals("CHK-2105", paymentDetail.getCheckNumber());
            assertEquals("RT-2105", paymentDetail.getRoutingCode());
            assertEquals("RC-2105", paymentDetail.getReceiptNumber());
            assertEquals("BNK-2105", paymentDetail.getBankNumber());
        });
    }

    @Test
    public void purchaseWithoutPaymentDetail_remainsCompatible() {
        runAt(DATE, () -> {
            Long shareAccountId = createActiveShareAccount(mappedShareProduct());

            GetAccountsPurchasedShares purchase = purchase(shareAccountId, sharesRequest(5L));

            assertNull(purchase.getPaymentDetailData());
            assertCashSideHits(purchase.getId(), shareReference, JournalEntryType.DEBIT);
        });
    }

    @Test
    public void purchaseWithMappedPaymentType_debitsFundSourceAccount() {
        runAt(DATE, () -> {
            Long shareAccountId = createActiveShareAccount(mappedShareProduct());

            GetAccountsPurchasedShares purchase = purchase(shareAccountId, sharesRequest(5L).paymentTypeId(mappedPaymentTypeId));

            assertCashSideHits(purchase.getId(), fundSource, JournalEntryType.DEBIT);
        });
    }

    @Test
    public void purchaseWithUnmappedPaymentType_debitsShareReferenceAccount() {
        runAt(DATE, () -> {
            Long shareAccountId = createActiveShareAccount(mappedShareProduct());

            GetAccountsPurchasedShares purchase = purchase(shareAccountId, sharesRequest(5L).paymentTypeId(unmappedPaymentTypeId));

            assertCashSideHits(purchase.getId(), shareReference, JournalEntryType.DEBIT);
        });
    }

    @Test
    public void redeemWithMappedPaymentType_creditsFundSourceAccount() {
        runAt(DATE, () -> {
            Long shareAccountId = createActiveShareAccount(mappedShareProduct());

            shareAccountHelper.redeemShares(shareAccountId,
                    sharesRequest(5L).paymentTypeId(mappedPaymentTypeId).receiptNumber("RC-REDEEM"));
            GetAccountsPurchasedShares redemption = latestTransaction(shareAccountId, REDEEMED);

            assertEquals("RC-REDEEM", redemption.getPaymentDetailData().getReceiptNumber());
            assertCashSideHits(redemption.getId(), fundSource, JournalEntryType.CREDIT);
        });
    }

    @Test
    public void paymentDetailWithoutPaymentType_isRejected() {
        runAt(DATE, () -> {
            Long shareAccountId = createActiveShareAccount(unmappedShareProduct());

            CallFailedRuntimeException exception = assertThrows(CallFailedRuntimeException.class,
                    () -> shareAccountHelper.applyAdditionalShares(shareAccountId, sharesRequest(5L).accountNumber("ACC-2105")));

            assertEquals(400, exception.getStatus());
            assertTrue(exception.getMessage().contains("paymentTypeId"));
        });
    }

    @Test
    public void approveOrRejectAdditionalSharesWithPaymentDetail_isRejected() {
        runAt(DATE, () -> {
            Long shareAccountId = createActiveShareAccount(unmappedShareProduct());
            shareAccountHelper.applyAdditionalShares(shareAccountId, sharesRequest(5L));
            Set<Long> applications = Set.of(latestTransaction(shareAccountId, PURCHASED).getId());
            CallFailedRuntimeException approve = assertThrows(CallFailedRuntimeException.class,
                    () -> shareAccountHelper.approveAdditionalShares(shareAccountId,
                            FeignShareAccountHelper.additionalSharesRequest(applications).paymentTypeId(mappedPaymentTypeId)));
            assertEquals(400, approve.getStatus());
            assertTrue(approve.getMessage().contains("paymentTypeId"));
            CallFailedRuntimeException reject = assertThrows(CallFailedRuntimeException.class,
                    () -> shareAccountHelper.rejectAdditionalShares(shareAccountId,
                            FeignShareAccountHelper.additionalSharesRequest(applications).paymentTypeId(mappedPaymentTypeId)));
            assertEquals(400, reject.getStatus());
            assertTrue(reject.getMessage().contains("paymentTypeId"));
        });
    }

    @Test
    public void applicationWithMappedPaymentType_debitsFundSourceAccount() {
        runAt(DATE, () -> {
            Long shareAccountId = shareAccountHelper.applyShareAccount(
                    shareAccountRequest(mappedShareProduct()).paymentTypeId(mappedPaymentTypeId).receiptNumber("RC-APPLY"));
            shareAccountHelper.approve(shareAccountId, DATE, "approved", SavingsTestData.DATETIME_PATTERN, "en");

            GetAccountsPurchasedShares application = latestTransaction(shareAccountId, PURCHASED);

            assertEquals("RC-APPLY", application.getPaymentDetailData().getReceiptNumber());
            assertCashSideHits(application.getId(), fundSource, JournalEntryType.DEBIT);
        });
    }

    @Test
    public void rejectedApplicationWithMappedPaymentType_creditsFundSourceAccount() {
        runAt(DATE, () -> {
            Long shareAccountId = shareAccountHelper
                    .applyShareAccount(shareAccountRequest(mappedShareProduct()).paymentTypeId(mappedPaymentTypeId));
            shareAccountHelper.reject(shareAccountId, null);
            GetAccountsPurchasedShares application = latestTransaction(shareAccountId, PURCHASED);

            assertCashSideHits(application.getId(), fundSource, JournalEntryType.CREDIT);
        });

    }

    @Test
    public void modifiedApplication_keepsPaymentDetail() {
        runAt(DATE, () -> {
            Long shareAccountId = shareAccountHelper.applyShareAccount(
                    shareAccountRequest(mappedShareProduct()).paymentTypeId(mappedPaymentTypeId).receiptNumber("RC-APPLY"));
            GetAccountsPurchasedShares application = latestTransaction(shareAccountId, PURCHASED);
            shareAccountHelper.update(shareAccountId, new PutAccountsTypeAccountIdRequest().requestedShares(25));
            GetAccountsPurchasedShares newApplication = latestTransaction(shareAccountId, PURCHASED);
            assertNotEquals(application.getId(), newApplication.getId());
            assertEquals("RC-APPLY", newApplication.getPaymentDetailData().getReceiptNumber());
            assertCashSideHits(newApplication.getId(), fundSource, JournalEntryType.DEBIT);
        });
    }

    @Test
    public void fundSourceMappingWithoutFundSourceAccount_isRejected() {
        PostProductsTypeRequest request = shareProductRequest().paymentChannelToFundSourceMappings(
                Set.of(new PostProductsPaymentChannelToFundSourceMappings().paymentTypeId(mappedPaymentTypeId)));

        CallFailedRuntimeException exception = assertThrows(CallFailedRuntimeException.class,
                () -> shareAccountHelper.createShareProduct(request));

        assertEquals(400, exception.getStatus());
        assertTrue(exception.getMessage().contains("fundSourceAccountId"));
    }

    @Test
    public void updateAddsMapping() {
        runAt(DATE, () -> {
            Long shareProductId = createShareProduct(false);
            updateMappings(shareProductId, Set.of(mapping(mappedPaymentTypeId, fundSource)));
            Long shareAccountId = createActiveShareAccount(shareProductId);

            GetAccountsPurchasedShares purchase = purchase(shareAccountId, sharesRequest(5L).paymentTypeId(mappedPaymentTypeId));

            assertCashSideHits(purchase.getId(), fundSource, JournalEntryType.DEBIT);
        });
    }

    @Test
    public void updateChangesMapping() {
        runAt(DATE, () -> {
            Account newFundSource = accountHelper.createAssetAccount("Bank " + Utils.uniqueRandomStringGenerator("", 8));
            Long shareProductId = createShareProduct(true);
            updateMappings(shareProductId, Set.of(mapping(mappedPaymentTypeId, newFundSource)));
            Long shareAccountId = createActiveShareAccount(shareProductId);

            GetAccountsPurchasedShares purchase = purchase(shareAccountId, sharesRequest(5L).paymentTypeId(mappedPaymentTypeId));

            assertCashSideHits(purchase.getId(), newFundSource, JournalEntryType.DEBIT, fundSource, shareReference);
        });
    }

    @Test
    public void updateRemovesMapping() {
        runAt(DATE, () -> {
            Long shareProductId = createShareProduct(true);
            updateMappings(shareProductId, Set.of());
            Long shareAccountId = createActiveShareAccount(shareProductId);

            GetAccountsPurchasedShares purchase = purchase(shareAccountId, sharesRequest(5L).paymentTypeId(mappedPaymentTypeId));

            assertCashSideHits(purchase.getId(), shareReference, JournalEntryType.DEBIT);
        });
    }

    @Test
    public void duplicatePaymentTypeMapping_isRejected() {
        Account otherFundSource = accountHelper.createAssetAccount("Bank " + Utils.uniqueRandomStringGenerator("", 8));
        Set<PostProductsPaymentChannelToFundSourceMappings> duplicates = Set.of(mapping(mappedPaymentTypeId, fundSource),
                mapping(mappedPaymentTypeId, otherFundSource));

        CallFailedRuntimeException create = assertThrows(CallFailedRuntimeException.class,
                () -> shareAccountHelper.createShareProduct(shareProductRequest().paymentChannelToFundSourceMappings(duplicates)));
        assertEquals(400, create.getStatus());
        assertTrue(create.getMessage().contains("duplicate.paymentType"));

        Long shareProductId = mappedShareProduct();
        CallFailedRuntimeException update = assertThrows(CallFailedRuntimeException.class,
                () -> updateMappings(shareProductId, duplicates));
        assertEquals(400, update.getStatus());
        assertTrue(update.getMessage().contains("duplicate.paymentType"));
    }

    @Test
    public void mappingOnNonCashBasedProduct_isRejected() {
        Set<PostProductsPaymentChannelToFundSourceMappings> mappings = Set.of(mapping(mappedPaymentTypeId, fundSource));

        CallFailedRuntimeException create = assertThrows(CallFailedRuntimeException.class, () -> shareAccountHelper
                .createShareProduct(nonCashBasedShareProductRequest().paymentChannelToFundSourceMappings(mappings)));
        assertEquals(400, create.getStatus());
        assertTrue(create.getMessage().contains("not.supported.for.non.cash.based.accounting"));

        Long shareProductId = shareAccountHelper.createShareProduct(nonCashBasedShareProductRequest());
        CallFailedRuntimeException update = assertThrows(CallFailedRuntimeException.class, () -> updateMappings(shareProductId, mappings));
        assertEquals(400, update.getStatus());
        assertTrue(update.getMessage().contains("not.supported.for.non.cash.based.accounting"));
    }

    @Test
    public void closeWithMappedPaymentType_creditsFundSourceAccount() {
        runAt(DATE, () -> {
            Long shareAccountId = createActiveShareAccount(mappedShareProduct());

            shareAccountHelper.close(shareAccountId,
                    new PostAccountsTypeAccountIdRequest().closedDate(DATE).dateFormat(SavingsTestData.DATETIME_PATTERN).locale("en")
                            .paymentTypeId(mappedPaymentTypeId).receiptNumber("RC-CLOSE"));
            GetAccountsPurchasedShares redemption = latestTransaction(shareAccountId, REDEEMED);

            assertEquals("RC-CLOSE", redemption.getPaymentDetailData().getReceiptNumber());
            assertCashSideHits(redemption.getId(), fundSource, JournalEntryType.CREDIT);
        });
    }

    private GetAccountsPurchasedShares purchase(Long shareAccountId, ShareCountRequest request) {
        shareAccountHelper.applyAdditionalShares(shareAccountId, request);
        GetAccountsPurchasedShares pending = latestTransaction(shareAccountId, PURCHASED);
        assertEquals(APPLIED, pending.getStatus().getCode());
        shareAccountHelper.approveAdditionalShares(shareAccountId, pending.getId());
        return latestTransaction(shareAccountId, PURCHASED);
    }

    private GetAccountsPurchasedShares latestTransaction(Long shareAccountId, String typeCode) {
        return shareAccountHelper.getShareAccount(shareAccountId).getPurchasedShares().stream()
                .filter(t -> typeCode.equals(t.getType().getCode())).max((a, b) -> Long.compare(a.getId(), b.getId())).orElseThrow();
    }

    /** The cash side of a share transaction posts to the share reference account or a payment type specific one. */
    // Identity on purpose: the other one of the two fixture accounts
    @SuppressWarnings("ReferenceEquality")
    private void assertCashSideHits(Long transactionId, Account expected, JournalEntryType entryType) {
        assertCashSideHits(transactionId, expected, entryType, expected == shareReference ? fundSource : shareReference);
    }

    private void assertCashSideHits(Long transactionId, Account expected, JournalEntryType entryType, Account... others) {
        List<JournalEntryTransactionItem> entries = journalEntryHelper
                .getJournalEntriesByTransactionId(AccountingProcessorHelper.SHARE_TRANSACTION_IDENTIFIER + transactionId).getPageItems();
        assertTrue(entries.stream().anyMatch(e -> isFor(e, expected) && entryType.getCode().equals(e.getEntryType().getCode())),
                "expected a " + entryType + " on GL account " + expected.getAccountID());
        for (Account other : others) {
            assertTrue(entries.stream().noneMatch(e -> isFor(e, other)), "unexpected entry on GL account " + other.getAccountID());
        }
    }

    private static boolean isFor(JournalEntryTransactionItem entry, Account account) {
        return entry.getGlAccountId().equals(SavingsRequestBuilders.accountId(account));
    }

    private ShareCountRequest sharesRequest(long shares) {
        return new ShareCountRequest().requestedDate(DATE).dateFormat(SavingsTestData.DATETIME_PATTERN).locale("en")
                .requestedShares(shares);
    }

    private Long createActiveShareAccount(Long shareProductId) {
        Long shareAccountId = shareAccountHelper.applyShareAccount(shareAccountRequest(shareProductId));
        shareAccountHelper.approve(shareAccountId, DATE, "approved", SavingsTestData.DATETIME_PATTERN, "en");
        shareAccountHelper.activate(shareAccountId, DATE, SavingsTestData.DATETIME_PATTERN, "en");
        return shareAccountId;
    }

    /** A share application for 20 shares with the mandatory fields filled in; callers add what their test is about. */
    private AccountRequest shareAccountRequest(Long shareProductId) {
        Long savingsAccountId = createApproveActivateSavings(clientId, sharedSavingsProductId(), DATE);

        return new AccountRequest().clientId(clientId).productId(shareProductId).savingsAccountId(savingsAccountId).requestedShares(20L)
                .submittedDate(DATE).applicationDate(DATE).dateFormat(SavingsTestData.DATETIME_PATTERN).locale("en");
    }

    private Long sharedSavingsProductId() {
        if (savingsProductId != null) {
            return savingsProductId;
        }
        savingsProductId = savingsProductHelper.createSavingsProduct(new PostSavingsProductsRequest()//
                .locale(SavingsTestData.LOCALE)//
                .name(Utils.uniqueRandomStringGenerator("SAVINGS_", 6))//
                .shortName(Utils.uniqueRandomStringGenerator("", 4))//
                .currencyCode("USD")//
                .digitsAfterDecimal(2)//
                .inMultiplesOf(0)//
                .nominalAnnualInterestRate(0.0)//
                .accountingRule(SavingsTestData.AccountingRule.NONE)//
                .interestCalculationDaysInYearType(SavingsTestData.InterestCalculationDaysInYearType.DAYS_365)//
                .interestCompoundingPeriodType(SavingsTestData.InterestCompoundingPeriodType.DAILY)//
                .interestCalculationType(SavingsTestData.InterestCalculationType.AVERAGE_DAILY_BALANCE)//
                .interestPostingPeriodType(SavingsTestData.InterestPostingPeriodType.DAILY)).getResourceId();
        return savingsProductId;
    }

    /** A share product with the fund source mapping of the mapped payment type. The tests do not change it. */
    private Long mappedShareProduct() {
        if (mappedShareProductId == null) {
            mappedShareProductId = createShareProduct(true);
        }
        return mappedShareProductId;
    }

    /** A share product without fund source mappings. The tests do not change it. */
    private Long unmappedShareProduct() {
        if (unmappedShareProductId == null) {
            unmappedShareProductId = createShareProduct(false);
        }
        return unmappedShareProductId;
    }

    private Long createShareProduct(boolean withFundSourceMapping) {
        PostProductsTypeRequest request = shareProductRequest();
        if (withFundSourceMapping) {
            request.paymentChannelToFundSourceMappings(Set.of(mapping(mappedPaymentTypeId, fundSource)));
        }
        return shareAccountHelper.createShareProduct(request);
    }

    private static PostProductsPaymentChannelToFundSourceMappings mapping(Long paymentTypeId, Account fundSourceAccount) {
        return new PostProductsPaymentChannelToFundSourceMappings().paymentTypeId(paymentTypeId)
                .fundSourceAccountId(SavingsRequestBuilders.accountId(fundSourceAccount));
    }

    private void updateMappings(Long shareProductId, Set<PostProductsPaymentChannelToFundSourceMappings> mappings) {
        shareAccountHelper.updateShareProduct(shareProductId,
                new PutProductsTypeProductIdRequest().locale("en").paymentChannelToFundSourceMappings(mappings));
    }

    private PostProductsTypeRequest nonCashBasedShareProductRequest() {
        return shareProductRequest().accountingRule(SavingsTestData.AccountingRule.NONE);
    }

    private PostProductsTypeRequest shareProductRequest() {
        String suffix = Utils.uniqueRandomStringGenerator("", 8);
        Account shareSuspense = accountHelper.createLiabilityAccount("Share Suspense " + suffix);
        Account shareEquity = accountHelper.createEquityAccount("Share Equity " + suffix);
        Account feeIncome = accountHelper.createIncomeAccount("Share Fee Income " + suffix);

        return new PostProductsTypeRequest()//
                .name(Utils.uniqueRandomStringGenerator("SHARE_PRODUCT_", 6))//
                .shortName(Utils.uniqueRandomStringGenerator("", 4))//
                .description("Share payment detail test")//
                .currencyCode("USD")//
                .locale("en")//
                .digitsAfterDecimal(2)//
                .inMultiplesOf(0)//
                .totalShares(10000)//
                .sharesIssued(10000)//
                .unitPrice(10)//
                .minimumShares(1)//
                .nominalShares(20)//
                .maximumShares(1000)//
                .allowDividendCalculationForInactiveClients(true)//
                .accountingRule(SavingsTestData.AccountingRule.CASH_BASED)//
                .shareReferenceId(SavingsRequestBuilders.accountId(shareReference))//
                .shareSuspenseId(SavingsRequestBuilders.accountId(shareSuspense))//
                .shareEquityId(SavingsRequestBuilders.accountId(shareEquity))//
                .incomeFromFeeAccountId(SavingsRequestBuilders.accountId(feeIncome));
    }

    private Long createPaymentType(boolean isCashPayment) {
        return paymentTypeHelper.createPaymentType(new PaymentTypeCreateRequest().name(Utils.uniqueRandomStringGenerator("P_T", 5))
                .description("Share payment detail test").isCashPayment(isCashPayment).position(1L)).getResourceId();
    }
}
