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
package org.apache.fineract.accounting.provisioning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepository;
import org.apache.fineract.accounting.journalentry.service.ProvisionJournalEntryWritePlatformService;
import org.apache.fineract.accounting.provisioning.data.ProvisioningEntryData;
import org.apache.fineract.accounting.provisioning.domain.ProvisioningEntry;
import org.apache.fineract.accounting.provisioning.domain.ProvisioningEntryRepository;
import org.apache.fineract.accounting.provisioning.domain.ProvisioningEntryStatus;
import org.apache.fineract.accounting.provisioning.exception.InvalidProvisioningEntryStateTransitionException;
import org.apache.fineract.accounting.provisioning.serialization.ProvisioningEntriesDefinitionJsonDeserializer;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.OfficeRepository;
import org.apache.fineract.organisation.provisioning.data.ProvisioningCriteriaData;
import org.apache.fineract.organisation.provisioning.domain.ProvisioningCategoryRepository;
import org.apache.fineract.organisation.provisioning.service.ProvisioningCriteriaReadPlatformService;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRepository;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProvisioningEntryApprovalLifecycleTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 1, 20);

    @Mock
    private ProvisioningEntriesReadPlatformService provisioningEntriesReadPlatformService;
    @Mock
    private ProvisioningCriteriaReadPlatformService provisioningCriteriaReadPlatformService;
    @Mock
    private LoanProductRepository loanProductRepository;
    @Mock
    private GLAccountRepository glAccountRepository;
    @Mock
    private OfficeRepository officeRepository;
    @Mock
    private ProvisioningCategoryRepository provisioningCategoryRepository;
    @Mock
    private PlatformSecurityContext platformSecurityContext;
    @Mock
    private ProvisioningEntryRepository provisioningEntryRepository;
    @Mock
    private ProvisionJournalEntryWritePlatformService journalEntryWritePlatformService;
    @Mock
    private ConfigurationDomainService configurationDomainService;

    private ProvisioningEntriesWritePlatformService writePlatformService;
    private AppUser creatorUser;
    private AppUser reviewerUser;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));

        final FromJsonHelper fromJsonHelper = new FromJsonHelper();
        final ProvisioningEntriesDefinitionJsonDeserializer deserializer = new ProvisioningEntriesDefinitionJsonDeserializer(
                fromJsonHelper);

        this.writePlatformService = new ProvisioningEntriesWritePlatformServiceJpaRepositoryImpl(
                this.provisioningEntriesReadPlatformService, this.provisioningCriteriaReadPlatformService, this.loanProductRepository,
                this.glAccountRepository, this.officeRepository, this.provisioningCategoryRepository, this.platformSecurityContext,
                this.provisioningEntryRepository, this.journalEntryWritePlatformService, deserializer, fromJsonHelper,
                this.configurationDomainService);

        this.creatorUser = mock(AppUser.class);
        this.reviewerUser = mock(AppUser.class);
        lenient().when(this.creatorUser.getId()).thenReturn(1L);
        lenient().when(this.reviewerUser.getId()).thenReturn(2L);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private void enableApprovalWorkflow() {
        when(this.configurationDomainService.isLoanLossProvisioningApprovalRequired()).thenReturn(true);
    }

    private void disableApprovalWorkflow() {
        when(this.configurationDomainService.isLoanLossProvisioningApprovalRequired()).thenReturn(false);
    }

    private void stubDirectCreatePrerequisites() {
        when(this.platformSecurityContext.authenticatedUser()).thenReturn(this.creatorUser);
        when(this.provisioningEntryRepository.findByProvisioningEntryDate(any())).thenReturn(null);
        when(this.provisioningEntriesReadPlatformService.retrieveLoanProductsProvisioningData(any())).thenReturn(Collections.emptyList());
    }

    private void stubCreateCommandPrerequisites() {
        stubDirectCreatePrerequisites();
        when(this.provisioningCriteriaReadPlatformService.retrieveAllProvisioningCriterias())
                .thenReturn(Collections.singletonList(ProvisioningCriteriaData.toLookup(1L, "Test Criteria", "creator")));
    }

    private void actAsReviewer() {
        when(this.platformSecurityContext.authenticatedUser()).thenReturn(this.reviewerUser);
    }

    private ProvisioningEntry createRealDraftEntry(final Long simulatedId, final LocalDate date) {
        stubCreateCommandPrerequisites();
        this.writePlatformService.createProvisioningEntries(createCommand(date, null));

        final ArgumentCaptor<ProvisioningEntry> captor = ArgumentCaptor.forClass(ProvisioningEntry.class);
        verify(this.provisioningEntryRepository, org.mockito.Mockito.atLeastOnce()).saveAndFlush(captor.capture());
        final List<ProvisioningEntry> savedEntries = captor.getAllValues();
        final ProvisioningEntry entry = savedEntries.get(savedEntries.size() - 1);

        entry.setId(simulatedId);
        when(this.provisioningEntryRepository.findById(simulatedId)).thenReturn(Optional.of(entry));
        clearInvocations(this.provisioningEntryRepository, this.journalEntryWritePlatformService);
        return entry;
    }

    private JsonCommand createCommand(final LocalDate date, final Boolean createJournalEntries) {
        final StringBuilder json = new StringBuilder("{\"date\": \"").append(date)
                .append("\", \"locale\": \"en\", \"dateFormat\": \"yyyy-MM-dd\"");
        if (createJournalEntries != null) {
            json.append(", \"createjournalentries\": ").append(createJournalEntries);
        }
        json.append("}");
        return jsonCommand(json.toString());
    }

    private JsonCommand jsonCommand(final String json) {
        final JsonElement parsed = JsonParser.parseString(json);
        return JsonCommand.from(json, parsed, new FromJsonHelper(), null, null, null, null, null, null, null, null, null, null, null, null,
                null, null);
    }

    private JsonCommand emptyCommand() {
        return jsonCommand("{}");
    }

    private JsonCommand emptyBodyCommand() {
        return JsonCommand.from("", null, new FromJsonHelper(), null, null, null, null, null, null, null, null, null, null, null, null,
                null, null);
    }

    private void stubNoPriorJournaledEntry() {
        when(this.provisioningEntriesReadPlatformService.retrieveExistingProvisioningIdDateWithJournals()).thenReturn(null);
    }

    @Test
    void whenConfigIsDisabled_createWithImmediatePostingPostsDirectly() {
        disableApprovalWorkflow();
        stubDirectCreatePrerequisites();
        stubNoPriorJournaledEntry();

        final ProvisioningEntry entry = this.writePlatformService.createProvisioningEntry(LocalDate.of(2026, 1, 10), true);

        assertThat(entry).isNotNull();
        verify(this.provisioningEntryRepository).saveAndFlush(entry);
        verify(this.journalEntryWritePlatformService).createProvisioningJournalEntries(entry);
    }

    @Test
    void whenConfigIsDisabled_postingDraftDirectlySucceeds() {
        disableApprovalWorkflow();
        final ProvisioningEntry entry = createRealDraftEntry(1L, LocalDate.of(2026, 1, 10));
        stubNoPriorJournaledEntry();

        assertThatCode(() -> this.writePlatformService.createProvisioningJournalEntries(1L, emptyCommand())).doesNotThrowAnyException();
        verify(this.journalEntryWritePlatformService).createProvisioningJournalEntries(entry);
    }

    @Test
    void whenConfigIsDisabled_reviewCommandsAreRejected() {
        disableApprovalWorkflow();

        assertThatThrownBy(() -> this.writePlatformService.approveProvisioningEntry(1L, emptyCommand()))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.approve.approval.not.enabled");

        assertThatThrownBy(() -> this.writePlatformService.rejectProvisioningEntry(1L, emptyCommand()))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.reject.approval.not.enabled");

        assertThatThrownBy(() -> this.writePlatformService.undoProvisioningEntryApproval(1L, emptyCommand()))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.undo.approval.approval.not.enabled");
    }

    @Test
    void whenConfigIsEnabled_createWithImmediatePostingSavesDraftWithoutPosting() {
        enableApprovalWorkflow();
        stubDirectCreatePrerequisites();

        final ProvisioningEntry entry = this.writePlatformService.createProvisioningEntry(LocalDate.of(2026, 1, 10), true);

        assertThat(entry.status()).isEqualTo(ProvisioningEntryStatus.DRAFT);
        assertThat(entry.getIsJournalEntryCreated()).isNotEqualTo(Boolean.TRUE);
        verify(this.provisioningEntryRepository).saveAndFlush(entry);
        verifyNoInteractions(this.journalEntryWritePlatformService);
    }

    @Test
    void whenConfigIsEnabled_apiCreateWithCreateJournalEntriesTrueSavesDraftWithoutPosting() {
        enableApprovalWorkflow();
        stubCreateCommandPrerequisites();

        this.writePlatformService.createProvisioningEntries(createCommand(LocalDate.of(2026, 1, 11), true));

        final ArgumentCaptor<ProvisioningEntry> captor = ArgumentCaptor.forClass(ProvisioningEntry.class);
        verify(this.provisioningEntryRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().status()).isEqualTo(ProvisioningEntryStatus.DRAFT);
        verifyNoInteractions(this.journalEntryWritePlatformService);
    }

    @Test
    void newlyCreatedDraftEntry_cannotHaveJournalEntriesCreatedAndNothingIsPosted() {
        enableApprovalWorkflow();
        createRealDraftEntry(1L, LocalDate.of(2026, 1, 10));

        assertThatThrownBy(() -> this.writePlatformService.createProvisioningJournalEntries(1L, emptyCommand()))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.create.journal.entries.not.in.approved.state");

        verify(this.provisioningEntryRepository, never()).saveAndFlush(any());
        verifyNoInteractions(this.journalEntryWritePlatformService);
    }

    @Test
    void approvingDraftEntryByDifferentUser_allowsJournalEntriesToBeCreated() {
        enableApprovalWorkflow();
        final ProvisioningEntry entry = createRealDraftEntry(2L, LocalDate.of(2026, 1, 10));
        stubNoPriorJournaledEntry();
        actAsReviewer();

        this.writePlatformService.approveProvisioningEntry(2L, emptyCommand());

        assertThat(entry.status()).isEqualTo(ProvisioningEntryStatus.APPROVED);
        assertThat(entry.getApprovedByUser()).isSameAs(this.reviewerUser);
        assertThat(entry.getApprovedOnDate()).isEqualTo(BUSINESS_DATE);

        assertThatCode(() -> this.writePlatformService.createProvisioningJournalEntries(2L, emptyCommand())).doesNotThrowAnyException();
        verify(this.journalEntryWritePlatformService).createProvisioningJournalEntries(entry);
    }

    @Test
    void selfApproval_isRejected() {
        enableApprovalWorkflow();
        createRealDraftEntry(3L, LocalDate.of(2026, 1, 10));
        stubNoPriorJournaledEntry();

        assertThatThrownBy(() -> this.writePlatformService.approveProvisioningEntry(3L, emptyCommand()))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.approve.cannot.self.approve");

        verify(this.provisioningEntryRepository, never()).saveAndFlush(any());
    }

    @Test
    void approvingEntryDatedOnOrBeforeLatestPostedEntry_isRejected() {
        enableApprovalWorkflow();
        createRealDraftEntry(4L, LocalDate.of(2026, 1, 10));
        when(this.provisioningEntriesReadPlatformService.retrieveExistingProvisioningIdDateWithJournals())
                .thenReturn(new ProvisioningEntryData().setId(99L).setCreatedDate(LocalDate.of(2026, 1, 10)).setJournalEntry(true));

        assertThatThrownBy(() -> this.writePlatformService.approveProvisioningEntry(4L, emptyCommand()))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.approve.entry.date.not.after.last.posted");

        verify(this.provisioningEntryRepository, never()).saveAndFlush(any());
    }

    @Test
    void approvingAndRejectingWithEmptyBody_defaultsToBusinessDate() {
        enableApprovalWorkflow();
        final ProvisioningEntry first = createRealDraftEntry(5L, LocalDate.of(2026, 1, 10));
        stubNoPriorJournaledEntry();
        actAsReviewer();

        this.writePlatformService.approveProvisioningEntry(5L, emptyBodyCommand());
        assertThat(first.status()).isEqualTo(ProvisioningEntryStatus.APPROVED);
        assertThat(first.getApprovedOnDate()).isEqualTo(BUSINESS_DATE);

        final ProvisioningEntry second = createRealDraftEntry(6L, LocalDate.of(2026, 1, 11));
        actAsReviewer();

        this.writePlatformService.rejectProvisioningEntry(6L, emptyBodyCommand());
        assertThat(second.status()).isEqualTo(ProvisioningEntryStatus.REJECTED);
        assertThat(second.getRejectedOnDate()).isEqualTo(BUSINESS_DATE);
    }

    @Test
    void approvingOrRejectingWithInvalidDatesOrUnknownParams_fails() {
        enableApprovalWorkflow();
        createRealDraftEntry(7L, LocalDate.of(2026, 1, 10));
        stubNoPriorJournaledEntry();
        actAsReviewer();

        final JsonCommand beforeEntryDate = jsonCommand(
                "{\"approvedOnDate\": \"2026-01-09\", \"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\"}");
        assertThatThrownBy(() -> this.writePlatformService.approveProvisioningEntry(7L, beforeEntryDate))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.approve.date.before.entry.date");

        final JsonCommand futureDate = jsonCommand(
                "{\"approvedOnDate\": \"2026-01-21\", \"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\"}");
        assertThatThrownBy(() -> this.writePlatformService.approveProvisioningEntry(7L, futureDate))
                .isInstanceOf(PlatformApiDataValidationException.class);

        final JsonCommand unknownParam = jsonCommand("{\"unexpected\": true}");
        assertThatThrownBy(() -> this.writePlatformService.approveProvisioningEntry(7L, unknownParam))
                .isInstanceOf(UnsupportedParameterException.class);

        final JsonCommand rejectBeforeEntryDate = jsonCommand(
                "{\"rejectedOnDate\": \"2026-01-09\", \"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\"}");
        assertThatThrownBy(() -> this.writePlatformService.rejectProvisioningEntry(7L, rejectBeforeEntryDate))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.reject.date.before.entry.date");

        assertThatThrownBy(() -> this.writePlatformService.undoProvisioningEntryApproval(7L, unknownParam))
                .isInstanceOf(UnsupportedParameterException.class);
    }

    @Test
    void rejectedEntry_cannotHaveJournalEntriesCreatedAndNothingIsPosted() {
        enableApprovalWorkflow();
        createRealDraftEntry(8L, LocalDate.of(2026, 1, 10));
        actAsReviewer();
        this.writePlatformService.rejectProvisioningEntry(8L, emptyCommand());
        clearInvocations(this.provisioningEntryRepository, this.journalEntryWritePlatformService);

        assertThatThrownBy(() -> this.writePlatformService.createProvisioningJournalEntries(8L, emptyCommand()))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.create.journal.entries.not.in.approved.state");

        verify(this.provisioningEntryRepository, never()).saveAndFlush(any());
        verifyNoInteractions(this.journalEntryWritePlatformService);
    }

    @Test
    void rejectedEntry_canBeRegeneratedBackToDraftAndThenApproved() {
        enableApprovalWorkflow();
        final ProvisioningEntry entry = createRealDraftEntry(9L, LocalDate.of(2026, 1, 10));
        stubNoPriorJournaledEntry();
        actAsReviewer();

        this.writePlatformService.rejectProvisioningEntry(9L, emptyCommand());
        assertThat(entry.status()).isEqualTo(ProvisioningEntryStatus.REJECTED);
        assertThat(entry.getRejectedByUser()).isSameAs(this.reviewerUser);
        assertThat(entry.getRejectedOnDate()).isEqualTo(BUSINESS_DATE);

        this.writePlatformService.reCreateProvisioningEntries(9L, emptyCommand());
        assertThat(entry.status()).isEqualTo(ProvisioningEntryStatus.DRAFT);
        assertThat(entry.getRejectedByUser()).isNull();
        assertThat(entry.getRejectedOnDate()).isNull();

        this.writePlatformService.approveProvisioningEntry(9L, emptyCommand());
        assertThat(entry.status()).isEqualTo(ProvisioningEntryStatus.APPROVED);
    }

    @Test
    void approvedEntry_cannotBeRegeneratedOrRejectedOrReApproved() {
        enableApprovalWorkflow();
        createRealDraftEntry(10L, LocalDate.of(2026, 1, 10));
        stubNoPriorJournaledEntry();
        actAsReviewer();
        this.writePlatformService.approveProvisioningEntry(10L, emptyCommand());

        assertThatThrownBy(() -> this.writePlatformService.reCreateProvisioningEntries(10L, emptyCommand()))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.recreate.not.in.draft.or.rejected.state");

        assertThatThrownBy(() -> this.writePlatformService.rejectProvisioningEntry(10L, emptyCommand()))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.reject.not.in.draft.state");

        assertThatThrownBy(() -> this.writePlatformService.approveProvisioningEntry(10L, emptyCommand()))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.approve.not.in.draft.state");
    }

    @Test
    void undoApproval_beforeAndAfterJournalEntries() {
        enableApprovalWorkflow();
        final ProvisioningEntry entry = createRealDraftEntry(11L, LocalDate.of(2026, 1, 10));
        stubNoPriorJournaledEntry();
        actAsReviewer();

        this.writePlatformService.approveProvisioningEntry(11L, emptyCommand());
        this.writePlatformService.undoProvisioningEntryApproval(11L, emptyCommand());

        assertThat(entry.status()).isEqualTo(ProvisioningEntryStatus.DRAFT);
        assertThat(entry.getApprovedByUser()).isNull();
        assertThat(entry.getApprovedOnDate()).isNull();

        assertThatThrownBy(() -> this.writePlatformService.createProvisioningJournalEntries(11L, emptyCommand()))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.create.journal.entries.not.in.approved.state");

        this.writePlatformService.approveProvisioningEntry(11L, emptyCommand());
        entry.setIsJournalEntryCreated(true);

        assertThatThrownBy(() -> this.writePlatformService.undoProvisioningEntryApproval(11L, emptyCommand()))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.undo.approval.journal.entries.already.created");
    }

    @Test
    void undoApproval_onDraftOrRejected_fails() {
        enableApprovalWorkflow();
        createRealDraftEntry(12L, LocalDate.of(2026, 1, 10));
        actAsReviewer();

        assertThatThrownBy(() -> this.writePlatformService.undoProvisioningEntryApproval(12L, emptyCommand()))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.undo.approval.not.in.approved.state");

        this.writePlatformService.rejectProvisioningEntry(12L, emptyCommand());

        assertThatThrownBy(() -> this.writePlatformService.undoProvisioningEntryApproval(12L, emptyCommand()))
                .isInstanceOf(InvalidProvisioningEntryStateTransitionException.class)
                .extracting(e -> ((InvalidProvisioningEntryStateTransitionException) e).getGlobalisationMessageCode())
                .isEqualTo("error.msg.provisioning.entry.undo.approval.not.in.approved.state");
    }
}
