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
package org.apache.fineract.cob.domain;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface LoanAccountLockRepository
        extends AccountLockRepository<LoanAccountLock>, JpaRepository<LoanAccountLock, Long>, JpaSpecificationExecutor<LoanAccountLock> {

    @Override
    Optional<LoanAccountLock> findByLoanIdAndLockOwner(Long loanId, LockOwner lockOwner);

    @Override
    void deleteByLoanIdInAndLockOwner(List<Long> loanIds, LockOwner lockOwner);

    @Override
    List<LoanAccountLock> findAllByLoanIdIn(List<Long> loanIds);

    @Override
    boolean existsByLoanIdAndLockOwner(Long loanId, LockOwner lockOwner);

    @Override
    boolean existsByLoanIdAndLockOwnerAndErrorIsNotNull(Long loanId, LockOwner lockOwner);

    @Override
    List<LoanAccountLock> findAllByLoanIdInAndLockOwner(List<Long> loanIds, LockOwner lockOwner);

    @Override
    void removeByLockOwnerInAndErrorIsNotNullAndLockPlacedOnCobBusinessDateIsNotNull(List<LockOwner> lockOwners);

    @Override
    @Modifying(clearAutomatically = true)
    @Query("""
            DELETE FROM LoanAccountLock lck
            WHERE lck.error IS NULL
              AND lck.lockPlacedOnCobBusinessDate IS NOT NULL
              AND lck.lockOwner IN :lockOwners
              AND EXISTS (
                SELECT l FROM Loan l
                WHERE l.id = lck.loanId
                  AND l.lastClosedBusinessDate = lck.lockPlacedOnCobBusinessDate
              )
            """)
    int deleteOrphanedLocksForProcessedAccounts(@Param("lockOwners") List<LockOwner> lockOwners);

    @Override
    @Modifying(clearAutomatically = true)
    @Query("""
            UPDATE LoanAccountLock lck SET lck.error = :error
            WHERE lck.error IS NULL
              AND lck.lockPlacedOnCobBusinessDate IS NOT NULL
              AND lck.lockOwner = :lockOwner
              AND lck.lockPlacedOn < :placedBefore
            """)
    int markLocksWithoutError(@Param("lockOwner") LockOwner lockOwner, @Param("placedBefore") OffsetDateTime placedBefore,
            @Param("error") String error);

}
