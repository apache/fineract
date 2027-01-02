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

import static java.lang.Boolean.TRUE;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.infrastructure.security.utils.SqlIdentifierValidator;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.staff.data.StaffData;
import org.apache.fineract.organisation.staff.service.StaffReadService;
import org.apache.fineract.portfolio.calendar.data.CalendarData;
import org.apache.fineract.portfolio.calendar.domain.CalendarEntityType;
import org.apache.fineract.portfolio.calendar.service.CalendarReadPlatformService;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.client.data.ClientData;
import org.apache.fineract.portfolio.client.service.ClientReadPlatformService;
import org.apache.fineract.portfolio.delinquency.data.DelinquencyRangeData;
import org.apache.fineract.portfolio.delinquency.service.DelinquencyReadPlatformService;
import org.apache.fineract.portfolio.floatingrates.data.InterestRatePeriodData;
import org.apache.fineract.portfolio.floatingrates.service.FloatingRatesReadService;
import org.apache.fineract.portfolio.group.data.GroupGeneralData;
import org.apache.fineract.portfolio.group.data.GroupRoleData;
import org.apache.fineract.portfolio.group.service.GroupReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.data.DisbursementData;
import org.apache.fineract.portfolio.loanaccount.data.LoanAccountData;
import org.apache.fineract.portfolio.loanaccount.data.LoanApprovalData;
import org.apache.fineract.portfolio.loanaccount.data.LoanRepaymentScheduleInstallmentData;
import org.apache.fineract.portfolio.loanaccount.data.LoanTransactionData;
import org.apache.fineract.portfolio.loanaccount.data.PaidInAdvanceData;
import org.apache.fineract.portfolio.loanaccount.data.RepaymentScheduleRelatedLoanData;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepaymentPeriodData;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanaccount.loanschedule.data.LoanScheduleData;
import org.apache.fineract.portfolio.loanaccount.loanschedule.data.OverdueLoanScheduleData;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleType;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanTransactionMapper;
import org.apache.fineract.portfolio.loanaccount.repository.LoanCapitalizedIncomeBalanceRepository;
import org.apache.fineract.portfolio.loanproduct.data.LoanProductData;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductReadPlatformService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoanReadPlatformServiceImpl implements LoanReadPlatformService, LoanReadPlatformServiceCommon {

    private final JdbcTemplate jdbcTemplate;
    private final PlatformSecurityContext context;
    private final LoanRepositoryWrapper loanRepositoryWrapper;
    private final LoanProductReadPlatformService loanProductReadPlatformService;
    private final ClientReadPlatformService clientReadPlatformService;
    private final GroupReadPlatformService groupReadPlatformService;
    private final CalendarReadPlatformService calendarReadPlatformService;
    private final StaffReadService staffReadPlatformService;
    private final PaginationHelper paginationHelper;
    private final FloatingRatesReadService floatingRatesReadPlatformService;
    private final ConfigurationDomainService configurationDomainService;
    private final ColumnValidator columnValidator;
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final DelinquencyReadPlatformService delinquencyReadPlatformService;
    private final LoanTransactionRepository loanTransactionRepository;
    private final LoanChargePaidByReadService loanChargePaidByReadService;
    private final LoanTransactionRelationReadService loanTransactionRelationReadService;
    private final LoanTransactionMapper loanTransactionMapper;
    private final LoanCapitalizedIncomeBalanceRepository loanCapitalizedIncomeBalanceRepository;
    private final LoanRepaymentScheduleService loanRepaymentScheduleService;
    private final LoanAccountDataReadService loanAccountDataReadService;
    private final LoanTemplateReadPlatformService loanTemplateReadPlatformService;
    private final LoanIdentifierResolverService loanIdentifierResolverService;
    private final LoanDisbursementDataReadService loanDisbursementDataReadService;
    private final LoanTransactionDataReadService loanTransactionDataReadService;

    @Override
    public LoanAccountData retrieveOne(Long loanId) {
        return loanAccountDataReadService.retrieveOne(loanId);
    }

    @Override
    public Integer retriveLoanCounter(Long groupId, Integer loanType, Long productId) {
        return loanAccountDataReadService.retriveLoanCounter(groupId, loanType, productId);
    }

    @Override
    public Integer retriveLoanCounter(Long clientId, Long productId) {
        return loanAccountDataReadService.retriveLoanCounter(clientId, productId);
    }

    @Override
    public PaidInAdvanceData retrieveTotalPaidInAdvance(Long loanId) {
        return loanAccountDataReadService.retrieveTotalPaidInAdvance(loanId);
    }

    @Override
    public LoanTransactionData retrieveLoanTransactionTemplate(Long loanId) {
        return loanTemplateReadPlatformService.retrieveLoanTransactionTemplate(loanId);
    }

    @Override
    public LoanTransactionData retrieveLoanTransactionTemplate(Long loanId, LoanTransactionType transactionType, Long transactionId) {
        return loanTemplateReadPlatformService.retrieveLoanTransactionTemplate(loanId, transactionType, transactionId);
    }

    @Override
    public LoanTransactionData retrieveWaiveInterestDetails(Long loanId) {
        return loanTemplateReadPlatformService.retrieveWaiveInterestDetails(loanId);
    }

    @Override
    public LoanTransactionData retrieveNewClosureDetails() {
        return loanTemplateReadPlatformService.retrieveNewClosureDetails();
    }

    @Override
    public LoanTransactionData retrieveDisbursalTemplate(Long loanId, boolean paymentDetailsRequired) {
        return loanTemplateReadPlatformService.retrieveDisbursalTemplate(loanId, paymentDetailsRequired);
    }

    @Override
    public LoanApprovalData retrieveApprovalTemplate(Long loanId) {
        return loanTemplateReadPlatformService.retrieveApprovalTemplate(loanId);
    }

    @Override
    public LoanAccountData retrieveLoanProductDetailsTemplate(Long productId, Long clientId, Long groupId, Long officeId) {
        return loanTemplateReadPlatformService.retrieveLoanProductDetailsTemplate(productId, clientId, groupId, officeId);
    }

    @Override
    public LoanTransactionData retrieveRecoveryPaymentTemplate(Long loanId) {
        return loanTemplateReadPlatformService.retrieveRecoveryPaymentTemplate(loanId);
    }

    @Override
    public LoanTransactionData retrieveLoanWriteoffTemplate(Long loanId) {
        return loanTemplateReadPlatformService.retrieveLoanWriteoffTemplate(loanId);
    }

    @Override
    public LoanTransactionData retrieveLoanChargeOffTemplate(Long loanId) {
        return loanTemplateReadPlatformService.retrieveLoanChargeOffTemplate(loanId);
    }

    @Override
    public LoanTransactionData retrieveLoanPrePaymentTemplate(LoanTransactionType repaymentTransactionType, Long loanId, LocalDate onDate) {
        return loanTemplateReadPlatformService.retrieveLoanPrePaymentTemplate(repaymentTransactionType, loanId, onDate);
    }

    @Override
    public LoanTransactionData retrieveLoanEarlyTerminationTemplate(Long loanId, LocalDate onDate) {
        return loanTemplateReadPlatformService.retrieveLoanEarlyTerminationTemplate(loanId, onDate);
    }

    @Override
    public LoanTransactionData retrieveRefundByCashTemplate(Long loanId) {
        return loanTemplateReadPlatformService.retrieveRefundByCashTemplate(loanId);
    }

    @Override
    public LoanTransactionData retrieveCreditBalanceRefundTemplate(Long loanId) {
        return loanTemplateReadPlatformService.retrieveCreditBalanceRefundTemplate(loanId);
    }

    @Override
    public LoanTransactionData retrieveLoanForeclosureTemplate(Long loanId, LocalDate transactionDate) {
        return loanTemplateReadPlatformService.retrieveLoanForeclosureTemplate(loanId, transactionDate);
    }

    @Override
    public LoanTransactionData retrieveManualInterestRefundTemplate(Long loanId, Long targetTransactionId) {
        return loanTemplateReadPlatformService.retrieveManualInterestRefundTemplate(loanId, targetTransactionId);
    }

    @Override
    public LoanTransactionData retrieveManualFeeRefundTemplate(final Long loanId, final Long targetTransactionId) {
        return loanTemplateReadPlatformService.retrieveManualFeeRefundTemplate(loanId, targetTransactionId);
    }

    @Override
    public LoanTransactionData retrieveLoanReAgeTemplate(Long loanId) {
        return loanTemplateReadPlatformService.retrieveLoanReAgeTemplate(loanId);
    }

    @Override
    public LoanTransactionData retrieveLoanReAmortizationTemplate(Long loanId) {
        return loanTemplateReadPlatformService.retrieveLoanReAmortizationTemplate(loanId);
    }

    @Override
    public LoanAccountData retrieveLoanByLoanAccount(String loanAccountNumber) {

        // final AppUser currentUser = this.context.authenticatedUser();
        this.context.authenticatedUser();
        final LoanAccountDataMapper rm = new LoanAccountDataMapper(sqlGenerator, delinquencyReadPlatformService);

        final String sql = "select " + rm.loanSchema() + " where l.account_no=?";

        return this.jdbcTemplate.queryForObject(sql, rm, loanAccountNumber); // NOSONAR

    }

    @Override
    public List<LoanAccountData> retrieveGLIMChildLoansByGLIMParentAccount(String parentloanAccountNumber) {
        this.context.authenticatedUser();
        final LoanAccountDataMapper rm = new LoanAccountDataMapper(sqlGenerator, delinquencyReadPlatformService);

        final String sql = "select " + rm.loanSchema()
                + " left join glim_parent_child_mapping as glim on glim.glim_child_account_id=l.account_no "
                + "where glim.glim_parent_account_id=?";

        return this.jdbcTemplate.query(sql, rm, parentloanAccountNumber); // NOSONAR

    }

    @Override
    public LoanAccountData fetchRepaymentScheduleData(LoanAccountData accountData) {
        final RepaymentScheduleRelatedLoanData repaymentScheduleRelatedData = new RepaymentScheduleRelatedLoanData(
                accountData.getTimeline().getExpectedDisbursementDate(), accountData.getTimeline().getActualDisbursementDate(),
                accountData.getCurrency(), accountData.getPrincipal(), accountData.getInArrearsTolerance(),
                accountData.getFeeChargesAtDisbursementCharged(), Boolean.TRUE.equals(accountData.getAllowFullTermForTranche()));

        final Collection<DisbursementData> disbursementData = retrieveLoanDisbursementDetails(accountData.getId());
        List<LoanTransactionRepaymentPeriodData> capitalizedIncomeData = loanCapitalizedIncomeBalanceRepository
                .findRepaymentPeriodDataByLoanId(accountData.getId());
        final LoanScheduleData repaymentSchedule = retrieveRepaymentSchedule(accountData.getId(), repaymentScheduleRelatedData,
                disbursementData, capitalizedIncomeData, accountData.isInterestRecalculationEnabled(),
                LoanScheduleType.fromEnumOptionData(accountData.getLoanScheduleType()));
        accountData.setRepaymentSchedule(repaymentSchedule);
        return accountData;
    }

    @Override
    public LoanScheduleData retrieveRepaymentSchedule(final Long loanId,
            final RepaymentScheduleRelatedLoanData repaymentScheduleRelatedLoanData, Collection<DisbursementData> disbursementData,
            Collection<LoanTransactionRepaymentPeriodData> capitalizedIncomeData, boolean isInterestRecalculationEnabled,
            LoanScheduleType loanScheduleType) {
        this.context.authenticatedUser();
        return loanRepaymentScheduleService.findLoanScheduleData(loanId, repaymentScheduleRelatedLoanData, disbursementData,
                capitalizedIncomeData, isInterestRecalculationEnabled, loanScheduleType);
    }

    @Override
    public Collection<LoanTransactionData> retrieveLoanTransactions(final Long loanId) {
        return loanTransactionDataReadService.retrieveLoanTransactions(loanId);
    }

    @Override
    public Page<LoanAccountData> retrieveAll(final SearchParameters searchParameters) {

        final AppUser currentUser = this.context.authenticatedUser();
        final String hierarchy = currentUser.getOffice().getHierarchy();
        final LoanAccountDataMapper loanMapper = new LoanAccountDataMapper(sqlGenerator, delinquencyReadPlatformService, false);
        final String selectRows = "select " + loanMapper.loanSchema();

        // The page query and the count query use the same filters and the same arguments.
        final StringBuilder where = new StringBuilder(" where ");
        final List<Object> args = new ArrayList<>();
        // The count query and the query for the loan IDs join the client and the group only when a filter uses them.
        boolean filterNeedsClientAndGroup = false;
        if (Office.ROOT_HIERARCHY.equals(hierarchy)) {
            // All offices are in the hierarchy of the head office. Thus each loan of a client or a group is in the
            // scope, and the database can count the loans from an index of m_loan, without a join.
            where.append("(l.client_id is not null or l.group_id is not null)");
        } else {
            // The office of the client, the office of the group or the office that the client transfers to must be in
            // the hierarchy of the user. Each condition reads the small m_office table one time.
            final String hierarchySearchString = hierarchy + "%";
            where.append("(c.office_id in (select o.id from m_office o where o.hierarchy like ?)")
                    .append(" or g.office_id in (select o.id from m_office o where o.hierarchy like ?)")
                    .append(" or c.transfer_to_office_id in (select o.id from m_office o where o.hierarchy like ?))");
            args.add(hierarchySearchString);
            args.add(hierarchySearchString);
            args.add(hierarchySearchString);
            filterNeedsClientAndGroup = true;
        }

        final StringBuilder orderAndLimit = new StringBuilder();
        Integer offset = null;
        Integer limit = null;
        // Without an order, the database can give the rows in a different sequence for each page. Then two pages can
        // contain the same loan. Thus the default order is the loan ID, which is the primary key.
        String pageOrder = " order by l.id";
        boolean selectPageIdsFirst = true;
        if (searchParameters != null) {

            if (StringUtils.isNotBlank(searchParameters.getStatus())) {
                where.append(" and l.loan_status_id = ?");
                args.add(Integer.parseInt(searchParameters.getStatus()));
            }

            if (StringUtils.isNotBlank(searchParameters.getExternalId())) {
                where.append(" and l.external_id = ?");
                args.add(searchParameters.getExternalId());
            }

            if (searchParameters.getOfficeId() != null) {
                where.append(" and c.office_id = ?");
                args.add(searchParameters.getOfficeId());
                filterNeedsClientAndGroup = true;
            }

            if (StringUtils.isNotBlank(searchParameters.getAccountNo())) {
                where.append(" and l.account_no = ?");
                args.add(searchParameters.getAccountNo());
            }

            if (searchParameters.getClientId() != null) {
                where.append(" and l.client_id = ?");
                args.add(searchParameters.getClientId());
            }

            if (searchParameters.hasOrderBy()) {
                final String uniqueLoanOrder = uniqueLoanOrder(searchParameters.getOrderBy());
                selectPageIdsFirst = uniqueLoanOrder != null;
                pageOrder = selectPageIdsFirst ? uniqueLoanOrder : "";
                SqlIdentifierValidator.validateOrderByColumns(searchParameters.getOrderBy(), selectRows + where);
                orderAndLimit.append(" order by ").append(searchParameters.getOrderBy());
                this.columnValidator.validateSqlInjection(selectRows + where + orderAndLimit, searchParameters.getOrderBy());

                if (searchParameters.hasSortOrder()) {
                    pageOrder += " " + searchParameters.getSortOrder();
                    orderAndLimit.append(' ').append(searchParameters.getSortOrder());
                    this.columnValidator.validateSqlInjection(selectRows + where + orderAndLimit, searchParameters.getSortOrder());
                }
            } else {
                orderAndLimit.append(pageOrder);
            }

            if (searchParameters.hasLimit()) {
                limit = searchParameters.getLimit();
                offset = searchParameters.hasOffset() ? searchParameters.getOffset() : 0;
                orderAndLimit.append(' ').append(sqlGenerator.limit(limit, offset));
            }
        } else {
            orderAndLimit.append(pageOrder);
        }

        final String filterJoins = filterNeedsClientAndGroup
                ? " left join m_client c on c.id = l.client_id left join m_group g on g.id = l.group_id"
                : "";
        final String sqlFetchRows;
        if (limit != null && selectPageIdsFirst) {
            // A page far from the start must not join the details of all the loans before it. Thus the query first
            // selects the IDs of the page from m_loan with only the joins that the filters use, then it joins the
            // details of these loans only.
            // The outer query also has the limit. Without it, PostgreSQL can estimate many rows when a table has no
            // statistics, and then it starts JIT compilation, which can take some seconds.
            final String pageIds = "select l.id from m_loan l" + filterJoins + where + pageOrder + " " + sqlGenerator.limit(limit, offset);
            sqlFetchRows = "select " + loanMapper.loanSchema("(" + pageIds + ") page_ids join m_loan l on l.id = page_ids.id") + pageOrder
                    + " " + sqlGenerator.limit(limit);
        } else {
            sqlFetchRows = selectRows + where + orderAndLimit;
        }
        final String sqlCountRows = "select count(*) from m_loan l" + filterJoins + where;
        final Page<LoanAccountData> page = this.paginationHelper.fetchPage(this.jdbcTemplate, sqlFetchRows, sqlCountRows, args.toArray(),
                loanMapper, offset, limit);
        enrichCurrentDelinquencyTags(page.getPageItems());
        return page;
    }

    /**
     * Gives the order clause on a unique m_loan column for a sort value of the loan list. The query can select the IDs
     * of a page from m_loan only when the order uses such a column. Because the column is unique, two pages cannot
     * contain the same loan.
     *
     * @param orderBy
     *            the sort value of the request
     * @return the order clause, or null if the sort value is not a unique m_loan column
     */
    private static String uniqueLoanOrder(final String orderBy) {
        return switch (orderBy.trim().toLowerCase(Locale.ROOT)) {
            case "id", "l.id" -> " order by l.id";
            case "accountno", "l.account_no" -> " order by l.account_no";
            default -> null;
        };
    }

    private void enrichCurrentDelinquencyTags(final List<LoanAccountData> loans) {
        if (loans == null || loans.isEmpty()) {
            return;
        }
        final List<Long> loanIds = loans.stream().map(LoanAccountData::getId).filter(Objects::nonNull).distinct().toList();
        final Map<Long, DelinquencyRangeData> tags = this.delinquencyReadPlatformService.retrieveCurrentDelinquencyTags(loanIds);
        for (final LoanAccountData loan : loans) {
            loan.setDelinquencyRange(loan.getId() == null ? null : tags.get(loan.getId()));
        }
    }

    @Override
    public LoanAccountData retrieveTemplateWithClientAndProductDetails(final Long clientId, final Long productId) {

        this.context.authenticatedUser();

        final ClientData clientAccount = this.clientReadPlatformService.retrieveOne(clientId);
        final LocalDate expectedDisbursementDate = DateUtils.getBusinessLocalDate();
        LoanAccountData loanDetails = new LoanAccountData().withClientData(clientAccount)
                .setExpectedDisbursementDate(expectedDisbursementDate);

        if (productId != null) {
            final LoanProductData selectedProduct = this.loanProductReadPlatformService.retrieveLoanProduct(productId);
            loanDetails = loanDetails.withProductData(selectedProduct, null);
        }

        return loanDetails;
    }

    @Override
    public LoanAccountData retrieveTemplateWithGroupAndProductDetails(final Long groupId, final Long productId) {

        this.context.authenticatedUser();

        final GroupGeneralData groupAccount = this.groupReadPlatformService.retrieveOne(groupId);
        final LocalDate expectedDisbursementDate = DateUtils.getBusinessLocalDate();
        LoanAccountData loanDetails = new LoanAccountData().setGroup(groupAccount).withExpectedDisbursementDate(expectedDisbursementDate);

        if (productId != null) {
            final LoanProductData selectedProduct = this.loanProductReadPlatformService.retrieveLoanProduct(productId);
            loanDetails = loanDetails.withProductData(selectedProduct, null);
        }

        return loanDetails;
    }

    @Override
    public LoanAccountData retrieveTemplateWithCompleteGroupAndProductDetails(final Long groupId, final Long productId) {

        this.context.authenticatedUser();

        GroupGeneralData groupAccount = this.groupReadPlatformService.retrieveOne(groupId);
        // get group associations
        final Collection<ClientData> membersOfGroup = this.clientReadPlatformService.retrieveClientMembersOfGroup(groupId);
        if (!CollectionUtils.isEmpty(membersOfGroup)) {
            final Collection<ClientData> activeClientMembers = null;
            final Collection<CalendarData> calendarsData = null;
            final CalendarData collectionMeetingCalendar = null;
            final Collection<GroupRoleData> groupRoles = null;
            groupAccount = GroupGeneralData.withAssocations(groupAccount, membersOfGroup, activeClientMembers, groupRoles, calendarsData,
                    collectionMeetingCalendar);
        }

        final LocalDate expectedDisbursementDate = DateUtils.getBusinessLocalDate();
        LoanAccountData loanDetails = new LoanAccountData().setGroup(groupAccount).withExpectedDisbursementDate(expectedDisbursementDate);

        if (productId != null) {
            final LoanProductData selectedProduct = this.loanProductReadPlatformService.retrieveLoanProduct(productId);
            loanDetails = loanDetails.withProductData(selectedProduct, null);
        }

        return loanDetails;
    }

    @Override
    public Integer retrieveNumberOfRepayments(final Long loanId) {
        this.context.authenticatedUser();
        return this.loanRepositoryWrapper.getNumberOfRepayments(loanId);
    }

    @Override
    public List<LoanRepaymentScheduleInstallmentData> getRepaymentDataResponse(final Long loanId) {
        this.context.authenticatedUser();
        final List<LoanRepaymentScheduleInstallment> loanRepaymentScheduleInstallments = this.loanRepositoryWrapper
                .getLoanRepaymentScheduleInstallments(loanId);
        List<LoanRepaymentScheduleInstallmentData> loanRepaymentScheduleInstallmentData = new ArrayList<>();

        for (LoanRepaymentScheduleInstallment loanRepaymentScheduleInstallment : loanRepaymentScheduleInstallments) {
            loanRepaymentScheduleInstallmentData.add(LoanRepaymentScheduleInstallmentData.instanceOf(
                    loanRepaymentScheduleInstallment.getId(), loanRepaymentScheduleInstallment.getInstallmentNumber(),
                    loanRepaymentScheduleInstallment.getDueDate(), loanRepaymentScheduleInstallment
                            .getTotalOutstanding(loanRepaymentScheduleInstallment.getLoan().getCurrency()).getAmount()));
        }
        return loanRepaymentScheduleInstallmentData;
    }

    @Override
    public LoanTransactionData retrieveLoanTransaction(final Long loanId, final Long transactionId) {
        return loanTransactionDataReadService.retrieveLoanTransaction(loanId, transactionId);
    }

    @Override
    public org.springframework.data.domain.Page<LoanTransactionData> retrieveLoanTransactions(
            @jakarta.validation.constraints.NotNull Long loanId, Set<LoanTransactionType> excludedTransactionTypes, Pageable pageable) {
        return loanTransactionDataReadService.retrieveLoanTransactions(loanId, excludedTransactionTypes, pageable);
    }

    @Override
    public Long getLoanIdByLoanExternalId(String externalId) {
        return loanIdentifierResolverService.getLoanIdByLoanExternalId(externalId);
    }

    @Override
    public Collection<CalendarData> retrieveCalendars(final Long groupId) {
        Collection<CalendarData> calendarsData = new ArrayList<>();
        calendarsData.addAll(
                this.calendarReadPlatformService.retrieveParentCalendarsByEntity(groupId, CalendarEntityType.GROUPS.getValue(), null));
        calendarsData
                .addAll(this.calendarReadPlatformService.retrieveCalendarsByEntity(groupId, CalendarEntityType.GROUPS.getValue(), null));
        calendarsData = this.calendarReadPlatformService.updateWithRecurringDates(calendarsData);
        return calendarsData;
    }

    @Override
    public Collection<StaffData> retrieveAllowedLoanOfficers(final Long selectedOfficeId, final boolean staffInSelectedOfficeOnly) {
        if (selectedOfficeId == null) {
            return null;
        }

        Collection<StaffData> allowedLoanOfficers = null;

        if (staffInSelectedOfficeOnly) {
            // only bring back loan officers in selected branch/office
            allowedLoanOfficers = this.staffReadPlatformService.retrieveAllLoanOfficersInOfficeById(selectedOfficeId);
        } else {
            // by default bring back all loan officers in selected
            // branch/office as well as loan officers in officer above
            // this office
            final boolean restrictToLoanOfficersOnly = true;
            allowedLoanOfficers = this.staffReadPlatformService.retrieveAllStaffInOfficeAndItsParentOfficeHierarchy(selectedOfficeId,
                    restrictToLoanOfficersOnly);
        }

        return allowedLoanOfficers;
    }

    @Override
    public Collection<OverdueLoanScheduleData> retrieveAllLoansWithOverdueInstallments(final Long penaltyWaitPeriod,
            final Boolean backdatePenalties) {
        final MusoniOverdueLoanScheduleMapper rm = new MusoniOverdueLoanScheduleMapper();

        final StringBuilder sqlBuilder = new StringBuilder(400);
        sqlBuilder.append("select ").append(rm.schema())
                .append(" where " + sqlGenerator.subDate(sqlGenerator.currentBusinessDate(), "?", "day") + " > ls.duedate ")
                .append(" and ls.completed_derived <> true and mc.charge_applies_to_enum =1 ")
                .append(" and ls.recalculated_interest_component <> true ")
                .append(" and mc.charge_time_enum = 9 and ml.loan_status_id = 300 ");

        if (backdatePenalties) {
            return this.jdbcTemplate.query(sqlBuilder.toString(), rm, penaltyWaitPeriod);
        }
        // Only apply for duedate = yesterday (so that we don't apply
        // penalties on the duedate itself)
        sqlBuilder.append(" and ls.duedate >= " + sqlGenerator.subDate(sqlGenerator.currentBusinessDate(), "(? + 1)", "day"));

        return this.jdbcTemplate.query(sqlBuilder.toString(), rm, penaltyWaitPeriod, penaltyWaitPeriod);
    }

    @Override
    public Collection<OverdueLoanScheduleData> retrieveAllOverdueInstallmentsForLoan(final Loan loan) {
        Collection<OverdueLoanScheduleData> list = new ArrayList<>();

        if (!loan.isOpen()) {
            return list;
        }

        // Every overdue-installment charge of the product is applied, matching the SQL behind
        // retrieveAllLoansWithOverdueInstallments, which emits one row per (installment, overdue charge).
        final List<Charge> penaltyCharges = loan.getLoanProduct().getCharges().stream()
                .filter((e) -> ChargeTimeType.OVERDUE_INSTALLMENT.getValue().equals(e.getChargeTimeType()) && e.isLoanCharge()).toList();

        if (penaltyCharges.isEmpty()) {
            return list;
        }

        final Long penaltyWaitPeriod = configurationDomainService.retrievePenaltyWaitPeriod();
        final boolean backdatePenalties = configurationDomainService.isBackdatePenaltiesEnabled();

        for (LoanRepaymentScheduleInstallment installment : loan.getRepaymentScheduleInstallments()) {
            if (installment.isObligationsMet() || installment.isRecalculatedInterestComponent()) {
                continue;
            }

            boolean isPenaltyDue = installment.isOverdueOn(DateUtils.getBusinessLocalDate().minusDays(penaltyWaitPeriod).plusDays(1));
            boolean isDueToday = installment.getDueDate().equals(DateUtils.getBusinessLocalDate().minusDays(penaltyWaitPeriod));

            if (isPenaltyDue) {
                if (!backdatePenalties && !isDueToday) {
                    continue;
                }

                final String dueDate = DateUtils.DEFAULT_DATE_FORMATTER.format(installment.getDueDate());
                final BigDecimal principalOutstanding = installment.getPrincipalOutstanding(loan.getCurrency()).getAmount();
                final BigDecimal interestOutstanding = installment.getInterestOutstanding(loan.getCurrency()).getAmount();

                for (final Charge penaltyCharge : penaltyCharges) {
                    list.add(new OverdueLoanScheduleData(loan.getId(), penaltyCharge.getId(), dueDate, penaltyCharge.getAmount(),
                            DateUtils.DEFAULT_DATE_FORMAT, Locale.ENGLISH.toLanguageTag(), principalOutstanding, interestOutstanding,
                            installment.getInstallmentNumber()));
                }
            }
        }
        return list;
    }

    @Override
    public Collection<DisbursementData> retrieveLoanDisbursementDetails(final Long loanId) {
        return loanDisbursementDataReadService.retrieveLoanDisbursementDetails(loanId);
    }

    @Override
    public Map<Long, List<DisbursementData>> retrieveLoanDisbursementDetails(final List<Long> loanIds) {
        return loanDisbursementDataReadService.retrieveLoanDisbursementDetails(loanIds);
    }

    @Override
    public DisbursementData retrieveLoanDisbursementDetail(Long loanId, Long disbursementId) {
        return loanDisbursementDataReadService.retrieveLoanDisbursementDetail(loanId, disbursementId);
    }

    @Override
    public Integer countInstallmentsByLoanIdWhereIsAdditionalFalseAndIsDownPaymentFalse(Long loanId) {
        return loanRepaymentScheduleService.countInstallmentsByLoanIdWhereIsAdditionalFalseAndIsDownPaymentFalse(loanId);
    }

    @Override
    public Collection<Long> fetchLoansForInterestRecalculation() {
        final String sql = """
                SELECT l.id
                FROM m_loan l
                INNER JOIN m_loan_repayment_schedule mr ON mr.loan_id = l.id
                LEFT JOIN m_loan_disbursement_detail dd ON dd.loan_id=l.id AND dd.disbursedon_date IS NULL
                -- for past due interest recalculation
                LEFT JOIN m_loan_recalculation_details rcd ON rcd.loan_id = l.id
                -- For Floating rate changes
                LEFT JOIN m_product_loan_floating_rates pfr
                    ON l.product_id = pfr.loan_product_id AND l.is_floating_interest_rate = TRUE
                LEFT JOIN m_floating_rates fr ON pfr.floating_rates_id = fr.id
                LEFT JOIN m_floating_rates_periods frp ON fr.id = frp.floating_rates_id
                LEFT JOIN m_loan_reschedule_request lrr ON lrr.loan_id = l.id
                -- this is to identify the applicable rates when base rate is changed
                LEFT JOIN m_floating_rates bfr ON bfr.is_base_lending_rate = TRUE
                LEFT JOIN m_floating_rates_periods bfrp ON bfr.id = bfrp.floating_rates_id AND bfrp.created_on_utc >= ?
                WHERE l.loan_status_id = ?
                  AND l.is_npa = FALSE
                  AND l.is_charged_off = FALSE
                  AND dd.is_reversed = FALSE
                  AND (
                        (l.interest_recalculation_enabled = TRUE
                            AND (l.interest_recalcualated_on IS NULL OR l.interest_recalcualated_on <> ?)
                            AND ((mr.completed_derived IS FALSE AND mr.duedate < ?) OR dd.expected_disburse_date < ?)
                            AND rcd.disallow_interest_calc_on_past_due = FALSE)
                       OR
                        -- float rate changes
                        (fr.is_active = TRUE
                            AND frp.is_active = TRUE
                            AND (frp.created_on_utc >= ?
                                 OR (bfrp.id IS NOT NULL
                                     AND frp.is_differential_to_base_lending_rate = TRUE
                                     AND frp.from_date >= bfrp.from_date))
                            AND lrr.loan_id IS NULL)
                  )
                GROUP BY l.id
                """;
        try {
            LocalDate currentdate = DateUtils.getBusinessLocalDate();
            // will look only for yesterday modified rates; compared against created_on_utc (a UTC timestamp), so
            // bind the tenant's actual start-of-day boundary rather than a bare date, which the DB would otherwise
            // interpret in its own session time zone instead of the tenant's.
            OffsetDateTime yesterday = DateUtils.getOffsetDateTimeOfTenantFromLocalDate(DateUtils.getBusinessLocalDate().minusDays(1));
            return this.jdbcTemplate.queryForList(sql, Long.class, yesterday, LoanStatus.ACTIVE.getValue(), currentdate, currentdate,
                    currentdate, yesterday);
        } catch (final EmptyResultDataAccessException e) {
            return null;
        }
    }

    @Override
    public List<Long> fetchLoansForInterestRecalculation(Integer pageSize, Long maxLoanIdInList, String officeHierarchy) {
        LocalDate currentdate = DateUtils.getBusinessLocalDate();
        // will look only for yesterday modified rates; compared against created_on_utc (a UTC timestamp), so bind
        // the tenant's actual start-of-day boundary rather than a bare date, which the DB would otherwise interpret
        // in its own session time zone instead of the tenant's.
        OffsetDateTime yesterday = DateUtils.getOffsetDateTimeOfTenantFromLocalDate(DateUtils.getBusinessLocalDate().minusDays(1));
        final String sql = """
                SELECT l.id
                FROM m_loan l
                LEFT JOIN m_client c ON c.id = l.client_id
                LEFT JOIN m_office o ON c.office_id = o.id
                INNER JOIN m_loan_repayment_schedule rps ON rps.loan_id = l.id
                LEFT JOIN m_loan_disbursement_detail dd
                    ON dd.loan_id=l.id AND dd.disbursedon_date IS NULL AND dd.is_reversed = FALSE
                -- for past due interest recalculation
                LEFT JOIN m_loan_recalculation_details rcd ON rcd.loan_id = l.id
                -- For Floating rate changes
                LEFT JOIN m_product_loan_floating_rates pfr
                    ON l.product_id = pfr.loan_product_id AND l.is_floating_interest_rate = TRUE
                LEFT JOIN m_floating_rates fr ON pfr.floating_rates_id = fr.id
                LEFT JOIN m_floating_rates_periods frp ON fr.id = frp.floating_rates_id
                LEFT JOIN m_loan_reschedule_request lrr ON lrr.loan_id = l.id
                -- this is to identify the applicable rates when base rate is changed
                LEFT JOIN m_floating_rates bfr ON bfr.is_base_lending_rate = TRUE
                LEFT JOIN m_floating_rates_periods bfrp ON bfr.id = bfrp.floating_rates_id AND bfrp.created_on_utc >= ?
                WHERE l.loan_status_id = ?
                    AND l.is_npa = FALSE
                    AND l.is_charged_off = FALSE
                    AND (
                         (l.interest_recalculation_enabled = TRUE
                             AND (l.interest_recalcualated_on IS NULL OR l.interest_recalcualated_on <> ?)
                             AND ((rps.completed_derived IS FALSE AND rps.duedate < ?) OR dd.expected_disburse_date < ?)
                             AND rcd.disallow_interest_calc_on_past_due = FALSE)
                        OR
                         (fr.is_active = TRUE
                             AND frp.is_active = TRUE
                             AND (frp.created_on_utc >= ?
                                  OR (bfrp.id IS NOT NULL
                                      AND frp.is_differential_to_base_lending_rate = TRUE
                                      AND frp.from_date >= bfrp.from_date))
                             AND lrr.loan_id IS NULL)
                    )
                    AND l.id > ?
                    AND o.hierarchy like ?
                GROUP BY l.id
                ORDER BY l.id
                LIMIT ?
                """;
        try {
            return Collections.synchronizedList(this.jdbcTemplate.queryForList(sql, Long.class, yesterday, LoanStatus.ACTIVE.getValue(),
                    currentdate, currentdate, currentdate, yesterday, maxLoanIdInList, officeHierarchy, pageSize));
        } catch (final EmptyResultDataAccessException e) {
            return null;
        }
    }

    @Override
    public boolean isGuaranteeRequired(final Long loanId) {
        final String sql = "select pl.hold_guarantee_funds from m_loan ml inner join m_product_loan pl on pl.id = ml.product_id where ml.id=?";
        return TRUE.equals(this.jdbcTemplate.queryForObject(sql, Boolean.class, loanId));
    }

    @Override
    public LocalDate retrieveMinimumDateOfRepaymentTransaction(Long loanId) {
        return this.jdbcTemplate.queryForObject(
                "select min(transaction_date) from m_loan_transaction where loan_id=? and transaction_type_enum=2", LocalDate.class,
                loanId);
    }

    @Override
    public Collection<InterestRatePeriodData> retrieveLoanInterestRatePeriodData(LoanAccountData loanData) {
        this.context.authenticatedUser();

        if (loanData.isLoanProductLinkedToFloatingRate()) {
            final Collection<InterestRatePeriodData> intRatePeriodData = new ArrayList<>();
            final Collection<InterestRatePeriodData> intRates = this.floatingRatesReadPlatformService
                    .retrieveInterestRatePeriods(loanData.getLoanProductId());
            for (final InterestRatePeriodData rate : intRates) {
                if (loanData.getTimeline() == null) {
                    continue;
                }
                boolean isAfterDisbursement = DateUtils.isAfter(rate.getFromDate(), loanData.getTimeline().getDisbursementDate());
                if (isAfterDisbursement && loanData.isFloatingInterestRate()) {
                    updateInterestRatePeriodData(rate, loanData);
                    intRatePeriodData.add(rate);
                } else if (!isAfterDisbursement) {
                    updateInterestRatePeriodData(rate, loanData);
                    intRatePeriodData.add(rate);
                    break;
                }
            }

            return intRatePeriodData;
        }
        return null;
    }

    private void updateInterestRatePeriodData(InterestRatePeriodData rate, LoanAccountData loan) {
        LoanProductData loanProductData = loanProductReadPlatformService.retrieveLoanProductFloatingDetails(loan.getLoanProductId());
        rate.setLoanProductDifferentialInterestRate(loanProductData.getInterestRateDifferential());
        rate.setLoanDifferentialInterestRate(loan.getInterestRateDifferential());

        BigDecimal effectiveInterestRate = BigDecimal.ZERO;
        effectiveInterestRate = effectiveInterestRate.add(rate.getLoanDifferentialInterestRate());
        effectiveInterestRate = effectiveInterestRate.add(rate.getLoanProductDifferentialInterestRate());
        effectiveInterestRate = effectiveInterestRate.add(rate.getInterestRate());
        if (rate.getBlrInterestRate() != null && rate.isDifferentialToBLR()) {
            effectiveInterestRate = effectiveInterestRate.add(rate.getBlrInterestRate());
        }
        rate.setEffectiveInterestRate(effectiveInterestRate);

        if (loan.getTimeline() != null && DateUtils.isBefore(rate.getFromDate(), loan.getTimeline().getDisbursementDate())) {
            rate.setFromDate(loan.getTimeline().getDisbursementDate());
        }
    }

    @Override
    public Collection<Long> retrieveLoanIdsWithPendingIncomePostingTransactions() {
        LocalDate currentdate = DateUtils.getBusinessLocalDate();
        final String sql = """
                select distinct loan.id from m_loan as loan
                inner join m_loan_recalculation_details as recdet on (recdet.loan_id = loan.id and recdet.is_compounding_to_be_posted_as_transaction is not null and recdet.is_compounding_to_be_posted_as_transaction = true)
                inner join m_loan_repayment_schedule as repsch on repsch.loan_id = loan.id
                inner join m_loan_interest_recalculation_additional_details as adddet on adddet.loan_repayment_schedule_id = repsch.id
                left join m_loan_transaction as trans on (trans.is_reversed <> true and trans.transaction_type_enum = 19 and trans.loan_id = loan.id and trans.transaction_date = adddet.effective_date)
                where loan.loan_status_id = 300  and loan.is_npa = false and loan.is_charged_off = false
                and adddet.effective_date is not null  and trans.transaction_date is null
                and adddet.effective_date < ?\s""";
        try {
            return this.jdbcTemplate.queryForList(sql, Long.class, new Object[] { currentdate });
        } catch (final EmptyResultDataAccessException e) {
            return null;
        }
    }

    @Override
    public Long retrieveLoanIdByAccountNumber(String loanAccountNumber) {
        return loanIdentifierResolverService.retrieveLoanIdByAccountNumber(loanAccountNumber);
    }

    @Override
    public String retrieveAccountNumberByAccountId(Long accountId) {
        return loanIdentifierResolverService.retrieveAccountNumberByAccountId(accountId);
    }

    @Override
    public Integer retrieveNumberOfActiveLoans() {
        final String sql = "select count(*) from m_loan";
        return this.jdbcTemplate.queryForObject(sql, Integer.class);
    }

    @Override
    public Long retrieveLoanTransactionIdByExternalId(ExternalId externalId) {
        return loanIdentifierResolverService.retrieveLoanTransactionIdByExternalId(externalId);
    }

    @Override
    public Long retrieveLoanIdByExternalId(ExternalId externalId) {
        return loanIdentifierResolverService.retrieveLoanIdByExternalId(externalId);
    }

    @Override
    public List<Long> retrieveLoanIdsByExternalIds(List<ExternalId> externalIds) {
        return loanIdentifierResolverService.retrieveLoanIdsByExternalIds(externalIds);
    }

    @Override
    public boolean existsByLoanId(Long loanId) {
        return loanIdentifierResolverService.existsByLoanId(loanId);
    }

    @Override
    public Long getResolvedLoanId(final ExternalId loanExternalId) {
        return loanIdentifierResolverService.getResolvedLoanId(loanExternalId);
    }

    @Override
    public Long getResolvedLoanTransactionId(final Long transactionId, final ExternalId externalTransactionId) {
        return loanIdentifierResolverService.getResolvedLoanTransactionId(transactionId, externalTransactionId);
    }

}
