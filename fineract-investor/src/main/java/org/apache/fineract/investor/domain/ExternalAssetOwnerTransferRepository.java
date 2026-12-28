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
package org.apache.fineract.investor.domain;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.investor.data.ExternalTransferStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExternalAssetOwnerTransferRepository
        extends JpaRepository<ExternalAssetOwnerTransfer, Long>, JpaSpecificationExecutor<ExternalAssetOwnerTransfer> {

    @Query("SELECT e FROM ExternalAssetOwnerTransfer e WHERE e.loanId = :loanId")
    Page<ExternalAssetOwnerTransfer> findAllByLoanId(@Param("loanId") Long loanId, PageRequest pageable);

    @Query("SELECT e FROM ExternalAssetOwnerTransfer e WHERE e.externalLoanId = :externalLoanId")
    Page<ExternalAssetOwnerTransfer> findAllByExternalLoanId(@Param("externalLoanId") ExternalId externalLoanId, PageRequest pageable);

    @Query("SELECT e FROM ExternalAssetOwnerTransfer e WHERE e.externalId = :externalId")
    Page<ExternalAssetOwnerTransfer> findAllByExternalId(@Param("externalId") ExternalId externalId, PageRequest pageable);

    @Query("select m.ownerTransfer from ExternalAssetOwnerTransferLoanMapping m inner join fetch m.ownerTransfer o where m.loanId = :loanId")
    Optional<ExternalAssetOwnerTransfer> findActiveByLoanId(@Param("loanId") Long loanId);

    @Query("select m.ownerTransfer.owner from ExternalAssetOwnerTransferLoanMapping m where m.loanId = :loanId")
    Optional<ExternalAssetOwner> findActiveOwnerByLoanId(@Param("loanId") Long loanId);

    @Query("SELECT t FROM ExternalAssetOwnerTransfer t WHERE t.loanId = :loanId AND t.effectiveDateTo > :effectiveDate order by t.id desc")
    List<ExternalAssetOwnerTransfer> findEffectiveTransfersOrderByIdDesc(@Param("loanId") Long loanId,
            @Param("effectiveDate") LocalDate effectiveDate);

    @Query("SELECT e FROM ExternalAssetOwnerTransfer e WHERE e.externalId = :externalTransferId ORDER BY e.id ASC")
    List<ExternalAssetOwnerTransfer> findByExternalIdOrderByIdAsc(@Param("externalTransferId") ExternalId externalTransferId,
            Pageable pageable);

    @Query("SELECT e FROM ExternalAssetOwnerTransfer e WHERE e.loanId = :loanId AND e.owner = :owner"
            + " AND e.status IN :statuses AND e.effectiveDateTo = :effectiveDateTo ORDER BY e.id ASC")
    Optional<ExternalAssetOwnerTransfer> findOneByLoanIdAndOwnerAndStatusInAndEffectiveDateTo(@Param("loanId") Long loanId,
            @Param("owner") ExternalAssetOwner owner, @Param("statuses") Collection<ExternalTransferStatus> statuses,
            @Param("effectiveDateTo") LocalDate effectiveDateTo);

    @Query("SELECT e FROM ExternalAssetOwnerTransfer e WHERE e.loanId = :loanId AND e.status IN :statuses"
            + " AND e.effectiveDateTo = :effectiveDateTo ORDER BY e.id ASC")
    List<ExternalAssetOwnerTransfer> findAllByLoanIdAndStatusInAndEffectiveDateTo(@Param("loanId") Long loanId,
            @Param("statuses") Collection<ExternalTransferStatus> statuses, @Param("effectiveDateTo") LocalDate effectiveDateTo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM ExternalAssetOwnerTransfer e WHERE e.loanId = :loanId AND e.status IN :statuses"
            + " AND e.effectiveDateTo = :effectiveDateTo")
    List<ExternalAssetOwnerTransfer> findAllForUpdateByLoanIdAndStatusInAndEffectiveDateTo(@Param("loanId") Long loanId,
            @Param("statuses") Collection<ExternalTransferStatus> statuses, @Param("effectiveDateTo") LocalDate effectiveDateTo);

    @Query("SELECT e FROM ExternalAssetOwnerTransfer e WHERE e.loanId = :loanId AND e.settlementDate = :settlementDate"
            + " AND e.status IN :statuses AND e.effectiveDateTo >= :effectiveDateTo ORDER BY e.id ASC")
    List<ExternalAssetOwnerTransfer> findAllByLoanIdAndSettlementDateAndStatusInAndEffectiveDateToGreaterThanEqual(
            @Param("loanId") Long loanId, @Param("settlementDate") LocalDate settlementDate,
            @Param("statuses") Collection<ExternalTransferStatus> statuses, @Param("effectiveDateTo") LocalDate effectiveDateTo);

    @Query("SELECT MAX(e.settlementDate) FROM ExternalAssetOwnerTransfer e WHERE e.loanId = :loanId AND e.status IN :statuses"
            + " AND e.settlementDate <= :date AND e.createdDate < :createdBefore")
    Optional<LocalDate> findLatestSettlementDateUntil(@Param("loanId") Long loanId,
            @Param("statuses") Collection<ExternalTransferStatus> statuses, @Param("date") LocalDate date,
            @Param("createdBefore") OffsetDateTime createdBefore);

    @Query("select max(e.id) from ExternalAssetOwnerTransfer e where e.externalId = :externalTransferId")
    Optional<Long> findLastByExternalIdOrderByIdDesc(@Param("externalTransferId") ExternalId externalTransferId);
}
