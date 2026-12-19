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

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.apache.fineract.accounting.common.AccountingConstants;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.StandingInstructionsHistoryApi.RetrieveAllStandingInstructionHistoryQueryParams;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetFinancialActivityAccountsResponse;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetPageItemsStandingInstructionSwagger;
import org.apache.fineract.client.models.GetStandingInstructionHistoryPageItemsResponse;
import org.apache.fineract.client.models.GetStandingInstructionsResponse;
import org.apache.fineract.client.models.PostFinancialActivityAccountsRequest;
import org.apache.fineract.client.models.PostLoansLoanIdRequest;
import org.apache.fineract.client.models.PostLoansRequestChargeData;
import org.apache.fineract.client.models.StandingInstructionUpdateRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignFinancialActivityAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsProductHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsTransactionHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ChargeRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.FeignErrors;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.SchedulerJobHelper;
import org.apache.fineract.portfolio.account.PortfolioAccountType;
import org.apache.fineract.portfolio.account.domain.AccountTransferType;
import org.apache.fineract.portfolio.account.domain.StandingInstructionStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class StandingInstructionLoanAccountTest extends FeignLoanTestBase {

    private static final Integer LOAN_ACCOUNT_TYPE = PortfolioAccountType.LOAN.getValue();
    private static final Integer LOAN_REPAYMENT = AccountTransferType.LOAN_REPAYMENT.getValue();

    private static FineractFeignClient client;
    private static FeignSavingsHelper savingsHelper;
    private static FeignSavingsProductHelper savingsProductHelper;
    private static FeignSavingsTransactionHelper savingsTransactionHelper;
    private static FeignFinancialActivityAccountHelper financialActivityAccountHelper;

    @BeforeAll
    public static void setupSavingsHelpers() {
        client = FineractFeignClientHelper.getFineractFeignClient();
        savingsHelper = new FeignSavingsHelper(client);
        savingsProductHelper = new FeignSavingsProductHelper(client);
        savingsTransactionHelper = new FeignSavingsTransactionHelper(client);
        financialActivityAccountHelper = new FeignFinancialActivityAccountHelper(FineractFeignClientHelper.getFineractFeignClient());
    }

    @AfterEach
    public void deleteFinancialActivityMappings() {
        for (GetFinancialActivityAccountsResponse mapping : financialActivityAccountHelper.getAllMappings()) {
            financialActivityAccountHelper.deleteMapping(mapping.getId());
        }
    }

    @Test
    public void standingInstructionCreatedAtDisbursementIsListedByLoanAccount() {
        runAt("01 March 2023", () -> {
            Long clientId = createClient();
            Long loanId = createDisbursedLoanWithStandingInstruction(clientId);

            List<GetPageItemsStandingInstructionSwagger> withoutTransferType = listStandingInstructions(null, null, loanId);
            assertEquals(1, withoutTransferType.size());
            assertEquals(loanId, withoutTransferType.get(0).getToAccount().getId());
            assertEquals(LOAN_REPAYMENT, withoutTransferType.get(0).getTransferType().getId());

            List<GetPageItemsStandingInstructionSwagger> withTransferType = listStandingInstructions(LOAN_REPAYMENT, null, loanId);
            assertEquals(1, withTransferType.size());
            assertEquals(loanId, withTransferType.get(0).getToAccount().getId());

            List<GetPageItemsStandingInstructionSwagger> withClient = listStandingInstructions(null, clientId, loanId);
            assertEquals(1, withClient.size());
        });
    }

    @Test
    public void standingInstructionJobPaysLoanDuesAndHistoryIsListedByLoanAccount() {
        Long[] ids = new Long[2];
        runAt("01 March 2023", () -> {
            ids[0] = createClient();
            ids[1] = createDisbursedLoanWithStandingInstruction(ids[0]);
        });
        Long loanId = ids[1];

        runAt("31 March 2023", () -> {
            SchedulerJobHelper.executeAndAwaitJob("Execute Standing Instruction");

            GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            assertTrue(loan.getStatus().getClosedObligationsMet(), "Loan should be repaid by the standing instruction");

            RetrieveAllStandingInstructionHistoryQueryParams queryParams = new RetrieveAllStandingInstructionHistoryQueryParams()
                    .fromAccountId(loanId).fromAccountType(LOAN_ACCOUNT_TYPE);
            List<GetStandingInstructionHistoryPageItemsResponse> history = List.copyOf(
                    ok(() -> client.standingInstructionsHistory().retrieveAllStandingInstructionHistory(queryParams)).getPageItems());
            assertEquals(1, history.size());
            assertEquals(0, BigDecimal.valueOf(1000).compareTo(BigDecimal.valueOf(history.get(0).getAmount())));
        });
    }

    @Test
    public void undoDisbursalRequiresDisabledStandingInstruction() {
        runAt("01 March 2023", () -> {
            Long clientId = createClient();
            Long loanId = createDisbursedLoanWithStandingInstruction(clientId);

            List<GetPageItemsStandingInstructionSwagger> instructions = listStandingInstructions(null, clientId, loanId);

            assertEquals(1, instructions.size());

            Long instructionId = instructions.get(0).getId();

            assertEquals(StandingInstructionStatus.ACTIVE.getValue(), instructions.get(0).getStatus().getId());
            assertUndoDisbursalRejected(loanId);

            ok(() -> client.standingInstructions().updateStandingInstruction(instructionId, "update",
                    new StandingInstructionUpdateRequest().status(StandingInstructionStatus.DISABLED.getValue())));

            assertEquals(StandingInstructionStatus.DISABLED.getValue(),
                    listStandingInstructions(null, clientId, loanId).get(0).getStatus().getId());

            undoDisbursement(loanId);

            GetLoansLoanIdResponse loan = getLoanDetails(loanId);
            assertEquals("loanStatusType.approved", loan.getStatus().getCode());
            assertTrue(loan.getStatus().getWaitingForDisbursal());

            List<GetPageItemsStandingInstructionSwagger> instructionsAfterUndo = listStandingInstructions(null, clientId, loanId);
            assertEquals(1, instructionsAfterUndo.size());
            assertEquals(instructionId, instructionsAfterUndo.get(0).getId());
            assertEquals(StandingInstructionStatus.DISABLED.getValue(), instructionsAfterUndo.get(0).getStatus().getId());
        });
    }

    @Test
    public void redisbursalAfterUndoReactivatesTheDisabledStandingInstruction() {
        runAt("01 March 2023", () -> {
            Long clientId = createClient();
            Long loanId = createDisbursedLoanWithStandingInstruction(clientId);

            List<GetPageItemsStandingInstructionSwagger> instructions = listStandingInstructions(null, clientId, loanId);
            assertEquals(1, instructions.size());

            Long instructionId = instructions.get(0).getId();

            assertEquals(StandingInstructionStatus.ACTIVE.getValue(), instructions.get(0).getStatus().getId());
            assertUndoDisbursalRejected(loanId);

            ok(() -> client.standingInstructions().updateStandingInstruction(instructionId, "update",
                    new StandingInstructionUpdateRequest().status(StandingInstructionStatus.DISABLED.getValue())));

            undoDisbursement(loanId);

            List<GetPageItemsStandingInstructionSwagger> instructionsAfterUndo = listStandingInstructions(null, clientId, loanId);
            assertEquals(1, instructionsAfterUndo.size());
            assertEquals(instructionId, instructionsAfterUndo.get(0).getId());
            assertEquals(StandingInstructionStatus.DISABLED.getValue(), instructionsAfterUndo.get(0).getStatus().getId());

            disburseLoan(loanId, BigDecimal.valueOf(1000), "01 March 2023");
            assertEquals(0, BigDecimal.valueOf(1000).compareTo(getLoanDetails(loanId).getSummary().getPrincipalDisbursed()));

            List<GetPageItemsStandingInstructionSwagger> instructionsAfterRedisbursal = listStandingInstructions(null, clientId, loanId);
            assertEquals(1, instructionsAfterRedisbursal.size());
            assertEquals(instructionId, instructionsAfterRedisbursal.get(0).getId());
            assertEquals(StandingInstructionStatus.ACTIVE.getValue(), instructionsAfterRedisbursal.get(0).getStatus().getId());
        });
    }

    @Test
    public void secondTrancheOfLoanWithStandingInstructionIsDisbursed() {
        Long[] ids = new Long[1];
        runAt("10 March 2023", () -> {
            Long clientId = createClient();
            ids[0] = createDisbursedLoanWithStandingInstruction(clientId, 600);

            disburseLoan(ids[0], BigDecimal.valueOf(400), "10 March 2023");

            assertEquals(0, BigDecimal.valueOf(1000).compareTo(getLoanDetails(ids[0]).getSummary().getPrincipalDisbursed()));
            List<GetPageItemsStandingInstructionSwagger> instructions = listStandingInstructions(null, clientId, ids[0]);
            assertEquals(1, instructions.size());
            assertEquals(StandingInstructionStatus.ACTIVE.getValue(), instructions.get(0).getStatus().getId());
        });

        runAt("31 March 2023", () -> {
            SchedulerJobHelper.executeAndAwaitJob("Execute Standing Instruction");

            assertTrue(getLoanDetails(ids[0]).getStatus().getClosedObligationsMet(), "The instruction should repay both tranches");
        });
    }

    @Test
    public void undoLastDisbursalKeepsTheStandingInstruction() {
        Long[] ids = new Long[1];
        runAt("10 March 2023", () -> {
            Long clientId = createClient();
            ids[0] = createDisbursedLoanWithStandingInstruction(clientId, 600);
            Long instructionId = listStandingInstructions(null, clientId, ids[0]).get(0).getId();
            disburseLoan(ids[0], BigDecimal.valueOf(400), "10 March 2023");

            undoLastDisbursement(ids[0]);

            assertEquals(0, BigDecimal.valueOf(600).compareTo(getLoanDetails(ids[0]).getSummary().getPrincipalDisbursed()));
            List<GetPageItemsStandingInstructionSwagger> instructions = listStandingInstructions(null, clientId, ids[0]);
            assertEquals(1, instructions.size());
            assertEquals(instructionId, instructions.get(0).getId());
            assertEquals(StandingInstructionStatus.ACTIVE.getValue(), instructions.get(0).getStatus().getId());
        });

        runAt("31 March 2023", () -> {
            SchedulerJobHelper.executeAndAwaitJob("Execute Standing Instruction");

            assertTrue(getLoanDetails(ids[0]).getStatus().getClosedObligationsMet(), "The instruction should repay the first tranche");
        });
    }

    @Test
    public void secondTrancheLeavesADisabledStandingInstructionDisabled() {
        runAt("10 March 2023", () -> {
            Long clientId = createClient();
            Long loanId = createDisbursedLoanWithStandingInstruction(clientId, 600);
            Long instructionId = listStandingInstructions(null, clientId, loanId).get(0).getId();
            ok(() -> client.standingInstructions().updateStandingInstruction(instructionId, "update",
                    new StandingInstructionUpdateRequest().status(StandingInstructionStatus.DISABLED.getValue())));

            disburseLoan(loanId, BigDecimal.valueOf(400), "10 March 2023");

            List<GetPageItemsStandingInstructionSwagger> instructions = listStandingInstructions(null, clientId, loanId);
            assertEquals(1, instructions.size());
            assertEquals(StandingInstructionStatus.DISABLED.getValue(), instructions.get(0).getStatus().getId());
        });
    }

    @Test
    public void secondTrancheAfterDeletingTheStandingInstructionCreatesANewOne() {
        runAt("10 March 2023", () -> {
            Long clientId = createClient();
            Long loanId = createDisbursedLoanWithStandingInstruction(clientId, 600);
            Long instructionId = listStandingInstructions(null, clientId, loanId).get(0).getId();
            ok(() -> client.standingInstructions().updateStandingInstruction(instructionId, "delete",
                    new StandingInstructionUpdateRequest()));

            disburseLoan(loanId, BigDecimal.valueOf(400), "10 March 2023");

            List<GetPageItemsStandingInstructionSwagger> active = listStandingInstructions(null, clientId, loanId).stream()
                    .filter(instruction -> StandingInstructionStatus.ACTIVE.getValue().equals(instruction.getStatus().getId())).toList();
            assertEquals(1, active.size());
        });
    }

    @Test
    public void trancheFeeIsTakenFromLinkedSavingsOnlyWhenItsTrancheIsDisbursed() {
        runAt("10 March 2023", () -> {
            Long clientId = createClient();
            Long savingsId = createFundedSavingsAccount(clientId);
            Long loanProductId = createLoanProduct(
                    createOnePeriod30DaysLongNoInterestPeriodicAccrualProduct().disallowExpectedDisbursements(false)
                            .allowApprovedDisbursedAmountsOverApplied(false).overAppliedCalculationType(null).overAppliedNumber(null));
            mapLiabilityTransferFinancialActivity(loanProductId);
            Long chargeId = chargesHelper.createCharge(ChargeRequestBuilders.loanTrancheDisbursementAccountTransferFee(10)).getResourceId();
            Long loanId = applyForLoan(applyLoanRequest(clientId, loanProductId, "01 March 2023", 1000.0, 1).linkAccountId(savingsId)
                    .disbursementData(List.of(LoanRequestBuilders.applyTrancheDetail("01 March 2023", 600),
                            LoanRequestBuilders.applyTrancheDetail("10 March 2023", 400)))
                    .charges(List.of(new PostLoansRequestChargeData().chargeId(chargeId).amount(BigDecimal.TEN))));
            approveLoan(loanId, approveLoanRequest(1000.0, "01 March 2023"));

            disburseLoan(loanId, BigDecimal.valueOf(600), "01 March 2023");

            assertSavingsBalance(savingsId, "4990");

            disburseLoan(loanId, BigDecimal.valueOf(400), "10 March 2023");

            assertSavingsBalance(savingsId, "4980");

            // Paid tranche fees are missing from the loan summary, so the after-test cleanup cannot close this loan
            undoDisbursement(loanId);
        });
    }

    private void assertSavingsBalance(Long savingsId, String expected) {
        BigDecimal balance = savingsHelper.getSavingsDetails(savingsId).getSummary().getAccountBalance();
        assertEquals(0, new BigDecimal(expected).compareTo(balance), "Savings balance was " + balance);
    }

    private void assertUndoDisbursalRejected(Long loanId) {
        CallFailedRuntimeException failure = fail(
                () -> client.loans().handleCommandsLoan(loanId, new PostLoansLoanIdRequest(), Map.of("command", "undoDisbursal")));
        assertEquals(403, failure.getStatus());
        assertErrorGlobalisationCode(failure, "error.msg.loan.undo.disbursal.standing.instruction.exists");
        assertEquals(
                "Undo disbursal is not allowed for loan " + loanId
                        + " because it has active standing instructions. Disable them and try again.",
                FeignErrors.firstError(failure).defaultUserMessage());
        assertEquals(Boolean.TRUE, getLoanDetails(loanId).getStatus().getActive());
    }

    private Long createDisbursedLoanWithStandingInstruction(Long clientId) {
        return createDisbursedLoanWithStandingInstruction(clientId, 1000);
    }

    private Long createDisbursedLoanWithStandingInstruction(Long clientId, int disbursedAmount) {
        Long savingsId = createFundedSavingsAccount(clientId);

        Long loanProductId = createLoanProduct(createOnePeriod30DaysLongNoInterestPeriodicAccrualProduct());
        mapLiabilityTransferFinancialActivity(loanProductId);
        Long loanId = applyForLoan(applyLoanRequest(clientId, loanProductId, "01 March 2023", 1000.0, 1)
                .createStandingInstructionAtDisbursement(true).linkAccountId(savingsId));
        approveLoan(loanId, approveLoanRequest(1000.0, "01 March 2023"));
        disburseLoan(loanId, BigDecimal.valueOf(disbursedAmount), "01 March 2023");
        return loanId;
    }

    private Long createFundedSavingsAccount(Long clientId) {
        Long savingsProductId = savingsProductHelper.createSavingsProduct(SavingsRequestBuilders.defaultSavingsProduct()).getResourceId();
        Long savingsId = savingsHelper.createApproveActivateSavings(clientId, savingsProductId, "01 March 2023");
        savingsTransactionHelper.deposit(savingsId, "5000", "01 March 2023");
        return savingsId;
    }

    private void mapLiabilityTransferFinancialActivity(Long loanProductId) {
        if (!financialActivityAccountHelper.getAllMappings().isEmpty()) {
            return;
        }
        Long fundSourceAccountId = retrieveLoanProduct(loanProductId).getAccountingMappings().getFundSourceAccount().getId();
        financialActivityAccountHelper.createMapping(new PostFinancialActivityAccountsRequest()
                .financialActivityId((long) AccountingConstants.FinancialActivity.LIABILITY_TRANSFER.getValue())
                .glAccountId(fundSourceAccountId));
    }

    private List<GetPageItemsStandingInstructionSwagger> listStandingInstructions(Integer transferType, Long clientId, Long loanId) {
        GetStandingInstructionsResponse response = ok(() -> client.standingInstructions().retrieveAllStandingInstructions(null, null, null,
                null, null, transferType, null, clientId, loanId, LOAN_ACCOUNT_TYPE));
        return List.copyOf(response.getPageItems());
    }
}
