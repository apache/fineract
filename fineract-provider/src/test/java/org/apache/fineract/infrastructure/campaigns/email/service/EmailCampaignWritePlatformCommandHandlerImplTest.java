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
package org.apache.fineract.infrastructure.campaigns.email.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonElement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.campaigns.email.data.EmailCampaignValidator;
import org.apache.fineract.infrastructure.campaigns.email.domain.EmailCampaign;
import org.apache.fineract.infrastructure.campaigns.email.domain.EmailCampaignRepository;
import org.apache.fineract.infrastructure.campaigns.email.domain.EmailCampaignType;
import org.apache.fineract.infrastructure.campaigns.email.domain.EmailMessageRepository;
import org.apache.fineract.infrastructure.campaigns.email.exception.EmailCampaignMustBeClosedToBeDeletedException;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.api.JsonQuery;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.dataqueries.domain.Report;
import org.apache.fineract.infrastructure.dataqueries.domain.ReportRepository;
import org.apache.fineract.infrastructure.dataqueries.service.GenericDataService;
import org.apache.fineract.infrastructure.dataqueries.service.ReadReportingService;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EmailCampaignWritePlatformCommandHandlerImplTest {

    private static final FromJsonHelper JSON_HELPER = new FromJsonHelper();
    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 1, 15);
    private static final LocalDate SUBMITTED_ON_DATE = BUSINESS_DATE.minusDays(1);
    private static final LocalDate FUTURE_DATE = BUSINESS_DATE.plusDays(1);
    private static final Long CAMPAIGN_ID = 21L;
    private static final Long BUSINESS_RULE_ID = 3L;
    private static final Long OTHER_BUSINESS_RULE_ID = 7L;
    private static final Long STRETCHY_REPORT_ID = 4L;

    private static final String DIRECT_CAMPAIGN = """
            {"campaignName": "Newsletter", "campaignType": 1, "businessRuleId": 3, "paramValue": "{\\"officeId\\":1}",
             "emailSubject": "Hello", "emailMessage": "Dear client", "dateFormat": "dd MMMM yyyy", "locale": "en"}
            """;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private EmailCampaignRepository emailCampaignRepository;
    @Mock
    private EmailCampaignValidator emailCampaignValidator;
    @Mock
    private ReportRepository reportRepository;
    @Mock
    private EmailMessageRepository emailMessageRepository;
    @Mock
    private ClientRepositoryWrapper clientRepositoryWrapper;
    @Mock
    private ReadReportingService readReportingService;
    @Mock
    private GenericDataService genericDataService;
    @Mock
    private FromJsonHelper fromJsonHelper;

    private final AppUser currentUser = mock(AppUser.class);
    private final Report businessRule = mock(Report.class);
    private final Report otherBusinessRule = mock(Report.class);
    private final Report stretchyReport = mock(Report.class);

    private EmailCampaignWritePlatformCommandHandlerImpl service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
        service = new EmailCampaignWritePlatformCommandHandlerImpl(context, emailCampaignRepository, emailCampaignValidator,
                reportRepository, emailMessageRepository, clientRepositoryWrapper, readReportingService, genericDataService,
                fromJsonHelper);
        lenient().when(context.authenticatedUser()).thenReturn(currentUser);
        lenient().when(reportRepository.findById(BUSINESS_RULE_ID)).thenReturn(Optional.of(businessRule));
        lenient().when(reportRepository.findById(OTHER_BUSINESS_RULE_ID)).thenReturn(Optional.of(otherBusinessRule));
        lenient().when(reportRepository.findById(STRETCHY_REPORT_ID)).thenReturn(Optional.of(stretchyReport));
        lenient().when(businessRule.getId()).thenReturn(BUSINESS_RULE_ID);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private static JsonCommand command(final String json) {
        return JsonCommand.from(json, JSON_HELPER.parse(json), JSON_HELPER, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null);
    }

    // the result builder leaves the changes null when nothing changed
    private static Map<String, Object> changesOf(final CommandProcessingResult result) {
        return result.getChanges() == null ? Map.of() : result.getChanges();
    }

    private EmailCampaign create(final String json) {
        service.create(command(json));
        final ArgumentCaptor<EmailCampaign> saved = ArgumentCaptor.forClass(EmailCampaign.class);
        verify(emailCampaignRepository).saveAndFlush(saved.capture());
        return saved.getValue();
    }

    private EmailCampaign existing(final String json) {
        final EmailCampaign campaign = create(json);
        clearInvocations(emailCampaignRepository);
        when(emailCampaignRepository.findById(CAMPAIGN_ID)).thenReturn(Optional.of(campaign));
        return campaign;
    }

    private CommandProcessingResult update(final String json) {
        return service.update(CAMPAIGN_ID, command(json));
    }

    @ParameterizedTest
    @ValueSource(strings = { "Selected", "Named", "Attached" })
    void createWithAReportTheUserMayNotRunIsRejected(final String deniedReport) {
        lenient().when(businessRule.getReportName()).thenReturn("Selected");
        lenient().when(stretchyReport.getReportName()).thenReturn("Attached");
        denyReport(deniedReport);

        assertThrows(NoAuthorizationException.class, () -> service.create(command("""
                {"campaignName": "Newsletter", "campaignType": 1, "businessRuleId": 3, "stretchyReportId": 4,
                 "paramValue": "{\\"reportName\\":\\"Named\\"}", "emailSubject": "Hello", "emailMessage": "Dear client",
                 "dateFormat": "dd MMMM yyyy", "locale": "en"}
                """)));

        verify(emailCampaignRepository, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(strings = { "{\"businessRuleId\": 7, \"locale\": \"en\"}",
            "{\"paramValue\": \"{\\\"reportName\\\":\\\"Restricted\\\"}\"}" })
    void updateToAReportTheUserMayNotRunIsRejected(final String json) {
        existing(DIRECT_CAMPAIGN);
        lenient().when(otherBusinessRule.getReportName()).thenReturn("Restricted");
        denyReport("Restricted");

        assertThrows(NoAuthorizationException.class, () -> update(json));

        verify(emailCampaignRepository, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(strings = { "{\"businessRuleId\": 7, \"locale\": \"en\"}", "{\"paramValue\": \"{\\\"officeId\\\":2}\"}",
            "{\"emailMessage\": \"Hi there\"}" })
    void updateOfACampaignWithAnAttachedReportTheUserMayNotRunIsRejected(final String json) {
        existingWithAttachedReport();
        denyReport("Attached");

        assertThrows(NoAuthorizationException.class, () -> update(json));

        verify(emailCampaignRepository, never()).saveAndFlush(any());
    }

    @Test
    void renamingACampaignDoesNotNeedPermissionForItsReports() {
        final EmailCampaign campaign = existingWithAttachedReport();
        denyReport("Attached");

        update("{\"campaignName\": \"Renamed\"}");

        assertEquals("Renamed", campaign.getCampaignName());
    }

    private EmailCampaign existingWithAttachedReport() {
        lenient().when(stretchyReport.getReportName()).thenReturn("Attached");
        return existing("""
                {"campaignName": "Newsletter", "campaignType": 1, "businessRuleId": 3, "stretchyReportId": 4,
                 "paramValue": "{\\"officeId\\":1}", "emailSubject": "Hello", "emailMessage": "Dear client",
                 "dateFormat": "dd MMMM yyyy", "locale": "en"}
                """);
    }

    private void denyReport(final String reportName) {
        lenient().when(currentUser.hasNotPermissionForReport(reportName)).thenReturn(true);
    }

    @Test
    void stopsActivationBeforeValidatingDatesWhenStateIsInvalid() {
        final EmailCampaign campaign = campaignForTransition();
        doThrow(new PlatformApiDataValidationException(List.of())).when(campaign).requireNotActive(eq(FUTURE_DATE),
                any(DateTimeFormatter.class));

        assertThrows(PlatformApiDataValidationException.class,
                () -> service.activateEmailCampaign(CAMPAIGN_ID, transitionCommand("activationDate")));

        verify(campaign).requireNotActive(eq(FUTURE_DATE), any(DateTimeFormatter.class));
        verify(emailCampaignValidator, never()).validateActivationDates(any(), any());
        verify(campaign, never()).activate(any(), any(), any());
        verify(campaign, never()).isDirect();
        verify(campaign, never()).isSchedule();
        verifyNoTransitionSideEffects();
    }

    @Test
    void stopsActivationBeforeMutatingCampaignWhenDatesAreInvalid() {
        final EmailCampaign campaign = campaignForTransition();
        when(campaign.getSubmittedOnDate()).thenReturn(SUBMITTED_ON_DATE);
        doThrow(new PlatformApiDataValidationException(List.of())).when(emailCampaignValidator).validateActivationDates(SUBMITTED_ON_DATE,
                FUTURE_DATE);

        assertThrows(PlatformApiDataValidationException.class,
                () -> service.activateEmailCampaign(CAMPAIGN_ID, transitionCommand("activationDate")));

        final InOrder order = inOrder(campaign, emailCampaignValidator);
        order.verify(campaign).requireNotActive(eq(FUTURE_DATE), any(DateTimeFormatter.class));
        order.verify(emailCampaignValidator).validateActivationDates(SUBMITTED_ON_DATE, FUTURE_DATE);
        verify(campaign, never()).activate(any(), any(), any());
        verify(campaign, never()).isDirect();
        verify(campaign, never()).isSchedule();
        verifyNoTransitionSideEffects();
    }

    @Test
    void stopsClosureBeforeValidatingDatesWhenStateIsInvalid() {
        final EmailCampaign campaign = campaignForTransition();
        doThrow(new PlatformApiDataValidationException(List.of())).when(campaign).requireNotClosed();

        assertThrows(PlatformApiDataValidationException.class,
                () -> service.closeEmailCampaign(CAMPAIGN_ID, transitionCommand("closureDate")));

        verify(campaign).requireNotClosed();
        verify(emailCampaignValidator, never()).validateClosureDate(any());
        verify(campaign, never()).close(any(), any(), any());
        verifyNoTransitionSideEffects();
    }

    @Test
    void stopsClosureBeforeMutatingCampaignWhenDatesAreInvalid() {
        final EmailCampaign campaign = campaignForTransition();
        doThrow(new PlatformApiDataValidationException(List.of())).when(emailCampaignValidator).validateClosureDate(FUTURE_DATE);

        assertThrows(PlatformApiDataValidationException.class,
                () -> service.closeEmailCampaign(CAMPAIGN_ID, transitionCommand("closureDate")));

        final InOrder order = inOrder(campaign, emailCampaignValidator);
        order.verify(campaign).requireNotClosed();
        order.verify(emailCampaignValidator).validateClosureDate(FUTURE_DATE);
        verify(campaign, never()).close(any(), any(), any());
        verifyNoTransitionSideEffects();
    }

    @Test
    void stopsReactivationBeforeValidatingDatesWhenStateIsInvalid() {
        final EmailCampaign campaign = campaignForTransition();
        doThrow(new PlatformApiDataValidationException(List.of())).when(campaign).requireClosedForReactivation();

        assertThrows(PlatformApiDataValidationException.class,
                () -> service.reactivateEmailCampaign(CAMPAIGN_ID, transitionCommand("activationDate")));

        verify(campaign).requireClosedForReactivation();
        verify(emailCampaignValidator, never()).validateReactivationDates(any(), any());
        verify(campaign, never()).reactivate(any(), any(), any());
        verify(campaign, never()).isSchedule();
        verifyNoTransitionSideEffects();
    }

    @Test
    void stopsReactivationBeforeMutatingCampaignWhenDatesAreInvalid() {
        final EmailCampaign campaign = campaignForTransition();
        when(campaign.getSubmittedOnDate()).thenReturn(SUBMITTED_ON_DATE);
        doThrow(new PlatformApiDataValidationException(List.of())).when(emailCampaignValidator).validateReactivationDates(SUBMITTED_ON_DATE,
                FUTURE_DATE);

        assertThrows(PlatformApiDataValidationException.class,
                () -> service.reactivateEmailCampaign(CAMPAIGN_ID, transitionCommand("activationDate")));

        final InOrder order = inOrder(campaign, emailCampaignValidator);
        order.verify(campaign).requireClosedForReactivation();
        order.verify(emailCampaignValidator).validateReactivationDates(SUBMITTED_ON_DATE, FUTURE_DATE);
        verify(campaign, never()).reactivate(any(), any(), any());
        verify(campaign, never()).isSchedule();
        verifyNoTransitionSideEffects();
    }

    @Test
    void stopsDeletionBeforeCallingEntityWhenCampaignIsActive() {
        final EmailCampaign campaign = campaignForTransition();
        when(campaign.isActive()).thenReturn(true);

        assertThrows(EmailCampaignMustBeClosedToBeDeletedException.class, () -> service.delete(CAMPAIGN_ID));

        verify(campaign, never()).delete();
        verifyNoTransitionSideEffects();
    }

    @Test
    void stopsDeletionBeforeSavingWhenEntityRejectsIt() {
        final EmailCampaign campaign = campaignForTransition();
        doThrow(new PlatformApiDataValidationException(List.of())).when(campaign).delete();

        assertThrows(PlatformApiDataValidationException.class, () -> service.delete(CAMPAIGN_ID));

        verify(campaign).delete();
        verifyNoTransitionSideEffects();
    }

    private EmailCampaign campaignForTransition() {
        final EmailCampaign campaign = mock(EmailCampaign.class);
        when(emailCampaignRepository.findById(CAMPAIGN_ID)).thenReturn(Optional.of(campaign));
        return campaign;
    }

    private static JsonCommand transitionCommand(final String dateParameter) {
        return command("""
                {"%s":"2026-01-16","dateFormat":"yyyy-MM-dd","locale":"en"}""".formatted(dateParameter));
    }

    private void verifyNoTransitionSideEffects() {
        verify(emailCampaignRepository, never()).saveAndFlush(any());
        verifyNoInteractions(emailMessageRepository, genericDataService, readReportingService);
    }

    @Test
    void createTakesTheValuesFromTheCommand() {
        final EmailCampaign campaign = create(DIRECT_CAMPAIGN);

        assertEquals("Newsletter", campaign.getCampaignName());
        assertEquals(1, campaign.getCampaignType());
        assertSame(businessRule, campaign.getBusinessRuleId());
        assertEquals("{\"officeId\":1}", campaign.getParamValue());
        assertEquals("Hello", campaign.getEmailSubject());
        assertEquals("Dear client", campaign.getEmailMessage());
        assertEquals(BUSINESS_DATE, campaign.getSubmittedOnDate());
        assertSame(currentUser, campaign.getSubmittedBy());
        assertTrue(campaign.isPending());
        assertEquals("pdf", campaign.getEmailAttachmentFileFormat());
        assertEquals("", campaign.getStretchyReportParamMap());
        assertNull(campaign.getStretchyReport());
        assertEquals("", campaign.getRecurrence());
        assertNull(campaign.getRecurrenceStartDate());
    }

    @Test
    void createUsesTheAttachmentFormatAndStretchyReportFromTheCommand() {
        final EmailCampaign campaign = create("""
                {"campaignName": "Newsletter", "campaignType": 1, "businessRuleId": 3, "paramValue": "{}",
                 "emailSubject": "Hello", "emailMessage": "Dear client", "stretchyReportId": 4,
                 "emailAttachmentFileFormatId": 3, "dateFormat": "dd MMMM yyyy", "locale": "en"}
                """);

        assertEquals("csv", campaign.getEmailAttachmentFileFormat());
        assertSame(stretchyReport, campaign.getStretchyReport());
        assertEquals("{}", campaign.getStretchyReportParamMap());
    }

    @Test
    void createUsesTheSubmittedOnDateFromTheCommand() {
        final EmailCampaign campaign = create("""
                {"campaignName": "Newsletter", "campaignType": 1, "businessRuleId": 3, "paramValue": "{}",
                 "emailSubject": "Hello", "emailMessage": "Dear client", "submittedOnDate": "10 January 2026",
                 "dateFormat": "dd MMMM yyyy", "locale": "en"}
                """);

        assertEquals(LocalDate.of(2026, 1, 10), campaign.getSubmittedOnDate());
    }

    @Test
    void createOfAScheduledCampaignParsesTheStartDateWithTheDateFormat() {
        final EmailCampaign campaign = create("""
                {"campaignName": "Newsletter", "campaignType": 2, "businessRuleId": 3, "paramValue": "{}",
                 "emailSubject": "Hello", "emailMessage": "Dear client", "recurrence": "FREQ=DAILY",
                 "recurrenceStartDate": "10 January 2099 10:30", "dateFormat": "dd MMMM yyyy HH:mm", "locale": "en"}
                """);

        assertEquals("FREQ=DAILY", campaign.getRecurrence());
        assertEquals(LocalDateTime.of(2099, 1, 10, 10, 30), campaign.getRecurrenceStartDate());
    }

    @Test
    void createOfAScheduledCampaignWithoutAStartDateStartsNow() {
        final EmailCampaign campaign = create("""
                {"campaignName": "Newsletter", "campaignType": 2, "businessRuleId": 3, "paramValue": "{}",
                 "emailSubject": "Hello", "emailMessage": "Dear client", "recurrence": "FREQ=DAILY",
                 "dateFormat": "dd MMMM yyyy", "locale": "en"}
                """);

        assertNotNull(campaign.getRecurrenceStartDate());
    }

    @Test
    void updateAppliesAndReportsTheChangedNameAndMessage() {
        final EmailCampaign campaign = existing(DIRECT_CAMPAIGN);

        final CommandProcessingResult result = update("""
                {"emailMessage": "Hi there", "campaignName": "Renamed", "dateFormat": "dd MMMM yyyy", "locale": "en"}
                """);

        assertEquals(List.of("campaignName", "emailMessage"), List.copyOf(result.getChanges().keySet()));
        assertEquals("Renamed", campaign.getCampaignName());
        assertEquals("Hi there", campaign.getEmailMessage());
        verify(emailCampaignRepository).saveAndFlush(campaign);
    }

    @Test
    void updateWithUnchangedValuesReportsNothingAndDoesNotSave() {
        existing(DIRECT_CAMPAIGN);

        final CommandProcessingResult result = update("""
                {"campaignName": "Newsletter", "emailMessage": "Dear client", "campaignType": 1, "businessRuleId": 3,
                 "dateFormat": "dd MMMM yyyy", "locale": "en"}
                """);

        assertEquals(Map.of(), changesOf(result));
        verify(emailCampaignRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateWithAnEmptyMessageClearsItAndReportsTheEmptyString() {
        final EmailCampaign campaign = existing(DIRECT_CAMPAIGN);

        final CommandProcessingResult result = update("""
                {"emailMessage": "", "dateFormat": "dd MMMM yyyy", "locale": "en"}
                """);

        assertEquals(Map.of("emailMessage", ""), result.getChanges());
        assertNull(campaign.getEmailMessage());
    }

    @Test
    void updateReportsTheCampaignTypeAsAnEnum() {
        final EmailCampaign campaign = existing(DIRECT_CAMPAIGN);

        final CommandProcessingResult result = update("""
                {"campaignType": 3, "dateFormat": "dd MMMM yyyy", "locale": "en"}
                """);

        assertEquals(Map.of("campaignType", EmailCampaignType.TRIGGERED), result.getChanges());
        assertEquals(3, campaign.getCampaignType());
    }

    @Test
    void updateOfTheBusinessRuleReportsTheIdAsTextAndLinksTheNewReport() {
        final EmailCampaign campaign = existing(DIRECT_CAMPAIGN);

        final CommandProcessingResult result = update("""
                {"businessRuleId": 7, "dateFormat": "dd MMMM yyyy", "locale": "en"}
                """);

        assertEquals(Map.of("businessRuleId", "7"), result.getChanges());
        assertSame(otherBusinessRule, campaign.getBusinessRuleId());
    }

    /**
     * Documents existing behaviour: the email subject is not part of the update.
     */
    @Test
    void updateIgnoresTheEmailSubject() {
        final EmailCampaign campaign = existing(DIRECT_CAMPAIGN);

        final CommandProcessingResult result = update("""
                {"emailSubject": "New subject", "dateFormat": "dd MMMM yyyy", "locale": "en"}
                """);

        assertEquals(Map.of(), changesOf(result));
        assertEquals("Hello", campaign.getEmailSubject());
    }

    @Test
    void updateOfTheStartDateReportsItWithTheDateFormatAndLocale() {
        final EmailCampaign campaign = existing("""
                {"campaignName": "Newsletter", "campaignType": 2, "businessRuleId": 3, "paramValue": "{}",
                 "emailSubject": "Hello", "emailMessage": "Dear client", "recurrence": "FREQ=DAILY",
                 "recurrenceStartDate": "10 January 2099 10:30", "dateFormat": "dd MMMM yyyy HH:mm", "locale": "en"}
                """);

        final CommandProcessingResult result = update("""
                {"recurrenceStartDate": "11 January 2099 08:00", "dateFormat": "dd MMMM yyyy HH:mm",
                 "timeFormat": "dd MMMM yyyy HH:mm", "locale": "en"}
                """);

        assertEquals(List.of("recurrenceStartDate", "dateFormat", "locale"), List.copyOf(result.getChanges().keySet()));
        assertEquals("11 January 2099 08:00", result.getChanges().get("recurrenceStartDate"));
        assertEquals("dd MMMM yyyy HH:mm", result.getChanges().get("dateFormat"));
        assertEquals("en", result.getChanges().get("locale"));
        assertEquals(LocalDateTime.of(2099, 1, 11, 8, 0), campaign.getRecurrenceStartDate());
    }

    @Test
    void updateOfTheStartDateWithoutATimeFormatSucceeds() {
        final EmailCampaign campaign = existing("""
                {"campaignName": "Newsletter", "campaignType": 2, "businessRuleId": 3, "paramValue": "{}",
                 "emailSubject": "Hello", "emailMessage": "Dear client", "recurrence": "FREQ=DAILY",
                 "recurrenceStartDate": "10 January 2099 10:30", "dateFormat": "dd MMMM yyyy HH:mm", "locale": "en"}
                """);

        final CommandProcessingResult result = update("""
                {"recurrenceStartDate": "11 January 2099 08:00", "dateFormat": "dd MMMM yyyy HH:mm", "locale": "en"}
                """);

        assertEquals(List.of("recurrenceStartDate", "dateFormat", "locale"), List.copyOf(result.getChanges().keySet()));
        assertEquals("11 January 2099 08:00", result.getChanges().get("recurrenceStartDate"));
        assertEquals("dd MMMM yyyy HH:mm", result.getChanges().get("dateFormat"));
        assertEquals("en", result.getChanges().get("locale"));
        assertEquals(LocalDateTime.of(2099, 1, 11, 8, 0), campaign.getRecurrenceStartDate());
        verify(emailCampaignRepository).saveAndFlush(campaign);
    }

    @Test
    void updateOfTheStartDateWithUnchangedValueReportsNothingAndDoesNotSave() {
        final EmailCampaign campaign = existing("""
                {"campaignName": "Newsletter", "campaignType": 2, "businessRuleId": 3, "paramValue": "{}",
                 "emailSubject": "Hello", "emailMessage": "Dear client", "recurrence": "FREQ=DAILY",
                 "recurrenceStartDate": "10 January 2099 10:30", "dateFormat": "dd MMMM yyyy HH:mm", "locale": "en"}
                """);

        final CommandProcessingResult result = update("""
                {"recurrenceStartDate": "10 January 2099 10:30", "dateFormat": "dd MMMM yyyy HH:mm", "locale": "en"}
                """);

        assertEquals(Map.of(), changesOf(result));
        assertEquals(LocalDateTime.of(2099, 1, 10, 10, 30), campaign.getRecurrenceStartDate());
        verify(emailCampaignRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateWithoutStartDatePreservesExistingStartDate() {
        final EmailCampaign campaign = existing("""
                {"campaignName": "Newsletter", "campaignType": 2, "businessRuleId": 3, "paramValue": "{}",
                 "emailSubject": "Hello", "emailMessage": "Dear client", "recurrence": "FREQ=DAILY",
                 "recurrenceStartDate": "10 January 2099 10:30", "dateFormat": "dd MMMM yyyy HH:mm", "locale": "en"}
                """);

        final CommandProcessingResult result = update("""
                {"campaignName": "Renamed Campaign", "dateFormat": "dd MMMM yyyy", "locale": "en"}
                """);

        assertEquals(Map.of("campaignName", "Renamed Campaign"), result.getChanges());
        assertEquals("Renamed Campaign", campaign.getCampaignName());
        assertEquals(LocalDateTime.of(2099, 1, 10, 10, 30), campaign.getRecurrenceStartDate());
        verify(emailCampaignRepository).saveAndFlush(campaign);
    }

    @Test
    void previewDoesNotRunAReportTheUserMayNotRun() {
        final String json = """
                {"paramValue": "{\\"reportName\\":\\"Restricted Report\\",\\"officeId\\":\\"1\\"}", "emailMessage": "x"}
                """;
        when(fromJsonHelper.extractStringNamed(any(String.class), any(JsonElement.class)))
                .thenAnswer(i -> JSON_HELPER.extractStringNamed(i.getArgument(0), i.getArgument(1)));
        when(currentUser.hasNotPermissionForReport("Restricted Report")).thenReturn(true);

        assertThrows(NoAuthorizationException.class,
                () -> service.previewMessage(JsonQuery.from(json, JSON_HELPER.parse(json), fromJsonHelper)));
        verify(readReportingService, never()).retrieveGenericResultSetForSmsEmailCampaign(any(), any(), any());
    }
}
