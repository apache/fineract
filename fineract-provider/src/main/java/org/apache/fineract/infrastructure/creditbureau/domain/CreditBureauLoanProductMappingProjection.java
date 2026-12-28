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
package org.apache.fineract.infrastructure.creditbureau.domain;

import static org.apache.fineract.query.QMCreditbureau.mCreditbureau;
import static org.apache.fineract.query.QMCreditbureauLoanproductMapping.mCreditbureauLoanproductMapping;
import static org.apache.fineract.query.QMOrganisationCreditbureau.mOrganisationCreditbureau;
import static org.apache.fineract.query.QMProductLoan.mProductLoan;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.MappingProjection;
import com.querydsl.core.types.dsl.StringExpression;
import org.apache.fineract.infrastructure.creditbureau.data.CreditBureauLoanProductMappingData;

public final class CreditBureauLoanProductMappingProjection extends MappingProjection<CreditBureauLoanProductMappingData> {

    private static final StringExpression SUMMARY = mCreditbureau.product.concat(" - ").concat(mCreditbureau.name).concat(" - ")
            .concat(mCreditbureau.country);

    public CreditBureauLoanProductMappingProjection() {
        super(CreditBureauLoanProductMappingData.class, mCreditbureauLoanproductMapping.id,
                mCreditbureauLoanproductMapping.organisationCreditbureauId, mOrganisationCreditbureau.alias, SUMMARY, mProductLoan.name,
                mCreditbureauLoanproductMapping.loanProductId, mCreditbureauLoanproductMapping.isCreditcheckMandatory,
                mCreditbureauLoanproductMapping.skipCreditcheckInFailure, mCreditbureauLoanproductMapping.stalePeriod,
                mCreditbureauLoanproductMapping.isActive);
    }

    @Override
    protected CreditBureauLoanProductMappingData map(final Tuple row) {
        final Integer stalePeriod = row.get(mCreditbureauLoanproductMapping.stalePeriod);
        return CreditBureauLoanProductMappingData.instance(row.get(mCreditbureauLoanproductMapping.id),
                row.get(mCreditbureauLoanproductMapping.organisationCreditbureauId), row.get(mOrganisationCreditbureau.alias),
                row.get(SUMMARY), row.get(mProductLoan.name), row.get(mCreditbureauLoanproductMapping.loanProductId),
                Boolean.TRUE.equals(row.get(mCreditbureauLoanproductMapping.isCreditcheckMandatory)),
                Boolean.TRUE.equals(row.get(mCreditbureauLoanproductMapping.skipCreditcheckInFailure)),
                stalePeriod == null ? 0L : stalePeriod, Boolean.TRUE.equals(row.get(mCreditbureauLoanproductMapping.isActive)));
    }
}
