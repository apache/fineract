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
package org.apache.fineract.portfolio.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.apache.fineract.portfolio.account.domain.AccountAssociationType;
import org.apache.fineract.portfolio.account.domain.AccountAssociations;
import org.apache.fineract.portfolio.account.domain.AccountAssociationsRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.service.DepositAccountLinkService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositAccountLinkServiceImplTest {

    @Mock
    private AccountAssociationsRepository repository;
    @Mock
    private SavingsAccount deposit;
    @Mock
    private SavingsAccount savings;
    @InjectMocks
    private DepositAccountLinkServiceImpl service;

    @Test
    void createsAnActiveSavingsLink() {
        service.create(deposit, savings);

        ArgumentCaptor<AccountAssociations> captor = ArgumentCaptor.forClass(AccountAssociations.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue()).extracting("savingsAccount", "linkedSavingsAccount", "associationType", "active")
                .containsExactly(deposit, savings, AccountAssociationType.LINKED_ACCOUNT_ASSOCIATION.getValue(), true);
    }

    @Test
    void returnsNullWhenDepositHasNoLink() {
        assertThat(service.findByDepositId(12L)).isNull();
        verify(repository).findBySavingsIdAndType(12L, AccountAssociationType.LINKED_ACCOUNT_ASSOCIATION.getValue());
    }

    @Test
    void updatesAndDeletesTheExistingAssociation(@Mock SavingsAccount replacement) {
        Integer type = AccountAssociationType.LINKED_ACCOUNT_ASSOCIATION.getValue();
        AccountAssociations existing = AccountAssociations.associateSavingsAccount(deposit, savings, type, true);
        when(repository.findBySavingsIdAndType(12L, type)).thenReturn(existing);

        DepositAccountLinkService.Link link = service.findByDepositId(12L);
        assertThat(link.linkedSavingsAccount()).isSameAs(savings);
        link.updateLinkedSavingsAccount(replacement);
        assertThat(existing.linkedSavingsAccount()).isSameAs(replacement);
        verify(repository).save(existing);
        link.delete();
        verify(repository).delete(existing);
    }
}
