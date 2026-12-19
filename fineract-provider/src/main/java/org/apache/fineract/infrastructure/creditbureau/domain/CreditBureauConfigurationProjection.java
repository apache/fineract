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

import static org.apache.fineract.query.QMCreditbureauConfiguration.mCreditbureauConfiguration;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.MappingProjection;
import org.apache.fineract.infrastructure.creditbureau.data.CreditBureauConfigurationData;

public final class CreditBureauConfigurationProjection extends MappingProjection<CreditBureauConfigurationData> {

    public CreditBureauConfigurationProjection() {
        super(CreditBureauConfigurationData.class, mCreditbureauConfiguration.id, mCreditbureauConfiguration.configkey,
                mCreditbureauConfiguration.value, mCreditbureauConfiguration.organisationCreditbureauId,
                mCreditbureauConfiguration.description);
    }

    @Override
    protected CreditBureauConfigurationData map(final Tuple row) {
        return CreditBureauConfigurationData.instance(row.get(mCreditbureauConfiguration.id), row.get(mCreditbureauConfiguration.configkey),
                row.get(mCreditbureauConfiguration.value), row.get(mCreditbureauConfiguration.organisationCreditbureauId),
                row.get(mCreditbureauConfiguration.description));
    }
}
