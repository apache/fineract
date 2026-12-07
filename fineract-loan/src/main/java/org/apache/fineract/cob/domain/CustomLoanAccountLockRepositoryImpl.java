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

import com.querydsl.sql.SQLExpressions;
import com.querydsl.sql.SQLQueryFactory;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.query.QMLoan;
import org.apache.fineract.query.QMLoanAccountLocks;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
public class CustomLoanAccountLockRepositoryImpl implements CustomLoanAccountLockRepository<LoanAccountLock> {

    private final QMLoan loan = new QMLoan("mLoan");
    private final QMLoanAccountLocks lck = new QMLoanAccountLocks("lck");
    private final QMLoanAccountLocks lck2 = new QMLoanAccountLocks("lck2");
    private final SQLQueryFactory sqlQueryFactory;

    @Override
    @Transactional
    public void updateLoanFromAccountLocks() {
        sqlQueryFactory.update(loan)
                .set(loan.lastClosedBusinessDate,
                        SQLExpressions.select(SQLExpressions.addDays(lck.lockPlacedOnCobBusinessDate, -1)).from(lck).where(
                                lck.loanId.eq(loan.id), lck.lockPlacedOnCobBusinessDate.isNotNull(), lck.error.isNotNull(),
                                lck.lockOwner.in("LOAN_COB_CHUNK_PROCESSING", "LOAN_INLINE_COB_PROCESSING")))
                .where(loan.lastClosedBusinessDate.isNull(), SQLExpressions
                        .select(lck2.loanId).from(lck2).where(lck2.loanId.eq(loan.id), lck2.lockPlacedOnCobBusinessDate.isNotNull(),
                                lck2.error.isNotNull(), lck2.lockOwner.in("LOAN_COB_CHUNK_PROCESSING", "LOAN_INLINE_COB_PROCESSING"))
                        .exists())
                .execute();
    }
}
