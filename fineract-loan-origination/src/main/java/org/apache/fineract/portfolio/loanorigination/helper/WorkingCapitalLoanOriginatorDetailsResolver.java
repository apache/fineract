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
package org.apache.fineract.portfolio.loanorigination.helper;

import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.avro.loan.v1.OriginatorDetailsV1;
import org.apache.fineract.portfolio.loanorigination.domain.WorkingCapitalLoanOriginatorMapping;
import org.apache.fineract.portfolio.loanorigination.domain.WorkingCapitalLoanOriginatorMappingRepository;
import org.apache.fineract.portfolio.loanorigination.enricher.LoanOriginatorAvroMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Resolves the originator details of a working capital loan and converts them to Avro format.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(value = "fineract.module.loan-origination.enabled", havingValue = "true")
public class WorkingCapitalLoanOriginatorDetailsResolver {

    private final WorkingCapitalLoanOriginatorMappingRepository workingCapitalLoanOriginatorMappingRepository;
    private final LoanOriginatorAvroMapper loanOriginatorAvroMapper;

    /**
     * Gets the originator mappings of the working capital loan and converts them to {@link OriginatorDetailsV1}.
     *
     * @param loanId
     *            the working capital loan ID
     * @return the list of originator details, or an empty list if the loan has no originators
     */
    public List<OriginatorDetailsV1> resolveOriginatorDetails(final Long loanId) {
        final List<WorkingCapitalLoanOriginatorMapping> mappings = workingCapitalLoanOriginatorMappingRepository
                .findByLoanIdWithOriginator(loanId);
        if (mappings == null || mappings.isEmpty()) {
            return List.of();
        }
        return mappings.stream().map(WorkingCapitalLoanOriginatorMapping::getOriginator).filter(Objects::nonNull)
                .map(loanOriginatorAvroMapper::toAvro).filter(Objects::nonNull).toList();
    }
}
