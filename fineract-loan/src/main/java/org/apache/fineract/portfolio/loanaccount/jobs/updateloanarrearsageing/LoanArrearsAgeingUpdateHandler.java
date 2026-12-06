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
package org.apache.fineract.portfolio.loanaccount.jobs.updateloanarrearsageing;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.sql.SQLExpressions;
import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.portfolio.loanaccount.loanschedule.data.LoanSchedulePeriodData;
import org.apache.fineract.portfolio.loanaccount.service.LoanArrearsAgingService;
import org.apache.fineract.query.QMLoan;
import org.apache.fineract.query.QMLoanRepaymentScheduleHistory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class LoanArrearsAgeingUpdateHandler {

    private final JdbcTemplate jdbcTemplate;
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final LoanArrearsAgingService loanArrearsAgingService;
    private final SQLQueryFactory queryFactory;

    private void truncateLoanArrearsAgingDetails() {
        jdbcTemplate.execute("truncate table m_loan_arrears_aging");
    }

    private void deleteLoanArrearsAgingDetails(List<Long> loanIds) {
        // delete existing record for loan from m_loan_arrears_aging table
        for (Long loanId : loanIds) {
            jdbcTemplate.update("delete from m_loan_arrears_aging where loan_id=?", loanId);
        }
    }

    public void updateLoanArrearsAgeingDetailsForAllLoans() {
        truncateLoanArrearsAgingDetails();
        String insertSQLStatement = buildQueryForInsertAgeingDetails(true);
        List<String> insertStatements = updateLoanArrearsAgeingDetailsWithOriginalScheduleForAllLoans();
        insertStatements.add(0, insertSQLStatement);
        final int[] records = this.jdbcTemplate.batchUpdate(insertStatements.toArray(new String[0]));
        if (log.isDebugEnabled()) {
            int result = 0;
            for (int record : records) {
                result += record;
            }
            log.debug("Records affected by updateLoanArrearsAgeingDetails: {}", result);
        }
    }

    public void updateLoanArrearsAgeingDetails(List<Long> loanIdsForUpdate) {

        deleteLoanArrearsAgingDetails(loanIdsForUpdate);
        String insertSQLStatement = buildQueryForInsertAgeingDetails(false);
        List<Object[]> batch = new ArrayList<Object[]>();
        if (!loanIdsForUpdate.isEmpty()) {
            for (Long loanId : loanIdsForUpdate) {
                Object[] values = new Object[] { loanId };
                batch.add(values);
            }
        }
        final int[] recordsUpdatedWithoutOriginalSchedule = this.jdbcTemplate.batchUpdate(insertSQLStatement, batch);
        int[] recordsUpdatedWithOriginalSchedule = new int[0];
        List<String> insertStatements = updateLoanArrearsAgeingDetailsWithOriginalSchedule(loanIdsForUpdate);
        if (!insertStatements.isEmpty()) {
            recordsUpdatedWithOriginalSchedule = this.jdbcTemplate.batchUpdate(insertStatements.toArray(new String[0]));

        }
        if (log.isDebugEnabled()) {
            int result = 0;
            for (int recordWithoutOriginalSchedule : recordsUpdatedWithoutOriginalSchedule) {
                result += recordWithoutOriginalSchedule;
            }
            if (recordsUpdatedWithOriginalSchedule.length > 0) {
                for (int recordWithOriginalSchedule : recordsUpdatedWithOriginalSchedule) {
                    result += recordWithOriginalSchedule;
                }
            }
            log.debug("Records affected by updateLoanArrearsAgeingDetails: {}", result);
        }

    }

    private String buildQueryForInsertAgeingDetails(boolean isForAllLoans) {
        final StringBuilder insertSqlStatementBuilder = new StringBuilder(900);
        final String principalOverdueCalculationSql = "SUM(COALESCE(mr.principal_amount, 0) - coalesce(mr.principal_completed_derived, 0) - coalesce(mr.principal_writtenoff_derived, 0))";
        final String interestOverdueCalculationSql = "SUM(COALESCE(mr.interest_amount, 0) - coalesce(mr.interest_writtenoff_derived, 0) - coalesce(mr.interest_waived_derived, 0) - "
                + "coalesce(mr.interest_completed_derived, 0))";
        final String feeChargesOverdueCalculationSql = "SUM(COALESCE(mr.fee_charges_amount, 0) - coalesce(mr.fee_charges_writtenoff_derived, 0) - "
                + "coalesce(mr.fee_charges_waived_derived, 0) - coalesce(mr.fee_charges_completed_derived, 0))";
        final String penaltyChargesOverdueCalculationSql = "SUM(COALESCE(mr.penalty_charges_amount, 0) - coalesce(mr.penalty_charges_writtenoff_derived, 0) - "
                + "coalesce(mr.penalty_charges_waived_derived, 0) - coalesce(mr.penalty_charges_completed_derived, 0))";

        insertSqlStatementBuilder.append(
                "INSERT INTO m_loan_arrears_aging(loan_id,principal_overdue_derived,interest_overdue_derived,fee_charges_overdue_derived,penalty_charges_overdue_derived,total_overdue_derived,overdue_since_date_derived)");
        insertSqlStatementBuilder.append("select ml.id as loanId,");
        insertSqlStatementBuilder.append(principalOverdueCalculationSql + " as principal_overdue_derived,");
        insertSqlStatementBuilder.append(interestOverdueCalculationSql + " as interest_overdue_derived,");
        insertSqlStatementBuilder.append(feeChargesOverdueCalculationSql + " as fee_charges_overdue_derived,");
        insertSqlStatementBuilder.append(penaltyChargesOverdueCalculationSql + " as penalty_charges_overdue_derived,");
        insertSqlStatementBuilder.append(principalOverdueCalculationSql + "+" + interestOverdueCalculationSql + "+");
        insertSqlStatementBuilder
                .append(feeChargesOverdueCalculationSql + "+" + penaltyChargesOverdueCalculationSql + " as total_overdue_derived,");
        insertSqlStatementBuilder.append("MIN(mr.duedate) as overdue_since_date_derived ");
        insertSqlStatementBuilder.append(" FROM m_loan ml ");
        insertSqlStatementBuilder.append(" INNER JOIN m_loan_repayment_schedule mr on mr.loan_id = ml.id ");
        insertSqlStatementBuilder.append(" left join m_product_loan_recalculation_details prd on prd.product_id = ml.product_id ");
        insertSqlStatementBuilder.append(" WHERE ml.loan_status_id = 300 ");// active
        if (!isForAllLoans) {
            insertSqlStatementBuilder.append(" and ml.id IN (?)");
        }
        insertSqlStatementBuilder.append(" and mr.completed_derived is false ");
        insertSqlStatementBuilder.append(" and mr.duedate < ")
                .append(sqlGenerator.subDate(sqlGenerator.currentBusinessDate(), "COALESCE(ml.grace_on_arrears_ageing, 0)", "day"))
                .append(" ");
        insertSqlStatementBuilder
                .append(" and (prd.arrears_based_on_original_schedule = false or prd.arrears_based_on_original_schedule is null) ");
        insertSqlStatementBuilder.append(" GROUP BY ml.id");
        return insertSqlStatementBuilder.toString();
    }

    private List<String> updateLoanArrearsAgeingDetailsWithOriginalSchedule(List<Long> loanIdsForUpdate) {
        List<String> insertStatement = new ArrayList<>();
        String sqlForLoanIdentifiers = buildQueryForLoanIdentifiersWithOriginalSchedule(false);
        List<Object> loanIdsForQuery = new ArrayList<>();
        for (Long loanId : loanIdsForUpdate) {
            loanIdsForQuery.add(loanId);
        }
        List<Long> loanIds = this.jdbcTemplate.queryForList(sqlForLoanIdentifiers, loanIdsForQuery.toArray(), new int[] { Types.BIGINT },
                Long.class);
        if (!loanIds.isEmpty()) {
            Map<Long, List<LoanSchedulePeriodData>> scheduleDate = getScheduleDate(loanIds);
            List<Map<String, Object>> loanSummary = getLoanSummary(loanIds);
            loanArrearsAgingService.updateScheduleWithPaidDetail(scheduleDate, loanSummary);
            loanArrearsAgingService.createInsertStatements(insertStatement, scheduleDate, true);
        }

        return insertStatement;
    }

    private List<String> updateLoanArrearsAgeingDetailsWithOriginalScheduleForAllLoans() {
        List<String> insertStatement = new ArrayList<>();
        String sqlForLoanIdentifiers = buildQueryForLoanIdentifiersWithOriginalSchedule(true);
        List<Long> loanIds = this.jdbcTemplate.queryForList(sqlForLoanIdentifiers, Long.class);
        if (!loanIds.isEmpty()) {
            Map<Long, List<LoanSchedulePeriodData>> scheduleDate = getScheduleDate(loanIds);
            List<Map<String, Object>> loanSummary = getLoanSummary(loanIds);
            loanArrearsAgingService.updateScheduleWithPaidDetail(scheduleDate, loanSummary);
            loanArrearsAgingService.createInsertStatements(insertStatement, scheduleDate, true);
        }

        return insertStatement;
    }

    private String buildQueryForLoanIdentifiersWithOriginalSchedule(boolean isForAllLoans) {
        final StringBuilder loanIdentifier = new StringBuilder();
        loanIdentifier.append("select ml.id as loanId FROM m_loan ml  ");
        loanIdentifier.append("INNER JOIN m_loan_repayment_schedule mr on mr.loan_id = ml.id ");
        loanIdentifier.append(
                "inner join m_product_loan_recalculation_details prd on prd.product_id = ml.product_id and prd.arrears_based_on_original_schedule = true  ");
        loanIdentifier.append("WHERE ml.loan_status_id = 300 ");
        if (!isForAllLoans) {
            loanIdentifier.append(" and ml.id IN (?)");
        }
        loanIdentifier.append(" and mr.completed_derived is false  and mr.duedate < ")
                .append(sqlGenerator.subDate(sqlGenerator.currentBusinessDate(), "COALESCE(ml.grace_on_arrears_ageing, 0)", "day"))
                .append(" group by ml.id");
        return loanIdentifier.toString();
    }

    private List<Map<String, Object>> getLoanSummary(final List<Long> loanIds) {
        QMLoan ml = new QMLoan("ml");
        List<Tuple> result = queryFactory
                .select(ml.id.as("loanId"), ml.principalRepaidDerived.as("principalAmtPaid"),
                        ml.principalWrittenoffDerived.as("principalAmtWrittenoff"), ml.interestRepaidDerived.as("interestAmtPaid"),
                        ml.interestWaivedDerived.as("interestAmtWaived"), ml.feeChargesRepaidDerived.as("feeAmtPaid"),
                        ml.feeChargesWaivedDerived.as("feeAmtWaived"), ml.penaltyChargesRepaidDerived.as("penaltyAmtPaid"),
                        ml.penaltyChargesWaivedDerived.as("penaltyAmtWaived"))
                .from(ml).where(ml.id.in(loanIds)).orderBy(ml.id.asc()).fetch();

        return result.stream().map(LoanArrearsAgeingUpdateHandler::mapLoanSummary).toList();

    }

    private static Map<String, Object> mapLoanSummary(Tuple row) {
        Map<String, Object> summary = new HashMap<>();
        summary.put("loanId", row.get(0, Long.class));
        summary.put("principalAmtPaid", row.get(1, BigDecimal.class));
        summary.put("principalAmtWrittenoff", row.get(2, BigDecimal.class));
        summary.put("interestAmtPaid", row.get(3, BigDecimal.class));
        summary.put("interestAmtWaived", row.get(4, BigDecimal.class));
        summary.put("feeAmtPaid", row.get(5, BigDecimal.class));
        summary.put("feeAmtWaived", row.get(6, BigDecimal.class));
        summary.put("penaltyAmtPaid", row.get(7, BigDecimal.class));
        summary.put("penaltyAmtWaived", row.get(8, BigDecimal.class));

        return summary;

    }

    private Map<Long, List<LoanSchedulePeriodData>> getScheduleDate(List<Long> loanIds) {
        QMLoan ml = new QMLoan("ml");
        QMLoanRepaymentScheduleHistory mr = new QMLoanRepaymentScheduleHistory("mr");
        QMLoanRepaymentScheduleHistory lrs = new QMLoanRepaymentScheduleHistory("lrs");
        String overdueDateSql = sqlGenerator.subDate(sqlGenerator.currentBusinessDate(), "{0}", "day");
        List<Tuple> rows = queryFactory
                .select(ml.id, mr.installment, mr.fromdate, mr.duedate, mr.principalAmount, mr.interestAmount, mr.feeChargesAmount,
                        mr.penaltyChargesAmount)
                .from(ml).innerJoin(mr).on(mr.loanId.eq(ml.id))
                .where(mr.duedate.before(Expressions.dateTemplate(Date.class, overdueDateSql, ml.graceOnArrearsAgeing.coalesce(0))),
                        ml.id.in(loanIds),
                        mr.version.eq(SQLExpressions.select(lrs.version.max()).from(lrs).where(lrs.loanId.eq(mr.loanId))))
                .orderBy(ml.id.asc(), mr.duedate.asc()).fetch();
        Map<Long, List<LoanSchedulePeriodData>> scheduleDate = new HashMap<>();
        for (Tuple row : rows) {
            scheduleDate.computeIfAbsent(row.get(0, Long.class), ignored -> new ArrayList<>()).add(mapSchedulePeriod(row));
        }
        return scheduleDate;
    }

    private static LoanSchedulePeriodData mapSchedulePeriod(Tuple row) {
        Date fromDate = row.get(2, Date.class);
        Date dueDate = row.get(3, Date.class);
        return LoanSchedulePeriodData.repaymentOnlyPeriod(row.get(1, Integer.class), fromDate == null ? null : fromDate.toLocalDate(),
                dueDate.toLocalDate(), zeroIfNull(row.get(4, BigDecimal.class)), null, zeroIfNull(row.get(5, BigDecimal.class)),
                zeroIfNull(row.get(6, BigDecimal.class)), zeroIfNull(row.get(7, BigDecimal.class)));
    }

    private static BigDecimal zeroIfNull(BigDecimal amount) {
        return amount == null ? BigDecimal.ZERO : amount;
    }

}
