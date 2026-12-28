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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.delinquency.data.DelinquencyRangeData;
import org.apache.fineract.portfolio.delinquency.service.DelinquencyReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.data.LoanAccountData;
import org.apache.fineract.portfolio.loanaccount.data.PaidInAdvanceData;
import org.apache.fineract.portfolio.loanaccount.exception.LoanNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoanAccountDataReadServiceImpl implements LoanAccountDataReadService {

    private final JdbcTemplate jdbcTemplate;
    private final PlatformSecurityContext context;
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final DelinquencyReadPlatformService delinquencyReadPlatformService;
    private final PaginationHelper paginationHelper;
    private final ColumnValidator columnValidator;

    @Override
    public LoanAccountData retrieveOne(final Long loanId) {

        try {
            final String hierarchy = getHierarchyString();
            final String hierarchySearchString = hierarchy + "%";

            final LoanAccountDataMapper rm = new LoanAccountDataMapper(sqlGenerator, delinquencyReadPlatformService);

            final StringBuilder sqlBuilder = new StringBuilder();
            sqlBuilder.append("select ");
            sqlBuilder.append(rm.loanSchema());
            sqlBuilder.append(" join m_office o on (o.id = c.office_id or o.id = g.office_id) ");
            sqlBuilder.append(" left join m_office transferToOffice on transferToOffice.id = c.transfer_to_office_id ");
            sqlBuilder.append(" where l.id=? and ( o.hierarchy like ? or transferToOffice.hierarchy like ?)");

            return this.jdbcTemplate.queryForObject(sqlBuilder.toString(), rm, loanId, hierarchySearchString, hierarchySearchString);
        } catch (final EmptyResultDataAccessException e) {
            throw new LoanNotFoundException(loanId, e);
        }
    }

    private String getHierarchyString() {
        AppUser currentUser = null;
        if (this.context != null) {
            currentUser = this.context.getAuthenticatedUserIfPresent();
        }
        return Optional.ofNullable(currentUser).map(appUser -> appUser.getOffice().getHierarchy()).orElse(".");
    }

    @SuppressWarnings("deprecation")
    @Override
    public Integer retriveLoanCounter(final Long groupId, final Integer loanType, Long productId) {
        final String sql = "Select COALESCE(MAX(l.loan_product_counter), 0) from m_loan l where l.group_id = ?  and l.loan_type_enum = ? and l.product_id=?";
        return this.jdbcTemplate.queryForObject(sql, new Object[] { groupId, loanType, productId }, Integer.class);
    }

    @SuppressWarnings("deprecation")
    @Override
    public Integer retriveLoanCounter(final Long clientId, Long productId) {
        final String sql = "Select COALESCE(MAX(l.loan_product_counter), 0) from m_loan l where l.client_id = ? and l.product_id=?";
        return this.jdbcTemplate.queryForObject(sql, new Object[] { clientId, productId }, Integer.class);
    }

    @Override
    public PaidInAdvanceData retrieveTotalPaidInAdvance(Long loanId) {
        try {
            final String sql = "  select (SUM(COALESCE(mr.principal_completed_derived, 0))"
                    + " + SUM(COALESCE(mr.interest_completed_derived, 0)) " + " + SUM(COALESCE(mr.fee_charges_completed_derived, 0)) "
                    + " + SUM(COALESCE(mr.penalty_charges_completed_derived, 0))) as total_in_advance_derived "
                    + " from m_loan ml INNER JOIN m_loan_repayment_schedule mr on mr.loan_id = ml.id "
                    + " where ml.id=? and  mr.duedate >= " + sqlGenerator.currentBusinessDate() + " group by ml.id having "
                    + " (SUM(COALESCE(mr.principal_completed_derived, 0))  " + " + SUM(COALESCE(mr.interest_completed_derived, 0)) "
                    + " + SUM(COALESCE(mr.fee_charges_completed_derived, 0)) "
                    + "+  SUM(COALESCE(mr.penalty_charges_completed_derived, 0))) > 0";
            BigDecimal bigDecimal = this.jdbcTemplate.queryForObject(sql, BigDecimal.class, loanId); // NOSONAR
            return new PaidInAdvanceData(bigDecimal);
        } catch (DataAccessException e) {
            return new PaidInAdvanceData(new BigDecimal(0));
        }
    }

    @Override
    public Page<LoanAccountData> retrieveAll(final SearchParameters searchParameters) {

        final AppUser currentUser = this.context.authenticatedUser();
        final String hierarchy = currentUser.getOffice().getHierarchy();
        final LoanAccountDataMapper loanMapper = new LoanAccountDataMapper(sqlGenerator, delinquencyReadPlatformService, false);
        final String selectRows = "select " + loanMapper.loanSchema();

        final StringBuilder where = new StringBuilder(" where ");
        final List<Object> args = new ArrayList<>();
        boolean filterNeedsClientAndGroup = false;
        if (Office.ROOT_HIERARCHY.equals(hierarchy)) {
            where.append("(l.client_id is not null or l.group_id is not null)");
        } else {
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
}
