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
package org.apache.fineract.portfolio.loanaccount.rescheduleloan.service;

import static org.apache.fineract.query.QMClient.mClient;
import static org.apache.fineract.query.QMCodeValue.mCodeValue;
import static org.apache.fineract.query.QMLoan.mLoan;
import static org.apache.fineract.query.QMLoanRescheduleRequest.mLoanRescheduleRequest;
import static org.apache.fineract.query.QMLoanRescheduleRequestTermVariationsMapping.mLoanRescheduleRequestTermVariationsMapping;
import static org.apache.fineract.query.QMLoanTermVariations.mLoanTermVariations;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.Predicate;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.data.LoanTermVariationsData;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.RescheduleLoansApiConstants;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.data.LoanRescheduleRequestData;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.data.LoanRescheduleRequestEnumerations;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.data.LoanRescheduleRequestStatusEnumData;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.data.LoanRescheduleRequestTimelineData;
import org.apache.fineract.portfolio.loanproduct.service.LoanEnumerations;
import org.apache.fineract.query.QMAppuser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LoanRescheduleRequestReadPlatformServiceImpl implements LoanRescheduleRequestReadPlatformService {

    private final LoanRepositoryWrapper loanRepositoryWrapper;
    private final CodeValueReadPlatformService codeValueReadPlatformService;
    private final SQLQueryFactory queryFactory;

    // m_appuser is joined three times, so each join needs its own alias.
    private static final QMAppuser SUBMITTED_BY = new QMAppuser("sbu");
    private static final QMAppuser APPROVED_BY = new QMAppuser("abu");
    private static final QMAppuser REJECTED_BY = new QMAppuser("rbu");

    @Override
    @Transactional(readOnly = true)
    public List<LoanRescheduleRequestData> readLoanRescheduleRequests(final Long loanId) {
        this.loanRepositoryWrapper.findOneWithNotFoundDetection(loanId);
        return groupRescheduleRequests(rescheduleRequestQuery(mLoanRescheduleRequest.loanId.eq(loanId))
                .orderBy(mLoanRescheduleRequest.id.asc(), mLoanTermVariations.id.asc()).fetch());
    }

    @Override
    @Transactional(readOnly = true)
    public List<LoanRescheduleRequestData> readLoanRescheduleRequests(final Long loanId, final Integer statusEnum) {
        this.loanRepositoryWrapper.findOneWithNotFoundDetection(loanId);
        if (statusEnum == null) {
            return new ArrayList<>();
        }
        return new ArrayList<>(groupRescheduleRequests(rescheduleRequestQuery(mLoanRescheduleRequest.loanId.eq(loanId))
                .where(mLoanRescheduleRequest.statusEnum.eq(statusEnum)).fetch()));
    }

    private SQLQuery<Tuple> rescheduleRequestQuery(final Predicate filter) {
        return queryFactory
                .select(mLoanRescheduleRequest.id, mLoanRescheduleRequest.loanId, mLoanRescheduleRequest.statusEnum, mClient.displayName,
                        mClient.id, mLoan.accountNo, mLoanRescheduleRequest.rescheduleFromInstallment,
                        mLoanRescheduleRequest.rescheduleFromDate, mLoanRescheduleRequest.recalculateInterest,
                        mLoanRescheduleRequest.rescheduleReasonCvId, mCodeValue.codeValue, mLoanRescheduleRequest.rescheduleReasonComment,
                        mLoanRescheduleRequest.submittedOnDate, SUBMITTED_BY.username, SUBMITTED_BY.firstname, SUBMITTED_BY.lastname,
                        mLoanRescheduleRequest.approvedOnDate, APPROVED_BY.username, APPROVED_BY.firstname, APPROVED_BY.lastname,
                        mLoanRescheduleRequest.rejectedOnDate, REJECTED_BY.username, REJECTED_BY.firstname, REJECTED_BY.lastname,
                        mLoanTermVariations.id, mLoanTermVariations.termType, mLoanTermVariations.applicableDate,
                        mLoanTermVariations.decimalValue, mLoanTermVariations.dateValue, mLoanTermVariations.isSpecificToInstallment) //
                .from(mLoanRescheduleRequest) //
                .leftJoin(mCodeValue).on(mCodeValue.id.eq(mLoanRescheduleRequest.rescheduleReasonCvId)) //
                .leftJoin(SUBMITTED_BY).on(SUBMITTED_BY.id.eq(mLoanRescheduleRequest.submittedByUserId)) //
                .leftJoin(APPROVED_BY).on(APPROVED_BY.id.eq(mLoanRescheduleRequest.approvedByUserId)) //
                .leftJoin(REJECTED_BY).on(REJECTED_BY.id.eq(mLoanRescheduleRequest.rejectedByUserId)) //
                .leftJoin(mLoan).on(mLoan.id.eq(mLoanRescheduleRequest.loanId)) //
                .leftJoin(mClient).on(mClient.id.eq(mLoan.clientId)) //
                .innerJoin(mLoanRescheduleRequestTermVariationsMapping)
                .on(mLoanRescheduleRequestTermVariationsMapping.loanRescheduleRequestId.eq(mLoanRescheduleRequest.id)) //
                .innerJoin(mLoanTermVariations)
                .on(mLoanTermVariations.id.eq(mLoanRescheduleRequestTermVariationsMapping.loanTermVariationsId)
                        .and(mLoanTermVariations.parentId.isNull())) //
                .where(filter);
    }

    private static List<LoanRescheduleRequestData> groupRescheduleRequests(final List<Tuple> rows) {
        // The join returns one row per term variation, so group the rows by reschedule request id.
        final Map<Long, List<Tuple>> rowsByRequestId = new LinkedHashMap<>();
        for (final Tuple row : rows) {
            rowsByRequestId.computeIfAbsent(row.get(mLoanRescheduleRequest.id), id -> new ArrayList<>()).add(row);
        }
        return rowsByRequestId.values().stream().map(LoanRescheduleRequestReadPlatformServiceImpl::mapRescheduleRequestWithTermVariations)
                .toList();
    }

    private static LoanRescheduleRequestData mapRescheduleRequestWithTermVariations(final List<Tuple> requestRows) {
        final Tuple row = requestRows.get(0);
        final Integer reasonId = row.get(mLoanRescheduleRequest.rescheduleReasonCvId);
        final CodeValueData reason = CodeValueData.instance(reasonId == null ? null : reasonId.longValue(), row.get(mCodeValue.codeValue));
        final LoanRescheduleRequestTimelineData timeline = new LoanRescheduleRequestTimelineData(
                toLocalDate(row.get(mLoanRescheduleRequest.submittedOnDate)), row.get(SUBMITTED_BY.username),
                row.get(SUBMITTED_BY.firstname), row.get(SUBMITTED_BY.lastname),
                toLocalDate(row.get(mLoanRescheduleRequest.approvedOnDate)), row.get(APPROVED_BY.username), row.get(APPROVED_BY.firstname),
                row.get(APPROVED_BY.lastname), toLocalDate(row.get(mLoanRescheduleRequest.rejectedOnDate)), row.get(REJECTED_BY.username),
                row.get(REJECTED_BY.firstname), row.get(REJECTED_BY.lastname));

        final Collection<LoanTermVariationsData> termVariations = new ArrayList<>();
        for (final Tuple variationRow : requestRows) {
            final Integer termType = variationRow.get(mLoanTermVariations.termType);
            termVariations.add(new LoanTermVariationsData(zeroIfNull(variationRow.get(mLoanTermVariations.id)),
                    LoanEnumerations.loanVariationType(termType == null ? 0 : termType),
                    toLocalDate(variationRow.get(mLoanTermVariations.applicableDate)), variationRow.get(mLoanTermVariations.decimalValue),
                    toLocalDate(variationRow.get(mLoanTermVariations.dateValue)),
                    Boolean.TRUE.equals(variationRow.get(mLoanTermVariations.isSpecificToInstallment))));
        }

        // Keep the old ResultSet defaults: getLong gives 0 and getBoolean gives false for NULL.
        return LoanRescheduleRequestData.instance(row.get(mLoanRescheduleRequest.id), zeroIfNull(row.get(mLoanRescheduleRequest.loanId)),
                LoanRescheduleRequestEnumerations.status(row.get(mLoanRescheduleRequest.statusEnum)),
                row.get(mLoanRescheduleRequest.rescheduleFromInstallment), toLocalDate(row.get(mLoanRescheduleRequest.rescheduleFromDate)),
                reason, row.get(mLoanRescheduleRequest.rescheduleReasonComment), timeline, row.get(mClient.displayName),
                row.get(mLoan.accountNo), zeroIfNull(row.get(mClient.id)),
                Boolean.TRUE.equals(row.get(mLoanRescheduleRequest.recalculateInterest)), null, termVariations);
    }

    private static Long zeroIfNull(final Long value) {
        return value == null ? 0L : value;
    }

    private static LocalDate toLocalDate(final Date date) {
        return date == null ? null : date.toLocalDate();
    }

    @Override
    @Transactional(readOnly = true)
    public LoanRescheduleRequestData readLoanRescheduleRequest(final Long requestId) {
        final List<LoanRescheduleRequestData> requests = groupRescheduleRequests(
                rescheduleRequestQuery(mLoanRescheduleRequest.id.eq(requestId))
                        .orderBy(mLoanRescheduleRequest.id.asc(), mLoanTermVariations.id.asc()).fetch());
        if (requests.isEmpty()) {
            return null;
        }
        return requests.get(0);
    }

    @Override
    public LoanRescheduleRequestData retrieveAllRescheduleReasons(String loanRescheduleReason) {
        final List<CodeValueData> rescheduleReasons = new ArrayList<>(
                this.codeValueReadPlatformService.retrieveCodeValuesByCode(loanRescheduleReason));
        final Long id = null;
        final Long loanId = null;
        final LoanRescheduleRequestStatusEnumData statusEnum = null;
        final Integer rescheduleFromInstallment = null;
        final LocalDate rescheduleFromDate = null;
        final CodeValueData rescheduleReasonCodeValue = null;
        final String rescheduleReasonComment = null;
        final LoanRescheduleRequestTimelineData timeline = null;
        final String clientName = null;
        final String loanAccountNumber = null;
        final Long clientId = null;
        final Boolean recalculateInterest = null;
        final Collection<LoanTermVariationsData> loanTermVariationsData = null;

        return LoanRescheduleRequestData.instance(id, loanId, statusEnum, rescheduleFromInstallment, rescheduleFromDate,
                rescheduleReasonCodeValue, rescheduleReasonComment, timeline, clientName, loanAccountNumber, clientId, recalculateInterest,
                rescheduleReasons, loanTermVariationsData);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LoanRescheduleRequestData> retrieveAllRescheduleRequests(String command, Long loanId) {
        final SQLQuery<Tuple> query = queryFactory
                .select(mLoanRescheduleRequest.id, mLoanRescheduleRequest.statusEnum, mLoanRescheduleRequest.rescheduleFromDate,
                        mCodeValue.id, mCodeValue.codeValue, mLoan.id, mLoan.accountNo, mClient.id, mClient.displayName) //
                .from(mLoanRescheduleRequest) //
                .leftJoin(mLoan).on(mLoan.id.eq(mLoanRescheduleRequest.loanId)) //
                .leftJoin(mClient).on(mClient.id.eq(mLoan.clientId)) //
                .leftJoin(mCodeValue).on(mCodeValue.id.eq(mLoanRescheduleRequest.rescheduleReasonCvId));

        if (!StringUtils.isEmpty(command) && !command.equalsIgnoreCase(RescheduleLoansApiConstants.allCommandParamName)) {
            int statusParam = 100;
            if (command.equalsIgnoreCase(RescheduleLoansApiConstants.approveCommandParamName)) {
                statusParam = 200;
            } else if (command.equalsIgnoreCase(RescheduleLoansApiConstants.rejectCommandParamName)) {
                statusParam = 300;
            }

            query.where(mLoanRescheduleRequest.statusEnum.eq(statusParam));
        }

        if (loanId != null) {
            query.where(mLoan.id.eq(loanId));
        }

        return query.fetch().stream().map(LoanRescheduleRequestReadPlatformServiceImpl::mapRescheduleRequest).toList();
    }

    private static LoanRescheduleRequestData mapRescheduleRequest(final Tuple row) {
        final Date rescheduleFromDate = row.get(mLoanRescheduleRequest.rescheduleFromDate);
        final Integer reasonId = row.get(mCodeValue.id);
        final CodeValueData reason = CodeValueData.instance(reasonId == null ? null : reasonId.longValue(), row.get(mCodeValue.codeValue));
        final Long loanId = row.get(mLoan.id);
        final Long clientId = row.get(mClient.id);

        // Preserve ResultSet.getLong's zero value for missing rows in the left joins.
        return LoanRescheduleRequestData.instance(row.get(mLoanRescheduleRequest.id), loanId == null ? 0L : loanId,
                LoanRescheduleRequestEnumerations.status(row.get(mLoanRescheduleRequest.statusEnum)), row.get(mClient.displayName),
                row.get(mLoan.accountNo), clientId == null ? 0L : clientId,
                rescheduleFromDate == null ? null : rescheduleFromDate.toLocalDate(), reason);
    }
}
