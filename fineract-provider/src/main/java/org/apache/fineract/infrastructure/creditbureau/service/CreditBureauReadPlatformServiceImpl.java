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

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import java.util.Collection;
import org.apache.fineract.infrastructure.creditbureau.data.CreditBureauData;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreditBureauReadPlatformServiceImpl implements CreditBureauReadPlatformService {

    private final PlatformSecurityContext context;
    private final SQLQueryFactory queryFactory;

    @Autowired
    public CreditBureauReadPlatformServiceImpl(final PlatformSecurityContext context, final SQLQueryFactory queryFactory) {
        this.context = context;
        this.queryFactory = queryFactory;
    }

    @Override
    @Transactional(readOnly = true)
    public Collection<CreditBureauData> retrieveCreditBureau() {
        this.context.authenticatedUser();

        return this.queryFactory
                .select(mCreditbureau.id, mCreditbureau.name, mCreditbureau.product, mCreditbureau.country, mCreditbureau.implementationKey)
                .from(mCreditbureau).orderBy(mCreditbureau.id.asc()).fetch().stream().map(CreditBureauReadPlatformServiceImpl::toData)
                .toList();
    }

    // the summary was concat(product, ' - ', name, ' - ', country) in SQL; all three columns are NOT NULL
    private static CreditBureauData toData(final Tuple row) {
        final String name = row.get(mCreditbureau.name);
        final String product = row.get(mCreditbureau.product);
        final String country = row.get(mCreditbureau.country);
        return CreditBureauData.instance(row.get(mCreditbureau.id), name, country, product, product + " - " + name + " - " + country,
                Long.parseLong(row.get(mCreditbureau.implementationKey)));
    }
}
