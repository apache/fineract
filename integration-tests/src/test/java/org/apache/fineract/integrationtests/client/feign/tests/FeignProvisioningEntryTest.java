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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.PostProvisioningCriteriaRequest;
import org.apache.fineract.client.models.PostProvisioningCriteriaResponse;
import org.apache.fineract.client.models.PostProvisioningEntriesResponse;
import org.apache.fineract.client.models.ProvisionEntryRequest;
import org.apache.fineract.client.models.ProvisioningCategoryData;
import org.apache.fineract.client.models.ProvisioningEntryData;
import org.apache.fineract.client.models.PutProvisioningEntriesRequest;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRoleHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignUserHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.accounting.Account;
import org.apache.fineract.integrationtests.common.provisioning.ProvisioningHelper;
import org.apache.fineract.integrationtests.common.provisioning.ProvisioningTransactionHelper;
import org.junit.jupiter.api.Test;

public class FeignProvisioningEntryTest extends FeignLoanTestBase {

    private static final String REVIEWER_PASSWORD = "QwE!5rTy#9uP0";

    @Test
    public void testRetrieveProvisioningEntryWithNoActiveLoansDoesNotReturn500() {

        // Create a loan product to satisfy criteria validation,
        // but do NOT disburse any loans — so m_loanproduct_provisioning_entry
        // will be empty, which is the scenario that used to cause HTTP 500.
        Long loanProductId = createLoanProduct(onePeriod30DaysNoInterest());
        assertNotNull(loanProductId);

        ArrayList<Integer> loanProducts = new ArrayList<>();
        loanProducts.add(loanProductId.intValue());

        ProvisioningTransactionHelper transactionHelper = new ProvisioningTransactionHelper();
        List<ProvisioningCategoryData> categories = transactionHelper.retrieveAllProvisioningCategories();

        Account liability = accountHelper.createLiabilityAccount("Liability_" + Utils.randomStringGenerator("", 5));
        Account expense = accountHelper.createExpenseAccount("Expense_" + Utils.randomStringGenerator("", 5));

        PostProvisioningCriteriaRequest criteriaRequest = ProvisioningHelper.buildProvisioningCriteriaRequest(loanProducts, categories,
                liability, expense);
        PostProvisioningCriteriaResponse createdCriteria = transactionHelper.createProvisioningCriteria(criteriaRequest);
        assertNotNull(createdCriteria.getResourceId());
        Long criteriaId = createdCriteria.getResourceId();

        // Create the provisioning entry
        String today = Utils.dateFormatter.format(Utils.getLocalDateOfTenant());
        ProvisionEntryRequest request = new ProvisionEntryRequest().date(today).dateFormat("dd MMMM yyyy").locale("en")
                .createjournalentries(false);
        PostProvisioningEntriesResponse created = ok(() -> fineractClient().provisioningEntries().createProvisioningEntries(request));
        assertNotNull(created);
        assertNotNull(created.getResourceId());

        // This GET used to throw 500 when no loans were disbursed (empty join result).
        // The LEFT JOIN fix ensures it now returns 200 with totalReserved = null/0.
        ProvisioningEntryData entry = ok(
                () -> fineractClient().provisioningEntries().retrieveOneProvisioningEntry(created.getResourceId()));
        assertNotNull(entry);
        assertNotNull(entry.getId());

        // Cleanup
        transactionHelper.deleteProvisioningCriteria(criteriaId);
    }

    @Test
    public void testProvisioningEntryApprovalLifecycleAndPermissions() {
        Long loanProductId = createLoanProduct(onePeriod30DaysNoInterest());
        assertNotNull(loanProductId);

        ArrayList<Integer> loanProducts = new ArrayList<>();
        loanProducts.add(loanProductId.intValue());

        ProvisioningTransactionHelper transactionHelper = new ProvisioningTransactionHelper();
        List<ProvisioningCategoryData> categories = transactionHelper.retrieveAllProvisioningCategories();

        Account liability = accountHelper.createLiabilityAccount("Liability_" + Utils.randomStringGenerator("", 5));
        Account expense = accountHelper.createExpenseAccount("Expense_" + Utils.randomStringGenerator("", 5));

        PostProvisioningCriteriaRequest criteriaRequest = ProvisioningHelper.buildProvisioningCriteriaRequest(loanProducts, categories,
                liability, expense);
        Long criteriaId = transactionHelper.createProvisioningCriteria(criteriaRequest).getResourceId();
        assertNotNull(criteriaId);

        Long reviewerRoleId = FeignRoleHelper.createRole();
        FeignRoleHelper.addPermissionsToRole(reviewerRoleId, Map.of("APPROVE_PROVISIONENTRIES", true, "REJECT_PROVISIONENTRIES", true,
                "UNDOAPPROVAL_PROVISIONENTRIES", true, "RECREATE_PROVISIONENTRIES", true, "CREATE_PROVISIONJOURNALENTRIES", true));
        String reviewerUsername = Utils.uniqueRandomStringGenerator("ProvReviewer", 4);
        Long reviewerUserId = FeignUserHelper.createUser(reviewerRoleId, null, reviewerUsername, REVIEWER_PASSWORD).getResourceId();
        FineractFeignClient reviewerClient = FineractFeignClientHelper.createNewFineractFeignClient(reviewerUsername, REVIEWER_PASSWORD);

        Long unprivilegedRoleId = FeignRoleHelper.createRole();
        String unprivilegedUsername = Utils.uniqueRandomStringGenerator("ProvNoPerm", 4);
        FeignUserHelper.createUser(unprivilegedRoleId, null, unprivilegedUsername, REVIEWER_PASSWORD);
        FineractFeignClient unprivilegedClient = FineractFeignClientHelper.createNewFineractFeignClient(unprivilegedUsername,
                REVIEWER_PASSWORD);

        LocalDate entryDate = nextAvailableProvisioningDate(transactionHelper);

        globalConfigurationHelper.manageConfigurations(GlobalConfigurationConstants.LOAN_LOSS_PROVISIONING_APPROVAL_REQUIRED, true);
        try {
            runAt(entryDate.toString(), () -> {
                String formattedDate = entryDate.format(Utils.dateFormatter);
                ProvisionEntryRequest createRequest = new ProvisionEntryRequest().date(formattedDate).dateFormat("dd MMMM yyyy")
                        .locale("en").createjournalentries(true);

                // With approval enabled, createjournalentries=true produces a DRAFT without posting.
                Long entryId = ok(() -> fineractClient().provisioningEntries().createProvisioningEntries(createRequest)).getResourceId();
                assertNotNull(entryId);

                ProvisioningEntryData draft = ok(() -> fineractClient().provisioningEntries().retrieveOneProvisioningEntry(entryId));
                assertFalse(Boolean.TRUE.equals(draft.getJournalEntry()));
                assertNotNull(draft.getStatus());
                assertEquals(100L, draft.getStatus().getId());
                assertNull(draft.getApprovedById());
                assertNull(draft.getRejectedById());

                // User without the new permissions gets 403 Forbidden.
                CallFailedRuntimeException forbiddenApprove = fail(() -> unprivilegedClient.provisioningEntries()
                        .modifyProvisioningEntry(entryId, "approveprovisioningentry", new PutProvisioningEntriesRequest()));
                assertEquals(403, forbiddenApprove.getStatus());

                CallFailedRuntimeException forbiddenReject = fail(() -> unprivilegedClient.provisioningEntries()
                        .modifyProvisioningEntry(entryId, "rejectprovisioningentry", new PutProvisioningEntriesRequest()));
                assertEquals(403, forbiddenReject.getStatus());

                CallFailedRuntimeException forbiddenUndo = fail(() -> unprivilegedClient.provisioningEntries()
                        .modifyProvisioningEntry(entryId, "undoapprovalprovisioningentry", new PutProvisioningEntriesRequest()));
                assertEquals(403, forbiddenUndo.getStatus());

                // Posting a DRAFT entry fails.
                CallFailedRuntimeException postDraftError = fail(() -> fineractClient().provisioningEntries()
                        .modifyProvisioningEntry(entryId, "createjournalentry", new PutProvisioningEntriesRequest()));
                assertDomainRuleViolation(postDraftError, "error.msg.provisioning.entry.create.journal.entries.not.in.approved.state");

                // Creator cannot self-approve.
                CallFailedRuntimeException selfApproveError = fail(() -> fineractClient().provisioningEntries()
                        .modifyProvisioningEntry(entryId, "approveprovisioningentry", new PutProvisioningEntriesRequest()));
                assertDomainRuleViolation(selfApproveError, "error.msg.provisioning.entry.approve.cannot.self.approve");

                // Reviewer rejects the entry; rejection metadata is exposed on GET.
                ok(() -> reviewerClient.provisioningEntries().modifyProvisioningEntry(entryId, "rejectprovisioningentry",
                        new PutProvisioningEntriesRequest().rejectedOnDate(formattedDate).dateFormat("dd MMMM yyyy").locale("en")));
                ProvisioningEntryData rejected = ok(() -> fineractClient().provisioningEntries().retrieveOneProvisioningEntry(entryId));
                assertNotNull(rejected.getStatus());
                assertEquals(300L, rejected.getStatus().getId());
                assertEquals(reviewerUserId, rejected.getRejectedById());
                assertEquals(reviewerUsername, rejected.getRejectedUser());
                assertEquals(entryDate, rejected.getRejectedOnDate());

                // Posting a REJECTED entry also fails.
                CallFailedRuntimeException postRejectedError = fail(() -> fineractClient().provisioningEntries()
                        .modifyProvisioningEntry(entryId, "createjournalentry", new PutProvisioningEntriesRequest()));
                assertDomainRuleViolation(postRejectedError, "error.msg.provisioning.entry.create.journal.entries.not.in.approved.state");

                // Recreating a REJECTED entry moves it back to DRAFT and clears rejection fields.
                ok(() -> fineractClient().provisioningEntries().modifyProvisioningEntry(entryId, "recreateprovisioningentry",
                        new PutProvisioningEntriesRequest()));
                ProvisioningEntryData recreated = ok(() -> fineractClient().provisioningEntries().retrieveOneProvisioningEntry(entryId));
                assertNotNull(recreated.getStatus());
                assertEquals(100L, recreated.getStatus().getId());
                assertNull(recreated.getRejectedById());
                assertNull(recreated.getRejectedUser());
                assertNull(recreated.getRejectedOnDate());

                // Reviewer approves the entry; approval metadata is exposed on GET.
                ok(() -> reviewerClient.provisioningEntries().modifyProvisioningEntry(entryId, "approveprovisioningentry",
                        new PutProvisioningEntriesRequest().approvedOnDate(formattedDate).dateFormat("dd MMMM yyyy").locale("en")));
                ProvisioningEntryData approved = ok(() -> fineractClient().provisioningEntries().retrieveOneProvisioningEntry(entryId));
                assertNotNull(approved.getStatus());
                assertEquals(200L, approved.getStatus().getId());
                assertEquals(reviewerUserId, approved.getApprovedById());
                assertEquals(reviewerUsername, approved.getApprovedUser());
                assertEquals(entryDate, approved.getApprovedOnDate());

                // Reviewer undoes approval before posting; entry returns to DRAFT and approval metadata clears.
                ok(() -> reviewerClient.provisioningEntries().modifyProvisioningEntry(entryId, "undoapprovalprovisioningentry",
                        new PutProvisioningEntriesRequest()));
                ProvisioningEntryData undone = ok(() -> fineractClient().provisioningEntries().retrieveOneProvisioningEntry(entryId));
                assertNotNull(undone.getStatus());
                assertEquals(100L, undone.getStatus().getId());
                assertNull(undone.getApprovedById());
                assertNull(undone.getApprovedUser());
                assertNull(undone.getApprovedOnDate());

                // Re-approve and post journal entries.
                ok(() -> reviewerClient.provisioningEntries().modifyProvisioningEntry(entryId, "approveprovisioningentry",
                        new PutProvisioningEntriesRequest()));
                ok(() -> fineractClient().provisioningEntries().modifyProvisioningEntry(entryId, "createjournalentry",
                        new PutProvisioningEntriesRequest()));

                // Also verify GET list exposes status and approval metadata.
                ProvisioningEntryData listed = transactionHelper.retrieveAllProvisioningEntries().getPageItems().stream()
                        .filter(item -> Objects.equals(entryId, item.getId())).findFirst().orElse(null);
                assertNotNull(listed);
                assertNotNull(listed.getStatus());
                assertEquals(200L, listed.getStatus().getId());
                assertEquals(reviewerUserId, listed.getApprovedById());
                assertEquals(reviewerUsername, listed.getApprovedUser());
                assertTrue(listed.getApprovedOnDate() != null);
            });
        } finally {
            globalConfigurationHelper.manageConfigurations(GlobalConfigurationConstants.LOAN_LOSS_PROVISIONING_APPROVAL_REQUIRED, false);
            transactionHelper.deleteProvisioningCriteria(criteriaId);
        }
    }

    private static void assertDomainRuleViolation(final CallFailedRuntimeException failure, final String expectedCode) {
        assertEquals(403, failure.getStatus(), failure.getResponseBody());
        assertEquals("validation.msg.domain.rule.violation", failure.getUserMessageGlobalisationCode(), failure.getResponseBody());
        assertTrue(failure.getResponseBody().contains(expectedCode), failure.getResponseBody());
    }

    private static LocalDate nextAvailableProvisioningDate(final ProvisioningTransactionHelper transactionHelper) {
        LocalDate base = Utils.getLocalDateOfTenant().plusDays(1);
        return transactionHelper.retrieveAllProvisioningEntries().getPageItems().stream().map(ProvisioningEntryData::getCreatedDate)
                .filter(Objects::nonNull).max(Comparator.naturalOrder()).map(d -> d.isBefore(base) ? base : d.plusDays(1)).orElse(base);
    }
}
