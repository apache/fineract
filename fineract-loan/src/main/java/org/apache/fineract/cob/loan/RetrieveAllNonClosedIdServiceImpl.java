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

import static org.apache.fineract.query.QMLoan.mLoan;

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
import org.apache.fineract.cob.service.RetrieveLoanIdService;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RetrieveAllNonClosedIdServiceImpl implements RetrieveLoanIdService {

    private static final Collection<LoanStatus> NON_CLOSED_LOAN_STATUSES = new ArrayList<>(
            Arrays.asList(LoanStatus.SUBMITTED_AND_PENDING_APPROVAL, LoanStatus.APPROVED, LoanStatus.ACTIVE,
                    LoanStatus.TRANSFER_IN_PROGRESS, LoanStatus.TRANSFER_ON_HOLD));

    private static final List<Integer> NON_CLOSED_LOAN_STATUS_IDS = NON_CLOSED_LOAN_STATUSES.stream().map(LoanStatus::getValue).toList();

    private final LoanRepository loanRepository;

    private final SQLQueryFactory queryFactory;

    @Override
    public List<COBPartition> retrieveLoanCOBPartitions(Long numberOfDays, LocalDate businessDate, boolean isCatchUp, int partitionSize) {
        final Date cobDate = Date.valueOf(businessDate.minusDays(numberOfDays));
        final BooleanExpression lastClosedOnCobDate = isCatchUp ? mLoan.lastClosedBusinessDate.eq(cobDate)
                : mLoan.lastClosedBusinessDate.eq(cobDate).or(mLoan.lastClosedBusinessDate.isNull());
        final SQLQuery<Long> loanIds = SQLExpressions.select(mLoan.id).from(mLoan)
                .where(mLoan.loanStatusId.in(NON_CLOSED_LOAN_STATUS_IDS), lastClosedOnCobDate).orderBy(mLoan.id.asc());

        final PathBuilder<Object> t = new PathBuilder<>(Object.class, "t");
        final NumberPath<Long> tId = t.getNumber("id", Long.class);
        final NumberExpression<Long> page = Expressions.numberTemplate(Long.class, "floor(({0} - 1) / {1})",
                SQLExpressions.rowNumber().over().orderBy(tId.asc()), partitionSize);
        final SQLQuery<Tuple> pagedLoanIds = SQLExpressions.select(page.as("page"), tId.as("id")).from(loanIds, t);

        final PathBuilder<Object> t2 = new PathBuilder<>(Object.class, "t2");
        final NumberPath<Long> t2Id = t2.getNumber("id", Long.class);
        final NumberPath<Long> t2Page = t2.getNumber("page", Long.class);
        final NumberExpression<Long> minId = t2Id.min();
        final NumberExpression<Long> maxId = t2Id.max();
        final NumberExpression<Long> count = t2Id.count();
        return queryFactory.select(minId, maxId, t2Page, count).from(pagedLoanIds, t2).groupBy(t2Page).orderBy(t2Page.asc()).fetch()
                .stream().map(row -> new COBPartition(row.get(minId), row.get(maxId), row.get(t2Page), row.get(count))).toList();
    }

    @Override
    public List<COBIdAndLastClosedBusinessDate> retrieveLoanIdsBehindDate(LocalDate businessDate, List<Long> loanIds) {
        return loanRepository.findAllLoansBehindByLoanIdsAndStatuses(businessDate, loanIds, NON_CLOSED_LOAN_STATUSES);
    }

    @Override
    public List<COBIdAndLastClosedBusinessDate> retrieveLoanBehindOnDisbursementDate(LocalDate businessDate, List<Long> loanIds) {
        return loanRepository.findAllLoansBehindOnDisbursementDate(businessDate, loanIds, NON_CLOSED_LOAN_STATUSES);
    }

    @Override
    public List<COBIdAndLastClosedBusinessDate> retrieveLoanIdsBehindDateOrNull(LocalDate businessDate, List<Long> loanIds) {
        return loanRepository.findAllLoansBehindOrNullByLoanIdsAndStatuses(businessDate, loanIds, NON_CLOSED_LOAN_STATUSES);
    }

    @Override
    public List<COBIdAndLastClosedBusinessDate> retrieveLoanIdsOldestCobProcessed(LocalDate businessDate) {
        return loanRepository.findOldestCOBProcessedLoan(businessDate, NON_CLOSED_LOAN_STATUSES);
    }

    @Override
    public List<Long> retrieveAllNonClosedLoansByLastClosedBusinessDateAndMinAndMaxLoanId(COBParameter loanCOBParameter,
            boolean isCatchUp) {
        if (isCatchUp) {
            return loanRepository.findAllLoansByLastClosedBusinessDateNotNullAndMinAndMaxLoanIdAndStatuses(
                    loanCOBParameter.getMinAccountId(), loanCOBParameter.getMaxAccountId(), ThreadLocalContextUtil
                            .getBusinessDateByType(BusinessDateType.COB_DATE).minusDays(LoanCOBConstant.NUMBER_OF_DAYS_BEHIND),
                    NON_CLOSED_LOAN_STATUSES);
        } else {
            return loanRepository.findAllLoansByLastClosedBusinessDateAndMinAndMaxLoanIdAndStatuses(
                    loanCOBParameter.getMinAccountId(), loanCOBParameter.getMaxAccountId(), ThreadLocalContextUtil
                            .getBusinessDateByType(BusinessDateType.COB_DATE).minusDays(LoanCOBConstant.NUMBER_OF_DAYS_BEHIND),
                    NON_CLOSED_LOAN_STATUSES);
        }
    }

    @Override
    public List<COBIdAndExternalIdAndAccountNo> findAllStayedLockedByCobBusinessDate(LocalDate cobBusinessDate) {
        return loanRepository.findAllStayedLockedByCobBusinessDate(cobBusinessDate);
    }

}
