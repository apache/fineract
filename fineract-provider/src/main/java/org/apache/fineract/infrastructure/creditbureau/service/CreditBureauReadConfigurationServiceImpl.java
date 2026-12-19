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

import static org.apache.fineract.query.QMCreditbureauConfiguration.mCreditbureauConfiguration;

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.creditbureau.data.CreditBureauConfigurationData;
import org.apache.fineract.infrastructure.creditbureau.domain.CreditBureauConfigurationProjection;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.query.QMCreditbureauConfiguration;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CreditBureauReadConfigurationServiceImpl implements CreditBureauReadConfigurationService {

    private final PlatformSecurityContext context;
    private final SQLQueryFactory queryFactory;

    @Override
    @Transactional(readOnly = true)
    public Collection<CreditBureauConfigurationData> readConfigurationByOrganisationCreditBureauId(final long id) {
        context.authenticatedUser();
        return queryFactory.select(new CreditBureauConfigurationProjection()).from(mCreditbureauConfiguration)
                .where(mCreditbureauConfiguration.organisationCreditbureauId.eq(id)).fetch();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, String> retrieveConfigMap(final long id) {
        this.context.authenticatedUser();

        final QMCreditbureauConfiguration cbconfig = new QMCreditbureauConfiguration("cbconfig");
        final List<Tuple> rows = queryFactory.select(cbconfig.configkey, cbconfig.value).from(cbconfig)
                .where(cbconfig.organisationCreditbureauId.eq(id)).fetch();

        final Map<String, String> configuration = new HashMap<>();
        for (Tuple row : rows) {
            configuration.put(row.get(cbconfig.configkey), row.get(cbconfig.value));
        }
        return configuration;
    }

}
