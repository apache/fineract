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
package org.apache.fineract.portfolio.savings.domain;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.data.SavingsAccrualData;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * <p>
 * Wrapper for {@link SavingsAccountRepository} that is responsible for checking if {@link SavingsAccount} is returned
 * when using <code>findOne</code> repository method and throwing an appropriate not found exception.
 * </p>
 *
 * <p>
 * This is to avoid need for checking and throwing in multiple areas of code base where {@link SavingsAccountRepository}
 * is required.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class SavingsAccountRepositoryWrapper {

    private final SavingsAccountRepository repository;
    private final SavingsAccountTransactionRepository savingsAccountTransactionRepository;
    private final PlatformSecurityContext context;

    @Transactional(readOnly = true)
    public Integer findCurrencyDigitsById(final Long savingsId) {
        return this.repository.findCurrencyDigitsById(savingsId);
    }

    @Transactional(readOnly = true)
    public SavingsAccount findOneWithNotFoundDetection(final Long savingsId) {
        final SavingsAccount account = this.repository.findById(savingsId)
                .orElseThrow(() -> new SavingsAccountNotFoundException(savingsId));
        account.loadLazyCollections();
        return account;
    }

    /**
     * Locks the given accounts (SELECT ... FOR UPDATE) in ascending id order. Two transactions that touch the same two
     * accounts in opposite directions (A to B and B to A) would otherwise each lock one account and wait for the other:
     * a deadlock, which the database resolves by aborting one of them. With a single global lock order they queue up
     * instead.
     *
     * <p>
     * At REPEATABLE READ, MySQL, and MariaDB without innodb_snapshot_isolation, answer the lock with the latest row
     * even when the transaction already holds an older snapshot, while its plain reads, such as the transactions of the
     * account, still come from that snapshot. An account changed since the snapshot would then be updated from a stale
     * view and still pass its version check. The versions are therefore read again with a plain read after the lock,
     * and a difference fails the transaction, as PostgreSQL does at REPEATABLE READ. A transaction that read nothing
     * before the lock takes its snapshot with that read, so it sees the locked versions. At READ COMMITTED, the
     * default, every statement reads a fresh snapshot, so the re-read sees the locked versions and the check passes.
     * </p>
     */
    @Transactional
    public void lockInIdOrder(final Long... savingsIds) {
        final List<Long> ids = Arrays.stream(savingsIds).filter(Objects::nonNull).distinct().sorted().toList();
        if (!ids.isEmpty()) {
            final List<SavingsAccount> lockedAccounts = this.repository.findAllLockedOrderedById(ids);
            final Map<Long, Integer> snapshotVersions = new HashMap<>();
            for (final Object[] idAndVersion : this.repository.findVersionsById(ids)) {
                snapshotVersions.put(((Number) idAndVersion[0]).longValue(), ((Number) idAndVersion[1]).intValue());
            }
            for (final SavingsAccount lockedAccount : lockedAccounts) {
                if (!Objects.equals(snapshotVersions.get(lockedAccount.getId()), lockedAccount.getVersion())) {
                    throw new ObjectOptimisticLockingFailureException(SavingsAccount.class, lockedAccount.getId());
                }
            }
        }
    }

    @Transactional
    public SavingsAccount findSavingsWithNotFoundDetection(final Long savingsId, final boolean backdatedTxnsAllowedTill) {
        SavingsAccount account = null;
        if (!backdatedTxnsAllowedTill) {
            account = findOneWithNotFoundDetection(savingsId);
        } else {
            account = this.repository.findOneLocked(savingsId);
            if (account == null) {
                throw new SavingsAccountNotFoundException(savingsId);
            }
        }

        return account;
    }

    @Transactional
    public SavingsAccount findOneInUserScope(final Long savingsId, final boolean backdatedTxnsAllowedTill) {
        final SavingsAccount account = findSavingsWithNotFoundDetection(savingsId, backdatedTxnsAllowedTill);
        this.context.validateAccessRights(account.office().getHierarchy());
        return account;
    }

    @Transactional(readOnly = true)
    public SavingsAccount findOneWithNotFoundDetection(final Long savingsId, final DepositAccountType depositAccountType) {
        final SavingsAccount account = this.repository.findByIdAndDepositAccountType(savingsId, depositAccountType.getValue());
        if (account == null) {
            throw new SavingsAccountNotFoundException(savingsId);
        }
        account.loadLazyCollections();
        return account;
    }

    @Transactional(readOnly = true)
    public List<SavingsAccount> findSavingAccountByClientId(@Param("clientId") Long clientId) {
        List<SavingsAccount> accounts = this.repository.findSavingAccountByClientId(clientId);
        loadLazyCollections(accounts);
        return accounts;
    }

    @Transactional(readOnly = true)
    public List<SavingsAccount> findSavingAccountByStatus(@Param("status") Integer status) {
        List<SavingsAccount> accounts = this.repository.findSavingAccountByStatus(status);
        loadLazyCollections(accounts);
        return accounts;
    }

    @Transactional(readOnly = true)
    public Page<SavingsAccount> findByStatus(Integer status, Pageable pageable) {
        Page<SavingsAccount> accounts = this.repository.findByStatus(status, pageable);
        loadLazyCollections(accounts);
        return accounts;
    }

    // Root Entities are enough
    public List<SavingsAccount> findByClientIdAndGroupId(@Param("clientId") Long clientId, @Param("groupId") Long groupId) {
        return this.repository.findByClientIdAndGroupId(clientId, groupId);
    }

    public boolean doNonClosedSavingAccountsExistForClient(@Param("clientId") Long clientId) {
        return this.repository.doNonClosedSavingAccountsExistForClient(clientId);
    }

    // Root Entities are enough
    public List<SavingsAccount> findByGroupId(@Param("groupId") Long groupId) {
        return this.repository.findByGroupId(groupId);
    }

    public List<SavingsAccount> findByGsimId(@Param("gsimId") Long gsimId) {
        return this.repository.findSavingAccountByGsimId(gsimId);
    }

    @Transactional
    public List<SavingsAccountTransaction> findTransactionsAfterPivotDate(@Param("savingsAccount") SavingsAccount savingsAccount,
            @Param("date") LocalDate transactionDate) {
        return this.savingsAccountTransactionRepository.findTransactionsAfterPivotDate(savingsAccount, transactionDate);
    }

    public List<SavingsAccountTransaction> findTransactionRunningBalanceBeforePivotDate(
            @Param("savingsAccount") SavingsAccount savingsAccount, @Param("date") LocalDate date) {
        return this.savingsAccountTransactionRepository.findTransactionRunningBalanceBeforePivotDate(savingsAccount, date);
    }

    @Transactional
    public List<SavingsAccountTransaction> findAllTransactions(@Param("savingsAccount") SavingsAccount savingsAccount) {
        return this.savingsAccountTransactionRepository.findBySavingsAccount(savingsAccount);
    }

    // Root Entity is enough
    public SavingsAccount findNonClosedAccountByAccountNumber(@Param("accountNumber") String accountNumber) {
        return this.repository.findNonClosedAccountByAccountNumber(accountNumber);
    }

    public SavingsAccount save(final SavingsAccount account) {
        return this.repository.save(account);
    }

    public void delete(final SavingsAccount account) {
        this.repository.delete(account);
    }

    public SavingsAccount saveAndFlush(final SavingsAccount account) {
        return this.repository.saveAndFlush(account);
    }

    private void loadLazyCollections(final List<SavingsAccount> accounts) {
        if (accounts != null && !accounts.isEmpty()) {
            for (SavingsAccount account : accounts) {
                account.loadLazyCollections();
            }
        }
    }

    private void loadLazyCollections(Page<SavingsAccount> accounts) {
        for (SavingsAccount account : accounts) {
            account.loadLazyCollections();
        }
    }

    public Long findIdByExternalId(final ExternalId externalId) {
        return this.repository.findIdByExternalId(externalId);
    }

    @Transactional(readOnly = true)
    public Long findIdByAccountNumber(final String accountNumber) {
        return this.repository.findIdByAccountNumber(accountNumber);
    }

    @Transactional(readOnly = true)
    public Long findClientIdById(final Long savingsAccountId) {
        return this.repository.findClientIdById(savingsAccountId);
    }

    @Transactional(readOnly = true)
    public List<SavingsAccrualData> findAccrualData(final LocalDate tillDate, final Long savingsId, final Integer status,
            final Integer accountingRule) {
        if (savingsId == null) {
            return this.repository.findAccrualData(tillDate, status, accountingRule);
        }
        return this.repository.findAccrualDataOfAccount(tillDate, savingsId, status, accountingRule);
    }

    public List<Long> findLoanIdsByStatusId(Integer status) {
        return null;
    }
}
