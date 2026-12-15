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
package org.apache.fineract.commands.service;

import com.google.common.reflect.TypeToken;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.Tuple;
import com.querydsl.core.types.Expression;
import com.querydsl.core.types.Order;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.dsl.CaseBuilder;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.StringExpression;
import com.querydsl.core.types.dsl.Wildcard;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.lang.reflect.Type;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.commands.data.AuditData;
import org.apache.fineract.commands.data.AuditSearchData;
import org.apache.fineract.commands.data.ProcessingResultLookup;
import org.apache.fineract.commands.data.request.AuditRequest;
import org.apache.fineract.commands.exception.CommandNotFoundException;
import org.apache.fineract.infrastructure.core.data.PaginationParameters;
import org.apache.fineract.infrastructure.core.data.PaginationParametersDataValidator;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.infrastructure.security.utils.SQLBuilder;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.apache.fineract.organisation.staff.data.StaffData;
import org.apache.fineract.organisation.staff.service.StaffReadService;
import org.apache.fineract.portfolio.client.data.ClientData;
import org.apache.fineract.portfolio.client.service.ClientReadPlatformService;
import org.apache.fineract.portfolio.loanproduct.data.LoanProductData;
import org.apache.fineract.portfolio.loanproduct.service.LoanEnumerations;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductReadPlatformService;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.data.DepositProductData;
import org.apache.fineract.portfolio.savings.data.SavingsProductData;
import org.apache.fineract.portfolio.savings.service.DepositProductReadPlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsEnumerations;
import org.apache.fineract.portfolio.savings.service.SavingsProductReadPlatformService;
import org.apache.fineract.query.QMAppuser;
import org.apache.fineract.query.QMAppuserRole;
import org.apache.fineract.query.QMClient;
import org.apache.fineract.query.QMGroup;
import org.apache.fineract.query.QMGroupLevel;
import org.apache.fineract.query.QMLoan;
import org.apache.fineract.query.QMOffice;
import org.apache.fineract.query.QMPermission;
import org.apache.fineract.query.QMPortfolioCommandSource;
import org.apache.fineract.query.QMRole;
import org.apache.fineract.query.QMRolePermission;
import org.apache.fineract.query.QMSavingsAccount;
import org.apache.fineract.query.QREnumValue;
import org.apache.fineract.useradministration.data.AppUserData;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.service.AppUserReadPlatformService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Slf4j
public class AuditReadPlatformServiceImpl implements AuditReadPlatformService {

    private static final Set<String> supportedOrderByValues = new HashSet<>(
            Arrays.asList("id", "actionName", "entityName", "resourceId", "subresourceId", "madeOnDate", "checkedOnDate", "officeName",
                    "groupName", "clientName", "loanAccountNo", "savingsAccountNo", "clientId", "loanId", "maker", "checker",
                    "processingResult", "officeId", "groupId", "savingsAccountId", "productId", "transactionId", "resourceExternalId",
                    "subresourceExternalId", "loanExternalId", "submittedOfficeId", "submittedGroupId", "submittedClientId",
                    "submittedLoanId", "submittedSavingsAccountId", "submittedProductId", "submittedTransactionId", "submittedResourceId",
                    "submittedResourceExternalId", "submittedSubresourceId", "submittedSubresourceExternalId", "submittedLoanExternalId"));

    private static final QMPortfolioCommandSource AUD = new QMPortfolioCommandSource("aud");
    private static final QMAppuser MAKER = new QMAppuser("mk");
    private static final QMAppuser CHECKER = new QMAppuser("ck");
    private static final QMOffice OFFICE = new QMOffice("o");
    private static final QMGroup GROUP = new QMGroup("g");
    private static final QMGroupLevel GROUP_LEVEL = new QMGroupLevel("gl");
    private static final QMClient CLIENT = new QMClient("c");
    private static final QMLoan LOAN = new QMLoan("l");
    private static final QMSavingsAccount SAVINGS_ACCOUNT = new QMSavingsAccount("s");
    private static final QREnumValue PROCESSING_RESULT = new QREnumValue("ev");
    private static final QMOffice SCOPE_OFFICE = new QMOffice("o2");

    private static final Expression<Long> RESOURCE_ID = AuditColumns.returned(AUD, AUD.resultResourceId, AUD.resourceId);
    private static final Expression<Long> SUBRESOURCE_ID = AuditColumns.returned(AUD, AUD.resultSubresourceId, AUD.subresourceId);
    private static final Expression<Long> CLIENT_ID = AuditColumns.returned(AUD, AUD.resultClientId, AUD.clientId);
    private static final Expression<Long> LOAN_ID = AuditColumns.returned(AUD, AUD.resultLoanId, AUD.loanId);
    private static final Expression<Long> OFFICE_ID = AuditColumns.returned(AUD, AUD.resultOfficeId, AUD.officeId);
    private static final Expression<Long> GROUP_ID = AuditColumns.returned(AUD, AUD.resultGroupId, AUD.groupId);
    private static final Expression<Long> SAVINGS_ACCOUNT_ID = AuditColumns.returned(AUD, AUD.resultSavingsAccountId, AUD.savingsAccountId);
    private static final Expression<Long> PRODUCT_ID = AuditColumns.returned(AUD, AUD.resultProductId, AUD.productId);
    private static final Expression<String> TRANSACTION_ID = AuditColumns.returned(AUD, AUD.resultTransactionId, AUD.transactionId);
    private static final Expression<String> RESOURCE_EXTERNAL_ID = AuditColumns.returned(AUD, AUD.resultResourceExternalId,
            AUD.resourceExternalId);
    private static final Expression<String> SUBRESOURCE_EXTERNAL_ID = AuditColumns.returned(AUD, AUD.resultSubresourceExternalId,
            AUD.subresourceExternalId);
    private static final Expression<String> LOAN_EXTERNAL_ID = AuditColumns.returned(AUD, AUD.resultLoanExternalId, AUD.loanExternalId);
    private static final Expression<Long> SUBMITTED_OFFICE_ID = AuditColumns.submitted(AUD, AUD.officeId);
    private static final Expression<Long> SUBMITTED_GROUP_ID = AuditColumns.submitted(AUD, AUD.groupId);
    private static final Expression<Long> SUBMITTED_CLIENT_ID = AuditColumns.submitted(AUD, AUD.clientId);
    private static final Expression<Long> SUBMITTED_LOAN_ID = AuditColumns.submitted(AUD, AUD.loanId);
    private static final Expression<Long> SUBMITTED_SAVINGS_ACCOUNT_ID = AuditColumns.submitted(AUD, AUD.savingsAccountId);
    private static final Expression<Long> SUBMITTED_PRODUCT_ID = AuditColumns.submitted(AUD, AUD.productId);
    private static final Expression<String> SUBMITTED_TRANSACTION_ID = AuditColumns.submitted(AUD, AUD.transactionId);
    private static final Expression<Long> SUBMITTED_RESOURCE_ID = AuditColumns.submitted(AUD, AUD.resourceId);
    private static final Expression<String> SUBMITTED_RESOURCE_EXTERNAL_ID = AuditColumns.submitted(AUD, AUD.resourceExternalId);
    private static final Expression<Long> SUBMITTED_SUBRESOURCE_ID = AuditColumns.submitted(AUD, AUD.subresourceId);
    private static final Expression<String> SUBMITTED_SUBRESOURCE_EXTERNAL_ID = AuditColumns.submitted(AUD, AUD.subresourceExternalId);
    private static final Expression<String> SUBMITTED_LOAN_EXTERNAL_ID = AuditColumns.submitted(AUD, AUD.loanExternalId);

    /**
     * What each supported {@code orderBy} value sorts on: the column or expression its field is read from (the
     * tenant-zone date columns for the two dates).
     */
    private static final Map<String, Expression<?>> ORDER_BY_COLUMNS = Map.ofEntries(Map.entry("id", AUD.id),
            Map.entry("actionName", AUD.actionName), Map.entry("entityName", AUD.entityName), Map.entry("resourceId", RESOURCE_ID),
            Map.entry("subresourceId", SUBRESOURCE_ID), Map.entry("madeOnDate", AUD.madeOnDate),
            Map.entry("checkedOnDate", AUD.checkedOnDate), Map.entry("officeName", OFFICE.name), Map.entry("groupName", GROUP.displayName),
            Map.entry("clientName", CLIENT.displayName), Map.entry("loanAccountNo", LOAN.accountNo),
            Map.entry("savingsAccountNo", SAVINGS_ACCOUNT.accountNo), Map.entry("clientId", CLIENT_ID), Map.entry("loanId", LOAN_ID),
            Map.entry("maker", MAKER.username), Map.entry("checker", CHECKER.username),
            Map.entry("processingResult", PROCESSING_RESULT.enumValue), Map.entry("officeId", OFFICE_ID), Map.entry("groupId", GROUP_ID),
            Map.entry("savingsAccountId", SAVINGS_ACCOUNT_ID), Map.entry("productId", PRODUCT_ID),
            Map.entry("transactionId", TRANSACTION_ID), Map.entry("resourceExternalId", RESOURCE_EXTERNAL_ID),
            Map.entry("subresourceExternalId", SUBRESOURCE_EXTERNAL_ID), Map.entry("loanExternalId", LOAN_EXTERNAL_ID),
            Map.entry("submittedOfficeId", SUBMITTED_OFFICE_ID), Map.entry("submittedGroupId", SUBMITTED_GROUP_ID),
            Map.entry("submittedClientId", SUBMITTED_CLIENT_ID), Map.entry("submittedLoanId", SUBMITTED_LOAN_ID),
            Map.entry("submittedSavingsAccountId", SUBMITTED_SAVINGS_ACCOUNT_ID), Map.entry("submittedProductId", SUBMITTED_PRODUCT_ID),
            Map.entry("submittedTransactionId", SUBMITTED_TRANSACTION_ID), Map.entry("submittedResourceId", SUBMITTED_RESOURCE_ID),
            Map.entry("submittedResourceExternalId", SUBMITTED_RESOURCE_EXTERNAL_ID),
            Map.entry("submittedSubresourceId", SUBMITTED_SUBRESOURCE_ID),
            Map.entry("submittedSubresourceExternalId", SUBMITTED_SUBRESOURCE_EXTERNAL_ID),
            Map.entry("submittedLoanExternalId", SUBMITTED_LOAN_EXTERNAL_ID));

    private final JdbcTemplate jdbcTemplate;
    private final PlatformSecurityContext context;
    private final FromJsonHelper fromApiJsonHelper;
    private final AppUserReadPlatformService appUserReadPlatformService;
    private final OfficeReadPlatformService officeReadPlatformService;
    private final ClientReadPlatformService clientReadPlatformService;
    private final LoanProductReadPlatformService loanProductReadPlatformService;
    private final StaffReadService staffReadPlatformService;
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final PaginationParametersDataValidator paginationParametersDataValidator;
    private final SavingsProductReadPlatformService savingsProductReadPlatformService;
    private final DepositProductReadPlatformService depositProductReadPlatformService;
    private final SqlValidator sqlValidator;
    protected final SQLQueryFactory queryFactory;

    private static final class AuditMapper implements RowMapper<AuditData> {

        private String schema(final boolean includeJson, final String hierarchy) {

            String commandAsJsonString = "";
            if (includeJson) {
                commandAsJsonString = ", aud.command_as_json as commandAsJson ";
            }

            String partSql = " aud.id as id, aud.action_name as actionName, aud.entity_name as entityName," + " "
                    + AuditColumns.returned("resource_id") + " as resourceId, " + AuditColumns.returned("subresource_id")
                    + " as subresourceId, " + AuditColumns.returned("client_id") + " as clientId, " + AuditColumns.returned("loan_id")
                    + " as loanId,"
                    + " mk.username as maker, aud.made_on_date as madeOnDate, aud.made_on_date_utc as madeOnDateUTC, aud.api_get_url as resourceGetUrl, "
                    + "ck.username as checker, aud.checked_on_date as checkedOnDate, aud.checked_on_date_utc as checkedOnDateUTC,  ev.enum_value as processingResult "
                    + commandAsJsonString + ", "
                    + " o.name as officeName, gl.level_name as groupLevelName, g.display_name as groupName, c.display_name as clientName, "
                    + " l.account_no as loanAccountNo, s.account_no as savingsAccountNo , aud.client_ip  as ip, "
                    + AuditColumns.returned("office_id") + " as officeId, " + AuditColumns.returned("group_id") + " as groupId, "
                    + AuditColumns.returned("savings_account_id") + " as savingsAccountId, " + AuditColumns.returned("product_id")
                    + " as productId, " + AuditColumns.returned("transaction_id") + " as transactionId, "
                    + AuditColumns.returned("resource_external_id") + " as resourceExternalId, "
                    + AuditColumns.returned("subresource_external_id") + " as subresourceExternalId, "
                    + AuditColumns.returned("loan_external_id") + " as loanExternalId, " + AuditColumns.submitted("office_id")
                    + " as submittedOfficeId, " + AuditColumns.submitted("group_id") + " as submittedGroupId, "
                    + AuditColumns.submitted("client_id") + " as submittedClientId, " + AuditColumns.submitted("loan_id")
                    + " as submittedLoanId, " + AuditColumns.submitted("savings_account_id") + " as submittedSavingsAccountId, "
                    + AuditColumns.submitted("product_id") + " as submittedProductId, " + AuditColumns.submitted("transaction_id")
                    + " as submittedTransactionId, " + AuditColumns.submitted("resource_id") + " as submittedResourceId, "
                    + AuditColumns.submitted("resource_external_id") + " as submittedResourceExternalId, "
                    + AuditColumns.submitted("subresource_id") + " as submittedSubresourceId, "
                    + AuditColumns.submitted("subresource_external_id") + " as submittedSubresourceExternalId, "
                    + AuditColumns.submitted("loan_external_id") + " as submittedLoanExternalId " + " from m_portfolio_command_source aud "
                    + " left join m_appuser mk on mk.id = aud.maker_id" + " left join m_appuser ck on ck.id = aud.checker_id"
                    + " left join m_office o on o.id = " + AuditColumns.returned("office_id") + " left join m_group g on g.id = "
                    + AuditColumns.returned("group_id") + " left join m_group_level gl on gl.id = g.level_id"
                    + " left join m_client c on c.id = " + AuditColumns.returned("client_id") + " left join m_loan l on l.id = "
                    + AuditColumns.returned("loan_id") + " left join m_savings_account s on s.id = "
                    + AuditColumns.returned("savings_account_id")
                    + " left join r_enum_value ev on ev.enum_name = 'processing_result_enum' and ev.enum_id = aud.status";

            // data scoping: head office (hierarchy = ".") can see all audit
            // entries
            if (!hierarchy.equals(".")) {
                partSql += " join m_office o2 on o2.id = " + AuditColumns.returned("office_id") + " and o2.hierarchy like '" + hierarchy
                        + "%' ";
            }

            return partSql;
        }

        @Override
        public AuditData mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum) throws SQLException {

            final Long id = rs.getLong("id");
            final String actionName = rs.getString("actionName");
            final String entityName = rs.getString("entityName");
            final Long resourceId = JdbcSupport.getLong(rs, "resourceId");
            final Long clientId = JdbcSupport.getLong(rs, "clientId");
            final Long loanId = JdbcSupport.getLong(rs, "loanId");
            final Long subresourceId = JdbcSupport.getLong(rs, "subresourceId");
            final String maker = rs.getString("maker");
            final ZonedDateTime madeOnDateTenant = JdbcSupport.getDateTime(rs, "madeOnDate");
            final OffsetDateTime madeOnDateUTC = JdbcSupport.getOffsetDateTime(rs, "madeOnDateUTC");
            final String checker = rs.getString("checker");
            final ZonedDateTime checkedOnDateTenant = JdbcSupport.getDateTime(rs, "checkedOnDate");
            final OffsetDateTime checkedOnDateUTC = JdbcSupport.getOffsetDateTime(rs, "checkedOnDateUTC");
            final String processingResult = rs.getString("processingResult");
            final String resourceGetUrl = rs.getString("resourceGetUrl");
            String commandAsJson;
            // commandAsJson might not be on the select list of columns
            try {
                commandAsJson = rs.getString("commandAsJson");
            } catch (final SQLException e) {
                commandAsJson = null;
            }

            final String officeName = rs.getString("officeName");
            final String groupLevelName = rs.getString("groupLevelName");
            final String groupName = rs.getString("groupName");
            final String clientName = rs.getString("clientName");
            final String loanAccountNo = rs.getString("loanAccountNo");
            final String savingsAccountNo = rs.getString("savingsAccountNo");
            final String ip = rs.getString("ip");

            ZonedDateTime madeOnDate = madeOnDateUTC != null ? madeOnDateUTC.toZonedDateTime() : madeOnDateTenant;
            ZonedDateTime checkedOnDate = checkedOnDateUTC != null ? checkedOnDateUTC.toZonedDateTime() : checkedOnDateTenant;

            return AuditData.builder().id(id).actionName(actionName).entityName(entityName).resourceId(resourceId)
                    .subresourceId(subresourceId).maker(maker).madeOnDate(madeOnDate).checker(checker).checkedOnDate(checkedOnDate)
                    .processingResult(processingResult).commandAsJson(commandAsJson).officeName(officeName).groupLevelName(groupLevelName)
                    .groupName(groupName).clientName(clientName).loanAccountNo(loanAccountNo).savingsAccountNo(savingsAccountNo)
                    .clientId(clientId).loanId(loanId).url(resourceGetUrl).ip(ip) //
                    .officeId(JdbcSupport.getLong(rs, "officeId")) //
                    .groupId(JdbcSupport.getLong(rs, "groupId")) //
                    .savingsAccountId(JdbcSupport.getLong(rs, "savingsAccountId")) //
                    .productId(JdbcSupport.getLong(rs, "productId")) //
                    .transactionId(rs.getString("transactionId")) //
                    .resourceExternalId(rs.getString("resourceExternalId")) //
                    .subresourceExternalId(rs.getString("subresourceExternalId")) //
                    .loanExternalId(rs.getString("loanExternalId")) //
                    .submittedOfficeId(JdbcSupport.getLong(rs, "submittedOfficeId")) //
                    .submittedGroupId(JdbcSupport.getLong(rs, "submittedGroupId")) //
                    .submittedClientId(JdbcSupport.getLong(rs, "submittedClientId")) //
                    .submittedLoanId(JdbcSupport.getLong(rs, "submittedLoanId")) //
                    .submittedSavingsAccountId(JdbcSupport.getLong(rs, "submittedSavingsAccountId")) //
                    .submittedProductId(JdbcSupport.getLong(rs, "submittedProductId")) //
                    .submittedTransactionId(rs.getString("submittedTransactionId")) //
                    .submittedResourceId(JdbcSupport.getLong(rs, "submittedResourceId")) //
                    .submittedResourceExternalId(rs.getString("submittedResourceExternalId")) //
                    .submittedSubresourceId(JdbcSupport.getLong(rs, "submittedSubresourceId")) //
                    .submittedSubresourceExternalId(rs.getString("submittedSubresourceExternalId")) //
                    .submittedLoanExternalId(rs.getString("submittedLoanExternalId")) //
                    .build();
        }
    }

    @Override
    public List<AuditData> retrieveAuditEntries(final SQLBuilder extraCriteria, final boolean includeJson) {
        return retrieveEntries("audit", extraCriteria, " order by aud.id DESC limit " + SearchParameters.MAX_PAGE_LIMIT, includeJson);
    }

    @Override
    @Transactional(transactionManager = "jdbcTransactionManager", readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page<AuditData> retrievePaginatedAuditEntries(final AuditRequest auditRequest, final boolean includeJson,
            final PaginationParameters parameters) {

        sqlValidator.validate(parameters.getOrderBy());
        sqlValidator.validate(parameters.getSortOrder());
        this.paginationParametersDataValidator.validateParameterValues(parameters, supportedOrderByValues, "audits");
        final AppUser currentUser = this.context.authenticatedUser();
        final String hierarchy = currentUser.getOffice().getHierarchy();
        final Predicate filters = auditFilters(auditRequest);

        final SQLQuery<Tuple> query = scopeToOffice(selectAudits(includeJson), hierarchy).where(filters);
        if (parameters.hasOrderBy()) {
            final Order order = "DESC".equalsIgnoreCase(parameters.getSortOrder()) ? Order.DESC : Order.ASC;
            query.orderBy(orderSpecifier(order, ORDER_BY_COLUMNS.get(parameters.getOrderBy())));
        } else {
            query.orderBy(AUD.id.desc());
        }
        // as before, an offset is only applied together with a limit
        if (parameters.hasLimit()) {
            query.limit(parameters.getLimit());
            if (parameters.hasOffset()) {
                query.offset(parameters.getOffset());
            }
        }
        final List<AuditData> entries = query.fetch().stream().map(AuditReadPlatformServiceImpl::toAuditData).toList();

        // The projection joins match at most one row. Only the office join restricts the count.
        final Long total = scopeToOffice(this.queryFactory.select(Wildcard.count).from(AUD), hierarchy).where(filters).fetchOne();
        return new Page<>(entries, total == null ? 0 : Math.toIntExact(total));
    }

    /**
     * The audit columns and their left joins, without data scoping or filters.
     */
    private SQLQuery<Tuple> selectAudits(final boolean includeJson) {
        final List<Expression<?>> columns = new ArrayList<>(List.of(AUD.id, AUD.actionName, AUD.entityName, RESOURCE_ID, SUBRESOURCE_ID,
                CLIENT_ID, LOAN_ID, MAKER.username, AUD.madeOnDate, AUD.madeOnDateUtc, AUD.apiGetUrl, CHECKER.username, AUD.checkedOnDate,
                AUD.checkedOnDateUtc, PROCESSING_RESULT.enumValue));
        if (includeJson) {
            columns.add(AUD.commandAsJson);
        }
        columns.addAll(List.of(OFFICE.name, GROUP_LEVEL.levelName, GROUP.displayName, CLIENT.displayName, LOAN.accountNo,
                SAVINGS_ACCOUNT.accountNo, AUD.clientIp, OFFICE_ID, GROUP_ID, SAVINGS_ACCOUNT_ID, PRODUCT_ID, TRANSACTION_ID,
                RESOURCE_EXTERNAL_ID, SUBRESOURCE_EXTERNAL_ID, LOAN_EXTERNAL_ID, SUBMITTED_OFFICE_ID, SUBMITTED_GROUP_ID,
                SUBMITTED_CLIENT_ID, SUBMITTED_LOAN_ID, SUBMITTED_SAVINGS_ACCOUNT_ID, SUBMITTED_PRODUCT_ID, SUBMITTED_TRANSACTION_ID,
                SUBMITTED_RESOURCE_ID, SUBMITTED_RESOURCE_EXTERNAL_ID, SUBMITTED_SUBRESOURCE_ID, SUBMITTED_SUBRESOURCE_EXTERNAL_ID,
                SUBMITTED_LOAN_EXTERNAL_ID));

        return this.queryFactory.select(columns.toArray(new Expression<?>[0])).from(AUD).leftJoin(MAKER).on(MAKER.id.eq(AUD.makerId))
                .leftJoin(CHECKER).on(CHECKER.id.eq(AUD.checkerId)).leftJoin(OFFICE).on(OFFICE.id.eq(OFFICE_ID)).leftJoin(GROUP)
                .on(GROUP.id.eq(GROUP_ID)).leftJoin(GROUP_LEVEL).on(GROUP_LEVEL.id.eq(GROUP.levelId)).leftJoin(CLIENT)
                .on(CLIENT.id.eq(CLIENT_ID)).leftJoin(LOAN).on(LOAN.id.eq(LOAN_ID)).leftJoin(SAVINGS_ACCOUNT)
                .on(SAVINGS_ACCOUNT.id.eq(SAVINGS_ACCOUNT_ID)).leftJoin(PROCESSING_RESULT)
                .on(PROCESSING_RESULT.enumName.eq("processing_result_enum").and(PROCESSING_RESULT.enumId.eq(AUD.status)));
    }

    /**
     * Data scoping: head office (hierarchy = ".") can see all audit entries, other users only those of their office and
     * its children.
     */
    private static <T> SQLQuery<T> scopeToOffice(final SQLQuery<T> query, final String hierarchy) {
        if (!hierarchy.equals(".")) {
            query.join(SCOPE_OFFICE).on(SCOPE_OFFICE.id.eq(OFFICE_ID).and(SCOPE_OFFICE.hierarchy.like(hierarchy + "%")));
        }
        return query;
    }

    /**
     * QueryDSL form of {@link #getExtraCriteria(AuditRequest)}.
     */
    private static Predicate auditFilters(final AuditRequest auditRequest) {
        final BooleanBuilder filters = new BooleanBuilder();
        if (auditRequest.getActionName() != null) {
            filters.and(AUD.actionName.eq(auditRequest.getActionName()));
        }
        if (auditRequest.getEntityName() != null) {
            filters.and(Expressions.booleanTemplate("{0} like {1}", AUD.entityName, auditRequest.getEntityName() + "%"));
        }
        filters.and(AuditColumns.returnedEquals(AUD, AUD.resultResourceId, AUD.resourceId, auditRequest.getResourceId()));
        if (auditRequest.getMakerId() != null) {
            filters.and(AUD.makerId.eq(auditRequest.getMakerId()));
        }
        if (auditRequest.getCheckerId() != null) {
            filters.and(AUD.checkerId.eq(auditRequest.getCheckerId()));
        }
        final LocalDateTime makerFrom = auditRequest.getMakerDateTimeFrom();
        if (makerFrom != null) {
            filters.and(AUD.madeOnDate.goe(Timestamp.valueOf(makerFrom)).or(AUD.madeOnDateUtc.goe(Timestamp.valueOf(makerFrom))));
        }
        final LocalDateTime makerTo = auditRequest.getMakerDateTimeTo();
        if (makerTo != null) {
            filters.and(AUD.madeOnDate.loe(Timestamp.valueOf(makerTo)).or(AUD.madeOnDateUtc.loe(Timestamp.valueOf(makerTo))));
        }
        final LocalDateTime checkerFrom = auditRequest.getCheckerDateTimeFrom();
        if (checkerFrom != null) {
            filters.and(AUD.checkedOnDate.goe(Timestamp.valueOf(checkerFrom)).or(AUD.checkedOnDateUtc.goe(Timestamp.valueOf(checkerFrom))));
        }
        final LocalDateTime checkerTo = auditRequest.getCheckerDateTimeTo();
        if (checkerTo != null) {
            filters.and(AUD.checkedOnDate.loe(Timestamp.valueOf(checkerTo)).or(AUD.checkedOnDateUtc.loe(Timestamp.valueOf(checkerTo))));
        }
        final Integer status = parseStatus(auditRequest.getStatus());
        if (status != null) {
            filters.and(AUD.status.eq(status));
        }
        filters.and(AuditColumns.returnedEquals(AUD, AUD.resultOfficeId, AUD.officeId, auditRequest.getOfficeId()));
        filters.and(AuditColumns.returnedEquals(AUD, AUD.resultGroupId, AUD.groupId, auditRequest.getGroupId()));
        filters.and(AuditColumns.returnedEquals(AUD, AUD.resultClientId, AUD.clientId, auditRequest.getClientId()));
        filters.and(AuditColumns.returnedEquals(AUD, AUD.resultLoanId, AUD.loanId, auditRequest.getLoanId()));
        filters.and(AuditColumns.returnedEquals(AUD, AUD.resultSavingsAccountId, AUD.savingsAccountId, auditRequest.getSavingsAccountId()));
        filters.and(AuditColumns.returnedEquals(AUD, AUD.resultProductId, AUD.productId, auditRequest.getProductId()));
        filters.and(AuditColumns.returnedEquals(AUD, AUD.resultTransactionId, AUD.transactionId, auditRequest.getTransactionId()));
        filters.and(AuditColumns.returnedEquals(AUD, AUD.resultSubresourceId, AUD.subresourceId, auditRequest.getSubresourceId()));
        filters.and(AuditColumns.returnedEquals(AUD, AUD.resultResourceExternalId, AUD.resourceExternalId,
                auditRequest.getResourceExternalId()));
        filters.and(AuditColumns.returnedEquals(AUD, AUD.resultSubresourceExternalId, AUD.subresourceExternalId,
                auditRequest.getSubresourceExternalId()));
        filters.and(AuditColumns.returnedEquals(AUD, AUD.resultLoanExternalId, AUD.loanExternalId, auditRequest.getLoanExternalId()));
        filters.and(AuditColumns.submittedEquals(AUD, AUD.officeId, auditRequest.getSubmittedOfficeId()));
        filters.and(AuditColumns.submittedEquals(AUD, AUD.groupId, auditRequest.getSubmittedGroupId()));
        filters.and(AuditColumns.submittedEquals(AUD, AUD.clientId, auditRequest.getSubmittedClientId()));
        filters.and(AuditColumns.submittedEquals(AUD, AUD.loanId, auditRequest.getSubmittedLoanId()));
        filters.and(AuditColumns.submittedEquals(AUD, AUD.savingsAccountId, auditRequest.getSubmittedSavingsAccountId()));
        filters.and(AuditColumns.submittedEquals(AUD, AUD.productId, auditRequest.getSubmittedProductId()));
        filters.and(AuditColumns.submittedEquals(AUD, AUD.transactionId, auditRequest.getSubmittedTransactionId()));
        filters.and(AuditColumns.submittedEquals(AUD, AUD.resourceId, auditRequest.getSubmittedResourceId()));
        filters.and(AuditColumns.submittedEquals(AUD, AUD.resourceExternalId, auditRequest.getSubmittedResourceExternalId()));
        filters.and(AuditColumns.submittedEquals(AUD, AUD.subresourceId, auditRequest.getSubmittedSubresourceId()));
        filters.and(AuditColumns.submittedEquals(AUD, AUD.subresourceExternalId, auditRequest.getSubmittedSubresourceExternalId()));
        filters.and(AuditColumns.submittedEquals(AUD, AUD.loanExternalId, auditRequest.getSubmittedLoanExternalId()));
        return filters;
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static OrderSpecifier<?> orderSpecifier(final Order order, final Expression<?> column) {
        return new OrderSpecifier(order, column);
    }

    @Override
    public List<AuditData> retrieveAllEntriesToBeChecked(final SQLBuilder extraCriteria, final boolean includeJson) {
        extraCriteria.addCriteria("aud.status = ", 2);
        return retrieveEntries("makerchecker", extraCriteria, " order by aud.id, mk.username", includeJson);
    }

    private List<AuditData> retrieveEntries(final String useType, final SQLBuilder extraCriteria, final String groupAndOrderBySQL,
            final boolean includeJson) {

        if ((!useType.equals("audit") && !useType.equals("makerchecker"))) {
            throw new PlatformDataIntegrityException("error.msg.invalid.auditSearchTemplate.useType",
                    "Invalid Audit Search Template UseType: " + useType);
        }

        final AppUser currentUser = this.context.authenticatedUser();
        final String hierarchy = currentUser.getOffice().getHierarchy();

        final AuditMapper rm = new AuditMapper();
        String sql = "select " + rm.schema(includeJson, hierarchy);

        Boolean isLimitedChecker = false;
        if (useType.equals("makerchecker")) {
            if (currentUser.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "CHECKER_SUPER_USER")) {
                isLimitedChecker = true;
            }
        }

        if (isLimitedChecker) {
            sql += " join m_permission p on REPLACE(p.action_name, '_CHECKER', '')  = aud.action_name and p.entity_name = aud.entity_name and p.code like '%\\_CHECKER'"
                    + " join m_role_permission rp on rp.permission_id = p.id" + " join m_role r on r.id = rp.role_id "
                    + " join m_appuser_role ur on ur.role_id = r.id and ur.appuser_id = " + currentUser.getId();
        }
        sql += extraCriteria.getSQLTemplate();
        sql += groupAndOrderBySQL;
        log.debug("sql: {}", sql);

        return this.jdbcTemplate.query(sql, rm, extraCriteria.getArguments()); // NOSONAR
    }

    @Override
    @Transactional(readOnly = true)
    public AuditData retrieveAuditEntry(final Long auditId) {

        final AppUser currentUser = this.context.authenticatedUser();
        final String hierarchy = currentUser.getOffice().getHierarchy();

        final Tuple row = scopeToOffice(selectAudits(true), hierarchy).where(AUD.id.eq(auditId)).fetchOne();
        if (row == null) {
            throw new CommandNotFoundException(auditId);
        }
        return replaceIdsOnAuditData(toAuditData(row));
    }

    private static AuditData toAuditData(final Tuple row) {
        final OffsetDateTime madeOnDateUtc = toOffsetDateTime(row.get(AUD.madeOnDateUtc));
        final OffsetDateTime checkedOnDateUtc = toOffsetDateTime(row.get(AUD.checkedOnDateUtc));
        final ZonedDateTime madeOnDate = madeOnDateUtc != null ? madeOnDateUtc.toZonedDateTime()
                : toTenantDateTime(row.get(AUD.madeOnDate));
        final ZonedDateTime checkedOnDate = checkedOnDateUtc != null ? checkedOnDateUtc.toZonedDateTime()
                : toTenantDateTime(row.get(AUD.checkedOnDate));

        return AuditData.builder().id(row.get(AUD.id)).actionName(row.get(AUD.actionName)).entityName(row.get(AUD.entityName))
                .resourceId(row.get(RESOURCE_ID)).subresourceId(row.get(SUBRESOURCE_ID)).maker(row.get(MAKER.username))
                .madeOnDate(madeOnDate).checker(row.get(CHECKER.username)).checkedOnDate(checkedOnDate)
                .processingResult(row.get(PROCESSING_RESULT.enumValue)).commandAsJson(row.get(AUD.commandAsJson))
                .officeName(row.get(OFFICE.name)).groupLevelName(row.get(GROUP_LEVEL.levelName)).groupName(row.get(GROUP.displayName))
                .clientName(row.get(CLIENT.displayName)).loanAccountNo(row.get(LOAN.accountNo))
                .savingsAccountNo(row.get(SAVINGS_ACCOUNT.accountNo)).clientId(row.get(CLIENT_ID)).loanId(row.get(LOAN_ID))
                .url(row.get(AUD.apiGetUrl)).ip(row.get(AUD.clientIp)) //
                .officeId(row.get(OFFICE_ID)) //
                .groupId(row.get(GROUP_ID)) //
                .savingsAccountId(row.get(SAVINGS_ACCOUNT_ID)) //
                .productId(row.get(PRODUCT_ID)) //
                .transactionId(row.get(TRANSACTION_ID)) //
                .resourceExternalId(row.get(RESOURCE_EXTERNAL_ID)) //
                .subresourceExternalId(row.get(SUBRESOURCE_EXTERNAL_ID)) //
                .loanExternalId(row.get(LOAN_EXTERNAL_ID)) //
                .submittedOfficeId(row.get(SUBMITTED_OFFICE_ID)) //
                .submittedGroupId(row.get(SUBMITTED_GROUP_ID)) //
                .submittedClientId(row.get(SUBMITTED_CLIENT_ID)) //
                .submittedLoanId(row.get(SUBMITTED_LOAN_ID)) //
                .submittedSavingsAccountId(row.get(SUBMITTED_SAVINGS_ACCOUNT_ID)) //
                .submittedProductId(row.get(SUBMITTED_PRODUCT_ID)) //
                .submittedTransactionId(row.get(SUBMITTED_TRANSACTION_ID)) //
                .submittedResourceId(row.get(SUBMITTED_RESOURCE_ID)) //
                .submittedResourceExternalId(row.get(SUBMITTED_RESOURCE_EXTERNAL_ID)) //
                .submittedSubresourceId(row.get(SUBMITTED_SUBRESOURCE_ID)) //
                .submittedSubresourceExternalId(row.get(SUBMITTED_SUBRESOURCE_EXTERNAL_ID)) //
                .submittedLoanExternalId(row.get(SUBMITTED_LOAN_EXTERNAL_ID)) //
                .build();
    }

    /**
     * Same conversion as {@link JdbcSupport#getDateTime}: a timestamp stored in the tenant's time zone.
     */
    private static ZonedDateTime toTenantDateTime(final Timestamp timestamp) {
        return timestamp != null ? ZonedDateTime.of(timestamp.toLocalDateTime(), DateUtils.getDateTimeZoneOfTenant()) : null;
    }

    /**
     * Same conversion as {@link JdbcSupport#getOffsetDateTime}: a UTC timestamp shown at the tenant's offset.
     */
    private static OffsetDateTime toOffsetDateTime(final Timestamp timestamp) {
        if (timestamp == null) {
            return null;
        }
        final OffsetDateTime atUtc = OffsetDateTime.of(timestamp.toLocalDateTime(),
                DateUtils.getSystemZoneId().getRules().getOffset(timestamp.toLocalDateTime()));
        return atUtc.withOffsetSameInstant(DateUtils.getDateTimeZoneOfTenant().getRules().getOffset(atUtc.toInstant()));
    }

    private AuditData replaceIdsOnAuditData(final AuditData auditResult) {

        final String auditAsJson = auditResult.getCommandAsJson();

        final Type typeOfMap = new TypeToken<Map<String, Object>>() {}.getType();

        final Map<String, Object> commandAsJsonMap = this.fromApiJsonHelper.extractObjectMap(typeOfMap, auditAsJson);
        final JsonElement auditJsonFragment = this.fromApiJsonHelper.parse(auditAsJson);
        final JsonObject auditObject = auditJsonFragment.getAsJsonObject();

        if (commandAsJsonMap.containsKey("officeId")) {
            commandAsJsonMap.remove("officeId");

            Long officeId = null;
            final String officeIdStr = auditObject.get("officeId").getAsString();
            if (StringUtils.isNotBlank(officeIdStr)) {
                officeId = Long.valueOf(officeIdStr);
                final OfficeData office = this.officeReadPlatformService.retrieveOffice(officeId);
                commandAsJsonMap.put("officeName", office.getName());
            } else {
                commandAsJsonMap.put("officeName", "");
            }
        }

        if (commandAsJsonMap.containsKey("clientId")) {
            commandAsJsonMap.remove("clientId");

            Long clientId = null;
            final String clientIdStr = auditObject.get("clientId").getAsString();
            if (StringUtils.isNotBlank(clientIdStr)) {
                clientId = Long.valueOf(clientIdStr);
                final ClientData client = this.clientReadPlatformService.retrieveOne(clientId);
                commandAsJsonMap.put("clientName", client.getDisplayName());
            } else {
                commandAsJsonMap.put("clientName", "");
            }
        }

        if (commandAsJsonMap.containsKey("productId")) {
            commandAsJsonMap.remove("productId");

            Long productId = null;
            final String productIdStr = auditObject.get("productId").getAsString();
            if (StringUtils.isNotBlank(productIdStr)) {
                productId = Long.valueOf(productIdStr);
                if (auditResult.getEntityName().equalsIgnoreCase("LOAN")) {
                    final LoanProductData loanProduct = this.loanProductReadPlatformService.retrieveLoanProduct(productId);
                    commandAsJsonMap.put("productName", loanProduct.getName());
                } else if (auditResult.getEntityName().equalsIgnoreCase("SAVINGSACCOUNT")) {
                    final SavingsProductData savingProduct = this.savingsProductReadPlatformService.retrieveOne(productId);
                    commandAsJsonMap.put("productName", savingProduct.getName());
                } else if (auditResult.getEntityName().equalsIgnoreCase("RECURRINGDEPOSITACCOUNT")) {
                    final DepositProductData depositProduct = this.depositProductReadPlatformService
                            .retrieveOne(DepositAccountType.RECURRING_DEPOSIT, productId);
                    commandAsJsonMap.put("productName", depositProduct.getName());
                } else if (auditResult.getEntityName().equalsIgnoreCase("FIXEDDEPOSITACCOUNT")) {
                    final DepositProductData depositProduct = this.depositProductReadPlatformService
                            .retrieveOne(DepositAccountType.FIXED_DEPOSIT, productId);
                    commandAsJsonMap.put("productName", depositProduct.getName());
                } else {
                    commandAsJsonMap.put("productName", "");
                }
            } else {
                commandAsJsonMap.put("productName", "");
            }
        }

        if (commandAsJsonMap.containsKey("loanOfficerId") || commandAsJsonMap.containsKey("fieldOfficerId")
                || commandAsJsonMap.containsKey("staffId")) {
            String staffIdStr = "";
            String staffNameParamName = "";

            if (commandAsJsonMap.containsKey("loanOfficerId")) {
                commandAsJsonMap.remove("loanOfficerId");
                staffIdStr = auditObject.get("loanOfficerId").getAsString();
                staffNameParamName = "loanOfficerName";
            } else if (commandAsJsonMap.containsKey("fieldOfficerId")) {
                commandAsJsonMap.remove("fieldOfficerId");
                staffIdStr = auditObject.get("fieldOfficerId").getAsString();
                staffNameParamName = "fieldOfficerName";
            } else if (commandAsJsonMap.containsKey("staffId")) {
                commandAsJsonMap.remove("staffId");
                staffIdStr = auditObject.get("staffId").getAsString();
                staffNameParamName = "staffName";
            }

            replaceStaffIdWithStaffName(staffIdStr, staffNameParamName, commandAsJsonMap);

        }

        updateEnumerations(commandAsJsonMap, auditObject, auditResult.getEntityName());

        final String newAuditAsJson = this.fromApiJsonHelper.toJson(commandAsJsonMap);
        auditResult.setCommandAsJson(newAuditAsJson);

        return auditResult;
    }

    private void updateEnumerations(Map<String, Object> commandAsJsonMap, JsonObject auditObject, String entityName) {

        if (entityName.equalsIgnoreCase("LOAN") || entityName.equalsIgnoreCase("LOANPRODUCT")) {

            final String[] enumTypes = { "loanTermFrequencyType", "termFrequencyType", "repaymentFrequencyType", "amortizationType",
                    "interestType", "interestCalculationPeriodType", "interestRateFrequencyType", "accountingRule" };

            for (final String typeName : enumTypes) {
                if (commandAsJsonMap.containsKey(typeName)) {
                    commandAsJsonMap.remove(typeName);

                    final Integer enumTypeId = auditObject.get(typeName).getAsInt();
                    final String code = LoanEnumerations.loanEnumeration(typeName, enumTypeId).getValue();
                    if (code != null) {
                        commandAsJsonMap.put(typeName, code);
                    }
                }
            }

        } else if (entityName.equalsIgnoreCase("SAVINGSPRODUCT") || entityName.equalsIgnoreCase("SAVINGSACCOUNT")
                || entityName.equalsIgnoreCase("RECURRINGDEPOSITPRODUCT") || entityName.equalsIgnoreCase("RECURRINGDEPOSITACCOUNT")
                || entityName.equalsIgnoreCase("FIXEDDEPOSITPRODUCT") || entityName.equalsIgnoreCase("FIXEDDEPOSITACCOUNT")) {

            final String[] enumTypes = { "interestCompoundingPeriodType", "interestPostingPeriodType", "interestCalculationType",
                    "lockinPeriodFrequencyType", "minDepositTermTypeId", "maxDepositTermTypeId", "inMultiplesOfDepositTermTypeId",
                    "depositPeriodFrequencyId", "accountingRule", "interestCalculationDaysInYearType", "preClosurePenalInterestOnTypeId",
                    "recurringFrequencyType" };

            for (final String typeName : enumTypes) {
                if (commandAsJsonMap.containsKey(typeName)) {
                    commandAsJsonMap.remove(typeName);

                    final Integer enumTypeId = auditObject.get(typeName).getAsInt();
                    final String code = SavingsEnumerations.savingEnumeration(typeName, enumTypeId).getValue();
                    if (code != null) {
                        commandAsJsonMap.put(typeName, code);
                    }
                }
            }
        }
    }

    private void replaceStaffIdWithStaffName(final String staffIdStr, final String staffNameParamName,
            Map<String, Object> commandAsJsonMap) {

        Long staffId = null;
        if (StringUtils.isNotBlank(staffIdStr)) {
            staffId = Long.valueOf(staffIdStr);
            final StaffData officer = this.staffReadPlatformService.retrieveStaff(staffId);
            commandAsJsonMap.put(staffNameParamName, officer.getDisplayName());
        } else {
            commandAsJsonMap.put(staffNameParamName, "");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public AuditSearchData retrieveSearchTemplate(final String useType) {

        if (!(useType.equals("audit") || useType.equals("makerchecker"))) {
            throw new PlatformDataIntegrityException("error.msg.invalid.auditSearchTemplate.useType",
                    "Invalid Audit Search Template UseType: " + useType);
        }

        final AppUser currentUser = this.context.authenticatedUser();

        final Collection<AppUserData> appUsers = this.appUserReadPlatformService.retrieveSearchTemplate();

        final List<String> actionNames = retrieveActionNames(useType, currentUser);

        String sql = " select distinct(entity_name) as entityName, CASE WHEN " + sqlGenerator.escape("grouping")
                + " = 'datatable' THEN 'ZZZ' ELSE entity_name END as classifier " + " from m_permission p ";
        sql += makercheckerCapabilityOnly(useType, currentUser);
        sql += " order by classifier, entity_name";
        final EntityNamesMapper mapper2 = new EntityNamesMapper();
        final List<String> entityNames = this.jdbcTemplate.query(sql, mapper2); // NOSONAR

        Collection<ProcessingResultLookup> processingResults = null;
        if (useType.equals("audit")) {
            final ProcessingResultsMapper mapper3 = new ProcessingResultsMapper();
            processingResults = this.jdbcTemplate.query(mapper3.schema(), mapper3);
        }

        return new AuditSearchData(appUsers, actionNames, entityNames, processingResults);
    }

    @Override
    public SQLBuilder getExtraCriteria(final AuditRequest auditRequest) {
        final SQLBuilder extraCriteria = new SQLBuilder();
        extraCriteria.addNonNullCriteria("aud.action_name = ", auditRequest.getActionName());
        if (auditRequest.getEntityName() != null) {
            extraCriteria.addCriteria("aud.entity_name like", auditRequest.getEntityName() + "%");
        }
        AuditColumns.addReturnedCriteria(extraCriteria, "resource_id", auditRequest.getResourceId());
        extraCriteria.addNonNullCriteria("aud.maker_id = ", auditRequest.getMakerId());
        extraCriteria.addNonNullCriteria("aud.checker_id = ", auditRequest.getCheckerId());
        if (auditRequest.getMakerDateTimeFrom() != null) {
            extraCriteria.addSubOperation((SQLBuilder criteria) -> {
                criteria.addNonNullCriteria("aud.made_on_date >= ", auditRequest.getMakerDateTimeFrom(),
                        SQLBuilder.WhereLogicalOperator.NONE);
                criteria.addNonNullCriteria("aud.made_on_date_utc >= ", auditRequest.getMakerDateTimeFrom(),
                        SQLBuilder.WhereLogicalOperator.OR);
            });
        }
        if (auditRequest.getMakerDateTimeTo() != null) {
            extraCriteria.addSubOperation((SQLBuilder criteria) -> {
                criteria.addNonNullCriteria("aud.made_on_date <= ", auditRequest.getMakerDateTimeTo(),
                        SQLBuilder.WhereLogicalOperator.NONE);
                criteria.addNonNullCriteria("aud.made_on_date_utc <= ", auditRequest.getMakerDateTimeTo(),
                        SQLBuilder.WhereLogicalOperator.OR);
            });
        }
        if (auditRequest.getCheckerDateTimeFrom() != null) {
            extraCriteria.addSubOperation((SQLBuilder criteria) -> {
                criteria.addNonNullCriteria("aud.checked_on_date >= ", auditRequest.getCheckerDateTimeFrom(),
                        SQLBuilder.WhereLogicalOperator.NONE);
                criteria.addNonNullCriteria("aud.checked_on_date_utc >= ", auditRequest.getCheckerDateTimeFrom(),
                        SQLBuilder.WhereLogicalOperator.OR);
            });
        }
        if (auditRequest.getCheckerDateTimeTo() != null) {
            extraCriteria.addSubOperation((SQLBuilder criteria) -> {
                criteria.addNonNullCriteria("aud.checked_on_date <= ", auditRequest.getCheckerDateTimeTo(),
                        SQLBuilder.WhereLogicalOperator.NONE);
                criteria.addNonNullCriteria("aud.checked_on_date_utc <= ", auditRequest.getCheckerDateTimeTo(),
                        SQLBuilder.WhereLogicalOperator.OR);
            });
        }
        extraCriteria.addNonNullCriteria("aud.status = ", parseStatus(auditRequest.getStatus()));
        AuditColumns.addReturnedCriteria(extraCriteria, "office_id", auditRequest.getOfficeId());
        AuditColumns.addReturnedCriteria(extraCriteria, "group_id", auditRequest.getGroupId());
        AuditColumns.addReturnedCriteria(extraCriteria, "client_id", auditRequest.getClientId());
        AuditColumns.addReturnedCriteria(extraCriteria, "loan_id", auditRequest.getLoanId());
        AuditColumns.addReturnedCriteria(extraCriteria, "savings_account_id", auditRequest.getSavingsAccountId());
        AuditColumns.addReturnedCriteria(extraCriteria, "product_id", auditRequest.getProductId());
        AuditColumns.addReturnedCriteria(extraCriteria, "transaction_id", auditRequest.getTransactionId());
        AuditColumns.addReturnedCriteria(extraCriteria, "subresource_id", auditRequest.getSubresourceId());
        AuditColumns.addReturnedCriteria(extraCriteria, "resource_external_id", auditRequest.getResourceExternalId());
        AuditColumns.addReturnedCriteria(extraCriteria, "subresource_external_id", auditRequest.getSubresourceExternalId());
        AuditColumns.addReturnedCriteria(extraCriteria, "loan_external_id", auditRequest.getLoanExternalId());
        AuditColumns.addSubmittedCriteria(extraCriteria, "office_id", auditRequest.getSubmittedOfficeId());
        AuditColumns.addSubmittedCriteria(extraCriteria, "group_id", auditRequest.getSubmittedGroupId());
        AuditColumns.addSubmittedCriteria(extraCriteria, "client_id", auditRequest.getSubmittedClientId());
        AuditColumns.addSubmittedCriteria(extraCriteria, "loan_id", auditRequest.getSubmittedLoanId());
        AuditColumns.addSubmittedCriteria(extraCriteria, "savings_account_id", auditRequest.getSubmittedSavingsAccountId());
        AuditColumns.addSubmittedCriteria(extraCriteria, "product_id", auditRequest.getSubmittedProductId());
        AuditColumns.addSubmittedCriteria(extraCriteria, "transaction_id", auditRequest.getSubmittedTransactionId());
        AuditColumns.addSubmittedCriteria(extraCriteria, "resource_id", auditRequest.getSubmittedResourceId());
        AuditColumns.addSubmittedCriteria(extraCriteria, "resource_external_id", auditRequest.getSubmittedResourceExternalId());
        AuditColumns.addSubmittedCriteria(extraCriteria, "subresource_id", auditRequest.getSubmittedSubresourceId());
        AuditColumns.addSubmittedCriteria(extraCriteria, "subresource_external_id", auditRequest.getSubmittedSubresourceExternalId());
        AuditColumns.addSubmittedCriteria(extraCriteria, "loan_external_id", auditRequest.getSubmittedLoanExternalId());

        return extraCriteria;
    }

    private static Integer parseStatus(final String status) {
        if (StringUtils.isBlank(status)) {
            return null;
        }
        try {
            return Integer.valueOf(status.trim());
        } catch (NumberFormatException e) {
            throw new PlatformApiDataValidationException("validation.msg.audit.status.not.integer",
                    "The parameter `status` must be an integer.", "status", e, status);
        }
    }

    /**
     * The distinct action names of the permissions the search template offers: CREATE, DELETE and UPDATE first, then
     * the others by name.
     */
    private List<String> retrieveActionNames(final String useType, final AppUser currentUser) {
        final QMPermission p = new QMPermission("p");
        final StringExpression classifier = new CaseBuilder().when(p.actionName.in("CREATE", "DELETE", "UPDATE")).then(p.actionName)
                .otherwise("ZZZ");
        final SQLQuery<Tuple> query = this.queryFactory.selectDistinct(p.actionName, classifier.as("classifier")).from(p);
        addMakerCheckerCapabilityOnly(query, p, useType, currentUser);
        return query.orderBy(Expressions.stringPath("classifier").asc(), p.actionName.asc()).fetch().stream()
                .map(row -> row.get(p.actionName)).toList();
    }

    /**
     * QueryDSL form of {@link #makercheckerCapabilityOnly}.
     */
    private void addMakerCheckerCapabilityOnly(final SQLQuery<?> query, final QMPermission p, final String useType,
            final AppUser currentUser) {
        final boolean isLimitedChecker = useType.equals("makerchecker")
                && currentUser.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "CHECKER_SUPER_USER");
        if (isLimitedChecker) {
            final QMRolePermission rp = new QMRolePermission("rp");
            final QMRole r = new QMRole("r");
            final QMAppuserRole ur = new QMAppuserRole("ur");
            query.join(rp).on(rp.permissionId.eq(p.id)).join(r).on(r.id.eq(rp.roleId)).join(ur)
                    .on(ur.roleId.eq(r.id).and(ur.appuserId.eq(currentUser.getId())));
        }
        query.where(p.actionName.isNotNull(), p.actionName.ne("READ"));
        if (isLimitedChecker) {
            // '!' as the escape character: MySQL and MariaDB read escape '\' as an escaped quote
            query.where(p.code.like("%!_CHECKER", '!'));
        }
    }

    private String makercheckerCapabilityOnly(final String useType, final AppUser currentUser) {
        String sql = "";
        Boolean isLimitedChecker = false;
        if (useType.equals("makerchecker")) {
            if (currentUser.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "CHECKER_SUPER_USER")) {
                isLimitedChecker = true;
            }
        }

        if (isLimitedChecker) {
            sql += " join m_role_permission rp on rp.permission_id = p.id" + " join m_role r on r.id = rp.role_id "
                    + " join m_appuser_role ur on ur.role_id = r.id and ur.appuser_id = " + currentUser.getId();

        }
        sql += " where p.action_name is not null and p.action_name <> 'READ' ";
        if (isLimitedChecker) {
            sql += "and p.code like '%\\_CHECKER'";
        }
        return sql;
    }

    private static final class EntityNamesMapper implements RowMapper<String> {

        @Override
        public String mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum) throws SQLException {
            return rs.getString("entityName");
        }

    }

    private static final class ProcessingResultsMapper implements RowMapper<ProcessingResultLookup> {

        @Override
        public ProcessingResultLookup mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum) throws SQLException {
            final Long id = JdbcSupport.getLong(rs, "id");
            final String status = rs.getString("status");

            return new ProcessingResultLookup(id, status);
        }

        private String schema() {
            return " select enum_id as id, enum_value as status from r_enum_value where enum_name = 'processing_result_enum' "
                    + " order by enum_id";
        }
    }

}
