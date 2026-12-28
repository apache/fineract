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

import lombok.RequiredArgsConstructor;
import org.apache.fineract.portfolio.account.domain.AccountAssociationType;
import org.apache.fineract.portfolio.account.domain.AccountAssociations;
import org.apache.fineract.portfolio.account.domain.AccountAssociationsRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.service.DepositAccountLinkService;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DepositAccountLinkServiceImpl implements DepositAccountLinkService {

    private final AccountAssociationsRepository repository;

    @Override
    public void create(SavingsAccount deposit, SavingsAccount linkedAccount) {
        repository.save(AccountAssociations.associateSavingsAccount(deposit, linkedAccount,
                AccountAssociationType.LINKED_ACCOUNT_ASSOCIATION.getValue(), true));
    }

    @Override
    public Link findByDepositId(Long depositId) {
        AccountAssociations association = repository.findBySavingsIdAndType(depositId,
                AccountAssociationType.LINKED_ACCOUNT_ASSOCIATION.getValue());
        return association == null ? null : new DepositLink(association, repository);
    }

    private record DepositLink(AccountAssociations association, AccountAssociationsRepository repository) implements Link {

        @Override
        public SavingsAccount linkedSavingsAccount() {
            return association.linkedSavingsAccount();
        }

        @Override
        public void updateLinkedSavingsAccount(SavingsAccount account) {
            association.updateLinkedSavingsAccount(account);
            repository.save(association);
        }

        @Override
        public void delete() {
            repository.delete(association);
        }
    }
}
