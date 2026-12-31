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

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.apache.fineract.cob.data.COBIdAndExternalIdAndAccountNo;
import org.apache.fineract.cob.data.COBIdAndLastClosedBusinessDate;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.portfolio.savings.data.SavingsAccrualData;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

//Use SavingsAccountRepositoryWrapper.
public interface SavingsAccountRepository extends JpaRepository<SavingsAccount, Long>, JpaSpecificationExecutor<SavingsAccount> {

    @Query("select s_acc from SavingsAccount s_acc where s_acc.client.id = :clientId")
    List<SavingsAccount> findSavingAccountByClientId(@Param("clientId") Long clientId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select sa from SavingsAccount sa where sa.id = :savingsId")
    SavingsAccount findOneLocked(@Param("savingsId") Long id);

    @Query("select sa.currency.digitsAfterDecimal from SavingsAccount sa where sa.id = :savingsId")
    Integer findCurrencyDigitsById(@Param("savingsId") Long savingsId);

    // the rows are locked in ascending id order, see SavingsAccountRepositoryWrapper#lockInIdOrder
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select sa from SavingsAccount sa where sa.id in :ids order by sa.id")
    List<SavingsAccount> findAllLockedOrderedById(@Param("ids") Collection<Long> ids);

    // a plain read, so it answers from the snapshot of the transaction, see
    // SavingsAccountRepositoryWrapper#lockInIdOrder
    @Query("select sa.id, sa.version from SavingsAccount sa where sa.id in :ids")
    List<Object[]> findVersionsById(@Param("ids") Collection<Long> ids);

    @Query("select s_acc from SavingsAccount s_acc where s_acc.gsim.id = :gsimId")
    List<SavingsAccount> findSavingAccountByGsimId(@Param("gsimId") Long gsimId);

    @Query("select s_acc from SavingsAccount s_acc where s_acc.status = :status")
    List<SavingsAccount> findSavingAccountByStatus(@Param("status") Integer status);

    @Query("select sa from SavingsAccount sa where sa.client.id = :clientId and sa.group.id = :groupId")
    List<SavingsAccount> findByClientIdAndGroupId(@Param("clientId") Long clientId, @Param("groupId") Long groupId);

    @Query("select case when (count (saving) > 0) then 'true' else 'false' end from SavingsAccount saving where saving.client.id = :clientId and saving.status in (100,200,300,303,304)")
    boolean doNonClosedSavingAccountsExistForClient(@Param("clientId") Long clientId);

    @Query("select sa from SavingsAccount sa where sa.client.id is null and sa.group.id = :groupId")
    List<SavingsAccount> findByGroupId(@Param("groupId") Long groupId);

    @Query("select sa from SavingsAccount sa where sa.id = :accountId and sa.depositType = :depositAccountTypeId")
    SavingsAccount findByIdAndDepositAccountType(@Param("accountId") Long accountId,
            @Param("depositAccountTypeId") Integer depositAccountTypeId);

    @Query("select sa from SavingsAccount sa where sa.accountNumber = :accountNumber and sa.status in (100, 200, 300, 303, 304) ")
    SavingsAccount findNonClosedAccountByAccountNumber(@Param("accountNumber") String accountNumber);

    @Query("select sa from SavingsAccount sa where sa.accountNumber = :accountNumber ")
    SavingsAccount findSavingsAccountByAccountNumber(@Param("accountNumber") String accountNumber);

    @Query("select sa.id from SavingsAccount sa where sa.accountNumber = :accountNumber")
    Long findIdByAccountNumber(@Param("accountNumber") String accountNumber);

    Page<SavingsAccount> findByStatus(Integer status, Pageable pageable);

    SavingsAccount findByExternalId(ExternalId externalId);

    @Query("SELECT sa.id FROM SavingsAccount sa WHERE sa.externalId = :externalId")
    Long findIdByExternalId(@Param("externalId") ExternalId externalId);

    String ACCRUAL_DATA_QUERY = """
            SELECT new org.apache.fineract.portfolio.savings.data.SavingsAccrualData(
                savings.id,
                savings.accountNumber,
                savings.accruedTillDate,
                CASE WHEN apm.financialAccountType = 18 THEN TRUE ELSE FALSE END,
                msp.allowOverdraft,
                savings.depositType
            )
            FROM SavingsAccount savings
            LEFT JOIN SavingsProduct msp ON msp = savings.product
            LEFT JOIN ProductToGLAccountMapping apm ON apm.productId = msp.id and (apm.financialAccountType = 18 or apm.financialAccountType IS NULL)
            WHERE savings.status = :status
              AND (savings.nominalAnnualInterestRate IS NOT NULL AND savings.nominalAnnualInterestRate > 0)
              AND msp.accountingRule = :accountingRule
              AND ( savings.closedOnDate <= :tillDate OR savings.closedOnDate IS NULL)
              AND ( savings.accruedTillDate <= :tillDate OR savings.accruedTillDate IS NULL )
            """;

    @Query(ACCRUAL_DATA_QUERY + " ORDER BY savings.id")
    List<SavingsAccrualData> findAccrualData(@Param("tillDate") LocalDate tillDate, @Param("status") Integer status,
            @Param("accountingRule") Integer accountingRule);

    @Query(ACCRUAL_DATA_QUERY + " AND savings.id = :savingsId")
    List<SavingsAccrualData> findAccrualDataOfAccount(@Param("tillDate") LocalDate tillDate, @Param("savingsId") Long savingsId,
            @Param("status") Integer status, @Param("accountingRule") Integer accountingRule);

    @Query("SELECT sa.id FROM SavingsAccount sa WHERE sa.status = :status")
    List<Long> findSavingsAccountIdsByStatusId(Integer status);

    // COB related queries
    @Query("""
            SELECT sa.id FROM SavingsAccount sa
            WHERE sa.id BETWEEN :minSavingsId AND :maxSavingsId
            AND sa.status IN :savingsStatuses
            AND (:cobBusinessDate = sa.lastClosedBusinessDate OR sa.lastClosedBusinessDate IS NULL)
            """)
    List<Long> findAllSavingsByLastClosedBusinessDateAndMinAndMaxSavingsIdAndStatuses(@Param("minSavingsId") Long minSavingsId,
            @Param("maxSavingsId") Long maxSavingsId, @Param("cobBusinessDate") LocalDate cobBusinessDate,
            @Param("savingsStatuses") Collection<Integer> savingsStatuses);

    @Query("""
            SELECT sa.id FROM SavingsAccount sa
            WHERE sa.id BETWEEN :minSavingsId AND :maxSavingsId
            AND sa.status IN :savingsStatuses
            AND sa.lastClosedBusinessDate = :cobBusinessDate
            """)
    List<Long> findAllSavingsByLastClosedBusinessDateNotNullAndMinAndMaxSavingsIdAndStatuses(@Param("minSavingsId") Long minSavingsId,
            @Param("maxSavingsId") Long maxSavingsId, @Param("cobBusinessDate") LocalDate cobBusinessDate,
            @Param("savingsStatuses") Collection<Integer> savingsStatuses);

    @Query("""
            SELECT sa.id, sa.lastClosedBusinessDate
            FROM SavingsAccount sa
            WHERE sa.id IN :savingsIds
            AND (sa.lastClosedBusinessDate < :businessDate OR sa.lastClosedBusinessDate IS NULL)
            """)
    List<COBIdAndLastClosedBusinessDate> findAllSavingsIdsBehindDateOrNull(@Param("businessDate") LocalDate businessDate,
            @Param("savingsIds") List<Long> savingsIds);

    @Query("""
            SELECT sa.id, sa.lastClosedBusinessDate
            FROM SavingsAccount sa
            WHERE sa.id IN :savingsIds
            AND sa.lastClosedBusinessDate < :businessDate
            """)
    List<COBIdAndLastClosedBusinessDate> findAllSavingsIdsBehindDate(@Param("businessDate") LocalDate businessDate,
            @Param("savingsIds") List<Long> savingsIds);

    @Query("""
            SELECT sa.id, sa.lastClosedBusinessDate
            FROM SavingsAccount sa
            WHERE sa.status IN (100, 200, 300, 303, 304)
            AND sa.lastClosedBusinessDate IS NOT NULL
            ORDER BY sa.lastClosedBusinessDate ASC
            """)
    List<COBIdAndLastClosedBusinessDate> findAllSavingsIdsOldestCobProcessed();

    @Query("select coalesce(co.id, go.id) from SavingsAccount sa left join sa.client c left join c.office co left join sa.group g left join g.office go where sa.id = :savingsAccountId")
    Long findOfficeIdBySavingsAccountId(@Param("savingsAccountId") Long savingsAccountId);

    @Query("select sa.id, sa.externalId, sa.accountNumber from SavingsAccountLock lock left join SavingsAccount sa on lock.loanId = sa.id where lock.lockPlacedOnCobBusinessDate = :cobBusinessDate")
    List<COBIdAndExternalIdAndAccountNo> findAllStayedLockedByCobBusinessDate(@Param("cobBusinessDate") LocalDate cobBusinessDate);

    @Query("select sa.client.id from SavingsAccount sa where sa.id = :savingsAccountId")
    Long findClientIdById(@Param("savingsAccountId") Long savingsAccountId);
}
