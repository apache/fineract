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
package org.apache.fineract.cob.savings;

import static org.apache.fineract.query.QMSavingsAccount.mSavingsAccount;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.NumberExpression;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.sql.SQLExpressions;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.cob.data.COBIdAndExternalIdAndAccountNo;
import org.apache.fineract.cob.data.COBIdAndLastClosedBusinessDate;
import org.apache.fineract.cob.data.COBParameter;
import org.apache.fineract.cob.data.COBPartition;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountStatusType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RetrieveSavingsIdServiceImpl implements RetrieveSavingsIdService {

    private static final Collection<Integer> NON_CLOSED_SAVINGS_STATUSES = new ArrayList<>(
            Arrays.asList(SavingsAccountStatusType.SUBMITTED_AND_PENDING_APPROVAL.getValue(), SavingsAccountStatusType.APPROVED.getValue(),
                    SavingsAccountStatusType.ACTIVE.getValue(), SavingsAccountStatusType.TRANSFER_IN_PROGRESS.getValue(),
                    SavingsAccountStatusType.TRANSFER_ON_HOLD.getValue()));

    private final SavingsAccountRepository savingsAccountRepository;
    private final SQLQueryFactory queryFactory;

    @Override
    @Transactional(readOnly = true)
    public List<COBPartition> retrieveSavingsCOBPartitions(Long numberOfDays, LocalDate businessDate, boolean isCatchUp,
            int partitionSize) {
        final Date cobDate = Date.valueOf(businessDate.minusDays(numberOfDays));
        final BooleanExpression lastClosedOnCobDate = isCatchUp ? mSavingsAccount.lastClosedBusinessDate.eq(cobDate)
                : mSavingsAccount.lastClosedBusinessDate.eq(cobDate).or(mSavingsAccount.lastClosedBusinessDate.isNull());
        final SQLQuery<Long> savingsIds = SQLExpressions.select(mSavingsAccount.id).from(mSavingsAccount)
                .where(mSavingsAccount.statusEnum.in(NON_CLOSED_SAVINGS_STATUSES), lastClosedOnCobDate).orderBy(mSavingsAccount.id.asc());

        final PathBuilder<Object> t = new PathBuilder<>(Object.class, "t");
        final NumberPath<Long> tId = t.getNumber("id", Long.class);
        final NumberExpression<Long> page = Expressions.numberTemplate(Long.class, "floor(({0} - 1) / {1})",
                SQLExpressions.rowNumber().over().orderBy(tId.asc()), partitionSize);
        final SQLQuery<Tuple> pagedSavingsIds = SQLExpressions.select(page.as("page"), tId.as("id")).from(savingsIds, t);

        final PathBuilder<Object> t2 = new PathBuilder<>(Object.class, "t2");
        final NumberPath<Long> t2Id = t2.getNumber("id", Long.class);
        final NumberPath<Long> t2Page = t2.getNumber("page", Long.class);
        final NumberExpression<Long> minId = t2Id.min();
        final NumberExpression<Long> maxId = t2Id.max();
        final NumberExpression<Long> count = t2Id.count();
        return queryFactory.select(minId, maxId, t2Page, count).from(pagedSavingsIds, t2).groupBy(t2Page).orderBy(t2Page.asc()).fetch()
                .stream().map(row -> new COBPartition(row.get(minId), row.get(maxId), row.get(t2Page), row.get(count))).toList();
    }

    @Override
    public List<COBIdAndLastClosedBusinessDate> retrieveSavingsIdsBehindDate(LocalDate businessDate, List<Long> savingsIds) {
        return savingsAccountRepository.findAllSavingsIdsBehindDate(businessDate, savingsIds);
    }

    @Override
    public List<COBIdAndLastClosedBusinessDate> retrieveSavingsIdsBehindDateOrNull(LocalDate businessDate, List<Long> savingsIds) {
        return savingsAccountRepository.findAllSavingsIdsBehindDateOrNull(businessDate, savingsIds);
    }

    @Override
    public List<COBIdAndLastClosedBusinessDate> retrieveSavingsIdsOldestCobProcessed(LocalDate businessDate) {
        return savingsAccountRepository.findAllSavingsIdsOldestCobProcessed();
    }

    @Override
    public List<Long> retrieveAllNonClosedSavingsByLastClosedBusinessDateAndMinAndMaxSavingsId(COBParameter savingsCOBParameter,
            boolean isCatchUp) {
        LocalDate cobBusinessDate = ThreadLocalContextUtil.getBusinessDateByType(BusinessDateType.COB_DATE)
                .minusDays(SavingsCOBConstant.NUMBER_OF_DAYS_BEHIND);

        if (isCatchUp) {
            return savingsAccountRepository.findAllSavingsByLastClosedBusinessDateNotNullAndMinAndMaxSavingsIdAndStatuses(
                    savingsCOBParameter.getMinAccountId(), savingsCOBParameter.getMaxAccountId(), cobBusinessDate,
                    NON_CLOSED_SAVINGS_STATUSES);
        } else {
            return savingsAccountRepository.findAllSavingsByLastClosedBusinessDateAndMinAndMaxSavingsIdAndStatuses(
                    savingsCOBParameter.getMinAccountId(), savingsCOBParameter.getMaxAccountId(), cobBusinessDate,
                    NON_CLOSED_SAVINGS_STATUSES);
        }
    }

    @Override
    public List<COBIdAndExternalIdAndAccountNo> findAllStayedLockedByCobBusinessDate(LocalDate cobBusinessDate) {
        return savingsAccountRepository.findAllStayedLockedByCobBusinessDate(cobBusinessDate);
    }
}
