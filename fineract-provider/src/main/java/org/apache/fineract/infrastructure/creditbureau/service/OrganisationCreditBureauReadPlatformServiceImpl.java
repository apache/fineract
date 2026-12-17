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

import static org.apache.fineract.query.QMCreditbureau.mCreditbureau;
import static org.apache.fineract.query.QMOrganisationCreditbureau.mOrganisationCreditbureau;

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import org.apache.fineract.infrastructure.creditbureau.data.OrganisationCreditBureauData;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrganisationCreditBureauReadPlatformServiceImpl implements OrganisationCreditBureauReadPlatformService {

    private final JdbcTemplate jdbcTemplate;
    private final PlatformSecurityContext context;
    private final SQLQueryFactory queryFactory;

    @Autowired
    public OrganisationCreditBureauReadPlatformServiceImpl(final PlatformSecurityContext context, final JdbcTemplate jdbcTemplate,
            final SQLQueryFactory queryFactory) {
        this.context = context;
        this.jdbcTemplate = jdbcTemplate;
        this.queryFactory = queryFactory;
    }

    private static final class OrganisationCreditBureauMapper implements RowMapper<OrganisationCreditBureauData> {

        private String schema() {
            return "ocb.id as orgCbId,ocb.alias as orgCbAlias,cb.name as creditbureauName,cb.product as creditbureauProduct,cb.country as creditbureauCountry,"
                    + "concat(cb.product,' - ',cb.name,' - ',cb.country) as CreditBureauSummary,"
                    + "ocb.creditbureau_id as cbid,ocb.is_active  as isActive"
                    + " from m_organisation_creditbureau ocb,m_creditbureau cb where ocb.creditbureau_id=cb.id";

        }

        @Override
        public OrganisationCreditBureauData mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum) throws SQLException {
            final long orgCbId = rs.getLong("orgCbId");
            final String orgCbAlias = rs.getString("orgCbAlias");
            final String creditbureauName = rs.getString("creditbureauName");
            final String creditbureauProduct = rs.getString("creditbureauProduct");
            final String creditbureauCountry = rs.getString("creditbureauCountry");
            final String CreditBureauSummary = rs.getString("CreditBureauSummary");
            final long cbid = rs.getLong("cbid");
            final boolean isActive = rs.getBoolean("isActive");

            return OrganisationCreditBureauData.instance(orgCbId, orgCbAlias, cbid, creditbureauName, creditbureauProduct,
                    creditbureauCountry, CreditBureauSummary, isActive);

        }
    }

    @Override
    @Transactional(readOnly = true)
    public Collection<OrganisationCreditBureauData> retrieveOrgCreditBureau() {
        this.context.authenticatedUser();

        return this.queryFactory
                .select(mOrganisationCreditbureau.id, mOrganisationCreditbureau.alias, mOrganisationCreditbureau.creditbureauId,
                        mOrganisationCreditbureau.isActive, mCreditbureau.name, mCreditbureau.product, mCreditbureau.country)
                .from(mOrganisationCreditbureau).innerJoin(mCreditbureau).on(mOrganisationCreditbureau.creditbureauId.eq(mCreditbureau.id))
                .orderBy(mOrganisationCreditbureau.id.asc()).fetch().stream().map(OrganisationCreditBureauReadPlatformServiceImpl::toData)
                .toList();
    }

    // the summary was concat(product, ' - ', name, ' - ', country) in SQL; all three columns are NOT NULL
    private static OrganisationCreditBureauData toData(final Tuple row) {
        final String name = row.get(mCreditbureau.name);
        final String product = row.get(mCreditbureau.product);
        final String country = row.get(mCreditbureau.country);
        return OrganisationCreditBureauData.instance(row.get(mOrganisationCreditbureau.id), row.get(mOrganisationCreditbureau.alias),
                row.get(mOrganisationCreditbureau.creditbureauId), name, product, country, product + " - " + name + " - " + country,
                row.get(mOrganisationCreditbureau.isActive));
    }

    @Override
    public OrganisationCreditBureauData retrieveOrgCreditBureauById(long orgCbId) {
        this.context.authenticatedUser();

        final OrganisationCreditBureauMapper rm = new OrganisationCreditBureauMapper();
        final String sql = "select " + rm.schema() + " and ocb.id=?";

        return this.jdbcTemplate.queryForObject(sql, rm, new Object[] { orgCbId }); // NOSONAR
    }

}
