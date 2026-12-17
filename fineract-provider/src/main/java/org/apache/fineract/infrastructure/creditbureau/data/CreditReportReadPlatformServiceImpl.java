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
package org.apache.fineract.infrastructure.creditbureau.data;

import static org.apache.fineract.query.QMCreditreport.mCreditreport;

import com.querydsl.sql.SQLQueryFactory;
import java.util.Collection;
import org.apache.fineract.infrastructure.creditbureau.service.CreditReportReadPlatformService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreditReportReadPlatformServiceImpl implements CreditReportReadPlatformService {

    private final PlatformSecurityContext context;
    private final SQLQueryFactory queryFactory;

    @Autowired
    public CreditReportReadPlatformServiceImpl(final PlatformSecurityContext context, final SQLQueryFactory queryFactory) {
        this.context = context;
        this.queryFactory = queryFactory;
    }

    @Override
    @Transactional(readOnly = true)
    public Collection<CreditReportData> retrieveCreditReportDetails(Long creditBureauId) {

        this.context.authenticatedUser();

        return this.queryFactory.select(mCreditreport.id, mCreditreport.creditBureauId, mCreditreport.nationalId).from(mCreditreport)
                .where(mCreditreport.creditBureauId.eq(creditBureauId)).fetch().stream()
                .map(row -> CreditReportData.instance(row.get(mCreditreport.id).longValue(), row.get(mCreditreport.creditBureauId),
                        row.get(mCreditreport.nationalId)))
                .toList();
    }

}
