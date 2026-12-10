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
package org.apache.fineract.portfolio.loanorigination.enricher;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.avro.loan.v1.OriginatorDetailsV1;
import org.apache.fineract.avro.workingcapitalloan.v1.WorkingCapitalLoanChargeDataV1;
import org.apache.fineract.infrastructure.core.service.DataEnricher;
import org.apache.fineract.portfolio.loanorigination.helper.WorkingCapitalLoanOriginatorDetailsResolver;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(value = "fineract.module.loan-origination.enabled", havingValue = "true")
public class WorkingCapitalLoanChargeDataV1OriginatorEnricher implements DataEnricher<WorkingCapitalLoanChargeDataV1> {

    private final WorkingCapitalLoanOriginatorDetailsResolver workingCapitalLoanOriginatorDetailsResolver;

    @Override
    public Class<WorkingCapitalLoanChargeDataV1> getDataType() {
        return WorkingCapitalLoanChargeDataV1.class;
    }

    @Override
    public void enrich(final WorkingCapitalLoanChargeDataV1 data) {
        if (data == null || data.getLoanId() == null) {
            return;
        }

        final List<OriginatorDetailsV1> originators = workingCapitalLoanOriginatorDetailsResolver
                .resolveOriginatorDetails(data.getLoanId());
        if (!originators.isEmpty()) {
            data.setOriginators(originators);
        }
    }
}
