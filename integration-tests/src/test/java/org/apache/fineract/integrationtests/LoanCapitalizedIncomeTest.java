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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.CapitalizedIncomeDetails;
import org.apache.fineract.client.models.ExternalAssetOwnerRequest;
import org.apache.fineract.client.models.GetCodesResponse;
import org.apache.fineract.client.models.GetLoanProductsProductIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdTransactions;
import org.apache.fineract.client.models.GetLoansLoanIdTransactionsTransactionIdResponse;
import org.apache.fineract.client.models.LoanCapitalizedIncomeData;
import org.apache.fineract.client.models.PostClassificationToIncomeAccountMappings;
import org.apache.fineract.client.models.PostCodeValueDataResponse;
import org.apache.fineract.client.models.PostCodeValuesDataRequest;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsRequest;
import org.apache.fineract.client.models.PostLoansLoanIdTransactionsResponse;
import org.apache.fineract.client.models.PutLoanProductsProductIdRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessStepHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignExternalAssetOwnerHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.accounting.Account;
import org.apache.fineract.integrationtests.common.externalevents.LoanAdjustTransactionBusinessEvent;
import org.apache.fineract.integrationtests.common.externalevents.LoanBusinessEvent;
import org.apache.fineract.integrationtests.common.externalevents.LoanTransactionBusinessEvent;
import org.apache.fineract.portfolio.loanaccount.api.LoanTransactionApiConstants;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class LoanCapitalizedIncomeTest extends FeignLoanTestBase {

    @BeforeAll
    public void setup() {
        new FeignBusinessStepHelper(FineractFeignClientHelper.getFineractFeignClient()).updateSteps("LOAN_CLOSE_OF_BUSINESS",
                "APPLY_CHARGE_TO_OVERDUE_LOANS", "LOAN_DELINQUENCY_CLASSIFICATION", "CHECK_LOAN_REPAYMENT_DUE",
                "CHECK_LOAN_REPAYMENT_OVERDUE", "CHECK_DUE_INSTALLMENTS", "UPDATE_LOAN_ARREARS_AGING", "ADD_PERIODIC_ACCRUAL_ENTRIES",
                "ACCRUAL_ACTIVITY_POSTING", "CAPITALIZED_INCOME_AMORTIZATION", "LOAN_INTEREST_RECALCULATION",
                "EXTERNAL_ASSET_OWNER_TRANSFER");
    }

    @Test
    public void testLoanCapitalizedIncomeAmortization() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();

        final Long clientId = createClient();

        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        runAt("1 January 2024", () -> {
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "1 January 2024", 500.0, 7.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(100), "1 January 2024");
            addCapitalizedIncomeTransaction(loanId, "1 January 2024", 50.0);
        });
        runAt("2 January 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(50.0, "Capitalized Income", "01 January 2024"), //
                    transaction(0.55, "Capitalized Income Amortization", "01 January 2024") //
            );
            final LoanCapitalizedIncomeData loanCapitalizedIncomeData = fetchLoanCapitalizedIncomeData(loanId);
            assertTrue(loanCapitalizedIncomeData.getCapitalizedIncomeData().size() > 0);
            CapitalizedIncomeDetails capitalizedIncomeData = loanCapitalizedIncomeData.getCapitalizedIncomeData().get(0);
            assertNotNull(capitalizedIncomeData);
            assertEquals(50.0, Utils.getDoubleValue(capitalizedIncomeData.getAmount()));
            assertEquals(0.55, Utils.getDoubleValue(capitalizedIncomeData.getAmortizedAmount()));
            final List<CapitalizedIncomeDetails> capitalizedIncomeDetails = fetchCapitalizedIncomeDetails(loanId);
            assertNotNull(capitalizedIncomeDetails);
            assertTrue(loanCapitalizedIncomeData.getCapitalizedIncomeData().size() == capitalizedIncomeDetails.size());
            capitalizedIncomeData = capitalizedIncomeDetails.get(0);
            assertNotNull(capitalizedIncomeData);
            assertEquals(50.0, Utils.getDoubleValue(capitalizedIncomeData.getAmount()));
            assertEquals(0.55, Utils.getDoubleValue(capitalizedIncomeData.getAmortizedAmount()));
        });
        runAt("3 January 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(50.0, "Capitalized Income", "01 January 2024"), //
                    transaction(0.55, "Capitalized Income Amortization", "01 January 2024"), //
                    transaction(0.03, "Accrual", "02 January 2024"), //
                    transaction(0.55, "Capitalized Income Amortization", "02 January 2024") //
            );
            final List<CapitalizedIncomeDetails> capitalizedIncomeDetails = fetchCapitalizedIncomeDetails(loanId);
            assertTrue(capitalizedIncomeDetails.size() > 0);
            final CapitalizedIncomeDetails capitalizedIncomeData = capitalizedIncomeDetails.get(0);
            assertNotNull(capitalizedIncomeData);
            assertEquals(50.0, Utils.getDoubleValue(capitalizedIncomeData.getAmount()));
            assertEquals(1.1, Utils.getDoubleValue(capitalizedIncomeData.getAmortizedAmount()));
            assertEquals(48.90, Utils.getDoubleValue(capitalizedIncomeData.getUnrecognizedAmount()));

            verifyJournalEntries(loanId, //
                    journalEntry(100, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(100, getAccounts().getFundSource(), "CREDIT"), //
                    journalEntry(50, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(50, getAccounts().getDeferredIncomeLiabilityAccount(), "CREDIT"), //
                    journalEntry(0.55, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(0.55, getAccounts().getFeeIncomeAccount(), "CREDIT"), //
                    journalEntry(0.03, getAccounts().getInterestReceivableAccount(), "DEBIT"), //
                    journalEntry(0.03, getAccounts().getInterestIncomeAccount(), "CREDIT"), //
                    journalEntry(0.55, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(0.55, getAccounts().getFeeIncomeAccount(), "CREDIT") //
            );
        });
    }

    @Test
    public void testLoanDisbursementWithCapitalizedIncome() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();

        final Long clientId = createClient();

        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE).overAppliedNumber(3));

        runAt("1 April 2024", () -> {
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "1 January 2024", 500.0, 7.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(300), "1 January 2024");
            addCapitalizedIncomeTransaction(loanId, "1 January 2024", 50.0);

            CallFailedRuntimeException callFailedRuntimeException = Assertions.assertThrows(CallFailedRuntimeException.class,
                    () -> disburseLoan(loanId, BigDecimal.valueOf(200), "1 February 2024"));

            Assertions.assertTrue(callFailedRuntimeException.getMessage()
                    .contains("Loan disbursal amount can't be greater than maximum applied loan amount calculation"));
        });
    }

    @Test
    public void testLoanCapitalizedIncomeAdjustment() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final AtomicReference<Long> capitalizedIncomeIdRef = new AtomicReference<>();

        final Long clientId = createClient();

        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        final GetCodesResponse code = codeHelper.retrieveCodeByName(LoanTransactionApiConstants.CAPITALIZED_INCOME_CLASSIFICATION_CODE);
        final PostCodeValueDataResponse classificationCode = codeHelper.createCodeValue(code.getId(),
                new PostCodeValuesDataRequest().name(Utils.uniqueRandomStringGenerator("CLASS_", 6)).isActive(true).position(10));
        final Long classificationId = classificationCode.getSubResourceId();

        runAt("1 April 2024", () -> {
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "1 January 2024", 500.0, 7.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(100), "1 January 2024");
            PostLoansLoanIdTransactionsResponse capitalizedIncomeResponse = addCapitalizedIncomeTransaction(loanId, "1 January 2024", 50.0,
                    classificationId);
            capitalizedIncomeIdRef.set(capitalizedIncomeResponse.getResourceId());

            // Validate Loan Transaction classification set value
            GetLoansLoanIdTransactionsTransactionIdResponse transactionDetails = getLoanTransactionDetails(loanId,
                    capitalizedIncomeIdRef.get());
            assertNotNull(transactionDetails.getClassification());
            assertEquals(classificationId, transactionDetails.getClassification().getId());

            PostLoansLoanIdTransactionsResponse capitalizedIncomeAdjustmentResponse = capitalizedIncomeAdjustment(loanId,
                    capitalizedIncomeIdRef.get(), "1 April 2024", 50.0);
            assertNotNull(capitalizedIncomeAdjustmentResponse.getLoanId());
            assertNotNull(capitalizedIncomeAdjustmentResponse.getClientId());
            assertNotNull(capitalizedIncomeAdjustmentResponse.getOfficeId());

            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(50.0, "Capitalized Income", "01 January 2024"), //
                    transaction(50.0, "Capitalized Income Adjustment", "01 April 2024") //
            );
            final List<CapitalizedIncomeDetails> capitalizedIncomeDetails = fetchCapitalizedIncomeDetails(loanId);
            assertTrue(capitalizedIncomeDetails.size() > 0);
            final CapitalizedIncomeDetails capitalizedIncomeData = capitalizedIncomeDetails.get(0);
            assertNotNull(capitalizedIncomeData);
            assertEquals(50.0, Utils.getDoubleValue(capitalizedIncomeData.getAmount()));
            assertEquals(50.0, Utils.getDoubleValue(capitalizedIncomeData.getAmountAdjustment()));

            verifyJournalEntries(loanId, //
                    journalEntry(100, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(100, getAccounts().getFundSource(), "CREDIT"), //
                    journalEntry(50, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(50, getAccounts().getDeferredIncomeLiabilityAccount(), "CREDIT"), //
                    journalEntry(50.0, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(49.71, getAccounts().getLoansReceivableAccount(), "CREDIT"), //
                    journalEntry(0.29, getAccounts().getInterestReceivableAccount(), "CREDIT") //
            );

            // Validate Loan Transaction classification Inherit
            transactionDetails = getLoanTransactionDetails(loanId, capitalizedIncomeAdjustmentResponse.getResourceId());
            assertNotNull(transactionDetails.getClassification());
            assertEquals(classificationId, transactionDetails.getClassification().getId());
        });
    }

    @Test
    public void testLoanCapitalizedIncomeAdjustmentValidations() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final AtomicReference<Long> capitalizedIncomeIdRef = new AtomicReference<>();

        final Long clientId = createClient();

        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        runAt("3 January 2024", () -> {
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "1 January 2024", 500.0, 7.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(100), "1 January 2024");
            PostLoansLoanIdTransactionsResponse capitalizedIncomeResponse = addCapitalizedIncomeTransaction(loanId, "3 January 2024", 50.0);
            capitalizedIncomeIdRef.set(capitalizedIncomeResponse.getResourceId());

            // Amount more than remaining
            Assertions.assertThrows(RuntimeException.class,
                    () -> capitalizedIncomeAdjustment(loanId, capitalizedIncomeIdRef.get(), "3 January 2024", 60.0));

            capitalizedIncomeAdjustment(loanId, capitalizedIncomeIdRef.get(), "3 January 2024", 30.0);
            Assertions.assertThrows(RuntimeException.class,
                    () -> capitalizedIncomeAdjustment(loanId, capitalizedIncomeIdRef.get(), "3 January 2024", 30.0));

            // Capitalized income transaction with given id doesn't exist for this loan
            Assertions.assertThrows(RuntimeException.class, () -> capitalizedIncomeAdjustment(loanId, 1L, "3 January 2024", 30.0));

            // Cannot be earlier than capitalized income transaction
            Assertions.assertThrows(RuntimeException.class,
                    () -> capitalizedIncomeAdjustment(loanId, capitalizedIncomeIdRef.get(), "2 January 2024", 30.0));
        });
    }

    @Test
    public void testLoanCapitalizedIncomeAdjustmentWithAmortizationAccounting() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final AtomicReference<Long> capitalizedIncomeIdRef = new AtomicReference<>();
        final AtomicReference<Long> capitalizedIncomeAdjustmentTransactionIdRef = new AtomicReference<>();

        final Long clientId = createClient();

        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        runAt("1 January 2024", () -> {
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "1 January 2024", 500.0, 7.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(100), "1 January 2024");
            PostLoansLoanIdTransactionsResponse capitalizedIncomeResponse = addCapitalizedIncomeTransaction(loanId, "1 January 2024",
                    100.0);
            capitalizedIncomeIdRef.set(capitalizedIncomeResponse.getResourceId());
        });
        runAt("2 January 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(100.0, "Capitalized Income", "01 January 2024"), //
                    transaction(1.10, "Capitalized Income Amortization", "01 January 2024") //
            );
        });
        runAt("3 January 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(100.0, "Capitalized Income", "01 January 2024"), //
                    transaction(1.10, "Capitalized Income Amortization", "01 January 2024"), //
                    transaction(0.04, "Accrual", "02 January 2024"), //
                    transaction(1.10, "Capitalized Income Amortization", "02 January 2024") //
            );

            verifyJournalEntries(loanId, //
                    journalEntry(100, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(100, getAccounts().getFundSource(), "CREDIT"), //
                    journalEntry(100, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(100, getAccounts().getDeferredIncomeLiabilityAccount(), "CREDIT"), //
                    journalEntry(1.10, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(1.10, getAccounts().getFeeIncomeAccount(), "CREDIT"), //
                    journalEntry(0.04, getAccounts().getInterestReceivableAccount(), "DEBIT"), //
                    journalEntry(0.04, getAccounts().getInterestIncomeAccount(), "CREDIT"), //
                    journalEntry(1.10, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(1.10, getAccounts().getFeeIncomeAccount(), "CREDIT") //
            );

            Long capitalizedIncomeAdjustmentTransactionId = capitalizedIncomeAdjustment(loanId, capitalizedIncomeIdRef.get(),
                    "3 January 2024", 100.0).getResourceId();
            capitalizedIncomeAdjustmentTransactionIdRef.set(capitalizedIncomeAdjustmentTransactionId);
        });
        runAt("4 January 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(100.0, "Capitalized Income", "01 January 2024"), //
                    transaction(1.10, "Capitalized Income Amortization", "01 January 2024"), //
                    transaction(0.04, "Accrual", "02 January 2024"), //
                    transaction(1.10, "Capitalized Income Amortization", "02 January 2024"), //
                    transaction(100.0, "Capitalized Income Adjustment", "03 January 2024"), //
                    transaction(0.04, "Accrual", "03 January 2024"), //
                    transaction(2.20, "Capitalized Income Amortization Adjustment", "03 January 2024") //
            );

            verifyJournalEntries(loanId, //
                    journalEntry(100, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(100, getAccounts().getFundSource(), "CREDIT"), //
                    journalEntry(100, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(100, getAccounts().getDeferredIncomeLiabilityAccount(), "CREDIT"), //
                    journalEntry(1.10, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(1.10, getAccounts().getFeeIncomeAccount(), "CREDIT"), //
                    journalEntry(0.04, getAccounts().getInterestReceivableAccount(), "DEBIT"), //
                    journalEntry(0.04, getAccounts().getInterestIncomeAccount(), "CREDIT"), //
                    journalEntry(1.10, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(1.10, getAccounts().getFeeIncomeAccount(), "CREDIT"), //
                    journalEntry(99.92, getAccounts().getLoansReceivableAccount(), "CREDIT"), //
                    journalEntry(0.08, getAccounts().getInterestReceivableAccount(), "CREDIT"), //
                    journalEntry(100.0, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(0.04, getAccounts().getInterestReceivableAccount(), "DEBIT"), //
                    journalEntry(0.04, getAccounts().getInterestIncomeAccount(), "CREDIT"), //
                    journalEntry(2.20, getAccounts().getFeeIncomeAccount(), "DEBIT"), //
                    journalEntry(2.20, getAccounts().getDeferredIncomeLiabilityAccount(), "CREDIT") //
            );

            // Reverse-replay
            addRepaymentForLoan(loanId, 67.45, "2 January 2024");

            GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            assertNotNull(loanDetails.getSummary().getTotalCapitalizedIncomeAdjustment());
            assertEquals(BigDecimal.valueOf(100.0).stripTrailingZeros(),
                    loanDetails.getSummary().getTotalCapitalizedIncomeAdjustment().stripTrailingZeros());

            Optional<GetLoansLoanIdTransactions> replayedCapitalizedIncomeAdjustmentOpt = loanDetails.getTransactions().stream()
                    .filter(t -> t.getType().getCapitalizedIncomeAdjustment()).findFirst();
            Assertions.assertTrue(replayedCapitalizedIncomeAdjustmentOpt.isPresent(), "Capitalized income adjustment not found");

            verifyTRJournalEntries(replayedCapitalizedIncomeAdjustmentOpt.get().getId(), //
                    journalEntry(99.98, getAccounts().getLoansReceivableAccount(), "CREDIT"), //
                    journalEntry(0.02, getAccounts().getInterestReceivableAccount(), "CREDIT"), //
                    journalEntry(100.0, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT") //
            );

            verifyTRJournalEntries(capitalizedIncomeAdjustmentTransactionIdRef.get(), //
                    journalEntry(99.92, getAccounts().getLoansReceivableAccount(), "CREDIT"), //
                    journalEntry(0.08, getAccounts().getInterestReceivableAccount(), "CREDIT"), //
                    journalEntry(100.0, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(99.92, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(0.08, getAccounts().getInterestReceivableAccount(), "DEBIT"), //
                    journalEntry(100.0, getAccounts().getDeferredIncomeLiabilityAccount(), "CREDIT") //
            );
        });
    }

    @Test
    public void testCapitalizedIncomeTransactionsNotInFuture() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();

        final Long clientId = createClient();

        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        runAt("1 January 2024", () -> {
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "1 January 2024", 500.0, 7.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(100), "1 January 2024");

            // Capitalized income cannot be in the future
            Assertions.assertThrows(RuntimeException.class, () -> addCapitalizedIncomeTransaction(loanId, "1 February 2024", 100.0));

            Long capitalizedIncomeId = addCapitalizedIncomeTransaction(loanId, "1 January 2024", 100.0).getResourceId();

            // Capitalized income adjustment cannot be in the future
            Assertions.assertThrows(RuntimeException.class,
                    () -> capitalizedIncomeAdjustment(loanId, capitalizedIncomeId, "1 February 2024", 10.0));
        });
    }

    @Test
    public void testCapitalizedIncomeAmortizationShouldNotHappensForFutureBalances() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final AtomicReference<Long> capitalizedIncomeIdRef = new AtomicReference<>();

        final Long clientId = createClient();

        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        runAt("1 January 2024", () -> {
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "1 January 2024", 500.0, 7.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(100), "1 January 2024");
            PostLoansLoanIdTransactionsResponse capitalizedIncomeResponse = addCapitalizedIncomeTransaction(loanId, "1 January 2024",
                    100.0);
            assertNotNull(capitalizedIncomeResponse.getLoanId());
            assertNotNull(capitalizedIncomeResponse.getClientId());
            assertNotNull(capitalizedIncomeResponse.getOfficeId());
            capitalizedIncomeIdRef.set(capitalizedIncomeResponse.getResourceId());

            // random midday COB run
            executeInlineCOB(loanId);

            // verify no early amortization was created
            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(100.0, "Capitalized Income", "01 January 2024") //
            );
        });
        runAt("2 January 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(100.0, "Capitalized Income", "01 January 2024"), //
                    transaction(1.10, "Capitalized Income Amortization", "01 January 2024") //
            );
        });
    }

    @Test
    public void testLoanCapitalizedIncomeReversal() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final AtomicReference<Long> capitalizedIncomeTransactionIdRef = new AtomicReference<>();

        final Long clientId = createClient();

        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        runAt("1 January 2024", () -> {
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "1 January 2024", 500.0, 7.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(100), "1 January 2024");
            Long capitalizedIncomeTransactionId = addCapitalizedIncomeTransaction(loanId, "1 January 2024", 50.0).getResourceId();
            capitalizedIncomeTransactionIdRef.set(capitalizedIncomeTransactionId);
        });
        runAt("2 January 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(50.0, "Capitalized Income", "01 January 2024"), //
                    transaction(0.55, "Capitalized Income Amortization", "01 January 2024") //
            );
        });
        runAt("3 January 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(50.0, "Capitalized Income", "01 January 2024"), //
                    transaction(0.55, "Capitalized Income Amortization", "01 January 2024"), //
                    transaction(0.03, "Accrual", "02 January 2024"), //
                    transaction(0.55, "Capitalized Income Amortization", "02 January 2024") //
            );

            verifyJournalEntries(loanId, //
                    journalEntry(100, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(100, getAccounts().getFundSource(), "CREDIT"), //
                    journalEntry(50, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(50, getAccounts().getDeferredIncomeLiabilityAccount(), "CREDIT"), //
                    journalEntry(0.55, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(0.55, getAccounts().getFeeIncomeAccount(), "CREDIT"), //
                    journalEntry(0.03, getAccounts().getInterestReceivableAccount(), "DEBIT"), //
                    journalEntry(0.03, getAccounts().getInterestIncomeAccount(), "CREDIT"), //
                    journalEntry(0.55, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(0.55, getAccounts().getFeeIncomeAccount(), "CREDIT") //
            );

            reverseLoanTransaction(loanId, capitalizedIncomeTransactionIdRef.get(), "3 January 2024");

        });
        runAt("4 January 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(50.0, "Capitalized Income", "01 January 2024"), //
                    transaction(0.55, "Capitalized Income Amortization", "01 January 2024"), //
                    transaction(0.03, "Accrual", "02 January 2024"), //
                    transaction(0.55, "Capitalized Income Amortization", "02 January 2024"), //
                    transaction(0.01, "Accrual", "03 January 2024"), //
                    transaction(1.10, "Capitalized Income Amortization Adjustment", "03 January 2024") //
            );

            verifyJournalEntries(loanId, //
                    journalEntry(100, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(100, getAccounts().getFundSource(), "CREDIT"), //
                    journalEntry(50, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(50, getAccounts().getDeferredIncomeLiabilityAccount(), "CREDIT"), //
                    journalEntry(0.55, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(0.55, getAccounts().getFeeIncomeAccount(), "CREDIT"), //
                    journalEntry(0.03, getAccounts().getInterestReceivableAccount(), "DEBIT"), //
                    journalEntry(0.03, getAccounts().getInterestIncomeAccount(), "CREDIT"), //
                    journalEntry(0.55, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(0.55, getAccounts().getFeeIncomeAccount(), "CREDIT"), //
                    journalEntry(50, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(50, getAccounts().getLoansReceivableAccount(), "CREDIT"), //
                    journalEntry(0.01, getAccounts().getInterestReceivableAccount(), "DEBIT"), //
                    journalEntry(0.01, getAccounts().getInterestIncomeAccount(), "CREDIT"), //
                    journalEntry(1.10, getAccounts().getFeeIncomeAccount(), "DEBIT"), //
                    journalEntry(1.10, getAccounts().getDeferredIncomeLiabilityAccount(), "CREDIT") //
            );
        });
    }

    @Test
    public void testLoanCapitalizedIncomeAdjustmentReversal() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final AtomicReference<Long> capitalizedIncomeIdRef = new AtomicReference<>();

        final Long clientId = createClient();

        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        runAt("1 April 2024", () -> {
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "1 January 2024", 500.0, 7.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(100), "1 January 2024");
            PostLoansLoanIdTransactionsResponse capitalizedIncomeResponse = addCapitalizedIncomeTransaction(loanId, "1 January 2024", 50.0);
            capitalizedIncomeIdRef.set(capitalizedIncomeResponse.getResourceId());

            final PostLoansLoanIdTransactionsResponse capitalizedIncomeAdjustmentResponse = capitalizedIncomeAdjustment(loanId,
                    capitalizedIncomeIdRef.get(), "1 April 2024", 50.0);
            final Long capitalizedIncomeAdjustmentTransactionId = capitalizedIncomeAdjustmentResponse.getResourceId();

            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(50.0, "Capitalized Income", "01 January 2024"), //
                    transaction(50.0, "Capitalized Income Adjustment", "01 April 2024") //
            );

            verifyJournalEntries(loanId, //
                    journalEntry(100, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(100, getAccounts().getFundSource(), "CREDIT"), //
                    journalEntry(50, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(50, getAccounts().getDeferredIncomeLiabilityAccount(), "CREDIT"), //
                    journalEntry(50.0, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(49.71, getAccounts().getLoansReceivableAccount(), "CREDIT"), //
                    journalEntry(0.29, getAccounts().getInterestReceivableAccount(), "CREDIT") //
            );

            reverseLoanTransaction(loanId, capitalizedIncomeAdjustmentTransactionId, "1 April 2024");

            verifyJournalEntries(loanId, //
                    journalEntry(100, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(100, getAccounts().getFundSource(), "CREDIT"), //
                    journalEntry(50, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(50, getAccounts().getDeferredIncomeLiabilityAccount(), "CREDIT"), //
                    journalEntry(50.0, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(49.71, getAccounts().getLoansReceivableAccount(), "CREDIT"), //
                    journalEntry(0.29, getAccounts().getInterestReceivableAccount(), "CREDIT"), //
                    journalEntry(50.0, getAccounts().getDeferredIncomeLiabilityAccount(), "CREDIT"), //
                    journalEntry(49.71, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(0.29, getAccounts().getInterestReceivableAccount(), "DEBIT") //
            );
        });
    }

    @Test
    public void testLoanCapitalizedIncomeReversalFailsIfAdjustmentExistsForIt() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final AtomicReference<Long> capitalizedIncomeTransactionIdRef = new AtomicReference<>();

        final Long clientId = createClient();

        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        runAt("1 January 2024", () -> {
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "1 January 2024", 500.0, 7.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(100), "1 January 2024");
            Long capitalizedIncomeTransactionId = addCapitalizedIncomeTransaction(loanId, "1 January 2024", 50.0).getResourceId();
            capitalizedIncomeTransactionIdRef.set(capitalizedIncomeTransactionId);
        });
        runAt("2 January 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(50.0, "Capitalized Income", "01 January 2024"), //
                    transaction(0.55, "Capitalized Income Amortization", "01 January 2024") //
            );
        });
        runAt("3 January 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            capitalizedIncomeAdjustment(loanId, capitalizedIncomeTransactionIdRef.get(), "3 January 2024", 40.0);

            Assertions.assertThrows(RuntimeException.class, () -> {
                reverseLoanTransaction(loanId, capitalizedIncomeTransactionIdRef.get(), "3 January 2024");
            });
        });
    }

    @Test
    public void testLoanCapitalizedIncomeOnLoanClosed() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final AtomicReference<Long> capitalizedIncomeTransactionIdRef = new AtomicReference<>();

        final Long clientId = createClient();

        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        runAt("1 January 2024", () -> {
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "1 January 2024", 500.0, 7.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(100), "1 January 2024");
            Long capitalizedIncomeTransactionId = addCapitalizedIncomeTransaction(loanId, "1 January 2024", 50.0).getResourceId();
            capitalizedIncomeTransactionIdRef.set(capitalizedIncomeTransactionId);
        });
        runAt("1 February 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            addRepaymentForLoan(loanId, 50.58, "1 February 2024");
        });
        runAt("1 March 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            addRepaymentForLoan(loanId, 50.58, "1 March 2024");
        });
        runAt("15 March 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            addRepaymentForLoan(loanId, 50.58, "15 March 2024");

            GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            validateLoanSummaryBalances(loanDetails, 0.0, 151.59, 0.0, 150.0, 0.15);

            makeCreditBalanceRefund(loanId, new PostLoansLoanIdTransactionsRequest().dateFormat(DATETIME_PATTERN)
                    .transactionDate("15 March 2024").locale("en").transactionAmount(0.15));

            // Validate Loan is Closed
            loanDetails = getLoanDetails(loanId);
            validateLoanSummaryBalances(loanDetails, 0.0, 151.59, 0.0, 150.0, null);
            validateRepaymentPeriod(loanDetails, 1, LocalDate.of(2024, 2, 1), 49.71, 49.71, 0.0, 0.0, 0.0);
            validateRepaymentPeriod(loanDetails, 2, LocalDate.of(2024, 3, 1), 49.99, 49.99, 0.0, 0.0, 0.0);
            validateRepaymentPeriod(loanDetails, 3, LocalDate.of(2024, 4, 1), 50.30, 50.30, 0.0, 50.43, 0.0);

            assertTrue(loanDetails.getStatus().getClosedObligationsMet());
        });
        runAt("16 March 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            Long capitalizedIncomeTransactionId = addCapitalizedIncomeTransaction(loanId, "16 March 2024", 50.0).getResourceId();

            verifyTRJournalEntries(capitalizedIncomeTransactionId, journalEntry(50, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(50, getAccounts().getDeferredIncomeLiabilityAccount(), "CREDIT") //
            );

            GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            validateLoanSummaryBalances(loanDetails, 50.15, 151.59, 50.00, 150.00, null);
            validateRepaymentPeriod(loanDetails, 1, LocalDate.of(2024, 2, 1), 49.71, 49.71, 0.0, 0.0, 0.0);
            validateRepaymentPeriod(loanDetails, 2, LocalDate.of(2024, 3, 1), 49.99, 49.99, 0.0, 0.0, 0.0);
            validateRepaymentPeriod(loanDetails, 3, LocalDate.of(2024, 4, 1), 100.30, 50.3, 50.00, 50.43, 0.0);
            // Validate Loan is Active
            assertTrue(loanDetails.getStatus().getActive());
        });
    }

    @Test
    public void testLoanCapitalizedIncomeIsReleasedWhenLoanIsClosedWithinArrearsTolerance() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final Long localClientId = createClient();
        final Long loanProductId = createLoanProduct(create4IProgressive().inArrearsTolerance(10).enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        runAt("1 January 2024", () -> {
            final Long loanId = applyAndApproveProgressiveLoan(localClientId, loanProductId, "1 January 2024", 500.0, 0.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(100), "1 January 2024");
            addCapitalizedIncomeTransaction(loanId, "1 January 2024", 50.0);
        });
        runAt("2 January 2024", () -> {
            final Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            // Leave 5.00 outstanding, which is within the arrears tolerance of 10.00.
            addRepaymentForLoan(loanId, 145.0, "2 January 2024");
            verifyLoanStatus(loanId, LoanStatus.ACTIVE);

            closeLoan(loanId,
                    new PostLoansLoanIdTransactionsRequest().dateFormat(DATETIME_PATTERN).transactionDate("2 January 2024").locale("en"));

            verifyLoanStatus(loanId, LoanStatus.CLOSED_OBLIGATIONS_MET);
            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(50.0, "Capitalized Income", "01 January 2024"), //
                    transaction(0.55, "Capitalized Income Amortization", "01 January 2024"), //
                    transaction(145.0, "Repayment", "02 January 2024"), //
                    transaction(5.0, "Close (as written-off)", "02 January 2024"), //
                    transaction(49.45, "Capitalized Income Amortization", "02 January 2024") //
            );
            final Long releaseTransactionId = getLoanDetails(loanId).getTransactions().stream()
                    .filter(t -> "Capitalized Income Amortization".equals(t.getType().getValue())
                            && LocalDate.of(2024, 1, 2).equals(t.getDate()))
                    .map(GetLoansLoanIdTransactions::getId).findFirst().orElseThrow();
            verifyTRJournalEntries(releaseTransactionId, //
                    journalEntry(49.45, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(49.45, getAccounts().getFeeIncomeAccount(), "CREDIT") //
            );
        });
    }

    @Test
    public void testLoanCapitalizedIncomeOnLoanOverpaid() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final AtomicReference<Long> capitalizedIncomeTransactionIdRef = new AtomicReference<>();

        final Long clientId = createClient();

        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        runAt("1 January 2024", () -> {
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "1 January 2024", 500.0, 7.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(100), "1 January 2024");
            Long capitalizedIncomeTransactionId = addCapitalizedIncomeTransaction(loanId, "1 January 2024", 50.0).getResourceId();
            capitalizedIncomeTransactionIdRef.set(capitalizedIncomeTransactionId);
        });
        runAt("1 February 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            addRepaymentForLoan(loanId, 50.58, "1 February 2024");
        });
        runAt("1 March 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            addRepaymentForLoan(loanId, 50.58, "1 March 2024");
        });
        runAt("15 March 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            addRepaymentForLoan(loanId, 50.58, "15 March 2024");

            GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            validateLoanSummaryBalances(loanDetails, 0.0, 151.59, 0.0, 150.0, 0.15);
            validateRepaymentPeriod(loanDetails, 1, LocalDate.of(2024, 2, 1), 49.71, 49.71, 0.0, 0.0, 0.0);
            validateRepaymentPeriod(loanDetails, 2, LocalDate.of(2024, 3, 1), 49.99, 49.99, 0.0, 0.0, 0.0);
            validateRepaymentPeriod(loanDetails, 3, LocalDate.of(2024, 4, 1), 50.30, 50.30, 0.0, 50.43, 0.0);
            // Validate Loan is Overpaid
            assertTrue(loanDetails.getStatus().getOverpaid());
        });
        runAt("16 March 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            Long capitalizedIncomeTransactionId = addCapitalizedIncomeTransaction(loanId, "16 March 2024", 50.0).getResourceId();

            verifyTRJournalEntries(capitalizedIncomeTransactionId, journalEntry(50, getAccounts().getLoansReceivableAccount(), "DEBIT"), //
                    journalEntry(50, getAccounts().getDeferredIncomeLiabilityAccount(), "CREDIT") //
            );

            GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            validateLoanSummaryBalances(loanDetails, 50.0, 151.74, 49.85, 150.15, null);
            validateRepaymentPeriod(loanDetails, 1, LocalDate.of(2024, 2, 1), 49.71, 49.71, 0.0, 0.0, 0.0);
            validateRepaymentPeriod(loanDetails, 2, LocalDate.of(2024, 3, 1), 49.99, 49.99, 0.0, 0.0, 0.0);
            validateRepaymentPeriod(loanDetails, 3, LocalDate.of(2024, 4, 1), 100.30, 50.45, 49.85, 50.58, 0.0);

            assertTrue(loanDetails.getStatus().getActive());
        });
    }

    @Test
    public void testLoanCapitalizedIncomeAdjustmentOnLoanOverpaid() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final AtomicReference<Long> capitalizedIncomeTransactionIdRef = new AtomicReference<>();

        final Long clientId = createClient();

        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        runAt("1 January 2024", () -> {
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "1 January 2024", 500.0, 7.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(100), "1 January 2024");
            Long capitalizedIncomeTransactionId = addCapitalizedIncomeTransaction(loanId, "1 January 2024", 50.0).getResourceId();
            capitalizedIncomeTransactionIdRef.set(capitalizedIncomeTransactionId);
        });
        runAt("1 February 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            addRepaymentForLoan(loanId, 50.58, "1 February 2024");
        });
        runAt("1 March 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            addRepaymentForLoan(loanId, 50.58, "1 March 2024");
        });
        runAt("1 April 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            addRepaymentForLoan(loanId, 60.6, "1 April 2024");

            GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            // Validate Loan is Overpaid
            assertTrue(loanDetails.getStatus().getOverpaid());
        });
        runAt("5 April 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            makeCreditBalanceRefund(loanId, new PostLoansLoanIdTransactionsRequest().dateFormat(DATETIME_PATTERN)
                    .transactionDate("5 April 2024").locale("en").transactionAmount(10.00));

            GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            // Validate Loan remains Overpaid
            assertTrue(loanDetails.getStatus().getOverpaid());
        });
        runAt("15 April 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            Long capitalizedIncomeAdjustmentTransactionId = capitalizedIncomeAdjustment(loanId, capitalizedIncomeTransactionIdRef.get(),
                    "15 April 2024", 15.0).getResourceId();
            verifyTRJournalEntries(capitalizedIncomeAdjustmentTransactionId,
                    journalEntry(15, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(15, getAccounts().getOverpaymentAccount(), "CREDIT") //
            );

            GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            // Validate Loan remains Overpaid
            assertTrue(loanDetails.getStatus().getOverpaid());
            validateLoanSummaryBalances(loanDetails, 0.0, 151.75, 0.0, 150.00, 15.01);
        });
    }

    @Test
    public void testLoanCapitalizedIncomeAdjustmentOnLoanClosed() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final AtomicReference<Long> capitalizedIncomeTransactionIdRef = new AtomicReference<>();

        final Long clientId = createClient();

        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        runAt("1 January 2024", () -> {
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "1 January 2024", 500.0, 7.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(100), "1 January 2024");
            Long capitalizedIncomeTransactionId = addCapitalizedIncomeTransaction(loanId, "1 January 2024", 50.0).getResourceId();
            capitalizedIncomeTransactionIdRef.set(capitalizedIncomeTransactionId);
        });
        runAt("1 February 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            addRepaymentForLoan(loanId, 50.58, "1 February 2024");
        });
        runAt("1 March 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            addRepaymentForLoan(loanId, 50.58, "1 March 2024");
        });
        runAt("1 April 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            addRepaymentForLoan(loanId, 50.59, "1 April 2024");

            GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            validateLoanSummaryBalances(loanDetails, 0.0, 151.75, 0.0, 150.00, null);
            // Validate Loan goes to Closed
            assertTrue(loanDetails.getStatus().getClosedObligationsMet());
        });
        runAt("15 April 2024", () -> {
            Long loanId = loanIdRef.get();
            Long capitalizedIncomeAdjustmentTransactionId = capitalizedIncomeAdjustment(loanId, capitalizedIncomeTransactionIdRef.get(),
                    "15 April 2024", 15.0).getResourceId();
            verifyTRJournalEntries(capitalizedIncomeAdjustmentTransactionId,
                    journalEntry(15, getAccounts().getDeferredIncomeLiabilityAccount(), "DEBIT"), //
                    journalEntry(15.00, getAccounts().getOverpaymentAccount(), "CREDIT") //
            );

            GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            validateLoanSummaryBalances(loanDetails, 0.0, 151.75, 0.0, 150.00, 15.0);
            assertNotNull(loanDetails.getSummary().getTotalCapitalizedIncomeAdjustment());
            assertEquals(BigDecimal.valueOf(15.0).stripTrailingZeros(),
                    loanDetails.getSummary().getTotalCapitalizedIncomeAdjustment().stripTrailingZeros());
            // Validate Loan goes to Overpaid
            assertTrue(loanDetails.getStatus().getOverpaid());
        });
    }

    @Test
    public void testOverpaymentAmountWhenCapitalizedIncomeTransactionsAreReversed() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final Long clientId = createClient();
        runAt("01 March 2023", () -> {
            final Long loanProductsResponse = createLoanProduct(create4IProgressiveWithCapitalizedIncome());
            Long loanId = applyForLoan(
                    applyLP2ProgressiveLoanRequest(clientId, loanProductsResponse, "01 March 2023", 10000.00, 12.00, 4, null));
            loanIdRef.set(loanId);

            approveLoan(loanId, approveLoanRequest(10000.00, "01 March 2023"));
            disburseLoan(loanId, BigDecimal.valueOf(1000.00), "01 March 2023");

            addCapitalizedIncomeTransaction(loanId, "01 March 2023", 500.00);
            PostLoansLoanIdTransactionsResponse transactionsResponse = addCapitalizedIncomeTransaction(loanId, "01 March 2023", 500.00);

            makeLoanRepayment(loanId, "Repayment", "1 March 2023", 2000.00);
            reverseLoanTransaction(loanId, transactionsResponse.getResourceId(), "1 March 2023");
        });

        BigDecimal zero = BigDecimal.ZERO;
        BigDecimal thousand = BigDecimal.valueOf(1000.0);
        BigDecimal fiveHundred = BigDecimal.valueOf(500.0);
        BigDecimal thousandFiveHundred = BigDecimal.valueOf(1500.0);

        GetLoansLoanIdResponse loanDetails = getLoanDetails(loanIdRef.get());
        Assertions.assertEquals(thousand, loanDetails.getPrincipal().setScale(1, RoundingMode.HALF_UP));
        Assertions.assertEquals(thousand, loanDetails.getSummary().getPrincipalDisbursed().setScale(1, RoundingMode.HALF_UP));
        Assertions.assertEquals(fiveHundred, loanDetails.getSummary().getTotalCapitalizedIncome().setScale(1, RoundingMode.HALF_UP));
        Assertions.assertEquals(thousandFiveHundred, loanDetails.getSummary().getTotalPrincipal().setScale(1, RoundingMode.HALF_UP));
        Assertions.assertEquals(zero, loanDetails.getSummary().getPrincipalOutstanding().setScale(0, RoundingMode.HALF_UP));

        Assertions.assertEquals(fiveHundred, loanDetails.getTotalOverpaid().setScale(1, RoundingMode.HALF_UP));
    }

    @Test
    public void testOverpaymentAmountCorrectlyCalculatedWhenBackdatedRepaymentIsMade() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final Long clientId = createClient();
        runAt("01 March 2023", () -> {
            final Long loanProductsResponse = createLoanProduct(create4IProgressiveWithCapitalizedIncome());
            Long loanId = applyForLoan(
                    applyLP2ProgressiveLoanRequest(clientId, loanProductsResponse, "01 March 2023", 10000.00, 12.00, 4, null));
            loanIdRef.set(loanId);

            approveLoan(loanId, approveLoanRequest(10000.00, "01 March 2023"));
            disburseLoan(loanId, BigDecimal.valueOf(1000.00), "01 March 2023");
        });

        runAt("15 March 2023", () -> {
            addCapitalizedIncomeTransaction(loanIdRef.get(), "15 March 2023", 500.00);
            makeLoanRepayment(loanIdRef.get(), "Repayment", "1 March 2023", 1500.00);
        });

        BigDecimal zero = BigDecimal.ZERO;
        BigDecimal thousand = BigDecimal.valueOf(1000.0);
        BigDecimal fiveHundred = BigDecimal.valueOf(500.0);
        BigDecimal thousandFiveHundred = BigDecimal.valueOf(1500.0);

        GetLoansLoanIdResponse loanDetails = getLoanDetails(loanIdRef.get());
        Assertions.assertEquals(thousand, loanDetails.getPrincipal().setScale(1, RoundingMode.HALF_UP));
        Assertions.assertEquals(thousand, loanDetails.getSummary().getPrincipalDisbursed().setScale(1, RoundingMode.HALF_UP));
        Assertions.assertEquals(fiveHundred, loanDetails.getSummary().getTotalCapitalizedIncome().setScale(1, RoundingMode.HALF_UP));
        Assertions.assertEquals(thousandFiveHundred, loanDetails.getSummary().getTotalPrincipal().setScale(1, RoundingMode.HALF_UP));
        Assertions.assertEquals(zero, loanDetails.getSummary().getPrincipalOutstanding().setScale(0, RoundingMode.HALF_UP));
    }

    @Test
    public void testCapitalizedIncomeEvents() {
        externalEventHelper.enableBusinessEvent("LoanCapitalizedIncomeTransactionCreatedBusinessEvent");
        externalEventHelper.enableBusinessEvent("LoanCapitalizedIncomeAdjustmentTransactionCreatedBusinessEvent");
        externalEventHelper.enableBusinessEvent("LoanCapitalizedIncomeAmortizationTransactionCreatedBusinessEvent");
        externalEventHelper.enableBusinessEvent("LoanCapitalizedIncomeAmortizationAdjustmentTransactionCreatedBusinessEvent");
        externalEventHelper.enableBusinessEvent("LoanAdjustTransactionBusinessEvent");
        externalEventHelper.enableBusinessEvent("LoanBalanceChangedBusinessEvent");

        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final AtomicReference<Long> capitalizedIncomeTransactionIdRef = new AtomicReference<>();

        final Long clientId = createClient();

        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        runAt("1 January 2024", () -> {
            Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "1 January 2024", 500.0, 7.0, 3, null);
            loanIdRef.set(loanId);

            disburseLoan(loanId, BigDecimal.valueOf(100), "1 January 2024");

            deleteAllExternalEvents();

            Long capitalizedIncomeTransactionId = addCapitalizedIncomeTransaction(loanId, "1 January 2024", 100.0).getResourceId();
            capitalizedIncomeTransactionIdRef.set(capitalizedIncomeTransactionId);

            verifyBusinessEvents(
                    new LoanTransactionBusinessEvent("LoanCapitalizedIncomeTransactionCreatedBusinessEvent", "01 January 2024", 100.0,
                            200.0, 100.0, 0.0, 0.0, 0.0),
                    new LoanBusinessEvent("LoanBalanceChangedBusinessEvent", "01 January 2024", 300, 100.0, 200.0));
        });
        runAt("2 January 2024", () -> {
            Long loanId = loanIdRef.get();

            deleteAllExternalEvents();

            executeInlineCOB(loanId);

            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(100.0, "Capitalized Income", "01 January 2024"), //
                    transaction(1.10, "Capitalized Income Amortization", "01 January 2024") //
            );
            verifyBusinessEvents(new LoanTransactionBusinessEvent("LoanCapitalizedIncomeAmortizationTransactionCreatedBusinessEvent",
                    "01 January 2024", 1.10, 0.0, 0.0, 0.0, 1.10, 0.0));
        });
        runAt("3 January 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            deleteAllExternalEvents();

            Long capitalizedIncomeAdjustmentTransactionId = capitalizedIncomeAdjustment(loanId, capitalizedIncomeTransactionIdRef.get(),
                    "3 January 2024", 50.0).getResourceId();

            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(100.0, "Capitalized Income", "01 January 2024"), //
                    transaction(1.10, "Capitalized Income Amortization", "01 January 2024"), //
                    transaction(0.04, "Accrual", "02 January 2024"), //
                    transaction(1.10, "Capitalized Income Amortization", "02 January 2024"), //
                    transaction(50.0, "Capitalized Income Adjustment", "03 January 2024") //
            );

            verifyBusinessEvents(
                    new LoanTransactionBusinessEvent("LoanCapitalizedIncomeAdjustmentTransactionCreatedBusinessEvent", "03 January 2024",
                            50.0, 150.0, 50.0, 0.0, 0.0, 0.0),
                    new LoanBusinessEvent("LoanBalanceChangedBusinessEvent", "03 January 2024", 300, 100.0, 150.0));

            deleteAllExternalEvents();

            reverseLoanTransaction(loanId, capitalizedIncomeAdjustmentTransactionId, "3 January 2024");

            verifyBusinessEvents(new LoanAdjustTransactionBusinessEvent("LoanAdjustTransactionBusinessEvent", "03 January 2024",
                    "loanTransactionType.capitalizedIncomeAdjustment", "2024-01-03"));
        });
        runAt("4 January 2024", () -> {
            Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            deleteAllExternalEvents();

            reverseLoanTransaction(loanId, capitalizedIncomeTransactionIdRef.get(), "3 January 2024");

            verifyTransactions(loanId, //
                    transaction(100.0, "Disbursement", "01 January 2024"), //
                    transaction(100.0, "Capitalized Income", "01 January 2024"), //
                    transaction(1.10, "Capitalized Income Amortization", "01 January 2024"), //
                    transaction(0.04, "Accrual", "02 January 2024"), //
                    transaction(1.10, "Capitalized Income Amortization", "02 January 2024"), //
                    transaction(0.04, "Accrual", "03 January 2024"), //
                    transaction(1.10, "Capitalized Income Amortization", "02 January 2024"), //
                    transaction(50.0, "Capitalized Income Adjustment", "03 January 2024") //
            );

            verifyBusinessEvents(new LoanAdjustTransactionBusinessEvent("LoanAdjustTransactionBusinessEvent", "04 January 2024",
                    "loanTransactionType.capitalizedIncome", "2024-01-01") //
            );
        });
    }

    @Test
    public void testCapitalizedIncomePartialAdjustmentAfterFullAmortizationViaInvestorSale() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final AtomicReference<Long> capitalizedIncomeTransactionIdRef = new AtomicReference<>();
        final Account transferAccount = accountHelper.createAssetAccount("transferInSuspense");
        final FeignExternalAssetOwnerHelper externalAssetOwnerHelper = new FeignExternalAssetOwnerHelper(
                FineractFeignClientHelper.getFineractFeignClient());
        externalAssetOwnerHelper.setProperFinancialActivity(transferAccount);

        final Long clientId = createClient();
        final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE));

        runAt("01 July 2026", () -> {
            final Long loanId = applyAndApproveProgressiveLoan(clientId, loanProductsResponse, "01 July 2026", 1000.0, 10.0, 6, null);
            loanIdRef.set(loanId);
            disburseLoan(loanId, BigDecimal.valueOf(1000.0), "01 July 2026");

            final PostLoansLoanIdTransactionsResponse capitalizedIncomeResponse = addCapitalizedIncomeTransaction(loanId, "01 July 2026",
                    50.0);
            capitalizedIncomeTransactionIdRef.set(capitalizedIncomeResponse.getResourceId());

            externalAssetOwnerHelper.initiateTransferByLoanId(loanId, "sale",
                    new ExternalAssetOwnerRequest().settlementDate("2026-07-01").dateFormat("yyyy-MM-dd").locale("en")
                            .transferExternalId(UUID.randomUUID().toString()).ownerExternalId(UUID.randomUUID().toString())
                            .purchasePriceRatio("1.0"));
        });

        runAt("02 July 2026", () -> {
            final Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            final GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            assertNotNull(loanDetails.getTransactions());

            final BigDecimal totalAmortized = loanDetails.getTransactions().stream()
                    .filter(t -> t.getType() != null && Boolean.TRUE.equals(t.getType().getCapitalizedIncomeAmortization()))
                    .map(GetLoansLoanIdTransactions::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

            assertEquals(0, BigDecimal.valueOf(50.0).compareTo(totalAmortized),
                    "Capitalized income should be fully amortized after investor sale COB");

            capitalizedIncomeAdjustment(loanId, capitalizedIncomeTransactionIdRef.get(), "02 July 2026", 20.0);
        });

        runAt("03 July 2026", () -> {
            final Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            final GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            assertNotNull(loanDetails.getTransactions());

            final BigDecimal amortizationAdjustmentAmount = loanDetails.getTransactions().stream()
                    .filter(t -> t.getType() != null && Boolean.TRUE.equals(t.getType().getCapitalizedIncomeAmortizationAdjustment()))
                    .map(GetLoansLoanIdTransactions::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

            assertEquals(0, BigDecimal.valueOf(20.0).compareTo(amortizationAdjustmentAmount),
                    "Capitalized Income Amortization Adjustment should match the $20 partial adjustment");
        });

        runAt("04 July 2026", () -> {
            final Long loanId = loanIdRef.get();
            executeInlineCOB(loanId);

            final GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            assertNotNull(loanDetails.getTransactions());

            final BigDecimal amortizationAdjustmentAmount = loanDetails.getTransactions().stream()
                    .filter(t -> t.getType() != null && Boolean.TRUE.equals(t.getType().getCapitalizedIncomeAmortizationAdjustment()))
                    .map(GetLoansLoanIdTransactions::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

            assertEquals(0, BigDecimal.valueOf(20.0).compareTo(amortizationAdjustmentAmount),
                    "Capitalized Income Amortization Adjustment should still match the $20 partial adjustment");
        });
    }

    @Test
    public void testCapitalizedIncomeWithAdvanceAccountingMappings() {
        final AtomicReference<Long> loanIdRef = new AtomicReference<>();
        final AtomicReference<Long> classificationIdRef = new AtomicReference<>();
        final AtomicReference<Account> classificationIncomeAccountRef = new AtomicReference<>();
        runAt("10 September 2024", () -> {
            deleteAllExternalEvents();
            final Long clientId = createClient();

            final Account classificationIncomeAccount = accountHelper
                    .createIncomeAccount(Utils.uniqueRandomStringGenerator("capitalizedincome_class_income_", 6));
            classificationIncomeAccountRef.set(classificationIncomeAccount);

            final GetCodesResponse code = codeHelper.retrieveCodeByName(LoanTransactionApiConstants.CAPITALIZED_INCOME_CLASSIFICATION_CODE);
            final PostCodeValueDataResponse classificationCode = codeHelper.createCodeValue(code.getId(),
                    new PostCodeValuesDataRequest().name(Utils.uniqueRandomStringGenerator("CLASS_", 6)).isActive(true).position(10));
            classificationIdRef.set(classificationCode.getSubResourceId());

            // Loan Product create
            final PostClassificationToIncomeAccountMappings classificationToIncomeMapping = new PostClassificationToIncomeAccountMappings()
                    .classificationCodeValueId(classificationIdRef.get())
                    .incomeAccountId(classificationIncomeAccount.getAccountID().longValue());

            final Long loanProductsResponse = createLoanProduct(create4IProgressive().enableIncomeCapitalization(true)
                    .capitalizedIncomeCalculationType(PostLoanProductsRequest.CapitalizedIncomeCalculationTypeEnum.FLAT)
                    .capitalizedIncomeStrategy(PostLoanProductsRequest.CapitalizedIncomeStrategyEnum.EQUAL_AMORTIZATION)
                    .deferredIncomeLiabilityAccountId(getAccounts().getDeferredIncomeLiabilityAccount().getAccountID().longValue())
                    .incomeFromCapitalizationAccountId(getAccounts().getFeeIncomeAccount().getAccountID().longValue())
                    .capitalizedIncomeType(PostLoanProductsRequest.CapitalizedIncomeTypeEnum.FEE)
                    .addCapitalizedIncomeClassificationToIncomeAccountMappingsItem(classificationToIncomeMapping));

            GetLoanProductsProductIdResponse getLoanProductResponse = retrieveLoanProduct(loanProductsResponse);
            assertNotNull(getLoanProductResponse);
            assertNotNull(getLoanProductResponse.getCapitalizedIncomeClassificationToIncomeAccountMappings());
            Assertions.assertEquals(1, getLoanProductResponse.getCapitalizedIncomeClassificationToIncomeAccountMappings().size());
            Assertions.assertEquals(classificationIdRef.get(), getLoanProductResponse
                    .getCapitalizedIncomeClassificationToIncomeAccountMappings().get(0).getClassificationCodeValue().getId());

            final PostCodeValueDataResponse secClassificationCode = codeHelper.createCodeValue(code.getId(),
                    new PostCodeValuesDataRequest().name(Utils.uniqueRandomStringGenerator("CLASS_", 6)).isActive(true).position(10));
            classificationIdRef.set(secClassificationCode.getSubResourceId());

            // Loan Product update
            final PutLoanProductsProductIdRequest putLoanProductRequest = new PutLoanProductsProductIdRequest();
            putLoanProductRequest.addCapitalizedIncomeClassificationToIncomeAccountMappingsItem(
                    new PostClassificationToIncomeAccountMappings().classificationCodeValueId(classificationIdRef.get())
                            .incomeAccountId(classificationIncomeAccount.getAccountID().longValue()));

            updateLoanProduct(loanProductsResponse, putLoanProductRequest);
            getLoanProductResponse = retrieveLoanProduct(loanProductsResponse);
            assertNotNull(getLoanProductResponse);
            assertNotNull(getLoanProductResponse.getCapitalizedIncomeClassificationToIncomeAccountMappings());
            Assertions.assertEquals(1, getLoanProductResponse.getCapitalizedIncomeClassificationToIncomeAccountMappings().size());
            Assertions.assertEquals(classificationIdRef.get(), getLoanProductResponse
                    .getCapitalizedIncomeClassificationToIncomeAccountMappings().get(0).getClassificationCodeValue().getId());

            Long loanId = applyForLoan(
                    applyLP2ProgressiveLoanRequest(clientId, loanProductsResponse, "10 September 2024", 1000.0, 10.0, 12, null));
            loanIdRef.set(loanId);
            approveLoan(loanId, approveLoanRequest(1000.0, "10 September 2024"));
            disburseLoan(loanId, BigDecimal.valueOf(1000.0), "10 September 2024");

            Long capitalizedIncomeTransactionId = addCapitalizedIncomeTransaction(loanId, "10 September 2024", 100.0,
                    classificationIdRef.get()).getResourceId();
            assertNotNull(capitalizedIncomeTransactionId);
        });

        runAt("20 September 2024", () -> {
            Long loanId = loanIdRef.get();
            deleteAllExternalEvents();
            executeInlineCOB(loanId);

            Long capitalizedIncomeTransactionId = addCapitalizedIncomeTransaction(loanId, "20 September 2024", 20.0).getResourceId();
            assertNotNull(capitalizedIncomeTransactionId);
        });

        runAt("30 September 2024", () -> {
            Long loanId = loanIdRef.get();
            deleteAllExternalEvents();
            executeInlineCOB(loanId);

            final GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
            final Optional<GetLoansLoanIdTransactions> optTx = loanDetails.getTransactions().stream()
                    .filter(item -> Objects.equals(Utils.getDoubleValue(item.getAmount()), 0.33)
                            && Objects.equals(item.getType().getValue(), "Capitalized Income Amortization"))
                    .findFirst();
            verifyTRJournalEntries(optTx.get().getId(), debit(getAccounts().getDeferredIncomeLiabilityAccount(), 0.33),
                    credit(classificationIncomeAccountRef.get(), 0.27), // First Capitalized Income With classification
                    credit(getAccounts().getFeeIncomeAccount(), 0.06)); // Second Capitalized Income Without
                                                                        // classification

        });
    }

}
