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
import static org.apache.fineract.query.QMOrganisationCreditbureau.mOrganisationCreditbureau;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.MappingProjection;
import com.querydsl.core.types.dsl.StringExpression;
import org.apache.fineract.infrastructure.creditbureau.data.OrganisationCreditBureauData;

public final class OrganisationCreditBureauProjection extends MappingProjection<OrganisationCreditBureauData> {

    private static final StringExpression SUMMARY = mCreditbureau.product.concat(" - ").concat(mCreditbureau.name).concat(" - ")
            .concat(mCreditbureau.country);

    public OrganisationCreditBureauProjection() {
        super(OrganisationCreditBureauData.class, mOrganisationCreditbureau.id, mOrganisationCreditbureau.alias,
                mOrganisationCreditbureau.creditbureauId, mCreditbureau.name, mCreditbureau.product, mCreditbureau.country, SUMMARY,
                mOrganisationCreditbureau.isActive);
    }

    @Override
    protected OrganisationCreditBureauData map(final Tuple row) {
        return OrganisationCreditBureauData.instance(row.get(mOrganisationCreditbureau.id), row.get(mOrganisationCreditbureau.alias),
                row.get(mOrganisationCreditbureau.creditbureauId), row.get(mCreditbureau.name), row.get(mCreditbureau.product),
                row.get(mCreditbureau.country), row.get(SUMMARY), row.get(mOrganisationCreditbureau.isActive));
    }
}
