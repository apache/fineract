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
package org.apache.fineract.portfolio.group.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.commands.service.CommandProcessingService;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatRepositoryWrapper;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksWritePlatformService;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.organisation.staff.domain.StaffRepositoryWrapper;
import org.apache.fineract.portfolio.account.service.AccountNumberGenerator;
import org.apache.fineract.portfolio.calendar.domain.CalendarInstanceRepository;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.group.data.CenterCreateRequest;
import org.apache.fineract.portfolio.group.data.CenterUpdateRequest;
import org.apache.fineract.portfolio.group.data.GroupActivateRequest;
import org.apache.fineract.portfolio.group.data.GroupCreateRequest;
import org.apache.fineract.portfolio.group.data.GroupCreateResponse;
import org.apache.fineract.portfolio.group.data.GroupDataValidator;
import org.apache.fineract.portfolio.group.data.GroupUpdateRequest;
import org.apache.fineract.portfolio.group.data.GroupUpdateResponse;
import org.apache.fineract.portfolio.group.domain.Group;
import org.apache.fineract.portfolio.group.domain.GroupLevel;
import org.apache.fineract.portfolio.group.domain.GroupLevelRepository;
import org.apache.fineract.portfolio.group.domain.GroupRepositoryWrapper;
import org.apache.fineract.portfolio.group.domain.GroupTypes;
import org.apache.fineract.portfolio.group.exception.InvalidGroupStateTransitionException;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.service.LoanOfficerService;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GroupingTypesWritePlatformServiceJpaRepositoryImplTest {

    private final GroupDataValidator groupDataValidator = new GroupDataValidator();

    @BeforeEach
    void setBusinessDate() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 1, 1))));
    }

    @AfterEach
    void resetContext() {
        ThreadLocalContextUtil.reset();
    }

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private GroupRepositoryWrapper groupRepository;
    @Mock
    private ClientRepositoryWrapper clientRepositoryWrapper;
    @Mock
    private OfficeRepositoryWrapper officeRepositoryWrapper;
    @Mock
    private StaffRepositoryWrapper staffRepository;
    @Mock
    private NoteRepository noteRepository;
    @Mock
    private GroupLevelRepository groupLevelRepository;
    @Mock
    private LoanRepositoryWrapper loanRepositoryWrapper;
    @Mock
    private CodeValueRepositoryWrapper codeValueRepository;
    @Mock
    private CommandProcessingService commandProcessingService;
    @Mock
    private CalendarInstanceRepository calendarInstanceRepository;
    @Mock
    private ConfigurationDomainService configurationDomainService;
    @Mock
    private SavingsAccountRepositoryWrapper savingsAccountRepositoryWrapper;
    @Mock
    private AccountNumberFormatRepositoryWrapper accountNumberFormatRepository;
    @Mock
    private AccountNumberGenerator accountNumberGenerator;
    @Mock
    private EntityDatatableChecksWritePlatformService entityDatatableChecksWritePlatformService;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private LoanOfficerService loanOfficerService;
    @Mock
    private ExternalIdFactory externalIdFactory;

    @Mock
    private Group group;
    @Mock
    private Office office;
    @Mock
    private GroupLevel groupLevel;

    @Test
    void updateCenterRejectsActivationDateBeforeSubmittedOnDateWithCenterErrorCode() {
        GroupingTypesWritePlatformServiceJpaRepositoryImpl service = new GroupingTypesWritePlatformServiceJpaRepositoryImpl(context,
                groupRepository, clientRepositoryWrapper, officeRepositoryWrapper, staffRepository, noteRepository, groupLevelRepository,
                loanRepositoryWrapper, codeValueRepository, commandProcessingService, calendarInstanceRepository,
                configurationDomainService, savingsAccountRepositoryWrapper, accountNumberFormatRepository, accountNumberGenerator,
                entityDatatableChecksWritePlatformService, businessEventNotifierService, loanOfficerService, externalIdFactory,
                groupDataValidator);

        when(groupRepository.findOneWithNotFoundDetection(1L)).thenReturn(group);
        when(group.getOffice()).thenReturn(office);
        when(office.getHierarchy()).thenReturn(".");
        when(office.getOpeningLocalDate()).thenReturn(LocalDate.of(1990, 1, 1));
        when(group.getGroupLevel()).thenReturn(groupLevel);

        CenterUpdateRequest request = CenterUpdateRequest.builder().centerId(1L).name("Center A").submittedOnDate("04 March 2011")
                .activationDate("01 January 2011").dateFormat("dd MMMM yyyy").build();

        GeneralPlatformDomainRuleException exception = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> service.updateCenter(request));
        assertThat(exception.getGlobalisationMessageCode()).isEqualTo("error.msg.center.activation.date.before.submitted.date");
    }

    @Test
    void updateGroupThrowsWhenActivationDateBeforeOfficeOpeningDate() {
        GroupingTypesWritePlatformServiceJpaRepositoryImpl service = new GroupingTypesWritePlatformServiceJpaRepositoryImpl(context,
                groupRepository, clientRepositoryWrapper, officeRepositoryWrapper, staffRepository, noteRepository, groupLevelRepository,
                loanRepositoryWrapper, codeValueRepository, commandProcessingService, calendarInstanceRepository,
                configurationDomainService, savingsAccountRepositoryWrapper, accountNumberFormatRepository, accountNumberGenerator,
                entityDatatableChecksWritePlatformService, businessEventNotifierService, loanOfficerService, externalIdFactory,
                groupDataValidator);

        when(groupRepository.findOneWithNotFoundDetection(1L)).thenReturn(group);
        when(group.getOffice()).thenReturn(office);
        when(office.getHierarchy()).thenReturn(".");
        when(office.getOpeningLocalDate()).thenReturn(LocalDate.of(2000, 1, 1));
        when(group.getGroupLevel()).thenReturn(groupLevel);
        when(groupLevel.getLevelName()).thenReturn("Group");

        GroupUpdateRequest request = GroupUpdateRequest.builder().groupId(1L).activationDate("04 March 1990").dateFormat("dd MMMM yyyy")
                .build();

        assertThrows(InvalidGroupStateTransitionException.class, () -> service.updateGroup(request));
    }

    @Test
    void updateGroupThrowsWhenActivationDateBeforeSubmittedOnDate() {
        GroupingTypesWritePlatformServiceJpaRepositoryImpl service = new GroupingTypesWritePlatformServiceJpaRepositoryImpl(context,
                groupRepository, clientRepositoryWrapper, officeRepositoryWrapper, staffRepository, noteRepository, groupLevelRepository,
                loanRepositoryWrapper, codeValueRepository, commandProcessingService, calendarInstanceRepository,
                configurationDomainService, savingsAccountRepositoryWrapper, accountNumberFormatRepository, accountNumberGenerator,
                entityDatatableChecksWritePlatformService, businessEventNotifierService, loanOfficerService, externalIdFactory,
                groupDataValidator);

        when(groupRepository.findOneWithNotFoundDetection(1L)).thenReturn(group);
        when(group.getOffice()).thenReturn(office);
        when(office.getHierarchy()).thenReturn(".");
        when(office.getOpeningLocalDate()).thenReturn(LocalDate.of(1990, 1, 1));
        when(group.getGroupLevel()).thenReturn(groupLevel);

        GroupUpdateRequest request = GroupUpdateRequest.builder().groupId(1L).submittedOnDate("04 March 2011")
                .activationDate("01 January 2011").dateFormat("dd MMMM yyyy").build();

        assertThrows(GeneralPlatformDomainRuleException.class, () -> service.updateGroup(request));
    }

    @Test
    void updateGroupIgnoresCenterIdWhenGroupIsSuperParent() {
        GroupingTypesWritePlatformServiceJpaRepositoryImpl service = new GroupingTypesWritePlatformServiceJpaRepositoryImpl(context,
                groupRepository, clientRepositoryWrapper, officeRepositoryWrapper, staffRepository, noteRepository, groupLevelRepository,
                loanRepositoryWrapper, codeValueRepository, commandProcessingService, calendarInstanceRepository,
                configurationDomainService, savingsAccountRepositoryWrapper, accountNumberFormatRepository, accountNumberGenerator,
                entityDatatableChecksWritePlatformService, businessEventNotifierService, loanOfficerService, externalIdFactory,
                groupDataValidator);

        // Center level as seeded: no parent level, super parent.
        final GroupLevel centerLevel = new GroupLevel(null, true, "Center", true, false);
        final Group otherCenter = mock(Group.class);

        when(groupRepository.findOneWithNotFoundDetection(1L)).thenReturn(group);
        when(groupRepository.findOneWithNotFoundDetection(2L)).thenReturn(otherCenter);
        when(group.getOffice()).thenReturn(office);
        when(office.getHierarchy()).thenReturn(".");
        when(group.getGroupLevel()).thenReturn(centerLevel);
        when(group.getParent()).thenReturn(null);
        when(otherCenter.isOfficeIdentifiedBy(any())).thenReturn(true);
        when(otherCenter.getGroupLevel()).thenReturn(centerLevel);

        GroupUpdateRequest request = GroupUpdateRequest.builder().groupId(1L).name("Center A").centerId(2L).build();

        GroupUpdateResponse response = assertDoesNotThrow(() -> service.updateGroup(request));

        verify(group, never()).setParent(any());
        assertThat(response.getChanges()).doesNotContainKey(GroupUpdateRequest.Fields.centerId);
    }

    @Test
    void createGroupParsesUnderscoreLocaleLikeLegacyDid() {
        ExternalIdFactory externalIdFactory = new ExternalIdFactory(configurationDomainService);
        GroupingTypesWritePlatformServiceJpaRepositoryImpl service = new GroupingTypesWritePlatformServiceJpaRepositoryImpl(context,
                groupRepository, clientRepositoryWrapper, officeRepositoryWrapper, staffRepository, noteRepository, groupLevelRepository,
                loanRepositoryWrapper, codeValueRepository, commandProcessingService, calendarInstanceRepository,
                configurationDomainService, savingsAccountRepositoryWrapper, accountNumberFormatRepository, accountNumberGenerator,
                entityDatatableChecksWritePlatformService, businessEventNotifierService, loanOfficerService, externalIdFactory,
                groupDataValidator);

        when(officeRepositoryWrapper.findOneWithNotFoundDetection(1L)).thenReturn(office);
        when(office.getId()).thenReturn(1L);
        when(office.getOpeningLocalDate()).thenReturn(LocalDate.of(2000, 1, 1));
        when(groupLevelRepository.findById(any())).thenReturn(Optional.of(groupLevel));
        when(groupLevel.isCenter()).thenReturn(false);

        // "en_GB" is the legacy underscore form Fineract clients send; Locale.forLanguageTag would silently
        // resolve this to the root locale instead, and "04 March 2011" would then fail to parse.
        GroupCreateRequest request = GroupCreateRequest.builder() //
                .name("Pending Group") //
                .officeId(1L) //
                .accountNo("GRP001") //
                .active(false) //
                .activationDate("04 March 2011") //
                .locale("en_GB") //
                .dateFormat("dd MMMM yyyy") //
                .build();

        GroupCreateResponse response = assertDoesNotThrow(() -> service.createGroup(request));

        assertThat(response.getOfficeId()).isEqualTo(1L);
    }

    @Test
    void createGroupRejectsActivationWhenMakerCheckerIsEnabled() {
        ExternalIdFactory externalIdFactory = new ExternalIdFactory(configurationDomainService);
        GroupingTypesWritePlatformServiceJpaRepositoryImpl service = new GroupingTypesWritePlatformServiceJpaRepositoryImpl(context,
                groupRepository, clientRepositoryWrapper, officeRepositoryWrapper, staffRepository, noteRepository, groupLevelRepository,
                loanRepositoryWrapper, codeValueRepository, commandProcessingService, calendarInstanceRepository,
                configurationDomainService, savingsAccountRepositoryWrapper, accountNumberFormatRepository, accountNumberGenerator,
                entityDatatableChecksWritePlatformService, businessEventNotifierService, loanOfficerService, externalIdFactory,
                groupDataValidator);

        when(officeRepositoryWrapper.findOneWithNotFoundDetection(1L)).thenReturn(office);
        when(office.getId()).thenReturn(1L);
        when(office.getOpeningLocalDate()).thenReturn(LocalDate.of(2000, 1, 1));
        when(groupLevelRepository.findById(any())).thenReturn(Optional.of(groupLevel));
        when(groupLevel.isCenter()).thenReturn(false);
        when(groupLevel.isGroup()).thenReturn(true);
        when(configurationDomainService.retrieveMinAllowedClientsInGroup()).thenReturn(0);
        when(configurationDomainService.retrieveMaxAllowedClientsInGroup()).thenReturn(100);
        // Maker-checker enabled for ACTIVATE_GROUP: the legacy JsonCommand path parks the command for checker
        // approval; the typed path has nowhere to park it yet, so it must reject instead of activating anyway.
        when(commandProcessingService.validateRollbackCommand(any(), any())).thenReturn(true);

        GroupCreateRequest request = GroupCreateRequest.builder() //
                .name("Active Group") //
                .officeId(1L) //
                .accountNo("GRP002") //
                .active(true) //
                .activationDate("04 March 2011") //
                .dateFormat("dd MMMM yyyy") //
                .build();

        assertThrows(GeneralPlatformDomainRuleException.class, () -> service.createGroup(request));
    }

    @Test
    void createGroupRejectsFutureActivationDateBeforeSaving() {
        GroupingTypesWritePlatformServiceJpaRepositoryImpl service = createService();
        stubCreationLookups(GroupTypes.GROUP);

        GroupCreateRequest request = GroupCreateRequest.builder().name("Active Group").officeId(1L).active(true)
                .activationDate("2026-01-02").dateFormat("yyyy-MM-dd").build();

        assertFutureActivationDatePreventsCreation(() -> service.createGroup(request));
    }

    @Test
    void createCenterRejectsFutureActivationDateBeforeSaving() {
        GroupingTypesWritePlatformServiceJpaRepositoryImpl service = createService();
        stubCreationLookups(GroupTypes.CENTER);

        CenterCreateRequest request = CenterCreateRequest.builder().name("Active Center").officeId(1L).active(true)
                .activationDate("2026-01-02").dateFormat("yyyy-MM-dd").build();

        assertFutureActivationDatePreventsCreation(() -> service.createCenter(request));
    }

    @Test
    void activateGroupRejectsFutureDateBeforeActivating() {
        GroupingTypesWritePlatformServiceJpaRepositoryImpl service = createService();
        stubActivationLookups();
        when(group.getSubmittedOnDate()).thenReturn(LocalDate.of(2026, 1, 1));
        GroupActivateRequest request = GroupActivateRequest.builder().groupId(1L).activationDate("2026-01-02").dateFormat("yyyy-MM-dd")
                .build();

        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> service.activateGroup(request));

        assertFutureActivationDateError(exception);
        verify(group).requireNotActive();
        verify(group, never()).activate(any(), any());
        verify(group, never()).officeId();
    }

    @Test
    void activateGroupRejectsAlreadyActiveGroupBeforeValidatingDates() {
        GroupingTypesWritePlatformServiceJpaRepositoryImpl service = createService();
        stubActivationLookups();
        ApiParameterError error = ApiParameterError.parameterError("error.msg.group.already.active",
                "Cannot activate group. Group is already active.", "active", true);
        PlatformApiDataValidationException validationError = new PlatformApiDataValidationException(List.of(error));
        doThrow(validationError).when(group).requireNotActive();
        GroupActivateRequest request = GroupActivateRequest.builder().groupId(1L).activationDate("2026-01-02").dateFormat("yyyy-MM-dd")
                .build();

        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> service.activateGroup(request));

        assertThat(exception).isSameAs(validationError);
        verify(group, never()).getSubmittedOnDate();
        verify(group, never()).activate(any(), any());
    }

    private void stubActivationLookups() {
        when(groupRepository.findOneWithNotFoundDetection(1L)).thenReturn(group);
        when(group.getId()).thenReturn(1L);
        when(group.getOffice()).thenReturn(office);
        when(group.getGroupLevel()).thenReturn(groupLevel);
        when(group.isGroup()).thenReturn(true);
        when(office.getOpeningLocalDate()).thenReturn(LocalDate.of(2000, 1, 1));
        when(configurationDomainService.retrieveMinAllowedClientsInGroup()).thenReturn(0);
        when(configurationDomainService.retrieveMaxAllowedClientsInGroup()).thenReturn(100);
        when(group.isGroupsClientCountWithinMinMaxRange(0, 100)).thenReturn(true);
    }

    private GroupingTypesWritePlatformServiceJpaRepositoryImpl createService() {
        return new GroupingTypesWritePlatformServiceJpaRepositoryImpl(context, groupRepository, clientRepositoryWrapper,
                officeRepositoryWrapper, staffRepository, noteRepository, groupLevelRepository, loanRepositoryWrapper, codeValueRepository,
                commandProcessingService, calendarInstanceRepository, configurationDomainService, savingsAccountRepositoryWrapper,
                accountNumberFormatRepository, accountNumberGenerator, entityDatatableChecksWritePlatformService,
                businessEventNotifierService, loanOfficerService, externalIdFactory, groupDataValidator);
    }

    private void stubCreationLookups(GroupTypes groupType) {
        when(officeRepositoryWrapper.findOneWithNotFoundDetection(1L)).thenReturn(office);
        when(office.getOpeningLocalDate()).thenReturn(LocalDate.of(2000, 1, 1));
        when(groupLevelRepository.findById(groupType.getId())).thenReturn(Optional.of(groupLevel));
        when(externalIdFactory.create(null)).thenReturn(ExternalId.empty());
    }

    private void assertFutureActivationDatePreventsCreation(Executable create) {
        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class, create);

        assertFutureActivationDateError(exception);
        verify(groupRepository, never()).save(any());
        verify(groupRepository, never()).saveAndFlush(any());
        verifyNoInteractions(commandProcessingService, businessEventNotifierService);
    }

    private void assertFutureActivationDateError(PlatformApiDataValidationException exception) {
        assertThat(exception.getErrors()).singleElement().satisfies(error -> {
            assertThat(error.getParameterName()).isEqualTo("activationDate");
            assertThat(error.getUserMessageGlobalisationCode()).isEqualTo("error.msg.group.activationDate.in.the.future");
        });
    }
}
