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
package org.apache.fineract.accounting.journalentry.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JournalEntryRepository extends JpaRepository<JournalEntry, Long>, JpaSpecificationExecutor<JournalEntry> {

    @Query("select journalEntry from JournalEntry journalEntry where journalEntry.transactionId= :transactionId and journalEntry.reversed=false and journalEntry.manualEntry=true")
    List<JournalEntry> findUnReversedManualJournalEntriesByTransactionId(@Param("transactionId") String transactionId);

    @Query("select journalEntry from JournalEntry journalEntry where journalEntry.transactionId= :transactionId and journalEntry.reversed=false and journalEntry.manualEntry=false order by journalEntry.id asc")
    List<JournalEntry> findUnReversedSystemJournalEntriesByTransactionId(@Param("transactionId") String transactionId);

    @Query("select DISTINCT j.transactionId from JournalEntry j where j.transactionId not in (select DISTINCT je.transactionId from JournalEntry je where je.glAccount.id = :contraId)")
    List<String> findNonContraTransactionIds(@Param("contraId") Long contraId);

    @Query("select DISTINCT j.transactionId from JournalEntry j where j.office.id = :officeId and j.glAccount.id = :contraId and j.reversed=false and j.transactionId not in (select DISTINCT je.reversalJournalEntry.transactionId from JournalEntry je where je.reversed=true)")
    List<String> findNonReversedContraTransactionIds(@Param("contraId") Long contraId, @Param("officeId") Long officeId);

    @Query("select journalEntry from JournalEntry journalEntry where journalEntry.entityId= :entityId and journalEntry.entityType = :entityType")
    List<JournalEntry> findProvisioningJournalEntriesByEntityId(@Param("entityId") Long entityId, @Param("entityType") Integer entityType);

    @Query("select journalEntry from JournalEntry journalEntry where journalEntry.transactionId= :transactionId and journalEntry.reversed=false and journalEntry.entityType = :entityType order by journalEntry.transactionDate asc, journalEntry.createdDate asc, journalEntry.id asc")
    List<JournalEntry> findJournalEntries(@Param("transactionId") String transactionId, @Param("entityType") Integer entityType);

    @Query("select mirror from JournalEntry original join original.reversalJournalEntry mirror where mirror.transactionId= :transactionId and mirror.reversed=false and mirror.entityType = :entityType and original.reversed=true")
    List<JournalEntry> findLiveReversalJournalEntries(@Param("transactionId") String transactionId,
            @Param("entityType") Integer entityType);

    @Query("""
            SELECT DISTINCT je.transactionDate
            FROM JournalEntry je
            WHERE je.transactionDate>:afterDate
            """)
    List<LocalDate> findTransactionDatesAfter(LocalDate afterDate);

    @Query("""
                SELECT je.office.id,
                       je.glAccount.id,
                       SUM(CASE WHEN je.type = 1
                                THEN -1 * je.amount
                                ELSE je.amount
                       END),
                       je.transactionDate,
                       je.createdDate,
                       SUM(je.amount)
                FROM JournalEntry je
                WHERE je.transactionDate = :transactionDate
                GROUP BY je.office.id, je.glAccount.id, je.transactionDate, je.createdDate
            """)
    List<Object[]> findTrialBalanceLinesForDate(@Param("transactionDate") LocalDate transactionDate);

    // what the account's accruals debited to the receivable, less what its overdraft interest postings credited to the
    // receivable or straight to income
    @Query("""
            SELECT COALESCE(SUM(CASE WHEN je.type = 1 THEN -1 * je.amount ELSE je.amount END), 0)
            FROM JournalEntry je, SavingsAccountTransaction transaction
            WHERE je.savingsTransactionId = transaction.id AND transaction.savingsAccount.id = :savingsId
            AND ((je.glAccount.id = :receivableId AND transaction.typeOf IN (:accrualType, :overdraftInterestType))
                OR (je.glAccount.id = :incomeId AND transaction.typeOf = :overdraftInterestType))
            """)
    BigDecimal findUnpostedAccruedOverdraftInterest(@Param("savingsId") Long savingsId, @Param("receivableId") Long receivableId,
            @Param("incomeId") Long incomeId, @Param("accrualType") Integer accrualType,
            @Param("overdraftInterestType") Integer overdraftInterestType);

}
