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
package org.apache.fineract.portfolio.collateral.service;

import static org.apache.fineract.query.QMOrganisationCurrency.mOrganisationCurrency;

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.domain.CurrencyDataProjection;
import org.apache.fineract.portfolio.collateral.data.CollateralData;
import org.apache.fineract.portfolio.collateral.exception.CollateralNotFoundException;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.query.QMCodeValue;
import org.apache.fineract.query.QMLoan;
import org.apache.fineract.query.QMLoanCollateral;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CollateralReadPlatformServiceImpl implements CollateralReadPlatformService {

    private final PlatformSecurityContext context;
    private final SQLQueryFactory queryFactory;
    private final LoanRepositoryWrapper loanRepositoryWrapper;

    private final QMLoanCollateral collateral = new QMLoanCollateral("lc");
    private final QMCodeValue collateralType = new QMCodeValue("cv");
    private final QMLoan loan = new QMLoan("loan");

    private final CurrencyDataProjection currency = CurrencyDataProjection.forOrganisationCurrency();

    private SQLQuery<Tuple> collateralsQuery() {
        return this.queryFactory
                .select(this.collateral.id, this.collateral.description, this.collateral.value, this.collateralType.id,
                        this.collateralType.codeValue, this.currency)
                .from(this.collateral).innerJoin(this.collateralType).on(this.collateral.typeCvId.eq(this.collateralType.id))
                .innerJoin(this.loan).on(this.collateral.loanId.eq(this.loan.id)).innerJoin(mOrganisationCurrency)
                .on(this.loan.currencyCode.eq(mOrganisationCurrency.code));
    }

    private CollateralData mapCollateral(final Tuple row) {
        final Long id = row.get(this.collateral.id);
        final String description = row.get(this.collateral.description);
        final Integer typeId = row.get(this.collateralType.id);
        final String typeName = row.get(this.collateralType.codeValue);
        final CodeValueData type = CodeValueData.instance(typeId.longValue(), typeName);

        final CurrencyData currencyData = row.get(this.currency);

        return CollateralData.instance(id, type, JdbcSupport.defaultToNullIfZero(row.get(this.collateral.value)), description,
                currencyData);
    }

    @Override
    public List<CollateralData> retrieveCollaterals(final Long loanId) {
        this.context.authenticatedUser();

        return collateralsQuery().where(this.collateral.loanId.eq(loanId)).orderBy(this.collateral.id.asc()).fetch().stream()
                .map(this::mapCollateral).toList();
    }

    @Override
    public CollateralData retrieveCollateral(final Long loanId, final Long collateralId) {
        final Tuple row = collateralsQuery().where(this.collateral.loanId.eq(loanId).and(this.collateral.id.eq(collateralId))).fetchOne();

        if (row == null) {
            throw new CollateralNotFoundException(loanId, collateralId);
        }

        return mapCollateral(row);
    }

    @Override
    public List<CollateralData> retrieveCollateralsForValidLoan(final Long loanId) {
        this.loanRepositoryWrapper.findOneWithNotFoundDetection(loanId);
        return retrieveCollaterals(loanId);
    }
}
