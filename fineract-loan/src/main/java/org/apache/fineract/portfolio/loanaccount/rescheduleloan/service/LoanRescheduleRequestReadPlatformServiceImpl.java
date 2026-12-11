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
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.portfolio.loanaccount.data.LoanTermVariationsData;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.RescheduleLoansApiConstants;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.data.LoanRescheduleRequestData;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.data.LoanRescheduleRequestEnumerations;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.data.LoanRescheduleRequestStatusEnumData;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.data.LoanRescheduleRequestTimelineData;
import org.apache.fineract.portfolio.loanproduct.service.LoanEnumerations;
import org.apache.fineract.query.QMAppuser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoanRescheduleRequestReadPlatformServiceImpl implements LoanRescheduleRequestReadPlatformService {

    private final JdbcTemplate jdbcTemplate;
    private final LoanRepositoryWrapper loanRepositoryWrapper;
    private static final LoanRescheduleRequestRowMapper LOAN_RESCHEDULE_REQUEST_ROW_MAPPER = new LoanRescheduleRequestRowMapper();
    private final CodeValueReadPlatformService codeValueReadPlatformService;
    private final SQLQueryFactory queryFactory;

    // m_appuser is joined three times, so each join needs its own alias.
    private static final QMAppuser SUBMITTED_BY = new QMAppuser("sbu");
    private static final QMAppuser APPROVED_BY = new QMAppuser("abu");
    private static final QMAppuser REJECTED_BY = new QMAppuser("rbu");

    @Autowired
    public LoanRescheduleRequestReadPlatformServiceImpl(final JdbcTemplate jdbcTemplate, LoanRepositoryWrapper loanRepositoryWrapper,
            final CodeValueReadPlatformService codeValueReadPlatformService, final SQLQueryFactory queryFactory) {
        this.jdbcTemplate = jdbcTemplate;
        this.loanRepositoryWrapper = loanRepositoryWrapper;
        this.codeValueReadPlatformService = codeValueReadPlatformService;
        this.queryFactory = queryFactory;
    }

    private static final class LoanRescheduleRequestRowMapper implements RowMapper<LoanRescheduleRequestData> {

        private final String schema;

        LoanRescheduleRequestRowMapper() {
            final StringBuilder sqlBuilder = new StringBuilder(200);

            sqlBuilder.append("lr.id as id, lr.loan_id as loanId, lr.status_enum as statusEnum, ");
            sqlBuilder.append("mc.display_name as clientName, ");
            sqlBuilder.append("mc.id as clientId, ");
            sqlBuilder.append("ml.account_no as loanAccountNumber, ");
            sqlBuilder.append("lr.reschedule_from_installment as rescheduleFromInstallment, ");
            sqlBuilder.append("lr.reschedule_from_date as rescheduleFromDate, ");
            sqlBuilder.append("lr.recalculate_interest as recalculateInterest, ");
            sqlBuilder.append("lr.reschedule_reason_cv_id as rescheduleReasonCvId, ");
            sqlBuilder.append("cv.code_value as rescheduleReasonCvValue, ");
            sqlBuilder.append("lr.reschedule_reason_comment as rescheduleReasonComment, ");

            sqlBuilder.append("lr.submitted_on_date as submittedOnDate, ");
            sqlBuilder.append("sbu.username as submittedByUsername, ");
            sqlBuilder.append("sbu.firstname as submittedByFirstname, ");
            sqlBuilder.append("sbu.lastname as submittedByLastname, ");

            sqlBuilder.append("lr.approved_on_date as approvedOnDate, ");
            sqlBuilder.append("abu.username as approvedByUsername, ");
            sqlBuilder.append("abu.firstname as approvedByFirstname, ");
            sqlBuilder.append("abu.lastname as approvedByLastname, ");

            sqlBuilder.append("lr.rejected_on_date as rejectedOnDate, ");
            sqlBuilder.append("rbu.username as rejectedByUsername, ");
            sqlBuilder.append("rbu.firstname as rejectedByFirstname, ");
            sqlBuilder.append("rbu.lastname as rejectedByLastname, ");

            sqlBuilder.append("tv.id as termId,");
            sqlBuilder.append("tv.term_type as termType,");
            sqlBuilder.append("tv.applicable_date as variationApplicableFrom, ");
            sqlBuilder.append("tv.decimal_value as decimalValue, ");
            sqlBuilder.append("tv.date_value as dateValue, ");
            sqlBuilder.append("tv.is_specific_to_installment as isSpecificToInstallment ");

            sqlBuilder.append("from m_loan_reschedule_request lr ");
            sqlBuilder.append("left join m_code_value cv on cv.id = lr.reschedule_reason_cv_id ");
            sqlBuilder.append("left join m_appuser sbu on sbu.id = lr.submitted_by_user_id ");
            sqlBuilder.append("left join m_appuser abu on abu.id = lr.approved_by_user_id ");
            sqlBuilder.append("left join m_appuser rbu on rbu.id = lr.rejected_by_user_id ");
            sqlBuilder.append("left join m_loan ml on ml.id = lr.loan_id ");
            sqlBuilder.append("left join m_client mc on mc.id = ml.client_id ");
            sqlBuilder.append("join m_loan_reschedule_request_term_variations_mapping rrtvm on lr.id = rrtvm.loan_reschedule_request_id ");
            sqlBuilder.append("join m_loan_term_variations tv on tv.id = rrtvm.loan_term_variations_id and tv.parent_id is null");

            this.schema = sqlBuilder.toString();
        }

        private String schema() {
            return this.schema;
        }

        @Override
        @SuppressWarnings("unused")
        public LoanRescheduleRequestData mapRow(final ResultSet rs, final int rowNum) throws SQLException {
            final Long id = rs.getLong("id");
            final Long loanId = rs.getLong("loanId");
            final Integer statusEnumId = JdbcSupport.getInteger(rs, "statusEnum");
            final LoanRescheduleRequestStatusEnumData statusEnum = LoanRescheduleRequestEnumerations.status(statusEnumId);
            final String clientName = rs.getString("clientName");
            final String loanAccountNumber = rs.getString("loanAccountNumber");
            final Long clientId = rs.getLong("clientId");
            final Integer rescheduleFromInstallment = JdbcSupport.getInteger(rs, "rescheduleFromInstallment");
            final LocalDate rescheduleFromDate = JdbcSupport.getLocalDate(rs, "rescheduleFromDate");
            final Long rescheduleReasonCvId = JdbcSupport.getLong(rs, "rescheduleReasonCvId");
            final String rescheduleReasonCvValue = rs.getString("rescheduleReasonCvValue");
            final CodeValueData rescheduleReasonCodeValue = CodeValueData.instance(rescheduleReasonCvId, rescheduleReasonCvValue);
            final String rescheduleReasonComment = rs.getString("rescheduleReasonComment");
            final Boolean recalculateInterest = rs.getBoolean("recalculateInterest");

            final LocalDate submittedOnDate = JdbcSupport.getLocalDate(rs, "submittedOnDate");
            final String submittedByUsername = rs.getString("submittedByUsername");
            final String submittedByFirstname = rs.getString("submittedByFirstname");
            final String submittedByLastname = rs.getString("submittedByLastname");

            final LocalDate approvedOnDate = JdbcSupport.getLocalDate(rs, "approvedOnDate");
            final String approvedByUsername = rs.getString("approvedByUsername");
            final String approvedByFirstname = rs.getString("approvedByFirstname");
            final String approvedByLastname = rs.getString("approvedByLastname");

            final LocalDate rejectedOnDate = JdbcSupport.getLocalDate(rs, "rejectedOnDate");
            final String rejectedByUsername = rs.getString("rejectedByUsername");
            final String rejectedByFirstname = rs.getString("rejectedByFirstname");
            final String rejectedByLastname = rs.getString("rejectedByLastname");
            final Collection<CodeValueData> rescheduleReasons = null;
            final LoanRescheduleRequestTimelineData timeline = new LoanRescheduleRequestTimelineData(submittedOnDate, submittedByUsername,
                    submittedByFirstname, submittedByLastname, approvedOnDate, approvedByUsername, approvedByFirstname, approvedByLastname,
                    rejectedOnDate, rejectedByUsername, rejectedByFirstname, rejectedByLastname);

            Collection<LoanTermVariationsData> loanTermVariations = new ArrayList<>();

            do {
                Long tempId = rs.getLong("id");
                if (id.equals(tempId)) {
                    loanTermVariations.add(fetchLoanTermVariation(rs));
                } else {
                    rs.previous();
                    break;
                }
            } while (rs.next());

            return LoanRescheduleRequestData.instance(id, loanId, statusEnum, rescheduleFromInstallment, rescheduleFromDate,
                    rescheduleReasonCodeValue, rescheduleReasonComment, timeline, clientName, loanAccountNumber, clientId,
                    recalculateInterest, rescheduleReasons, loanTermVariations);
        }

        private LoanTermVariationsData fetchLoanTermVariation(final ResultSet rs) throws SQLException {
            final Long id = rs.getLong("termId");
            final LocalDate variationApplicableFrom = JdbcSupport.getLocalDate(rs, "variationApplicableFrom");
            final BigDecimal decimalValue = rs.getBigDecimal("decimalValue");
            final LocalDate dateValue = JdbcSupport.getLocalDate(rs, "dateValue");
            final boolean isSpecificToInstallment = rs.getBoolean("isSpecificToInstallment");
            final int termType = rs.getInt("termType");

            return new LoanTermVariationsData(id, LoanEnumerations.loanVariationType(termType), variationApplicableFrom, decimalValue,
                    dateValue, isSpecificToInstallment);
        }

    }

    private List<LoanRescheduleRequestData> readRescheduleRequests(final Predicate filter) {
        final List<Tuple> rows = queryFactory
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
                .where(filter) //
                .orderBy(mLoanRescheduleRequest.id.asc(), mLoanTermVariations.id.asc()) //
                .fetch();

        // The join returns one row per term variation, so group the rows by reschedule request id.
        final Map<Long, List<Tuple>> rowsByRequestId = new LinkedHashMap<>();
        for (final Tuple row : rows) {
            rowsByRequestId.computeIfAbsent(row.get(mLoanRescheduleRequest.id), id -> new ArrayList<>()).add(row);
        }
        return rowsByRequestId.values().stream().map(LoanRescheduleRequestReadPlatformServiceImpl::mapRescheduleRequestWithTermVariations)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<LoanRescheduleRequestData> readLoanRescheduleRequests(Long loanId) {
        this.loanRepositoryWrapper.findOneWithNotFoundDetection(loanId);
        return readRescheduleRequests(mLoanRescheduleRequest.loanId.eq(loanId));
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
    public LoanRescheduleRequestData readLoanRescheduleRequest(Long requestId) {
        final List<LoanRescheduleRequestData> requests = readRescheduleRequests(mLoanRescheduleRequest.id.eq(requestId));
        if (requests.isEmpty()) {
            return null;
        }
        return requests.get(0);
    }

    @Override
    public List<LoanRescheduleRequestData> readLoanRescheduleRequests(Long loanId, Integer statusEnum) {
        this.loanRepositoryWrapper.findOneWithNotFoundDetection(loanId);
        final String sql = "select " + LOAN_RESCHEDULE_REQUEST_ROW_MAPPER.schema() + " where lr.loan_id = ?" + " and lr.status_enum = ?";
        return this.jdbcTemplate.query(sql, LOAN_RESCHEDULE_REQUEST_ROW_MAPPER, loanId, statusEnum); // NOSONAR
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
