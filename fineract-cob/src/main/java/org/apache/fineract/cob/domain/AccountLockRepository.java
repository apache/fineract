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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.NoRepositoryBean;

@NoRepositoryBean
public interface AccountLockRepository<T extends AccountLock> {

    Optional<T> findByLoanIdAndLockOwner(Long loanId, LockOwner lockOwner);

    void deleteByLoanIdInAndLockOwner(List<Long> loanIds, LockOwner lockOwner);

    List<T> findAllByLoanIdIn(List<Long> loanIds);

    boolean existsByLoanIdAndLockOwner(Long loanId, LockOwner lockOwner);

    boolean existsByLoanIdInAndLockOwnerIn(List<Long> loanIds, List<LockOwner> lockOwners);

    boolean existsByLoanIdAndLockOwnerAndErrorIsNotNull(Long loanId, LockOwner lockOwner);

    boolean existsByLoanIdInAndLockOwnerInAndErrorIsNotNull(List<Long> loanIds, List<LockOwner> lockOwners);

    List<T> findAllByLoanIdInAndLockOwner(List<Long> loanIds, LockOwner lockOwner);

    void removeByLockOwnerInAndErrorIsNotNullAndLockPlacedOnCobBusinessDateIsNotNull(List<LockOwner> lockOwners);

    int deleteOrphanedLocksForProcessedAccounts(List<LockOwner> lockOwners);

    int markLocksWithoutError(LockOwner lockOwner, OffsetDateTime placedBefore, String error);

    Page<T> findAll(Pageable loanAccountLockPage);

    T saveAndFlush(T entity);

    Optional<T> findById(Long id);
}
