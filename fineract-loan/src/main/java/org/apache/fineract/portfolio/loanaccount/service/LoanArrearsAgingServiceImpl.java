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
package org.apache.fineract.portfolio.loanaccount.service;

import static org.apache.fineract.query.QMLoanArrearsAging.mLoanArrearsAging;

import com.google.common.base.Splitter;
import com.querydsl.core.Tuple;
import com.querydsl.core.types.Ops;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.sql.SQLExpressions;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.dml.SQLInsertClause;
import com.querydsl.sql.types.Null;
import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.event.business.BusinessEventListener;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanApplyOverdueChargeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanBalanceChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanDisbursalBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanUndoDisbursalBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.charge.LoanAddChargeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.charge.LoanWaiveChargeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.reaging.LoanReAgeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.reaging.LoanUndoReAgeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.reamortization.LoanReAmortizeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.reamortization.LoanUndoReAmortizeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanChargePaymentPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanForeClosurePostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanRefundPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionGoodwillCreditPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionMakeRepaymentPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionPayoutRefundPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanUndoWrittenOffBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanWaiveInterestBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanSummary;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.arrears.LoanArrearsData;
import org.apache.fineract.portfolio.loanaccount.loanschedule.data.LoanSchedulePeriodData;
import org.apache.fineract.query.QMLoan;
import org.apache.fineract.query.QMLoanRepaymentScheduleHistory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@RequiredArgsConstructor
public class LoanArrearsAgingServiceImpl implements LoanArrearsAgingService {

    protected final DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    protected final JdbcTemplate jdbcTemplate;
    protected final BusinessEventNotifierService businessEventNotifierService;
    protected final DatabaseSpecificSQLGenerator sqlGenerator;
    protected final SQLQueryFactory queryFactory;

    @PostConstruct
    public void registerForNotification() {
        businessEventNotifierService.addPostBusinessEventListener(LoanRefundPostBusinessEvent.class, new RefundEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanAdjustTransactionBusinessEvent.class,
                new AdjustTransactionBusinessEventEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanTransactionMakeRepaymentPostBusinessEvent.class,
                new MakeRepaymentEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanTransactionGoodwillCreditPostBusinessEvent.class,
                new GoodwillCreditEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanTransactionPayoutRefundPostBusinessEvent.class,
                new PaymentRefundEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanUndoWrittenOffBusinessEvent.class, new UndoWrittenOffEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanWaiveInterestBusinessEvent.class, new WaiveInterestEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanAddChargeBusinessEvent.class, new AddChargeEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanWaiveChargeBusinessEvent.class, new WaiveChargeEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanChargePaymentPostBusinessEvent.class,
                new LoanChargePaymentEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanApplyOverdueChargeBusinessEvent.class,
                new ApplyOverdueChargeEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanDisbursalBusinessEvent.class, new DisbursementEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanUndoDisbursalBusinessEvent.class, new UndoDisbursalEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanForeClosurePostBusinessEvent.class,
                new LoanForeClosureEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanBalanceChangedBusinessEvent.class,
                new LoanBalanceChangedEventListener());
        // re-aging and re-amortization move the outstanding amounts to other installments, so what is overdue changes
        businessEventNotifierService.addPostBusinessEventListener(LoanReAgeBusinessEvent.class, event -> handleArrearsForLoan(event.get()));
        businessEventNotifierService.addPostBusinessEventListener(LoanUndoReAgeBusinessEvent.class,
                event -> handleArrearsForLoan(event.get()));
        businessEventNotifierService.addPostBusinessEventListener(LoanReAmortizeBusinessEvent.class,
                event -> handleArrearsForLoan(event.get()));
        businessEventNotifierService.addPostBusinessEventListener(LoanUndoReAmortizeBusinessEvent.class,
                event -> handleArrearsForLoan(event.get()));
    }

    @Override
    public void updateLoanArrearsAgeingDetailsWithOriginalSchedule(final Loan loan) {
        int count = this.jdbcTemplate.queryForObject("select count(mla.loan_id) from m_loan_arrears_aging mla where mla.loan_id =?",
                Integer.class, loan.getId());
        final Map<Long, List<LoanSchedulePeriodData>> scheduleDate = getOriginalSchedule(List.of(loan.getId()));
        if (!scheduleDate.isEmpty()) {
            final List<Map<String, Object>> transactions = getLoanSummary(loan.getId(), loan.getSummary());
            updateScheduleWithPaidDetail(scheduleDate, transactions);
            final LoanArrearsData arrears = calculateOriginalScheduleArrears(scheduleDate.get(loan.getId()));
            if (arrears.isOverdue()) {
                saveArrears(loan.getId(), arrears, count == 0);
            } else {
                queryFactory.delete(mLoanArrearsAging).where(mLoanArrearsAging.loanId.eq(loan.getId())).execute();
            }
        }
    }

    @Override
    public Map<Long, List<LoanSchedulePeriodData>> getScheduleDate(String loanId) {
        // The string may hold one loan id or a comma-separated list of loan ids
        List<Long> loanIds = Splitter.on(',').trimResults().splitToStream(loanId).map(Long::valueOf).toList();
        return getOriginalSchedule(loanIds);
    }

    @Override
    @Transactional
    public void updateLoanArrearsAgeingDetails(final Loan loan) {
        if (loan != null) {
            int count = this.jdbcTemplate.queryForObject("select count(mla.loan_id) from m_loan_arrears_aging mla where mla.loan_id =?",
                    Integer.class, loan.getId());
            final LoanArrearsData arrears = calculateArrearsForLoan(loan);
            if (arrears.isOverdue()) {
                saveArrears(loan.getId(), arrears, count == 0);
            } else {
                deleteArrearsByLoanId(loan.getId());
            }
        }
    }

    private void deleteArrearsByLoanId(final Long loanId) {
        final Predicate filter = loanId == null ? Expressions.predicate(Ops.EQ, mLoanArrearsAging.loanId, Null.CONSTANT)
                : mLoanArrearsAging.loanId.eq(loanId);
        queryFactory.delete(mLoanArrearsAging).where(filter).execute();
    }

    @Override
    public LoanArrearsData calculateArrearsForLoan(Loan loan) {
        List<LoanRepaymentScheduleInstallment> installments = loan.getRepaymentScheduleInstallments();
        BigDecimal principalOverdue = BigDecimal.ZERO;
        BigDecimal interestOverdue = BigDecimal.ZERO;
        BigDecimal feeOverdue = BigDecimal.ZERO;
        BigDecimal penaltyOverdue = BigDecimal.ZERO;
        LocalDate businessDate = DateUtils.getBusinessLocalDate();
        LocalDate overDueSince = businessDate;
        for (LoanRepaymentScheduleInstallment installment : installments) {
            if (DateUtils.isBefore(installment.getDueDate(), businessDate)) {
                principalOverdue = principalOverdue.add(installment.getPrincipalOutstanding(loan.getCurrency()).getAmount());
                interestOverdue = interestOverdue.add(installment.getInterestOutstanding(loan.getCurrency()).getAmount());
                feeOverdue = feeOverdue.add(installment.getFeeChargesOutstanding(loan.getCurrency()).getAmount());
                penaltyOverdue = penaltyOverdue.add(installment.getPenaltyChargesOutstanding(loan.getCurrency()).getAmount());
                if (installment.isNotFullyPaidOff() && DateUtils.isAfter(overDueSince, installment.getDueDate())) {
                    overDueSince = installment.getDueDate();
                }
            }
        }
        BigDecimal totalOverDue = principalOverdue.add(interestOverdue).add(feeOverdue).add(penaltyOverdue);
        boolean isOverdue = totalOverDue.compareTo(BigDecimal.ZERO) > 0;
        if (!isOverdue) {
            overDueSince = null;
        }

        LoanArrearsData result = new LoanArrearsData();
        result.setPrincipalOverdue(principalOverdue);
        result.setInterestOverdue(interestOverdue);
        result.setFeeOverdue(feeOverdue);
        result.setPenaltyOverdue(penaltyOverdue);
        result.setTotalOverdue(totalOverDue);
        result.setOverDueSince(overDueSince);
        result.setOverdue(isOverdue);
        return result;
    }

    private void saveArrears(final Long loanId, final LoanArrearsData arrears, final boolean insert) {
        if (insert) {
            bind(queryFactory.insert(mLoanArrearsAging), loanId, arrears).execute();
        } else {
            jdbcTemplate.update(constructUpdateStatement(loanId, arrears.getPrincipalOverdue(), arrears.getInterestOverdue(),
                    arrears.getFeeOverdue(), arrears.getPenaltyOverdue(), arrears.getOverDueSince()));
        }
    }

    private List<Map<String, Object>> getLoanSummary(final Long loanId, final LoanSummary loanSummary) {
        List<Map<String, Object>> transactionDetail = new ArrayList<>();
        Map<String, Object> transactionMap = new HashMap<>();

        transactionMap.put("loanId", loanId);
        transactionMap.put("principalAmtPaid", loanSummary.getTotalPrincipalRepaid());
        transactionMap.put("principalAmtWrittenoff", loanSummary.getTotalPrincipalWrittenOff());
        transactionMap.put("interestAmtPaid", loanSummary.getTotalInterestRepaid());
        transactionMap.put("interestAmtWaived", loanSummary.getTotalInterestWaived());
        transactionMap.put("feeAmtPaid", loanSummary.getTotalFeeChargesRepaid());
        transactionMap.put("feeAmtWaived", loanSummary.getTotalFeeChargesWaived());
        transactionMap.put("penaltyAmtPaid", loanSummary.getTotalPenaltyChargesRepaid());
        transactionMap.put("penaltyAmtWaived", loanSummary.getTotalPenaltyChargesWaived());
        transactionDetail.add(transactionMap);
        return transactionDetail;

    }

    @Override
    public int insertOriginalScheduleArrears(final Map<Long, List<LoanSchedulePeriodData>> schedules) {
        if (schedules.isEmpty()) {
            return 0;
        }
        final SQLInsertClause insert = queryFactory.insert(mLoanArrearsAging);
        for (final Map.Entry<Long, List<LoanSchedulePeriodData>> entry : schedules.entrySet()) {
            final LoanArrearsData arrears = calculateOriginalScheduleArrears(entry.getValue());
            if (arrears.isOverdue()) {
                bind(insert, entry.getKey(), arrears).addBatch();
            }
        }
        final int count = insert.getBatchCount();
        if (count > 0) {
            insert.execute();
        }
        return count;
    }

    private LoanArrearsData calculateOriginalScheduleArrears(final List<LoanSchedulePeriodData> periods) {
        BigDecimal principalOverdue = BigDecimal.ZERO;
        BigDecimal interestOverdue = BigDecimal.ZERO;
        BigDecimal feeOverdue = BigDecimal.ZERO;
        BigDecimal penaltyOverdue = BigDecimal.ZERO;
        LocalDate overDueSince = DateUtils.getBusinessLocalDate();

        // TODO: this needs to be refactored to use the calculateArrearsForLoan method.
        for (final LoanSchedulePeriodData loanSchedulePeriodData : periods) {
            if (!loanSchedulePeriodData.getComplete()) {
                principalOverdue = principalOverdue
                        .add(loanSchedulePeriodData.getPrincipalDue().subtract(loanSchedulePeriodData.getPrincipalPaid()));
                interestOverdue = interestOverdue
                        .add(loanSchedulePeriodData.getInterestDue().subtract(loanSchedulePeriodData.getInterestPaid()));
                feeOverdue = feeOverdue.add(loanSchedulePeriodData.getFeeChargesDue().subtract(loanSchedulePeriodData.getFeeChargesPaid()));
                penaltyOverdue = penaltyOverdue
                        .add(loanSchedulePeriodData.getPenaltyChargesDue().subtract(loanSchedulePeriodData.getPenaltyChargesPaid()));
                if (DateUtils.isAfter(overDueSince, loanSchedulePeriodData.getDueDate())
                        && MathUtil.isGreaterThan(loanSchedulePeriodData.getPrincipalDue(), loanSchedulePeriodData.getPrincipalPaid())) {
                    overDueSince = loanSchedulePeriodData.getDueDate();
                }
            }
        }
        final LoanArrearsData arrears = new LoanArrearsData();
        arrears.setPrincipalOverdue(principalOverdue);
        arrears.setInterestOverdue(interestOverdue);
        arrears.setFeeOverdue(feeOverdue);
        arrears.setPenaltyOverdue(penaltyOverdue);
        arrears.setTotalOverdue(principalOverdue.add(interestOverdue).add(feeOverdue).add(penaltyOverdue));
        arrears.setOverDueSince(overDueSince);
        arrears.setOverdue(principalOverdue.signum() > 0);
        return arrears;
    }

    private static SQLInsertClause bind(final SQLInsertClause insert, final Long loanId, final LoanArrearsData arrears) {
        return insert.set(mLoanArrearsAging.loanId, loanId).set(mLoanArrearsAging.principalOverdueDerived, arrears.getPrincipalOverdue())
                .set(mLoanArrearsAging.interestOverdueDerived, arrears.getInterestOverdue())
                .set(mLoanArrearsAging.feeChargesOverdueDerived, arrears.getFeeOverdue())
                .set(mLoanArrearsAging.penaltyChargesOverdueDerived, arrears.getPenaltyOverdue())
                .set(mLoanArrearsAging.totalOverdueDerived, arrears.getTotalOverdue()).set(mLoanArrearsAging.overdueSinceDateDerived,
                        Expressions.dateTemplate(Date.class, "{0}", Expressions.constant(arrears.getOverDueSince())));
    }

    private String constructUpdateStatement(final Long loanId, BigDecimal principalOverdue, BigDecimal interestOverdue,
            BigDecimal feeOverdue, BigDecimal penaltyOverdue, LocalDate overDueSince) {
        final StringBuilder insertStatementBuilder = new StringBuilder(900);
        insertStatementBuilder.append("UPDATE m_loan_arrears_aging SET principal_overdue_derived=");
        insertStatementBuilder.append(principalOverdue).append(", interest_overdue_derived=");
        insertStatementBuilder.append(interestOverdue).append(", fee_charges_overdue_derived=");
        insertStatementBuilder.append(feeOverdue).append(", penalty_charges_overdue_derived=");
        insertStatementBuilder.append(penaltyOverdue).append(", total_overdue_derived=");
        BigDecimal totalOverDue = principalOverdue.add(interestOverdue).add(feeOverdue).add(penaltyOverdue);
        insertStatementBuilder.append(totalOverDue).append(",overdue_since_date_derived= '");
        insertStatementBuilder.append(this.formatter.format(overDueSince)).append("' ");
        insertStatementBuilder.append("WHERE  loan_id=").append(loanId);
        return insertStatementBuilder.toString();
    }

    @Override
    public void updateScheduleWithPaidDetail(Map<Long, List<LoanSchedulePeriodData>> scheduleDate, List<Map<String, Object>> loanSummary) {
        for (Map<String, Object> transactionMap : loanSummary) {
            String longValue = transactionMap.get("loanId").toString();
            Long loanId = Long.parseLong(longValue);
            BigDecimal principalAmtPaid = (BigDecimal) transactionMap.get("principalAmtPaid");
            BigDecimal principalAmtWrittenoff = (BigDecimal) transactionMap.get("principalAmtWrittenoff");
            BigDecimal interestAmtPaid = (BigDecimal) transactionMap.get("interestAmtPaid");
            BigDecimal interestAmtWaived = (BigDecimal) transactionMap.get("interestAmtWaived");
            BigDecimal feeAmtPaid = (BigDecimal) transactionMap.get("feeAmtPaid");
            BigDecimal feeAmtWaived = (BigDecimal) transactionMap.get("feeAmtWaived");
            BigDecimal penaltyAmtPaid = (BigDecimal) transactionMap.get("penaltyAmtPaid");
            BigDecimal penaltyAmtWaived = (BigDecimal) transactionMap.get("penaltyAmtWaived");

            BigDecimal principalAmt = principalAmtPaid.add(principalAmtWrittenoff);
            BigDecimal interestAmt = interestAmtPaid.add(interestAmtWaived);
            BigDecimal feeAmt = feeAmtPaid.add(feeAmtWaived);
            BigDecimal penaltyAmt = penaltyAmtPaid.add(penaltyAmtWaived);

            List<LoanSchedulePeriodData> loanSchedulePeriodDataList = scheduleDate.get(loanId);
            if (loanSchedulePeriodDataList != null) {
                List<LoanSchedulePeriodData> updatedPeriodData = new ArrayList<>(loanSchedulePeriodDataList.size());
                for (LoanSchedulePeriodData loanSchedulePeriodData : loanSchedulePeriodDataList) {
                    BigDecimal principalPaid;
                    BigDecimal interestPaid;
                    BigDecimal feeChargesPaid;
                    BigDecimal penaltyChargesPaid;
                    boolean isComplete = true;
                    if (loanSchedulePeriodData.getPrincipalDue().compareTo(principalAmt) > 0) {
                        principalPaid = principalAmt;
                        principalAmt = BigDecimal.ZERO;
                        isComplete = false;
                    } else {
                        principalPaid = loanSchedulePeriodData.getPrincipalDue();
                        principalAmt = principalAmt.subtract(loanSchedulePeriodData.getPrincipalDue());
                    }

                    if (loanSchedulePeriodData.getInterestDue().compareTo(interestAmt) > 0) {
                        interestPaid = interestAmt;
                        interestAmt = BigDecimal.ZERO;
                        isComplete = false;
                    } else {
                        interestPaid = loanSchedulePeriodData.getInterestDue();
                        interestAmt = interestAmt.subtract(loanSchedulePeriodData.getInterestDue());
                    }
                    if (loanSchedulePeriodData.getFeeChargesDue().compareTo(feeAmt) > 0) {
                        feeChargesPaid = feeAmt;
                        feeAmt = BigDecimal.ZERO;
                        isComplete = false;
                    } else {
                        feeChargesPaid = loanSchedulePeriodData.getFeeChargesDue();
                        feeAmt = feeAmt.subtract(loanSchedulePeriodData.getFeeChargesDue());
                    }
                    if (loanSchedulePeriodData.getPenaltyChargesDue().compareTo(penaltyAmt) > 0) {
                        penaltyChargesPaid = penaltyAmt;
                        penaltyAmt = BigDecimal.ZERO;
                        isComplete = false;
                    } else {
                        penaltyChargesPaid = loanSchedulePeriodData.getPenaltyChargesDue();
                        penaltyAmt = penaltyAmt.subtract(loanSchedulePeriodData.getPenaltyChargesDue());
                    }

                    LoanSchedulePeriodData periodData = LoanSchedulePeriodData.withPaidDetail(loanSchedulePeriodData, isComplete,
                            principalPaid, interestPaid, feeChargesPaid, penaltyChargesPaid);
                    updatedPeriodData.add(periodData);
                }
                loanSchedulePeriodDataList.clear();
                loanSchedulePeriodDataList.addAll(updatedPeriodData);
            }
        }
    }

    private Map<Long, List<LoanSchedulePeriodData>> getOriginalSchedule(List<Long> loanIds) {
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

    private void handleArrearsForLoan(Loan loan) {
        if (loan != null && loan.isOpen() && loan.isInterestBearingAndInterestRecalculationEnabled()
                && loan.loanProduct().isArrearsBasedOnOriginalSchedule()) {
            updateLoanArrearsAgeingDetailsWithOriginalSchedule(loan);
        } else {
            updateLoanArrearsAgeingDetails(loan);
        }
    }

    private final class RefundEventListener implements BusinessEventListener<LoanRefundPostBusinessEvent> {

        @SuppressWarnings("unused")
        @Override
        public void onBusinessEvent(LoanRefundPostBusinessEvent event) {
            LoanTransaction loanTransaction = event.get();
            Loan loan = loanTransaction.getLoan();
            handleArrearsForLoan(loan);
        }
    }

    private final class AdjustTransactionBusinessEventEventListener implements BusinessEventListener<LoanAdjustTransactionBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanAdjustTransactionBusinessEvent event) {
            LoanTransaction loanTransaction = event.get().getTransactionToAdjust();
            if (loanTransaction == null) {
                loanTransaction = event.get().getNewTransactionDetail();
            }
            Loan loan = loanTransaction.getLoan();
            handleArrearsForLoan(loan);
        }
    }

    private final class MakeRepaymentEventListener implements BusinessEventListener<LoanTransactionMakeRepaymentPostBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanTransactionMakeRepaymentPostBusinessEvent event) {
            LoanTransaction loanTransaction = event.get();
            Loan loan = loanTransaction.getLoan();
            handleArrearsForLoan(loan);
        }
    }

    private final class UndoWrittenOffEventListener implements BusinessEventListener<LoanUndoWrittenOffBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanUndoWrittenOffBusinessEvent event) {
            LoanTransaction loanTransaction = event.get();
            Loan loan = loanTransaction.getLoan();
            handleArrearsForLoan(loan);
        }
    }

    private final class WaiveInterestEventListener implements BusinessEventListener<LoanWaiveInterestBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanWaiveInterestBusinessEvent event) {
            LoanTransaction loanTransaction = event.get();
            Loan loan = loanTransaction.getLoan();
            handleArrearsForLoan(loan);
        }
    }

    private final class LoanForeClosureEventListener implements BusinessEventListener<LoanForeClosurePostBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanForeClosurePostBusinessEvent event) {
            LoanTransaction loanTransaction = event.get();
            Loan loan = loanTransaction.getLoan();
            handleArrearsForLoan(loan);
        }
    }

    private final class LoanChargePaymentEventListener implements BusinessEventListener<LoanChargePaymentPostBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanChargePaymentPostBusinessEvent event) {
            LoanTransaction loanTransaction = event.get();
            Loan loan = loanTransaction.getLoan();
            handleArrearsForLoan(loan);
        }
    }

    private final class AddChargeEventListener implements BusinessEventListener<LoanAddChargeBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanAddChargeBusinessEvent event) {
            LoanCharge loanCharge = event.get();
            Loan loan = loanCharge.getLoan();
            handleArrearsForLoan(loan);
        }
    }

    private final class WaiveChargeEventListener implements BusinessEventListener<LoanWaiveChargeBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanWaiveChargeBusinessEvent event) {
            LoanCharge loanCharge = event.get();
            Loan loan = loanCharge.getLoan();
            handleArrearsForLoan(loan);
        }
    }

    private final class ApplyOverdueChargeEventListener implements BusinessEventListener<LoanApplyOverdueChargeBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanApplyOverdueChargeBusinessEvent event) {
            Loan loan = event.get();
            handleArrearsForLoan(loan);
        }
    }

    private final class DisbursementEventListener implements BusinessEventListener<LoanDisbursalBusinessEvent> {

        @SuppressWarnings("unused")
        @Override
        public void onBusinessEvent(LoanDisbursalBusinessEvent event) {
            Loan loan = event.get();
            updateLoanArrearsAgeingDetails(loan);
        }
    }

    private final class UndoDisbursalEventListener implements BusinessEventListener<LoanUndoDisbursalBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanUndoDisbursalBusinessEvent event) {
            jdbcTemplate.update("DELETE FROM m_loan_arrears_aging WHERE loan_id=?", event.get().getId());
        }
    }

    private final class GoodwillCreditEventListener implements BusinessEventListener<LoanTransactionGoodwillCreditPostBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanTransactionGoodwillCreditPostBusinessEvent event) {
            LoanTransaction loanTransaction = event.get();
            Loan loan = loanTransaction.getLoan();
            handleArrearsForLoan(loan);
        }
    }

    private final class PaymentRefundEventListener implements BusinessEventListener<LoanTransactionPayoutRefundPostBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanTransactionPayoutRefundPostBusinessEvent event) {
            LoanTransaction loanTransaction = event.get();
            Loan loan = loanTransaction.getLoan();
            handleArrearsForLoan(loan);
        }
    }

    private final class LoanBalanceChangedEventListener implements BusinessEventListener<LoanBalanceChangedBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanBalanceChangedBusinessEvent event) {
            Loan loan = event.get();
            handleArrearsForLoan(loan);
        }
    }
}
