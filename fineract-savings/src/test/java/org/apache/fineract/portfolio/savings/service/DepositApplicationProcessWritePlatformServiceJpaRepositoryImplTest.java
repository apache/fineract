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
package org.apache.fineract.portfolio.savings.service;

import static org.apache.fineract.portfolio.savings.DepositsApiConstants.linkedAccountParamName;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.data.DepositAccountDataValidator;
import org.apache.fineract.portfolio.savings.data.DepositProductDataValidator;
import org.apache.fineract.portfolio.savings.domain.DepositAccountAssembler;
import org.apache.fineract.portfolio.savings.domain.FixedDepositAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositApplicationProcessWritePlatformServiceJpaRepositoryImplTest {

    private static final Long DEPOSIT_ID = 10L;

    @Spy
    private FromJsonHelper json = new FromJsonHelper();
    @Spy
    private DepositAccountDataValidator validator = new DepositAccountDataValidator(json, mock(DepositProductDataValidator.class));
    @Mock
    private ConfigurationDomainService configurationDomainService;
    @Mock
    private DepositAccountAssembler assembler;
    @Mock
    private DepositAccountLinkService links;
    @Mock
    private DepositAccountLinkService.Link link;
    @Mock
    private FixedDepositAccount deposit;
    @InjectMocks
    private DepositApplicationProcessWritePlatformServiceJpaRepositoryImpl service;

    @Test
    void keepsExistingLinkWhenLinkAccountIdIsOmitted() {
        when(links.findByDepositId(DEPOSIT_ID)).thenReturn(link);

        CommandProcessingResult result = modify("{\"transferInterestToSavings\":false}");

        assertThat(result.hasChanges()).isFalse();
        verifyNoInteractions(link);
        verifyNoMoreInteractions(links);
    }

    @Test
    void removesExistingLinkAndReportsNullWhenLinkAccountIdIsExplicitlyNull() {
        when(links.findByDepositId(DEPOSIT_ID)).thenReturn(link);

        CommandProcessingResult result = modify("{\"transferInterestToSavings\":false,\"linkAccountId\":null}");

        assertThat(result.getChanges()).containsEntry(linkedAccountParamName, null);
        verify(link).delete();
        verifyNoMoreInteractions(links, link);
    }

    @Test
    void rejectsExplicitUnlinkWhenInterestTransfersRequireAnAccount() {
        JsonCommand command = command("{\"transferInterestToSavings\":true,\"linkAccountId\":null}");

        PlatformApiDataValidationException error = assertThrows(PlatformApiDataValidationException.class,
                () -> service.modifyFDApplication(DEPOSIT_ID, command));

        assertThat(error.getErrors()).extracting(ApiParameterError::getParameterName).contains(linkedAccountParamName);
        verifyNoInteractions(links);
    }

    @Test
    void doesNotRewriteAnUnchangedLink() {
        existingLinkTo(20L);

        CommandProcessingResult result = modify("{\"linkAccountId\":20}");

        assertThat(result.hasChanges()).isFalse();
        verifyNoMoreInteractions(assembler, links, link);
    }

    @Test
    void createsALinkWhenTheDepositHasNone() {
        SavingsAccount savings = savingsAccountForClient(30L, 1L);

        CommandProcessingResult result = modify("{\"linkAccountId\":30}");

        verify(links).create(deposit, savings);
        assertThat(result.getChanges()).containsEntry(linkedAccountParamName, 30L);
    }

    @Test
    void validatesTheReplacementBeforeUpdatingTheExistingLink() {
        existingLinkTo(20L);
        SavingsAccount replacement = savingsAccountForClient(30L, 1L);

        CommandProcessingResult result = modify("{\"linkAccountId\":30}");

        InOrder order = inOrder(validator, link);
        order.verify(validator).validatelinkedSavingsAccount(replacement, deposit);
        order.verify(link).updateLinkedSavingsAccount(replacement);
        verifyNoMoreInteractions(links, link);
        assertThat(result.getChanges()).containsEntry(linkedAccountParamName, 30L);
    }

    @Test
    void rejectsAReplacementOwnedByAnotherClient() {
        existingLinkTo(20L);
        savingsAccountForClient(30L, 2L);

        PlatformApiDataValidationException error = assertThrows(PlatformApiDataValidationException.class,
                () -> modify("{\"linkAccountId\":30}"));

        assertThat(error.getErrors()).extracting(ApiParameterError::getUserMessageGlobalisationCode)
                .containsExactly("validation.msg.deposit.linked.savings.account.not.belongs.to.same.client");
        verifyNoMoreInteractions(links, link);
    }

    @Test
    void requiresALinkWhenEnablingInterestTransfersOnAnUnlinkedDeposit() {
        PlatformApiDataValidationException error = assertThrows(PlatformApiDataValidationException.class,
                () -> modify("{\"transferInterestToSavings\":true}"));

        assertThat(error.getErrors()).extracting(ApiParameterError::getParameterName).containsExactly(linkedAccountParamName);
        verify(links).findByDepositId(DEPOSIT_ID);
        verifyNoMoreInteractions(links);
    }

    private CommandProcessingResult modify(String request) {
        when(assembler.assembleFrom(DEPOSIT_ID, DepositAccountType.FIXED_DEPOSIT)).thenReturn(deposit);
        return service.modifyFDApplication(DEPOSIT_ID, command(request));
    }

    private JsonCommand command(String request) {
        return new JsonCommand(DEPOSIT_ID, json.parse(request), json);
    }

    private void existingLinkTo(Long accountId) {
        SavingsAccount current = mock(SavingsAccount.class);
        when(current.getId()).thenReturn(accountId);
        when(link.linkedSavingsAccount()).thenReturn(current);
        when(links.findByDepositId(DEPOSIT_ID)).thenReturn(link);
    }

    private SavingsAccount savingsAccountForClient(Long accountId, Long clientId) {
        SavingsAccount savings = mock(SavingsAccount.class);
        when(deposit.clientId()).thenReturn(1L);
        when(savings.clientId()).thenReturn(clientId);
        when(assembler.assembleFrom(accountId, DepositAccountType.SAVINGS_DEPOSIT)).thenReturn(savings);
        return savings;
    }
}
