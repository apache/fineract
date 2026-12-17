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
package org.apache.fineract.infrastructure.creditbureau.service;

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import org.apache.fineract.infrastructure.creditbureau.data.CreditBureauLoanProductMappingData;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.query.QMCreditbureau;
import org.apache.fineract.query.QMCreditbureauLoanproductMapping;
import org.apache.fineract.query.QMOrganisationCreditbureau;
import org.apache.fineract.query.QMProductLoan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreditBureauLoanProductMappingReadPlatformServiceImpl implements CreditBureauLoanProductMappingReadPlatformService {

    private final JdbcTemplate jdbcTemplate;
    private final PlatformSecurityContext context;
    private final SQLQueryFactory queryFactory;

    @Autowired
    public CreditBureauLoanProductMappingReadPlatformServiceImpl(final PlatformSecurityContext context, final JdbcTemplate jdbcTemplate,
            final SQLQueryFactory queryFactory) {
        this.context = context;
        this.jdbcTemplate = jdbcTemplate;
        this.queryFactory = queryFactory;
    }

    private static final class CreditBureauLoanProductMapper implements RowMapper<CreditBureauLoanProductMappingData> {

        private String schema() {
            return "cblp.id as mappingId, cblp.organisation_creditbureau_id as orgcbId,"
                    + "orgcb.alias as alias,concat( cb.product,' - ' ,cb.name,' - ',cb.country) as creditbureau,"
                    + "cblp.loan_product_id as lpId,lp.name as loan_product_name,cblp.is_creditcheck_mandatory as crCheck,cblp.skip_creditcheck_in_failure as skipcheck,"
                    + "cblp.stale_period as staleperiod,cblp.is_active as isActive from"
                    + " m_creditbureau_loanproduct_mapping cblp, m_organisation_creditbureau orgcb,m_product_loan lp,m_creditbureau cb"
                    + " where cblp.organisation_creditbureau_id=orgcb.id and cblp.loan_product_id=lp.id and orgcb.creditbureau_id=cb.id";
        }

        @Override
        public CreditBureauLoanProductMappingData mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum)
                throws SQLException {
            final Long mapping_id = rs.getLong("mappingId");
            final Long orgcbID = rs.getLong("orgcbId");
            final String alias = rs.getString("alias");
            final String credit_bureau_name = rs.getString("creditbureau");
            final String loan_product_name = rs.getString("loan_product_name");
            final Long lpId = rs.getLong("lpId");
            final boolean is_creditcheck_mandatory = rs.getBoolean("crCheck");
            final boolean skip_credit_check_in_failure = rs.getBoolean("skipcheck");
            final int stale_period = rs.getInt("staleperiod");
            final boolean isActive = rs.getBoolean("isActive");

            return CreditBureauLoanProductMappingData.instance(mapping_id, orgcbID, alias, credit_bureau_name, loan_product_name, lpId,
                    is_creditcheck_mandatory, skip_credit_check_in_failure, stale_period, isActive);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Collection<CreditBureauLoanProductMappingData> readCreditBureauLoanProductMapping() {
        this.context.authenticatedUser();

        final QMCreditbureauLoanproductMapping cblp = new QMCreditbureauLoanproductMapping("cblp");
        final QMOrganisationCreditbureau orgcb = new QMOrganisationCreditbureau("orgcb");
        final QMProductLoan lp = new QMProductLoan("lp");
        final QMCreditbureau cb = new QMCreditbureau("cb");

        return this.queryFactory
                .select(cblp.id, cblp.organisationCreditbureauId, orgcb.alias, cb.product, cb.name, cb.country, cblp.loanProductId, lp.name,
                        cblp.isCreditcheckMandatory, cblp.skipCreditcheckInFailure, cblp.stalePeriod, cblp.isActive)
                .from(cblp).innerJoin(orgcb).on(cblp.organisationCreditbureauId.eq(orgcb.id)).innerJoin(lp).on(cblp.loanProductId.eq(lp.id))
                .innerJoin(cb).on(orgcb.creditbureauId.eq(cb.id)).orderBy(cblp.id.asc()).fetch().stream()
                .map(row -> toCreditBureauLoanProductMappingData(row, cblp, orgcb, lp, cb)).toList();
    }

    private static CreditBureauLoanProductMappingData toCreditBureauLoanProductMappingData(final Tuple row,
            final QMCreditbureauLoanproductMapping cblp, final QMOrganisationCreditbureau orgcb, final QMProductLoan lp,
            final QMCreditbureau cb) {
        final Long mappingId = row.get(cblp.id);
        final Long orgcbId = row.get(cblp.organisationCreditbureauId);
        final Long loanProductId = row.get(cblp.loanProductId);
        final Integer stalePeriod = row.get(cblp.stalePeriod);
        final String creditbureauSummary = row.get(cb.product) + " - " + row.get(cb.name) + " - " + row.get(cb.country);

        return CreditBureauLoanProductMappingData.instance(mappingId != null ? mappingId : 0L, orgcbId != null ? orgcbId : 0L,
                row.get(orgcb.alias), creditbureauSummary, row.get(lp.name), loanProductId != null ? loanProductId : 0L,
                Boolean.TRUE.equals(row.get(cblp.isCreditcheckMandatory)), Boolean.TRUE.equals(row.get(cblp.skipCreditcheckInFailure)),
                stalePeriod != null ? stalePeriod : 0L, Boolean.TRUE.equals(row.get(cblp.isActive)));
    }

    @Override
    public CreditBureauLoanProductMappingData readMappingByLoanId(long loanProductId) {
        this.context.authenticatedUser();

        final CreditBureauLoanProductMapper rm = new CreditBureauLoanProductMapper();
        final String sql = "select " + rm.schema() + " and cblp.loan_product_id=?";

        return this.jdbcTemplate.queryForObject(sql, rm, new Object[] { loanProductId }); // NOSONAR
    }

    @Override
    @Transactional(readOnly = true)
    public Collection<CreditBureauLoanProductMappingData> fetchLoanProducts() {
        this.context.authenticatedUser();

        final QMProductLoan lp = new QMProductLoan("lp");
        return this.queryFactory.select(lp.name, lp.id).from(lp).orderBy(lp.id.asc()).fetch().stream()
                .map(row -> CreditBureauLoanProductMappingData.instance1(row.get(lp.name), row.get(lp.id))).toList();
    }

}
