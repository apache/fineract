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
package org.apache.fineract.portfolio.loanaccount.repository;

import java.util.List;
import java.util.Optional;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoanDeferredChargeBalanceRepository
        extends JpaRepository<LoanDeferredChargeBalance, Long>, JpaSpecificationExecutor<LoanDeferredChargeBalance> {

    @Query("SELECT b FROM LoanDeferredChargeBalance b WHERE b.loan.id = :loanId AND b.closed = FALSE ORDER BY b.date, b.createdDate")
    List<LoanDeferredChargeBalance> findAllByLoanIdAndClosedFalse(@Param("loanId") Long loanId);

    @Query("SELECT b FROM LoanDeferredChargeBalance b WHERE b.loan.id = :loanId AND b.closed = FALSE AND b.deleted = FALSE ORDER BY b.date, b.createdDate")
    List<LoanDeferredChargeBalance> findAllByLoanIdAndDeletedFalseAndClosedFalse(@Param("loanId") Long loanId);

    Optional<LoanDeferredChargeBalance> findByLoanChargeIdAndDeletedFalseAndClosedFalse(Long loanChargeId);

    Optional<LoanDeferredChargeBalance> findByLoanIdAndLoanChargeIdAndDeletedFalseAndClosedFalse(Long loanId, Long loanChargeId);

    /**
     * Any non-deleted balance for the charge, open or closed. Used when creating or reversing a deferral so a closed
     * balance (fully amortized) still blocks a second DEFERRED_CHARGE and can still be reversed on undo.
     */
    Optional<LoanDeferredChargeBalance> findByLoanChargeIdAndDeletedFalse(Long loanChargeId);

    Optional<LoanDeferredChargeBalance> findByLoanIdAndLoanTransactionIdAndDeletedFalseAndClosedFalse(Long loanId, Long loanTransactionId);

    Optional<LoanDeferredChargeBalance> findByLoanTransactionId(Long loanTransactionId);

    @Query("SELECT b FROM LoanDeferredChargeBalance b WHERE b.loan.id = :loanId AND b.deleted = FALSE ORDER BY b.date, b.createdDate")
    List<LoanDeferredChargeBalance> findAllByLoanIdAndDeletedFalse(@Param("loanId") Long loanId);

    /**
     * Open deferred charge balance whose DEFERRED_CHARGE base transaction is linked from {@code transactionId} (waive
     * or charge-adjustment). Mirrors capitalized-income {@code findBalanceForAdjustment}.
     */
    @Query("""
            SELECT b FROM LoanDeferredChargeBalance b, LoanTransaction lt, LoanTransactionRelation ltr
            WHERE lt.loan.id = b.loan.id
              AND ltr.fromTransaction.id = :transactionId
              AND ltr.toTransaction.id = lt.id
              AND b.loanTransaction.id = lt.id
              AND b.deleted = false
              AND b.closed = false
            """)
    LoanDeferredChargeBalance findBalanceForAdjustment(@Param("transactionId") Long transactionId);

    @Query("""
            SELECT b FROM LoanDeferredChargeBalance b, LoanTransaction lt, LoanTransactionRelation ltr
            WHERE lt.loan.id = b.loan.id
              AND ltr.fromTransaction.id = :transactionId
              AND ltr.toTransaction.id = lt.id
              AND b.loanTransaction.id = lt.id
              AND b.deleted = false
              AND b.closed = false
            """)
    List<LoanDeferredChargeBalance> findBalancesForAdjustment(@Param("transactionId") Long transactionId);
}
