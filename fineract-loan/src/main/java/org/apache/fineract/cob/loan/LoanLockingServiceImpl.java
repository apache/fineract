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
package org.apache.fineract.cob.loan;

import static org.apache.fineract.query.QMLoanAccountLocks.mLoanAccountLocks;

import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.NumberExpression;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.sql.Timestamp;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.cob.domain.AbstractLockingService;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.springframework.jdbc.core.JdbcTemplate;

@Slf4j
public class LoanLockingServiceImpl extends AbstractLockingService {

    private static final String TABLE_NAME = "m_loan_account_locks";

    private static final String BATCH_LOAN_LOCK_UPGRADE = """
                UPDATE m_loan_account_locks SET version= version + 1, lock_owner = ?, lock_placed_on = ? WHERE loan_id = ?
            """;

    private final String batchLoanLockInsert;

    public LoanLockingServiceImpl(final JdbcTemplate jdbcTemplate, final DatabaseSpecificSQLGenerator sqlGenerator,
            final FineractProperties fineractProperties, final SQLQueryFactory queryFactory) {
        super(jdbcTemplate, sqlGenerator, fineractProperties, queryFactory, mLoanAccountLocks, mLoanAccountLocks.loanId,
                mLoanAccountLocks.lockOwner);
        final NumberExpression<Long> longParameter = Expressions.numberTemplate(Long.class, "?");
        batchLoanLockInsert = queryFactory.insert(mLoanAccountLocks).set(mLoanAccountLocks.loanId, longParameter)
                .set(mLoanAccountLocks.version, longParameter).set(mLoanAccountLocks.lockOwner, Expressions.stringTemplate("?"))
                .set(mLoanAccountLocks.lockPlacedOn, Expressions.dateTimeTemplate(Timestamp.class, "?"))
                .set(mLoanAccountLocks.lockPlacedOnCobBusinessDate, Expressions.dateTemplate(Date.class, "?")).getSQL().getFirst().getSQL();
    }

    @Override
    protected String getTableName() {
        return TABLE_NAME;
    }

    @Override
    protected String getBatchLoanLockUpgrade() {
        return BATCH_LOAN_LOCK_UPGRADE;
    }

    @Override
    protected String getBatchLoanLockInsert() {
        return batchLoanLockInsert;
    }
}
