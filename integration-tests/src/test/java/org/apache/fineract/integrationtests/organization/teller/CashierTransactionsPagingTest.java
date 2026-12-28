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
package org.apache.fineract.integrationtests.organization.teller;

import static org.apache.fineract.integrationtests.client.feign.helpers.FeignRoleHelper.SUPER_USER_ROLE_ID;
import static org.apache.fineract.integrationtests.client.feign.helpers.FeignTellerHelper.ALLOCATION_CURRENCY;
import static org.apache.fineract.integrationtests.client.feign.helpers.FeignTellerHelper.allocateCashRequest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.accounting.common.AccountingConstants.FinancialActivity;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.CashierTransactionData;
import org.apache.fineract.client.models.PaymentTypeCreateRequest;
import org.apache.fineract.client.models.PostSavingsAccountTransactionsRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignChargesHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignFinancialActivityAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsLifecycleExtension;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsProductHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsTransactionHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignStaffHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignTellerHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignTransactionHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignUserHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ChargeRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * The transactions of a cashier come from four tables, and a client reads them one page at a time. The pages together
 * must contain each transaction one time, in the order of creation.
 */
@ExtendWith(FeignSavingsLifecycleExtension.class)
public class CashierTransactionsPagingTest extends FeignLoanTestBase {

    private static final String TRANSACTION_DATE = "01 March 2023";
    private static final String CASHIER_PASSWORD = "A1b2c3d4e5f$";
    private static final int ROUNDS = 7;
    private static final int PAGE_SIZE = 5;

    /**
     * The endpoint gives the account or the client as the entity, and an empty entity type for an allocation of cash.
     */
    private record CashMovement(String entityType, Long transactionId) {
    }

    private final List<Long> createdFinancialActivityAccountIds = new ArrayList<>();

    /** An allocation of cash posts journal entries between the accounts of these two financial activities. */
    @BeforeAll
    public void createMissingCashMappings() {
        final FeignFinancialActivityAccountHelper mappings = new FeignFinancialActivityAccountHelper(fineractClient());
        for (FinancialActivity activity : List.of(FinancialActivity.CASH_AT_MAINVAULT, FinancialActivity.CASH_AT_TELLER)) {
            mappings.createAssetAccountMappingIfAbsent(activity.getValue(), accountHelper)
                    .ifPresent(createdFinancialActivityAccountIds::add);
        }
    }

    @AfterAll
    public void deleteCreatedCashMappings() {
        createdFinancialActivityAccountIds.forEach(new FeignFinancialActivityAccountHelper(fineractClient())::deleteMapping);
    }

    @Test
    public void pagesContainEachTransactionOnceInOrderOfCreation() {
        final FeignTellerHelper tellerHelper = new FeignTellerHelper(fineractClient());
        final Long staffId = new FeignStaffHelper(fineractClient()).createStaff().getResourceId();
        final Long tellerId = tellerHelper.createTeller().getResourceId();
        final Long cashierId = tellerHelper.createCashier(tellerId, staffId);

        final Long clientId = clientHelper.createClient("01 January 2023");
        final Long savingsProductId = new FeignSavingsProductHelper(fineractClient()).createDefaultSavingsProduct().getResourceId();
        final Long savingsId = new FeignSavingsHelper(fineractClient()).createApproveActivateSavings(clientId, savingsProductId,
                TRANSACTION_DATE);
        final Long cashPaymentTypeId = paymentTypeHelper.createPaymentType(new PaymentTypeCreateRequest()
                .name(Utils.uniqueRandomStringGenerator("Cash_", 6)).description("Cash").isCashPayment(true).position(1L)).getResourceId();
        final Long loanProductId = createLoanProduct(onePeriod30DaysNoInterest());
        final Long loanId = createApprovedLoan(clientId, loanProductId, TRANSACTION_DATE, 1000.0, 1);
        disburseLoan(loanId, TRANSACTION_DATE, 1000.0);
        final Long chargeId = chargesHelper.createClientSpecifiedDueDateCharge(100.0).getResourceId();
        final Long clientChargeId = chargesHelper
                .addClientCharge(clientId, ChargeRequestBuilders.clientCharge(chargeId, TRANSACTION_DATE, BigDecimal.valueOf(100)))
                .getResourceId();

        // A transaction belongs to the cashier when a user with the staff of the cashier created it.
        final FineractFeignClient cashierClient = createCashierUser(staffId);
        final FeignSavingsTransactionHelper savingsTransactions = new FeignSavingsTransactionHelper(cashierClient);
        final FeignTransactionHelper loanTransactions = new FeignTransactionHelper(cashierClient);
        final FeignChargesHelper clientCharges = new FeignChargesHelper(cashierClient);

        final List<CashMovement> created = new ArrayList<>();
        for (int round = 0; round < ROUNDS; round++) {
            created.add(
                    new CashMovement("savings", savingsTransactions.deposit(savingsId, cashDeposit(cashPaymentTypeId)).getResourceId()));
            created.add(new CashMovement("",
                    tellerHelper.allocateCash(tellerId, cashierId, allocateCashRequest(BigDecimal.TEN)).getSubResourceId()));
            created.add(new CashMovement("loans",
                    loanTransactions.addRepayment(loanId, LoanRequestBuilders.repayLoan(10.0, TRANSACTION_DATE)).getResourceId()));
            created.add(new CashMovement("client",
                    clientCharges.payClientCharge(clientId, clientChargeId, ChargeRequestBuilders.payClientCharge(TRANSACTION_DATE, 10))
                            .getTransactionId()));
        }

        final List<CashierTransactionData> transactions = retrieveAllPages(tellerHelper, tellerId, cashierId);

        assertEquals(created,
                transactions.stream().map(transaction -> new CashMovement(transaction.getEntityType(), transaction.getId())).toList());
        assertCreatedDatesAscend(transactions);
    }

    /** The endpoint omits a transaction with a payment type that is not cash. */
    private static PostSavingsAccountTransactionsRequest cashDeposit(Long cashPaymentTypeId) {
        return SavingsRequestBuilders.deposit("100", TRANSACTION_DATE).paymentTypeId(cashPaymentTypeId.intValue());
    }

    private static FineractFeignClient createCashierUser(Long staffId) {
        final String username = Utils.uniqueRandomStringGenerator("cashier_", 8);
        FeignUserHelper.createUser(SUPER_USER_ROLE_ID, staffId, username, CASHIER_PASSWORD);
        return FineractFeignClientHelper.createNewFineractFeignClient(username, CASHIER_PASSWORD);
    }

    /** Reads until a page is empty, because this test examines the pages and not the total number of records. */
    private static List<CashierTransactionData> retrieveAllPages(FeignTellerHelper tellerHelper, Long tellerId, Long cashierId) {
        final List<CashierTransactionData> transactions = new ArrayList<>();
        List<CashierTransactionData> page;
        do {
            page = tellerHelper
                    .retrieveCashierTransactionsWithSummary(tellerId, cashierId, ALLOCATION_CURRENCY, transactions.size(), PAGE_SIZE)
                    .getCashierTransactions().getPageItems();
            transactions.addAll(page);
        } while (!page.isEmpty());
        return transactions;
    }

    private static void assertCreatedDatesAscend(List<CashierTransactionData> transactions) {
        OffsetDateTime previous = OffsetDateTime.MIN;
        for (CashierTransactionData transaction : transactions) {
            final OffsetDateTime createdDate = transaction.getCreatedDate();
            assertNotNull(createdDate, "No created date on " + transaction);
            assertTrue(createdDate.isAfter(previous), "Created date " + createdDate + " is not after " + previous);
            previous = createdDate;
        }
    }
}
