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
import static org.apache.fineract.query.QMCreditbureauLoanproductMapping.mCreditbureauLoanproductMapping;
import static org.apache.fineract.query.QMOrganisationCreditbureau.mOrganisationCreditbureau;
import static org.apache.fineract.query.QMProductLoan.mProductLoan;

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import java.util.Collection;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.creditbureau.data.CreditBureauLoanProductMappingData;
import org.apache.fineract.infrastructure.creditbureau.domain.CreditBureauLoanProductMappingProjection;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.query.QMCreditbureau;
import org.apache.fineract.query.QMCreditbureauLoanproductMapping;
import org.apache.fineract.query.QMOrganisationCreditbureau;
import org.apache.fineract.query.QMProductLoan;
import org.springframework.dao.support.DataAccessUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CreditBureauLoanProductMappingReadPlatformServiceImpl implements CreditBureauLoanProductMappingReadPlatformService {

    private final PlatformSecurityContext context;
    private final SQLQueryFactory queryFactory;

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
    @Transactional(readOnly = true)
    public CreditBureauLoanProductMappingData readMappingByLoanId(final long loanProductId) {
        this.context.authenticatedUser();

        return DataAccessUtils.requiredSingleResult(queryFactory.select(new CreditBureauLoanProductMappingProjection())
                .from(mCreditbureauLoanproductMapping).innerJoin(mOrganisationCreditbureau)
                .on(mCreditbureauLoanproductMapping.organisationCreditbureauId.eq(mOrganisationCreditbureau.id)).innerJoin(mProductLoan)
                .on(mCreditbureauLoanproductMapping.loanProductId.eq(mProductLoan.id)).innerJoin(mCreditbureau)
                .on(mOrganisationCreditbureau.creditbureauId.eq(mCreditbureau.id))
                .where(mCreditbureauLoanproductMapping.loanProductId.eq(loanProductId)).fetch());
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
