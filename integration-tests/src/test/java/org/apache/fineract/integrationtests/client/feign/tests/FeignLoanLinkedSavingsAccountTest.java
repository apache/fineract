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
package org.apache.fineract.integrationtests.client.feign.tests;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.math.BigDecimal;
import java.util.Map;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.client.models.PostLoansResponse;
import org.apache.fineract.client.models.PutLoansLoanIdRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignGroupHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsProductHelper;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class FeignLoanLinkedSavingsAccountTest extends FeignLoanTestBase {

    private Long loanProductId;
    private Long savingsProductId;
    private String today;

    @BeforeAll
    void createProducts() {
        loanProductId = createLoanProduct(onePeriod30DaysNoInterest());
        assertNotNull(loanProductId);
        savingsProductId = new FeignSavingsProductHelper(fineractClient()).createDefaultSavingsProduct().getResourceId();
        assertNotNull(savingsProductId);
        today = Utils.dateFormatter.format(Utils.getLocalDateOfTenant());
    }

    @Test
    void groupLoanScheduleIsCalculatedWithSavingsAccountOfSameGroup() {
        Long groupId = createActiveGroup();
        Long savingsId = createActiveGroupSavingsAccount(groupId);

        PostLoansResponse schedule = calculateLoanSchedule(groupLoanApplication(groupId).linkAccountId(savingsId));

        assertNotNull(schedule.getPeriods());
        assertFalse(schedule.getPeriods().isEmpty());
    }

    @Test
    void groupLoanWithSavingsAccountOfAnotherGroupIsRejected() {
        Long groupId = createActiveGroup();
        Long savingsId = createActiveGroupSavingsAccount(createActiveGroup());

        CallFailedRuntimeException failure = fail(() -> fineractClient().loans()
                .calculateOrSubmitLoanApplication(groupLoanApplication(groupId).linkAccountId(savingsId), (String) null));

        assertEquals(400, failure.getStatus(), failure.getResponseBody());
        assertErrorGlobalisationCode(failure, "validation.msg.loan.linked.savings.account.not.belongs.to.same.group");
    }

    @Test
    void clientLoanCanBeLinkedToSavingsAccountOfSameClientWithoutClientIdInModifyRequest() {
        Long clientId = createClient();
        Long loanId = applyForLoan(LoanRequestBuilders.applyLoan(clientId, loanProductId, today, 1000.0, 1));
        Long savingsId = new FeignSavingsHelper(fineractClient()).createApproveActivateSavings(clientId, savingsProductId, today);

        modifyLoanApplication(loanId, null, modifyRequestWithoutBorrower("individual").linkAccountId(savingsId));

        GetLoansLoanIdResponse loan = ok(() -> fineractClient().loans().retrieveOneLoan(loanId, Map.of("associations", "linkedAccount")));
        assertNotNull(loan.getLinkedAccount());
        assertEquals(savingsId, loan.getLinkedAccount().getId());
    }

    @Test
    void clientLoanWithSavingsAccountOfAnotherClientIsRejected() {
        Long clientId = createClient();
        Long savingsId = new FeignSavingsHelper(fineractClient()).createApproveActivateSavings(createClient(), savingsProductId, today);
        PostLoansRequest request = LoanRequestBuilders.applyLoan(clientId, loanProductId, today, 1000.0, 1).linkAccountId(savingsId);

        CallFailedRuntimeException failure = fail(() -> fineractClient().loans().calculateOrSubmitLoanApplication(request, (String) null));

        assertEquals(400, failure.getStatus(), failure.getResponseBody());
        assertErrorGlobalisationCode(failure, "validation.msg.loan.linked.savings.account.not.belongs.to.same.client");
    }

    @Test
    void clientLoanCannotBeModifiedToLinkSavingsAccountOfAnotherClient() {
        Long loanId = applyForLoan(LoanRequestBuilders.applyLoan(createClient(), loanProductId, today, 1000.0, 1));
        Long savingsId = new FeignSavingsHelper(fineractClient()).createApproveActivateSavings(createClient(), savingsProductId, today);

        CallFailedRuntimeException failure = fail(() -> fineractClient().loans().updateLoanApplication(loanId,
                modifyRequestWithoutBorrower("individual").linkAccountId(savingsId), (String) null));

        assertEquals(400, failure.getStatus(), failure.getResponseBody());
        assertErrorGlobalisationCode(failure, "validation.msg.loan.linked.savings.account.not.belongs.to.same.client");
    }

    @Test
    void groupLoanCannotBeModifiedToLinkSavingsAccountOfAnotherGroup() {
        Long loanId = applyForLoan(groupLoanApplication(createActiveGroup()));
        Long savingsId = createActiveGroupSavingsAccount(createActiveGroup());

        CallFailedRuntimeException failure = fail(() -> fineractClient().loans().updateLoanApplication(loanId,
                modifyRequestWithoutBorrower("group").linkAccountId(savingsId), (String) null));

        assertEquals(400, failure.getStatus(), failure.getResponseBody());
        assertErrorGlobalisationCode(failure, "validation.msg.loan.linked.savings.account.not.belongs.to.same.group");
    }

    private Long createActiveGroup() {
        Long groupId = new FeignGroupHelper(fineractClient()).createActiveGroup().getResourceId();
        assertNotNull(groupId);
        return groupId;
    }

    private Long createActiveGroupSavingsAccount(Long groupId) {
        FeignSavingsHelper savingsHelper = new FeignSavingsHelper(fineractClient());
        Long savingsId = savingsHelper.submitGroupApplication(groupId, savingsProductId, today).getSavingsId();
        savingsHelper.approveSavings(savingsId, today);
        savingsHelper.activateSavings(savingsId, today);
        return savingsId;
    }

    private PutLoansLoanIdRequest modifyRequestWithoutBorrower(String loanType) {
        return new PutLoansLoanIdRequest()//
                .productId(loanProductId)//
                .loanType(loanType)//
                .submittedOnDate(today)//
                .expectedDisbursementDate(today)//
                .principal(1000L)//
                .loanTermFrequency(1)//
                .loanTermFrequencyType(LoanTestData.RepaymentFrequencyType.MONTHS)//
                .numberOfRepayments(1)//
                .repaymentEvery(1)//
                .repaymentFrequencyType(LoanTestData.RepaymentFrequencyType.MONTHS)//
                .interestRatePerPeriod(BigDecimal.ZERO)//
                .amortizationType(LoanTestData.AmortizationType.EQUAL_INSTALLMENTS)//
                .interestType(LoanTestData.InterestType.DECLINING_BALANCE)//
                .interestCalculationPeriodType(LoanTestData.InterestCalculationPeriodType.SAME_AS_REPAYMENT_PERIOD)//
                .transactionProcessingStrategyCode(LoanTestData.TransactionProcessingStrategyCode.MIFOS_STANDARD_STRATEGY)//
                .locale(LoanTestData.LOCALE)//
                .dateFormat(LoanTestData.DATETIME_PATTERN);
    }

    private PostLoansRequest groupLoanApplication(Long groupId) {
        return LoanRequestBuilders.applyLoan(null, loanProductId, today, 1000.0, 1).groupId(groupId).loanType("group");
    }
}
