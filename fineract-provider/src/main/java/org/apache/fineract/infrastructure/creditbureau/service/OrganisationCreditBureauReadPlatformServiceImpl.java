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

import com.querydsl.sql.SQLQueryFactory;
import java.util.Collection;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.creditbureau.data.OrganisationCreditBureauData;
import org.apache.fineract.infrastructure.creditbureau.domain.OrganisationCreditBureauProjection;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.dao.support.DataAccessUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrganisationCreditBureauReadPlatformServiceImpl implements OrganisationCreditBureauReadPlatformService {

    private final PlatformSecurityContext context;
    private final SQLQueryFactory queryFactory;

    @Override
    @Transactional(readOnly = true)
    public Collection<OrganisationCreditBureauData> retrieveOrgCreditBureau() {
        this.context.authenticatedUser();

        return queryFactory.select(new OrganisationCreditBureauProjection()).from(mOrganisationCreditbureau).innerJoin(mCreditbureau)
                .on(mOrganisationCreditbureau.creditbureauId.eq(mCreditbureau.id)).orderBy(mOrganisationCreditbureau.id.asc()).fetch();
    }

    @Override
    @Transactional(readOnly = true)
    public OrganisationCreditBureauData retrieveOrgCreditBureauById(final long orgCbId) {
        this.context.authenticatedUser();

        return DataAccessUtils.requiredSingleResult(queryFactory.select(new OrganisationCreditBureauProjection())
                .from(mOrganisationCreditbureau).innerJoin(mCreditbureau).on(mOrganisationCreditbureau.creditbureauId.eq(mCreditbureau.id))
                .where(mOrganisationCreditbureau.id.eq(orgCbId)).fetch());
    }
}
