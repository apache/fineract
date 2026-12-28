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
package org.apache.fineract.integrationtests.client;

import static org.apache.fineract.integrationtests.client.feign.modules.ClientTestData.DEFAULT_ACTIVATION_DATE;

import java.math.BigDecimal;
import java.util.List;
import org.apache.fineract.client.models.NoteCreateResponse;
import org.apache.fineract.client.models.NoteData;
import org.apache.fineract.client.models.NoteDeleteResponse;
import org.apache.fineract.client.models.NoteUpdateResponse;
import org.apache.fineract.client.models.PostLoansLoanIdRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.client.models.PostLoansRequestCollateralData;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignCollateralHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignGroupHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignNoteHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsProductHelper;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestData;
import org.apache.fineract.integrationtests.common.loans.LoanProductTestBuilder;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class NotesTest extends FeignLoanTestBase {

    private static final int NOT_FOUND = 404;
    private static final String CLIENTS = "clients";
    private static final String GROUPS = "groups";
    private static final String LOANS = "loans";
    private static final String SAVINGS = "savings";
    private static final String LOAN_TRANSACTIONS = "loanTransactions";
    private static final String LOAN_CLIENT_ACTIVATION_DATE = "01 January 2012";
    private static final String LOAN_TRANSACTION_DATE = "02 April 2012";
    private static final String DISBURSE_NOTE = "DISBURSE NOTE";

    private FeignNoteHelper noteHelper;
    private FeignGroupHelper groupHelper;
    private FeignCollateralHelper collateralHelper;
    private FeignSavingsProductHelper savingsProductHelper;
    private FeignSavingsHelper savingsHelper;

    @BeforeAll
    public void setup() {
        noteHelper = new FeignNoteHelper(fineractClient());
        groupHelper = new FeignGroupHelper(fineractClient());
        collateralHelper = new FeignCollateralHelper(fineractClient());
        savingsProductHelper = new FeignSavingsProductHelper(fineractClient());
        savingsHelper = new FeignSavingsHelper(fineractClient());
    }

    @Test
    public void testClientNoteCrud() {
        Long clientId = createClient(DEFAULT_ACTIVATION_DATE);
        Assertions.assertNotNull(clientId);

        verifyNoteCrud(CLIENTS, clientId, "this is a test note");
    }

    @Test
    public void testGroupNoteCrud() {
        Long groupId = groupHelper.createGroup().getGroupId();
        Assertions.assertNotNull(groupId);

        verifyNoteCrud(GROUPS, groupId, "this is a test group note");
    }

    @Test
    public void testLoanNoteCrud() {
        final Long loanId = createLoanApplication();

        verifyNoteCrud(LOANS, loanId, "this is a test loan note");
    }

    @Test
    public void testLoanTransactionNoteCrud() {
        final Long loanId = createLoanApplication();
        Long loanTransactionId = createActiveLoanTransaction(loanId);
        Assertions.assertNotNull(loanTransactionId);

        verifyNoteCrud(LOAN_TRANSACTIONS, loanTransactionId, "this is a test loan transaction note");
    }

    @Test
    public void testSavingsNoteCrud() {
        final String testDate = "01 January 2012";

        final Long clientID = createClient(testDate);
        final Long savingsProductId = savingsProductHelper
                .createSavingsProduct(SavingsRequestBuilders.savingsProduct(SavingsTestData.InterestCompoundingPeriodType.DAILY,
                        SavingsTestData.InterestPostingPeriodType.DAILY, SavingsTestData.InterestCalculationType.DAILY_BALANCE))
                .getResourceId();
        final Long savingsId = savingsHelper.submitApplication(clientID, savingsProductId, testDate).getSavingsId();
        Assertions.assertNotNull(savingsId);

        verifyNoteCrud(SAVINGS, savingsId, "this is a test Savings note");
    }

    @Test
    public void testGroupSavingsNoteCrud() {
        final Long savingsId = createGroupSavingsApplication();

        verifyNoteCrud(SAVINGS, savingsId, "this is a test group Savings note");
    }

    private void verifyNoteCrud(String resourceType, Long resourceId, String noteText) {
        NoteCreateResponse noteCreateResponse = noteHelper.addNote(resourceType, resourceId, noteText);
        Assertions.assertNotNull(noteCreateResponse);
        Long noteId = noteCreateResponse.getResourceId();
        Assertions.assertNotNull(noteId);

        NoteData noteData = noteHelper.getNote(resourceType, resourceId, noteId);
        Assertions.assertEquals(noteText, noteData.getNote());

        String updatedNoteText = "updated " + noteText;
        NoteUpdateResponse noteUpdateResponse = noteHelper.updateNote(resourceType, resourceId, noteId, updatedNoteText);
        Assertions.assertNotNull(noteUpdateResponse);

        noteData = noteHelper.getNote(resourceType, resourceId, noteId);
        Assertions.assertEquals(updatedNoteText, noteData.getNote());

        NoteDeleteResponse noteDeleteResponse = noteHelper.deleteNote(resourceType, resourceId, noteId);
        Assertions.assertNotNull(noteDeleteResponse);

        Assertions.assertEquals(NOT_FOUND, noteHelper.getNoteExpectingError(resourceType, resourceId, noteId).getStatus());
    }

    private Long createLoanApplication() {
        final Long clientID = createClient(LOAN_CLIENT_ACTIVATION_DATE);
        final Long loanProductID = createLoanProduct(new LoanProductTestBuilder().buildRequest());
        final Long loanId = applyForLoanApplication(clientID, loanProductID);
        Assertions.assertNotNull(loanId);
        return loanId;
    }

    private Long createGroupSavingsApplication() {
        final Long groupId = groupHelper.createActiveGroup().getResourceId();
        Assertions.assertNotNull(groupId);

        final Long savingsProductId = savingsProductHelper
                .createSavingsProduct(SavingsRequestBuilders.savingsProduct(SavingsTestData.InterestCompoundingPeriodType.DAILY,
                        SavingsTestData.InterestPostingPeriodType.DAILY, SavingsTestData.InterestCalculationType.DAILY_BALANCE))
                .getResourceId();
        final Long savingsId = savingsHelper.submitGroupApplication(groupId, savingsProductId, "01 January 2012").getSavingsId();
        Assertions.assertNotNull(savingsId);
        return savingsId;
    }

    private Long applyForLoanApplication(final Long clientID, final Long loanProductID) {
        final Long collateralId = collateralHelper.createCollateralProduct().getResourceId();
        Assertions.assertNotNull(collateralId);
        final Long clientCollateralId = collateralHelper.createClientCollateral(clientID, collateralId).getResourceId();
        Assertions.assertNotNull(clientCollateralId);

        final PostLoansRequest loanApplication = LoanRequestBuilders
                .legacyIndividualApplication(clientID, loanProductID, "5000", 5, BigDecimal.valueOf(2), "04 April 2012")//
                .submittedOnDate("02 April 2012")//
                .amortizationType(LoanTestData.AmortizationType.EQUAL_PRINCIPAL)//
                .interestType(LoanTestData.InterestType.FLAT)//
                .collateral(List.of(new PostLoansRequestCollateralData().clientCollateralId(clientCollateralId).quantity(BigDecimal.ONE)));
        return applyForLoan(loanApplication);
    }

    private Long createActiveLoanTransaction(final Long loanId) {
        approveLoan(loanId, new PostLoansLoanIdRequest().approvedOnDate(LOAN_TRANSACTION_DATE).locale(LoanTestData.LOCALE)
                .dateFormat(LoanTestData.DATETIME_PATTERN));
        disburseLoan(loanId,
                LoanRequestBuilders
                        .disburseLoanWithNetDisbursalAmount(LOAN_TRANSACTION_DATE, getLoanDetails(loanId).getNetDisbursalAmount())
                        .note(DISBURSE_NOTE));
        return makeLoanRepayment(loanId, "repayment", LOAN_TRANSACTION_DATE, 100.0).getResourceId();
    }
}
