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

import com.querydsl.core.types.Ops;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.DateTimePath;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.core.types.dsl.StringPath;
import com.querydsl.sql.RelationalPath;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.dml.SQLUpdateClause;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
public abstract class AbstractLockingService implements LockingService {

    private final JdbcTemplate jdbcTemplate;
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final FineractProperties fineractProperties;
    private final SQLQueryFactory queryFactory;
    private final RelationalPath<?> lockTable;
    private final NumberPath<Long> loanId;
    private final StringPath lockOwnerPath;
    private final NumberPath<Long> versionPath;
    private final DateTimePath<Timestamp> lockPlacedOnPath;

    protected AbstractLockingService(final JdbcTemplate jdbcTemplate, final DatabaseSpecificSQLGenerator sqlGenerator,
            final FineractProperties fineractProperties, final SQLQueryFactory queryFactory, final RelationalPath<?> lockTable,
            final NumberPath<Long> loanId, final StringPath lockOwnerPath, final NumberPath<Long> versionPath,
            final DateTimePath<Timestamp> lockPlacedOnPath) {
        this.jdbcTemplate = jdbcTemplate;
        this.sqlGenerator = sqlGenerator;
        this.fineractProperties = fineractProperties;
        this.queryFactory = queryFactory;
        this.lockTable = lockTable;
        this.loanId = loanId;
        this.lockOwnerPath = lockOwnerPath;
        this.versionPath = versionPath;
        this.lockPlacedOnPath = lockPlacedOnPath;
    }

    protected abstract String getTableName();

    protected abstract String getBatchLoanLockInsert();

    /**
     * Name of the account-id column in the lock table. Defaults to {@code loan_id} for backwards compatibility; account
     * types whose lock table uses a different column (e.g. savings) override this.
     */
    protected String getIdColumnName() {
        return "loan_id";
    }

    @Override
    @Transactional
    public void upgradeLock(final List<Long> accountsToLock, final LockOwner lockOwner) {
        if (accountsToLock.isEmpty()) {
            return;
        }
        final int configuredBatchSize = getInClauseParameterSizeLimit();
        final int batchSize = configuredBatchSize > 0 ? configuredBatchSize : accountsToLock.size();
        for (int start = 0; start < accountsToLock.size(); start += batchSize) {
            final int end = Math.min(start + batchSize, accountsToLock.size());
            final SQLUpdateClause update = queryFactory.update(lockTable);
            for (final Long id : accountsToLock.subList(start, end)) {
                update.set(versionPath, versionPath.add(1L)).set(lockOwnerPath, lockOwner.name())
                        .set(lockPlacedOnPath, Expressions.template(Timestamp.class, "{0}", DateUtils.getAuditOffsetDateTime()))
                        .where(loanId.eq(id)).addBatch();
            }
            update.execute();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findLockIdsByLoanIdIn(final List<Long> loanIds) {
        if (loanIds.isEmpty()) {
            return Collections.emptyList();
        }
        return queryFactory.select(loanId).from(lockTable).where(loanIdPredicate(loanIds)).fetch();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findLockIdsByLoanIdInAndLockOwner(final List<Long> loanIds, final LockOwner lockOwner) {
        if (loanIds.isEmpty()) {
            return Collections.emptyList();
        }
        return queryFactory.select(loanId).from(lockTable).where(loanIdPredicate(loanIds), lockOwnerPath.eq(lockOwner.name())).fetch();
    }

    private BooleanExpression loanIdPredicate(final List<Long> loanIds) {
        // PostgreSQL uses ANY with one array parameter, so the query stays the same for any number of IDs
        // and can reuse its execution plan. MySQL and MariaDB use IN with a separate parameter for each ID.
        // The switch keeps this difference. Using loanId.in(loanIds) would use IN for both.
        return switch (sqlGenerator.getDialect()) {
            case POSTGRESQL -> Expressions.booleanTemplate("{0} = ANY ({1})", loanId, Expressions.constant(loanIds.toArray(Long[]::new)));
            case MYSQL -> Expressions.booleanOperation(Ops.IN, loanId, Expressions.constant(loanIds));
        };
    }

    @Override
    public void applyLock(List<Long> loanIds, LockOwner lockOwner) {
        LocalDate cobBusinessDate = ThreadLocalContextUtil.getBusinessDateByType(BusinessDateType.COB_DATE);
        jdbcTemplate.batchUpdate(getBatchLoanLockInsert(), loanIds, loanIds.size(), (PreparedStatement ps, Long loanId) -> {
            ps.setLong(1, loanId);
            ps.setLong(2, 1);
            ps.setString(3, lockOwner.name());
            ps.setObject(4, DateUtils.getAuditOffsetDateTime());
            ps.setObject(5, cobBusinessDate);
        });
    }

    @Override
    @Transactional
    public void deleteByLoanIdInAndLockOwner(final List<Long> loanIds, final LockOwner lockOwner) {
        if (loanIds.isEmpty()) {
            return;
        }
        queryFactory.delete(lockTable).where(loanIdPredicate(loanIds), lockOwnerPath.eq(lockOwner.name())).execute();
    }

    @Override
    public void updateLockError(Long loanId, LockOwner lockOwner, String error, String stacktrace) {
        String sql = "UPDATE " + getTableName() + " SET error = ?, stacktrace = ? WHERE " + getIdColumnName() + " = ? AND lock_owner = ?";
        int updated = jdbcTemplate.update(sql, error, stacktrace, loanId, lockOwner.name());
        if (updated == 0) {
            log.warn("No lock found to update error for loan id: {} with owner: {}", loanId, lockOwner);
        }
    }

    private int getInClauseParameterSizeLimit() {
        return fineractProperties.getQuery().getInClauseParameterSizeLimit();
    }
}
