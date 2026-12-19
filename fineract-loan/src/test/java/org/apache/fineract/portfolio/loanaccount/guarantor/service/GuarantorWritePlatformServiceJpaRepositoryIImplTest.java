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
package org.apache.fineract.portfolio.loanaccount.guarantor.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Set;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.organisation.staff.domain.StaffRepositoryWrapper;
import org.apache.fineract.portfolio.account.domain.AccountAssociationsRepository;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.group.domain.GroupRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.guarantor.GuarantorConstants;
import org.apache.fineract.portfolio.loanaccount.guarantor.command.GuarantorCommand;
import org.apache.fineract.portfolio.loanaccount.guarantor.domain.Guarantor;
import org.apache.fineract.portfolio.loanaccount.guarantor.domain.GuarantorRepository;
import org.apache.fineract.portfolio.loanaccount.guarantor.domain.GuarantorType;
import org.apache.fineract.portfolio.loanaccount.guarantor.serialization.GuarantorCommandFromApiJsonDeserializer;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.service.SavingsAccountAssemblerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
public class GuarantorWritePlatformServiceJpaRepositoryIImplTest {

    private static final Long LOAN_ID = 1L;
    private static final Long SAVINGS_ID = 30L;
    private static final Long GUARANTOR_CLIENT_ID = 5L;
    private static final Long OTHER_CLIENT_ID = 99L;
    private static final Long GROUP_ID = 12L;
    private static final Long OTHER_GROUP_ID = 13L;

    @Mock
    private LoanRepositoryWrapper loanRepositoryWrapper;
    @Mock
    private GuarantorRepository guarantorRepository;
    @Mock
    private GuarantorCommandFromApiJsonDeserializer fromApiJsonDeserializer;
    @Mock
    private SavingsAccountAssemblerService savingsAccountAssembler;
    @Mock
    private AccountAssociationsRepository accountAssociationsRepository;
    @Mock
    private JsonCommand command;
    @Mock
    private ClientRepositoryWrapper clientRepositoryWrapper;
    @Mock
    private CodeValueRepositoryWrapper codeValueRepositoryWrapper;
    @Mock
    private StaffRepositoryWrapper staffRepositoryWrapper;
    @Mock
    private GroupRepositoryWrapper groupRepositoryWrapper;
    @Mock
    private GuarantorDomainService guarantorDomainService;

    private GuarantorWritePlatformServiceJpaRepositoryIImpl underTest;
    private SavingsAccount savingsAccount;
    private Loan loan;

    @BeforeEach
    void setUp() {
        underTest = new GuarantorWritePlatformServiceJpaRepositoryIImpl(loanRepositoryWrapper, guarantorRepository, clientRepositoryWrapper,
                staffRepositoryWrapper, groupRepositoryWrapper, fromApiJsonDeserializer, codeValueRepositoryWrapper,
                savingsAccountAssembler, accountAssociationsRepository, guarantorDomainService);
        loan = mock(Loan.class);
        when(loan.getStatus()).thenReturn(LoanStatus.SUBMITTED_AND_PENDING_APPROVAL);
        lenient().when(loan.getId()).thenReturn(LOAN_ID);
        when(loanRepositoryWrapper.findOneWithNotFoundDetection(LOAN_ID, true)).thenReturn(loan);
        savingsAccount = mock(SavingsAccount.class);
        lenient().when(savingsAccountAssembler.assembleFrom(anyLong(), anyBoolean())).thenReturn(savingsAccount);
        lenient().when(savingsAccount.clientId()).thenReturn(OTHER_CLIENT_ID);
        lenient().when(savingsAccount.groupId()).thenReturn(null);
    }

    private void givenGuarantorCommand(final GuarantorType type, final Long entityId) {
        when(fromApiJsonDeserializer.commandFromApiJson(any()))
                .thenReturn(new GuarantorCommand(null, type.getValue(), entityId, null, null, null, null, null, null, null, null, null,
                        null, null, null, SAVINGS_ID, BigDecimal.TEN,
                        Set.of(GuarantorConstants.GuarantorJSONinputParams.GUARANTOR_TYPE_ID.getValue(),
                                GuarantorConstants.GuarantorJSONinputParams.ENTITY_ID.getValue(),
                                GuarantorConstants.GuarantorJSONinputParams.SAVINGS_ID.getValue(),
                                GuarantorConstants.GuarantorJSONinputParams.AMOUNT.getValue())));
    }

    @Test
    void rejectsSavingsAccountOfAnotherClientForExistingClientGuarantor() {
        givenGuarantorCommand(GuarantorType.CUSTOMER, GUARANTOR_CLIENT_ID);

        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.createGuarantor(LOAN_ID, command));

        verify(accountAssociationsRepository, never()).saveAndFlush(any());
        verify(guarantorRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsSavingsAccountOfAnotherClientForSelfGuarantee() {
        // the borrower guarantees the loan with an account that is not theirs
        givenGuarantorCommand(GuarantorType.CUSTOMER, 7L);

        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.createGuarantor(LOAN_ID, command));

        verify(accountAssociationsRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsGroupSavingsAccountOfAGroupTheGuarantorDoesNotBelongTo() {
        givenGuarantorCommand(GuarantorType.CUSTOMER, GUARANTOR_CLIENT_ID);
        when(savingsAccount.clientId()).thenReturn(null);
        when(savingsAccount.groupId()).thenReturn(GROUP_ID);
        final Client guarantor = mock(Client.class);
        when(guarantor.isChildOfGroup(GROUP_ID)).thenReturn(false);
        when(clientRepositoryWrapper.findOneWithNotFoundDetection(GUARANTOR_CLIENT_ID, true)).thenReturn(guarantor);

        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.createGuarantor(LOAN_ID, command));

        verify(accountAssociationsRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsSavingsAccountOfAnotherGroupForGroupGuarantor() {
        givenGuarantorCommand(GuarantorType.GROUP, GROUP_ID);
        when(savingsAccount.groupId()).thenReturn(OTHER_GROUP_ID);

        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.createGuarantor(LOAN_ID, command));

        verify(accountAssociationsRepository, never()).saveAndFlush(any());
        verify(guarantorRepository, never()).saveAndFlush(any());
    }

    @Test
    void doesNotRejectSavingsAccountOfTheGuarantorGroupOnOwnershipCheck() {
        givenGuarantorCommand(GuarantorType.GROUP, GROUP_ID);
        when(savingsAccount.groupId()).thenReturn(GROUP_ID);
        final Loan loan = loanRepositoryWrapper.findOneWithNotFoundDetection(LOAN_ID, true);
        when(loan.getSubmittedOnDate()).thenReturn(LocalDate.of(2024, 1, 1));
        when(savingsAccount.getActivationDate()).thenReturn(LocalDate.of(2024, 2, 1));

        // the ownership check passes, so the flow moves on to the activation date check which rejects with a different
        // code
        final GeneralPlatformDomainRuleException exception = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> underTest.createGuarantor(LOAN_ID, command));

        assertEquals("error.msg.guarantor.saving.account.activation.date.is.on.or.before.loan.submitted.on.date",
                exception.getGlobalisationMessageCode());
    }

    @Test
    void rejectsSavingsAccountForStaffGuarantor() {
        givenGuarantorCommand(GuarantorType.STAFF, 8L);

        final GeneralPlatformDomainRuleException exception = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> underTest.createGuarantor(LOAN_ID, command));

        assertEquals("error.msg.loan.guarantor.savings.account.not.owned.by.guarantor", exception.getGlobalisationMessageCode());
        verify(accountAssociationsRepository, never()).saveAndFlush(any());
    }

    @Test
    void createGuarantorForCustomerPopulatesInternalEntityAndLeavesExternalFieldsNull() {
        final GuarantorWritePlatformServiceJpaRepositoryIImpl realDeserializerService = serviceWithRealDeserializer();
        final CodeValue relationship = mockCodeValue(5L);
        final Client client = mock(Client.class);
        when(codeValueRepositoryWrapper.findOneByCodeNameAndIdWithNotFoundDetection(GuarantorConstants.GUARANTOR_RELATIONSHIP_CODE_NAME,
                5L)).thenReturn(relationship);
        when(clientRepositoryWrapper.findOneWithNotFoundDetection(GUARANTOR_CLIENT_ID)).thenReturn(client);

        final JsonCommand realCommand = jsonCommand("""
                {
                  "guarantorTypeId": 1,
                  "entityId": 5,
                  "clientRelationshipTypeId": 5,
                  "firstname": "Ignored",
                  "city": "Ignored",
                  "locale": "en"
                }
                """);

        realDeserializerService.createGuarantor(LOAN_ID, realCommand);

        final ArgumentCaptor<Guarantor> captor = ArgumentCaptor.forClass(Guarantor.class);
        verify(guarantorRepository).saveAndFlush(captor.capture());
        final Guarantor saved = captor.getValue();
        assertEquals(GUARANTOR_CLIENT_ID, saved.getEntityId());
        assertEquals(GuarantorType.CUSTOMER.getValue(), saved.getGurantorType());
        assertSame(relationship, saved.getClientRelationshipType());
        assertNull(saved.getFirstname());
        assertNull(saved.getCity());
    }

    @Test
    void createGuarantorForExternalPopulatesAllTwelveExternalFieldsWithEmptyStringNormalization() {
        final GuarantorWritePlatformServiceJpaRepositoryIImpl realDeserializerService = serviceWithRealDeserializer();
        final CodeValue relationship = mockCodeValue(5L);
        when(codeValueRepositoryWrapper.findOneByCodeNameAndIdWithNotFoundDetection(GuarantorConstants.GUARANTOR_RELATIONSHIP_CODE_NAME,
                5L)).thenReturn(relationship);

        final JsonCommand realCommand = jsonCommand("""
                {
                  "guarantorTypeId": 3,
                  "clientRelationshipTypeId": 5,
                  "firstname": "Jane",
                  "lastname": "Doe",
                  "addressLine1": "123 Main",
                  "addressLine2": "",
                  "city": "Austin",
                  "state": "TX",
                  "country": "US",
                  "zip": "78701",
                  "housePhoneNumber": "555-0100",
                  "mobileNumber": "555-0199",
                  "comment": "External contact",
                  "dob": "15 March 1990",
                  "dateFormat": "dd MMMM yyyy",
                  "locale": "en"
                }
                """);

        realDeserializerService.createGuarantor(LOAN_ID, realCommand);

        final ArgumentCaptor<Guarantor> captor = ArgumentCaptor.forClass(Guarantor.class);
        verify(guarantorRepository).saveAndFlush(captor.capture());
        final Guarantor saved = captor.getValue();
        assertNull(saved.getEntityId());
        assertEquals("Jane", saved.getFirstname());
        assertEquals("Doe", saved.getLastname());
        assertEquals("123 Main", saved.getAddressLine1());
        assertNull(saved.getAddressLine2());
        assertEquals("Austin", saved.getCity());
        assertEquals("TX", saved.getState());
        assertEquals("US", saved.getCountry());
        assertEquals("78701", saved.getZip());
        assertEquals("555-0100", saved.getHousePhoneNumber());
        assertEquals("555-0199", saved.getMobilePhoneNumber());
        assertEquals("External contact", saved.getComment());
        assertEquals(LocalDate.of(1990, 3, 15), saved.getDateOfBirth());
    }

    @Test
    void updateInternalGuarantorResolvesRelationshipEvenWhenMatchingExistingIdAndIgnoresExternalFields() {
        final GuarantorWritePlatformServiceJpaRepositoryIImpl realDeserializerService = serviceWithRealDeserializer();
        final CodeValue initialRelationship = mockCodeValue(5L);
        final CodeValue reloadedRelationship = mockCodeValue(5L);
        final Guarantor existing = Guarantor.createNew(loan, initialRelationship, GuarantorType.CUSTOMER.getValue(), GUARANTOR_CLIENT_ID,
                null, null, null, null, null, null, null, null, null, null, null, null, true, Collections.emptyList());
        existing.setId(10L);
        when(guarantorRepository.findByLoanAndId(loan, 10L)).thenReturn(existing);
        when(codeValueRepositoryWrapper.findOneByCodeNameAndIdWithNotFoundDetection(GuarantorConstants.GUARANTOR_RELATIONSHIP_CODE_NAME,
                5L)).thenReturn(reloadedRelationship);

        final JsonCommand realCommand = jsonCommand("""
                {
                  "guarantorTypeId": 1,
                  "entityId": 5,
                  "clientRelationshipTypeId": 5,
                  "firstname": "ShouldIgnore",
                  "locale": "en"
                }
                """);

        final CommandProcessingResult result = realDeserializerService.updateGuarantor(LOAN_ID, 10L, realCommand);

        assertEquals(5, result.getChanges().get("clientRelationshipTypeId"));
        assertSame(reloadedRelationship, existing.getClientRelationshipType());
        assertNull(result.getChanges().get("firstname"));
        assertNull(existing.getFirstname());
        verify(guarantorRepository).saveAndFlush(existing);
    }

    @Test
    void updateGuarantorSkipsSaveWhenNoChangesSubmitted() {
        final GuarantorWritePlatformServiceJpaRepositoryIImpl realDeserializerService = serviceWithRealDeserializer();
        final CodeValue relationship = mockCodeValue(5L);
        final LocalDate existingDob = LocalDate.of(1990, 3, 15);
        final Guarantor existing = Guarantor.createNew(loan, relationship, GuarantorType.EXTERNAL.getValue(), null, "Jane", "Doe",
                existingDob, "123 Main", "Apt 2", "Austin", "TX", "US", "78701", "555-0100", "555-0199", "Same", true,
                Collections.emptyList());
        existing.setId(10L);
        when(guarantorRepository.findByLoanAndId(loan, 10L)).thenReturn(existing);

        final JsonCommand realCommand = jsonCommand("""
                {
                  "guarantorTypeId": 3,
                  "firstname": "Jane",
                  "city": "Austin",
                  "dob": "15 March 1990",
                  "dateFormat": "dd MMMM yyyy",
                  "locale": "en"
                }
                """);

        final CommandProcessingResult result = realDeserializerService.updateGuarantor(LOAN_ID, 10L, realCommand);

        assertNull(result.getChanges());
        verify(codeValueRepositoryWrapper, never()).findOneByCodeNameAndIdWithNotFoundDetection(any(), any());
        verify(guarantorRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateExternalGuarantorDistinguishesOmittedNullAndEmptyStringAndStoresLocalDateDob() {
        final GuarantorWritePlatformServiceJpaRepositoryIImpl realDeserializerService = serviceWithRealDeserializer();
        final CodeValue oldRelationship = mockCodeValue(5L);
        final CodeValue newRelationship = mockCodeValue(8L);
        final Guarantor existing = Guarantor.createNew(loan, oldRelationship, GuarantorType.EXTERNAL.getValue(), 99L, "Jane", "Doe",
                LocalDate.of(1990, 1, 1), "123 Main", null, "Austin", "TX", "US", "78701", "555-0100", "555-0199", "Old note", true,
                Collections.emptyList());
        existing.setId(10L);
        when(guarantorRepository.findByLoanAndId(loan, 10L)).thenReturn(existing);
        when(codeValueRepositoryWrapper.findOneByCodeNameAndIdWithNotFoundDetection(GuarantorConstants.GUARANTOR_RELATIONSHIP_CODE_NAME,
                8L)).thenReturn(newRelationship);

        final LocalDate newDob = LocalDate.of(1992, 7, 10);
        final JsonCommand realCommand = jsonCommand("""
                {
                  "clientRelationshipTypeId": 8,
                  "firstname": "Janet",
                  "city": null,
                  "addressLine2": null,
                  "comment": "",
                  "dob": "10 July 1992",
                  "dateFormat": "dd MMMM yyyy",
                  "locale": "en"
                }
                """);

        final CommandProcessingResult result = realDeserializerService.updateGuarantor(LOAN_ID, 10L, realCommand);

        assertEquals(8, result.getChanges().get("clientRelationshipTypeId"));
        assertSame(newRelationship, existing.getClientRelationshipType());
        assertEquals("Janet", result.getChanges().get("firstname"));
        assertEquals("Janet", existing.getFirstname());
        assertEquals("", result.getChanges().get("city"));
        assertEquals("", existing.getCity());
        assertEquals("", result.getChanges().get("addressLine2"));
        assertEquals("", existing.getAddressLine2());
        assertEquals("", result.getChanges().get("comment"));
        assertEquals("", existing.getComment());
        assertEquals(newDob, result.getChanges().get("dob"));
        assertEquals(newDob, existing.getDateOfBirth());
        assertEquals("Doe", existing.getLastname());
        assertNull(result.getChanges().get("lastname"));
        assertNull(existing.getEntityId());
        verify(guarantorRepository).saveAndFlush(existing);
    }

    @Test
    void updateGuarantorClearsRelationshipAndDobWhenExplicitlyNull() {
        final GuarantorWritePlatformServiceJpaRepositoryIImpl realDeserializerService = serviceWithRealDeserializer();
        final CodeValue relationship = mockCodeValue(5L);
        final Guarantor existing = Guarantor.createNew(loan, relationship, GuarantorType.EXTERNAL.getValue(), null, "Jane", "Doe",
                LocalDate.of(1990, 1, 1), null, null, null, null, null, null, null, null, null, true, Collections.emptyList());
        existing.setId(10L);
        when(guarantorRepository.findByLoanAndId(loan, 10L)).thenReturn(existing);

        final JsonCommand realCommand = jsonCommand("""
                {
                  "clientRelationshipTypeId": null,
                  "dob": null,
                  "firstname": "Jane",
                  "locale": "en"
                }
                """);

        final CommandProcessingResult result = realDeserializerService.updateGuarantor(LOAN_ID, 10L, realCommand);

        assertNotNull(result.getChanges());
        assertEquals(2, result.getChanges().size());
        assertNull(result.getChanges().get("clientRelationshipTypeId"));
        assertNull(existing.getClientRelationshipType());
        assertNull(result.getChanges().get("dob"));
        assertNull(existing.getDateOfBirth());
        verify(codeValueRepositoryWrapper, never()).findOneByCodeNameAndIdWithNotFoundDetection(any(), any());
        verify(guarantorRepository).saveAndFlush(existing);
    }

    private GuarantorWritePlatformServiceJpaRepositoryIImpl serviceWithRealDeserializer() {
        return new GuarantorWritePlatformServiceJpaRepositoryIImpl(loanRepositoryWrapper, guarantorRepository, clientRepositoryWrapper,
                staffRepositoryWrapper, groupRepositoryWrapper, new GuarantorCommandFromApiJsonDeserializer(new FromJsonHelper()),
                codeValueRepositoryWrapper, savingsAccountAssembler, accountAssociationsRepository, guarantorDomainService);
    }

    private static CodeValue mockCodeValue(final Long id) {
        final CodeValue codeValue = mock(CodeValue.class);
        lenient().when(codeValue.getId()).thenReturn(id);
        return codeValue;
    }

    private static JsonCommand jsonCommand(final String json) {
        return JsonCommand.from(json, JsonParser.parseString(json), new FromJsonHelper(), "GUARANTOR", 10L, null, null, null, null, LOAN_ID,
                null, "/loans/1/guarantors", null, null, null, null, null);
    }
}
